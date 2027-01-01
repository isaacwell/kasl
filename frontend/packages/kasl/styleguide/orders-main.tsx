import { Outlet } from 'react-router';
import { createCommerceRoutes } from '../src/commerce/routes.tsx';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { SiteProvider } from '../src/site/context.tsx';
import { createPublicApp } from '../src/site/public-app.tsx';
import { LoadFailed, Loading } from '../src/site-ui/parts.tsx';
import { applyThemeChoice, readThemeChoice } from '../src/theme/theme.ts';

/*
 * 구매자의 주문 화면(선택 모듈 `kasl-commerce`)을 여는 견본 앱(`/orders.html?path=/orders/A-1`, 개발 전용).
 * 정적 파일로 내주므로 처음 열 주소를 `path`로 받아 주소창의 값을 바꾼 뒤 시작한다. 주문 API의 응답은 화면 E2E가 정한다.
 */

const config = { ...defaultSiteConfig, sells: true };

const SITE = {
  config,
  name: '데모문화재단',
  menu: [],
  footer: { lines: [], links: [] },
  moduleParts: [],
  memberSections: [],
};

function Layout() {
  return (
    <SiteProvider value={SITE}>
      <header className="border-line border-b">
        <p className="max-w-page mx-auto px-4 py-4 font-bold">데모문화재단</p>
      </header>
      <main id="main" className="max-w-page mx-auto px-4 py-8">
        <Outlet />
      </main>
    </SiteProvider>
  );
}

applyThemeChoice('public', readThemeChoice('public'));

const requested = new URLSearchParams(window.location.search).get('path');
if (requested?.startsWith('/orders') === true) window.history.replaceState(null, '', requested);

createPublicApp({
  config,
  siteName: SITE.name,
  layout: Layout,
  notFound: () => <PageHeading>페이지를 찾을 수 없습니다</PageHeading>,
  routes: createCommerceRoutes({ loading: Loading, failed: LoadFailed }),
}).mount();
