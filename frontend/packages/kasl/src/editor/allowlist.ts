/*
 * 본문 저장본의 허용 목록. 서버의 HTML 정화기가 똑같이 구현해야 하는 규칙이다.
 * 에디터가 낸 저장본이 이 목록을 벗어나지 않는지 테스트가 확인한다.
 * 화면의 보안 경계는 아니다. 최종 판단은 서버가 한다.
 */

/** BCP 47 언어 태그 (간단한 형식만) */
export const LANG_RE = /^[a-z]{2,3}(-[a-z0-9]{2,8})*$/i;
/**
 * 표 하나의 상한: 행, 열(병합을 푼 격자의 폭), 칸 수. 서버의 `HtmlCleaner.MAX_TABLE_ROWS`·`MAX_TABLE_COLUMNS`·
 * `MAX_TABLE_CELLS`와 같은 값이다. 넘으면 저장 전 검사와 서버가 모두 거부한다
 */
export const TABLE_MAX_ROWS = 200;
export const TABLE_MAX_COLUMNS = 50;
export const TABLE_MAX_CELLS = 2000;
/** `rowspan`: 1~200 (행 상한) */
const ROWSPAN_RE = /^(?:[1-9][0-9]?|1[0-9]{2}|200)$/;
/** `colspan`: 1~50 (열 상한) */
const COLSPAN_RE = /^(?:[1-9]|[1-4][0-9]|50)$/;
/**
 * 링크 주소: http(s), mailto, tel, 사이트 안 경로(`/…`. `//…`와 `/\…`는 아님), 같은 쪽의 `#…`.
 * **주소 전체**를 본다: 빈칸이나 제어 문자가 하나라도 들면 링크가 아니다. 서버(`HtmlCleaner.HREF`)와 같은 규칙이다.
 */
// eslint-disable-next-line no-control-regex -- 제어 문자를 막는 규칙이다
export const HREF_RE = /^(https?:\/\/|mailto:|tel:|\/(?![/\\])|#)[^\s\u0000-\u001f\u007f]*$/i;
/** 파일 id */
export const FILE_ID_RE = /^[A-Za-z0-9_-]{1,64}$/;
/** 동영상 출처 이름. 실제로 허용하는 출처는 서버 설정의 목록이 정한다 */
export const VIDEO_PROVIDER_RE = /^[a-z][a-z0-9]{1,31}$/;
/** 동영상 id */
export const VIDEO_ID_RE = /^[A-Za-z0-9_-]{1,64}$/;

/** 태그 → 허용하는 속성과 값의 형식. 여기에 없는 태그와 속성은 저장본에 올 수 없다 */
export const ALLOWLIST: Readonly<Record<string, Readonly<Record<string, RegExp>>>> = {
  p: { lang: LANG_RE },
  h2: { lang: LANG_RE },
  h3: { lang: LANG_RE },
  h4: { lang: LANG_RE },
  blockquote: { lang: LANG_RE },
  ul: { lang: LANG_RE },
  ol: { lang: LANG_RE, start: /^[0-9]{1,4}$/ },
  li: {},
  br: {},
  hr: {},
  strong: {},
  em: {},
  a: { href: HREF_RE, target: /^_blank$/, rel: /^noopener noreferrer$/ },
  span: {
    lang: LANG_RE,
    'data-kasl-color': /^#[0-9a-f]{6}$/,
    'data-kasl-table-title': /^$/,
    'data-kasl-table-summary': /^$/,
  },
  table: {},
  caption: {},
  tbody: {},
  tr: {},
  th: { colspan: COLSPAN_RE, rowspan: ROWSPAN_RE },
  td: { colspan: COLSPAN_RE, rowspan: ROWSPAN_RE },
  img: { 'data-kasl-file': FILE_ID_RE },
  div: {
    'data-kasl-video': VIDEO_PROVIDER_RE,
    'data-video-id': VIDEO_ID_RE,
    'data-captions': /^(true|false)$/,
    'data-title': /^[\s\S]{1,200}$/u,
    'data-sound': /^(speech|music|none)$/,
    'data-description': /^(none-needed|talking-head|in-audio|separate)$/,
    'data-described-video': VIDEO_PROVIDER_RE,
    'data-described-id': VIDEO_ID_RE,
    'data-described-captions': /^(true|false)$/,
  },
};

/** 부모가 정해진 태그 */
const PARENT: Readonly<Record<string, readonly string[]>> = {
  caption: ['table'],
  tbody: ['table'],
  tr: ['tbody'],
  th: ['tr'],
  td: ['tr'],
  li: ['ul', 'ol'],
};

/** 문단 안에만 오는 태그(글자 꾸밈)와 그것을 담을 수 있는 블록 */
const INLINE = new Set(['strong', 'em', 'a', 'br']);
const TEXT_BLOCK = new Set(['p', 'h2', 'h3', 'h4', 'caption']);
/** 블록을 담는 자리: 문서 맨 위, 인용, 목록 항목, 표의 칸 */
const BLOCK_PARENT = new Set(['body', 'blockquote', 'li', 'td', 'th']);
/** 표의 칸 안에 올 수 없는 블록. 칸 안 목록의 항목도 칸 안이다 */
const NOT_IN_CELL = new Set(['h2', 'h3', 'h4', 'blockquote', 'hr', 'div']);
const BLOCK = new Set([
  'p',
  'h2',
  'h3',
  'h4',
  'blockquote',
  'ul',
  'ol',
  'hr',
  'table',
  'img',
  'div',
]);

/**
 * 저장본이 허용 목록과 구조 규칙을 지키는지 검사한다.
 *
 * @returns 위반 목록(개발자용 짧은 글). 비어 있으면 통과
 */
export function checkAllowlist(html: string): string[] {
  const parsed = new DOMParser().parseFromString(`<body>${html}</body>`, 'text/html');
  const violations: string[] = [];
  for (const element of parsed.body.querySelectorAll('*')) {
    const tag = element.tagName.toLowerCase();
    const rules = ALLOWLIST[tag];
    if (rules === undefined) {
      violations.push(`tag <${tag}>`);
      continue;
    }
    for (const attribute of element.attributes) {
      const rule = rules[attribute.name];
      if (rule === undefined) violations.push(`attribute <${tag} ${attribute.name}>`);
      else if (!rule.test(attribute.value)) {
        violations.push(`value <${tag} ${attribute.name}="${attribute.value}">`);
      }
    }
    const parentTag = element.parentElement?.tagName.toLowerCase() ?? '';
    const parents = PARENT[tag];
    if (parents !== undefined && !parents.includes(parentTag)) {
      violations.push(`parent <${tag}> in <${parentTag}>`);
    }
    if (BLOCK.has(tag) && !BLOCK_PARENT.has(parentTag)) {
      violations.push(`parent <${tag}> in <${parentTag}>`);
    }
    if (INLINE.has(tag) && element.closest([...TEXT_BLOCK].join(',')) === null) {
      violations.push(`inline <${tag}> outside a text block`);
    }
    if (tag === 'span') {
      const isTableText =
        element.hasAttribute('data-kasl-table-title') ||
        element.hasAttribute('data-kasl-table-summary');
      if (isTableText !== (parentTag === 'caption')) violations.push('span/caption mismatch');
      if (element.attributes.length !== 1) violations.push('span needs exactly one attribute');
    }
    if (NOT_IN_CELL.has(tag) && element.closest('td, th') !== null) {
      violations.push(`<${tag}> in a table cell`);
    }
    if (tag === 'span' && element.parentElement?.tagName === 'CAPTION') {
      const label = element.textContent;
      if (label !== label.replace(/[ \t\n\r\f]+/g, ' ').replace(/^ +| +$/g, '')) {
        violations.push('table title/summary has extra whitespace');
      }
    }
    if (tag === 'table') {
      if (element.closest('td, th') !== null) violations.push('nested table');
      const titles = element.querySelectorAll(':scope > caption > [data-kasl-table-title]');
      if (titles.length !== 1 || (titles[0]?.textContent ?? '').trim() === '') {
        violations.push('table without title');
      }
      if (element.querySelector('th') === null) violations.push('table without th');
      if (element.querySelectorAll(':scope > tbody').length !== 1) {
        violations.push('table needs one tbody');
      }
    }
    if (tag === 'div') {
      const complete = ['data-kasl-video', 'data-video-id', 'data-captions'].every((name) =>
        element.hasAttribute(name),
      );
      if (!complete) violations.push('div is not a video');
      if (element.children.length > 0) violations.push('video transcript must be plain text');
    }
    if (tag === 'img' && !element.hasAttribute('data-kasl-file')) {
      violations.push('img without file id');
    }
    if (tag === 'a') {
      if (!element.hasAttribute('href')) violations.push('a without href');
      if (element.hasAttribute('target') !== element.hasAttribute('rel')) {
        violations.push('a target/rel must come together');
      }
    }
  }
  return violations;
}
