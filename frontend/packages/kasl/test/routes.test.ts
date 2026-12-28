import { describe, expect, it } from 'vitest';
import {
  type SiteConfig,
  defaultSiteConfig,
  validateSiteConfig,
} from '../src/config/site-config.ts';
import {
  type PublicRoute,
  buildRouteManifest,
  dataTitle,
  fallbackLocale,
  formatTitle,
  localePrefix,
  localizedPath,
  routeLocales,
  validateRoutes,
} from '../src/routing/routes.ts';

const Page = () => null;

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en', 'zh-Hans'] },
};

const title = (locale: string) => (locale === 'ko' ? '소개' : 'About');
const description = (locale: string) => (locale === 'ko' ? '회사 소개' : 'About us');

const routes: PublicRoute[] = [
  { path: '/', page: Page, render: 'prerender', title: 'Home', description: 'Home page' },
  { path: '/about', page: Page, render: 'prerender', title, description },
  { path: '/notices', page: Page, render: 'server', title: 'Notices' },
  {
    path: '/notices/:id',
    page: Page,
    render: 'server',
    title: dataTitle<{ title: string }>({
      api: (params) => `/api/public/notices/${params['id'] ?? ''}`,
      from: (notice) => notice.title,
    }),
  },
];

describe('라우트 선언의 타입', () => {
  it('제목이나 render가 빠진 공개 라우트는 타입 오류다', () => {
    // @ts-expect-error title 선언이 빠짐
    const noTitle: PublicRoute = { path: '/a', page: Page, render: 'server' };
    // @ts-expect-error render 값이 빠짐
    const noRender: PublicRoute = { path: '/a', page: Page, title: 'A' };
    // @ts-expect-error 고정 페이지에 description 누락
    const noDescription: PublicRoute = { path: '/a', page: Page, render: 'prerender', title: 'A' };
    // @ts-expect-error 고정 페이지의 제목은 고정 문구여야 한다
    const dataTitled: PublicRoute = {
      path: '/a',
      page: Page,
      render: 'prerender',
      title: dataTitle({ api: () => '/api/public/a', from: () => 'A' }),
      description: 'A',
    };
    expect([noTitle, noRender, noDescription, dataTitled]).toHaveLength(4);
  });
});

describe('localePrefix, localizedPath', () => {
  it('기본 언어는 접두어가 없다', () => {
    expect(localePrefix('ko', config)).toBe('');
  });

  it('다른 언어의 접두어는 소문자다', () => {
    expect(localePrefix('en', config)).toBe('/en');
    expect(localePrefix('zh-Hans', config)).toBe('/zh-hans');
  });

  it('접두어를 붙인 주소를 만든다', () => {
    expect(localizedPath('/about', '')).toBe('/about');
    expect(localizedPath('/', '')).toBe('/');
    expect(localizedPath('/about', '/en')).toBe('/en/about');
    expect(localizedPath('/', '/en')).toBe('/en');
  });
});

describe('formatTitle', () => {
  it('"페이지 제목 - 사이트명" 형식이다', () => {
    expect(formatTitle('공지사항', '카슬')).toBe('공지사항 - 카슬');
  });
});

describe('buildRouteManifest', () => {
  it('켜진 언어마다 라우트를 펼친다', () => {
    const manifest = buildRouteManifest(routes, config);

    expect(manifest).toHaveLength(12);
    expect(manifest.map((route) => route.pattern)).toEqual([
      '/',
      '/about',
      '/notices',
      '/notices/:id',
      '/en',
      '/en/about',
      '/en/notices',
      '/en/notices/:id',
      '/zh-hans',
      '/zh-hans/about',
      '/zh-hans/notices',
      '/zh-hans/notices/:id',
    ]);
  });

  it('고정 페이지는 언어별 제목·설명·프리렌더 파일을 갖는다', () => {
    const manifest = buildRouteManifest(routes, config);

    expect(manifest.find((route) => route.pattern === '/en/about')).toEqual({
      pattern: '/en/about',
      locale: 'en',
      render: 'prerender',
      title: 'About',
      titleFromData: false,
      description: 'About us',
      noindex: false,
      file: 'en/about.html',
    });
    expect(manifest.find((route) => route.pattern === '/zh-hans')).toMatchObject({
      locale: 'zh-Hans',
      file: 'zh-hans/index.html',
    });
    expect(manifest.find((route) => route.pattern === '/about')).toMatchObject({
      title: '소개',
      file: 'ko/about.html',
    });
  });

  it('데이터 페이지는 프리렌더 파일이 없고, 데이터 제목은 제목 대신 표시를 남긴다', () => {
    const manifest = buildRouteManifest(routes, config);

    expect(manifest.find((route) => route.pattern === '/notices')).toMatchObject({
      render: 'server',
      title: 'Notices',
      titleFromData: false,
      description: null,
      file: null,
    });
    expect(manifest.find((route) => route.pattern === '/notices/:id')).toMatchObject({
      title: null,
      titleFromData: true,
    });
  });

  it('라우트가 제공하지 않는 언어에는 줄을 만들지 않는다', () => {
    const limited: PublicRoute[] = [
      { ...(routes[1] as PublicRoute), locales: ['ko'] },
      { path: '/news', page: Page, render: 'server', title: 'News', locales: ['en', 'ko'] },
    ];

    const manifest = buildRouteManifest(limited, config);

    expect(manifest.map((route) => `${route.locale} ${route.pattern}`)).toEqual([
      'ko /about',
      'ko /news',
      'en /en/news',
    ]);
  });

  it('선언에 문제가 있으면 모두 모아서 던진다', () => {
    const broken = [
      { path: '/a', page: Page, render: 'server' },
      { path: '/b', page: Page, title: 'B' },
    ] as unknown as PublicRoute[];

    expect(() => buildRouteManifest(broken, config)).toThrow(
      /라우트 선언 오류:\n {2}\/a: 제목 선언이 없습니다\n {2}\/b: render 값이 없습니다/,
    );
  });
});

describe('validateRoutes', () => {
  const check = (route: unknown) => validateRoutes([route as PublicRoute], config);

  it('올바른 선언에는 문제가 없다', () => {
    expect(validateRoutes(routes, config)).toEqual([]);
  });

  it('고정 페이지에 데이터 제목을 쓰면 문제다', () => {
    const problems = check({
      path: '/a',
      page: Page,
      render: 'prerender',
      title: dataTitle({ api: () => '/api/public/a', from: () => 'A' }),
      description: 'A',
    });

    expect(problems).toEqual(['/a: 고정 페이지의 제목은 고정 문구여야 합니다']);
  });

  it('고정 페이지에 설명이 없으면 문제다', () => {
    expect(check({ path: '/a', page: Page, render: 'prerender', title: 'A' })).toEqual([
      '/a: 고정 페이지의 description이 없습니다',
    ]);
  });

  it('고정 페이지의 주소에 자리 값이 있으면 문제다 (미리 만들 수 없다)', () => {
    const problems = check({
      path: '/a/:id',
      page: Page,
      render: 'prerender',
      title: 'A',
      description: 'A',
    });

    expect(problems).toEqual(['/a/:id: 고정 페이지의 주소에는 자리 값(:id, *)을 쓸 수 없습니다']);
  });

  it('같은 주소를 두 번 선언하면 문제다', () => {
    const route: PublicRoute = { path: '/a', page: Page, render: 'server', title: 'A' };

    expect(validateRoutes([route, route], config)).toEqual(['/a: 같은 주소가 두 번 선언됐습니다']);
  });

  it('언어 접두어와 겹치는 주소는 문제다', () => {
    expect(check({ path: '/en/news', page: Page, render: 'server', title: 'A' })).toEqual([
      '/en/news: 언어 접두어(/en)와 겹치는 주소입니다',
    ]);
  });

  it('locales에 켜지 않은 언어나 빈 목록, 겹친 언어가 있으면 문제다', () => {
    const route = { path: '/a', page: Page, render: 'server', title: 'A' };

    expect([
      check({ ...route, locales: ['ko', 'ja'] }),
      check({ ...route, locales: [] }),
      check({ ...route, locales: ['ko', 'ko'] }),
    ]).toEqual([
      ['/a: locales의 ja는 켠 언어(ko, en, zh-Hans)가 아닙니다'],
      ['/a: locales는 언어가 하나 이상 든 목록이어야 합니다 (없으면 모든 언어)'],
      ['/a: locales에 같은 언어가 두 번 있습니다'],
    ]);
  });

  it('/로 시작하지 않는 주소는 문제다', () => {
    expect(check({ path: 'about', page: Page, render: 'server', title: 'A' })).toHaveLength(1);
  });
});

describe('validateSiteConfig', () => {
  it('기본 설정에는 문제가 없다', () => {
    expect(validateSiteConfig(defaultSiteConfig)).toEqual([]);
    expect(validateSiteConfig(config)).toEqual([]);
  });

  it('기본 언어가 언어 목록에 없으면 문제다', () => {
    const problems = validateSiteConfig({
      ...defaultSiteConfig,
      i18n: { defaultLocale: 'ko', locales: ['en'] },
    });

    expect(problems).toEqual(['i18n.defaultLocale "ko"이 i18n.locales에 없습니다']);
  });

  it('BCP 47 표기가 아닌 언어는 문제다', () => {
    const problems = validateSiteConfig({
      ...defaultSiteConfig,
      i18n: { defaultLocale: 'ko', locales: ['ko', 'zh-hans'] },
    });

    expect(problems).toEqual(['언어 "zh-hans"은 BCP 47 표기가 아닙니다 (예: zh-Hans)']);
  });
});

describe('routeLocales, fallbackLocale', () => {
  it('locales가 없으면 켠 언어 전부, 있으면 사이트 설정의 순서로 그 언어들이다', () => {
    expect([
      routeLocales({}, config),
      routeLocales({ locales: ['zh-Hans', 'ko'] }, config),
    ]).toEqual([
      ['ko', 'en', 'zh-Hans'],
      ['ko', 'zh-Hans'],
    ]);
  });

  it('보낼 언어는 기본 언어를 제공하면 기본 언어, 아니면 제공하는 첫 언어다', () => {
    expect([
      fallbackLocale({ locales: ['en', 'ko'] }, config),
      fallbackLocale({ locales: ['zh-Hans', 'en'] }, config),
    ]).toEqual(['ko', 'en']);
  });
});
