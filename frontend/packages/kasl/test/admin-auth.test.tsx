// @vitest-environment jsdom
import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { flushSync } from 'react-dom';
import { createMemoryRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ADMIN_BASE_META,
  Can,
  can,
  createAdminApp,
  resolveNav,
  toSessionClock,
  useCan,
  useMe,
} from '../src/admin/index.ts';
import { AuthProvider, useAuth } from '../src/admin/auth/AuthProvider.tsx';
import { clearLinkToken } from '../src/admin/auth/link-token.ts';
import { RequireAuth } from '../src/admin/auth/pages.tsx';
import {
  type AdminMe,
  type AdminSession,
  type ApiClient,
  CSRF_COOKIE,
  createApiClient,
} from '../src/api/index.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import type { AdminRoute } from '../src/routing/routes.ts';
import { asksBeforeUnload } from './admin-fixtures.tsx';
import { track, unmountAll } from './mounted.ts';

const BASE = '/manage-7f3a';
const MINUTE = 60_000;

/** 서버 시각. 기기 시계와 일부러 크게 다르게 둔다(화면은 서버 값의 차이만 써야 한다) */
const SERVER_NOW = Date.parse('2020-01-01T00:00:00Z');
const iso = (offset: number) => new Date(SERVER_NOW + offset).toISOString();

function session(overrides: Partial<AdminSession> = {}): AdminSession {
  return {
    now: iso(0),
    loginAt: iso(0),
    lastActivityAt: iso(0),
    idleExpiresAt: iso(15 * MINUTE),
    maxExpiresAt: iso(8 * 60 * MINUTE),
    idleTimeoutSeconds: 900,
    maxLifetimeSeconds: 28_800,
    reauthValidUntil: null,
    reauthValiditySeconds: 300,
    ...overrides,
  };
}

function me(overrides: Partial<AdminMe> = {}): AdminMe {
  return {
    id: 7,
    username: 'writer',
    displayName: '김글쓴',
    email: 'writer@example.org',
    emailVerified: true,
    pendingEmail: null,
    role: { id: 2, name: '콘텐츠 담당자' },
    superAdmin: false,
    permissions: ['notice:VIEW', 'notice:UPDATE'],
    menus: [
      {
        key: 'notice',
        label: '공지 관리',
        group: 'CONTENT',
        zone: 'SITE',
        order: 10,
        personalData: false,
        actions: ['VIEW', 'UPDATE'],
      },
    ],
    superAdminFeatures: [],
    trash: true,
    credentialId: 3,
    passkeyCount: 2,
    recoveryCodesRemaining: 10,
    session: session(),
    ...overrides,
  };
}

const json = (status: number, body: unknown, problem = false) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': problem ? 'application/problem+json' : 'application/json' },
  });
const problem = (status: number, code: string, headers: Record<string, string> = {}) =>
  new Response(JSON.stringify({ status, code, detail: `detail of ${code}` }), {
    status,
    headers: { 'Content-Type': 'application/problem+json', ...headers },
  });

type Route = (body: unknown) => Response;

/** 주소별 응답을 가진 가짜 서버. 보낸 요청을 `METHOD 주소`로 적어 둔다 */
function createBackend(routes: Record<string, Route>) {
  const calls: { key: string; body: unknown }[] = [];
  const fetchMock = vi.fn<typeof fetch>((input, init) => {
    const key = `${init?.method ?? 'GET'} ${input instanceof Request ? input.url : input.toString()}`;
    const body: unknown = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined;
    calls.push({ key, body });
    const route = routes[key];
    return Promise.resolve(route === undefined ? problem(404, 'not-found') : route(body));
  });
  const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
  const count = (key: string) => calls.filter((call) => call.key === key).length;
  return { client, calls, count, routes };
}

const ME = 'GET /api/admin/auth/me';
const LOGIN_OPTIONS = 'POST /api/admin/auth/login/options';
const LOGIN_VERIFY = 'POST /api/admin/auth/login/verify';
const REAUTH_OPTIONS = 'POST /api/admin/auth/reauth/options';
const REAUTH_VERIFY = 'POST /api/admin/auth/reauth/verify';
const KEEPALIVE = 'POST /api/admin/auth/keepalive';
const SETUP_OPTIONS = 'POST /api/admin/setup/options';
const SETUP_REGISTER = 'POST /api/admin/setup/register';

const publicKey = { challenge: 'AQID', rpId: 'localhost', timeout: 300_000 };
const credentialJson = { id: 'cred-1', type: 'public-key', response: {} };

/** 패스키 창을 대신하는 가짜. 부르면 정해 둔 응답을 돌려준다 */
function stubPasskey() {
  const credential = { toJSON: () => credentialJson } as unknown as Credential;
  const get = vi.fn(() => Promise.resolve(credential));
  const create = vi.fn(() => Promise.resolve(credential));
  vi.stubGlobal('PublicKeyCredential', vi.fn());
  Object.defineProperty(navigator, 'credentials', { configurable: true, value: { get, create } });
  return { get, create };
}

let savePasskey: (client: ApiClient) => Promise<unknown>;

/** 사이트 기능 화면의 견본: 권한에 따라 버튼을 그리고, 재인증이 필요한 요청을 보낸다 */
function NoticePage() {
  const canUpdate = useCan('notice:UPDATE');
  const { displayName } = useMe();
  const [result, setResult] = useState('');
  const [draft, setDraft] = useState('');
  return (
    <>
      <PageHeading>Notice admin</PageHeading>
      <p>{displayName}</p>
      <label>
        Draft
        <input
          value={draft}
          onChange={(event) => {
            setDraft(event.target.value);
          }}
        />
      </label>
      {canUpdate && <button type="button">Edit</button>}
      <Can permission="notice:DELETE">
        <button type="button">Delete</button>
      </Can>
      <button
        type="button"
        onClick={() => {
          savePasskey(currentClient).then(
            () => {
              setResult('saved');
            },
            (error: unknown) => {
              setResult(`failed: ${(error as { code?: string }).code ?? 'unknown'}`);
            },
          );
        }}
      >
        Save
      </button>
      <p data-testid="result">{result}</p>
    </>
  );
}

function EventPage() {
  return <PageHeading>Event admin</PageHeading>;
}

let currentClient: ApiClient;

function mountApp(client: ApiClient, path: string, extraRoutes: AdminRoute[] = []): void {
  currentClient = client;
  const meta = document.createElement('meta');
  meta.name = ADMIN_BASE_META;
  meta.content = BASE;
  document.head.append(meta);
  const root = document.createElement('div');
  root.id = 'root';
  document.body.append(root);
  window.history.replaceState(null, '', `${BASE}${path}`);
  act(() => {
    track(
      createAdminApp({
        client,
        nav: [
          { to: '/help', label: 'Help' },
          { to: '/events', label: 'Events (site label)', menu: 'event' },
          { to: '/notices', label: 'Notices (site label)', menu: 'notice' },
          { to: '/accounts', label: 'Accounts', feature: 'accounts' },
        ],
        routes: [
          { path: '/notices', page: NoticePage, title: 'Notice admin', menu: 'notice' },
          { path: '/events', page: EventPage, title: 'Event admin', menu: 'event' },
          ...extraRoutes,
        ],
      }).mount(),
    );
  });
}

const heading = (name: string) => screen.findByRole('heading', { level: 1, name });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  savePasskey = (client) => client.post('/api/admin/me/passkeys/9/suspend');
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  Reflect.deleteProperty(navigator, 'credentials');
  clearLinkToken();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('인증 상태와 로그인', () => {
  it('로그인하지 않았으면 로그인 화면으로 보낸다', async () => {
    const backend = createBackend({ [ME]: () => problem(401, 'unauthenticated') });

    mountApp(backend.client, '/notices');

    expect(await heading('관리자 로그인')).toBeDefined();
    expect(window.location.pathname).toBe(`${BASE}/login`);
    // 제목은 화면이 그려진 직후의 효과에서 바뀐다
    await waitFor(() => {
      expect(document.title).toBe('관리자 로그인 - 관리자');
    });
    // 세션이 끝났다는 창은 뜨지 않는다(처음부터 로그인하지 않은 것이다)
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('패스키로 로그인하면 원래 가려던 화면으로 간다', async () => {
    // Given
    const passkey = stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () => json(200, me()),
    });
    mountApp(backend.client, '/notices');

    // When
    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    // Then
    expect(await heading('Notice admin')).toBeDefined();
    expect(window.location.pathname).toBe(`${BASE}/notices`);
    expect(passkey.get).toHaveBeenCalledOnce();
    expect(backend.calls.find((call) => call.key === LOGIN_VERIFY)?.body).toEqual({
      credential: credentialJson,
    });
  });

  it('로그인 실패는 사유를 구분하지 않는 한 문구로 알린다', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () => problem(401, 'login-failed'),
    });
    mountApp(backend.client, '/');

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    expect(await screen.findByText(/로그인하지 못했습니다\./)).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
  });

  it('서버가 잠금 정책을 주면 연속 실패 횟수와 잠기는 시간을 함께 알린다(계정 상태와 관계없는 같은 문구)', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () =>
        json(401, { status: 401, code: 'login-failed', failureLimit: 5, lockMinutes: 30 }, true),
    });
    mountApp(backend.client, '/');

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    expect(
      await screen.findByText(
        /연속 5번 실패하면 30분 동안 로그인할 수 없고, 그동안에는 맞는 패스키로도 로그인되지 않습니다/,
      ),
    ).toBeDefined();
  });

  it('등록되지 않은 패스키(unknownCredential)면 "이 화면에 등록되지 않은 패스키" 안내와 저장된 곳별 지우는 법을 펼침으로 보인다', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () =>
        json(401, { status: 401, code: 'login-failed', unknownCredential: true }, true),
    });
    mountApp(backend.client, '/');

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    const help = await screen.findByRole('region', {
      name: '이 화면에 등록되지 않은 패스키입니다',
    });
    expect(screen.getByText(/로그인하지 못했습니다\./).getAttribute('role')).toBe('alert');
    // 회원 모듈의 화면이 없는 관리자 앱: 회원용 패스키 문장은 보이지 않는다
    expect(within(help).queryByText(/회원용 패스키/)).toBeNull();
    expect(within(help).getByText(/사이트에서 삭제한 패스키라면/)).toBeDefined();
    const details = help.querySelector('details');
    expect(details?.open).toBe(false);
    expect(within(help).getByText('삭제하는 법 보기').tagName).toBe('SUMMARY');
    const places = within(help)
      .getAllByRole('listitem', { hidden: true })
      .map((item) => item.textContent);
    expect(places.map((place) => place.split(':')[0])).toEqual([
      'Apple 기기의 암호(iPhone, iPad, Mac)',
      'Google 비밀번호 관리자(Chrome, Android)',
      'Windows Hello(Windows PC)',
      '비밀번호 관리자 앱·확장 프로그램(1Password, Bitwarden 등)',
      '보안 키',
    ]);
    // 화면이 이 사이트의 실제 호스트를 채운다
    expect(places.every((place) => place.includes(window.location.hostname))).toBe(true);
    expect(help.textContent).toMatch(/버전에 따라 메뉴 이름이 다를 수 있습니다/);
    expect(help.textContent).not.toMatch(/KASL|알렸습니다/);
  });

  it('회원 모듈의 화면이 등록된 관리자 앱이면 "회원용 패스키를 고르셨다면"을 함께 보인다', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () =>
        json(401, { status: 401, code: 'login-failed', unknownCredential: true }, true),
    });
    mountApp(backend.client, '/', [
      { path: '/members', page: NoticePage, title: 'Members', menu: 'members' },
    ]);

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    const help = await screen.findByRole('region', {
      name: '이 화면에 등록되지 않은 패스키입니다',
    });
    expect(
      within(help).getByText(
        '회원용 패스키를 선택하셨다면 선택 창에서 관리자용 패스키를 선택해 다시 시도해 주세요.',
      ),
    ).toBeDefined();
  });

  it('다른 실패(표시 없는 login-failed, 패스키 창 닫기)에는 등록되지 않은 패스키 안내를 보이지 않는다', async () => {
    const passkey = stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () => problem(401, 'login-failed'),
    });
    mountApp(backend.client, '/');
    const button = await screen.findByRole('button', { name: '패스키로 로그인' });

    fireEvent.click(button);
    expect(await screen.findByText(/로그인하지 못했습니다\./)).toBeDefined();
    expect(screen.queryByRole('region', { name: /등록되지 않은 패스키/ })).toBeNull();

    passkey.get.mockRejectedValueOnce(new DOMException('denied', 'NotAllowedError'));
    fireEvent.click(button);
    expect(await screen.findByText(/인증을 취소했거나, 선택한 패스키·보안 키에/)).toBeDefined();
    expect(screen.queryByRole('region', { name: /등록되지 않은 패스키/ })).toBeNull();
  });

  it('횟수 제한(429)이면 기다릴 시간을 알린다', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => problem(429, 'rate-limited', { 'Retry-After': '120' }),
    });
    mountApp(backend.client, '/');

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    expect(await screen.findByText(/2분 뒤 다시 시도해 주세요\./)).toBeDefined();
  });

  it('패스키 창이 실패로 끝나면 취소와 등록되지 않은 보안 키를 함께 안내한다(브라우저가 둘을 가르지 않는다)', async () => {
    stubPasskey().get.mockRejectedValueOnce(new DOMException('denied', 'NotAllowedError'));
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
    });
    mountApp(backend.client, '/');

    fireEvent.click(await screen.findByRole('button', { name: '패스키로 로그인' }));

    expect(
      await screen.findByText(
        '패스키로 로그인하지 못했습니다. 인증을 취소했거나, 선택한 패스키·보안 키에 이 사이트의 계정이 등록되어 있지 않을 수 있습니다. 등록한 패스키로 다시 시도해 주세요.',
      ),
    ).toBeDefined();
    expect(screen.queryByText(/취소되었습니다/)).toBeNull();
    expect(backend.count(LOGIN_VERIFY)).toBe(0);
  });

  it('로그아웃하면 로그인 화면으로 가고 안내를 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'POST /api/admin/auth/logout': () => new Response(null, { status: 204 }),
    });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));

    expect(await heading('관리자 로그인')).toBeDefined();
    expect(screen.getByText('로그아웃했습니다.')).toBeDefined();
  });

  it('화면 이동이 그려지기 전에 인증 부품이 다시 그려져도(함께 나간 활동 신호의 응답) 로그인 화면에 로그아웃했다는 값을 넘긴다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      'POST /api/admin/auth/logout': () => new Response(null, { status: 204 }),
    });
    function Shell() {
      const [, setCount] = useState(0);
      const rerender = () => {
        setCount((count) => count + 1);
      };
      return (
        <AuthProvider client={backend.client}>
          <RequireAuth>
            <LogoutButton rerender={rerender} />
          </RequireAuth>
        </AuthProvider>
      );
    }
    function LogoutButton({ rerender }: { rerender: () => void }) {
      const { logout } = useAuth();
      const leave = () => {
        void logout().then(() => {
          // 이동은 transition이라 아직 그려지지 않았다
          flushSync(rerender);
        });
      };
      return (
        <button type="button" onClick={leave}>
          나가기
        </button>
      );
    }
    const router = createMemoryRouter(
      [
        { path: '/notices', element: <Shell /> },
        { path: '/login', element: <p>로그인 화면</p> },
      ],
      { initialEntries: ['/notices'] },
    );
    render(
      <QueryClientProvider client={new QueryClient()}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );

    fireEvent.click(await screen.findByRole('button', { name: '나가기' }));

    expect(await screen.findByText('로그인 화면')).toBeDefined();
    expect(router.state.location.state).toEqual({ loggedOut: true });
  });
});

describe('권한과 메뉴', () => {
  it('조회 권한이 있는 메뉴만 서버의 이름으로 그리고, 상단에 홈페이지 보기·화면 모드·이름·내 계정·로그아웃을 둔다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    const nav = screen.getByRole('navigation', { name: '관리자 메뉴' });
    const links = within(nav)
      .getAllByRole('link', { hidden: true })
      .map((link) => link.textContent);
    expect(links).toEqual(['대시보드', '공지 관리', '휴지통', '내부 관리계획', 'Help']);
    const banner = within(screen.getByRole('banner'));
    expect(banner.getByText('김글쓴')).toBeDefined();
    expect(banner.getByRole('link', { name: '내 계정' }).getAttribute('href')).toBe(
      `${BASE}/account`,
    );
    expect(banner.getByRole('button', { name: '로그아웃' })).toBeDefined();
    // 공개 홈페이지는 새 창으로 연다(관리자 화면의 기본 주소가 아니라 사이트의 첫 화면)
    const homepage = banner.getByRole('link', { name: /^홈페이지 보기/ });
    expect(homepage.getAttribute('href')).toBe('/');
    expect(homepage.getAttribute('target')).toBe('_blank');
    // 화면 모드 메뉴
    expect(banner.getByRole('button', { name: '화면 모드' }).getAttribute('aria-haspopup')).toBe(
      'menu',
    );
  });

  it('동작 권한이 없는 버튼은 그리지 않는다 (useCan, Can)', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    expect(screen.getByRole('button', { name: 'Edit' })).toBeDefined();
    expect(screen.queryByRole('button', { name: 'Delete' })).toBeNull();
  });

  it('조회 권한이 없는 메뉴의 주소로 들어오면 접근 권한 없음을 그린다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/events');

    expect(await heading('접근 권한이 없습니다')).toBeDefined();
    expect(screen.queryByRole('heading', { name: 'Event admin' })).toBeNull();
  });

  it('없는 주소는 관리자 404 화면이다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });

    mountApp(backend.client, '/nowhere');

    expect(await heading('페이지를 찾을 수 없습니다')).toBeDefined();
  });

  it('can: 서버가 준 권한 목록만 본다(최고관리자도 목록에 있는 것만). 로그인하지 않았으면 false다', () => {
    // 서버는 최고관리자의 목록에 등록된 모든 메뉴의 모든 동작을 싣는다
    const superAdmin = me({
      superAdmin: true,
      permissions: ['notice:VIEW', 'notice:DELETE'],
      menus: [{ ...me().menus[0]!, actions: ['VIEW', 'DELETE'] }],
    });

    expect(can(me(), 'notice:UPDATE')).toBe(true);
    expect(can(me(), 'notice:DELETE')).toBe(false);
    expect(can(me(), 'event:VIEW')).toBe(false);
    expect(can(superAdmin, 'notice:DELETE')).toBe(true);
    // 서버에 등록되지 않은 권한은 최고관리자에게도 참이 아니다
    expect(can(superAdmin, 'unknown:VIEW')).toBe(false);
    expect(can(null, 'notice:VIEW')).toBe(false);
  });

  it('resolveNav: 서버의 순서·이름을 쓰고, 묶음 안에서 코어 메뉴 → 사이트 메뉴 → 전용 기능 → 키 없는 항목 순이다', () => {
    const admin = me({
      superAdmin: true,
      menus: [
        { ...me().menus[0]!, key: 'event', label: '행사', order: 20 },
        { ...me().menus[0]!, key: 'notice', label: '공지', order: 10 },
        { ...me().menus[0]!, key: 'trash', label: '휴지통', zone: 'CORE', order: 5 },
      ],
      superAdminFeatures: [{ key: 'accounts', label: '계정 관리' }],
    });

    const resolved = resolveNav(admin, [
      { to: '/help', label: 'Help' },
      { to: '/events', label: 'x', menu: 'event' },
      { to: '/notices', label: 'x', menu: 'notice' },
      { to: '/trash', label: 'x', menu: 'trash' },
      { to: '/accounts', label: 'x', feature: 'accounts' },
      { to: '/roles', label: 'x', feature: 'roles' },
    ]);

    const names = (items: readonly { to: string; label: unknown }[]) =>
      items.map((item) => `${item.to} ${String(item.label)}`);
    expect(names(resolved)).toEqual([
      '/trash 휴지통',
      '/notices 공지',
      '/events 행사',
      '/accounts 계정 관리',
      '/help Help',
    ]);
  });

  it('resolveNav: 삭제 권한을 가진 콘텐츠가 없는 관리자에게는 늘 비어 있을 휴지통을 두지 않는다', () => {
    const core = [
      { to: '/trash', label: '휴지통' },
      { to: '/internal-plan', label: '내부 관리계획' },
    ];

    const paths = (trash: boolean) => resolveNav(me({ trash }), [], core).map((item) => item.to);

    expect(paths(true)).toEqual(['/trash', '/internal-plan']);
    expect(paths(false)).toEqual(['/internal-plan']);
  });

  it('resolveNav: 내부 관리계획 메뉴는 하나다. 최고관리자에게는 관리 화면이, 다른 관리자에게는 읽기 화면이 열린다', () => {
    const items = [
      {
        to: '/internal-plan-documents',
        label: '내부 관리계획',
        superAdmin: true,
        currentPaths: ['/internal-plan'],
      },
    ];
    const core = [{ to: '/internal-plan', label: '내부 관리계획' }];

    const paths = (superAdmin: boolean) =>
      resolveNav(me({ superAdmin }), items, core).map((item) => item.to);

    expect(paths(true)).toEqual(['/internal-plan-documents']);
    expect(paths(false)).toEqual(['/internal-plan']);
  });

  it('resolveNav: 같은 메뉴 권한의 두 번째 화면은 ownLabel이면 자기 이름을 쓴다', () => {
    const admin = me({
      menus: [{ ...me().menus[0]!, key: 'reports', label: '신고 처리', zone: 'CORE' }],
    });

    const resolved = resolveNav(admin, [
      { to: '/reports', label: 'x', menu: 'reports' },
      { to: '/legal-requests', label: '기관 요청', menu: 'reports', ownLabel: true },
    ]);

    expect(resolved.map((item) => `${item.to} ${String(item.label)}`)).toEqual([
      '/reports 신고 처리',
      '/legal-requests 기관 요청',
    ]);
  });
});

describe('재인증', () => {
  const SUSPEND = 'POST /api/admin/me/passkeys/9/suspend';

  function reauthBackend() {
    let reauthenticated = false;
    return createBackend({
      [ME]: () => json(200, me()),
      [SUSPEND]: () => (reauthenticated ? json(200, {}) : problem(403, 'reauth-required')),
      [REAUTH_OPTIONS]: () => json(200, { publicKey }),
      [REAUTH_VERIFY]: () => {
        reauthenticated = true;
        return json(200, session({ reauthValidUntil: iso(5 * MINUTE) }));
      },
    });
  }

  it('403 reauth-required를 받으면 재인증 창을 띄우고, 인증하면 원래 요청을 다시 보낸다', async () => {
    // Given
    const passkey = stubPasskey();
    const backend = reauthBackend();
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    // When
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    const dialog = await screen.findByRole('dialog', { name: '본인 확인이 필요합니다' });
    fireEvent.click(within(dialog).getByRole('button', { name: '패스키로 인증' }));

    // Then
    await waitFor(() => {
      expect(screen.getByTestId('result').textContent).toBe('saved');
    });
    expect(backend.count(SUSPEND)).toBe(2);
    expect(passkey.get).toHaveBeenCalledOnce();
    expect(screen.queryByRole('dialog')).toBeNull();
  });

  it('재인증을 취소하면 요청을 다시 보내지 않고 원래 오류로 끝난다', async () => {
    stubPasskey();
    const backend = reauthBackend();
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    const dialog = await screen.findByRole('dialog', { name: '본인 확인이 필요합니다' });
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));

    await waitFor(() => {
      expect(screen.getByTestId('result').textContent).toBe('failed: reauth-required');
    });
    expect(backend.count(SUSPEND)).toBe(1);
  });

  it('재인증에 실패하면 창을 그대로 두고 알린다. 다시 눌러 이어 갈 수 있다', async () => {
    const passkey = stubPasskey();
    passkey.get.mockRejectedValueOnce(new DOMException('denied', 'NotAllowedError'));
    const backend = reauthBackend();
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    fireEvent.click(screen.getByRole('button', { name: 'Save' }));
    const dialog = await screen.findByRole('dialog', { name: '본인 확인이 필요합니다' });
    fireEvent.click(within(dialog).getByRole('button', { name: '패스키로 인증' }));
    expect((await within(dialog).findByRole('alert')).textContent).toContain('인증하지 못했습니다');
    fireEvent.click(within(dialog).getByRole('button', { name: '패스키로 인증' }));

    await waitFor(() => {
      expect(screen.getByTestId('result').textContent).toBe('saved');
    });
  });
});

describe('세션', () => {
  it('toSessionClock: 서버 시각과의 차이만큼 기기 시계로 옮긴다', () => {
    const receivedAt = 1_000_000;

    const clock = toSessionClock(
      session({ lastActivityAt: iso(-MINUTE), reauthValidUntil: iso(2 * MINUTE) }),
      receivedAt,
    );

    expect(clock).toEqual({
      lastActivityAt: receivedAt - MINUTE,
      idleExpiresAt: receivedAt + 15 * MINUTE,
      maxExpiresAt: receivedAt + 8 * 60 * MINUTE,
      idleTimeout: 15 * MINUTE,
      reauthValidUntil: receivedAt + 2 * MINUTE,
    });
  });

  it('서버의 마지막 활동 시각으로 만료 경고를 맞추고, 계속 작업은 keepalive를 부른다', async () => {
    // Given: 서버 기준으로 마지막 활동이 14분 전보다 0.5초 덜 지났다(경고는 만료 1분 전)
    const lastActivityAt = iso(-(14 * MINUTE - 500));
    const backend = createBackend({
      [ME]: () =>
        json(200, me({ session: session({ lastActivityAt, idleExpiresAt: iso(MINUTE + 500) }) })),
      [KEEPALIVE]: () => json(200, session()),
    });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');
    expect(screen.queryByRole('alertdialog')).toBeNull();

    // When: 0.5초 뒤 경고가 뜬다
    const warning = await screen.findByRole(
      'alertdialog',
      { name: '곧 로그아웃됩니다' },
      { timeout: 3000 },
    );
    fireEvent.click(within(warning).getByRole('button', { name: '계속 작업' }));

    // Then: 서버가 준 새 값으로 시계가 돌아가 경고가 닫힌다
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(backend.count(KEEPALIVE)).toBe(1);
  });

  it('최대 유지 시간 10분 전에 알리고, 그 자리에서 다시 로그인하면 이어서 작업한다', async () => {
    // Given: 최대 유지 시간이 9분 남았다
    stubPasskey();
    let loggedInAgain = false;
    const backend = createBackend({
      [ME]: () => json(200, me({ session: session({ maxExpiresAt: iso(9 * MINUTE) }) })),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () => {
        loggedInAgain = true;
        return json(200, me());
      },
      [KEEPALIVE]: () => json(200, session()),
    });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');
    fireEvent.change(screen.getByLabelText('Draft'), { target: { value: 'unsaved text' } });

    // When
    const warning = await screen.findByRole('alertdialog', { name: '곧 로그인 시간이 끝납니다' });
    expect(warning.textContent).toContain('9분 뒤 로그아웃됩니다');
    fireEvent.click(within(warning).getByRole('button', { name: '패스키로 다시 로그인' }));

    // Then: 화면과 입력 내용이 그대로다
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(loggedInAgain).toBe(true);
    expect(screen.getByLabelText<HTMLInputElement>('Draft').value).toBe('unsaved text');
  });

  it('그 자리에서 다시 로그인하면 실패한 조회만 다시 받고, 받아 둔 편집 자료는 그대로 둔다', async () => {
    // Given: 글을 받아 편집하던 중에 서버가 세션을 끝냈고, 그사이 다른 사람이 그 글을 저장했다
    const POST = 'GET /api/admin/notices/1';
    const COMMENTS = 'GET /api/admin/notices/1/comments';
    stubPasskey();
    let loggedIn = true;
    let version = 3;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [LOGIN_OPTIONS]: () => json(200, { publicKey }),
      [LOGIN_VERIFY]: () => {
        loggedIn = true;
        return json(200, me());
      },
      [POST]: () => json(200, { version }),
      [COMMENTS]: () => (loggedIn ? json(200, { count: 5 }) : problem(401, 'unauthenticated')),
    });
    function EditingPage() {
      const [open, setOpen] = useState(false);
      const post = useQuery({
        queryKey: ['notice', 1],
        queryFn: () => currentClient.get<{ version: number }>('/api/admin/notices/1'),
      });
      const comments = useQuery({
        queryKey: ['notice', 1, 'comments'],
        queryFn: () => currentClient.get<{ count: number }>('/api/admin/notices/1/comments'),
        enabled: open,
      });
      return (
        <>
          <PageHeading>Editing</PageHeading>
          <p data-testid="version">{post.data?.version}</p>
          <p data-testid="comments">{comments.data?.count}</p>
          <button
            type="button"
            onClick={() => {
              setOpen(true);
            }}
          >
            Comments
          </button>
        </>
      );
    }
    mountApp(backend.client, '/editing', [
      { path: '/editing', page: EditingPage, title: 'Editing', menu: 'notice' },
    ]);
    await waitFor(() => {
      expect(screen.getByTestId('version').textContent).toBe('3');
    });
    loggedIn = false;
    version = 4;
    fireEvent.click(screen.getByRole('button', { name: 'Comments' }));
    const dialog = await screen.findByRole('alertdialog', { name: '로그아웃되었습니다' });

    // When
    fireEvent.click(within(dialog).getByRole('button', { name: '패스키로 다시 로그인' }));

    // Then: 버전만 최신이 되면 다른 사람이 저장한 내용을 충돌 없이 덮어쓰게 된다
    await waitFor(() => {
      expect(screen.getByTestId('comments').textContent).toBe('5');
    });
    expect(backend.count(COMMENTS)).toBe(2);
    expect(backend.count(POST)).toBe(1);
    expect(screen.getByTestId('version').textContent).toBe('3');
  });

  it('401을 받으면 로그아웃되었다고 알리고 화면의 내용은 그대로 둔다', async () => {
    // Given
    const backend = createBackend({ [ME]: () => json(200, me()) });
    savePasskey = (client) => client.get('/api/admin/notices');
    backend.routes['GET /api/admin/notices'] = () => problem(401, 'unauthenticated');
    mountApp(backend.client, '/notices');
    await heading('Notice admin');
    fireEvent.change(screen.getByLabelText('Draft'), { target: { value: 'unsaved text' } });

    // When
    fireEvent.click(screen.getByRole('button', { name: 'Save' }));

    // Then: 저절로 로그인 화면으로 넘어가지 않는다
    const dialog = await screen.findByRole('alertdialog', { name: '로그아웃되었습니다' });
    expect(within(dialog).getByRole('button', { name: '패스키로 다시 로그인' })).toBeDefined();
    expect(window.location.pathname).toBe(`${BASE}/notices`);
    expect(screen.getByLabelText<HTMLInputElement>('Draft').value).toBe('unsaved text');
    // 뒤 화면을 숨기는 규칙(styles/base.css)이 이 표시에 걸린다. 실제로 보이지 않는지는 E2E가 본다
    expect(dialog.closest('[data-kasl-hides-page]')).not.toBeNull();

    // When: 로그인 화면으로 가기를 고르면
    fireEvent.click(within(dialog).getByRole('button', { name: '로그인 화면으로' }));

    // Then
    expect(await heading('관리자 로그인')).toBeDefined();
  });
});

describe('링크로 설정', () => {
  const setupOptions = {
    account: { username: 'writer', displayName: '김글쓴' },
    publicKey: {
      ...publicKey,
      rp: { id: 'localhost', name: 'localhost' },
      user: { id: 'dXNlcg', name: 'writer', displayName: '김글쓴' },
      pubKeyCredParams: [{ type: 'public-key', alg: -7 }],
    },
  };

  it('토큰을 주소에서 지우고 요청 본문으로만 보낸다', async () => {
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, setupOptions),
    });

    mountApp(backend.client, '/setup#secret-token');

    expect(window.location.hash).toBe('');
    expect(window.location.href).not.toContain('secret-token');
    expect(await screen.findByText('writer')).toBeDefined();
    const sent = backend.calls.find((call) => call.key === SETUP_OPTIONS);
    expect(sent?.body).toEqual({ token: 'secret-token' });
    expect(backend.calls.every((call) => !call.key.includes('secret-token'))).toBe(true);
  });

  it('패스키 이름을 받아 등록하고 복구 코드와 다음 할 일을 보인다', async () => {
    // Given
    const passkey = stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, setupOptions),
      [SETUP_REGISTER]: () => json(200, { recoveryCodes: ['AAAA-BBBB-CCCC', 'DDDD-EEEE-FFFF'] }),
    });
    mountApp(backend.client, '/setup#secret-token');

    // When
    fireEvent.change(await screen.findByLabelText(/패스키 이름/), {
      target: { value: '내 휴대폰' },
    });
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    // Then
    expect(await screen.findByRole('heading', { name: '패스키를 등록했습니다' })).toBeDefined();
    expect(passkey.create).toHaveBeenCalledOnce();
    expect(backend.calls.find((call) => call.key === SETUP_REGISTER)?.body).toEqual({
      token: 'secret-token',
      name: '내 휴대폰',
      credential: credentialJson,
    });
    expect(screen.getByText('AAAA-BBBB-CCCC')).toBeDefined();
    expect(screen.getByRole('region', { name: '복구 코드를 지금 보관하세요' })).toBeDefined();
    expect(screen.getByText(/패스키를 하나 더 등록하세요/)).toBeDefined();
    // 첫 설정이 아니면 관리자 초대를 권하지 않는다. 블루투스 설명은 등록 화면에서 한 번만 했다
    expect(screen.queryByText(/최고관리자를 한 명 더 지정해 주세요/)).toBeNull();
    expect(screen.queryByText(/블루투스/)).toBeNull();
  });

  it('복구 코드를 보관했다고 체크해야 로그인 화면으로 넘어간다', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, setupOptions),
      [SETUP_REGISTER]: () => json(200, { recoveryCodes: ['AAAA-BBBB-CCCC'] }),
    });
    mountApp(backend.client, '/setup#secret-token');
    fireEvent.change(await screen.findByLabelText(/패스키 이름/), {
      target: { value: '내 휴대폰' },
    });
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));
    const done = await screen.findByRole('heading', { name: '패스키를 등록했습니다' });
    // 결과 제목은 그려지는 커밋에서 초점을 받는다. 늦게 돌면 아래에서 옮긴 초점을 빼앗는다
    expect(document.activeElement).toBe(done);

    // When: 체크하기 전에 누르면
    const go = screen.getByRole('button', { name: '로그인 화면으로' });
    expect(go.getAttribute('aria-disabled')).toBe('true');
    fireEvent.click(go);

    // Then: 넘어가지 않고 체크 칸에 이유를 붙여 그리로 초점을 옮긴다
    const check = screen.getByRole('checkbox', { name: '복구 코드를 보관했습니다' });
    expect(window.location.pathname).toBe(`${BASE}/setup`);
    expect(document.activeElement).toBe(check);
    expect(check.getAttribute('aria-invalid')).toBe('true');
    expect(screen.getByText(/복구 코드를 보관한 뒤 이 항목에 체크해 주세요/)).toBeDefined();

    // When: 체크하고 누르면 로그인 화면으로 간다
    fireEvent.click(check);
    expect(go.getAttribute('aria-disabled')).toBeNull();
    fireEvent.click(go);
    expect(await heading('관리자 로그인')).toBeDefined();
  });

  it('등록 화면: 이름과 아이디가 다르면 두 줄, 패스키 안내와 블루투스 설명을 한 번 보인다', async () => {
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, setupOptions),
    });
    mountApp(backend.client, '/setup#secret-token');

    expect(await screen.findByText('이름')).toBeDefined();
    expect(screen.getByText('김글쓴')).toBeDefined();
    expect(screen.getByText('아이디')).toBeDefined();
    expect(screen.getByText(/패스키는 휴대폰이나 보안 키\(유비키 같은/)).toBeDefined();
    expect(screen.getByText(/패스키는 휴대폰에 저장하기를 권합니다/)).toBeDefined();
    expect(screen.getAllByText(/블루투스가 없는 PC에서는/)).toHaveLength(1);
  });

  it('첫 설정: 이름과 아이디가 같으면 한 줄이고, 다 마치면 관리자 초대를 권한다', async () => {
    stubPasskey();
    const first = {
      ...setupOptions,
      account: { username: 'owner', displayName: 'owner' },
      emailRequired: true,
    };
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, first),
      [SETUP_REGISTER]: () => json(200, { recoveryCodes: ['AAAA-BBBB-CCCC'] }),
    });
    mountApp(backend.client, '/setup#secret-token');

    expect(await screen.findByText('계정')).toBeDefined();
    expect(screen.queryByText('이름')).toBeNull();
    expect(screen.getByText(/첫 관리자 계정을 만듭니다/)).toBeDefined();
    expect(screen.getByText(/확인 이메일의 링크를 눌러야 알림이 시작됩니다/)).toBeDefined();

    expect(asksBeforeUnload()).toBe(false);
    fireEvent.change(screen.getByLabelText(/패스키 이름/), { target: { value: '내 휴대폰' } });
    fireEvent.change(screen.getByLabelText(/이메일/, { selector: 'input, textarea' }), {
      target: { value: 'owner@example.org' },
    });
    expect(asksBeforeUnload()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    await screen.findByRole('heading', { name: '패스키를 등록했습니다' });
    expect(asksBeforeUnload()).toBe(false);
    expect(screen.getByText(/최고관리자를 한 명 더 지정해 주세요/)).toBeDefined();
  });

  it('이름이 비어 있으면 보내지 않고 칸 옆에 알린다', async () => {
    const passkey = stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, setupOptions),
    });
    mountApp(backend.client, '/setup#secret-token');

    fireEvent.click(await screen.findByRole('button', { name: '패스키 등록' }));

    expect(await screen.findByText('패스키 이름을 입력해 주세요.')).toBeDefined();
    expect(passkey.create).not.toHaveBeenCalled();
  });

  it('칸을 고치면 그 칸의 오류만 사라진다', async () => {
    stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, { ...setupOptions, emailRequired: true }),
    });
    mountApp(backend.client, '/setup#secret-token');
    fireEvent.click(await screen.findByRole('button', { name: '패스키 등록' }));
    expect(screen.getByText('패스키 이름을 입력해 주세요.')).toBeDefined();
    expect(screen.getByText('이메일 주소를 입력해 주세요.')).toBeDefined();

    // 한도를 넘겨 입력하면 글자 수 안내만 남고 "입력해 주세요"는 맞지 않는 말이라 사라진다
    fireEvent.change(screen.getByLabelText(/패스키 이름/), { target: { value: '가'.repeat(300) } });

    expect(screen.queryByText('패스키 이름을 입력해 주세요.')).toBeNull();
    expect(screen.getByText('이메일 주소를 입력해 주세요.')).toBeDefined();
    fireEvent.change(screen.getByLabelText(/이메일/, { selector: 'input, textarea' }), {
      target: { value: 'o' },
    });
    expect(screen.queryByText('이메일 주소를 입력해 주세요.')).toBeNull();
  });

  it('첫 설정: 이메일 형식이 틀리면 패스키를 만들기 전에 막는다', async () => {
    const passkey = stubPasskey();
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => json(200, { ...setupOptions, emailRequired: true }),
      [SETUP_REGISTER]: () => json(200, { recoveryCodes: ['AAAA-BBBB-CCCC'] }),
    });
    mountApp(backend.client, '/setup#secret-token');
    fireEvent.change(await screen.findByLabelText(/패스키 이름/), {
      target: { value: '내 휴대폰' },
    });
    const email = screen.getByLabelText(/이메일/, { selector: 'input, textarea' });
    fireEvent.change(email, { target: { value: 'owner@' } });

    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    expect(screen.getByText('이메일 주소를 확인해 주세요. 예: name@example.org')).toBeDefined();
    expect(document.activeElement).toBe(email);
    expect(passkey.create).not.toHaveBeenCalled();
    expect(backend.calls.some((call) => call.key === SETUP_REGISTER)).toBe(false);
  });

  it('사용할 수 없는 링크(404)는 사유를 구분하지 않고 안내한다', async () => {
    const backend = createBackend({
      [ME]: () => problem(401, 'unauthenticated'),
      [SETUP_OPTIONS]: () => problem(404, 'not-found'),
    });

    mountApp(backend.client, '/setup#used-token');

    expect(await screen.findByText('사용할 수 없는 링크입니다')).toBeDefined();
    expect(screen.getByText(/만료되었거나 이미 사용되었습니다/)).toBeDefined();
  });

  it('복구 확인 링크의 토큰도 주소에 남기지 않는다', async () => {
    const backend = createBackend({ [ME]: () => problem(401, 'unauthenticated') });

    mountApp(backend.client, '/recovery#confirm-token');

    expect(await heading('복구 코드로 로그인')).toBeDefined();
    expect(window.location.href).not.toContain('confirm-token');
  });

  it('토큰 없이 열면 서버에 묻지 않고 쓸 수 없는 링크로 안내한다', async () => {
    const backend = createBackend({ [ME]: () => problem(401, 'unauthenticated') });

    mountApp(backend.client, '/setup');

    expect(await screen.findByText('사용할 수 없는 링크입니다')).toBeDefined();
    expect(backend.count(SETUP_OPTIONS)).toBe(0);
  });
});
