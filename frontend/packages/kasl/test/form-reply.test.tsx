// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { InquiryView } from '../src/api/types.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { FORM_REPLY_LINKS_URL, FORM_REPLY_VIEW_URL } from '../src/site/FormReply.tsx';
import { FORM_REPLY_PATH, createFormReplyRoutes } from '../src/site/form-reply-routes.tsx';
import { clearLinkToken } from '../src/site/link-token.ts';

/*
 * 1:1 문의의 답변 보기 (`/form-reply`): 메일 링크의 토큰을 주소에서 지우고 본문으로 보내 질문과 답변을 보인다.
 * 쓸 수 없는 링크와 토큰 없는 주소는 "링크 다시 받기"를 보이고, 그 결과 안내는 문의가 있든 없든 같다.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};

const INQUIRY: InquiryView = {
  id: 7,
  form: '문의하기',
  receivedAt: '2026-11-20T01:00:00Z',
  values: [
    { label: '이름', value: '김민지' },
    { label: '문의 내용', value: '주차할 곳이 있나요?' },
  ],
  answered: true,
  reply: '건물 뒤편에 있습니다.',
  repliedAt: '2026-11-21T01:00:00Z',
  purgeAt: '2027-11-20T01:00:00Z',
  linkExpiresAt: '2026-11-28T01:00:00Z',
  formPage: '/contact',
};

let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

function renderPage(hash: string) {
  window.history.replaceState(null, '', `${FORM_REPLY_PATH}${hash}`);
  const routes = createFormReplyRoutes({ loading: () => <p>불러오는 중</p> });
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config,
      siteName: 'KASL',
      layout: Outlet,
      notFound: () => <p>없음</p>,
    }),
    { initialEntries: [FORM_REPLY_PATH] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
}

const urlOf = (input: RequestInfo | URL): string =>
  typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;

function callsTo(url: string) {
  return fetchMock.mock.calls.filter(([input]) => urlOf(input).startsWith(url));
}

const bodyOf = (init: RequestInit | undefined): unknown => JSON.parse(init?.body as string);

beforeEach(() => {
  clearLinkToken();
  fetchMock = vi.fn<typeof fetch>((input) =>
    Promise.resolve(
      urlOf(input).startsWith(FORM_REPLY_VIEW_URL)
        ? Response.json(INQUIRY)
        : new Response(null, { status: 204 }),
    ),
  );
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
  document.cookie = 'XSRF-TOKEN=test-token';
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
  window.history.replaceState(null, '', '/');
});

describe('답변 보기', () => {
  it('링크의 토큰을 주소에서 지우고 본문으로 보내 질문과 답변, 링크 기한을 보인다', async () => {
    renderPage('#token-abc');

    expect(await screen.findByText('건물 뒤편에 있습니다.')).toBeDefined();
    expect(window.location.hash).toBe('');
    const [url, init] = callsTo(FORM_REPLY_VIEW_URL)[0] ?? [];
    expect(url === undefined ? '' : urlOf(url)).not.toContain('token-abc');
    expect(bodyOf(init)).toEqual({ token: 'token-abc' });
    expect(screen.getByRole('heading', { level: 1, name: '문의 답변 보기' })).toBeDefined();
    expect(screen.getByRole('heading', { level: 2, name: '문의 내용' })).toBeDefined();
    expect(screen.getByRole('heading', { level: 2, name: '답변' })).toBeDefined();
    expect(screen.getByText('주차할 곳이 있나요?')).toBeDefined();
    expect(screen.getByText(/이 링크는 .*까지 열 수 있습니다/)).toBeDefined();
  });

  it('사이트가 알려 준 양식 화면으로 가는 "다시 문의하기" 링크를 둔다', async () => {
    renderPage('#token-again');

    const link = await screen.findByRole('link', { name: '다시 문의하기' });
    expect(link.getAttribute('href')).toBe('/contact');
  });

  it('양식 화면을 모르면 "다시 문의하기"를 그리지 않는다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(Response.json({ ...INQUIRY, formPage: null })),
    );
    renderPage('#token-nopage');

    expect(await screen.findByText('건물 뒤편에 있습니다.')).toBeDefined();
    expect(screen.queryByRole('link', { name: '다시 문의하기' })).toBeNull();
  });

  it('답변이 아직 없으면 기다린다는 안내를 보인다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(Response.json({ ...INQUIRY, answered: false, reply: null, repliedAt: null })),
    );
    renderPage('#token-wait');

    expect(await screen.findByText(/아직 답변이 없습니다/)).toBeDefined();
  });

  it('사용할 수 없는 링크(404)면 알리고 링크 다시 받기를 보인다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(
        new Response(JSON.stringify({ status: 404, code: 'not-found' }), {
          status: 404,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      ),
    );
    renderPage('#token-old');

    expect((await screen.findByRole('alert')).textContent).toContain('사용할 수 없는 링크입니다');
    expect(screen.getByRole('button', { name: '링크 다시 받기' })).toBeDefined();
  });
});

describe('링크 다시 받기', () => {
  it('링크로 연 화면을 새로 고치면 받은 링크를 다시 눌러 달라고 알리고, 주소로 처음 열면 알리지 않는다', async () => {
    renderPage('');
    await screen.findByLabelText(/이메일 주소/);
    expect(document.querySelector('[data-kasl-link-reopen]')).toBeNull();
    cleanup();

    // 새로 고침: 메모리의 토큰은 없어지고 탭 저장소의 경로만 남는다
    window.sessionStorage.setItem('kasl.link-opened', FORM_REPLY_PATH);
    renderPage('');
    await screen.findByLabelText(/이메일 주소/);
    expect(document.querySelector('[data-kasl-link-reopen]')?.textContent).toMatch(
      /^이메일의 링크로 여는 화면입니다\. /,
    );
  });

  it('앞서 링크를 연 탭이라도 문의하기 화면에서 링크를 다시 받으러 왔으면 새로 고쳤다고 하지 않는다', async () => {
    window.sessionStorage.setItem('kasl.link-opened', FORM_REPLY_PATH);
    const opened = (path: string) =>
      vi
        .spyOn(window.performance, 'getEntriesByType')
        .mockReturnValue([{ name: `https://example.org${path}` } as PerformanceEntry]);
    const entries = opened('/contact');
    renderPage('');
    await screen.findByLabelText(/이메일 주소/);
    expect(document.querySelector('[data-kasl-link-reopen]')).toBeNull();
    cleanup();
    entries.mockRestore();

    window.sessionStorage.setItem('kasl.link-opened', FORM_REPLY_PATH);
    const reloaded = opened(FORM_REPLY_PATH);
    renderPage('');
    await screen.findByLabelText(/이메일 주소/);
    expect(document.querySelector('[data-kasl-link-reopen]')).not.toBeNull();
    reloaded.mockRestore();
  });

  it('토큰이 없으면 이메일 주소를 받고, 잘못된 주소는 칸 옆에 알리고 초점을 칸으로 옮긴다', async () => {
    renderPage('');

    const input = await screen.findByLabelText(/이메일 주소/);
    fireEvent.change(input, { target: { value: 'not-an-address' } });
    fireEvent.click(screen.getByRole('button', { name: '링크 다시 받기' }));

    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(input);
    expect(callsTo(FORM_REPLY_LINKS_URL)).toHaveLength(0);
  });

  it('보내면 문의 존재와 관계없는 같은 안내를 보이고 초점을 그 안내로 옮긴다', async () => {
    renderPage('');

    fireEvent.change(await screen.findByLabelText(/이메일 주소/), {
      target: { value: 'visitor@example.org' },
    });
    fireEvent.click(screen.getByRole('button', { name: '링크 다시 받기' }));

    const done = await screen.findByText(/요청을 받았습니다/);
    await waitFor(() => {
      expect(document.activeElement).toBe(done);
    });
    const [, init] = callsTo(FORM_REPLY_LINKS_URL)[0] ?? [];
    expect(bodyOf(init)).toEqual({ email: 'visitor@example.org' });
  });
});
