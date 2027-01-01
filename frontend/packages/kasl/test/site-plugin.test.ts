import {
  cpSync,
  existsSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  readdirSync,
  rmSync,
  writeFileSync,
} from 'node:fs';
import type { AddressInfo } from 'node:net';
import { tmpdir } from 'node:os';
import path from 'node:path';
import { build, createServer } from 'vite';
import { afterAll, afterEach, beforeAll, describe, expect, it, vi } from 'vitest';
import type { KaslCondition } from '../src/site/public.tsx';
import { enAdmin } from '../src/admin/messages/en.ts';
import type { koBoard } from '../src/board/messages/ko.ts';
import { en } from '../src/i18n/messages/en.ts';
import { ko } from '../src/i18n/messages/ko.ts';
import { koDevGuide } from '../src/site-ui/messages/ko.dev-guide.ts';
import {
  MODULE_IDS,
  SITE_SLOTS,
  generateSiteFiles,
  siteModuleIds,
  nearMissWarnings,
  publicHtml,
  resolveSiteFiles,
  slotConditions,
} from '../src/vite/site.ts';

/*
 * 사이트 선언 방식의 Vite 플러그인: 가상 진입 HTML, 생성 진입 파일, 덮어쓰기 자리 판정, 조건 보고.
 * 견본 사이트(`fixtures/thin-site`)는 `vite.config.ts`가 `plugins: [kasl()]` 한 줄이고 `src/site.ts`만 있다.
 * 플러그인은 빌드된 패키지(dist)로 돈다(견본이 패키지 이름으로 가져온다).
 *
 * 견본은 git이 무시하는 `build/test-tmp/thin-site-<임의>`에 복사해 그 안에서 빌드한다. 작업 트리의 견본에
 * 빌드 결과(`dist`, `build`, `src/generated/build-settings.ts`)나 덮어쓰기 파일(`src/ui/`)이 생기면
 * 함께 도는 정적 분석이 읽기 때문이다. `os.tmpdir()`에서는 `@isaacwell/kasl`을 찾지 못해 패키지 안에 둔다.
 * 끝에 복사본을 지우고, 복사본이 남았거나 견본이 바뀌었으면 실패한다.
 */

const fixture = path.resolve(import.meta.dirname, 'fixtures/thin-site');
const packageRoot = path.resolve(import.meta.dirname, '..');
const testTmp = path.join(packageRoot, 'build/test-tmp');
/** 견본 복사본. `beforeAll`이 정하기 전에는 빈 값이고, 빈 값으로 경로를 만들면 작업 폴더 기준이 되므로 쓰는 곳마다 막는다 */
let site = '';
/** 견본 복사본의 폴더. 아직 만들지 않았으면 멈춘다(빈 값이면 작업 폴더의 `src/ui` 등을 지우게 된다) */
function siteDir(): string {
  if (!site) throw new Error('견본 복사본이 아직 없습니다(beforeAll 전)');
  return site;
}
/** 견본의 파일과 내용(끝에 바뀌지 않았는지 본다) */
let fixtureBefore: Record<string, string> = {};
/** 패키지의 진입점(`package.json`의 exports) */
const packageExports = () =>
  (
    JSON.parse(readFileSync(path.join(packageRoot, 'package.json'), 'utf8')) as {
      exports: Record<string, string | { default: string }>;
    }
  ).exports;
const dist = () => path.join(siteDir(), 'dist');
const read = (file: string) => readFileSync(path.join(dist(), file), 'utf8');
/** 테스트가 잠시 두는 덮어쓰기 파일. 테스트마다 지운다 */
const overrides = () => [
  path.join(siteDir(), 'src/ui/SiteLayout.tsx'),
  path.join(siteDir(), 'src/ui/tokens.css'),
  path.join(siteDir(), 'src/ui/site.css'),
];

/** 게시판의 관리자 화면(글 편집)만 쓰는 클래스 */
const MODULE_ONLY_CLASS = 'ml-auto';

/** 폴더 아래 모든 파일의 상대 경로와 내용 */
function snapshot(dir: string): Record<string, string> {
  const files: Record<string, string> = {};
  for (const entry of readdirSync(dir, { recursive: true, withFileTypes: true })) {
    if (entry.isFile()) {
      const file = path.join(entry.parentPath, entry.name);
      files[path.relative(dir, file)] = readFileSync(file, 'utf8');
    }
  }
  return files;
}

beforeAll(() => {
  fixtureBefore = snapshot(fixture);
  mkdirSync(testTmp, { recursive: true });
  site = mkdtempSync(path.join(testTmp, 'thin-site-'));
  cpSync(fixture, site, { recursive: true });
});

afterAll(() => {
  if (site) rmSync(site, { recursive: true, force: true });
  const left = existsSync(testTmp)
    ? readdirSync(testTmp)
        .filter((name) => name.startsWith('thin-site-'))
        .map((name) => path.join(testTmp, name))
    : [];
  expect(
    left,
    `견본 복사본이 남았습니다(앞선 실행이 중단됐거나 지우지 못함). 지우려면: rm -r ${left.join(' ')}`,
  ).toEqual([]);
  expect(snapshot(fixture), `작업 트리의 견본이 바뀌었습니다: ${fixture}`).toEqual(fixtureBefore);
});

async function buildSite(): Promise<void> {
  rmSync(dist(), { recursive: true, force: true });
  // 배포할 때와 같은 번들을 만든다(테스트 러너는 NODE_ENV를 test로 둬 개발용 화면이 들어간다)
  const nodeEnv = process.env['NODE_ENV'];
  process.env['NODE_ENV'] = 'production';
  try {
    await build({
      root: siteDir(),
      configFile: path.join(siteDir(), 'vite.config.ts'),
      logLevel: 'silent',
    });
  } finally {
    process.env['NODE_ENV'] = nodeEnv;
  }
}

function conditions(): KaslCondition[] {
  return JSON.parse(
    readFileSync(path.join(siteDir(), 'build/kasl-conditions.json'), 'utf8'),
  ) as KaslCondition[];
}

afterEach(() => {
  if (site) rmSync(path.join(site, 'src/ui'), { recursive: true, force: true });
});

describe('kasl(): 사이트 선언 방식의 빌드', () => {
  it('가상 진입 HTML 둘로 묶음을 만들고, 기본 아이콘과 조건 보고를 낸다', async () => {
    await buildSite();

    const template = read('client/index.html');
    // 공개 다크 모드를 끈 사이트: 밝은 테마만
    expect(template).toContain('<meta name="color-scheme" content="light" />');
    expect(template).toContain('<html lang="ko">');
    expect(template).toContain('<div id="root"><!--kasl:body--></div>');
    expect(template).toContain('<link rel="icon" href="/favicon.svg" type="image/svg+xml">');
    expect(read('client/admin.html')).toContain('<meta name="robots" content="noindex" />');
    expect(existsSync(path.join(dist(), 'client/favicon.svg'))).toBe(true);

    // 라우트: 사이트의 고정 페이지, 기능, 모듈(게시판), 코어(처리방침, 개인정보 요구, 문의 답변 보기, 사이트맵, 기본 첫 화면)
    const manifest = JSON.parse(read('kasl-manifest.json')) as {
      routes: { pattern: string }[];
      menuPaths: string[];
      site: { boards?: unknown };
    };
    // 서버가 메뉴에 있는데 내용이 없는 주소의 첫 HTML을 "준비 중"으로 낸다
    expect(manifest.menuPaths).toEqual(['/about', '/notices', '/boards/news']);
    // 서버가 실행 설정의 게시판과 대조한다
    expect(manifest.site.boards).toEqual([
      { slug: 'news', name: { ko: '새 소식' } },
      { slug: 'archive', name: { ko: '자료실' } },
    ]);
    expect(manifest.routes.map((route) => route.pattern).sort()).toEqual(
      [
        '/',
        '/about',
        '/boards/:slug',
        '/boards/:slug/:id',
        '/form-reply',
        '/notices',
        '/privacy',
        '/privacy-request',
        '/privacy/:version',
        '/privacy/:version/comparison',
        '/privacy/children',
        '/site-map',
      ].sort(),
    );
    expect(read('prerendered/ko/index.html')).toContain('첫 화면');

    // 기본 첫 화면을 쓰는 사이트라도 개발 안내는 화면에도 번들에도 없다(글, 사전 키, 부품의 표시)
    const guide = Object.entries(snapshot(dist())).filter(([, content]) =>
      [koDevGuide['kasl.shell.devGuide.intro'], 'kasl.shell.devGuide.', 'data-kasl-dev-guide'].some(
        (text) => content.includes(text),
      ),
    );
    expect(guide.map(([file]) => file)).toEqual([]);

    const report = conditions();
    expect(
      report.filter((entry) => entry.kind === 'slot').every((entry) => entry.source === 'kasl'),
    ).toBe(true);
    expect(report).toContainEqual({
      kind: 'route',
      name: '/notices',
      source: 'site',
      where: 'src/features/notice',
    });
    expect(report).toContainEqual({
      kind: 'route',
      name: '/boards/:slug',
      source: 'kasl',
      where: '@isaacwell/kasl/board/site',
    });

    // 관리자 진입 파일은 기능의 관리자 쪽을 폴더 이름으로 등록한다
    const adminEntry = readFileSync(path.join(siteDir(), 'build/kasl/admin-entry.ts'), 'utf8');
    expect(adminEntry).toContain(`"notice": feature0`);

    // 관리자 스타일에 선택 모듈(게시판)의 관리자 화면만 쓰는 클래스가 생긴다. 코어의 스타일이 보는 폴더에 그 클래스가 있으면
    // 모듈의 폴더를 빼먹어도 생기므로, 먼저 없는지 본다
    const assets = path.join(dist(), 'client/assets');
    const adminCss = readdirSync(assets).find((file) => /^admin-.*\.css$/.test(file));
    expect(adminCss).toBeDefined();
    const adminStyles = readFileSync(path.join(assets, adminCss!), 'utf8');
    const usesClass = (dir: string) =>
      Object.values(snapshot(path.join(packageRoot, 'dist', dir))).some((source) =>
        source.includes(MODULE_ONLY_CLASS),
      );
    expect(['admin', 'ui', 'routing', 'site', 'site-ui'].filter(usesClass)).toEqual([]);
    expect(usesClass('board/admin')).toBe(true);
    expect(adminStyles).toContain(`.${MODULE_ONLY_CLASS}`);
  }, 120_000);

  it('켜지 않은 언어의 문구는 묶음에 없고, 모듈의 공개 화면은 그 화면을 열 때 받는다', async () => {
    await buildSite();
    const assets = path.join(dist(), 'client/assets');
    const code = (file: string) => readFileSync(path.join(assets, file), 'utf8');
    const scripts = readdirSync(assets).filter((file) => file.endsWith('.js'));
    const all = scripts.map(code).join('\n');

    // 견본은 한국어만 켠다. 영어 문구는 공개 묶음에도 관리자 묶음에도 없고, 한국어 문구는 있다
    const sentences = (messages: Readonly<Record<string, unknown>>) =>
      Object.values(messages).filter(
        (text): text is string =>
          typeof text === 'string' && text.length > 25 && !/["'`{\\]/.test(text),
      );
    expect(sentences({ ...en, ...enAdmin }).length).toBeGreaterThan(100);
    expect(sentences({ ...en, ...enAdmin }).filter((text) => all.includes(text))).toEqual([]);
    expect(all).toContain(ko['kasl.route.loading']);

    // 처음 받는 묶음: 진입 HTML에서 정적으로 이어진 파일
    const first = new Set(
      [...read('client/index.html').matchAll(/assets\/([\w.-]+\.js)/g)].map((match) => match[1]!),
    );
    for (const file of first) {
      for (const match of code(file).matchAll(/(?:from|import)\s*["'`]\.\/([\w.-]+\.js)["'`]/g)) {
        first.add(match[1]!);
      }
    }
    const firstCode = [...first].map(code).join('\n');
    const boardKey = 'kasl.board.public.categories' satisfies keyof typeof koBoard;
    expect(all).toContain(boardKey);
    expect(firstCode).not.toContain(boardKey);
    expect(first.size).toBeLessThan(scripts.length);
  }, 120_000);

  it('정해진 자리의 파일이 기본값을 이긴다: 배치는 바꾸고, 토큰과 규칙은 기본값 뒤에 붙인다', async () => {
    mkdirSync(path.join(siteDir(), 'src/ui'), { recursive: true });
    writeFileSync(
      overrides()[0]!,
      [
        "import { DefaultLayout } from '@isaacwell/kasl/site-ui';",
        '',
        'function Mark() {',
        '  return <span data-site-wrapped="" />;',
        '}',
        '',
        'export function SiteLayout() {',
        '  return <DefaultLayout parts={{ footerLinks: Mark }} />;',
        '}',
        '',
      ].join('\n'),
    );
    writeFileSync(overrides()[1]!, '@theme {\n  --radius-card: 0.25rem;\n}\n');
    writeFileSync(overrides()[2]!, '.site-extra {\n  margin: 0;\n}\n');

    await buildSite();

    expect(read('prerendered/ko/about.html')).toContain('data-site-wrapped');
    const css = readFileSync(path.join(siteDir(), 'build/kasl/site.css'), 'utf8');
    const at = (target: string) => css.indexOf(`@import ${target};`);
    expect(at(`'@isaacwell/kasl/styles/public-tokens.css'`)).toBeGreaterThan(0);
    expect(at(`'@isaacwell/kasl/styles/public-tokens.css'`)).toBeLessThan(
      at('"../../src/ui/tokens.css"'),
    );
    expect(at(`'@isaacwell/kasl/styles/public.css'`)).toBeLessThan(at('"../../src/ui/site.css"'));
    const slots = Object.fromEntries(
      conditions()
        .filter((entry) => entry.kind === 'slot')
        .map((entry) => [entry.name, entry.source]),
    );
    expect(slots).toMatchObject({
      layout: 'site',
      tokens: 'site',
      'site-css': 'site',
      'index-html': 'kasl',
    });
  }, 120_000);

  it('사이트 토큰을 붙인 값으로 대비를 검사한다', async () => {
    mkdirSync(path.join(siteDir(), 'src/ui'), { recursive: true });
    writeFileSync(overrides()[1]!, '@theme {\n  --color-text: light-dark(#ccc, #333);\n}\n');
    await expect(buildSite()).rejects.toThrow(/--color-text/);
  }, 120_000);
});

describe('kasl(): 개발 서버', () => {
  it('화면 요청에 가상 진입 HTML을, 관리자 주소에 관리자 HTML을 내주고 조건 보고를 쓴다', async () => {
    rmSync(path.join(siteDir(), 'build'), { recursive: true, force: true });
    const server = await createServer({
      root: siteDir(),
      configFile: path.join(siteDir(), 'vite.config.ts'),
      logLevel: 'silent',
      server: { port: 0, host: '127.0.0.1' },
    });
    try {
      await server.listen();
      const { port } = server.httpServer?.address() as AddressInfo;
      const base = `http://127.0.0.1:${port}`;
      const html = { accept: 'text/html' };

      const page = await (await fetch(`${base}/notices`, { headers: html })).text();
      expect(page).toContain('<!--kasl:head-->');
      expect(page).toContain('/build/kasl/public-entry.ts');
      // 인라인 스크립트가 들어갔고 기본 아이콘의 링크가 있다
      expect(page).not.toContain('<!--kasl:inline-->');
      expect(page).toContain('href="/favicon.svg"');

      const admin = await (await fetch(`${base}/admin/notices`, { headers: html })).text();
      expect(admin).toContain('<meta name="kasl-admin-base" content="/admin" />');
      expect(admin).toContain('/build/kasl/admin-entry.ts');

      const icon = await fetch(`${base}/favicon.svg`);
      expect(icon.headers.get('content-type')).toBe('image/svg+xml');
      // 화면이 아닌 요청(진입 파일)은 Vite가 그대로 내준다
      const entry = await fetch(`${base}/build/kasl/public-entry.ts`);
      expect(entry.headers.get('content-type')).toContain('javascript');
      // 공개 앱은 첫 화면의 개발 안내를 이 개발 서버의 관리자 주소로 만든다
      const app = await (await fetch(`${base}/build/kasl/public-app.ts`)).text();
      expect(app).toMatch(/createDevHomeGuide\)?\(\{ adminPath: "\/admin" \}\)/);

      // 조건 보고는 'listening' 뒤에 공개 앱을 Node에서 불러(ssrLoadModule) 쓴다.
      // 전체 테스트가 워커를 가득 쓰면 느린 PC에서는 오래 걸리므로 기한을 넉넉히 둔다
      await vi.waitFor(
        () => {
          expect(conditions().some((entry) => entry.name === '/notices')).toBe(true);
        },
        { timeout: 90_000 },
      );
    } finally {
      await server.close();
    }
  }, 120_000);
});

describe('견본 복사본 폴더(build/test-tmp)', () => {
  it('ESLint·stylelint·Prettier가 테스트의 복사본 폴더를 보지 않는다(남은 복사본이 lint를 깨지 않게)', async () => {
    const frontend = path.resolve(packageRoot, '../..');
    const eslint = (await import(path.join(frontend, 'eslint.config.js'))) as {
      default: { ignores?: string[] }[];
    };
    expect(eslint.default.flatMap((entry) => entry.ignores ?? [])).toContain(
      'packages/kasl/build/**',
    );
    const scripts = (
      JSON.parse(readFileSync(path.join(frontend, 'package.json'), 'utf8')) as {
        scripts: Record<string, string>;
      }
    ).scripts;
    expect(scripts['lint:css']).toContain('--ignore-pattern "packages/kasl/build/**"');
    expect(readFileSync(path.join(frontend, '.prettierignore'), 'utf8')).toMatch(
      /^packages\/kasl\/build\/$/m,
    );
    expect(path.relative(packageRoot, testTmp)).toBe(path.join('build', 'test-tmp'));
  });
});

describe('덮어쓰기 자리 판정 (resolveSiteFiles)', () => {
  let dir: string;
  afterEach(() => {
    rmSync(dir, { recursive: true, force: true });
  });

  function fakeSite(files: Record<string, string>): string {
    dir = mkdtempSync(path.join(tmpdir(), 'kasl-site-'));
    for (const [name, content] of Object.entries({ 'src/site.ts': '', ...files })) {
      mkdirSync(path.dirname(path.join(dir, name)), { recursive: true });
      writeFileSync(path.join(dir, name), content);
    }
    return dir;
  }

  it('자리마다 파일이 있으면 그 파일, 없으면 기본값이다', () => {
    const root = fakeSite({ 'index.html': '<html>', 'public/favicon.svg': '<svg/>' });
    const files = resolveSiteFiles(root);
    expect(files.overrides['index-html']).toBe(path.join(root, 'index.html'));
    expect(files.overrides.favicon).toBe(path.join(root, 'public/favicon.svg'));
    expect(files.overrides.layout).toBeNull();
    expect(slotConditions(files).map((entry) => `${entry.name}:${entry.source}`)).toEqual(
      SITE_SLOTS.map(
        (slot) =>
          `${slot.id}:${slot.id === 'index-html' || slot.id === 'favicon' ? 'site' : 'kasl'}`,
      ),
    );
  });

  it('src/ui/에 자리와 이름이 비슷한 파일이 있으면 알린다', () => {
    const root = fakeSite({
      'src/ui/Sitelayout.tsx': '',
      'src/ui/SiteLayout.jsx': '',
      'src/ui/token.css': '',
      'src/ui/site.css': '',
      'src/ui/Button.tsx': '',
    });
    const warnings = nearMissWarnings(root).join('\n');
    expect(warnings).toContain('src/ui/Sitelayout.tsx');
    expect(warnings).toContain('src/ui/SiteLayout.jsx');
    expect(warnings).toContain('src/ui/token.css');
    expect(warnings).not.toContain('Button');
    expect(warnings).not.toContain('src/ui/site.css:');
  });

  it('기능의 관리자 쪽을 폴더 이름으로 찾고, 생성 진입 파일이 사이트 파일을 상대 경로로 가져온다', () => {
    const root = fakeSite({
      'src/features/notice/admin/index.ts': '',
      'src/features/staff/index.ts': '',
      'src/ui/SiteLayout.tsx': '',
    });
    const files = resolveSiteFiles(root);
    expect(files.featureAdmins.map((feature) => feature.id)).toEqual(['notice']);
    const generated = generateSiteFiles(
      files,
      { i18n: { defaultLocale: 'ko', locales: ['ko'] }, theme: { dark: 'system' }, imageSlots: {} },
      '/pkg',
    );
    expect(generated['public-app.ts']).toContain(`import site from '../../src/site.ts';`);
    expect(generated['public-app.ts']).toContain(
      `import { SiteLayout } from '../../src/ui/SiteLayout.tsx';`,
    );
    expect(generated['admin-entry.ts']).toContain(
      `import feature0 from '../../src/features/notice/admin/index.ts';`,
    );
    // 공개 다크 모드를 켠 사이트만 dark.css를 가져온다
    expect(generated['site.css']).toContain('styles/dark.css');
  });

  it('판매하는 사이트로 빌드하는 선택지를 주면 두 진입 파일이 설정 파일의 값에 판매를 더하고, 주지 않으면 설정 파일 그대로다', () => {
    const files = resolveSiteFiles(fakeSite({}));
    const config = {
      i18n: { defaultLocale: 'ko', locales: ['ko'] },
      theme: { dark: 'off' as const },
      imageSlots: {},
    };
    const plain = generateSiteFiles(files, config, '/pkg');
    const selling = generateSiteFiles(files, config, '/pkg', '/admin', true);
    for (const file of ['public-app.ts', 'admin-entry.ts']) {
      expect(plain[file]).toContain('  config: siteConfig,');
      expect(selling[file]).toContain('  config: { ...siteConfig, sells: true },');
    }
  });

  it('관리자 진입 파일은 site.ts가 가져오는 선택 모듈의 관리자 번들만 불러온다', () => {
    const root = fakeSite({
      'src/site.ts': [
        `import { board } from '@isaacwell/kasl/board/site';`,
        `import { defineSite } from '@isaacwell/kasl/site';`,
        `export default defineSite({ name: 'x', modules: [board()] });`,
      ].join('\n'),
    });
    const generated = generateSiteFiles(
      resolveSiteFiles(root),
      { i18n: { defaultLocale: 'ko', locales: ['ko'] }, theme: { dark: 'off' }, imageSlots: {} },
      '/pkg',
    );
    expect(generated['admin-entry.ts']).toContain(`import('@isaacwell/kasl/board/admin')`);
    expect(generated['admin-entry.ts']).not.toContain('member/admin');
    expect(generated['admin-entry.ts']).not.toContain('ai/admin');
    expect(siteModuleIds(`import { ai } from "@isaacwell/kasl/ai/site";`)).toEqual(['ai']);
    expect(siteModuleIds('')).toEqual([]);
  });

  it('회원 모듈을 쓰는 사이트만 편집기 스타일을 만들고, 공개 진입 파일이 그것을 나중에 받게 한다', () => {
    const generate = (site: string) =>
      generateSiteFiles(
        resolveSiteFiles(fakeSite({ 'src/site.ts': site, 'src/ui/tokens.css': '@theme {}' })),
        {
          i18n: { defaultLocale: 'ko', locales: ['ko'] },
          theme: { dark: 'system' },
          imageSlots: {},
        },
        '/pkg',
      );
    const without = generate(`import { board } from '@isaacwell/kasl/board/site';`);
    expect(without['editor.css']).toBeUndefined();
    expect(without['public-entry.ts']).not.toContain('editor.css');

    const generated = generate(`import { member } from '@isaacwell/kasl/member/site';`);
    expect(generated['public-entry.ts']).toContain(
      `setEditorStyles(() => import('./editor.css'));`,
    );
    // 처음에 받는 공개 스타일에는 편집기의 클래스도 규칙도 없다
    expect(generated['site.css']).not.toContain('editor');
    expect(generated['public-entry.ts']).not.toMatch(/^import '\.\/editor\.css'/m);
    const css = generated['editor.css'] ?? '';
    // 사이트가 바꾼 토큰까지 읽되 값은 다시 내보내지 않는다
    expect(css).toMatch(/@reference "[^"]*src\/ui\/tokens\.css";/);
    expect(css).toMatch(/\.kasl-editor-scope \{\s+@tailwind utilities source\(none\);/);
    expect(css).toContain('@source "/pkg/dist/editor"');
  });

  it('선택 모듈의 목록은 패키지의 진입점(`./<모듈>/site`·`./<모듈>/admin`)과 같다', () => {
    const keys = Object.keys(packageExports());
    const modulesWith = (side: 'site' | 'admin') =>
      keys
        .map((key) => new RegExp(`^\\./([^/]+)/${side}$`).exec(key)?.[1])
        .filter((id): id is string => id !== undefined && id !== 'site')
        .sort();
    expect(modulesWith('site')).toEqual([...MODULE_IDS].sort());
    expect(modulesWith('admin')).toEqual([...MODULE_IDS].sort());
  });

  it('Tailwind가 클래스를 찾는 경로가 화면을 그리는 모든 진입점의 폴더를 덮는다: 관리자 스타일은 관리자 쪽까지, 공개 스타일은 관리자 쪽 없이', () => {
    const generated = generateSiteFiles(
      resolveSiteFiles(fakeSite({})),
      { i18n: { defaultLocale: 'ko', locales: ['ko'] }, theme: { dark: 'off' }, imageSlots: {} },
      packageRoot,
    );
    const sources = (css: string, base: string, not: boolean) =>
      [...css.matchAll(/^@source (not )?["']([^"']+)["'];$/gm)]
        .filter((match) => (match[1] !== undefined) === not)
        .map((match) => path.resolve(base, match[2]!));
    // 관리자 진입 스타일은 코어의 styles/admin.css(코어 관리자 부품의 경로)를 가져온다
    const coreAdmin = readFileSync(path.join(packageRoot, 'styles/admin.css'), 'utf8');
    const styles = {
      admin: {
        include: [
          ...sources(generated['admin.css']!, '/', false),
          ...sources(coreAdmin, path.join(packageRoot, 'styles'), false),
        ],
        exclude: sources(generated['admin.css']!, '/', true),
      },
      public: {
        include: sources(generated['site.css']!, '/', false),
        exclude: sources(generated['site.css']!, '/', true),
      },
    };
    const under = (file: string, dirs: string[]) =>
      dirs.some((dir) => file === dir || file.startsWith(dir + path.sep));
    const covers = (style: keyof typeof styles, file: string) =>
      under(file, styles[style].include) && !under(file, styles[style].exclude);

    // 화면을 그리는 진입점(빌드 도구, 테스트 도구, 스타일 없는 API·headless는 뺀다). 진입 파일이 가져오는 같은 폴더의 부품까지 본다
    const entries = Object.entries(packageExports())
      .filter(([key]) => !/^\.\/(api|headless|vite|prerender|testing)(\/|$)/.test(key))
      .flatMap(([key, value]) =>
        typeof value === 'object' && value.default.startsWith('./dist/')
          ? [{ key, dir: path.dirname(path.join(packageRoot, value.default)) }]
          : [],
      );
    expect(entries.map((entry) => entry.key)).toContain('./member/admin');
    for (const { key, dir } of entries) {
      const part = path.join(dir, 'Part.js');
      expect(covers('admin', part), `관리자 스타일: ${key}`).toBe(true);
      const adminSide = key === './admin' || key.endsWith('/admin');
      expect(covers('public', part), `공개 스타일: ${key}`).toBe(!adminSide);
    }
  });

  it('공개 진입 HTML의 color-scheme은 공개 다크 모드를 따른다', () => {
    const base = { i18n: { defaultLocale: 'en', locales: ['en'] }, imageSlots: {} };
    expect(publicHtml({ ...base, theme: { dark: 'off' } }, false)).toContain('content="light"');
    expect(publicHtml({ ...base, theme: { dark: 'system' } }, true)).toContain(
      'content="light dark"',
    );
    expect(publicHtml({ ...base, theme: { dark: 'off' } }, false)).toContain('<html lang="en">');
  });
});
