import type { Page } from '@playwright/test';
import { expectNoViolations } from '@isaacwell/kasl/testing/axe';
import { ADMIN, h1, latestMail, loginAsAdmin, main, pickFrom } from '../helpers.ts';
import {
  eventually,
  expect,
  expectResult,
  inspected,
  choosePayment,
  libraryCount,
  nextMail,
  outcome,
  pay,
  placeOrder,
  settled,
  test,
} from './shop-helpers.ts';

/*
 * 정기 결제: 결제 수단의 등록과 첫 결제, 다음 회차의 자동 결제와 실패, 구매자가 해지하는 두 방법, 금액 변경과 구매자의 응답. 결제일을 기다리지
 * 않고 개발 환경에만 있는 "다음 회차를 지금 결제"와 "날짜 앞당기기"를 사용한다.
 */

const ENROLL = '등록 성공';
const ENROLL_CANCELLED = '구매자가 취소하고 돌아감';
const DECLINE_ALWAYS = '등록 성공: 다음 회차부터 결제가 계속 실패함';

/** 등록 창에서 결과를 선택해 정기 결제를 시작하고, 구매자의 정기 결제 상세를 연다 */
async function subscribe(page: Page, product: string, scenario: string): Promise<string> {
  const number = await placeOrder(page, { product });
  await expect(main(page)).toContainText('자동으로 결제됩니다');
  await inspected(page, '주문 확인');
  await pay(page, scenario);
  await expectResult(page, '주문이 완료되었습니다');
  await page.goto(`/orders/${number}`);
  await main(page)
    .getByRole('link', { name: /정기 결제 상세/ })
    .click();
  await inspected(page, '정기 결제 상세');
  return number;
}

/** 관리자가 첫 주문 번호로 정기 결제를 찾아 상세를 연다 */
async function openSubscription(admin: Page, firstOrder: string): Promise<void> {
  await admin.goto(`${ADMIN}/commerce-subscriptions`);
  await main(admin).getByRole('searchbox', { name: '검색어' }).fill(firstOrder);
  await main(admin).getByRole('button', { name: '적용', exact: true }).click();
  await main(admin).getByRole('table').getByRole('link').first().click();
  await expect(h1(admin, /^정기 결제 /)).toBeVisible();
  await expect(main(admin)).toContainText(firstOrder);
}

/** 관리자가 다음 회차를 결제한다 */
async function chargeNext(admin: Page, firstOrder: string): Promise<void> {
  await openSubscription(admin, firstOrder);
  await main(admin).getByRole('button', { name: '다음 회차를 지금 결제' }).click();
  await settled(admin, outcome(admin, '다음 회차의 결제를 요청했습니다.'));
}

/** "9,900원"처럼 표시한 금액 */
function wonIn(text: string): number {
  const found = /([\d,]+)원/.exec(text)?.[1];
  if (found === undefined) throw new Error(`금액이 없습니다: ${text}`);
  return Number(found.replaceAll(',', ''));
}

test('월간 이용권: 2회차를 결제하고, 기간이 끝날 때 해지하도록 예약했다가 취소한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page, email } = await openBuyer('subscriber');
  const before = await libraryCount(page);
  const first = await subscribe(page, 'monthly-pass', ENROLL);
  await loginAsAdmin(admin, signedIn);
  await chargeNext(admin, first);
  await eventually(admin, async () => {
    await expect(
      main(admin).getByRole('table', { name: '회차별 결제 내역' }).getByRole('row'),
    ).toHaveCount(3, { timeout: 1_000 });
  });
  await inspected(admin, /^정기 결제 /);
  await page.reload();
  await expect(main(page).getByRole('link', { name: /^2회차 주문/ })).toBeVisible();
  // 회차마다 이용 권한이 늘지 않고 마지막 회차의 것 하나만 표시한다
  const detail = page.url();
  expect(await libraryCount(page)).toBe(before + 1);
  await page.goto('/orders/subscriptions');
  await inspected(page, '정기 결제');
  await expect(
    main(page)
      .getByRole('link', { name: /정기 결제 상세 보기$/ })
      .first(),
  ).toBeVisible();

  await page.goto(detail);
  await main(page).getByRole('link', { name: '정기 결제 해지하기' }).click();
  await inspected(page, '정기 결제 해지');
  const scheduled = await nextMail(email, /해지 예약 안내/);
  await main(page).getByRole('button', { name: '기간이 끝날 때 해지' }).click();
  await expect(main(page).getByRole('heading', { name: '해지를 예약했습니다' })).toBeFocused();
  await scheduled();
  await page.goto(detail);
  await expect(main(page)).toContainText('해지 예약됨');
  await inspected(page, '정기 결제 상세');
  await main(page).getByRole('button', { name: '해지 예약 취소' }).click();
  await expect(main(page)).toContainText(
    '해지 예약을 취소했습니다. 다음 결제일부터 다시 자동으로 결제됩니다.',
  );
  await expect(main(page)).toContainText('이용 중');
});

test('정기 결제를 시작하는 등록 창에서 취소하면 결제되지 않았다고 알리고, 같은 주문으로 다시 등록해 시작한다', async ({
  openBuyer,
}) => {
  test.setTimeout(90_000);
  const { page } = await openBuyer('price');
  const number = await placeOrder(page, { product: 'monthly-pass' });
  await pay(page, ENROLL_CANCELLED, undefined, '주문 확인');
  await expect(main(page)).toContainText(
    '결제 수단의 등록을 취소했습니다. 결제된 금액은 없습니다.',
  );
  await inspected(page, '주문 확인');
  await page.goto(`/orders/${number}`);
  // 취소한 주문은 아직 정기 결제가 아니다
  await expect(main(page).getByRole('link', { name: /정기 결제 상세/ })).toHaveCount(0);
  await main(page).getByRole('link', { name: '주문 확인하고 결제하기' }).click();
  await pay(page, ENROLL);
  await expectResult(page, '주문이 완료되었습니다');
});

test('연간 이용권: 바로 해지하면 화면에 표시한 금액을 환급하고 이용이 끝난다', async ({
  openBuyer,
}) => {
  test.setTimeout(150_000);
  const { page } = await openBuyer('subscriber');
  const before = await libraryCount(page);
  const first = await subscribe(page, 'yearly-pass', ENROLL);
  await main(page).getByRole('link', { name: '정기 결제 해지하기' }).click();
  const option = main(page).locator('[data-kasl-cancel-option="IMMEDIATE_REFUND"]');
  await expect(option).toContainText('환급액');
  const refund = wonIn((await option.innerText()).replace(/^[\s\S]*환급액/, ''));
  // 시작한 날에 해지한다: 하루를 이용한 것으로 계산해도 대금의 대부분을 환급한다
  expect(refund).toBeGreaterThanOrEqual(Math.floor((99_000 * 364) / 366));
  expect(refund).toBeLessThanOrEqual(99_000);
  const shown = `${refund.toLocaleString('ko-KR')}원`;
  await option.getByRole('button', { name: '바로 해지' }).click();
  await expect(main(page).getByRole('heading', { name: '정기 결제를 해지했습니다' })).toBeFocused();
  await expect(main(page)).toContainText(shown);
  await inspected(page, '정기 결제 해지');

  await page.goto(`/orders/${first}`);
  await eventually(page, async () => {
    await expect(main(page)).toContainText(`판매자가 ${shown}의 환급을 마쳤습니다.`, {
      timeout: 1_000,
    });
  });
  expect(await libraryCount(page)).toBe(before);
});

test('다음 회차를 결제하지 못하면 구매자에게 알리고, 구매자가 결제 수단을 변경하면 바로 결제한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page, email } = await openBuyer('subscriber');
  const failed = await nextMail(email, /결제 실패 안내/);
  const first = await subscribe(page, 'monthly-pass', DECLINE_ALWAYS);
  await loginAsAdmin(admin, signedIn);
  await chargeNext(admin, first);
  await eventually(page, async () => {
    await expect(main(page)).toContainText('이번 회차의 대금을 결제하지 못했습니다', {
      timeout: 1_000,
    });
  });
  await inspected(page, '정기 결제 상세');
  await failed();
  await admin.reload();
  await expect(main(admin)).toContainText('구매자의 대금을 결제하지 못했습니다');
  await expect(main(admin)).toContainText('1번 실패했습니다.');

  // 등록 창에서 취소하면 이전 결제 수단을 유지한 채 정기 결제 상세로 돌아온다
  const change = main(page).getByRole('button', { name: '결제 수단 변경' });
  await change.click();
  await choosePayment(page, ENROLL_CANCELLED, undefined, '정기 결제 상세');
  await expect(main(page)).toContainText(
    '결제 수단의 등록을 취소했습니다. 이번에 결제된 금액은 없습니다.',
  );
  await expect(main(page)).toContainText('이전에 등록한 결제 수단을 계속 사용합니다.');
  await expect(main(page)).toContainText('이번 회차의 대금을 결제하지 못했습니다');
  await inspected(page, '정기 결제 상세');
  await change.click();
  await choosePayment(page, ENROLL, undefined, '정기 결제 상세');
  await eventually(page, async () => {
    await expect(main(page)).toContainText('이용 중', { timeout: 1_000 });
  });
  await expect(main(page)).not.toContainText('이번 회차의 대금을 결제하지 못했습니다');
});

test('금액 변경의 예고: 대상과 적용일을 확인한 뒤 예고하며, 인하하면 구매자에게 알리고 다음 회차부터 내린 금액으로 결제한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(150_000);
  const { page, email } = await openBuyer('price');
  const first = await subscribe(page, 'monthly-pass', ENROLL);
  await loginAsAdmin(admin, signedIn);
  await admin.goto(`${ADMIN}/commerce-subscriptions/price-changes/new`);
  await inspected(admin, '금액 변경 예고하기');
  await pickFrom(admin, main(admin), '정기 결제 찾기', first, new RegExp(first));
  const amount = main(admin).getByRole('textbox', { name: /^변경할 금액/ });
  await amount.fill('12000');
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date());
  await main(admin)
    .getByRole('textbox', { name: /^적용 시작일/ })
    .fill(today);
  const check = main(admin).getByRole('button', { name: '예고할 내용 확인' });
  await check.click();
  await expect(main(admin)).toContainText('구매자가 동의하지 않을 때의 처리를 선택해 주세요.');
  await expect(main(admin)).toContainText('구매자에게 알릴 이유를 입력해 주세요.');
  await main(admin)
    .getByRole('radio', { name: /^지금 금액으로 계속 결제/ })
    .check();
  const reason = '견본 이용권의 구성을 조정합니다.';
  await main(admin)
    .getByRole('textbox', { name: /^구매자에게 알릴 이유/ })
    .fill(reason);

  // 인상은 구매자의 동의를 받는다는 것을 미리 보고, 입력한 값을 유지한 채 돌아와 수정한다
  await check.click();
  const dialog = admin.getByRole('alertdialog', { name: '예고할 내용 확인' });
  await expect(dialog).toContainText('동의를 요청하는 이메일 1건.');
  await expect(dialog).toContainText('9,900원에서 12,000원으로 변경하고');
  await expectNoViolations(admin);
  await dialog.getByRole('button', { name: '입력한 내용 수정' }).click();
  await amount.fill('8900');
  await check.click();
  await expect(dialog).toContainText('금액 인하를 알리는 이메일 1건.');
  await expect(dialog).toContainText('9,900원에서 8,900원으로 변경하고');
  const lowered = await nextMail(email, /금액 인하 안내/);
  await dialog.getByRole('button', { name: '금액 변경 예고', exact: true }).click();
  await settled(admin, admin.getByText('정기 결제 1건에 금액 변경을 예고했습니다.').first());
  await inspected(admin, '금액 변경의 예고');
  await expect(main(admin).getByRole('table').getByRole('row').nth(1)).toContainText(reason);

  await lowered();
  const mail = await latestMail(email, /금액 인하 안내/);
  expect(mail.text).toContain('8,900원');
  await chargeNext(admin, first);
  await eventually(page, async () => {
    await expect(
      main(page)
        .getByRole('region', { name: '회차별 결제 내역' })
        .getByRole('listitem')
        .filter({ hasText: '2회차' }),
    ).toContainText('8,900원', { timeout: 1_000 });
  });
});

for (const { answer, charged } of [
  { answer: '동의', charged: '12,000원' },
  { answer: '거절', charged: '9,900원' },
] as const) {
  test(`금액 인상의 ${answer}: 날짜를 앞당겨 구매자에게 동의를 요청하고, 구매자의 응답에 따라 다음 회차를 ${charged}으로 결제한다`, async ({
    page: admin,
    signedIn,
    openBuyer,
  }) => {
    test.setTimeout(180_000);
    const { page, email } = await openBuyer('raise');
    const first = await subscribe(page, 'monthly-pass', ENROLL);
    const detail = page.url();
    await loginAsAdmin(admin, signedIn);
    await admin.goto(`${ADMIN}/commerce-subscriptions/price-changes/new`);
    await pickFrom(admin, main(admin), '정기 결제 찾기', first, new RegExp(first));
    await main(admin)
      .getByRole('textbox', { name: /^변경할 금액/ })
      .fill('12000');
    await main(admin)
      .getByRole('textbox', { name: /^적용 시작일/ })
      .fill(new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date()));
    await main(admin)
      .getByRole('radio', { name: /^지금 금액으로 계속 결제/ })
      .check();
    await main(admin)
      .getByRole('textbox', { name: /^구매자에게 알릴 이유/ })
      .fill('견본 이용권의 구성을 조정합니다.');
    await main(admin).getByRole('button', { name: '예고할 내용 확인' }).click();
    await admin
      .getByRole('alertdialog', { name: '예고할 내용 확인' })
      .getByRole('button', { name: '금액 변경 예고', exact: true })
      .click();
    await settled(admin, admin.getByText('정기 결제 1건에 금액 변경을 예고했습니다.').first());

    // 응답은 결제일 30일 전부터 할 수 있다. 31일인 달에 시작해도 오늘 응답할 수 있게 앞당긴다
    await openSubscription(admin, first);
    const requested = await nextMail(email, /금액 변경 동의 요청/);
    const days = main(admin).getByRole('textbox', { name: /^앞당길 일수/ });
    await days.fill('60');
    await main(admin).getByRole('button', { name: '날짜 앞당기기' }).click();
    await settled(admin, outcome(admin, '결제일이 오늘보다 앞이 되어 날짜를 앞당길 수 없습니다.'));
    await days.fill('5');
    await main(admin).getByRole('button', { name: '날짜 앞당기기' }).click();
    await settled(admin, outcome(admin, '정기 결제의 날짜를 앞당겼습니다.'));
    await inspected(admin, /^정기 결제 /);
    await main(admin).getByRole('button', { name: '구매자에게 보내는 통지를 지금 발송' }).click();
    await settled(admin, outcome(admin, '구매자에게 보내도록 요청했습니다.'));
    await requested();

    await page.goto(detail);
    await main(page).getByRole('link', { name: '변경 내용을 확인하고 응답하기' }).click();
    await expect(main(page)).toContainText('12,000원');
    await expectNoViolations(page);
    if (answer === '동의') {
      // 등록 창이 정기 결제의 금액을 표시하므로 구매자가 결제 수단을 다시 등록해야 동의가 끝난다
      await main(page).getByRole('button', { name: '금액 변경에 동의' }).click();
      await choosePayment(page, ENROLL, undefined, '정기 결제 상세');
      await eventually(page, async () => {
        await expect(main(page)).toContainText('구매자가 금액 변경에 동의했습니다.', {
          timeout: 1_000,
        });
      });
    } else {
      await main(page).getByRole('button', { name: '동의하지 않음' }).click();
      await expect(main(page)).toContainText('금액 변경에 동의하지 않는다고 응답했습니다');
      await expect(main(page)).toContainText('지금 금액인 9,900원으로 계속 결제됩니다.');
      await page.goto(detail);
    }
    await inspected(page, '정기 결제 상세');

    await chargeNext(admin, first);
    await eventually(page, async () => {
      await expect(
        main(page)
          .getByRole('region', { name: '회차별 결제 내역' })
          .getByRole('listitem')
          .filter({ hasText: '2회차' }),
      ).toContainText(charged, { timeout: 1_000 });
    });
  });
}
