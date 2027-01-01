/**
 * 사이트 선언(`src/site.ts`) 방식의 진입 파일 만들기와 덮어쓰기 자리 판정.
 *
 * 개발 서버의 미들웨어, 빌드의 입력, 프리렌더가 모두 이 파일의 `resolveSiteFiles`·`generateSiteFiles` 하나로 같은 판정을 쓴다:
 * 정해진 자리에 실제 파일이 있으면 그것이 이기고, 없으면 KASL의 기본값이다.
 */
import { existsSync, mkdirSync, readFileSync, readdirSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import type { SiteConfig } from '../config/site-config.ts';
import type { KaslCondition } from '../site/public.tsx';

/** 사이트 선언 파일 */
export const SITE_FILE = 'src/site.ts';

/** 선택 모듈의 관리자 번들을 불러오는 글(관리자 진입 파일에 그대로 넣는다) */
const MODULE_ADMIN_LOADERS = {
  board: `async (locales) => (await import('@isaacwell/kasl/board/admin')).createBoardAdmin({ locales })`,
  moderation: `async () => (await import('@isaacwell/kasl/moderation/admin')).createModerationAdmin()`,
  member: `async (locales) => (await import('@isaacwell/kasl/member/admin')).createMemberAdmin({ locales })`,
  comment: `async () => (await import('@isaacwell/kasl/comment/admin')).createCommentAdmin()`,
  ai: `async () => (await import('@isaacwell/kasl/ai/admin')).createAiAdmin()`,
  commerce: `async () => (await import('@isaacwell/kasl/commerce/admin')).createCommerceAdmin()`,
} as const;

/** 선택 모듈의 이름 */
export type ModuleId = keyof typeof MODULE_ADMIN_LOADERS;

/**
 * 선택 모듈의 목록. 순서는 board, moderation, member, comment, ai, commerce.
 * 패키지의 `./<모듈>/site`·`./<모듈>/admin` 진입점과 같아야 한다(`test/site-plugin.test.ts`가 `package.json`의 exports와 비교한다).
 * 관리자 번들의 불러오기와 Tailwind가 클래스를 찾을 경로가 모두 이 목록에서 나온다
 */
export const MODULE_IDS = Object.keys(MODULE_ADMIN_LOADERS) as ModuleId[];

/** 사이트 선언이 가져오는 선택 모듈(`@isaacwell/kasl/<모듈>/site`). 순서는 `MODULE_IDS`를 따른다 */
export function siteModuleIds(siteSource: string): ModuleId[] {
  return MODULE_IDS.filter((id) =>
    new RegExp(`from\\s+['"]@isaacwell/kasl/${id}/site['"]`).test(siteSource),
  );
}
/** Gradle 플러그인이 `application.yaml`에서 만드는 사이트 설정 */
export const BUILD_SETTINGS_FILE = 'src/generated/build-settings.ts';
/** 플러그인이 만든 진입 파일을 두는 폴더(사이트 프론트 기준). git에 넣지 않는다 */
export const GENERATED_DIR = 'build/kasl';
/** 조건 보고 (`./kasl site conditions`가 읽는다) */
export const CONDITIONS_FILE = 'build/kasl-conditions.json';

/** 덮어쓰기 자리 하나: 사이트가 이 경로에 파일을 두면 KASL의 기본값 대신 쓰인다 */
export interface SiteSlot {
  /** 자리 이름 (`swizzle.json`의 id와 같다) */
  id: 'index-html' | 'admin-html' | 'layout' | 'tokens' | 'site-css' | 'favicon';
  /** 사이트 프론트 기준 경로 */
  file: string;
  /** 기본값의 원본 */
  defaultSource: string;
  /** 덮어쓰는 방식: 통째로 바꿈(`replace`) 또는 기본값 뒤에 덧붙임(`append`) */
  mode: 'replace' | 'append';
}

/** 정해진 덮어쓰기 자리 (`docs/recipes/overrides.md`의 표와 같다) */
export const SITE_SLOTS: readonly SiteSlot[] = [
  {
    id: 'index-html',
    file: 'index.html',
    defaultSource: '@isaacwell/kasl/vite (가상 진입 HTML)',
    mode: 'replace',
  },
  {
    id: 'admin-html',
    file: 'admin.html',
    defaultSource: '@isaacwell/kasl/vite (가상 진입 HTML)',
    mode: 'replace',
  },
  {
    id: 'layout',
    file: 'src/ui/SiteLayout.tsx',
    defaultSource: '@isaacwell/kasl/site-ui (DefaultLayout)',
    mode: 'replace',
  },
  {
    id: 'tokens',
    file: 'src/ui/tokens.css',
    defaultSource: '@isaacwell/kasl/styles/public-tokens.css',
    mode: 'append',
  },
  {
    id: 'site-css',
    file: 'src/ui/site.css',
    defaultSource: '@isaacwell/kasl/styles/public.css',
    mode: 'append',
  },
  {
    id: 'favicon',
    file: 'public/favicon.svg',
    defaultSource: '@isaacwell/kasl/assets/favicon.svg',
    mode: 'replace',
  },
];

export type SiteSlotId = SiteSlot['id'];

/** 사이트 프론트의 파일 판정 결과 */
export interface SiteFiles {
  root: string;
  /** 자리 → 사이트가 둔 파일(절대 경로). 없으면 null(기본값) */
  overrides: Readonly<Record<SiteSlotId, string | null>>;
  /** 관리자 쪽이 있는 기능: 폴더 이름 → `admin/index.ts(x)`의 절대 경로 */
  featureAdmins: ReadonlyArray<{ id: string; file: string }>;
}

/** 사이트 선언 방식의 사이트인가 (`src/site.ts`가 있다) */
export function isSiteRoot(root: string): boolean {
  return existsSync(path.join(root, SITE_FILE));
}

/** 정해진 자리에 실제 파일이 있는지 본다. 개발 서버, 빌드, 프리렌더, 조건 보고가 모두 이 판정을 쓴다 */
export function resolveSiteFiles(root: string): SiteFiles {
  const overrides = Object.fromEntries(
    SITE_SLOTS.map((slot) => {
      const file = path.join(root, slot.file);
      return [slot.id, existsSync(file) ? file : null];
    }),
  ) as Record<SiteSlotId, string | null>;
  const featuresDir = path.join(root, 'src/features');
  const featureAdmins = existsSync(featuresDir)
    ? readdirSync(featuresDir, { withFileTypes: true })
        .filter((entry) => entry.isDirectory())
        .map((entry) => entry.name)
        .sort()
        .flatMap((id) => {
          const file = ['index.ts', 'index.tsx']
            .map((name) => path.join(featuresDir, id, 'admin', name))
            .find((candidate) => existsSync(candidate));
          return file === undefined ? [] : [{ id, file }];
        })
    : [];
  return { root, overrides, featureAdmins };
}

/** 두 낱말의 편집 거리 (자리 이름과 비슷한 파일 이름을 찾는 데만 쓴다) */
function editDistance(a: string, b: string): number {
  const previous = Array.from({ length: b.length + 1 }, (_, index) => index);
  for (let i = 1; i <= a.length; i += 1) {
    let diagonal = previous[0] ?? 0;
    previous[0] = i;
    for (let j = 1; j <= b.length; j += 1) {
      const above = previous[j] ?? 0;
      previous[j] = Math.min(
        above + 1,
        (previous[j - 1] ?? 0) + 1,
        diagonal + (a[i - 1] === b[j - 1] ? 0 : 1),
      );
      diagonal = above;
    }
  }
  return previous[b.length] ?? 0;
}

/**
 * `src/ui/`에서 덮어쓰기 자리와 이름이 비슷하지만 같지 않은 파일을 찾는다(오타로 덮어쓰기가 조용히 안 되는 일을 막는다).
 * 대소문자만 다르거나, 확장자만 다르거나, 편집 거리가 2 이하이면 비슷하다고 본다.
 *
 * @returns 경고 문장 목록
 */
export function nearMissWarnings(root: string): string[] {
  const uiDir = path.join(root, 'src/ui');
  if (!existsSync(uiDir)) return [];
  const known = SITE_SLOTS.filter((slot) => slot.file.startsWith('src/ui/')).map((slot) =>
    path.basename(slot.file),
  );
  const warnings: string[] = [];
  for (const name of readdirSync(uiDir)) {
    if (known.includes(name)) continue;
    const stem = (file: string) => file.replace(/\.[^.]+$/, '').toLowerCase();
    const close = known.find(
      (slot) =>
        slot.toLowerCase() === name.toLowerCase() ||
        stem(slot) === stem(name) ||
        editDistance(slot.toLowerCase(), name.toLowerCase()) <= 2,
    );
    if (close !== undefined) {
      warnings.push(
        `src/ui/${name}: 덮어쓰기 자리 src/ui/${close}와 이름이 비슷하지만 같지 않아 쓰이지 않습니다. 자리로 쓰려면 이름을 정확히 맞추세요`,
      );
    }
  }
  return warnings;
}

/** 자리마다 어느 원본을 쓰는지 (조건 보고의 `slot` 줄) */
export function slotConditions(files: SiteFiles): KaslCondition[] {
  return SITE_SLOTS.map((slot) => {
    const file = files.overrides[slot.id];
    return file === null
      ? { kind: 'slot', name: slot.id, source: 'kasl', where: slot.defaultSource }
      : {
          kind: 'slot',
          name: slot.id,
          source: 'site',
          where: slot.mode === 'append' ? `${slot.file} (기본값 뒤에 덧붙임)` : slot.file,
        };
  });
}

/** 조건 보고 파일을 쓴다 (`frontend/build/kasl-conditions.json`) */
export function writeConditions(root: string, conditions: readonly KaslCondition[]): void {
  const file = path.join(root, CONDITIONS_FILE);
  mkdirSync(path.dirname(file), { recursive: true });
  writeFileSync(file, `${JSON.stringify(conditions, null, 2)}\n`);
}

/** 진입 HTML이 부르는 진입 파일 (사이트 프론트 기준 주소) */
export const PUBLIC_ENTRY_URL = `/${GENERATED_DIR}/public-entry.ts`;
export const ADMIN_ENTRY_URL = `/${GENERATED_DIR}/admin-entry.ts`;
/** 공개 앱 모듈(브라우저 진입과 프리렌더가 함께 쓴다) */
export const PUBLIC_APP_FILE = `${GENERATED_DIR}/public-app.ts`;

const FAVICON_LINK = '<link rel="icon" href="/favicon.svg" type="image/svg+xml" />';

/** 공개 진입 HTML. 서버가 채울 자리(`<!--kasl:…-->`)는 사이트가 덮어쓴 HTML에도 같은 글자로 있어야 한다 */
export function publicHtml(config: SiteConfig, siteFavicon: boolean): string {
  const scheme = config.theme.dark === 'off' ? 'light' : 'light dark';
  return [
    '<!doctype html>',
    `<html lang="${config.i18n.defaultLocale}">`,
    '  <head>',
    '    <meta charset="utf-8" />',
    '    <meta name="viewport" content="width=device-width, initial-scale=1" />',
    `    <meta name="color-scheme" content="${scheme}" />`,
    ...(siteFavicon ? [`    ${FAVICON_LINK}`] : []),
    '    <!--kasl:inline-->',
    '    <!--kasl:head-->',
    `    <script type="module" src="${PUBLIC_ENTRY_URL}"></script>`,
    '  </head>',
    '  <body>',
    '    <div id="root"><!--kasl:body--></div>',
    '    <!--kasl:data-->',
    '  </body>',
    '</html>',
    '',
  ].join('\n');
}

/** 관리자 진입 HTML. 관리자 화면은 공개 다크 모드와 관계없이 두 테마를 제공한다 */
export function adminHtml(siteFavicon: boolean): string {
  return [
    '<!doctype html>',
    '<html lang="ko">',
    '  <head>',
    '    <meta charset="utf-8" />',
    '    <meta name="viewport" content="width=device-width, initial-scale=1" />',
    '    <meta name="color-scheme" content="light dark" />',
    '    <meta name="robots" content="noindex" />',
    ...(siteFavicon ? [`    ${FAVICON_LINK}`] : []),
    '    <!--kasl:inline-->',
    '    <!--kasl:head-->',
    `    <script type="module" src="${ADMIN_ENTRY_URL}"></script>`,
    '  </head>',
    '  <body>',
    '    <div id="root"></div>',
    '  </body>',
    '</html>',
    '',
  ].join('\n');
}

const HEADER =
  '// KASL Vite 플러그인(kasl())이 만든 파일이다. 고치지 않는다: 개발 서버와 빌드가 시작할 때마다 다시 만든다.\n';

/** 생성 폴더에서 사이트 파일로 가는 상대 경로 */
function fromGenerated(root: string, file: string): string {
  const relative = path.relative(path.join(root, GENERATED_DIR), file).split(path.sep).join('/');
  return relative.startsWith('.') ? relative : `./${relative}`;
}

/** CSS의 `@source`·`@import`에 넣을 경로 */
const cssPath = (value: string) => JSON.stringify(value.split(path.sep).join('/'));

/**
 * 생성 폴더에 둘 파일의 내용을 만든다: 공개 앱, 공개·관리자 진입 파일, 공개·관리자 진입 스타일.
 *
 * @param packageRoot 설치된 `@isaacwell/kasl` 폴더. Tailwind가 기본 부품의 클래스를 찾을 곳이다
 * @param devAdminBase 개발 서버의 관리자 주소. 첫 화면의 개발 안내가 가리킨다
 */
export function generateSiteFiles(
  files: SiteFiles,
  config: SiteConfig,
  packageRoot: string,
  devAdminBase = '/admin',
  sells = false,
): Record<string, string> {
  // 플러그인의 `sells` 옵션(판매하지 않는 설정 파일로 판매하는 사이트를 빌드한다)
  const appConfig = sells ? '{ ...siteConfig, sells: true }' : 'siteConfig';
  const { root, overrides } = files;
  const site = fromGenerated(root, path.join(root, SITE_FILE));
  const siteConfig = fromGenerated(root, path.join(root, BUILD_SETTINGS_FILE));
  const dist = path.join(packageRoot, 'dist');

  const layout = overrides.layout;
  const publicApp = [
    HEADER,
    `import { createSitePublicApp } from '@isaacwell/kasl/site';`,
    `import { createDevHomeGuide } from '@isaacwell/kasl/site-ui';`,
    `import site from '${site}';`,
    `import { siteConfig } from '${siteConfig}';`,
    ...(layout === null ? [] : [`import { SiteLayout } from '${fromGenerated(root, layout)}';`]),
    '',
    '// 브라우저 진입(public-entry.ts)과 빌드의 프리렌더가 같은 앱을 쓴다',
    'export default createSitePublicApp(site, {',
    `  config: ${appConfig},`,
    ...(layout === null ? [] : ['  layout: SiteLayout,']),
    '  dev: import.meta.env.DEV,',
    '  // 배포하는 빌드에서는 조건이 거짓이라 개발 안내의 코드와 글이 번들에서 빠진다',
    `  homeGuide: import.meta.env.DEV ? createDevHomeGuide({ adminPath: ${JSON.stringify(devAdminBase)} }) : undefined,`,
    '});',
    '',
  ].join('\n');

  // 쓰는 선택 모듈: site.ts가 가져오는 모듈의 사이트 번들(`@isaacwell/kasl/<모듈>/site`)
  const usedModules = siteModuleIds(readFileSync(path.join(root, SITE_FILE), 'utf8'));
  // 회원의 글쓰기 편집기가 있는 사이트: 편집기 스타일은 편집기를 놓을 때만 받는다
  const memberEditor = usedModules.includes('member');

  const publicEntry = [
    HEADER,
    `import './site.css';`,
    `import app from './public-app.ts';`,
    ...(memberEditor
      ? [
          `import { setEditorStyles } from '@isaacwell/kasl/site';`,
          '',
          '// 회원의 글쓰기 편집기의 스타일. 편집기를 놓은 화면만 받는다',
          `setEditorStyles(() => import('./editor.css'));`,
        ]
      : []),
    '',
    'app.mount();',
    '',
  ].join('\n');

  const adminImports = files.featureAdmins.map(
    (feature, index) => `import feature${index} from '${fromGenerated(root, feature.file)}';`,
  );
  const adminFeatures = files.featureAdmins.map(
    (feature, index) => `    ${JSON.stringify(feature.id)}: feature${index},`,
  );
  // 관리자 번들에는 쓰는 선택 모듈의 관리자 쪽만 넣는다
  const adminModules = usedModules.map((id) => `    ${id}: ${MODULE_ADMIN_LOADERS[id]},`);
  const adminEntry = [
    HEADER,
    `import './admin.css';`,
    `import { createSiteAdminApp } from '@isaacwell/kasl/site/admin';`,
    `import site from '${site}';`,
    `import { siteConfig } from '${siteConfig}';`,
    ...adminImports,
    '',
    '// 기능의 관리자 쪽(src/features/<id>/admin/index.ts)은 관리자 번들에만 들어간다',
    'void createSiteAdminApp(site, {',
    `  config: ${appConfig},`,
    '  features: {',
    ...adminFeatures,
    '  },',
    '  modules: {',
    ...adminModules,
    '  },',
    '}).then((app) => {',
    '  app.mount();',
    '});',
    '',
  ].join('\n');

  /*
   * Tailwind가 KASL 부품의 클래스를 찾을 곳. 패키지는 tsc가 파일마다 내보내므로(묶지 않는다) 진입 파일 하나만 주면
   * 그 파일이 가져오는 다른 파일의 클래스는 빠진다. 그래서 폴더째 준다.
   * 선택 모듈은 사이트가 켜지 않은 것까지 모두 넣는다: 모듈끼리 부품을 나눠 쓰고(댓글·회원이 신고 부품을 쓴다),
   * 스타일에는 쓰이는 클래스만 생기므로 켜지 않은 모듈 몫은 몇 줄이다. 공개 번들 분리는 스크립트의 규칙이고
   * 스타일 경로와는 상관이 없다. 관리자 스타일은 모듈의 관리자 쪽까지 보고(관리자 화면, 미리보기가 그리는 공개 부품),
   * 공개 스타일은 관리자 쪽(`<모듈>/admin`)을 뺀다
   */
  const sources = [
    path.join(dist, 'site-ui'),
    path.join(dist, 'ui'),
    path.join(dist, 'site'),
    ...MODULE_IDS.map((id) => path.join(dist, id)),
  ];
  const adminOnly = [
    path.join(dist, 'site/admin'),
    ...MODULE_IDS.map((id) => path.join(dist, id, 'admin')),
  ];
  const siteCss = [
    '/* KASL Vite 플러그인(kasl())이 만든 공개 진입 스타일이다. 고치지 않는다: 바꿀 토큰은 src/ui/tokens.css, 더할 규칙은 src/ui/site.css에 둔다 */',
    `@import 'tailwindcss' source(none);`,
    `@import '@isaacwell/kasl/styles/base.css';`,
    ...(config.theme.dark === 'off' ? [] : [`@import '@isaacwell/kasl/styles/dark.css';`]),
    `@import '@isaacwell/kasl/styles/public-tokens.css';`,
    ...(overrides.tokens === null
      ? []
      : [`@import ${cssPath(fromGenerated(root, overrides.tokens))};`]),
    `@import '@isaacwell/kasl/styles/body.css';`,
    `@import '@isaacwell/kasl/styles/public.css';`,
    ...(overrides['site-css'] === null
      ? []
      : [`@import ${cssPath(fromGenerated(root, overrides['site-css']))};`]),
    '',
    `@source ${cssPath(fromGenerated(root, path.join(root, 'src')))};`,
    ...sources.map((source) => `@source ${cssPath(source)};`),
    ...adminOnly.map((source) => `@source not ${cssPath(source)};`),
    '',
  ].join('\n');

  const adminCss = [
    '/* KASL Vite 플러그인(kasl())이 만든 관리자 진입 스타일이다. 고치지 않는다 */',
    `@import '@isaacwell/kasl/styles/admin.css';`,
    '',
    '/* 사이트 기능과 선택 모듈의 관리자 화면, 미리보기가 그리는 공개 상세 부품의 클래스 */',
    `@source ${cssPath(fromGenerated(root, path.join(root, 'src')))};`,
    ...sources.map((source) => `@source ${cssPath(source)};`),
    '',
  ].join('\n');

  /*
   * 회원의 글쓰기 편집기의 스타일. 공개 스타일이 이미 문서에 있는데 뒤늦게 붙으므로, 같은 이름의 클래스가 공개 화면의 차례를
   * 뒤집지 않게 편집기의 감싸개(`.kasl-editor-scope`) 안에서만 통하게 한다. 토큰의 값은 공개 스타일의 변수를 그대로 쓰고(`@reference`는
   * 값을 다시 내보내지 않는다), Tailwind의 기본 값은 공개 스타일에 없을 수 있어 규칙 안에 값을 적는다(`theme(reference inline)`)
   */
  const editorCss = [
    '/* KASL Vite 플러그인(kasl())이 만든 회원 글쓰기 편집기의 스타일이다. 고치지 않는다 */',
    `@layer theme, base, components, utilities;`,
    `@import 'tailwindcss/theme.css' theme(reference inline);`,
    `@reference '@isaacwell/kasl/styles/base.css';`,
    ...(config.theme.dark === 'off' ? [] : [`@reference '@isaacwell/kasl/styles/dark.css';`]),
    `@reference '@isaacwell/kasl/styles/public-tokens.css';`,
    ...(overrides.tokens === null
      ? []
      : [`@reference ${cssPath(fromGenerated(root, overrides.tokens))};`]),
    `@import '@isaacwell/kasl/styles/editor.css';`,
    '',
    `@source ${cssPath(path.join(dist, 'editor'))};`,
    `@source ${cssPath(path.join(dist, 'ui'))};`,
    '',
    '@layer utilities {',
    '  .kasl-editor-scope {',
    '    @tailwind utilities source(none);',
    '  }',
    '}',
    '',
  ].join('\n');

  return {
    'public-app.ts': publicApp,
    'public-entry.ts': publicEntry,
    'admin-entry.ts': adminEntry,
    'site.css': siteCss,
    'admin.css': adminCss,
    ...(memberEditor ? { 'editor.css': editorCss } : {}),
  };
}

/** 생성 파일을 쓴다. 내용이 같으면 건드리지 않는다(개발 서버가 까닭 없이 다시 불러오지 않게) */
export function writeSiteFiles(root: string, generated: Record<string, string>): void {
  const dir = path.join(root, GENERATED_DIR);
  mkdirSync(dir, { recursive: true });
  for (const [name, content] of Object.entries(generated)) {
    const file = path.join(dir, name);
    if (existsSync(file) && readFileSync(file, 'utf8') === content) continue;
    writeFileSync(file, content);
  }
}
