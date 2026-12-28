/**
 * `@isaacwell/kasl/testing`: 사이트 프론트가 한 줄로 부르는 KASL 기본 테스트 묶음.
 *
 * ```ts
 * // test/kasl.test.ts
 * import { kaslSuites } from '@isaacwell/kasl/testing';
 * kaslSuites({ sitePatterns: ['/notices', '/notices/:id'] });
 * ```
 *
 * 빌드 결과가 백엔드가 요구하는 모양인지(`kasl-manifest.json`, 진입 HTML의 자리, CSP, 관리자 코드 분리), 그리고 공개 앱이
 * Node에서 그려지는지 본다. 백엔드를 띄우지 않고 백엔드가 시작할 때 하는 검사와 요청마다 쓰는 규칙을 산출물에 대 본다.
 * 사이트의 기능 화면 테스트는 `test/<기능>.test.tsx`로 따로 둔다.
 *
 * 대조한 백엔드 코드: `web.internal.FrontendManifest`, `web.internal.FrontendBundle`, `web.internal.RouteTable`,
 * `web.internal.FirstHtml`, `security.internal.ContentSecurityPolicy`.
 */
import { createHash } from 'node:crypto';
import { existsSync, readFileSync, readdirSync, rmSync, statSync } from 'node:fs';
import path from 'node:path';
import { build } from 'vite';
import { afterAll, beforeAll, describe, expect, it } from 'vitest';
import type { SiteConfig } from '../config/site-config.ts';
import type { SitePublicApp } from '../site/public.tsx';
import type { SiteDefinition, SiteModule } from '../site/define.ts';
import { renderPath, routeManifest } from '../prerender/index.tsx';
import { announceThenNavigate } from './source-checks.ts';

export interface KaslSuitesOptions {
  /**
   * 사이트 백엔드의 `PublicPageProvider`(사이트 기능)가 맡는 주소 패턴. 프론트의 `server` 라우트와 **같은 글자**여야 한다.
   * 코어(처리방침)와 쓰는 선택 모듈(게시판, 회원, 신고)의 패턴은 이 테스트 묶음이 더한다.
   */
  sitePatterns?: readonly string[];
  /** 사이트 프론트 폴더. 기본은 지금 폴더(`npm run test:only`를 도는 곳) */
  root?: string;
}

/** 코어와 선택 모듈의 백엔드가 늘 내놓는 `PublicPageProvider`의 패턴 */
export const CORE_PAGE_PATTERNS: Readonly<Record<'core' | SiteModule['id'], readonly string[]>> = {
  // 코어의 `PolicyPublicPages`(처리방침)·`ChildPrivacyPublicPages`(아동용 개인정보 안내)
  core: ['/privacy', '/privacy/:version', '/privacy/:version/comparison', '/privacy/children'],
  // `kasl-board`의 `BoardPublicPages`
  board: ['/boards/:slug', '/boards/:slug/:id'],
  // `kasl-member`의 `MemberSocialCallbackPages`(소셜 제공자가 돌려보내는 화면)
  member: ['/member/social/callback/:provider'],
  // `kasl-moderation`의 `CopyrightPublicPages`(저작권 보호 안내)와, 신고 묶음이 라우트를 더하는 코어의 `TermsPublicPages`(이용약관)
  moderation: ['/copyright', '/terms', '/terms/:version', '/terms/:version/comparison'],
  // `kasl-comment`는 첫 HTML 제공자가 없다(댓글은 첫 HTML에 넣지 않는다)
  comment: [],
  ai: [],
};

const HEAD_MARK = '<!--kasl:head-->';
const BODY_MARK = '<!--kasl:body-->';
const DATA_MARK = '<!--kasl:data-->';
/** `FirstHtml.HTML_LANG`, `FrontendBundle.HTML_LANG` */
const HTML_LANG = /<html\s+lang="[^"]*"/;

interface ManifestRoute {
  pattern: string;
  locale: string;
  render: string;
  title: string | null;
  description: string | null;
  file: string | null;
}

interface Manifest {
  version: number;
  site: { defaultLocale: string; locales: string[]; themeDark: string; imageSlots: unknown };
  templates: { public: string; admin: string | null };
  inlineScriptHashes: { public: string; admin: string | null };
  clientDir: string;
  prerenderDir: string;
  routes: ManifestRoute[];
}

/** 폴더 아래의 모든 파일(폴더 기준 경로) */
function walk(directory: string, base = directory): string[] {
  return readdirSync(directory).flatMap((name) => {
    const file = path.join(directory, name);
    return statSync(file).isDirectory()
      ? walk(file, base)
      : [path.relative(base, file).split(path.sep).join('/')];
  });
}

/** 따옴표로 감싼 키(사전의 항목이나 `t()`의 인자) */
function quoted(key: string): RegExp {
  return new RegExp(`["'\`]${key.replaceAll('.', '\\.')}["'\`]`);
}

/** 실행되는 인라인 스크립트(JSON이 아닌 것)의 내용 */
function inlineScripts(html: string): string[] {
  return [...html.matchAll(/<script(?![^>]*\bsrc=)([^>]*)>([\s\S]*?)<\/script>/g)]
    .filter((match) => !/type="application\/(?:ld\+)?json"/.test(match[1] ?? ''))
    .map((match) => match[2] ?? '');
}

const cspHash = (script: string) =>
  `sha256-${createHash('sha256').update(script, 'utf8').digest('base64')}`;

/** `FrontendBundle.isSafeStaticPath`: 정적 파일로 내줄 수 있는 경로인지 */
function isSafeStaticPath(target: string): boolean {
  if (!target.startsWith('/') || target.endsWith('/') || /[\\%:]|\/\//.test(target)) return false;
  const segments = target.slice(1).split('/');
  if (segments.some((segment) => segment === '' || segment.startsWith('.'))) return false;
  const last = segments.at(-1) ?? '';
  const dot = last.lastIndexOf('.');
  return dot > 0 && dot < last.length - 1;
}

/** `FrontendBundle.requireSafe`: 매니페스트에 적힌 파일 이름 */
const isSafeName = (name: string) =>
  !name.startsWith('/') && !name.includes('..') && !name.includes('\\') && !name.includes(':');

/**
 * KASL 기본 테스트 묶음을 등록한다: 빌드 결과(`kasl-manifest.json`, 진입 HTML, 정적 파일, 관리자 코드 분리)와 공개 앱.
 * 사이트를 실제로 한 번 빌드한다(배포할 때와 같은 production 묶음, `test-results/kasl-build`에).
 */
export function kaslSuites(options: KaslSuitesOptions = {}): void {
  const root = path.resolve(options.root ?? process.cwd());
  // 다른 빌드(`npm run build`, E2E)의 결과와 겹치지 않게 따로 만든다
  const dist = path.join(root, 'test-results/kasl-build');
  const read = (...segments: string[]) => readFileSync(path.join(dist, ...segments), 'utf8');

  let manifest: Manifest;
  let siteConfig: SiteConfig;
  let site: SiteDefinition;
  let app: SitePublicApp;

  /** 진입 HTML이 불러오는 파일에서 정적·동적 가져오기를 따라가 닿는 모든 번들 */
  function reachable(template: string, links = /["'`]\.\/([\w.-]+\.js)["'`]/g): string[] {
    const seen = new Set<string>();
    const queue = [
      ...read('client', template).matchAll(/(?:src|href)="\/(assets\/[^"]+\.js)"/g),
    ].map((match) => match[1] ?? '');
    while (queue.length > 0) {
      const file = queue.pop() ?? '';
      if (seen.has(file)) continue;
      seen.add(file);
      for (const match of read('client', file).matchAll(links)) {
        queue.push(`assets/${match[1] ?? ''}`);
      }
    }
    return [...seen];
  }

  /** 화면을 처음 열 때 받는 파일만. `import()`로 나중에 받는 파일은 뺀다 */
  const loadedAtStart = (template: string) =>
    reachable(template, /\b(?:from|import)\s*["'`]\.\/([\w.-]+\.js)["'`]/g);

  /** 언어 접두어: 기본 언어는 접두어가 없고 다른 언어는 소문자 접두어 (`KaslLocales.pathPrefix`) */
  const prefixOf = (locale: string) =>
    locale === siteConfig.i18n.defaultLocale ? '' : `/${locale.toLowerCase()}`;

  /** `RouteTable.basePattern`: 언어 접두어를 뺀 패턴. 접두어로 시작하지 않으면 던진다 */
  function basePattern(route: ManifestRoute): string {
    const prefix = prefixOf(route.locale);
    if (prefix === '') return route.pattern;
    if (route.pattern === prefix) return '/';
    if (!route.pattern.startsWith(`${prefix}/`)) {
      throw new Error(`패턴이 그 언어의 접두어(${prefix})로 시작하지 않습니다: ${route.pattern}`);
    }
    return route.pattern.slice(prefix.length);
  }

  const moduleIds = () => (site.modules ?? []).map((module) => module.id);
  const providerPatterns = () => [
    ...CORE_PAGE_PATTERNS.core,
    ...moduleIds().flatMap((id) => CORE_PAGE_PATTERNS[id]),
    ...(options.sitePatterns ?? []),
  ];

  beforeAll(async () => {
    rmSync(dist, { recursive: true, force: true });
    // 배포할 때와 같은 번들을 만든다(테스트 러너는 NODE_ENV를 test로 둔다)
    const nodeEnv = process.env['NODE_ENV'];
    process.env['NODE_ENV'] = 'production';
    try {
      await build({
        root,
        configFile: path.join(root, 'vite.config.ts'),
        mode: 'production',
        logLevel: 'silent',
        build: { outDir: path.join(dist, 'client'), emptyOutDir: true },
      });
    } finally {
      process.env['NODE_ENV'] = nodeEnv;
    }
    manifest = JSON.parse(read('kasl-manifest.json')) as Manifest;
    siteConfig = (
      (await import(path.join(root, 'src/generated/build-settings.ts'))) as {
        siteConfig: SiteConfig;
      }
    ).siteConfig;
    site = ((await import(path.join(root, 'src/site.ts'))) as { default: SiteDefinition }).default;
    // 빌드가 만든 공개 앱(브라우저 진입과 프리렌더가 함께 쓰는 것)
    app = (
      (await import(path.join(root, 'build/kasl/public-app.ts'))) as { default: SitePublicApp }
    ).default;
  }, 180_000);

  afterAll(() => {
    rmSync(dist, { recursive: true, force: true });
  });

  describe('KASL: kasl-manifest.json (FrontendManifest)', () => {
    it('형식 버전과 폴더 배치가 서버의 기본값과 같다', () => {
      expect(manifest.version).toBe(1);
      expect(manifest.clientDir).toBe('client');
      expect(manifest.prerenderDir).toBe('prerendered');
      expect(manifest.templates).toEqual({ public: 'index.html', admin: 'admin.html' });
      for (const name of [manifest.clientDir, manifest.prerenderDir, 'index.html', 'admin.html']) {
        expect(isSafeName(name)).toBe(true);
      }
    });

    it('언어 설정과 이미지 슬롯이 사이트 설정과 같다 (requireSameLocales, requireSameImageSlots)', () => {
      expect(manifest.site.defaultLocale).toBe(siteConfig.i18n.defaultLocale);
      expect(manifest.site.locales).toEqual(siteConfig.i18n.locales);
      expect(manifest.site.themeDark).toBe(siteConfig.theme.dark);
      expect(manifest.site.imageSlots).toEqual(siteConfig.imageSlots);
    });

    it('라우트 줄마다 pattern·locale·render가 있고 모양이 맞다 (FrontendRoute)', () => {
      expect(manifest.routes.length).toBeGreaterThan(0);
      for (const route of manifest.routes) {
        expect(route.pattern.startsWith('/'), route.pattern).toBe(true);
        expect(siteConfig.i18n.locales, route.pattern).toContain(route.locale);
        expect(['server', 'prerender'], route.pattern).toContain(route.render);
        if (route.render === 'prerender') {
          expect(route.file, route.pattern).not.toBeNull();
          expect(isSafeName(route.file ?? '/'), route.pattern).toBe(true);
          expect(route.title, route.pattern).not.toBeNull();
          expect(route.description, route.pattern).not.toBeNull();
        } else {
          expect(route.file, route.pattern).toBeNull();
        }
      }
    });

    it('인라인 스크립트 해시가 실제로 나갈 HTML의 스크립트와 맞다 (CSP)', () => {
      const publicScripts = inlineScripts(read('client/index.html'));
      const adminScripts = inlineScripts(read('client/admin.html'));
      expect(publicScripts).toHaveLength(1);
      expect(adminScripts).toHaveLength(1);
      expect(manifest.inlineScriptHashes.public).toBe(cspHash(publicScripts[0] ?? ''));
      expect(manifest.inlineScriptHashes.admin).toBe(cspHash(adminScripts[0] ?? ''));
    });
  });

  describe('KASL: 라우트 목록과 백엔드의 PublicPageProvider (RouteTable.mismatches)', () => {
    it('패턴이 그 언어의 접두어로 시작한다', () => {
      for (const route of manifest.routes) expect(() => basePattern(route)).not.toThrow();
    });

    it('데이터 페이지(render: "server")마다 백엔드에 같은 글자의 패턴이 있다', () => {
      const serverPatterns = [
        ...new Set(manifest.routes.filter((route) => route.render === 'server').map(basePattern)),
      ];
      expect(serverPatterns.sort()).toEqual([...new Set(providerPatterns())].sort());
    });

    it('백엔드 제공자의 패턴이 모두 라우트 목록에 있다 (언어마다)', () => {
      for (const locale of siteConfig.i18n.locales) {
        const patterns = manifest.routes
          .filter((route) => route.locale === locale)
          .map(basePattern);
        for (const pattern of providerPatterns()) {
          expect(patterns, `${locale} ${pattern}`).toContain(pattern);
        }
      }
    });

    it('같은 언어에 같은 패턴이 두 번 나오지 않는다', () => {
      const keys = manifest.routes.map((route) => `${route.locale} ${route.pattern}`);
      expect(new Set(keys).size).toBe(keys.length);
    });
  });

  describe('KASL: HTML 템플릿 (FrontendBundle.load, FirstHtml)', () => {
    it('공개 HTML 템플릿: 서버가 채울 자리 셋과 <html lang>, color-scheme이 한 번씩 있다', () => {
      const template = read('client', manifest.templates.public);
      for (const mark of [HEAD_MARK, BODY_MARK, DATA_MARK]) {
        expect(template.split(mark), mark).toHaveLength(2);
      }
      expect(HTML_LANG.test(template)).toBe(true);
      expect(template).toContain(`<div id="root">${BODY_MARK}</div>`);
      expect(template.indexOf(HEAD_MARK)).toBeLessThan(template.indexOf('</head>'));
      expect(template.indexOf(DATA_MARK)).toBeGreaterThan(template.indexOf(BODY_MARK));
      expect(template).not.toContain('<!--kasl:inline-->');
      // 서버가 <title>을 넣으므로 HTML 템플릿에는 없다(둘이 되면 안 된다)
      expect(template).not.toMatch(/<title[\s>]/);
      expect(template).not.toMatch(/<style[\s>]/);
      // 공개 다크 모드를 끈 사이트는 밝은 테마만
      const scheme = siteConfig.theme.dark === 'off' ? 'light' : 'light dark';
      expect(template).toContain(`<meta name="color-scheme" content="${scheme}" />`);
    });

    it('관리자 HTML 템플릿: 메타 자리가 있고 관리자 주소는 들어 있지 않다', () => {
      const template = read('client', manifest.templates.admin ?? '');
      expect(template.split(HEAD_MARK)).toHaveLength(2);
      expect(template).not.toContain('kasl-admin-base');
      expect(template).not.toMatch(/<title[\s>]/);
      expect(template).not.toMatch(/<style[\s>]/);
      expect(template).toContain('name="robots" content="noindex"');
    });

    it('프리렌더 파일: 라우트 목록의 파일이 모두 있고, 채울 자리와 그 언어의 lang, 이어 붙일 표시가 있다', () => {
      const prerendered = manifest.routes.filter((route) => route.render === 'prerender');
      expect(prerendered.length).toBeGreaterThan(0);
      for (const route of prerendered) {
        const file = route.file ?? '';
        expect(existsSync(path.join(dist, manifest.prerenderDir, file)), file).toBe(true);
        const html = read(manifest.prerenderDir, file);
        expect(html.split(HEAD_MARK), file).toHaveLength(2);
        expect(html.split(DATA_MARK), file).toHaveLength(2);
        expect(html, file).not.toContain(BODY_MARK);
        expect(html, file).toContain(`<html lang="${route.locale}"`);
        expect(html, file).toContain('<div id="root" data-kasl-render="prerender">');
        expect(html.match(/<h1[\s>]/g), file).toHaveLength(1);
        expect(inlineScripts(html), file).toHaveLength(1);
        expect(html, file).not.toMatch(/<style[\s>]/);
      }
      for (const locale of siteConfig.i18n.locales) {
        expect(existsSync(path.join(dist, manifest.prerenderDir, locale, 'index.html'))).toBe(true);
      }
    });

    it('개발 서버에서만 여는 화면(스타일 가이드)은 배포하는 빌드에 없다', () => {
      expect(manifest.routes.map((route) => route.pattern)).not.toContain('/styleguide');
    });

    it('개발 서버에서만 보이는 첫 화면의 개발 안내는 번들과 프리렌더 파일에 없다', () => {
      for (const dir of [manifest.clientDir, manifest.prerenderDir]) {
        const files = walk(path.join(dist, dir)).filter((file) => /\.(?:js|html)$/.test(file));
        expect(files.length, dir).toBeGreaterThan(0);
        for (const file of files) {
          // 부품의 표시(`data-kasl-dev-guide`)와 사전 키(`kasl.shell.devGuide.`)
          expect(read(dir, file), file).not.toMatch(/data-kasl-dev-guide|kasl\.shell\.devGuide\./);
        }
      }
    });

    it('프리렌더 폴더에 라우트 목록에 없는 파일이 없다', () => {
      const listed = manifest.routes.flatMap((route) => (route.file === null ? [] : [route.file]));
      expect(walk(path.join(dist, manifest.prerenderDir)).sort()).toEqual([...listed].sort());
    });
  });

  describe('KASL: 정적 파일 (FrontendBundle.staticFile, PublicPageHandler)', () => {
    it('HTML 템플릿이 불러오는 파일이 번들 폴더에 있고 서버가 내줄 수 있는 경로다', () => {
      for (const template of ['index.html', 'admin.html']) {
        const html = read('client', template);
        const urls = [...html.matchAll(/(?:src|href)="(\/[^"]+)"/g)].map((match) => match[1] ?? '');
        expect(urls.length, template).toBeGreaterThan(0);
        for (const url of urls) {
          expect(isSafeStaticPath(url), url).toBe(true);
          expect(existsSync(path.join(dist, manifest.clientDir, url.slice(1))), url).toBe(true);
        }
      }
    });

    it('번들 폴더의 모든 파일이 서버가 내줄 수 있는 경로이고, 해시가 든 번들은 assets/ 아래에 있다', () => {
      const files = walk(path.join(dist, manifest.clientDir));
      for (const file of files) expect(isSafeStaticPath(`/${file}`), file).toBe(true);
      const bundles = files.filter((file) => /\.(?:js|css)$/.test(file));
      expect(bundles.length).toBeGreaterThan(0);
      for (const file of bundles) expect(file.startsWith('assets/'), file).toBe(true);
      // 사이트 아이콘은 늘 같은 주소에 있다(사이트가 두지 않았으면 KASL의 기본 아이콘)
      expect(files).toContain('favicon.svg');
    });

    it('공개 번들에 관리자 화면의 코드가 없다', () => {
      const html = read('client/index.html');
      const scripts = [...html.matchAll(/(?:src|href)="\/(assets\/[^"]+\.js)"/g)].map(
        (match) => match[1] ?? '',
      );
      expect(scripts.length).toBeGreaterThan(0);
      for (const script of scripts) {
        const code = read('client', script);
        expect(code, script).not.toContain('kasl-admin-base');
        expect(code, script).not.toContain('/api/admin/auth/login');
      }
    });

    it('공개 번들에 관리자 화면의 문구가 없고, 관리자 번들에는 있다', () => {
      const adminKeys = ['kasl.admin.name', 'kasl.audit.title'];
      const publicCode = reachable('index.html').map((file) => read('client', file));
      expect(publicCode.length).toBeGreaterThan(0);
      for (const key of adminKeys) {
        expect(
          publicCode.some((code) => quoted(key).test(code)),
          key,
        ).toBe(false);
      }
      const adminCode = reachable('admin.html')
        .map((file) => read('client', file))
        .join('\n');
      for (const key of adminKeys) expect(adminCode, key).toMatch(quoted(key));
    });

    it('공개 화면을 처음 열 때는 에디터를 받지 않는다. 회원이 글쓰기를 열 때 따로 받는다', () => {
      const editorKey = 'kasl.editor.tool.bold';
      const files = loadedAtStart('index.html');
      expect(files.length).toBeGreaterThan(0);
      for (const file of files) {
        expect(quoted(editorKey).test(read('client', file)), file).toBe(false);
      }
      const adminCode = reachable('admin.html')
        .map((file) => read('client', file))
        .join('\n');
      expect(adminCode).toMatch(quoted(editorKey));
    });

    it('사이트가 쓰지 않는 선택 모듈의 문구는 묶음에 없고, 쓰는 모듈의 문구는 있다', () => {
      const bundle = (template: string) =>
        reachable(template)
          .map((file) => read('client', file))
          .join('\n');
      const publicCode = bundle('index.html');
      const adminCode = bundle('admin.html');
      // 모듈 사전에만 있는 키의 영역(`kasl.<영역>.`). 관리자 번들은 관리자 사전에만 있는 영역을 본다
      const modules = [
        { id: 'board', admin: false, areas: 'board\\.public' },
        { id: 'board', admin: true, areas: 'board\\.(?:post|settings)' },
        { id: 'member', admin: false, areas: 'member' },
        { id: 'member', admin: true, areas: '(?:members|breach)' },
        // 신고 처리(`kasl.reports.`)는 신고 모듈의 관리자 사전이다: 회원 없이 댓글만 쓰는 사이트에도 있다
        { id: 'moderation', admin: true, areas: 'reports' },
        { id: 'comment', admin: false, areas: 'comment' },
        { id: 'comment', admin: true, areas: 'comments' },
        { id: 'ai', admin: false, areas: 'ai\\.(?:chat|error|visitor)' },
        { id: 'ai', admin: true, areas: 'ai\\.(?:alt|assistant|glossary|usage|writing)' },
      ] as const;
      for (const { id, admin, areas } of modules) {
        const used = moduleIds().includes(id);
        const keys = new RegExp(`["'\`]kasl\\.${areas}\\.[\\w.-]+["'\`]`);
        expect(
          keys.test(admin ? adminCode : publicCode),
          `${id}${admin ? '/admin' : ''}을(를) 쓰는가: ${used}`,
        ).toBe(used);
      }
    });
  });

  describe('KASL: 공개 앱', () => {
    it('라우트 목록에 첫 화면과 개인정보 처리방침이 켜진 언어마다 있다', () => {
      const routes = routeManifest(app);
      const defaults = routes.filter((route) => route.locale === siteConfig.i18n.defaultLocale);
      expect(defaults.find((route) => route.pattern === '/')?.render).toBe('prerender');
      expect(defaults.find((route) => route.pattern === '/privacy')?.render).toBe('server');
      for (const locale of siteConfig.i18n.locales) {
        expect(routes.some((route) => route.locale === locale)).toBe(true);
      }
    });

    it('라우트마다 어디서 왔는지 조건 보고에 적힌다', () => {
      const names = app.conditions.map((condition) => condition.name);
      for (const route of app.routeDefs) expect(names).toContain(route.path);
    });

    it('첫 화면이 Node에서 그려지고 제목(<h1>)이 하나, 랜드마크가 하나씩 있다', async () => {
      const html = await renderPath(app, '/');
      expect(html.match(/<h1[\s>]/g)).toHaveLength(1);
      for (const landmark of ['header', 'main', 'footer']) {
        expect(html, landmark).toMatch(new RegExp(`<${landmark}[\\s>]`));
      }
      // 처리방침 링크는 모든 페이지의 푸터에 있다
      expect(html).toContain('href="/privacy"');
    });
  });

  describe('KASL: 사이트 화면 코드', () => {
    it('화면 낭독기에만 결과를 알리고 다른 화면으로 옮기지 않는다: useNavigateWithNotice를 쓴다', () => {
      const source = path.join(root, 'src');
      const found = walk(source)
        .filter((file) => /\.tsx?$/.test(file) && !file.startsWith('generated/'))
        .flatMap((file) =>
          announceThenNavigate(readFileSync(path.join(source, file), 'utf8')).map(
            (line) => `src/${file}:${line}`,
          ),
        );
      expect(found).toEqual([]);
    });
  });
}
