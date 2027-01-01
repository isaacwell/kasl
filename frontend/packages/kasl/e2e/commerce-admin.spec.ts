import { type Page, expect, test } from '@playwright/test';
import {
  COMMERCE_MENUS,
  NO_RESTORE,
  adminOrder,
  adminPayment,
  adminRefund,
  adminWithdrawal,
  adminWithdrawalItem,
  correctionOptions,
  orderRow,
  pageOf,
  restoreNotice,
  withdrawalRow,
} from '../test/commerce-admin-fixtures.ts';
import { line, withdrawalItem } from '../test/commerce-fixtures.ts';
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
 * 주문·결제 모듈(선택 모듈 `kasl-commerce`)의 관리자 화면: 주문, 청약철회와 환급.
 * 가짜 서버가 준 관리자에게 이 모듈의 메뉴를 더하고, 주문 API의 응답은 여기서 정한다.
 */
test.use({ baseURL: LOCALHOST });

const API = '/api/admin/commerce';
const ORDER = `GET ${API}/orders/3`;
const WITHDRAWAL = `GET ${API}/withdrawals/7`;
const CORRECTION = `GET ${API}/refunds/31/correction`;

const RESTORE = `GET ${API}/refunds/restore`;

const FULL_ORDER = adminOrder({
  payments: [
    adminPayment({ refundedWon: 10_000 }),
    adminPayment({
      id: 20,
      status: 'FAILED',
      failure: 'REJECTED',
      failureText: '한도를 초과했습니다.',
      failureCode: 'LIMIT',
      capturedWon: null,
      approvalNumber: null,
    }),
  ],
  refunds: [
    adminRefund({ manuallyReplaceable: true, manualAmountWon: 7_000, dismissible: true }),
    adminRefund({
      id: 32,
      status: 'SUCCEEDED',
      retryable: false,
      failureCategory: null,
      failureText: null,
      delayInterestWon: 1_200,
    }),
  ],
  withdrawals: [withdrawalRow()],
  followupFailure: { count: 2, failedAt: '2027-01-01T01:00:00Z', error: 'IllegalStateException' },
});

/** 상품이 둘이고, 하나는 표시·계약과 다르지 않다고 거절할 때 일반 청약철회의 근거도 정해야 하는 신청 */
const TWO_ITEMS = adminWithdrawal({
  summary: withdrawalRow({ ground: 'NOT_AS_AGREED', refundDueRule: 'MIXED', returnedOn: null }),
  lines: [line(), line({ seq: 2, name: '책상', option: null, quantity: 3 })],
  items: [
    adminWithdrawalItem(),
    adminWithdrawalItem({
      item: withdrawalItem({ lineSeq: 2, name: '책상', option: null, quantity: 3 }),
      rejectionOptions: [
        { basis: 'AS_AGREED', selectable: true, reason: null, guide: null },
        { basis: 'PERIOD_PASSED', selectable: false, reason: '기간 안입니다.', guide: null },
      ],
      ordinaryRejection: {
        decided: null,
        options: [
          {
            basis: 'DAMAGED_BY_BUYER',
            selectable: true,
            reason: null,
            guide: '포장의 훼손은 제외',
          },
          { basis: 'USED', selectable: true, reason: null, guide: null },
        ],
      },
    }),
  ],
});

const REPLIES: Replies = {
  [`GET ${API}/orders`]: {
    body: pageOf([
      orderRow({ status: 'PENDING', followupFailed: true, withdrawalOpen: true }),
      orderRow({ id: 4, orderNumber: '20270101-000004', cancelFailed: true, cycleNo: 3 }),
    ]),
  },
  [ORDER]: { body: FULL_ORDER },
  [`GET ${API}/withdrawals`]: {
    body: pageOf([
      withdrawalRow(),
      withdrawalRow({ id: 8, businessDaysLeft: -2, deliveryFailed: true }),
      withdrawalRow({ id: 9, status: 'REJECTED', refundDueOn: null, businessDaysLeft: null }),
    ]),
  },
  [WITHDRAWAL]: {
    body: adminWithdrawal({
      summary: withdrawalRow({ ground: 'NOT_AS_AGREED', businessDaysLeft: -2 }),
      delayInterestWon: 65,
      refunds: [adminRefund({ withdrawalId: 7 })],
    }),
  },
  [`GET ${API}/refunds`]: { body: pageOf([adminRefund()]) },
  [RESTORE]: { body: NO_RESTORE },
  [CORRECTION]: { body: correctionOptions({ closingRefundIds: [31, 32] }) },
};

async function openAdmin(page: Page, path: string, ready: string): Promise<void> {
  await loggedInWorld(page);
  await page.goto(path);
  await present(page, ready);
}

/** 가짜 서버가 준 관리자에게 이 모듈의 메뉴와 권한을 더하고 주문 API의 응답을 정한다 */
async function withMenus(
  page: Page,
  replies: Replies = REPLIES,
  allowed: (permission: string) => boolean = () => true,
): Promise<Sent[]> {
  await page.route('**/api/admin/auth/me', async (route) => {
    const response = await route.fetch();
    if (!response.ok()) {
      await route.fulfill({ response });
      return;
    }
    const me = (await response.json()) as { menus: unknown[]; permissions: string[] };
    await route.fulfill({
      response,
      json: {
        ...me,
        menus: [...me.menus, ...COMMERCE_MENUS],
        permissions: [
          ...me.permissions,
          ...COMMERCE_MENUS.flatMap(({ key, actions }) =>
            actions.map((action) => `${key}:${action}`).filter(allowed),
          ),
        ],
      },
    });
  });
  return stubApi(page, API, replies);
}

test.describe('화면마다 확대, 휴대폰 폭, 초점, 글자 간격, 두 테마의 axe', () => {
  for (const [name, path, ready] of [
    ['주문 목록', '/commerce-orders', 'main table tbody tr'],
    ['주문 상세', '/commerce-orders/3', 'main table tbody tr'],
    ['청약철회 목록', '/commerce-refunds', 'main table tbody tr'],
    ['청약철회 상세', '/commerce-refunds/withdrawals/7', 'main table tbody tr'],
    ['청약철회 처리', '/commerce-refunds/withdrawals/7/process', 'main input[type="radio"]'],
    ['청약철회 신청 등록', '/commerce-refunds/withdrawals/new', 'main input[type="radio"]'],
    ['환급 목록', '/commerce-refunds/refunds', 'main table tbody tr'],
    ['환급 금액 정정', '/commerce-refunds/refunds/31/correction', 'main input[type="radio"]'],
  ] as const) {
    test(name, async ({ page }) => {
      test.setTimeout(180_000);
      await withMenus(page);
      await expectAccessible(page, () => openAdmin(page, path, ready));
    });
  }
});

test.describe('백업에서 복원한 뒤의 환급 안내', () => {
  const RESTORED: Replies = {
    ...REPLIES,
    [RESTORE]: { body: restoreNotice() },
    [`POST ${API}/refunds/restore/release`]: {
      body: restoreNotice({
        held: false,
        releasable: false,
        releasedAt: '2027-02-03T03:00:00Z',
        releasedBy: 'admin:1',
      }),
    },
    [`POST ${API}/refunds/restore/unapplied/51/confirm`]: {
      body: restoreNotice({ unapplied: [] }),
    },
  };
  const ready = 'main form input[type="checkbox"]';

  test('확대, 휴대폰 폭, 초점, 글자 간격, 두 테마의 axe', async ({ page }) => {
    test.setTimeout(180_000);
    await withMenus(page, RESTORED);
    await expectAccessible(page, () => openAdmin(page, '/commerce-refunds', ready));
  });

  test('확인란을 선택하지 않으면 초점이 확인란으로 가고, 키보드로 확인을 마치면 제목으로 간다', async ({
    page,
  }) => {
    const sent = await withMenus(page, RESTORED);
    const requests = () => sent.filter((call) => call.key.endsWith('/restore/release'));
    for (const [index, width] of [1280, 320].entries()) {
      await page.setViewportSize({ width, height: 640 });
      await openAdmin(page, '/commerce-refunds', ready);
      const button = page.getByRole('button', { name: '환급의 확인 마치기' });
      await button.press('Enter');
      await expect(page.getByRole('checkbox', { name: /환급을 모두 확인/ })).toBeFocused();
      await expect(page.getByText('판매자가 처리한 환급을 확인한 뒤 선택해 주세요.')).toBeVisible();
      await expectNoSideScroll(page);
      await expectNoViolations(page);
      expect(requests()).toHaveLength(index);
      await page.keyboard.press('Space');
      await tabTo(page, button);
      await page.keyboard.press('Enter');
      await expect(page.getByRole('heading', { name: '복원한 뒤에 확인할 환급' })).toBeFocused();
      await expect(page.getByText('복원한 뒤의 환급 확인을 마쳤습니다.')).toBeVisible();
      await expectNoSideScroll(page);
      await expectNoViolations(page);
    }
  });

  test('반영하지 못한 환급의 확인: 두 폭에서 위반이 없고, 키보드로 취소하거나 확인한다', async ({
    page,
  }) => {
    const sent = await withMenus(page, RESTORED);
    const requests = () => sent.filter((call) => call.key.endsWith('/unapplied/51/confirm'));
    const opener = page.getByRole('button', { name: '주문 20270202-000009의 환급 확인함' });
    const dialog = page.getByRole('alertdialog', { name: '직접 환급한 내역을 확인함' });
    for (const width of [1280, 320]) {
      await page.setViewportSize({ width, height: 640 });
      await openAdmin(page, '/commerce-refunds', ready);
      await opener.press('Enter');
      await expect(dialog.getByRole('button', { name: '취소' })).toBeFocused();
      await expectNoSideScroll(page);
      await expectNoViolations(page);
      await page.keyboard.press('Escape');
      await expect(dialog).toBeHidden();
      await expect(opener).toBeFocused();
    }
    expect(requests()).toEqual([]);
    await page.keyboard.press('Enter');
    await tabTo(page, dialog.getByRole('button', { name: '확인함' }));
    await page.keyboard.press('Enter');
    await expect(
      page.getByRole('heading', { name: '백업에서 복원한 뒤의 환급 확인' }),
    ).toBeFocused();
    await expect(opener).toHaveCount(0);
    expect(requests()).toEqual([
      { key: `POST ${API}/refunds/restore/unapplied/51/confirm`, body: null },
    ]);
  });

  test('같은 환급인지 알 수 없는 환급은 실패한 환급만 있는 목록에서 연다', async ({ page }) => {
    await withMenus(page, RESTORED);
    await openAdmin(page, '/commerce-refunds', ready);
    await page.getByRole('link', { name: '3건. 실패한 환급 목록에서 확인' }).press('Enter');
    await expect(page).toHaveURL(/\/refunds\?filter=FAILED/);
    await expect(h1(page, '환급 내역')).toBeVisible();
  });
});

test.describe('대화상자', () => {
  for (const [name, path] of [
    ['공급 기록', '/commerce-orders/3'],
    ['환급 요청', '/commerce-orders/3'],
    ['직접 환급한 사실의 기록', '/commerce-orders/3'],
    ['상품을 돌려받은 날 기록', '/commerce-refunds/withdrawals/7'],
  ] as const) {
    test(`${name}: 넓은 화면과 휴대폰 폭에서 위반이 없고, 닫으면 초점이 버튼으로 돌아온다`, async ({
      page,
    }) => {
      await withMenus(page, {
        ...REPLIES,
        [WITHDRAWAL]: {
          body: adminWithdrawal({
            summary: withdrawalRow({ ground: 'NOT_AS_AGREED', returnedOn: null }),
          }),
        },
      });
      for (const width of [1280, 320]) {
        await page.setViewportSize({ width, height: 640 });
        await openAdmin(page, path, 'main table');
        const opener = page.getByRole('main').getByRole('button', { name, exact: true });
        await opener.focus();
        await page.keyboard.press('Enter');
        const dialog = page.getByRole('dialog', { name });
        await expect(dialog).toBeVisible();
        await expectNoSideScroll(page);
        await expectNoViolations(page);
        await page.keyboard.press('Escape');
        await expect(dialog).toBeHidden();
        await expect(opener).toBeFocused();
      }
    });
  }

  for (const [row, name] of [
    [0, '실패한 환급을 직접 환급한 것으로 기록'],
    [0, '환급하지 않기로 하고 끝내기'],
    [1, '지연배상금을 지급한 사실의 기록'],
  ] as const) {
    test(`${name}: 환급 내역의 관리 메뉴에서 열고, 두 폭에서 위반이 없다`, async ({ page }) => {
      await withMenus(page);
      for (const width of [1280, 320]) {
        await page.setViewportSize({ width, height: 640 });
        await openAdmin(page, '/commerce-orders/3', 'main table tbody tr');
        const opener = page
          .getByRole('table', { name: '환급 내역' })
          .getByRole('button', { name: / 관리$/ })
          .nth(row);
        await opener.focus();
        await page.keyboard.press('Enter');
        const item = page.getByRole('menuitem', { name });
        await expect(item).toBeVisible();
        await item.press('Enter');
        const dialog = page.getByRole('dialog', { name });
        await expect(dialog).toBeVisible();
        await expectNoSideScroll(page);
        await expectNoViolations(page);
        await page.keyboard.press('Escape');
        await expect(dialog).toBeHidden();
        await expect(opener).toBeFocused();
      }
    });
  }

  test('지연배상금의 기록은 내용을 다시 확인한 뒤에 보내고, 돌아가면 입력한 값이 그대로 있다', async ({
    page,
  }) => {
    const sent = await withMenus(page, {
      ...REPLIES,
      [`POST ${API}/refunds/32/delay-interest-payment`]: { body: adminRefund({ id: 32 }) },
    });
    await openAdmin(page, '/commerce-orders/3', 'main table tbody tr');
    await page
      .getByRole('table', { name: '환급 내역' })
      .getByRole('button', { name: / 관리$/ })
      .nth(1)
      .click();
    await page.getByRole('menuitem', { name: '지연배상금을 지급한 사실의 기록' }).click();
    const dialog = page.getByRole('dialog', { name: '지연배상금을 지급한 사실의 기록' });
    await dialog.getByLabel(/지연배상금을 지급한 날/).fill('2020-01-02');
    const method = dialog.getByRole('textbox', { name: /지연배상금을 지급한 방법/ });
    await method.fill('계좌 이체');
    await page.keyboard.press('Enter');
    const confirm = page.getByRole('alertdialog');
    await expect(confirm).toContainText('1,200원');
    await expectNoViolations(page);
    await confirm.getByRole('button', { name: '돌아가서 수정' }).press('Enter');
    await expect(confirm).toBeHidden();
    await expect(method).toHaveValue('계좌 이체');
    expect(sent.some((call) => call.key.startsWith('POST'))).toBe(false);
    await dialog.getByRole('button', { name: '입력한 내용 확인' }).press('Enter');
    await confirm.getByRole('button', { name: '기록 저장' }).press('Enter');
    await expect(confirm).toBeHidden();
    await expect(dialog).toBeHidden();
    expect(sent.find((call) => call.key.startsWith('POST'))?.body).toEqual({
      paidOn: '2020-01-02',
      method: '계좌 이체',
    });
  });

  test('남은 금액을 넘는 환급은 입력란에 오류를 연결하고 초점을 옮긴다', async ({ page }) => {
    const sent = await withMenus(page);
    await openAdmin(page, '/commerce-orders/3', 'main table tbody tr');
    await page.getByRole('main').getByRole('button', { name: '환급 요청', exact: true }).click();
    const dialog = page.getByRole('dialog', { name: '환급 요청' });
    const amount = dialog.getByRole('textbox', { name: /^환급할 금액/ });
    await expect(amount).toBeFocused();
    await amount.fill('43001');
    await page.keyboard.press('Enter');
    await expect(amount).toBeFocused();
    await expect(amount).toHaveAttribute('aria-invalid', 'true');
    await expect(amount).toHaveAccessibleDescription(/43,000원 이하로 입력해 주세요/);
    await expectNoViolations(page);
    expect(sent.some((call) => call.key.startsWith('POST'))).toBe(false);
  });
});

const PROCESS = '/commerce-refunds/withdrawals/7/process';

test('상품마다 거절하면 나타나는 입력란도 두 폭에서 위반이 없고, 누락하면 초점이 간다', async ({
  page,
}) => {
  await withMenus(page, { ...REPLIES, [WITHDRAWAL]: { body: TWO_ITEMS } });
  for (const width of [1280, 320]) {
    await page.setViewportSize({ width, height: 640 });
    await openAdmin(page, PROCESS, 'main input[type="radio"]');
    const main = page.getByRole('main');
    await main
      .getByRole('radiogroup', { name: /^원목 책장.*청약철회의 처리/ })
      .getByRole('radio', { name: '수락' })
      .press('Space');
    await main
      .getByRole('radiogroup', { name: /^책상: 청약철회의 처리/ })
      .getByRole('radio', { name: '거절' })
      .press('Space');
    await main.getByRole('radio', { name: /내용과 다르지 않음/ }).press('Space');
    const ordinary = main.getByRole('radiogroup', { name: /일반 청약철회도/ });
    await expect(ordinary).toBeVisible();
    await main.getByRole('textbox', { name: /책상: 거절할 수량/ }).fill('1');
    await main
      .getByRole('textbox', { name: /책상: 구매자에게 알릴 거절 이유/ })
      .fill('같은 색입니다.');
    // 적게 환급하는 근거와 끝나지 않은 환급의 안내까지 모두 표시한 상태로 본다
    await main.getByRole('textbox', { name: /^환급할 금액/ }).fill('100');
    await main.getByRole('button', { name: '수락하고 환급 요청' }).press('Enter');
    await expect(ordinary.getByRole('radio').first()).toBeFocused();
    await expect(ordinary).toHaveAttribute('aria-invalid', 'true');
    await expect(main.locator('[data-kasl-shortfall]')).not.toBeEmpty();
    await expectNoSideScroll(page);
    await expectNoViolations(page);
  }
});

test('키보드만으로 청약철회를 수락한다: 수락과 근거를 선택하고 금액을 입력하면 상세로 이동한다', async ({
  page,
}) => {
  const waiting = adminWithdrawal({ summary: withdrawalRow({ ground: 'NOT_AS_AGREED' }) });
  const done = adminWithdrawal({ summary: withdrawalRow({ status: 'ACCEPTED' }) });
  let current = waiting;
  const sent = await withMenus(page, {
    ...REPLIES,
    [WITHDRAWAL]: () => ({ body: current }),
    [`POST ${API}/withdrawals/7/accept`]: () => {
      current = done;
      return { body: done };
    },
  });
  await openAdmin(page, PROCESS, 'main input[type="radio"]');
  await expect(page.getByRole('radio', { checked: true })).toHaveCount(0);

  await tabTo(page, page.getByRole('radio', { name: '수락', exact: true }));
  await page.keyboard.press('Space');
  await tabTo(page, page.getByRole('radio', { name: '구매자가 신청한 이유대로 수락' }));
  await page.keyboard.press('Space');
  await tabTo(page, page.getByRole('button', { name: /남은 금액 전액 입력/ }));
  await page.keyboard.press('Enter');
  await expect(page.getByRole('textbox', { name: /^환급할 금액/ })).toHaveValue(/53,?000/);
  await tabTo(page, page.getByRole('button', { name: '수락하고 환급 요청' }));
  await page.keyboard.press('Enter');

  await expect(h1(page, '주문 A-3의 청약철회')).toBeFocused();
  await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
    '구매자의 청약철회를 수락했습니다.',
  );
  expect(sent.find((call) => call.key.startsWith('POST'))?.body).toMatchObject({
    refundWon: 53_000,
    rejections: [],
    asChangeOfMind: false,
  });
});

test('끝나지 않은 환급의 안내에서 이동하면 주문의 환급 내역 제목으로 초점이 간다', async ({
  page,
}) => {
  await withMenus(page, {
    ...REPLIES,
    [WITHDRAWAL]: { body: adminWithdrawal({ refundPendingWon: 1_000 }) },
  });
  await openAdmin(page, PROCESS, 'main input[type="radio"]');
  await page.getByRole('radio', { name: '수락', exact: true }).press('Space');
  const link = page.getByRole('link', { name: '환급 내역으로 이동' });
  await link.press('Enter');
  // 입력한 값이 있으므로 나갈지 묻는다
  const leave = page.getByRole('alertdialog');
  await leave.getByRole('button').last().press('Enter');
  const refunds = page.getByRole('heading', { level: 2, name: '환급 내역' });
  await expect(refunds).toBeFocused();
  await expect(refunds).toBeInViewport();
});

test('신청을 등록할 주문은 대화상자의 표에서 선택한다', async ({ page }) => {
  await withMenus(page);
  await openAdmin(page, '/commerce-refunds/withdrawals/new', 'main input[type="radio"]');
  await page.getByRole('button', { name: '주문 찾기' }).click();
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('searchbox').fill('A-3');
  await page.keyboard.press('Enter');
  await expect(dialog.getByRole('row').nth(1)).toContainText('A-3');
  await expectNoViolations(page);
  await dialog.getByRole('radio').first().check();
  await dialog.getByRole('button', { name: '선택', exact: true }).click();
  await expect(dialog).toBeHidden();
  await expect(page.getByRole('main').getByText(/A-3/).first()).toBeVisible();
});

test.describe('실패한 환급의 금액 정정', () => {
  const PAGE = '/commerce-refunds/refunds/31/correction';
  const POST = `POST ${API}/refunds/31/correction`;
  const successor = adminRefund({ id: 40, amountWon: 20_000, status: 'REQUESTED' });
  const DONE = {
    corrected: adminRefund({ failureCategory: 'CORRECTED' }),
    successor,
    buyerNotified: true,
  };
  const amount = (page: Page) => page.getByRole('textbox', { name: /^앞으로 더 환급할 금액/ });
  const reason = (page: Page) => page.getByRole('textbox', { name: /^구매자에게 알릴 정정 이유/ });
  const toConfirm = async (page: Page) => {
    await page.getByRole('button', { name: '입력한 내용 확인' }).press('Enter');
    const dialog = page.getByRole('alertdialog', { name: '환급 금액을 정정할 내용 확인' });
    await expect(dialog).toBeVisible();
    return dialog;
  };

  test('정정한 환급의 링크를 키보드로 누르면 주문 상세의 새 환급으로 초점이 이동한다', async ({
    page,
  }) => {
    const corrected = adminRefund({
      failureCategory: 'CORRECTED',
      correctedAt: '2027-01-05T00:00:00Z',
      correctedBy: 'admin:1',
      correctedAmountWon: 20_000,
      correctedBasis: 'ENTRY_MISTAKE',
      correctedReason: '배송비를 두 번 더했습니다.',
      correctedSuccessorId: 40,
    });
    await withMenus(page, {
      ...REPLIES,
      [`GET ${API}/refunds`]: { body: pageOf([corrected]) },
      [ORDER]: { body: adminOrder({ refunds: [corrected, successor] }) },
    });
    const link = page.getByRole('link', { name: /환급 번호 40, 20,000원/ });
    const target = page.locator('#kasl-refund-40');
    await openAdmin(page, '/commerce-refunds/refunds', 'main table tbody tr');
    await link.press('Enter');
    await expect(h1(page, /A-3/)).toBeVisible();
    await expect(target).toBeFocused();
    await expect(target).toBeInViewport();
    // 주문 상세 안에서 누르거나 같은 링크를 다시 눌러도 옮긴다
    for (let i = 0; i < 2; i++) {
      await link.press('Enter');
      await expect(target).toBeFocused();
    }
  });

  test('키보드만으로 일부 금액을 정정한다: 재인증을 거쳐 보내고 환급 내역의 제목으로 이동한다', async ({
    page,
  }) => {
    let reauthenticated = false;
    await page.route('**/api/admin/auth/reauth/verify*', async (route) => {
      reauthenticated = true;
      await route.continue();
    });
    const sent = await withMenus(page, {
      ...REPLIES,
      [ORDER]: { body: adminOrder({ refunds: [adminRefund({ correctable: true })] }) },
      [POST]: () =>
        reauthenticated
          ? { body: DONE }
          : {
              status: 403,
              body: { status: 403, code: 'reauth-required', detail: '재인증 필요' },
            },
    });
    await openAdmin(page, '/commerce-orders/3', 'main table tbody tr');
    const menu = page
      .getByRole('table', { name: '환급 내역' })
      .getByRole('button', { name: / 관리$/ });
    await menu.press('Enter');
    await page.getByRole('menuitem', { name: '실패한 환급의 금액 정정' }).press('Enter');
    await expect(h1(page, '실패한 환급의 금액 정정')).toBeFocused();
    await expect(page.getByRole('radio', { checked: true })).toHaveCount(0);

    await tabTo(page, amount(page));
    await page.keyboard.type('20000');
    await expect(amount(page)).toHaveAccessibleDescription(/정정한 뒤의 환급 합계: 25,000원/);
    await tabTo(page, page.getByRole('radio', { name: /잘못 입력했거나/ }));
    await page.keyboard.press('Space');
    await tabTo(page, reason(page));
    await page.keyboard.type('배송비를 두 번 더했습니다.');
    await tabTo(page, page.getByRole('radio', { name: /업체에 환급을 요청/ }));
    await page.keyboard.press('Space');
    await tabTo(page, page.getByRole('button', { name: '입력한 내용 확인' }));
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('alertdialog');
    await expect(dialog).toContainText('되돌릴 수 없습니다');
    await tabTo(page, dialog.getByRole('button', { name: '환급 금액 정정' }));
    await page.keyboard.press('Enter');

    const reauth = page.getByRole('dialog', { name: '본인 확인이 필요합니다' });
    await expect(reauth.getByRole('button', { name: '패스키로 인증' })).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(reauth).toBeHidden();
    await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
      '환급 금액을 정정하고 결제대행 업체에 환급을 요청했습니다.',
    );
    await expect(page.getByRole('heading', { level: 2, name: '환급 내역' })).toBeFocused();
    expect(sent.filter(({ key }) => key === POST).at(-1)?.body).toEqual({
      owedWon: 30_000,
      amountWon: 20_000,
      basis: 'ENTRY_MISTAKE',
      reason: '배송비를 두 번 더했습니다.',
      settlement: 'REQUEST',
      manual: null,
    });
  });

  test('직접 환급의 입력란, 오류, 확인하는 대화상자도 세 폭에서 위반이 없고, 돌아가면 입력한 값이 그대로 있다', async ({
    page,
  }) => {
    test.setTimeout(120_000);
    const sent = await withMenus(page);
    for (const width of [1280, 640, 320]) {
      await page.setViewportSize({ width, height: 640 });
      await openAdmin(page, PAGE, 'main input[type="radio"]');
      await amount(page).fill('20000');
      await page.getByRole('radio', { name: /이미 직접 환급한 사실/ }).press('Space');
      await page.getByRole('button', { name: '입력한 내용 확인' }).press('Enter');
      const basis = page.getByRole('radiogroup', { name: /^금액을 정정하는 근거/ });
      await expect(basis.getByRole('radio').first()).toBeFocused();
      await expect(basis).toHaveAttribute('aria-invalid', 'true');
      await expectNoSideScroll(page);
      await expectNoViolations(page);

      await basis.getByRole('radio', { name: /일부를 사용하거나/ }).press('Space');
      await reason(page).fill('상품의 일부를 사용했습니다.');
      await page.getByLabel(/환급한 날/).fill('2020-01-02');
      await page.getByRole('textbox', { name: /^환급한 방법/ }).fill('계좌 이체');
      const dialog = await toConfirm(page);
      await expect(dialog).toContainText('25,000원');
      await expectNoSideScroll(page);
      await expectNoViolations(page);
      await page.keyboard.press('Escape');
      await expect(dialog).toBeHidden();
      await expect(page.getByRole('button', { name: '입력한 내용 확인' })).toBeFocused();
      await expect(reason(page)).toHaveValue('상품의 일부를 사용했습니다.');
    }
    expect(sent.some(({ key }) => key === POST)).toBe(false);
  });

  test('0원이면 처리 방법을 묻지 않고, 더 환급하지 않는다는 것을 확인한 뒤에 보낸다', async ({
    page,
  }) => {
    const sent = await withMenus(page, {
      ...REPLIES,
      [POST]: { body: { ...DONE, successor: null, buyerNotified: false } },
    });
    await openAdmin(page, PAGE, 'main input[type="radio"]');
    await amount(page).fill('0');
    await expect(page.getByRole('radiogroup', { name: /처리 방법/ })).toHaveCount(0);
    await page.getByRole('radio', { name: /일부를 사용하거나/ }).press('Space');
    await reason(page).fill('상품의 일부를 사용했습니다.');
    const dialog = await toConfirm(page);
    await expect(dialog).toContainText('대금을 더 돌려주지 않습니다');
    await dialog.getByRole('button', { name: '더 환급하지 않고 끝내기' }).press('Enter');
    await expect(page.getByRole('region', { name: '알림', exact: true })).toContainText(
      '구매자에게 직접 알려 주세요.',
    );
    expect(sent.find(({ key }) => key === POST)?.body).toMatchObject({
      amountWon: 0,
      settlement: null,
      manual: null,
    });
  });

  test('남은 금액이 달라졌으면 입력한 값을 유지하고 달라진 금액을 알린다', async ({ page }) => {
    let owedWon = 30_000;
    await withMenus(page, {
      ...REPLIES,
      [CORRECTION]: () => ({ body: correctionOptions({ owedWon }) }),
      [POST]: () => {
        owedWon = 25_000;
        return {
          status: 409,
          body: { status: 409, code: 'refund-correct-stale', detail: '남은 금액이 달라졌습니다.' },
        };
      },
    });
    await openAdmin(page, PAGE, 'main input[type="radio"]');
    await amount(page).fill('20000');
    await page.getByRole('radio', { name: /일부를 사용하거나/ }).press('Space');
    await reason(page).fill('상품의 일부를 사용했습니다.');
    await page.getByRole('radio', { name: /업체에 환급을 요청/ }).press('Space');
    const dialog = await toConfirm(page);
    await dialog.getByRole('button', { name: '환급 금액 정정' }).press('Enter');
    const failure = page.getByRole('alertdialog', { name: '처리하지 못했습니다' });
    await expect(failure).toContainText('최신 내용을 다시 불러왔습니다');
    await page.keyboard.press('Enter');
    await expect(failure).toBeHidden();
    await expect(page.getByRole('button', { name: '입력한 내용 확인' })).toBeFocused();
    await expect(page.locator('[data-kasl-correction-changed]')).toContainText(
      '30,000원에서 25,000원으로 달라졌습니다',
    );
    await expect(amount(page)).toHaveValue(/20,?000/);
    await expect(reason(page)).toHaveValue('상품의 일부를 사용했습니다.');
    await expectNoViolations(page);
  });

  test('수정 권한이 없으면 확인할 값만 표시한다', async ({ page }) => {
    await withMenus(page, REPLIES, (permission) => permission !== 'commerce-refunds:UPDATE');
    await openAdmin(page, PAGE, 'main h2');
    await expect(page.getByRole('main')).toContainText('환급 금액을 정정할 권한이 없습니다.');
    await expect(amount(page)).toHaveCount(0);
    await expectNoViolations(page);
  });
});
