// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { hydrateRoot } from 'react-dom/client';
import { renderToString } from 'react-dom/server';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, onTestFinished, vi } from 'vitest';
import { apiKey } from '../src/api/query.ts';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { type PublicRoute, routePreload } from '../src/routing/routes.ts';
import {
  PRIVACY_REQUEST_PROFILE_URL,
  PRIVACY_REQUEST_SUBMIT_URL,
  contactLooksValid,
} from '../src/site/PrivacyRequest.tsx';
import { PRIVACY_REQUEST_PATH } from '../src/site/policy-routes.tsx';
import { createPrivacyRequestRoutes } from '../src/site/privacy-request-routes.tsx';

/*
 * 방문자의 개인정보 요구 화면 (`/privacy-request`): 칸 검사, 첫 오류 칸으로 초점, 보낸 값, 완료 화면의 글자 안내.
 */

const config: SiteConfig = {
  ...defaultSiteConfig,
  i18n: { defaultLocale: 'ko', locales: ['ko', 'en'] },
};

let fetchMock: ReturnType<typeof vi.fn<typeof fetch>>;

const urlOf = (input: RequestInfo | URL): string =>
  typeof input === 'string' ? input : input instanceof URL ? input.href : input.url;

function app(client: QueryClient) {
  const routes = createPrivacyRequestRoutes({
    loading: () => <p>불러오는 중</p>,
    failed: () => <p>실패</p>,
  });
  const before: PublicRoute = {
    path: '/before',
    page: () => <p>앞 화면</p>,
    render: 'server',
    title: '앞 화면',
  };
  const router = createMemoryRouter(
    createPublicRoutes([...routes, before], {
      config,
      siteName: 'KASL',
      layout: Outlet,
      notFound: () => <p>없음</p>,
    }),
    { initialEntries: ['/before', PRIVACY_REQUEST_PATH], initialIndex: 1 },
  );
  return {
    router,
    element: (
      <QueryClientProvider client={client}>
        <RouterProvider router={router} />
      </QueryClientProvider>
    ),
  };
}

function renderPage() {
  const { router, element } = app(new QueryClient());
  render(element);
  return router;
}

beforeEach(() => {
  fetchMock = vi.fn<typeof fetch>((input) =>
    Promise.resolve(
      urlOf(input).startsWith(PRIVACY_REQUEST_PROFILE_URL)
        ? Response.json({ deadlineDays: 10, retentionYears: 3 })
        : Response.json({ id: 12, receivedOn: '2026-12-20', dueOn: '2026-12-30' }, { status: 201 }),
    ),
  );
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
  document.cookie = 'XSRF-TOKEN=test-token';
});

afterEach(() => {
  cleanup();
  vi.unstubAllGlobals();
});

describe('contactLooksValid', () => {
  it('이메일 주소와 숫자 8~15자의 전화번호만 받는다', () => {
    expect(
      ['name@example.com', '010-1234-5678', '02 123 4567', '카톡 아이디', '123', 'a@b'].map(
        contactLooksValid,
      ),
    ).toEqual([true, true, true, false, false, false]);
  });
});

describe('쓰던 요구를 두고 떠날 때', () => {
  const asked = () => screen.queryByRole('alertdialog');
  const closing = () => {
    const event = new Event('beforeunload', { cancelable: true });
    window.dispatchEvent(event);
    return event.defaultPrevented;
  };

  it('적은 내용이 있을 때만 묻는다. [계속 작성]이면 내용이 남고, [나가기]면 떠난다', async () => {
    const router = renderPage();
    const back = () => act(() => router.navigate(-1));
    const detail = await screen.findByRole<HTMLTextAreaElement>('textbox', { name: /^요구 내용/ });
    expect(closing()).toBe(false);
    detail.focus();
    fireEvent.change(detail, { target: { value: '주소를 고쳐 주세요' } });
    expect(closing()).toBe(true);

    await back();
    expect(asked()?.textContent).toContain(
      '아직 요구를 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 삭제됩니다.',
    );
    fireEvent.click(screen.getByRole('button', { name: '계속 작성' }));
    expect(document.activeElement).toBe(detail);
    expect(detail.value).toBe('주소를 고쳐 주세요');

    await back();
    fireEvent.click(screen.getByRole('button', { name: '나가기' }));
    expect(await screen.findByText('앞 화면')).toBeDefined();
    expect(closing()).toBe(false);
  });

  it('보낸 뒤에는 묻지 않는다', async () => {
    const router = renderPage();
    await screen.findByRole('button', { name: '요구 보내기' });
    fireEvent.click(screen.getByRole('checkbox', { name: '내 개인정보 보기(열람)' }));
    fireEvent.click(screen.getByRole('radio', { name: '본인' }));
    for (const [name, value] of [
      [/^요구 내용/, '보여 주세요'],
      [/^이름/, '김방문'],
      [/^결과를 받으실 연락처/, 'visitor@example.org'],
    ] as const) {
      fireEvent.change(screen.getByRole('textbox', { name }), { target: { value } });
    }
    fireEvent.click(screen.getByRole('button', { name: '요구 보내기' }));
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: '요구 보내기' })).toBeNull();
    });
    expect(closing()).toBe(false);
    await act(() => router.navigate(-1));
    expect(asked()).toBeNull();
    expect(await screen.findByText('앞 화면')).toBeDefined();
  });
});

describe('요구 화면', () => {
  it('서버의 기한 일수와 보관 해 수로 안내를 쓰고, 동의 체크박스 없이 처리 근거를 적는다', async () => {
    renderPage();

    expect(
      await screen.findByText('요구를 받은 날부터 10일 안에 결과를 알려 드립니다.'),
    ).toBeDefined();
    expect(screen.getByText(/3년 동안 보관한 뒤 파기합니다/)).toBeDefined();
    expect(screen.getByText(/제15조제1항제2호/)).toBeDefined();
    expect(screen.queryByRole('checkbox', { name: /동의합니다/ })).toBeNull();
  });

  it('미리 만든 HTML에 폼이 모두 있고, 서버의 값은 감춘 자리에 초기 데이터로 채운다', async () => {
    // Given: 빌드할 때 만든 HTML(서버의 값이 없다)
    // 프리렌더와 mount처럼 화면의 코드를 먼저 받는다
    const prerendered = app(new QueryClient());
    await routePreload(prerendered.router.state.matches)?.();
    const html = renderToString(prerendered.element);
    expect(html).toContain('<form');
    expect(html).not.toContain('불러오는 중');
    expect(html).toMatch(/<span style="visibility:hidden">요구를 받은 날부터 *일 안에/);
    // 값이 비어 이상하게 읽히는 문장이 하나도 드러나지 않는다: 비는 문장은 기한과 보관 기간 둘뿐이다
    expect(html.match(/visibility:hidden/g)).toHaveLength(2);

    // When: 서버가 값을 실어 준 문서에서 화면이 뜬다
    const client = new QueryClient({ defaultOptions: { queries: { staleTime: Infinity } } });
    client.setQueryData(apiKey(PRIVACY_REQUEST_PROFILE_URL), {
      deadlineDays: 10,
      retentionYears: 3,
    });
    const served = app(client);
    await routePreload(served.router.state.matches)?.();
    const container = document.createElement('div');
    container.innerHTML = html;
    document.body.append(container);
    const form = container.querySelector('form');
    const onRecoverableError = vi.fn();
    const root = await act(() => hydrateRoot(container, served.element, { onRecoverableError }));
    onTestFinished(() => {
      act(() => {
        root.unmount();
      });
      container.remove();
    });

    // Then: 같은 폼을 이어받고 값을 다시 묻지 않는다
    expect(onRecoverableError).not.toHaveBeenCalled();
    expect(container.querySelector('form')).toBe(form);
    expect(container.textContent).toContain('10일 안에 결과를 알려 드립니다');
    expect(container.innerHTML).not.toContain('visibility');
    expect(fetchMock).not.toHaveBeenCalled();
  });

  it('처리방침 링크는 모두 새 창으로 연다: 같은 창에서 열면 적던 내용이 사라진다', async () => {
    renderPage();
    const links = await screen.findAllByRole('link', { name: /처리방침.*\(새 창\)$/ });
    expect(links).toHaveLength(2);
    for (const link of links) {
      expect(link.getAttribute('href')).toBe('/privacy');
      expect(link.getAttribute('target')).toBe('_blank');
      expect(link.getAttribute('rel')).toBe('noopener noreferrer');
    }
  });

  it('빈 채로 보내면 보내지 않고 첫 오류 칸(요구하실 내용)으로 초점을 옮긴다', async () => {
    renderPage();
    const button = await screen.findByRole('button', { name: '요구 보내기' });

    fireEvent.click(button);

    await waitFor(() => {
      expect(document.activeElement).toBe(
        screen.getByRole('checkbox', { name: '내 개인정보 보기(열람)' }),
      );
    });
    const kindsError = screen.getByText('요구하실 내용을 한 가지 이상 선택해 주세요.');
    // 묶음의 오류는 초점을 받은 첫 항목에서만 읽히고, 나머지는 모양만 오류다
    const [first, ...others] = screen.getAllByRole('checkbox');
    expect(first!.getAttribute('aria-invalid')).toBe('true');
    expect(first!.getAttribute('aria-describedby')).toBe(kindsError.id);
    for (const checkbox of others) {
      expect(checkbox.hasAttribute('aria-invalid')).toBe(false);
      expect(checkbox.hasAttribute('data-invalid')).toBe(true);
    }
    expect(
      screen.getByRole('group', { name: /요구하실 내용/ }).getAttribute('aria-describedby') ?? '',
    ).not.toContain(kindsError.id);
    expect(screen.getByRole('radiogroup').getAttribute('aria-invalid')).toBe('true');
    expect(
      fetchMock.mock.calls.filter(([input]) => urlOf(input) === PRIVACY_REQUEST_SUBMIT_URL),
    ).toEqual([]);
  });

  it('보내면 고른 종류·요구한 사람·글을 보내고, 완료 화면에 접수 번호와 기한, 적은 연락처를 글자로 보인다', async () => {
    renderPage();
    await screen.findByRole('button', { name: '요구 보내기' });
    fireEvent.click(screen.getByRole('checkbox', { name: '틀린 개인정보 고치기(정정)' }));
    fireEvent.click(screen.getByRole('radio', { name: '본인' }));
    fireEvent.change(screen.getByRole('textbox', { name: /^요구 내용/ }), {
      target: { value: '주소를 고쳐 주세요' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /^이름/ }), {
      target: { value: '김방문' },
    });
    fireEvent.change(screen.getByRole('textbox', { name: /^결과를 받으실 연락처/ }), {
      target: { value: '010-1234-5678' },
    });

    fireEvent.click(screen.getByRole('button', { name: '요구 보내기' }));

    const done = within(
      (await screen.findByRole('heading', { name: '요구를 접수했습니다' }))
        .parentElement as HTMLElement,
    );
    expect(done.getByText('12')).toBeDefined();
    expect(done.getByText('010-1234-5678')).toBeDefined();
    const sent = fetchMock.mock.calls.find(
      ([input]) => urlOf(input) === PRIVACY_REQUEST_SUBMIT_URL,
    );
    expect(JSON.parse(sent?.[1]?.body as string)).toEqual({
      kinds: ['CORRECTION'],
      relation: 'SELF',
      requestDetail: '주소를 고쳐 주세요',
      requesterName: '김방문',
      requesterContact: '010-1234-5678',
      website: '',
    });
  });
});
