import { type ComponentType, useMemo } from 'react';
import type { SiteConfig } from '../config/site-config.ts';
import { type PublicApp, createPublicApp } from './public-app.tsx';
import { createFormReplyRoutes } from './form-reply-routes.tsx';
import { createPrivacyPolicyRoutes } from './PrivacyPolicy.tsx';
import { createPrivacyRequestRoutes } from './privacy-request-routes.tsx';
import type { PublicRoute } from '../routing/routes.ts';
import {
  formReplyClassNames,
  privacyClassNames,
  privacyRequestClassNames,
} from '../site-ui/classes.ts';
import { DefaultLayout } from '../site-ui/DefaultLayout.tsx';
import { DefaultHomePage } from '../site-ui/HomePage.tsx';
import { siteUiI18n } from '../site-ui/messages/index.ts';
import { LoadFailed, Loading, NotFoundPage } from '../site-ui/parts.tsx';
import { SITE_MAP_PATH, SiteMapPage } from '../site-ui/SiteMapPage.tsx';
import { SiteProvider, type SiteContextValue } from './context.tsx';
import { lazyPage } from './lazy-page.tsx';
import {
  type MemberSection,
  type SiteDefinition,
  type SiteMenuNode,
  boardsWithoutLink,
  menuPagePaths,
  resolveLinks,
  resolveMenu,
} from './define.ts';
import { useShownFooterLinks } from './footer-links.ts';
import { useShownSiteName } from './served-name.ts';

/** 조건 보고의 줄 하나 (`frontend/build/kasl-conditions.json`, `./kasl site conditions`) */
export interface KaslCondition {
  kind: 'slot' | 'route' | 'module' | 'bean' | 'property';
  name: string;
  /** 기본값을 쓰면 `kasl`, 사이트가 정했거나 덮어썼으면 `site` */
  source: 'kasl' | 'site';
  /** 그 값이 어디서 왔는지 (파일, 기능, 모듈) */
  where: string;
}

export interface SitePublicAppOptions {
  /** 사이트 설정 (`src/generated/build-settings.ts`). Vite 플러그인이 만든 진입 파일이 넘긴다 */
  config: SiteConfig;
  /** 파일로 덮어쓴 배치 (`src/ui/SiteLayout.tsx`). 있으면 `defineSite({ layout })`보다 이긴다 */
  layout?: ComponentType;
  /** 개발 서버인지(`import.meta.env.DEV`). 참이면 스타일 가이드(`/styleguide`)를 더한다 */
  dev?: boolean;
  /**
   * 기본 첫 화면의 아래에 더할 개발 안내(`createDevHomeGuide`). `dev`가 참이고 사이트에 `/`가 없을 때만 보인다.
   * 이 파일이 직접 가져오지 않고 받는다: 진입 파일이 개발 서버에서만 넘겨 배포하는 번들에 글이 들어가지 않는다
   */
  homeGuide?: ComponentType | undefined;
}

/** 사이트 선언으로 만든 공개 앱. 라우트마다 어디서 왔는지를 함께 낸다(조건 보고) */
export interface SitePublicApp extends PublicApp {
  conditions: KaslCondition[];
  /** 메뉴와 푸터 링크에 있는 페이지의 주소(언어 접두어 제외). 빌드가 `kasl-manifest.json`으로 서버에 넘긴다 */
  menuPaths: readonly string[];
  /** 설정(`kasl.board.boards`)에 있지만 메뉴와 푸터 어디에도 없는 게시판. 빌드와 개발 서버가 경고로 알린다 */
  boardsWithoutLink: readonly string[];
}

/** 기본 첫 화면. 개발 서버에서는 방문자용 내용 아래에 개발 안내를 붙인다 */
function defaultHome({ dev, homeGuide: Guide }: SitePublicAppOptions): ComponentType {
  if (dev !== true || Guide === undefined) return DefaultHomePage;
  return function DevDefaultHomePage() {
    return (
      <>
        <DefaultHomePage />
        <Guide />
      </>
    );
  };
}

/** 기능들의 내 정보 구역을 모은다. 보이지 않을 구역과 이름이 겹친 구역은 앱을 만들 때 막는다 */
function collectMemberSections(site: SiteDefinition, conditions: KaslCondition[]): MemberSection[] {
  const found = (site.features ?? []).flatMap((feature) =>
    (feature.memberSections ?? []).map((section) => ({
      section,
      where: `src/features/${feature.id}`,
    })),
  );
  const first = found[0];
  if (first !== undefined && !(site.modules ?? []).some((module) => module.id === 'member')) {
    throw new Error(
      `${first.where}의 memberSections에 내 정보 구역 "${first.section.id}"가 있는데 회원 모듈이 없습니다. src/site.ts의 modules에 member()를 넣거나(백엔드의 kasl-member 의존성과 함께) memberSections를 지우세요`,
    );
  }
  const seen = new Map<string, string>();
  for (const { section, where } of found) {
    const before = seen.get(section.id);
    if (before !== undefined) {
      throw new Error(
        `내 정보 구역의 이름 "${section.id}"가 두 곳에 있습니다: ${before}, ${where}. 한쪽의 id를 바꾸세요`,
      );
    }
    seen.set(section.id, where);
    conditions.push({ kind: 'slot', name: `memberSections.${section.id}`, source: 'site', where });
  }
  return found.map(({ section }) => section);
}

/** 사이트 파일의 자리 */
const SITE_FILE = 'src/site.ts';

/**
 * `defineSite`의 선언으로 공개 앱을 만든다. Vite 플러그인(`kasl()`)이 만든 진입 파일이 부른다:
 * 브라우저 진입(`mount()`)과 빌드의 프리렌더가 같은 앱을 쓴다.
 *
 * 라우트는 사이트 → 기능 → 모듈 → 코어 순으로 모은다. 코어가 더하는 것:
 * - 개인정보 처리방침(`/privacy`, `/privacy/:version`, `/privacy/:version/comparison`, `/privacy/children`). 백엔드 코어가 늘 제공한다
 * - 1:1 문의의 답변 보기(`/form-reply`). 답변하는 공개 폼의 알림 메일 링크가 가리킨다
 * - 개인정보 열람·정정·삭제·처리정지 요구(`/privacy-request`). 홈페이지로 개인정보를 받는 사이트의 요구 창구다. 끌 수 없다
 * - 사이트맵(`/site-map`). 메뉴 선언으로 만드는 페이지 찾기의 둘째 길이다(WCAG 2.4.5). 끌 수 없다
 * - 사이트에 `/`가 없으면 기본 첫 화면. 개발 서버에서는 그 아래에 개발 안내를 더한다
 * - 개발 서버에서만 스타일 가이드(`/styleguide`). 배포하는 빌드에는 주소도 화면도 없다
 */
export function createSitePublicApp(
  site: SiteDefinition,
  options: SitePublicAppOptions,
): SitePublicApp {
  const { config } = options;
  const conditions: KaslCondition[] = [];
  const routes: PublicRoute[] = [];
  const add = (list: readonly PublicRoute[], source: KaslCondition['source'], where: string) => {
    for (const route of list) {
      routes.push(route);
      conditions.push({ kind: 'route', name: route.path, source, where });
    }
  };

  add(site.routes ?? [], 'site', SITE_FILE);
  for (const feature of site.features ?? []) {
    add(feature.routes, 'site', `src/features/${feature.id}`);
  }
  for (const module of site.modules ?? []) {
    add(module.routes, 'kasl', `@isaacwell/kasl/${module.id}/site`);
  }
  add(
    createPrivacyPolicyRoutes({
      loading: Loading,
      failed: LoadFailed,
      notFound: NotFoundPage,
      classNames: privacyClassNames,
    }),
    'kasl',
    '@isaacwell/kasl/headless (createPrivacyPolicyRoutes)',
  );
  add(
    createFormReplyRoutes({ loading: Loading, classNames: formReplyClassNames }),
    'kasl',
    '@isaacwell/kasl/site (createFormReplyRoutes)',
  );
  add(
    createPrivacyRequestRoutes({
      loading: Loading,
      failed: LoadFailed,
      classNames: privacyRequestClassNames,
    }),
    'kasl',
    '@isaacwell/kasl/site (createPrivacyRequestRoutes)',
  );
  // 사이트맵: 기본 배치의 푸터가 모든 페이지에서 이리로 잇는다. 사이트가 같은 주소를 쓰면 아래의 겹침 검사가 막는다
  add(
    [
      {
        path: SITE_MAP_PATH,
        page: SiteMapPage,
        render: 'prerender',
        title: siteUiI18n.text('kasl.shell.siteMap.title'),
        description: siteUiI18n.text('kasl.shell.siteMap.description'),
      },
    ],
    'kasl',
    '@isaacwell/kasl/site-ui (SiteMapPage)',
  );
  if (!routes.some((route) => route.path === '/')) {
    add(
      [
        {
          path: '/',
          page: defaultHome(options),
          render: 'prerender',
          title: siteUiI18n.text('kasl.shell.home.title'),
          description: siteUiI18n.text('kasl.shell.home.description'),
        },
      ],
      'kasl',
      '@isaacwell/kasl/site-ui (DefaultHomePage)',
    );
  }
  if (options.dev === true && !routes.some((route) => route.path === '/styleguide')) {
    add(
      [
        {
          path: '/styleguide',
          // 개발 서버에만 있는 화면이다. 정적으로 가져오면 방문자가 받는 첫 묶음에도 들어간다
          page: lazyPage(
            async () => (await import('../site-ui/StyleGuidePage.tsx')).StyleGuidePage,
            Loading,
          ),
          render: 'prerender',
          title: siteUiI18n.text('kasl.shell.styleguide.title'),
          description: siteUiI18n.text('kasl.shell.styleguide.description'),
          noindex: true,
        },
      ],
      'kasl',
      '@isaacwell/kasl/site-ui (StyleGuidePage)',
    );
  }

  const memberSections = collectMemberSections(site, conditions);

  // 같은 주소의 라우트가 둘이면 먼저 맞는 것만 쓰이고 다른 하나는 소리 없이 사라진다. 앱을 만들 때 막는다
  const seen = new Map<string, string>();
  for (const condition of conditions) {
    if (condition.kind !== 'route') continue;
    const before = seen.get(condition.name);
    if (before !== undefined) {
      throw new Error(
        `공개 라우트 "${condition.name}"가 두 곳에 있습니다: ${before}, ${condition.where}. 한쪽의 주소를 바꾸거나 라우트를 지우세요`,
      );
    }
    seen.set(condition.name, condition.where);
  }

  const menu: readonly SiteMenuNode[] = resolveMenu(
    site.menu ??
      routes.flatMap((route) =>
        route.menu === undefined ? [] : [{ path: route.path, label: route.menu }],
      ),
    config.boards,
  );
  const value: SiteContextValue = {
    config,
    name: site.name,
    menu,
    footer: {
      lines: site.footer?.lines ?? [],
      // 사이트의 링크 → 모듈의 링크(모듈 순서). 푸터와 사이트맵이 이 목록을 함께 쓴다.
      // 같은 주소는 한 번만 둔다: 사이트가 모듈의 링크를 스스로 적었으면 사이트의 것(이름, 자리)이 이긴다
      links: [
        ...resolveLinks(site.footer?.links ?? [], config.boards),
        ...(site.modules ?? []).flatMap((module) => module.footerLinks ?? []),
      ].filter((link, index, all) => all.findIndex((other) => other.path === link.path) === index),
    },
    moduleParts: (site.modules ?? []).flatMap((module) =>
      module.layout === undefined ? [] : [module.layout],
    ),
    memberSections,
  };

  const Layout = options.layout ?? site.layout ?? DefaultLayout;
  function SiteShell() {
    // 관리자가 사이트 설정에서 바꾼 이름이 배치에도 나오게 한다
    const name = useShownSiteName(value.name);
    const links = useShownFooterLinks(value.footer.links);
    const shown = useMemo(
      () => ({ ...value, name, footer: { ...value.footer, links } }),
      [name, links],
    );
    return (
      <SiteProvider value={shown}>
        <Layout />
      </SiteProvider>
    );
  }

  const app = createPublicApp({
    config,
    siteName: site.name,
    routes,
    layout: SiteShell,
    // 404 화면은 배치 안(`<Outlet />`)에 그려지므로 사이트 값을 그대로 읽는다
    notFound: site.notFound ?? NotFoundPage,
  });
  const menuPaths = menuPagePaths(value.menu, value.footer.links);
  return {
    ...app,
    conditions,
    menuPaths,
    boardsWithoutLink: boardsWithoutLink(menuPaths, config.boards),
  };
}
