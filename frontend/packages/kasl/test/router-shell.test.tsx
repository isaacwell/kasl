// @vitest-environment jsdom
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Link, Outlet, RouterProvider, createMemoryRouter, useSearchParams } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, apiQuery } from '../src/api/index.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { useLocale } from '../src/i18n/react.tsx';
import { PageHeading, RouterShell, useApiUrl, useLocalePath } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { pageNavState } from '../src/routing/page-nav.ts';
import { type PublicRoute, dataTitle } from '../src/routing/routes.ts';
import { EARLY_PRESS_STORE, WAIT_CLASS } from '../src/theme/inline-scripts.ts';

interface Notice {
  id: number;
  title: string;
}

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};
const byLocale = (ko: string, en: string) => (locale: string) => (locale === 'ko' ? ko : en);

function Layout() {
  const to = useLocalePath();
  return (
    <>
      <nav>
        <Link to={to('/')}>home</Link>
        <Link to={to('/about')}>about</Link>
        <Link to={to('/notices/1')}>notice 1</Link>
        <Link to={to('/about?tab=2')}>about tab 2</Link>
      </nav>
      <main>
        <Outlet />
      </main>
    </>
  );
}

function HomePage() {
  return <PageHeading>Home heading</PageHeading>;
}

function AboutPage() {
  const locale = useLocale();
  return <PageHeading>{`About heading (${locale})`}</PageHeading>;
}

function NoticePage() {
  const { data } = useQuery(apiQuery<Notice>('/api/public/notices/1'));
  if (data === undefined) return <p role="status">loading</p>;
  return <PageHeading>{data.title}</PageHeading>;
}

/** 쪽을 나눈 목록. 새 쪽을 받는 동안 앞 쪽을 그대로 두지 않아 화면이 "loading"으로 교체된다 */
function PagedPage() {
  const [params] = useSearchParams();
  const page = params.get('page') ?? '1';
  const { data } = useQuery(apiQuery<Notice>(`/api/public/paged?page=${page}`));
  if (data === undefined) return <p role="status">loading</p>;
  return (
    <>
      <PageHeading>Paged heading</PageHeading>
      <p id="paged-total">{`total, page ${page}`}</p>
      <Link to="/paged?page=2" state={pageNavState('paged-total')}>
        page 2
      </Link>
      <Link to="/paged?page=3" state={pageNavState()}>
        page 3
      </Link>
      <Link to="/paged?q=a">search</Link>
    </>
  );
}

/** 브라우저가 알려 주는, 이 문서를 연 방법 */
function openedBy(type: 'navigate' | 'reload' | 'back_forward'): void {
  vi.spyOn(performance, 'getEntriesByType').mockReturnValue([
    { type } as unknown as PerformanceEntry,
  ]);
}

function NotFoundPage() {
  return <PageHeading>Not found heading</PageHeading>;
}

const routes: PublicRoute[] = [
  {
    path: '/',
    page: HomePage,
    render: 'prerender',
    title: byLocale('첫 화면', 'Home'),
    description: 'd',
  },
  {
    path: '/about',
    page: AboutPage,
    render: 'prerender',
    title: byLocale('소개', 'About'),
    description: 'd',
  },
  {
    path: '/paged',
    page: PagedPage,
    render: 'prerender',
    title: byLocale('목록', 'List'),
    description: 'd',
  },
  {
    path: '/notices/:id',
    page: NoticePage,
    render: 'server',
    title: dataTitle<Notice>({
      api: (params) => `/api/public/notices/${params['id'] ?? ''}`,
      from: (notice) => notice.title,
    }),
  },
];

/** 공지 API의 응답을 테스트가 원하는 때에 돌려준다 */
function deferNoticeResponse() {
  let respond: (response: Response) => void = () => undefined;
  const fetchMock = vi.fn<typeof fetch>(
    () =>
      new Promise<Response>((resolve) => {
        respond = resolve;
      }),
  );
  vi.stubGlobal('fetch', fetchMock);
  return {
    fetchMock,
    succeed: (notice: Notice) =>
      act(async () => {
        respond(Response.json(notice));
        await Promise.resolve();
      }),
    fail: () =>
      act(async () => {
        respond(new Response(null, { status: 500 }));
        await Promise.resolve();
      }),
  };
}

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
  // gcTime 0: 페이지를 떠나면 캐시를 버려, 뒤로 가기에서 데이터를 다시 불러오는 상황을 만든다
  const queryClient = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 } },
  });
  render(
    <QueryClientProvider client={queryClient}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return router;
}

function click(name: string): void {
  fireEvent.click(screen.getByRole('link', { name }));
}

/** 사용자가 스크롤한 것처럼 만든다 (jsdom은 배치를 계산하지 않는다) */
function scrollPageTo(y: number): void {
  Object.defineProperty(window, 'scrollY', { value: y, configurable: true });
  fireEvent.scroll(window);
}

let scrollTo: ReturnType<typeof vi.fn<typeof window.scrollTo>>;

beforeEach(() => {
  scrollTo = vi.fn<typeof window.scrollTo>();
  vi.stubGlobal('scrollTo', scrollTo);
  sessionStorage.clear();
  document.title = 'server title';
  document.documentElement.lang = '';
});

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
  vi.unstubAllGlobals();
  Object.defineProperty(window, 'scrollY', { value: 0, configurable: true });
});

describe('첫 진입', () => {
  it('제목을 "페이지 제목 - 사이트명"으로 맞추고 초점은 옮기지 않는다', async () => {
    renderApp('/');

    await waitFor(() => {
      expect(document.title).toBe('첫 화면 - 카슬');
    });
    expect(document.activeElement).toBe(document.body);
    expect(screen.getByRole('heading', { level: 1 }).hasAttribute('tabindex')).toBe(false);
  });

  it('<html lang>을 라우트의 언어로 맞춘다', async () => {
    renderApp('/en/about');

    await waitFor(() => {
      expect(document.documentElement.lang).toBe('en');
    });
    expect(document.title).toBe('About - KASL');
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('About heading (en)');
  });

  it('서버 본문 숨김(kasl-wait)을 푼다', () => {
    document.documentElement.classList.add(WAIT_CLASS);

    renderApp('/');

    expect(document.documentElement.classList.contains(WAIT_CLASS)).toBe(false);
  });

  it('<title> 요소를 따로 그리지 않는다 (서버가 넣은 것과 겹치지 않게)', async () => {
    renderApp('/');

    await waitFor(() => {
      expect(document.title).toBe('첫 화면 - 카슬');
    });
    expect(document.querySelectorAll('title')).toHaveLength(1);
  });

  it('없는 주소는 404 화면의 제목을 쓴다', async () => {
    renderApp('/nowhere');

    await waitFor(() => {
      expect(document.title).toBe('페이지를 찾을 수 없습니다 - 카슬');
    });
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe('Not found heading');
  });

  it('다른 언어의 없는 주소는 그 언어의 404 제목을 쓴다', async () => {
    renderApp('/en/nowhere');

    await waitFor(() => {
      expect(document.title).toBe('Page not found - KASL');
    });
  });
});

describe('링크로 이동', () => {
  it('제목을 바꾸고 본문 <h1>으로 초점을 옮기고 맨 위로 스크롤한다', async () => {
    // Given
    renderApp('/');

    // When
    click('about');

    // Then
    const heading = await screen.findByRole('heading', { level: 1, name: 'About heading (ko)' });
    await waitFor(() => {
      expect(document.activeElement).toBe(heading);
    });
    expect(document.title).toBe('소개 - 카슬');
    expect(heading.getAttribute('tabindex')).toBe('-1');
    expect(scrollTo).toHaveBeenLastCalledWith(0, 0);
  });

  it('서버가 첫 HTML에 넣은 표시는 쿼리만 바뀌면 남고 경로가 바뀌면 삭제한다', async () => {
    const flags = () => document.documentElement.getAttribute('data-kasl-page-flags');
    document.documentElement.setAttribute('data-kasl-page-flags', 'popup-zone-content');
    renderApp('/about');
    click('about tab 2');
    await act(() => Promise.resolve());
    expect(flags()).toBe('popup-zone-content');

    click('home');
    await screen.findByRole('heading', { level: 1, name: 'Home heading' });
    expect(flags()).toBeNull();
  });

  it('초점이 <h1>을 떠나면 tabindex를 지운다', async () => {
    // Given
    renderApp('/');
    click('about');
    const heading = await screen.findByRole('heading', { level: 1, name: 'About heading (ko)' });
    await waitFor(() => {
      expect(document.activeElement).toBe(heading);
    });

    // When
    act(() => {
      screen.getByRole('link', { name: 'home' }).focus();
    });

    // Then
    expect(heading.hasAttribute('tabindex')).toBe(false);
  });

  it('언어 접두어가 있는 화면의 링크는 그 언어의 주소다', () => {
    renderApp('/en/about');

    expect(screen.getByRole('link', { name: 'about' }).getAttribute('href')).toBe('/en/about');
    expect(screen.getByRole('link', { name: 'home' }).getAttribute('href')).toBe('/en');
  });

  it('쿼리 문자열만 바뀌면 초점과 스크롤을 건드리지 않는다 (같은 페이지 안의 변화)', async () => {
    // Given
    renderApp('/about');
    await waitFor(() => {
      expect(document.title).toBe('소개 - 카슬');
    });
    const link = screen.getByRole('link', { name: 'about tab 2' });
    link.focus();
    scrollTo.mockClear();

    // When
    fireEvent.click(link);
    await act(() => Promise.resolve());

    // Then
    expect(document.activeElement).toBe(link);
    expect(scrollTo).not.toHaveBeenCalled();
  });
});

describe('쪽 이동', () => {
  const scrolled = vi.fn<(this: Element, options: ScrollIntoViewOptions) => void>();

  beforeEach(() => {
    scrolled.mockReset();
    // jsdom에는 없다
    Element.prototype.scrollIntoView = scrolled;
  });

  afterEach(() => {
    delete (Element.prototype as Partial<Element>).scrollIntoView;
  });

  /** 첫 쪽을 연다 */
  async function openPaged() {
    const response = deferNoticeResponse();
    const router = renderApp('/paged');
    await response.succeed({ id: 1, title: 'one' });
    await screen.findByRole('heading', { level: 1, name: 'Paged heading' });
    scrollTo.mockClear();
    return { response, router };
  }

  it('목록의 자리를 주면 새 쪽이 그려진 뒤 그 자리로 스크롤과 초점을 옮긴다', async () => {
    // Given
    const { response } = await openPaged();

    // When: 불러오는 동안에는 목록이 화면에 없다
    click('page 2');
    await screen.findByRole('status');
    expect(scrolled).not.toHaveBeenCalled();
    await response.succeed({ id: 2, title: 'two' });

    // Then
    const total = await screen.findByText('total, page 2');
    await waitFor(() => {
      expect(document.activeElement).toBe(total);
    });
    expect(scrolled.mock.contexts).toEqual([total]);
    expect(scrolled).toHaveBeenCalledWith({ block: 'start', behavior: 'instant' });
    // 초점이 떠나면 표시를 지운다
    act(() => {
      total.blur();
    });
    expect(total.hasAttribute('tabindex')).toBe(false);
  });

  it('자리를 주지 않으면 맨 위로 올리고 <h1>으로 초점을 옮긴다', async () => {
    const { response } = await openPaged();
    click('page 3');
    await response.succeed({ id: 3, title: 'three' });
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }));
    });
    expect(scrollTo).toHaveBeenCalledWith(0, 0);
  });

  it('불러오는 동안 방문자가 화면을 움직이면 옮기지 않는다', async () => {
    const { response } = await openPaged();
    click('page 2');
    await screen.findByRole('status');
    fireEvent.wheel(window, { deltaY: 100 });
    await response.succeed({ id: 2, title: 'two' });
    await screen.findByText('total, page 2');
    expect(scrolled).not.toHaveBeenCalled();
    expect(document.activeElement).toBe(document.body);
  });

  it('검색 조건을 변경하는 이동과 뒤로 가기는 목록의 처음으로 옮기지 않는다', async () => {
    const { response, router } = await openPaged();
    click('page 2');
    await response.succeed({ id: 2, title: 'two' });
    await screen.findByText('total, page 2');
    scrolled.mockClear();
    click('search');
    await response.succeed({ id: 1, title: 'one' });
    await screen.findByText('total, page 1');
    await act(() => router.navigate(-1));
    await response.succeed({ id: 2, title: 'two' });
    await screen.findByText('total, page 2');
    expect(scrolled).not.toHaveBeenCalled();
    expect(scrollTo).not.toHaveBeenCalledWith(0, 0);
  });
});

describe('데이터 페이지로 이동', () => {
  it('로딩 중에는 제목만 바꾸고 초점을 옮기지 않는다', async () => {
    // Given
    deferNoticeResponse();
    renderApp('/');
    const link = screen.getByRole('link', { name: 'notice 1' });
    link.focus();

    // When
    fireEvent.click(link);

    // Then
    await screen.findByRole('status');
    await waitFor(() => {
      expect(document.title).toBe('불러오는 중 - 카슬');
    });
    expect(document.activeElement).toBe(link);
  });

  it('본문이 그려지면 데이터의 제목으로 바꾸고 <h1>으로 한 번만 초점을 옮긴다', async () => {
    // Given
    const { fetchMock, succeed } = deferNoticeResponse();
    const focus = vi.spyOn(HTMLElement.prototype, 'focus');
    renderApp('/');
    click('notice 1');
    await screen.findByRole('status');
    focus.mockClear();

    // When
    await succeed({ id: 1, title: 'Winter schedule' });

    // Then
    const heading = await screen.findByRole('heading', { level: 1, name: 'Winter schedule' });
    await waitFor(() => {
      expect(document.activeElement).toBe(heading);
    });
    expect(document.title).toBe('Winter schedule - 카슬');
    expect(focus).toHaveBeenCalledOnce();
    // 감싸개의 제목 조회와 화면의 조회가 같은 키를 써서 API는 한 번만 부른다
    expect(fetchMock).toHaveBeenCalledOnce();
  });

  it('불러오지 못하면 제목에 오류를 알린다', async () => {
    // Given
    const { fail } = deferNoticeResponse();
    renderApp('/notices/1');
    await screen.findByRole('status');

    // When
    await fail();

    // Then
    await waitFor(() => {
      expect(document.title).toBe('오류 - 카슬');
    });
  });
});

describe('없는 글 (404)', () => {
  it('제목은 오류가 아니라 404 화면의 제목이고, 제목과 본문이 요청 하나를 함께 쓴다', async () => {
    const fetchMock = vi.fn<typeof fetch>(() =>
      Promise.resolve(new Response(null, { status: 404 })),
    );
    vi.stubGlobal('fetch', fetchMock);

    renderApp('/notices/1');

    await waitFor(() => {
      expect(document.title).toBe('페이지를 찾을 수 없습니다 - 카슬');
    });
    expect(fetchMock).toHaveBeenCalledTimes(1);
  });
});

describe('뒤로 가기', () => {
  it('본문이 바로 그려지는 페이지는 이전 스크롤 위치를 되살리고 <h1>으로 초점을 옮긴다', async () => {
    // Given: 첫 화면을 400까지 내려 보다가 소개로 이동했다
    const router = renderApp('/');
    scrollPageTo(400);
    click('about');
    await screen.findByRole('heading', { level: 1, name: 'About heading (ko)' });
    scrollPageTo(0);
    scrollTo.mockClear();

    // When
    await act(() => router.navigate(-1));

    // Then
    const heading = await screen.findByRole('heading', { level: 1, name: 'Home heading' });
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 400);
    });
    expect(document.activeElement).toBe(heading);
    expect(document.title).toBe('첫 화면 - 카슬');
  });

  it('데이터를 다시 불러오는 페이지는 본문이 그려진 뒤에 스크롤을 되살린다', async () => {
    // Given: 공지 글을 700까지 내려 보다가 소개로 이동했다
    const first = deferNoticeResponse();
    const router = renderApp('/notices/1');
    await screen.findByRole('status');
    await first.succeed({ id: 1, title: 'Winter schedule' });
    await screen.findByRole('heading', { level: 1, name: 'Winter schedule' });
    scrollPageTo(700);
    click('about');
    await screen.findByRole('heading', { level: 1, name: 'About heading (ko)' });
    scrollPageTo(0);
    const second = deferNoticeResponse();
    scrollTo.mockClear();

    // When: 뒤로 가면 데이터를 다시 불러오는 동안 로딩 화면이 보인다
    await act(() => router.navigate(-1));
    await screen.findByRole('status');

    // Then: 아직 본문이 없으므로 되살리지 않는다
    expect(scrollTo).not.toHaveBeenCalled();

    // When: 본문이 그려진다
    await second.succeed({ id: 1, title: 'Winter schedule' });
    await screen.findByRole('heading', { level: 1, name: 'Winter schedule' });

    // Then
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 700);
    });
    expect(scrollTo).toHaveBeenCalledOnce();
  });

  it('이 문서를 연 방법이 이동(주소 입력, 링크)이면 같은 주소라도 맨 위에서 시작한다', async () => {
    // Given
    renderApp('/');
    scrollPageTo(400);
    fireEvent(window, new Event('pagehide'));
    cleanup();
    scrollPageTo(0);
    scrollTo.mockClear();

    // When: 링크나 주소 입력으로 같은 주소의 문서를 다시 연다
    openedBy('navigate');
    renderApp('/');
    await screen.findByRole('heading', { level: 1, name: 'Home heading' });
    await act(() => new Promise((resolve) => setTimeout(resolve, 50)));

    // Then
    expect(scrollTo).not.toHaveBeenCalled();
  });

  it('다른 주소의 새 문서에서는 앞 화면의 위치를 되살리지 않고, 같은 주소를 새로 고치면 되살린다', async () => {
    // Given: 첫 화면을 400까지 내려 본 문서가 닫혔다(위치는 탭의 저장소에 남는다)
    renderApp('/');
    scrollPageTo(400);
    fireEvent(window, new Event('pagehide'));
    cleanup();
    scrollPageTo(0);
    scrollTo.mockClear();

    // When: 같은 탭에서 다른 주소를 연다
    openedBy('reload');
    renderApp('/about');
    await screen.findByRole('heading', { level: 1, name: 'About heading (ko)' });

    // Then
    expect(scrollTo).not.toHaveBeenCalled();

    // When: 처음 주소를 다시 연다
    cleanup();
    renderApp('/');
    await screen.findByRole('heading', { level: 1, name: 'Home heading' });

    // Then
    await waitFor(() => {
      expect(scrollTo).toHaveBeenCalledWith(0, 400);
    });
  });
});

describe('화면의 준비', () => {
  it('준비되면 <html>에 표시하고, 준비되기 전에 누른 펼침 버튼을 한 번 누른다', async () => {
    // Given: 미리 만든 HTML의 버튼을 두 번 눌렀다
    const pressed = vi.fn();
    const button = document.createElement('button');
    button.addEventListener('click', pressed);
    document.body.append(button);
    vi.stubGlobal(EARLY_PRESS_STORE, [button]);
    expect(document.documentElement.dataset['kaslReady']).toBeUndefined();

    // When
    renderApp('/');

    // Then
    await waitFor(() => {
      expect(pressed).toHaveBeenCalledOnce();
    });
    expect(document.documentElement.dataset['kaslReady']).toBe('');
    cleanup();
    expect(document.documentElement.dataset['kaslReady']).toBeUndefined();
    button.remove();
  });
});

describe('useApiUrl', () => {
  function ApiUrl() {
    const apiUrl = useApiUrl();
    return <p>{apiUrl('/api/public/notices?page=2')}</p>;
  }

  const renderIn = (locale: string, prefix: string) => {
    const router = createMemoryRouter([
      {
        element: <RouterShell siteName="KASL" />,
        children: [{ path: '/', element: <ApiUrl />, handle: { locale, prefix, title: 't' } }],
      },
    ]);
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
  };

  it('기본 언어의 화면에서는 주소를 그대로 둔다', async () => {
    renderIn('ko', '');

    expect(await screen.findByText('/api/public/notices?page=2')).toBeDefined();
  });

  it('다른 언어의 화면에서는 locale 쿼리를 붙인다', async () => {
    renderIn('en', '/en');

    expect(await screen.findByText('/api/public/notices?page=2&locale=en')).toBeDefined();
  });
});

describe('요청의 언어', () => {
  function MemberPage() {
    const { data } = useQuery({
      queryKey: ['/api/member/auth/signup-options', ''],
      queryFn: () => api.get<{ name: string }>('/api/member/auth/signup-options'),
    });
    const locale = useLocale();
    return (
      <>
        <PageHeading>{`Member (${locale})`}</PageHeading>
        <p data-testid="name">{data?.name}</p>
        <Link to={locale === 'ko' ? '/en/member' : '/member'}>switch</Link>
      </>
    );
  }

  it('화면의 언어를 첫 요청부터 싣고, 언어를 바꾸면 주소에 언어가 없는 조회를 다시 받는다', async () => {
    const urls: string[] = [];
    vi.stubGlobal(
      'fetch',
      vi.fn<typeof fetch>((input) => {
        const url = input as string;
        urls.push(url);
        return Promise.resolve(
          Response.json({ name: url.includes('locale=en') ? 'Newsletter' : '소식지' }),
        );
      }),
    );
    const router = createMemoryRouter(
      createPublicRoutes(
        [{ path: '/member', page: MemberPage, render: 'prerender', title: 't', description: 'd' }],
        { config, siteName: 'KASL', layout: Outlet, notFound: NotFoundPage },
      ),
      { initialEntries: ['/en/member'] },
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );

    expect(await screen.findByText('Newsletter')).toBeDefined();
    fireEvent.click(screen.getByRole('link', { name: 'switch' }));
    expect(await screen.findByText('소식지')).toBeDefined();
    fireEvent.click(screen.getByRole('link', { name: 'switch' }));
    expect(await screen.findByText('Newsletter')).toBeDefined();
    expect(urls).toEqual([
      '/api/member/auth/signup-options?locale=en',
      '/api/member/auth/signup-options',
      '/api/member/auth/signup-options?locale=en',
    ]);
  });
});

describe('PageHeading', () => {
  it('감싸개 밖에서 쓰면 오류다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const router = createMemoryRouter([
      { path: '/', element: <PageHeading>x</PageHeading>, errorElement: <p>shell required</p> },
    ]);

    render(<RouterProvider router={router} />);

    expect(await screen.findByText('shell required')).toBeDefined();
  });
});
