/*
 * 구조 단위 이동(ATAG A.3.4.1)과 본문 찾기(ATAG A.3.5.1)의 계산. 화면과 알림은 `EditorImpl`·`FindBar`가 맡고,
 * 여기는 문서에서 자리를 찾는 순수 함수만 둔다.
 */
import type { Node as PMNode } from '@tiptap/pm/model';
import type { Selection } from '@tiptap/pm/state';
import type { EditorIssue } from './types.ts';
import { imageAttrs } from './lint.ts';
import type { MoveKind } from './move-kinds.ts';
import { videoAttrs } from './video.ts';

/* ---------- 구조 단위 이동 ---------- */

/** 옮겨 갈 자리 하나 */
export interface MoveTarget {
  /** 노드(제목, 표, 이미지)나 검사 문제의 문서 위치 */
  pos: number;
  /** 노드가 차지하는 끝 위치. 검사 문제는 `pos`와 같다 */
  end: number;
  /** 제목·표·이미지 노드. 검사 문제는 없다 */
  node?: PMNode;
  /** 같은 자리의 검사 문제들 */
  issues?: readonly EditorIssue[];
}

const IMAGE_NODES = new Set(['kaslImage', 'kaslMissingImage']);

/** 문서 차례대로 그 종류의 자리를 모두 모은다. 검사 문제는 같은 자리의 것을 하나로 묶는다 */
export function moveTargets(
  doc: PMNode,
  kind: MoveKind,
  issues: readonly EditorIssue[],
): MoveTarget[] {
  if (kind === 'issue') {
    const byPos = new Map<number, EditorIssue[]>();
    for (const issue of issues) {
      const pos = Math.min(Math.max(issue.pos, 0), doc.content.size);
      const list = byPos.get(pos) ?? [];
      list.push(issue);
      byPos.set(pos, list);
    }
    return [...byPos.entries()]
      .sort(([a], [b]) => a - b)
      .map(([pos, list]) => ({ pos, end: pos, issues: list }));
  }
  const found: MoveTarget[] = [];
  doc.descendants((node, pos) => {
    const name = node.type.name;
    const hit =
      (kind === 'heading' && name === 'heading') ||
      (kind === 'table' && name === 'table') ||
      (kind === 'image' && IMAGE_NODES.has(name));
    if (!hit) return true;
    // 찾은 노드 안은 보지 않는다(제목·이미지 안에는 더 없고, 표 안에는 표가 없다)
    found.push({ pos, end: pos + node.nodeSize, node });
    return false;
  });
  return found;
}

/**
 * 지금 선택에서 다음(또는 이전) 자리. 지금 놓인 자리(커서가 든 제목·표, 고른 이미지)는 건너뛴다.
 *
 * @param current 바로 앞에 이 명령으로 옮겨 온 자리. 선택이 그대로면 그 자리를 기준으로 삼는다(같은 자리의 검사 문제가
 *     노드 안쪽에 커서를 둔 경우에도 다시 같은 곳으로 가지 않게)
 */
export function pickTarget(
  targets: readonly MoveTarget[],
  selection: Selection,
  direction: 'next' | 'prev',
  current: number | null,
): MoveTarget | undefined {
  const { from } = selection;
  if (direction === 'next') {
    return targets.find((target) => (current === null ? target.pos > from : target.pos > current));
  }
  return targets.findLast((target) =>
    current === null
      ? // 커서가 든 노드는 지나온 자리가 아니다: 끝이 커서 앞에 있어야 이전이다. 검사 문제는 자리만 본다
        (target.node === undefined ? target.pos : target.end) <= from &&
        !(target.node === undefined && target.pos === from)
      : target.pos < current,
  );
}

/* ---------- 찾기 ---------- */

/** 찾은 곳이 놓인 자리: 본문 글이거나, 브라우저 찾기로 찾을 수 없는 대체 텍스트 */
export type FindSource =
  | 'text'
  | 'imageAlt'
  | 'imageLong'
  | 'missingAlt'
  | 'tableTitle'
  | 'tableSummary'
  | 'videoTitle'
  | 'videoTranscript';

export interface FindMatch {
  source: FindSource;
  /** 본문 글이면 찾은 글의 앞뒤 위치. 대체 텍스트면 그 노드의 위치(`to`는 노드의 끝) */
  from: number;
  to: number;
  /** 알림과 화면에 보일 앞뒤 글(줄인 것) */
  context: string;
}

/** 앞뒤로 보일 글자 수 */
const CONTEXT = 20;

/** 대소문자를 가리지 않게 글자마다 소문자로 바꾼다. 길이가 바뀌는 글자는 그대로 두어 위치가 어긋나지 않게 한다 */
function fold(text: string): string {
  let out = '';
  for (const c of text) {
    const lower = c.toLowerCase();
    out += lower.length === c.length ? lower : c;
  }
  return out;
}

function around(text: string, index: number, length: number): string {
  const start = Math.max(0, index - CONTEXT);
  const end = Math.min(text.length, index + length + CONTEXT);
  const head = start > 0 ? '…' : '';
  const tail = end < text.length ? '…' : '';
  return `${head}${text.slice(start, end).replace(/\s+/g, ' ').trim()}${tail}`;
}

function indexesOf(text: string, query: string): number[] {
  const found: number[] = [];
  const haystack = fold(text);
  let at = haystack.indexOf(query);
  while (at >= 0) {
    found.push(at);
    at = haystack.indexOf(query, at + query.length);
  }
  return found;
}

/**
 * 본문 글과 대체 텍스트(이미지 설명·이미지 내용 글, 붙여 넣지 못한 이미지의 원래 설명, 표 제목·요약, 동영상 제목·대본)에서
 * 찾는다. 대소문자는 가리지 않는다. 결과는 문서 차례이고, 한 노드의 대체 텍스트는 노드 앞에 놓인다(표 제목은 표의 칸보다 앞).
 * 글은 글 블록 안에서만 찾는다(블록을 건너 걸친 글은 찾지 않는다).
 */
export function findMatches(doc: PMNode, query: string): FindMatch[] {
  const needle = fold(query.trim());
  if (needle === '') return [];
  const found: FindMatch[] = [];
  const attribute = (source: FindSource, value: string, pos: number, node: PMNode) => {
    for (const index of indexesOf(value, needle)) {
      found.push({
        source,
        from: pos,
        to: pos + node.nodeSize,
        context: around(value, index, needle.length),
      });
    }
  };
  doc.descendants((node, pos) => {
    const name = node.type.name;
    if (node.isTextblock) {
      // 잎 노드(줄 나눔)는 글로 이어지지 않는 한 글자로 바꿔 글의 자리와 문서의 자리를 하나씩 맞춘다
      const text = node.textBetween(0, node.content.size, undefined, '\ufffc');
      for (const index of indexesOf(text, needle)) {
        const from = pos + 1 + index;
        found.push({
          source: 'text',
          from,
          to: from + needle.length,
          context: around(text.replaceAll('\ufffc', ' '), index, needle.length),
        });
      }
      return false;
    }
    if (name === 'kaslImage') {
      const image = imageAttrs(node);
      attribute('imageAlt', image.alt, pos, node);
      attribute('imageLong', image.longDesc, pos, node);
      return false;
    }
    if (name === 'kaslMissingImage') {
      const alt: unknown = node.attrs['alt'];
      attribute('missingAlt', typeof alt === 'string' ? alt : '', pos, node);
      return false;
    }
    if (name === 'kaslVideo') {
      const video = videoAttrs(node);
      attribute('videoTitle', video.title, pos, node);
      attribute('videoTranscript', video.transcript, pos, node);
      return false;
    }
    if (name === 'table') {
      const title: unknown = node.attrs['title'];
      const summary: unknown = node.attrs['summary'];
      attribute('tableTitle', typeof title === 'string' ? title : '', pos, node);
      attribute('tableSummary', typeof summary === 'string' ? summary : '', pos, node);
    }
    return true;
  });
  return found;
}

/** 대체 텍스트에서 찾았으면 그 노드를 고른다(이미지·동영상). 표는 칸 안에 커서를 둔다 */
export function selectsNode(source: FindSource): boolean {
  return source !== 'text' && source !== 'tableTitle' && source !== 'tableSummary';
}

/**
 * 다음(이전)에 보일 찾은 곳의 번호. 지금 보이는 곳(`current`)이 있으면 그 다음이고, 없으면 커서 뒤(앞)의 첫 곳이다.
 * 끝을 넘으면 처음으로(처음을 넘으면 끝으로) 돌아가고 `wrapped`가 참이다.
 */
export function stepMatch(
  matches: readonly FindMatch[],
  current: number | null,
  cursor: number,
  direction: 'next' | 'prev',
): { index: number; wrapped: boolean } | null {
  const count = matches.length;
  if (count === 0) return null;
  if (current !== null && current < count) {
    const index = direction === 'next' ? current + 1 : current - 1;
    if (index >= count) return { index: 0, wrapped: true };
    if (index < 0) return { index: count - 1, wrapped: true };
    return { index, wrapped: false };
  }
  if (direction === 'next') {
    const index = matches.findIndex((match) => match.from >= cursor);
    return index < 0 ? { index: 0, wrapped: true } : { index, wrapped: false };
  }
  const index = matches.findLastIndex((match) => match.from < cursor);
  return index < 0 ? { index: count - 1, wrapped: true } : { index, wrapped: false };
}
