import { type Page, expect, test } from '@playwright/test';
import { COMMERCE_MENUS, pageOf } from '../test/commerce-admin-fixtures.ts';
import { confirmation } from '../test/commerce-fixtures.ts';
import {
  NEXT_DAY,
  NO_HOLD,
  REFUND_CHANGED,
  REFUND_SETTINGS,
  SUBSCRIPTION_MENU,
  adminSubscription,
  announced,
  cancellation,
  priceChange,
  pricePreview,
  recurring,
  refundCheck,
  restoreHold,
  restoreReview,
  subscription,
  subscriptionRow,
  subscriptionSummary,
} from '../test/commerce-subscription-fixtures.ts';
import {
  LOCALHOST,
  expectNoViolations,
  h1,
  loggedInWorld,
  present,
  tabTo,
} from './auth-helpers.ts';
import {
  type Replies,
  type Sent,
  expectAccessible,
  expectNoSideScroll,
  stubApi,
} from './commerce-helpers.ts';

/*
 * 정기 결제의 화면(선택 모듈 `kasl-commerce`): 구매자의 목록, 상세, 해지, 금액 변경의 동의와 관리자의 화면.
 * 견본 앱에 실제 화면의 라우트를 등록하고, API의 응답은 여기서 정한다.
 */
test.use({ baseURL: LOCALHOST });

const API = '/api/member/commerce';
const DETAIL = `GET ${API}/subscriptions/5`;
const CANCELLATION = `GET ${API}/subscriptions/5/cancellation`;
const CANCEL = `POST ${API}/subscriptions/5/cancel`;
const LIST: Replies = {
  [`GET ${API}/subscriptions`]: {
    body: [
      subscriptionSummary({ consentRequested: true }),
      subscriptionSummary({
        id: 6,
        name: '표준국어대사전과함께읽는한국어어휘연구총서전집이용권',
        status: 'PAYMENT_FAILED',
      }),
      subscriptionSummary({ id: 7, status: 'CANCEL_SCHEDULED', nextChargeOn: null }),
      subscriptionSummary({ id: 8, status: 'ENDED', nextChargeOn: null }),
    ],
  },
};
const CANCELLING: Replies = {
  ...LIST,
  [DETAIL]: { body: subscription() },
  [CANCELLATION]: { body: cancellation() },
};

const open = async (page: Page, path: string, ready = 'main h1') => {
  await page.goto(`/orders.html?path=${encodeURIComponent(path)}`);
  await present(page, ready);
};

test.describe('구매자의 화면마다 확대, 휴대폰 폭, 초점, 글자 간격, 두 테마의 axe', () => {
  const SCREENS: readonly (readonly [string, string, string, Replies])[] = [
    [
      '주문 확인의 정기 결제 조건',
      '/orders/A-1/confirm',
      'main input[type="checkbox"]',
      {
        [`GET ${API}/orders/A-1/confirmation`]: {
          body: confirmation({
            recurring: recurring({ introCycles: 2, regularChargeOn: '2027-03-01' }),
          }),
        },
      },
    ],
    ['목록', '/orders/subscriptions', 'main h2', LIST],
    [
      '상세(결제 수단의 등록 창을 닫고 돌아옴)',
      '/orders/subscriptions/5?window=closed',
      '[data-kasl-alert]',
      { [DETAIL]: { body: subscription() } },
    ],
    [
      '상세(결제 실패, 결제 수단의 등록 실패, 동의 요청)',
      '/orders/subscriptions/5',
      '[data-kasl-subscription-detail]',
      {
        [DETAIL]: {
          body: subscription({
            summary: subscriptionSummary({ status: 'PAYMENT_FAILED', consentRequested: true }),
            nextRetryOn: '2027-02-04',
            paymentMethodFailure: 'REJECTED',
            priceChange: priceChange(),
          }),
        },
      },
    ],
    [
      '상세(결제 예정일이 지나 동의를 기다림)',
      '/orders/subscriptions/5',
      '[data-kasl-subscription-detail]',
      {
        [DETAIL]: {
          body: subscription({
            summary: subscriptionSummary({
              nextChargeOn: null,
              nextChargeWon: null,
              consentRequested: true,
            }),
            priceChange: priceChange({ introEnded: true }),
          }),
        },
      },
    ],
    [
      '상세(해지 예약)',
      '/orders/subscriptions/5',
      '[data-kasl-subscription-detail]',
      {
        [DETAIL]: {
          body: subscription({
            summary: subscriptionSummary({ status: 'CANCEL_SCHEDULED', nextChargeOn: null }),
            cancelChoice: 'PERIOD_END',
          }),
        },
      },
    ],
    ['해지', '/orders/subscriptions/5/cancel', '[data-kasl-cancel-option]', CANCELLING],
    [
      '금액 변경의 동의',
      '/orders/subscriptions/5/price-change',
      '[data-kasl-consent-text]',
      { [DETAIL]: { body: subscription({ priceChange: priceChange() }) } },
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

test('해지하는 두 방법의 버튼은 폭마다 크기가 같고, 아무것도 미리 선택되어 있지 않다', async ({
  page,
}) => {
  await stubApi(page, API, CANCELLING);
  for (const width of [1280, 640, 320]) {
    await page.setViewportSize({ width, height: 800 });
    await open(page, '/orders/subscriptions/5/cancel', '[data-kasl-cancel-option]');
    const buttons = page.locator('[data-kasl-cancel-option] button');
    await expect(buttons).toHaveCount(2);
    const looks = await buttons.evaluateAll((elements) =>
      elements.map((element) => {
        const { width: w, height: h } = element.getBoundingClientRect();
        const { color, backgroundColor, borderColor, fontSize, fontWeight } =
          getComputedStyle(element);
        return { w, h, color, backgroundColor, borderColor, fontSize, fontWeight };
      }),
    );
    expect(looks[0], `폭 ${String(width)}px`).toEqual(looks[1]);
    await expect(page.locator('main [aria-checked="true"], main :checked')).toHaveCount(0);
    await expect(h1(page, '정기 결제 해지')).toBeVisible();
  }
});

test('키보드만으로 목록에서 해지까지 진행한다: 추가 확인 없이 끝나고 결과로 초점이 간다', async ({
  page,
}) => {
  const sent = await stubApi(page, API, {
    ...CANCELLING,
    [CANCEL]: {
      body: subscription({ summary: subscriptionSummary({ status: 'ENDED', nextChargeOn: null }) }),
    },
  });
  await open(page, '/orders/subscriptions', 'main h2');
  await tabTo(
    page,
    page.getByRole('link', { name: /^"전자책 이용권".*번호 5\) 정기 결제 해지하기$/ }),
  );
  await page.keyboard.press('Enter');
  await expect(h1(page, '정기 결제 해지')).toBeFocused();
  await tabTo(page, page.getByRole('button', { name: '바로 해지' }));
  await expect(page.getByRole('button', { name: '바로 해지' })).toHaveAccessibleDescription(
    /6,707원/,
  );
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { name: '정기 결제를 해지했습니다' })).toBeFocused();
  expect(sent.filter((call) => call.key.startsWith('POST'))).toEqual([
    { key: CANCEL, body: { choice: 'IMMEDIATE_REFUND', refundWon: 6_707 } },
  ]);
  await expectNoViolations(page);
});

test('자정이 지나 환급액이 달라지면 안내로 초점이 가고, 키보드로 새 금액을 확인해 해지한다', async ({
  page,
}) => {
  let changed = false;
  const sent = await stubApi(page, API, {
    ...CANCELLING,
    [CANCELLATION]: () => ({ body: changed ? NEXT_DAY : cancellation() }),
    [CANCEL]: () => {
      if (changed) {
        return { body: subscription({ summary: subscriptionSummary({ status: 'ENDED' }) }) };
      }
      changed = true;
      return REFUND_CHANGED;
    },
  });
  await page.setViewportSize({ width: 320, height: 640 });
  await open(page, '/orders/subscriptions/5/cancel', '[data-kasl-cancel-option]');
  await tabTo(page, page.getByRole('button', { name: '바로 해지' }));
  await page.keyboard.press('Enter');
  await expect(
    page.getByRole('heading', { name: '환급액이 달라져 해지하지 않았습니다' }),
  ).toBeFocused();
  await expect(page.getByText('이용한 일수가 10일에서 11일로 늘었습니다')).toBeVisible();
  await expectNoSideScroll(page);
  await expectNoViolations(page);
  await tabTo(page, page.getByRole('button', { name: '바로 해지' }));
  await page.keyboard.press('Enter');
  await expect(page.getByRole('heading', { name: '정기 결제를 해지했습니다' })).toBeFocused();
  expect(sent.filter((call) => call.key === CANCEL).map((call) => call.body)).toEqual([
    { choice: 'IMMEDIATE_REFUND', refundWon: 6_707 },
    { choice: 'IMMEDIATE_REFUND', refundWon: 6_388 },
  ]);
});

test('금액 변경에 동의하는 화면을 닫으면 응답을 보내지 않는다', async ({ page }) => {
  const sent = await stubApi(page, API, {
    [DETAIL]: { body: subscription({ priceChange: priceChange() }) },
  });
  await open(page, '/orders/subscriptions/5/price-change', '[data-kasl-consent-text]');
  await page.goto('about:blank');
  expect(sent.filter((call) => call.key.startsWith('POST'))).toEqual([]);
});

const ADMIN = '/api/admin/commerce/subscriptions';
const ADMIN_REPLIES: Replies = {
  [`GET ${ADMIN}`]: {
    body: pageOf([
      subscriptionRow(),
      subscriptionRow({
        id: 6,
        firstOrderNumber: '20270101-000006',
        status: 'PAYMENT_FAILED',
        chargeFailures: 2,
        nextRetryOn: '2027-02-04',
      }),
      subscriptionRow({ id: 7, firstOrderNumber: 'S-7', status: 'CANCEL_SCHEDULED' }),
    ]),
  },
  [`GET ${ADMIN}/5`]: {
    body: adminSubscription({
      summary: subscriptionRow({
        status: 'PAYMENT_FAILED',
        chargeFailures: 2,
        nextRetryOn: '2027-02-04',
      }),
      introCycles: 2,
      revokeFailed: true,
      developmentActions: true,
      priceConsents: adminSubscription().priceConsents.map((consent) => ({
        ...consent,
        appliesOn: '2027-03-01',
        postponedFrom: '2027-02-01',
        requestFailedAt: '2027-01-03T01:00:00Z',
      })),
    }),
  },
  [`GET ${ADMIN}/restore-hold`]: { body: NO_HOLD },
  [`POST ${ADMIN}/price-changes/preview`]: { body: pricePreview() },
  [`POST ${ADMIN}/price-changes`]: { body: announced() },
  [`GET ${ADMIN}/price-changes`]: {
    body: pageOf([announced(), announced({ id: 10, siteItemReference: 'ebook' })]),
  },
};

/** 백업에서 복원한 뒤: 자동 결제를 보류하고, 발견한 결제와 환급 여부를 확인할 정기 결제가 있다 */
const HELD: Replies = {
  [`GET ${ADMIN}/restore-hold`]: { body: restoreHold() },
  [`GET ${ADMIN}`]: {
    body: pageOf([
      subscriptionRow({ restoreReview: 'AMOUNT_MISMATCH' }),
      subscriptionRow({
        id: 6,
        firstOrderNumber: 'S-2',
        status: 'ENDED',
        refundCheckNeeded: true,
      }),
    ]),
  },
};
const REVIEW: Replies = {
  ...HELD,
  [`GET ${ADMIN}/5`]: {
    body: adminSubscription({
      summary: subscriptionRow({
        status: 'PAYMENT_FAILED',
        chargeFailures: 1,
        nextRetryOn: '2027-02-04',
        restoreReview: 'MULTIPLE',
      }),
      restoreReview: restoreReview({
        reason: 'MULTIPLE',
        payments: [
          ...restoreReview().payments,
          {
            attemptRef: 'R-5-3-2-fedcba9876543210fedcba9876543210',
            providerPaymentId: null,
            paidWon: 9_900,
            refundedWon: 9_900,
          },
        ],
      }),
    }),
  },
  [`POST ${ADMIN}/5/restore-review/clear`]: { body: adminSubscription() },
};
/** 이 사이트에 주문이 없는 결제가 업체에 남아 있다 */
const FOUND: Replies = {
  ...HELD,
  [`GET ${ADMIN}/restore-hold`]: { body: restoreHold({ unappliedRefunds: 2 }) },
  [`GET ${ADMIN}/5`]: {
    body: adminSubscription({
      summary: subscriptionRow({ status: 'ENDED', refundCheckNeeded: true }),
      refundCheck: refundCheck({ foundPayments: restoreReview().payments }),
    }),
  },
};
const checkedDetail = (change: Parameters<typeof refundCheck>[0] = {}) =>
  adminSubscription({
    summary: subscriptionRow({
      status: 'ENDED',
      endReason: 'BUYER_REFUND',
      endedAt: '2027-02-03T01:00:00Z',
      refundCheckNeeded: change.checkedAt === undefined,
    }),
    refundCheck: refundCheck(change),
  });
const REFUND_CHECK: Replies = {
  ...HELD,
  [`GET ${ADMIN}/5`]: { body: checkedDetail() },
  [`POST ${ADMIN}/5/refund-check`]: {
    body: checkedDetail({
      refundWon: 0,
      checkedAt: '2027-02-03T03:00:00Z',
      checkedBy: 'admin:1',
      decision: 'REQUESTED',
    }),
  },
};

async function withMenus(page: Page, replies: Replies = {}): Promise<Sent[]> {
  await page.route('**/api/admin/auth/me', async (route) => {
    const response = await route.fetch();
    if (!response.ok()) {
      await route.fulfill({ response });
      return;
    }
    const me = (await response.json()) as { menus: unknown[]; permissions: string[] };
    const menus = [...COMMERCE_MENUS, SUBSCRIPTION_MENU];
    await route.fulfill({
      response,
      json: {
        ...me,
        menus: [...me.menus, ...menus],
        permissions: [
          ...me.permissions,
          ...menus.flatMap(({ key, actions }) => actions.map((action) => `${key}:${action}`)),
        ],
      },
    });
  });
  return stubApi(page, '/api/admin/commerce', { ...ADMIN_REPLIES, ...replies });
}
async function openAdmin(page: Page, path: string, ready: string): Promise<void> {
  await loggedInWorld(page);
  await page.goto(path);
  await present(page, ready);
}

test.describe('관리자의 화면마다 확대, 휴대폰 폭, 초점, 글자 간격, 두 테마의 axe', () => {
  for (const [name, path, ready, replies] of [
    ['정기 결제 목록', '/commerce-subscriptions', 'main table tbody tr'],
    [
      '정기 결제 목록(복원한 뒤의 자동 결제 보류)',
      '/commerce-subscriptions',
      'main form input[type="checkbox"]',
      HELD,
    ],
    [
      '정기 결제 상세(결제대행 업체에서 발견한 결제)',
      '/commerce-subscriptions/5',
      'main table tbody tr',
      REVIEW,
    ],
    [
      '정기 결제 상세(복원하면서 종료해 환급 여부를 확인)',
      '/commerce-subscriptions/5',
      'main table tbody tr',
      REFUND_CHECK,
    ],
    [
      '정기 결제 상세(이 사이트에 주문이 없는 결제의 환급을 확인)',
      '/commerce-subscriptions/5',
      'main table tbody tr',
      FOUND,
    ],
    ['정기 결제 상세', '/commerce-subscriptions/5', 'main table tbody tr'],
    ['금액 변경의 예고 목록', '/commerce-subscriptions/price-changes', 'main table tbody tr'],
    ['금액 변경 예고', '/commerce-subscriptions/price-changes/new', 'main input[type="radio"]'],
  ] as readonly (readonly [string, string, string, Replies?])[]) {
    test(name, async ({ page }) => {
      test.setTimeout(180_000);
      await withMenus(page, replies);
      await expectAccessible(page, () => openAdmin(page, path, ready));
    });
  }
});

test('판매자의 해지 대화상자: 두 폭에서 위반이 없고, 닫으면 초점이 버튼으로 돌아온다', async ({
  page,
}) => {
  await withMenus(page);
  for (const width of [1280, 320]) {
    await page.setViewportSize({ width, height: 640 });
    await openAdmin(page, '/commerce-subscriptions/5', 'main table');
    const opener = page.getByRole('main').getByRole('button', { name: '정기 결제 해지' });
    await opener.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '정기 결제 해지' });
    await expect(dialog).toContainText('6,707원');
    await expectNoSideScroll(page);
    await expectNoViolations(page);
    await page.keyboard.press('Escape');
    await expect(dialog).toBeHidden();
    await expect(opener).toBeFocused();
  }
});

test('자동 결제의 보류를 키보드로 해제한다: 확인하지 않으면 확인란으로, 해제하면 제목으로 초점을 옮긴다', async ({
  page,
}) => {
  const release = `POST ${ADMIN}/restore-hold/release`;
  const sent = await withMenus(page, {
    ...HELD,
    [release]: {
      body: restoreHold({
        held: false,
        waiting: 0,
        releasedAt: '2027-02-03T03:00:00Z',
        releasedBy: 'admin:1',
      }),
    },
  });
  const requests = () => sent.filter((call) => call.key === release).map((call) => call.body);
  for (const [index, width] of [1280, 320].entries()) {
    await page.setViewportSize({ width, height: 640 });
    await openAdmin(page, '/commerce-subscriptions', 'main form input[type="checkbox"]');
    const checkbox = page.getByRole('checkbox', { name: /구매자가 신청한 해지를 모두 확인/ });
    const button = page.getByRole('button', { name: '자동 결제의 보류 해제' });
    await button.press('Enter');
    await expect(checkbox).toBeFocused();
    await expect(page.getByText('구매자가 신청한 해지를 확인한 뒤 선택해 주세요.')).toBeVisible();
    await expectNoSideScroll(page);
    await expectNoViolations(page);
    expect(requests()).toHaveLength(index);
    await page.keyboard.press('Space');
    await tabTo(page, button);
    await page.keyboard.press('Enter');
    await expect(page.getByRole('heading', { name: '복원한 뒤에 확인할 정기 결제' })).toBeFocused();
    await expect(page.getByText(/자동 결제의 보류를 해제했습니다/)).toBeVisible();
    await expectNoSideScroll(page);
    await expectNoViolations(page);
  }
  expect(requests()).toEqual(
    [1280, 320].map(() => ({ confirmed: true, detectedAt: restoreHold().detectedAt })),
  );
});

test('보류의 안내에서 확인할 정기 결제만 목록에 표시한다', async ({ page }) => {
  await withMenus(page, HELD);
  await openAdmin(page, '/commerce-subscriptions', 'main form input[type="checkbox"]');
  await page.getByRole('link', { name: '결제를 확인할 2건만 목록에 표시' }).press('Enter');
  await expect(page).toHaveURL(/filter=RESTORE_REVIEW/);
  await expect(page.getByRole('combobox', { name: /조건/ }).first()).toContainText(
    '결제 확인 필요',
  );
});

for (const [name, replies, opener, request, body] of [
  [
    '발견한 결제를 환급한 뒤 새로 결제한다',
    REVIEW,
    '새로 결제',
    `POST ${ADMIN}/5/restore-review/clear`,
    null,
  ],
  [
    '복원하면서 종료한 정기 결제의 환급을 요청한다',
    REFUND_CHECK,
    '구매자에게 환급 요청',
    `POST ${ADMIN}/5/refund-check`,
    { decision: 'REQUESTED', refundWon: 6_707 },
  ],
] as const) {
  test(`${name}: 두 폭에서 위반이 없고, 키보드로 취소하거나 확인한다`, async ({ page }) => {
    const sent = await withMenus(page, replies);
    const button = page.getByRole('main').getByRole('button', { name: opener });
    const dialog = page.getByRole('alertdialog', { name: opener });
    for (const width of [1280, 320]) {
      await page.setViewportSize({ width, height: 640 });
      await openAdmin(page, '/commerce-subscriptions/5', 'main table');
      await button.press('Enter');
      await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
      await expectNoSideScroll(page);
      await expectNoViolations(page);
      await page.keyboard.press('Escape');
      await expect(dialog).toBeHidden();
      await expect(button).toBeFocused();
    }
    expect(sent.filter((call) => call.key === request)).toEqual([]);
    await page.keyboard.press('Enter');
    await tabTo(page, dialog.getByRole('button', { name: opener }));
    await page.keyboard.press('Enter');
    await expect(page.getByRole('heading', { name: '정기 결제 처리' })).toBeFocused();
    await expect(button).toHaveCount(0);
    expect(sent.filter((call) => call.key === request).map((call) => call.body)).toEqual([body]);
  });
}

test('금액을 변경할 정기 결제를 대화상자의 표에서 여러 건 선택한다', async ({ page }) => {
  await withMenus(page);
  await openAdmin(page, '/commerce-subscriptions/price-changes/new', 'main input[type="radio"]');
  await page.getByRole('button', { name: '정기 결제 찾기' }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('searchbox').fill('S-');
  await page.keyboard.press('Enter');
  await expect(dialog.getByRole('checkbox').first()).toBeVisible();
  await expectNoViolations(page);
  for (const number of ['S-1', 'S-7']) {
    await dialog.getByRole('row').filter({ hasText: number }).getByRole('checkbox').check();
  }
  await dialog.getByRole('button', { name: /^선택/ }).last().click();
  await expect(dialog).toBeHidden();
  await expect(page.getByRole('main').getByText(/S-7/).first()).toBeVisible();
});

test('금액 변경을 예고하기 전에 확인한다: 두 폭에서 위반이 없고, 키보드로 돌아가 수정하거나 예고한다', async ({
  page,
}) => {
  const sent = await withMenus(page);
  const announced = () => sent.filter((call) => call.key === `POST ${ADMIN}/price-changes`);
  for (const width of [1280, 320]) {
    await page.setViewportSize({ width, height: 640 });
    await openAdmin(page, '/commerce-subscriptions/price-changes/new', 'main input[type="radio"]');
    await page.getByRole('radio', { name: '상품의 참조값으로 지정' }).press('Space');
    await page.getByRole('textbox', { name: /^상품의 참조값/ }).fill('ebook');
    await page.getByRole('textbox', { name: /^변경할 금액/ }).fill('12900');
    await page.getByRole('textbox', { name: /^적용 시작일/ }).fill('2099-02-01');
    await page.getByRole('radio', { name: '더 결제하지 않고 종료' }).press('Space');
    await page.getByRole('textbox', { name: /^구매자에게 알릴 이유/ }).fill('도서의 추가');
    const opener = page.getByRole('button', { name: '예고할 내용 확인' });
    await opener.press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '예고할 내용 확인' });
    await expect(dialog).toContainText('정기 결제 4건');
    await expect(dialog.getByRole('button', { name: '입력한 내용 수정' })).toBeFocused();
    await expectNoSideScroll(page);
    await expectNoViolations(page);
    await page.keyboard.press('Enter');
    await expect(dialog).toBeHidden();
    await expect(opener).toBeFocused();
    expect(announced()).toEqual([]);
  }
  await page.keyboard.press('Enter');
  await tabTo(page, page.getByRole('alertdialog').getByRole('button', { name: '금액 변경 예고' }));
  await page.keyboard.press('Enter');
  await expect(h1(page, '금액 변경의 예고')).toBeVisible();
  expect(announced()).toHaveLength(1);
  expect(announced()[0]?.body).toMatchObject({ siteItemReference: 'ebook', expectedTargets: 4 });
});

test('환급액 계산의 설정: 폭마다 위반이 없고, 키보드로 선택하면 견본의 환급액이 달라진다', async ({
  page,
}) => {
  test.setTimeout(120_000);
  await withMenus(page);
  await page.route('**/api/admin/settings', async (route) => {
    const response = await route.fetch();
    if (!response.ok()) {
      await route.fulfill({ response });
      return;
    }
    const settings = (await response.json()) as unknown[];
    await route.fulfill({ response, json: [...settings, ...REFUND_SETTINGS] });
  });
  const section = page.getByRole('region', { name: '정기 결제를 바로 해지할 때의 환급액' });
  for (const width of [1280, 640, 320]) {
    await page.setViewportSize({ width, height: 800 });
    await openAdmin(page, '/site-settings', '[data-kasl-recurring-refund-settings]');
    await expect(section.getByRole('radio', { checked: true })).toHaveCount(0);
    await expectNoSideScroll(page);
    await expectNoViolations(page);
  }
  await section.getByRole('radio', { name: '이용한 날로 계산' }).focus();
  await page.keyboard.press('Space');
  await tabTo(page, section.getByRole('radio', { name: '올림' }));
  await page.keyboard.press('Space');
  await expect(section.getByText(/구매자의 환급액은 6,388원입니다/)).toBeVisible();
  await page.keyboard.press('ArrowDown');
  await expect(section.getByText(/구매자의 환급액은 6,387원입니다/)).toBeVisible();
});
