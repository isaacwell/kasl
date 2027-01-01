// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createCommentRoutes } from '../src/comment/routes.tsx';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { clearLinkToken } from '../src/site/link-token.ts';

/* 메일의 링크로 여는 댓글 화면(`/comment-delete#<토큰>`)을 토큰 없이 열었을 때의 안내 */

const PATH = '/comment-delete';
const fetchMock = vi.fn<typeof fetch>();

function open(hash = '', path = PATH) {
  window.history.replaceState(null, '', `${path}${hash}`);
  const router = createMemoryRouter(
    createPublicRoutes(createCommentRoutes({ classNames: {} }), {
      config: defaultSiteConfig,
      siteName: 'KASL',
      layout: Outlet,
      notFound: () => <PageHeading>not found</PageHeading>,
    }),
    { initialEntries: [path] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
  return screen.findByRole('heading', { level: 1 });
}
const reopened = () => document.querySelector('[data-kasl-link-reopen]');

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
});

afterEach(() => {
  cleanup();
  act(() => {
    clearLinkToken();
  });
  fetchMock.mockReset();
  vi.unstubAllGlobals();
  window.sessionStorage.clear();
  window.history.replaceState(null, '', '/');
});

describe('이메일의 링크로 여는 댓글 화면', () => {
  it.each([
    ['/comment-email-remove', 'email-remove', '이 주소 삭제', '이메일 주소를 삭제했습니다'],
    [
      '/comment-notice-off',
      'notice-off',
      '이 댓글의 답글 알림 끄기',
      '이 댓글의 답글 알림을 껐습니다',
    ],
    [
      '/comment-post-notice-off',
      'notice-off',
      '이 글의 댓글 알림 끄기',
      '이 글의 댓글 알림을 껐습니다',
    ],
  ])(
    '%s: 여는 것만으로는 부르지 않고, 버튼을 눌러야 부르며 결과로 초점이 간다',
    async (path, action, button, done) => {
      fetchMock.mockImplementation((input) =>
        Promise.resolve(
          (input instanceof Request ? input.url : input.toString()).includes('/csrf')
            ? new Response(JSON.stringify({ headerName: 'X-CSRF-TOKEN', token: 'csrf' }), {
                status: 200,
                headers: { 'Content-Type': 'application/json' },
              })
            : new Response(null, { status: 204 }),
        ),
      );
      const called = () =>
        fetchMock.mock.calls
          .map(([input]) => (input instanceof Request ? input.url : input.toString()))
          .filter((url) => url.includes('/api/public/comments/'));
      await open('#mail-token', path);
      const trigger = await screen.findByRole('button', { name: button });
      expect(called()).toEqual([]);
      expect(window.location.hash).toBe('');
      fireEvent.click(trigger);

      await vi.waitFor(() => {
        expect(document.activeElement?.textContent).toContain(done);
      });
      expect(called()).toHaveLength(1);
      expect(called()[0]).toContain(`/api/public/comments/${action}`);
    },
  );

  it('링크로 연 화면을 새로 고치면 쓸 수 없는 링크가 아니라 받은 링크를 다시 눌러 달라고 알린다', async () => {
    // 새로 고침: 메모리의 토큰은 없어지고 탭 저장소의 경로만 남는다
    window.sessionStorage.setItem('kasl.link-opened', PATH);
    await open();

    expect(reopened()?.textContent).toMatch(/^이메일의 링크로 여는 화면입니다\. /);
    expect(screen.queryByRole('button')).toBeNull();
  });

  it('처음부터 링크 없이 열면 쓸 수 없는 링크라고 알린다', async () => {
    await open();

    expect(reopened()).toBeNull();
    expect(document.querySelector('[data-kasl-comment-link] p')?.textContent).toMatch(/링크/);
  });

  it('서버가 쓸 수 없다고 한 링크는 다시 열라고 하지 않는다', async () => {
    fetchMock.mockImplementation(() =>
      Promise.resolve(
        new Response(JSON.stringify({ status: 404, code: 'not-found' }), {
          status: 404,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      ),
    );
    await open('#old-token');
    fireEvent.click(await screen.findByRole('button'));

    await vi.waitFor(() => {
      expect(screen.queryByRole('button')).toBeNull();
    });
    expect(reopened()).toBeNull();
    expect(window.sessionStorage.getItem('kasl.link-opened')).toBeNull();
  });

  /** 첫 요청에 `failure`로, 그 뒤에는 성공으로 답한다 */
  const failOnce = (failure: () => Promise<Response>) => {
    let failed = false;
    fetchMock.mockImplementation((input) => {
      if ((input instanceof Request ? input.url : input.toString()).includes('/csrf')) {
        return Promise.resolve(
          new Response(JSON.stringify({ headerName: 'X-CSRF-TOKEN', token: 'csrf' }), {
            status: 200,
            headers: { 'Content-Type': 'application/json' },
          }),
        );
      }
      if (failed) return Promise.resolve(new Response(null, { status: 204 }));
      failed = true;
      return failure();
    });
  };

  it('연결 문제나 서버 오류는 링크가 맞지 않는다고 하지 않고, 버튼을 다시 누르면 처리한다', async () => {
    failOnce(() => Promise.resolve(new Response(null, { status: 503 })));
    await open('#mail-token', '/comment-email-remove');
    fireEvent.click(await screen.findByRole('button', { name: '이 주소 삭제' }));

    await vi.waitFor(() => {
      expect(screen.getByRole('alert').textContent).toContain('잠시 뒤에 다시 시도해 주세요');
    });
    expect(document.body.textContent).not.toContain('링크가 맞지 않');
    fireEvent.click(screen.getByRole('button', { name: '이 주소 삭제' }));
    await vi.waitFor(() => {
      expect(document.activeElement?.textContent).toContain('이메일 주소를 삭제했습니다');
    });
  });

  it('쓸 수 없는 이메일 주소 삭제 링크는 개인정보 삭제를 요구할 화면을 알려 준다', async () => {
    failOnce(() =>
      Promise.resolve(
        new Response(JSON.stringify({ status: 400, code: 'validation' }), {
          status: 400,
          headers: { 'Content-Type': 'application/problem+json' },
        }),
      ),
    );
    await open('#old-token', '/comment-email-remove');
    fireEvent.click(await screen.findByRole('button', { name: '이 주소 삭제' }));

    await vi.waitFor(() => {
      expect(document.activeElement?.textContent).toContain('더 이상 사용할 수 없습니다');
    });
    expect(screen.getByRole('link').getAttribute('href')).toBe('/privacy-request');
  });
});
