// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  CSRF_COOKIE,
  CSRF_HEADER,
  type DownloadedFile,
  createApiClient,
} from '../src/api/index.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { usePublicWrite } from '../src/site/public-write.ts';

/*
 * 비회원 쓰기 API를 부르는 훅: CSRF 토큰과 화면의 언어를 붙여 보내고, 실패를 방문자에게 보일 글로 바꾼다.
 */

const API = '/api/public/site/estimates';
const SHARED = '같은 인터넷을 함께 사용하는 사람의 요청도 함께 셉니다.';

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};

afterEach(cleanup);

function problem(status: number, extra: Record<string, unknown> = {}, headers = {}): Response {
  return new Response(JSON.stringify({ status, title: 'problem', ...extra }), {
    status,
    headers: { 'Content-Type': 'application/problem+json', ...headers },
  });
}

/** 버튼으로 보내고 결과나 실패의 글을 모으는 화면 */
function renderWrite(answer: () => Promise<Response>, { path = '/', download = false } = {}) {
  const fetchMock = vi.fn<typeof fetch>(answer);
  const client = createApiClient({
    fetch: fetchMock,
    readCookies: () => `${CSRF_COOKIE}=token`,
  });
  const results: unknown[] = [];
  function Page() {
    const write = usePublicWrite(API, { client });
    const send = () => {
      const sent: Promise<unknown> = download
        ? write.download({ area: 10 })
        : write.send({ area: 10 });
      sent.then(
        (value) => results.push(value),
        (error: unknown) => results.push(write.failureText(error)),
      );
    };
    return (
      <button type="button" aria-disabled={write.sending} onClick={send}>
        보내기
      </button>
    );
  }
  const router = createMemoryRouter(
    createPublicRoutes(
      [{ path: '/', page: Page, render: 'prerender', title: 't', description: 'd' }],
      { config, siteName: '사이트', layout: Outlet, notFound: Page },
    ),
    { initialEntries: [path] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  const button = () => screen.getByRole('button', { name: '보내기' });
  const press = async () => {
    fireEvent.click(button());
    await waitFor(() => {
      expect(results).toHaveLength(1);
    });
    return results[0];
  };
  return { fetchMock, button, press };
}

describe('usePublicWrite', () => {
  it('CSRF 토큰과 화면의 언어를 붙여 JSON으로 보내고 결과를 돌려준다', async () => {
    const { fetchMock, press } = renderWrite(() => Promise.resolve(Response.json({ total: 3 })), {
      path: '/en',
    });

    const result = await press();

    const [url, init] = fetchMock.mock.calls[0]!;
    expect(result).toEqual({ total: 3 });
    expect(url).toBe(`${API}?locale=en`);
    expect([init?.method, init?.body]).toEqual(['POST', '{"area":10}']);
    expect(new Headers(init?.headers).get(CSRF_HEADER)).toBe('token');
  });

  it('파일로 온 결과를 이름과 함께 돌려준다', async () => {
    const { fetchMock, press } = renderWrite(
      () =>
        Promise.resolve(
          new Response('내용', {
            headers: {
              'Content-Disposition': `attachment; filename*=UTF-8''${encodeURIComponent('견적서.txt')}`,
            },
          }),
        ),
      { download: true },
    );

    const file = (await press()) as DownloadedFile;

    expect(fetchMock.mock.calls[0]?.[1]?.method).toBe('POST');
    expect([file.filename, await file.blob.text()]).toEqual(['견적서.txt', '내용']);
  });

  it('응답을 기다리는 동안 보내는 중이다', async () => {
    let answer: (response: Response) => void = () => undefined;
    const { button } = renderWrite(
      () =>
        new Promise((resolve) => {
          answer = resolve;
        }),
    );

    fireEvent.click(button());
    await waitFor(() => {
      expect(button().getAttribute('aria-disabled')).toBe('true');
    });
    await act(async () => {
      answer(Response.json({}));
      await Promise.resolve();
    });

    await waitFor(() => {
      expect(button().getAttribute('aria-disabled')).toBe('false');
    });
  });

  it.each([
    [
      '짧은 구간의 한도',
      () => problem(429, {}, { 'Retry-After': '61' }),
      `요청이 많아 처리하지 못했습니다. 2분쯤 뒤에 다시 시도해 주세요. ${SHARED}`,
    ],
    [
      '하루의 한도',
      () => problem(429, {}, { 'Retry-After': '7201' }),
      `하루에 처리할 수 있는 횟수를 넘었습니다. 3시간쯤 뒤에 다시 시도해 주세요. ${SHARED}`,
    ],
    [
      '너무 큰 본문',
      () => problem(413, { detail: '요청이 너무 큽니다' }),
      '입력한 내용이 너무 깁니다. 내용을 줄여 다시 시도해 주세요.',
    ],
    [
      '서버가 알려 준 까닭',
      () => problem(409, { detail: '이미 마감되었습니다.' }),
      '이미 마감되었습니다.',
    ],
    [
      '서버의 오류',
      () => problem(500, { detail: '내부 사정' }),
      '처리됐는지 확인하지 못했습니다. 인터넷 연결을 확인하고 잠시 뒤에 다시 시도해 주세요.',
    ],
  ])('실패를 방문자에게 보일 글로 바꾼다: %s', async (_name, answer, text) => {
    const { press } = renderWrite(() => Promise.resolve(answer()));

    expect(await press()).toBe(text);
  });

  it('응답을 받지 못했으면 처리됐는지 모른다고 알린다', async () => {
    const { press } = renderWrite(() => Promise.reject(new TypeError('failed')));

    expect(await press()).toMatch(/^처리됐는지 확인하지 못했습니다/);
  });
});
