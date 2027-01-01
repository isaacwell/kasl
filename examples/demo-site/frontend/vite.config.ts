import { readFileSync } from 'node:fs';
import path from 'node:path';
import { kasl } from '@isaacwell/kasl/vite';
import { type Plugin, defineConfig } from 'vite';
// 가짜 백엔드는 이 저장소 안에서만 통한다(화면 E2E와 `npm run dev`가 쓴다). 사이트는 `kasl()`만 두고, 개발 서버가 실제
// 백엔드로 넘긴다(`/api`, `/health`).
// 사이트 코드(`src/**`)는 코어의 내부 경로를 가져오지 않는다(`kasl/no-core-internals`). 이 설정 파일만 예외다.
import { fakeAdminApi } from '../../../frontend/packages/kasl/styleguide/fake-api.ts';
import { fakeFirstHtml } from '../../../frontend/packages/kasl/styleguide/fake-first-html.ts';
import { demoLayoutData, demoPageProviders } from './e2e/fake-providers.ts';

/**
 * 데모 사이트의 프론트 빌드 설정. 사이트의 설정은 `plugins: [kasl()]` 한 줄이고, 아래는 가짜 백엔드를 더한 것이다.
 *
 * - `npm run build`: `kasl()`이 `src/site.ts`로 진입 HTML·진입 파일을 만들고, 공개 번들과 관리자 번들을 만들고, 고정 페이지를
 *   언어마다 프리렌더하고, 서버가 읽는 `dist/kasl-manifest.json`을 쓴다. 토큰 대비, 라우트 선언, 관리자 코드 분리를 함께 검사한다.
 * - `npm run dev`: 개발 서버. 백엔드 대신 가짜 API가 답한다. 환경 변수 `KASL_DEMO_BACKEND`(백엔드 주소)가 있으면 가짜 API와
 *   가짜 첫 HTML·견본 이미지를 빼고 그 백엔드로 넘긴다(`./kasl-repo demo dev`가 준다).
 * - `npm run preview`: 빌드 결과를 백엔드의 첫 HTML과 같은 방식으로 채워 내준다(E2E가 쓴다).
 *
 * 포트는 다른 작업과 겹치지 않게 `KASL_DEMO_PORT`로 바꿀 수 있다.
 */
const port = Number(process.env['KASL_DEMO_PORT'] ?? 5350);
/**
 * E2E(`playwright.config.ts`의 webServer)가 띄운 서버인지. E2E 서버는 HMR을 끈다: 테스트 도중에 같은 checkout의 파일이 바뀌거나
 * 의존성을 다시 묶어도 열린 화면이 처음 상태로 돌아가지 않게 한다(코어 스타일 가이드와 같다). 새로 여는 화면은 바뀐 소스를 받는다
 */
const e2e = process.env['KASL_DEMO_E2E'] === '1';
/** 실제 백엔드의 주소(`./kasl-repo demo dev`). 없으면 가짜 API로 돈다(화면 E2E와 `npm run dev`) */
const realBackend = process.env['KASL_DEMO_BACKEND'];
const backend = realBackend === undefined || realBackend === '' ? false : realBackend;

/**
 * Vite의 의존성 캐시 폴더. `./kasl-repo test ui demo`가 묶음·엔진마다 따로 준다: 같은 때에 도는 개발 서버(전체 검사의
 * ui-demo-chromium·ui-demo-firefox·ui-demo-webkit)가 이 폴더의 `node_modules/.vite`를 함께 다시 쓰지 않게 한다(코어 스타일 가이드와 같다). 없으면 Vite의 기본값
 */
const cacheDir = process.env['KASL_VITE_CACHE_DIR'];

/** 개발 서버의 관리자 주소(`kasl()`의 기본값과 같다). 운영에서는 서버 실행 설정이고 빌드 파일에 들어가지 않는다 */
const ADMIN_BASE = '/admin';

/** 가짜 백엔드가 견본 이미지의 주소로 내주는 그림. 가짜 백엔드와 함께 지운다 */
const SAMPLE_DIR = path.resolve(
  import.meta.dirname,
  '../../../frontend/packages/kasl/styleguide/public',
);

/** 가짜 백엔드의 견본 이미지를 개발 서버에서 내준다 */
function sampleImages(): Plugin {
  return {
    name: 'demo-site-sample-images',
    apply: 'serve',
    configureServer(server) {
      server.middlewares.use((request, response, next) => {
        const pathname = (request.url ?? '/').split('?')[0] ?? '/';
        const sample = /^\/(sample-(?:480|1440)\.svg)$/.exec(pathname);
        if (sample === null) {
          next();
          return;
        }
        response.setHeader('Content-Type', 'image/svg+xml');
        response.end(readFileSync(path.join(SAMPLE_DIR, sample[1] ?? '')));
      });
    },
  };
}

/**
 * 데모를 판매하는 사이트로 빌드할지. `npm run build:selling`(`./kasl-repo demo start --selling`)이나 백엔드와 같은 환경 변수
 * `SPRING_PROFILES_ACTIVE=selling`(`./kasl-repo demo dev`)으로 정한다. `src/site.ts`가 이 값으로 주문·결제 모듈과 상점을 넣는다
 */
const isSelling = (mode: string) =>
  mode === 'selling' ||
  (process.env['SPRING_PROFILES_ACTIVE'] ?? '').split(',').includes('selling');

/** 판매하지 않는 사이트로 빌드할 때 빈 모듈로 대체할 코드와, 가져오는 쪽이 요구하는 이름 */
const SELLING_ONLY: readonly { id: RegExp; code: string }[] = [
  {
    id: /^@isaacwell\/kasl\/commerce\/(?:site|admin)$/,
    code: 'export const commerce = undefined; export const createCommerceAdmin = undefined;',
  },
  {
    id: /\/features\/shop\/(?:admin\/)?index\.ts$/,
    code: 'export default undefined; export const SHOP_PATH = undefined; export const shopTitles = undefined;',
  },
];

/**
 * 판매하지 않는 사이트의 빌드에서 주문·결제 모듈과 상점의 코드를 제외한다. `src/site.ts`의 조건만으로는 사용하지 않는 화면의 묶음과
 * 관리자 화면이 남는다: KASL은 `src/site.ts`의 import와 `src/features/<기능>/admin`의 파일로 관리자 묶음을 만든다. 실제 사이트는 한 가지로만
 * 빌드하므로 필요하지 않다.
 */
function withoutSelling(): Plugin {
  const prefix = '\0demo-not-selling:';
  return {
    name: 'demo-site-without-selling',
    enforce: 'pre',
    resolveId: (id) => {
      const index = SELLING_ONLY.findIndex((entry) => entry.id.test(id));
      return index < 0 ? null : `${prefix}${String(index)}`;
    },
    load: (id) =>
      id.startsWith(prefix) ? SELLING_ONLY[Number(id.slice(prefix.length))]?.code : null,
  };
}

export default defineConfig(({ mode }) => ({
  define: {
    'import.meta.env.VITE_DEMO_SELLING': JSON.stringify(String(isSelling(mode))),
  },
  ...(cacheDir === undefined || cacheDir === '' ? {} : { cacheDir }),
  plugins: [
    ...(isSelling(mode) ? [] : [withoutSelling()]),
    // `sells`: 데모는 판매하지 않는 설정이 기본이고, 같은 빌드를 판매하는 설정(백엔드의 프로필 `selling`)으로도 실행한다.
    // 사이트는 주지 않는다: `application.yaml`의 `kasl.legal.sales`에서 온다
    // `firstLoadLimit`: 모듈을 모두 쓰는 이 사이트에서 방문자가 처음 받는 스크립트의 상한(gzip KB). 2026년 12월에 200KB이고 그 가운데
    // 약 130KB가 React와 라우터다. 화면이나 사전을 정적으로 가져오는 한 줄로 수십 KB가 다시 늘 수 있어 여기서 막는다
    kasl({
      sells: true,
      // 판매하는 사이트에는 주문·결제의 화면 제목과 상점의 메뉴가 더 들어간다
      firstLoadLimit: isSelling(mode) ? 220 : 215,
      dev: { port, backend, adminBase: ADMIN_BASE },
    }),
    ...(backend === false
      ? [
          sampleImages(),
          fakeAdminApi({ site: 'demo' }),
          fakeFirstHtml({
            adminPath: ADMIN_BASE,
            siteName: { ko: 'KASL 데모', en: 'KASL Demo' },
            providers: demoPageProviders,
            layoutData: demoLayoutData,
            sampleDir: SAMPLE_DIR,
          }),
        ]
      : []),
  ],
  // 본문 에디터(Tiptap)는 화면에 놓일 때 불러오는 묶음이다. 그 의존성을 처음부터 미리 묶어 두지 않으면
  // 에디터를 처음 쓸 때 개발 서버가 의존성을 다시 묶으면서 화면을 통째로 다시 불러온다(E2E가 흔들린다)
  optimizeDeps: {
    entries: ['node_modules/@isaacwell/kasl/dist/editor/EditorImpl.js'],
  },
  server: {
    // 코어 패키지와 의존성은 이 폴더 밖(`frontend/`)에 있다(`node_modules`가 그곳을 가리키는 링크다)
    fs: { allow: ['.', '../../../frontend'] },
    ...(e2e ? { hmr: false } : {}),
  },
}));
