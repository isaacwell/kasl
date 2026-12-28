import type { Node as PMNode } from '@tiptap/pm/model';
import {
  ALT_ALWAYS_REQUIRED,
  ALT_PROBLEM_MESSAGE,
  type AltState,
  altProblem,
  altRedundant,
} from './upload/alt.ts';
import { TableMap } from '@tiptap/pm/tables';
import { HREF_RE, TABLE_MAX_CELLS, TABLE_MAX_COLUMNS, TABLE_MAX_ROWS } from './allowlist.ts';
import { headingName } from './block-type.ts';
import { DEFAULT_CONTENT_BACKGROUND, contrast, thresholdFor } from './contrast.ts';
import type { Translate } from './i18n.ts';
import { findFillIns } from './fill-in.ts';
import type { EditorImageDescription, EditorIssue } from './types.ts';
import {
  VIDEO_ALWAYS_BLOCKED,
  type VideoProblem,
  cleanVideoTitle,
  videoAttrs,
  videoProblems,
} from './video.ts';

/*
 * 그것만으로는 어디로 가는지 알 수 없는 링크 문구 (KWCAG 6.4.3).
 * 화면 문구가 아니라 본문에서 찾을 낱말이라 사전에 두지 않는다.
 */
const VAGUE_LINK =
  /^(여기|여기를?\s*클릭|클릭|더\s*보기|바로\s*가기|링크|자세히|자세히\s*보기|click|here|click here|more|read more|link)$/i;

/** 주소만 적은 링크 문구. 무엇으로 가는지 말하지 않는다 (KWCAG 6.4.3, 「콘텐츠 제작기법 2.2」 219~221쪽) */
const URL_LINK = /^(https?:\/\/|www\.)\S+$/i;

interface ImageAttrs {
  fileId: string | null;
  altState: AltState | null;
  alt: string;
  longDesc: string;
}

/** 노드의 속성을 읽는다. ProseMirror의 속성은 타입이 없어 한곳에서만 꺼낸다 */
export function imageAttrs(node: PMNode): ImageAttrs {
  const attrs = node.attrs as Partial<ImageAttrs>;
  return {
    fileId: attrs.fileId ?? null,
    altState: attrs.altState ?? null,
    alt: attrs.alt ?? '',
    longDesc: attrs.longDesc ?? '',
  };
}

const CELLS = new Set(['tableCell', 'tableHeader']);

/** 동영상의 문제 → 검사 결과의 코드와 문구 */
const VIDEO_LINT = {
  title: { code: 'videoNoTitle', message: 'kasl.editor.lint.video.title' },
  titleTooLong: { code: 'videoTitleTooLong', message: 'kasl.editor.lint.video.titleTooLong' },
  sound: { code: 'videoNoSound', message: 'kasl.editor.lint.video.sound' },
  captions: { code: 'videoNoCaptions', message: 'kasl.editor.lint.video.captions' },
  description: { code: 'videoNoDescription', message: 'kasl.editor.lint.video.description' },
  describedVersion: {
    code: 'videoDescribedInvalid',
    message: 'kasl.editor.lint.video.describedVersion',
  },
  describedSame: { code: 'videoDescribedSame', message: 'kasl.editor.lint.video.describedSame' },
  describedCaptions: {
    code: 'videoDescribedNoCaptions',
    message: 'kasl.editor.lint.video.describedCaptions',
  },
  transcript: { code: 'videoNoTranscript', message: 'kasl.editor.lint.video.transcript' },
} as const satisfies Record<VideoProblem, { code: EditorIssue['code']; message: string }>;

/** 저장을 막지 않는 화면(회원 글)의 동영상 안내. `VIDEO_ALWAYS_BLOCKED`는 막는 문구 그대로다 */
const VIDEO_ADVICE = {
  title: 'kasl.editor.advice.video.title',
  titleTooLong: 'kasl.editor.lint.video.titleTooLong',
  sound: 'kasl.editor.advice.video.sound',
  captions: 'kasl.editor.advice.video.captions',
  description: 'kasl.editor.advice.video.description',
  describedVersion: 'kasl.editor.lint.video.describedVersion',
  describedSame: 'kasl.editor.advice.video.describedSame',
  describedCaptions: 'kasl.editor.advice.video.describedCaptions',
  transcript: 'kasl.editor.advice.video.transcript',
} as const satisfies Record<VideoProblem, string>;

/** 표의 칸 안에 올 수 없는 노드와 그 이름(문구 키) */
const CELL_FORBIDDEN: Readonly<
  Record<
    string,
    | 'kasl.editor.lint.cellBlock.heading'
    | 'kasl.editor.lint.cellBlock.blockquote'
    | 'kasl.editor.lint.cellBlock.rule'
    | 'kasl.editor.lint.cellBlock.video'
    | 'kasl.editor.lint.cellBlock.table'
  >
> = {
  heading: 'kasl.editor.lint.cellBlock.heading',
  blockquote: 'kasl.editor.lint.cellBlock.blockquote',
  horizontalRule: 'kasl.editor.lint.cellBlock.rule',
  kaslVideo: 'kasl.editor.lint.cellBlock.video',
  table: 'kasl.editor.lint.cellBlock.table',
};

/** 표에 제목 칸(th)이 하나라도 있는지 */
function hasHeaderCell(table: PMNode): boolean {
  for (let row = 0; row < table.childCount; row += 1) {
    const cells = table.child(row);
    for (let cell = 0; cell < cells.childCount; cell += 1) {
      if (cells.child(cell).type.name === 'tableHeader') return true;
    }
  }
  return false;
}

/** 표가 상한(행, 열, 칸 수)을 넘는지. 서버의 `HtmlCleaner.fitSpans`와 같은 기준이다 */
function tableTooLarge(table: PMNode): boolean {
  let cells = 0;
  for (let row = 0; row < table.childCount; row += 1) cells += table.child(row).childCount;
  if (table.childCount > TABLE_MAX_ROWS || cells > TABLE_MAX_CELLS) return true;
  return TableMap.get(table).width > TABLE_MAX_COLUMNS;
}

export interface LintOptions {
  /** 파일 id의 원래 파일 이름. 파일 이름을 대체 텍스트로 쓴 것을 잡는다 */
  fileName?: (fileId: string) => string | undefined;
  /** 대비를 비교할 본문 배경(밝은 테마) */
  background?: string;
  /** 작성할 자리(`[작성 필요: …]`)를 경고로 낸다 */
  fillIns?: boolean;
  /** 웹 접근성 문제를 저장을 막지 않는 안내로 낸다(회원 글). 문구도 누구에게 필요한 것인지 알리는 말로 바꾼다 */
  advice?: boolean;
}

/**
 * 저장 전 검사. `error`가 하나라도 있으면 저장할 수 없다.
 * 서버도 같은 규칙으로 다시 검사한다. 여기서는 쓰는 사람이 바로 고칠 수 있게 자리와 함께 알려 준다.
 */
export function lint(doc: PMNode, t: Translate, options: LintOptions = {}): EditorIssue[] {
  const issues: EditorIssue[] = [];
  const advice = options.advice === true;
  /** 웹 접근성 문제의 무게 */
  const accessibility = advice ? 'warning' : 'error';
  const background = options.background ?? DEFAULT_CONTENT_BACKGROUND.light;
  // 제목 1은 페이지 제목이다
  let previousHeading = 1;
  /** 표의 칸 안인지. 칸 안 목록의 항목도 칸 안이다 */
  const inCell = (pos: number): boolean => {
    const $pos = doc.resolve(pos);
    for (let depth = $pos.depth; depth > 0; depth -= 1) {
      if (CELLS.has($pos.node(depth).type.name)) return true;
    }
    return false;
  };

  doc.descendants((node, pos, parent) => {
    const name = node.type.name;
    // 칸 안에는 문단·목록·이미지만 온다. 문서 구조는 칸 안 목록의 항목에 다른 블록을 받으므로 여기서 막는다
    const cellKind = CELL_FORBIDDEN[name];
    if (cellKind !== undefined && inCell(pos)) {
      issues.push(
        name === 'table'
          ? {
              level: 'error',
              code: 'nestedTable',
              pos,
              message: t('kasl.editor.lint.nestedTable'),
            }
          : {
              level: 'error',
              code: 'cellBlock',
              pos,
              message: t('kasl.editor.lint.cellBlock', { kind: t(cellKind) }),
            },
      );
    }
    if (name === 'heading') {
      const level = Number(node.attrs['level']);
      const text = node.textContent.trim().slice(0, 20);
      const heading = headingName(level, t);
      if (level > previousHeading + 1) {
        issues.push({
          level: 'warning',
          code: 'headingSkipped',
          pos,
          message:
            previousHeading === 1
              ? t('kasl.editor.lint.headingSkippedFirst', { heading, text })
              : t('kasl.editor.lint.headingSkipped', {
                  previous: headingName(previousHeading, t),
                  heading,
                  text,
                }),
        });
      }
      if (text === '') {
        issues.push({
          level: 'warning',
          code: 'headingEmpty',
          pos,
          message: t('kasl.editor.lint.headingEmpty', { heading }),
        });
      }
      previousHeading = level;
    } else if (name === 'table') {
      const title = String(node.attrs['title'] ?? '').trim();
      const summary = String(node.attrs['summary'] ?? '').trim();
      if (title === '') {
        issues.push({
          level: accessibility,
          code: 'tableNoTitle',
          pos,
          message: t(advice ? 'kasl.editor.advice.tableNoTitle' : 'kasl.editor.lint.tableNoTitle'),
        });
      } else if (summary !== '' && summary === title) {
        issues.push({
          level: 'warning',
          code: 'tableSameSummary',
          pos,
          message: t('kasl.editor.lint.tableSameSummary', { title }),
        });
      }
      if (tableTooLarge(node)) {
        issues.push({
          level: 'error',
          code: 'tableTooLarge',
          pos,
          message: t('kasl.editor.lint.tableTooLarge', {
            title: title === '' ? t('kasl.editor.table.untitled') : title,
            rows: TABLE_MAX_ROWS,
            columns: TABLE_MAX_COLUMNS,
            cells: TABLE_MAX_CELLS,
          }),
        });
      }
      if (!hasHeaderCell(node)) {
        issues.push({
          level: accessibility,
          code: 'tableNoHeader',
          pos,
          message: t(
            advice ? 'kasl.editor.advice.tableNoHeader' : 'kasl.editor.lint.tableNoHeader',
            {
              title: title === '' ? t('kasl.editor.table.untitled') : title,
            },
          ),
        });
      }
    } else if (name === 'kaslImage') {
      const image = imageAttrs(node);
      const problem = altProblem(
        { altState: image.altState, alt: image.alt, longDescription: image.longDesc },
        image.fileId === null ? undefined : options.fileName?.(image.fileId),
      );
      if (problem !== null) {
        const suggested = advice && !ALT_ALWAYS_REQUIRED.has(problem);
        issues.push({
          level: suggested ? 'warning' : 'error',
          code: 'imageNoDescription',
          pos,
          message: suggested
            ? t('kasl.editor.advice.imageAlt', { alt: image.alt.trim() })
            : t('kasl.editor.lint.image', { reason: t(ALT_PROBLEM_MESSAGE[problem]) }),
        });
      } else if (image.altState === 'REQUESTED') {
        issues.push({
          level: 'warning',
          code: 'imageRequested',
          pos,
          message: t('kasl.editor.lint.imageRequested'),
        });
      } else if (image.altState === 'DESCRIBED' && altRedundant(image.alt)) {
        // "이미지"라는 말의 되풀이는 경고만 한다(저장은 된다). 애매한 링크 문구와 같은 무게다
        issues.push({
          level: 'warning',
          code: 'imageAltRedundant',
          pos,
          message: t('kasl.editor.lint.imageAltRedundant', { alt: image.alt.trim() }),
        });
      }
    } else if (name === 'kaslMissingImage') {
      issues.push({
        level: 'error',
        code: 'missingImage',
        pos,
        message: t('kasl.editor.lint.missingImage'),
      });
    } else if (name === 'kaslVideo') {
      // 서버의 `HtmlIssue.VIDEO_*`와 같은 규칙. [이동]은 동영상을 고르고 대화상자를 연다(`EditorImpl`)
      const video = videoAttrs(node);
      const title = cleanVideoTitle(video.title);
      for (const problem of videoProblems(video)) {
        const lintProblem = VIDEO_LINT[problem];
        const suggested = advice && !VIDEO_ALWAYS_BLOCKED.has(problem);
        issues.push({
          level: suggested ? 'warning' : 'error',
          code: lintProblem.code,
          pos,
          message: t(suggested ? VIDEO_ADVICE[problem] : lintProblem.message, {
            title: title === '' ? t('kasl.editor.video.untitled') : title,
          }),
        });
      }
    } else if (node.isText) {
      const text = node.text ?? '';
      const link = node.marks.find((mark) => mark.type.name === 'link');
      // 대화상자를 거치지 않은 링크(붙여넣기, 불러온 본문)의 주소도 서버와 같은 규칙으로 본다
      if (link !== undefined && !HREF_RE.test(String(link.attrs['href'] ?? ''))) {
        issues.push({
          level: 'error',
          code: 'linkInvalid',
          pos,
          message: t('kasl.editor.lint.linkInvalid', { text: text.trim() }),
        });
      }
      if (link !== undefined && VAGUE_LINK.test(text.trim())) {
        issues.push({
          level: 'warning',
          code: 'linkVague',
          pos,
          message: t('kasl.editor.lint.linkVague', { text: text.trim() }),
        });
      }
      if (link !== undefined && URL_LINK.test(text.trim())) {
        issues.push({
          level: 'warning',
          code: 'linkUrlText',
          pos,
          message: t('kasl.editor.lint.linkUrlText', { text: text.trim() }),
        });
      }
      const color = node.marks.find((mark) => mark.type.name === 'textColor');
      if (color !== undefined && parent !== null) {
        const value = String(color.attrs['color']);
        const need = thresholdFor(parent.type.name, Number(parent.attrs['level']));
        const ratio = contrast(value, background);
        if (ratio < need) {
          issues.push({
            level: accessibility,
            code: 'colorContrast',
            pos,
            message: t(
              advice ? 'kasl.editor.advice.colorContrast' : 'kasl.editor.lint.colorContrast',
              {
                color: value,
                ratio: ratio.toFixed(2),
                need,
              },
            ),
          });
        }
      }
    }
    return true;
  });
  if (options.fillIns === true) {
    // 시행은 서버가 막는다(작성할 자리가 남으면 시행할 수 없다). 저장은 된다: 나눠서 채울 수 있게 경고로 둔다
    for (const range of findFillIns(doc)) {
      issues.push({
        level: 'warning',
        code: 'fillIn',
        pos: range.from,
        message: t('kasl.editor.lint.fillIn', { text: range.text }),
      });
    }
  }
  return issues;
}

/** HTML에서 한 칸으로 보이는 빈칸. 줄바꿈 없는 공백(U+00A0)은 사용자가 넣은 글자라 들지 않는다 */
const SPACES = /[ \t\n\r\f]+/g;

/** 표 제목·요약처럼 한 줄로 쓰는 글자: 이어진 빈칸은 한 칸으로, 앞뒤의 빈칸은 뗀다 (서버의 `HtmlCleaner.label`) */
export function cleanLabel(text: string): string {
  return text.replace(SPACES, ' ').replace(/^ +| +$/g, '');
}

/**
 * 동영상의 대본: 줄 나눔과 빈칸은 그대로 두고(줄 나눔이 대본의 구조다) 줄 끝 글자만 `\n`으로 맞추고
 * 앞뒤의 빈칸과 빈 줄을 뗀다 (서버의 `HtmlCleaner.transcript`).
 */
export function cleanTranscript(text: string): string {
  return text.replace(/\r\n?/g, '\n').replace(/^[ \t\n]+|[ \t\n]+$/g, '');
}

const TEXT_BLOCKS = 'p, h2, h3, h4';

/**
 * 글자 블록 하나의 빈칸을 정리한다. 브라우저가 보이는 것과 같고, 에디터가 저장본을 다시 불러올 때 하는 것과도 같다:
 * 이어진 빈칸·탭·줄바꿈은 한 칸으로(꾸밈의 경계를 넘어서도), 블록의 처음과 줄 나눔 바로 뒤의 빈칸은 떼고, 블록 끝의 빈칸도 뗀다.
 */
function tidyTextBlock(block: Element): void {
  const walker = block.ownerDocument.createTreeWalker(block, 0x1 /* 요소 */ | 0x4 /* 글자 */);
  /** 바로 앞이 블록의 처음, 줄 나눔, 빈칸으로 끝난 글자인지 */
  let swallow = true;
  let last: Node | null = null;
  const emptied: Node[] = [];
  for (let node = walker.nextNode(); node !== null; node = walker.nextNode()) {
    if (node.nodeType === 1) {
      if ((node as Element).tagName === 'BR') {
        swallow = true;
        last = node;
      }
      continue;
    }
    let value = (node.nodeValue ?? '').replace(SPACES, ' ');
    if (swallow && value.startsWith(' ')) value = value.slice(1);
    if (value === '') {
      emptied.push(node);
      continue;
    }
    node.nodeValue = value;
    swallow = value.endsWith(' ');
    last = node;
  }
  if (last !== null && last.nodeType === 3) {
    const value = (last.nodeValue ?? '').replace(/ +$/, '');
    if (value === '') emptied.push(last);
    else last.nodeValue = value;
  }
  // 글자가 없어진 꾸밈(<strong> </strong>)은 꾸밈째 뗀다
  for (const node of emptied) {
    let parent = node.parentNode;
    parent?.removeChild(node);
    while (parent !== null && parent !== block && parent.childNodes.length === 0) {
      const up: ParentNode | null = parent.parentNode;
      up?.removeChild(parent);
      parent = up;
    }
  }
}

/** 손볼 것이 있을 수 있는 저장본인지: 빈칸이 이어지거나 태그 옆에 놓였거나, 탭·줄바꿈이 있다 */
const NEEDS_TIDY = /[ \t\n\r\f]{2}|[\t\n\r\f]|> | </;

/**
 * 저장본 HTML. 서버의 정화(`HtmlCleaner`)를 거쳐도 한 글자도 달라지지 않는 모양으로 낸다.
 *
 * - 글자 블록(문단, 제목)의 빈칸을 정리한다: 블록 앞뒤의 빈칸, 이어진 빈칸·탭·줄바꿈. HTML에서 보이지 않는 빈칸이고
 *   에디터가 다시 불러오면 어차피 사라진다. 줄바꿈 없는 공백(U+00A0)은 그대로 둔다.
 * - 표 제목·요약은 이어진 빈칸을 한 칸으로 하고 앞뒤 빈칸을 뗀다.
 * - 동영상 대본은 앞뒤의 빈칸과 빈 줄만 뗀다(가운데의 줄 나눔과 빈칸은 대본의 구조다).
 * - 끝에 놓인 빈 문단은 `lang`이 있어도 뗀다. 에디터는 표·이미지로 끝나는 문서 뒤에 글을 이어 쓸 빈 문단을 붙여 둔다.
 *   빈 문서는 빈 글이 된다.
 */
export function toSavedHtml(html: string): string {
  let saved = html;
  if (NEEDS_TIDY.test(html)) {
    const parsed = new DOMParser().parseFromString(`<body>${html}</body>`, 'text/html');
    for (const block of parsed.body.querySelectorAll(TEXT_BLOCKS)) tidyTextBlock(block);
    for (const label of parsed.body.querySelectorAll(
      'caption > [data-kasl-table-title], caption > [data-kasl-table-summary]',
    )) {
      label.textContent = cleanLabel(label.textContent);
    }
    for (const video of parsed.body.querySelectorAll('div[data-kasl-video]')) {
      video.textContent = cleanTranscript(video.textContent);
    }
    saved = parsed.body.innerHTML;
  }
  return saved.replace(/(<p(?: lang="[^"]*")?><\/p>)+$/, '');
}

/**
 * 본문에 든 이미지의 설명 목록. 같은 파일을 두 번 넣었으면 한 항목만 낸다.
 * 설명 상태를 고르지 않은 이미지는 넣지 않는다(검사에서 오류로 잡힌다).
 */
export function collectImages(doc: PMNode): EditorImageDescription[] {
  const found = new Map<string, EditorImageDescription>();
  doc.descendants((node) => {
    if (node.type.name !== 'kaslImage') return true;
    const image = imageAttrs(node);
    if (image.fileId !== null && image.altState !== null && !found.has(image.fileId)) {
      found.set(image.fileId, {
        fileId: image.fileId,
        altState: image.altState,
        alt: image.altState === 'DESCRIBED' ? image.alt : '',
        longDescription: image.longDesc,
      });
    }
    return false;
  });
  return [...found.values()];
}
