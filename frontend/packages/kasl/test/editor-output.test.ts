// @vitest-environment jsdom
/*
 * 본문 에디터가 내는 저장본의 견본.
 *
 * 에디터의 실제 확장 세트(`buildExtensions`)로 문서를 만들고, 화면이 저장할 때 쓰는 바로 그 경로
 * (`getSnapshot`: `toSavedHtml(editor.getHTML())`와 `collectImages(doc)`)로 꺼낸 값을
 * `test/fixtures/editor-output/`의 파일과 비교한다. 서버의 HTML 정화기(`HtmlSanitizer`)가 같은 파일을 읽어
 * "에디터가 낸 저장본은 정화해도 그대로"를 확인한다.
 *
 * 견본 파일
 * - `<이름>.html`: 저장본. 에디터가 낸 바이트 그대로다(UTF-8, 끝에 줄바꿈을 붙이지 않는다. 빈 본문은 0바이트).
 * - `<이름>.json`: 그 본문과 함께 보내는 이미지 설명 목록(`EditorDocument.images`). 이미지가 든 견본에만 있다.
 *   JSON은 2칸 들여쓰기에 끝 줄바꿈 하나를 붙인다.
 * - 모든 견본은 서버가 정화해도 한 글자도 달라지지 않아야 한다(달라지는 `differs-` 견본을 두지 않는다):
 *   빈칸·표 제목·끝의 `lang` 빈 문단·대본의 앞뒤 빈 줄은 에디터가 저장본을 낼 때 정리하고(`whitespace`, `table-title`,
 *   `trailing-lang-paragraph`, `video-transcript`), 빈칸이 든 링크 주소와 칸 안 목록 항목의 제목·인용·구분선·동영상·표는
 *   저장 전 검사가 막는다(견본으로 둘 수 없다. `editor-cell-rules.test.ts`가 본다).
 * - 동영상 출처는 모두 `youtube`다(서버 설정의 허용 출처에 있어야 한다). 파일 id와 주소는 지어낸 값이다.
 *
 * 견본을 다시 쓰기(에디터의 출력을 일부러 바꿨을 때만. 바뀐 내용을 diff로 확인하고 서버 정화 규칙도 함께 본다):
 *   cd frontend/packages/kasl && KASL_UPDATE_FIXTURES=1 npx vitest run test/editor-output.test.ts
 * 환경 변수가 없으면 파일이 없거나 한 글자라도 다를 때 실패한다. 견본 목록에 없는 파일이 폴더에 있어도 실패한다.
 * 견본 폴더는 `frontend/.prettierignore`에 있다(prettier가 견본을 고치면 안 된다).
 */
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import { Editor, type JSONContent } from '@tiptap/core';
import { Selection } from '@tiptap/pm/state';
import { afterEach, describe, expect, it } from 'vitest';
import { checkAllowlist } from '../src/editor/allowlist.ts';
import { DEFAULT_CONTENT_BACKGROUND } from '../src/editor/contrast.ts';
import { type ExtensionContext, buildExtensions } from '../src/editor/extensions.ts';
import { translator } from '../src/editor/i18n.ts';
import { collectImages, lint, toSavedHtml } from '../src/editor/lint.ts';
import type { EditorImageDescription } from '../src/editor/types.ts';

const FIXTURES = path.join(import.meta.dirname, 'fixtures/editor-output');
const UPDATE = process.env['KASL_UPDATE_FIXTURES'] === '1';

const t = translator('ko');
const editors: Editor[] = [];

afterEach(() => {
  for (const editor of editors.splice(0)) editor.destroy();
});

function createContext(images: readonly EditorImageDescription[]): ExtensionContext {
  return {
    t,
    background: DEFAULT_CONTENT_BACKGROUND,
    // 주소를 받지 않는 채로 둔다(테스트는 그림을 그리지 않는다)
    getImageSource: () => new Promise(() => undefined),
    descriptions: new Map(
      images.map((image) => [
        image.fileId,
        { altState: image.altState, alt: image.alt, longDescription: image.longDescription },
      ]),
    ),
    fileNames: new Map(),
    knownFiles: new Set(images.map((image) => image.fileId)),
    onRequestEdit: () => undefined,
    onRequestReplace: () => undefined,
    onPaste: () => undefined,
    onImageFiles: () => undefined,
    onRowAdded: () => undefined,
    onMarkToggled: () => undefined,
  };
}

/** 에디터를 만든다. 본문은 저장본 HTML(불러오기)이나 문서 구조(JSON)로 준다 */
function createEditor(
  content: string | JSONContent,
  images: readonly EditorImageDescription[] = [],
): Editor {
  const editor = new Editor({
    element: document.createElement('div'),
    extensions: buildExtensions(createContext(images)),
    content,
    injectCSS: false,
    // 문서 구조(JSON)로 준 견본이 구조에 맞지 않으면 조용히 고쳐지지 않고 실패해야 한다.
    // HTML로 불러올 때는 화면처럼 검사를 켜지 않는다(켜면 저장본의 <tbody>를 모르는 요소로 본다)
    enableContentCheck: typeof content !== 'string',
    onContentError: ({ error }) => {
      throw error;
    },
  });
  editors.push(editor);
  return editor;
}

/** 화면이 저장할 때 꺼내는 값. `EditorImpl`의 `getSnapshot`과 같은 함수를 같은 순서로 부른다 */
function snapshot(editor: Editor) {
  const issues = lint(editor.state.doc, t);
  return {
    html: toSavedHtml(editor.getHTML()),
    images: collectImages(editor.state.doc),
    canSave: issues.every((issue) => issue.level !== 'error'),
  };
}

/* ---------- 문서 구조를 짓는 도우미 (ProseMirror JSON) ---------- */

type Mark = NonNullable<JSONContent['marks']>[number];
type Inline = string | JSONContent;

const inline = (parts: readonly Inline[]): JSONContent[] =>
  parts.map((part) => (typeof part === 'string' ? { type: 'text', text: part } : part));
const withLang = (lang?: string) => (lang === undefined ? {} : { attrs: { lang } });

const doc = (...content: JSONContent[]): JSONContent => ({ type: 'doc', content });
const p = (...parts: Inline[]): JSONContent => ({ type: 'paragraph', content: inline(parts) });
const pLang = (lang: string, ...parts: Inline[]): JSONContent => ({
  ...p(...parts),
  attrs: { lang },
});
const h = (level: 2 | 3 | 4, parts: readonly Inline[], lang?: string): JSONContent => ({
  type: 'heading',
  attrs: { level, ...(lang === undefined ? {} : { lang }) },
  content: inline(parts),
});
const br: JSONContent = { type: 'hardBreak' };
const hr: JSONContent = { type: 'horizontalRule' };
const li = (...content: JSONContent[]): JSONContent => ({ type: 'listItem', content });
const ul = (items: JSONContent[], lang?: string): JSONContent => ({
  type: 'bulletList',
  ...withLang(lang),
  content: items,
});
const ol = (items: JSONContent[], attrs: { start?: number; lang?: string } = {}): JSONContent => ({
  type: 'orderedList',
  attrs,
  content: items,
});
const quote = (content: JSONContent[], lang?: string): JSONContent => ({
  type: 'blockquote',
  ...withLang(lang),
  content,
});
const table = (title: string, summary: string, rows: JSONContent[]): JSONContent => ({
  type: 'table',
  attrs: { title, summary },
  content: rows,
});
const tr = (...content: JSONContent[]): JSONContent => ({ type: 'tableRow', content });
interface Span {
  colspan?: number;
  rowspan?: number;
}
const th = (content: JSONContent[], span: Span = {}): JSONContent => ({
  type: 'tableHeader',
  attrs: span,
  content,
});
const td = (content: JSONContent[], span: Span = {}): JSONContent => ({
  type: 'tableCell',
  attrs: span,
  content,
});
const image = (description: EditorImageDescription): JSONContent => ({
  type: 'kaslImage',
  attrs: {
    fileId: description.fileId,
    altState: description.altState,
    alt: description.alt,
    longDesc: description.longDescription,
  },
});
/**
 * 동영상. 자막이 있으면 말소리 + 통합 해설(③), 없으면 소리 없음(대본 필수)으로 둔다. 다른 값은 `extra`로 준다
 */
const video = (
  videoId: string,
  hasCaptions: boolean,
  transcript = '',
  extra: Record<string, unknown> = {},
): JSONContent => ({
  type: 'kaslVideo',
  attrs: {
    provider: 'youtube',
    videoId,
    title: `영상 ${videoId}`,
    sound: hasCaptions ? 'speech' : 'none',
    hasCaptions,
    description: hasCaptions ? 'in-audio' : null,
    transcript,
    ...extra,
  },
});

const BOLD: Mark = { type: 'bold' };
const ITALIC: Mark = { type: 'italic' };
const link = (href: string, newWindow = false): Mark => ({
  type: 'link',
  attrs: { href, newWindow },
});
const color = (value: string): Mark => ({ type: 'textColor', attrs: { color: value } });
const lang = (value: string): Mark => ({ type: 'lang', attrs: { lang: value } });
/** 꾸민 글자. 꾸밈을 적은 순서와 상관없이 저장본의 중첩 순서는 문서 구조(schema)가 정한다 */
const text = (value: string, ...marks: Mark[]): JSONContent => ({
  type: 'text',
  text: value,
  marks,
});

/* ---------- 견본에 쓰는 값 (지어낸 것이다) ---------- */

// 흰 배경에서 본문 글자 기준(4.5:1)을 넘는 색
const GREEN = '#0a5c36';
const RED = '#b00020';

const PHOTO: EditorImageDescription = {
  fileId: '3f2b8c1e-aaaa-4bbb-8ccc-000000000001',
  altState: 'DESCRIBED',
  alt: '강당에 모인 참가자들이 발표를 듣고 있다',
  longDescription: '',
};
const ORNAMENT: EditorImageDescription = {
  fileId: '3f2b8c1e-aaaa-4bbb-8ccc-000000000002',
  altState: 'DECORATIVE',
  alt: '',
  longDescription: '',
};
const PENDING: EditorImageDescription = {
  fileId: '3f2b8c1e-aaaa-4bbb-8ccc-000000000003',
  altState: 'REQUESTED',
  alt: '',
  longDescription: '',
};
const CHART: EditorImageDescription = {
  fileId: 'f_chart-2026',
  altState: 'DESCRIBED',
  alt: '연도별 이용자 수 막대그래프',
  longDescription:
    '2023년 1,200명, 2024년 1,850명, 2025년 2,400명으로 해마다 늘었다. "어린이" 이용자가 가장 많이 늘었다 (<2배>).',
};

interface Fixture {
  name: string;
  /** 무엇을 담았는지 */
  covers: string;
  doc: JSONContent;
  /** 문서를 만든 뒤 에디터 명령으로 더 고친다 (도구 모음과 대화상자가 부르는 명령) */
  commands?: (editor: Editor) => void;
}

const FIXTURE_LIST: Fixture[] = [
  {
    name: 'empty',
    covers: '빈 본문: 빈 문단 하나뿐인 문서는 빈 글이 된다 (0바이트)',
    doc: doc(p()),
  },
  {
    name: 'trailing-paragraphs',
    covers: '끝의 빈 문단을 뗀 결과. 가운데의 빈 문단과 구분선 뒤의 빈 문단',
    doc: doc(p('첫 문단'), p(), p('빈 문단 다음 문단'), hr, p(), p()),
  },
  {
    name: 'text',
    covers: '문단, 제목 h2·h3·h4, 굵게·기울임과 겹침, 줄 나눔, 구분선, 빈 문단·빈 제목',
    doc: doc(
      h(2, ['큰 제목']),
      p('보통 글자와 ', text('굵은 글자', BOLD), ', ', text('기울인 글자', ITALIC), '.'),
      p(
        text('굵게만 ', BOLD),
        text('굵고 기울임', BOLD, ITALIC),
        text(' 기울임만', ITALIC),
        ' 그리고 ',
        text('전부 굵고 기울임', ITALIC, BOLD),
      ),
      h(3, ['가운데 제목 ', text('굵은 부분', BOLD)]),
      p('첫째 줄', br, '둘째 줄', br, br, '한 줄 띄고 넷째 줄'),
      p(text('굵은 글자 안의', BOLD), { ...br, marks: [BOLD] }, text('줄 나눔', BOLD)),
      p('줄 나눔으로 끝나는 문단', br),
      h(4, ['작은 제목 ', text('기울인 부분', ITALIC)]),
      hr,
      p(),
      p('빈 문단 다음'),
      hr,
      hr,
      h(4, []),
      p('빈 제목 다음. 마지막 문단'),
    ),
  },
  {
    name: 'lists',
    covers: '글머리 목록, 번호 목록(start), 중첩, 항목 안의 문단 여러 개·인용·구분선·제목, 빈 항목',
    doc: doc(
      ul([li(p('하나')), li(p('둘 ', text('굵게', BOLD))), li(p('셋'))]),
      ol([li(p('첫째')), li(p('둘째'))]),
      ol([li(p('다섯째')), li(p('여섯째'))], { start: 5 }),
      ol([li(p('시작 번호 1은 속성으로 나가지 않는다'))], { start: 1 }),
      ol([li(p('가장 큰 시작 번호'))], { start: 9999 }),
      ul([
        li(
          p('바깥 항목'),
          ol([li(p('안쪽 번호 항목'), ul([li(p('세 단계 안쪽'))])), li(p('안쪽 둘째'))], {
            start: 3,
          }),
        ),
        li(p('항목 안의 첫 문단'), p('항목 안의 둘째 문단'), p()),
        li(p('문단 뒤에 목록 둘'), ul([li(p('가'))]), ol([li(p('나'))])),
        li(p()),
        li(
          p('인용과 구분선, 제목이 든 항목'),
          quote([p('항목 안 인용')]),
          hr,
          h(3, ['항목 안 제목']),
        ),
      ]),
    ),
  },
  {
    name: 'blockquote',
    covers: '인용: 문단, 목록, 제목, 구분선, 인용 안의 인용',
    doc: doc(
      quote([p('인용한 문단 하나')]),
      quote([
        p('첫 문단 ', text('굵게', BOLD)),
        p('둘째 문단', br, '줄 나눔'),
        ul([li(p('인용 안 목록')), li(p('둘째 항목'))]),
        ol([li(p('인용 안 번호 목록'))], { start: 2 }),
        h(3, ['인용 안 제목']),
        hr,
        quote([p('인용 안의 인용')]),
      ]),
      p('인용 다음 문단'),
    ),
  },
  {
    name: 'table',
    covers:
      '표: 제목만 / 제목+요약, 제목 칸(행·열), colspan·rowspan, 칸 안의 문단 여러 개·목록·꾸민 글자, 빈 칸',
    doc: doc(
      table('제목만 있는 표', '', [
        tr(th([p('구분')]), th([p('요금')])),
        tr(td([p('어른')]), td([p('4,000원')])),
      ]),
      table('이용 요금', '첫 행은 이용자 구분, 첫 열은 시간대', [
        tr(th([p('시간대')], { rowspan: 2 }), th([p('요금')], { colspan: 2 }), th([p('비고')])),
        tr(th([p('어른')]), th([p('어린이')]), th([p()])),
        tr(
          th([p('오전')]),
          td([p('4,000원'), p('(', text('단체', BOLD), ' 3,000원)')]),
          td([p('2,000원')]),
          td([p('월요일은 쉽니다', br, '공휴일 제외')], { rowspan: 2 }),
        ),
        tr(
          th([p('오후')]),
          td([ul([li(p('평일 5,000원')), li(p('주말 6,000원'), ol([li(p('예약 필수'))]))])], {
            colspan: 2,
          }),
        ),
        tr(
          th([p('문의')]),
          td(
            [
              p(text('시설 관리 담당', link('/contact'))),
              p(),
              ol([li(p('전화')), li(p('방문'))], { start: 2 }),
            ],
            { colspan: 3, rowspan: 1 },
          ),
        ),
      ]),
      table('가장 작은 표', '', [tr(th([p('칸 하나')]))]),
      table('크게 합친 칸', '', [
        tr(th([p('열두 칸을 합친 제목')], { colspan: 12, rowspan: 1 })),
        tr(...Array.from({ length: 12 }, (_, index) => td([p(String(index + 1))]))),
      ]),
    ),
  },
  {
    name: 'links',
    covers:
      '링크: http·https, 새 창(target+rel), mailto·tel·/경로·#닻, 주소 안의 &와 한글, 꾸밈과 겹침',
    doc: doc(
      p(
        text('보통 링크', link('https://example.org/notice/1')),
        ' ',
        text('http 링크', link('http://example.org/')),
        ' ',
        text('새 창 링크', link('https://example.org/files/guide', true)),
      ),
      p(
        text('메일 보내기', link('mailto:help@example.org')),
        ' ',
        text('제목이 든 메일', link('mailto:help@example.org?subject=%EB%AC%B8%EC%9D%98&body=hi')),
        ' ',
        text('전화 걸기', link('tel:+82-2-000-0000')),
      ),
      p(
        text('사이트 안 경로', link('/about/history')),
        ' ',
        text('맨 위', link('/')),
        ' ',
        text('이 쪽의 자리', link('#schedule')),
        ' ',
        text('다른 쪽의 자리', link('/about#map', true)),
      ),
      p(
        text('물음표와 &', link('https://example.org/search?q=a&page=2&sort=new#top')),
        ' ',
        text('한글 주소', link('/소개/오시는길?탭=버스')),
        ' ',
        text('대문자 스킴', link('HTTPS://EXAMPLE.ORG/A')),
      ),
      p(
        text('굵은 링크', BOLD, link('/bold')),
        ' ',
        text('링크의 앞쪽은 보통이고 ', link('/partial')),
        text('뒤쪽만 굵고 기울임', link('/partial'), BOLD, ITALIC),
        ' ',
        text('굵은 글자 안에 ', BOLD),
        text('링크', BOLD, link('/inside-bold', true)),
        text(' 가 든 경우', BOLD),
      ),
      p(text('붙어 있는 링크 하나', link('/one')), text('붙어 있는 링크 둘', link('/two'))),
      h(3, [text('제목 안의 링크', link('/heading'))]),
      p(
        text('링크 안의', link('/break')),
        { ...br, marks: [link('/break')] },
        text('줄 나눔', link('/break')),
      ),
    ),
  },
  {
    name: 'color-lang',
    covers:
      '글자 색 span[data-kasl-color], 언어 span[lang], 블록의 lang(문단·제목·목록·인용), 색·언어·굵게·기울임·링크의 겹침',
    doc: doc(
      p(text('초록 글자', color(GREEN)), ' ', text('빨간 글자', color(RED)), ' 보통 글자'),
      p(
        '영어 낱말 ',
        text('accessibility', lang('en')),
        ', 일본어 ',
        text('日本語', lang('ja')),
        '.',
      ),
      p(
        text('zh-Hans 简体', lang('zh-Hans')),
        ' ',
        text('en-US color', lang('en-US')),
        ' ',
        text('es-419', lang('es-419')),
      ),
      p(text('green text', color(GREEN), lang('en')), ' 색과 언어를 함께'),
      p(
        text(
          'all five marks',
          link('https://example.org/en', true),
          BOLD,
          ITALIC,
          color(RED),
          lang('en'),
        ),
        ' 다섯 가지를 모두 겹침',
      ),
      p(
        text('굵게 ', BOLD),
        text('굵고 초록 ', BOLD, color(GREEN)),
        text('bold green English', BOLD, color(GREEN), lang('en')),
        text(' green English', color(GREEN), lang('en')),
        text(' English only', lang('en')),
      ),
      p(
        text('색 안에서 언어가 ', color(RED)),
        text('change', color(RED), lang('en')),
        text('変わる', color(RED), lang('ja')),
        text(' 바뀐다', color(RED)),
      ),
      p(
        text('same language, ', lang('en')),
        text('green', lang('en'), color(GREEN)),
        text(' then ', lang('en')),
        text('red', lang('en'), color(RED)),
      ),
      p(text('색이 다른 글자가', color(GREEN)), text('붙어 있다', color(RED))),
      pLang('en', 'A paragraph in English with ', text('한국어', lang('ko')), ' inside.'),
      h(2, ['Heading two ', text('in green', color(GREEN))], 'en'),
      h(3, ['見出し'], 'ja'),
      h(4, ['Titre'], 'fr'),
      ul([li(p('English list item')), li(pLang('ja', '日本語の項目'))], 'en'),
      ol([li(p('Numbered item'))], { start: 4, lang: 'en' }),
      ol([li(p('Elemento numerado'))], { lang: 'es' }),
      quote([p('A quotation.'), pLang('de', 'Ein Zitat.')], 'en'),
    ),
  },
  {
    name: 'images',
    covers:
      '이미지 img[data-kasl-file]: 설명 있음·장식·설명 요청·긴 설명, 같은 파일 두 번, 인용·목록·표 칸 안의 이미지. 설명은 images.json',
    doc: doc(
      p('설명이 있는 이미지'),
      image(PHOTO),
      p('장식 이미지'),
      image(ORNAMENT),
      p('설명을 요청한 이미지와 긴 설명이 있는 이미지가 붙어 있다'),
      image(PENDING),
      image(CHART),
      p('같은 파일을 한 번 더'),
      image(PHOTO),
      quote([p('인용 안의 이미지'), image(ORNAMENT)]),
      ul([li(p('항목 안의 이미지'), image(CHART))]),
      table('이미지가 든 표', '', [
        tr(th([p('사진')]), th([p('설명')])),
        tr(td([image(PHOTO)]), td([p('칸에 이미지만')])),
        tr(
          td([p('글 다음에 이미지'), image(CHART), p('이미지 다음 글')]),
          td([image(ORNAMENT), image(PHOTO)]),
        ),
      ]),
      p('이미지로 끝나는 문서'),
      image(CHART),
    ),
  },
  {
    name: 'video',
    covers:
      '동영상 div[data-kasl-video]: 자막 true·대본 있음 / 자막 true·대본 없음 / 소리 없음·대본 있음, 인용·목록 안, 음악·효과음만, 화면 해설 ①②③④, 제목의 빈칸 정리',
    doc: doc(
      p('자막도 대본도 있는 동영상'),
      video('dQw4w9WgXcQ', true, '안녕하세요. 올해 행사 일정을 안내합니다.'),
      p('자막만 있는 동영상'),
      video('abc-DEF_123', true),
      p('자막은 없고 대본이 있는 동영상'),
      video('Zz0_9-xY', false, '대본: "첫째", 접수 & 확인 <둘째> 발표.'),
      quote([video('quoted00001', true)]),
      ul([li(p('항목 안의 동영상'), video('listed00001', true, '항목 안 대본'))]),
      video('music000001', false, '바다와 산의 풍경이 이어진다.', {
        sound: 'music',
        description: 'separate',
        describedProvider: 'youtube',
        describedVideoId: 'musicDesc01',
        describedCaptions: true,
      }),
      video('notneeded01', true, '', { description: 'none-needed', title: '  인사말 \n 영상  ' }),
      video('talking0001', true, '원장이 사무실에서 인사한다.', { description: 'talking-head' }),
      video('lastone0001', true),
    ),
  },
  {
    name: 'escaping',
    covers:
      '특수문자의 이스케이프: & < > 따옴표, 줄바꿈 없는 공백, 이모지, 한글·한자, 속성 값 안의 & 와 따옴표',
    doc: doc(
      p('R&D 예산 < 10% > 5%, "큰따옴표"와 \'작은따옴표\', 3 < 4 && 5 > 4'),
      p('이미 이스케이프한 것처럼 보이는 글자: &amp; &lt;b&gt; &nbsp; &#39; &quot;'),
      p('태그처럼 보이는 글자: <script>alert(1)</script> <b>굵게 아님</b> </p>'),
      p('줄바꿈 없는 공백:\u00a0앞뒤\u00a0\u00a0둘, 가운뎃점·말줄임표… 긴 줄표 — 낫표 「」 ‘’ “”'),
      p(
        '이모지 😀 👨\u200d👩\u200d👧\u200d👦 🇰🇷 👍🏽, 한자 漢字, 일본어 かな, 옛한글 ᄒᆞᆫ글, 전각 ＡＢＣ\u3000전각 공백, 폭 없는 공백 가\u200b나, 부드러운 붙임표 다\u00ad라',
      ),
      p(text('굵은 & < > "', BOLD), text(' 기울인 & < > "', ITALIC)),
      p(
        text('주소 안의 &와 따옴표', link('/search?a=1&b=2&q="quoted"&c=\'single\'')),
        ' ',
        text('& < > 가 든 링크 글자', link('https://example.org/?x=1&amp=2')),
      ),
      h(2, ['제목의 & < > "']),
      ul([li(p('항목의 & < > "'))]),
      table('표 제목의 & < > " 😀', '요약의 & < > " \'', [tr(th([p('칸의 & < > "')]))]),
      video('escape00001', true, '대본의 & < > " \' 😀', { title: '제목의 & < > " \' 😀' }),
    ),
  },
  {
    name: 'kitchen-sink',
    covers: '모든 노드·마크·속성을 한 문서에. 이미지 설명은 kitchen-sink.json',
    doc: doc(
      h(2, ['2026년 상반기 사업 안내']),
      p(
        '첫 문단. ',
        text('굵게', BOLD),
        ', ',
        text('기울임', ITALIC),
        ', ',
        text('굵고 기울임', BOLD, ITALIC),
        ', ',
        text('사이트 안 링크', link('/programs')),
        ', ',
        text('새 창 링크', link('https://example.org/apply?year=2026&lang=ko', true)),
        '.',
        br,
        '둘째 줄에는 ',
        text('초록 글자', color(GREEN)),
        '와 ',
        text('English', lang('en')),
        ', ',
        text('bold green link', link('#schedule'), BOLD, color(GREEN), lang('en')),
        '.',
      ),
      pLang('en', 'An English paragraph: R&D < 10% & "quotes" 😀'),
      h(3, ['Schedule'], 'en'),
      ul([
        li(p('접수: 3월 2일 ~ 3월 20일'), ol([li(p('온라인')), li(p('방문'))], { start: 2 })),
        li(p('발표: 4월 1일'), p('문의는 ', text('메일', link('mailto:help@example.org')), '로')),
      ]),
      ol([li(p('신청서 작성')), li(p('서류 제출'))], { start: 10, lang: 'ko' }),
      quote([p('“모두가 쓸 수 있는 웹”'), ul([li(p('인용 안 목록'))]), image(ORNAMENT)], 'ko'),
      hr,
      h(4, ['일정표']),
      table('상반기 일정', '첫 행은 월, 첫 열은 구분', [
        tr(th([p('구분')], { rowspan: 2 }), th([p('1분기')], { colspan: 2 })),
        tr(th([p('2월')]), th([p('3월')])),
        tr(th([p('교육')]), td([p('기초 과정'), ul([li(p('주 2회'))])]), td([image(CHART)])),
        tr(
          th([p('행사')]),
          td([p(text('설명회', BOLD), br, text('전화 문의', link('tel:+82-2-000-0000')))], {
            colspan: 2,
          }),
        ),
      ]),
      image(PHOTO),
      image(PENDING),
      video('dQw4w9WgXcQ', true, '행사 소개 영상입니다. 접수 방법과 일정을 설명합니다.'),
      video('nocaption01', false, '자막 없는 영상의 대본'),
      video('captions001', true),
      p('마지막 문단'),
      image(PHOTO),
      p(),
    ),
  },
  {
    name: 'commands',
    covers:
      '도구 모음과 대화상자가 부르는 명령으로 만든 문서: 제목, 꾸밈, 색, 언어, 링크, 줄 나눔, 목록, 인용, 구분선, 표 병합, 이미지, 동영상',
    doc: doc(p()),
    commands: (editor) => {
      const toEnd = () => editor.commands.setTextSelection(Selection.atEnd(editor.state.doc).from);
      /** 문서 끝에 문단을 더하고 커서를 그 끝에 둔다. 에디터가 끝에 붙여 둔 빈 문단이 있으면 거기에 쓴다 */
      const append = (value: string) => {
        toEnd();
        const { $from } = editor.state.selection;
        if (
          $from.depth === 1 &&
          $from.parent.type.name === 'paragraph' &&
          $from.parent.childCount === 0
        ) {
          editor.commands.insertContent(value);
        } else {
          editor.commands.insertContentAt(editor.state.doc.content.size, p(value));
          toEnd();
        }
      };
      /** 글자를 찾아 고른다 */
      const select = (needle: string) => {
        let from = -1;
        editor.state.doc.descendants((node, pos) => {
          const at = node.isText ? (node.text ?? '').indexOf(needle) : -1;
          if (from < 0 && at >= 0) from = pos + at;
        });
        if (from < 0) throw new Error(`글자가 없습니다: ${needle}`);
        editor.commands.setTextSelection({ from, to: from + needle.length });
      };
      const run = (done: boolean) => {
        if (!done) throw new Error('명령이 실행되지 않았습니다');
      };

      run(editor.commands.insertContent('명령으로 만든 제목'));
      run(editor.commands.setHeading({ level: 2 }));

      append('보통 굵게 기울임 둘다 초록 English 링크 새창');
      select('굵게');
      run(editor.commands.toggleBold());
      select('기울임');
      run(editor.commands.toggleItalic());
      select('둘다');
      run(editor.chain().toggleItalic().toggleBold().run());
      select('초록');
      run(editor.commands.setMark('textColor', { color: GREEN }));
      select('English');
      run(
        editor.chain().setMark('lang', { lang: 'en' }).setMark('textColor', { color: RED }).run(),
      );
      select('링크');
      run(editor.commands.setMark('link', { href: '/programs', newWindow: false }));
      select('새창');
      run(editor.commands.setMark('link', { href: 'https://example.org/', newWindow: true }));

      append('첫째 줄둘째 줄');
      select('둘째 줄');
      editor.commands.setTextSelection(editor.state.selection.from);
      run(editor.commands.setHardBreak());

      append('A paragraph in English');
      run(editor.commands.setBlockLang('en'));
      append('작은 제목');
      run(editor.chain().setHeading({ level: 3 }).setBlockLang('ja').run());

      append('하나');
      run(editor.commands.toggleBulletList());
      run(editor.commands.splitListItem('listItem'));
      run(editor.commands.insertContent('하나의 아래'));
      run(editor.commands.sinkListItem('listItem'));

      append('셋');
      run(editor.commands.toggleOrderedList());
      run(editor.commands.updateAttributes('orderedList', { start: 3 }));

      append('인용한 글');
      run(editor.commands.toggleBlockquote());

      append('구분선 앞');
      run(editor.commands.setHorizontalRule());

      // 표 대화상자와 같은 순서: 표를 넣고 제목과 요약을 적는다
      run(
        editor
          .chain()
          .insertTable({ rows: 3, cols: 3, withHeaderRow: true })
          .command(({ tr: transaction }) => {
            const { $from } = transaction.selection;
            for (let depth = $from.depth; depth > 0; depth -= 1) {
              if ($from.node(depth).type.name === 'table') {
                transaction.setNodeAttribute($from.before(depth), 'title', '명령으로 만든 표');
                transaction.setNodeAttribute($from.before(depth), 'summary', '첫 행은 제목 칸');
                return true;
              }
            }
            return false;
          })
          .run(),
      );
      run(editor.commands.insertContent('가'));
      run(editor.commands.mergeWithNeighbor('right'));
      run(editor.commands.goToNextCell());
      run(editor.commands.insertContent('나'));
      run(editor.commands.goToNextCell());
      run(editor.commands.insertContent('다'));
      run(editor.commands.mergeWithNeighbor('down'));
      run(editor.commands.goToNextCell());
      run(editor.commands.toggleHeaderCell());
      run(editor.commands.insertContent('라'));

      // 이미지·동영상 대화상자와 같은 모양으로 넣는다
      toEnd();
      run(editor.commands.insertContent(image(PHOTO)));
      toEnd();
      run(
        editor.commands.insertContent(video('dQw4w9WgXcQ', false, '명령으로 넣은 동영상의 대본')),
      );
    },
  },
  {
    name: 'whitespace',
    covers:
      '빈칸: 문단 앞뒤의 빈칸, 이어진 빈칸, 꾸밈 경계와 줄 나눔 옆의 빈칸, 빈칸뿐인 문단, 탭과 줄바꿈. 저장본에서 정리된다(다시 불러와도 같다)',
    doc: doc(
      p('끝에 빈칸 하나 '),
      p(' 앞에 빈칸 하나'),
      p('가운데  빈칸 둘과   셋'),
      p(text('굵은 글자 끝의 빈칸 ', BOLD), ' 그리고 보통 글자 앞의 빈칸'),
      p(text(' 굵은 글자의 앞뒤 빈칸 ', BOLD)),
      p('줄 나눔 앞의 빈칸 ', br, ' 줄 나눔 뒤의 빈칸'),
      p(' '),
      h(2, ['제목 끝의 빈칸 ']),
      ul([li(p('항목 끝의 빈칸 '))]),
      table('표', '', [tr(th([p('칸 끝의 빈칸 ')]))]),
      p('탭\t과 줄바꿈\n이 든 글자'),
      p(text(' ', BOLD), '빈칸뿐인 굵은 글자 다음'),
      p('줄바꿈 없는\u00a0공백은 \u00a0그대로\u00a0'),
      p(' '),
    ),
  },
  {
    name: 'video-transcript',
    covers:
      '여러 줄 대본, 이어진 빈칸·탭·줄바꿈 없는 공백이 든 대본(그대로 둔다), 앞뒤의 빈칸과 빈 줄(뗀다)',
    doc: doc(
      video('multiline01', true, '첫째 줄\n둘째 줄\n\n한 줄 띄고 넷째 줄'),
      video('spaces00001', false, '빈칸  둘과\t탭'),
      video('nbsp0000001', true, '줄바꿈\u00a0없는\u00a0\u00a0공백'),
      video('edges000001', true, '\n\n  앞뒤에 빈 줄과 빈칸\r\n둘째 줄 \n\n'),
      video('blankonly01', true, ' \n\t\n'),
    ),
  },
  {
    name: 'table-title',
    covers: '표 제목·요약의 이어진 빈칸(한 칸으로)과 앞뒤 빈칸(뗀다), 줄바꿈 없는 공백(그대로)',
    doc: doc(
      table('빈칸  둘이 든 제목', '요약의   빈칸 셋', [tr(th([p('칸')]))]),
      table('줄바꿈 없는\u00a0공백 제목', '요약의\u00a0\u00a0공백', [tr(th([p('칸')]))]),
      table('  앞뒤 빈칸이 든 제목 ', ' \t ', [tr(th([p('칸')]))]),
    ),
  },
  {
    name: 'trailing-lang-paragraph',
    covers: '끝에 놓인 lang 있는 빈 문단도 뗀다. 가운데의 lang 있는 빈 문단은 남는다',
    doc: doc(
      p('글'),
      { type: 'paragraph', attrs: { lang: 'en' } },
      p('가운데 빈 문단 다음'),
      { type: 'paragraph', attrs: { lang: 'en' } },
      p(),
      { type: 'paragraph', attrs: { lang: 'ja' } },
    ),
  },
];

const read = (file: string): string | null =>
  existsSync(path.join(FIXTURES, file)) ? readFileSync(path.join(FIXTURES, file), 'utf8') : null;

/** 견본 파일과 비교한다. `KASL_UPDATE_FIXTURES=1`이면 다르거나 없을 때 다시 쓴다 */
function expectFixture(file: string, actual: string): void {
  if (UPDATE && read(file) !== actual) {
    mkdirSync(FIXTURES, { recursive: true });
    writeFileSync(path.join(FIXTURES, file), actual, 'utf8');
  }
  expect(
    read(file),
    `${file} (견본을 다시 쓰는 방법은 이 테스트 파일의 머리 주석에 있습니다)`,
  ).toBe(actual);
}

function build(fixture: Fixture) {
  const editor = createEditor(fixture.doc);
  fixture.commands?.(editor);
  return snapshot(editor);
}

const imagesJson = (images: readonly EditorImageDescription[]): string =>
  `${JSON.stringify(images, null, 2)}\n`;

describe('에디터 저장본의 견본', () => {
  it.each(FIXTURE_LIST)('$name: $covers', (fixture) => {
    const { html, images, canSave } = build(fixture);

    expectFixture(`${fixture.name}.html`, html);
    if (images.length > 0) expectFixture(`${fixture.name}.json`, imagesJson(images));
    else expect(read(`${fixture.name}.json`)).toBeNull();
    // 견본은 모두 화면이 저장을 막지 않는 본문이다(저장 전 검사에 오류가 없다)
    expect(canSave).toBe(true);
  });

  it.each(FIXTURE_LIST)('$name: 프론트 허용 목록(checkAllowlist)을 지킨다', (fixture) => {
    const { html } = build(fixture);

    expect(checkAllowlist(html)).toEqual([]);
  });

  it.each(FIXTURE_LIST)('$name: 저장본 → 불러오기 → 저장본', (fixture) => {
    const first = build(fixture);

    const second = snapshot(createEditor(first.html, first.images));

    // 다시 불러와도 한 글자도 달라지지 않는다(달라지면 열기만 해도 "바뀐 글"이 된다)
    expect(second.html).toBe(first.html);
    expect(second.images).toEqual(first.images);
  });

  it('견본 폴더에는 목록에 있는 파일만 있다', () => {
    const expected = FIXTURE_LIST.flatMap((fixture) => {
      const { images } = build(fixture);
      return images.length > 0
        ? [`${fixture.name}.html`, `${fixture.name}.json`]
        : [`${fixture.name}.html`];
    });

    expect(readdirSync(FIXTURES).sort()).toEqual(expected.sort());
  });
});
