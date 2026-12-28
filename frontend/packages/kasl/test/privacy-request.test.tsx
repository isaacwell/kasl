// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { type SiteConfig, defaultSiteConfig } from '../src/config/site-config.ts';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import {
  PRIVACY_REQUEST_PATH,
  PRIVACY_REQUEST_PROFILE_URL,
  PRIVACY_REQUEST_SUBMIT_URL,
  contactLooksValid,
  createPrivacyRequestRoutes,
} from '../src/site/PrivacyRequest.tsx';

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

function renderPage() {
  const routes = createPrivacyRequestRoutes({
    loading: () => <p>불러오는 중</p>,
    failed: () => <p>실패</p>,
  });
  const router = createMemoryRouter(
    createPublicRoutes(routes, {
      config,
      siteName: 'KASL',
      layout: Outlet,
      notFound: () => <p>없음</p>,
    }),
    { initialEntries: ['/before', PRIVACY_REQUEST_PATH], initialIndex: 1 },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  );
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
      '아직 요구를 보내지 않았습니다. 이 화면에서 나가면 이 양식에 입력한 내용이 지워집니다.',
    );
    fireEvent.click(screen.getByRole('button', { name: '계속 작성' }));
    expect(document.activeElement).toBe(detail);
    expect(detail.value).toBe('주소를 고쳐 주세요');

    await back();
    fireEvent.click(screen.getByRole('button', { name: '나가기' }));
    expect(await screen.findByText('없음')).toBeDefined();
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
    expect(await screen.findByText('없음')).toBeDefined();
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
    // 하나 이상 선택하는 묶음이라 모든 체크박스가 오류 상태가 되고 같은 문구를 가리킨다
    for (const checkbox of screen.getAllByRole('checkbox')) {
      expect(checkbox.getAttribute('aria-invalid')).toBe('true');
      expect(checkbox.getAttribute('aria-describedby')).toBe(kindsError.id);
    }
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
