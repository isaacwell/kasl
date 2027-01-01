// @vitest-environment jsdom
import { QueryClient, QueryClientProvider, focusManager } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import { useQuery } from '@tanstack/react-query';
import { useReloadLatest } from '../src/admin/index.ts';
import type { PublicFormView } from '../src/api/index.ts';
import { SiteForm } from '../src/site-ui/SiteForm.tsx';
import type { ApiClient } from '../src/api/client.ts';
import { ApiError } from '../src/api/errors.ts';
import { BoardPostEditPage } from '../src/board/admin/BoardPostEditPage.tsx';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { MePage } from '../src/member/MePage.tsx';
import { pageContext } from '../src/member/auth-pages.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { ME, createBackend, heading, json, me, mountApp, problem } from './admin-fixtures.tsx';
import { unmountAll } from './mounted.ts';

/*
 * 창으로 돌아오면 조회를 뒤에서 다시 받는다. 그때 실패해도 쓰던 폼과 입력한 내용이 남는지, 이제 볼 수 없는 내용이면 바꾸는지를
 * 화면 종류마다 하나씩 본다. 화면마다의 조건은 `isLoadFailed` 하나이고 빠진 화면은 screen-consistency가 잡는다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko'] },
};

/** 다른 탭에 다녀온다 */
function comeBack(): void {
  act(() => {
    focusManager.setFocused(false);
    focusManager.setFocused(true);
  });
}

beforeEach(() => {
  document.head.querySelectorAll('meta').forEach((meta) => {
    meta.remove();
  });
});

afterEach(() => {
  focusManager.setFocused(undefined);
  cleanup();
  unmountAll();
});

describe('내 정보', () => {
  const member = {
    id: 1,
    email: 'a@example.com',
    nickname: '회원',
    locale: 'ko',
    status: 'ACTIVE',
    version: 3,
    createdAt: '2026-11-28T00:00:00Z',
    lastLoginAt: '2026-11-28T00:00:00Z',
    consents: [],
    terms: {
      currentVersion: 1,
      currentEffectiveFrom: '2026-01-01T00:00:00Z',
      agreedVersion: 1,
      agreedAt: '2026-12-01T00:00:00Z',
      agreementRequired: false,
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

  function open() {
    let answer: () => Promise<unknown> = () => Promise.resolve(member);
    let calls = 0;
    const never = () => Promise.reject(new ApiError('not-found', 404, {}));
    const client = {
      request: never,
      get: (url: string) => {
        if (url !== '/api/member/me') return never();
        calls += 1;
        return answer();
      },
      post: never,
      put: never,
      patch: never,
      delete: never,
      download: never,
      use: () => () => undefined,
    } as unknown as ApiClient;
    const context = pageContext({
      loading: () => <p>불러오는 중</p>,
      failed: () => <p>불러오지 못함</p>,
      client,
    });
    const Page = () => <MePage {...context} />;
    const router = createMemoryRouter(
      createPublicRoutes(
        [{ path: '/', page: Page, render: 'prerender', title: 't', description: 'd' }],
        { config, siteName: 'KASL', layout: Outlet, notFound: Page },
      ),
      { initialEntries: ['/'] },
    );
    // 다시 받는 간격(60초)을 기다리지 않고 바로 낡게 한다
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    return {
      refetch: async (next: () => Promise<unknown>) => {
        answer = next;
        const before = calls;
        await act(async () => {
          await queryClient.invalidateQueries();
        });
        expect(calls).toBeGreaterThan(before);
      },
    };
  }

  it('닉네임을 고치는 중에 다시 받기가 실패해도 폼과 입력한 내용이 남는다', async () => {
    const page = open();
    const input = await screen.findByLabelText<HTMLInputElement>(/^닉네임/);
    fireEvent.change(input, { target: { value: '새 닉네임' } });

    await page.refetch(() => Promise.reject(new ApiError('server', 500, {})));

    expect(screen.getByLabelText(/^닉네임/)).toBe(input);
    expect(input.value).toBe('새 닉네임');
  });

  it('볼 수 없다고 답하면(403) 오류 안내로 바뀐다', async () => {
    const page = open();
    await screen.findByLabelText(/^닉네임/);

    await page.refetch(() => Promise.reject(new ApiError('forbidden', 403, {})));

    await waitFor(() => {
      expect(screen.queryByLabelText(/^닉네임/)).toBeNull();
    });
    expect(screen.getByText('불러오지 못함')).toBeDefined();
  });
});

describe('공개 폼', () => {
  it('쓰는 중에 폼 정의를 다시 받지 못해도 폼과 입력한 내용이 남는다', async () => {
    const definition: PublicFormView = {
      key: 'contact',
      label: '문의하기',
      fields: [
        {
          name: 'message',
          type: 'MULTILINE',
          label: '문의 내용',
          required: true,
          maxLength: 2000,
          options: [],
          help: null,
          min: null,
          max: null,
        },
      ],
      purpose: '문의 확인',
      retention: '1년',
      personalItems: [],
      collectionConsentRequired: false,
      transfer: null,
      policyVersion: null,
      alternativeContact: null,
      policyUrl: '/privacy',
      replyable: false,
      privacyPolicyPending: false,
    };
    let failing = false;
    let calls = 0;
    vi.stubGlobal('fetch', () => {
      calls += 1;
      return Promise.resolve(failing ? problem(500, 'internal') : json(200, definition));
    });
    onTestFinished(() => {
      vi.unstubAllGlobals();
    });
    const Page = () => <SiteForm formKey="contact" />;
    const router = createMemoryRouter(
      createPublicRoutes(
        [{ path: '/', page: Page, render: 'prerender', title: 't', description: 'd' }],
        { config, siteName: 'KASL', layout: Outlet, notFound: Page },
      ),
      { initialEntries: ['/'] },
    );
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    const input = await screen.findByLabelText<HTMLTextAreaElement>(/^문의 내용/);
    fireEvent.change(input, { target: { value: '쓰던 문의' } });
    failing = true;
    const before = calls;
    await act(async () => {
      await queryClient.invalidateQueries();
    });
    expect(calls).toBeGreaterThan(before);

    expect(screen.getByLabelText(/^문의 내용/)).toBe(input);
    expect(input.value).toBe('쓰던 문의');
  });
});

describe('관리자 화면', () => {
  const CHOICES = 'GET /api/admin/board-posts/boards';

  const openPost = async (respond: () => Response) => {
    let failing = false;
    const backend = createBackend({
      [ME]: () => json(200, me({ permissions: ['board:VIEW', 'board:CREATE'] })),
      [CHOICES]: () =>
        failing
          ? respond()
          : json(200, [{ id: 1, slug: 'free', name: '자유 게시판', open: true, categories: [] }]),
    });
    mountApp(backend.client, '/board-posts/new', {
      routes: [
        {
          path: '/board-posts/new',
          page: () => <BoardPostEditPage locales={['ko']} />,
          title: '새 글',
        },
      ],
    });
    await heading('새 글');
    const input = await screen.findByLabelText<HTMLInputElement>(/^제목( \(필수\))?$/);
    fireEvent.change(input, { target: { value: '쓰던 제목' } });
    failing = true;
    comeBack();
    await waitFor(() => {
      expect(backend.count(CHOICES)).toBe(2);
    });
    // 실패가 화면에 닿을 때까지 기다린다
    await act(() => new Promise((resolve) => setTimeout(resolve, 20)));
    return input;
  };

  it('게시글을 쓰는 중에 게시판 선택지를 다시 받지 못해도 폼과 쓴 글이 남는다', async () => {
    const input = await openPost(() => problem(500, 'internal'));

    expect(screen.getByLabelText(/^제목( \(필수\))?$/)).toBe(input);
    expect(input.value).toBe('쓰던 제목');
  });

  it('세션이 끝나 다시 받지 못해도(401) 쓴 글이 남는다: 그 자리에서 다시 로그인하고 이어서 쓴다', async () => {
    const input = await openPost(() => problem(401, 'unauthenticated'));

    expect(await screen.findByText('로그아웃되었습니다')).toBeDefined();
    expect(input.isConnected).toBe(true);
    expect(input.value).toBe('쓰던 제목');
  });

  it('[최신 내용 다시 불러오기]가 실패하면 폼을 새로 만들지 않고 까닭을 알리고, 받으면 새로 만든다', async () => {
    let answer = () => Promise.resolve('처음');
    function Edit() {
      const reloadLatest = useReloadLatest();
      const [reloads, setReloads] = useState(0);
      const query = useQuery({ queryKey: ['견본'], queryFn: () => answer(), retry: false });
      if (query.data === undefined) return null;
      return (
        <>
          <h1>견본 수정</h1>
          <input key={reloads} aria-label="본문" defaultValue={query.data} />
          <button
            type="button"
            onClick={() => {
              reloadLatest(query, () => {
                setReloads((count) => count + 1);
              });
            }}
          >
            최신 내용 다시 불러오기
          </button>
        </>
      );
    }
    const backend = createBackend({ [ME]: () => json(200, me()) });
    mountApp(backend.client, '/sample', {
      routes: [{ path: '/sample', page: Edit, title: '견본 수정' }],
    });
    await heading('견본 수정');
    const input = screen.getByLabelText<HTMLInputElement>('본문');
    fireEvent.change(input, { target: { value: '쓰던 글' } });

    answer = () => Promise.reject(new ApiError('server', 500, {}));
    fireEvent.click(screen.getByRole('button', { name: '최신 내용 다시 불러오기' }));
    const dialog = await screen.findByRole('alertdialog', { name: '처리하지 못했습니다' });
    expect(input.isConnected).toBe(true);
    expect(input.value).toBe('쓰던 글');
    fireEvent.click(within(dialog).getByRole('button', { name: '닫기' }));

    answer = () => Promise.resolve('다른 관리자가 고친 글');
    fireEvent.click(screen.getByRole('button', { name: '최신 내용 다시 불러오기' }));
    await waitFor(() => {
      expect(screen.getByLabelText<HTMLInputElement>('본문').value).toBe('다른 관리자가 고친 글');
    });
  });
});
