// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { AdminMe } from '../src/api/types.ts';
import type { BoardAdmin, BoardPostAdminItem } from '../src/board/admin/api.ts';
import { createBoardAdmin } from '../src/board/admin/index.ts';
import { createCommentAdmin } from '../src/comment/admin/index.ts';
import {
  type BoardPostDetail,
  type BoardPostSummary,
  type BoardView,
  boardPostsUrl,
  categoryOf,
  createBoardRoutes,
} from '../src/board/index.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import {
  ME,
  createBackend,
  empty,
  heading,
  heldRoute,
  json,
  loadingShown,
  me,
  mountApp,
  problem,
} from './admin-fixtures.tsx';
import { chooseOption } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';
import { rendered } from '../styleguide/rendered-html.ts';

/*
 * 기본 게시판(선택 모듈 `kasl-board`)의 화면: 공개 목록·상세와 관리자의 게시판 설정·게시글 목록.
 * 본문 에디터가 든 게시글 편집은 E2E가 본다.
 */

const page = <Item,>(items: Item[], totalPages = 1, current = 1) => ({
  items,
  page: current,
  size: 20,
  totalItems: totalPages > 1 ? 20 * (totalPages - 1) + items.length : items.length,
  totalPages,
});

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  // mount()로 띄운 앱을 먼저 내린다(DOM을 비우기 전에, mounted.ts)
  unmountAll();
  cleanup();
  vi.unstubAllGlobals();
  document.body.replaceChildren();
  document.head.replaceChildren();
  window.history.replaceState(null, '', '/');
});

describe('공개 화면', () => {
  const config: SiteConfig = {
    ...defaultSiteConfig,
    i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
  };
  const NotFound = () => <PageHeading>not found</PageHeading>;
  const routes = createBoardRoutes({
    loading: () => <p role="status">loading</p>,
    failed: ({ onRetry }) => <button onClick={onRetry}>retry</button>,
    notFound: NotFound,
  });
  const BOARD: BoardView = {
    id: 1,
    slug: 'notice',
    name: '공지사항',
    nameLocale: 'ko',
    description: '새 소식을 올립니다.',
    descriptionLocale: 'ko',
    categories: [
      { id: 1, name: '안내', locale: 'ko' },
      { id: 2, name: '행사', locale: 'ko' },
    ],
  };
  const summary = (overrides: Partial<BoardPostSummary> = {}): BoardPostSummary => ({
    id: 4,
    boardSlug: 'notice',
    category: { id: 1, name: '안내', locale: 'ko' },
    title: '이용 수칙 안내',
    pinned: true,
    publishedAt: '2026-11-26T15:30:00Z',
    ...overrides,
  });
  const detail = (overrides: Partial<BoardPostDetail> = {}): BoardPostDetail => ({
    id: 4,
    board: { slug: 'notice', name: '공지사항', nameLocale: 'ko' },
    category: { id: 1, name: '안내', locale: 'ko' },
    title: '이용 수칙 안내',
    locale: 'ko',
    pinned: true,
    publishedAt: '2026-11-26T15:30:00Z',
    renderedHtml: rendered('<h2>수칙</h2><p>조용히 이용해 주세요.</p>'),
    attachments: [
      { name: '수칙.pdf', url: '/media/a.pdf', sizeBytes: 2048, contentType: 'application/pdf' },
    ],
    aiAssist: null,
    ...overrides,
  });
  const fetchMock = vi.fn<typeof fetch>();
  const reply = (body: unknown, status = 200) =>
    Promise.resolve(
      new Response(JSON.stringify(body), {
        status,
        headers: {
          'Content-Type': status === 200 ? 'application/json' : 'application/problem+json',
        },
      }),
    );
  function open(path: string, replies: Record<string, unknown>) {
    vi.stubGlobal('fetch', fetchMock);
    fetchMock.mockReset();
    fetchMock.mockImplementation((input) => {
      const url = new URL(input instanceof Request ? input.url : input.toString(), 'http://x');
      url.searchParams.sort();
      const key = `${url.pathname}${url.search}`;
      return key in replies ? reply(replies[key]) : reply({ status: 404, code: 'not-found' }, 404);
    });
    const router = createMemoryRouter(
      createPublicRoutes(routes, { config, siteName: 'KASL', layout: Outlet, notFound: NotFound }),
      { initialEntries: [path] },
    );
    render(
      <QueryClientProvider
        client={new QueryClient({ defaultOptions: { queries: { retry: false } } })}
      >
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
  }
  const h1 = (name: string) => screen.findByRole('heading', { level: 1, name });
  const BOARD_URL = '/api/public/boards/notice';

  it('주소와 API 주소가 백엔드의 제공자와 같은 글자다', () => {
    expect(routes.map((route) => [route.path, route.render])).toEqual([
      ['/boards/:slug', 'server'],
      ['/boards/:slug/:id', 'server'],
    ]);
    // 게시판과 쪽은 언제나, 분류와 검색어는 있을 때만 적는다
    expect(boardPostsUrl('notice', 1, null, '')).toBe(
      '/api/public/board-posts?board=notice&page=1',
    );
    expect(boardPostsUrl('notice', 2, 3, ' 행사 ')).toBe(
      '/api/public/board-posts?board=notice&page=2&category=3&q=+%ED%96%89%EC%82%AC+',
    );
    expect(categoryOf('3')).toBe(3);
    expect(categoryOf('abc')).toBeNull();
    expect(categoryOf(null)).toBeNull();
  });

  it('목록: 게시판 이름과 설명, 분류 고르기, 고정 글 표시, 글 링크를 보인다', async () => {
    open('/boards/notice', {
      [BOARD_URL]: BOARD,
      '/api/public/board-posts?board=notice&page=1': page([
        summary(),
        summary({ id: 3, title: '시설 이용 시간 변경', pinned: false, category: null }),
      ]),
    });

    await h1('공지사항');
    await waitFor(() => {
      expect(document.title).toBe('공지사항 - KASL');
    });
    expect(screen.getByText('새 소식을 올립니다.')).toBeDefined();
    const categories = within(screen.getByRole('navigation', { name: '분류' }));
    expect(categories.getAllByRole('link').map((link) => link.textContent)).toEqual([
      '전체',
      '안내',
      '행사',
    ]);
    expect(categories.getByRole('link', { name: '전체' }).getAttribute('aria-current')).toBe(
      'true',
    );
    expect(categories.getByRole('link', { name: '행사' }).getAttribute('href')).toBe(
      '/boards/notice?category=2',
    );
    const items = screen.getAllByRole('listitem').filter((item) => item.querySelector('time'));
    expect(items[0]?.textContent).toMatch(/^\[공지\] 안내 이용 수칙 안내/);
    expect(screen.getByRole('link', { name: '이용 수칙 안내' }).getAttribute('href')).toBe(
      '/boards/notice/4',
    );
    expect(screen.getByText('모두 2건')).toBeDefined();
  });

  it('분류와 검색어, 쪽은 주소에 있고 그대로 API에 실린다. 검색하면 1쪽부터 다시 본다', async () => {
    open('/boards/notice?page=2&category=2', {
      [BOARD_URL]: BOARD,
      '/api/public/board-posts?board=notice&category=2&page=2': page([summary()], 3, 2),
      '/api/public/board-posts?board=notice&category=2&page=1&q=%ED%96%89%EC%82%AC': page([]),
    });

    await h1('공지사항');
    expect(
      within(screen.getByRole('navigation', { name: '분류' }))
        .getByRole('link', { name: '행사' })
        .getAttribute('aria-current'),
    ).toBe('true');
    expect(screen.getByRole('link', { name: '3페이지' }).getAttribute('href')).toBe(
      '/boards/notice?page=3&category=2',
    );
    fireEvent.change(screen.getByLabelText('제목과 내용으로 검색'), {
      target: { value: ' 행사 ' },
    });
    fireEvent.click(screen.getByRole('button', { name: '검색' }));

    expect(
      await screen.findByText('검색 결과가 없습니다. 다른 검색어로 검색해 보세요.'),
    ).toBeDefined();
    expect(screen.getByText('"행사" 검색 결과 0건')).toBeDefined();
  });

  it('검색어가 100자를 넘으면 자르지 않고 줄일 글자 수를 알리며 검색하지 않는다', async () => {
    open('/boards/notice', {
      [BOARD_URL]: BOARD,
      '/api/public/board-posts?board=notice&page=1': page([]),
    });
    await h1('공지사항');
    const search = screen.getByLabelText<HTMLInputElement>('제목과 내용으로 검색');
    fireEvent.change(search, { target: { value: '가'.repeat(103) } });
    expect(search.value).toHaveLength(103);
    expect(screen.getByText('100자를 3자 넘었습니다. 3자를 줄여 주세요.')).toBeDefined();
    fireEvent.click(screen.getByRole('button', { name: '검색' }));
    expect(document.activeElement).toBe(search);
    expect(window.location.search).toBe('');
  });

  it('마지막 페이지를 넘는 주소면 "아직 글이 없습니다"가 아니라 없는 페이지라고 알리고 첫 페이지로 잇는다', async () => {
    open('/boards/notice?category=1&page=99', {
      '/api/public/boards/notice': BOARD,
      '/api/public/board-posts?board=notice&category=1&page=99': {
        ...page<BoardPostSummary>([], 2, 99),
        totalItems: 25,
      },
    });
    expect(await screen.findByText('없는 페이지입니다.')).toBeDefined();
    expect(screen.queryByText('아직 글이 없습니다.')).toBeNull();
    expect(screen.getByRole('link', { name: '첫 페이지로' }).getAttribute('href')).toBe(
      '/boards/notice?category=1',
    );
  });

  it('없는 게시판이면 사이트의 404 화면을 그린다', async () => {
    open('/boards/none', {});

    await h1('not found');
  });

  it('상세: 제목, 분류와 게시일, 본문, 첨부 파일, 목록으로 돌아가는 링크를 보인다', async () => {
    open('/boards/notice/4', { '/api/public/board-posts/4': detail() });

    await h1('이용 수칙 안내');
    await waitFor(() => {
      expect(document.title).toBe('이용 수칙 안내 - KASL');
    });
    // 2026-11-26T15:30Z = 11월 27일 KST
    expect(document.querySelector('article time')?.getAttribute('datetime')).toBe('2026-11-27');
    expect(screen.getByRole('heading', { level: 2, name: '수칙' })).toBeDefined();
    const attachments = within(screen.getByRole('region', { name: '첨부 파일' }));
    expect(attachments.getByRole('link', { name: '수칙.pdf' }).getAttribute('href')).toBe(
      '/media/a.pdf',
    );
    expect(attachments.getByText(/2 KB/)).toBeDefined();
    expect(screen.getByRole('link', { name: '공지사항 목록으로' }).getAttribute('href')).toBe(
      '/boards/notice',
    );
  });

  it('상세: AI 번역 글은 "AI 번역"을 글자로 알리고, 표시 값이 없는 글에는 없다', async () => {
    open('/boards/notice/4', { '/api/public/board-posts/4': detail({ aiAssist: 'TRANSLATION' }) });
    await h1('이용 수칙 안내');
    expect(document.querySelector('[data-kasl-ai-assist="TRANSLATION"]')?.textContent).toBe(
      'AI 번역: AI가 번역한 글입니다. 원문과 뜻이 다를 수 있습니다.',
    );
    cleanup();

    open('/boards/notice/4', { '/api/public/board-posts/4': detail() });
    await h1('이용 수칙 안내');
    expect(document.querySelector('[data-kasl-ai-assist]')).toBeNull();
  });

  it('다른 게시판의 주소로는 닿지 않는다. 수가 아닌 글 번호와 없는 글도 404 화면이다', async () => {
    open('/boards/free/4', { '/api/public/board-posts/4': detail() });
    await h1('not found');
    cleanup();

    open('/boards/notice/abc', {});
    await h1('not found');
    cleanup();

    open('/boards/notice/99', {});
    await h1('not found');
  });

  it('다른 언어의 화면에서는 API에 언어를 붙이고 링크에 접두어를 붙인다', async () => {
    open('/en/boards/notice', {
      '/api/public/boards/notice?locale=en': BOARD,
      '/api/public/board-posts?board=notice&locale=en&page=1': page([
        summary({ id: 8, title: 'Opening hours', pinned: false, category: null }),
      ]),
    });

    await h1('공지사항');
    expect(screen.getByRole('link', { name: 'Opening hours' }).getAttribute('href')).toBe(
      '/en/boards/notice/8',
    );
    expect(screen.getByText('1 in total')).toBeDefined();
  });

  it('다른 언어의 이름이 없어 기본 언어로 대체된 게시판·분류 이름에는 그 언어를 붙인다 (WCAG 3.1.2)', async () => {
    open('/en/boards/notice', {
      '/api/public/boards/notice?locale=en': {
        ...BOARD,
        name: 'Notices',
        nameLocale: 'en',
        categories: [
          { id: 1, name: 'Information', locale: 'en' },
          { id: 2, name: '행사', locale: 'ko' },
        ],
      } satisfies BoardView,
      '/api/public/board-posts?board=notice&locale=en&page=1': page([
        summary({
          id: 8,
          title: 'Opening hours',
          pinned: false,
          category: { id: 2, name: '행사', locale: 'ko' },
        }),
      ]),
    });

    const title = await h1('Notices');
    expect(title.querySelector('[lang]')).toBeNull();
    expect(screen.getByText('새 소식을 올립니다.').getAttribute('lang')).toBe('ko');
    const categories = within(screen.getByRole('navigation', { name: 'Categories' }));
    expect(categories.getByRole('link', { name: 'Information' }).getAttribute('lang')).toBeNull();
    expect(categories.getByRole('link', { name: '행사' }).getAttribute('lang')).toBe('ko');
    const badge = screen
      .getAllByText(/행사/)
      .find((element) => element.closest('nav') === null && element.tagName === 'SPAN');
    expect(badge?.getAttribute('lang')).toBe('ko');
  });

  it('상세의 "〈게시판〉 목록으로" 링크는 기본 언어로 대체된 게시판 이름 부분에만 그 언어를 붙인다 (WCAG 3.1.2)', async () => {
    open('/en/boards/notice/4', {
      '/api/public/board-posts/4?locale=en': detail({ title: 'House rules', locale: 'en' }),
    });

    await h1('House rules');
    const back = screen.getByRole('link', { name: 'Back to 공지사항' });
    expect(back.getAttribute('lang')).toBeNull();
    expect(back.querySelector('[lang]')?.outerHTML).toBe('<span lang="ko">공지사항</span>');
    cleanup();

    open('/boards/notice/4', { '/api/public/board-posts/4': detail() });
    const own = await screen.findByRole('link', { name: '공지사항 목록으로' });
    expect(own.querySelector('[lang]')).toBeNull();
  });
});

describe('관리자 화면', () => {
  const board = createBoardAdmin({ locales: ['ko', 'en'] });
  const ACTIONS = ['VIEW', 'CREATE', 'UPDATE', 'DELETE'] as const;
  const admin = (
    post: readonly (typeof ACTIONS)[number][] = ACTIONS,
    settings: readonly (typeof ACTIONS)[number][] = ['VIEW', 'UPDATE'],
  ): AdminMe =>
    me({
      superAdmin: false,
      superAdminFeatures: [],
      permissions: [
        ...post.map((action) => `board:${action}` as const),
        ...settings.map((action) => `board-settings:${action}` as const),
      ],
      menus: [
        ...(post.includes('VIEW')
          ? [
              {
                key: 'board',
                label: '게시판',
                group: 'CONTENT' as const,
                zone: 'CORE' as const,
                order: 200,
                personalData: false,
                actions: [...post],
              },
            ]
          : []),
        ...(settings.includes('VIEW')
          ? [
              {
                key: 'board-settings',
                label: '게시판 설정',
                group: 'SETTINGS' as const,
                zone: 'CORE' as const,
                order: 210,
                personalData: false,
                actions: [...settings],
              },
            ]
          : []),
      ],
    });
  const BOARDS = 'GET /api/admin/boards';
  // 글의 화면이 고를 게시판은 글의 조회 권한으로 받는다
  const CHOICES = 'GET /api/admin/board-posts/boards';
  const item = (overrides: Partial<BoardAdmin> = {}): BoardAdmin => ({
    id: 1,
    slug: 'notice',
    name: '공지사항',
    open: true,
    description: '새 소식',
    descriptions: {},
    categories: [
      { id: 1, name: '안내', names: {}, postCount: 5 },
      { id: 2, name: '행사', names: {}, postCount: 2 },
    ],
    postCount: 8,
    updatedAt: '2026-11-20T01:00:00Z',
    version: 3,
    ...overrides,
  });
  const FREE = item({ id: 2, slug: 'free', name: '자유게시판', categories: [], postCount: 0 });
  const notice = async () => within(await screen.findByRole('region', { name: '알림' }));
  /** 같은 화면에 머무는 저장의 결과: 저장 버튼 아래 상태 줄 */
  const savedStatus = async (text: RegExp) => {
    await waitFor(() => {
      expect(document.querySelector('[data-kasl-action-status="done"]')?.textContent).toMatch(text);
    });
  };

  it('메뉴: 글과 게시판 설정은 서버의 메뉴 권한에 따라 따로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin(['VIEW'], [])),
      'GET /api/admin/board-posts?page=1&size=20': () => json(200, page([])),
      [CHOICES]: () => problem(403, 'forbidden'),
    });

    mountApp(backend.client, '/board-posts', board);
    await heading('게시판');

    const nav = within(screen.getByRole('navigation', { name: '관리자 메뉴' }));
    expect(nav.getByRole('link', { name: '게시판' })).toBeDefined();
    expect(nav.queryByRole('link', { name: '게시판 설정' })).toBeNull();
    // 게시판 목록을 받지 못하면 필터 없이 전체만 본다. 새 글을 쓸 권한도 없다
    expect(screen.queryByLabelText('게시판')).toBeNull();
    expect(screen.queryByRole('link', { name: '새 글' })).toBeNull();
  });

  it('게시판 설정: 공개 주소·분류 수·글 수를 보이고, 추가·삭제·순서 버튼 없이 누구에게 요청하는지 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [BOARDS]: () => json(200, [item(), FREE]),
    });

    mountApp(backend.client, '/board-settings', board);
    await heading('게시판 설정');

    const list = within(screen.getByRole('list', { name: '게시판 목록' }));
    expect(list.getByText('공개 주소: /boards/notice')).toBeDefined();
    expect(list.getByText('분류 2개 · 글 8건')).toBeDefined();
    expect(list.getByRole('link', { name: '공지사항 편집' }).getAttribute('href')).toBe(
      '/manage-7f3a/board-settings/1',
    );
    const main = within(screen.getByRole('main'));
    expect(main.queryByRole('link', { name: /새 게시판/ })).toBeNull();
    expect(list.queryByRole('button')).toBeNull();
    expect(main.getByText(/변경하려면 사이트 개발자에게 요청해 주세요\.$/)).toBeDefined();
  });

  it('게시판 설정: 사이트 설정에서 빠진 게시판은 주소 대신 글이 보이지 않는다는 안내를 글자로 보인다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [BOARDS]: () =>
        json(200, [item(), item({ id: 3, slug: 'archive', name: 'archive', open: false })]),
    });

    mountApp(backend.client, '/board-settings', board);
    await heading('게시판 설정');

    const list = within(screen.getByRole('list', { name: '게시판 목록' }));
    expect(list.getAllByText('사이트에서 사용하지 않음')).toHaveLength(1);
    expect(list.getByText(/남아 있는 글이 방문자에게 표시되지 않습니다/)).toBeDefined();
    expect(list.queryByText('공개 주소: /boards/archive')).toBeNull();
  });

  it('게시판 편집: 이름과 공개 주소는 읽기만 하고, 변경하려면 누구에게 요청하는지 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/boards/1': () => json(200, item()),
    });

    mountApp(backend.client, '/board-settings/1', board);
    await heading('게시판 편집');

    const main = within(screen.getByRole('main'));
    expect(main.getByText('공지사항')).toBeDefined();
    expect(main.getByText(`${window.location.origin}/boards/notice`)).toBeDefined();
    expect(main.getByText(/변경하려면 사이트 개발자에게 요청해 주세요\.$/)).toBeDefined();
    expect(main.queryByLabelText(/게시판 이름|^주소/)).toBeNull();
  });

  it('게시판 편집: 분류를 더하고 옮기고 빼서, 다른 언어의 이름과 함께 저장한다. 순서가 곧 분류의 순서다', async () => {
    const PUT = 'PUT /api/admin/boards/1';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/boards/1': () => json(200, item()),
      [PUT]: (body) =>
        json(
          200,
          item({
            version: 4,
            categories: (
              body as {
                categories: { id: number | null; name: string; names: Record<string, string> }[];
              }
            ).categories.map((category, index) => ({
              id: category.id ?? 10 + index,
              name: category.name,
              names: category.names,
              postCount: category.id === 1 ? 7 : 0,
            })),
          }),
        ),
    });

    mountApp(backend.client, '/board-settings/1', board);
    await heading('게시판 편집');

    // 언어 탭: 기본 언어가 먼저이고 "(기본)"이 붙는다
    expect(screen.getAllByRole('tab').map((tab) => tab.textContent)).toEqual([
      '한국어 (기본)',
      '영어',
    ]);
    const korean = within(screen.getByRole('tabpanel'));
    expect(korean.getByLabelText<HTMLTextAreaElement>(/^설명/).value).toBe('새 소식');
    // 분류마다 글 수와 자리를 보인다
    expect(korean.getByText('글 5건 · 1 / 2')).toBeDefined();
    fireEvent.click(korean.getByRole('button', { name: '분류 추가' }));
    const added = await korean.findByLabelText<HTMLInputElement>('분류 이름 (3개 가운데 3번째)');
    await waitFor(() => {
      expect(document.activeElement).toBe(added);
    });
    fireEvent.change(added, { target: { value: '모집' } });
    // 새 분류를 맨 위로 올린다
    fireEvent.click(korean.getByRole('button', { name: '모집 위로' }));
    fireEvent.click(korean.getByRole('button', { name: '모집 위로' }));
    expect(korean.getByRole('button', { name: '모집 위로' }).getAttribute('aria-disabled')).toBe(
      'true',
    );

    // 글이 있는 "행사"를 빼려면 글을 이동할 곳을 꼭 골라야 한다
    fireEvent.click(korean.getByRole('button', { name: '행사 삭제' }));
    const dialog = within(await screen.findByRole('dialog', { name: '"행사" 분류 삭제' }));
    expect(dialog.getByText(/이 분류에 글이 2건 있습니다/)).toBeDefined();
    fireEvent.click(dialog.getByRole('button', { name: '삭제' }));
    expect(dialog.getAllByText('글을 이동할 곳을 선택해 주세요.').length).toBeGreaterThan(0);
    // 새 분류("모집")는 아직 id가 없어 옮길 곳이 될 수 없다. 먼저 저장하라고 알린다
    expect(dialog.getByText(/^방금 추가한 분류로 이동하려면/)).toBeDefined();
    expect(dialog.getAllByRole('radio').map((radio) => radio.closest('div')?.textContent)).toEqual([
      '안내',
      '분류 없음',
    ]);
    fireEvent.click(dialog.getByLabelText('안내'));
    fireEvent.click(dialog.getByRole('button', { name: '삭제' }));
    await waitFor(() => {
      expect(screen.queryByRole('dialog')).toBeNull();
    });
    expect(korean.getByText('행사: 글 2건을 안내로 이동함')).toBeDefined();
    // "안내"로 옮겨질 글까지 센다
    expect(korean.getByText('글 7건 · 2 / 2')).toBeDefined();

    // 영어 탭: 설명과 분류 이름(선택). 비우면 기본 언어의 값이 보인다고 알린다
    fireEvent.click(screen.getByRole('tab', { name: /영어/ }));
    const english = within(screen.getByRole('tabpanel'));
    expect(english.getByText('비워 두면 기본 언어의 값이 표시됩니다: 새 소식')).toBeDefined();
    fireEvent.change(english.getByLabelText(/^설명/), { target: { value: 'News' } });
    fireEvent.change(english.getByLabelText(/"안내" 분류의 이름/), {
      target: { value: 'Information' },
    });
    expect(english.queryByRole('button', { name: '분류 추가' })).toBeNull();
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await savedStatus(/^오[전후] \d{1,2}:\d{2}:\d{2}에 "공지사항" 게시판을 저장했습니다\.$/);
    expect(backend.bodyOf(PUT)).toEqual({
      description: '새 소식',
      descriptions: { en: 'News' },
      categories: [
        { id: null, name: '모집', names: {} },
        { id: 1, name: '안내', names: { en: 'Information' } },
      ],
      categoryRemovals: [{ id: 2, moveTo: 1 }],
      version: 3,
    });
    // 저장한 뒤에는 지울 분류 목록이 비고 서버가 센 글 수를 보인다
    expect(screen.queryByText('저장하면 삭제할 분류')).toBeNull();
  });

  it('게시판 편집·글 미리보기: 이미 삭제됐으면 다시 시도 대신 찾을 수 없다고 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/boards/1': () => problem(404, 'not-found'),
      'GET /api/admin/board-posts/4': () => problem(404, 'not-found'),
      'GET /api/admin/board-posts/4/preview': () => problem(404, 'not-found'),
    });
    mountApp(backend.client, '/board-settings/1', board);
    expect(await screen.findByText(/찾을 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();
    unmountAll();
    cleanup();

    mountApp(backend.client, '/preview/board-post/4', board);
    expect(await screen.findByText(/찾을 수 없습니다/)).toBeDefined();
    expect(screen.queryByRole('button', { name: '다시 시도' })).toBeNull();
  });

  it('게시판 편집: 글이 없는 분류는 묻지 않고 빼고, 저장하기 전에는 되돌릴 수 있다', async () => {
    const PUT = 'PUT /api/admin/boards/1';
    const empty = item({
      categories: [
        { id: 1, name: '안내', names: {}, postCount: 5 },
        { id: 2, name: '행사', names: {}, postCount: 0 },
      ],
    });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/boards/1': () => json(200, empty),
      [PUT]: () => json(200, item({ version: 4 })),
    });

    mountApp(backend.client, '/board-settings/1', board);
    await heading('게시판 편집');
    const korean = within(screen.getByRole('tabpanel'));
    fireEvent.click(korean.getByRole('button', { name: '행사 삭제' }));
    expect(screen.queryByRole('dialog')).toBeNull();
    // 누른 버튼이 사라지면 앞 줄의 이름 칸으로 간다
    await waitFor(() => {
      expect(document.activeElement).toBe(korean.getByLabelText('분류 이름 (1개 가운데 1번째)'));
    });
    fireEvent.click(korean.getByRole('button', { name: '행사 삭제 되돌리기' }));
    expect(korean.getByLabelText<HTMLInputElement>('분류 이름 (2개 가운데 2번째)').value).toBe(
      '행사',
    );
    fireEvent.click(korean.getByRole('button', { name: '행사 삭제' }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    await savedStatus(/게시판을 저장했습니다\.$/);
    expect(backend.bodyOf(PUT)).toMatchObject({
      categories: [{ id: 1, name: '안내', names: {} }],
      categoryRemovals: [{ id: 2, moveTo: null }],
    });
  });

  it('게시판 편집: 화면의 검사(대소문자만 다른 분류)에 걸리면 그 언어의 탭을 열고 보내지 않는다', async () => {
    const PUT = 'PUT /api/admin/boards/1';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/boards/1': () => json(200, item({ categories: [] })),
    });

    mountApp(backend.client, '/board-settings/1', board);
    await heading('게시판 편집');
    const korean = within(screen.getByRole('tabpanel'));
    fireEvent.click(korean.getByRole('button', { name: '분류 추가' }));
    fireEvent.click(korean.getByRole('button', { name: '분류 추가' }));
    fireEvent.change(await korean.findByLabelText('분류 이름 (2개 가운데 1번째)'), {
      target: { value: '서식' },
    });
    fireEvent.change(korean.getByLabelText('분류 이름 (2개 가운데 2번째)'), {
      target: { value: '자료' },
    });
    fireEvent.click(screen.getByRole('tab', { name: /영어/ }));
    const english = within(screen.getByRole('tabpanel'));
    fireEvent.change(english.getByLabelText(/"서식" 분류의 이름/), { target: { value: 'Forms' } });
    fireEvent.change(english.getByLabelText(/"자료" 분류의 이름/), { target: { value: ' forms' } });
    fireEvent.click(screen.getByRole('tab', { name: /한국어/ }));
    fireEvent.click(screen.getByRole('button', { name: '저장' }));

    // 오류가 난 영어 탭을 열고 그 칸으로 간다. 탭에는 글자로 "확인 필요"가 붙는다
    const tab = screen.getByRole('tab', { name: /영어/ });
    await waitFor(() => {
      expect(tab.getAttribute('aria-selected')).toBe('true');
    });
    expect(tab.textContent).toBe('영어확인 필요');
    await waitFor(() => {
      expect(document.activeElement).toBe(
        within(screen.getByRole('tabpanel')).getByLabelText(/"자료" 분류의 이름/),
      );
    });
    expect(
      screen.getAllByText('같은 이름의 분류가 이미 있습니다. 다른 이름을 입력해 주세요.').length,
    ).toBeGreaterThan(0);
    expect(backend.count(PUT)).toBe(0);
  });

  it('게시판 편집: 댓글 모듈이 있으면 이 게시판의 댓글 설정을 요약하고, 댓글 설정 권한이 있을 때만 링크를 단다', async () => {
    const SUMMARY = 'GET /api/admin/comment-settings/boards/1';
    const base = admin();
    const backend = createBackend({
      [ME]: () =>
        json(200, { ...base, permissions: [...base.permissions, 'comment-settings:VIEW'] }),
      'GET /api/admin/boards/1': () => json(200, item()),
      [SUMMARY]: () =>
        json(200, { audience: 'BOTH', memberReview: 'IMMEDIATE', guestReview: 'APPROVAL' }),
    });

    mountApp(backend.client, '/board-settings/1', {
      ...board,
      extensions: createCommentAdmin().extensions,
    });
    await heading('게시판 편집');
    const line = await screen.findByText('이 게시판의 댓글:');
    expect(line.parentElement?.textContent).toBe(
      '이 게시판의 댓글:댓글을 작성할 수 있는 사람: 회원과 비회원 · 회원 댓글: 바로 공개 · 비회원 댓글: 승인 후 공개댓글 설정에서 변경',
    );
    expect(screen.getByRole('link', { name: '댓글 설정에서 변경' }).getAttribute('href')).toBe(
      '/manage-7f3a/comment-settings',
    );
    cleanup();
    document.body.replaceChildren();
    document.head.replaceChildren();

    // 댓글 설정 메뉴의 권한이 없으면 요약만 보인다
    const plain = createBackend({
      [ME]: () => json(200, admin()),
      'GET /api/admin/boards/1': () => json(200, item()),
      [SUMMARY]: () =>
        json(200, { audience: 'OFF', memberReview: 'IMMEDIATE', guestReview: 'APPROVAL' }),
    });
    mountApp(plain.client, '/board-settings/1', {
      ...board,
      extensions: createCommentAdmin().extensions,
    });
    await heading('게시판 편집');
    const off = await screen.findByText('이 게시판의 댓글:');
    expect(off.parentElement?.textContent).toBe(
      '이 게시판의 댓글:댓글을 작성할 수 있는 사람: 댓글을 받지 않음',
    );
    expect(screen.queryByRole('link', { name: '댓글 설정에서 변경' })).toBeNull();
  });

  it('게시글 목록: 게시판으로 거르려면 [적용]을 눌러야 하고, 고정 글과 분류를 글자로 보인다', async () => {
    const ALL = 'GET /api/admin/board-posts?page=1&size=20';
    const FILTERED = 'GET /api/admin/board-posts?page=1&size=20&boardId=2';
    const post = (overrides: Partial<BoardPostAdminItem> = {}): BoardPostAdminItem => ({
      id: 4,
      boardId: 1,
      boardName: '공지사항',
      boardOpen: true,
      category: { id: 1, name: '안내', locale: 'ko' },
      title: '이용 수칙 안내',
      pinned: true,
      locale: 'ko',
      status: 'PUBLISHED',
      publishedAt: '2026-11-20T01:00:00Z',
      scheduledAt: null,
      updatedAt: '2026-11-20T01:00:00Z',
      version: 1,
      aiAssist: null,
      ...overrides,
    });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [CHOICES]: () => json(200, [item(), FREE]),
      [ALL]: () => json(200, page([post()])),
      [FILTERED]: () =>
        json(
          200,
          page([
            post({
              id: 9,
              boardId: 2,
              boardName: '자유게시판',
              category: null,
              title: '첫 글',
              pinned: false,
            }),
          ]),
        ),
      'DELETE /api/admin/board-posts/9': () => empty(),
    });

    mountApp(backend.client, '/board-posts', board);
    await heading('게시판');

    const row = within(
      screen.getByRole('rowheader', { name: /이용 수칙 안내/ }).closest('tr') as HTMLElement,
    );
    expect(row.getByText('고정')).toBeDefined();
    expect(row.getByText('공지사항 · 안내')).toBeDefined();
    expect(screen.getByRole('link', { name: '새 글' }).getAttribute('href')).toBe(
      '/manage-7f3a/board-posts/new',
    );
    const filter = within(screen.getByRole('search', { name: '게시글 검색 조건' }));
    chooseOption(filter.getByLabelText('게시판'), '2');
    expect(backend.count(FILTERED)).toBe(0);
    fireEvent.click(filter.getByRole('button', { name: '적용' }));

    expect(await screen.findByRole('rowheader', { name: '첫 글' })).toBeDefined();
    expect(window.location.search).toBe('?boardId=2');
    // 고른 게시판에서 새 글을 시작한다
    expect(screen.getByRole('link', { name: '새 글' }).getAttribute('href')).toBe(
      '/manage-7f3a/board-posts/new?boardId=2',
    );
    fireEvent.click(screen.getByRole('button', { name: '첫 글 관리' }));
    fireEvent.click(screen.getByRole('menuitem', { name: '휴지통으로' }));
    fireEvent.click(
      within(screen.getByRole('alertdialog')).getByRole('button', { name: '휴지통으로 이동' }),
    );
    expect((await notice()).getByText('"첫 글"을 휴지통으로 이동했습니다.')).toBeDefined();
    // 사이트 언어 목록을 받지 못한(한국어만 쓰는 것과 같은) 사이트에는 언어 열과 언어 필터가 없다
    expect(screen.queryByRole('columnheader', { name: '언어' })).toBeNull();
    expect(screen.queryByRole('combobox', { name: '언어' })).toBeNull();
  });

  it('게시글 목록: 게시판이 하나도 없으면 누구에게 요청하는지 알리고, 게시판을 만드는 링크는 없다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [CHOICES]: () => json(200, []),
      'GET /api/admin/board-posts?page=1&size=20': () => json(200, page([])),
    });

    mountApp(backend.client, '/board-posts', board);
    await heading('게시판');

    expect(await screen.findByText('게시판이 없습니다')).toBeDefined();
    expect(
      screen.getByText(/게시판을 추가하려면 사이트 개발자에게 요청해 주세요\.$/),
    ).toBeDefined();
    expect(screen.queryByRole('link', { name: /게시판 만들기/ })).toBeNull();
    expect(
      screen.getByText('아직 글이 없습니다. 이 사이트에는 글을 등록할 게시판이 없습니다.'),
    ).toBeDefined();
  });

  it('게시글 목록: 사이트 설정에서 빠진 게시판의 글은 게시판 이름 뒤에 표시하고 공개 화면으로 잇지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [CHOICES]: () => json(200, [item({ slug: 'archive', name: 'archive', open: false })]),
      'GET /api/admin/board-posts?page=1&size=20': () =>
        json(
          200,
          page([
            {
              id: 4,
              boardId: 1,
              boardName: 'archive',
              boardOpen: false,
              category: null,
              title: '남은 글',
              pinned: false,
              locale: 'ko',
              status: 'PUBLISHED',
              publishedAt: '2026-11-20T01:00:00Z',
              scheduledAt: null,
              updatedAt: '2026-11-20T01:00:00Z',
              version: 1,
              aiAssist: null,
            } satisfies BoardPostAdminItem,
          ]),
        ),
    });

    mountApp(backend.client, '/board-posts', board);
    await heading('게시판');

    const row = within(
      screen.getByRole('rowheader', { name: '남은 글' }).closest('tr') as HTMLElement,
    );
    expect(row.getByText('archive (사용하지 않음)')).toBeDefined();
    fireEvent.click(row.getByRole('button', { name: '남은 글 관리' }));
    expect(screen.getAllByRole('menuitem').map((entry) => entry.textContent)).toEqual([
      '편집',
      '미리 보기',
      '휴지통으로',
    ]);
  });

  it('게시글 목록: 사이트 언어가 둘 이상이면 언어 열과 언어 필터가 보이고 [적용]하면 그 언어만 불러온다', async () => {
    const ALL = 'GET /api/admin/board-posts?page=1&size=20';
    const ENGLISH = 'GET /api/admin/board-posts?page=1&size=20&locale=en';
    const post = (overrides: Partial<BoardPostAdminItem> = {}): BoardPostAdminItem => ({
      id: 4,
      boardId: 1,
      boardName: '공지사항',
      boardOpen: true,
      category: null,
      title: '이용 수칙 안내',
      pinned: false,
      locale: 'ko',
      status: 'PUBLISHED',
      publishedAt: '2026-11-20T01:00:00Z',
      scheduledAt: null,
      updatedAt: '2026-11-20T01:00:00Z',
      version: 1,
      aiAssist: null,
      ...overrides,
    });
    const english = post({ id: 5, title: 'Rules', locale: 'en' });
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [CHOICES]: () => json(200, [item(), FREE]),
      [ALL]: () => json(200, page([post(), english])),
      [ENGLISH]: () => json(200, page([english])),
      'GET /api/admin/content-locales': () => json(200, { locales: ['ko', 'en'], disabled: [] }),
    });

    mountApp(backend.client, '/board-posts', board);
    await heading('게시판');

    expect(await screen.findByRole('columnheader', { name: '언어' })).toBeDefined();
    const row = within(
      screen.getByRole('rowheader', { name: 'Rules' }).closest('tr') as HTMLElement,
    );
    expect(row.getByText('영어')).toBeDefined();
    const filter = within(screen.getByRole('search', { name: '게시글 검색 조건' }));
    chooseOption(filter.getByRole('combobox', { name: '언어' }), 'en');
    expect(backend.count(ENGLISH)).toBe(0);
    fireEvent.click(filter.getByRole('button', { name: '적용' }));

    await waitFor(() => {
      expect(screen.queryByRole('rowheader', { name: '이용 수칙 안내' })).toBeNull();
    });
    expect(window.location.search).toBe('?locale=en');
  });

  it('게시글 목록: 게시판과 검색어를 [적용] 하나로 함께 바꾸고, 검색어를 비워 적용하면 검색을 푼다', async () => {
    const BOTH = 'GET /api/admin/board-posts?page=1&size=20&q=%EC%B2%AB&boardId=2';
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [CHOICES]: () => json(200, [item(), FREE]),
      'GET /api/admin/board-posts?page=1&size=20': () => json(200, page([])),
      'GET /api/admin/board-posts?page=1&size=20&boardId=2': () => json(200, page([])),
      [BOTH]: () => json(200, page([])),
    });
    mountApp(backend.client, '/board-posts', board);
    await heading('게시판');
    const filter = within(screen.getByRole('search', { name: '게시글 검색 조건' }));
    expect(screen.queryByRole('button', { name: '검색' })).toBeNull();
    chooseOption(filter.getByLabelText('게시판'), '2');
    fireEvent.change(filter.getByRole('searchbox'), { target: { value: ' 첫 ' } });
    expect(window.location.search).toBe('');
    fireEvent.click(filter.getByRole('button', { name: '적용' }));
    await waitFor(() => {
      const query = new URLSearchParams(window.location.search);
      expect([query.get('boardId'), query.get('q')]).toEqual(['2', '첫']);
    });
    fireEvent.change(filter.getByRole('searchbox'), { target: { value: '' } });
    fireEvent.click(filter.getByRole('button', { name: '적용' }));
    await waitFor(() => {
      expect(window.location.search).toBe('?boardId=2');
    });
  });

  it('게시판·언어 목록이 늦게 와도 검색 폼을 밀지 않게 게시글 목록은 첫 응답이 모두 온 뒤 한 번에 보인다', async () => {
    const LOCALES = 'GET /api/admin/content-locales';
    // 게시판 필터 폼(언어 칸 포함)은 머리말과 검색 폼 사이에 붙는다
    const choices = heldRoute(() => json(200, [item(), FREE]));
    const locales = heldRoute(() => json(200, { locales: ['ko', 'en'], disabled: [] }));
    const backend = createBackend({
      [ME]: () => json(200, admin()),
      [CHOICES]: choices.route,
      [LOCALES]: locales.route,
      'GET /api/admin/board-posts?page=1&size=20': () => json(200, page([])),
    });
    mountApp(backend.client, '/board-posts', board);
    await waitFor(() => {
      expect(backend.count(CHOICES)).toBe(1);
    });
    await waitFor(() => {
      expect(backend.count(LOCALES)).toBe(1);
    });
    // 본문은 그려졌지만 감춰져 있다(늦은 응답을 붙잡은 동안은 보이지 않는다)
    await waitFor(() => {
      expect(screen.getByRole('button', { name: '적용', hidden: true })).toBeDefined();
    });
    expect(screen.queryByRole('button', { name: '적용' })).toBeNull();
    expect(loadingShown()).toBe(true);

    await act(async () => {
      choices.release();
      await Promise.resolve();
    });
    expect(screen.queryByRole('button', { name: '적용' })).toBeNull();
    await act(async () => {
      locales.release();
      await Promise.resolve();
    });
    await heading('게시판');
    // [적용]이 보일 때 검색 조건은 언어 칸까지 이미 그려져 있다
    const filter = within(screen.getByRole('search', { name: '게시글 검색 조건' }));
    expect(filter.getByRole('combobox', { name: '언어' })).toBeDefined();
    expect(screen.getByRole('button', { name: '적용' })).toBeDefined();
    expect(loadingShown()).toBe(false);
  });
});
