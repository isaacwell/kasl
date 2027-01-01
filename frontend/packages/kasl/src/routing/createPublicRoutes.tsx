import { type ComponentType, useEffect } from 'react';
import { Navigate, Outlet, type RouteObject, useLocation } from 'react-router';
import type { SiteConfig } from '../config/site-config.ts';
import { ImageSlotsProvider } from '../site/Image.tsx';
import { preloadOf } from '../site/lazy-page.tsx';
import { LeaveDialogProvider } from '../site/LeaveDialog.tsx';
import type { LocalizedText } from '../i18n/dictionary.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useT } from '../i18n/react.tsx';
import { RouterShell, useDocumentPath, usePageTitle } from './RouterShell.tsx';
import { withRouteErrors } from './RouteError.tsx';
import {
  type KaslHandle,
  type PublicRoute,
  UNAVAILABLE_LOCALE_PARAM,
  fallbackLocale,
  localePrefix,
  localizedPath,
  routeLocales,
} from './routes.ts';

export interface PublicRoutesOptions {
  config: SiteConfig;
  siteName: LocalizedText;
  /** 사이트의 머리글·푸터를 그리는 배치. 안에 `<Outlet />`을 둔다 */
  layout: ComponentType;
  /** 없는 주소의 화면. `<PageHeading>`을 갖춰야 한다 */
  notFound: ComponentType;
}

interface UnavailableLocaleProps {
  /** 요청한 언어(이 라우트가 제공하지 않는 언어) */
  locale: string;
  /** 요청한 언어의 주소 접두어 */
  prefix: string;
  /** 보낼 언어의 주소 접두어 */
  target: string;
}

/**
 * 제공하지 않는 언어의 주소: 제공하는 언어의 같은 주소로 바꿔 간다(서버의 302와 같은 곳).
 * 옮긴 화면이 `useUnavailableLocaleNotice`로 "이 페이지는 한국어로만 제공됩니다"를 요청한 언어로 보인다.
 */
function UnavailableLocale({ locale, prefix, target }: UnavailableLocaleProps) {
  const { pathname } = useLocation();
  const rest = pathname.slice(prefix.length) || '/';
  const query = new URLSearchParams({ [UNAVAILABLE_LOCALE_PARAM]: locale });
  return <Navigate replace to={`${localizedPath(rest, target)}?${query.toString()}`} />;
}

/**
 * 라우트에 없는 주소. 화면 안에서 옮겨 온 것이면 그 주소를 서버에서 새로 연다: 옛 주소의 리다이렉트는 서버만 안다. 서버가 새 주소로 보내거나
 * 404를 답한다. 이 문서를 연 주소이면 서버가 이미 404로 답한 것이므로 다시 열지 않고 사이트의 화면을 그린다. 그래서 되풀이해 열지 않는다.
 */
function MissingAddress({ notFound: NotFound }: { notFound: ComponentType }) {
  const t = useT(kaslI18n);
  const { pathname } = useLocation();
  const asked = pathname !== useDocumentPath();
  usePageTitle(asked ? t('kasl.route.loading') : null);
  useEffect(() => {
    // 주소창에는 이미 이 주소가 있다. `replace`는 `#`만 다른 주소에서 문서를 새로 열지 않아 쓰지 않는다
    if (asked) window.location.reload();
  }, [asked, pathname]);
  if (!asked) return <NotFound />;
  return (
    <p role="status" className="text-text-muted min-h-96">
      {t('kasl.state.loading')}
    </p>
  );
}

/**
 * 라우트 선언을 React Router 라우트로 바꾼다. 켜진 언어마다 접두어를 붙인 가지를 만든다.
 * 라우트 loader는 쓰지 않는다: 프리렌더가 인라인 스크립트 없이 되게 하고, 데이터는 TanStack Query로만 읽는다.
 */
export function createPublicRoutes(
  routes: readonly PublicRoute[],
  options: PublicRoutesOptions,
): RouteObject[] {
  const { config, siteName, layout: Layout, notFound: NotFound } = options;
  // 접두어가 있는 언어를 먼저 둔다. 기본 언어의 `*`가 `/en/...`을 가로채지 않게 한다.
  const locales = [...config.i18n.locales].sort(
    (a, b) => localePrefix(b, config).length - localePrefix(a, config).length,
  );

  // 언어 전환 링크는 설정에 적힌 순서대로 보인다
  const shellLocales = config.i18n.locales.map((locale) => ({
    locale,
    prefix: localePrefix(locale, config),
  }));
  // 메뉴가 그 언어에 없는 페이지를 숨기는 데 쓴다(`useRouteAvailable`)
  const availability = routes.map((route) => ({
    path: route.path,
    locales: routeLocales(route, config),
  }));

  // 화면을 그리다 난 예외는 그 화면 자리에 안내로 보인다(사이트의 머리글·메뉴는 남는다)
  return withRouteErrors([
    {
      // 사이트 설정의 이미지 슬롯을 <Image>에 알려 준다
      element: (
        <ImageSlotsProvider value={config.imageSlots}>
          <RouterShell siteName={siteName} pageTitles locales={shellLocales} routes={availability}>
            <LeaveDialogProvider>
              <Outlet />
            </LeaveDialogProvider>
          </RouterShell>
        </ImageSlotsProvider>
      ),
      children: locales.map((locale): RouteObject => {
        const prefix = localePrefix(locale, config);
        const handleOf = (title: KaslHandle['title']): KaslHandle => ({ locale, prefix, title });
        return {
          path: prefix === '' ? '/' : prefix,
          element: <Layout />,
          children: [
            ...routes.map((route): RouteObject => {
              const Page = route.page;
              const supported = routeLocales(route, config);
              const handle: KaslHandle = { ...handleOf(route.title), locales: supported };
              const preload = preloadOf(Page);
              if (preload !== undefined && supported.includes(locale)) handle.preload = preload;
              let element = <Page />;
              if (!supported.includes(locale)) {
                // 제공하지 않는 언어: 곧바로 옮겨 가므로 제목은 "불러오는 중"이다(데이터 제목의 API를 부르지 않게)
                handle.title = kaslI18n.text('kasl.route.loading');
                element = (
                  <UnavailableLocale
                    locale={locale}
                    prefix={prefix}
                    target={localePrefix(fallbackLocale(route, config), config)}
                  />
                );
              }
              return route.path === '/'
                ? { index: true, element, handle }
                : { path: route.path.slice(1), element, handle };
            }),
            {
              path: '*',
              element: <MissingAddress notFound={NotFound} />,
              handle: handleOf(kaslI18n.text('kasl.route.notFound')),
            },
          ],
        };
      }),
    },
  ]);
}
