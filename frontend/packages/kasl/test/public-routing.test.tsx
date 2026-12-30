// @vitest-environment jsdom
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Link, Outlet, RouterProvider, createMemoryRouter, useSearchParams } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { apiQuery } from '../src/api/index.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { createPublicApp, servedSiteName } from '../src/site/public-app.tsx';
import {
  PageHeading,
  pageNumberOf,
  useApiUrl,
  useLocaleLinks,
  useLocalePath,
  usePagedTitle,
  useRouteAvailable,
  useSearchTitle,
  useUnavailableLocaleNotice,
} from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { type PublicRoute, dataTitle, searchTitleQuery } from '../src/routing/routes.ts';
import { track, unmountAll } from './mounted.ts';

/*
 * 공개 화면의 라우팅 가운데 서버의 첫 HTML과 맞춰야 하는 것: 쪽 번호가 붙는 제목, 언어 전환 링크,
 * 데이터 제목의 언어, 서버가 적은 사이트 이름.
 */

interface Notice {
  title: string;
}

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en', 'zh-Hans'] },
};
const byLocale = (ko: string, en: string) => (locale: string) => (locale === 'ko' ? ko : en);

function Layout() {
  const to = useLocalePath();
  const links = useLocaleLinks();
  const available = useRouteAvailable();
  const notice = useUnavailableLocaleNotice();
  return (
    <>
      {notice !== null && (
        <p data-testid="locale-notice" lang={notice.lang}>
          {notice.text}
        </p>
      )}
      <nav aria-label="menu">
        {['/notices', '/history', '/notices/7']
          .filter((path) => available(path))
          .map((path) => (
            <Link key={path} to={to(path)}>
              {`menu ${path}`}
            </Link>
          ))}
      </nav>
      <nav aria-label="languages">
        {links.map((link) => (
          <Link
            key={link.locale}
            to={link.href}
            lang={link.locale}
            aria-current={link.current ? 'true' : undefined}
          >
            {link.label}
          </Link>
        ))}
      </nav>
      <Link to={to('/notices?page=2')}>page 2</Link>
      <Link to={to('/notices?page=3&q=a')}>page 3</Link>
      <Link to={to('/notices/7?page=2')}>notice 7</Link>
      <Outlet />
    </>
  );
}

function ListPage() {
  return <PageHeading>list</PageHeading>;
}

/** 검색을 받는 목록: 주소의 검색어로 제목을 짓는다 */
function SearchListPage() {
  const [searchParams] = useSearchParams();
  useSearchTitle(searchParams.get('q'));
  return <PageHeading>search list</PageHeading>;
}

/** 주소에 자리 값이 있는 목록(`/boards/:slug`처럼): 목록이라고 알린다 */
function GroupListPage() {
  usePagedTitle();
  return <PageHeading>group list</PageHeading>;
}

function NoticePage() {
  const apiUrl = useApiUrl();
  const { data } = useQuery(apiQuery<Notice>(apiUrl('/api/public/notices/7')));
  if (data === undefined) return <p role="status">loading</p>;
  return <PageHeading>{data.title}</PageHeading>;
}

function NotFoundPage() {
  return <PageHeading>not found</PageHeading>;
}

const routes: PublicRoute[] = [
  {
    path: '/',
    page: ListPage,
    render: 'prerender',
    title: byLocale('첫 화면', 'Home'),
    description: 'd',
  },
  { path: '/notices', page: ListPage, render: 'server', title: byLocale('공지사항', 'Notices') },
  { path: '/posts', page: SearchListPage, render: 'server', title: byLocale('소식', 'News') },
  {
    path: '/groups/:slug',
    page: GroupListPage,
    render: 'server',
    title: byLocale('모임', 'Groups'),
  },
  // 한국어로만 제공하는 페이지
  {
    path: '/history',
    page: ListPage,
    render: 'prerender',
    title: byLocale('연혁', 'History'),
    description: 'd',
    locales: ['ko'],
  },
  // 영어와 중국어로만 제공하는 페이지: 기본 언어가 없으므로 영어로 보낸다
  {
    path: '/global/:id',
    page: ListPage,
    render: 'server',
    title: byLocale('국제', 'Global'),
    locales: ['zh-Hans', 'en'],
  },
  {
    path: '/notices/:id',
    page: NoticePage,
    render: 'server',
    title: dataTitle<Notice>({
      // 언어를 적지 않는다: 감싸개가 화면의 useApiUrl과 같은 규칙으로 붙인다
      api: (params) => `/api/public/notices/${params['id'] ?? ''}`,
      from: (notice) => notice.title,
    }),
  },
];

function renderApp(initialPath: string) {
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config,
      siteName: byLocale('카슬', 'KASL'),
      layout: Layout,
      notFound: NotFoundPage,
    }),
    { initialEntries: [initialPath] },
  );
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

beforeEach(() => {
  fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(Response.json({ title: 'Notice seven' })));
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
  document.title = 'server title';
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.head.replaceChildren();
  document.body.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('라우트에 없는 주소', () => {
  const reload = vi.fn();
  beforeEach(() => {
    reload.mockClear();
    vi.stubGlobal('location', {
      href: window.location.href,
      pathname: '/',
      search: '',
      hash: '',
      origin: window.location.origin,
      reload,
    });
  });

  it('화면 안에서 옮겨 오면 서버에서 한 번 새로 연다: 옛 주소의 리다이렉트는 서버만 안다', async () => {
    const router = renderApp('/about');
    await act(() => router.navigate('/old-page?from=menu'));

    expect(await screen.findByRole('status')).toBeDefined();
    expect(reload).toHaveBeenCalledOnce();
    expect(screen.queryByText('Not found')).toBeNull();
  });

  it('이 문서를 연 주소이면 서버가 404로 답한 것이라 다시 열지 않고 사이트의 화면을 그린다', () => {
    renderApp('/old-page');

    expect(reload).not.toHaveBeenCalled();
    expect(screen.queryByRole('status')).toBeNull();
  });
});

describe('pageNumberOf (서버의 PublicPageRequest.pageNumber와 같은 규칙)', () => {
  it.each([
    ['', 1],
    ['?page=1', 1],
    ['?page=2', 2],
    ['?page=0', 1],
    ['?page=-3', 1],
    ['?page=abc', 1],
    ['?page=2.5', 1],
    ['?page=', 1],
    ['?page=10000', 10_000],
    ['?page=99999', 10_000],
    // 여섯 자리부터는 틀린 값으로 본다
    ['?page=100000', 1],
    ['?q=a&page=7', 7],
  ])('%s → %i', (search, expected) => {
    expect(pageNumberOf(search)).toBe(expected);
    expect(pageNumberOf(new URLSearchParams(search))).toBe(expected);
  });
});

describe('쪽 번호가 붙는 제목 (KWCAG 6.4.2)', () => {
  it('목록의 2쪽부터 제목에 쪽 번호가 붙는다 (서버의 kasl.web.title.page와 같은 글)', async () => {
    renderApp('/notices?page=2');

    await waitFor(() => {
      expect(document.title).toBe('공지사항 2페이지 - 카슬');
    });
  });

  it('1쪽과 틀린 쪽 번호에는 붙지 않는다', async () => {
    renderApp('/notices?page=1');
    await waitFor(() => {
      expect(document.title).toBe('공지사항 - 카슬');
    });
    cleanup();

    renderApp('/notices?page=x');
    await waitFor(() => {
      expect(document.title).toBe('공지사항 - 카슬');
    });
  });

  it('영어 화면에서는 영어 형식이다', async () => {
    renderApp('/en/notices?page=3');

    await waitFor(() => {
      expect(document.title).toBe('Notices - Page 3 - KASL');
    });
  });

  it('쪽을 넘기면 제목이 바뀌고 초점은 옮기지 않는다 (같은 페이지 안의 변화)', async () => {
    renderApp('/notices');
    await waitFor(() => {
      expect(document.title).toBe('공지사항 - 카슬');
    });

    fireEvent.click(screen.getByRole('link', { name: 'page 3' }));

    await waitFor(() => {
      expect(document.title).toBe('공지사항 3페이지 - 카슬');
    });
    expect(document.activeElement).not.toBe(screen.getByRole('heading', { level: 1 }));
  });

  it('자리 값이 있는 주소(글 상세)에는 붙지 않는다', async () => {
    renderApp('/notices/7?page=2');

    await waitFor(() => {
      expect(document.title).toBe('Notice seven - 카슬');
    });
  });

  it('자리 값이 있는 주소라도 목록이라고 알리면(usePagedTitle) 붙는다 (서버의 PageMeta.withPaging)', async () => {
    renderApp('/groups/youth?page=2');

    await waitFor(() => {
      expect(document.title).toBe('모임 2페이지 - 카슬');
    });
  });
});

describe('데이터 제목의 언어', () => {
  it('기본 언어가 아닌 화면에서는 제목의 API 주소에도 locale이 붙어 화면과 한 번만 부른다', async () => {
    renderApp('/en/notices/7');

    await waitFor(() => {
      expect(document.title).toBe('Notice seven - KASL');
    });
    expect(await screen.findByRole('heading', { level: 1, name: 'Notice seven' })).toBeDefined();
    expect(fetchMock).toHaveBeenCalledOnce();
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/public/notices/7?locale=en');
  });

  it('기본 언어의 화면에서는 locale을 붙이지 않는다', async () => {
    renderApp('/notices/7');

    await waitFor(() => {
      expect(document.title).toBe('Notice seven - 카슬');
    });
    expect(fetchMock).toHaveBeenCalledOnce();
    expect(fetchMock.mock.calls[0]?.[0]).toBe('/api/public/notices/7');
  });
});

describe('useLocaleLinks (언어 전환)', () => {
  const links = () =>
    [...screen.getByRole('navigation', { name: 'languages' }).querySelectorAll('a')].map(
      (link) => ({
        text: link.textContent,
        href: link.getAttribute('href'),
        lang: link.getAttribute('lang'),
        current: link.getAttribute('aria-current'),
      }),
    );

  it('자리 값이 없는 주소는 같은 주소의 그 언어판으로 간다. 이름은 그 언어의 말이다', async () => {
    renderApp('/notices?page=2');
    await screen.findByRole('heading', { level: 1 });

    expect(links()).toEqual([
      { text: '한국어', href: '/notices', lang: 'ko', current: 'true' },
      { text: 'English', href: '/en/notices', lang: 'en', current: null },
      // 주소의 접두어는 소문자, lang은 BCP 47 표기다
      { text: '简体中文', href: '/zh-hans/notices', lang: 'zh-Hans', current: null },
    ]);
  });

  it('다른 언어의 화면에서 기본 언어로 돌아오는 주소에는 접두어가 없다', async () => {
    renderApp('/en');
    await screen.findByRole('heading', { level: 1 });

    expect(links().map((link) => [link.href, link.current])).toEqual([
      ['/', null],
      ['/en', 'true'],
      ['/zh-hans', null],
    ]);
  });

  it('글 상세와 없는 주소는 그 언어의 첫 화면으로 간다', async () => {
    renderApp('/en/notices/7');
    await screen.findByRole('heading', { level: 1, name: 'Notice seven' });
    expect(links().map((link) => link.href)).toEqual(['/', '/en', '/zh-hans']);
    cleanup();

    renderApp('/no/such/page');
    await screen.findByRole('heading', { level: 1, name: 'not found' });
    expect(links().map((link) => link.href)).toEqual(['/', '/en', '/zh-hans']);
  });

  it('언어가 하나뿐인 사이트는 링크가 없다', async () => {
    const router = createMemoryRouter(
      createPublicRoutes(routes, {
        config: defaultSiteConfig,
        siteName: 'KASL',
        layout: Layout,
        notFound: NotFoundPage,
      }),
      { initialEntries: ['/notices'] },
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    await screen.findByRole('heading', { level: 1 });

    expect(screen.getByRole('navigation', { name: 'languages' }).children).toHaveLength(0);
  });
});

describe('서버가 적은 사이트 이름 (servedSiteName)', () => {
  function head(html: string): void {
    document.head.innerHTML = html;
  }

  it('서버가 채우지 않은 HTML(개발 서버)이면 null이다: og:site_name으로 짐작하지 않는다', () => {
    head(
      '<link rel="canonical" href="https://example.org/"><meta property="og:site_name" content="어딘가의 이름">',
    );

    expect(servedSiteName()).toBeNull();
  });

  it('서버가 채운 HTML이면 kasl-site-name 메타의 값이다(canonical이 없는 404 HTML 템플릿에서도)', () => {
    head('<meta name="kasl-site-name" content="데모문화재단">');

    expect(servedSiteName()).toBe('데모문화재단');
  });

  it('서버가 채웠는데 사이트 이름이 비었으면 빈 글자다(제목에 이름을 붙이지 않는다)', () => {
    head('<meta name="kasl-site-name" content="">');

    expect(servedSiteName()).toBe('');
  });

  it('공개 앱은 서버가 적은 이름으로 제목을 만든다(빌드에 든 이름과 달라도 서버의 제목과 같다)', async () => {
    head('<meta name="kasl-site-name" content="데모문화재단">');
    const root = document.createElement('div');
    root.id = 'root';
    document.body.append(root);

    act(() => {
      track(
        createPublicApp({
          config,
          siteName: byLocale('빌드에 든 이름', 'Built-in name'),
          routes,
          layout: Layout,
          notFound: NotFoundPage,
        }).mount(),
      );
    });

    await waitFor(() => {
      expect(document.title).toBe('첫 화면 - 데모문화재단');
    });
  });

  it('없는 글(404)은 다시 부르지 않고 바로 오류로 답한다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(
        new Response(JSON.stringify({ status: 404, code: 'not-found' }), {
          status: 404,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      ),
    );
    window.history.replaceState(null, '', '/notices/7');
    const root = document.createElement('div');
    root.id = 'root';
    document.body.append(root);

    act(() => {
      track(
        createPublicApp({
          config,
          siteName: 'KASL',
          routes,
          layout: Layout,
          notFound: NotFoundPage,
        }).mount(),
      );
    });

    // 데이터 제목은 오류가 되면 "오류"다. 4xx라 한 번만 불렀다
    await waitFor(() => {
      expect(document.title).toBe('페이지를 찾을 수 없습니다 - KASL');
    });
    expect(fetchMock).toHaveBeenCalledOnce();
  });
});

describe('searchTitleQuery (서버의 SearchPattern.forTitle과 같은 규칙)', () => {
  it.each([
    ['  총회   안내 ', '총회 안내'],
    ['가'.repeat(30), '가'.repeat(30)],
    ['가'.repeat(31), `${'가'.repeat(30)}…`],
    [`${'가'.repeat(29)} 나다`, `${'가'.repeat(29)}…`],
    ['😀'.repeat(31), `${'😀'.repeat(30)}…`],
    ['\u0001총회\u009f', '총회'],
    ['\u3000총회\u3000', '총회'],
    ['\u00a0총회', '\u00a0총회'],
  ])('%j → %j', (query, expected) => {
    expect(searchTitleQuery(query)).toBe(expected);
  });

  it.each([null, undefined, '', '   ', '\u0001 \u0002'])('%j는 검색이 아니다', (query) => {
    expect(searchTitleQuery(query)).toBeNull();
  });
});

describe('검색 결과 목록의 제목', () => {
  it('검색어를 제목에 넣는다 (서버의 kasl.web.title.search와 같은 글)', async () => {
    renderApp('/posts?q=%EC%B4%9D%ED%9A%8C');

    await waitFor(() => {
      expect(document.title).toBe("'총회' 검색 결과 - 소식 - 카슬");
    });
  });

  it('2쪽부터 쪽 번호를 붙인다', async () => {
    renderApp('/posts?q=%EC%B4%9D%ED%9A%8C&page=2');

    await waitFor(() => {
      expect(document.title).toBe("'총회' 검색 결과 2페이지 - 소식 - 카슬");
    });
  });

  it('영어 화면에서는 영어 형식이다', async () => {
    renderApp('/en/posts?q=meeting&page=3');

    await waitFor(() => {
      expect(document.title).toBe('Search results for "meeting" - Page 3 - News - KASL');
    });
  });

  it('긴 검색어는 30자에서 자른다', async () => {
    renderApp(`/posts?q=${'가'.repeat(40)}`);

    await waitFor(() => {
      expect(document.title).toBe(`'${'가'.repeat(30)}…' 검색 결과 - 소식 - 카슬`);
    });
  });

  it('검색어가 비었으면 목록의 제목이다', async () => {
    renderApp('/posts?q=%20%20&page=2');

    await waitFor(() => {
      expect(document.title).toBe('소식 2페이지 - 카슬');
    });
  });
});

describe('라우트마다 제공하는 언어', () => {
  it('제공하지 않는 언어의 주소는 기본 언어의 같은 주소로 옮기고, 요청한 언어로 안내한다', async () => {
    const router = renderApp('/en/history');

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/history');
    });
    expect(router.state.location.search).toBe('?unavailable=en');
    const notice = await screen.findByTestId('locale-notice');
    expect([notice.textContent, notice.getAttribute('lang')]).toEqual([
      'This page is only available in Korean',
      'en',
    ]);
  });

  it('기본 언어를 제공하지 않는 라우트는 제공하는 첫 언어로 옮기고 자리 값을 그대로 둔다', async () => {
    const router = renderApp('/global/12');

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/en/global/12');
    });
    expect(await screen.findByTestId('locale-notice')).toHaveProperty(
      'textContent',
      '이 페이지는 영어 및 중국어(간체)로만 제공됩니다',
    );
  });

  it('메뉴는 지금 언어로 없는 페이지를 숨긴다', async () => {
    renderApp('/en/notices');
    await screen.findByText('menu /notices');
    expect(screen.queryByText('menu /history')).toBeNull();
    cleanup();

    renderApp('/notices');
    expect(await screen.findByText('menu /history')).toBeDefined();
  });

  it('안내 쿼리가 없거나 그 언어로 제공하는 페이지면 안내하지 않는다', async () => {
    renderApp('/en/notices?unavailable=ko');
    await screen.findByText('menu /notices');
    expect(screen.queryByTestId('locale-notice')).toBeNull();
    cleanup();

    renderApp('/history?unavailable=xx');
    await screen.findByText('menu /history');
    expect(screen.queryByTestId('locale-notice')).toBeNull();
  });
});
