// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '../src/api/errors.ts';
import { apiKey } from '../src/api/query.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { MEMBER_ME_URL, setMemberHint, useMemberLogout } from '../src/member/index.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import type { PublicRoute } from '../src/routing/routes.ts';
import { useLeaveConfirm } from '../src/site/index.ts';
import { hasMemberHint } from '../src/site/member-hint.ts';
import { KaslNotices } from '../src/site-ui/KaslNotices.tsx';

/* 사이트가 머리글에 둔 로그아웃 버튼(`useMemberLogout`) */

const api = { logout: vi.fn<() => Promise<void>>() };

function Layout() {
  const { logout, busy, error } = useMemberLogout({ api, afterLogout: '/bye' });
  return (
    <>
      <button type="button" aria-disabled={busy ? true : undefined} onClick={logout}>
        로그아웃
      </button>
      {error !== null && <p role="alert">로그아웃하지 못했습니다.</p>}
      <KaslNotices />
      <Outlet />
    </>
  );
}

function Writing() {
  const [text, setText] = useState('');
  useLeaveConfirm(text !== '', '작성한 글이 사라집니다.');
  return (
    <input
      aria-label="글"
      value={text}
      onChange={(event) => {
        setText(event.target.value);
      }}
    />
  );
}

function open() {
  const route = (path: string, page: () => React.JSX.Element): PublicRoute => ({
    path,
    page,
    render: 'prerender',
    title: path,
    description: path,
  });
  const router = createMemoryRouter(
    createPublicRoutes([route('/write', Writing), route('/bye', () => <h1>첫 화면</h1>)], {
      config: defaultSiteConfig,
      siteName: 'KASL',
      layout: Layout,
      notFound: () => <p>없는 주소</p>,
    }),
    { initialEntries: ['/write'] },
  );
  const cache = new QueryClient();
  cache.setQueryData(apiKey(MEMBER_ME_URL), { me: { id: 1 }, receivedAt: 0 });
  render(
    <QueryClientProvider client={cache}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { router, cache };
}

beforeEach(() => {
  api.logout.mockReset();
  api.logout.mockResolvedValue(undefined);
  setMemberHint(true);
});

afterEach(() => {
  cleanup();
  setMemberHint(false);
});

describe('useMemberLogout', () => {
  it('로그인 표시와 내 정보를 지우고, 정한 화면으로 옮기며 결과를 알린다', async () => {
    const { router, cache } = open();
    fireEvent.click(await screen.findByRole('button', { name: '로그아웃' }));

    expect(await screen.findByRole('heading', { name: '첫 화면' })).toBeDefined();
    expect(router.state.location.pathname).toBe('/bye');
    expect(hasMemberHint()).toBe(false);
    expect(cache.getQueryData(apiKey(MEMBER_ME_URL))).toMatchObject({ me: null });
    expect(screen.getAllByText('로그아웃했습니다.').length).toBeGreaterThan(0);
  });

  it('저장하지 않은 입력이 있으면 로그아웃하기 전에 한 번만 묻고, 계속 작성하면 보내지 않는다', async () => {
    open();
    fireEvent.change(await screen.findByLabelText('글'), { target: { value: '쓰던 글' } });
    fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));
    const question = await screen.findByRole('alertdialog');
    expect(question.textContent).toContain('작성한 글이 사라집니다.');
    fireEvent.click(within(question).getByRole('button', { name: '계속 작성' }));
    expect(api.logout).not.toHaveBeenCalled();
    expect(screen.getByLabelText<HTMLInputElement>('글').value).toBe('쓰던 글');

    fireEvent.click(screen.getByRole('button', { name: '로그아웃' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog')).getByRole('button', { name: '나가기' }),
    );
    // 옮길 때 다시 묻지 않는다
    expect(await screen.findByRole('heading', { name: '첫 화면' })).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(api.logout).toHaveBeenCalledTimes(1);
  });

  it('실패하면 로그인한 상태와 화면을 그대로 두고 알리며, 처리 중에는 두 번 보내지 않는다', async () => {
    let fail: (error: unknown) => void = () => undefined;
    api.logout.mockImplementationOnce(
      () =>
        new Promise((_, reject) => {
          fail = reject;
        }),
    );
    const { router } = open();
    const button = await screen.findByRole('button', { name: '로그아웃' });
    fireEvent.click(button);
    fireEvent.click(button);
    expect(api.logout).toHaveBeenCalledTimes(1);
    expect(button.getAttribute('aria-disabled')).toBe('true');
    fail(new ApiError('server', 500, {}));

    expect(await screen.findByRole('alert')).toBeDefined();
    expect(router.state.location.pathname).toBe('/write');
    expect(hasMemberHint()).toBe(true);
    await waitFor(() => {
      expect(button.getAttribute('aria-disabled')).toBeNull();
    });
    // 실패한 뒤에도 쓰던 글을 떠날 때의 확인은 남아 있다
    fireEvent.change(screen.getByLabelText('글'), { target: { value: '쓰던 글' } });
    void router.navigate('/bye');
    expect(await screen.findByRole('alertdialog')).toBeDefined();
  });
});
