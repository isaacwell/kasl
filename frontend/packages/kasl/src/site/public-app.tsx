import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { createRoot, hydrateRoot, type Root } from 'react-dom/client';
import { type RouteObject, createBrowserRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { isClientError } from '../api/errors.ts';
import { readInitialData, seedInitialData } from '../api/query.ts';
import type { SiteConfig } from '../config/site-config.ts';
import { type PublicRoutesOptions, createPublicRoutes } from '../routing/createPublicRoutes.tsx';
import { guardFileDrops } from '../routing/file-drop-guard.ts';
import { type PublicRoute, routePreload } from '../routing/routes.ts';
import {
  NoSignupContext,
  NoTermsPageContext,
  type ServedSiteNames,
  ServedSiteNamesContext,
  localeOfPath,
  preferServedName,
} from './served-name.ts';

/** 프리렌더한 HTML의 `#root`에 붙는 표시. 있으면 이어서 동작(`hydrateRoot`)하고 없으면 새로 그린다. */
export const PRERENDER_ATTRIBUTE = 'data-kasl-render';

export interface PublicAppOptions extends PublicRoutesOptions {
  /** 각 기능의 `index.ts`가 내보낸 공개 라우트를 모은 목록 */
  routes: readonly PublicRoute[];
}

export interface PublicApp {
  config: SiteConfig;
  /** 선언 그대로의 라우트. 빌드가 라우트 목록과 프리렌더에 쓴다 */
  routeDefs: readonly PublicRoute[];
  /** React Router 라우트 (언어별로 펼친 것) */
  routes: RouteObject[];
  /**
   * 브라우저에서 앱을 시작한다. 기본 자리는 `#root`.
   * 돌려준 함수는 화면을 내리고 라우터와 조회 캐시를 정리한다(테스트가 테스트마다 내린다)
   */
  mount: (root?: HTMLElement) => () => void;
}

/** 서버가 채운 첫 HTML에 사이트 이름을 싣는 메타의 이름 (백엔드 `FirstHtml.SITE_NAME_META`) */
export const SITE_NAME_META = 'kasl-site-name';

/**
 * 서버가 첫 HTML에 적은 사이트 이름을 읽는다. 서버가 채우지 않은 HTML(개발 서버)이면 null.
 *
 * 사이트 이름은 관리자가 설정 저장소에서 바꾸는 값이라 빌드에 든 이름과 다를 수 있다. 서버는 채운 모든 첫 HTML(공개 주소,
 * 404 HTML 템플릿, 관리자 화면)에 `<meta name="kasl-site-name">`을 넣는다. 이름이 비었으면 값이 빈 글자다(제목에 이름을 붙이지 않는다).
 * 이 태그가 없으면 빌드에 든 이름을 쓴다. `og:site_name`은 공유용이라 읽지 않는다.
 */
export function servedSiteName(root: Document = document): string | null {
  const meta = root.querySelector(`meta[name="${SITE_NAME_META}"]`);
  return meta === null ? null : (meta.getAttribute('content') ?? '').trim();
}

/**
 * 서버가 첫 HTML에 적은 언어마다의 사이트 이름. 첫 주소의 언어는 `servedSiteName`의 이름이고, 사이트가 켠 다른 언어는
 * `<meta name="kasl-site-name-<언어>">`에 있다. 서버가 채우지 않은 HTML이면 null.
 */
function servedSiteNames(config: SiteConfig): ServedSiteNames | null {
  const name = servedSiteName();
  if (name === null) return null;
  const names: Record<string, string> = {};
  for (const locale of config.i18n.locales) {
    const meta = document.querySelector(`meta[name="${SITE_NAME_META}-${locale}"]`);
    if (meta !== null) names[locale] = (meta.getAttribute('content') ?? '').trim();
  }
  names[localeOfPath(window.location.pathname, config)] = name;
  return names;
}

/** 서버가 채운 첫 HTML에 방문자의 회원 가입을 받지 않는 사이트임을 싣는 메타의 이름 (백엔드 `FirstHtml.NO_SIGNUP_META`) */
const NO_SIGNUP_META = 'kasl-no-signup';

/** 서버가 채운 첫 HTML에 이용약관 페이지가 없는 사이트임을 싣는 메타의 이름 (백엔드 `FirstHtml.NO_TERMS_META`) */
const NO_TERMS_META = 'kasl-no-terms';

/**
 * 공개 화면 앱을 만든다. 사이트의 공개 진입 파일이 한 번 부르고 `mount()`한다.
 * 빌드의 프리렌더도 같은 앱을 가져다 쓰므로, 이 함수는 브라우저 전용 값을 건드리지 않는다(`mount`만 건드린다).
 *
 * `mount`가 하는 일:
 * - 서버가 첫 HTML에 넣은 초기 데이터를 쿼리 캐시에 넣는다(`staleTime` 포함).
 * - 서버가 첫 HTML에 적은 사이트 이름이 있으면 제목과 배치의 머리글·바닥글에 그 이름을 쓴다(`servedSiteName`, `useSite().name`).
 *   화면에서 다른 언어로 옮겨 가도 서버가 함께 적은 그 언어의 이름을 쓴다.
 * - 고정 페이지는 미리 만든 HTML 위에 잇고(`hydrateRoot`), 데이터 페이지와 404는 서버 본문을 새로 그린다(`createRoot`).
 *   처음 연 화면의 코드를 나중에 받는 라우트(`lazyPage`)면 받은 뒤에 한다. 그동안 서버의 첫 HTML이 그대로 있다.
 */
export function createPublicApp(options: PublicAppOptions): PublicApp {
  const routes = createPublicRoutes(options.routes, options);

  function mount(root: HTMLElement | null = document.getElementById('root')): () => void {
    if (root === null) throw new Error('앱을 그릴 #root 요소가 없습니다');
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: {
          // 4xx는 다시 불러도 같다(없는 글, 공개가 아닌 글). 바로 404 화면을 보이고, 연결 문제와 5xx만 한 번 더 시도한다
          retry: (count, error) => count < 1 && !isClientError(error),
        },
      },
    });
    seedInitialData(queryClient, readInitialData());
    const noTerms = document.querySelector(`meta[name="${NO_TERMS_META}"]`) !== null;
    const noSignup = document.querySelector(`meta[name="${NO_SIGNUP_META}"]`) !== null;
    const served = servedSiteNames(options.config);
    const browserRoutes =
      served === null
        ? routes
        : createPublicRoutes(options.routes, {
            ...options,
            siteName: preferServedName(options.siteName, served),
          });

    const router = createBrowserRouter(browserRoutes);
    const app = (
      <QueryClientProvider client={queryClient}>
        <ServedSiteNamesContext value={served}>
          <NoTermsPageContext value={noTerms}>
            <NoSignupContext value={noSignup}>
              <RouterProvider router={router} />
            </NoSignupContext>
          </NoTermsPageContext>
        </ServedSiteNamesContext>
      </QueryClientProvider>
    );

    const releaseDrops = guardFileDrops();
    let reactRoot: Root | null = null;
    let stopped = false;
    const start = (complete: boolean) => {
      if (stopped) return;
      if (complete && root.getAttribute(PRERENDER_ATTRIBUTE) === 'prerender') {
        reactRoot = hydrateRoot(root, app, {
          onRecoverableError(error) {
            // 미리 만든 HTML과 첫 화면이 다르다는 뜻이다. E2E가 이 로그를 실패로 본다.
            console.error('[kasl] hydration 오류', error);
          },
        });
      } else {
        reactRoot = createRoot(root);
        reactRoot.render(app);
      }
    };
    const preload = routePreload(router.state.matches);
    if (preload === undefined) start(true);
    // 코드를 받지 못했으면 미리 만든 HTML에 이을 화면이 없다: 새로 그린다. 화면이 한 번 더 받아 보고, 그래도 안 되면 오류 안내와 [새로 고침]을 보인다
    else
      void preload().then(
        () => {
          start(true);
        },
        () => {
          start(false);
        },
      );
    return () => {
      stopped = true;
      releaseDrops();
      reactRoot?.unmount();
      router.dispose();
      queryClient.clear();
    };
  }

  return { config: options.config, routeDefs: options.routes, routes, mount };
}
