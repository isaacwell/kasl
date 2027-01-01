// @vitest-environment jsdom
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { act, cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Outlet, RouterProvider, createMemoryRouter } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { koCommerce } from '../src/commerce/messages/ko.ts';
import { createCommerceRoutes } from '../src/commerce/routes.tsx';
import { defaultSiteConfig } from '../src/config/site-config.ts';
import { PageHeading } from '../src/routing/RouterShell.tsx';
import { createPublicRoutes } from '../src/routing/createPublicRoutes.tsx';
import { SiteProvider } from '../src/site/context.tsx';
import {
  confirmation,
  line,
  order,
  payment,
  withdrawal,
  withdrawalItem,
} from './commerce-fixtures.ts';

/* 구매자의 주문 화면: 주문 확인, 결제 결과, 주문 상세, 청약철회 신청 */

type Reply = { status?: number; body: unknown };
const replies = new Map<string, Reply | (() => Reply)>();
const sent: { path: string; body: unknown }[] = [];
const fetchMock = vi.fn<typeof fetch>();

const problem = (status: number, code: string, more: Record<string, unknown> = {}): Reply => ({
  status,
  body: { status, code, ...more },
});

const ORDER = '/api/member/commerce/orders/A-1';

const SITE = {
  config: { ...defaultSiteConfig, sells: true },
  name: '서점',
  menu: [],
  footer: { lines: [], links: [] },
  moduleParts: [],
  memberSections: [],
};

function open(path: string) {
  const router = createMemoryRouter(
    createPublicRoutes(
      createCommerceRoutes({
        loading: () => <p>loading</p>,
        failed: ({ onRetry }) => (
          <button type="button" onClick={onRetry}>
            retry
          </button>
        ),
      }),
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
  return router;
}
const title = (key: keyof typeof koCommerce) =>
  screen.findByRole('heading', { level: 1, name: koCommerce[key] });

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
    if (reply === undefined) return Promise.resolve(Response.json({}, { status: 404 }));
    const status = reply.status ?? 200;
    return Promise.resolve(
      Response.json(reply.body, {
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
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('주문 확인', () => {
  const pay = () => screen.getByRole('button', { name: '53,000원 결제' });

  it('확인란은 처음에 선택되어 있지 않고, 선택하지 않고 누르면 첫 확인란으로 초점이 가고 오류가 연결된다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, { body: confirmation() });
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');

    const boxes = screen.getAllByRole<HTMLInputElement>('checkbox');
    expect(boxes.map((box) => box.checked)).toEqual([false, false]);
    fireEvent.click(pay());

    await waitFor(() => {
      expect(document.activeElement).toBe(boxes[0]);
    });
    for (const box of boxes) {
      expect(box.getAttribute('aria-invalid')).toBe('true');
      const described = (box.getAttribute('aria-describedby') ?? '')
        .split(' ')
        .map((id) => document.getElementById(id)?.textContent ?? '')
        .join(' ');
      expect(described).toContain(koCommerce['kasl.commerce.confirm.noticeRequired']);
    }
    expect(sent).toEqual([]);
  });

  it('결제하지 않고 나가는 링크가 결제 버튼과 같은 줄에 있다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, { body: confirmation() });
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');

    const leave = screen.getByRole('link', {
      name: koCommerce['kasl.commerce.confirm.cancel'],
    });
    expect(leave.parentElement).toBe(pay().parentElement);
    expect(leave.getAttribute('href')).toBe('/orders');
  });

  it('결제할 금액이 0원이면 [주문 확정]이고, 표시한 문구를 모두 보낸 뒤 결과 화면으로 이동한다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, {
      body: confirmation({ action: 'CONFIRM', totalWon: 0 }),
    });
    replies.set(`POST ${ORDER}/confirm`, { body: { confirmed: true, launchPath: null } });
    replies.set(`GET ${ORDER}/payment`, { body: payment({ state: 'NOT_REQUIRED' }) });
    replies.set(`GET ${ORDER}`, {
      body: order({ totalWon: 0, payment: 'NOT_REQUIRED', paid: null }),
    });
    const router = open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');
    expect(screen.queryByRole('button', { name: /결제$/ })).toBeNull();
    for (const box of screen.getAllByRole('checkbox')) fireEvent.click(box);
    fireEvent.click(screen.getByRole('button', { name: '주문 확정' }));

    await title('kasl.commerce.result.title');
    expect(router.state.location.pathname).toBe('/orders/A-1/result');
    expect(sent).toEqual([
      {
        path: `${ORDER}/confirm`,
        body: {
          confirmed: [
            { item: 'summary', lineSeq: null, textHash: 'h0' },
            { item: 'terms', lineSeq: null, textHash: 'h1' },
            { item: 'made-to-order', lineSeq: 1, textHash: 'h2' },
            { item: 'terms-of-use', lineSeq: null, textHash: 'h3' },
          ],
        },
      },
    ]);
  });

  it('결제할 수 없는 사이트이면 결제 버튼과 확인란 대신 안내를 표시한다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, { body: confirmation({ action: 'UNAVAILABLE' }) });
    open('/orders/A-1/confirm');
    await screen.findByText(koCommerce['kasl.commerce.confirm.unavailable.title']);

    expect(screen.queryByRole('button', { name: /결제|확정/ })).toBeNull();
    expect(screen.queryAllByRole('checkbox')).toEqual([]);
  });

  it('결제창을 닫고 돌아오면 결제되지 않았다는 사실과 다시 결제하는 방법을 표시하고 화면 낭독기에 알린다', async () => {
    window.history.replaceState(null, '', '/orders/A-1/confirm?window=closed');
    replies.set(`GET ${ORDER}/confirmation`, { body: confirmation() });
    open('/orders/A-1/confirm?window=closed');
    await title('kasl.commerce.confirm.title');

    const closed = koCommerce['kasl.commerce.confirm.closed'];
    const notice = document.querySelector('[data-kasl-alert]');
    expect(notice?.textContent).toContain(closed);
    expect(notice?.textContent).toContain(`[${pay().textContent}] 버튼을 눌러`);
    await waitFor(() => {
      const live = [...document.querySelectorAll('[aria-live="polite"]')];
      expect(live.some((region) => region.textContent.includes(closed))).toBe(true);
    });
    // 새로 고침하면 그 사이에 결제했을 수 있으므로 안내를 남기지 않는다
    expect(window.location.search).toBe('');
    window.history.replaceState(null, '', '/');
  });

  it('결제창을 닫고 돌아왔더라도 서버가 결제를 확인하는 중이면 결제되지 않았다고 표시하지 않는다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, problem(409, 'payment-in-progress'));
    open('/orders/A-1/confirm?window=closed');
    await title('kasl.commerce.confirm.blocked.title');

    expect(screen.queryByText(koCommerce['kasl.commerce.confirm.closed'])).toBeNull();
    expect(
      screen.getByRole('link', { name: koCommerce['kasl.commerce.confirm.inProgress.link'] }),
    ).toBeDefined();
  });

  it('판매자가 거부하면 알린 이유를 버튼 앞에 표시하고, 선택한 확인란은 그대로 둔다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, { body: confirmation() });
    replies.set(
      `POST ${ORDER}/confirm`,
      problem(409, 'site-refused', { detail: '품절되었습니다.' }),
    );
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');
    const boxes = screen.getAllByRole<HTMLInputElement>('checkbox');
    for (const box of boxes) fireEvent.click(box);
    fireEvent.click(pay());

    const alert = await screen.findByText('품절되었습니다.');
    expect(alert.closest('[role="alert"]')).not.toBeNull();
    expect(alert.compareDocumentPosition(pay()) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(boxes.every((box) => box.isConnected && box.checked)).toBe(true);
  });

  it('화면을 연 뒤에 문구가 변경되었으면 새 문구를 표시하고 확인을 처음부터 다시 받는다', async () => {
    let changed = false;
    replies.set(`GET ${ORDER}/confirmation`, () => {
      const page = confirmation();
      return {
        body: changed
          ? {
              ...page,
              notices: page.notices.map((notice) =>
                notice.item === 'terms'
                  ? { ...notice, text: '변경된 내용을 확인했습니다.', textHash: 'h9' }
                  : notice,
              ),
            }
          : page,
      };
    });
    replies.set(`POST ${ORDER}/confirm`, () => {
      changed = true;
      return problem(409, 'notices-changed');
    });
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');
    for (const box of screen.getAllByRole('checkbox')) fireEvent.click(box);
    fireEvent.click(pay());

    await screen.findByRole('checkbox', { name: /변경된 내용을 확인했습니다/ });
    expect(screen.getAllByRole<HTMLInputElement>('checkbox').map((box) => box.checked)).toEqual([
      false,
      false,
    ]);
    expect(
      screen.getAllByText(koCommerce['kasl.commerce.confirm.noticesChanged']).length,
    ).toBeGreaterThan(0);
  });

  it('적용될 이용약관의 버전을 새 창으로 열고, 화면을 연 뒤에 약관이 변경되면 새 버전을 표시하고 다시 확인받는다', async () => {
    const changedTo = '이 주문에는 판매자가 2027. 1. 1.에 시행한 이용약관(버전 4)이 적용됩니다.';
    let changed = false;
    replies.set(`GET ${ORDER}/confirmation`, () => {
      const page = confirmation();
      return {
        body: changed
          ? {
              ...page,
              termsVersion: 4,
              notices: page.notices.map((notice) =>
                notice.item === 'terms-of-use'
                  ? { ...notice, text: changedTo, textHash: 'h9' }
                  : notice,
              ),
            }
          : page,
      };
    });
    replies.set(`POST ${ORDER}/confirm`, () => {
      changed = true;
      return problem(409, 'notices-changed');
    });
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');
    const link = () => screen.getByRole('link', { name: /이 주문에 적용될 이용약관/ });
    expect(screen.getByText(/시행한 이용약관\(버전 3\)이 적용됩니다/)).toBeDefined();
    expect(link().getAttribute('href')).toBe('/terms/3');
    expect(link().getAttribute('target')).toBe('_blank');
    for (const box of screen.getAllByRole('checkbox')) fireEvent.click(box);
    fireEvent.click(pay());

    await screen.findByText(changedTo);
    expect(link().getAttribute('href')).toBe('/terms/4');
    expect(screen.getAllByRole<HTMLInputElement>('checkbox').some((box) => box.checked)).toBe(
      false,
    );
  });

  it('시행 중인 이용약관이 없으면 안내만 표시하고 링크를 두지 않는다', async () => {
    replies.set(`GET ${ORDER}/confirmation`, { body: confirmation({ termsVersion: null }) });
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.title');

    expect(screen.queryByRole('link', { name: /이용약관/ })).toBeNull();
  });

  it('다른 주문으로 대체되었으면 새 주문을 확인하는 링크를 표시한다', async () => {
    replies.set(
      `GET ${ORDER}/confirmation`,
      problem(409, 'order-changed', { detail: '주문이 변경되었습니다.', replacedBy: 'A-2' }),
    );
    open('/orders/A-1/confirm');
    await title('kasl.commerce.confirm.changed.title');

    expect(
      screen
        .getByRole('link', { name: koCommerce['kasl.commerce.confirm.changed.link'] })
        .getAttribute('href'),
    ).toBe('/orders/A-2/confirm');
  });
});

describe('결제 결과', () => {
  const outcome = () => document.querySelector('[data-kasl-order-outcome]');

  it('결과를 확인하는 동안 다시 결제하는 버튼이 없고, 결과가 나오면 role="status"의 글이 변경된다', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    let state: ReturnType<typeof payment> = payment({ state: 'CHECKING' });
    replies.set(`GET ${ORDER}/payment`, () => ({ body: state }));
    replies.set(`GET ${ORDER}`, () => ({ body: order({ payment: state.state }) }));
    open('/orders/A-1/result');
    await title('kasl.commerce.result.title');

    expect(outcome()?.getAttribute('role')).toBe('status');
    expect(outcome()?.textContent).toContain(koCommerce['kasl.commerce.result.CHECKING.title']);
    expect(
      screen.queryByRole('link', { name: koCommerce['kasl.commerce.result.toConfirm'] }),
    ).toBeNull();
    expect(screen.queryByRole('button', { name: /결제/ })).toBeNull();

    const region = outcome();
    state = payment();
    await act(() => vi.advanceTimersByTimeAsync(5_000));
    await waitFor(() => {
      expect(outcome()?.textContent).toContain(koCommerce['kasl.commerce.result.DONE.title']);
    });
    // 같은 영역의 글이 바뀌어야 읽힌다
    expect(outcome()).toBe(region);
  });

  it('결제하지 못했으면 이유와 대금이 결제되지 않았다는 것, 다시 결제하는 링크를 표시한다', async () => {
    replies.set(`GET ${ORDER}/payment`, {
      body: payment({ state: 'FAILED', failure: 'REJECTED', reason: '한도 초과' }),
    });
    replies.set(`GET ${ORDER}`, {
      body: order({ status: 'PENDING', payment: 'FAILED', paid: null }),
    });
    open('/orders/A-1/result');
    await title('kasl.commerce.result.title');

    for (const text of [
      koCommerce['kasl.commerce.result.FAILED.REJECTED'],
      '한도 초과',
      koCommerce['kasl.commerce.result.notPaid'],
    ]) {
      expect(outcome()?.textContent).toContain(text);
    }
    expect(
      screen
        .getByRole('link', { name: koCommerce['kasl.commerce.result.toConfirm'] })
        .getAttribute('href'),
    ).toBe('/orders/A-1/confirm');
  });
});

describe('주문 상세', () => {
  const show = async (
    requests: ReturnType<typeof withdrawal>[],
    change: Partial<ReturnType<typeof order>> = {},
    ready: string = koCommerce['kasl.commerce.withdrawal.requests'],
  ) => {
    replies.set(`GET ${ORDER}`, {
      body: order({
        withdrawal: {
          open: false,
          available: [],
          until: null,
          untilNotAsAgreed: null,
          restrictedLines: [],
          requests,
        },
        ...change,
      }),
    });
    open('/orders/A-1');
    await screen.findByText(ready);
  };

  it('판매자가 다른 근거로 수락했으면 구매자가 선택한 이유와 수락한 근거, 비용을 부담하는 사람을 표시한다', async () => {
    const accepted = withdrawal({
      status: 'ACCEPTED',
      ground: 'NOT_AS_AGREED',
      acceptedGround: 'CHANGE_OF_MIND',
      acceptedRefundWon: 50_000,
      items: [withdrawalItem({ acceptedQuantity: 1 })],
    });
    await show([accepted]);
    expect(
      screen.getByText(/판매자가 수락한 근거: 일반 청약철회\(.*비용은 구매자가 부담\)/),
    ).toBeTruthy();
    expect(screen.getByText(/구매자가 선택한 이유: 상품이 표시·광고나/)).toBeTruthy();
    cleanup();

    // 판매자가 부담한다고 표시하고 판매했으면 일반 청약철회여도 판매자가 부담한다
    await show([accepted], { returnCost: { kind: 'SELLER', amountWon: null, method: null } });
    expect(
      screen.getByText(/판매자가 수락한 근거: 일반 청약철회\(.*비용은 판매자가 부담\)/),
    ).toBeTruthy();
  });

  it('적게 환급하는 근거와 정정한 금액, 근거, 이유를 표시하고, 같은 내용은 한 번만 표시한다', async () => {
    const deducted = withdrawal({
      status: 'ACCEPTED',
      acceptedRefundWon: 40_000,
      shortfallBasis: 'RETURN_COST_AGREED',
      shortfallReason: '반환 배송비 1만 원',
      items: [withdrawalItem({ acceptedQuantity: 1 })],
    });
    await show([deducted]);
    expect(
      screen.getByText(
        /적게 환급하는 근거: 구매자가 부담하는 반환 비용을 .*\(전자상거래법 제18조 제9항\)/,
      ),
    ).toBeTruthy();
    expect(screen.getByText('판매자가 작성한 이유: 반환 배송비 1만 원')).toBeTruthy();
    expect(screen.getByText(/금액이나 그 근거에 동의하지 않으면/)).toBeTruthy();
    expect(document.querySelector('[data-kasl-refund-corrections]')).toBeNull();
    cleanup();

    const correction = {
      correctedAt: '2027-01-05T01:00:00Z',
      beforeWon: 40_000,
      totalWon: 30_000,
      refundedWon: 5_000,
      basis: 'ENTRY_MISTAKE' as const,
      reason: '배송비를 잘못 더했습니다.',
    };
    await show([{ ...deducted, acceptedRefundWon: 30_000, corrections: [correction] }]);
    expect(screen.getByText('판매자가 작성한 이유: 반환 배송비 1만 원')).toBeTruthy();
    const list = () => document.querySelector('[data-kasl-refund-corrections]')?.textContent;
    for (const text of [
      '정정하기 전 환급 금액: 40,000원, 정정한 환급 금액: 30,000원, 그 가운데 정정할 때까지 환급한 금액: 5,000원',
      '판매자가 금액을 정정한 근거: 판매자가 환급 금액을 잘못 입력했거나',
      '판매자가 작성한 정정 이유: 배송비를 잘못 더했습니다.',
    ]) {
      expect(list()).toContain(text);
    }
    expect(list()).not.toContain('더 환급하지 않습니다');
    cleanup();

    await show([
      {
        ...deducted,
        acceptedRefundWon: 5_000,
        shortfallBasis: 'PARTIAL_USE',
        shortfallReason: '사용한 흔적이 있습니다.',
        corrections: [
          {
            ...correction,
            totalWon: 5_000,
            basis: 'PARTIAL_USE',
            reason: '사용한 흔적이 있습니다.',
          },
        ],
      },
    ]);
    expect(screen.getAllByText(/사용한 흔적이 있습니다/)).toHaveLength(1);
    expect(list()).toContain('더 환급하지 않습니다');
  });

  it('청약철회가 아닌 환급을 정정한 기록은 환급 내역에 표시하고, 환급이 없어도 표시한다', async () => {
    const correction = {
      correctedAt: '2027-01-05T01:00:00Z',
      beforeWon: 50_000,
      totalWon: 0,
      refundedWon: 0,
      basis: 'SUPPLIED' as const,
      reason: '1월 4일에 상품을 배송했습니다.',
    };
    await show([], { refundCorrections: [correction] }, koCommerce['kasl.commerce.refunds.title']);
    const list = document.querySelector('[data-kasl-refund-corrections]')?.textContent;
    for (const text of [
      '정정하기 전 환급 금액: 50,000원, 정정한 환급 금액: 0원',
      '판매자가 금액을 정정한 근거: 판매자가 공급할 수 없다고 등록했지만',
      '판매자가 작성한 정정 이유: 1월 4일에 상품을 배송했습니다.',
      '더 환급하지 않습니다',
    ]) {
      expect(list).toContain(text);
    }
    expect(screen.getByText(/금액이나 그 근거에 동의하지 않으면/)).toBeTruthy();
  });

  it('일부만 수락한 신청은 상품마다 수락한 수량과 거절한 수량, 거절한 근거와 이유를 표시한다', async () => {
    await show([
      withdrawal({
        status: 'ACCEPTED',
        ground: 'NOT_AS_AGREED',
        partlyRejected: true,
        items: [
          withdrawalItem({ quantity: 3, acceptedQuantity: 3 }),
          withdrawalItem({
            lineSeq: 2,
            name: '책상',
            option: null,
            quantity: 2,
            acceptedQuantity: 1,
            rejectedQuantity: 1,
            rejectionBasis: 'AS_AGREED',
            rejectionReason: '표시한 색과 같습니다.',
            ordinaryRejectionBasis: 'USED',
            ordinaryRejectionReason: '조립해 사용했습니다.',
          }),
        ],
      }),
    ]);
    expect(
      screen.getByText(koCommerce['kasl.commerce.withdrawal.status.PARTLY_ACCEPTED']),
    ).toBeTruthy();
    const result = (seq: number) =>
      document.querySelector(`[data-kasl-withdrawal-item="${seq}"]`)?.textContent;
    expect(result(1)).toContain('원목 책장 (밝은 색)');
    expect(result(1)).toContain('신청한 수량 3개, 판매자가 수락한 수량 3개, 거절한 수량 0개');
    expect(result(1)).not.toContain('거절한 근거');
    for (const text of [
      '신청한 수량 2개, 판매자가 수락한 수량 1개, 거절한 수량 1개',
      '계약의 내용과 다르지 않습니다',
      '판매자가 알린 거절 이유: 표시한 색과 같습니다.',
      '일반 청약철회로도 수락하지 않은 근거: 구매자가 사용하거나',
      '일반 청약철회의 거절 이유: 조립해 사용했습니다.',
    ]) {
      expect(result(2)).toContain(text);
    }
    expect(screen.getByText(/국번 없이 1372/)).toBeTruthy();
  });

  it('돌려받을 물건과 그 밖의 상품을 함께 신청했으면 환급 기한을 나누어 표시한다', async () => {
    await show([withdrawal({ refundDueRule: 'MIXED', refundDueOn: '2027-01-06' })]);
    expect(screen.getByText(/그 밖의 상품의 대금은 판매자가 2027.*6.*까지/)).toBeTruthy();
    expect(screen.getByText(koCommerce['kasl.commerce.withdrawal.due.goods'])).toBeTruthy();
  });

  it('신청이 여러 건이면 취소하는 버튼의 이름을 상품으로 구분한다', async () => {
    await show([
      withdrawal(),
      withdrawal({ id: 8, items: [withdrawalItem({ lineSeq: 2, name: '책상', option: null })] }),
    ]);
    expect(
      screen.getByRole('button', { name: /신청한 청약철회 취소: 원목 책장 \(밝은 색\) 1개/ }),
    ).toBeTruthy();
    expect(screen.getByRole('button', { name: /신청한 청약철회 취소: 책상 1개/ })).toBeTruthy();
  });

  it('없는 주문과 다른 회원의 주문은 같은 안내를 표시한다', async () => {
    replies.set(`GET ${ORDER}`, problem(404, 'not-found'));
    open('/orders/A-1');
    await title('kasl.commerce.notFound.title');
  });
});

describe('계약 문서', () => {
  it('주문한 언어로 저장한 문서에 그 언어를 표시한다', async () => {
    replies.set(`GET ${ORDER}/contract`, {
      body: {
        text: 'Order number: A-1',
        locale: 'en',
        createdAt: '2027-01-01T00:10:00Z',
        sentAt: null,
        deliveryFailedAt: null,
        rewritten: false,
      },
    });
    open('/orders/A-1/contract');
    const text = await screen.findByText('Order number: A-1');
    expect(text.closest('[lang]')?.getAttribute('lang')).toBe('en');
    expect(screen.queryByText(/다시 작성한 문서/)).toBeNull();
  });

  it('문서에 있는 이 사이트의 약관 주소는 링크로 표시하고, 다른 사이트의 주소는 글자로 둔다', async () => {
    const terms = `${window.location.origin}/terms/versions/3`;
    replies.set(`GET ${ORDER}/contract`, {
      body: {
        text: `약관: ${terms}\n상품: https://other.example/a`,
        locale: 'ko',
        createdAt: '2027-01-01T00:10:00Z',
        sentAt: null,
        deliveryFailedAt: null,
        rewritten: false,
      },
    });
    open('/orders/A-1/contract');
    const link = await screen.findByRole('link', { name: new RegExp(terms) });
    expect(link.getAttribute('href')).toBe(terms);
    expect(screen.queryByRole('link', { name: /other\.example/ })).toBeNull();
    expect(screen.getByText(/https:\/\/other\.example\/a/)).toBeTruthy();
  });

  it('판매자의 정보를 추가해 다시 작성한 문서이면 그 사실과 작성일을 표시한다', async () => {
    replies.set(`GET ${ORDER}/contract`, {
      body: {
        text: '주문 번호: A-1',
        locale: 'ko',
        createdAt: '2027-01-05T00:10:00Z',
        sentAt: null,
        deliveryFailedAt: null,
        rewritten: true,
      },
    });
    open('/orders/A-1/contract');
    expect(
      (await screen.findByText(/판매자의 정보를 추가하여 .*다시 작성한 문서입니다/)).textContent,
    ).toContain('2027. 1. 5.');
  });
});

describe('청약철회 신청', () => {
  const submit = () => screen.getByRole('button', { name: '청약철회 신청' });

  it('이유는 처음에 선택되어 있지 않고, 선택하지 않고 누르면 초점이 첫 선택 항목으로 간다', async () => {
    replies.set(`GET ${ORDER}`, { body: order() });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    const group = screen.getByRole('radiogroup', { name: /청약철회의 이유/ });
    const radios = within(group).getAllByRole<HTMLInputElement>('radio');
    expect(radios.map((radio) => radio.checked)).toEqual([false, false]);
    fireEvent.click(submit());

    await waitFor(() => {
      expect(document.activeElement).toBe(radios[0]);
    });
    expect(sent).toEqual([]);
  });

  it('물건이면 이유마다 반환 비용을 누가 부담하는지 안내하고, 물건이 없으면 안내하지 않는다', async () => {
    replies.set(`GET ${ORDER}`, { body: order() });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    expect(screen.getByText(/비용은 구매자가 부담합니다/)).toBeTruthy();
    cleanup();

    replies.set(`GET ${ORDER}`, { body: order({ lines: [line({ kind: 'SERVICE' })] }) });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    expect(screen.queryByText(/비용은 구매자가 부담합니다/)).toBeNull();
  });

  it('화면 하나에서 신청이 끝나고, 결과의 제목으로 초점이 간다', async () => {
    replies.set(`GET ${ORDER}`, { body: order() });
    replies.set(`POST ${ORDER}/withdrawals`, { body: withdrawal() });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    fireEvent.click(screen.getByRole('radio', { name: /마음이 바뀌었습니다/ }));
    fireEvent.click(submit());

    await waitFor(() => {
      expect(document.activeElement?.textContent).toBe(
        koCommerce['kasl.commerce.withdrawal.done.title'],
      );
    });
    expect(sent).toEqual([
      {
        path: `${ORDER}/withdrawals`,
        body: {
          ground: 'CHANGE_OF_MIND',
          knownOn: null,
          detail: null,
          items: [{ lineSeq: 1, quantity: 1 }],
        },
      },
    ]);
  });

  const SEVERAL = () =>
    order({
      lines: [line({ quantity: 3 }), line({ seq: 2, name: '책상', option: null })],
      withdrawal: {
        open: true,
        available: [
          { lineSeq: 1, quantity: 2 },
          { lineSeq: 2, quantity: 1 },
        ],
        until: null,
        untilNotAsAgreed: null,
        restrictedLines: [],
        requests: [],
      },
    });

  it('상품이 하나이고 수량이 1이면 상품과 수량을 묻지 않는다', async () => {
    replies.set(`GET ${ORDER}`, { body: order() });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    expect(document.querySelector('[data-kasl-withdrawal-items]')).toBeNull();
  });

  it('상품이 여럿이면 모두 선택한 상태로 묻고, 선택한 상품과 수량만 보낸다', async () => {
    replies.set(`GET ${ORDER}`, { body: SEVERAL() });
    replies.set(`POST ${ORDER}/withdrawals`, { body: withdrawal() });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    const group = within(
      screen.getByRole('group', { name: koCommerce['kasl.commerce.withdrawal.items.legend'] }),
    );
    const boxes = group.getAllByRole<HTMLInputElement>('checkbox');
    expect(boxes.map((box) => box.checked)).toEqual([true, true]);
    const quantity = group.getByRole<HTMLInputElement>('textbox', { name: /원목 책장.*수량/ });
    expect(quantity.value).toBe('2');

    fireEvent.click(boxes[1] as HTMLElement);
    fireEvent.change(quantity, { target: { value: '3' } });
    fireEvent.click(screen.getByRole('radio', { name: /마음이 바뀌었습니다/ }));
    fireEvent.click(submit());
    await waitFor(() => {
      expect(document.activeElement).toBe(quantity);
    });
    expect(quantity.getAttribute('aria-invalid')).toBe('true');
    expect(sent).toEqual([]);

    fireEvent.change(quantity, { target: { value: '1' } });
    fireEvent.click(submit());
    await waitFor(() => {
      expect(sent.map((call) => call.body)).toMatchObject([
        { items: [{ lineSeq: 1, quantity: 1 }] },
      ]);
    });
  });

  it('상품을 하나도 선택하지 않으면 첫 확인란으로 초점이 가고 오류가 연결된다', async () => {
    replies.set(`GET ${ORDER}`, { body: SEVERAL() });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    const boxes = screen.getAllByRole('checkbox');
    for (const box of boxes) fireEvent.click(box);
    fireEvent.click(screen.getByRole('radio', { name: /마음이 바뀌었습니다/ }));
    fireEvent.click(submit());
    await waitFor(() => {
      expect(document.activeElement).toBe(boxes[0]);
    });
    expect(screen.getByText(koCommerce['kasl.commerce.withdrawal.items.required'])).toBeTruthy();
    expect(sent).toEqual([]);
  });

  it('처리하는 중인 신청이 있어도 남은 상품은 신청할 수 있고, 취소하면 결과의 제목으로 초점이 간다', async () => {
    let requests = [withdrawal()];
    replies.set(`GET ${ORDER}`, () => {
      const several = SEVERAL();
      return {
        body: {
          ...several,
          withdrawal: several.withdrawal === null ? null : { ...several.withdrawal, requests },
        },
      };
    });
    replies.set('POST /api/member/commerce/withdrawals/7/cancel', () => {
      requests = [];
      return { body: withdrawal({ status: 'CANCELLED_BY_BUYER' }) };
    });
    open('/orders/A-1/withdrawal');
    await title('kasl.commerce.withdrawal.title');
    expect(screen.getByText(koCommerce['kasl.commerce.withdrawal.pending.more'])).toBeTruthy();
    expect(submit()).toBeTruthy();

    fireEvent.click(screen.getByRole('button', { name: /신청한 청약철회 취소/ }));
    fireEvent.click(await screen.findByRole('button', { name: '신청 취소' }));
    await waitFor(() => {
      expect(document.activeElement?.textContent).toBe(
        koCommerce['kasl.commerce.withdrawal.cancelled'],
      );
    });
    expect(document.activeElement?.tagName).toBe('H2');
  });
});
