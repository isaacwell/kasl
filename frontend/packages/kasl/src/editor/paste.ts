// 붙여넣기 정리. 한글(HWP)·워드·엑셀·구글 문서·웹 페이지에서 복사한 text/html을
// 스키마가 읽기 전에 DOM으로 고쳐 구조(목록, 제목, 표)를 살리고, 버린 것·넘긴 것을 세어 돌려준다.
// 보안 경계는 아니다(그 일은 스키마와 서버 정화가 한다). 여기서는 "깨지지 않게"와 "알려 주기"만 맡는다.

import { type KaslEditorMessageKey } from './messages/index.ts';
import { TABLE_MAX_COLUMNS, TABLE_MAX_ROWS } from './allowlist.ts';
import { headingName } from './block-type.ts';
import {
  DEFAULT_CONTENT_BACKGROUND,
  TEXT_CONTRAST,
  contrast,
  parseHex,
  toHex as rgbToHex,
} from './contrast.ts';
import type { Translate } from './i18n.ts';

export type PasteSource =
  'word' | 'word-online' | 'excel' | 'hwp' | 'gdocs' | 'gsheets' | 'web' | 'plain' | 'internal';

export interface PasteReport {
  source: PasteSource;
  /** 정리 뒤 남은 본문 글자 수(공백 제외) */
  textLength: number;
  listsRebuilt: number;
  listsTypeUnknown: number;
  /** 번호 모양이 1, 2, 3이 아니던 목록(가나다, ①, a. 등). 저장 형식에 번호 모양이 없어 1, 2, 3이 된다 */
  listsRenumbered: number;
  headingMap: Record<string, number>;
  headingsMerged: boolean;
  fakeHeadings: number;
  tables: number;
  tablesNeedTitle: number;
  captionsAdopted: number;
  headerRowsSet: number;
  nestedTablesFlattened: number;
  singleCellTablesUnwrapped: number;
  tsvTables: number;
  imagesDropped: number;
  /** 이 사이트의 다른 글에서 온 이미지(파일 id를 읽을 수 있는 것). 서버가 이 글의 사본으로 만든다 */
  imagesToCopy: number;
  /** 이미지를 받지 않는 본문이라 뺀 이미지(자리 표시도 남기지 않는다) */
  imagesOmitted: number;
  colorsKept: number;
  colorsDropped: number;
  linksUnwrapped: number;
  supSub: number;
  emptyBlocksRemoved: number;
}

export function emptyReport(source: PasteSource): PasteReport {
  return {
    source,
    textLength: 0,
    listsRebuilt: 0,
    listsTypeUnknown: 0,
    listsRenumbered: 0,
    headingMap: {},
    headingsMerged: false,
    fakeHeadings: 0,
    tables: 0,
    tablesNeedTitle: 0,
    captionsAdopted: 0,
    headerRowsSet: 0,
    nestedTablesFlattened: 0,
    singleCellTablesUnwrapped: 0,
    tsvTables: 0,
    imagesDropped: 0,
    imagesToCopy: 0,
    imagesOmitted: 0,
    colorsKept: 0,
    colorsDropped: 0,
    linksUnwrapped: 0,
    supSub: 0,
    emptyBlocksRemoved: 0,
  };
}

const SOURCE_KEY = {
  word: 'kasl.editor.paste.source.word',
  'word-online': 'kasl.editor.paste.source.wordOnline',
  excel: 'kasl.editor.paste.source.excel',
  hwp: 'kasl.editor.paste.source.hwp',
  gdocs: 'kasl.editor.paste.source.gdocs',
  gsheets: 'kasl.editor.paste.source.gsheets',
} as const satisfies Partial<Record<PasteSource, KaslEditorMessageKey>>;

/**
 * 붙여넣기 결과를 알리는 문장들. `aria-live`로 한 번에 읽고 화면의 "마지막 붙여넣기 결과"에도 남긴다.
 * 첫 문장은 항상 "붙여 넣었습니다"이고, 나머지는 넣지 못한 것과 더 채워야 할 것이다.
 */
export function describeReport(report: PasteReport, t: Translate): string[] {
  const sourceKey = (
    SOURCE_KEY as Partial<Record<PasteSource, (typeof SOURCE_KEY)[keyof typeof SOURCE_KEY]>>
  )[report.source];
  const out = [
    sourceKey === undefined
      ? t('kasl.editor.paste.done')
      : t('kasl.editor.paste.doneFrom', { source: t(sourceKey) }),
  ];
  const count = (key: CountKey, value: number) => {
    if (value > 0) out.push(t(key, { count: value }));
  };
  count('kasl.editor.paste.tsvTables', report.tsvTables);
  count('kasl.editor.paste.tablesNeedTitle', report.tablesNeedTitle);
  count('kasl.editor.paste.captionsAdopted', report.captionsAdopted);
  count('kasl.editor.paste.headerRowsSet', report.headerRowsSet);
  count('kasl.editor.paste.nestedTables', report.nestedTablesFlattened);
  count('kasl.editor.paste.singleCellTables', report.singleCellTablesUnwrapped);
  count('kasl.editor.paste.imagesToCopy', report.imagesToCopy);
  count('kasl.editor.paste.imagesDropped', report.imagesDropped);
  count('kasl.editor.paste.imagesOmitted', report.imagesOmitted);
  count('kasl.editor.paste.colorsDropped', report.colorsDropped);
  const moved = Object.entries(report.headingMap).filter(([from, to]) => Number(from) !== to);
  if (moved.length > 0) {
    const list = moved
      .map(([from, to]) => t('kasl.editor.paste.headingMove', { from, to: headingName(to, t) }))
      .join(', ');
    out.push(
      t('kasl.editor.paste.headingsMapped', { list }) +
        (report.headingsMerged ? ` ${t('kasl.editor.paste.headingsMerged')}` : ''),
    );
  }
  count('kasl.editor.paste.fakeHeadings', report.fakeHeadings);
  count('kasl.editor.paste.listsTypeUnknown', report.listsTypeUnknown);
  count('kasl.editor.paste.listsRenumbered', report.listsRenumbered);
  count('kasl.editor.paste.linksUnwrapped', report.linksUnwrapped);
  count('kasl.editor.paste.supSub', report.supSub);
  return out;
}

type CountKey =
  | 'kasl.editor.paste.tsvTables'
  | 'kasl.editor.paste.tablesNeedTitle'
  | 'kasl.editor.paste.captionsAdopted'
  | 'kasl.editor.paste.headerRowsSet'
  | 'kasl.editor.paste.nestedTables'
  | 'kasl.editor.paste.singleCellTables'
  | 'kasl.editor.paste.imagesDropped'
  | 'kasl.editor.paste.imagesToCopy'
  | 'kasl.editor.paste.imagesOmitted'
  | 'kasl.editor.paste.colorsDropped'
  | 'kasl.editor.paste.fakeHeadings'
  | 'kasl.editor.paste.listsTypeUnknown'
  | 'kasl.editor.paste.listsRenumbered'
  | 'kasl.editor.paste.linksUnwrapped'
  | 'kasl.editor.paste.supSub';

/* ---------- 출처 판별 ---------- */

export function detectSource(html: string): PasteSource {
  if (/data-pm-slice/.test(html)) return 'internal';
  if (/google-sheets-html-origin/i.test(html)) return 'gsheets';
  if (/docs-internal-guid/i.test(html)) return 'gdocs';
  if (/hwp_editor_board_content|\[data-hwpjson\]|Hancom|content=["']?(Hwp|HWP)/.test(html))
    return 'hwp';
  if (
    /urn:schemas-microsoft-com:office:excel|content=["']?Microsoft Excel|content=["']?Excel\.Sheet/i.test(
      html,
    )
  )
    return 'excel';
  if (
    /urn:schemas-microsoft-com:office:word|content=["']?Microsoft Word|class=["']?Mso/i.test(html)
  )
    return 'word';
  if (/class="[^"]*\b(OutlineElement|TextRun|ListContainerWrapper)\b/.test(html))
    return 'word-online';
  // 한글은 머리 정보 없이 조각만 올 수도 있다: mso- 스타일 + 숫자 class(스타일 번호) 문단
  if (
    /mso-pagination|mso-fareast-font-family/.test(html) &&
    /<p\s+class=["']?\d+["' >]/i.test(html)
  )
    return 'hwp';
  if (/\bmso-[a-z-]+\s*:/.test(html)) return 'word';
  return 'web';
}

const OFFICE: PasteSource[] = ['word', 'word-online', 'excel', 'hwp'];

/* ---------- 작은 도구 ---------- */

const NBSP = /\u00a0/g;
const ZERO_WIDTH = /[\u200b\ufeff\u2060]/g;
const BLOCK = new Set([
  'P',
  'DIV',
  'LI',
  'TD',
  'TH',
  'H1',
  'H2',
  'H3',
  'H4',
  'H5',
  'H6',
  'BLOCKQUOTE',
  'BODY',
  'UL',
  'OL',
  'TABLE',
  'TR',
  'TBODY',
  'CAPTION',
  'PRE',
  'SECTION',
  'ARTICLE',
]);
const KEEP_IF_EMPTY = 'img, table, hr, [data-kasl-video]';

const isBlank = (s: string | null) => !(s ?? '').replace(NBSP, ' ').replace(ZERO_WIDTH, '').trim();
const styleText = (el: Element) => el.getAttribute('style') ?? '';

function unwrap(el: Element) {
  el.replaceWith(...Array.from(el.childNodes));
}

function rename(el: Element, tag: string): HTMLElement {
  const next = el.ownerDocument.createElement(tag);
  for (const a of Array.from(el.attributes)) next.setAttribute(a.name, a.value);
  next.append(...Array.from(el.childNodes));
  el.replaceWith(next);
  return next;
}

const hasBlockChild = (el: Element) =>
  Array.from(el.querySelectorAll('*')).some((c) => BLOCK.has(c.tagName));

/** el의 자식을 새 인라인 요소로 감싼다. 블록이 들어 있으면(다시 읽을 때 구조가 깨지므로) 하지 않는다. */
function wrapChildren(el: Element, tag: string, attrs: Record<string, string> = {}): boolean {
  if (['TABLE', 'TBODY', 'THEAD', 'TR', 'UL', 'OL'].includes(el.tagName) || hasBlockChild(el))
    return false;
  const w = el.ownerDocument.createElement(tag);
  for (const [k, v] of Object.entries(attrs)) w.setAttribute(k, v);
  w.append(...Array.from(el.childNodes));
  el.append(w);
  return true;
}

/* ---------- 색 ---------- */

const AUTO_COLOR =
  /^(|auto|inherit|initial|unset|currentcolor|transparent|windowtext|canvastext|black)$/i;
let colorCtx: CanvasRenderingContext2D | null | undefined;
const BLACK = rgbToHex([0, 0, 0]);

/** CSS 색 값을 #rrggbb로. 자동·투명·반투명이면 null. */
export function toHex(value: string | null | undefined): string | null {
  const v = (value ?? '').trim().toLowerCase();
  if (AUTO_COLOR.test(v)) return null;
  let m = v.match(/^#([0-9a-f]{3})$/);
  if (m) return '#' + (m[1] ?? '').replace(/./g, (c) => c + c);
  if (/^#[0-9a-f]{6}$/.test(v)) return v;
  m = v.match(/^rgba?\(\s*(\d+)[\s,]+(\d+)[\s,]+(\d+)(?:[\s,/]+([\d.]+%?))?\s*\)$/);
  if (m) {
    if (m[4] !== undefined && parseFloat(m[4]) < (m[4].endsWith('%') ? 100 : 1)) return null;
    return rgbToHex([m[1], m[2], m[3]].map((n) => Math.min(255, Number(n))));
  }
  // 색 이름(red, navy …)은 캔버스가 #rrggbb로 바꿔 준다. 모르는 값이면 기본값(#000000)이 그대로 남는다.
  if (colorCtx === undefined) colorCtx = document.createElement('canvas').getContext('2d');
  if (!colorCtx || !/^[a-z]+$/.test(v)) return null;
  colorCtx.fillStyle = BLACK;
  colorCtx.fillStyle = v;
  const out = colorCtx.fillStyle;
  return /^#[0-9a-f]{6}$/.test(out) && out !== BLACK ? out : null;
}

function fixColors(body: HTMLElement, report: PasteReport, background: string) {
  for (const el of Array.from(body.querySelectorAll<HTMLElement>('[style], font[color]'))) {
    const hex = toHex(el.style.color || (el.tagName === 'FONT' ? el.getAttribute('color') : ''));
    if (!hex) continue;
    // 검정과 회색 계열(채널 차 24 이하: #212529, #333, #666 …)은 본문 기본색으로 보고 조용히 버린다.
    // 웹 페이지를 복사하면 모든 요소에 계산된 본문 색이 붙어 온다.
    const rgb = parseHex(hex);
    if (Math.max(...rgb) - Math.min(...rgb) <= 24) continue;
    // 링크 색과 제목 색(워드 테마 색)은 꾸밈이므로 버린다
    if (el.closest('a, h1, h2, h3, h4, h5, h6') || el.querySelector('a')) continue;
    if (contrast(hex, background) >= TEXT_CONTRAST) {
      if (wrapChildren(el, 'span', { 'data-kasl-color': hex }))
        el.setAttribute('data-x-color', 'kept:' + hex);
    } else el.setAttribute('data-x-color', 'dropped:' + hex);
  }
  // "몇 곳"으로 센다. 한글·워드는 한 구절을 여러 span으로 쪼개므로 span 수를 세면 부풀려진다.
  const walker = body.ownerDocument.createTreeWalker(body, NodeFilter.SHOW_TEXT);
  let prev = '';
  for (let n = walker.nextNode(); n; n = walker.nextNode()) {
    if (isBlank(n.nodeValue)) continue;
    const cur = n.parentElement?.closest('[data-x-color]')?.getAttribute('data-x-color') ?? '';
    if (cur && cur !== prev) {
      if (cur.startsWith('kept:')) report.colorsKept++;
      else report.colorsDropped++;
    }
    prev = cur;
  }
}

/* ---------- 굵게·기울임(스타일로만 표현된 것), 첨자 ---------- */

const INLINE_STYLED = 'span, font, a, p, li, td, th, div';

function fixInlineStyles(body: HTMLElement, report: PasteReport) {
  // 구글 문서의 <b style="font-weight:normal" id="docs-internal-guid-…"> 감싸개 등
  for (const el of Array.from(body.querySelectorAll<HTMLElement>('b, strong')))
    if (/^(normal|400)$/.test(el.style.fontWeight)) unwrap(el);
  for (const el of Array.from(body.querySelectorAll<HTMLElement>('i, em')))
    if (el.style.fontStyle === 'normal') unwrap(el);
  for (const el of Array.from(body.querySelectorAll<HTMLElement>(INLINE_STYLED))) {
    const w = el.style.fontWeight;
    if (/^(bold|bolder)$/.test(w) || Number(w) >= 600) wrapChildren(el, 'strong');
    if (/^(italic|oblique)/.test(el.style.fontStyle)) wrapChildren(el, 'em');
    if (/^(super|sub)$/.test(el.style.verticalAlign) && !isBlank(el.textContent)) report.supSub++;
  }
  for (const el of Array.from(body.querySelectorAll('sup, sub')))
    if (!isBlank(el.textContent)) report.supSub++;
}

/* ---------- 목록 ---------- */

interface ListItem {
  level: number;
  /** true 번호, false 글머리, null 모름 */
  ordered: boolean | null;
  start: number | null;
  /** 번호 모양이 1, 2, 3이 아니다 */
  otherNumbering: boolean;
  /** li에 넣을 내용. wrap이면 <p>로 감싼다 */
  content: Node[];
  wrap: boolean;
}

/** 1, 2, 3이 아닌 번호 모양의 CSS 값 */
const OTHER_NUMBERING =
  /\b(?:(?:lower|upper)-(?:alpha|latin|roman|greek)|hangul|korean-|cjk-|decimal-leading-zero)/i;

const ORDERED_MARKER =
  /^(\(?\d+[.)]?|\(?[a-zA-Z][.)]|\(?[ivxlcIVXLC]+[.)]|\(?[가-힣][.)]|[①-⑳⑴-⒇㈀-㈛㉠-㉻])$/;

/** 목록 태그가 정한 번호 모양이 1, 2, 3이 아닌지. 구글 문서처럼 항목(`li`)에 적은 것도 본다 */
function hasOtherNumbering(list: Element): boolean {
  if (/^[aAiI]$/.test(list.getAttribute('type') ?? '')) return true;
  return [list, list.querySelector(':scope > li')].some((el) => {
    const shape = /list-style(?:-type)?\s*:\s*([^;]+)/i.exec(el === null ? '' : styleText(el))?.[1];
    return shape !== undefined && OTHER_NUMBERING.test(shape);
  });
}

/** 납작한 항목 목록(단계 번호만 가진)을 중첩된 ul/ol로 만든다. */
function buildLists(doc: Document, items: ListItem[], report: PasteReport): HTMLElement[] {
  const roots: HTMLElement[] = [];
  const stack: {
    level: number;
    ordered: boolean | null;
    list: HTMLElement;
    lastLi: HTMLElement | null;
  }[] = [];
  for (const item of items) {
    while ((stack.at(-1)?.level ?? 0) > item.level) stack.pop();
    let top = stack.at(-1);
    if (top && top.level === item.level && top.ordered !== item.ordered) {
      stack.pop(); // 같은 단계에서 글머리 ↔ 번호가 바뀌면 새 목록
      top = stack.at(-1);
    }
    if (!top || top.level < item.level) {
      const list = doc.createElement(item.ordered ? 'ol' : 'ul');
      if (item.ordered && item.start && item.start > 1)
        list.setAttribute('start', String(item.start));
      if (top?.lastLi) top.lastLi.append(list);
      else roots.push(list);
      if (item.ordered && item.otherNumbering) report.listsRenumbered++;
      top = { level: item.level, ordered: item.ordered, list, lastLi: null };
      stack.push(top);
      if (stack.length === 1) {
        report.listsRebuilt++;
        if (item.ordered === null) report.listsTypeUnknown++;
      }
    }
    const li = doc.createElement('li');
    if (item.wrap) {
      const p = doc.createElement('p');
      p.append(...item.content);
      li.append(p);
    } else li.append(...item.content);
    top.list.append(li);
    top.lastLi = li;
  }
  return roots;
}

/** 워드가 <style>에 적는 목록 정의: @list l0:level1 { mso-level-number-format:bullet; … } */
function parseListDefs(raw: string): Map<string, { ordered: boolean; otherNumbering: boolean }> {
  const defs = new Map<string, { ordered: boolean; otherNumbering: boolean }>();
  for (const m of raw.matchAll(/@list\s+(l\d+:level\d+)\s*\{([^}]*)\}/g)) {
    // 1, 2, 3은 모양을 적지 않거나 decimal로 적는다
    const shape = /mso-level-number-format\s*:\s*([\w-]+)/i.exec(m[2] ?? '')?.[1] ?? 'decimal';
    const ordered = !/^(bullet|image)$/i.test(shape);
    defs.set(m[1] ?? '', {
      ordered,
      otherNumbering: ordered && !/^(decimal|arabic)$/i.test(shape),
    });
  }
  return defs;
}

const MSO_LIST = /mso-list:\s*l(\d+)\s+level(\d+)/i;

/**
 * 워드·한글: 목록이 "문단 + mso-list 스타일"로 온다. 연달아 있는 것끼리 묶어 진짜 목록으로 바꾼다.
 * 한글(2024)은 글머리표의 하위 항목을 단계가 아니라 왼쪽 여백으로 들여쓴다(`level1`인 채 `margin-left`만 크다).
 * 그래서 한글에서는 한 목록 안의 왼쪽 여백 크기 순서도 단계로 본다(둘 중 깊은 쪽).
 */
function fixMsoLists(body: HTMLElement, raw: string, report: PasteReport) {
  const defs = parseListDefs(raw);
  const stripMarker = (el: Element): string | null => {
    const marker = Array.from(el.querySelectorAll('[style]')).find((s) =>
      /mso-list:\s*ignore/i.test(styleText(s)),
    );
    if (!marker) return null;
    const text = marker.textContent.replace(NBSP, ' ').trim();
    let wrapper: Element = marker; // 기호만 든 바깥 span(글꼴 Symbol)까지 지운다
    while (
      wrapper.parentElement &&
      wrapper.parentElement !== el &&
      isBlank(wrapper.parentElement.textContent.replace(marker.textContent, ''))
    )
      wrapper = wrapper.parentElement;
    wrapper.remove();
    return text;
  };
  const isItem = (n: Element | null): n is HTMLElement =>
    !!n && n.tagName === 'P' && MSO_LIST.test(styleText(n));
  // 항목 사이에 낀 빈 문단(빈 줄)은 목록을 끊지 않게 건너뛰며 지운다
  const nextItem = (n: Element): Element | null => {
    let next = n.nextElementSibling;
    while (
      next &&
      next.tagName === 'P' &&
      !isItem(next) &&
      isBlank(next.textContent) &&
      !next.querySelector('img') &&
      isItem(next.nextElementSibling)
    ) {
      const blank = next;
      next = next.nextElementSibling;
      blank.remove();
    }
    return next;
  };

  for (const first of Array.from(body.querySelectorAll('p'))) {
    if (!first.isConnected || !isItem(first)) continue;
    const run: HTMLElement[] = [];
    for (let n: Element | null = first; isItem(n); n = nextItem(n)) run.push(n);
    const indent = (el: HTMLElement) => (report.source === 'hwp' ? toPt(el.style.marginLeft) : 0);
    const indents = [...new Set(run.map(indent))].sort((a, b) => a - b);
    const items = run.map((el): ListItem => {
      const [, id, level] = MSO_LIST.exec(styleText(el)) ?? [];
      const marker = stripMarker(el);
      const def = defs.get(`l${id}:level${level}`);
      const ordered =
        def?.ordered ?? (marker === null || marker === '' ? null : ORDERED_MARKER.test(marker));
      const num = marker ? parseInt(marker.replace(/^\(/, ''), 10) : NaN;
      return {
        level: Math.max(Number(level), indents.indexOf(indent(el)) + 1),
        ordered,
        start: Number.isFinite(num) ? num : null,
        otherNumbering: marker ? !/\d/.test(marker) : def?.otherNumbering === true,
        content: Array.from(el.childNodes),
        wrap: true,
      };
    });
    first.before(...buildLists(body.ownerDocument, items, report));
    run.forEach((el) => {
      el.remove();
    });
  }
  // 번호 붙은 제목(<h1 style="mso-list:…">)은 목록으로 만들지 않는다. 번호는 글자로 남긴다.
  for (const h of Array.from(body.querySelectorAll('h1, h2, h3, h4, h5, h6'))) {
    const marker = Array.from(h.querySelectorAll('[style]')).find((s) =>
      /mso-list:\s*ignore/i.test(styleText(s)),
    );
    if (marker) marker.textContent = marker.textContent.replace(NBSP, ' ').trim() + ' ';
  }
}

/** 워드(웹): 항목마다 <div class="ListContainerWrapper"><ul><li data-aria-level="2">로 따로 온다. */
function fixWordOnlineLists(body: HTMLElement, report: PasteReport) {
  const isWrap = (n: Element | null): n is HTMLElement =>
    !!n && /\bListContainerWrapper\b/.test(n.className);
  for (const first of Array.from(body.querySelectorAll('div'))) {
    if (!first.isConnected || !isWrap(first) || isWrap(first.previousElementSibling)) continue;
    const run: HTMLElement[] = [];
    for (let n: Element | null = first; isWrap(n); n = n.nextElementSibling) run.push(n);
    const items: ListItem[] = [];
    for (const wrap of run)
      for (const li of Array.from(wrap.querySelectorAll('li'))) {
        const list = li.parentElement;
        if (list === null) continue;
        items.push({
          level: Number(li.getAttribute('data-aria-level')) || 1,
          ordered: list.tagName === 'OL',
          start: Number(list.getAttribute('start')) || null,
          otherNumbering: hasOtherNumbering(list),
          content: Array.from(li.childNodes),
          wrap: false,
        });
      }
    first.before(...buildLists(body.ownerDocument, items, report));
    run.forEach((el) => {
      el.remove();
    });
  }
}

/** 구글 문서: 하위 목록이 <li> 안이 아니라 <ul>의 직접 자식으로 온다. 앞 항목 안으로 옮긴다. */
function fixNestedLists(body: HTMLElement, report: PasteReport) {
  // 앞에서 만든 목록에는 모양이 적혀 있지 않아 두 번 세지 않는다
  report.listsRenumbered += Array.from(body.querySelectorAll('ol')).filter(
    hasOtherNumbering,
  ).length;
  for (const list of Array.from(body.querySelectorAll('ul > ul, ul > ol, ol > ul, ol > ol'))) {
    const prev = list.previousElementSibling;
    if (prev?.tagName === 'LI') prev.append(list);
    else {
      const li = body.ownerDocument.createElement('li');
      list.before(li);
      li.append(list);
    }
  }
}

/* ---------- 제목 ---------- */

function fixHeadings(body: HTMLElement, report: PasteReport) {
  // 워드(웹)는 제목을 <p role="heading" aria-level="1">로 낸다
  for (const el of Array.from(body.querySelectorAll('[role="heading"][aria-level]'))) {
    const level = Math.min(6, Math.max(1, Number(el.getAttribute('aria-level')) || 2));
    if (!/^H[1-6]$/.test(el.tagName)) rename(el, `h${level}`);
  }
  // 표 셀 안의 제목은 스키마가 받지 않는다. 굵은 문단으로 둔다.
  for (const h of Array.from(body.querySelectorAll('td, th')).flatMap((c) =>
    Array.from(c.querySelectorAll('h1, h2, h3, h4, h5, h6')),
  )) {
    if (!h.isConnected) continue;
    wrapChildren(h, 'strong');
    rename(h, 'p');
  }
  const heads = Array.from(body.querySelectorAll('h1, h2, h3, h4, h5, h6')).filter(
    (h) => !isBlank(h.textContent),
  );
  const levels = [...new Set(heads.map((h) => Number(h.tagName[1])))].sort();
  const lowest = levels[0];
  const highest = levels.at(-1);
  if (lowest === undefined || highest === undefined || (lowest >= 2 && highest <= 4)) return;
  const map = new Map<number, number>();
  const shift = 2 - lowest;
  if (shift > 0 && highest + shift <= 4) levels.forEach((l) => map.set(l, l + shift));
  else
    levels.forEach((l, i) => {
      map.set(l, Math.min(4, 2 + i)); // 순서만 지켜 2, 3, 4로. 네 단계 이상이면 아래 단계는 4로 합쳐진다.
      if (i > 2) report.headingsMerged = true;
    });
  for (const h of heads) rename(h, `h${map.get(Number(h.tagName[1])) ?? 2}`);
  map.forEach((to, from) => (report.headingMap[String(from)] = to));
}

const toPt = (size: string) =>
  size.endsWith('px') ? parseFloat(size) * 0.75 : size.endsWith('pt') ? parseFloat(size) : 0;

/** 제목 스타일을 쓰지 않고 굵고 큰 글자로만 만든 "제목 같은 문단"을 센다. 승격하지는 않는다. */
function countFakeHeadings(body: HTMLElement, report: PasteReport) {
  for (const p of Array.from(body.querySelectorAll<HTMLElement>('p'))) {
    if (p.closest('td, th, li') || MSO_LIST.test(styleText(p))) continue;
    const text = p.textContent.replace(NBSP, ' ').trim();
    if (!text || text.length > 80) continue;
    if (/\bMso(Title|Subtitle)\b/.test(p.className)) {
      report.fakeHeadings++;
      continue;
    }
    const styled = [p, ...Array.from(p.querySelectorAll<HTMLElement>('*'))];
    if (Math.max(...styled.map((el) => toPt(el.style.fontSize))) < 14) continue;
    const isBold = (el: HTMLElement | null): boolean =>
      !!el &&
      p.contains(el) &&
      (/^(B|STRONG)$/.test(el.tagName) ||
        /^(bold|bolder|[6-9]00)$/.test(el.style.fontWeight) ||
        isBold(el.parentElement));
    const walker = p.ownerDocument.createTreeWalker(p, NodeFilter.SHOW_TEXT);
    let allBold = true;
    for (let n = walker.nextNode(); n && allBold; n = walker.nextNode())
      if (!isBlank(n.nodeValue) && !isBold(n.parentElement)) allBold = false;
    if (allBold) report.fakeHeadings++;
  }
}

/* ---------- 이미지 ---------- */

/**
 * 한글이 개체마다 저절로 넣는 설명("사각형입니다.", "그림입니다. 원본 그림의 이름: …"). 그림을 설명하지 않고
 * 원본 파일 이름이 들어 있기도 하므로 대체 텍스트로 가져오지 않는다.
 */
const HWP_DEFAULT_ALT =
  /^(그림|사각형|타원|직선|선|호|다각형|곡선|글상자|묶음 개체|그리기 개체|수식|차트|표|OLE 개체)입니다\./;

/** 자리 표시가 서버에 사본을 요청할 원본 파일 id를 싣는 속성. 이 에디터가 붙인 것만 믿는다 */
export const COPY_FROM_ATTRIBUTE = 'data-kasl-copy-from';

// 이 사이트의 media 주소: yyyy/mm/{파일 id(uuid)}/{image.jpg | 480.jpg …} (`StorageKeys`)
const MEDIA_PATH =
  /\/\d{4}\/\d{2}\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\/[a-z0-9][a-z0-9._-]*\.(?:jpe?g|png)(?:[?#].*)?$/i;

/**
 * 이미지 주소가 media 주소 모양이면 그 파일 id를 돌려준다. 힌트일 뿐이다: 다른 사이트의 주소여도 모양은 같고,
 * 복사해도 되는지는 서버가 정한다(없는 파일·볼 수 없는 파일은 거부된다).
 */
export function mediaFileIdOf(src: string | null): string | null {
  if (src === null) return null;
  const match = MEDIA_PATH.exec(src.trim());
  return match?.[1]?.toLowerCase() ?? null;
}

function placeholder(doc: Document, alt: string, copyFrom: string | null = null): HTMLElement {
  const img = doc.createElement('img'); // <p> 안에 있어도 다시 읽을 때 문단이 깨지지 않게 img로 표시한다
  img.setAttribute('data-kasl-missing-image', '');
  if (copyFrom !== null) img.setAttribute(COPY_FROM_ATTRIBUTE, copyFrom);
  const text = alt.trim();
  if (text && !HWP_DEFAULT_ALT.test(text)) img.setAttribute('alt', text.slice(0, 200));
  return img;
}

/** el을 감싼 문단·제목(block)을 el 앞뒤로 나누고 el을 그 사이로 꺼낸다(빈 쪽은 뒤에서 지워진다). */
function moveOutOf(block: Element, el: Element) {
  const range = block.ownerDocument.createRange();
  range.setStartAfter(el);
  range.setEndAfter(block.lastChild ?? el);
  const tail = block.cloneNode(false) as Element;
  tail.append(range.extractContents());
  block.after(el, tail);
}

/**
 * 한글·워드는 표를 문단 안에 넣어 보낸다(`<p><table>`). 문서 머리에 DOCTYPE이 없어 파서가 그대로 두므로,
 * 에디터가 읽으면 표 앞에 빈 문단이 생긴다. 표를 문단 밖으로 꺼낸다.
 */
function liftTables(body: HTMLElement) {
  for (const table of Array.from(body.querySelectorAll('table'))) {
    const block = table.parentElement?.closest('p, h1, h2, h3, h4, h5, h6, td, th');
    if (block && !/^T[DH]$/.test(block.tagName)) moveOutOf(block, table);
  }
}

function fixImages(body: HTMLElement, report: PasteReport, images: boolean) {
  const doc = body.ownerDocument;
  for (const img of Array.from(body.querySelectorAll('picture, img'))) {
    if (!img.isConnected) continue; // <picture> 안의 <img>는 <picture>와 함께 이미 바뀌었다
    if (!images) {
      img.remove();
      report.imagesOmitted++;
      continue;
    }
    const alt = img.getAttribute('alt') ?? img.querySelector('img')?.getAttribute('alt') ?? '';
    // 이 사이트의 글(공개 화면)에서 복사한 이미지는 서버가 이 글의 사본으로 만든다
    const copyFrom = mediaFileIdOf(
      img.getAttribute('src') ?? img.querySelector('img')?.getAttribute('src') ?? null,
    );
    img.replaceWith(placeholder(doc, alt, copyFrom));
    if (copyFrom === null) report.imagesDropped++;
    else report.imagesToCopy++;
  }
  // 한글·워드는 그림을 조건부 주석 안의 VML로도 싣는다(<!--[if gte vml 1]>…<v:imagedata src="file:///…">).
  // 바로 뒤에 <img>가 따로 없으면(한글에서 보인 모양) 주석 자리에 표시를 남긴다.
  const walker = doc.createTreeWalker(body, NodeFilter.SHOW_COMMENT);
  const vml: Comment[] = [];
  for (let n = walker.nextNode(); n; n = walker.nextNode())
    if (/v:imagedata/i.test(n.nodeValue ?? '')) vml.push(n as Comment);
  // 이미지를 받지 않으면 주석은 뒤에서 지워진다. 같은 그림의 <img>가 따로 있었으면 위에서 셌다
  if (!images) {
    if (report.imagesOmitted === 0) report.imagesOmitted = vml.length;
    return;
  }
  for (const c of vml) {
    let next: Node | null = c.nextSibling;
    while (next && (next.nodeType === 8 || (next.nodeType === 3 && isBlank(next.nodeValue))))
      next = next.nextSibling;
    if (
      next instanceof Element &&
      (next.matches('[data-kasl-missing-image]') || next.querySelector('[data-kasl-missing-image]'))
    )
      continue;
    const title = (c.nodeValue ?? '').match(/o:title="([^"]*)"/)?.[1] ?? '';
    c.replaceWith(placeholder(doc, /^EMB[0-9a-f]+$/i.test(title) ? '' : title));
    report.imagesDropped++;
  }
  // 자리 표시는 블록 노드다. 문단·제목 안에 두면 파서가 문단을 쪼개면서 빈 문단을 남기므로
  // 여기서 직접 문단을 둘로 나누고 그 사이에 둔다(빈 쪽은 뒤에서 지워진다).
  for (const img of Array.from(body.querySelectorAll('[data-kasl-missing-image]'))) {
    const block = img.closest('p, h1, h2, h3, h4, h5, h6');
    if (block) moveOutOf(block, img);
  }
}

/* ---------- 링크 ---------- */

// 주소 전체를 본다: 빈칸이나 제어 문자가 든 주소는 링크로 받지 않는다 (`allowlist.ts`의 HREF_RE와 같은 규칙)
// eslint-disable-next-line no-control-regex -- 제어 문자를 막는 규칙이다
const GOOD_HREF = /^(https?:\/\/|mailto:|tel:)[^\s\u0000-\u001f\u007f]*$/i;

function fixLinks(body: HTMLElement, report: PasteReport) {
  for (const a of Array.from(body.querySelectorAll('a'))) {
    const href = (a.getAttribute('href') ?? '').trim();
    if (GOOD_HREF.test(href)) continue;
    // 워드 책갈피(<a name>)·차례·각주 고리(#_ftn1)는 조용히, 그 밖(file:, javascript:, 상대 주소)은 세어서 알린다
    if (href && !href.startsWith('#') && !isBlank(a.textContent)) report.linksUnwrapped++;
    unwrap(a);
  }
}

/* ---------- 표 ---------- */

const rowsOf = (table: Element) =>
  ['thead', 'tbody', 'tfoot'].flatMap((g) =>
    Array.from(table.querySelectorAll(`:scope > ${g} > tr`)).concat(
      g === 'tbody' ? Array.from(table.querySelectorAll(':scope > tr')) : [],
    ),
  );
const cellsOf = (row: Element) => Array.from(row.querySelectorAll(':scope > td, :scope > th'));

/** 표를 풀어 셀 내용을 차례대로 문단으로 만든다(글자는 남긴다). */
function flattenTable(table: Element) {
  const doc = table.ownerDocument;
  const out: Node[] = [];
  const cap = table.querySelector(':scope > caption');
  if (cap && !isBlank(cap.textContent)) {
    const d = doc.createElement('div');
    d.append(...Array.from(cap.childNodes));
    out.push(d);
  }
  for (const row of rowsOf(table))
    for (const cell of cellsOf(row)) {
      const d = doc.createElement('div');
      d.append(...Array.from(cell.childNodes));
      out.push(d);
    }
  table.replaceWith(...out);
}

function fixTables(body: HTMLElement, report: PasteReport) {
  const doc = body.ownerDocument;
  for (;;) {
    const inner = Array.from(body.querySelectorAll('td table, th table')).find(
      (t) => !t.querySelector('table'),
    );
    if (!inner) break;
    flattenTable(inner);
    report.nestedTablesFlattened++;
  }
  for (const table of Array.from(body.querySelectorAll('table'))) {
    // 칸 없는 행(워드·한글의 표: 위 칸들이 모두 걸친 행)은 버린다. 그 행에 걸친 위 칸의 rowspan을 하나씩 줄여야
    // 다음 행의 칸이 옆으로 밀리지 않는다(서버의 HtmlCleaner와 같은 규칙)
    const allRows = rowsOf(table);
    // 칸이 원래 걸친 범위의 끝(줄이기 전의 값으로 한 번만 정한다)
    const spanEnd = new Map<Element, number>();
    allRows.forEach((row, index) => {
      if (cellsOf(row).length) return;
      allRows.slice(0, index).forEach((aboveRow, above) => {
        for (const cell of cellsOf(aboveRow)) {
          const span = Number(cell.getAttribute('rowspan'));
          if (!(span >= 2)) continue;
          const end = spanEnd.get(cell) ?? above + span;
          spanEnd.set(cell, end);
          if (index < end) cell.setAttribute('rowspan', String(span - 1));
        }
      });
    });
    const rows = allRows.filter((r) => cellsOf(r).length);
    // 글자 없이 그림만 든 표는 워드가 떠 있는 그림의 자리를 잡으려고 만든 것이다(`<!--[if !vml]-->` 안). 그림만 남긴다.
    if (isBlank(table.textContent) && table.querySelector('[data-kasl-missing-image]')) {
      flattenTable(table);
      continue;
    }
    const cellCount = rows.reduce((n, r) => n + cellsOf(r).length, 0);
    if (cellCount <= 1) {
      // 한 칸짜리 표는 글상자 대신 쓴 것이다. 표가 아니라 문단으로.
      if (cellCount === 1) report.singleCellTablesUnwrapped++;
      flattenTable(table);
      continue;
    }
    report.tables++;
    let caption = table.querySelector(':scope > caption');
    // 워드의 캡션 문단(<p class=MsoCaption>)이 표 바로 앞뒤에 있으면 표 제목으로 쓴다
    if (!caption || isBlank(caption.textContent)) {
      const near = [table.previousElementSibling, table.nextElementSibling].find(
        (n) => n?.tagName === 'P' && /\bMsoCaption\b/.test(n.className) && !isBlank(n.textContent),
      );
      if (near) {
        caption?.remove();
        caption = doc.createElement('caption');
        caption.textContent = near.textContent.replace(NBSP, ' ').replace(/\s+/g, ' ').trim();
        near.remove();
        report.captionsAdopted++;
      } else report.tablesNeedTitle++;
    }
    // thead·tfoot·colgroup을 없애고 행을 tbody 하나에 차례대로
    const tbody = doc.createElement('tbody');
    tbody.append(...rows);
    table.replaceChildren(...(caption && !isBlank(caption.textContent) ? [caption] : []), tbody);
    // 워드(웹)는 제목 셀을 <td role="columnheader">로 낸다
    table
      .querySelectorAll('td[role="columnheader"], td[role="rowheader"]')
      .forEach((td) => rename(td, 'th'));
    if (!table.querySelector('th')) {
      if (rows[0]) cellsOf(rows[0]).forEach((td) => rename(td, 'th'));
      report.headerRowsSet++;
    }
    for (const cell of Array.from(table.querySelectorAll('td, th'))) {
      for (const name of ['colspan', 'rowspan']) {
        const n = Number(cell.getAttribute(name));
        const max = name === 'colspan' ? TABLE_MAX_COLUMNS : TABLE_MAX_ROWS;
        if (!(n >= 2 && n <= max)) cell.removeAttribute(name);
      }
    }
  }
}

/* ---------- 빈 문단, 줄바꿈, 공백 ---------- */

function fixWhitespace(body: HTMLElement, report: PasteReport) {
  const doc = body.ownerDocument;
  // 워드의 탭(<span style="mso-tab-count:1">&nbsp;&nbsp;…</span>)과 쪽 나눔
  for (const el of Array.from(body.querySelectorAll('[style]'))) {
    if (/mso-tab-count/i.test(styleText(el))) el.replaceWith(doc.createTextNode(' '));
    else if (el.tagName === 'BR' && /page-break/i.test(styleText(el))) el.remove();
  }
  for (const pre of Array.from(body.querySelectorAll('pre'))) {
    const walker = doc.createTreeWalker(pre, NodeFilter.SHOW_TEXT);
    const texts: Text[] = [];
    for (let n = walker.nextNode(); n; n = walker.nextNode()) texts.push(n as Text);
    for (const t of texts) {
      const parts = (t.nodeValue ?? '').split(/\r?\n/);
      t.replaceWith(...parts.flatMap((p, i) => (i ? [doc.createElement('br'), p] : [p])));
    }
  }
  // &nbsp;는 보통 칸, 폭 없는 글자는 없앤다. 문단 앞뒤의 전각 공백(들여쓰기 대신 친 것)도 뗀다.
  const walker = doc.createTreeWalker(body, NodeFilter.SHOW_TEXT);
  for (let n = walker.nextNode(); n; n = walker.nextNode())
    n.nodeValue = (n.nodeValue ?? '').replace(NBSP, ' ').replace(ZERO_WIDTH, '');
  for (const el of Array.from(
    body.querySelectorAll('p, li, td, th, h1, h2, h3, h4, h5, h6, div'),
  )) {
    const w = doc.createTreeWalker(el, NodeFilter.SHOW_TEXT);
    const first = w.nextNode();
    // 문단 앞뒤 공백에 전각 공백이 섞여 있으면 통째로 뗀다(보통 칸만 있으면 파서가 정리한다)
    if (first)
      first.nodeValue = (first.nodeValue ?? '').replace(/^[\s\u3000]+/, (m) =>
        m.includes('\u3000') ? '' : m,
      );
    let last: Node | null = null;
    for (let n: Node | null = first; n; n = w.nextNode()) last = n;
    if (last)
      last.nodeValue = (last.nodeValue ?? '').replace(/[\s\u3000]+$/, (m) =>
        m.includes('\u3000') ? '' : m,
      );
  }
  // <br>: 블록의 맨 앞·맨 끝 것과 연달아 나온 것은 지운다. 문단 가운데의 한 줄 바꿈은 둔다.
  const SOLID = 'br, img, table, hr';
  const solid = (n: Node): boolean =>
    n.nodeType === 3
      ? !isBlank(n.nodeValue)
      : n.nodeType === 1 &&
        ((n as Element).matches(SOLID) ||
          !isBlank(n.textContent) ||
          !!(n as Element).querySelector(SOLID));
  /** br에서 dir 쪽으로 가장 가까운 내용(글자·br·이미지). 그 전에 블록 경계에 닿으면 null */
  const neighbor = (br: Node, dir: 'previousSibling' | 'nextSibling'): Node | null => {
    for (let node: Node = br; ;) {
      for (let sib = node[dir]; sib; sib = sib[dir]) {
        if (!solid(sib)) continue;
        if (sib.nodeType === 1 && BLOCK.has((sib as Element).tagName)) return null;
        let leaf: Node = sib;
        for (;;) {
          const kids = Array.from(leaf.childNodes).filter(solid);
          const kid = dir === 'nextSibling' ? kids[0] : kids.at(-1);
          if (!kid) break;
          leaf = kid;
        }
        return leaf;
      }
      const parent = node.parentElement;
      if (!parent || BLOCK.has(parent.tagName)) return null;
      node = parent;
    }
  };
  for (const br of Array.from(body.querySelectorAll('br'))) {
    const prev = neighbor(br, 'previousSibling');
    if (!prev || prev.nodeName === 'BR' || !neighbor(br, 'nextSibling')) br.remove();
  }
  // 빈 블록(빈 줄로 쓴 문단, 빈 제목·항목). 셀은 비어도 둔다.
  for (let again = true; again;) {
    again = false;
    for (const el of Array.from(
      body.querySelectorAll(
        'p, div, h1, h2, h3, h4, h5, h6, li, ul, ol, blockquote, span, strong, em, a',
      ),
    ))
      if (
        el.isConnected &&
        isBlank(el.textContent) &&
        !el.matches(KEEP_IF_EMPTY) &&
        !el.querySelector(KEEP_IF_EMPTY + ', br')
      ) {
        // 인라인 요소 안의 공백 한 칸(<span> </span>)은 낱말 사이 띄어쓰기이므로 글자로 남긴다
        const inline = /^(SPAN|STRONG|EM|A)$/.test(el.tagName);
        if (inline && el.textContent) el.replaceWith(doc.createTextNode(' '));
        else el.remove();
        if (/^(P|H[1-6])$/.test(el.tagName)) report.emptyBlocksRemoved++;
        again = true;
      }
  }
}

/* ---------- 마무리: 남길 속성만 남긴다 ---------- */

const KEEP_ATTRS: Record<string, string[]> = {
  A: ['href', 'target'],
  TD: ['colspan', 'rowspan'],
  TH: ['colspan', 'rowspan'],
  OL: ['start'],
  SPAN: ['data-kasl-color'],
  IMG: ['data-kasl-missing-image', COPY_FROM_ATTRIBUTE, 'alt'],
};

function stripAttributes(body: HTMLElement, keepLang: boolean) {
  for (const el of Array.from(body.querySelectorAll('*'))) {
    const keep = KEEP_ATTRS[el.tagName] ?? [];
    for (const a of Array.from(el.attributes))
      if (!keep.includes(a.name) && !(keepLang && a.name === 'lang')) el.removeAttribute(a.name);
  }
}

/* ---------- 진입점 ---------- */

const JUNK =
  'script, style, meta, link, title, head, xml, template, noscript, iframe, object, embed, audio, video, svg, canvas, select, input, textarea, colgroup';

export interface CleanOptions {
  /** 대비를 비교할 본문 배경(밝은 테마). 기본은 흰색 */
  background?: string;
  /** 본문에 이미지를 넣을 수 있는지. 기본 true. false면 이미지를 자리 표시 없이 뺀다 */
  images?: boolean;
}

/**
 * 붙여 넣은 `text/html`을 에디터의 문서 구조가 읽기 전에 정리한다.
 * 보안 경계가 아니다(그 일은 문서 구조와 서버 정화가 한다). "깨지지 않게"와 "알려 주기"를 맡는다.
 */
export function cleanPastedHTML(
  raw: string,
  options: CleanOptions = {},
): { html: string; report: PasteReport } {
  const source = detectSource(raw);
  const report = emptyReport(source);
  if (source === 'internal') {
    report.textLength = raw.length; // 이 에디터에서 복사한 것은 그대로 둔다
    return { html: raw, report };
  }

  const doc = new DOMParser().parseFromString(raw, 'text/html');
  const body = doc.body;
  body.querySelectorAll(JUNK).forEach((el) => {
    el.remove();
  });
  // 밖에서 온 HTML의 data-kasl-* 는 믿지 않는다(파일 id, 색 값은 이 에디터가 만든 것만)
  for (const el of Array.from(body.querySelectorAll('*')))
    for (const a of Array.from(el.attributes))
      if (a.name.startsWith('data-kasl-')) el.removeAttribute(a.name);
  // 숨긴 내용(워드의 메모·필드 코드 등)
  for (const el of Array.from(body.querySelectorAll<HTMLElement>('[style]')))
    if (
      el.style.display === 'none' ||
      /mso-hide:\s*all|mso-element:\s*comment/i.test(styleText(el))
    )
      el.remove();
  // 워드의 변경 내용 추적: 지운 글자(<del>)와 메모 표시는 본문이 아니다. 웹 페이지의 <del>은 글자로 둔다.
  if (OFFICE.includes(source))
    body.querySelectorAll('del, .msoDel, .MsoCommentReference, .MsoCommentText').forEach((el) => {
      el.remove();
    });
  liftTables(body);
  fixImages(body, report, options.images ?? true); // VML 주석을 읽어야 하므로 주석을 지우기 전에
  // <o:p>, <v:shape>, <w:wrap> 같은 오피스 전용 요소: 글자가 없으면 지우고 있으면 푼다
  for (const el of Array.from(body.querySelectorAll('*')).reverse())
    if (el.tagName.includes(':')) {
      if (isBlank(el.textContent) && !el.querySelector('img')) el.remove();
      else unwrap(el);
    }

  fixMsoLists(body, raw, report);
  fixWordOnlineLists(body, report);
  fixNestedLists(body, report);
  countFakeHeadings(body, report);
  fixHeadings(body, report);
  fixInlineStyles(body, report);
  fixColors(body, report, options.background ?? DEFAULT_CONTENT_BACKGROUND.light);
  fixLinks(body, report);
  fixTables(body, report);
  fixWhitespace(body, report);
  // 워드·한글이 글자마다 붙이는 lang(EN-US, KO)은 맞춤법 검사용 표시다. 숫자·문장 부호에도 붙으므로 버린다.
  stripAttributes(body, !OFFICE.includes(source));

  const comments = doc.createTreeWalker(body, NodeFilter.SHOW_COMMENT);
  const dead: Node[] = [];
  for (let n = comments.nextNode(); n; n = comments.nextNode()) dead.push(n);
  dead.forEach((n) => n.parentNode?.removeChild(n));

  report.textLength = body.textContent.replace(/\s+/g, '').length;
  return { html: body.innerHTML, report };
}

/* ---------- text/plain ---------- */

const esc = (s: string) => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');

/**
 * text/plain만 있을 때. 한 줄이 한 문단, 빈 줄은 버린다.
 * 탭으로 나뉜 줄이 두 줄 이상 같은 칸 수로 이어지면(엑셀·한셀·메모장에 옮겨 둔 표) 표로 만든다.
 */
export function plainToHTML(text: string): { html: string; report: PasteReport } {
  const report = emptyReport('plain');
  const lines = text.replace(/\r\n?/g, '\n').split('\n');
  const cols = (l: string) => (l.includes('\t') && l.trim() ? l.split('\t').length : 0);
  let html = '';
  for (let i = 0; i < lines.length;) {
    const n = cols(lines[i] ?? '');
    let j = i;
    if (n >= 2) while (j < lines.length && cols(lines[j] ?? '') === n) j++;
    if (j - i >= 2) {
      const rows = lines.slice(i, j).map((l, r) => {
        const tag = r === 0 ? 'th' : 'td';
        return (
          '<tr>' +
          l
            .split('\t')
            .map((c) => `<${tag}>${esc(c.trim())}</${tag}>`)
            .join('') +
          '</tr>'
        );
      });
      html += `<table><tbody>${rows.join('')}</tbody></table>`;
      report.tables++;
      report.tsvTables++;
      report.tablesNeedTitle++;
      report.headerRowsSet++;
      i = j;
    } else {
      const line = (lines[i] ?? '').replace(/\t/g, ' ').trim(); // trim은 &nbsp;·전각 공백도 뗀다
      if (line) html += `<p>${esc(line)}</p>`;
      i++;
    }
  }
  report.textLength = text.replace(/\s+/g, '').length;
  return { html, report };
}
