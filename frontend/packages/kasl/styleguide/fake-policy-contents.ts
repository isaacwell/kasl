/**
 * 가짜 서버의 공개 처리방침 자동 목차. 백엔드 `PolicyContents.withContents`와 같은 규칙을 글자 처리로 흉내 낸다:
 * 제목(`<h2>`, 그 아래 `<h3>`)에 `sec-` id를 붙이고 첫 제목 앞(서문 다음)에 목차(`<nav data-kasl-toc>`)를 넣는다.
 * 두 쪽이 같은 사례 표(`test/fixtures/policy-contents.json`)로 테스트한다. 규칙을 바꾸면 두 쪽을 함께 고친다.
 *
 * 흉내만 내는 것: 본문을 DOM으로 읽지 않는다. 가짜 서버의 본문은 최상위 요소가 나란한 단순한 HTML이라
 * 제목이 다른 요소 안에 든 경우(백엔드는 그 요소 앞에 넣는다)를 다루지 않는다.
 */

export const CONTENTS_ID_PREFIX = 'sec-';
export const CONTENTS_MAX_SLUG = 40;
export const CONTENTS_LABEL_ID = 'kasl-toc-label';

const HEADING = /<(h[23])((?:\s[^>]*)?)>([\s\S]*?)<\/\1>/gi;
const LEADING_NUMBER =
  /^(?:제\s*\d+\s*[조장절항]|\(\d+\)|\d+(?:\.\d+)*[.)]?|[ⅠⅡⅢⅣⅤⅥⅦⅧⅨⅩⅪⅫ]+[.)]?|[IVX]+[.)]|[①-⑳]|[가-하][.)])\s*/u;

const ENTITIES: Record<string, string> = {
  amp: '&',
  lt: '<',
  gt: '>',
  quot: '"',
  '#39': "'",
  nbsp: ' ',
};

const textOf = (html: string): string =>
  html
    .replace(/<[^>]*>/g, '')
    .replace(/&(amp|lt|gt|quot|#39|nbsp);/g, (_, name: string) => ENTITIES[name] ?? '')
    .replace(/[\s\u00a0]+/g, ' ')
    .trim();

const escape = (text: string): string =>
  text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');

/** 제목의 글자로 만든 id(겹침 처리 전). 백엔드 `PolicyContents.idOf`와 같다 */
export function contentsIdOf(heading: string, order: number): string {
  const text = heading.replace(/[\s\u00a0]+/g, ' ').trim();
  const slug = text
    .replace(LEADING_NUMBER, '')
    .toLowerCase()
    .replace(/[^\p{L}\p{N}]+/gu, '-')
    .replace(/^-+|-+$/g, '');
  const cut = Array.from(slug)
    .slice(0, CONTENTS_MAX_SLUG)
    .join('')
    .replace(/^-+|-+$/g, '');
  return CONTENTS_ID_PREFIX + (cut === '' ? String(order) : cut);
}

/** 출력본에 제목 id와 목차를 넣는다. 목차에 넣을 제목이 둘보다 적으면 그대로 돌려준다 */
export function withContents(html: string, label: string): string {
  const found = [...html.matchAll(HEADING)].filter((match) => textOf(match[3] ?? '') !== '');
  if (found.length < 2) return html;
  const used = new Set<string>([CONTENTS_LABEL_ID]);
  let list = '<ol>';
  let openTop = false;
  let openSub = false;
  const ids = new Map<number, string>();
  let order = 0;
  for (const match of found) {
    order++;
    const text = textOf(match[3] ?? '');
    const base = contentsIdOf(text, order);
    let id = base;
    for (let suffix = 2; used.has(id); suffix++) id = `${base}-${suffix}`;
    used.add(id);
    ids.set(match.index, id);
    const item = `<li><a href="#${escape(id)}">${escape(text)}</a>`;
    const sub = match[1]?.toLowerCase() === 'h3';
    if (sub && openTop) {
      list += openSub ? `</li>${item}` : `<ol>${item}`;
      openSub = true;
      continue;
    }
    if (openSub) list += '</li></ol>';
    openSub = false;
    if (openTop) list += '</li>';
    list += item;
    openTop = !sub;
    if (sub) list += '</li>';
  }
  if (openSub) list += '</li></ol>';
  if (openTop) list += '</li>';
  list += '</ol>';
  const nav =
    `<nav data-kasl-toc="" aria-labelledby="${CONTENTS_LABEL_ID}"><details open>` +
    `<summary id="${CONTENTS_LABEL_ID}">${escape(label)}</summary>${list}</details></nav>`;
  const first = found[0]?.index ?? 0;
  const withIds = html.replace(
    HEADING,
    (whole: string, tag: string, attrs: string, inner: string, offset: number) => {
      const id = ids.get(offset);
      return id === undefined ? whole : `<${tag} id="${escape(id)}"${attrs}>${inner}</${tag}>`;
    },
  );
  // 첫 제목의 자리는 id를 붙이기 전의 위치다: 그 앞은 바뀌지 않았다
  return withIds.slice(0, first) + nav + withIds.slice(first);
}
