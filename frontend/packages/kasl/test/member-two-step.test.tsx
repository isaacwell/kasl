// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Fragment, StrictMode } from 'react';
import { MemoryRouter, Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { LoginPage, type PageContext, pageContext } from '../src/member/auth-pages.tsx';
import { PasskeySection, SocialCallbackPage } from '../src/member/extras.tsx';
import { TwoStepSection } from '../src/member/two-step-section.tsx';
import type { MemberMe } from '../src/member/types.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import type { PublicRoute } from '../src/routing/routes.ts';

/*
 * 2단계 로그인: 로그인 화면(소셜이면 돌아온 화면)의 두 번째 확인과 내 정보의 켜고 끄는 구역. 실제 브라우저의 초점·좁은 화면·axe는
 * 데모 사이트의 E2E(`e2e/public/member-two-step.spec.ts`)가 가짜 서버로 본다.
 */

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  Reflect.deleteProperty(navigator, 'credentials');
});

const LOGIN = 'POST /api/member/auth/login';
const STATUS = 'GET /api/member/auth/two-step';
const SEND = 'POST /api/member/auth/two-step/email-code';
const VERIFY = 'POST /api/member/auth/two-step/email-code/verify';
const LOGOUT = 'POST /api/member/auth/logout';
const HINT = 'me***@example.com';

const required = (methods: string[]) => () => {
  throw new ApiError('forbidden', 403, {
    code: 'two-step-required',
    methods,
    expiresInSeconds: 6000,
  });
};
const failing =
  (status: 400 | 401 | 429, code: string, detail?: string, more: object = {}) =>
  () => {
    throw new ApiError(
      status === 400 ? 'validation' : status === 401 ? 'unauthorized' : 'rate-limited',
      status,
      { code, ...(detail === undefined ? {} : { detail }), ...more },
    );
  };
const sent = () => ({ emailHint: HINT, expiresInSeconds: 600, extensionsLeft: 10 });

const me = (twoStep: MemberMe['twoStep'] = { enabled: false, enabledAt: null }): MemberMe =>
  ({
    id: 1,
    email: 'member@example.com',
    nickname: '회원',
    terms: { agreementRequired: false },
    twoStep,
  }) as unknown as MemberMe;

type Routes = Record<string, (body: unknown) => unknown>;

function stub(routes: Routes) {
  const calls: { key: string; body: unknown }[] = [];
  const call = (key: string, body?: unknown) => {
    calls.push({ key, body });
    return new Promise((resolve) => {
      const route = routes[key];
      if (route === undefined) throw new ApiError('not-found', 404, {});
      resolve(route(body));
    });
  };
  const client = {
    request: (method: string, url: string, body?: unknown) => call(`${method} ${url}`, body),
    get: (url: string) => call(`GET ${url}`),
    post: (url: string, body?: unknown) => call(`POST ${url}`, body),
    use: () => () => undefined,
  } as unknown as ApiClient;
  const count = (key: string) => calls.filter((item) => item.key === key).length;
  return { client, calls, count };
}

function renderAt(path: string, routes: Routes, { strict = true } = {}) {
  const { client, calls, count } = stub({ [STATUS]: () => undefined, ...routes });
  const Blank = () => <p>…</p>;
  const context = pageContext({ loading: Blank, failed: Blank, client });
  const page = (at: string, element: () => React.JSX.Element): PublicRoute => ({
    path: at,
    page: element,
    render: 'prerender',
    title: 't',
    description: 'd',
  });
  const router = createMemoryRouter(
    createPublicRoutes(
      [
        page('/member/me', () => <p>내 정보 화면</p>),
        page('/member/login', () => <LoginPage {...context} />),
        page('/member/social/callback/:provider', () => <SocialCallbackPage {...context} />),
      ],
      { config: defaultSiteConfig, siteName: '사이트', layout: Outlet, notFound: Blank },
    ),
    { initialEntries: [path] },
  );
  const Mode = strict ? StrictMode : Fragment;
  render(
    <Mode>
      <QueryClientProvider
        client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
      >
        <RouterProvider router={router} />
      </QueryClientProvider>
    </Mode>,
  );
  return { calls, count, router };
}

async function login() {
  fireEvent.change(await screen.findByLabelText(/^이메일/), {
    target: { value: 'member@example.com' },
  });
  fireEvent.change(screen.getByLabelText(/^비밀번호 \(/), {
    target: { value: 'Correct-Horse-Battery-1' },
  });
  fireEvent.click(screen.getByRole('button', { name: '로그인' }));
}

async function enterCode(code: string, button: string) {
  fireEvent.change(await screen.findByLabelText(/^인증 코드/), { target: { value: code } });
  fireEvent.click(screen.getByRole('button', { name: button }));
}

describe('로그인의 두 번째 확인', () => {
  // StrictMode는 새로 나타난 단계의 효과를 한 번 더 실행해 초점을 되돌리므로, 실제 배포처럼 StrictMode 없이 그린다
  it('코드 응답이 화면의 다음 렌더보다 먼저 와도 초점은 코드 단계의 제목에 남는다', async () => {
    renderAt(
      '/member/login',
      { [LOGIN]: required(['email-code']), [SEND]: sent },
      { strict: false },
    );
    await login();

    const heading = await screen.findByRole('heading', { name: '이메일 인증 코드 입력' });
    expect(document.activeElement).toBe(heading);
  });

  it('패스키가 없으면 양식 대신 코드 단계를 보이고, 코드를 한 번만 요청하며, 맞으면 로그인된다', async () => {
    const { calls, count, router } = renderAt('/member/login', {
      [LOGIN]: required(['email-code']),
      [SEND]: sent,
      [VERIFY]: () => me(),
    });
    await login();

    expect(await screen.findByRole('heading', { level: 1, name: '한 번 더 확인' })).toBeDefined();
    const heading = await screen.findByRole('heading', { name: '이메일 인증 코드 입력' });
    await waitFor(() => {
      expect(document.activeElement).toBe(heading);
    });
    expect(screen.queryByLabelText(/^비밀번호 \(/)).toBeNull();
    expect(screen.getByText(new RegExp(HINT.replaceAll('*', '\\*')))).toBeDefined();
    expect(count(SEND)).toBe(1);

    await enterCode('123456', '확인하고 로그인');
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/member/me');
    });
    expect(calls.at(-1)).toEqual({ key: VERIFY, body: { code: '123456' } });
    expect(count(SEND)).toBe(1);
  });

  it('등록한 패스키가 있고 브라우저가 지원하면 방법을 선택하고, 코드는 선택해야 요청한다', async () => {
    vi.stubGlobal('PublicKeyCredential', vi.fn());
    const answer = { id: 'k', rawId: 'k', type: 'public-key', response: {} };
    Object.defineProperty(navigator, 'credentials', {
      configurable: true,
      value: { get: () => Promise.resolve({ toJSON: () => answer }) },
    });
    const { calls, count, router } = renderAt('/member/login', {
      [LOGIN]: required(['passkey', 'email-code']),
      [SEND]: sent,
      'POST /api/member/auth/two-step/passkey/options': () => ({ publicKey: { challenge: 'YQ' } }),
      'POST /api/member/auth/two-step/passkey/verify': () => me(),
    });
    await login();

    expect(await screen.findByRole('button', { name: '패스키로 확인' })).toBeDefined();
    const title = screen.getByRole('heading', { level: 1, name: '한 번 더 확인' });
    await waitFor(() => {
      expect(document.activeElement).toBe(title);
    });
    expect(count(SEND)).toBe(0);
    fireEvent.click(screen.getByRole('button', { name: '이메일로 인증 코드 받기' }));
    expect(await screen.findByLabelText(/^인증 코드/)).toBeDefined();
    expect(count(SEND)).toBe(1);
    // 코드를 받은 뒤에도 패스키로 바꿔 확인할 수 있다
    fireEvent.click(screen.getByRole('button', { name: '패스키로 확인' }));
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/member/me');
    });
    expect(calls.at(-1)?.key).toBe('POST /api/member/auth/two-step/passkey/verify');
  });

  it('등록한 패스키가 있어도 브라우저가 지원하지 않으면 코드를 바로 요청한다', async () => {
    const { count } = renderAt('/member/login', {
      [LOGIN]: required(['passkey', 'email-code']),
      [SEND]: sent,
    });
    await login();

    expect(await screen.findByLabelText(/^인증 코드/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '패스키로 확인' })).toBeNull();
    expect(count(SEND)).toBe(1);
  });

  it('새로 고친 화면은 기다리던 확인을 이어 가고, 이미 보낸 코드가 있으면 다시 요청하지 않는다', async () => {
    const { count } = renderAt('/member/login', {
      [STATUS]: () => ({
        firstStep: 'social',
        methods: ['email-code'],
        expiresInSeconds: 5000,
        emailCode: { emailHint: HINT, expiresInSeconds: 240, extensionsLeft: 3 },
      }),
      [SEND]: sent,
    });

    expect(await screen.findByLabelText(/^인증 코드/)).toBeDefined();
    expect(screen.getByText(/소셜 계정은 확인했습니다/)).toBeDefined();
    // 남은 시간과 연장 수는 이미 보낸 코드의 것이다
    expect(document.querySelector('[data-kasl-member-code-time]')?.textContent).toMatch(
      /4분.*3번/s,
    );
    expect(count(SEND)).toBe(0);
  });

  it('틀린 코드는 입력란 옆의 오류로 남은 횟수를 알리고 이 화면에 머문다', async () => {
    renderAt('/member/login', {
      [LOGIN]: required(['email-code']),
      [SEND]: sent,
      [VERIFY]: failing(
        400,
        'code-invalid',
        '인증 코드가 맞지 않습니다. 4번 더 입력할 수 있습니다.',
        {
          attemptsLeft: 4,
        },
      ),
    });
    await login();
    await enterCode('000000', '확인하고 로그인');

    const input = await screen.findByLabelText(/^인증 코드/);
    await waitFor(() => {
      expect(input.getAttribute('aria-invalid')).toBe('true');
    });
    expect(screen.getByText(/4번 더 입력할 수 있습니다/)).toBeDefined();
  });

  it.each(['two-step-locked', 'two-step-expired'])(
    '%s이면 양식으로 돌아가 까닭을 알리고 비밀번호를 비운다',
    async (code) => {
      renderAt('/member/login', {
        [LOGIN]: required(['email-code']),
        [SEND]: sent,
        [VERIFY]: failing(401, code, '다시 로그인해 주세요.'),
      });
      await login();
      await enterCode('000000', '확인하고 로그인');

      const alert = await screen.findByText('다시 로그인해 주세요.');
      expect(alert.closest('[role="alert"]')).not.toBeNull();
      expect(screen.getByLabelText<HTMLInputElement>(/^비밀번호 \(/).value).toBe('');
      expect(screen.queryByLabelText(/^인증 코드/)).toBeNull();
    },
  );

  it('두 번째 확인 뒤에 정지된 계정이면 로그인 화면의 안내로 알린다', async () => {
    renderAt('/member/login', {
      [LOGIN]: required(['email-code']),
      [SEND]: sent,
      [VERIFY]: () => {
        throw new ApiError('forbidden', 403, {
          code: 'member-not-active',
          memberStatus: 'SUSPENDED',
          selfServiceAvailable: true,
        });
      },
    });
    await login();
    await enterCode('123456', '확인하고 로그인');

    expect(await screen.findByText(/^이용이 정지된 계정입니다\./)).toBeDefined();
    expect(
      screen.getByRole('button', { name: '내가 작성한 글·댓글 삭제, 회원 탈퇴' }),
    ).toBeDefined();
  });

  it('[처음부터 다시 로그인]은 서버의 표를 지우고 비밀번호를 비운 양식으로 돌아간다', async () => {
    const { count } = renderAt('/member/login', {
      [LOGIN]: required(['email-code']),
      [SEND]: sent,
      [LOGOUT]: () => undefined,
    });
    await login();
    // 코드를 보내는 동안에는 버튼을 눌러도 받지 않으므로 코드 단계가 나온 뒤에 누른다
    await screen.findByLabelText(/^인증 코드/);
    fireEvent.click(screen.getByRole('button', { name: '처음부터 다시 로그인' }));

    const password = await screen.findByLabelText<HTMLInputElement>(/^비밀번호 \(/);
    expect(password.value).toBe('');
    expect(count(LOGOUT)).toBe(1);
  });

  it('메일을 보낼 수 있는 수를 넘었으면 그렇다고 알리고 다시 받을 버튼을 보인다', async () => {
    const { count } = renderAt('/member/login', {
      [LOGIN]: required(['email-code']),
      [SEND]: failing(429, 'rate-limited'),
    });
    await login();

    expect(await screen.findByText(/이메일 수를 넘어 인증 코드를 보내지 못했습니다/)).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '이메일로 인증 코드 받기' }));
    await waitFor(() => {
      expect(count(SEND)).toBe(2);
    });
  });

  it('소셜 로그인에서 돌아온 화면도 두 번째 확인을 거쳐 로그인한다', async () => {
    const { router } = renderAt('/member/social/callback/fake?code=c&state=s', {
      'POST /api/member/auth/social/fake/callback': required(['email-code']),
      [SEND]: sent,
      [VERIFY]: () => me(),
    });

    expect(await screen.findByText(/소셜 계정은 확인했습니다/)).toBeDefined();
    await enterCode('123456', '확인하고 로그인');
    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/member/me');
    });
  });
});

describe('내 정보의 2단계 로그인', () => {
  function renderSection(routes: Routes, twoStep?: MemberMe['twoStep']) {
    const { client, calls } = stub(routes);
    const Blank = () => <p>…</p>;
    const context = pageContext({ loading: Blank, failed: Blank, client });
    const saved = vi.fn();
    render(
      <QueryClientProvider client={new QueryClient()}>
        <TwoStepSection {...context} me={me(twoStep)} saved={saved} />
      </QueryClientProvider>,
    );
    return { calls, saved };
  }
  const requestCode = (open: string) => {
    fireEvent.click(screen.getByRole('button', { name: open }));
    fireEvent.change(screen.getByLabelText(/^현재 비밀번호/), { target: { value: 'my-password' } });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
  };

  it('소셜 로그인을 켠 사이트에서만 소셜 계정으로 로그인하는 경우를 말한다', async () => {
    const PROVIDERS = 'GET /api/member/auth/social/providers';
    renderSection({ [PROVIDERS]: () => [], 'GET /api/member/me/passkeys': () => [] });
    expect(
      await screen.findByText(/2단계 로그인을 활성화하면 비밀번호로 로그인하는 경우/),
    ).toBeDefined();
    expect(screen.queryByText(/소셜/)).toBeNull();
    cleanup();

    renderSection({ [PROVIDERS]: () => ['google'], 'GET /api/member/me/passkeys': () => [] });
    expect(
      await screen.findByText(/2단계 로그인을 활성화하면 비밀번호나 소셜 계정으로 로그인하는 경우/),
    ).toBeDefined();
  });

  it('켜기 전에 막지 못하는 경우와 켠 뒤의 일을 접지 않고 보이고, 비밀번호와 코드를 확인해 켠다', async () => {
    const updated = me({ enabled: true, enabledAt: '2026-12-25T00:00:00Z' });
    const { calls, saved } = renderSection({
      'POST /api/member/me/two-step/code': () => undefined,
      'POST /api/member/me/two-step/confirm': () => updated,
    });

    expect(screen.getByText('상태: 사용 안 함')).toBeDefined();
    expect(screen.getByText(/차단하지 못하는 경우가 있습니다/)).toBeDefined();
    expect(screen.getByText(/모든 기기에서 로그아웃되고/)).toBeDefined();
    requestCode('2단계 로그인 활성화');
    await enterCode('123456', '2단계 로그인 활성화');

    await waitFor(() => {
      expect(saved).toHaveBeenCalledWith(
        updated,
        '2단계 로그인을 활성화했습니다. 다른 기기는 모두 로그아웃되었습니다.',
      );
    });
    expect(calls.filter((call) => call.key.startsWith('POST'))).toEqual([
      {
        key: 'POST /api/member/me/two-step/code',
        body: { currentPassword: 'my-password', action: 'TWO_STEP_ENABLE' },
      },
      { key: 'POST /api/member/me/two-step/confirm', body: { code: '123456', enabled: true } },
    ]);
  });

  it('켜기 전에 등록된 패스키의 수와 이름, 등록일을 보이고 회원이 등록하지 않은 것을 삭제하라고 알린다', async () => {
    renderSection({
      'GET /api/member/me/passkeys': () => [
        {
          id: 7,
          name: '거실 태블릿',
          createdAt: '2026-12-01T00:00:00Z',
          lastUsedAt: null,
          synced: false,
        },
      ],
    });

    expect(await screen.findByText(/지금 등록된 패스키가 1개 있습니다/)).toBeDefined();
    expect(screen.getByText(/회원님이 등록하지 않은 패스키가 있으면/)).toBeDefined();
    expect(screen.getByText('거실 태블릿 (2026. 12. 1. 등록)')).toBeDefined();
  });

  it('사용 중이면 켠 날을 보이고, 같은 확인을 거쳐 끈다', async () => {
    const { calls } = renderSection(
      {
        'POST /api/member/me/two-step/code': () => undefined,
        'POST /api/member/me/two-step/confirm': () => me(),
      },
      { enabled: true, enabledAt: '2026-12-20T03:00:00Z' },
    );

    expect(screen.getByText(/^상태: 사용 중\(.*2026.*부터\)$/)).toBeDefined();
    requestCode('2단계 로그인 비활성화');
    await enterCode('123456', '2단계 로그인 비활성화');

    await waitFor(() => {
      expect(calls.at(-1)?.body).toEqual({ code: '123456', enabled: false });
    });
  });

  it('코드를 다시 받으려면 비밀번호 단계로 돌아가 비밀번호부터 다시 입력한다', async () => {
    renderSection({ 'POST /api/member/me/two-step/code': () => undefined });
    requestCode('2단계 로그인 활성화');
    fireEvent.click(await screen.findByRole('button', { name: '코드 다시 받기' }));

    const password = await screen.findByLabelText<HTMLInputElement>(/^현재 비밀번호/);
    expect(password.value).toBe('');
    expect(document.activeElement).toBe(password);
  });
});

/** 패스키 창이 바로 답하는 브라우저 */
function stubPasskeys(create: () => Promise<unknown>) {
  vi.stubGlobal('PublicKeyCredential', vi.fn());
  const signed = { id: 'k', rawId: 'k', type: 'public-key', response: {} };
  Object.defineProperty(navigator, 'credentials', {
    configurable: true,
    value: { get: () => Promise.resolve({ toJSON: () => signed }), create },
  });
  return signed;
}

const ON: MemberMe['twoStep'] = { enabled: true, enabledAt: '2026-12-20T03:00:00Z' };
const PASSKEYS = 'GET /api/member/me/passkeys';
const CHECK_CODE = 'POST /api/member/me/two-step/code';
const CHECK_PASSKEY = 'POST /api/member/me/two-step/passkey/options';
const REGISTER_OPTIONS = 'POST /api/member/me/passkeys/options';
const REGISTER = 'POST /api/member/me/passkeys';
const publicKey = {
  publicKey: {
    challenge: 'YQ',
    rp: { name: 'r' },
    user: { id: 'YQ', name: 'n', displayName: 'n' },
    pubKeyCredParams: [],
  },
};
const registeredPasskey = {
  id: 1,
  name: '집 노트북',
  createdAt: '2026-12-20T03:00:00Z',
  lastUsedAt: null,
  synced: false,
};

function renderWith(routes: Routes, element: (context: PageContext) => React.JSX.Element) {
  const { client, calls } = stub(routes);
  const Blank = () => <p>…</p>;
  const context = pageContext({ loading: Blank, failed: Blank, client });
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <MemoryRouter>{element(context)}</MemoryRouter>
    </QueryClientProvider>,
  );
  return calls;
}
const sentTo = (calls: { key: string; body: unknown }[], key: string) =>
  calls.filter((call) => call.key === key).map((call) => call.body);

describe('2단계 로그인을 켠 회원이 로그인 수단을 바꾸기 전의 확인', () => {
  it('등록한 패스키가 있으면 2단계 로그인을 끌 때 이메일 대신 패스키로 확인할 수 있다', async () => {
    const signed = stubPasskeys(vi.fn());
    const saved = vi.fn();
    const calls = renderWith(
      {
        [PASSKEYS]: () => [registeredPasskey],
        [CHECK_PASSKEY]: () => publicKey,
        'POST /api/member/me/two-step/confirm': () => me(),
      },
      (context) => <TwoStepSection {...context} me={me(ON)} saved={saved} />,
    );

    fireEvent.click(screen.getByRole('button', { name: '2단계 로그인 비활성화' }));
    fireEvent.change(screen.getByLabelText(/^현재 비밀번호/), { target: { value: 'my-password' } });
    expect(await screen.findByRole('button', { name: '이메일로 인증 코드 받기' })).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '패스키로 확인' }));

    await waitFor(() => {
      expect(saved).toHaveBeenCalled();
    });
    expect(sentTo(calls, CHECK_PASSKEY)).toEqual([
      { currentPassword: 'my-password', action: 'TWO_STEP_DISABLE' },
    ]);
    expect(sentTo(calls, 'POST /api/member/me/two-step/confirm')).toEqual([
      { credential: signed, enabled: false },
    ]);
  });

  it('패스키 등록은 이메일의 코드를 확인한 뒤에 하고, 패스키 창을 닫으면 확인을 다시 하지 않고 이어 간다', async () => {
    const created = { id: 'n', rawId: 'n', type: 'public-key', response: {} };
    const create = vi
      .fn()
      .mockRejectedValueOnce(new DOMException('closed', 'NotAllowedError'))
      .mockResolvedValueOnce({ toJSON: () => created });
    stubPasskeys(create);
    const notify = vi.fn();
    const calls = renderWith(
      {
        [PASSKEYS]: () => [],
        [CHECK_CODE]: () => undefined,
        [REGISTER_OPTIONS]: () => publicKey,
        [REGISTER]: () => [registeredPasskey],
      },
      (context) => <PasskeySection {...context} me={me(ON)} notify={notify} />,
    );

    // 이메일도 패스키도 없는 회원이 할 일을 펼치지 않아도 보인다
    expect(
      screen.getByText(/운영자가 회원 본인인지 확인하고 2단계 로그인을 비활성화하면/),
    ).toBeDefined();
    fireEvent.click(await screen.findByRole('button', { name: '패스키 추가' }));
    fireEvent.change(screen.getByLabelText(/^패스키 이름/), { target: { value: '집 노트북' } });
    fireEvent.change(screen.getByLabelText(/^현재 비밀번호/), { target: { value: 'my-password' } });
    fireEvent.click(screen.getByRole('button', { name: '인증 코드 받기' }));
    await enterCode('123456', '확인하고 계속');

    const heading = await screen.findByRole('heading', { name: /이제 패스키를 등록해 주세요/ });
    expect(document.activeElement).toBe(heading);
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));
    await waitFor(() => {
      expect(create).toHaveBeenCalledTimes(1);
    });
    await screen.findByText(
      (_, element) => element?.getAttribute('role') === 'alert' && element.textContent !== '',
    );
    fireEvent.click(screen.getByRole('button', { name: '패스키 등록' }));

    await waitFor(() => {
      expect(notify).toHaveBeenCalledWith(
        '패스키를 등록했습니다. 다음부터 패스키로 로그인할 수 있습니다.',
      );
    });
    expect(sentTo(calls, CHECK_CODE)).toEqual([
      { currentPassword: 'my-password', action: 'PASSKEY_REGISTER' },
    ]);
    // 코드를 확인할 때 비밀번호를 다시 보내지 않는다
    expect(sentTo(calls, REGISTER_OPTIONS)).toEqual([{ code: '123456' }]);
    expect(sentTo(calls, REGISTER)).toEqual([{ credential: created, name: '집 노트북' }]);
  });
});
