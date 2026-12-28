// @vitest-environment jsdom
import { useQuery } from '@tanstack/react-query';
import { act, screen, waitFor, within } from '@testing-library/react';
import { Outlet } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ADMIN_BASE_META, createAdminApp, readAdminBase } from '../src/admin/index.ts';
import { INITIAL_DATA_ELEMENT_ID, apiQuery } from '../src/api/index.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { PRERENDER_ATTRIBUTE, createPublicApp } from '../src/site/public-app.tsx';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { track, unmountAll } from './mounted.ts';

interface Notice {
  title: string;
}

function NoticePage() {
  const { data } = useQuery(apiQuery<Notice>('/api/public/notices/1'));
  if (data === undefined) return <p role="status">loading</p>;
  return <PageHeading>{data.title}</PageHeading>;
}

function FixedPage() {
  return <PageHeading>Fixed heading</PageHeading>;
}

function Layout() {
  return <NoticePage />;
}

function addRoot(html = ''): HTMLElement {
  const root = document.createElement('div');
  root.id = 'root';
  root.innerHTML = html;
  document.body.append(root);
  return root;
}

function addMeta(name: string, content: string): void {
  const meta = document.createElement('meta');
  meta.name = name;
  meta.content = content;
  document.head.append(meta);
}

let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

beforeEach(() => {
  fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(Response.json({ title: 'from api' })));
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('createPublicApp', () => {
  const createApp = () =>
    createPublicApp({
      config: defaultSiteConfig,
      siteName: 'KASL',
      routes: [{ path: '/', page: FixedPage, render: 'server', title: 'Notice' }],
      layout: Layout,
      notFound: FixedPage,
    });

  it('서버가 넣은 초기 데이터로 그리고 API를 부르지 않는다', async () => {
    // Given: 첫 HTML에 서버 본문과 초기 데이터가 있다
    const root = addRoot('<h1 data-kasl-ssr>server body</h1>');
    const script = document.createElement('script');
    script.type = 'application/json';
    script.id = INITIAL_DATA_ELEMENT_ID;
    script.textContent = JSON.stringify({
      queries: [{ url: '/api/public/notices/1', data: { title: 'from server' } }],
    });
    document.body.append(script);

    // When
    act(() => {
      track(createApp().mount());
    });

    // Then: 서버 본문을 React 화면으로 바꾼다
    expect(await screen.findByRole('heading', { level: 1, name: 'from server' })).toBeDefined();
    expect(root.querySelector('[data-kasl-ssr]')).toBeNull();
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('초기 데이터가 없으면 API를 불러 그린다', async () => {
    addRoot();

    act(() => {
      track(createApp().mount());
    });

    expect(await screen.findByRole('heading', { level: 1, name: 'from api' })).toBeDefined();
    expect(fetchMock).toHaveBeenCalledOnce();
  });

  it('프리렌더 표시가 있으면 미리 만든 HTML 위에 이어서 동작한다 (요소를 새로 만들지 않는다)', async () => {
    // Given: 빌드가 미리 만든 HTML
    const root = addRoot('<h1 data-kasl-heading="">Fixed heading</h1>');
    root.setAttribute(PRERENDER_ATTRIBUTE, 'prerender');
    const prerendered = root.querySelector('h1');
    const recoverable = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const app = createPublicApp({
      config: defaultSiteConfig,
      siteName: 'KASL',
      routes: [
        { path: '/', page: FixedPage, render: 'prerender', title: 'Fixed', description: 'd' },
      ],
      layout: FixedPage,
      notFound: FixedPage,
    });

    // When
    act(() => {
      track(app.mount());
    });

    // Then
    await waitFor(() => {
      expect(document.title).toBe('Fixed - KASL');
    });
    expect(root.querySelector('h1')).toBe(prerendered);
    expect(recoverable).not.toHaveBeenCalled();
  });

  it('#root가 없으면 던진다', () => {
    expect(() => {
      createApp().mount();
    }).toThrow(/#root/);
  });
});

describe('createPublicApp의 화면 오류', () => {
  it('화면을 그리다 예외가 나면 사이트 머리글을 남기고 안내를 보인다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    function BrokenPage(): never {
      throw new Error('boom');
    }
    function MenuLayout() {
      return (
        <>
          <nav aria-label="site menu">menu</nav>
          <Outlet />
        </>
      );
    }
    addRoot();
    act(() => {
      track(
        createPublicApp({
          config: defaultSiteConfig,
          siteName: 'KASL',
          routes: [{ path: '/', page: BrokenPage, render: 'server', title: 'Home' }],
          layout: MenuLayout,
          notFound: FixedPage,
        }).mount(),
      );
    });

    expect(
      await screen.findByRole('heading', { level: 1, name: '화면을 표시하지 못했습니다' }),
    ).toBeDefined();
    expect(screen.getByRole('navigation', { name: 'site menu' })).toBeDefined();
    expect(screen.getByRole('link', { name: '첫 화면으로 가기' })).toBeDefined();
    expect(document.body.textContent).not.toContain('Unexpected Application Error');
  });
});

describe('createAdminApp', () => {
  function SitePage() {
    return <PageHeading>Site page heading</PageHeading>;
  }

  /** 로그인한 사용자 (`GET /api/admin/auth/me`의 모양) */
  const me = {
    id: 1,
    username: 'manager',
    displayName: 'Manager',
    email: 'manager@example.org',
    emailVerified: true,
    role: { id: 1, name: 'admin' },
    superAdmin: true,
    permissions: [],
    menus: [],
    superAdminFeatures: [],
    credentialId: 1,
    passkeyCount: 2,
    session: {
      now: '2026-11-27T00:00:00Z',
      loginAt: '2026-11-27T00:00:00Z',
      lastActivityAt: '2026-11-27T00:00:00Z',
      idleExpiresAt: '2026-11-27T00:15:00Z',
      maxExpiresAt: '2026-11-27T08:00:00Z',
      idleTimeoutSeconds: 900,
      maxLifetimeSeconds: 28800,
      reauthValidUntil: null,
    },
  };

  /**
   * 주소별 응답. 대시보드가 부르는 점검 알림은 빈 목록이고 사이트 공개 준비는 할 일이 없다(최고관리자의 화면은 둘 다 읽어야
   * 처리할 일의 수를 적는다). 그 밖의 주소는 404다.
   * 모든 주소에 `me`를 주면 대시보드가 목록 대신 객체를 받아 무너진다(그 전에 제목을 찾으면 우연히 통과한다).
   */
  const responses: Record<string, unknown> = {
    '/api/admin/auth/me': me,
    '/api/admin/dashboard/menu-alerts': [],
    '/api/admin/dashboard/launch-checklist': {
      total: 0,
      done: 0,
      deferred: 0,
      steps: [],
      next: null,
    },
  };

  beforeEach(() => {
    fetchMock.mockImplementation((input) => {
      const url = input instanceof Request ? input.url : input.toString();
      const body = responses[url];
      return Promise.resolve(
        body === undefined
          ? Response.json({ status: 404, code: 'not-found' }, { status: 404 })
          : Response.json(body),
      );
    });
  });

  const createApp = () =>
    createAdminApp({
      nav: [{ to: '/notices', label: 'Manage notices' }],
      routes: [{ path: '/notices', page: SitePage, title: 'Manage notices' }],
    });

  it('서버가 넣어 준 관리자 주소를 기준 주소로 쓴다 (빌드에 주소가 없다)', async () => {
    // Given: 서버가 /manage-7f3a 아래에서 관리자 화면을 내려 줬다
    addMeta(ADMIN_BASE_META, '/manage-7f3a');
    addRoot();
    window.history.replaceState(null, '', '/manage-7f3a/notices');

    // When
    act(() => {
      track(createApp().mount());
    });

    // Then
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Site page heading' }),
    ).toBeDefined();
    expect(document.title).toBe('Manage notices - 관리자');
    expect(screen.getByRole('link', { name: 'Manage notices' }).getAttribute('href')).toBe(
      '/manage-7f3a/notices',
    );
  });

  it('서버가 HTML에 적은 사이트 이름이 있으면 제목에 그 이름을 쓴다. 비었으면 "관리자"다', async () => {
    // Given: 서버가 설정 저장소의 사이트 이름을 관리자 화면의 HTML에 적었다
    addMeta(ADMIN_BASE_META, '/manage-7f3a');
    addMeta('kasl-site-name', 'Sample Organisation');
    addRoot();
    window.history.replaceState(null, '', '/manage-7f3a/notices');

    // When
    act(() => {
      track(createApp().mount());
    });

    // Then
    expect(
      await screen.findByRole('heading', { level: 1, name: 'Site page heading' }),
    ).toBeDefined();
    expect(document.title).toBe('Manage notices - Sample Organisation');
  });

  it('대시보드와 사이트 기능 메뉴를 가진 레이아웃을 그린다', async () => {
    addMeta(ADMIN_BASE_META, '/manage-7f3a');
    addRoot();
    window.history.replaceState(null, '', '/manage-7f3a');

    act(() => {
      track(createApp().mount());
    });

    expect(await screen.findByRole('heading', { level: 1, name: '대시보드' })).toBeDefined();
    expect(screen.getByRole('navigation', { name: '관리자 메뉴' })).toBeDefined();
    expect(screen.getByRole('heading', { level: 2, name: '사이트 기능' })).toBeDefined();
    expect(document.documentElement.lang).toBe('ko');
    // 점검 알림을 받아 요약의 숫자 카드까지 그린다(받은 뒤에도 대시보드가 그대로다)
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-summary="todo"] strong')?.textContent).toBe('0건');
    });
    expect(screen.getByRole('heading', { level: 1, name: '대시보드' })).toBeDefined();
  });

  it('화면을 그리다 예외가 나면 메뉴를 남기고 그 자리에 한국어 안내를 보인다', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    function BrokenPage(): never {
      throw new Error('boom');
    }
    addMeta(ADMIN_BASE_META, '/manage-7f3a');
    addRoot();
    window.history.replaceState(null, '', '/manage-7f3a/broken');

    act(() => {
      track(
        createAdminApp({
          nav: [{ to: '/broken', label: 'Broken' }],
          routes: [{ path: '/broken', page: BrokenPage, title: 'Broken' }],
        }).mount(),
      );
    });

    expect(
      await screen.findByRole('heading', { level: 1, name: '화면을 표시하지 못했습니다' }),
    ).toBeDefined();
    expect(screen.getByRole('navigation', { name: '관리자 메뉴' })).toBeDefined();
    expect(screen.getByRole('button', { name: '새로 고침' })).toBeDefined();
    expect(screen.getByRole('link', { name: '대시보드로 가기' }).getAttribute('href')).toBe(
      '/manage-7f3a',
    );
    expect(document.body.textContent).not.toContain('Unexpected Application Error');
    expect(document.body.textContent).not.toContain('boom');
  });

  it('할 일을 불러오지 못하면 "없음"이 아니라 오류와 [다시 시도]를 보인다', async () => {
    fetchMock.mockImplementation((input) => {
      const url = input instanceof Request ? input.url : input.toString();
      if (url === '/api/admin/dashboard/menu-alerts') {
        return Promise.resolve(Response.json({ status: 500 }, { status: 500 }));
      }
      const body = responses[url];
      return Promise.resolve(
        body === undefined
          ? Response.json({ status: 404, code: 'not-found' }, { status: 404 })
          : Response.json(body),
      );
    });
    addMeta(ADMIN_BASE_META, '/manage-7f3a');
    addRoot();
    window.history.replaceState(null, '', '/manage-7f3a');

    act(() => {
      track(createApp().mount());
    });

    // 5xx는 한 번 더 시도한 뒤에 알린다
    expect(
      await screen.findByText('할 일을 불러오지 못했습니다', undefined, { timeout: 5000 }),
    ).toBeDefined();
    const todo = screen.getByRole('region', { name: '할 일' });
    expect(within(todo).getByRole('alert')).toBeDefined();
    expect(within(todo).getByRole('button', { name: '다시 시도' })).toBeDefined();
    expect(document.querySelector('[data-kasl-summary="todo"]')?.textContent).toContain(
      '불러오지 못했습니다',
    );
  });

  it('관리자 주소 메타가 없으면 시작하지 않는다', () => {
    addRoot();

    expect(() => readAdminBase()).toThrow(/kasl-admin-base/);
    expect(() => {
      createApp().mount();
    }).toThrow(/kasl-admin-base/);
  });
});
