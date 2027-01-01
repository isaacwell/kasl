import { type Page, expect, test } from '@playwright/test';
import type { MyOrderPage } from '../src/commerce/api.ts';
import {
  confirmation,
  line,
  order,
  payment,
  withdrawal,
  withdrawalItem,
} from '../test/commerce-fixtures.ts';
import { LOCALHOST, h1, present, tabTo } from './auth-helpers.ts';
import { type Replies, expectAccessible, stubApi } from './commerce-helpers.ts';

/*
 * 구매자의 주문 화면(선택 모듈 `kasl-commerce`): 주문 내역, 주문 확인, 결제 결과, 주문 상세, 계약 문서, 청약철회 신청.
 * 견본 앱(`styleguide/orders-main.tsx`)에 실제 화면의 라우트를 등록하고, 주문 API의 응답은 여기서 정한다.
 */
test.use({ baseURL: LOCALHOST });

const API = '/api/member/commerce';
const ORDER = `${API}/orders/A-1`;
const CONFIRMATION = `GET ${ORDER}/confirmation`;
const DETAIL = `GET ${ORDER}`;
const PAYMENT = `GET ${ORDER}/payment`;
const CONTRACT = `GET ${ORDER}/contract`;

const CHECKING: Replies = {
  [DETAIL]: { body: order({ status: 'PENDING', payment: 'CHECKING', paid: null }) },
  [PAYMENT]: { body: payment({ state: 'CHECKING' }) },
};
const DOCUMENT: Replies = {
  [CONTRACT]: {
    body: {
      locale: 'ko',
      text: '주문 번호: A-1\n상품: 원목 책장\n청약철회: 상품을 받은 날부터 7일',
      sentAt: '2027-01-01T00:11:00Z',
      createdAt: '2027-01-01T00:10:00Z',
      deliveryFailedAt: null,
      rewritten: false,
    },
  },
};

const LIST: MyOrderPage = {
  items: [
    {
      orderNumber: 'A-1',
      firstItem: '원목 책장',
      itemCount: 2,
      status: 'CONFIRMED',
      payment: 'DONE',
      totalWon: 53_000,
      refundedWon: 10_000,
      placedAt: '2027-01-01T00:00:00Z',
      payableUntil: null,
      cycleNo: null,
      subscriptionId: null,
    },
    {
      orderNumber: 'A-2',
      firstItem: '표준국어대사전과함께읽는한국어어휘연구총서전집',
      itemCount: 1,
      status: 'PENDING',
      payment: 'NOT_STARTED',
      totalWon: 1_250_000,
      refundedWon: 0,
      placedAt: '2027-01-01T00:00:00Z',
      payableUntil: '2027-01-02T03:00:00Z',
      cycleNo: 3,
      subscriptionId: 1,
    },
  ],
  page: 1,
  size: 20,
  totalItems: 2,
  totalPages: 1,
};

const DETAILED = order({
  charges: [
    { kind: 'SHIPPING', label: '배송비', amountWon: 3_000 },
    { kind: 'DISCOUNT', label: '첫 구매 할인', amountWon: 1_000 },
  ],
  recipient: {
    name: '김받음',
    email: null,
    phone: '010-0000-0000',
    address: '서울특별시 중구 1',
  },
  refunds: [
    {
      amountWon: 1_000,
      completed: true,
      requestedAt: '2027-01-05T01:00:00Z',
      completedAt: '2027-01-05T01:01:00Z',
    },
  ],
  refundCorrections: [
    {
      correctedAt: '2027-01-05T01:00:00Z',
      beforeWon: 4_000,
      totalWon: 1_000,
      refundedWon: 0,
      basis: 'AGREED_WITH_BUYER',
      reason: '구매자와 통화해 금액을 다시 합의했습니다.',
    },
  ],
  withdrawal: {
    open: true,
    available: [],
    requests: [
      withdrawal({ refundDueOn: '2027-01-06', refundDueRule: 'MIXED' }),
      withdrawal({
        id: 6,
        status: 'ACCEPTED',
        partlyRejected: true,
        acceptedGround: 'CHANGE_OF_MIND',
        acceptedRefundWon: 50_000,
        shortfallBasis: 'RETURN_COST_AGREED',
        shortfallReason: '반환 배송비 1만 원을 제외했습니다.',
        corrections: [
          {
            correctedAt: '2027-01-05T01:00:00Z',
            beforeWon: 60_000,
            totalWon: 50_000,
            refundedWon: 0,
            basis: 'ENTRY_MISTAKE',
            reason: '배송비를 두 번 더했습니다.',
          },
        ],
        items: [
          withdrawalItem({
            quantity: 2,
            acceptedQuantity: 1,
            rejectedQuantity: 1,
            rejectionBasis: 'USED',
            rejectionReason: '조립해 사용했습니다.',
          }),
        ],
      }),
    ],
    restrictedLines: [1],
    until: '2027-01-08',
    untilNotAsAgreed: '2027-04-01',
  },
});

const open = async (page: Page, path: string, ready = 'main h1') => {
  await page.goto(`/orders.html?path=${encodeURIComponent(path)}`);
  await present(page, ready);
};

test.describe('화면마다 확대, 휴대폰 폭, 초점, 글자 간격, 두 테마의 axe', () => {
  const SCREENS: readonly (readonly [
    name: string,
    path: string,
    ready: string,
    replies: Replies,
  ])[] = [
    ['주문 내역', '/orders', '[data-kasl-order]', { [`GET ${API}/orders`]: { body: LIST } }],
    [
      '주문 확인',
      '/orders/A-1/confirm',
      'main input[type="checkbox"]',
      { [CONFIRMATION]: { body: confirmation() } },
    ],
    [
      '주문 확인(결제창을 닫고 돌아옴)',
      '/orders/A-1/confirm?window=closed',
      '[data-kasl-alert]',
      { [CONFIRMATION]: { body: confirmation() } },
    ],
    ['결제 결과(확인 중)', '/orders/A-1/result', '[data-kasl-order-outcome]', CHECKING],
    [
      '결제 결과(실패)',
      '/orders/A-1/result',
      '[data-kasl-order-outcome]',
      {
        [DETAIL]: { body: order({ status: 'PENDING', payment: 'FAILED', paid: null }) },
        [PAYMENT]: { body: payment({ state: 'FAILED', failure: 'REJECTED' }) },
      },
    ],
    ['주문 상세', '/orders/A-1', 'main h2', { [DETAIL]: { body: DETAILED } }],
    ['계약 문서', '/orders/A-1/contract', '[data-kasl-order-contract-text]', DOCUMENT],
    [
      '청약철회 신청',
      '/orders/A-1/withdrawal',
      'main input[type="radio"]',
      {
        [DETAIL]: {
          body: order({
            lines: [line({ quantity: 3 }), line({ seq: 2, name: '강의', kind: 'SERVICE' })],
            returnCost: { kind: 'BUYER_AMOUNT', amountWon: 5_000, method: null },
            withdrawal: {
              open: true,
              available: [
                { lineSeq: 1, quantity: 2 },
                { lineSeq: 2, quantity: 1 },
              ],
              requests: [withdrawal()],
              restrictedLines: [],
              until: '2027-01-08',
              untilNotAsAgreed: null,
            },
          }),
        },
      },
    ],
  ];
  for (const [name, path, ready, replies] of SCREENS) {
    test(name, async ({ page }) => {
      test.setTimeout(120_000);
      await stubApi(page, API, replies);
      await expectAccessible(page, () => open(page, path, ready));
    });
  }
});

test('결제창을 닫고 돌아오면 취소했다고 한 번 알리고, 새로 고침하면 다시 표시하지 않게 주소에서 표시를 제거한다', async ({
  page,
}) => {
  await stubApi(page, API, { [CONFIRMATION]: { body: confirmation() } });
  await open(page, '/orders/A-1/confirm?window=closed', '[data-kasl-alert]');
  const closed = '결제를 취소했습니다. 결제된 금액은 없습니다.';
  await expect(page.locator('[data-kasl-alert]')).toContainText(closed);
  await expect(page.locator('[aria-live="polite"]').filter({ hasText: closed })).toHaveCount(1);
  await expect(page).toHaveURL(/\/orders\/A-1\/confirm$/);
});

test('키보드만으로 주문을 확인한다: 선택하지 않은 확인란으로 초점이 가고, 모두 선택하면 확정된다', async ({
  page,
}) => {
  const sent = await stubApi(page, API, {
    [CONFIRMATION]: { body: confirmation({ action: 'CONFIRM', totalWon: 0, charges: [] }) },
    [`POST ${ORDER}/confirm`]: { body: { confirmed: true, launchPath: null } },
    [PAYMENT]: { body: payment({ state: 'NOT_REQUIRED' }) },
    [DETAIL]: { body: order({ totalWon: 0, payment: 'NOT_REQUIRED', paid: null }) },
  });
  await open(page, '/orders/A-1/confirm', 'main input[type="checkbox"]');
  const boxes = page.getByRole('checkbox');
  await expect(boxes).toHaveCount(2);
  for (const box of await boxes.all()) await expect(box).not.toBeChecked();

  await tabTo(page, page.getByRole('button', { name: '주문 확정' }));
  await page.keyboard.press('Enter');
  await expect(boxes.first()).toBeFocused();
  await expect(boxes.first()).toHaveAccessibleDescription(/내용을 확인하고 선택해 주세요/);
  await page.keyboard.press('Space');
  await tabTo(page, boxes.nth(1));
  await page.keyboard.press('Space');
  await tabTo(page, page.getByRole('button', { name: '주문 확정' }));
  await page.keyboard.press('Enter');

  await expect(h1(page, '결제 결과')).toBeFocused();
  await expect(page.locator('[data-kasl-order-outcome]')).toHaveAttribute('role', 'status');
  expect(sent.filter((call) => call.key.startsWith('POST'))).toHaveLength(1);
});

test('결과를 기다리는 화면에서 다시 확인하면 상태가 그대로여도 결과를 화면의 글로 표시한다', async ({
  page,
}) => {
  await stubApi(page, API, CHECKING);
  await open(page, '/orders/A-1/result', '[data-kasl-order-outcome]');
  await page.getByRole('main').getByRole('button').click();
  await expect(page.getByRole('main').getByText(/^다시 확인했습니다/)).toBeVisible();
});

test('계약 문서를 인쇄하면 버튼과 링크를 제외한다', async ({ page }) => {
  await stubApi(page, API, DOCUMENT);
  await open(page, '/orders/A-1/contract', '[data-kasl-order-contract-text]');
  const main = page.getByRole('main');
  await expect(main.getByRole('button').first()).toBeVisible();
  await page.emulateMedia({ media: 'print' });
  await expect(page.locator('[data-kasl-order-contract-text]')).toBeVisible();
  await expect(main.locator('button').first()).toBeHidden();
  await expect(main.locator('a').first()).toBeHidden();
});

test('키보드만으로 상품 하나의 수량을 정해 청약철회를 신청한다', async ({ page }) => {
  const several = order({
    lines: [line({ quantity: 3 }), line({ seq: 2, name: '책상', option: null })],
    withdrawal: {
      open: true,
      available: [
        { lineSeq: 1, quantity: 3 },
        { lineSeq: 2, quantity: 1 },
      ],
      requests: [],
      restrictedLines: [],
      until: null,
      untilNotAsAgreed: null,
    },
  });
  const sent = await stubApi(page, API, {
    [DETAIL]: { body: several },
    [`POST ${ORDER}/withdrawals`]: { body: withdrawal() },
  });
  await open(page, '/orders/A-1/withdrawal', 'main input[type="checkbox"]');
  await tabTo(page, page.getByRole('textbox', { name: /원목 책장.*청약철회할 수량/ }));
  await page.keyboard.press('ControlOrMeta+a');
  await page.keyboard.type('2');
  await tabTo(page, page.getByRole('checkbox', { name: /책상/ }));
  await page.keyboard.press('Space');
  await tabTo(page, page.getByRole('radio', { name: /마음이 바뀌었습니다/ }));
  await page.keyboard.press('Space');
  await tabTo(page, page.getByRole('button', { name: '청약철회 신청' }));
  await page.keyboard.press('Enter');
  await expect(
    page.getByRole('heading', { level: 2, name: '청약철회 신청을 접수했습니다' }),
  ).toBeFocused();
  expect(sent.find((call) => call.key.startsWith('POST'))?.body).toMatchObject({
    items: [{ lineSeq: 1, quantity: 2 }],
  });
});
