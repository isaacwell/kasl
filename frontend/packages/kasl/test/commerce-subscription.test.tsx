// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createCommerceRoutes } from '../src/commerce/routes.tsx';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { SiteProvider } from '../src/site/context.tsx';
import { confirmation, order, payment } from './commerce-fixtures.ts';
import {
  NEXT_DAY,
  REFUND_CHANGED,
  cancellation,
  immediately,
  priceChange,
  recurring,
  subscription,
  subscriptionSummary,
} from './commerce-subscription-fixtures.ts';

/* 구매자의 정기 결제 화면: 주문 확인의 조건, 목록, 해지, 금액 변경의 동의. 키보드와 배치, axe는 화면 E2E가 확인한다 */

interface Reply {
  status?: number;
  body: unknown;
}
const replies = new Map<string, Reply | (() => Reply)>();
const sent: { path: string; body: unknown }[] = [];
const fetchMock = vi.fn<typeof fetch>();

const DETAIL = '/api/member/commerce/subscriptions/5';
const ORDER = '/api/member/commerce/orders/A-1';

const SITE = {
  config: { ...defaultSiteConfig, sells: true },
  name: '서점',
  menu: [],
  footer: { lines: [], links: [] },
  moduleParts: [],
  memberSections: [],
};

async function open(path: string, title: string) {
  const router = createMemoryRouter(
    createPublicRoutes(
      createCommerceRoutes({ loading: () => <p>loading</p>, failed: () => <p>failed</p> }),
      {
        config: defaultSiteConfig,
        siteName: '서점',
        layout: Outlet,
        notFound: () => <PageHeading>not found</PageHeading>,
      },
    ),
    { initialEntries: [path] },
  );
  render(
    <QueryClientProvider client={new QueryClient()}>
      <SiteProvider value={SITE}>
        <RouterProvider router={router} />
      </SiteProvider>
    </QueryClientProvider>,
  );
  await screen.findByRole('heading', { level: 1, name: title });
  return router;
}

beforeEach(() => {
  vi.stubGlobal('fetch', fetchMock);
  vi.stubGlobal('scrollTo', vi.fn());
  fetchMock.mockImplementation((input, init) => {
    const url = input instanceof Request ? input.url : input.toString();
    const path = new URL(url, 'http://localhost').pathname;
    if (path.includes('/csrf')) {
      return Promise.resolve(Response.json({ headerName: 'X-CSRF-TOKEN', token: 'csrf' }));
    }
    const method = init?.method ?? (input instanceof Request ? input.method : 'GET');
    if (method === 'POST') {
      sent.push({
        path,
        body: typeof init?.body === 'string' ? (JSON.parse(init.body) as unknown) : null,
      });
    }
    const found = replies.get(`${method} ${path}`);
    const reply = typeof found === 'function' ? found() : found;
    const status = reply?.status ?? (reply === undefined ? 404 : 200);
    return Promise.resolve(
      Response.json(reply?.body ?? {}, {
        status,
        headers: {
          'Content-Type': status >= 400 ? 'application/problem+json' : 'application/json',
        },
      }),
    );
  });
});

afterEach(() => {
  cleanup();
  replies.clear();
  sent.length = 0;
  fetchMock.mockReset();
  vi.unstubAllGlobals();
});

const text = (element: Element | null) => (element?.textContent ?? '').replace(/\s+/g, ' ');
const region = (name: string) => screen.getByRole('region', { name });

describe('주문 확인의 정기 결제 조건', () => {
  const show = async (change: Parameters<typeof recurring>[0], totalWon: number) => {
    replies.set(`GET ${ORDER}/confirmation`, {
      body: confirmation({ totalWon, charges: [], recurring: recurring(change) }),
    });
    await open('/orders/A-1/confirm', '주문 확인');
    return text(region('정기 결제'));
  };

  it('주기와 금액, 서버가 계산한 다음 결제일, 해지의 방법과 효과를 표시한다', async () => {
    const terms = await show({}, 9_900);
    expect(terms).toContain('2027. 2. 1., 9,900원');
    expect(terms).toContain('결제한 기간이 끝날 때 종료하거나, 바로 종료하고');
    expect(terms).toContain('해지하면 더 결제되지 않습니다');
    expect(screen.getByRole('button', { name: '결제 수단 등록하고 9,900원 결제' })).toBeDefined();
  });

  it('무료 기간이 2회차까지 이어지면 결제하지 않는 날을 결제일로 표시하지 않고, 처음 결제하는 날을 표시한다', async () => {
    const terms = await show({ introCycles: 3, regularChargeOn: '2027-04-01' }, 0);
    expect(terms).toContain('처음 3회 동안 결제할 금액이 없습니다');
    expect(terms).toContain('2027. 4. 1., 9,900원');
    expect(terms).not.toContain('2027. 2. 1.');
    expect(screen.getByRole('button', { name: '결제 수단 등록하고 시작' })).toBeDefined();
  });

  it('할인 기간이 여러 회이면 다음 결제일의 할인 금액과 정상 금액의 결제일을 구분한다', async () => {
    const terms = await show({ introCycles: 2, regularChargeOn: '2027-03-01' }, 4_900);
    expect(terms).toContain('2027. 2. 1., 4,900원');
    expect(terms).toContain('2027. 3. 1., 9,900원');
  });

  it('바로 해지하는 방법만 제공하는 사이트에는 기간이 끝날 때의 종료를 안내하지 않는다', async () => {
    const terms = await show({ cancellationChoices: ['IMMEDIATE_REFUND'] }, 9_900);
    expect(terms).toContain('해지하면 바로 종료되고');
    expect(terms).not.toContain('기간이 끝날 때 종료하거나');
  });
});

describe('결제 수단의 등록 창을 닫고 돌아온 때', () => {
  const notice = () => text(document.querySelector('[data-kasl-alert]'));

  it('첫 주문이면 등록을 취소했고 결제되지 않았다는 사실과 다시 등록하는 방법을 표시한다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, {
      body: confirmation({ totalWon: 9_900, charges: [], recurring: recurring() }),
    });
    await open('/orders/A-1/confirm?window=closed', '주문 확인');
    expect(notice()).toContain('결제 수단의 등록을 취소했습니다. 결제된 금액은 없습니다.');
    expect(notice()).toContain('[결제 수단 등록하고 9,900원 결제] 버튼을 눌러');
  });

  it('결제 수단을 변경하던 중이면 이전 결제 수단을 계속 사용한다는 사실을 함께 표시한다', async () => {
    replies.set(`GET ${DETAIL}`, { body: subscription() });
    await open('/orders/subscriptions/5?window=closed', '정기 결제 상세');
    expect(notice()).toContain('이번에 결제된 금액은 없습니다.');
    expect(notice()).toContain('이전에 등록한 결제 수단을 계속 사용합니다.');
    expect(notice()).toContain('[결제 수단 변경] 버튼을 눌러');
    expect(notice()).not.toContain('동의 요청');
  });

  it('금액 변경의 동의 요청이 있으면 동의를 다시 진행하는 방법도 표시한다', async () => {
    replies.set(`GET ${DETAIL}`, { body: subscription({ priceChange: priceChange() }) });
    await open('/orders/subscriptions/5?window=closed', '정기 결제 상세');
    expect(notice()).toContain('아래의 동의 요청을 확인한 뒤');
  });
});

it('결제 수단을 등록하지 못하면 결제 실패가 아니라 등록의 실패로 알린다', async () => {
  replies.set(`GET ${ORDER}`, {
    body: order({ status: 'PENDING', payment: 'FAILED', paid: null, recurring: recurring() }),
  });
  replies.set(`GET ${ORDER}/payment`, {
    body: payment({ state: 'FAILED', failure: 'REJECTED', enrollmentFailed: true }),
  });
  await open('/orders/A-1/result', '결제 결과');
  await screen.findByText(/카드사가 결제 수단의 등록을 승인하지 않았습니다/);
});

it('목록의 정기 결제마다 해지 화면의 링크가 있고, 상태를 글로 표시한다', async () => {
  replies.set('GET /api/member/commerce/subscriptions', {
    body: [
      subscriptionSummary(),
      subscriptionSummary({ id: 6, name: '잡지 구독', status: 'CANCEL_SCHEDULED' }),
    ],
  });
  await open('/orders/subscriptions', '정기 결제');
  const link = screen.getByRole('link', { name: /전자책 이용권.*해지/ });
  expect(link.getAttribute('href')).toBe('/orders/subscriptions/5/cancel');
  expect(screen.queryByRole('link', { name: /잡지 구독.*해지/ })).toBeNull();
  expect(screen.getByText('해지 예약됨')).toBeDefined();
});

it('이름이 같은 정기 결제의 링크는 이용 기간의 시작일로, 시작일까지 같으면 번호로 구분한다', async () => {
  const consentRequested = true;
  replies.set('GET /api/member/commerce/subscriptions', {
    body: [
      subscriptionSummary({ consentRequested }),
      subscriptionSummary({ id: 6, consentRequested }),
      subscriptionSummary({ id: 7, currentPeriodStart: '2027-01-15', consentRequested }),
      subscriptionSummary({ id: 8, name: '잡지 구독' }),
    ],
  });
  await open('/orders/subscriptions', '정기 결제');
  const names = [...document.querySelectorAll('li[data-kasl-subscription] a')].map(text);
  expect(names).toHaveLength(11);
  expect(new Set(names).size).toBe(11);
  expect(names).toContain('"전자책 이용권"(이용 기간 2027. 1. 15.부터) 정기 결제 해지하기');
  expect(names.filter((name) => name.includes('번호 6)'))).toHaveLength(3);
  expect(names).toContain('"잡지 구독" 정기 결제 해지하기');
});

describe('해지', () => {
  const options = () =>
    [...document.querySelectorAll<HTMLElement>('[data-kasl-cancel-option]')].map((card) => ({
      choice: card.dataset['kaslCancelOption'],
      text: text(card),
      button: within(card).getByRole('button'),
    }));
  const show = async () => {
    replies.set(`GET ${DETAIL}`, { body: subscription() });
    await open('/orders/subscriptions/5/cancel', '정기 결제 해지');
  };

  it('방법마다 종료일과 환급액을 표시하고, 서버가 준 순서와 같은 모양의 버튼을 두고, 미리 선택하지 않는다', async () => {
    replies.set(`GET ${DETAIL}/cancellation`, { body: cancellation() });
    await show();
    const [periodEnd, now] = options();
    expect([periodEnd?.choice, now?.choice]).toEqual(['PERIOD_END', 'IMMEDIATE_REFUND']);
    expect(periodEnd?.text).toMatch(/2027\. 1\. 31\..*0원/);
    expect(now?.text).toMatch(/2027\. 1\. 11\..*6,707원/);
    // 클래스가 같으면 크기와 색이 같다. 실제 크기는 화면 E2E가 측정한다
    expect(periodEnd?.button.className).toBe(now?.button.className);
    expect(document.querySelector('input, [aria-checked], [aria-pressed]')).toBeNull();
    expect(text(region('바로 종료할 때 환급액의 계산'))).toMatch(
      /9,900원.*31일 가운데 10일.*이용한 날에 포함하지 않음.*올림.*6,707원/,
    );
    expect(sent).toEqual([]);
  });

  it('누르면 이유나 확인을 요구하지 않고 표시한 환급액을 보내 해지하고, 결과로 초점을 옮긴다', async () => {
    replies.set(`GET ${DETAIL}/cancellation`, { body: cancellation() });
    replies.set(`POST ${DETAIL}/cancel`, {
      body: subscription({
        summary: subscriptionSummary({ status: 'ENDED', endReason: 'BUYER_REFUND' }),
      }),
    });
    await show();
    fireEvent.click(screen.getByRole('button', { name: '바로 해지' }));
    const done = await screen.findByRole('heading', { name: '정기 결제를 해지했습니다' });
    expect(document.activeElement).toBe(done);
    expect(screen.getByText(/6,707원을 오늘부터 3영업일 안에/)).toBeDefined();
    expect(sent).toEqual([
      { path: `${DETAIL}/cancel`, body: { choice: 'IMMEDIATE_REFUND', refundWon: 6_707 } },
    ]);
  });

  it('기간이 끝날 때 종료하는 방법은 환급액 0원을 보낸다', async () => {
    replies.set(`GET ${DETAIL}/cancellation`, { body: cancellation() });
    replies.set(`POST ${DETAIL}/cancel`, {
      body: subscription({ summary: subscriptionSummary({ status: 'CANCEL_SCHEDULED' }) }),
    });
    await show();
    fireEvent.click(screen.getByRole('button', { name: '기간이 끝날 때 해지' }));
    await screen.findByRole('heading', { name: '해지를 예약했습니다' });
    expect(sent[0]?.body).toEqual({ choice: 'PERIOD_END', refundWon: 0 });
  });

  it('화면을 연 뒤에 환급액이 달라지면 해지하지 않고 이유와 새 금액을 표시하며, 다시 누르면 새 금액을 보낸다', async () => {
    let changed = false;
    replies.set(`GET ${DETAIL}/cancellation`, () => ({
      body: changed ? NEXT_DAY : cancellation(),
    }));
    replies.set(`POST ${DETAIL}/cancel`, () => {
      if (changed) {
        return { body: subscription({ summary: subscriptionSummary({ status: 'ENDED' }) }) };
      }
      changed = true;
      return REFUND_CHANGED;
    });
    await show();
    fireEvent.click(screen.getByRole('button', { name: '바로 해지' }));

    const notice = await screen.findByRole('heading', {
      name: '환급액이 달라져 해지하지 않았습니다',
    });
    await waitFor(() => {
      expect(document.activeElement).toBe(notice);
    });
    expect(screen.getByText(/이용한 일수가 10일에서 11일로 늘었습니다/)).toBeDefined();
    // 구매자가 선택한 방법을 안내에 유지한다
    expect(screen.getByText(/이제 6,388원입니다.*“바로 해지” 버튼을 다시/)).toBeDefined();
    expect(options()[1]?.text).toMatch(/2027\. 1\. 12\..*6,388원/);
    expect(text(region('바로 종료할 때 환급액의 계산'))).toContain('31일 가운데 11일');
    // 알림 영역에 같은 내용을 한 번 더 두지 않는다
    expect(text(document.querySelector('[data-kasl-subscription-failure]'))).toBe('');

    fireEvent.click(screen.getByRole('button', { name: '바로 해지' }));
    await screen.findByRole('heading', { name: '정기 결제를 해지했습니다' });
    expect(sent.map((call) => call.body)).toEqual([
      { choice: 'IMMEDIATE_REFUND', refundWon: 6_707 },
      { choice: 'IMMEDIATE_REFUND', refundWon: 6_388 },
    ]);
  });

  it('다른 이유로 거부되면 서버의 이유를 알림 영역에 표시한다', async () => {
    replies.set(`GET ${DETAIL}/cancellation`, { body: cancellation() });
    replies.set(`POST ${DETAIL}/cancel`, {
      status: 409,
      body: { status: 409, code: 'conflict', detail: '결제를 확인하고 있습니다.' },
    });
    await show();
    fireEvent.click(screen.getByRole('button', { name: '바로 해지' }));
    await screen.findByText('결제를 확인하고 있습니다.');
    expect(screen.queryByText('환급액이 달라져 해지하지 않았습니다')).toBeNull();
  });

  it('계산 방법을 선택하지 않은 사이트는 구매자에게 유리한 방법으로 계산했다고 알린다', async () => {
    replies.set(`GET ${DETAIL}/cancellation`, {
      body: cancellation({ settingsDecided: false, options: [immediately()] }),
    });
    await show();
    expect(screen.getByText(/구매자의 환급액이 더 많은 방법으로 계산했습니다/)).toBeDefined();
    expect(options()).toHaveLength(1);
  });
});

describe('금액 변경의 동의', () => {
  const show = () => open('/orders/subscriptions/5/price-change', '정기 결제의 금액 변경');

  it('동의하는 문구를 그대로 표시하고, 응답하지 않고 화면을 닫으면 요청을 보내지 않는다', async () => {
    replies.set(`GET ${DETAIL}`, { body: subscription({ priceChange: priceChange() }) });
    const router = await show();
    expect(document.querySelector('[data-kasl-consent-text]')?.textContent).toBe(
      priceChange().text,
    );
    const consent = screen.getByRole('button', { name: '금액 변경에 동의' });
    const decline = screen.getByRole('button', { name: '동의하지 않음' });
    expect(consent.className).toBe(decline.className);
    await router.navigate('/orders/subscriptions/5');
    await waitFor(() => {
      expect(screen.queryByRole('button', { name: '금액 변경에 동의' })).toBeNull();
    });
    cleanup();
    expect(sent).toEqual([]);
  });

  it('응답 기한을 날짜로 표시하고, 이미 동의했으면 표시하지 않는다', async () => {
    replies.set(`GET ${DETAIL}`, { body: subscription({ priceChange: priceChange() }) });
    await show();
    expect(text(document.querySelector('dl'))).toContain('응답 기한2027. 1. 31.');
    expect(
      screen.getByText('응답하지 않고 화면을 닫아도 2027. 1. 31.까지 다시 응답할 수 있습니다.'),
    ).toBeDefined();
    cleanup();
    replies.set(`GET ${DETAIL}`, {
      body: subscription({ priceChange: priceChange({ status: 'CONSENTED', respondBy: null }) }),
    });
    await show();
    expect(document.body.textContent).not.toMatch(/응답 기한|까지 다시 응답/);
  });

  it('거절한 뒤에도 기한까지 동의로 변경할 수 있다고 알린다', async () => {
    replies.set(`GET ${DETAIL}`, {
      body: subscription({ priceChange: priceChange({ status: 'DECLINED' }) }),
    });
    await show();
    expect(
      screen.getByText('2027. 1. 31.까지는 이 화면에서 동의로 변경할 수 있습니다.'),
    ).toBeDefined();
    expect(screen.getByRole('button', { name: '금액 변경에 동의' })).toBeDefined();
    expect(screen.queryByRole('button', { name: '동의하지 않음' })).toBeNull();
    expect(text(document.querySelector('dl'))).toContain('응답 기한2027. 1. 31.');
  });

  it('동의하면 화면에 표시한 문구의 해시를 보낸다', async () => {
    let current = subscription({ priceChange: priceChange() });
    replies.set(`GET ${DETAIL}`, () => ({ body: current }));
    replies.set(`POST ${DETAIL}/price-change/consent`, () => {
      current = subscription({ priceChange: priceChange({ status: 'CONSENTED' }) });
      return { body: { status: 'CONSENTED', launchPath: null } };
    });
    await show();
    fireEvent.click(screen.getByRole('button', { name: '금액 변경에 동의' }));
    await screen.findByText('금액 변경에 동의했습니다');
    expect(sent).toEqual([{ path: `${DETAIL}/price-change/consent`, body: { textHash: 'p1' } }]);
  });
});

describe('정기 결제를 제공하지 않는 사이트', () => {
  // 이 사이트의 정기 결제 API는 모두 404다
  it.each(['', '/5', '/5/cancel', '/5/price-change'])(
    '주소(/orders/subscriptions%s)를 직접 열면 사이트의 없는 페이지와 같은 화면이다',
    async (path) => {
      await open(`/orders/subscriptions${path}`, '페이지를 찾을 수 없습니다');
      expect(document.querySelector('[data-kasl-not-found]')).not.toBeNull();
      // 문서 제목은 화면을 그린 다음에 달라진다
      await waitFor(() => {
        expect(document.title).toContain('페이지를 찾을 수 없습니다');
      });
      expect(document.body.textContent).not.toContain('정기 결제');
      expect(screen.queryByRole('link', { name: /정기 결제|주문/ })).toBeNull();
    },
  );

  it.each(['', '/5', '/5/cancel', '/5/price-change'])(
    '서버가 404로 응답한 주소(%s)는 로그인하지 않은 방문자에게도 없는 페이지로 표시하고, 이동한 화면은 그대로 표시한다',
    async (path) => {
      const unauthorized = { status: 401, body: { status: 401, code: 'unauthorized' } };
      for (const key of ['', '/5', '/5/cancellation']) {
        replies.set(`GET /api/member/commerce/subscriptions${key}`, unauthorized);
      }
      replies.set('GET /api/member/commerce/orders', {
        body: { items: [], page: 1, size: 20, totalItems: 0, totalPages: 0 },
      });
      document.head.innerHTML = '<meta name="kasl-not-found" content="true">';
      const router = await open(`/orders/subscriptions${path}`, '페이지를 찾을 수 없습니다');
      expect(router.state.location.pathname).toBe(`/orders/subscriptions${path}`);
      expect(fetchMock).not.toHaveBeenCalled();
      await act(() => router.navigate('/orders'));
      await screen.findByRole('heading', { level: 1, name: '주문 내역' });
      await act(() => router.navigate(-1));
      await screen.findByRole('heading', { level: 1, name: '페이지를 찾을 수 없습니다' });
      expect(router.state.location.pathname).toBe(`/orders/subscriptions${path}`);
      document.head.replaceChildren();
    },
  );

  it('주문 내역이 여러 쪽이어도 정기 결제의 링크를 표시하지 않는다', async () => {
    replies.set('GET /api/member/commerce/orders', {
      body: {
        items: [
          {
            orderNumber: 'A-1',
            firstItem: '원목 책장',
            itemCount: 1,
            status: 'CONFIRMED',
            payment: 'DONE',
            totalWon: 50_000,
            refundedWon: 0,
            placedAt: '2027-01-01T00:00:00Z',
            payableUntil: null,
            cycleNo: null,
            subscriptionId: null,
          },
        ],
        page: 1,
        size: 20,
        totalItems: 40,
        totalPages: 2,
      },
    });
    await open('/orders', '주문 내역');
    await waitFor(() => {
      expect(
        fetchMock.mock.calls.some(([url]) =>
          (url instanceof Request ? url.url : url.toString()).includes('/subscriptions'),
        ),
      ).toBe(true);
    });
    expect(screen.queryByRole('link', { name: /정기 결제/ })).toBeNull();
  });
});

it('제공하는 사이트에서 없는 정기 결제를 열면 목록으로 이동하는 링크를 표시한다', async () => {
  replies.set('GET /api/member/commerce/subscriptions', { body: [] });
  await open('/orders/subscriptions/99', '정기 결제를 찾을 수 없습니다');
  expect(
    screen
      .getAllByRole('link')
      .some((link) => link.getAttribute('href') === '/orders/subscriptions'),
  ).toBe(true);
});

it('결제 예정일이 지나 동의를 기다리면 결제하지 않았다고 알리고, 목록과 상세에서 동의 화면으로 이동할 수 있다', async () => {
  const summary = subscriptionSummary({
    amountWon: 0,
    nextChargeOn: null,
    nextChargeWon: null,
    consentRequested: true,
  });
  replies.set('GET /api/member/commerce/subscriptions', { body: [summary] });
  replies.set(`GET ${DETAIL}`, {
    body: subscription({ summary, priceChange: priceChange({ introEnded: true }) }),
  });
  const link = () => screen.getByRole('link', { name: /변경 내용을 확인하고 응답하기$/ });
  const router = await open('/orders/subscriptions', '정기 결제');
  expect(screen.getByText('구매자가 금액 변경에 동의하면 결제합니다')).toBeDefined();
  expect(link().getAttribute('href')).toBe('/orders/subscriptions/5/price-change');
  await router.navigate('/orders/subscriptions/5');
  await screen.findByText('구매자의 동의를 기다리고 있어 결제하지 않았습니다');
  expect(screen.getByText(/동의하면 동의한 날에 바로 결제합니다/)).toBeDefined();
  expect(link().getAttribute('href')).toBe('/orders/subscriptions/5/price-change');
});

it('다음 결제일에 그날 결제하는 금액을 함께 표시하고, 예정된 결제가 없으면 없다고 표시한다', async () => {
  replies.set('GET /api/member/commerce/subscriptions', {
    body: [
      subscriptionSummary({ amountWon: 0, nextChargeOn: '2027-04-01' }),
      subscriptionSummary({ id: 6, nextChargeOn: null, nextChargeWon: null }),
    ],
  });
  await open('/orders/subscriptions', '정기 결제');
  expect(screen.getByText('2027. 4. 1., 9,900원')).toBeDefined();
  expect(screen.getByText('지금 예정된 결제가 없습니다')).toBeDefined();
});
