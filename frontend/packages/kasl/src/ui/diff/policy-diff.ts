/*
 * 버전으로 관리하는 문서(처리방침, 이용약관, 내부 관리계획)의 변경 전후 비교를 만드는 계산.
 * 서버는 두 버전의 출력본을 함께 주고 비교표는 화면이 만든다. DOM만 쓰고 화면(React)을 모른다.
 * 관리자 화면과 공개 화면이 함께 쓴다. 공개 화면은 비교 화면을 열 때만 불러온다.
 */

/** 비교의 단위: 문단, 제목, 목록 항목, 표의 행 */
export interface PolicyBlock {
  text: string;
  /** 제목인지. 비교표에서 굵게 보인다 */
  heading: boolean;
}

const LEAF = new Set(['P', 'H2', 'H3', 'H4']);
const clean = (text: string) => text.replace(/\s+/g, ' ').trim();

/** 자식 요소 밖에 바로 적은 글이 있는지(`<li>글 <strong>강조</strong></li>`). 있으면 통째로 한 단위다 */
const hasOwnText = (element: Element) =>
  [...element.childNodes].some((node) => node.nodeType === 3 && clean(node.nodeValue ?? '') !== '');

/** 출력본 HTML을 비교 단위로 나눈다. 빈 블록은 뺀다 */
export function policyBlocks(html: string): PolicyBlock[] {
  const parsed = new DOMParser().parseFromString(`<body>${html}</body>`, 'text/html');
  const blocks: PolicyBlock[] = [];
  const push = (text: string, heading: boolean) => {
    const value = clean(text);
    if (value !== '') blocks.push({ text: value, heading });
  };
  const walk = (parent: Element) => {
    for (const child of parent.children) {
      if (LEAF.has(child.tagName)) {
        push(child.textContent, child.tagName !== 'P');
      } else if (child.tagName === 'TR') {
        // 표의 행은 칸을 이어 한 단위로 본다
        push([...child.children].map((cell) => clean(cell.textContent)).join(' | '), false);
      } else if (child.tagName === 'CAPTION') {
        push(child.textContent, true);
      } else if (child.children.length === 0 || hasOwnText(child)) {
        push(child.textContent, false);
      } else {
        walk(child);
      }
    }
  };
  walk(parsed.body);
  return blocks;
}

/** `renumbered`는 글은 같고 앞의 번호(제3조, ②, 2.)만 달라진 것이다 */
export type PolicyChange = 'same' | 'renumbered' | 'changed' | 'added' | 'removed';

/** 비교표의 한 줄. 한쪽에만 있는 줄은 다른 쪽이 null이다 */
export interface PolicyDiffRow {
  change: PolicyChange;
  before: PolicyBlock | null;
  after: PolicyBlock | null;
}

/** 글 앞의 번호: 제3조·제3조의2, ①, (1), 1. · 1), 가. · 가) */
const NUMBER =
  /^(?:제\s?\d+\s?[장절조항호](?:의\s?\d+)?|[①-⑳㉑-㉟㊱-㊿]|\(\d{1,3}\)|\d{1,3}[.)](?=\s)|[가나다라마바사아자차카타파하][.)](?=\s))\s*/u;

/** 앞의 번호를 뗀 글. 번호뿐이면 그대로 둔다 */
function withoutNumber(text: string): string {
  const body = text.replace(NUMBER, '');
  return body === '' ? text : body;
}

/** 짝짓기에 쓰는 값을 미리 계산해 둔 블록 */
interface Item {
  block: PolicyBlock;
  body: string;
  /** 공백을 뺀 글의 이어진 두 글자와 그 수 */
  pairs: Map<string, number>;
  size: number;
}

function toItem(block: PolicyBlock): Item {
  const body = withoutNumber(block.text);
  const letters = body.replaceAll(' ', '');
  const pairs = new Map<string, number>();
  for (let index = 0; index + 1 < letters.length; index += 1) {
    const pair = letters.slice(index, index + 2);
    pairs.set(pair, (pairs.get(pair) ?? 0) + 1);
  }
  return { block, body, pairs, size: Math.max(0, letters.length - 1) };
}

/** 이보다 비슷하면 고친 글로 보고 짝짓는다. 법률 문장은 무관해도 "회원", "합니다"가 겹쳐 0.3쯤 된다 */
const SIMILAR = 0.5;

/** 두 글이 비슷한 정도(0~1): 이어진 두 글자가 겹치는 비율(Dice). `SIMILAR`에 닿을 수 없으면 세지 않고 0이다 */
function similarity(left: Item, right: Item): number {
  if (left.block.heading !== right.block.heading) return 0;
  const total = left.size + right.size;
  if (total === 0 || (2 * Math.min(left.size, right.size)) / total < SIMILAR) return 0;
  const [small, large] = left.pairs.size <= right.pairs.size ? [left, right] : [right, left];
  let shared = 0;
  for (const [pair, count] of small.pairs) shared += Math.min(count, large.pairs.get(pair) ?? 0);
  const value = (2 * shared) / total;
  return value >= SIMILAR ? value : 0;
}

/** 비슷한 글을 찾는 구간의 상한(앞 글 수 × 뒤 글 수, 1초쯤). 넘으면 짝짓지 않고 빠진 글과 들어온 글로 보인다: 화면이 멈추지 않게 한다 */
const MAX_PAIRS = 1_000_000;
/** 글 하나의 낱말 비교의 상한. 넘으면 통째로 바뀐 것으로 보인다 */
const MAX_WORD_PAIRS = 4_000_000;

type Pair = readonly [before: number, after: number];

/** 양쪽에 한 번씩만 나오는 같은 글 가운데 순서가 어긋나지 않는 가장 긴 줄. 문서의 기준점이 되어 나머지를 작은 구간으로 나눈다 */
function anchors(
  before: readonly Item[],
  after: readonly Item[],
  [fromBefore, toBefore, fromAfter, toAfter]: readonly [number, number, number, number],
): Pair[] {
  const places = (items: readonly Item[], from: number, to: number) => {
    const found = new Map<string, number>();
    for (let index = from; index < to; index += 1) {
      const body = items[index]?.body ?? '';
      // -1: 두 번 이상 나온다
      found.set(body, found.has(body) ? -1 : index);
    }
    return found;
  };
  const right = places(after, fromAfter, toAfter);
  const candidates: Pair[] = [];
  for (const [body, index] of places(before, fromBefore, toBefore)) {
    const other = right.get(body) ?? -1;
    if (index >= 0 && other >= 0) candidates.push([index, other]);
  }
  candidates.sort((a, b) => a[0] - b[0]);
  // 뒤 버전의 자리가 늘어나는 가장 긴 부분 수열
  const tails: number[] = [];
  const parents = new Array<number>(candidates.length).fill(-1);
  candidates.forEach(([, place], index) => {
    let low = 0;
    let high = tails.length;
    while (low < high) {
      const middle = (low + high) >> 1;
      if ((candidates[tails[middle] ?? 0]?.[1] ?? 0) < place) low = middle + 1;
      else high = middle;
    }
    parents[index] = low === 0 ? -1 : (tails[low - 1] ?? -1);
    tails[low] = index;
  });
  const chain: Pair[] = [];
  for (let index = tails.at(-1) ?? -1; index >= 0; index = parents[index] ?? -1) {
    const pair = candidates[index];
    if (pair !== undefined) chain.push(pair);
  }
  return chain.reverse();
}

/** 구간 안에서 비슷한 정도의 합이 가장 큰 짝(순서는 지킨다) */
function alignSimilar(
  before: readonly Item[],
  after: readonly Item[],
  [fromBefore, toBefore, fromAfter, toAfter]: readonly [number, number, number, number],
): Pair[] {
  const rows = toBefore - fromBefore;
  const columns = toAfter - fromAfter;
  if (rows === 0 || columns === 0 || rows * columns > MAX_PAIRS) return [];
  const width = columns + 1;
  const best = new Float32Array((rows + 1) * width);
  const scores = new Float32Array(rows * columns);
  for (let i = rows - 1; i >= 0; i -= 1) {
    const left = before[fromBefore + i];
    for (let j = columns - 1; j >= 0; j -= 1) {
      const right = after[fromAfter + j];
      let score = 0;
      if (left !== undefined && right !== undefined) {
        // 글이 같으면 비슷한 글보다 앞서고, 번호까지 같으면 더 앞선다
        if (left.body === right.body) score = left.block.text === right.block.text ? 1.02 : 1.01;
        else score = similarity(left, right);
      }
      scores[i * columns + j] = score;
      best[i * width + j] = Math.max(
        best[(i + 1) * width + j] ?? 0,
        best[i * width + j + 1] ?? 0,
        score > 0 ? score + (best[(i + 1) * width + j + 1] ?? 0) : 0,
      );
    }
  }
  const pairs: Pair[] = [];
  let i = 0;
  let j = 0;
  while (i < rows && j < columns) {
    const here = best[i * width + j] ?? 0;
    if (here === (best[(i + 1) * width + j] ?? 0)) i += 1;
    else if (here === (best[i * width + j + 1] ?? 0)) j += 1;
    else {
      pairs.push([fromBefore + i, fromAfter + j]);
      i += 1;
      j += 1;
    }
  }
  return pairs;
}

/** 두 문서의 블록을 짝짓는다: 같은 글을 기준점으로 삼고, 남은 구간은 비슷함으로 짝짓는다 */
function align(before: readonly Item[], after: readonly Item[]): Pair[] {
  const pairs: Pair[] = [];
  const ranges: [number, number, number, number][] = [[0, before.length, 0, after.length]];
  for (let range = ranges.pop(); range !== undefined; range = ranges.pop()) {
    let [fromBefore, toBefore, fromAfter, toAfter] = range;
    const same = (left: number, right: number) => before[left]?.body === after[right]?.body;
    while (fromBefore < toBefore && fromAfter < toAfter && same(fromBefore, fromAfter)) {
      pairs.push([fromBefore, fromAfter]);
      fromBefore += 1;
      fromAfter += 1;
    }
    while (fromBefore < toBefore && fromAfter < toAfter && same(toBefore - 1, toAfter - 1)) {
      toBefore -= 1;
      toAfter -= 1;
      pairs.push([toBefore, toAfter]);
    }
    const rest = [fromBefore, toBefore, fromAfter, toAfter] as const;
    const fixed = anchors(before, after, rest);
    if (fixed.length === 0) {
      pairs.push(...alignSimilar(before, after, rest));
      continue;
    }
    for (const [left, right] of fixed) {
      pairs.push([left, right]);
      ranges.push([fromBefore, left, fromAfter, right]);
      fromBefore = left + 1;
      fromAfter = right + 1;
    }
    ranges.push([fromBefore, toBefore, fromAfter, toAfter]);
  }
  return pairs.sort((a, b) => a[0] - b[0]);
}

/** 같은 제목 바로 아래에서 값을 바꾼 것으로 볼 짧은 글의 길이("6개월" → "1년") */
const SHORT = 30;

/**
 * 두 버전의 블록을 비교한다. 순서를 지키며 같은 글과 비슷한 글끼리 짝짓고, 짝이 없는 글은 "추가됨"·"삭제됨" 줄로 따로 보인다.
 * 앞의 번호(①, 제3조, 1.)는 짝지을 때 보지 않는다: 항 하나를 끼워 넣어 뒤의 번호가 밀려도 같은 항끼리 짝이 되고 "번호만 바뀜"이다.
 */
export function diffPolicy(
  before: readonly PolicyBlock[],
  after: readonly PolicyBlock[],
): PolicyDiffRow[] {
  const left = before.map(toItem);
  const right = after.map(toItem);
  const rows: PolicyDiffRow[] = [];
  let i = 0;
  let j = 0;
  const flush = (toBefore: number, toAfter: number) => {
    let removed = before.slice(i, toBefore);
    let added = after.slice(j, toAfter);
    // 같은 제목 바로 아래의 짧은 값은 겹치는 글자가 없어도 그 자리의 값을 바꾼 것이다
    const [out] = removed;
    const [into] = added;
    const last = rows.at(-1);
    if (
      last?.after?.heading === true &&
      last.before !== null &&
      out !== undefined &&
      into !== undefined &&
      !out.heading &&
      !into.heading &&
      out.text.length <= SHORT &&
      into.text.length <= SHORT
    ) {
      rows.push({ change: 'changed', before: out, after: into });
      removed = removed.slice(1);
      added = added.slice(1);
    }
    for (const block of removed) rows.push({ change: 'removed', before: block, after: null });
    for (const block of added) rows.push({ change: 'added', before: null, after: block });
  };
  for (const [a, b] of [...align(left, right), [before.length, after.length] as const]) {
    flush(a, b);
    const [one, other] = [left[a], right[b]];
    if (one !== undefined && other !== undefined) {
      rows.push({
        change:
          one.block.text === other.block.text
            ? 'same'
            : one.body === other.body
              ? 'renumbered'
              : 'changed',
        before: one.block,
        after: other.block,
      });
    }
    i = a + 1;
    j = b + 1;
  }
  return rows;
}

/** 글의 한 토막. `changed`는 이 버전에만 있는 토막이다 */
export interface TextPart {
  text: string;
  changed: boolean;
}

/** 낱말, 공백, 문장 부호 하나 */
const tokens = (text: string) => text.match(/\s+|[\p{L}\p{N}]+|[^\s\p{L}\p{N}]/gu) ?? [];

/** 이어진 토막을 합친다. 바뀐 토막 사이의 공백은 함께 바뀐 것으로 본다(표시가 낱말마다 끊기지 않게) */
function joinParts(list: readonly string[], kept: readonly boolean[]): TextPart[] {
  const parts: TextPart[] = [];
  list.forEach((text, index) => {
    const between = text.trim() === '' && kept[index - 1] === false && kept[index + 1] === false;
    const changed = kept[index] !== true || between;
    const last = parts.at(-1);
    if (last?.changed === changed) last.text += text;
    else parts.push({ text, changed });
  });
  return parts;
}

/** 바뀐 두 글을 낱말 단위로 비교해 각각 바뀐 토막을 가린다. 너무 길거나 겹치는 낱말이 거의 없으면 통째로 바뀐 것으로 본다 */
export function diffText(before: string, after: string): { before: TextPart[]; after: TextPart[] } {
  const left = tokens(before);
  const right = tokens(after);
  let start = 0;
  while (start < left.length && start < right.length && left[start] === right[start]) start += 1;
  let end = 0;
  while (
    end < left.length - start &&
    end < right.length - start &&
    left[left.length - 1 - end] === right[right.length - 1 - end]
  ) {
    end += 1;
  }
  const keptLeft = left.map((_, index) => index < start || index >= left.length - end);
  const keptRight = right.map((_, index) => index < start || index >= right.length - end);
  const rows = left.length - start - end;
  const columns = right.length - start - end;
  if (rows > 0 && columns > 0 && rows * columns <= MAX_WORD_PAIRS) {
    const width = columns + 1;
    // 공통 부분 수열의 길이. 낱말을 공백·부호보다 무겁게 쳐 낱말이 맞는 쪽을 고른다
    const lengths = new Uint32Array((rows + 1) * width);
    const weight = (token: string) => (/[\p{L}\p{N}]/u.test(token) ? 4 : 1);
    for (let i = rows - 1; i >= 0; i -= 1) {
      const token = left[start + i] ?? '';
      const gain = weight(token);
      for (let j = columns - 1; j >= 0; j -= 1) {
        lengths[i * width + j] =
          token === right[start + j]
            ? (lengths[(i + 1) * width + j + 1] ?? 0) + gain
            : Math.max(lengths[(i + 1) * width + j] ?? 0, lengths[i * width + j + 1] ?? 0);
      }
    }
    let i = 0;
    let j = 0;
    while (i < rows && j < columns) {
      if (left[start + i] === right[start + j]) {
        keptLeft[start + i] = true;
        keptRight[start + j] = true;
        i += 1;
        j += 1;
      } else if ((lengths[(i + 1) * width + j] ?? 0) >= (lengths[i * width + j + 1] ?? 0)) i += 1;
      else j += 1;
    }
  }
  const words = (list: readonly string[], kept: readonly boolean[]) =>
    list.filter((token, index) => kept[index] === true && /[\p{L}\p{N}]/u.test(token)).length;
  // 남은 것이 조사나 부호 몇 개뿐이면 드문드문한 표시가 읽기를 방해한다
  if (words(left, keptLeft) === 0) {
    return { before: [{ text: before, changed: true }], after: [{ text: after, changed: true }] };
  }
  return { before: joinParts(left, keptLeft), after: joinParts(right, keptRight) };
}
