/**
 * `@isaacwell/kasl/vite`: 사이트의 프론트 빌드에 KASL 규칙을 넣는 Vite 플러그인.
 */
import { existsSync, mkdirSync, readFileSync, readdirSync, rmSync, writeFileSync } from 'node:fs';
import type { IncomingMessage, ServerResponse } from 'node:http';
import { createRequire } from 'node:module';
import path from 'node:path';
import { pathToFileURL } from 'node:url';
import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import {
  type Connect,
  type Plugin,
  type ResolvedConfig,
  type UserConfig,
  type ViteDevServer,
  build,
  runnerImport,
} from 'vite';
// 빌드 도구(Node)가 관리자 사전(코어와 선택 모듈)의 키 목록만 읽는다. 공개 번들에 들어가는 코드가 아니다
// eslint-disable-next-line kasl/no-admin-in-public -- 공개 번들 검사에 쓰는 키 목록
import { koAdmin } from '../admin/messages/ko.ts';
import { koEditorAll } from '../editor/messages/ko.ts';
// eslint-disable-next-line kasl/no-admin-in-public -- 공개 번들 검사에 쓰는 키 목록
import { koAiAdmin } from '../ai/admin/messages/ko.ts';
// eslint-disable-next-line kasl/no-admin-in-public -- 공개 번들 검사에 쓰는 키 목록
import { koBoardAdmin } from '../board/admin/messages/ko.ts';
// eslint-disable-next-line kasl/no-admin-in-public -- 공개 번들 검사에 쓰는 키 목록
import { koMemberAdmin } from '../member/admin/messages/ko.ts';
import { type SiteConfig, defaultSiteConfig, validateSiteConfig } from '../config/site-config.ts';
import type { PublicApp } from '../site/public-app.tsx';
import type { KaslCondition, SitePublicApp } from '../site/public.tsx';
import type { ManifestRoute } from '../routing/routes.ts';
import { adminHeadScript, publicHeadScript } from '../theme/inline-scripts.ts';
import {
  type ThemeName,
  checkContrast,
  formatContrastReport,
  parseTokenCss,
} from '../theme/tokens.ts';
import {
  type ChunkInfo,
  type FirstLoadSize,
  HEAD_MARK,
  INLINE_MARK,
  checkPrerendered,
  checkBusinessInfo,
  checkFirstLoad,
  checkSiteMapLink,
  checkPublicTemplate,
  emptyEnglishMessages,
  fillPrerenderTemplate,
  findAdminLeaks,
  findAdminMessageLeaks,
  findEditorLeaks,
  firstLoadSize,
  htmlEntryFiles,
  inlineScriptHash,
} from './checks.ts';
import {
  type BundledPackage,
  type LicenseOptions,
  LICENSES_FILE,
  LICENSE_BANNER,
  NOTICES_FILE,
  SBOM_FILE,
  collectPackages,
  licenseProblems,
  renderLicenses,
  renderNoticeData,
  renderSbom,
  shiftSourceMap,
} from './licenses.ts';
import {
  type SiteFiles,
  GENERATED_DIR,
  PUBLIC_APP_FILE,
  BUILD_SETTINGS_FILE,
  SITE_FILE,
  adminHtml as siteAdminHtml,
  generateSiteFiles,
  isSiteRoot,
  nearMissWarnings,
  publicHtml as sitePublicHtml,
  resolveSiteFiles,
  slotConditions,
  writeConditions,
  writeSiteFiles,
} from './site.ts';

export {
  type ImageSlotConfig,
  type PublicDarkMode,
  type SiteConfig,
  defaultImageSlots,
  defaultSiteConfig,
  validateSiteConfig,
} from '../config/site-config.ts';
export type { ManifestRoute } from '../routing/routes.ts';
export type { KaslCondition } from '../site/public.tsx';
export {
  type SiteFiles,
  type SiteSlot,
  type SiteSlotId,
  CONDITIONS_FILE,
  GENERATED_DIR,
  SITE_SLOTS,
  nearMissWarnings,
  resolveSiteFiles,
  slotConditions,
} from './site.ts';
export { adminHeadScript, publicHeadScript } from '../theme/inline-scripts.ts';
export {
  type BundledPackage,
  type LicenseOptions,
  LICENSES_FILE,
  LICENSE_BANNER,
  NOTICES_FILE,
  type NoticeData,
  SBOM_FILE,
  buildNoticeData,
  collectPackages,
  licenseKind,
  licenseProblems,
  renderLicenses,
  renderNoticeData,
  renderSbom,
} from './licenses.ts';
export {
  type LicenseJudgement,
  type LicenseVerdict,
  judgeLicenseExpression,
  judgeLicenseId,
  judgeLicenseName,
} from './license-policy.ts';
export {
  type ContrastPair,
  type ContrastReport,
  type ContrastResult,
  type ThemeName,
  type TokenSheet,
  checkContrast,
  formatContrastReport,
  parseTokenCss,
} from '../theme/tokens.ts';
export {
  type ContrastLevel,
  CONTRAST_MINIMUM,
  contrastRatio,
  parseColor,
  readableTextColor,
} from '../theme/contrast.ts';

/** 프리렌더용 묶음을 만드는 안쪽 빌드임을 알리는 환경 변수 */
const NESTED_ENV = 'KASL_PRERENDER_BUILD';
const VIRTUAL_ENTRY = 'virtual:kasl-prerender';
const RESOLVED_VIRTUAL_ENTRY = `\0${VIRTUAL_ENTRY}`;

export interface KaslDevOptions {
  /** 개발 서버·미리보기 서버의 포트. 기본은 환경 변수 `KASL_DEV_PORT`, 없으면 5173 */
  port?: number;
  /**
   * API(`/api`), 상태 확인(`/health`), 올린 파일(`/uploads`, media 도메인이 없는 개발 환경)을 넘길 백엔드 주소. 기본은 환경 변수 `KASL_DEV_BACKEND`, 없으면
   * `http://localhost:8080`. 가짜 API를 쓰는 개발 서버(KASL 저장소의 데모)는 `false`
   */
  backend?: string | false;
  /** 개발 서버의 관리자 주소. 운영에서는 서버 실행 설정(`kasl.admin.path`)이고 빌드 파일에 들어가지 않는다. 기본 `/admin` */
  adminBase?: string;
}

export interface KaslPluginOptions {
  /**
   * 프론트 빌드가 쓰는 사이트 설정. 사이트 선언(`src/site.ts`) 방식에서는 주지 않는다: 플러그인이
   * `src/generated/build-settings.ts`를 읽는다. 주면 직접 구성 방식(진입 HTML·진입 파일·공개 앱을 사이트가 가진 방식)이다.
   */
  siteConfig?: SiteConfig;
  /**
   * (직접 구성 방식) 공개 앱(`createPublicApp`의 결과)을 `default`로 내보내는 모듈. 기본 `src/app/public-app.tsx`.
   * 빌드가 이 모듈로 라우트 목록을 만들고 고정 페이지를 프리렌더한다.
   */
  publicApp?: string;
  /** (직접 구성 방식) 공개 진입 HTML. 기본 `index.html` */
  publicTemplate?: string;
  /** (직접 구성 방식) 관리자 진입 HTML. 기본 `admin.html`. 관리자 화면이 없는 빌드는 `false` */
  adminTemplate?: string | false;
  /**
   * (직접 구성 방식) 대비를 검사할 공개 화면 토큰 CSS. 공개 다크 모드를 껐으면 밝은 테마만 검사한다.
   * 사이트 선언 방식에서는 KASL의 기본 토큰 뒤에 `src/ui/tokens.css`를 붙여 검사한다.
   */
  tokens?: readonly string[];
  /**
   * 관리자 주소. 주면 어떤 빌드 파일에도 이 글자가 없는지 검사한다.
   * 기본은 환경 변수 `KASL_ADMIN_PATH`: 사이트의 Gradle 빌드(`frontendBuild`)가 `application.yaml`의 `kasl.admin.path`를 넘긴다.
   * 값을 받지 못하면 검사하지 않고 그 사실을 알린다.
   */
  adminPath?: string;
  /**
   * 허용 라이선스 목록 검사의 예외. 화면 번들에 든 npm 패키지의 라이선스가 GPL·AGPL·LGPL 등이거나 알 수 없으면
   * 빌드가 멈춘다. 라이선스를 확인해 받아들일 수 있으면 `{ allow: { '패키지 이름': '사유' } }`로 적는다
   */
  licenses?: LicenseOptions;
  /**
   * 공개 화면에 관리자 문구가 섞였는지 보는 검사의 예외. 검사는 번들에 든 문구 키의 글자를 보므로, 문구 키를 설명하는 글이 있는 공개 화면도
   * 걸린다. 그런 키만 `{ allow: { 'kasl.admin.name': '사유' } }`로 적는다
   */
  adminMessages?: { allow: Readonly<Record<string, string>> };
  /**
   * 방문자가 공개 화면을 처음 열 때 받는 스크립트의 상한(gzip으로 압축한 크기, KB). 넘으면 빌드가 멈춘다. 주지 않으면 크기를 기록에
   * 알리기만 한다: 사이트가 쓰는 라이브러리에 따라 알맞은 값이 다르다. 화면을 나중에 받게 나누는 방법은 `lazyPage`를 본다
   */
  firstLoadLimit?: number;
  /**
   * (사이트 선언 방식) `kasl.legal.sales.kinds`가 `[none]`이어도 물건이나 유료 서비스를 판매하는 사이트로 빌드한다. 한 빌드를
   * 판매하는 설정과 판매하지 않는 설정으로 모두 실행하는 데모에만 준다. 판매하지 않는 설정으로 실행하면 서버가 사업자 정보를
   * 싣지 않아 아무것도 표시되지 않는다. 사이트는 `application.yaml`에 적으면 되고 주지 않는다
   */
  sells?: true;
  /** (사이트 선언 방식) 개발 서버 */
  dev?: KaslDevOptions;
}

/** 서버가 읽는 빌드 산출물 `kasl-manifest.json`의 모양 */
export interface KaslManifest {
  version: 1;
  site: {
    defaultLocale: string;
    locales: readonly string[];
    themeDark: SiteConfig['theme']['dark'];
    /** 물건이나 유료 서비스를 파는 사이트로 빌드했을 때만 있다 */
    sells?: true;
    /**
     * 이미지 슬롯(이름 → 표시 폭, 폭 변형, 비율). 서버가 시작할 때 자기 실행 설정과 대조해
     * 화면과 서버의 슬롯 정의가 어긋난 배포를 잡는다. 비율이 범위인 슬롯은 `aspect`가 null이다
     */
    imageSlots: SiteConfig['imageSlots'];
    /** 게시판(`kasl.board.boards`). 기본 게시판 모듈이 없는 사이트에는 없다. 서버가 실행 설정과 대조한다 */
    boards?: NonNullable<SiteConfig['boards']>;
  };
  /** 진입 HTML (번들 폴더 기준). HTML 템플릿이므로 정적 파일로 내주지 않는다 */
  templates: { public: string; admin: string | null };
  /** CSP `script-src`에 넣을 인라인 스크립트 해시. 공개 화면과 관리자 화면이 다르다 */
  inlineScriptHashes: { public: string; admin: string | null };
  /** 번들 폴더와 프리렌더 폴더 (이 파일 기준) */
  clientDir: string;
  prerenderDir: string;
  routes: ManifestRoute[];
  /**
   * 메뉴와 푸터 링크에 있는 페이지의 주소(언어 접두어 제외). 서버는 이 가운데 내용이 없는 주소의 404 첫 HTML을 화면과 같은
   * "준비 중" 문구로 낸다. 사이트 선언(`defineSite`)이 없는 직접 구성 방식이면 빈 목록이다
   */
  menuPaths: readonly string[];
}

interface PrerenderModule {
  app: PublicApp;
  routeManifest: (app: PublicApp) => ManifestRoute[];
  renderPath: (app: PublicApp, pathname: string) => Promise<string>;
}

function fail(problems: readonly string[]): never {
  throw new Error(`[kasl] 빌드 검사 실패\n  ${problems.join('\n  ')}`);
}

function walkFiles(directory: string): string[] {
  if (!existsSync(directory)) return [];
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) =>
    entry.isDirectory()
      ? walkFiles(path.join(directory, entry.name))
      : [path.join(directory, entry.name)],
  );
}

/** 설치된 `@isaacwell/kasl` 폴더 (`dist/vite/`에서 두 단계 위) */
const PACKAGE_ROOT = path.resolve(import.meta.dirname, '../..');

/**
 * 빌드 도구 패키지의 `package.json` 경로. 빌드 루트에서 찾고, 없으면 Vite의 의존성으로 찾는다(rolldown). 없으면 null
 */
function packageFile(name: string, root: string): string | null {
  const fromRoot = createRequire(path.join(root, 'package.json'));
  try {
    return fromRoot.resolve(`${name}/package.json`);
  } catch {
    try {
      return createRequire(fromRoot.resolve('vite/package.json')).resolve(`${name}/package.json`);
    } catch {
      return null;
    }
  }
}

/** SBOM의 주체: 빌드 루트의 `package.json`(사이트의 프론트) */
function siteIdentity(root: string): { name: string; version: string } {
  try {
    const json = JSON.parse(readFileSync(path.join(root, 'package.json'), 'utf8')) as {
      name?: unknown;
      version?: unknown;
    };
    return {
      name: typeof json.name === 'string' ? json.name : path.basename(root),
      version: typeof json.version === 'string' ? json.version : '0.0.0',
    };
  } catch {
    return { name: path.basename(root), version: '0.0.0' };
  }
}

/** SBOM을 만든 도구: 설치된 `@isaacwell/kasl` */
function kaslTool(): { name: string; version: string } {
  const json = JSON.parse(readFileSync(path.join(PACKAGE_ROOT, 'package.json'), 'utf8')) as {
    version?: unknown;
  };
  return {
    name: '@isaacwell/kasl/vite',
    version: typeof json.version === 'string' ? json.version : '0.0.0',
  };
}

/** 빌드 설정 파일(`src/generated/build-settings.ts`)을 읽는다. 타입만 가져오는 TS 파일이라 Vite의 모듈 실행기로 읽는다 */
async function loadSiteConfig(root: string): Promise<SiteConfig> {
  const file = path.join(root, BUILD_SETTINGS_FILE);
  if (!existsSync(file)) {
    fail([
      `${BUILD_SETTINGS_FILE}가 없습니다. ./kasl build나 ./kasl dev가 application.yaml에서 만듭니다`,
    ]);
  }
  const { module } = await runnerImport<{ siteConfig?: SiteConfig }>(file, {
    root,
    configFile: false,
    logLevel: 'error',
  });
  if (module.siteConfig === undefined)
    fail([`${BUILD_SETTINGS_FILE}가 siteConfig를 내보내지 않습니다`]);
  return module.siteConfig;
}

/** 브라우저가 화면(HTML)을 달라는 요청인가: 개발 서버가 가상 진입 HTML로 답할 요청 */
function isPageRequest(request: IncomingMessage, pathname: string): boolean {
  if (request.method !== 'GET' && request.method !== 'HEAD') return false;
  if (!(request.headers.accept ?? '').includes('text/html')) return false;
  if (/^\/(?:@|api\/|health$|node_modules\/|build\/|src\/)/.test(pathname)) return false;
  const last = pathname.slice(pathname.lastIndexOf('/') + 1);
  return pathname.endsWith('/index.html') || !last.includes('.');
}

/**
 * KASL Vite 플러그인. 사이트의 `vite.config.ts`는 `plugins: [kasl()]` 한 줄이다.
 *
 * 사이트 선언 방식(`src/site.ts`가 있고 `siteConfig` 옵션을 주지 않음):
 * - React·Tailwind 플러그인을 함께 켠다.
 * - 진입 HTML 둘(`index.html`, `admin.html`)은 가상 파일이다. `color-scheme`은 사이트 설정의 공개 다크 모드를 따른다.
 *   진입 파일·공개 앱·진입 스타일은 `build/kasl/`에 만든다(`src/site.ts`로 `createSitePublicApp`·`createSiteAdminApp`을 부른다).
 * - 정해진 자리에 실제 파일이 있으면 그것이 이긴다(`SITE_SLOTS`: `index.html`, `admin.html`, `src/ui/SiteLayout.tsx`,
 *   `src/ui/tokens.css`(기본 토큰 뒤에 붙음), `src/ui/site.css`(기본 규칙 뒤에 붙음), `public/favicon.svg`).
 *   개발 서버, 빌드 입력, 프리렌더가 같은 판정(`resolveSiteFiles`)을 쓴다. `src/ui/`에 자리와 이름이 비슷한 파일이 있으면 알린다.
 * - 개발 서버: 관리자 주소(`/admin`) 아래는 관리자 화면, 그 밖의 화면 요청은 공개 화면. `/api`·`/health`는 백엔드로 넘긴다.
 * - 개발 서버가 뜰 때와 빌드할 때 `build/kasl-conditions.json`(자리·라우트마다 쓴 원본)을 쓴다. `KASL_DEBUG=1`이면 기록에도 찍는다.
 *
 * 두 방식 모두:
 * 1. 진입 HTML의 `<!--kasl:inline-->` 자리에 인라인 스크립트 하나를 넣는다(공개용·관리자용이 다르다).
 * 2. 토큰 대비를 검사한다.
 * 3. 빌드할 때 켜지 않은 언어의 KASL 문구를 뺀다.
 * 4. 빌드가 끝나면 다음을 하고, 하나라도 어긋나면 빌드를 실패시킨다.
 *    - 실제로 나갈 HTML에서 인라인 스크립트 해시를 계산한다.
 *    - 라우트 목록을 만든다(제목·`render` 선언 검사 포함).
 *    - `render: "prerender"` 라우트를 켜진 언어마다 HTML로 만든다. 오류는 모아서 한 번에 알린다.
 *    - 공개 번들에 관리자 모듈이 닿는지, 관리자 주소가 빌드 파일에 있는지 본다.
 *    - 공개 화면이 처음 받는 스크립트의 크기를 알리고, 상한(`firstLoadLimit`)을 주었으면 넘지 않는지 본다.
 *    - 서버가 읽을 `kasl-manifest.json`을 쓴다.
 *
 * 산출물은 번들 폴더(기본 `dist/client`)의 옆에 놓인다: `dist/prerendered/`, `dist/kasl-manifest.json`.
 */
export function kasl(options: KaslPluginOptions = {}): Plugin[] {
  const siteMode = options.siteConfig === undefined;
  const plugins = kaslPlugins(options, siteMode);
  return siteMode ? [...react(), ...tailwindcss(), ...plugins] : plugins;
}

function kaslPlugins(options: KaslPluginOptions, siteMode: boolean): Plugin[] {
  const {
    publicApp = siteMode ? PUBLIC_APP_FILE : 'src/app/public-app.tsx',
    publicTemplate = 'index.html',
    adminTemplate = 'admin.html',
    tokens = [],
  } = siteMode ? {} : options;
  const devPort = options.dev?.port ?? Number(process.env['KASL_DEV_PORT'] ?? 5173);
  const devBackend =
    options.dev?.backend ?? process.env['KASL_DEV_BACKEND'] ?? 'http://localhost:8080';
  const adminBase = options.dev?.adminBase ?? '/admin';
  const nested = process.env[NESTED_ENV] === '1';
  const chunks: Record<string, ChunkInfo> = {};
  /** 스타일만 든 묶음(동적으로 가져오는 CSS). Vite가 묶음 목록에는 남기고 빈 스크립트 파일은 지운다 */
  const styleOnlyChunks = new Set<string>();
  let siteConfig: SiteConfig = options.siteConfig ?? defaultSiteConfig;
  let siteFiles: SiteFiles | null = null;
  let config: ResolvedConfig;
  let written = false;
  /** 화면 번들에 든 npm 패키지(SBOM을 쓸 때 쓴다) */
  let bundledPackages: BundledPackage[] = [];

  const templateName = (file: string) => path.basename(file);
  const inlineScripts = new Map<string, string>();
  const files = (): SiteFiles => {
    if (siteFiles === null) throw new Error('[kasl] 사이트 파일을 아직 판정하지 않았습니다');
    return siteFiles;
  };
  /** 가상 진입 HTML: 사이트가 그 자리에 파일을 두지 않았을 때만 */
  const virtualHtml = (id: string): string | null => {
    if (!siteMode || siteFiles === null) return null;
    const hasFavicon = siteFiles.overrides.favicon !== null;
    if (
      id === path.join(siteFiles.root, 'index.html') &&
      siteFiles.overrides['index-html'] === null
    ) {
      return sitePublicHtml(siteConfig, hasFavicon);
    }
    if (
      id === path.join(siteFiles.root, 'admin.html') &&
      siteFiles.overrides['admin-html'] === null
    ) {
      return siteAdminHtml(hasFavicon);
    }
    return null;
  };
  /** 사이트 파일을 다시 판정하고 생성 파일을 다시 쓴다 */
  const refreshSiteFiles = (root: string) => {
    siteFiles = resolveSiteFiles(root);
    writeSiteFiles(
      root,
      generateSiteFiles(siteFiles, siteConfig, PACKAGE_ROOT, adminBase, options.sells === true),
    );
  };

  async function afterBuild(): Promise<void> {
    const root = config.root;
    const clientDir = path.resolve(root, config.build.outDir);
    const outDir = path.dirname(clientDir);
    const prerenderDir = path.join(outDir, 'prerendered');
    // 같은 프로세스에서 다시 빌드해도 새 묶음을 읽도록 폴더를 매번 다르게 한다. 주소 뒤에 글자(`?t=`)를 붙이면 안 된다:
    // 나중에 받는 화면의 묶음은 그 글자 없이 진입 파일을 가져와, 같은 모듈이 둘이 되고 화면이 자기 컨텍스트를 찾지 못한다
    const buildRoot = path.join(outDir, '.prerender-build');
    const buildDir = path.join(buildRoot, String(Date.now()));
    const problems: string[] = [];

    // 1. 진입 HTML: 서버가 채울 자리와 인라인 스크립트 해시
    const publicFile = path.join(clientDir, templateName(publicTemplate));
    const publicHtml = readFileSync(publicFile, 'utf8');
    problems.push(...checkPublicTemplate(publicHtml, templateName(publicTemplate)));
    const hashes: KaslManifest['inlineScriptHashes'] = { public: '', admin: null };
    try {
      hashes.public = inlineScriptHash(publicHtml, templateName(publicTemplate));
      if (adminTemplate !== false) {
        const adminHtml = readFileSync(path.join(clientDir, templateName(adminTemplate)), 'utf8');
        hashes.admin = inlineScriptHash(adminHtml, templateName(adminTemplate));
      }
    } catch (error) {
      problems.push(error instanceof Error ? error.message : String(error));
    }
    if (problems.length > 0) fail(problems);

    // 2. 프리렌더용 묶음: 같은 설정 파일로 Node에서 돌 묶음을 한 번 더 만든다 (배포물에 넣지 않는다)
    rmSync(prerenderDir, { recursive: true, force: true });
    process.env[NESTED_ENV] = '1';
    try {
      await build({
        root,
        configFile: config.configFile ?? false,
        mode: config.mode,
        logLevel: 'warn',
        build: {
          ssr: true,
          outDir: buildDir,
          emptyOutDir: true,
          copyPublicDir: false,
          rolldownOptions: {
            input: { prerender: VIRTUAL_ENTRY },
            output: { format: 'es', entryFileNames: '[name].mjs' },
          },
        },
      });
    } finally {
      // eslint-disable-next-line @typescript-eslint/no-dynamic-delete
      delete process.env[NESTED_ENV];
    }

    let routes: ManifestRoute[];
    let menuPaths: readonly string[] = [];
    try {
      const entry = pathToFileURL(path.join(buildDir, 'prerender.mjs')).href;
      const module = (await import(entry)) as PrerenderModule;
      const app = module.app as PublicApp | undefined;
      if (app?.routeDefs === undefined) {
        fail([`${publicApp}: createPublicApp의 결과를 default로 내보내야 합니다`]);
      }
      if (JSON.stringify(app.config) !== JSON.stringify(siteConfig)) {
        fail([
          `${publicApp}의 사이트 설정이 Vite 플러그인에 준 설정과 다릅니다. 둘 다 생성 파일에서 읽어야 합니다`,
        ]);
      }

      // 3. 라우트 목록 (선언에 문제가 있으면 여기서 던진다)
      routes = module.routeManifest(app);
      if (siteMode) {
        menuPaths = (app as SitePublicApp).menuPaths;
        warnBoardsWithoutLink(app as SitePublicApp);
        // 조건 보고: 자리마다, 라우트마다 쓴 원본 (`./kasl site conditions`)
        const conditions = [...slotConditions(files()), ...(app as SitePublicApp).conditions];
        writeConditions(root, conditions);
        if (process.env['KASL_DEBUG'] === '1') logConditions(conditions);
      }

      // 4. 고정 페이지 프리렌더. 한 페이지가 실패해도 나머지를 계속 돌려 오류를 모은다
      for (const route of routes) {
        if (route.render !== 'prerender' || route.file === null) continue;
        try {
          const body = await module.renderPath(app, route.pattern);
          const found = checkPrerendered(body, route.pattern);
          if (siteMode) found.push(...checkSiteMapLink(body, route.pattern));
          if (siteMode && siteConfig.sells === true) {
            found.push(...checkBusinessInfo(body, route.pattern));
          }
          if (found.length > 0) {
            problems.push(...found);
            continue;
          }
          const file = path.join(prerenderDir, route.file);
          mkdirSync(path.dirname(file), { recursive: true });
          writeFileSync(file, fillPrerenderTemplate(publicHtml, body, route.locale));
        } catch (error) {
          problems.push(error instanceof Error ? error.message : String(error));
        }
      }
    } finally {
      rmSync(buildRoot, { recursive: true, force: true });
    }

    // 5. 관리자 코드 분리
    const readCode = (file: string) =>
      styleOnlyChunks.has(file) ? '' : readFileSync(path.join(clientDir, file), 'utf8');
    problems.push(...findAdminLeaks(htmlEntryFiles(publicHtml, config.base), chunks));
    problems.push(
      ...findAdminMessageLeaks(
        htmlEntryFiles(publicHtml, config.base),
        chunks,
        readCode,
        new Set([
          // 편집기의 문구는 관리자 사전에 합쳐져 있지만 회원의 글쓰기 화면도 쓴다. 첫 묶음에 없는지는 아래에서 본다
          ...Object.keys(koAdmin).filter((key) => !(key in koEditorAll)),
          ...Object.keys(koBoardAdmin),
          ...Object.keys(koMemberAdmin),
          ...Object.keys(koAiAdmin),
        ]),
        new Set(Object.keys(options.adminMessages?.allow ?? {})),
      ),
    );
    problems.push(
      ...findEditorLeaks(
        htmlEntryFiles(publicHtml, config.base),
        chunks,
        readCode,
        new Set(Object.keys(koEditorAll)),
      ),
    );
    // 처음 받는 스크립트의 크기: 화면이나 사전을 정적으로 가져오는 한 줄로도 크게 늘 수 있어 빌드할 때마다 알린다
    const firstLoad: FirstLoadSize = firstLoadSize(
      htmlEntryFiles(publicHtml, config.base),
      chunks,
      readCode,
    );
    config.logger.info(
      `[kasl] 공개 화면이 처음 받는 스크립트: ${firstLoad.files.length}개, 압축하면 ${firstLoad.gzipKb}KB(압축 전 ${firstLoad.rawKb}KB)`,
    );
    problems.push(...checkFirstLoad(firstLoad, options.firstLoadLimit));
    const adminPath = options.adminPath ?? process.env['KASL_ADMIN_PATH'];
    if (adminPath !== undefined && adminPath !== '') {
      const files = [...walkFiles(clientDir), ...walkFiles(prerenderDir)];
      for (const file of files) {
        if (readFileSync(file, 'latin1').includes(adminPath)) {
          problems.push(`관리자 주소가 빌드 파일에 들어 있습니다: ${path.relative(outDir, file)}`);
        }
      }
      // 검사가 돌았다는 것을 기록에 남긴다(주소 자체는 찍지 않는다). 사이트의 빌드 검사가 이 줄을 찾는다
      config.logger.info(`[kasl] 관리자 주소 검사: 빌드 파일 ${files.length}개를 확인했습니다`);
    } else {
      // 조용히 건너뛰지 않는다: 관리자 주소를 받지 못하면 이 검사는 아무것도 보지 못한다
      config.logger.warn(
        '[kasl] 관리자 주소를 받지 못해(옵션 adminPath, 환경 변수 KASL_ADMIN_PATH) 빌드 파일에 관리자 주소가 없는지 검사하지 않았습니다. ' +
          '사이트는 ./gradlew build로 빌드하면 application.yaml의 kasl.admin.path가 넘어옵니다',
      );
    }
    if (problems.length > 0) {
      rmSync(prerenderDir, { recursive: true, force: true });
      fail(problems);
    }

    // 6. 서버가 읽는 산출물
    const manifest: KaslManifest = {
      version: 1,
      site: {
        defaultLocale: siteConfig.i18n.defaultLocale,
        locales: siteConfig.i18n.locales,
        themeDark: siteConfig.theme.dark,
        // 파는 사이트의 빌드에만 있다: 서버가 실행 설정과 비교한다
        ...(siteConfig.sells === true ? { sells: true } : {}),
        imageSlots: Object.fromEntries(
          Object.entries(siteConfig.imageSlots).map(([name, slot]) => [
            name,
            { displayWidth: slot.displayWidth, variants: slot.variants, aspect: slot.aspect },
          ]),
        ),
        ...(siteConfig.boards === undefined ? {} : { boards: siteConfig.boards }),
      },
      templates: {
        public: templateName(publicTemplate),
        admin: adminTemplate === false ? null : templateName(adminTemplate),
      },
      inlineScriptHashes: hashes,
      clientDir: path.relative(outDir, clientDir),
      prerenderDir: path.relative(outDir, prerenderDir),
      routes,
      menuPaths,
    };
    writeFileSync(
      path.join(outDir, 'kasl-manifest.json'),
      `${JSON.stringify(manifest, null, 2)}\n`,
    );
    // 7. 프론트 SBOM: 번들 폴더 밖이라 공개로 내주지 않는다. 사이트 Gradle 플러그인이 jar의 kasl-frontend/에 넣는다
    writeFileSync(
      path.join(outDir, SBOM_FILE),
      renderSbom(bundledPackages, siteIdentity(root), kaslTool()),
    );
    // 8. 화면 고지의 구조(관리자 화면이 그린다): /assets/licenses.txt와 같은 패키지 목록에서 만든다. 역시 번들 폴더 밖이다
    writeFileSync(path.join(outDir, NOTICES_FILE), renderNoticeData(bundledPackages));
    const prerendered = routes.filter((route) => route.file !== null).length;
    config.logger.info(`[kasl] 라우트 ${routes.length}개, 프리렌더 ${prerendered}개`);
  }

  /** 메뉴에 없는 게시판은 방문자가 찾아갈 길이 없다. 일부러 뺀 것일 수 있어 멈추지 않고 알린다 */
  function warnBoardsWithoutLink(app: SitePublicApp): void {
    if (app.boardsWithoutLink.length === 0) return;
    config.logger.warn(
      `[kasl] 메뉴와 푸터에 없는 게시판이 있습니다: ${app.boardsWithoutLink.join(', ')}. ` +
        `방문자가 찾아갈 수 있게 src/site.ts의 메뉴에 { board: '${app.boardsWithoutLink[0] ?? ''}' }를 적으세요`,
    );
  }

  /** 조건 보고를 기록에 찍는다 (`KASL_DEBUG=1`) */
  function logConditions(conditions: readonly KaslCondition[]): void {
    for (const condition of conditions) {
      config.logger.info(
        `[kasl] ${condition.kind} ${condition.name}: ${condition.source} (${condition.where})`,
      );
    }
  }

  /** 개발 서버의 조건 보고: 공개 앱을 Node에서 불러 라우트의 원본까지 적는다 */
  async function writeDevConditions(server: ViteDevServer): Promise<void> {
    const conditions: KaslCondition[] = slotConditions(files());
    try {
      const module = (await server.ssrLoadModule(`/${PUBLIC_APP_FILE}`)) as {
        default: SitePublicApp;
      };
      conditions.push(...module.default.conditions);
      warnBoardsWithoutLink(module.default);
    } catch (error) {
      config.logger.warn(
        `[kasl] 조건 보고에 라우트를 적지 못했습니다(공개 앱을 Node에서 불러오지 못함): ${error instanceof Error ? error.message : String(error)}`,
      );
    }
    writeConditions(config.root, conditions);
    if (process.env['KASL_DEBUG'] === '1') logConditions(conditions);
  }

  const main: Plugin = {
    name: 'kasl',

    async config(userConfig): Promise<UserConfig> {
      const root = path.resolve(userConfig.root ?? process.cwd());
      if (siteMode) {
        if (!isSiteRoot(root)) {
          fail([
            `${path.join(root, 'src/site.ts')}가 없습니다. 사이트 선언(defineSite)을 두거나, 직접 구성하려면 kasl({ siteConfig })로 설정을 주세요`,
          ]);
        }
        siteConfig = await loadSiteConfig(root);
        if (options.sells === true) siteConfig = { ...siteConfig, sells: true };
        refreshSiteFiles(root);
      }
      if (nested) return {};
      const input: Record<string, string> = { index: path.resolve(root, publicTemplate) };
      if (adminTemplate !== false) input['admin'] = path.resolve(root, adminTemplate);
      const result: UserConfig = {
        build: {
          // 묶음은 dist/client에 두고 그 옆에 프리렌더 결과와 라우트 목록을 둔다
          ...(userConfig.build?.outDir === undefined ? { outDir: 'dist/client' } : {}),
          rolldownOptions: { input },
        },
      };
      if (!siteMode) return result;
      return {
        ...result,
        // 진입 HTML이 가상 파일이라 의존성 미리 묶기가 HTML을 찾지 못한다: 진입 파일을 직접 알려 준다
        optimizeDeps: {
          entries: [`${GENERATED_DIR}/public-entry.ts`, `${GENERATED_DIR}/admin-entry.ts`],
        },
        server: {
          ...(userConfig.server?.host === undefined ? { host: '127.0.0.1' } : {}),
          ...(userConfig.server?.port === undefined ? { port: devPort } : {}),
          ...(devBackend === false || userConfig.server?.proxy !== undefined
            ? {}
            : {
                proxy: {
                  '/api': devBackend,
                  '/health': devBackend,
                  // media 도메인이 없는 개발 환경에서 백엔드가 올린 파일을 내주는 자리(MediaUrls.LOCAL_PREFIX)
                  '/uploads/': devBackend,
                },
              }),
        },
        preview: {
          ...(userConfig.preview?.host === undefined ? { host: '127.0.0.1' } : {}),
          ...(userConfig.preview?.port === undefined ? { port: devPort } : {}),
        },
      };
    },

    configResolved(resolved) {
      config = resolved;
      const problems = validateSiteConfig(siteConfig);
      if (problems.length > 0) fail(problems.map((problem) => `사이트 설정: ${problem}`));
      inlineScripts.set(
        templateName(publicTemplate),
        publicHeadScript({ theme: siteConfig.theme.dark !== 'off' }),
      );
      if (adminTemplate !== false)
        inlineScripts.set(templateName(adminTemplate), adminHeadScript());
      if (siteMode && !nested) {
        for (const warning of nearMissWarnings(resolved.root))
          resolved.logger.warn(`[kasl] ${warning}`);
        if (process.env['KASL_DEBUG'] === '1') logConditions(slotConditions(files()));
      }
    },

    buildStart() {
      if (nested) return;
      const themes: ThemeName[] = siteConfig.theme.dark === 'off' ? ['light'] : ['light', 'dark'];
      const failed: string[] = [];
      if (siteMode) {
        // 기본 토큰 뒤에 사이트의 토큰(바꿀 변수만)을 붙인 것이 실제로 쓰이는 값이다
        const override = files().overrides.tokens;
        let css = readFileSync(path.join(PACKAGE_ROOT, 'styles/public-tokens.css'), 'utf8');
        if (override !== null) {
          this.addWatchFile(override);
          css += `\n${readFileSync(override, 'utf8')}`;
        }
        const label =
          override === null ? 'public-tokens.css' : 'public-tokens.css + src/ui/tokens.css';
        const report = checkContrast(parseTokenCss(css, label), themes);
        if (!report.ok) failed.push(formatContrastReport(report, label));
      }
      for (const file of tokens) {
        const absolute = path.resolve(config.root, file);
        this.addWatchFile(absolute);
        const report = checkContrast(parseTokenCss(readFileSync(absolute, 'utf8'), file), themes);
        if (!report.ok) failed.push(formatContrastReport(report, file));
      }
      if (failed.length > 0) fail(failed);
    },

    resolveId(id) {
      if (id === VIRTUAL_ENTRY) return RESOLVED_VIRTUAL_ENTRY;
      return virtualHtml(id) === null ? null : id;
    },

    load(id) {
      if (id !== RESOLVED_VIRTUAL_ENTRY) return virtualHtml(id);
      const appModule = path.resolve(config.root, publicApp);
      return [
        `import app from ${JSON.stringify(appModule)};`,
        `export { renderPath, routeManifest } from '@isaacwell/kasl/prerender';`,
        `export { app };`,
      ].join('\n');
    },

    // 켜지 않은 언어의 KASL 문구는 묶음에 넣지 않는다. KASL의 사전은 한국어와 영어뿐이고, 한국어는 관리자 화면과 사전에 없는
    // 언어가 쓰므로 영어만 뺀다. 개발 서버에서는 하지 않는다: 언어를 켠 뒤 다시 시작하지 않아도 보이고, 크기는 배포할 때만 문제다
    transform(code, id) {
      if (config.command !== 'build') return null;
      return emptyEnglishMessages(code, id, siteConfig.i18n.locales);
    },

    configureServer(server) {
      if (!siteMode) return;
      const root = server.config.root;
      const send = async (
        url: string,
        html: string,
        request: Connect.IncomingMessage,
        response: ServerResponse,
      ) => {
        const body = await server.transformIndexHtml(url, html, request.originalUrl);
        response.statusCode = 200;
        response.setHeader('Content-Type', 'text/html;charset=UTF-8');
        response.end(body);
      };
      server.middlewares.use((request, response, next) => {
        const pathname = (request.url ?? '/').split('?')[0] ?? '/';
        const current = files();
        const hasFavicon = current.overrides.favicon !== null;
        if (pathname === adminBase || pathname.startsWith(`${adminBase}/`)) {
          // 서버(코어 백엔드)가 해 주는 일을 대신한다: 관리자 주소 아래의 모든 주소에 관리자 화면
          if (current.overrides['admin-html'] !== null) {
            request.url = '/admin.html';
            next();
            return;
          }
          send('/admin.html', siteAdminHtml(hasFavicon), request, response).catch(next);
          return;
        }
        if (pathname === '/favicon.svg' && !hasFavicon) {
          response.setHeader('Content-Type', 'image/svg+xml');
          response.end(readFileSync(path.join(PACKAGE_ROOT, 'assets/favicon.svg')));
          return;
        }
        next();
      });
      // 덮어쓰기 파일이나 기능의 관리자 쪽이 생기거나 없어지면 진입 파일을 다시 만든다
      const watched =
        /^(?:index\.html|admin\.html|public\/favicon\.svg|src\/ui\/[^/]+|src\/features\/[^/]+\/admin\/index\.tsx?)$/;
      server.watcher.on('all', (event, file) => {
        const relative = path.relative(root, file).split(path.sep).join('/');
        // 사이트 선언이 가져오는 선택 모듈이 바뀌면 관리자 진입 파일의 모듈 목록도 바꾼다
        if (event === 'change' && relative === SITE_FILE) {
          refreshSiteFiles(root);
          return;
        }
        if (event !== 'add' && event !== 'unlink') return;
        if (!watched.test(relative)) return;
        refreshSiteFiles(root);
        for (const warning of nearMissWarnings(root)) config.logger.warn(`[kasl] ${warning}`);
      });
      server.httpServer?.once('listening', () => {
        void writeDevConditions(server);
      });
      // 공개 화면: 다른 플러그인과 Vite가 맡지 않은 화면 요청에만 가상 진입 HTML로 답한다(Vite의 index.html 자리와 같은 순서)
      return () => {
        server.middlewares.use((request, response, next) => {
          const pathname = (request.url ?? '/').split('?')[0] ?? '/';
          const current = files();
          if (current.overrides['index-html'] !== null || !isPageRequest(request, pathname)) {
            next();
            return;
          }
          const html = sitePublicHtml(siteConfig, current.overrides.favicon !== null);
          send('/index.html', html, request, response).catch(next);
        });
      };
    },

    transformIndexHtml: {
      order: 'pre',
      handler(html, context) {
        const name = path.basename(context.filename);
        const script = inlineScripts.get(name);
        if (script === undefined) return html;
        if (!html.includes(INLINE_MARK)) {
          throw new Error(`[kasl] ${name}: ${INLINE_MARK} 자리가 없습니다`);
        }
        const out = html.replace(INLINE_MARK, () => `<script>${script}</script>`);
        const admin = adminTemplate !== false && name === templateName(adminTemplate);
        // 개발 서버의 관리자 주소. 운영에서는 서버가 같은 자리에 넣는다
        return siteMode && admin && config.command === 'serve'
          ? out.replace(HEAD_MARK, `<meta name="kasl-admin-base" content="${adminBase}" />`)
          : out;
      },
    },

    generateBundle(_outputOptions, bundle) {
      if (nested) return;
      if (siteMode && files().overrides.favicon === null) {
        // 사이트가 public/favicon.svg를 두지 않았으면 KASL의 기본 아이콘을 같은 주소에 둔다
        this.emitFile({
          type: 'asset',
          fileName: 'favicon.svg',
          source: readFileSync(path.join(PACKAGE_ROOT, 'assets/favicon.svg')),
        });
      }
      for (const [fileName, item] of Object.entries(bundle)) {
        if (item.type !== 'chunk') continue;
        const ids = Object.keys(item.modules).filter((id) => !id.startsWith('\0'));
        if (ids.length > 0 && ids.every((id) => /\.css(?:$|\?)/.test(id))) {
          styleOnlyChunks.add(fileName);
        }
        chunks[fileName] = {
          imports: item.imports,
          dynamicImports: item.dynamicImports,
          // 쓰이지 않아 통째로 지워진 모듈은 묶음에 없는 것이므로 뺀다
          modules: Object.entries(item.modules)
            .filter(([id, module]) => !id.startsWith('\0') && module.renderedLength > 0)
            .map(([id]) => path.relative(config.root, id).split(path.sep).join('/')),
        };
      }
    },

    writeBundle() {
      written = true;
    },

    // Rolldown은 플러그인의 훅을 늘 차례로 돌린다(뒤 플러그인은 이 일이 끝난 뒤에 돈다)
    async closeBundle() {
      // 묶음을 쓰지 못한 빌드(오류)와 개발 서버, 안쪽 빌드에서는 하지 않는다
      if (nested || !written || config.command !== 'build') return;
      written = false;
      await afterBuild();
    },
  };

  /**
   * 오픈소스 고지·라이선스 검사. 다른 플러그인과 Vite가 번들을 다 고친 뒤(`order: 'post'`) 돌아야 JS 번들의 첫 줄에
   * 안내가 남는다(Vite는 `generateBundle`에서 미리 불러오기 도우미를 묶음 머리에 붙인다).
   */
  const licenses: Plugin = {
    name: 'kasl:licenses',
    generateBundle: {
      order: 'post',
      handler(_outputOptions, bundle) {
        if (nested) return;
        // 오픈소스 고지와 라이선스 검사: 묶음에 실제로 든 모듈과 자산(글꼴 등)의 npm 패키지
        const bundledFiles: string[] = [];
        const tools = new Set<string>();
        for (const item of Object.values(bundle)) {
          if (item.type === 'chunk') {
            for (const [id, module] of Object.entries(item.modules)) {
              if (module.renderedLength === 0 && !/\.css(?:$|\?)/.test(id)) continue;
              bundledFiles.push(id);
              // 빌드 도구가 묶음에 넣는 도우미 코드(모듈 미리 불러오기, 묶음 실행 도우미)
              if (id.startsWith('\0vite/')) tools.add('vite');
              if (id.startsWith('\0rolldown/')) tools.add('rolldown');
            }
          } else {
            for (const name of item.originalFileNames) {
              bundledFiles.push(path.resolve(config.root, name));
            }
            // Tailwind가 만든 스타일(기본 규칙 포함)은 모듈로 잡히지 않는다. 그 머리말로 알아본다
            if (
              item.fileName.endsWith('.css') &&
              String(item.source).includes('/*! tailwindcss v')
            ) {
              tools.add('tailwindcss');
            }
          }
        }
        for (const name of tools) {
          const file = packageFile(name, config.root);
          if (file !== null) bundledFiles.push(file);
        }
        bundledPackages = collectPackages(bundledFiles, config.root);
        const licenseIssues = licenseProblems(bundledPackages, options.licenses);
        if (licenseIssues.length > 0) {
          this.error(
            `[kasl] 허용 라이선스 목록에 없는 npm 패키지가 화면 번들에 있습니다\n  ${licenseIssues.join('\n  ')}\n` +
              '  GPL·AGPL·LGPL·SSPL 등은 쓸 수 없습니다. 다른 패키지로 바꾸거나, 라이선스를 확인해 받아들일 수 있으면 ' +
              "kasl({ licenses: { allow: { '패키지': '사유' } } })에 사유와 함께 적으세요",
          );
        }
        this.emitFile({
          type: 'asset',
          fileName: LICENSES_FILE,
          source: renderLicenses(bundledPackages),
        });
        for (const [fileName, item] of Object.entries(bundle)) {
          if (item.type !== 'chunk' || !fileName.endsWith('.js')) continue;
          // 압축이 끝난 뒤라 지워지지 않는다. 소스 맵이 있으면 한 줄 내린다
          item.code = `${LICENSE_BANNER}\n${item.code}`;
          const map = bundle[`${fileName}.map`];
          if (map?.type === 'asset' && typeof map.source === 'string') {
            map.source = shiftSourceMap(map.source);
          }
        }
      },
    },
  };
  /**
   * 기본 아이콘의 `<link>`: Vite가 HTML의 자산을 처리한 뒤에 넣는다. 처리 전에 넣으면 Vite가 없는 파일을 찾으며 경고한다.
   * 아이콘은 `generateBundle`이 `favicon.svg`로 두고, 개발 서버는 미들웨어가 내준다.
   */
  const favicon: Plugin = {
    name: 'kasl:favicon',
    transformIndexHtml: {
      order: 'post',
      handler(html) {
        if (!siteMode || siteFiles === null || siteFiles.overrides.favicon !== null) return html;
        return [
          {
            tag: 'link',
            attrs: { rel: 'icon', href: '/favicon.svg', type: 'image/svg+xml' },
            injectTo: 'head',
          },
        ];
      },
    },
  };

  return siteMode ? [main, licenses, favicon] : [main, licenses];
}
