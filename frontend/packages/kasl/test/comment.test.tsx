// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import type { ReactNode } from 'react';
import commentLinks from './fixtures/comment-links.json';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import type { ApiClient } from '../src/api/client.ts';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { UnsavedInputsProvider, useUnsavedInputs } from '../src/headless/unsaved.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import type { PublicRoute } from '../src/routing/routes.ts';
import { hasMemberHint, setMemberHint } from '../src/site/member-hint.ts';
import { setMemberTermsUnagreed } from '../src/site/member-terms.ts';
import { ApiError } from '../src/api/errors.ts';
import type { CommentPage, CommentReceipt, CommentView } from '../src/comment/api.ts';
import { commentActions, type AdminComment } from '../src/comment/admin/api.ts';
import type { MyComment, MyCommentPage } from '../src/comment/api.ts';
import {
  BodyText,
  CommentNoticeSettings,
  Comments,
  MyComments,
  findLinks,
  splitLinks,
} from '../src/comment/index.ts';

/*
 * 댓글 모듈의 공개 부품. 화면의 흐름(비회원 쓰기·승인·고치기·지우기, 회원 답글·알림 끄기,
 * 신고)은 데모 사이트의 E2E가 본다. 여기서는 규칙과 구조, 초점을 본다.
 */

afterEach(() => {
  cleanup();
  sessionStorage.clear();
});

const linkTable: { text: string; links: string[] }[] = commentLinks;

describe('본문의 링크 (서버 CommentTexts.links와 같은 테스트 표)', () => {
  it.each(linkTable)('$text', ({ text, links }) => {
    expect(findLinks(text)).toEqual(links);
  });

  it('조각을 이으면 원래 글이 된다(글자를 잃거나 바꾸지 않는다)', () => {
    for (const { text } of linkTable) {
      expect(
        splitLinks(text)
          .map((piece) => piece.text)
          .join(''),
      ).toBe(text);
    }
  });
});

describe('BodyText', () => {
  it('링크는 rel="nofollow ugc"로 그리고 HTML은 글자 그대로 둔다', () => {
    const { container } = render(
      <BodyText text={'<script>alert(1)</script> <b>굵게</b> https://example.org/a'} />,
    );
    expect(container.querySelector('script')).toBeNull();
    expect(container.querySelector('b')).toBeNull();
    expect(container.textContent).toContain('<script>alert(1)</script>');
    const link = screen.getByRole('link', { name: 'https://example.org/a' });
    expect(link.getAttribute('href')).toBe('https://example.org/a');
    expect(link.getAttribute('rel')?.split(' ')).toEqual(
      expect.arrayContaining(['nofollow', 'ugc', 'noopener', 'noreferrer']),
    );
  });

  it('javascript: 주소는 링크로 만들지 않는다', () => {
    render(<BodyText text="javascript:alert(1)" />);
    expect(screen.queryByRole('link')).toBeNull();
  });
});

const target = { type: 'board-post', id: 7 };

function view(id: number, extra: Partial<CommentView> = {}): CommentView {
  return {
    id,
    parentId: null,
    author: { kind: 'GUEST', name: `방문자${id}` },
    body: `댓글 ${id}`,
    createdAt: '2026-12-01T01:00:00Z',
    edited: false,
    version: 0,
    mine: null,
    replies: [],
    state: 'PUBLISHED',
    blockBasis: null,
    exposureHidden: null,
    replyNotice: null,
    ...extra,
  };
}

function page(items: CommentView[], extra: Partial<CommentPage['policy']> = {}): CommentPage {
  return {
    items,
    page: 1,
    pageCount: 1,
    total: items.length,
    notice: null,
    viewerId: extra.membersAvailable === true ? 1 : null,
    policy: {
      audience: 'GUESTS',
      closed: false,
      closedMode: 'OPEN',
      guestReview: 'APPROVAL',
      memberReview: 'IMMEDIATE',
      illegalFilmingNotice: true,
      ipHashDays: 7,
      maxLength: 1000,
      membersAvailable: false,
      guestPasswordMinLength: 15,
      guestPasswordMaxLength: 128,
      guestPrivacyPolicyPending: false,
      guestTermsPending: false,
      ...extra,
    },
  };
}

function fakeClient(
  get: ApiClient['get'],
  post: ApiClient['post'] = () => Promise.reject(new Error('x')),
): ApiClient {
  const never = () => Promise.reject(new Error('부르지 않는 요청'));
  return {
    request: never,
    get,
    post,
    put: never,
    patch: never,
    delete: never,
    download: never,
    use: () => () => undefined,
  };
}

/**
 * 백엔드가 알려 주는 댓글 대상의 공개 범위(`GET /api/public/comments/targets`)를 답하는 클라이언트로 감싼다.
 * 그 밖의 요청은 테스트의 클라이언트로 넘긴다.
 */
function withTargets(client: ApiClient, membersOnlyTypes: string[]): ApiClient {
  return {
    ...client,
    get: ((url: string, init?: never) => {
      if (url.startsWith('/api/public/comments/targets')) {
        return Promise.resolve({ membersOnlyTypes });
      }
      return client.get(url, init);
    }) as ApiClient['get'],
  };
}

function renderComments(client: ApiClient, membersOnlyTypes: string[] = [], path = '/') {
  const backend = withTargets(client, membersOnlyTypes);
  const Page = () => <Comments target={target} client={backend} />;
  const routes: PublicRoute[] = [
    { path: '/', page: Page, render: 'prerender', title: 't', description: 'd' },
  ];
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config: defaultSiteConfig,
      siteName: 'KASL',
      layout: Outlet,
      notFound: Page,
    }),
    { initialEntries: [path] },
  );
  const queries = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const rendered = render(
    <QueryClientProvider client={queries}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return { ...rendered, client: queries };
}

/** 댓글을 적고 [댓글 등록]을 눌러 비회원의 대화상자를 연다 */
async function openGuestDialog(body = '글'): Promise<HTMLElement> {
  fireEvent.change(await screen.findByRole('textbox', { name: /^댓글/ }), {
    target: { value: body },
  });
  fireEvent.click(screen.getByRole('button', { name: '댓글 등록' }));
  return screen.findByRole('dialog', { name: '비회원으로 댓글 등록' });
}

/** 열린 대화상자의 닉네임과 비밀번호를 채운다 */
function fillGuest(nickname = '손님'): void {
  fireEvent.change(screen.getByRole('textbox', { name: /^닉네임/ }), {
    target: { value: nickname },
  });
  fireEvent.change(screen.getByLabelText(/^비밀번호 \(/), {
    target: { value: 'guest-password-1234' },
  });
  fireEvent.change(screen.getByLabelText(/^비밀번호 확인/), {
    target: { value: 'guest-password-1234' },
  });
}

describe('Comments', () => {
  it('새 댓글만 막은 글은 목록을 그대로 보이고 폼 자리에 관리자가 막았다는 안내를 보인다', async () => {
    // Given
    const get = vi.fn(() =>
      Promise.resolve(page([view(1)], { closed: true, closedMode: 'NEW_ONLY' })),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    await screen.findByText(
      '관리자가 이 글에 댓글을 작성할 수 없도록 설정했습니다. 이미 달린 댓글은 그대로 볼 수 있습니다.',
    );
    expect(container.querySelector('section[data-kasl-comments] > ol')?.textContent).toContain(
      '댓글 1',
    );
    expect(container.querySelector('form')).toBeNull();
  });

  it('처리방침을 시행하기 전이면 비회원에게 목록은 그대로 보이고 폼 자리에 "준비 중" 안내를 보인다', async () => {
    // Given
    const get = vi.fn(() =>
      Promise.resolve(page([view(1)], { audience: 'GUESTS', guestPrivacyPolicyPending: true })),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    await screen.findByText(
      '비회원 댓글에 적용할 개인정보 처리방침을 준비하고 있어 지금은 비회원 댓글을 받지 않습니다.',
    );
    expect(container.querySelector('section[data-kasl-comments] > ol')?.textContent).toContain(
      '댓글 1',
    );
    expect(container.querySelector('form')).toBeNull();
  });

  it('비회원 댓글이 막혀 있어도 회원 댓글을 받는 글이면 로그인하면 쓸 수 있다고 알린다. 회원이 없거나 비회원만 쓰는 글에는 없다', async () => {
    for (const [patch, shown] of [
      [{ audience: 'BOTH', membersAvailable: true }, true],
      [{ audience: 'BOTH', membersAvailable: false }, false],
      [{ audience: 'GUESTS', membersAvailable: true }, false],
    ] as const) {
      // When
      const view1 = page([view(1)], { ...patch, guestTermsPending: true });
      const { unmount } = renderComments(fakeClient(vi.fn(() => Promise.resolve(view1)) as never));
      await screen.findByText(/지금은 비회원 댓글을 받지 않습니다/);

      // Then
      expect(screen.queryByText('로그인하면 댓글을 작성할 수 있습니다.') !== null).toBe(shown);
      expect(screen.queryByRole('link', { name: '로그인' }) !== null).toBe(shown);
      unmount();
    }
  });

  it('이용약관을 시행하기 전이면 비회원에게 폼 대신 까닭을 보이고, 처리방침도 없으면 처리방침의 안내만 보인다', async () => {
    // Given
    const policy = { audience: 'GUESTS', guestTermsPending: true } as const;

    // When
    const terms = renderComments(
      fakeClient(vi.fn(() => Promise.resolve(page([view(1)], policy))) as never),
    );

    // Then
    await screen.findByText(
      '비회원 댓글에 적용할 이용약관이 아직 없어 지금은 비회원 댓글을 받지 않습니다.',
    );
    expect(terms.container.querySelector('[data-kasl-terms-pending]')).not.toBeNull();
    expect(terms.container.querySelector('form')).toBeNull();
    expect(screen.queryByRole('button', { name: /답글/ })).toBeNull();

    // When
    terms.unmount();
    const both = page([view(1)], { ...policy, guestPrivacyPolicyPending: true });
    const { container } = renderComments(fakeClient(vi.fn(() => Promise.resolve(both)) as never));

    // Then
    await screen.findByText(/^비회원 댓글에 적용할 개인정보 처리방침을 준비하고 있어/);
    expect(container.querySelector('[data-kasl-terms-pending]')).toBeNull();
  });

  it('비회원 댓글을 받지 않는 동안에는 비회원 댓글이 언제 공개되는지 알리지 않는다', async () => {
    const approval = /관리자가 확인한 뒤/;
    const show = (guestTermsPending: boolean) =>
      renderComments(
        fakeClient(
          vi.fn(() =>
            Promise.resolve(
              page([view(1)], { audience: 'GUESTS', guestReview: 'APPROVAL', guestTermsPending }),
            ),
          ) as never,
        ),
      );
    const open = show(false);
    expect(await screen.findByText(approval)).toBeDefined();
    open.unmount();

    show(true);
    await screen.findByText(/지금은 비회원 댓글을 받지 않습니다/);
    expect(screen.queryByText(approval)).toBeNull();
  });

  it('비회원 댓글을 받지 않는 동안에는 회원에게도 비회원 댓글이 언제 공개되는지 알리지 않는다', async () => {
    const show = (guestPrivacyPolicyPending: boolean, memberReview: 'IMMEDIATE' | 'APPROVAL') =>
      renderComments(
        fakeClient(
          vi.fn((url: string) =>
            Promise.resolve(
              url.includes('/pending')
                ? []
                : page([view(1)], {
                    audience: 'BOTH',
                    membersAvailable: true,
                    memberReview,
                    guestPrivacyPolicyPending,
                  }),
            ),
          ) as never,
        ),
        ['board-post'],
      );
    const open = show(false, 'IMMEDIATE');
    expect(await screen.findByText('비회원 댓글은 관리자가 확인한 뒤 공개됩니다.')).toBeDefined();
    open.unmount();

    const held = show(true, 'IMMEDIATE');
    await screen.findByRole('button', { name: '댓글 등록' });
    expect(screen.queryByText(/관리자가 확인한 뒤/)).toBeNull();
    held.unmount();

    // 회원 댓글도 확인을 거치면 회원 댓글의 안내만 남는다
    show(true, 'APPROVAL');
    expect(await screen.findByText('회원 댓글은 관리자가 확인한 뒤 공개됩니다.')).toBeDefined();
  });

  it('비회원의 대화상자에는 처리방침 링크와, 약관의 조치 절차가 적용된다는 안내와 새 창으로 여는 링크가 있다', async () => {
    // Given
    const get = vi.fn(() => Promise.resolve(page([])));

    // When
    renderComments(fakeClient(get as never));
    const dialog = await openGuestDialog();

    // Then: 정보를 받는 대화상자 안에 있다
    const link = within(dialog).getByRole('link', { name: '이용약관 보기 (새 창)' });
    expect(link.getAttribute('href')).toBe('/terms');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(link.closest('p')?.textContent).toContain(
      '비회원이 작성한 댓글에도 이용약관의 신고·조치 절차가 적용됩니다.',
    );
    const privacy = within(dialog).getByRole('link', { name: '개인정보 처리방침 (새 창)' });
    expect(privacy.getAttribute('href')).toBe('/privacy');
    expect(privacy.closest('p')?.textContent).toContain('접속 정보(7일 보관)');
    const request = screen.getByRole('link', {
      name: '개인정보 열람·삭제 요구하기 (새 창)',
      hidden: true,
    });
    expect(request.getAttribute('href')).toBe('/privacy-request');
    expect(request.closest('p')?.textContent).toContain('관리자가 글이나 댓글을 숨겨');
  });

  it('기존 댓글도 숨긴 글은 목록·폼 없이 숨겼다는 안내만 보인다', async () => {
    // Given
    const get = vi.fn(() =>
      Promise.resolve({ ...page([], { closed: true, closedMode: 'HIDE_ALL' }), total: 0 }),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    await screen.findByText(
      '관리자가 이 글의 댓글을 숨기고, 댓글을 작성할 수 없도록 설정했습니다.',
    );
    const section = container.querySelector('section[data-kasl-comments="hidden"]');
    expect(section?.querySelector('ol')).toBeNull();
    expect(container.querySelector('form')).toBeNull();
    // 여기서는 비밀번호로 지울 수 없으므로 비회원에게 삭제를 요구하는 화면을 알린다
    expect(
      screen.getByRole('link', { name: '개인정보 열람·삭제 요구하기' }).getAttribute('href'),
    ).toBe('/privacy-request');
  });

  it('section > h2 + ol > li > article 구조이고 답글은 그 li 안의 ol이다', async () => {
    // Given
    const reply = view(2, { parentId: 1, author: { kind: 'ADMIN', name: null } });
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.startsWith('/api/public/comments/form-token')
          ? { token: 't' }
          : page([view(1, { replies: [reply] })]),
      ),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    const section = await waitFor(() => {
      const found = container.querySelector('section[data-kasl-comments=""]');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });
    const heading = within(section).getByRole('heading', { level: 2 });
    expect(section.getAttribute('aria-labelledby')).toBe(heading.id);
    const outer = section.querySelector(':scope > ol');
    expect(outer).not.toBeNull();
    const first = outer?.querySelector(':scope > li > article');
    expect(first?.textContent).toContain('댓글 1');
    const nested = outer?.querySelector(':scope > li > ol > li > article');
    expect(nested?.textContent).toContain('댓글 2');
    expect(nested?.querySelector('time')?.getAttribute('dateTime')).toBe('2026-12-01T01:00:00Z');
    expect(container.innerHTML).not.toContain('dangerouslySetInnerHTML');
  });

  it('본문이 없는 승인 대기 원 댓글은 자리 문구만 그리고 답글은 그대로 그린다', async () => {
    // Given
    const reply = view(2, { parentId: 1 });
    const root = view(1, {
      state: 'PENDING',
      body: null,
      author: { kind: 'GUEST', name: null },
      replies: [reply],
    });
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([root])),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    const placeholder = await waitFor(() => {
      const found = container.querySelector('#comment-1');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });
    expect(placeholder.tagName).toBe('P');
    expect(placeholder.textContent).toBe('확인 중인 댓글입니다.');
    expect(container.querySelector('#comment-2')?.textContent).toContain('댓글 2');
  });

  it('기관 요청으로 가린 댓글의 자리는 근거와 이의 방법을 알리고, 근거가 없으면 일반 임시조치 문구다', async () => {
    // Given
    const emergency = view(1, {
      state: 'BLOCKED',
      body: null,
      author: { kind: 'GUEST', name: null },
      blockBasis: 'COPYRIGHT_EMERGENCY',
    });
    const election = view(2, {
      state: 'BLOCKED',
      body: null,
      author: { kind: 'GUEST', name: null },
      blockBasis: 'ELECTION',
    });
    const reported = view(3, {
      state: 'BLOCKED',
      body: null,
      author: { kind: 'GUEST', name: null },
    });
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token') ? { token: 't' } : page([emergency, election, reported]),
      ),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    await waitFor(() => {
      expect(container.querySelector('#comment-3')).not.toBeNull();
    });
    expect(container.querySelector('#comment-1')?.textContent).toMatch(
      /긴급차단 명령으로 숨김 처리된 댓글입니다.*차단된 날부터 5일 안에/,
    );
    expect(container.querySelector('#comment-2')?.textContent).toMatch(
      /선거관리위원회의 요청으로 숨김 처리된 댓글입니다.*숨김 처리된 날부터 3일 안에/,
    );
    expect(container.querySelector('#comment-3')?.textContent).toBe(
      '사이트 운영자가 확인하는 동안 숨김 처리된 댓글입니다.',
    );
  });

  describe('늦게 오는 댓글의 자리', () => {
    const rect = (top: number) => ({
      top,
      bottom: top,
      left: 0,
      right: 0,
      width: 0,
      height: 0,
      x: 0,
      y: top,
      toJSON: () => ({}),
    });

    afterEach(() => {
      vi.restoreAllMocks();
    });

    it('응답 전에는 제목과 불러오는 중 문단으로 자리를 세우고 바쁨으로 표시하며, 응답이 오면 같은 자리에서 바쁨을 푼다', async () => {
      // Given
      let resolve: (value: CommentPage) => void = () => undefined;
      const get = vi.fn((url: string) =>
        url.startsWith('/api/public/comments/form-token')
          ? Promise.resolve({ token: 't' })
          : new Promise<CommentPage>((done) => {
              resolve = done;
            }),
      );

      // When
      const { container } = renderComments(fakeClient(get as never));

      // Then
      const loading = await waitFor(() => {
        const found = container.querySelector('section[data-kasl-comments="loading"]');
        expect(found).not.toBeNull();
        return found as HTMLElement;
      });
      expect(loading.getAttribute('aria-busy')).toBe('true');
      expect(within(loading).getByRole('heading', { level: 2 }).textContent).toBe('댓글');
      expect(loading.getAttribute('aria-labelledby')).toBe(
        within(loading).getByRole('heading', { level: 2 }).id,
      );
      expect(loading.textContent).toContain('댓글을 불러오는 중입니다.');
      // 알림으로 읽히지 않는다(바쁨 표시만)
      expect(loading.querySelector('[role="status"], [role="alert"], [aria-live]')).toBeNull();

      // 대상 범위를 받은 뒤에 목록을 부른다: 그 요청을 받고 나서 답한다
      await waitFor(() => {
        expect(get).toHaveBeenCalledWith(
          expect.stringMatching(/^\/api\/public\/comments\?/),
          expect.anything(),
        );
      });
      resolve(page([view(1)]));
      await waitFor(() => {
        expect(loading.getAttribute('data-kasl-comments')).toBe('');
      });
      // 같은 요소가 바뀐다(자리를 지웠다 다시 만들지 않는다)
      expect(container.querySelector('section[data-kasl-comments]')).toBe(loading);
      expect(loading.hasAttribute('aria-busy')).toBe(false);
    });

    it('첫 화면 안에서 시작하면 화면 아래 끝까지 자리를 잡고, 응답이 짧아도 그 높이를 그대로 둔다', async () => {
      // Given
      vi.spyOn(window, 'innerHeight', 'get').mockReturnValue(700);
      vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue(rect(520.4));
      const get = vi.fn(() =>
        Promise.resolve({ ...page([], { closed: true, closedMode: 'HIDE_ALL' }), total: 0 }),
      );

      // When
      const { container } = renderComments(fakeClient(get as never));

      // Then
      await screen.findByText(
        '관리자가 이 글의 댓글을 숨기고, 댓글을 작성할 수 없도록 설정했습니다.',
      );
      const section = container.querySelector<HTMLElement>('section[data-kasl-comments="hidden"]');
      expect(section?.style.minHeight).toBe('180px');
    });

    it('첫 화면 밖에서 시작하면(긴 글) 자리를 잡지 않는다', async () => {
      // Given
      vi.spyOn(window, 'innerHeight', 'get').mockReturnValue(700);
      vi.spyOn(HTMLElement.prototype, 'getBoundingClientRect').mockReturnValue(rect(1500));
      const get = vi.fn(() => Promise.resolve(page([view(1)])));

      // When
      const { container } = renderComments(fakeClient(get as never));

      // Then
      await screen.findByText('댓글 1');
      const section = container.querySelector<HTMLElement>('section[data-kasl-comments=""]');
      expect(section?.style.minHeight).toBe('');
    });

    it('쪽을 바꾸는 동안 앞 쪽을 그대로 두고 바쁨으로 표시한다(자리가 접혔다 펴지지 않는다)', async () => {
      // Given
      let resolveSecond: (value: CommentPage) => void = () => undefined;
      const get = vi.fn((url: string) => {
        if (url.startsWith('/api/public/comments/form-token'))
          return Promise.resolve({ token: 't' });
        if (url.includes('page=2')) {
          return new Promise<CommentPage>((done) => {
            resolveSecond = done;
          });
        }
        return Promise.resolve({ ...page([view(1)]), pageCount: 2, total: 2 });
      });
      const { container } = renderComments(fakeClient(get as never));
      await screen.findByText('댓글 1');
      const section = container.querySelector<HTMLElement>('section[data-kasl-comments=""]');

      // When
      fireEvent.click(screen.getByRole('button', { name: '2페이지' }));

      // Then
      await waitFor(() => {
        expect(section?.getAttribute('aria-busy')).toBe('true');
      });
      expect(section?.textContent).toContain('댓글 1');
      resolveSecond({ ...page([view(2)]), page: 2, pageCount: 2, total: 2 });
      await screen.findByText('댓글 2');
      expect(container.querySelector('section[data-kasl-comments]')).toBe(section);
      expect(section?.hasAttribute('aria-busy')).toBe(false);
    });
  });

  it('댓글 설정에서 받지 않게 한 글이면 아무것도 그리지 않고, 다른 것을 더 부르지 않는다', async () => {
    // Given
    const get = vi.fn(() => Promise.resolve(page([], { audience: 'OFF', membersAvailable: true })));

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    await waitFor(() => {
      expect(get).toHaveBeenCalled();
      expect(container.querySelector('section')).toBeNull();
    });
    expect(JSON.stringify(get.mock.calls)).not.toContain('/pending');
  });

  it('없거나 볼 수 없는 글(404)이면 아무것도 그리지 않는다', async () => {
    // Given
    const get = vi.fn(() => Promise.reject(new ApiError('not-found', 404, {})));

    // When
    const { container } = renderComments(fakeClient(get));

    // Then
    await waitFor(() => {
      expect(get).toHaveBeenCalled();
      expect(container.querySelector('section')).toBeNull();
    });
  });

  it('서버 오류로 읽지 못하면 숨기지 않고 알리며, [다시 시도]로 다시 부른다', async () => {
    // Given: 첫 조회는 서버 오류, 다시 부르면 댓글이 온다
    let fail = true;
    const get = vi.fn((_url: string) =>
      fail ? Promise.reject(new ApiError('server', 500, {})) : Promise.resolve(page([view(1)])),
    );

    // When
    renderComments(fakeClient(get as ApiClient['get']));

    // Then
    const alert = await screen.findByText(/댓글을 불러오지 못했습니다/);
    expect(alert.closest('[role="alert"]')).not.toBeNull();
    fail = false;
    fireEvent.click(screen.getByRole('button', { name: '다시 시도' }));
    await waitFor(() => {
      expect(screen.queryByText('댓글을 불러오지 못했습니다', { exact: false })).toBeNull();
    });
  });

  it('백엔드가 회원 전용으로 알린 다른 종류는 이 글의 댓글을 회원 영역으로 돌리지 않는다', async () => {
    // Given
    const get = vi.fn((_url: string) => Promise.resolve(page([view(1)])));

    // When
    const { container } = renderComments(fakeClient(get as ApiClient['get']), ['member-post']);

    // Then
    await waitFor(() => {
      expect(container.querySelector('#comment-1')).not.toBeNull();
    });
    const urls = get.mock.calls.map(([url]) => url);
    expect(urls.some((url) => url.startsWith('/api/public/comments?'))).toBe(true);
    expect(urls.some((url) => url.startsWith('/api/member/comments'))).toBe(false);
  });

  it('백엔드가 회원 전용으로 알린 종류의 댓글은 회원 영역의 API만 부른다(공개 API를 부르지 않는다)', async () => {
    // Given
    const get = vi.fn((_url: string) =>
      Promise.resolve(
        page([view(1, { author: { kind: 'MEMBER', name: '회원' }, mine: false })], {
          audience: 'MEMBERS',
          membersAvailable: true,
        }),
      ),
    );

    // When
    const { container } = renderComments(fakeClient(get as ApiClient['get']), [target.type]);

    // Then
    await waitFor(() => {
      expect(container.querySelector('#comment-1')).not.toBeNull();
    });
    const urls = get.mock.calls.map(([url]) => url);
    expect(urls.every((url) => url.startsWith('/api/member/comments'))).toBe(true);
  });

  it('회원만 보는 글의 댓글은 로그인하지 않았으면(401) 댓글 대신 로그인 안내를 그린다', async () => {
    // Given
    const get = vi.fn(() => Promise.reject(new ApiError('unauthorized', 401, {})));

    // When
    const { container } = renderComments(fakeClient(get), [target.type], '/?tab=2#comment-12');

    // Then
    const section = await waitFor(() => {
      const found = container.querySelector('section[data-kasl-comments="login"]');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });
    expect(section.textContent).toContain('회원만 볼 수 있는 댓글입니다.');
    expect(within(section).getByRole('link', { name: '로그인' }).getAttribute('href')).toBe(
      '/member/login?next=%2F%3Ftab%3D2%23comment-12',
    );
    expect(container.querySelector('ol')).toBeNull();
  });

  it('비회원 댓글이 승인 대기로 가면 폼 위의 상태 문단으로 초점을 옮긴다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 'form-token-1' } : page([])),
    );
    const receipt: CommentReceipt = {
      id: null,
      status: 'PENDING',
      comment: null,
      version: 0,
      stateToken: null,
    };
    const post = vi.fn(() => Promise.resolve(receipt));
    renderComments(fakeClient(get as never, post as never));
    await screen.findByRole('textbox', { name: /^댓글/ });
    await waitFor(() => {
      expect(get.mock.calls.some(([url]) => url.includes('form-token'))).toBe(true);
    });

    // When
    await openGuestDialog('좋은 글입니다');
    fillGuest();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    // Then
    await waitFor(() => {
      expect(document.activeElement?.textContent).toBe(
        '댓글을 등록했습니다. 관리자가 확인한 뒤 다른 사람에게 공개됩니다.',
      );
    });
    expect(post).toHaveBeenCalledWith(
      '/api/public/comments',
      expect.objectContaining({
        type: 'board-post',
        id: 7,
        nickname: '손님',
        body: '좋은 글입니다',
        token: 'form-token-1',
        website: '',
      }),
    );
  });

  it('비회원 입력을 검사해 칸 옆에 오류를 보이고 보내지 않는다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    const post = vi.fn();
    renderComments(fakeClient(get as never, post as never));
    await openGuestDialog();

    // When
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    // Then
    await waitFor(() => {
      expect(screen.getByRole('textbox', { name: /^닉네임/ }).getAttribute('aria-invalid')).toBe(
        'true',
      );
    });
    expect(post).not.toHaveBeenCalled();
  });

  it('비회원의 닉네임·이메일에 긴 글을 붙여 넣어도 자르지 않고, 줄일 글자 수를 알리며 보내지 않는다', async () => {
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    const post = vi.fn();
    renderComments(fakeClient(get as never, post as never));
    const dialog = within(await openGuestDialog());
    const nickname = dialog.getByRole<HTMLInputElement>('textbox', { name: /^닉네임/ });
    fireEvent.click(dialog.getByRole('button', { name: '이메일로 연락받기' }));
    const email = dialog.getByRole<HTMLInputElement>('textbox', { name: /^이메일/ });
    expect([nickname.getAttribute('maxlength'), email.getAttribute('maxlength')]).toEqual([
      null,
      null,
    ]);

    fireEvent.change(nickname, { target: { value: '가'.repeat(45) } });
    fireEvent.change(email, { target: { value: 'a'.repeat(260) } });

    expect(nickname.value).toHaveLength(45);
    expect(dialog.getByText('20자를 25자 넘었습니다. 25자를 줄여 주세요.')).toBeDefined();
    expect(dialog.getByText('254자를 6자 넘었습니다. 6자를 줄여 주세요.')).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '등록' }));
    expect(document.activeElement).toBe(nickname);
    expect(post).not.toHaveBeenCalled();
  });

  it('글 아래에는 댓글 칸과 등록 버튼만 있고, 댓글이 비었거나 길면 대화상자를 열지 않는다', async () => {
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([], { maxLength: 5 })),
    );
    renderComments(fakeClient(get as never, vi.fn() as never));
    const body = await screen.findByRole('textbox', { name: /^댓글/ });
    expect(screen.getAllByRole('textbox')).toEqual([body]);
    expect(screen.queryByLabelText(/^비밀번호/)).toBeNull();
    const submit = screen.getByRole('button', { name: '댓글 등록' });
    expect(submit.getAttribute('aria-haspopup')).toBe('dialog');

    for (const text of ['  ', '여섯 글자임']) {
      fireEvent.change(body, { target: { value: text } });
      fireEvent.click(submit);
      expect(await screen.findByText('댓글은 1자부터 5자까지 입력해 주세요.')).toBeDefined();
      expect(document.activeElement).toBe(body);
      expect(screen.queryByRole('dialog')).toBeNull();
    }
  });

  it('대화상자의 이메일과 동의는 [이메일로 연락받기]를 눌러야 동의 고지와 함께 나온다', async () => {
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    renderComments(fakeClient(get as never, vi.fn() as never));
    const dialog = await openGuestDialog();
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /^닉네임/ }));
    const description = document.getElementById(dialog.getAttribute('aria-describedby') ?? '');
    expect(description?.textContent).toMatch(/^댓글을 등록하려면 닉네임과 비밀번호를/);
    // 이메일·동의는 처음에 보이지 않는다(늘 보이는 칸은 닉네임·비밀번호·확인 셋)
    expect(screen.queryByRole('textbox', { name: /^이메일/ })).toBeNull();
    expect(screen.queryByRole('checkbox', { name: /^이메일 수집·이용에 동의합니다/ })).toBeNull();

    fireEvent.click(screen.getByRole('button', { name: '이메일로 연락받기' }));
    const email = await screen.findByRole('textbox', { name: /^이메일/ });
    await waitFor(() => {
      expect(document.activeElement).toBe(email);
    });
    expect(screen.getByRole('checkbox', { name: /^이메일 수집·이용에 동의합니다/ })).toBeDefined();
    expect(screen.getByText(/^항목: 이메일\. 목적:/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '이메일로 연락받기' })).toBeNull();
  });

  it('답글 알림 체크는 원 댓글의 비회원 폼에만 있고, 이메일 없이 체크하면 이메일 칸에 까닭을 보이고 보내지 않는다', async () => {
    const post = vi.fn();
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)])),
    );
    const { container } = renderComments(fakeClient(get as never, post as never));
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글에 답글' }));
    const replyForm = within(
      container.querySelector('form[data-kasl-comment-form="reply"]') as HTMLElement,
    );
    fireEvent.change(replyForm.getByRole('textbox'), { target: { value: '답' } });
    fireEvent.click(replyForm.getByRole('button', { name: '답글 등록' }));
    const reply = within(await screen.findByRole('dialog', { name: '비회원으로 답글 등록' }));
    fireEvent.click(reply.getByRole('button', { name: '이메일로 연락받기' }));
    expect(reply.queryByRole('checkbox', { name: /^답글이 달리면/ })).toBeNull();
    fireEvent.click(reply.getByRole('button', { name: '취소' }));
    fireEvent.click(replyForm.getByRole('button', { name: '취소' }));
    // 쓴 답글이 있으므로 먼저 묻는다
    fireEvent.click(screen.getByRole('button', { name: '삭제하고 닫기' }));

    const form = within(await openGuestDialog());
    fireEvent.click(form.getByRole('button', { name: '이메일로 연락받기' }));
    const notice = form.getByRole('checkbox', {
      name: '답글이 달리면 이 이메일로 알림을 받겠습니다',
    });
    const help = document.getElementById(notice.getAttribute('aria-describedby') ?? '');
    expect(help?.textContent).toMatch(/동의하지 않으셔도 댓글을 쓸 수 있습니다/);
    fireEvent.click(notice);
    fillGuest();
    fireEvent.click(form.getByRole('button', { name: '등록' }));

    await form.findByText('답글 알림을 받으려면 이메일을 입력해 주세요.');
    expect(document.activeElement).toBe(form.getByRole('textbox', { name: /^이메일/ }));
    expect(post).not.toHaveBeenCalled();
  });

  it('비회원 닉네임을 비우면 도움말이 아니라 무엇을 할지 알린다', async () => {
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    renderComments(fakeClient(get as never, vi.fn() as never));
    await openGuestDialog();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    expect(await screen.findByText('닉네임을 입력해 주세요.')).toBeDefined();
    fireEvent.change(screen.getByRole('textbox', { name: /^닉네임/ }), { target: { value: '가' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    expect(
      await screen.findByText('닉네임은 2자부터 20자까지 입력해 주세요. 현재 1자입니다.'),
    ).toBeDefined();
  });

  it('비회원 비밀번호는 회원과 같은 길이 규칙이고, 확인 칸이 다르면 칸 옆에 알리고 보내지 않는다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    const post = vi.fn();
    renderComments(fakeClient(get as never, post as never));
    await openGuestDialog('좋은 글입니다');
    const password = screen.getByLabelText(/^비밀번호 \(/);
    expect(password.getAttribute('autocomplete')).toBe('new-password');
    expect(
      screen.getByText(
        '15~128자. 띄어쓰기가 있는 짧은 문장이나 여러 단어를 이어서 입력해도 됩니다. 이 댓글을 수정하거나 삭제할 때 사용합니다.',
      ),
    ).toBeTruthy();
    fireEvent.change(screen.getByLabelText(/^닉네임/), { target: { value: '손님' } });

    // When: 짧은 비밀번호
    fireEvent.change(password, { target: { value: 'pass1234' } });
    fireEvent.change(screen.getByLabelText(/^비밀번호 확인/), { target: { value: 'pass1234' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    // Then
    expect(
      await screen.findByText('비밀번호는 15자부터 128자까지 입력해 주세요. 현재 8자입니다.'),
    ).toBeTruthy();

    // When: 길이는 맞지만 확인 칸이 다르다
    fireEvent.change(password, { target: { value: 'guest-password-1234' } });
    fireEvent.change(screen.getByLabelText(/^비밀번호 확인/), {
      target: { value: 'guest-password-1235' },
    });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    // Then
    const confirm = screen.getByLabelText(/^비밀번호 확인/);
    await waitFor(() => {
      expect(confirm.getAttribute('aria-invalid')).toBe('true');
    });
    expect(
      screen.getByText('위에 입력한 비밀번호와 다릅니다. 같은 비밀번호를 입력해 주세요.'),
    ).toBeTruthy();
    expect(post).not.toHaveBeenCalled();
  });

  it('고치기·지우기는 작성자 줄에, 답글·신고는 본문 아래에 두고 이름은 "님"과 붙여 굵게 그린다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)])),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    const reply = await screen.findByRole('button', { name: '방문자1의 댓글에 답글' });
    const article = container.querySelector('#comment-1') as HTMLElement;
    const header = article.querySelector('header') as HTMLElement;
    const footer = article.querySelector('footer') as HTMLElement;
    expect(within(header).getByRole('button', { name: '방문자1의 댓글 수정' })).toBeTruthy();
    expect(within(header).getByRole('button', { name: '방문자1의 댓글 삭제' })).toBeTruthy();
    expect(footer.contains(reply)).toBe(true);
    expect(within(footer).getByRole('button', { name: '방문자1의 댓글 신고' })).toBeTruthy();
    expect(reply.querySelector('b')?.textContent).toBe('방문자1');
  });

  it('신고는 대화상자로 열고, 신고하는 사이 그 댓글이 자리만 남아도 적던 신고가 그대로다. 닫으면 그 자리로 초점이 간다', async () => {
    // Given
    let items = [view(1)];
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page(items)),
    );
    const { client } = renderComments(fakeClient(get as never));

    // When
    const open = await screen.findByRole('button', { name: '방문자1의 댓글 신고' });
    fireEvent.click(open);
    const dialog = screen.getByRole('dialog', { name: '방문자1의 댓글 신고' });
    fireEvent.change(within(dialog).getByLabelText(/^자세한 내용/), { target: { value: '설명' } });
    items = [view(1, { state: 'BLOCKED', body: null })];
    await client.invalidateQueries();
    await waitFor(() => {
      expect(document.querySelector('p#comment-1')).not.toBeNull();
    });

    // Then
    expect(within(dialog).getByLabelText(/^자세한 내용/)).toHaveProperty('value', '설명');
    expect(dialog.isConnected).toBe(true);
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    fireEvent.click(within(screen.getByRole('alertdialog')).getByRole('button', { name: '닫기' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement?.id).toBe('comment-1');
  });

  it('비회원 지우기는 비밀번호 하나로 지우고, 잊었으면 이메일로 링크 받기로 길을 바꾼다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)])),
    );
    const post = vi.fn(() => Promise.resolve(undefined));
    const { container } = renderComments(fakeClient(get as never, post as never));
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 삭제' }));
    const section = container.querySelector('[data-kasl-comment-delete]') as HTMLElement;

    // Then: 처음에는 비밀번호만 받는다
    expect(section.getAttribute('data-kasl-comment-delete')).toBe('password');
    expect(within(section).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/)).toBeTruthy();
    expect(within(section).queryByRole('textbox')).toBeNull();

    // When: 비밀번호를 잊었다
    fireEvent.click(
      within(section).getByRole('button', {
        name: '비밀번호를 잊으셨나요? 댓글을 작성할 때 이메일을 남겼다면 삭제 확인 링크를 받을 수 있습니다',
      }),
    );

    // Then: 비밀번호 칸은 사라지고 이메일 칸으로 초점이 간다
    const email = await within(section).findByLabelText(/^댓글을 작성할 때 남긴 이메일/);
    await waitFor(() => {
      expect(document.activeElement).toBe(email);
    });
    expect(within(section).queryByLabelText(/비밀번호/)).toBeNull();
    expect(
      within(section).getByRole('heading', { name: '이메일로 삭제 확인 링크 받기' }),
    ).toBeTruthy();
    expect(within(section).getByText(/담당자가 작성자 본인인지 확인한 뒤 처리합니다/)).toBeTruthy();

    // When: 링크를 받는다
    fireEvent.change(email, { target: { value: 'me@example.com' } });
    fireEvent.click(within(section).getByRole('button', { name: '삭제 확인 링크 받기' }));

    // Then: 이메일 하나만 보낸다
    await waitFor(() => {
      expect(post).toHaveBeenCalledWith(
        '/api/public/comments/1/delete-link',
        expect.objectContaining({ email: 'me@example.com' }),
      );
    });

    // When: 비밀번호로 지우기로 돌아간다
    fireEvent.click(within(section).getByRole('button', { name: '비밀번호로 삭제' }));

    // Then
    const password = await within(section).findByLabelText(/^댓글을 작성할 때 정한 비밀번호/);
    await waitFor(() => {
      expect(document.activeElement).toBe(password);
    });
  });
});

describe('비회원 이메일의 인증 코드', () => {
  const COMMENTS = '/api/public/comments';
  const CODE = `${COMMENTS}/email-code`;
  const codeSent = { verified: false, sent: true, expiresInSeconds: 600, extensionsLeft: 10 };
  const published: CommentReceipt = {
    id: 9,
    status: 'PUBLISHED',
    comment: view(9, { author: { kind: 'GUEST', name: '손님' }, body: '글' }),
    version: 0,
    stateToken: null,
  };

  /** 주소마다 차례로 답한다(마지막 답은 되풀이한다). 오류면 던진다 */
  function backend(answers: Record<string, unknown[]>) {
    const queues = new Map(Object.entries(answers));
    const post = vi.fn((url: string, _body?: unknown): Promise<unknown> => {
      const queue = queues.get(url);
      if (queue === undefined) return Promise.reject(new Error(`부르지 않을 주소: ${url}`));
      const answer = queue.length > 1 ? queue.shift() : queue[0];
      return answer instanceof Error ? Promise.reject(answer) : Promise.resolve(answer);
    });
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token') ? { token: 't' } : page([], { guestReview: 'IMMEDIATE' }),
      ),
    );
    return { client: fakeClient(get as never, post as never), post };
  }
  const urls = (post: ReturnType<typeof backend>['post']) => post.mock.calls.map(([url]) => url);

  /** 댓글을 적고, 대화상자를 채워 [등록]을 누른다 */
  async function write(email: string | null) {
    await openGuestDialog();
    fillGuest();
    if (email !== null) {
      fireEvent.click(screen.getByRole('button', { name: '이메일로 연락받기' }));
      fireEvent.change(screen.getByRole('textbox', { name: /^이메일/ }), {
        target: { value: email },
      });
      fireEvent.click(screen.getByRole('checkbox', { name: /^이메일 수집·이용에 동의합니다/ }));
      fireEvent.click(screen.getByRole('checkbox', { name: /^답글이 달리면/ }));
    }
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
  }
  async function enterCode(code: string) {
    fireEvent.change(await screen.findByRole('textbox', { name: /^인증 코드/ }), {
      target: { value: code },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증하고 등록' }));
  }

  it('이메일을 적지 않으면 인증 코드를 요청하지 않고 바로 등록한다', async () => {
    const { client, post } = backend({ [COMMENTS]: [published] });
    renderComments(client);

    await write(null);

    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });
    expect(urls(post)).toEqual([COMMENTS]);
  });

  it('이메일을 적으면 코드 단계의 제목으로 초점이 가고, 붙여 넣은 코드로 인증하면 등록되며 안내 이메일을 보낸다고 남긴다', async () => {
    const { client, post } = backend({
      [CODE]: [codeSent],
      [`${CODE}/verify`]: [undefined],
      [COMMENTS]: [published],
    });
    const { container } = renderComments(client);

    await write('guest@example.com');

    const heading = await screen.findByRole('heading', { level: 3, name: '이메일 인증' });
    expect(document.activeElement).toBe(heading);
    expect(screen.queryByRole('button', { name: '등록' })).toBeNull();
    expect(urls(post)).toEqual([CODE]);
    expect(post).toHaveBeenCalledWith(CODE, {
      comment: expect.objectContaining({
        nickname: '손님',
        email: 'guest@example.com',
        emailConsent: true,
        replyNotice: true,
      }) as unknown,
      resend: false,
    });

    await enterCode('123 456');

    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });
    expect(urls(post)).toEqual([CODE, `${CODE}/verify`, COMMENTS]);
    expect(post).toHaveBeenCalledWith(`${CODE}/verify`, { code: '123456' });
    expect(post).toHaveBeenLastCalledWith(
      COMMENTS,
      expect.objectContaining({
        email: 'guest@example.com',
        emailConsent: true,
        replyNotice: true,
      }),
    );
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
      '댓글을 등록했습니다. 남기신 이메일 주소로 안내 이메일을 보냅니다. 주소를 삭제하는 링크가 들어 있습니다.',
    );
    expect(screen.queryByRole('heading', { name: '이메일 인증' })).toBeNull();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: /^댓글/ }).value).toBe('');
  });

  it('조금 전에 인증한 주소면 코드를 묻지 않고 등록하고, 묻지 않은 까닭을 남긴다', async () => {
    const { client, post } = backend({
      [CODE]: [{ verified: true, sent: false, expiresInSeconds: null, extensionsLeft: null }],
      [COMMENTS]: [published],
    });
    const { container } = renderComments(client);

    await write('guest@example.com');

    await waitFor(() => {
      expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toMatch(
        /이 브라우저에서 조금 전에 인증한 주소라 인증 코드를 다시 묻지 않았습니다\.$/,
      );
    });
    expect(urls(post)).toEqual([CODE, COMMENTS]);
  });

  it('[이전 단계로 돌아가기]는 적은 값을 그대로 둔 앞 단계의 이메일 칸으로 돌아가고, 살아 있는 코드면 그대로 쓰라고 알린다', async () => {
    const { client } = backend({
      [CODE]: [codeSent, { ...codeSent, sent: false, expiresInSeconds: 300, extensionsLeft: 9 }],
    });
    renderComments(client);
    await write('guest@example.com');

    fireEvent.click(await screen.findByRole('button', { name: '이전 단계로 돌아가기' }));

    const email = screen.getByRole<HTMLInputElement>('textbox', { name: /^이메일/ });
    expect(document.activeElement).toBe(email);
    expect(email.value).toBe('guest@example.com');
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: /^닉네임/ }).value).toBe('손님');
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: /^댓글/ }).value).toBe('글');
    expect(screen.getByLabelText<HTMLInputElement>(/^비밀번호 \(/).value).toBe(
      'guest-password-1234',
    );

    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    await screen.findByText(/^조금 전에 보낸 인증 코드를 그대로 입력하시면 됩니다\./);
    expect(document.querySelector('[data-kasl-member-code-time]')?.textContent).toMatch(/9번/);
  });

  it('틀린 코드는 칸 옆에 남은 수와 함께 알리고 등록하지 않는다', async () => {
    const { client, post } = backend({
      [CODE]: [codeSent],
      [`${CODE}/verify`]: [
        new ApiError('client', 400, {
          code: 'code-invalid',
          detail: '인증 코드가 맞지 않습니다. 4번 더 입력할 수 있습니다.',
        }),
      ],
    });
    renderComments(client);
    await write('guest@example.com');

    await enterCode('000000');

    await screen.findByText('인증 코드가 맞지 않습니다. 4번 더 입력할 수 있습니다.');
    const code = screen.getByRole('textbox', { name: /^인증 코드/ });
    expect(code.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(code);
    expect(urls(post)).toEqual([CODE, `${CODE}/verify`]);
  });

  it('인증한 뒤 등록이 실패하면 폼으로 돌아가 인증은 마쳤다는 안내와 까닭을 보이고, 적은 값을 그대로 둔다', async () => {
    const { client } = backend({
      [CODE]: [codeSent],
      [`${CODE}/verify`]: [undefined],
      [COMMENTS]: [
        new ApiError('conflict', 409, {
          code: 'comment-reply-limit',
          detail: '이 댓글에는 답글을 더 달 수 없습니다.',
        }),
      ],
    });
    renderComments(client);
    await write('guest@example.com');

    await enterCode('123456');

    const note = await screen.findByText(/^이메일 인증은 마쳤습니다\./);
    expect(document.activeElement).toBe(note);
    expect(screen.getByText('이 댓글에는 답글을 더 달 수 없습니다.')).toBeDefined();
    expect(screen.queryByRole('heading', { name: '이메일 인증' })).toBeNull();
    expect(screen.getByRole<HTMLInputElement>('textbox', { name: /^댓글/ }).value).toBe('글');
  });

  it('인증한 뒤 등록에서 칸 오류가 나면 안내를 함께 보이고 그 칸으로 초점이 간다', async () => {
    const { client } = backend({
      [CODE]: [codeSent],
      [`${CODE}/verify`]: [undefined],
      [COMMENTS]: [
        new ApiError('validation', 400, {
          code: 'validation',
          errors: [{ field: 'nickname', message: '쓸 수 없는 닉네임입니다.' }],
        }),
      ],
    });
    renderComments(client);
    await write('guest@example.com');

    await enterCode('123456');

    await screen.findByText('쓸 수 없는 닉네임입니다.');
    expect(screen.getByText(/^이메일 인증은 마쳤습니다\./)).toBeDefined();
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /^닉네임/ }));
  });

  it('코드 요청의 칸 오류(comment.nickname)는 폼의 그 칸에 보이고 코드 단계로 넘어가지 않는다', async () => {
    const { client } = backend({
      [CODE]: [
        new ApiError('validation', 400, {
          code: 'validation',
          errors: [{ field: 'comment.nickname', message: '쓸 수 없는 닉네임입니다.' }],
        }),
      ],
    });
    renderComments(client);

    await write('guest@example.com');

    await screen.findByText('쓸 수 없는 닉네임입니다.');
    expect(document.activeElement).toBe(screen.getByRole('textbox', { name: /^닉네임/ }));
    expect(screen.queryByRole('heading', { name: '이메일 인증' })).toBeNull();
  });

  it('코드 요청이 횟수 제한에 걸리면 이메일 없이 등록하는 방법을 함께 알린다', async () => {
    const { client } = backend({
      [CODE]: [new ApiError('rate-limited', 429, {}, { retryAfter: 60 })],
    });
    renderComments(client);

    await write('guest@example.com');

    const failure = await screen.findByText(
      /이메일 없이 등록하려면 이메일 입력란을 비워 주세요\.$/,
    );
    expect(failure.getAttribute('role')).toBe('alert');
    expect(failure.textContent).toMatch(/60초/);
  });

  it.each([
    ['다시 받기', 'comment-audience', /이 글에는 회원만 댓글을 작성할 수 있습니다/],
    ['인증', 'comment-audience', /이 글에는 회원만 댓글을 작성할 수 있습니다/],
    ['인증', 'comments-closed', /관리자가 이 글에 댓글을 작성할 수 없도록/],
  ])(
    '코드 단계의 %s에서 비회원이 쓸 수 없는 글이 되어 거절되면(%s) 닫고 쓰기 폼이 까닭을 알린다',
    async (step, code, reason) => {
      const refused = new ApiError('forbidden', 403, { code, detail: '서버의 말' });
      const { client } = backend({
        [CODE]: step === '다시 받기' ? [codeSent, refused] : [codeSent],
        [`${CODE}/verify`]: [undefined],
        [COMMENTS]: [refused],
      });
      renderComments(client);
      await write('guest@example.com');
      await screen.findByRole('heading', { name: '이메일 인증' });
      if (step === '인증') await enterCode('123456');
      else fireEvent.click(screen.getByRole('button', { name: '코드 다시 받기' }));
      await waitFor(() => {
        expect(screen.queryByRole('dialog')).toBeNull();
      });
      const body = screen.getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
      const form = within(body.closest('form') as HTMLElement);
      expect(form.getByRole('alert').textContent).toMatch(reason);
      expect(screen.queryByText('서버의 말')).toBeNull();
      expect(body.value).toBe('글');
      await waitFor(() => {
        expect(document.activeElement).toBe(body);
      });
    },
  );

  it('등록하려는 사이에 인증 기한이 지났으면(409) 코드 단계로 한 번 돌아간다', async () => {
    const { client, post } = backend({
      [CODE]: [
        { verified: true, sent: false, expiresInSeconds: null, extensionsLeft: null },
        codeSent,
      ],
      [COMMENTS]: [
        new ApiError('conflict', 409, { code: 'comment-email-unverified', detail: 'x' }),
      ],
    });
    renderComments(client);

    await write('guest@example.com');

    await screen.findByRole('heading', { name: '이메일 인증' });
    expect(urls(post)).toEqual([CODE, COMMENTS, CODE]);
  });

  it('쓰던 댓글이 있으면 대화상자와 코드 단계를 오가도 창을 닫기 전에 묻고, 등록하면 묻지 않는다', async () => {
    const { client } = backend({
      [CODE]: [codeSent],
      [`${CODE}/verify`]: [undefined],
      [COMMENTS]: [published],
    });
    renderComments(client);
    const leave = () => {
      const event = new Event('beforeunload', { cancelable: true });
      window.dispatchEvent(event);
      return event.defaultPrevented;
    };
    await screen.findByRole('textbox', { name: /^댓글/ });
    expect(leave()).toBe(false);
    await openGuestDialog();
    expect(leave()).toBe(true);
    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    expect(leave()).toBe(true);

    await write('guest@example.com');
    fireEvent.change(await screen.findByRole('textbox', { name: /^인증 코드/ }), {
      target: { value: '1' },
    });
    expect(leave()).toBe(true);

    fireEvent.click(screen.getByRole('button', { name: '이전 단계로 돌아가기' }));
    expect(leave()).toBe(true);

    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    fireEvent.change(await screen.findByRole('textbox', { name: /^인증 코드/ }), {
      target: { value: '12345678' },
    });
    fireEvent.click(screen.getByRole('button', { name: '인증하고 등록' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(leave()).toBe(false);
  });

  it('코드 단계에서 Esc로 닫으면 댓글과 적은 값이 남고, 다시 등록하면 보낸 코드를 이어 쓴다', async () => {
    const { client } = backend({
      [CODE]: [codeSent, { ...codeSent, sent: false, expiresInSeconds: 300, extensionsLeft: 9 }],
    });
    renderComments(client);
    await write('guest@example.com');
    const code = await screen.findByRole('textbox', { name: /^인증 코드/ });

    fireEvent.keyDown(code, { key: 'Escape' });

    expect(screen.queryByRole('dialog')).toBeNull();
    const submit = screen.getByRole('button', { name: '댓글 등록' });
    expect(document.activeElement).toBe(submit);
    expect(screen.getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ }).value).toBe('글');
    fireEvent.click(submit);
    const nickname = await screen.findByRole<HTMLInputElement>('textbox', { name: /^닉네임/ });
    expect(nickname.value).toBe('손님');
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    await screen.findByText(/^조금 전에 보낸 인증 코드를 그대로 입력하시면 됩니다\./);
  });

  it('인증한 뒤 등록에서 댓글 내용이 거부되면 대화상자를 닫고 댓글 칸에 까닭과 인증을 마쳤다는 안내를 보인다', async () => {
    const { client } = backend({
      [CODE]: [codeSent],
      [`${CODE}/verify`]: [undefined],
      [COMMENTS]: [
        new ApiError('validation', 400, {
          code: 'validation',
          errors: [{ field: 'body', message: '사용할 수 없는 글자가 있습니다.' }],
        }),
      ],
    });
    renderComments(client);
    await write('guest@example.com');

    await enterCode('123456');

    await screen.findByText('사용할 수 없는 글자가 있습니다.');
    expect(screen.queryByRole('dialog')).toBeNull();
    const body = screen.getByRole('textbox', { name: /^댓글/ });
    expect(document.activeElement).toBe(body);
    const read = (body.getAttribute('aria-describedby') ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent ?? '');
    expect(read.join(' ')).toMatch(/사용할 수 없는 글자가 있습니다\..*이메일 인증은 마쳤습니다\./);
  });

  it('코드를 확인하는 동안에는 닫거나 앞 단계로 돌아가지 않는다', async () => {
    let release: (value: unknown) => void = () => undefined;
    const { client, post } = backend({ [CODE]: [codeSent], [COMMENTS]: [published] });
    const held: ApiClient = {
      ...client,
      post: ((url: string, body?: never) =>
        url === `${CODE}/verify`
          ? new Promise<unknown>((resolve) => {
              release = resolve;
            })
          : client.post(url, body)) as never,
    };
    renderComments(held);
    await write('guest@example.com');
    await enterCode('123456');
    await waitFor(() => {
      expect(
        screen.getByRole('button', { name: '인증하고 등록' }).getAttribute('aria-disabled'),
      ).toBe('true');
    });

    fireEvent.keyDown(screen.getByRole('textbox', { name: /^인증 코드/ }), { key: 'Escape' });
    fireEvent.click(screen.getByRole('button', { name: '이전 단계로 돌아가기' }));

    expect(screen.getByRole('heading', { name: '이메일 인증' })).toBeDefined();
    release(undefined);
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });
    expect(urls(post)).toEqual([CODE, COMMENTS]);
  });
});

describe('비회원의 대화상자', () => {
  const published: CommentReceipt = {
    id: 9,
    status: 'PUBLISHED',
    comment: view(9, { author: { kind: 'GUEST', name: '손님' }, body: '글' }),
    version: 0,
    stateToken: null,
  };
  const get = (items: CommentView[] = []) =>
    vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token') ? { token: 't' } : page(items, { guestReview: 'IMMEDIATE' }),
      ),
    ) as never;
  const verified = { verified: true, sent: false, expiresInSeconds: null, extensionsLeft: null };
  const fillEmail = () => {
    fireEvent.click(screen.getByRole('button', { name: '이메일로 연락받기' }));
    fireEvent.change(screen.getByRole('textbox', { name: /^이메일/ }), {
      target: { value: 'guest@example.com' },
    });
    fireEvent.click(screen.getByRole('checkbox', { name: /^이메일 수집·이용에 동의합니다/ }));
  };

  it('취소하면 [댓글 등록]으로 돌아가고 댓글과 적은 값이 남으며, 바깥을 눌러도 닫히지 않는다', async () => {
    const post = vi.fn();
    renderComments(fakeClient(get(), post as never));
    await openGuestDialog('남을 글');
    fillGuest();
    fireEvent.click(document.querySelector('[data-kasl-backdrop]') as HTMLElement);
    expect(screen.getByRole('dialog')).toBeDefined();

    fireEvent.click(screen.getByRole('button', { name: '취소' }));

    expect(screen.queryByRole('dialog')).toBeNull();
    const submit = screen.getByRole('button', { name: '댓글 등록' });
    expect(document.activeElement).toBe(submit);
    expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('남을 글');
    fireEvent.click(submit);
    const nickname = await screen.findByRole<HTMLInputElement>('textbox', { name: /^닉네임/ });
    expect(nickname.value).toBe('손님');
    expect(post).not.toHaveBeenCalled();
  });

  it('등록한 뒤 답글을 쓰면 닉네임과 이메일은 채워져 있고, 비밀번호와 동의는 비어 있으며, 저장소에는 두지 않는다', async () => {
    const post = vi.fn((url: string) =>
      Promise.resolve(url.endsWith('/email-code') ? verified : published),
    );
    renderComments(fakeClient(get([view(1)]), post as never));
    await openGuestDialog();
    fillGuest();
    fillEmail();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });

    fireEvent.click(screen.getByRole('button', { name: '방문자1의 댓글에 답글' }));
    fireEvent.change(document.activeElement as HTMLElement, { target: { value: '답' } });
    fireEvent.click(screen.getByRole('button', { name: '답글 등록' }));

    const reply = within(await screen.findByRole('dialog', { name: '비회원으로 답글 등록' }));
    expect(reply.getByRole<HTMLInputElement>('textbox', { name: /^닉네임/ }).value).toBe('손님');
    expect(reply.getByRole<HTMLInputElement>('textbox', { name: /^이메일/ }).value).toBe(
      'guest@example.com',
    );
    expect(reply.getByLabelText<HTMLInputElement>(/^비밀번호 \(/).value).toBe('');
    expect(reply.getByRole<HTMLInputElement>('checkbox').checked).toBe(false);
    const stored = [sessionStorage, localStorage].flatMap((storage) =>
      Array.from({ length: storage.length }, (_, index) => storage.getItem(storage.key(index)!)),
    );
    expect(stored.join()).not.toContain('guest@');
  });

  it('개인정보 경고는 대화상자를 닫고 댓글 칸에서 알리며, [그대로 보내기]는 적은 값으로 이어서 보낸다', async () => {
    const answers: unknown[] = [
      new ApiError('validation', 422, { code: 'comment-personal-data', kinds: ['PHONE'] }),
      new ApiError('validation', 400, {
        code: 'validation',
        errors: [{ field: 'nickname', message: '쓸 수 없는 닉네임입니다.' }],
      }),
      published,
    ];
    const confirmed: unknown[] = [];
    const post = vi.fn((_url: string, body: { personalDataConfirmed: boolean }) => {
      confirmed.push(body.personalDataConfirmed);
      const answer = answers.shift();
      return answer instanceof Error ? Promise.reject(answer) : Promise.resolve(answer);
    });
    renderComments(fakeClient(get(), post as never));
    await openGuestDialog('010-1234-5678');
    fillGuest();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    const warning = await screen.findByText(/^개인정보로 보이는 글이 있습니다\(전화번호\)/);
    expect(screen.queryByRole('dialog')).toBeNull();
    const body = screen.getByRole('textbox', { name: /^댓글/ });
    expect(document.activeElement).toBe(body);
    expect(body.getAttribute('aria-describedby')?.split(' ')).toContain(warning.id);

    // 이어서 보내다가 다른 칸의 오류가 나면 대화상자에서 고치고, 확인한 글은 다시 경고하지 않는다
    fireEvent.click(screen.getByRole('button', { name: '그대로 보내기' }));
    await screen.findByText('쓸 수 없는 닉네임입니다.');
    const nickname = screen.getByRole('textbox', { name: /^닉네임/ });
    expect(document.activeElement).toBe(nickname);
    fireEvent.change(nickname, { target: { value: '다른 손님' } });
    fireEvent.click(screen.getByRole('button', { name: '등록' }));

    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });
    expect(confirmed).toEqual([false, true, true]);
  });

  it('보내는 동안에는 두 번 눌러도 한 번만 보내고 닫히지 않는다', async () => {
    let release: (receipt: CommentReceipt) => void = () => undefined;
    const post = vi.fn(
      () =>
        new Promise((resolve) => {
          release = resolve;
        }),
    );
    renderComments(fakeClient(get(), post as never));
    await openGuestDialog();
    fillGuest();
    const submit = screen.getByRole('button', { name: '등록' });
    fireEvent.click(submit);
    await waitFor(() => {
      expect(submit.getAttribute('aria-disabled')).toBe('true');
    });
    fireEvent.click(submit);
    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    fireEvent.keyDown(submit, { key: 'Escape' });
    expect(screen.getByRole('dialog')).toBeDefined();
    expect(post).toHaveBeenCalledTimes(1);

    release(published);
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });
    expect(document.body.style.overflow).toBe('');
  });

  it('확인 중인 내 댓글의 안내는 이메일을 남긴 댓글에서만 이메일로 삭제할 수 있다고 알린다', async () => {
    const pending: CommentReceipt = {
      id: 50,
      status: 'PENDING',
      comment: null,
      version: 0,
      stateToken: 'state-50',
    };
    const post = vi.fn((url: string) =>
      Promise.resolve(url.endsWith('/email-code') ? verified : pending),
    );
    const note = async () => {
      fireEvent.click(screen.getByRole('button', { name: '등록' }));
      return waitFor(() => {
        const found = document.querySelector('[data-kasl-comment-local]');
        expect(found).not.toBeNull();
        return found?.textContent ?? '';
      });
    };
    renderComments(fakeClient(get(), post as never));
    await openGuestDialog();
    fillGuest();
    expect(await note()).toContain('등록할 때 입력한 비밀번호로 삭제할 수 있습니다.');

    cleanup();
    sessionStorage.clear();
    renderComments(fakeClient(get(), post as never));
    await openGuestDialog();
    fillGuest();
    fillEmail();
    expect(await note()).toContain('등록할 때 입력한 비밀번호나 이메일로 삭제할 수 있습니다.');
  });
});

describe('관리자 댓글 동작', () => {
  const base = {
    reportBlocked: false,
    reportRemoved: false,
  } as AdminComment;

  it('상태마다 할 수 있는 동작만 고른다. 신고로 막힌 댓글은 신고 메뉴에서 처리한다', () => {
    expect(commentActions({ ...base, status: 'PENDING' })).toEqual(['APPROVE', 'HIDE', 'DELETE']);
    expect(commentActions({ ...base, status: 'PUBLISHED' })).toEqual(['HIDE', 'DELETE']);
    expect(commentActions({ ...base, status: 'HIDDEN' })).toEqual(['UNHIDE', 'DELETE']);
    expect(commentActions({ ...base, status: 'DELETED' })).toEqual([]);
    expect(commentActions({ ...base, status: 'PUBLISHED', reportBlocked: true })).toEqual([]);
  });
});

function myComment(id: number, patch: Partial<MyComment> = {}): MyComment {
  return {
    id,
    reply: false,
    body: `내 댓글 ${id}`,
    state: 'PUBLISHED',
    createdAt: '2026-12-01T01:00:00Z',
    edited: false,
    blockBasis: null,
    exposureHidden: null,
    version: 0,
    target: { title: `글 ${id}`, path: `/notices/${id}#comment-${id}`, locale: '' },
    ...patch,
  };
}

function renderMyComments(client: ApiClient) {
  const Page = () => <MyComments client={client} />;
  const routes: PublicRoute[] = [
    { path: '/', page: Page, render: 'prerender', title: 't', description: 'd' },
  ];
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config: defaultSiteConfig,
      siteName: 'KASL',
      layout: Outlet,
      notFound: Page,
    }),
    { initialEntries: ['/'] },
  );
  return render(
    <QueryClientProvider
      client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
    >
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

describe('MyComments (내가 작성한 댓글)', () => {
  it('볼 수 있는 글은 제목 링크로, 볼 수 없는 글은 링크 없이 "볼 수 없는 글에 작성한 댓글"로 그리고 둘 다 지우기 버튼이 있다', async () => {
    // Given
    const mine: MyCommentPage = {
      total: 2,
      page: 1,
      pageCount: 1,
      items: [myComment(2, { target: null, state: 'BLOCKED' }), myComment(1)],
      maxLength: 1000,
    };
    const client = { ...fakeClient(vi.fn(() => Promise.resolve(mine)) as never) };

    // When
    const { container } = renderMyComments(client);

    // Then
    const items = await waitFor(() => {
      const found = container.querySelectorAll('[data-kasl-comment-mine-item]');
      expect(found.length).toBe(2);
      return found;
    });
    const hidden = items[0] as HTMLElement;
    const visible = items[1] as HTMLElement;
    expect(within(hidden).queryByRole('link')).toBeNull();
    expect(hidden.textContent).toContain('볼 수 없는 글에 작성한 댓글');
    expect(hidden.textContent).toContain('사이트 운영자가 확인하는 동안 숨김 처리');
    expect(hidden.textContent).not.toContain('기관 요청 등으로 숨김 처리');
    expect(hidden.textContent).toContain('내 댓글 2');
    expect(within(hidden).getByRole('button').textContent).toContain('댓글 삭제');
    expect(within(visible).getByRole('link', { name: '글 1' }).getAttribute('href')).toBe(
      '/notices/1#comment-1',
    );
    expect(within(visible).getByRole('button').textContent).toContain('댓글 삭제');
  });

  it('볼 수 없는 글에 작성한 댓글은 "공개"로 표시하지 않는다', async () => {
    const items = [myComment(2, { target: null }), myComment(1)];
    const get = vi.fn(() =>
      Promise.resolve({ total: 2, page: 1, pageCount: 1, items, maxLength: 1000 }),
    );
    const { container } = renderMyComments(fakeClient(get as never));
    await screen.findByText('볼 수 없는 글에 작성한 댓글');
    const text = (id: number) =>
      container.querySelector(`[data-kasl-comment-mine-item="${id}"] header`)?.textContent;
    expect(text(2)).not.toContain('공개');
    expect(text(1)).toContain('공개');
  });

  it('지우기는 확인 대화상자를 거쳐 회원 삭제 API를 부르고 목록을 다시 읽는다', async () => {
    // Given
    let comments = [myComment(7, { target: null })];
    const get = vi.fn(() =>
      Promise.resolve({
        total: comments.length,
        page: 1,
        pageCount: 1,
        items: comments,
        maxLength: 1000,
      }),
    );
    const remove = vi.fn(() => {
      comments = [];
      return Promise.resolve(undefined);
    });
    const client = { ...fakeClient(get as never), delete: remove as never };
    const { container } = renderMyComments(client);
    const button = await waitFor(() => {
      const found = container.querySelector('[data-kasl-comment-mine-item] button');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });

    // When
    fireEvent.click(button);
    const dialog = await screen.findByRole('alertdialog');
    fireEvent.click(within(dialog).getByRole('button', { name: '삭제' }));

    // Then
    await waitFor(() => {
      expect(container.textContent).toContain('작성한 댓글이 없습니다.');
    });
    expect(remove).toHaveBeenCalledWith('/api/member/comments/7');
  });

  it('로그인하지 않아 목록을 읽지 못하면 아무것도 그리지 않는다', async () => {
    // Given
    const get = vi.fn(() => Promise.reject(new ApiError('unauthorized', 401, {})));

    // When
    const { container } = renderMyComments(fakeClient(get));

    // Then
    await waitFor(() => {
      expect(get).toHaveBeenCalled();
    });
    expect(container.querySelector('[data-kasl-comment-mine]')).toBeNull();
  });
});

/** 비회원으로 댓글을 등록한다 */
async function writeAsGuest(body: string): Promise<void> {
  await openGuestDialog(body);
  fillGuest();
  fireEvent.click(screen.getByRole('button', { name: '등록' }));
}

describe('확인 중인 내 댓글: 쓴 탭의 승인 대기 비회원 댓글', () => {
  const pendingReceipt: CommentReceipt = {
    id: 50,
    status: 'PENDING',
    comment: null,
    version: 0,
    stateToken: 'state-50',
  };

  it('승인 대기로 받으면 목록에 "확인 중인 내 댓글"로 보이고, 새로 그려도 탭 저장소에서 되살린다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)])),
    );
    const post = vi.fn(() => Promise.resolve(pendingReceipt));
    renderComments(fakeClient(get as never, post as never));

    // When
    await writeAsGuest('확인을 기다리는 글');

    // Then
    const mine = await waitFor(() => {
      const found = document.getElementById('comment-50');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });
    expect(mine.textContent).toContain('확인을 기다리는 글');
    expect(mine.textContent).toContain('확인 중인 내 댓글');
    expect(mine.textContent).toContain('이 댓글은 지금 브라우저 탭에서만 표시됩니다.');
    // 창을 닫은 뒤의 삭제는 비회원 요구 창구로 잇는다
    expect(
      within(mine).getByRole('link', { name: '개인정보 열람·삭제 요구하기' }).getAttribute('href'),
    ).toMatch(/\/privacy-request$/);
    expect(within(mine).getByRole('button', { name: '손님의 댓글 수정' })).toBeTruthy();
    expect(document.activeElement?.textContent).toContain("'확인 중인 내 댓글'");
    expect(sessionStorage.getItem('kasl.comment.pending.board-post:7')).not.toContain('password');
    // 공개된 댓글 수와 확인 중인 내 댓글 수를 나눠 적는다
    expect(screen.getByRole('heading', { level: 2 }).textContent).toBe(
      '댓글 공개 1개 · 확인 중인 내 댓글 1개',
    );

    // When: 새로 그린다(새로 고침)
    cleanup();
    renderComments(fakeClient(get as never, post as never));

    // Then
    await waitFor(() => {
      expect(document.getElementById('comment-50')?.textContent).toContain('확인을 기다리는 글');
    });
  });

  it('비밀번호로 고치면 본문을 바꾸고 결과를 글로 보이며, 지우면 목록과 탭 저장소에서 뺀다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    const post = vi.fn((url: string) => {
      if (url.endsWith('/50/edit')) return Promise.resolve({ ...pendingReceipt, version: 1 });
      if (url.endsWith('/50/delete')) return Promise.resolve(undefined);
      return Promise.resolve(pendingReceipt);
    });
    const { container } = renderComments(fakeClient(get as never, post as never));
    await writeAsGuest('처음 글');
    fireEvent.click(await screen.findByRole('button', { name: '손님의 댓글 수정' }));

    // When: 고친다
    const edit = container.querySelector('[data-kasl-comment-edit]') as HTMLElement;
    fireEvent.change(within(edit).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });
    fireEvent.change(within(edit).getByRole('textbox', { name: /^댓글/ }), {
      target: { value: '고친 글' },
    });
    fireEvent.click(within(edit).getByRole('button', { name: '수정 내용 저장' }));

    // Then
    await waitFor(() => {
      expect(document.getElementById('comment-50')?.textContent).toContain('고친 글');
    });
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
      '수정한 댓글은 다시 확인한 뒤 공개됩니다.',
    );
    expect(post).toHaveBeenCalledWith(
      '/api/public/comments/50/edit',
      expect.objectContaining({ password: 'guest-password-1234', body: '고친 글' }),
    );

    // When: 지운다
    fireEvent.click(screen.getByRole('button', { name: '손님의 댓글 삭제' }));
    const remove = container.querySelector('[data-kasl-comment-delete]') as HTMLElement;
    // 어느 댓글을 지우는지 폼 제목에 적는다
    expect(within(remove).getByRole('heading', { level: 3 }).textContent).toBe('손님의 댓글 삭제');
    fireEvent.change(within(remove).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });
    fireEvent.click(within(remove).getByRole('button', { name: '삭제' }));

    // Then
    await waitFor(() => {
      expect(document.getElementById('comment-50')).toBeNull();
    });
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
      '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
    );
    expect(sessionStorage.getItem('kasl.comment.pending.board-post:7')).toBeNull();
  });

  it('관리자가 이미 처리했으면(404) 빼고 까닭을 보인다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    const post = vi.fn((url: string) =>
      url.endsWith('/50/delete')
        ? Promise.reject(new ApiError('not-found', 404, {}))
        : Promise.resolve(pendingReceipt),
    );
    const { container } = renderComments(fakeClient(get as never, post as never));
    await writeAsGuest('지울 글');
    fireEvent.click(await screen.findByRole('button', { name: '손님의 댓글 삭제' }));
    const remove = container.querySelector('[data-kasl-comment-delete]') as HTMLElement;
    fireEvent.change(within(remove).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });

    // When
    fireEvent.click(within(remove).getByRole('button', { name: '삭제' }));

    // Then
    await waitFor(() => {
      expect(document.getElementById('comment-50')).toBeNull();
    });
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
      '다른 탭이나 기기에서 먼저 수정했거나 관리자가 이미 확인을 마친 댓글이라 이 탭에서는 수정하거나 삭제할 수 없습니다.',
    );
  });

  /** 확인 중인 내 댓글을 고치다가 서버가 거절한다. `published`: 그사이 공개되어 목록에 있다 */
  async function editRefused(error: ApiError, published = false) {
    let refused = false;
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token')
          ? { token: 't' }
          : page(
              published && refused
                ? [view(50, { author: { kind: 'GUEST', name: '손님' }, body: '처음 글' })]
                : [],
            ),
      ),
    );
    const post = vi.fn((url: string) => {
      if (!url.endsWith('/50/edit')) return Promise.resolve(pendingReceipt);
      refused = true;
      return Promise.reject(error);
    });
    const { container } = renderComments(fakeClient(get as never, post as never));
    await writeAsGuest('처음 글');
    fireEvent.click(await screen.findByRole('button', { name: '손님의 댓글 수정' }));
    const edit = container.querySelector('[data-kasl-comment-edit]') as HTMLElement;
    fireEvent.change(within(edit).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });
    fireEvent.change(within(edit).getByRole('textbox', { name: /^댓글/ }), {
      target: { value: '둘째 창에서 길게 고친 글' },
    });
    fireEvent.click(within(edit).getByRole('button', { name: '수정 내용 저장' }));
    return { container, edit, post };
  }
  const conflict = () => new ApiError('conflict', 409, { code: 'conflict' });
  const GONE =
    '다른 탭이나 기기에서 먼저 수정했거나 관리자가 이미 확인을 마친 댓글이라 이 탭에서는 수정하거나 삭제할 수 없습니다.';

  it('복제한 다른 창에서 먼저 고쳤으면(409) 쓴 글을 남기고 까닭을 알리며, 취소하면 이 창의 기록을 치운다', async () => {
    const { container, edit, post } = await editRefused(conflict());

    const alert = await within(edit).findByText(/이 탭에서는 저장할 수 없습니다/);
    expect(alert.closest('[role="alert"]')).not.toBeNull();
    const body = within(edit).getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
    expect(body.value).toBe('둘째 창에서 길게 고친 글');
    expect(within(edit).queryByRole('button', { name: /최신 내용/ })).toBeNull();
    // 다시 눌러도 같은 답이므로 보내지 않는다
    const save = within(edit).getByRole('button', { name: '수정 내용 저장' });
    expect(save.getAttribute('aria-disabled')).toBe('true');
    const sent = post.mock.calls.length;
    fireEvent.click(save);
    expect(post.mock.calls.length).toBe(sent);

    fireEvent.click(within(edit).getByRole('button', { name: '취소' }));
    // 고친 글이 있으므로 먼저 묻는다
    fireEvent.click(screen.getByRole('button', { name: '삭제하고 닫기' }));
    await waitFor(() => {
      expect(document.getElementById('comment-50')).toBeNull();
    });
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(GONE);
    expect(sessionStorage.getItem('kasl.comment.pending.board-post:7')).toBeNull();
  });

  it('고치는 댓글이 없으면(404) 바로 닫고 까닭을 남긴다', async () => {
    const { container } = await editRefused(new ApiError('not-found', 404, {}));
    await waitFor(() => {
      expect(document.getElementById('comment-50')).toBeNull();
    });
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(GONE);
  });

  it('그사이 공개된 댓글이면(409, 목록에 있음) 쓴 글을 남기고 최신 내용을 불러오게 한다', async () => {
    const { container } = await editRefused(conflict(), true);
    expect(await screen.findByRole('button', { name: /최신 내용/ })).toBeDefined();
    const edit = container.querySelector('[data-kasl-comment-edit]') as HTMLElement;
    expect(within(edit).getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ }).value).toBe(
      '둘째 창에서 길게 고친 글',
    );
    expect(within(edit).queryByText(/이 탭에서는 저장할 수 없습니다/)).toBeNull();
  });

  it('다시 받은 목록에 공개된 같은 번호가 있으면 겹쳐 보이지 않는다', async () => {
    // Given: 이 탭에 둔 승인 대기 댓글이 그 뒤에 승인되었다
    sessionStorage.setItem(
      'kasl.comment.pending.board-post:7',
      JSON.stringify([
        {
          id: 50,
          parentId: null,
          nickname: '손님',
          body: '승인된 글',
          createdAt: '2026-12-01T01:00:00Z',
          edited: false,
          emailGiven: false,
          version: 0,
          savedAt: Date.now() - 1000,
          stateToken: 'state-50',
          state: 'PENDING',
        },
      ]),
    );
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token')
          ? { token: 't' }
          : page([view(50, { author: { kind: 'GUEST', name: '손님' }, body: '승인된 글' })]),
      ),
    );

    // When
    const { container } = renderComments(fakeClient(get as never));

    // Then
    await waitFor(() => {
      expect(container.querySelectorAll('article').length).toBe(1);
    });
    expect(container.querySelector('[data-kasl-comment-local]')).toBeNull();
    expect(document.getElementById('comment-50')?.textContent).not.toContain('확인 중인 내 댓글');
  });

  const KEY = 'kasl.comment.pending.board-post:7';

  /** 이 탭에서 앞서 쓴 승인 대기 댓글을 두고, 서버가 상태를 `states`의 차례로(마지막은 되풀이해) 답하게 해서 그린다 */
  function renderStored(states: string[], items: CommentView[] = [], emailGiven = false) {
    sessionStorage.setItem(
      KEY,
      JSON.stringify([
        {
          id: 50,
          parentId: null,
          nickname: '손님',
          body: '쓴 글',
          createdAt: '2026-12-01T01:00:00Z',
          edited: false,
          emailGiven,
          version: 0,
          savedAt: Date.now() - 1000,
          stateToken: 'state-50',
          state: 'PENDING',
        },
      ]),
    );
    const published = view(50, { author: { kind: 'GUEST', name: '손님' }, body: '쓴 글' });
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token')
          ? { token: 't' }
          : page(url.includes('comment=50') ? [published] : items),
      ),
    );
    let asked = 0;
    const post = vi.fn((url: string) => {
      if (url.endsWith('/guest-states')) {
        const state = states[Math.min(asked, states.length - 1)];
        asked += 1;
        return state === undefined || state === 'FAILED'
          ? Promise.reject(new ApiError('server', 503, {}))
          : Promise.resolve({ items: [{ id: 50, state }] });
      }
      if (url.endsWith('/50/edit')) return Promise.reject(new ApiError('conflict', 409, {}));
      return Promise.resolve(undefined);
    });
    return { ...renderComments(fakeClient(get as never, post as never)), post };
  }

  it('관리자가 숨겼으면 확인 중이 아니라 숨겼다고 알리고, 고치기는 없고 비밀번호로 지울 수 있다', async () => {
    // When
    const { container, post } = renderStored(['HIDDEN']);

    // Then
    await screen.findByText('관리자가 숨긴 내 댓글');
    const mine = document.getElementById('comment-50') as HTMLElement;
    expect(mine.textContent).toContain('쓴 글');
    expect(mine.textContent).not.toContain('확인 중인 내 댓글');
    expect(mine.textContent).toContain(
      '관리자가 이 댓글을 확인하고 숨겼습니다. 다른 사람에게는 표시되지 않으며 수정할 수 없습니다.',
    );
    expect(within(mine).queryByRole('button', { name: '손님의 댓글 수정' })).toBeNull();
    expect(within(mine).queryByRole('button', { name: '손님의 댓글 신고' })).toBeNull();
    expect(screen.getByRole('heading', { level: 2 }).textContent).toBe('댓글 0개');
    // 값은 주소가 아니라 본문으로 보낸다
    expect(post).toHaveBeenCalledWith('/api/public/comments/guest-states', {
      comments: [{ id: 50, token: 'state-50' }],
    });
    // 새로 고칠 때 "확인 중"이 잠깐 보이지 않게 저장소의 상태도 바꾼다
    expect(sessionStorage.getItem(KEY)).toContain('"state":"HIDDEN"');

    // When: 지운다
    fireEvent.click(within(mine).getByRole('button', { name: '손님의 댓글 삭제' }));
    const remove = container.querySelector('[data-kasl-comment-delete]') as HTMLElement;
    fireEvent.change(within(remove).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });
    fireEvent.click(within(remove).getByRole('button', { name: '삭제' }));

    // Then
    await waitFor(() => {
      expect(document.getElementById('comment-50')).toBeNull();
    });
    expect(post).toHaveBeenCalledWith('/api/public/comments/50/delete', {
      password: 'guest-password-1234',
    });
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });

  it('숨긴 댓글의 안내는 이메일을 남긴 댓글에서만 이메일로 지울 수 있다고 알린다', async () => {
    renderStored(['HIDDEN'], [], true);
    expect(
      await screen.findByText(/등록할 때 입력한 비밀번호나 이메일로 삭제할 수는 있습니다/),
    ).toBeDefined();
  });

  it('고치는 사이 관리자가 숨겼으면 쓴 글을 남기고, 취소하면 숨긴 댓글로 남는다', async () => {
    // Given
    const { container } = renderStored(['PENDING', 'HIDDEN']);
    fireEvent.click(await screen.findByRole('button', { name: '손님의 댓글 수정' }));
    const edit = container.querySelector('[data-kasl-comment-edit]') as HTMLElement;
    fireEvent.change(within(edit).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });
    fireEvent.change(within(edit).getByRole('textbox', { name: /^댓글/ }), {
      target: { value: '고치던 글' },
    });

    // When
    fireEvent.click(within(edit).getByRole('button', { name: '수정 내용 저장' }));

    // Then
    await within(edit).findByText(/이 탭에서는 저장할 수 없습니다/);
    await screen.findByText('관리자가 숨긴 내 댓글');
    expect(within(edit).getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ }).value).toBe(
      '고치던 글',
    );
    fireEvent.click(within(edit).getByRole('button', { name: '취소' }));
    // 고친 글이 있으므로 먼저 묻는다
    fireEvent.click(screen.getByRole('button', { name: '삭제하고 닫기' }));
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-50');
    });
    expect(container.querySelector('[data-kasl-comment-edit]')).toBeNull();
    expect(document.getElementById('comment-50')?.textContent).toContain('관리자가 숨긴 내 댓글');
  });

  it('승인됐지만 지금 받은 쪽에 없으면 공개됐다고 알리고, 링크로 그 댓글이 있는 쪽을 연다', async () => {
    // Given
    // jsdom에는 스크롤이 없다
    Element.prototype.scrollIntoView = () => undefined;
    onTestFinished(() => {
      Reflect.deleteProperty(Element.prototype, 'scrollIntoView');
    });
    const { container } = renderStored(['PUBLISHED'], [view(1)]);

    // When
    const link = await screen.findByRole('link', { name: /등록한 내 댓글로 이동$/ });

    // Then
    expect(link.closest('p')?.textContent).toContain('확인 중이던 내 댓글이 공개되었습니다.');
    expect(document.getElementById('comment-50')).toBeNull();

    // When
    fireEvent.click(link);

    // Then
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-50');
    });
    expect(container.querySelector('[data-kasl-comment-elsewhere]')).toBeNull();
    expect(container.querySelector('[data-kasl-comment-local]')).toBeNull();
    expect(sessionStorage.getItem(KEY)).toBeNull();
  });

  it('목록에 자리 문구로만 있으면 까닭을 추측하지 않고 그 자리로 가는 링크를 보인다', async () => {
    renderStored(['LISTED']);
    const link = await screen.findByRole('link', { name: /등록한 내 댓글로 이동$/ });
    expect(link.closest('p')?.textContent).toContain('내용이 공개되지 않고');
    expect(document.getElementById('comment-50')).toBeNull();
  });

  it.each(['DELETED', 'UNKNOWN'])('지워졌거나 확인할 수 없는 댓글은 뺀다: %s', async (state) => {
    renderStored([state]);
    await waitFor(() => {
      expect(sessionStorage.getItem(KEY)).toBeNull();
    });
    expect(document.getElementById('comment-50')).toBeNull();
  });

  it('숨긴 것을 안 뒤에 다시 묻지 못해도 확인 중으로 돌아가지 않는다', async () => {
    const { client, post } = renderStored(['HIDDEN', 'FAILED']);
    await screen.findByText('관리자가 숨긴 내 댓글');
    await act(async () => {
      await client.invalidateQueries({ queryKey: ['/api/public/comments'] });
    });
    await waitFor(() => {
      expect(post).toHaveBeenCalledTimes(2);
    });
    await act(async () => {
      await Promise.resolve();
    });
    expect(screen.getByText('관리자가 숨긴 내 댓글')).toBeDefined();
    expect(screen.queryByText('확인 중인 내 댓글')).toBeNull();
  });

  it('상태를 묻지 못하면 앞서 안 상태를 그대로 둔다', async () => {
    const { post } = renderStored([]);
    await waitFor(() => {
      expect(post).toHaveBeenCalledTimes(1);
    });
    expect((await screen.findByText('확인 중인 내 댓글')).closest('article')?.id).toBe(
      'comment-50',
    );
    expect(sessionStorage.getItem(KEY)).not.toBeNull();
  });

  it('봇 함정으로 번호 없이 받은 대기는 목록에 두지 않는다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([])),
    );
    const post = vi.fn(() =>
      Promise.resolve({ id: null, status: 'PENDING', comment: null, version: 0, stateToken: null }),
    );
    const { container } = renderComments(fakeClient(get as never, post as never));

    // When
    await writeAsGuest('함정');

    // Then
    await waitFor(() => {
      expect(document.activeElement?.textContent).toBe(
        '댓글을 등록했습니다. 관리자가 확인한 뒤 다른 사람에게 공개됩니다.',
      );
    });
    expect(container.querySelector('article')).toBeNull();
    expect(sessionStorage.getItem('kasl.comment.pending.board-post:7')).toBeNull();
  });
});

describe('결과를 화면에도 보인다', () => {
  it('공개 댓글을 지우면 법정 안내가 댓글 제목 아래에 글로 남는다', async () => {
    // Given
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1), view(2)])),
    );
    const post = vi.fn(() => Promise.resolve(undefined));
    const { container } = renderComments(fakeClient(get as never, post as never));
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 삭제' }));
    const remove = container.querySelector('[data-kasl-comment-delete]') as HTMLElement;
    fireEvent.change(within(remove).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'pw' },
    });

    // When
    fireEvent.click(within(remove).getByRole('button', { name: '삭제' }));

    // Then
    await waitFor(() => {
      expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
        '삭제했습니다. 법령에 따라 보존해야 하는 정보는 따로 보관하고, 보존 기간이 끝나면 파기합니다.',
      );
    });
    expect(document.activeElement?.id).toBe('comment-2');
  });

  it('내가 작성한 댓글을 지우지 못하면 대화상자를 그대로 두고 까닭을 그 안에 보인다', async () => {
    // Given
    const get = vi.fn(() =>
      Promise.resolve({ total: 1, page: 1, pageCount: 1, items: [myComment(7)], maxLength: 1000 }),
    );
    const remove = vi.fn(() => Promise.reject(new ApiError('server', 500, {})));
    const { container } = renderMyComments({ ...fakeClient(get as never), delete: remove });
    const button = await waitFor(() => {
      const found = container.querySelector('[data-kasl-comment-mine-item] button');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });
    fireEvent.click(button);
    const dialog = await screen.findByRole('alertdialog');

    // When
    fireEvent.click(within(dialog).getByRole('button', { name: '삭제' }));

    // Then
    await waitFor(() => {
      expect(within(dialog).getByRole('alert').textContent).toBe(
        '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
      );
    });
    expect(screen.getByRole('alertdialog')).toBe(dialog);
  });

  it('댓글 알림 설정을 저장하지 못하면 체크를 되돌리고 까닭을 글로 보인다', async () => {
    // Given
    const client = {
      ...fakeClient(vi.fn(() => Promise.resolve({ notice: true })) as never),
      put: vi.fn(() => Promise.reject(new ApiError('server', 500, {}))) as never,
    };
    const Page = () => <CommentNoticeSettings client={client} />;
    render(
      <QueryClientProvider client={new QueryClient()}>
        <Page />
      </QueryClientProvider>,
    );
    const toggle = await screen.findByRole('checkbox');

    // When
    fireEvent.click(toggle);

    // Then
    await waitFor(() => {
      expect(
        document.querySelector('[data-kasl-comment-settings] [role="alert"]')?.textContent,
      ).toBe('처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.');
    });
    expect((toggle as HTMLInputElement).checked).toBe(true);
  });
});

describe('개인정보 노출로 가린 댓글의 작성자 수정', () => {
  const notice = {
    found: [
      {
        field: 'body',
        kind: 'RESIDENT_NUMBER' as const,
        grade: 'CERTAIN' as const,
        count: 1,
        list: false,
      },
    ],
    authorEditedAt: null,
  };

  it('비회원은 가린 댓글의 자리에서 비밀번호로 열어 이유를 보고 고치며, 고친 댓글은 관리자가 확인한 뒤 다시 보인다고 알린다', async () => {
    // Given
    const get = vi.fn(() =>
      Promise.resolve(
        page([view(5, { state: 'HIDDEN', body: null, author: { kind: 'GUEST', name: null } })]),
      ),
    );
    const post = vi.fn((url: string) => {
      if (url.endsWith('/5/own')) {
        return Promise.resolve({
          id: 5,
          body: '번호 900101-1234560',
          state: 'HIDDEN',
          version: 3,
          exposureHidden: notice,
        });
      }
      if (url.endsWith('/5/edit')) {
        return Promise.resolve({ id: 5, status: 'HIDDEN', comment: null, version: 4 });
      }
      return Promise.reject(new Error(url));
    });
    const { container } = renderComments(fakeClient(get as never, post as never));
    fireEvent.click(
      await screen.findByRole('button', { name: '내가 작성한 댓글이면 비밀번호로 열기' }),
    );

    // When
    const hidden = container.querySelector('[data-kasl-comment-guest-hidden]') as HTMLElement;
    fireEvent.change(within(hidden).getByLabelText(/비밀번호/), {
      target: { value: '가나다라마바사아자차1234567' },
    });
    fireEvent.click(within(hidden).getByRole('button', { name: '열기' }));
    const note = await waitFor(() => {
      const found = container.querySelector('[data-kasl-comment-exposure-hidden]');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });
    const body = within(
      container.querySelector('[data-kasl-comment-edit]') as HTMLElement,
    ).getByRole('textbox');
    fireEvent.change(body, { target: { value: '번호를 지웠습니다' } });
    fireEvent.submit(container.querySelector('[data-kasl-comment-edit]') as HTMLElement);

    // Then
    expect(note.textContent).toContain('주민등록번호 1건');
    expect(note.textContent).toContain('수정한 댓글은 관리자가 확인한 뒤 다시 표시됩니다.');
    await screen.findByText(
      '댓글을 수정했습니다. 수정한 댓글은 관리자가 확인한 뒤 다시 표시됩니다.',
    );
    expect(post).toHaveBeenCalledWith('/api/public/comments/5/own', {
      password: '가나다라마바사아자차1234567',
    });
    expect(post).toHaveBeenCalledWith(
      '/api/public/comments/5/edit',
      expect.objectContaining({
        password: '가나다라마바사아자차1234567',
        body: '번호를 지웠습니다',
      }),
    );
  });

  it('가린 댓글의 비밀번호 폼을 열면 비밀번호 칸으로, 취소하면 연 버튼으로 초점이 간다. 연 댓글의 수정을 취소해도 같다', async () => {
    // Given
    const get = vi.fn(() =>
      Promise.resolve(
        page([view(5, { state: 'HIDDEN', body: null, author: { kind: 'GUEST', name: null } })]),
      ),
    );
    const post = vi.fn(() =>
      Promise.resolve({
        id: 5,
        body: '번호 900101-1234560',
        state: 'HIDDEN',
        version: 3,
        exposureHidden: notice,
      }),
    );
    const { container } = renderComments(fakeClient(get as never, post as never));
    const opener = await screen.findByRole('button', {
      name: '내가 작성한 댓글이면 비밀번호로 열기',
    });
    const hidden = within(
      container.querySelector('[data-kasl-comment-guest-hidden]') as HTMLElement,
    );

    // When, Then
    fireEvent.click(opener);
    expect(document.activeElement).toBe(hidden.getByLabelText(/비밀번호/));
    fireEvent.click(hidden.getByRole('button', { name: '취소' }));
    expect(document.activeElement).toBe(opener);

    fireEvent.click(opener);
    fireEvent.change(hidden.getByLabelText(/비밀번호/), {
      target: { value: '가나다라마바사아자차1234567' },
    });
    fireEvent.click(hidden.getByRole('button', { name: '열기' }));
    await waitFor(() => {
      expect(document.activeElement?.tagName).toBe('TEXTAREA');
    });
    fireEvent.click(hidden.getByRole('button', { name: '취소' }));
    expect(document.activeElement).toBe(opener);
  });

  it('회원의 "내가 작성한 댓글"은 가린 댓글에 이유와 [수정]을 보이고, 고치면 관리자가 확인한 뒤 다시 보인다고 알린다', async () => {
    // Given
    const comments = [myComment(9, { state: 'HIDDEN', exposureHidden: notice, version: 2 })];
    const get = vi.fn(() =>
      Promise.resolve({ total: 1, page: 1, pageCount: 1, items: comments, maxLength: 1000 }),
    );
    const put = vi.fn(() =>
      Promise.resolve({ id: 9, status: 'HIDDEN', comment: null, version: 3 }),
    );
    const client = { ...fakeClient(get as never), put: put as never };
    const { container } = renderMyComments(client);
    const item = await waitFor(() => {
      const found = container.querySelector('[data-kasl-comment-mine-item="9"]');
      expect(found).not.toBeNull();
      return found as HTMLElement;
    });

    // When
    fireEvent.click(within(item).getByRole('button', { name: /에 작성한 댓글 수정$/ }));
    fireEvent.change(within(item).getByRole('textbox'), { target: { value: '고친 댓글' } });
    fireEvent.submit(item.querySelector('[data-kasl-comment-edit]') as HTMLElement);

    // Then
    expect(item.querySelector('[data-kasl-comment-exposure-hidden]')?.textContent).toContain(
      '주민등록번호 1건',
    );
    await screen.findByText(
      '댓글을 수정했습니다. 수정한 댓글은 관리자가 확인한 뒤 다시 표시됩니다.',
    );
    expect(put).toHaveBeenCalledWith(
      '/api/member/comments/9',
      expect.objectContaining({ body: '고친 댓글' }),
    );
  });
});

describe('회원 댓글 삭제의 확인 대화상자', () => {
  const buttonNames = (dialog: HTMLElement) =>
    within(dialog)
      .getAllByRole('button')
      .map((button) => button.textContent.trim());

  /** 회원이 보는 댓글 둘. 첫째가 내 댓글이다 */
  function renderAsMember(remove: ApiClient['delete']) {
    const own = view(1, { mine: true, author: { kind: 'MEMBER', name: '김회원' } });
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('/pending')
          ? []
          : page([own, view(2)], { audience: 'MEMBERS', membersAvailable: true }),
      ),
    );
    return renderComments({ ...fakeClient(get as never), delete: remove }, ['board-post']);
  }

  /** 응답을 테스트가 정할 때까지 끝나지 않는 삭제 요청 */
  function heldDelete() {
    let settle: (error?: Error) => void = () => undefined;
    const remove = vi.fn(
      () =>
        new Promise((resolve, reject) => {
          settle = (error) => {
            if (error === undefined) resolve(undefined);
            else reject(error);
          };
        }),
    );
    return {
      remove: remove as unknown as ApiClient['delete'] & typeof remove,
      settle: (error?: Error) => {
        settle(error);
      },
    };
  }

  it('댓글 목록: 버튼은 [취소]와 [삭제] 둘이고, 취소하면 요청 없이 연 버튼으로 돌아간다', async () => {
    const { remove } = heldDelete();
    renderAsMember(remove);
    const opener = await screen.findByRole('button', { name: '김회원의 댓글 삭제' });
    opener.focus();
    fireEvent.click(opener);

    const dialog = await screen.findByRole('alertdialog', { name: '댓글을 삭제할까요?' });
    expect(buttonNames(dialog)).toEqual(['취소', '삭제']);
    expect(document.activeElement?.textContent).toBe('취소');

    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(screen.queryByRole('alertdialog')).toBeNull();
    expect(document.activeElement).toBe(opener);
    expect(remove).not.toHaveBeenCalled();
  });

  it('댓글 목록: 삭제하는 동안에는 두 번 눌러도 요청이 한 번이고 닫히지 않으며, 끝나면 다음 댓글로 초점이 간다', async () => {
    const { remove, settle } = heldDelete();
    renderAsMember(remove);
    fireEvent.click(await screen.findByRole('button', { name: '김회원의 댓글 삭제' }));
    const dialog = await screen.findByRole('alertdialog');
    const confirm = within(dialog).getByRole('button', { name: '삭제' });

    fireEvent.click(confirm);
    fireEvent.click(confirm);
    expect(remove).toHaveBeenCalledTimes(1);
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    fireEvent.keyDown(dialog, { key: 'Escape' });
    expect(screen.getByRole('alertdialog')).toBe(dialog);

    settle();
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(document.activeElement?.id).toBe('comment-2');
  });

  it('댓글 목록: 지우지 못하면 열어 둔 채 까닭을 보이고 다시 누를 수 있다', async () => {
    const { remove, settle } = heldDelete();
    renderAsMember(remove);
    fireEvent.click(await screen.findByRole('button', { name: '김회원의 댓글 삭제' }));
    const dialog = await screen.findByRole('alertdialog');
    fireEvent.click(within(dialog).getByRole('button', { name: '삭제' }));

    settle(new ApiError('server', 500, {}));
    await waitFor(() => {
      expect(within(dialog).getByRole('alert').textContent).toBe(
        '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
      );
    });
    fireEvent.click(within(dialog).getByRole('button', { name: '삭제' }));
    expect(remove).toHaveBeenCalledTimes(2);
  });

  it('내가 작성한 댓글: 삭제하는 동안에는 두 번 눌러도 요청이 한 번이고 닫히지 않으며, 취소하면 연 버튼으로 돌아간다', async () => {
    const get = vi.fn(() =>
      Promise.resolve({ total: 1, page: 1, pageCount: 1, items: [myComment(7)], maxLength: 1000 }),
    );
    const { remove, settle } = heldDelete();
    renderMyComments({ ...fakeClient(get as never), delete: remove });
    const opener = await screen.findByRole('button', { name: /에 작성한 댓글 삭제$/ });
    opener.focus();
    fireEvent.click(opener);
    const dialog = await screen.findByRole('alertdialog', { name: '댓글을 삭제할까요?' });
    expect(buttonNames(dialog)).toEqual(['취소', '삭제']);
    expect(document.activeElement?.textContent).toBe('취소');
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(document.activeElement).toBe(opener);
    expect(remove).not.toHaveBeenCalled();

    fireEvent.click(opener);
    const again = await screen.findByRole('alertdialog');
    const confirm = within(again).getByRole('button', { name: '삭제' });
    fireEvent.click(confirm);
    fireEvent.click(confirm);
    expect(remove).toHaveBeenCalledTimes(1);
    fireEvent.keyDown(again, { key: 'Escape' });
    expect(screen.getByRole('alertdialog')).toBe(again);

    settle();
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
  });
});

describe('펼치는 폼의 초점', () => {
  it('비회원 댓글 삭제 폼은 열리면 비밀번호 칸으로 초점이 가고, 취소하면 [삭제]로 돌아간다', async () => {
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)])),
    );
    const { container } = renderComments(fakeClient(get as never));
    const opener = await screen.findByRole('button', { name: '방문자1의 댓글 삭제' });
    fireEvent.click(opener);
    const section = container.querySelector('[data-kasl-comment-delete]') as HTMLElement;
    expect(document.activeElement).toBe(
      within(section).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/),
    );

    fireEvent.click(within(section).getByRole('button', { name: '취소' }));
    expect(document.activeElement).toBe(opener);
  });

  it('내가 작성한 댓글의 [수정]을 취소하거나 저장하면 그 댓글의 [수정]으로 초점이 돌아간다', async () => {
    const exposureHidden = { found: [], authorEditedAt: null };
    const items = [myComment(9, { state: 'HIDDEN', exposureHidden, version: 2 }), myComment(8)];
    const get = vi.fn(() =>
      Promise.resolve({ total: 2, page: 1, pageCount: 1, items, maxLength: 1000 }),
    );
    const put = vi.fn(() =>
      Promise.resolve({ id: 9, status: 'HIDDEN', comment: null, version: 3 }),
    );
    renderMyComments({ ...fakeClient(get as never), put: put as never });
    const editButton = () => screen.findByRole('button', { name: /에 작성한 댓글 수정$/ });

    fireEvent.click(await editButton());
    expect(document.activeElement).toBe(await screen.findByRole('textbox'));
    fireEvent.click(screen.getByRole('button', { name: '취소' }));
    expect(document.activeElement).toBe(await editButton());

    fireEvent.click(await editButton());
    fireEvent.change(await screen.findByRole('textbox'), { target: { value: '고친 댓글' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    await screen.findByText(
      '댓글을 수정했습니다. 수정한 댓글은 관리자가 확인한 뒤 다시 표시됩니다.',
    );
    expect(document.activeElement).toBe(await editButton());
  });
});

describe('다른 곳에서 먼저 고친 댓글 (409 conflict)', () => {
  const conflict = () =>
    Promise.reject(
      new ApiError('conflict', 409, {
        code: 'conflict',
        detail: '다른 곳에서 먼저 수정했습니다.',
      }),
    );
  const RELOAD = '최신 내용 다시 불러오기';
  const own = (body: string, version: number) =>
    view(1, { mine: true, author: { kind: 'MEMBER', name: '김회원' }, body, version });

  /** 서버의 지금 글을 테스트가 바꾸는 회원 화면 */
  function renderAsMember(put: unknown) {
    const server = { comment: own('처음 글', 3), failing: false, asReply: false };
    const get = vi.fn((url: string) => {
      if (server.failing) return Promise.reject(new ApiError('server', 500, {}));
      return Promise.resolve(
        url.includes('/pending')
          ? []
          : page([server.asReply ? view(9, { replies: [server.comment] }) : server.comment], {
              audience: 'MEMBERS',
              membersAvailable: true,
            }),
      );
    });
    renderComments({ ...fakeClient(get as never), put: put as never }, ['board-post']);
    return server;
  }

  async function edit(name: string, body: string) {
    fireEvent.click(await screen.findByRole('button', { name }));
    fireEvent.change(field(), { target: { value: body } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
  }
  /** 고치기 폼의 칸. 화면에는 새 댓글 폼도 있다 */
  const field = () =>
    document.querySelector('[data-kasl-comment-edit] textarea') as HTMLTextAreaElement;

  it('쓴 글은 칸에 남기고 까닭과 할 일을 알리며, [최신 내용 다시 불러오기]를 눌러야 지금 글로 바뀌고 새 버전으로 저장된다', async () => {
    const put = vi
      .fn()
      .mockImplementationOnce(conflict)
      .mockResolvedValue({
        id: 1,
        status: 'PUBLISHED',
        comment: own('합친 글', 6),
        version: 6,
      });
    const server = renderAsMember(put);
    await screen.findByRole('button', { name: '김회원의 댓글 수정' });
    server.comment = own('다른 탭에서 고친 글', 5);
    await edit('김회원의 댓글 수정', '이 탭에서 고친 글');

    const reload = await screen.findByRole('button', { name: RELOAD });
    expect(put).toHaveBeenLastCalledWith(
      '/api/member/comments/1',
      expect.objectContaining({ body: '이 탭에서 고친 글', version: 3 }),
    );
    expect(field().value).toBe('이 탭에서 고친 글');
    expect(
      screen.getAllByRole('alert').some((one) => one.textContent.includes('저장되지 않았고')),
    ).toBe(true);

    fireEvent.click(reload);
    await waitFor(() => {
      expect(field().value).toBe('다른 탭에서 고친 글');
    });
    expect(document.activeElement).toBe(field());
    expect(screen.queryByRole('button', { name: RELOAD })).toBeNull();

    fireEvent.change(field(), { target: { value: '합친 글' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    await waitFor(() => {
      expect(put).toHaveBeenLastCalledWith(
        '/api/member/comments/1',
        expect.objectContaining({ body: '합친 글', version: 5 }),
      );
    });
  });

  it('답글도 다시 불러올 수 있다', async () => {
    const server = renderAsMember(vi.fn(conflict));
    server.asReply = true;
    await edit('김회원의 댓글 수정', '이 탭에서 고친 답글');
    server.comment = own('다른 탭에서 고친 답글', 5);
    fireEvent.click(await screen.findByRole('button', { name: RELOAD }));
    await waitFor(() => {
      expect(field().value).toBe('다른 탭에서 고친 답글');
    });
  });

  it('다시 불러오지 못하면 쓴 글을 그대로 두고 그렇다고 알린다', async () => {
    const server = renderAsMember(vi.fn(conflict));
    await edit('김회원의 댓글 수정', '이 탭에서 고친 글');
    const reload = await screen.findByRole('button', { name: RELOAD });
    server.failing = true;
    fireEvent.click(reload);

    await screen.findByText(/최신 내용을 불러오지 못했습니다/);
    expect(field().value).toBe('이 탭에서 고친 글');
  });

  it('내가 작성한 댓글에서도 읽은 버전을 보내고, 409면 쓴 글을 남긴다', async () => {
    const exposureHidden = { found: [], authorEditedAt: null };
    let current = myComment(9, { state: 'HIDDEN', exposureHidden, version: 2 });
    const get = vi.fn(() =>
      Promise.resolve({ total: 1, page: 1, pageCount: 1, items: [current], maxLength: 1000 }),
    );
    const put = vi.fn(conflict);
    renderMyComments({ ...fakeClient(get as never), put: put });
    fireEvent.click(await screen.findByRole('button', { name: /에 작성한 댓글 수정$/ }));
    current = { ...current, body: '다른 탭에서 고친 글', version: 4 };
    fireEvent.change(await screen.findByRole('textbox'), { target: { value: '쓴 글' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));

    const reload = await screen.findByRole('button', { name: RELOAD });
    expect(put).toHaveBeenCalledWith(
      '/api/member/comments/9',
      expect.objectContaining({ body: '쓴 글', version: 2 }),
    );
    expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('쓴 글');
    fireEvent.click(reload);
    await waitFor(() => {
      expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('다른 탭에서 고친 글');
    });
  });

  it('다시 받은 목록에서 빠졌으면 폼과 쓴 글을 그대로 두고 까닭을 알리며, 취소하면 까닭을 남기고 치운다', async () => {
    const guest = view(1, { author: { kind: 'GUEST', name: '손님' }, body: '처음 글' });
    let items = [guest, view(2)];
    const get = vi.fn((url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page(items)),
    );
    const post = vi.fn(conflict);
    const { container } = renderComments(fakeClient(get as never, post));
    fireEvent.click(await screen.findByRole('button', { name: '손님의 댓글 수정' }));
    const form = container.querySelector('[data-kasl-comment-edit]') as HTMLElement;
    fireEvent.change(within(form).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-password-1234' },
    });
    fireEvent.change(field(), { target: { value: '둘째 창에서 쓴 글' } });
    fireEvent.click(within(form).getByRole('button', { name: '수정 내용 저장' }));
    const reload = await screen.findByRole('button', { name: RELOAD });

    // 먼저 고친 댓글은 승인 대기가 되어 공개 목록에 없다
    items = [view(2)];
    fireEvent.click(reload);

    const why = await within(form).findByText(
      /다른 탭이나 기기에서 먼저 수정되어 관리자 확인을 기다리고/,
    );
    expect(why.closest('[role="alert"]')).not.toBeNull();
    expect(form.isConnected).toBe(true);
    expect(field().value).toBe('둘째 창에서 쓴 글');
    expect(document.activeElement).toBe(field());
    expect(screen.queryByRole('button', { name: RELOAD })).toBeNull();
    // 자리도 그대로다: 뒤에 있던 댓글보다 앞
    expect([...container.querySelectorAll('article')].map((article) => article.id)).toEqual([
      'comment-1',
      'comment-2',
    ]);

    fireEvent.click(within(form).getByRole('button', { name: '취소' }));
    // 고친 글이 있으므로 먼저 묻는다
    fireEvent.click(screen.getByRole('button', { name: '삭제하고 닫기' }));
    expect(document.getElementById('comment-1')).toBeNull();
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toContain(
      '이 탭에서는 수정하거나 삭제할 수 없습니다',
    );
    expect(document.activeElement).toBe(document.getElementById('comment-2'));
  });

  it('답글이 원 댓글과 함께 목록에서 빠지거나 자리만 남아도 폼과 쓴 글이 남는다', async () => {
    const reply = view(5, { parentId: 9, author: { kind: 'GUEST', name: '손님' } });
    for (const left of [
      [],
      [view(9)],
      [view(9, { replies: [{ ...reply, state: 'HIDDEN', body: null }] })],
    ]) {
      let items = [view(9, { replies: [reply] })];
      const get = vi.fn((url: string) =>
        Promise.resolve(url.includes('form-token') ? { token: 't' } : page(items)),
      );
      renderComments(fakeClient(get as never, vi.fn(conflict)));
      fireEvent.click(await screen.findByRole('button', { name: '손님의 댓글 수정' }));
      const form = document.querySelector('[data-kasl-comment-edit]') as HTMLElement;
      fireEvent.change(within(form).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
        target: { value: 'guest-password-1234' },
      });
      fireEvent.change(field(), { target: { value: '쓰던 답글' } });
      fireEvent.click(within(form).getByRole('button', { name: '수정 내용 저장' }));
      const reload = await screen.findByRole('button', { name: RELOAD });
      items = left;
      fireEvent.click(reload);
      await within(form).findByText(/관리자가 이미 처리했습니다/);
      expect(field().value).toBe('쓰던 답글');
      cleanup();
    }
  });

  it('내가 작성한 댓글이 다른 창에서 지워져 목록에서 빠져도 폼과 쓴 글이 남는다', async () => {
    let items = [
      myComment(9, { state: 'HIDDEN', exposureHidden: { found: [], authorEditedAt: null } }),
    ];
    const get = vi.fn(() =>
      Promise.resolve({ total: 1, page: 1, pageCount: 1, items, maxLength: 1000 }),
    );
    renderMyComments({ ...fakeClient(get as never), put: vi.fn(conflict) });
    fireEvent.click(await screen.findByRole('button', { name: /에 작성한 댓글 수정$/ }));
    fireEvent.change(await screen.findByRole('textbox'), { target: { value: '쓴 글' } });
    fireEvent.click(screen.getByRole('button', { name: '수정 내용 저장' }));
    const reload = await screen.findByRole('button', { name: RELOAD });
    items = [];
    fireEvent.click(reload);
    await screen.findByText(/이 탭에서는 저장할 수 없습니다/);
    expect(screen.getByRole<HTMLTextAreaElement>('textbox').value).toBe('쓴 글');
  });
});

/** 브라우저는 `disabled`가 붙은 버튼의 초점을 버리지만 jsdom은 그대로 둔다: 여기서는 속성을 보고, 실제 초점은 E2E가 본다 */
describe('보내는 동안의 버튼', () => {
  const guestList = (url: string) =>
    Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)]));
  const expectBusy = (button: HTMLElement) => {
    expect(button.getAttribute('aria-disabled')).toBe('true');
    expect(button.hasAttribute('disabled')).toBe(false);
  };

  it('비회원 댓글의 수정·삭제·삭제 링크는 disabled를 쓰지 않고, 다시 눌러도 한 번만 보낸다', async () => {
    const post = vi.fn(() => new Promise<never>(() => undefined));
    const { container } = renderComments(fakeClient(guestList as never, post));
    const password = (scope: Element | null) => {
      fireEvent.change(
        within(scope as HTMLElement).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/),
        { target: { value: 'guest-password-1234' } },
      );
    };
    const pressTwice = async (name: string, scope: string, sent: number) => {
      const button = within(container.querySelector(scope) as HTMLElement).getByRole('button', {
        name,
      });
      fireEvent.click(button);
      await waitFor(() => {
        expectBusy(button);
      });
      fireEvent.click(button);
      expect(post).toHaveBeenCalledTimes(sent);
    };

    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 수정' }));
    password(container.querySelector('[data-kasl-comment-edit]'));
    await pressTwice('수정 내용 저장', '[data-kasl-comment-edit]', 1);

    fireEvent.click(screen.getByRole('button', { name: '방문자1의 댓글 삭제' }));
    password(container.querySelector('[data-kasl-comment-delete]'));
    await pressTwice('삭제', '[data-kasl-comment-delete]', 2);

    fireEvent.click(screen.getByRole('button', { name: /^비밀번호를 잊으셨나요/ }));
    fireEvent.change(screen.getByLabelText(/^댓글을 작성할 때 남긴 이메일/), {
      target: { value: 'guest@example.org' },
    });
    await pressTwice('삭제 확인 링크 받기', '[data-kasl-comment-delete]', 3);
  });

  it('비밀번호가 틀리면 그 칸에 까닭을 보이고 초점을 옮긴다', async () => {
    const post = vi.fn(() =>
      Promise.reject(
        new ApiError('validation', 400, {
          code: 'validation',
          errors: [{ field: 'password', message: '비밀번호가 맞지 않습니다.' }],
        }),
      ),
    );
    const { container } = renderComments(fakeClient(guestList as never, post));
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 수정' }));
    const form = container.querySelector('[data-kasl-comment-edit]') as HTMLElement;
    const password = within(form).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/);
    fireEvent.change(password, { target: { value: 'wrong-password-1234' } });
    const save = within(form).getByRole('button', { name: '수정 내용 저장' });
    save.focus();
    fireEvent.click(save);
    await within(form).findByText('비밀번호가 맞지 않습니다.');
    expect(document.activeElement).toBe(password);
  });
});

describe('비회원 댓글의 삭제 확인 링크 받기', () => {
  async function requestLink(error: ApiError) {
    const get = (url: string) =>
      Promise.resolve(url.includes('form-token') ? { token: 't' } : page([view(1)]));
    renderComments(fakeClient(get as never, () => Promise.reject(error)));
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 삭제' }));
    fireEvent.click(screen.getByRole('button', { name: /^비밀번호를 잊으셨나요/ }));
    const email = screen.getByLabelText(/^댓글을 작성할 때 남긴 이메일/);
    fireEvent.change(email, { target: { value: 'guest@example' } });
    fireEvent.click(screen.getByRole('button', { name: '삭제 확인 링크 받기' }));
    return email;
  }

  it('서버가 이메일의 형식을 거부하면 그 칸에 까닭을 보인다', async () => {
    const email = await requestLink(
      new ApiError('validation', 400, {
        code: 'validation',
        errors: [{ field: 'email', message: '이메일 형식이 아닙니다.' }],
      }),
    );
    await screen.findByText('이메일 형식이 아닙니다.');
    expect(document.activeElement).toBe(email);
  });

  it('보내지 못한 그 밖의 까닭(연결 실패)도 알린다', async () => {
    await requestLink(new ApiError('network', 0, {}));
    const why = await screen.findByText(/서버에 연결하지 못했습니다/);
    expect(why.closest('[role="alert"]')).not.toBeNull();
  });

  it('비밀번호도 이메일도 없으면 삭제를 요구할 수 있는 화면으로 잇는다', async () => {
    await requestLink(new ApiError('network', 0, {}));
    // 같은 페이지에 적던 댓글과 이 폼에 적은 이메일이 사라지지 않게 새 창으로 연다
    const remove = document.querySelector<HTMLElement>('[data-kasl-comment-delete]');
    const link = within(remove!).getByRole('link', {
      name: '개인정보 열람·삭제 요구하기 (새 창)',
    });
    expect(link.getAttribute('href')).toBe('/privacy-request');
    expect(link.getAttribute('target')).toBe('_blank');
    expect(screen.queryByText(/본인 요청으로는 삭제할 수 없습니다/)).toBeNull();
  });
});

describe('댓글을 가리키는 링크 (#comment-12)', () => {
  const scrolled: string[] = [];
  const answer = (items: CommentView[], extra: Partial<CommentPage> = {}) => {
    const calls: string[] = [];
    const get = vi.fn((url: string) => {
      calls.push(url);
      return Promise.resolve(
        url.includes('form-token') ? { token: 't' } : { ...page(items), ...extra },
      );
    });
    return { client: fakeClient(get as never), calls };
  };

  beforeEach(() => {
    scrolled.length = 0;
    Element.prototype.scrollIntoView = function (this: Element) {
      scrolled.push(this.id);
    };
  });
  afterEach(() => {
    Reflect.deleteProperty(Element.prototype, 'scrollIntoView');
  });

  it('그 댓글이 있는 쪽을 달라고 하고, 받은 댓글을 화면에 보이며 초점을 옮긴다. 다시 받아도 한 번뿐이다', async () => {
    const { client, calls } = answer([view(9, { replies: [view(12, { parentId: 9 })] })], {
      page: 2,
      pageCount: 3,
    });
    const { container } = renderComments(client, [], '/#comment-12');

    await waitFor(() => {
      expect(document.activeElement).toBe(container.querySelector('#comment-12'));
    });
    expect(calls).toContain('/api/public/comments?type=board-post&id=7&comment=12');
    fireEvent.click(screen.getByRole('button', { name: '방문자9의 댓글에 답글' }));
    expect(scrolled).toEqual(['comment-12']);
    // 다른 쪽으로 옮기면 가리키던 댓글을 놓는다
    fireEvent.click(screen.getByRole('button', { name: /3/ }));
    await waitFor(() => {
      expect(calls).toContain('/api/public/comments?type=board-post&id=7&page=3');
    });
    expect(scrolled).toEqual(['comment-12']);
  });

  it('지워졌거나 볼 수 없는 댓글이면 댓글 제목으로 가고 까닭을 적는다', async () => {
    const { client } = answer([view(1)]);
    const { container } = renderComments(client, [], '/#comment-12');

    // 같은 문장이 aria-live 영역에도 들어간다(영역이 이미 있으면 바로). 화면에 보이는 안내만 찾는다
    await waitFor(() => {
      expect(container.querySelector('[data-kasl-comment-linked="missing"]')?.textContent).toBe(
        '링크가 가리키는 댓글을 찾을 수 없습니다. 삭제되었거나 지금은 볼 수 없는 댓글입니다.',
      );
    });
    expect(document.activeElement).toBe(screen.getByRole('heading', { name: /^댓글/, level: 2 }));
  });

  it('조각이 없거나 댓글을 가리키지 않으면 초점을 옮기지 않는다', async () => {
    const { client, calls } = answer([view(1)]);
    renderComments(client, [], '/#comment-x');

    await screen.findByText('댓글 1');
    expect(scrolled).toEqual([]);
    expect(calls).toContain('/api/public/comments?type=board-post&id=7');
  });
});

describe('회원의 댓글 알림 끄고 켜기', () => {
  const own = (id: number, extra: Partial<CommentView> = {}) =>
    view(id, { mine: true, author: { kind: 'MEMBER', name: '김회원' }, ...extra });

  function renderAsMember(
    notice: CommentPage['notice'],
    items: CommentView[],
    put: ApiClient['put'],
  ) {
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('/pending')
          ? []
          : { ...page(items, { audience: 'MEMBERS', membersAvailable: true }), notice },
      ),
    );
    return renderComments({ ...fakeClient(get as never), put }, [target.type]);
  }
  const saved = () =>
    vi.fn((_url: string, body: { enabled: boolean }) => Promise.resolve({ enabled: body.enabled }));

  it('내 원 댓글에만 끄기 버튼이 있고, 누르면 글자가 켜기로 바뀌며 초점은 버튼에 남고 결과를 알린다', async () => {
    const put = saved();
    const { container } = renderAsMember(
      { all: true, post: null },
      [
        own(1, { replyNotice: true, replies: [own(2, { parentId: 1 })] }),
        view(3, { author: { kind: 'MEMBER', name: '이회원' }, mine: false }),
      ],
      put as never,
    );
    const button = await screen.findByRole('button', { name: '김회원의 댓글 답글 알림 끄기' });
    expect(container.querySelectorAll('[data-kasl-comment-notice]')).toHaveLength(1);
    expect(container.querySelector('[data-kasl-comment-post-notice]')).toBeNull();
    button.focus();
    fireEvent.click(button);
    fireEvent.click(button);

    await screen.findByRole('button', { name: '김회원의 댓글 답글 알림 켜기' });
    expect(document.activeElement).toBe(button);
    expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
      '이 댓글의 답글 알림을 껐습니다.',
    );
    // 긴 목록에서는 제목 아래의 결과가 보이지 않는다: 그 댓글 안에도 적는다
    expect(
      container.querySelector('#comment-1 [data-kasl-comment-notice-result]')?.textContent,
    ).toBe('이 댓글의 답글 알림을 껐습니다.');
    expect(container.querySelectorAll('[data-kasl-comment-notice-result]')).toHaveLength(1);
    expect(put.mock.calls).toEqual([['/api/member/comments/1/notice', { enabled: false }]]);
  });

  it('글쓴이에게는 이 글의 알림 상태와 버튼을 제목 아래에 보이고, 끄고 켠 결과로 문장이 바뀐다', async () => {
    const put = saved();
    const { container } = renderAsMember({ all: true, post: true }, [], put as never);
    const button = await screen.findByRole('button', { name: '이 글의 댓글 알림 끄기' });
    const line = () => container.querySelector('[data-kasl-comment-post-notice]')?.textContent;
    expect(line()).toMatch(/^내가 작성한 글입니다\. 새 댓글이 등록되면/);
    fireEvent.click(button);

    await screen.findByRole('button', { name: '이 글의 댓글 알림 켜기' });
    expect(line()).toMatch(/댓글 알림을 꺼 두었습니다/);
    expect(put.mock.calls).toEqual([
      ['/api/member/comments/post-notice', { type: 'board-post', id: 7, enabled: false }],
    ]);
  });

  it('내 정보에서 모두 꺼 두었으면 버튼 대신 그 사실만 한 번 적는다', async () => {
    const { container } = renderAsMember(
      { all: false, post: true },
      [own(1, { replyNotice: true })],
      saved() as never,
    );
    await screen.findByText(
      '내 정보에서 댓글 알림을 꺼 두어 이 글과 내 댓글의 알림을 보내지 않습니다.',
    );
    expect(container.querySelector('[data-kasl-comment-notice]')).toBeNull();
  });

  it('저장하지 못하면 글자를 바꾸지 않고 까닭을 글로 보인다', async () => {
    const { container } = renderAsMember(
      { all: true, post: null },
      [own(1, { replyNotice: true })],
      vi.fn(() => Promise.reject(new ApiError('server', 500, {}))),
    );
    fireEvent.click(await screen.findByRole('button', { name: '김회원의 댓글 답글 알림 끄기' }));

    await waitFor(() => {
      expect(container.querySelector('[data-kasl-comment-result]')?.textContent).toBe(
        '처리하지 못했습니다. 잠시 뒤에 다시 시도해 주세요.',
      );
    });
    expect(screen.getByRole('button', { name: '김회원의 댓글 답글 알림 끄기' })).toBeDefined();
  });
});

describe('쓰던 댓글을 두고 떠날 때', () => {
  const WRITE =
    '아직 등록하지 않은 댓글이 있습니다. 이 화면에서 나가면 댓글 입력란에 작성한 내용이 삭제됩니다.';
  const EDIT =
    '아직 저장하지 않은 댓글 수정이 있습니다. 이 화면에서 나가면 수정한 내용이 삭제되고, 댓글은 수정하기 전 그대로 남습니다.';
  const member = { audience: 'BOTH', membersAvailable: true } as const;

  /** 앞 화면에서 댓글이 있는 글로 들어온 상태로 그린다 */
  function renderPost(element: () => ReactNode) {
    const Other = () => <p>다른 화면</p>;
    const route = (path: string, page: () => ReactNode): PublicRoute => ({
      path,
      page,
      render: 'prerender',
      title: 't',
      description: 'd',
    });
    const router = createMemoryRouter(
      createPublicRoutes([route('/', element), route('/before', Other)], {
        config: defaultSiteConfig,
        siteName: 'KASL',
        layout: Outlet,
        notFound: Other,
      }),
      { initialEntries: ['/before', '/'], initialIndex: 1 },
    );
    render(
      <QueryClientProvider
        client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
      >
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    return async () => {
      await act(() => router.navigate(-1));
    };
  }
  const post = (items: CommentView[], membersOnly: boolean) => {
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token')
          ? { token: 't' }
          : url.includes('/pending')
            ? []
            : page(items, membersOnly ? member : {}),
      ),
    );
    const client = withTargets(fakeClient(get as never), membersOnly ? ['board-post'] : []);
    return renderPost(() => <Comments target={target} client={client} />);
  };
  const leaving = () => screen.queryByRole('alertdialog');
  const answer = (name: string) => {
    fireEvent.click(within(leaving() as HTMLElement).getByRole('button', { name }));
  };
  const newBody = async () => {
    const form = (await screen.findByRole('button', { name: '댓글 등록' })).closest('form');
    return within(form as HTMLElement).getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
  };

  it('댓글 칸이 비었거나 공백뿐이면 묻지 않는다', async () => {
    const back = post([view(1)], false);
    fireEvent.change(await newBody(), { target: { value: '  ' } });

    await back();

    expect(leaving()).toBeNull();
    expect(screen.getByText('다른 화면')).toBeDefined();
  });

  it.each([
    ['비회원', false],
    ['회원', true],
  ])(
    '%s의 새 댓글: 묻고, [계속 작성]이면 글이 남고 초점이 댓글 칸으로 돌아온다',
    async (_who, membersOnly) => {
      const back = post([view(1)], membersOnly);
      const body = await newBody();
      body.focus();
      fireEvent.change(body, { target: { value: '쓰던 글' } });

      await back();

      expect(leaving()?.textContent).toContain(WRITE);
      answer('계속 작성');
      expect(document.activeElement).toBe(body);
      expect(body.value).toBe('쓰던 글');

      await back();
      answer('나가기');
      expect(await screen.findByText('다른 화면')).toBeDefined();
    },
  );

  it('비회원의 대화상자가 떠 있을 때도 그 위에서 한 번 묻고, Esc는 묻는 창만 닫는다', async () => {
    const back = post([], false);
    await openGuestDialog();

    await back();

    expect(leaving()?.textContent).toContain(WRITE);
    fireEvent.keyDown(leaving() as HTMLElement, { key: 'Escape' });
    expect(leaving()).toBeNull();
    expect(screen.getByRole('dialog', { name: '비회원으로 댓글 등록' })).toBeDefined();
  });

  it('새 댓글과 답글을 함께 쓰고 있어도 대화상자는 하나이고 같은 문구를 되풀이하지 않는다', async () => {
    const back = post([view(1)], false);
    fireEvent.change(await newBody(), { target: { value: '새 댓글' } });
    fireEvent.click(screen.getByRole('button', { name: '방문자1의 댓글에 답글' }));
    const reply = document.querySelector('form[data-kasl-comment-form="reply"]') as HTMLElement;
    fireEvent.change(within(reply).getByRole('textbox', { name: /^댓글/ }), {
      target: { value: '답글' },
    });

    await back();

    expect(screen.getAllByRole('alertdialog')).toHaveLength(1);
    expect(leaving()?.textContent.split(WRITE)).toHaveLength(2);
  });

  it('수정: 고친 글이 있을 때만 묻는다. 비밀번호만 넣었거나 처음 글로 되돌렸으면 묻지 않는다', async () => {
    const back = post([view(1)], false);
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 수정' }));
    const edit = within(document.querySelector('[data-kasl-comment-edit]') as HTMLElement);
    const body = edit.getByRole('textbox', { name: /^댓글/ });
    fireEvent.change(edit.getByLabelText(/^댓글을 작성할 때 정한 비밀번호/), {
      target: { value: 'guest-pass' },
    });
    fireEvent.change(body, { target: { value: '고친 글' } });

    await back();
    expect(leaving()?.textContent).toContain(EDIT);
    expect(leaving()?.textContent).not.toContain(WRITE);
    answer('계속 작성');

    fireEvent.change(body, { target: { value: '댓글 1' } });
    await back();
    expect(screen.getByText('다른 화면')).toBeDefined();
  });

  it('폼을 모아 묻는 화면(내 정보) 안의 수정은 스스로 묻지 않고 그 화면에 알린다', async () => {
    const exposureHidden = { found: [], authorEditedAt: null };
    const items = [myComment(9, { state: 'HIDDEN', exposureHidden, version: 2 })];
    const client = fakeClient(
      vi.fn(() =>
        Promise.resolve({ total: 1, page: 1, pageCount: 1, items, maxLength: 1000 }),
      ) as never,
    );
    const back = renderPost(function Me() {
      const inputs = useUnsavedInputs();
      return (
        <>
          <p>{inputs.any ? '저장하지 않은 입력 있음' : '없음'}</p>
          <UnsavedInputsProvider inputs={inputs}>
            <MyComments client={client} />
          </UnsavedInputsProvider>
        </>
      );
    });
    fireEvent.click(await screen.findByRole('button', { name: /에 작성한 댓글 수정$/ }));
    expect(screen.getByText('없음')).toBeDefined();
    fireEvent.change(await screen.findByRole('textbox'), { target: { value: '고친 글' } });
    expect(screen.getByText('저장하지 않은 입력 있음')).toBeDefined();

    await back();

    expect(leaving()).toBeNull();
  });
});

describe('새 댓글을 쓰는 사이 등록할 수 없게 될 때', () => {
  const KEPT =
    '지금은 댓글을 등록할 수 없습니다. 작성한 내용은 댓글 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.';
  const RESUME =
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 새 창에서 로그인한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.';
  const RESUME_GUEST =
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 회원이면 새 창에서 로그인한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요. 회원으로 로그인할 수 없으면 필요한 내용을 복사해 주세요.';
  const RESUME_TERMS =
    '작성한 댓글은 댓글 입력란에 그대로 있습니다. 새 창에서 변경된 이용약관에 동의한 뒤 이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.';
  const CLOSED = { closed: true, closedMode: 'NEW_ONLY' } as const;
  const NOT_FOUND = new ApiError('not-found', 404, {});
  const UNAUTHORIZED = new ApiError('unauthorized', 401, {});
  const BROKEN = new ApiError('server', 500, {});
  const TERMS = new ApiError('forbidden', 403, { code: 'terms-agreement-required' });

  afterEach(() => {
    // 화면이 남아 있으면 막힌 목록을 다시 받아 표시를 되돌린다
    cleanup();
    act(() => {
      setMemberHint(false);
      setMemberTermsUnagreed(false);
    });
  });

  /** 답을 바꿔 가며 목록을 다시 받을 수 있는 화면. 공개 목록과 회원 목록의 답을 따로 둔다 */
  async function writing(
    answers: { open: CommentPage | ApiError; member?: CommentPage | ApiError },
    { membersOnly = false, text = '쓰던 글' } = {},
  ) {
    const get = vi.fn((url: string) => {
      if (url.includes('form-token')) return Promise.resolve({ token: 't' });
      if (url.includes('/pending')) return Promise.resolve([]);
      const answer = url.startsWith('/api/member/') ? (answers.member ?? NOT_FOUND) : answers.open;
      return answer instanceof ApiError ? Promise.reject(answer) : Promise.resolve(answer);
    });
    const post = vi.fn(() => Promise.reject(new Error('부르지 않는 요청')));
    const { client, container } = renderComments(
      fakeClient(get as never, post),
      membersOnly ? ['board-post'] : [],
    );
    const body = await screen.findByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
    body.focus();
    if (text !== '') fireEvent.change(body, { target: { value: text } });
    const refetch = () => act(() => client.invalidateQueries());
    return { body, refetch, post, container };
  }

  const blocked = () => document.querySelector<HTMLElement>('[data-kasl-comment-blocked]');

  /** 같은 칸이 쓴 글, 초점과 함께 남고, 까닭을 알리며, 등록을 보내지 않는다 */
  async function expectKept(
    { body, post }: Awaited<ReturnType<typeof writing>>,
    reason: string | RegExp,
    next = KEPT,
  ) {
    await waitFor(() => {
      expect(blocked()?.textContent).toMatch(reason);
    });
    expect(blocked()?.getAttribute('role')).toBe('alert');
    expect(blocked()?.textContent).toContain(next);
    if (next !== KEPT && next !== RESUME_GUEST) {
      expect(blocked()?.textContent).not.toContain('복사해 주세요');
    }
    expect(body.isConnected).toBe(true);
    expect(body.value).toBe('쓰던 글');
    expect(document.activeElement).toBe(body);
    const submit = screen.getByRole('button', { name: '댓글 등록' });
    expect(submit.getAttribute('aria-disabled')).toBe('true');
    fireEvent.submit(body.closest('form') as HTMLFormElement);
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(post).not.toHaveBeenCalled();
  }

  const both = { audience: 'BOTH', membersAvailable: true } as const;

  it.each<[string, CommentPage | ApiError, RegExp, string?]>([
    ['새 댓글을 막음', page([view(1)], CLOSED), /관리자가 이 글에 댓글을 작성할 수 없도록/],
    [
      '댓글을 숨김',
      page([], { closed: true, closedMode: 'HIDE_ALL' }),
      /관리자가 이 글의 댓글을 숨기고/,
    ],
    ['댓글을 받지 않음', page([], { audience: 'OFF' }), /볼 수 없거나 댓글을 받지 않습니다/],
    ['글이 없어짐', NOT_FOUND, /볼 수 없거나 댓글을 받지 않습니다/],
    [
      '처리방침이 없음',
      page([view(1)], { guestPrivacyPolicyPending: true }),
      /개인정보 처리방침을 준비하고 있어/,
    ],
    ['이용약관이 없음', page([view(1)], { guestTermsPending: true }), /이용약관이 아직 없어/],
    [
      '회원만 쓰게 바꿈',
      page([view(1)], { ...both, audience: 'MEMBERS' }),
      /이 글에는 회원만 댓글을 작성할 수 있습니다\. 회원으로 로그인하면/,
      RESUME_GUEST,
    ],
    [
      '처리방침이 없어 회원 댓글만 받음',
      page([view(1)], { ...both, guestPrivacyPolicyPending: true }),
      /개인정보 처리방침을 준비하고 있어/,
      RESUME_GUEST,
    ],
  ])('%s: 폼과 쓴 글과 초점이 남고 까닭을 알린다', async (_name, next, reason, how) => {
    const answers: { open: CommentPage | ApiError } = { open: page([view(1)]) };
    const written = await writing(answers);

    answers.open = next;
    await written.refetch();

    await expectKept(written, reason, how);
    // 까닭은 한 번만 적는다
    expect((written.container.textContent.match(new RegExp(reason.source, 'g')) ?? []).length).toBe(
      1,
    );

    // 다시 쓸 수 있게 되면 같은 칸에서 이어서 등록한다
    answers.open = page([view(1)]);
    await written.refetch();
    await waitFor(() => {
      expect(blocked()).toBeNull();
    });
    expect(written.body.isConnected).toBe(true);
    expect(written.body.value).toBe('쓰던 글');
    expect(document.activeElement).toBe(written.body);
    fireEvent.click(screen.getByRole('button', { name: '댓글 등록' }));
    expect(await screen.findByRole('dialog', { name: '비회원으로 댓글 등록' })).toBeDefined();
  });

  it.each<[string, CommentPage | ApiError]>([
    ['새 댓글을 막음', page([view(1)], CLOSED)],
    ['댓글을 숨김', page([], { closed: true, closedMode: 'HIDE_ALL' })],
    ['글이 없어짐', NOT_FOUND],
  ])('%s: 쓴 글이 없으면(공백뿐이어도) 폼을 보이지 않는다', async (_name, next) => {
    const answers: { open: CommentPage | ApiError } = { open: page([view(1)]) };
    const { refetch, container } = await writing(answers, { text: '  ' });
    answers.open = next;
    await refetch();
    await waitFor(() => {
      expect(container.querySelector('form')).toBeNull();
    });
  });

  it('막힌 뒤에 글을 모두 잘라내도 칸과 초점은 남고, 남아 있다는 말만 뺀다', async () => {
    const answers = { open: page([view(1)]) };
    const { body, refetch } = await writing(answers);
    answers.open = page([view(1)], CLOSED);
    await refetch();
    await waitFor(() => {
      expect(blocked()).not.toBeNull();
    });
    fireEvent.change(body, { target: { value: '' } });
    expect(document.activeElement).toBe(body);
    expect(blocked()?.textContent).toContain('지금은 댓글을 등록할 수 없습니다.');
    expect(blocked()?.textContent).not.toContain('그대로 있으니');
  });

  it('로그인이 끝나도 쓴 글이 남고, 새 창의 로그인 링크로 로그인하고 오면 이어서 쓴다', async () => {
    setMemberHint(true);
    const policy = { ...both, audience: 'MEMBERS' } as const;
    const answers: { open: CommentPage; member: CommentPage | ApiError } = {
      open: page([view(1)], policy),
      member: page([view(1)], policy),
    };
    const written = await writing(answers);

    answers.member = UNAUTHORIZED;
    await written.refetch();

    await expectKept(written, /다시 로그인하면 댓글을 작성할 수 있습니다/, RESUME);
    const link = within(blocked() as HTMLElement).getByRole('link', { name: /^로그인/ });
    expect(link.getAttribute('target')).toBe('_blank');

    answers.member = page([view(1)], policy);
    act(() => {
      setMemberHint(true);
    });
    await waitFor(() => {
      expect(blocked()).toBeNull();
    });
    expect(written.body.isConnected).toBe(true);
    expect(written.body.value).toBe('쓰던 글');
  });

  it('로그인이 끝난 뒤 관리자가 댓글을 닫았으면 필요한 내용을 복사하라고 한다', async () => {
    setMemberHint(true);
    const answers: { open: CommentPage; member: CommentPage | ApiError } = {
      open: page([view(1)], { ...both, audience: 'MEMBERS', ...CLOSED }),
      member: page([view(1)], both),
    };
    const written = await writing(answers);
    answers.member = UNAUTHORIZED;
    await written.refetch();
    await expectKept(written, /관리자가 이 글에 댓글을 작성할 수 없도록/);
  });

  it('답글을 쓰는 사이 로그인이 끝나도 남아 있는 답글을 로그인한 뒤 등록하라고 한다', async () => {
    setMemberHint(true);
    const policy = { ...both, audience: 'MEMBERS' } as const;
    const answers: { open: CommentPage; member: CommentPage | ApiError } = {
      open: page([view(1)], policy),
      member: page([view(1)], policy),
    };
    const written = await writing(answers, { text: '' });
    fireEvent.click(screen.getByRole('button', { name: /답글/ }));
    const form = document.querySelector<HTMLElement>(
      '[data-kasl-comment-form="reply"]',
    ) as HTMLElement;
    fireEvent.change(within(form).getByRole('textbox'), { target: { value: '쓰던 답글' } });
    answers.member = UNAUTHORIZED;
    await written.refetch();
    await waitFor(() => {
      expect(blocked()?.textContent).toContain(
        '작성한 답글은 답글 입력란에 그대로 있습니다. 새 창에서 로그인한 뒤 이 화면으로 돌아와 [답글 등록]을 눌러 주세요.',
      );
    });
    expect(blocked()?.textContent).not.toContain('복사해 주세요');
  });

  it('회원만 보는 글에서 로그인이 끝나도 쓴 글이 남는다', async () => {
    setMemberHint(true);
    const answers: { open: ApiError; member: CommentPage | ApiError } = {
      open: NOT_FOUND,
      member: page([view(1)], both),
    };
    const written = await writing(answers, { membersOnly: true });
    answers.member = UNAUTHORIZED;
    await written.refetch();
    await expectKept(written, /회원만 볼 수 있는 댓글입니다/, RESUME);
    expect(document.querySelectorAll('a[href*="/member/login"]')).toHaveLength(1);
  });

  it('비회원만 쓰는 글에서 쓰는 사이 다른 창에서 로그인하면 까닭을 알리고 쓴 글을 남긴다', async () => {
    const guests = { ...both, audience: 'GUESTS' } as const;
    const written = await writing({
      open: page([view(1)], guests),
      member: page([view(1)], guests),
    });
    act(() => {
      setMemberHint(true);
    });
    await expectKept(written, /로그인하지 않은 비회원만/);
  });

  it.each<[string, ApiError, boolean, RegExp, string]>([
    ['서버 오류', BROKEN, false, /댓글 목록을 불러와야/, KEPT],
    ['바뀐 약관 동의', TERMS, true, /변경된 이용약관에 동의하면/, RESUME_TERMS],
  ])('다른 쪽의 목록을 받지 못해도(%s) 쓴 글이 남는다', async (...given) => {
    const [, error, membersOnly, reason, how] = given;
    if (membersOnly) setMemberHint(true);
    const first = { ...page([view(1)], both), pageCount: 2 };
    const answers = { open: first, member: first } as {
      open: CommentPage | ApiError;
      member: CommentPage | ApiError;
    };
    const written = await writing(answers, { membersOnly });
    answers.open = error;
    answers.member = error;
    fireEvent.click(screen.getByRole('button', { name: /2/ }));
    written.body.focus();
    await expectKept(written, reason, how);
  });

  /** 서버의 거절과 그 뒤의 목록을 정하는 비회원의 화면 */
  async function refusedAsGuest(
    kind: 'new' | 'reply',
    next: CommentPage | ApiError,
    code = 'comment-audience',
  ) {
    const answers: { open: CommentPage | ApiError } = { open: page([view(1)], both) };
    const get = vi.fn((url: string) => {
      if (url.includes('form-token')) return Promise.resolve({ token: 't' });
      if (url.startsWith('/api/member/')) {
        return Promise.resolve(
          url.includes('/pending') ? [] : page([view(1)], { ...both, audience: 'MEMBERS' }),
        );
      }
      return answers.open instanceof ApiError
        ? Promise.reject(answers.open)
        : Promise.resolve(answers.open);
    });
    const post = vi.fn((_url: string, _body?: unknown) => {
      answers.open = next;
      return Promise.reject(
        new ApiError('forbidden', 403, {
          code,
          detail: '서버의 말',
        }),
      );
    });
    renderComments(fakeClient(get as never, post));
    await screen.findByRole('button', { name: '댓글 등록' });
    if (kind === 'reply') fireEvent.click(screen.getByRole('button', { name: /댓글에 답글$/ }));
    const form = document.querySelector<HTMLFormElement>(
      `form[data-kasl-comment-form="${kind}"]`,
    ) as HTMLFormElement;
    const body = within(form).getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
    fireEvent.change(body, { target: { value: '쓰던 글' } });
    fireEvent.submit(form);
    await screen.findByRole('dialog');
    fillGuest();
    fireEvent.click(screen.getByRole('button', { name: '등록' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    return { body, form, post };
  }

  it.each(['new', 'reply'] as const)(
    '비회원의 등록이 회원만 쓰는 글이라 거절되면 폼이 막힌 까닭과 새 창의 로그인을 알리고, 로그인하면 그대로 등록된다: %s',
    async (kind) => {
      const { body, form, post } = await refusedAsGuest(
        kind,
        page([view(1)], { ...both, audience: 'MEMBERS' }),
      );
      await waitFor(() => {
        expect(blocked()).not.toBeNull();
      });
      const alert = blocked() as HTMLElement;
      expect(form.contains(alert)).toBe(true);
      expect(alert.textContent).toContain('이 글에는 회원만 댓글을 작성할 수 있습니다.');
      expect(alert.textContent).toContain(
        kind === 'new'
          ? RESUME_GUEST
          : '작성한 답글은 답글 입력란에 그대로 있습니다. 회원이면 새 창에서 로그인한 뒤 이 화면으로 돌아와 [답글 등록]을 눌러 주세요.',
      );
      const link = within(alert).getByRole('link', { name: /^로그인/ });
      expect(link.getAttribute('target')).toBe('_blank');
      expect(body.isConnected).toBe(true);
      expect(body.value).toBe('쓰던 글');
      await waitFor(() => {
        expect(document.activeElement).toBe(body);
      });

      act(() => {
        setMemberHint(true);
      });
      await waitFor(() => {
        expect(blocked()).toBeNull();
      });
      expect(body.value).toBe('쓰던 글');
      fireEvent.submit(form);
      await waitFor(() => {
        expect(post).toHaveBeenCalledTimes(2);
      });
      expect(post.mock.calls[1]).toEqual([
        '/api/member/comments',
        expect.objectContaining({ body: '쓰던 글', writerId: 1 }),
      ]);
    },
  );

  it.each<['new' | 'reply', string, CommentPage | ApiError, RegExp]>([
    ['new', '새 댓글을 막음', page([view(1)], CLOSED), /관리자가 이 글에 댓글을 작성할 수 없도록/],
    [
      'reply',
      '새 댓글을 막음',
      page([view(1)], CLOSED),
      /관리자가 이 글에 댓글을 작성할 수 없도록/,
    ],
    [
      'new',
      '댓글을 숨김',
      page([], { closed: true, closedMode: 'HIDE_ALL' }),
      /관리자가 이 글의 댓글을 숨기고/,
    ],
  ])(
    '비회원의 등록이 관리자가 댓글을 닫아 거절되면 폼이 까닭과 복사하라는 말을 보인다: %s, %s',
    async (kind, _name, next, reason) => {
      const { body, form } = await refusedAsGuest(kind, next, 'comments-closed');
      await waitFor(() => {
        expect(blocked()?.textContent).toMatch(reason);
      });
      expect(form.contains(blocked())).toBe(true);
      expect(blocked()?.textContent).toContain('필요한 내용을 복사해 주세요.');
      expect(within(form).queryByRole('link', { name: /^로그인/ })).toBeNull();
      expect(body.value).toBe('쓰던 글');
      expect(within(form).getByRole('button', { name: /등록$/ }).ariaDisabled).toBe('true');
    },
  );

  it('거절된 뒤 댓글 정책을 다시 받지 못해도 거절된 까닭과 새 창의 로그인을 알린다', async () => {
    const { body, form } = await refusedAsGuest('new', BROKEN);
    const alert = within(form).getByRole('alert');
    expect(alert.textContent).toContain('이 글에는 회원만 댓글을 작성할 수 있습니다.');
    expect(alert.textContent).toContain(RESUME_GUEST);
    expect(within(alert).getByRole('link', { name: /^로그인/ })).toBeDefined();
    expect(body.value).toBe('쓰던 글');
  });
});

describe('회원이 쓰는 사이 로그인이 끝날 때', () => {
  const UNAUTHORIZED = new ApiError('unauthorized', 401, { detail: '로그인이 필요합니다.' });
  const CHANGED =
    '다른 회원이 로그인하여, 앞서 로그인한 회원이 이 화면에서 작성하던 내용을 삭제했습니다.';
  // 알림 영역에도 같은 글이 있고, 앞 테스트의 것이 남아 있을 수도 있다
  const changed = () => screen.findByText(CHANGED, { selector: '[data-kasl-comment-result]' });
  const both = { audience: 'BOTH', membersAvailable: true } as const;
  type Kind = '새 댓글' | '답글' | '수정';
  const KINDS: Kind[] = ['새 댓글', '답글', '수정'];

  beforeEach(() => {
    setMemberHint(true);
  });
  afterEach(() => {
    act(() => {
      setMemberHint(false);
    });
  });

  /** 서버의 세션이 `viewer`의 것인 화면에서 `kind`의 폼에 쓴다. 보내기는 세션이 없으면 401이다 */
  async function start(
    kind: Kind,
    {
      membersOnly = false,
      audience = 'BOTH',
    }: { membersOnly?: boolean; audience?: 'BOTH' | 'MEMBERS' } = {},
  ) {
    const server: {
      viewer: number | null;
      /** 목록의 응답을 붙잡아 두는 약속 */
      held?: Promise<void> | undefined;
      /** 회원의 목록이 500이다 */
      broken?: boolean;
      /** 공개 목록이 500이다 */
      publicBroken?: boolean;
    } = { viewer: 1 };
    const sent: { url: string; body: unknown }[] = [];
    const list = (viewer: number | null): CommentPage => ({
      ...page(
        [
          view(1),
          view(2, {
            author: { kind: 'MEMBER', name: '첫째회원' },
            mine: viewer === null ? null : viewer === 1,
          }),
        ],
        { ...both, audience },
      ),
      viewerId: viewer,
    });
    const get = vi.fn(async (url: string) => {
      if (url.includes('form-token')) return { token: 't' };
      if (url.includes('/reports')) return { rights: [], formal: [] };
      if (!url.startsWith('/api/member/')) {
        if (server.publicBroken === true) throw new ApiError('server', 500, {});
        if (membersOnly) throw new ApiError('not-found', 404, {});
        return list(null);
      }
      if (server.viewer === null) throw UNAUTHORIZED;
      await server.held;
      if (server.broken === true) throw new ApiError('server', 500, {});
      return url.includes('/pending') ? [] : list(server.viewer);
    });
    const send = vi.fn((url: string, body: unknown) => {
      sent.push({ url, body });
      if (server.viewer === null) return Promise.reject(UNAUTHORIZED);
      return Promise.reject(
        server.viewer === 1
          ? new ApiError('server', 500, {})
          : new ApiError('conflict', 409, { code: 'writer-changed', detail: '회원이 다릅니다.' }),
      );
    });
    const rendered = renderComments(
      { ...fakeClient(get as never, send), put: send },
      membersOnly ? ['board-post'] : [],
    );
    await screen.findByRole('button', { name: '첫째회원의 댓글 수정' });
    if (kind === '답글') {
      fireEvent.click(screen.getByRole('button', { name: '방문자1의 댓글에 답글' }));
    } else if (kind === '수정') {
      fireEvent.click(screen.getByRole('button', { name: '첫째회원의 댓글 수정' }));
    }
    const boxes = screen.getAllByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
    const body = (kind === '새 댓글' ? boxes.at(-1) : boxes[0]) as HTMLTextAreaElement;
    body.focus();
    fireEvent.change(body, { target: { value: '앞 회원이 쓰던 글' } });
    const submit = () => {
      fireEvent.submit(body.closest('form') as HTMLFormElement);
    };
    return { ...rendered, server, sent, body, submit };
  }

  const notice = () => document.querySelector<HTMLElement>('[data-kasl-comment-signed-out]');

  /** 쓴 글이 그대로이고, 새 창에서 로그인하는 길을 한 번만 알린다 */
  function expectNotice(body: HTMLTextAreaElement, kind: Kind) {
    expect(body.isConnected).toBe(true);
    expect(body.value).toBe('앞 회원이 쓰던 글');
    const form = body.closest('form') as HTMLElement;
    const shown = notice() as HTMLElement;
    expect(form.contains(shown)).toBe(true);
    expect(document.querySelectorAll('[data-kasl-comment-signed-out]')).toHaveLength(1);
    const link = within(shown).getByRole('link', { name: /^로그인/ });
    expect(link.getAttribute('target')).toBe('_blank');
    if (kind === '수정') {
      expect(shown.textContent).toContain('수정한 내용을 저장할 수 없습니다');
    } else {
      const name = kind === '답글' ? '답글' : '댓글';
      expect(shown.textContent).toContain(`비회원으로 등록하려면 아래 [${name} 등록]을`);
      expect(shown.textContent).toContain('회원으로 등록하려면 새 창에서 로그인한 뒤');
    }
  }

  it.each(KINDS)(
    '다른 탭에서 로그아웃하면 쓴 글을 남기고 고를 수 있는 길을 알린다: %s',
    async (kind) => {
      const { body, server, sent } = await start(kind);
      server.viewer = null;
      act(() => {
        setMemberHint(false);
      });
      await waitFor(() => {
        expect(notice()).not.toBeNull();
      });
      expectNotice(body, kind);
      expect(document.activeElement).toBe(body);
      expect(sent).toEqual([]);
      // 회원의 댓글을 고치던 폼이 비회원의 비밀번호를 묻지 않는다
      if (kind === '수정') expect(document.querySelector('input[type="password"]')).toBeNull();
    },
  );

  it.each(KINDS)('서버의 세션만 끝났으면 보낼 때 알리고 회원 표시를 지운다: %s', async (kind) => {
    const { body, server, submit } = await start(kind);
    server.viewer = null;
    submit();
    await waitFor(() => {
      expect(notice()).not.toBeNull();
    });
    expectNotice(body, kind);
    expect(hasMemberHint()).toBe(false);
    // 서버의 말만 되풀이하지 않는다
    expect(screen.queryByText('로그인이 필요합니다.')).toBeNull();
  });

  it.each(KINDS)('같은 회원이 다시 로그인하면 안내를 거두고 이어서 보낸다: %s', async (kind) => {
    const { body, server, sent, submit } = await start(kind);
    server.viewer = null;
    submit();
    await waitFor(() => {
      expect(notice()).not.toBeNull();
    });
    server.viewer = 1;
    act(() => {
      setMemberHint(true);
    });
    await waitFor(() => {
      expect(notice()).toBeNull();
    });
    expect(body.isConnected).toBe(true);
    expect(body.value).toBe('앞 회원이 쓰던 글');
    submit();
    await waitFor(() => {
      expect(sent).toHaveLength(2);
    });
    expect(sent[1]?.url).toContain('/api/member/comments');
    if (kind !== '수정') expect(sent[1]?.body).toMatchObject({ writerId: 1 });
  });

  it.each(KINDS)('다른 회원이 로그인하면 앞 회원이 쓰던 글을 지우고 알린다: %s', async (kind) => {
    const { body, server, sent } = await start(kind);
    server.viewer = null;
    act(() => {
      setMemberHint(false);
    });
    await waitFor(() => {
      expect(notice()).not.toBeNull();
    });
    server.viewer = 2;
    act(() => {
      setMemberHint(true);
    });
    await changed();
    expect(body.isConnected).toBe(false);
    expect(document.body.textContent).not.toContain('앞 회원이 쓰던 글');
    for (const box of screen.getAllByRole<HTMLTextAreaElement>('textbox')) {
      expect(box.value).toBe('');
    }
    expect(notice()).toBeNull();
    expect(sent).toEqual([]);
  });

  it('회원만 보는 글에서도 다른 회원이 로그인하면 앞 회원이 쓰던 글을 지운다', async () => {
    const { body, server } = await start('새 댓글', { membersOnly: true });
    server.viewer = null;
    act(() => {
      setMemberHint(false);
    });
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-comment-blocked]')).not.toBeNull();
    });
    expect(body.value).toBe('앞 회원이 쓰던 글');
    server.viewer = 2;
    act(() => {
      setMemberHint(true);
    });
    await changed();
    expect(body.isConnected).toBe(false);
  });

  const concealed = () => document.querySelector<HTMLElement>('[data-kasl-comment-concealed]');
  /** 글이 화면에 보이는지(가린 폼은 자리만 남기거나 통째로 숨긴다) */
  const seen = (box: HTMLElement) =>
    box.isConnected &&
    box.closest('[hidden]') === null &&
    getComputedStyle(box).visibility !== 'hidden';
  const live = () => document.querySelector('[data-kasl-live]')?.textContent ?? '';
  const CASES = KINDS.flatMap((kind) =>
    [false, true].map((membersOnly) => ({ kind, membersOnly })),
  );

  /** 로그인이 끝난 것을 화면이 안 뒤에 `next`가 다시 로그인한다 */
  async function signInAgain(
    { server }: { server: { viewer: number | null } },
    next: number,
    ready: () => Promise<unknown> = () =>
      screen.findAllByText(/로그인이 끝났습니다|로그인이 끝나 수정한|회원만 볼 수 있는 댓글/),
  ) {
    server.viewer = null;
    act(() => {
      setMemberHint(false);
    });
    await ready();
    server.viewer = next;
    act(() => {
      setMemberHint(true);
    });
  }

  function hold(server: { held?: Promise<void> | undefined }): () => Promise<void> {
    let release: () => void = () => undefined;
    server.held = new Promise((resolve) => {
      release = resolve;
    });
    return async () => {
      server.held = undefined;
      await act(async () => {
        release();
        await Promise.resolve();
      });
    };
  }

  it.each(CASES)(
    '누가 로그인했는지 응답이 늦으면 바로 가리고, 같은 회원이면 글과 초점이 돌아온다: $kind (회원만 보는 글: $membersOnly)',
    async ({ kind, membersOnly }) => {
      const started = await start(kind, { membersOnly });
      const { body, server, sent } = started;
      const release = hold(server);
      await signInAgain(started, 1);
      // 글은 바로 가리고, 안내는 바로 나오지 않는다
      expect(body.isConnected).toBe(true);
      expect(seen(body)).toBe(false);
      expect(concealed()).toBeNull();
      expect(live()).not.toContain('확인하는 중');
      expect(document.activeElement).not.toBe(body);

      await waitFor(() => {
        expect(concealed()?.textContent).toContain('작성한 회원인지 확인하는 중입니다.');
      });
      expect(concealed()?.textContent).not.toContain('약관');
      // 낭독기에는 안내를 그린 뒤에 알린다
      await waitFor(() => {
        expect(live()).toContain('작성한 회원인지 확인하는 중입니다.');
      });
      expect(seen(body)).toBe(false);

      await release();
      await waitFor(() => {
        expect(seen(body)).toBe(true);
      });
      expect(concealed()).toBeNull();
      expect(body.value).toBe('앞 회원이 쓰던 글');
      expect(document.activeElement).toBe(body);
      expect(sent).toEqual([]);
    },
  );

  it.each(CASES)(
    '누가 로그인했는지 응답이 늦어도 다른 회원에게 앞 회원의 글을 보이지 않고 지운다: $kind (회원만 보는 글: $membersOnly)',
    async ({ kind, membersOnly }) => {
      const started = await start(kind, { membersOnly });
      const release = hold(started.server);
      await signInAgain(started, 2);
      expect(seen(started.body)).toBe(false);
      await release();
      await changed();
      expect(started.body.isConnected).toBe(false);
      expect(concealed()).toBeNull();
      expect(document.body.textContent).not.toContain('앞 회원이 쓰던 글');
      expect(started.sent).toEqual([]);
    },
  );

  it('바로 확인되면 안내를 보이거나 읽지 않는다', async () => {
    const started = await start('새 댓글');
    const shown: string[] = [];
    const observer = new MutationObserver(() => {
      if (concealed() !== null || live().includes('작성한 회원에게만')) shown.push('안내');
    });
    observer.observe(document.body, { childList: true, subtree: true, characterData: true });
    await signInAgain(started, 1);
    expect(seen(started.body)).toBe(false);
    await waitFor(() => {
      expect(seen(started.body)).toBe(true);
    });
    observer.disconnect();
    expect(document.activeElement).toBe(started.body);
    expect(shown).toEqual([]);
  });

  it.each(CASES)(
    '확인하지 못하면(500) 가린 채로 알리고, [다시 확인하기]로 확인되면 글이 돌아온다: $kind (회원만 보는 글: $membersOnly)',
    async ({ kind, membersOnly }) => {
      const started = await start(kind, { membersOnly });
      const { body, server } = started;
      server.broken = true;
      await signInAgain(started, 1);
      await waitFor(() => {
        expect(concealed()?.textContent).toContain('작성한 회원인지 확인하지 못했습니다.');
      });
      expect(seen(body)).toBe(false);
      expect(body.isConnected).toBe(true);
      server.broken = false;
      fireEvent.click(screen.getByRole('button', { name: '다시 확인하기' }));
      await waitFor(() => {
        expect(seen(body)).toBe(true);
      });
      expect(body.value).toBe('앞 회원이 쓰던 글');
      expect(document.activeElement).toBe(body);
    },
  );

  it.each(CASES)(
    '확인하지 못한 회원이 다른 회원으로 확인되면 가린 글을 지운다: $kind (회원만 보는 글: $membersOnly)',
    async ({ kind, membersOnly }) => {
      const started = await start(kind, { membersOnly });
      started.server.broken = true;
      await signInAgain(started, 2);
      await waitFor(() => {
        expect(concealed()).not.toBeNull();
      });
      expect(seen(started.body)).toBe(false);
      started.server.broken = false;
      fireEvent.click(screen.getByRole('button', { name: '다시 확인하기' }));
      await changed();
      expect(started.body.isConnected).toBe(false);
    },
  );

  it('로그인이 끝난 뒤 공개 목록도 받지 못했으면, 이어 보이던 앞 회원의 목록으로 같은 회원이라고 여기지 않는다', async () => {
    const started = await start('새 댓글');
    started.server.publicBroken = true;
    started.server.broken = true;
    await signInAgain(started, 2, () => screen.findByText(/^댓글을 불러오지 못했습니다/));
    expect(seen(started.body)).toBe(false);
    await waitFor(() => {
      expect(concealed()?.textContent).toContain('확인하지 못했습니다');
    });
    expect(seen(started.body)).toBe(false);
  });

  describe('신고 대화상자', () => {
    async function reporting() {
      const started = await start('새 댓글');
      fireEvent.change(started.body, { target: { value: '' } });
      fireEvent.click(screen.getByRole('button', { name: '방문자1의 댓글 신고' }));
      const dialog = await screen.findByRole('dialog');
      const detail = within(dialog).getByRole<HTMLTextAreaElement>('textbox', {
        name: /^자세한|내용/,
      });
      detail.focus();
      fireEvent.change(detail, { target: { value: '앞 회원이 적던 신고' } });
      return { ...started, dialog, detail };
    }
    const signedOut = () =>
      waitFor(() => {
        expect(document.querySelector('[data-kasl-comment-delete-request]')).not.toBeNull();
      });

    it.each([
      ['같은 회원', 1],
      ['다른 회원', 2],
    ] as const)(
      '확인하지 못하는 동안 신고 내용과 누구의 댓글인지를 가린다: %s',
      async (_name, next) => {
        const started = await reporting();
        const { dialog, detail, server } = started;
        server.broken = true;
        await signInAgain(started, next, signedOut);
        expect(seen(detail)).toBe(false);
        expect(dialog.textContent).not.toContain('방문자1');
        await waitFor(() => {
          expect(within(dialog).getByText(/확인하지 못했습니다/)).toBeDefined();
        });
        expect(within(dialog).getByRole('button', { name: '닫기' })).toBeDefined();
        expect(dialog.contains(document.activeElement)).toBe(true);
        expect(seen(detail)).toBe(false);

        server.broken = false;
        fireEvent.click(within(dialog).getByRole('button', { name: '다시 확인하기' }));
        if (next === 1) {
          await waitFor(() => {
            expect(seen(detail)).toBe(true);
          });
          expect(detail.value).toBe('앞 회원이 적던 신고');
          expect(document.activeElement).toBe(detail);
          expect(dialog.textContent).toContain('방문자1의 댓글 신고');
        } else {
          await changed();
          expect(screen.queryByRole('dialog')).toBeNull();
          expect(detail.isConnected).toBe(false);
        }
      },
    );
  });

  it('회원만 쓰는 글이면 비회원으로 등록하는 길을 말하지 않는다', async () => {
    const { body, server, submit } = await start('새 댓글', { audience: 'MEMBERS' });
    server.viewer = null;
    submit();
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-comment-blocked]')?.textContent).toContain(
        '로그인이 끝났습니다. 다시 로그인하면 댓글을 작성할 수 있습니다.',
      );
    });
    expect(body.value).toBe('앞 회원이 쓰던 글');
    expect(document.body.textContent).not.toContain('비회원으로 등록하려면');
    expect(document.querySelectorAll('a[href*="/member/login"][target="_blank"]')).toHaveLength(1);
  });

  it('로그인한 채로 회원이 바뀐 것을 서버가 알리면(409) 목록을 다시 받아 앞 회원의 글을 지운다', async () => {
    const { server, submit, sent, body } = await start('새 댓글');
    server.viewer = 2;
    submit();
    await changed();
    expect(sent).toEqual([
      { url: '/api/member/comments', body: expect.objectContaining({ writerId: 1 }) as unknown },
    ]);
    expect(body.isConnected).toBe(false);
  });
});

describe('쓰던 답글이나 고치던 댓글의 폼을 닫을 때', () => {
  const REPLY =
    '아직 등록하지 않은 답글이 있습니다. 답글 작성을 닫으면 답글 입력란에 작성한 내용이 삭제됩니다.';
  const EDIT =
    '아직 저장하지 않은 댓글 수정이 있습니다. 댓글 수정을 닫으면 수정한 내용이 삭제되고, 댓글은 수정하기 전 그대로 남습니다.';
  const two = [view(1), view(2)];
  const member = { audience: 'BOTH', membersAvailable: true } as const;

  const show = (items: CommentView[] = two, asMember = false, extra: Partial<CommentPage> = {}) => {
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token')
          ? { token: 't' }
          : url.includes('/pending')
            ? []
            : { ...page(items, asMember ? member : {}), ...extra },
      ),
    );
    const post = vi.fn();
    renderComments(fakeClient(get as never, post as never), asMember ? ['board-post'] : []);
    return { get, post };
  };
  const button = (name: string) => screen.getByRole('button', { name });
  const asked = () => screen.queryByRole('alertdialog');
  const answer = (name: string) => {
    fireEvent.click(within(asked() as HTMLElement).getByRole('button', { name }));
  };
  const form = (kind: 'reply' | 'new') =>
    document.querySelector<HTMLElement>(`form[data-kasl-comment-form="${kind}"]`);
  const body = (scope: HTMLElement | null) =>
    within(scope as HTMLElement).getByRole<HTMLTextAreaElement>('textbox', { name: /^댓글/ });
  const write = async (text: string, name = '방문자1의 댓글에 답글') => {
    fireEvent.click(await screen.findByRole('button', { name }));
    fireEvent.change(body(form('reply')), { target: { value: text } });
    return body(form('reply'));
  };

  it.each([
    ['비회원', false],
    ['회원', true],
  ])(
    '%s의 답글: [취소]와 Esc가 묻고, 계속 작성하면 글과 커서 자리가 그대로이며, 지우면 닫고 [답글]로 돌아간다',
    async (_who, asMember) => {
      show(two, asMember);
      const reply = await write('쓰던 답글');
      reply.setSelectionRange(2, 3);

      fireEvent.click(within(form('reply') as HTMLElement).getByRole('button', { name: '취소' }));
      expect(asked()?.textContent).toContain(REPLY);
      expect(document.activeElement?.textContent).toBe('계속 작성');
      answer('계속 작성');
      expect(asked()).toBeNull();
      expect(document.activeElement).toBe(reply);
      expect([reply.value, reply.selectionStart, reply.selectionEnd]).toEqual(['쓰던 답글', 2, 3]);

      fireEvent.keyDown(reply, { key: 'Escape' });
      fireEvent.keyDown(asked() as HTMLElement, { key: 'Escape' });
      expect(asked()).toBeNull();
      expect(document.activeElement).toBe(reply);

      fireEvent.keyDown(reply, { key: 'Escape' });
      answer('삭제하고 닫기');
      expect(asked()).toBeNull();
      expect(form('reply')).toBeNull();
      expect(document.activeElement).toBe(button('방문자1의 댓글에 답글'));
    },
  );

  it('비었거나 공백뿐이면 묻지 않고 닫는다', async () => {
    show();
    fireEvent.keyDown(await write('  '), { key: 'Escape' });
    expect(asked()).toBeNull();
    expect(form('reply')).toBeNull();
  });

  it('한글을 조합하는 중의 Esc는 입력기의 것이라 묻지도 닫지도 않는다', async () => {
    show();
    const reply = await write('');
    fireEvent.keyDown(reply, { key: 'Escape', isComposing: true });
    fireEvent.keyDown(reply, { key: 'Escape', keyCode: 229 });
    expect(asked()).toBeNull();
    expect(form('reply')).not.toBeNull();
  });

  it('다른 댓글의 [답글]을 열면 묻고, 지우기로 하면 그 답글 폼이 바로 열려 초점을 받는다', async () => {
    show();
    const reply = await write('쓰던 답글');
    const other = '방문자2의 댓글에 답글';

    fireEvent.click(button(other));
    answer('계속 작성');
    expect(document.activeElement).toBe(reply);
    expect(button(other).getAttribute('aria-expanded')).toBe('false');

    fireEvent.click(button(other));
    answer('삭제하고 닫기');
    expect(button(other).getAttribute('aria-expanded')).toBe('true');
    expect(body(form('reply')).value).toBe('');
    expect(document.activeElement).toBe(body(form('reply')));
    expect(asked()).toBeNull();
  });

  it('쓰던 답글이 있을 때 연 버튼을 다시 누르거나 쪽을 옮겨도 묻는다', async () => {
    const { get } = show(two, false, { pageCount: 2 });
    await write('쓰던 답글');

    fireEvent.click(button('방문자1의 댓글에 답글'));
    expect(asked()?.textContent).toContain(REPLY);
    answer('계속 작성');

    const pages = within(screen.getByRole('navigation', { name: /댓글/ }));
    const before = get.mock.calls.length;
    const second = () => pages.getByRole('button', { name: '2페이지' });
    fireEvent.click(second());
    expect(asked()?.textContent).toContain(REPLY);
    expect(get.mock.calls.length).toBe(before);
    answer('삭제하고 닫기');
    await waitFor(() => {
      expect(get.mock.calls.length).toBeGreaterThan(before);
    });
    expect(form('reply')).toBeNull();
  });

  it('신고 대화상자를 열거나 새 댓글을 등록해도 쓰던 답글은 남고 묻지 않는다', async () => {
    const { post } = show(two, true);
    const reply = await write('쓰던 답글');

    fireEvent.click(button('방문자2의 댓글 신고'));
    const report = await screen.findByRole('dialog', { name: '방문자2의 댓글 신고' });
    expect(asked()).toBeNull();
    fireEvent.keyDown(report, { key: 'Escape' });
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(document.activeElement).toBe(button('방문자2의 댓글 신고'));
    expect(reply.isConnected).toBe(true);

    post.mockResolvedValue({ id: 9, status: 'PUBLISHED', comment: view(9), version: 0 });
    fireEvent.change(body(form('new')), { target: { value: '새 댓글' } });
    fireEvent.click(button('댓글 등록'));
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-9');
    });
    expect(reply.isConnected).toBe(true);
    expect(reply.value).toBe('쓰던 답글');
  });

  it('묻는 사이 답글이 등록되면 물음을 거두고 초점을 잃지 않는다', async () => {
    const { post } = show(two, true);
    await write('쓰던 답글');
    let done: (receipt: CommentReceipt) => void = () => undefined;
    post.mockReturnValue(
      new Promise<CommentReceipt>((resolve) => {
        done = resolve;
      }),
    );
    fireEvent.click(button('답글 등록'));
    fireEvent.click(within(form('reply') as HTMLElement).getByRole('button', { name: '취소' }));
    expect(asked()).not.toBeNull();

    await act(async () => {
      done({ id: 9, status: 'PUBLISHED', comment: view(9), version: 0 } as CommentReceipt);
      await Promise.resolve();
    });

    await waitFor(() => {
      expect(asked()).toBeNull();
    });
    expect(form('reply')).toBeNull();
    expect(document.activeElement).not.toBe(document.body);
  });

  it('수정: 고친 글이 있을 때만 묻고, 지우면 처음 글이 남고 [수정]으로 돌아간다', async () => {
    show();
    fireEvent.click(await screen.findByRole('button', { name: '방문자1의 댓글 수정' }));
    const edit = document.querySelector<HTMLElement>('[data-kasl-comment-edit]');
    fireEvent.change(
      within(edit as HTMLElement).getByLabelText(/^댓글을 작성할 때 정한 비밀번호/),
      {
        target: { value: 'guest-pass' },
      },
    );
    fireEvent.change(body(edit), { target: { value: '고친 글' } });

    fireEvent.click(button('방문자2의 댓글에 답글'));
    expect(asked()?.textContent).toContain(EDIT);
    answer('계속 작성');
    expect(document.activeElement).toBe(body(edit));
    expect(body(edit).value).toBe('고친 글');

    fireEvent.keyDown(body(edit), { key: 'Escape' });
    answer('삭제하고 닫기');
    expect(document.querySelector('[data-kasl-comment-edit]')).toBeNull();
    expect(document.activeElement).toBe(button('방문자1의 댓글 수정'));
    expect(document.getElementById('comment-1')?.textContent).toContain('댓글 1');

    fireEvent.click(button('방문자1의 댓글 수정'));
    fireEvent.click(button('취소'));
    expect(asked()).toBeNull();
  });

  it.each([
    ['목록에서 빠져도', []],
    ['관리자가 가려 자리만 남아도', [view(1, { state: 'HIDDEN', body: null })]],
  ] as [string, CommentView[]][])(
    '답글을 쓰는 사이 원 댓글이 %s 쓴 답글이 남고, 원 댓글의 내용 대신 까닭을 보인다. 닫으면 제목으로 간다',
    async (_how, left) => {
      let items = [view(1), view(2)];
      const get = vi.fn((url: string) =>
        Promise.resolve(url.includes('form-token') ? { token: 't' } : page(items)),
      );
      const { client } = renderComments(fakeClient(get as never));
      const reply = await write('쓰던 답글');
      reply.focus();
      items = [...left, view(2)];
      await act(async () => {
        await client.invalidateQueries({ queryKey: ['/api/public/comments'] });
      });

      const gone = await screen.findByText(
        /^답글을 작성하던 댓글이 지금은 목록에 표시되지 않습니다/,
        {
          selector: 'p',
        },
      );
      expect(gone.id).toBe('comment-1');
      expect(screen.queryByText('댓글 1')).toBeNull();
      expect(reply.isConnected).toBe(true);
      expect(reply.value).toBe('쓰던 답글');
      expect(document.activeElement).toBe(reply);

      fireEvent.keyDown(reply, { key: 'Escape' });
      answer('삭제하고 닫기');
      expect(form('reply')).toBeNull();
      expect(document.querySelector('[data-kasl-comment-parent-gone]')).toBeNull();
      expect(document.activeElement?.textContent).toMatch(/^댓글/);
    },
  );

  it('쓰던 답글이 있을 때 등록한 내 댓글로 가는 링크를 누르면 그쪽을 받기 전에 묻는다', async () => {
    Element.prototype.scrollIntoView = () => undefined;
    const key = 'kasl.comment.pending.board-post:7';
    onTestFinished(() => {
      Reflect.deleteProperty(Element.prototype, 'scrollIntoView');
      sessionStorage.removeItem(key);
    });
    sessionStorage.setItem(
      key,
      JSON.stringify([
        {
          id: 50,
          parentId: null,
          nickname: '손님',
          body: '쓴 글',
          createdAt: '2026-12-01T01:00:00Z',
          edited: false,
          emailGiven: false,
          version: 0,
          savedAt: Date.now() - 1000,
          stateToken: 'state-50',
          state: 'PENDING',
        },
      ]),
    );
    const get = vi.fn((url: string) =>
      Promise.resolve(
        url.includes('form-token')
          ? { token: 't' }
          : page(url.includes('comment=50') ? [view(50)] : two),
      ),
    );
    const post = vi.fn(() => Promise.resolve({ items: [{ id: 50, state: 'PUBLISHED' }] }));
    renderComments(fakeClient(get as never, post as never));
    const link = await screen.findByRole('link', { name: /등록한 내 댓글로 이동$/ });
    const reply = await write('쓰던 답글');
    const moved = () => get.mock.calls.some(([url]) => url.includes('comment=50'));

    fireEvent.click(link);
    expect(asked()?.textContent).toContain(REPLY);
    answer('계속 작성');
    expect(moved()).toBe(false);
    expect(document.activeElement).toBe(reply);

    fireEvent.click(link);
    answer('삭제하고 닫기');
    await waitFor(() => {
      expect(document.activeElement?.id).toBe('comment-50');
    });
    expect(form('reply')).toBeNull();
  });

  it('내 정보의 "내가 작성한 댓글": 고치던 댓글을 삭제하면 수정 폼도 닫힌다', async () => {
    const exposureHidden = { found: [], authorEditedAt: null };
    let items = [myComment(9, { state: 'HIDDEN', exposureHidden, version: 2 })];
    const get = vi.fn(() =>
      Promise.resolve({ total: 1, page: 1, pageCount: 1, items, maxLength: 1000 }),
    );
    const remove = vi.fn(() => {
      items = [];
      return Promise.resolve(undefined);
    });
    renderMyComments({ ...fakeClient(get as never), delete: remove as never });
    fireEvent.click(await screen.findByRole('button', { name: /에 작성한 댓글 수정$/ }));
    fireEvent.change(await screen.findByRole('textbox'), { target: { value: '고친 글' } });

    fireEvent.click(screen.getByRole('button', { name: /에 작성한 댓글 삭제$/ }));
    answer('삭제');

    await waitFor(() => {
      expect(document.querySelector('[data-kasl-comment-mine-item]')).toBeNull();
    });
    expect(screen.queryByRole('textbox')).toBeNull();
    expect(asked()).toBeNull();
  });

  it('내 정보의 "내가 작성한 댓글": 고친 글이 있으면 [취소]가 묻는다', async () => {
    const exposureHidden = { found: [], authorEditedAt: null };
    const items = [myComment(9, { state: 'HIDDEN', exposureHidden, version: 2 })];
    renderMyComments(
      fakeClient(
        vi.fn(() =>
          Promise.resolve({ total: 1, page: 1, pageCount: 1, items, maxLength: 1000 }),
        ) as never,
      ),
    );
    const edit = () => screen.findByRole('button', { name: /에 작성한 댓글 수정$/ });
    fireEvent.click(await edit());
    const text = await screen.findByRole('textbox');
    fireEvent.change(text, { target: { value: '고친 글' } });

    fireEvent.click(button('취소'));
    expect(asked()?.textContent).toContain(EDIT);
    answer('계속 작성');
    expect(document.activeElement).toBe(text);
    fireEvent.click(button('취소'));
    answer('삭제하고 닫기');
    expect(screen.queryByRole('textbox')).toBeNull();
    expect(document.activeElement).toBe(await edit());
  });
});

describe('답글이나 수정을 쓰는 사이 목록이 보이지 않게 될 때', () => {
  const HIDDEN = { closed: true, closedMode: 'HIDE_ALL' } as const;
  const both = { audience: 'BOTH', membersAvailable: true } as const;
  const my = (id: number) => ({
    author: { kind: 'MEMBER' as const, name: `방문자${id}` },
    mine: true,
  });
  const items = () => [
    view(1, {
      body: '숨길 원 댓글',
      replies: [view(3, { parentId: 1, body: '내 답글', ...my(3) })],
    }),
    view(2, { body: '내 댓글', ...my(2) }),
  ];
  type Kind = '답글' | '수정' | '답글의 수정';
  const KINDS: Kind[] = ['답글', '수정', '답글의 수정'];

  beforeEach(() => {
    setMemberHint(true);
  });
  afterEach(() => {
    cleanup();
    act(() => {
      setMemberHint(false);
    });
  });

  async function start(kind: Kind, { membersOnly = false, text = '쓰던 글' } = {}) {
    const server: { answer: CommentPage | ApiError } = { answer: page(items(), both) };
    const put = vi.fn(() =>
      Promise.resolve({ id: 2, status: 'PUBLISHED', comment: null, version: 1, stateToken: null }),
    );
    const { client } = renderComments(
      {
        ...fakeClient(((url: string) => {
          if (url.includes('/pending')) return Promise.resolve([]);
          return server.answer instanceof ApiError
            ? Promise.reject(server.answer)
            : Promise.resolve(server.answer);
        }) as never),
        put: put as never,
      },
      membersOnly ? ['board-post'] : [],
    );
    const name = {
      답글: '방문자1의 댓글에 답글',
      수정: '방문자2의 댓글 수정',
      '답글의 수정': '방문자3의 댓글 수정',
    }[kind];
    fireEvent.click(await screen.findByRole('button', { name }));
    const form = () =>
      document.querySelector<HTMLFormElement>(
        '[data-kasl-comment-form="reply"], [data-kasl-comment-edit]',
      );
    const box = within(form() as HTMLElement).getByRole<HTMLTextAreaElement>('textbox');
    box.focus();
    if (text !== '') fireEvent.change(box, { target: { value: text } });
    const answer = async (next: CommentPage | ApiError) => {
      server.answer = next;
      await act(() => client.invalidateQueries());
    };
    return { box, form, answer, put };
  }
  const note = () => document.querySelector('[data-kasl-comment-unlisted]');

  function expectKept(box: HTMLTextAreaElement) {
    expect(box.isConnected).toBe(true);
    expect(box.value).toBe('쓰던 글');
    expect(document.activeElement).toBe(box);
    // 숨긴 댓글은 내용을 드러내지 않고, 어느 댓글이었는지만 알린다
    expect(document.querySelectorAll('article')).toHaveLength(0);
    expect(document.body.textContent).not.toContain('숨길 원 댓글');
    expect(note()?.textContent).toMatch(/2026/);
  }

  it.each(KINDS)(
    '관리자가 기존 댓글도 숨기면 쓴 글과 초점을 남기고, 다시 열면 이어서 쓴다: %s',
    async (kind) => {
      const { box, form, answer } = await start(kind);
      await answer(page([], { ...both, ...HIDDEN }));
      await waitFor(() => {
        expect(note()).not.toBeNull();
      });
      expectKept(box);
      expect(document.body.textContent.match(/관리자가 이 글의 댓글을 숨기고/g)).toHaveLength(1);
      const submit = within(form() as HTMLElement).getByRole('button', { name: /등록|저장/ });
      if (kind === '답글') {
        expect(note()?.textContent).toContain('방문자1의 댓글(');
        expect(within(form() as HTMLElement).getByRole('alert').textContent).toContain(
          '작성한 내용은 답글 입력란에 그대로 있으니 필요한 내용을 복사해 주세요.',
        );
        expect(submit.getAttribute('aria-disabled')).toBe('true');
      } else {
        expect(note()?.textContent).toContain('지금도 저장할 수 있습니다.');
        expect(submit.getAttribute('aria-disabled')).toBeNull();
      }

      await answer(page(items(), both));
      await waitFor(() => {
        expect(note()).toBeNull();
      });
      expect(box.isConnected).toBe(true);
      expect(box.value).toBe('쓰던 글');
      expect(document.activeElement).toBe(box);
      expect(screen.getByText('숨길 원 댓글')).toBeDefined();
    },
  );

  it('숨긴 동안 저장한 수정은 결과를 글로 남기고 댓글 제목으로 초점을 옮긴다', async () => {
    const { form, answer, put } = await start('수정');
    await answer(page([], { ...both, ...HIDDEN }));
    await waitFor(() => {
      expect(note()).not.toBeNull();
    });
    fireEvent.submit(form() as HTMLFormElement);
    await waitFor(() => {
      expect(form()).toBeNull();
    });
    expect(put).toHaveBeenCalledTimes(1);
    expect(document.querySelector('[data-kasl-comment-result]')?.textContent).toContain(
      '수정했습니다',
    );
    expect(document.activeElement).toBe(screen.getByRole('heading', { level: 2 }));
  });

  it.each(KINDS)('쓰던 것이 없으면 폼을 남기지 않는다: %s', async (kind) => {
    const { form, answer } = await start(kind, { text: '' });
    await answer(page([], { ...both, ...HIDDEN }));
    await waitFor(() => {
      expect(form()).toBeNull();
    });
    expect(note()).toBeNull();
  });

  it.each(KINDS)(
    '글을 볼 수 없게 되어도(404) 까닭과 함께 남기고 보내지 못하게 한다: %s',
    async (kind) => {
      const { box, form, answer } = await start(kind);
      await answer(new ApiError('not-found', 404, {}));
      await waitFor(() => {
        expect(note()).not.toBeNull();
      });
      expectKept(box);
      expect(within(form() as HTMLElement).getByRole('alert').textContent).toMatch(
        /볼 수 없거나 댓글을 받지 않습니다.*복사해 주세요/,
      );
      expect(
        within(form() as HTMLElement)
          .getByRole('button', { name: /등록|저장/ })
          .getAttribute('aria-disabled'),
      ).toBe('true');
    },
  );

  it.each(KINDS)('댓글을 받지 않게 바꿔도 까닭과 함께 남긴다: %s', async (kind) => {
    const { box, form, answer } = await start(kind);
    await answer(page([], { ...both, audience: 'OFF' }));
    await waitFor(() => {
      expect(note()).not.toBeNull();
    });
    expectKept(box);
    expect(within(form() as HTMLElement).getByRole('alert').textContent).toMatch(
      /볼 수 없거나 댓글을 받지 않습니다.*복사해 주세요/,
    );
  });

  it.each(KINDS)(
    '회원만 보는 글에서 로그인이 끝나도 새 창의 로그인과 함께 남긴다: %s',
    async (kind) => {
      const { box, form, answer } = await start(kind, { membersOnly: true });
      await answer(new ApiError('unauthorized', 401, {}));
      await waitFor(() => {
        expect(note()).not.toBeNull();
      });
      expectKept(box);
      const link = within(form() as HTMLElement).getByRole('link', { name: /^로그인/ });
      expect(link.getAttribute('target')).toBe('_blank');
      expect(form()?.textContent).toContain('새 창에서 로그인한 뒤 이 화면으로 돌아와');
      expect(form()?.textContent).not.toContain('복사해 주세요');

      act(() => {
        setMemberHint(true);
      });
      await answer(page(items(), both));
      await waitFor(() => {
        expect(note()).toBeNull();
      });
      expect(box.isConnected).toBe(true);
      expect(box.value).toBe('쓰던 글');
      expect(document.activeElement).toBe(box);
    },
  );

  describe('비회원이 비밀번호로 연 가린 댓글', () => {
    const guest = { kind: 'GUEST' as const, name: null };
    const hiddenItems = () => [
      view(5, { state: 'HIDDEN', body: null, author: guest }),
      view(6, {
        body: '숨길 원 댓글',
        replies: [view(7, { parentId: 6, state: 'HIDDEN', body: null, author: guest })],
      }),
    ];
    const OWN_BODY = '가려진 본문 900101-1234560';
    const edit = (id: number) =>
      document.querySelector<HTMLFormElement>(`#comment-${id} [data-kasl-comment-edit]`);

    async function openHidden(ids: number[], text = '쓰던 글') {
      act(() => {
        setMemberHint(false);
      });
      const server: { answer: CommentPage | ApiError } = { answer: page(hiddenItems(), both) };
      const post = vi.fn((url: string) =>
        Promise.resolve(
          url.endsWith('/own')
            ? {
                id: 5,
                body: OWN_BODY,
                state: 'HIDDEN',
                version: 3,
                exposureHidden: { found: [], authorEditedAt: null },
              }
            : { id: 5, status: 'HIDDEN', comment: null, version: 4, stateToken: null },
        ),
      );
      const { client } = renderComments(
        fakeClient(
          (() =>
            server.answer instanceof ApiError
              ? Promise.reject(server.answer)
              : Promise.resolve(server.answer)) as never,
          post as never,
        ),
      );
      await screen.findByText('숨길 원 댓글');
      const boxes: HTMLTextAreaElement[] = [];
      for (const id of ids) {
        const place = within(document.getElementById(`comment-${id}`) as HTMLElement);
        fireEvent.click(
          place.getByRole('button', { name: '내가 작성한 댓글이면 비밀번호로 열기' }),
        );
        fireEvent.change(place.getByLabelText(/비밀번호/), { target: { value: 'password-1234' } });
        fireEvent.click(place.getByRole('button', { name: '열기' }));
        const box = await place.findByRole<HTMLTextAreaElement>('textbox');
        if (text !== '') fireEvent.change(box, { target: { value: text } });
        boxes.push(box);
      }
      const answer = async (next: CommentPage | ApiError) => {
        server.answer = next;
        await act(() => client.invalidateQueries());
      };
      return { boxes, answer, post };
    }

    it('관리자가 기존 댓글도 숨기면 고치던 글과 초점을 모두 남기고, 다시 열면 이어서 고친다', async () => {
      const { boxes, answer } = await openHidden([5, 7]);
      const focused = document.activeElement;
      expect(focused).toBe(boxes[1]);
      await answer(page([], { ...both, ...HIDDEN }));
      await waitFor(() => {
        expect(document.querySelectorAll('[data-kasl-comment-unlisted]')).toHaveLength(2);
      });
      for (const box of boxes) {
        expect(box.isConnected).toBe(true);
        expect(box.value).toBe('쓰던 글');
      }
      expect(document.activeElement).toBe(focused);
      expect(note()?.textContent).toContain('지금도 저장할 수 있습니다.');
      expect(document.body.textContent).not.toContain(OWN_BODY);
      expect(document.body.textContent).not.toContain('숨길 원 댓글');
      expect(screen.queryByRole('button', { name: /비밀번호로 열기/ })).toBeNull();

      await answer(page(hiddenItems(), both));
      await waitFor(() => {
        expect(note()).toBeNull();
      });
      for (const box of boxes) expect(box.isConnected).toBe(true);
      expect(document.activeElement).toBe(focused);
    });

    it('숨긴 동안 하나를 저장하면 그 폼만 닫고 결과를 남긴다. 남은 것은 묻고 닫으며 초점은 댓글 제목으로 간다', async () => {
      const { boxes, answer, post } = await openHidden([5, 7]);
      await answer(page([], { ...both, ...HIDDEN }));
      await waitFor(() => {
        expect(note()).not.toBeNull();
      });
      fireEvent.submit(edit(5) as HTMLFormElement);
      await waitFor(() => {
        expect(edit(5)).toBeNull();
      });
      expect(post).toHaveBeenCalledWith(
        '/api/public/comments/5/edit',
        expect.objectContaining({ password: 'password-1234', body: '쓰던 글' }),
      );
      expect(document.querySelector('[data-kasl-comment-result]')?.textContent).toContain(
        '수정한 댓글은 관리자가 확인한 뒤 다시 표시됩니다.',
      );
      expect(document.activeElement).toBe(screen.getByRole('heading', { level: 2 }));
      expect(boxes[1]?.isConnected).toBe(true);

      fireEvent.click(within(edit(7) as HTMLElement).getByRole('button', { name: '취소' }));
      expect(edit(7)).not.toBeNull();
      fireEvent.click(await screen.findByRole('button', { name: '삭제하고 닫기' }));
      await waitFor(() => {
        expect(edit(7)).toBeNull();
      });
      expect(note()).toBeNull();
      expect(document.activeElement).toBe(screen.getByRole('heading', { level: 2 }));
    });

    it.each([
      ['댓글을 받지 않게 바꿈', () => page([], { ...both, audience: 'OFF' })],
      ['글을 볼 수 없음(404)', () => new ApiError('not-found', 404, {})],
    ])('저장할 수 없게 되면 까닭과 함께 남기고 보내지 못하게 한다: %s', async (_name, next) => {
      const { boxes, answer, post } = await openHidden([5]);
      await answer(next());
      await waitFor(() => {
        expect(note()).not.toBeNull();
      });
      expect(boxes[0]?.value).toBe('쓰던 글');
      expect(document.activeElement).toBe(boxes[0]);
      const form = edit(5) as HTMLFormElement;
      expect(within(form).getByRole('alert').textContent).toMatch(
        /볼 수 없거나 댓글을 받지 않습니다.*복사해 주세요/,
      );
      const calls = post.mock.calls.length;
      fireEvent.submit(form);
      expect(post).toHaveBeenCalledTimes(calls);
    });

    it('고친 것이 없으면 폼을 남기지 않는다', async () => {
      const { answer } = await openHidden([5], '');
      await answer(page([], { ...both, ...HIDDEN }));
      await waitFor(() => {
        expect(edit(5)).toBeNull();
      });
      expect(note()).toBeNull();
    });
  });
});
