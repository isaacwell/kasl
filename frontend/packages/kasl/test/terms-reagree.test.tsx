// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { type ApiClient, api, createApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import type { CommentPage, MyCommentPage } from '../src/comment/api.ts';
import { Comments, MyComments } from '../src/comment/index.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { createMemberApi } from '../src/member/api.ts';
import { LoginPage, pageContext } from '../src/member/auth-pages.tsx';
import { MePage } from '../src/member/MePage.tsx';
import { MemberSession, useMember } from '../src/member/MemberSession.tsx';
import { MemberTermsBanner } from '../src/member/TermsBanner.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import type { PublicRoute } from '../src/routing/routes.ts';
import { setMemberHint } from '../src/site/member-hint.ts';
import { setMemberTermsUnagreed } from '../src/site/member-terms.ts';

/*
 * 회원에게 불리한 약관 변경의 재동의: 머리글 아래의 띠, 내 정보의 동의 구역, 로그인한 뒤 갈 곳, 동의하기 전의 댓글.
 * 실제 화면의 초점 이동·좁은 화면·axe는 데모 사이트의 E2E(`e2e/public/terms-reagree.spec.ts`)가 본다.
 */

afterEach(() => {
  cleanup();
  setMemberTermsUnagreed(false);
  setMemberHint(false);
});

const REQUIRED = () =>
  new ApiError('forbidden', 403, {
    code: 'terms-agreement-required',
    detail: '변경된 이용약관에 동의한 뒤에 이용할 수 있습니다.',
  });

function me(currentVersion: number, agreedVersion: number) {
  return {
    id: 7,
    email: 'member@example.com',
    nickname: '회원',
    version: 0,
    locale: 'ko',
    status: 'ACTIVE',
    createdAt: '2026-11-28T00:00:00Z',
    lastLoginAt: '2026-11-28T00:00:00Z',
    consents: [],
    terms: {
      currentVersion,
      currentEffectiveFrom: '2026-12-20T00:00:00Z',
      agreedVersion,
      agreedAt: '2026-12-01T00:00:00Z',
      agreementRequired: agreedVersion < currentVersion,
      previousAgreements: [],
      upcomingAdverse: null,
    },
    twoStep: { enabled: false, enabledAt: null },
    policy: { agreedVersion: '1', currentVersion: '1', reconsentRequired: false },
    session: {
      now: '2026-11-28T00:00:00Z',
      idleExpiresAt: '2026-11-28T01:00:00Z',
      maxExpiresAt: '2026-11-29T00:00:00Z',
      keepLogin: false,
    },
    extensions: {},
    child: null,
  };
}

const SIGNUP_OPTIONS = {
  signupMode: 'OPEN',
  under14: 'BLOCK',
  passwordMinLength: 15,
  passwordMaxLength: 128,
  consents: [],
  policyVersion: '1',
  keepLoginDays: 30,
  keepLoginEnabled: false,
  extensions: [],
};

function stubClient(routes: Record<string, (body: unknown) => unknown>) {
  const calls: { key: string; body: unknown }[] = [];
  const call = (method: string) => (url: string, body?: unknown) => {
    calls.push({ key: `${method} ${url}`, body });
    const route = routes[`${method} ${url}`];
    if (route === undefined) return Promise.reject(new ApiError('not-found', 404, {}));
    return new Promise((resolve) => {
      resolve(route(body));
    });
  };
  const client = {
    request: (method: string, url: string, body?: unknown) => call(method)(url, body),
    get: call('GET'),
    post: call('POST'),
    put: call('PUT'),
    patch: call('PATCH'),
    delete: call('DELETE'),
    download: () => Promise.reject(new Error('부르지 않는 요청')),
    use: () => () => undefined,
  } as unknown as ApiClient;
  return { client, calls };
}

const Blank = () => <p>…</p>;
const context = (client: ApiClient) => pageContext({ loading: Blank, failed: Blank, client });

function renderRoutes(pages: Record<string, () => React.JSX.Element>, path: string) {
  const routes: PublicRoute[] = Object.entries(pages).map(([to, page]) => ({
    path: to,
    page,
    render: 'prerender',
    title: 't',
    description: 'd',
  }));
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config: defaultSiteConfig,
      siteName: 'KASL',
      layout: Outlet,
      notFound: Blank,
    }),
    { initialEntries: [path] },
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

const agreeButton = () => screen.findByRole('button', { name: '변경된 이용약관에 동의합니다' });

describe('내 정보의 재동의 구역', () => {
  it('다시 동의한 회원에게 전에 동의한 버전과 미성년자의 취소 방법을 알리고, 다시 동의한 적이 없으면 알리지 않는다', async () => {
    const show = (terms: object) => {
      const base = me(2, 2);
      const { client } = stubClient({
        'GET /api/member/me': () => ({ ...base, terms: { ...base.terms, ...terms } }),
        'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      });
      renderRoutes({ '/member/me': () => <MePage {...context(client)} /> }, '/member/me');
    };
    show({ previousAgreements: [{ version: 1, agreedAt: '2026-10-01T00:00:00Z' }] });
    expect(await screen.findByText(/전에 동의한 약관: 버전 1\([^,]+\)$/)).toBeDefined();
    expect(screen.getByText(/본인이나 보호자가 그 동의를 취소할 수 있습니다/)).toBeDefined();
    expect(screen.queryByText(/그 뒤에 한 재동의도 함께 취소됩니다/)).toBeNull();
    cleanup();
    show({
      previousAgreements: [
        { version: 2, agreedAt: '2026-11-01T00:00:00Z' },
        { version: 1, agreedAt: '2026-10-01T00:00:00Z' },
      ],
    });
    expect(await screen.findByText(/전에 동의한 약관: 버전 2\(.+\), 버전 1\(.+\)$/)).toBeDefined();
    expect(screen.getByText(/그 뒤에 한 재동의도 함께 취소됩니다/)).toBeDefined();
    cleanup();
    show({});
    await screen.findByRole('heading', { level: 1, name: '내 정보' });
    expect(screen.queryByText(/그 동의를 취소할 수 있습니다/)).toBeNull();
  });

  it('바뀐 약관과 전에 동의한 약관을 새 창으로 열고, 화면이 보인 버전으로 동의를 보낸다', async () => {
    const { client, calls } = stubClient({
      'GET /api/member/me': () => me(3, 1),
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/me/terms-agreement': () => me(3, 3),
    });
    renderRoutes({ '/': () => <MePage {...context(client)} /> }, '/');

    const button = await agreeButton();
    expect(
      screen.getByRole('link', { name: /^변경된 이용약관\(버전 3\) 보기/ }).getAttribute('href'),
    ).toBe('/terms/3');
    expect(
      screen
        .getByRole('link', { name: /^전에 동의한 이용약관\(버전 1\) 보기/ })
        .getAttribute('href'),
    ).toBe('/terms/1');
    fireEvent.click(button);

    const done = await screen.findByText('이용약관(버전 3)에 동의했습니다.', { selector: 'p' });
    expect(calls.find((call) => call.key.startsWith('POST'))?.body).toEqual({ version: 3 });
    expect(screen.queryByRole('heading', { name: '이용약관이 변경되었습니다' })).toBeNull();
    // 누른 버튼은 사라졌다: 결과를 적은 줄이 초점을 받는다
    await waitFor(() => {
      expect(document.activeElement).toBe(done);
    });
  });

  it('누른 순간 새 버전이 시행됐으면(409 terms-changed) 동의로 치지 않고 바뀐 버전으로 다시 묻는다', async () => {
    let current = 2;
    const { client, calls } = stubClient({
      'GET /api/member/me': () => me(current, 1),
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/me/terms-agreement': (body) => {
        if ((body as { version: number }).version !== current) {
          throw new ApiError('conflict', 409, { code: 'terms-changed' });
        }
        return me(current, current);
      },
    });
    renderRoutes({ '/': () => <MePage {...context(client)} /> }, '/');
    const button = await agreeButton();
    button.focus();
    current = 3;
    fireEvent.click(button);

    expect(
      await screen.findByText(
        '동의하기 전에 이용약관이 다시 변경되었습니다. 버전 3을 확인하고 다시 동의해 주세요.',
      ),
    ).toBeDefined();
    expect(screen.getByRole('link', { name: /^변경된 이용약관\(버전 3\) 보기/ })).toBeDefined();
    expect(document.activeElement).toBe(button);
    fireEvent.click(button);
    await screen.findByText('이용약관(버전 3)에 동의했습니다.', { selector: 'p' });
    expect(calls.filter((call) => call.key.startsWith('POST')).map((call) => call.body)).toEqual([
      { version: 2 },
      { version: 3 },
    ]);
  });

  it('다시 동의할 것이 없으면 구역이 없다', async () => {
    const { client } = stubClient({
      'GET /api/member/me': () => me(2, 2),
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    renderRoutes({ '/': () => <MePage {...context(client)} /> }, '/');
    await screen.findByRole('heading', { name: '기본 정보' });
    expect(screen.queryByRole('button', { name: '변경된 이용약관에 동의합니다' })).toBeNull();
    expect(screen.queryByRole('link', { name: '시행 예정인 약관 보기' })).toBeNull();
  });

  it('불리한 변경이 시행 예정이면 시행일과 새 약관의 링크를 미리 알린다', async () => {
    const base = me(1, 1);
    const upcomingAdverse = { version: 2, effectiveFrom: '2027-01-19T15:00:00Z' };
    const { client } = stubClient({
      'GET /api/member/me': () => ({ ...base, terms: { ...base.terms, upcomingAdverse } }),
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
    });
    renderRoutes({ '/': () => <MePage {...context(client)} /> }, '/');
    expect(
      await screen.findByText(
        /^2027\. 1\. 20\.부터 새 이용약관\(버전 2\)이 시행됩니다\. 회원에게 불리한 변경이 있어/,
      ),
    ).toBeDefined();
    // 구역이 모두 준비될 때까지는 화면이 가려져 있다
    const link = await screen.findByRole('link', { name: '시행 예정인 약관 보기 (새 창)' });
    expect(link.getAttribute('href')).toBe('/terms/2');
    expect(link.getAttribute('target')).toBe('_blank');
  });
});

describe('머리글 아래의 띠', () => {
  const banner = () => screen.queryByRole('region', { name: '변경된 이용약관 안내' });
  const Banner = ({ client }: { client: ApiClient }) => {
    useMember(createMemberApi(client));
    return <MemberTermsBanner classNames={{}} />;
  };

  it('동의해야 하는 회원에게 내 정보로 가는 링크와 함께 보이고, 내 정보에서는 보이지 않는다', async () => {
    setMemberHint(true);
    const { client } = stubClient({ 'GET /api/member/me': () => me(2, 1) });
    const Page = () => <Banner client={client} />;
    const router = renderRoutes({ '/': Page, '/member/me': Page }, '/');

    const link = await screen.findByRole('link', { name: '변경된 약관 확인하고 동의하기' });
    expect(link.getAttribute('href')).toBe('/member/me');
    await act(() => router.navigate('/member/me'));
    expect(banner()).toBeNull();
  });

  it('로그인하지 않은 방문자에게는 보이지 않는다', () => {
    setMemberTermsUnagreed(true);
    renderRoutes({ '/': () => <MemberTermsBanner classNames={{}} /> }, '/');
    expect(banner()).toBeNull();
  });

  it('쓰는 사이 약관이 시행돼 요청이 403 terms-agreement-required로 막히면 바로 나타난다', () => {
    setMemberHint(true);
    stubClient({ 'GET /api/member/me': () => me(2, 1) });
    let handlers: Parameters<ApiClient['use']>[0] = {};
    const use = vi.spyOn(api, 'use').mockImplementation((given) => {
      handlers = given;
      return () => undefined;
    });
    renderRoutes({ '/': () => <MemberTermsBanner classNames={{}} /> }, '/');
    expect(banner()).toBeNull();
    act(() => handlers.onTermsAgreementRequired?.(REQUIRED()));
    expect(banner()).not.toBeNull();
    use.mockRestore();
  });
});

describe('API 클라이언트', () => {
  it('403 terms-agreement-required를 받으면 등록한 처리기를 부르고 오류는 그대로 던진다', async () => {
    const client = createApiClient({
      fetch: () =>
        Promise.resolve(
          new Response(JSON.stringify({ status: 403, code: 'terms-agreement-required' }), {
            status: 403,
            headers: { 'Content-Type': 'application/problem+json' },
          }),
        ),
    });
    const onTermsAgreementRequired = vi.fn();
    client.use({ onTermsAgreementRequired });
    await expect(client.get('/api/member/comments')).rejects.toMatchObject({
      code: 'terms-agreement-required',
    });
    expect(onTermsAgreementRequired).toHaveBeenCalledTimes(1);
  });
});

describe('로그인한 뒤 갈 곳', () => {
  const login = async (agreedVersion: number) => {
    const { client } = stubClient({
      'GET /api/member/auth/signup-options': () => SIGNUP_OPTIONS,
      'POST /api/member/auth/login': () => me(2, agreedVersion),
    });
    const router = renderRoutes(
      {
        '/member/login': () => <LoginPage {...context(client)} />,
        '/member/me': Blank,
        '/member-posts': Blank,
      },
      '/member/login?next=%2Fmember-posts',
    );
    fireEvent.change(screen.getByLabelText(/^이메일/), {
      target: { value: 'member@example.com' },
    });
    fireEvent.change(screen.getByLabelText(/^비밀번호 \(/), {
      target: { value: 'Correct-Horse-Battery-1' },
    });
    fireEvent.click(screen.getByRole('button', { name: '로그인' }));
    await waitFor(() => {
      expect(router.state.location.pathname).not.toBe('/member/login');
    });
    return router.state.location.pathname;
  };

  it('다시 동의해야 하면 보던 화면 대신 내 정보로 간다', async () => {
    expect(await login(1)).toBe('/member/me');
  });

  it('동의한 회원은 보던 화면으로 돌아간다', async () => {
    expect(await login(2)).toBe('/member-posts');
  });
});

describe('동의하기 전의 댓글', () => {
  const TERMS_NEXT =
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 새 창에서 변경된 이용약관에 동의한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.';
  const page = (audience: 'BOTH' | 'MEMBERS', membersAvailable: boolean): CommentPage => ({
    items: [],
    page: 1,
    pageCount: 1,
    total: 0,
    notice: null,
    viewerId: membersAvailable ? 1 : null,
    policy: {
      audience,
      closed: false,
      closedMode: 'OPEN',
      guestReview: 'IMMEDIATE',
      memberReview: 'IMMEDIATE',
      illegalFilmingNotice: false,
      ipHashDays: 7,
      maxLength: 1000,
      membersAvailable,
      guestPasswordMinLength: 15,
      guestPasswordMaxLength: 128,
      guestPrivacyPolicyPending: false,
      guestTermsPending: false,
    },
  });
  const renderComments = (audience: 'BOTH' | 'MEMBERS', membersOnlyTypes: string[]) => {
    const calls: string[] = [];
    const client = {
      ...stubClient({}).client,
      get: (url: string) => {
        calls.push(url);
        if (url.startsWith('/api/public/comments/targets')) {
          return Promise.resolve({ membersOnlyTypes });
        }
        if (url.startsWith('/api/member/')) return Promise.reject(REQUIRED());
        return Promise.resolve(page(audience, false));
      },
    } as unknown as ApiClient;
    renderRoutes({ '/': () => <Comments target={{ type: 'post', id: 7 }} client={client} /> }, '/');
    return calls;
  };

  it('공개된 글에서는 회원 영역이 막히면 비회원과 같은 목록을 보이고, 비회원의 양식 대신 동의하는 자리로 안내한다', async () => {
    setMemberHint(true);
    const calls = renderComments('BOTH', []);
    expect(
      await screen.findByText(/변경된 이용약관에 동의하면 회원으로 댓글을 작성할 수 있습니다\./),
    ).toBeDefined();
    expect(
      screen.getByRole('link', { name: '변경된 약관 확인하고 동의하기' }).getAttribute('href'),
    ).toBe('/member/me');
    expect(screen.queryByLabelText(/^닉네임/)).toBeNull();
    expect(calls.some((url) => url.startsWith('/api/public/comments?'))).toBe(true);
  });

  it('회원만 댓글을 쓰는 글에서는 로그인이 아니라 동의하는 자리로 안내한다', async () => {
    setMemberHint(true);
    renderComments('MEMBERS', []);
    const link = await screen.findByRole('link', { name: '변경된 약관 확인하고 동의하기' });
    expect(link.getAttribute('href')).toBe('/member/me');
    expect(screen.queryByRole('link', { name: '로그인' })).toBeNull();
  });

  it('회원만 보는 글의 댓글은 댓글 대신 동의하는 자리로 안내한다', async () => {
    setMemberHint(true);
    renderComments('MEMBERS', ['post']);
    expect(
      await screen.findByText(/변경된 이용약관에 동의하면 댓글을 보고 작성할 수 있습니다/),
    ).toBeDefined();
  });

  it('회원으로 댓글을 쓰는 사이 약관이 시행돼도 쓰던 글이 남는다', async () => {
    setMemberHint(true);
    const client = {
      ...stubClient({}).client,
      get: (url: string) =>
        Promise.resolve(
          url.startsWith('/api/public/comments/targets')
            ? { membersOnlyTypes: [] }
            : url.includes('/pending')
              ? []
              : page('MEMBERS', true),
        ),
      post: () => Promise.reject(REQUIRED()),
    } as unknown as ApiClient;
    renderRoutes({ '/': () => <Comments target={{ type: 'post', id: 7 }} client={client} /> }, '/');
    const box = await screen.findByRole<HTMLTextAreaElement>('textbox');
    fireEvent.change(box, { target: { value: '쓰던 댓글' } });
    fireEvent.click(screen.getByRole('button', { name: /등록/ }));
    // 거절된 자리에서 새 창으로 동의하고 돌아와 다시 등록하라고 알린다
    const refused = await screen.findByText(
      /^로그인한 회원이 변경된 이용약관에 아직 동의하지 않아 댓글을 등록하지 못했습니다\./,
    );
    expect(refused.closest('[role="alert"]')).not.toBeNull();
    expect(refused.textContent).toContain(TERMS_NEXT);
    const link = within(refused).getByRole('link', { name: /^변경된 약관 확인하고 동의하기/ });
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.getAttribute('href')).toBe('/member/me');
    expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('쓰던 댓글');
    // 동의하면 안내를 거두고 같은 칸에서 이어서 등록한다
    act(() => {
      setMemberTermsUnagreed(false);
    });
    expect(screen.queryByText(/동의하지 않아 댓글을 등록하지 못했습니다/)).toBeNull();
    expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('쓰던 댓글');
    expect(screen.getByRole('button', { name: /등록/ }).getAttribute('aria-disabled')).toBeNull();
  });

  /** 로그인이 끝난 뒤 새 창에서 로그인했더니 바뀐 약관에 동의해야 하는 화면. `server`로 서버의 상태를 바꾼다 */
  const signedOutThenHeld = async (
    membersOnly: boolean,
    {
      kind = '새 댓글',
      next = 1,
      meFails = false,
    }: { kind?: '새 댓글' | '답글' | '수정'; next?: number; meFails?: boolean } = {},
  ) => {
    setMemberHint(true);
    const server: {
      viewer: number | null;
      agreed: boolean;
      meFails: boolean;
      held?: Promise<void>;
    } = { viewer: 1, agreed: true, meFails: false };
    const list = (viewer: number | null) => ({
      ...page('BOTH', viewer !== null),
      items: kind === '새 댓글' ? [] : [comment(viewer)],
      total: kind === '새 댓글' ? 0 : 1,
      viewerId: viewer,
    });
    const posts: unknown[] = [];
    const meCalls = vi.fn();
    const client = {
      ...stubClient({}).client,
      get: async (url: string) => {
        if (url.startsWith('/api/public/comments/targets')) {
          return { membersOnlyTypes: membersOnly ? ['post'] : [] };
        }
        if (url.includes('form-token')) return { token: 't' };
        if (url.startsWith('/api/public/')) return list(null);
        if (server.viewer === null) throw new ApiError('unauthorized', 401, {});
        if (url === '/api/member/me') {
          meCalls();
          if (server.meFails) throw new ApiError('server', 500, {});
          return { ...me(2, server.agreed ? 2 : 1), id: server.viewer };
        }
        if (!server.agreed) throw REQUIRED();
        await server.held;
        return url.includes('/pending') ? [] : list(server.viewer);
      },
      post: (_url: string, body: unknown) => {
        posts.push(body);
        return Promise.reject(new ApiError('server', 500, {}));
      },
    } as unknown as ApiClient;
    const Page = () => (
      <>
        <MemberTermsBanner classNames={{}} />
        <Comments target={{ type: 'post', id: 7 }} client={client} />
        <MemberSession client={client} />
      </>
    );
    renderRoutes({ '/': Page }, '/');
    await waitFor(() => {
      expect(meCalls).toHaveBeenCalled();
    });
    await screen.findByRole('textbox');
    if (kind !== '새 댓글') {
      fireEvent.click(
        await screen.findByRole('button', {
          name: kind === '답글' ? '첫째회원의 댓글에 답글' : '첫째회원의 댓글 수정',
        }),
      );
    }
    const box = screen.getAllByRole<HTMLTextAreaElement>('textbox')[0] as HTMLTextAreaElement;
    fireEvent.change(box, { target: { value: '쓰던 댓글' } });
    server.viewer = null;
    act(() => {
      setMemberHint(false);
    });
    await screen.findByText(
      /로그인이 끝났습니다|로그인이 끝나 수정한|회원만 볼 수 있는 댓글입니다/,
    );
    server.viewer = next;
    server.agreed = false;
    server.meFails = meFails;
    act(() => {
      setMemberHint(true);
    });
    await waitFor(() => {
      expect(screen.queryByRole('region', { name: '변경된 이용약관 안내' })).not.toBeNull();
    });
    return { server, box, posts, meCalls };
  };
  const blocked = () => document.querySelector<HTMLElement>('[data-kasl-comment-blocked]');
  const concealed = () => document.querySelector('[data-kasl-comment-concealed]');
  const shown = (box: HTMLElement) => box.isConnected && box.closest('[hidden]') === null;
  const comment = (viewer: number | null) => ({
    id: 1,
    parentId: null,
    author: { kind: 'MEMBER' as const, name: '첫째회원' },
    body: '등록한 댓글',
    createdAt: '2026-12-01T01:00:00Z',
    edited: false,
    version: 0,
    mine: viewer === null ? null : viewer === 1,
    replies: [],
    state: 'PUBLISHED' as const,
    blockBasis: null,
    exposureHidden: null,
    replyNotice: null,
  });
  const comeBack = () => {
    act(() => {
      window.dispatchEvent(new Event('focus'));
    });
  };

  it.each([
    ['공개된 글', false],
    ['회원만 보는 글', true],
  ])(
    '새 창에서 동의하고 돌아오면 바로 띠가 사라지고 쓰던 댓글을 등록할 수 있다: %s',
    async (_name, membersOnly) => {
      const { server, box, posts, meCalls } = await signedOutThenHeld(membersOnly);
      await waitFor(() => {
        expect(blocked()?.textContent).toContain(TERMS_NEXT);
      });
      await waitFor(() => {
        expect(concealed()).toBeNull();
      });
      expect(shown(box)).toBe(true);
      const alert = blocked() as HTMLElement;
      expect(alert.textContent).not.toContain('복사해 주세요');
      expect(
        within(alert)
          .getByRole('link', { name: /^변경된 약관 확인하고 동의하기/ })
          .getAttribute('target'),
      ).toBe('_blank');

      // 동의하지 않고 돌아오면 막힌 채다
      const before = meCalls.mock.calls.length;
      comeBack();
      await waitFor(() => {
        expect(meCalls).toHaveBeenCalledTimes(before + 1);
      });
      expect(blocked()?.textContent).toContain(TERMS_NEXT);

      let release: () => void = () => undefined;
      server.held = new Promise((resolve) => {
        release = resolve;
      });
      server.agreed = true;
      comeBack();
      await waitFor(() => {
        expect(screen.queryByRole('region', { name: '변경된 이용약관 안내' })).toBeNull();
      });
      // 회원의 목록을 받는 동안에도 로그인이 끝났다거나 비회원으로 등록하라고 하지 않는다
      expect(blocked()).not.toBeNull();
      expect(document.querySelector('[data-kasl-comment-signed-out]')).toBeNull();
      release();
      await waitFor(() => {
        expect(blocked()).toBeNull();
      });
      expect(box.isConnected).toBe(true);
      expect(box.value).toBe('쓰던 댓글');
      fireEvent.submit(box.closest('form') as HTMLFormElement);
      await waitFor(() => {
        expect(posts).toHaveLength(1);
      });
      expect(posts[0]).toMatchObject({ body: '쓰던 댓글', writerId: 1 });

      // 동의한 뒤에는 돌아올 때마다 내 정보를 묻지 않는다
      const settled = meCalls.mock.calls.length;
      comeBack();
      expect(meCalls).toHaveBeenCalledTimes(settled);
    },
  );

  it.each([
    ['새 댓글', false],
    ['새 댓글', true],
    ['답글', false],
    ['수정', false],
  ] as const)(
    '다른 회원이 로그인했으면 그 회원이 약관에 동의하기 전이라도 앞 회원이 쓰던 글을 지우고 알린다: %s (회원만 보는 글: %s)',
    async (kind, membersOnly) => {
      const { box, posts } = await signedOutThenHeld(membersOnly, { kind, next: 2 });
      await screen.findByText(/^다른 회원이 로그인하여, 앞서 로그인한 회원이/);
      expect(box.isConnected).toBe(false);
      expect(document.body.textContent).not.toContain('쓰던 댓글');
      expect(screen.queryAllByRole('textbox')).toEqual([]);
      expect(posts).toEqual([]);
    },
  );

  it.each(['새 댓글', '답글', '수정'] as const)(
    '누구인지 확인하지 못한 동안에는 쓰던 글을 지우지 않고 가리며, 같은 회원이면 다시 보인다: %s',
    async (kind) => {
      const { server, box } = await signedOutThenHeld(false, { kind, meFails: true });
      await waitFor(() => {
        expect(concealed()?.textContent).toContain('작성한 회원에게만 표시됩니다');
      });
      expect(box.isConnected).toBe(true);
      expect(shown(box)).toBe(false);

      server.meFails = false;
      comeBack();
      await waitFor(() => {
        expect(concealed()).toBeNull();
      });
      expect(shown(box)).toBe(true);
      expect(box.value).toBe('쓰던 댓글');
      const alert = within(box.closest('form') as HTMLElement).getByRole('alert');
      expect(alert.textContent).toContain('새 창에서 변경된 이용약관에 동의한 뒤');
      expect(document.querySelector('[data-kasl-comment-signed-out]')).toBeNull();
    },
  );

  it('누구인지 확인하지 못한 동안 가린 글은 다른 회원으로 확인되면 지운다', async () => {
    const { server, box } = await signedOutThenHeld(false, { next: 2, meFails: true });
    await waitFor(() => {
      expect(concealed()).not.toBeNull();
    });
    expect(shown(box)).toBe(false);
    server.meFails = false;
    comeBack();
    await screen.findByText(/^다른 회원이 로그인하여, 앞서 로그인한 회원이/);
    expect(box.isConnected).toBe(false);
    expect(concealed()).toBeNull();
  });

  it('댓글 수정이 약관 때문에 거절되면 고친 글을 남기고 새 창에서 동의하고 돌아와 저장하라고 한다', async () => {
    setMemberHint(true);
    const client = {
      ...stubClient({}).client,
      get: (url: string) =>
        Promise.resolve(
          url.startsWith('/api/public/comments/targets')
            ? { membersOnlyTypes: [] }
            : url.includes('/pending')
              ? []
              : { ...page('MEMBERS', true), items: [comment(1)], total: 1 },
        ),
      put: () => Promise.reject(REQUIRED()),
    } as unknown as ApiClient;
    renderRoutes({ '/': () => <Comments target={{ type: 'post', id: 7 }} client={client} /> }, '/');
    fireEvent.click(await screen.findByRole('button', { name: '첫째회원의 댓글 수정' }));
    const box = screen.getAllByRole<HTMLTextAreaElement>('textbox')[0] as HTMLTextAreaElement;
    fireEvent.change(box, { target: { value: '고친 댓글' } });
    const form = box.closest('form') as HTMLFormElement;
    fireEvent.submit(form);
    await waitFor(() => {
      expect(within(form).getByRole('alert').textContent).toContain(
        '동의하지 않아 수정한 내용을 저장할 수 없습니다.',
      );
    });
    const alert = within(form).getByRole('alert');
    expect(alert.textContent).toContain('이 화면으로 돌아와 [수정 내용 저장]을 눌러 주세요.');
    const link = within(alert).getByRole('link', { name: /^변경된 약관 확인하고 동의하기/ });
    expect(link.getAttribute('target')).toBe('_blank');
    expect(box.value).toBe('고친 댓글');
    act(() => {
      setMemberTermsUnagreed(false);
    });
    expect(within(form).getByRole('alert').textContent).toBe('');
    expect(box.value).toBe('고친 댓글');
  });

  it('동의하고 돌아온 회원이 쓰던 회원과 다르면 앞 회원의 글을 지우고 등록하지 않는다', async () => {
    const { server, box, posts } = await signedOutThenHeld(false);
    server.viewer = 2;
    server.agreed = true;
    comeBack();
    await screen.findByText(/^다른 회원이 로그인하여, 앞서 로그인한 회원이/);
    expect(box.isConnected).toBe(false);
    expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('');
    expect(posts).toEqual([]);
  });

  it('내가 작성한 댓글은 목록과 [삭제]만 있고 [수정]은 없다', async () => {
    const mine: MyCommentPage = {
      total: 1,
      page: 1,
      pageCount: 1,
      maxLength: 1000,
      items: [
        {
          id: 1,
          body: '내 댓글',
          createdAt: '2026-12-01T01:00:00Z',
          edited: false,
          version: 0,
          reply: false,
          state: 'HIDDEN',
          blockBasis: null,
          target: null,
          exposureHidden: { found: [], authorEditedAt: null },
        },
      ],
    };
    const { client } = stubClient({ 'GET /api/member/comments/mine': () => mine });
    renderRoutes({ '/': () => <MyComments client={client} /> }, '/');
    await screen.findByText('내 댓글');
    // 동의한 회원에게는 가린 댓글을 고치는 버튼이 있다
    expect(screen.getByRole('button', { name: /수정/ })).toBeDefined();
    act(() => {
      setMemberTermsUnagreed(true);
    });
    expect(screen.queryByRole('button', { name: /수정/ })).toBeNull();
    expect(screen.getByRole('button', { name: /삭제/ })).toBeDefined();
    expect(
      screen.getByText(
        '변경된 약관에 동의하기 전에도 내가 작성한 글과 댓글을 확인하고 삭제할 수 있습니다.',
      ),
    ).toBeDefined();
  });
});
