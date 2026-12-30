// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { LoginPage, pageContext } from '../src/member/auth-pages.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import type { PublicRoute } from '../src/routing/routes.ts';

/*
 * 이용이 정지된 회원의 로그인과 그 뒤의 화면(자기 글 삭제·탈퇴). 실제 브라우저의 초점·좁은 화면·axe는 데모 사이트의
 * E2E(`e2e/public/member-suspended.spec.ts`)가 본다.
 */

afterEach(cleanup);

const LOGIN = 'POST /api/member/auth/login';
const CONTENT = 'GET /api/member/auth/suspended/content';
const WITHDRAW = 'POST /api/member/auth/suspended/withdrawal';
const OPEN = '내가 작성한 글·댓글 삭제, 회원 탈퇴';

const inactive =
  (memberStatus: string, more: object = {}) =>
  () => {
    throw new ApiError('forbidden', 403, { code: 'member-not-active', memberStatus, ...more });
  };
const loginAgain = () => {
  throw new ApiError('unauthorized', 401, { code: 'suspended-login-again' });
};
const item = (id: number, summary = `글 ${String(id)}`) => ({
  id,
  summary,
  writtenAt: '2026-12-01T00:00:00Z',
});
const group = (items: ReturnType<typeof item>[], page = 1, hasNext = false) => ({
  groups: [{ handler: 'member-post', name: '게시판 글', items, page, hasNext }],
});

type Routes = Record<string, (body: unknown) => unknown>;

function renderLogin(routes: Routes) {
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
    delete: (url: string) => call(`DELETE ${url}`),
    use: () => () => undefined,
  } as unknown as ApiClient;
  const Blank = () => <p>…</p>;
  const context = pageContext({ loading: Blank, failed: Blank, client });
  const page = (path: string, element: () => React.JSX.Element): PublicRoute => ({
    path,
    page: element,
    render: 'prerender',
    title: 't',
    description: 'd',
  });
  const router = createMemoryRouter(
    createPublicRoutes(
      [page('/', () => <p>첫 화면</p>), page('/member/login', () => <LoginPage {...context} />)],
      { config: defaultSiteConfig, siteName: '사이트', layout: Outlet, notFound: Blank },
    ),
    { initialEntries: ['/member/login'] },
  );
  render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { calls, router };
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

async function openScreen(routes: Routes) {
  const rendered = renderLogin({
    [LOGIN]: inactive('SUSPENDED', { selfServiceAvailable: true }),
    ...routes,
  });
  await login();
  fireEvent.click(await screen.findByRole('button', { name: OPEN }));
  await screen.findByRole('heading', { level: 1, name: '이용이 정지된 계정' });
  return rendered;
}

const confirmDialog = async (name: string) =>
  within(await screen.findByRole('alertdialog')).getByRole('button', { name });

describe('정지된 회원의 로그인', () => {
  it('할 수 있는 일이 있으면 그 까닭과 화면을 여는 버튼을 보인다', async () => {
    renderLogin({ [LOGIN]: inactive('SUSPENDED', { selfServiceAvailable: true }) });
    await login();

    expect(await screen.findByText(/^이용이 정지된 계정입니다\./)).toBeTruthy();
    expect(screen.getByText(/정지된 동안에도/)).toBeTruthy();
    expect(screen.getByRole('button', { name: OPEN })).toBeTruthy();
  });

  it('복원 뒤 본인 확인이 필요한 정지면 까닭만 알리고 버튼은 없다', async () => {
    renderLogin({ [LOGIN]: inactive('SUSPENDED', { identityCheck: true }) });
    await login();

    expect(await screen.findByText(/^장애를 복구하는 과정에서/)).toBeTruthy();
    expect(screen.queryByText(/^이용이 정지된 계정입니다\./)).toBeNull();
    expect(screen.queryByRole('button', { name: OPEN })).toBeNull();
  });

  it('승인 대기처럼 정지가 아닌 상태에는 버튼이 없다', async () => {
    renderLogin({ [LOGIN]: inactive('APPROVAL_PENDING', { selfServiceAvailable: true }) });
    await login();

    await screen.findByText(/승인/);
    expect(screen.queryByRole('button', { name: OPEN })).toBeNull();
  });
});

describe('정지된 회원의 화면', () => {
  it('열면 제목으로 초점이 가고, 조치된 글은 내용 대신 그렇다고 적는다', async () => {
    await openScreen({ [CONTENT]: () => group([item(1), item(2, '')]) });

    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { level: 1 }));
    });
    expect(await screen.findByRole('button', { name: '글 1 삭제' })).toBeTruthy();
    expect(screen.getByText('숨김 처리되어 있어 내용을 보여 드리지 않는 게시물')).toBeTruthy();
  });

  it('확인한 뒤에만 지우고, 지운 다음 목록의 제목으로 초점을 옮긴다', async () => {
    const { calls } = await openScreen({
      [CONTENT]: () => group([item(1), item(2)]),
      'DELETE /api/member/auth/suspended/content/member-post/1': () => undefined,
      'GET /api/member/auth/suspended/content?handler=member-post&page=1': () => group([item(2)]),
    });
    fireEvent.click(await screen.findByRole('button', { name: '글 1 삭제' }));
    const button = await confirmDialog('삭제');
    expect(calls.some((call) => call.key.startsWith('DELETE'))).toBe(false);
    fireEvent.click(button);

    await waitFor(() => {
      expect(screen.queryByText('글 1')).toBeNull();
    });
    expect(screen.getByText('글 2')).toBeTruthy();
    await waitFor(() => {
      expect(document.activeElement).toBe(screen.getByRole('heading', { name: '게시판 글' }));
    });
  });

  it('마지막 글을 지우면 앞쪽을 읽고, 다른 창에서 먼저 지운 글(404)도 지운 것으로 본다', async () => {
    await openScreen({
      [CONTENT]: () => group([item(1)], 1, true),
      'GET /api/member/auth/suspended/content?handler=member-post&page=2': (() => {
        let read = 0;
        return () => {
          read += 1;
          return group(read === 1 ? [item(21)] : [], 2);
        };
      })(),
      'GET /api/member/auth/suspended/content?handler=member-post&page=1': () => group([item(1)]),
    });
    fireEvent.click(await screen.findByRole('button', { name: '다음 페이지' }));
    fireEvent.click(await screen.findByRole('button', { name: '글 21 삭제' }));
    fireEvent.click(await confirmDialog('삭제'));

    expect(await screen.findByText('글 1')).toBeTruthy();
    expect(screen.queryByText('글 21')).toBeNull();
  });

  it('맨 위의 링크가 탈퇴 구역의 제목으로 초점을 옮긴다', async () => {
    await openScreen({ [CONTENT]: () => group([item(1)]) });
    fireEvent.click(await screen.findByRole('link', { name: '회원 탈퇴로 바로 가기' }));
    expect(document.activeElement).toBe(
      screen.getByRole('heading', { level: 2, name: '회원 탈퇴' }),
    );
  });

  it('탈퇴는 글을 남길지 고르고 다시 확인한 뒤에만 보내고, 첫 화면으로 간다', async () => {
    const { calls, router } = await openScreen({
      [CONTENT]: () => ({ groups: [] }),
      [WITHDRAW]: () => undefined,
    });
    expect(await screen.findByText('삭제할 수 있는 글이나 댓글이 없습니다.')).toBeTruthy();
    const submit = screen.getByRole('button', { name: '탈퇴하기' });
    fireEvent.click(submit);
    expect(screen.queryByRole('alertdialog')).toBeNull();
    fireEvent.click(screen.getByRole('radio', { name: /^모두 삭제/ }));
    fireEvent.click(submit);
    const button = await confirmDialog('탈퇴하기');
    expect(calls.some((call) => call.key === WITHDRAW)).toBe(false);
    fireEvent.click(button);

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/');
    });
    expect(calls.find((call) => call.key === WITHDRAW)?.body).toEqual({ contentChoice: 'DELETE' });
  });

  it('시간이 지났으면 다시 로그인하라고 알리고, 로그인 화면으로 돌아가면 비밀번호는 비어 있다', async () => {
    await openScreen({ [CONTENT]: loginAgain });

    expect(await screen.findByText('시간이 지났습니다. 다시 로그인해 주세요.')).toBeTruthy();
    expect(screen.queryByRole('button', { name: '탈퇴하기' })).toBeNull();
    fireEvent.click(screen.getByRole('link', { name: '로그인' }));
    const password = await screen.findByLabelText<HTMLInputElement>(/^비밀번호 \(/);
    expect(password.value).toBe('');
    expect(screen.queryByRole('button', { name: OPEN })).toBeNull();
  });

  it('나가기는 표를 지우려고 로그아웃을 부르고 첫 화면으로 간다', async () => {
    const { calls, router } = await openScreen({
      [CONTENT]: () => ({ groups: [] }),
      'POST /api/member/auth/logout': () => undefined,
    });
    fireEvent.click(screen.getByRole('button', { name: '나가기' }));

    await waitFor(() => {
      expect(router.state.location.pathname).toBe('/');
    });
    expect(calls.some((call) => call.key === 'POST /api/member/auth/logout')).toBe(true);
  });
});
