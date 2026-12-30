// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { koreanMonth } from '../src/i18n/format.ts';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { useState } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
  ImageContext,
  ImageDescriptionFields,
  TranslationPanel,
  clearAdminSessionStorage,
} from '../src/admin/index.ts';
import { originalLines } from '../src/admin/translation/TranslationCreatePage.tsx';
import { createAiAdmin } from '../src/ai/admin/index.ts';
import {
  describeAiError,
  isQuotaExceeded,
  limitScopeOf,
  personalDataOf,
} from '../src/ai/errors.ts';
import { VisitorAssistant, isVisitorAiPage, visitorSessionId } from '../src/ai/index.ts';
import {
  ApiError,
  CSRF_COOKIE,
  type InitialDataEntry,
  createApiClient,
  seedInitialData,
} from '../src/api/index.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { aiI18n } from '../src/ai/messages/index.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import {
  ME,
  createBackend,
  heading,
  json,
  me,
  mountApp,
  problem,
  leavingIsAsked,
} from './admin-fixtures.tsx';
import { chosenValue } from './select-helpers.ts';
import { unmountAll } from './mounted.ts';

/*
 * 번역 묶음(코어)과 AI 모듈(선택 모듈 `kasl-ai`)의 화면.
 * 본문 에디터가 든 화면(작성 보조, 번역 만들기)과 대화의 흐름 전체는 E2E가 본다.
 */

const STATUS = 'GET /api/admin/ai/status';
const ASSISTANT_STATUS = 'GET /api/admin/ai/assistant/status';
const t: Parameters<typeof describeAiError>[1] = (key, ...args) => aiI18n.t('ko', key, ...args);

const aiStatus = (overrides: Record<string, unknown> = {}) => ({
  enabled: true,
  paused: false,
  available: true,
  provider: 'fake',
  tasks: [],
  limit: { dailyLimit: 50, usedToday: 3 },
  visitorBlockedByPrivacy: false,
  ...overrides,
});
const assistantStatus = (overrides: Record<string, unknown> = {}) => ({
  available: true,
  enabled: true,
  tools: [{ name: 'list_posts', label: '게시글 목록 조회', risk: 'READ' }],
  maxInputChars: 2000,
  maxMessages: 40,
  maxToolCalls: 6,
  ...overrides,
});
const aiError = (status: number, code: string, extra: Record<string, unknown> = {}) =>
  new ApiError(status === 429 ? 'rate-limited' : 'client', status, { code, ...extra });

beforeEach(() => {
  vi.stubGlobal('scrollTo', vi.fn());
  sessionStorage.clear();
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

describe('AI 오류의 안내', () => {
  it('개인정보: 확인할 수 있는 것과 보낼 수 없는 것을 가르고 종류를 글자로 적는다', () => {
    const confirmable = aiError(422, 'ai-personal-data', {
      kinds: ['PHONE', 'EMAIL'],
      confirmable: true,
    });
    const blocked = aiError(422, 'ai-personal-data', {
      kinds: ['RESIDENT_NUMBER', 'NEW_KIND'],
      confirmable: false,
    });

    expect(personalDataOf(confirmable)).toEqual({ kinds: ['PHONE', 'EMAIL'], confirmable: true });
    expect(describeAiError(confirmable, t)).toContain('전화번호, 이메일 주소로 보이는 내용');
    expect(describeAiError(confirmable, t)).toContain('확인한 뒤 다시 보낼 수 있습니다.');
    // 모르는 종류는 서버의 이름 그대로 적는다
    expect(describeAiError(blocked, t)).toContain('주민등록번호, NEW_KIND로 보이는 내용');
    expect(describeAiError(blocked, t)).toContain('보낼 수 없습니다.');
    // 방문자에게는 종류를 적지 않고 지우고 다시 쓰라고만 한다
    expect(describeAiError(blocked, t, 'visitor')).toBe(
      '개인정보로 보이는 내용이 있어 보내지 않았습니다. 해당 부분을 삭제하고 다시 입력해 주세요.',
    );
    expect(personalDataOf(aiError(422, 'ai-refused'))).toBeNull();
  });

  it('한도: 종류(scope)마다 다른 안내를 하고, 모르는 종류는 일반 안내다', () => {
    const limit = (scope: string) => aiError(429, 'ai-limit-exceeded', { scope });

    expect(limitScopeOf(limit('ADMIN_DAILY'))).toBe('ADMIN_DAILY');
    expect(describeAiError(limit('ADMIN_DAILY'), t)).toContain('내일 다시 사용할 수 있습니다.');
    expect(describeAiError(limit('CONVERSATION'), t)).toContain('새 대화를 시작해 주세요.');
    expect(describeAiError(limit('VISITOR_MINUTE'), t, 'visitor')).toContain('잠시 후 다시');
    expect(describeAiError(limit('SESSION_DAY'), t, 'visitor')).toContain('내일 다시 이용해');
    // 사이트 전체 하루 한도: 방문자 자신이 다 쓴 것이 아니므로 다른 글이다
    expect(limitScopeOf(limit('SITE_DAY'))).toBe('SITE_DAY');
    expect(describeAiError(limit('SITE_DAY'), t, 'visitor')).toBe(
      '오늘은 질문을 더 받을 수 없습니다. 내일 다시 이용해 주세요.',
    );
    // 모르는 종류는 일반 안내다
    expect(limitScopeOf(limit('SITE_MONTHLY'))).toBeNull();
    expect(limitScopeOf(limit('SOMETHING_NEW'))).toBeNull();
    expect(describeAiError(limit('SOMETHING_NEW'), t)).toContain('사용 한도를 넘어');
  });

  it('공급자의 사용 한도(503 ai-quota-exceeded): 관리자에게는 한도에 도달했다고, 방문자에게는 이용할 수 없다고 알린다', () => {
    const quota = aiError(503, 'ai-quota-exceeded', { key: 'VISITOR' });

    expect(isQuotaExceeded(quota)).toBe(true);
    expect(describeAiError(quota, t)).toBe(
      'AI 사용 한도에 도달했습니다. 최고관리자에게 알려 주세요.',
    );
    expect(describeAiError(quota, t, 'visitor')).toBe('지금은 이용할 수 없습니다.');
  });

  it('쓸 수 없음(reason), 거절, 쓸 수 없는 답, 만료를 가른다', () => {
    const unavailable = (reason: string) => aiError(503, 'ai-unavailable', { reason });

    expect(describeAiError(unavailable('disabled'), t)).toContain(
      'AI 기능을 활성화하지 않았습니다.',
    );
    expect(describeAiError(unavailable('paused'), t)).toContain('AI 기능이 중지되어 있습니다.');
    expect(describeAiError(unavailable('task-off'), t)).toContain(
      '이 작업을 활성화하지 않았습니다.',
    );
    expect(describeAiError(unavailable('provider-failed'), t)).toContain('응답하지 않습니다.');
    expect(describeAiError(unavailable('timeout'), t)).toContain('응답이 늦어 중단했습니다.');
    expect(describeAiError(unavailable('paused'), t, 'visitor')).toBe('지금은 이용할 수 없습니다.');
    expect(describeAiError(aiError(422, 'ai-refused'), t)).toContain('답하지 않았습니다.');
    expect(describeAiError(aiError(502, 'ai-invalid-output'), t)).toContain('사용할 수 없는 답');
    expect(describeAiError(aiError(410, 'ai-conversation-expired'), t)).toContain(
      '만료되었습니다.',
    );
    expect(describeAiError(new Error('boom'), t)).toBe(
      '요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.',
    );
  });
});

describe('방문자 AI의 도구', () => {
  it('켠 페이지(pages)는 경로 접두어로 비교한다. 없으면 모든 페이지다', () => {
    expect(isVisitorAiPage(null, '/anything')).toBe(true);
    expect(isVisitorAiPage([], '/anything')).toBe(true);
    expect(isVisitorAiPage(['/'], '/about')).toBe(true);
    expect(isVisitorAiPage(['/contact'], '/contact')).toBe(true);
    expect(isVisitorAiPage(['/contact'], '/contact/thanks')).toBe(true);
    // 토막 단위로 비교한다
    expect(isVisitorAiPage(['/contact'], '/contact-us')).toBe(false);
    expect(isVisitorAiPage(['/contact', '/help/'], '/help/faq')).toBe(true);
    expect(isVisitorAiPage(['/contact'], '/')).toBe(false);
  });

  it('세션 값은 무작위로 만들어 탭의 저장소에만 두고, 다시 물으면 같은 값이다', () => {
    const first = visitorSessionId();

    expect(first).toMatch(/^[A-Za-z0-9-]{8,64}$/);
    expect(visitorSessionId()).toBe(first);
    expect(sessionStorage.getItem('kasl-ai-session')).toBe(first);
    expect(localStorage.length).toBe(0);
    sessionStorage.clear();
    expect(visitorSessionId()).not.toBe(first);
  });
});

describe('방문자 AI', () => {
  const config: SiteConfig = {
    ...defaultSiteConfig,
    i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
  };
  const status = (overrides: Record<string, unknown> = {}) => ({
    available: true,
    name: '챗봇',
    nameLocale: 'ko',
    introLocale: 'ko',
    intro: '공개된 내용 안에서 안내합니다.',
    aiNotice: 'AI가 답변합니다.',
    privacyNotice: '개인정보를 입력하지 마세요.',
    contactPath: '/contact',
    maxInputChars: 20,
    maxQuestions: 3,
    pages: null,
    privacyPolicyPending: false,
    ...overrides,
  });
  const reply = (overrides: Record<string, unknown> = {}) => ({
    conversationId: 'c-1',
    reply: '10시에 엽니다.',
    replyFormat: 'TEXT',
    aiGenerated: true,
    notice: null,
    remainingQuestions: 2,
    contactPath: '/contact',
    state: 'signed-state-1',
    ...overrides,
  });
  type Handler = (body: Record<string, unknown>) => Response;

  /** `seed`를 주면 서버가 첫 HTML에 실어 준 것처럼 쿼리 캐시에 넣고, 화면은 기본값(첫 HTML의 상태만 쓴다)으로 둔다 */
  function open(path: string, routes: Record<string, Handler>, seed?: InitialDataEntry[]) {
    const calls: { key: string; body: Record<string, unknown> }[] = [];
    const fetchMock = vi.fn<typeof fetch>((input, init) => {
      const url = new URL(input instanceof Request ? input.url : input.toString(), 'http://x');
      const key = `${init?.method ?? 'GET'} ${url.pathname}${url.search}`;
      const body = (typeof init?.body === 'string' ? JSON.parse(init.body) : {}) as Record<
        string,
        unknown
      >;
      calls.push({ key, body });
      const handler = routes[key];
      return Promise.resolve(handler === undefined ? problem(404, 'not-found') : handler(body));
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const Page = () => (
      <>
        <PageHeading>page</PageHeading>
        {seed === undefined ? (
          <VisitorAssistant client={client} defaultOpen source="api" />
        ) : (
          <VisitorAssistant client={client} defaultOpen />
        )}
      </>
    );
    const router = createMemoryRouter(
      createPublicRoutes(
        [
          { path: '/', page: Page, render: 'server', title: 'home' },
          { path: '/contact', page: Page, render: 'server', title: 'contact' },
        ],
        { config, siteName: 'KASL', layout: Outlet, notFound: Page },
      ),
      { initialEntries: [path] },
    );
    const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
    seedInitialData(queryClient, seed ?? []);
    render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    return calls;
  }
  const STATUS_KO = 'GET /api/public/ai/status';
  const CHAT = 'POST /api/public/ai/chat';
  const ask = (text: string) => {
    fireEvent.change(screen.getByRole('textbox', { name: '질문' }), { target: { value: text } });
    fireEvent.click(screen.getByRole('button', { name: '보내기' }));
  };
  /**
   * 대화 창 안. 화면 낭독기용 알림 영역에도 같은 글이 조금 뒤에 들어가므로, 화면 전체에서 글로 찾으면 그 사이의 시간에 따라 둘이 나온다.
   */
  const assistant = () => {
    const root = document.querySelector<HTMLElement>('[data-kasl-visitor-ai]');
    if (root === null) throw new Error('대화 창이 없습니다');
    return within(root);
  };

  it('쓸 수 없거나(available 거짓, 404) 켠 페이지가 아니면 아무것도 그리지 않는다', async () => {
    const off = open('/', { [STATUS_KO]: () => json(200, status({ available: false })) });
    await waitFor(() => {
      expect(off).toHaveLength(1);
    });
    await screen.findByRole('heading', { level: 1 });
    expect(screen.queryByRole('button')).toBeNull();
    cleanup();

    open('/', {});
    await screen.findByRole('heading', { level: 1 });
    await waitFor(() => {
      expect(screen.queryByRole('button')).toBeNull();
    });
    cleanup();

    const elsewhere = open('/', { [STATUS_KO]: () => json(200, status({ pages: ['/contact'] })) });
    await waitFor(() => {
      expect(elsewhere).toHaveLength(1);
    });
    expect(screen.queryByRole('button')).toBeNull();
    cleanup();

    open('/contact', { [STATUS_KO]: () => json(200, status({ pages: ['/contact'] })) });
    expect(await screen.findByRole('button', { name: '챗봇에게 물어보기' })).toBeDefined();
  });

  it('이름과 소개가 화면과 다른 언어면 그 부분에만 그 언어를 붙인다 (WCAG 3.1.2)', async () => {
    open('/', {
      [STATUS_KO]: () =>
        json(200, status({ name: 'Guide', nameLocale: 'en', intro: 'Ask me.', introLocale: 'en' })),
    });
    const toggle = await screen.findByRole('button', { name: 'Guide에게 물어보기' });
    expect(toggle.hasAttribute('lang')).toBe(false);
    expect(toggle.querySelector('[lang="en"]')?.textContent).toBe('Guide');
    expect(screen.getByRole('heading', { name: 'Guide' }).lang).toBe('en');
    expect(screen.getByText('Ask me.').lang).toBe('en');
    cleanup();

    open('/', { [STATUS_KO]: () => json(200, status()) });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });
    expect(document.querySelector('[data-kasl-visitor-ai] [lang]')).toBeNull();
  });

  it('첫 HTML에 상태가 실려 있으면 API를 부르지 않고 그리고, 실려 있지 않으면 부르지도 그리지도 않는다', async () => {
    const seeded = open('/', {}, [{ url: '/api/public/ai/status', data: status() }]);
    expect(await screen.findByRole('button', { name: '챗봇에게 물어보기' })).toBeDefined();
    expect(seeded).toEqual([]);
    cleanup();

    const absent = open('/', { [STATUS_KO]: () => json(200, status()) }, []);
    await screen.findByRole('heading', { level: 1 });
    await Promise.resolve();
    expect(screen.queryByRole('button')).toBeNull();
    expect(absent).toEqual([]);
  });

  it('서버가 준 안내 문구와 한도를 보이고, 질문을 세션 값과 함께 보내 답을 글자로 그린다', async () => {
    const calls = open('/', {
      [STATUS_KO]: () => json(200, status()),
      [CHAT]: () => json(200, reply({ reply: '<b>10시</b>에 엽니다.' })),
    });
    const toggle = await screen.findByRole('button', { name: '챗봇에게 물어보기' });
    const panel = within(toggle.closest('section') ?? document.body);

    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    expect(panel.getByText(/AI가 답변합니다\./)).toBeDefined();
    const contact = panel.getByRole('link', { name: '문의하기' });
    expect(contact.getAttribute('href')).toBe('/contact');
    // 링크는 문장 안에 있다: 링크만 있으면 다음 문장("대화는 …")과 붙어 읽힌다
    expect(contact.parentElement?.textContent).toContain(
      '사이트 담당자에게 직접 물어보려면 문의하기를 이용해 주세요. 대화는 이 브라우저 탭에만 남고',
    );
    const input = screen.getByRole('textbox', { name: '질문' });
    expect(input.getAttribute('maxlength')).toBeNull();
    expect(document.getElementById(input.getAttribute('aria-describedby') ?? '')?.textContent).toBe(
      'Enter를 누르면 줄이 바뀝니다. 보내려면 [보내기] 버튼을 누르세요. 개인정보를 입력하지 마세요. 20자까지 입력할 수 있습니다. 이 대화의 남은 질문: 3개.',
    );

    ask('언제 여나요?');
    const answer = await panel.findByText('<b>10시</b>에 엽니다.');
    // 답은 꾸밈 없는 글이다
    expect(answer.querySelector('b')).toBeNull();
    const sent = calls.find((call) => call.key === CHAT)?.body;
    expect(sent).toMatchObject({ message: '언제 여나요?' });
    expect(sent?.['sessionId']).toBe(sessionStorage.getItem('kasl-ai-session'));
    expect(sent).not.toHaveProperty('state');
    expect(sent).not.toHaveProperty('locale');
    expect((input as HTMLTextAreaElement).value).toBe('');
    expect(panel.getByText(/남은 질문: 2개\./)).toBeDefined();

    // 서명된 대화는 탭 저장소에 두고, 다음 질문에 그대로 보낸다
    expect(sessionStorage.getItem('kasl-ai-visitor-conversation')).toContain('signed-state-1');
    ask('쉬는 날은요?');
    await waitFor(() => {
      expect(calls.filter((call) => call.key === CHAT)).toHaveLength(2);
    });
    expect(calls.findLast((call) => call.key === CHAT)?.body).toMatchObject({
      state: 'signed-state-1',
    });
  });

  it('AI가 답변한다는 고지는 읽는 순서에서 질문 입력 칸보다 앞에 있다 (사전 고지, 인공지능 기본법 제31조 ①)', async () => {
    open('/', { [STATUS_KO]: () => json(200, status()) });
    const toggle = await screen.findByRole('button', { name: '챗봇에게 물어보기' });
    const panel = within(toggle.closest('section') ?? document.body);

    const notice = panel.getByText(/AI가 답변합니다\./);
    const input = screen.getByRole('textbox', { name: '질문' });
    expect(notice.compareDocumentPosition(input) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
  });

  it('탭 저장소의 대화를 다시 그리고 이어 묻는다. 이어 쓸 수 없으면(410) 지우고 새 대화로 한 번 다시 묻는다', async () => {
    sessionStorage.setItem(
      'kasl-ai-visitor-conversation',
      JSON.stringify({
        state: 'old-state',
        remaining: 2,
        turns: [
          { id: 1, role: 'user', text: '앞 질문', notice: null },
          { id: 2, role: 'assistant', text: '앞 답', notice: null },
        ],
      }),
    );
    const calls = open('/', {
      [STATUS_KO]: () => json(200, status()),
      [CHAT]: (body) =>
        body['state'] === 'old-state'
          ? problem(410, 'ai-conversation-expired')
          : json(200, reply({ state: 'new-state', reply: '새 답' })),
    });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });
    expect(assistant().getByText('앞 답')).toBeDefined();

    ask('다음 질문');
    expect(await assistant().findByText('새 답')).toBeDefined();
    const sent = calls.filter((call) => call.key === CHAT).map((call) => call.body['state']);
    expect(sent).toEqual(['old-state', undefined]);
    // 이어 쓸 수 없던 대화의 줄은 지우고 새 대화만 남긴다
    expect(assistant().queryByText('앞 답')).toBeNull();
    expect(sessionStorage.getItem('kasl-ai-visitor-conversation')).toContain('new-state');
  });

  it('개인정보 차단(422)은 확인 없이 칸 옆에 알리고, 공급자의 사용 한도는 문의 링크와 함께 알린다', async () => {
    let failure = problem(422, 'ai-personal-data', { kinds: ['PHONE'], confirmable: false });
    const calls = open('/', {
      [STATUS_KO]: () => json(200, status()),
      [CHAT]: () => failure.clone(),
    });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });

    ask('010-1234-5678');
    const input = screen.getByRole('textbox', { name: '질문' });
    await waitFor(() => {
      expect(input.getAttribute('aria-invalid')).toBe('true');
    });
    expect(assistant().getByText(/해당 부분을 삭제하고 다시 입력해 주세요\./)).toBeDefined();
    expect(screen.queryByRole('alertdialog')).toBeNull();
    // 쓴 글은 그대로이고 다시 보내지 않았다
    expect((input as HTMLTextAreaElement).value).toBe('010-1234-5678');
    expect(calls.filter((call) => call.key === CHAT)).toHaveLength(1);

    failure = problem(503, 'ai-quota-exceeded', { key: 'VISITOR' });
    ask('언제 여나요?');
    const alert = await assistant().findByRole('alert');
    expect(alert.textContent).toContain('지금은 이용할 수 없습니다.');
    expect(within(alert).getByRole('link', { name: '문의하기' })).toBeDefined();
  });

  const PENDING =
    '방문자의 질문에 적용할 개인정보 처리방침을 준비하고 있어 지금은 이 사이트가 방문자의 질문을 받지 않습니다.';

  it('처리방침을 시행하기 전이면 질문을 입력하는 칸 대신 받지 않는 까닭을 보인다', async () => {
    const calls = open('/', {
      [STATUS_KO]: () => json(200, status({ privacyPolicyPending: true })),
    });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });

    expect(assistant().getByText(PENDING)).toBeDefined();
    expect(screen.queryByRole('textbox')).toBeNull();
    expect(screen.queryByRole('button', { name: '보내기' })).toBeNull();
    expect(calls.filter((call) => call.key === CHAT)).toHaveLength(0);
  });

  it('서버가 처리방침을 시행하기 전이라고 거절하면(409) 같은 안내로 바꾸고 초점을 그리로 옮긴다', async () => {
    open('/', {
      [STATUS_KO]: () => json(200, status()),
      [CHAT]: () => problem(409, 'privacy-policy-required'),
    });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });

    ask('언제 여나요?');

    const notice = (await assistant().findByText(PENDING)).closest('p');
    expect(document.activeElement).toBe(notice);
    expect(screen.queryByRole('textbox')).toBeNull();
  });

  it('너무 긴 질문과 빈 질문은 보내지 않는다', async () => {
    const calls = open('/', { [STATUS_KO]: () => json(200, status({ maxInputChars: 5 })) });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });

    fireEvent.click(screen.getByRole('button', { name: '보내기' }));
    expect(await assistant().findByText('질문을 입력해 주세요.')).toBeDefined();
    ask('여섯 글자 넘는 질문');
    expect(
      await assistant().findByText(
        '질문이 너무 깁니다. 5자까지 입력할 수 있으니 6자를 줄여 주세요.',
      ),
    ).toBeDefined();
    // 자르지 않는다
    expect(assistant().getByRole('textbox').getAttribute('maxlength')).toBeNull();
    expect(calls.filter((call) => call.key === CHAT)).toHaveLength(0);
  });

  it('마지막 질문의 답을 받으면 입력 칸이 사라지고 초점은 그 자리의 [새 대화]로 간다', async () => {
    open('/', {
      [STATUS_KO]: () => json(200, status()),
      [CHAT]: () => json(200, reply({ remainingQuestions: 0 })),
    });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });

    ask('언제 여나요?');
    screen.getByRole('textbox', { name: '질문' }).focus();

    const restart = await screen.findByRole('button', { name: '새 대화' });
    expect(screen.queryByRole('textbox', { name: '질문' })).toBeNull();
    await waitFor(() => {
      expect(document.activeElement).toBe(restart);
    });
  });

  it('서버가 대화의 질문 수를 다 썼다고 하면(429 CONVERSATION) 새 대화를 권하고 [새 대화]로 다시 시작한다', async () => {
    open('/', {
      [STATUS_KO]: () => json(200, status()),
      [CHAT]: () => problem(429, 'ai-limit-exceeded', { scope: 'CONVERSATION' }),
    });
    await screen.findByRole('button', { name: '챗봇에게 물어보기' });

    ask('언제 여나요?');

    const restart = await screen.findByRole('button', { name: '새 대화' });
    expect(screen.queryByRole('textbox', { name: '질문' })).toBeNull();
    expect(screen.getAllByText(/새 대화를 시작해 주세요\./).length).toBeGreaterThan(0);
    fireEvent.click(restart);
    expect(await screen.findByRole('textbox', { name: '질문' })).toBeDefined();
    expect(assistant().getByText(/남은 질문: 3개\./)).toBeDefined();
  });
});

describe('관리자 화면', () => {
  const ai = createAiAdmin();
  const aiApp = { nav: ai.nav, routes: ai.routes, extensions: ai.extensions };
  const overview = (overrides: Record<string, unknown> = {}) => ({
    type: 'board-post',
    id: 3,
    locale: 'ko',
    groupId: 'g-1',
    translatable: true,
    sameAsOriginal: [],
    locales: [
      {
        locale: 'ko',
        source: true,
        entry: { id: 3, locale: 'ko', status: 'PUBLISHED', title: '원문', aiAssist: null },
      },
      {
        locale: 'en',
        source: false,
        entry: { id: 9, locale: 'en', status: 'DRAFT', title: 'English', aiAssist: 'TRANSLATION' },
      },
      { locale: 'ja', source: false, entry: null },
    ],
    ...overrides,
  });
  const OVERVIEW = 'GET /api/admin/translations/board-post/3';
  const Panel = () => (
    <>
      <PageHeading>panel</PageHeading>
      <TranslationPanel type="board-post" id={3} version={1} />
    </>
  );
  const panelApp = {
    routes: [{ path: '/panel', page: Panel, title: 'panel' }],
    translations: [
      { type: 'board-post', label: '게시글', editPath: (id: number) => `/board-posts/${id}` },
    ],
  };

  it('언어판: 있는 언어판은 편집 화면으로 잇고 AI 번역을 표시하며, 없는 언어에는 [번역 만들기]를 둔다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [OVERVIEW]: () => json(200, overview()),
    });
    mountApp(backend.client, '/panel', panelApp);
    await heading('panel');

    const region = within(await screen.findByRole('region', { name: '번역본' }));
    const [korean, english, japanese] = region.getAllByRole('listitem');
    // 지금 보는 글은 링크가 아니다
    expect(within(korean as HTMLElement).queryByRole('link')).toBeNull();
    expect(korean?.textContent).toContain('원문(이 글)공개');
    expect(
      within(english as HTMLElement)
        .getByRole('link', { name: 'English' })
        .getAttribute('href'),
    ).toMatch(/\/board-posts\/9$/);
    expect(english?.textContent).toContain('임시');
    expect(english?.textContent).toContain('AI 번역');
    expect(japanese?.textContent).toContain('없음');
    expect(
      within(japanese as HTMLElement)
        .getByRole('link', { name: '일본어 번역 만들기' })
        .getAttribute('href'),
    ).toMatch(/\/translations\/board-post\/3\/new\?locale=ja$/);
  });

  it('언어판: 휴지통에 있는 언어는 "없음"이 아니라 휴지통에 있다고 적고, 새로 만든 뒤 복구하면 어떻게 되는지 알린다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [OVERVIEW]: () =>
        json(
          200,
          overview({
            locale: 'en',
            locales: [
              { locale: 'ko', source: false, original: false, entry: null, trashed: true },
              {
                locale: 'en',
                source: true,
                original: false,
                entry: { id: 3, locale: 'en', status: 'DRAFT', title: 'English', aiAssist: null },
                trashed: false,
              },
            ],
          }),
        ),
    });
    mountApp(backend.client, '/panel', panelApp);
    await heading('panel');

    const region = within(await screen.findByRole('region', { name: '번역본' }));
    const [korean, english] = region.getAllByRole('listitem');
    expect(korean?.textContent).toContain('휴지통에 있음');
    expect(korean?.textContent).not.toContain('없음');
    expect(english?.textContent).not.toContain('원문');
    expect(region.getByText(/새로 만든 뒤에 복구하면 .* 별도의 글로 복구됩니다/)).toBeDefined();
  });

  it('언어판: 원문과 글자가 똑같은 부분이 있으면 어느 부분인지 알리고, 없으면 알리지 않는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [OVERVIEW]: () => json(200, overview({ sameAsOriginal: ['TITLE', 'IMAGES'] })),
    });
    mountApp(backend.client, '/panel', panelApp);
    await heading('panel');
    const region = within(await screen.findByRole('region', { name: '번역본' }));
    expect(
      region.getByText('원문과 같은 부분이 있습니다: 제목, 이미지 설명. 번역했는지 확인해 주세요.'),
    ).toBeDefined();

    unmountAll();
    cleanup();
    const clean = createBackend({
      [ME]: () => json(200, me()),
      [OVERVIEW]: () => json(200, overview({ sameAsOriginal: [] })),
    });
    mountApp(clean.client, '/panel', panelApp);
    await heading('panel');
    await screen.findByRole('region', { name: '번역본' });
    expect(screen.queryByText(/원문과 같은 부분이 있습니다/)).toBeNull();
  });

  it('언어판: 글의 버전이 바뀌면(공개·저장) 목록을 다시 불러와 이 글 줄의 상태를 맞춘다', async () => {
    let status = 'DRAFT';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [OVERVIEW]: () => {
        const base = overview();
        const [korean, ...rest] = base.locales;
        return json(200, {
          ...base,
          locales: [{ ...korean, entry: { ...korean?.entry, status } }, ...rest],
        });
      },
    });
    const Bumping = () => {
      const [version, setVersion] = useState(1);
      return (
        <>
          <PageHeading>panel</PageHeading>
          <button
            type="button"
            onClick={() => {
              setVersion(version + 1);
            }}
          >
            publish
          </button>
          <TranslationPanel type="board-post" id={3} version={version} />
        </>
      );
    };
    mountApp(backend.client, '/panel', {
      ...panelApp,
      routes: [{ path: '/panel', page: Bumping, title: 'panel' }],
    });
    await heading('panel');
    const region = within(await screen.findByRole('region', { name: '번역본' }));
    expect(region.getAllByRole('listitem')[0]?.textContent).toContain('임시');

    status = 'PUBLISHED';
    fireEvent.click(screen.getByRole('button', { name: 'publish' }));
    await waitFor(() => {
      expect(region.getAllByRole('listitem')[0]?.textContent).toContain('공개');
    });
    expect(backend.count(OVERVIEW)).toBe(2);
  });

  it('언어판: 언어가 하나뿐인 사이트와 지원하지 않는 종류(404)에서는 그리지 않는다', async () => {
    const single = createBackend({
      [ME]: () => json(200, me()),
      [OVERVIEW]: () => json(200, overview({ locales: [overview().locales[0]] })),
    });
    mountApp(single.client, '/panel', panelApp);
    await heading('panel');
    await waitFor(() => {
      expect(single.count(OVERVIEW)).toBe(1);
    });
    expect(screen.queryByRole('region', { name: '번역본' })).toBeNull();
    cleanup();
    document.body.replaceChildren();

    const unsupported = createBackend({ [ME]: () => json(200, me()) });
    mountApp(unsupported.client, '/panel', panelApp);
    await heading('panel');
    await waitFor(() => {
      expect(unsupported.count(OVERVIEW)).toBe(1);
    });
    expect(screen.queryByRole('region', { name: '번역본' })).toBeNull();
  });

  it('대체 텍스트 제안: 누를 때마다 이미지 전송을 확인받고, 글의 정보와 글을 보내며, 개인정보가 있으면 확인한 뒤 다시 보낸다', async () => {
    const ALT = 'POST /api/admin/ai/alt-text';
    const suggestionBody = {
      fileId: 'file-1',
      alt: '안내판 사진',
      longDescription: '',
      imageText: '',
      uncertain: false,
      aiGenerated: true,
      provider: 'fake',
      model: 'fake-1',
    };
    const Fields = () => (
      <>
        <PageHeading>fields</PageHeading>
        <ImageContext value="  문의는 010-1234-5678로  " target={{ menu: 'board', id: 7 }}>
          <ImageDescriptionFields
            name="alt"
            fileId="file-1"
            value={{ altState: null, alt: '', longDescription: '' }}
            onChange={() => undefined}
          />
        </ImageContext>
      </>
    );
    const backend = createBackend({
      // 그 글(게시판 글 7)을 고칠 권한이 있어야 제안 버튼이 보인다
      [ME]: () => json(200, me({ permissions: ['board:VIEW', 'board:UPDATE'] })),
      [STATUS]: () =>
        json(
          200,
          aiStatus({
            tasks: [
              { key: 'alt-text', label: '대체 텍스트 제안', inputs: ['image'], output: 'JSON' },
            ],
          }),
        ),
      [ALT]: (body) =>
        (body as { personalDataConfirmed?: boolean }).personalDataConfirmed === true
          ? json(200, suggestionBody)
          : problem(422, 'ai-personal-data', { kinds: ['PHONE'], confirmable: true }),
    });
    mountApp(backend.client, '/fields', {
      routes: [{ path: '/fields', page: Fields, title: 'fields' }],
      extensions: ai.extensions,
    });
    await heading('fields');

    // 보내지 않기를 고르면 아무것도 보내지 않는다
    fireEvent.click(await screen.findByRole('button', { name: 'AI로 설명 제안받기' }));
    const send = await screen.findByRole('alertdialog', { name: '이미지 보내기' });
    expect(send.textContent).toContain('이 이미지가 AI 서비스 업체로 전송됩니다.');
    fireEvent.click(within(send).getByRole('button', { name: '보내지 않기' }));
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(backend.count(ALT)).toBe(0);

    fireEvent.click(screen.getByRole('button', { name: 'AI로 설명 제안받기' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog', { name: '이미지 보내기' })).getByRole(
        'button',
        { name: '보내기' },
      ),
    );
    const dialog = await screen.findByRole('alertdialog', {
      name: '개인정보로 보이는 내용이 있습니다',
    });
    expect(backend.bodyOf(ALT)).toEqual({
      fileId: 'file-1',
      target: { menu: 'board', id: 7 },
      imageSendConfirmed: true,
      context: '문의는 010-1234-5678로',
    });
    fireEvent.click(within(dialog).getByRole('button', { name: '확인하고 보내기' }));

    expect(await screen.findByText('안내판 사진')).toBeDefined();
    expect(backend.bodyOf(ALT)).toMatchObject({
      personalDataConfirmed: true,
      imageSendConfirmed: true,
    });
  });

  it('대체 텍스트 제안: "설명 요청"으로 저장할 수 없는 자리면 확신하지 못해도 그것을 권하지 않고 확인하라고 한다', async () => {
    const Fields = () => (
      <>
        <PageHeading>fields</PageHeading>
        <ImageContext value="" target={{ menu: 'popup-zone', id: 7 }}>
          <ImageDescriptionFields
            name="alt"
            fileId="file-1"
            value={{ altState: null, alt: '', longDescription: '' }}
            states={['DESCRIBED', 'DECORATIVE']}
            onChange={() => undefined}
          />
        </ImageContext>
      </>
    );
    const backend = createBackend({
      [ME]: () => json(200, me({ permissions: ['popup-zone:VIEW', 'popup-zone:UPDATE'] })),
      [STATUS]: () =>
        json(
          200,
          aiStatus({
            tasks: [
              { key: 'alt-text', label: '대체 텍스트 제안', inputs: ['image'], output: 'JSON' },
            ],
          }),
        ),
      'POST /api/admin/ai/alt-text': () =>
        json(200, {
          fileId: 'file-1',
          alt: '알 수 없는 기계',
          longDescription: '',
          imageText: '',
          uncertain: true,
          aiGenerated: true,
          provider: 'fake',
          model: 'fake-1',
        }),
    });
    mountApp(backend.client, '/fields', {
      routes: [{ path: '/fields', page: Fields, title: 'fields' }],
      extensions: ai.extensions,
    });
    await heading('fields');
    fireEvent.click(await screen.findByRole('button', { name: 'AI로 설명 제안받기' }));
    fireEvent.click(
      within(await screen.findByRole('alertdialog', { name: '이미지 보내기' })).getByRole(
        'button',
        { name: '보내기' },
      ),
    );

    expect(await screen.findByText(/이미지를 아는 사람에게 확인한 뒤/)).toBeDefined();
    expect(screen.getByRole('button', { name: '설명 입력란에 입력' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '설명 요청으로 두기' })).toBeNull();
  });

  it('AI 모듈을 등록하지 않은 사이트는 AI의 상태를 묻지도 않는다', async () => {
    const backend = createBackend({ [ME]: () => json(200, me()) });
    mountApp(backend.client, '/notices');
    await heading('Notice admin');

    expect(backend.calls.filter((call) => call.key.includes('/api/admin/ai/'))).toEqual([]);
    expect(screen.queryByRole('button', { name: 'AI 도우미' })).toBeNull();
    expect(screen.queryByRole('complementary')).toBeNull();
  });

  it('상단 막대·메뉴: 꺼진 사이트와 모듈이 없는 서버(404)에서는 AI 버튼·패널·메뉴가 없다', async () => {
    for (const status of [() => json(200, aiStatus({ enabled: false, available: false })), null]) {
      const backend = createBackend({
        [ME]: () => json(200, me()),
        ...(status === null ? {} : { [STATUS]: status }),
      });
      mountApp(backend.client, '/notices', aiApp);
      await heading('Notice admin');
      await waitFor(() => {
        expect(backend.count(STATUS)).toBe(1);
      });

      expect(screen.queryByRole('button', { name: 'AI 도우미' })).toBeNull();
      expect(screen.queryByRole('complementary')).toBeNull();
      expect(screen.queryByRole('link', { name: 'AI 사용량' })).toBeNull();
      expect(screen.queryByRole('link', { name: 'AI 번역 용어집' })).toBeNull();
      // 쓸 수 없으면 챗봇의 상태는 묻지 않는다
      expect(backend.count(ASSISTANT_STATUS)).toBe(0);
      cleanup();
      document.body.replaceChildren();
      document.head.replaceChildren();
    }
  });

  it('켠 사이트: 머리글의 [AI 도우미]는 곁 패널을 열고 닫는다. 사용량·용어집은 메뉴의 설정 묶음에 있다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdmin: false })),
      [STATUS]: () => json(200, aiStatus()),
      [ASSISTANT_STATUS]: () => json(200, assistantStatus()),
    });
    mountApp(backend.client, '/notices', aiApp);
    await heading('Notice admin');

    const toggle = await screen.findByRole('button', { name: 'AI 도우미' });
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
    expect(toggle.getAttribute('aria-controls')).toBe('kasl-side-panel');
    expect(toggle.getAttribute('aria-keyshortcuts')).toBe('Alt+Shift+A');
    // 닫혀 있는 동안 패널은 숨겨져 있다(랜드마크로 보이지 않는다)
    expect(screen.queryByRole('complementary')).toBeNull();
    // 최고관리자가 아니면 사용량 메뉴가 없다
    expect(screen.queryByRole('link', { name: 'AI 사용량' })).toBeNull();

    fireEvent.click(toggle);
    const panel = await screen.findByRole('complementary', { name: 'AI 도우미' });
    expect(toggle.getAttribute('aria-expanded')).toBe('true');
    // 화면을 옮기지 않는다
    expect(window.location.pathname).toBe('/manage-7f3a/notices');
    // 열면 초점이 질문 칸으로 간다
    await waitFor(() => {
      expect(document.activeElement).toBe(within(panel).getByRole('textbox', { name: /^질문/ }));
    });
    expect(sessionStorage.getItem('kasl-admin-session:side-panel-open')).toBe('true');

    // 닫으면 초점이 머리글 버튼으로 돌아온다
    fireEvent.click(within(panel).getByRole('button', { name: 'AI 도우미 닫기' }));
    await waitFor(() => {
      expect(screen.queryByRole('complementary')).toBeNull();
    });
    expect(document.activeElement).toBe(toggle);
    expect(toggle.getAttribute('aria-expanded')).toBe('false');
  });

  it('메뉴: 최고관리자에게 [AI 사용량]이, 번역을 켠 사이트에서 용어집 권한이 있으면 [AI 번역 용어집]이 설정 묶음에 보인다', async () => {
    const glossaryMenu = {
      key: 'ai-glossary',
      label: 'AI 번역 용어집',
      group: 'SETTINGS' as const,
      zone: 'CORE' as const,
      order: 400,
      personalData: false,
      actions: ['VIEW' as const, 'UPDATE' as const],
    };
    const backend = createBackend({
      [ME]: () => json(200, me({ menus: [...me().menus, glossaryMenu] })),
      [STATUS]: () =>
        json(200, aiStatus({ tasks: [{ key: 'translate', runnable: false, inputs: [] }] })),
      [ASSISTANT_STATUS]: () => json(200, assistantStatus()),
    });
    mountApp(backend.client, '/notices', aiApp);
    await heading('Notice admin');

    // 메뉴의 묶음은 AI의 상태가 온 뒤에 그려진다
    const settings = (await screen.findByRole('button', { name: '설정' })).closest('div');
    expect(settings).not.toBeNull();
    const group = within(settings as HTMLElement);
    expect(
      (await group.findByRole('link', { name: 'AI 사용량', hidden: true })).getAttribute('href'),
    ).toBe('/manage-7f3a/ai/usage');
    expect(
      group.getByRole('link', { name: 'AI 번역 용어집', hidden: true }).getAttribute('href'),
    ).toBe('/manage-7f3a/ai/glossary');
    // 머리글에는 링크로 두지 않는다
    expect(
      within(screen.getByRole('banner')).queryByRole('link', { name: 'AI 사용량' }),
    ).toBeNull();
  });

  it('챗봇: 개인정보 확인을 묻는 동안은 아직 보내지 않았으므로 답변을 작성하고 있다고 알리지 않는다', async () => {
    const CHAT = 'POST /api/admin/ai/assistant/chat';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [STATUS]: () => json(200, aiStatus()),
      [ASSISTANT_STATUS]: () => json(200, assistantStatus()),
      [CHAT]: () => problem(422, 'ai-personal-data', { kinds: ['PHONE'], confirmable: true }),
    });
    mountApp(backend.client, '/notices', aiApp);
    await heading('Notice admin');
    fireEvent.click(await screen.findByRole('button', { name: 'AI 도우미' }));
    fireEvent.change(await screen.findByRole('textbox', { name: /^질문/ }), {
      target: { value: '010-1234-5678로 안내해도 되나요?' },
    });

    fireEvent.click(screen.getByRole('button', { name: '보내기' }));
    // 보내는 동안에는 알린다
    expect(screen.getByText('AI가 답변을 작성하고 있습니다.')).toBeDefined();
    const dialog = await screen.findByRole('alertdialog', {
      name: '개인정보로 보이는 내용이 있습니다',
    });

    expect(screen.queryByText('AI가 답변을 작성하고 있습니다.')).toBeNull();
    fireEvent.click(within(dialog).getByRole('button', { name: '보내지 않기' }));
    await waitFor(() => {
      expect(screen.queryByRole('alertdialog')).toBeNull();
    });
    expect(screen.queryByText('AI가 답변을 작성하고 있습니다.')).toBeNull();
    expect(backend.count(CHAT)).toBe(1);
  });

  it('챗봇: 답을 글자로 그리고, 변경 도구의 카드는 [실행]을 눌러야 결정을 보낸다', async () => {
    const CHAT = 'POST /api/admin/ai/assistant/chat';
    const DECIDE = 'POST /api/admin/ai/assistant/chat/actions/a-1';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [STATUS]: () => json(200, aiStatus()),
      [ASSISTANT_STATUS]: () => json(200, assistantStatus()),
      [CHAT]: () =>
        json(200, {
          conversationId: 'c-1',
          reply: '<i>확인</i>이 필요합니다.',
          replyFormat: 'TEXT',
          aiGenerated: true,
          toolCalls: [{ tool: 'hide_post', label: '글 숨기기', status: 'PENDING_CONFIRMATION' }],
          actions: [
            {
              id: 'a-1',
              tool: 'hide_post',
              label: '글 숨기기',
              summary: '"안내" 글을 숨깁니다.',
              status: 'PENDING',
              expiresAt: '2026-11-28T00:10:00Z',
            },
          ],
          notice: null,
          remainingQuestions: 39,
          provider: 'fake',
          model: 'fake-model',
          state: 'admin-state-1',
        }),
      [DECIDE]: () =>
        json(200, {
          id: 'a-1',
          tool: 'hide_post',
          status: 'EXECUTED',
          result: '숨겼습니다.',
          executedAt: '2026-11-28T00:00:00Z',
          state: 'admin-state-2',
        }),
    });
    mountApp(backend.client, '/notices', aiApp);
    await heading('Notice admin');
    fireEvent.click(await screen.findByRole('button', { name: 'AI 도우미' }));

    fireEvent.change(await screen.findByRole('textbox', { name: /^질문/ }), {
      target: { value: '안내 글을 숨겨 줘' },
    });
    fireEvent.click(screen.getByRole('button', { name: '보내기' }));

    const answer = await screen.findByText('<i>확인</i>이 필요합니다.');
    expect(answer.querySelector('i')).toBeNull();
    expect(screen.getByText('도구: 글 숨기기 (확인 대기)')).toBeDefined();
    expect(backend.bodyOf(CHAT)).toEqual({ message: '안내 글을 숨겨 줘' });
    const cards = within(screen.getByRole('region', { name: '확인이 필요한 작업' }));
    expect(cards.getByText('"안내" 글을 숨깁니다.')).toBeDefined();
    // 카드가 보이는 것만으로는 아무것도 실행되지 않는다
    expect(backend.count(DECIDE)).toBe(0);

    fireEvent.click(cards.getByRole('button', { name: '실행' }));
    const result = await cards.findByText('실행했습니다: 글 숨기기.');
    // 카드는 서명된 대화에서 찾는다: 대화를 함께 보낸다
    expect(backend.bodyOf(DECIDE)).toEqual({ state: 'admin-state-1', decision: 'CONFIRM' });
    // 결정을 담은 새 대화를 탭 저장소에 둔다(로그아웃·세션 종료 때 코어가 지운다)
    await waitFor(() => {
      expect(sessionStorage.getItem('kasl-admin-session:ai-assistant')).toContain('admin-state-2');
    });
    expect(result.parentElement?.textContent).toContain('숨겼습니다.');
    await waitFor(() => {
      expect(document.activeElement).toBe(result.parentElement);
    });
    expect(cards.queryByRole('button')).toBeNull();
  });

  it('챗봇: 답 속의 화면 주소는 보이는 메뉴의 것만 링크가 되고, 누르면 본문만 바뀌며 패널과 대화는 남는다', async () => {
    const CHAT = 'POST /api/admin/ai/assistant/chat';
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [STATUS]: () => json(200, aiStatus()),
      [ASSISTANT_STATUS]: () => json(200, assistantStatus()),
      [CHAT]: () =>
        json(200, {
          conversationId: 'c-1',
          reply:
            '휴지통(/trash)과 공지(/notices/3)를 보세요. /popup-zone, /nowhere, https://example.org/trash는 링크가 아닙니다.',
          replyFormat: 'TEXT',
          aiGenerated: true,
          toolCalls: [],
          actions: [],
          notice: null,
          remainingQuestions: 39,
          provider: 'fake',
          model: 'fake-model',
          state: 'admin-state-1',
        }),
    });
    mountApp(backend.client, '/notices', aiApp);
    await heading('Notice admin');
    fireEvent.click(await screen.findByRole('button', { name: 'AI 도우미' }));
    fireEvent.change(await screen.findByRole('textbox', { name: /^질문/ }), {
      target: { value: '지운 글은?' },
    });
    fireEvent.click(screen.getByRole('button', { name: '보내기' }));

    const panel = within(await screen.findByRole('complementary', { name: 'AI 도우미' }));
    const trash = await panel.findByRole('link', { name: '/trash' });
    expect(trash.getAttribute('href')).toBe('/manage-7f3a/trash');
    expect(panel.getByRole('link', { name: '/notices/3' }).getAttribute('href')).toBe(
      '/manage-7f3a/notices/3',
    );
    // 메뉴에 없는 주소(권한이 없는 팝업존 등)와 바깥 주소는 글자 그대로다
    expect(panel.queryByRole('link', { name: '/popup-zone' })).toBeNull();
    expect(panel.queryByRole('link', { name: '/nowhere' })).toBeNull();
    expect(panel.queryByRole('link', { name: /example/ })).toBeNull();

    fireEvent.click(trash);
    await heading('휴지통');
    expect(screen.getByRole('complementary', { name: 'AI 도우미' })).toBeDefined();
    expect(panel.getByText(/휴지통\(/)).toBeDefined();
  });

  it.each([
    ['/ai/usage', 'AI 사용량'],
    ['/site-settings?tab=ai', '사이트 설정'],
  ])(
    '%s: 처리방침이 지금의 방문자 AI를 다루지 않으면 막혔다는 것과 푸는 방법을 알리고, 아니면 알리지 않는다',
    async (path, title) => {
      const open = async (visitorBlockedByPrivacy: boolean) => {
        const backend = createBackend({
          [ME]: () => json(200, me()),
          [STATUS]: () => json(200, aiStatus({ visitorBlockedByPrivacy })),
          'GET /api/admin/settings': () => json(200, []),
          [`GET /api/admin/ai/usage?month=${koreanMonth()}`]: () =>
            json(200, {
              month: koreanMonth(),
              requests: 0,
              inputTokens: 0,
              outputTokens: 0,
              quota: [],
              tasks: [],
              events: [],
            }),
        });
        mountApp(backend.client, path, { routes: ai.routes, extensions: ai.extensions });
        await heading(title);
      };

      await open(true);
      expect(
        await screen.findByText('방문자 AI가 방문자의 질문을 받지 않고 있습니다'),
      ).toBeDefined();
      expect(
        screen.getByRole('link', { name: '개인정보 처리방침으로 가기' }).getAttribute('href'),
      ).toMatch(/\/policy-documents$/);
      unmountAll();

      await open(false);
      expect(screen.queryByText('방문자 AI가 방문자의 질문을 받지 않고 있습니다')).toBeNull();
    },
  );

  it('사용량: 멈춤과 공급자의 사용 한도를 알리고 요청 수·토큰 수를 보인다(금액은 없다). 꺼진 사이트는 묻지 않는다', async () => {
    // 조회할 달은 처음부터 이번 달(한국 시간)이 채워져 있어 그 달로 묻는다
    const USAGE = `GET /api/admin/ai/usage?month=${koreanMonth()}`;
    const backend = createBackend({
      [ME]: () => json(200, me()),
      [STATUS]: () => json(200, aiStatus({ paused: true, available: false })),
      [USAGE]: () =>
        json(200, {
          month: '2026-11',
          requests: 12,
          inputTokens: 1000,
          outputTokens: 500,
          quota: [{ key: 'VISITOR', since: '2026-11-28T00:00:00Z' }],
          tasks: [
            {
              task: 'polish',
              label: '다듬기',
              requests: 12,
              failures: 1,
              inputTokens: 1000,
              outputTokens: 500,
            },
          ],
          events: [{ profile: 'VISITOR_ASSISTANT', event: 'NEW_EVENT', hits: 4 }],
        }),
    });
    mountApp(backend.client, '/ai/usage', { routes: ai.routes, extensions: ai.extensions });
    await heading('AI 사용량');

    expect(await screen.findByText('AI 기능이 중지되어 있습니다')).toBeDefined();
    expect(screen.getByRole('link', { name: '사이트 설정으로' }).getAttribute('href')).toMatch(
      /\/site-settings\?tab=ai$/,
    );
    expect(screen.getByText('AI 사용 한도에 도달한 키가 있습니다')).toBeDefined();
    expect(screen.getByText(/방문자 AI의 키: 방문자 AI가 중지되었습니다\./)).toBeDefined();
    // 조회할 달은 [연도][월]을 고르는 칸이다. 글로 적는 칸은 없다
    expect(screen.queryByRole('textbox', { name: /조회할/ })).toBeNull();
    expect(chosenValue(screen.getByRole('combobox', { name: '조회할 연도' }))).toBe(
      koreanMonth().slice(0, 4),
    );
    expect(chosenValue(screen.getByRole('combobox', { name: '조회할 달' }))).toBe(
      String(Number(koreanMonth().slice(5, 7))),
    );
    const summary = within(screen.getByRole('region', { name: '2026년 11월 사용량' }));
    expect(summary.getAllByText('1,000').length).toBeGreaterThan(0);
    expect(summary.queryByRole('progressbar')).toBeNull();
    // 모르는 사건 이름은 서버의 이름 그대로 적는다
    expect(screen.getByText('방문자 AI: NEW_EVENT')).toBeDefined();
    cleanup();
    document.body.replaceChildren();
    document.head.replaceChildren();

    const off = createBackend({
      [ME]: () => json(200, me()),
      [STATUS]: () => json(200, aiStatus({ enabled: false, available: false })),
    });
    mountApp(off.client, '/ai/usage', { routes: ai.routes, extensions: ai.extensions });
    await heading('AI 사용량');
    expect(await screen.findByText('AI 기능이 비활성화되어 있습니다')).toBeDefined();
    expect(off.count(USAGE)).toBe(0);
  });

  it('용어집: 낱말 쌍과 번역하지 않을 말을 고쳐 저장하고, 고칠 권한이 없으면 보기만 한다', async () => {
    const GLOSSARY = 'GET /api/admin/ai/glossary';
    const SAVE = 'PUT /api/admin/ai/glossary';
    const view = (canUpdate: boolean) => ({
      terms: [{ term: '행사', translations: { en: 'event' } }],
      keep: ['데모재단'],
      locales: ['en'],
      canUpdate,
      version: 3,
    });
    const glossaryMenu = {
      key: 'ai-glossary',
      label: 'AI 번역 용어집',
      group: 'SETTINGS' as const,
      zone: 'CORE' as const,
      order: 0,
      personalData: false,
      actions: ['VIEW' as const, 'UPDATE' as const],
    };
    const backend = createBackend({
      [ME]: () =>
        json(
          200,
          me({ permissions: ['ai-glossary:VIEW', 'ai-glossary:UPDATE'], menus: [glossaryMenu] }),
        ),
      [GLOSSARY]: () => json(200, view(true)),
      [SAVE]: () => json(200, { ...view(true), version: 4 }),
    });
    mountApp(backend.client, '/ai/glossary', { routes: ai.routes, extensions: ai.extensions });
    await heading('AI 번역 용어집');

    expect(
      (await screen.findByRole<HTMLInputElement>('textbox', { name: '1번 원문 용어' })).value,
    ).toBe('행사');
    fireEvent.change(screen.getByRole('textbox', { name: '1번 번역(영어)' }), {
      target: { value: 'gathering' },
    });
    await leavingIsAsked(screen.getByRole('link', { name: '대시보드' }));
    fireEvent.click(screen.getByRole('button', { name: '행 추가' }));
    fireEvent.change(await screen.findByRole('textbox', { name: '2번 원문 용어' }), {
      target: { value: '강좌' },
    });
    // 번역이 하나도 없는 행은 저장 전에 그 칸에 알린다
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    expect((await screen.findAllByText('번역을 하나 이상 입력해 주세요.')).length).toBeGreaterThan(
      0,
    );
    expect(
      screen.getByRole('textbox', { name: '2번 번역(영어)' }).getAttribute('aria-invalid'),
    ).toBe('true');
    expect(backend.count(SAVE)).toBe(0);
    fireEvent.change(screen.getByRole('textbox', { name: '2번 번역(영어)' }), {
      target: { value: 'course' },
    });
    fireEvent.click(screen.getByRole('button', { name: '저장' }));
    await waitFor(() => {
      expect(backend.count(SAVE)).toBe(1);
    });
    expect(backend.bodyOf(SAVE)).toEqual({
      terms: [
        { term: '행사', translations: { en: 'gathering' } },
        { term: '강좌', translations: { en: 'course' } },
      ],
      keep: ['데모재단'],
      version: 3,
    });
    cleanup();
    document.body.replaceChildren();
    document.head.replaceChildren();

    const viewer = createBackend({
      [ME]: () => json(200, me({ permissions: ['ai-glossary:VIEW'], menus: [glossaryMenu] })),
      [GLOSSARY]: () => json(200, view(false)),
    });
    mountApp(viewer.client, '/ai/glossary', { routes: ai.routes, extensions: ai.extensions });
    await heading('AI 번역 용어집');
    expect(
      await screen.findByText('이 용어집을 수정할 권한이 없어 보기만 할 수 있습니다.'),
    ).toBeDefined();
    expect(screen.queryByRole('button', { name: '저장' })).toBeNull();
  });

  it('점검 알림 ai-quota는 사용량 화면으로 잇는다', async () => {
    const backend = createBackend({
      [ME]: () => json(200, me({ superAdminFeatures: [{ key: 'reviews', label: '정기 점검' }] })),
      'GET /api/admin/dashboard/review-alerts': () =>
        json(200, [
          {
            kind: 'ai-quota',
            label: 'AI 사용 한도',
            reason: 'admin',
            message: '관리자 기능의 AI 키가 공급자의 사용 한도에 도달했습니다.',
            count: null,
            dueOn: null,
            link: 'ai-usage',
          },
        ]),
      'GET /api/admin/dashboard/blocked-schedules': () => json(200, []),
      'GET /api/admin/dashboard/image-slot-changes': () => json(200, []),
      'GET /api/admin/dashboard/unassigned-menus': () => json(200, []),
    });
    mountApp(backend.client, '/');
    await heading('대시보드');

    const section = within(await screen.findByRole('region', { name: '할 일' }));
    expect(
      section.getByRole('link', { name: 'AI 사용 한도 지금 처리' }).getAttribute('href'),
    ).toMatch(/\/ai\/usage$/);
  });
});

describe('로그인 세션의 탭 저장소', () => {
  it('로그아웃·세션 종료 때 지우는 값(kasl-admin-session:)만 지우고 다른 값은 둔다', () => {
    sessionStorage.setItem('kasl-admin-session:ai-assistant', '{"state":"s"}');
    sessionStorage.setItem('kasl-ai-session', 'visitor-session');

    clearAdminSessionStorage();

    expect(sessionStorage.getItem('kasl-admin-session:ai-assistant')).toBeNull();
    expect(sessionStorage.getItem('kasl-ai-session')).toBe('visitor-session');
  });
});

describe('저장본의 글자 미리보기', () => {
  it('저장본에서 글자만 문단별로 꺼낸다(HTML로 넣지 않는다)', () => {
    expect(
      originalLines(
        '<h2>안내</h2><p>첫 <strong>문단</strong></p><img data-kasl-file="f_1">' +
          '<ul><li>하나</li><li>둘</li></ul><table><caption>표</caption><tr><th>칸</th><td>값</td></tr></table>',
      ),
    ).toEqual(['안내', '첫 문단', '하나', '둘', '표', '칸', '값']);
    expect(originalLines('')).toEqual([]);
    expect(originalLines('글자만')).toEqual(['글자만']);
  });
});
