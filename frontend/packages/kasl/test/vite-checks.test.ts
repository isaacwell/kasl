/// <reference types="vite/client" />
import { createHash } from 'node:crypto';
import { describe, expect, it } from 'vitest';
import {
  type ChunkInfo,
  checkFirstLoad,
  checkPrerendered,
  checkPublicTemplate,
  checkBusinessInfo,
  checkSiteMapLink,
  emptyEnglishMessages,
  fillPrerenderTemplate,
  findAdminLeaks,
  findAdminMessageLeaks,
  findEditorLeaks,
  findInlineScripts,
  firstLoadSize,
  htmlEntryFiles,
  inlineScriptHash,
} from '../src/vite/checks.ts';
import { kaslAdminI18n } from '../src/admin/messages/index.ts';
import { koAdmin } from '../src/admin/messages/ko.ts';
import { kaslI18n } from '../src/i18n/messages/index.ts';
import { ko } from '../src/i18n/messages/ko.ts';
import { koAiAdmin } from '../src/ai/admin/messages/ko.ts';
import { aiI18n } from '../src/ai/messages/index.ts';
import { koAi } from '../src/ai/messages/ko.ts';
import { koBoardAdmin } from '../src/board/admin/messages/ko.ts';
import { koBoard } from '../src/board/messages/ko.ts';
import { memberAdminI18n } from '../src/member/admin/messages/index.ts';
import { koMemberAdmin } from '../src/member/admin/messages/ko.ts';
import { koMember } from '../src/member/messages/ko.ts';
import { koCommentAdmin } from '../src/comment/admin/messages/ko.ts';
import { koComment } from '../src/comment/messages/ko.ts';
import { koCommerceAdmin } from '../src/commerce/admin/messages/ko.ts';
import { koCommerce } from '../src/commerce/messages/ko.ts';
import { koSubscriptionAdmin } from '../src/commerce/subscription/admin/messages/ko.ts';
import { koSubscription } from '../src/commerce/subscription/messages/ko.ts';
import { koReportsAdmin } from '../src/moderation/admin/messages/ko.ts';
import { koLegalRequests } from '../src/moderation/admin/messages/legal-ko.ts';
import { koReport } from '../src/moderation/messages/ko.ts';
import { koDevGuide } from '../src/site-ui/messages/ko.dev-guide.ts';
import { koSiteUi } from '../src/site-ui/messages/ko.ts';
import { koDiff } from '../src/ui/diff/messages/ko.ts';

const TEMPLATE = `<!doctype html>
<html lang="ko">
  <head>
    <meta name="color-scheme" content="light dark" />
    <script>(function(){var a=1})()</script>
    <!--kasl:head-->
    <script type="module" crossorigin src="/assets/index-abc.js"></script>
    <link rel="modulepreload" crossorigin href="/assets/shared-def.js">
    <link rel="stylesheet" crossorigin href="/assets/index-ghi.css">
  </head>
  <body>
    <div id="root"><!--kasl:body--></div>
    <!--kasl:data-->
  </body>
</html>`;

describe('inlineScriptHash', () => {
  it('실제 HTML의 인라인 스크립트 내용으로 sha256을 계산한다', () => {
    const expected = createHash('sha256').update('(function(){var a=1})()').digest('base64');

    expect(inlineScriptHash(TEMPLATE, 'index.html')).toBe(`sha256-${expected}`);
  });

  it('초기 데이터와 JSON-LD는 인라인 스크립트로 세지 않는다', () => {
    const html = TEMPLATE.replace(
      '<!--kasl:data-->',
      '<script type="application/json" id="kasl-data">{}</script>' +
        '<script type="application/ld+json">{}</script>',
    );

    expect(findInlineScripts(html)).toEqual(['(function(){var a=1})()']);
  });

  it('인라인 스크립트가 둘이면 던진다 (CSP는 하나만 허용)', () => {
    const html = TEMPLATE.replace('<!--kasl:head-->', '<script>alert(1)</script>');

    expect(() => inlineScriptHash(html, 'index.html')).toThrow(/인라인 스크립트가 2개/);
  });

  it('인라인 스크립트가 없으면 던진다', () => {
    const html = TEMPLATE.replace('<script>(function(){var a=1})()</script>', '');

    expect(() => inlineScriptHash(html, 'index.html')).toThrow(/인라인 스크립트가 0개/);
  });

  it('<style> 블록이 있으면 던진다', () => {
    const html = TEMPLATE.replace('<!--kasl:head-->', '<style>p{}</style>');

    expect(() => inlineScriptHash(html, 'index.html')).toThrow(/<style> 블록/);
  });
});

describe('checkPublicTemplate', () => {
  it('서버가 채울 자리가 모두 있으면 문제가 없다', () => {
    expect(checkPublicTemplate(TEMPLATE, 'index.html')).toEqual([]);
  });

  it.each(['<!--kasl:head-->', '<!--kasl:data-->', '<div id="root"><!--kasl:body--></div>'])(
    '%s 자리가 없으면 문제다',
    (mark) => {
      const problems = checkPublicTemplate(TEMPLATE.replace(mark, ''), 'index.html');

      expect(problems).toEqual([`index.html: ${mark} 자리가 없습니다`]);
    },
  );

  it('<html lang>이 없으면 문제다', () => {
    const problems = checkPublicTemplate(TEMPLATE.replace(' lang="ko"', ''), 'index.html');

    expect(problems).toEqual(['index.html: <html lang="…">이 없습니다']);
  });
});

describe('프리렌더 결과', () => {
  it('<script>나 <style>이 있으면 문제다 (CSP)', () => {
    expect(checkPrerendered('<h1>a</h1>', '/about')).toEqual([]);
    expect(checkPrerendered('<h1>a</h1><script>x</script>', '/about')).toHaveLength(1);
    expect(checkPrerendered('<style>p{}</style><h1>a</h1>', '/about')).toHaveLength(1);
  });

  it('폼은 method="post"이고 보내기 버튼이 disabled여야 한다: 준비되기 전에 보내면 입력한 값이 주소에 실린다', () => {
    const check = (html: string) => checkPrerendered(html, '/join');
    const method = expect.stringMatching(/^\/join: .*method="post"가 없습니다/) as string;
    const button = expect.stringMatching(/^\/join: .*보내기 버튼을 두고/) as string;
    const input = '<input name="email" value=""/>';
    const ready = '<button type="submit" disabled="" class="a">보내기</button>';

    expect(check(`<form method="post">${input}${ready}</form>`)).toEqual([]);
    expect(check(`<form>${input}${ready}</form>`)).toEqual([method]);
    // type이 없는 버튼도 보내기 버튼이고, 버튼이 없으면 Enter로 보내진다. disabled:… 클래스와 aria-disabled는 막지 못한다
    for (const open of [
      '<button class="disabled:x">보내기</button>',
      '<button type="submit" aria-disabled="true">보내기</button>',
      '<input type="submit" value="보내기"/>',
      '<button type="button">보기</button>',
      `${ready}<button type="submit">다른 보내기</button>`,
    ]) {
      expect(check(`<form method="post">${input}${open}</form>`), open).toEqual([button]);
    }
    // 폼 밖에서 form 속성으로 이은 보내기 버튼
    const outside = (attributes: string) =>
      check(
        `<form id="f" method="post">${input}</form><button type="submit" form="f"${attributes}>`,
      );
    expect(outside(' disabled=""')).toEqual([]);
    expect(outside('')).toEqual([button]);
    // 검색 폼은 GET을 직접 적으면 된다. 비밀번호 칸이 있으면 안 된다
    expect(check(`<form method="get">${input}<button>검색</button></form>`)).toEqual([]);
    expect(check(`<form method="get"><input type="password" name="p"/>${ready}</form>`)).toEqual([
      method,
    ]);
  });

  it('사이트의 페이지는 푸터에 사이트맵 링크가 있어야 한다: 복사한 배치가 빠뜨리면 문제다 (WCAG 2.4.5)', () => {
    expect(
      checkSiteMapLink('<main></main><footer><a href="/site-map">사이트맵</a></footer>', '/'),
    ).toEqual([]);
    expect(checkSiteMapLink('<footer><a href="/en/site-map">Site map</a></footer>', '/en')).toEqual(
      [],
    );
    // 본문에만 있으면 안 된다: 모든 페이지의 같은 자리(푸터)에 있어야 한다
    expect(
      checkSiteMapLink('<main><a href="/site-map">x</a></main><footer></footer>', '/about'),
    ).toEqual([expect.stringMatching(/^\/about: 푸터에 사이트맵 링크/)]);
    expect(checkSiteMapLink('<main></main>', '/about')).toHaveLength(1);
  });

  it('파는 사이트의 페이지는 푸터에 사업자 정보와 이용약관 링크가 있어야 한다 (전자상거래법 제10조 ①)', () => {
    const footer = (body: string) => `<main></main><footer>${body}</footer>`;
    const info = '<div data-kasl-business-info=""></div>';
    const terms = '<a href="/terms">이용약관</a>';
    expect(checkBusinessInfo(footer(info + terms), '/')).toEqual([]);
    expect(checkBusinessInfo(footer(`${info}<a href="/en/terms">Terms</a>`), '/en')).toEqual([]);
    expect(checkBusinessInfo(footer(terms), '/')).toEqual([
      expect.stringMatching(/^\/: 푸터에 사업자 정보가 없습니다.*<BusinessInfo \/>/),
    ]);
    expect(checkBusinessInfo(footer(info), '/')).toEqual([
      expect.stringMatching(/^\/: 푸터에 이용약관 링크/),
    ]);
    // 본문에만 있으면 안 된다
    expect(checkBusinessInfo(`<main>${info}${terms}</main><footer></footer>`, '/')).toHaveLength(2);
  });

  it('사이트맵 링크 검사는 마지막 푸터만 보고, 주소가 정확히 사이트맵이어야 한다', () => {
    const page = (footer: string) =>
      `<main><footer>글의 바닥글</footer></main><footer>${footer}</footer>`;
    // 본문 안의 앞선 <footer>에 있는 링크는 세지 않는다
    expect(
      checkSiteMapLink(
        '<main><footer><a href="/site-map">x</a></footer></main><footer></footer>',
        '/',
      ),
    ).toHaveLength(1);
    expect(checkSiteMapLink(page('<a href="/site-map">x</a>'), '/')).toEqual([]);
    expect(checkSiteMapLink(page('<a href="/en/site-map">x</a>'), '/en')).toEqual([]);
    expect(
      checkSiteMapLink(page('<a href="https://other.example/site-map">x</a>'), '/'),
    ).toHaveLength(1);
    expect(checkSiteMapLink(page('<a href="/board/x/site-map">x</a>'), '/')).toHaveLength(1);
    expect(checkSiteMapLink(page('<a href="/site-map/old">x</a>'), '/')).toHaveLength(1);
    expect(checkSiteMapLink(page('<a data-href="/site-map">x</a>'), '/')).toHaveLength(1);
    expect(checkSiteMapLink(page(''), '/')[0]).toContain('defineSite({ layout })');
  });

  it('style 속성은 허용한다', () => {
    expect(checkPrerendered('<h1 style="opacity:1">a</h1>', '/about')).toEqual([]);
  });

  it('본문을 넣고 언어와 이어서 동작하는 표시를 남긴다', () => {
    const page = fillPrerenderTemplate(TEMPLATE, '<h1>About $& us</h1>', 'zh-Hans');

    expect(page).toContain('<html lang="zh-Hans">');
    expect(page).toContain(
      '<div id="root" data-kasl-render="prerender"><h1>About $& us</h1></div>',
    );
    expect(page).toContain('<!--kasl:head-->');
  });
});

describe('findAdminLeaks', () => {
  const chunk = (modules: string[], imports: string[] = [], dynamicImports: string[] = []) =>
    ({ modules, imports, dynamicImports }) satisfies ChunkInfo;

  it('HTML이 불러오는 스크립트 파일을 찾는다 (미리 받기 포함)', () => {
    expect(htmlEntryFiles(TEMPLATE, '/')).toEqual(['assets/index-abc.js', 'assets/shared-def.js']);
  });

  it('공개 번들과 관리자 번들이 나뉘어 있으면 문제가 없다', () => {
    const chunks = {
      'assets/index.js': chunk(
        ['src/app/entry.tsx', 'src/features/notice/index.ts'],
        ['assets/shared.js'],
      ),
      'assets/shared.js': chunk(['node_modules/react/index.js']),
      'assets/admin.js': chunk(
        ['src/admin/entry.tsx', 'src/features/notice/admin/index.tsx'],
        ['assets/shared.js'],
      ),
    };

    expect(findAdminLeaks(['assets/index.js'], chunks)).toEqual([]);
  });

  it('공개 번들에 기능의 관리자 모듈이 들어 있으면 문제다', () => {
    const chunks = {
      'assets/index.js': chunk(['src/app/entry.tsx', 'src/features/notice/admin/index.tsx']),
    };

    expect(findAdminLeaks(['assets/index.js'], chunks)).toEqual([
      '공개 번들 assets/index.js에 관리자 모듈이 들어 있습니다: src/features/notice/admin/index.tsx',
    ]);
  });

  it('공유 번들이나 나중에 불러오는 번들로 닿아도 문제다', () => {
    const chunks = {
      'assets/index.js': chunk(['src/app/entry.tsx'], ['assets/shared.js'], ['assets/lazy.js']),
      'assets/shared.js': chunk(['../../dist/admin/index.js']),
      'assets/lazy.js': chunk(['src/admin/AdminOnly.tsx']),
    };

    expect(findAdminLeaks(['assets/index.js'], chunks)).toHaveLength(2);
  });

  it('이름에 admin이 들어 있을 뿐인 모듈은 문제가 아니다', () => {
    const chunks = {
      'assets/index.js': chunk(['src/features/administration/index.ts', 'src/ui/AdminBadge.tsx']),
    };

    expect(findAdminLeaks(['assets/index.js'], chunks)).toEqual([]);
  });
});

describe('findAdminMessageLeaks', () => {
  const chunk = (imports: string[] = [], dynamicImports: string[] = []) =>
    ({ modules: [], imports, dynamicImports }) satisfies ChunkInfo;
  const adminKeys = new Set(['kasl.admin.name', 'kasl.editor.bold']);

  it('공개 번들에 관리자 문구의 키가 없으면 문제가 없다', () => {
    const chunks = { 'assets/index.js': chunk(), 'assets/admin.js': chunk() };
    const code: Record<string, string> = {
      'assets/index.js': 'const a={"kasl.route.loading":"불러오는 중"};',
      'assets/admin.js': 'const b={"kasl.admin.name":"관리자"};',
    };

    expect(
      findAdminMessageLeaks(['assets/index.js'], chunks, (file) => code[file] ?? '', adminKeys),
    ).toEqual([]);
  });

  it('공개 번들이나 거기서 불러오는 번들에 관리자 문구의 키가 있으면 문제다', () => {
    const chunks = {
      'assets/index.js': chunk(['assets/shared.js'], ['assets/lazy.js']),
      'assets/shared.js': chunk(),
      'assets/lazy.js': chunk(),
    };
    const code: Record<string, string> = {
      'assets/index.js': 'x',
      'assets/shared.js': "t('kasl.admin.name')",
      'assets/lazy.js': 'const m={`kasl.editor.bold`:1}',
    };

    const problems = findAdminMessageLeaks(
      ['assets/index.js'],
      chunks,
      (file) => code[file] ?? '',
      adminKeys,
    );
    expect(problems).toHaveLength(2);
    expect(problems[0]).toContain('kasl.admin.name');
  });

  it('허용한 키는 문제로 보지 않고, 같은 번들의 다른 키는 그대로 잡는다', () => {
    const chunks = { 'assets/index.js': chunk() };
    const code = '"kasl.admin.name" "kasl.editor.bold"';

    const problems = findAdminMessageLeaks(
      ['assets/index.js'],
      chunks,
      () => code,
      adminKeys,
      new Set(['kasl.admin.name']),
    );
    expect(problems).toHaveLength(1);
    expect(problems[0]).toContain('kasl.editor.bold');
    expect(problems[0]).not.toContain('kasl.admin.name');
  });

  it('키의 앞부분만 같은 글자는 문제가 아니다', () => {
    const chunks = { 'assets/index.js': chunk() };
    const code = '"kasl.admin.name.short" "kasl.admin"';

    expect(findAdminMessageLeaks(['assets/index.js'], chunks, () => code, adminKeys)).toEqual([]);
  });
});

describe('findEditorLeaks', () => {
  const chunk = (imports: string[] = [], dynamicImports: string[] = [], modules: string[] = []) =>
    ({ modules, imports, dynamicImports }) satisfies ChunkInfo;
  const editorKeys = new Set(['kasl.editor.bold']);
  const impl = '/x/node_modules/@isaacwell/kasl/dist/editor/EditorImpl.js';

  it('편집기를 나중에 받는 묶음(동적 import)에만 두면 문제가 없다', () => {
    const chunks = {
      'index.js': chunk(['shared.js'], ['write.js']),
      'shared.js': chunk(),
      'write.js': chunk([], [], [impl]),
    };
    const code: Record<string, string> = { 'write.js': '"kasl.editor.bold"' };
    expect(findEditorLeaks(['index.js'], chunks, (file) => code[file] ?? '', editorKeys)).toEqual(
      [],
    );
  });

  it('편집기 모듈이나 편집기 문구가 처음에 받는 묶음에 들어가면 문제다', () => {
    const chunks = {
      'index.js': chunk(['shared.js', 'text.js']),
      'shared.js': chunk([], [], [impl]),
      'text.js': chunk(),
    };
    const problems = findEditorLeaks(
      ['index.js'],
      chunks,
      (file) => (file === 'text.js' ? 'const a={"kasl.editor.bold":"굵게"}' : ''),
      editorKeys,
    );
    expect(problems).toHaveLength(2);
    expect(problems[0]).toContain('EditorImpl.js');
    expect(problems[1]).toContain('kasl.editor.bold');
  });

  it('사이트가 자기 코드에 둔 editor 폴더는 보지 않는다', () => {
    const chunks = { 'index.js': chunk([], [], ['/site/src/features/x/editor/Panel.tsx']) };
    expect(findEditorLeaks(['index.js'], chunks, () => '', editorKeys)).toEqual([]);
  });
});

describe('emptyEnglishMessages', () => {
  const file = '/x/node_modules/@isaacwell/kasl/dist/member/messages/en.js';
  const code =
    "import { enMemberShell } from './en.shell.js';\nexport const enMember = {\n  ...enMemberShell,\n  'kasl.a': 'A',\n};\n";

  it('영어를 켜지 않은 사이트에서는 영어 사전이 비고, 내보내는 이름은 그대로다', () => {
    expect(emptyEnglishMessages(code, file, ['ko'])?.code).toBe('export const enMember = {};\n');
    expect(emptyEnglishMessages(code, file, ['ko', 'ja'])?.code).toBe(
      'export const enMember = {};\n',
    );
  });

  it('영어를 켠 사이트에서는 바꾸지 않는다(지역이 붙은 영어 포함)', () => {
    expect(emptyEnglishMessages(code, file, ['ko', 'en'])).toBeNull();
    expect(emptyEnglishMessages(code, file, ['ko', 'en-GB'])).toBeNull();
  });

  it('KASL의 영어 사전이 아닌 파일은 바꾸지 않는다: 한국어 사전, 사전의 묶음 파일, 사이트의 파일', () => {
    for (const other of [
      '/x/node_modules/@isaacwell/kasl/dist/member/messages/ko.js',
      '/x/node_modules/@isaacwell/kasl/dist/member/messages/index.js',
      '/x/node_modules/@isaacwell/kasl/dist/member/messages/shell.js',
      '/site/src/messages/en.ts',
    ]) {
      expect(emptyEnglishMessages(code, other, ['ko'])).toBeNull();
    }
  });

  it('KASL의 모든 영어 사전을 알아보고, 모든 이름을 비운다', () => {
    const files = import.meta.glob<string>('../src/**/messages/*en*.ts', {
      eager: true,
      query: '?raw',
      import: 'default',
    });
    const english = Object.entries(files).filter(([name]) =>
      /(?:^|[-/])en(?:\.|$)/.test(name.slice(name.lastIndexOf('/'))),
    );
    expect(english.length).toBeGreaterThan(20);
    for (const [name, source] of english) {
      const id = name.replace('../src/', '/repo/packages/kasl/src/');
      const emptied = emptyEnglishMessages(source, id, ['ko'])?.code;
      expect(emptied, name).toMatch(/^(?:export const \w+ = \{\};\n)+$/);
      expect(emptied?.match(/export/g)?.length, name).toBe(source.match(/^export /gm)?.length);
    }
  });

  it('내보내는 이름을 찾지 못하면 던진다(조용히 넘어가면 사전이 다시 묶음에 들어간다)', () => {
    expect(() => emptyEnglishMessages('const a = {};', file, ['ko'])).toThrow('찾지 못했습니다');
  });
});

describe('처음 받는 스크립트의 크기', () => {
  const chunks: Record<string, ChunkInfo> = {
    'index.js': { modules: [], imports: ['shared.js'], dynamicImports: ['page.js'] },
    'shared.js': { modules: [], imports: [], dynamicImports: [] },
    'page.js': { modules: [], imports: [], dynamicImports: [] },
  };
  /** 압축해도 줄지 않는 글자 */
  const noise = (seed: string, blocks: number) =>
    Array.from({ length: blocks }, (_, index) =>
      createHash('sha256').update(`${seed}${index}`).digest('base64'),
    ).join('');
  const size = firstLoadSize(['index.js'], chunks, (file) =>
    noise(file, file === 'shared.js' ? 200 : 20),
  );

  it('정적으로 이어진 묶음만 세고, 화면을 열 때 받는 묶음은 세지 않는다', () => {
    expect(size.files.map(({ file }) => file)).toEqual(['shared.js', 'index.js']);
    expect(size.rawKb).toBeCloseTo((220 * 44) / 1024, 0);
    expect(size.gzipKb).toBeLessThan(size.rawKb);
  });

  it('상한을 넘으면 큰 파일부터 알리고, 상한이 없거나 넘지 않으면 문제가 없다', () => {
    expect(checkFirstLoad(size, undefined)).toEqual([]);
    expect(checkFirstLoad(size, size.gzipKb)).toEqual([]);
    const [problem] = checkFirstLoad(size, 1);
    expect(problem).toContain('상한 1KB');
    expect(problem).toMatch(/shared\.js [\d.]+KB, index\.js/);
  });
});

/** 코어와 선택 모듈의 공개·관리자 사전 */
const DICTIONARIES: Record<string, Readonly<Record<string, unknown>>> = {
  ko,
  koAdmin,
  koSiteUi,
  koDiff,
  koDevGuide,
  koBoard,
  koBoardAdmin,
  koMember,
  koMemberAdmin,
  koReport,
  koReportsAdmin,
  koLegalRequests,
  koComment,
  koCommerce,
  koCommentAdmin,
  koCommerceAdmin,
  koSubscription,
  koSubscriptionAdmin,
  koAi,
  koAiAdmin,
};

/** 한국어 사전 파일이 내보내는 모든 사전: `파일 이름`과 내용 */
const DICTIONARY_FILES = Object.entries(
  import.meta.glob<Record<string, Readonly<Record<string, unknown>>>>(
    ['../src/**/messages/ko.ts', '../src/**/messages/ko.*.ts', '../src/**/messages/*-ko.ts'],
    { eager: true },
  ),
).flatMap(([file, exports]) =>
  Object.entries(exports).map(([name, messages]) => ({
    name: `${file.replace('../src/', '')} ${name}`,
    messages,
  })),
);

describe('공개 사전과 관리자 사전', () => {
  it('아래 검사가 보는 사전에 빠진 사전 파일이 없다', () => {
    const checked = new Set(Object.values(DICTIONARIES).flatMap((each) => Object.keys(each)));
    expect(DICTIONARY_FILES.length).toBeGreaterThan(Object.keys(DICTIONARIES).length);
    const missing = DICTIONARY_FILES.filter(({ messages }) =>
      Object.keys(messages).some((key) => !checked.has(key)),
    ).map(({ name }) => name);
    expect(missing).toEqual([]);
  });

  it('두 사전에 같은 키가 없다 (선택 모듈의 사전끼리도)', () => {
    const owners = new Map<string, string[]>();
    for (const [name, messages] of Object.entries(DICTIONARIES)) {
      for (const key of Object.keys(messages)) owners.set(key, [...(owners.get(key) ?? []), name]);
    }
    const shared = [...owners].filter(([, names]) => names.length > 1);
    expect(shared).toEqual([]);
  });

  it('관리자 사전은 공개 사전의 문구도 읽는다', () => {
    expect(kaslAdminI18n.t('en', 'kasl.route.loading')).toBe(
      kaslI18n.t('en', 'kasl.route.loading'),
    );
    expect(kaslAdminI18n.t('ko', 'kasl.admin.name')).toBe('관리자');
  });

  it('공개 사전에는 관리자·에디터·AI 관리 화면의 영역이 없다', () => {
    const adminAreas =
      /^kasl\.(?:admin|editor|accounts|roles|audit|review|content|upload|settings|translation|members|reports|breach|ai\.(?:assistant|usage|glossary|writing|alt))\./;
    expect(Object.keys(ko).filter((key) => adminAreas.test(key))).toEqual([]);
  });
});

describe('선택 모듈의 사전', () => {
  it('코어 사전에는 선택 모듈(게시판·회원·AI)의 영역이 없다', () => {
    const moduleAreas = /^kasl\.(?:board|member|members|reports|breach|ai)\./;
    const core = [...Object.keys(ko), ...Object.keys(koAdmin)];
    expect(core.filter((key) => moduleAreas.test(key))).toEqual([]);
  });

  it('모듈의 사전에는 그 모듈의 영역만 있다', () => {
    const areas = (messages: Readonly<Record<string, unknown>>) =>
      [...new Set(Object.keys(messages).map((key) => key.split('.')[1]))].sort();
    expect(areas(koBoard)).toEqual(['board']);
    expect(areas(koBoardAdmin)).toEqual(['board']);
    expect(areas(koMember)).toEqual(['member']);
    expect(areas(koMemberAdmin)).toEqual(['breach', 'members', 'usageNotice']);
    expect(areas(koReport)).toEqual(['report']);
    expect(areas(koReportsAdmin)).toEqual(['reports']);
    expect(areas(koComment)).toEqual(['comment']);
    expect(areas(koCommentAdmin)).toEqual(['commentIncident', 'commentSettings', 'comments']);
    expect(areas(koAi)).toEqual(['ai']);
    expect(areas(koCommerce)).toEqual(['commerce']);
    expect(areas(koCommerceAdmin)).toEqual(['commerceAdmin']);
    expect(areas(koSubscription)).toEqual(['subscription']);
    expect(areas(koSubscriptionAdmin)).toEqual(['subscriptionAdmin']);
    expect(areas(koAiAdmin)).toEqual(['ai']);
  });

  it('모듈의 사전은 코어 문구도 읽고, 관리자 사전은 모듈의 공개 문구도 읽는다', () => {
    expect(aiI18n.t('en', 'kasl.route.loading')).toBe(kaslI18n.t('en', 'kasl.route.loading'));
    expect(memberAdminI18n.t('ko', 'kasl.admin.name')).toBe('관리자');
    expect(memberAdminI18n.t('ko', 'kasl.member.login.title')).not.toBe('kasl.member.login.title');
  });
});
