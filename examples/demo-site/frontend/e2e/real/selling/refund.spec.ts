import type { Page } from '@playwright/test';
import { inviteAdmin } from '../admin-helpers.ts';
import {
  OUTBOX_WAIT,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
  notices,
  reauthenticate,
} from '../helpers.ts';
import { csrf } from '../member-helpers.ts';
import {
  buy,
  eventually,
  expect,
  inspected,
  openAdminOrder,
  openWithdrawalProcess,
  orderMail,
  outcome,
  refundRow,
  requestWithdrawal,
  settled,
  test,
} from './shop-helpers.ts';
import { expectNoViolations } from '@isaacwell/kasl/testing/axe';
import { chooseOption } from '../../select-helpers.ts';

/*
 * 관리자의 환급: 결제대행 업체가 거절한 환급을 다시 요청하거나 직접 환급한 사실을 기록한다. 환급 기한이 지난 뒤의 지연배상금은 실제 서버의 시각을
 * 변경할 수 없어 여기서 확인하지 않는다(모듈의 통합 테스트가 시각을 옮겨 확인한다).
 */

/** 판매자와 구매자가 합의한 환급을 요청하고, 업체가 거절한 결과가 표시될 때까지 기다린다 */
async function requestRejectedRefund(admin: Page, number: string, won: string): Promise<void> {
  await openAdminOrder(admin, number);
  await main(admin).getByRole('button', { name: '환급 요청', exact: true }).click();
  const dialog = admin.getByRole('dialog', { name: '환급 요청' });
  await dialog.getByRole('textbox', { name: /^환급할 금액/ }).fill(won);
  await chooseOption(dialog.getByRole('combobox', { name: /^환급하는 이유/ }), {
    label: '판매자와 구매자의 합의',
  });
  await expectNoViolations(admin);
  await dialog.getByRole('button', { name: '환급 요청', exact: true }).click();
  await settled(admin, outcome(admin, '환급을 요청했습니다.'));
  await eventually(admin, async () => {
    await expect(refundRow(admin, '환급 실패')).toHaveCount(1, { timeout: 1_000 });
  });
  await expect(refundRow(admin, '환급 실패')).toContainText('결제대행 업체가 환급을 거절했습니다.');
}

async function openRefundMenu(admin: Page, item: string): Promise<void> {
  await refundRow(admin, '환급 실패')
    .getByRole('button', { name: / 관리$/ })
    .click();
  await admin.getByRole('menuitem', { name: item, exact: true }).click();
}

test('환급 실패: 다시 요청하면 환급되고, 다른 실패는 직접 환급한 사실로 기록한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page, email } = await openBuyer('refund');
  const retried = await buy(page, { product: 'ebook' }, '거절');
  const replaced = await buy(page, { product: 'ebook' }, '거절');
  await loginAsAdmin(admin, signedIn);

  await requestRejectedRefund(admin, retried, '9000');
  await inspected(admin, `주문 ${retried}`);
  await openRefundMenu(admin, '환급 다시 요청');
  await admin.getByRole('alertdialog').getByRole('button', { name: '환급 다시 요청' }).click();
  await settled(admin, outcome(admin, '환급을 다시 요청했습니다.'));
  await eventually(admin, async () => {
    await expect(refundRow(admin, '환급 완료')).toHaveCount(1, { timeout: 1_000 });
  });
  await page.goto(`/orders/${retried}`);
  await expect(main(page)).toContainText('판매자가 9,000원의 환급을 마쳤습니다.');

  await requestRejectedRefund(admin, replaced, '5000');
  await openRefundMenu(admin, '실패한 환급을 직접 환급한 것으로 기록');
  const dialog = admin.getByRole('dialog', { name: '실패한 환급을 직접 환급한 것으로 기록' });
  await expect(dialog).toContainText('5,000원');
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date());
  await dialog.getByLabel(/^판매자가 구매자에게 환급한 날/).fill(today);
  await dialog.getByRole('textbox', { name: /^환급한 방법/ }).fill('계좌 이체');
  await expectNoViolations(admin);
  await dialog.getByRole('button', { name: '기록 저장' }).click();
  await settled(admin, outcome(admin, '판매자가 구매자에게 직접 환급한 사실을 기록했습니다.'));
  await expect(refundRow(admin, '판매자가 직접 환급(계좌 이체)')).toHaveCount(1);
  await expect(refundRow(admin, '환급 실패').getByRole('button', { name: / 관리$/ })).toHaveCount(
    0,
  );
  const mail = await latestMail(
    email,
    orderMail('판매자가 대금을 환급했습니다', replaced),
    OUTBOX_WAIT,
  );
  expect(mail.text).toContain('판매자가 직접 환급했습니다');
});

test('청약철회의 환급 실패: 관리자가 근거와 이유를 입력해 금액을 정정하면 정정한 금액을 환급하고 구매자에게 이유를 알린다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(150_000);
  const { page, email } = await openBuyer('refund');
  const number = await buy(page, { product: 'ebook' }, '거절');
  await requestWithdrawal(page, number);
  await loginAsAdmin(admin, signedIn);
  await openWithdrawalProcess(admin, number);
  // 열람하지 않은 전자책은 거절할 근거가 없어 수락과 거절을 선택하지 않는다
  await expect(main(admin).getByRole('radio', { name: '거절', exact: true })).toHaveCount(0);
  await main(admin)
    .getByRole('textbox', { name: /^환급할 금액/ })
    .fill('9000');
  await main(admin).getByRole('button', { name: '수락하고 환급 요청' }).click();
  await settled(admin, outcome(admin, '구매자의 청약철회를 수락했습니다.'));
  await openAdminOrder(admin, number);
  await eventually(admin, async () => {
    await expect(refundRow(admin, '환급 실패')).toHaveCount(1, { timeout: 1_000 });
  });

  await openRefundMenu(admin, '실패한 환급의 금액 정정');
  await inspected(admin, '실패한 환급의 금액 정정');
  const amount = main(admin).getByRole('textbox', { name: /^앞으로 더 환급할 금액/ });
  const submit = main(admin).getByRole('button', { name: '입력한 내용 확인' });
  await amount.fill('9000');
  await submit.click();
  await expect(main(admin)).toContainText('정정하기 전의 남은 금액 9,000원보다 적은 금액을');
  await expect(amount).toBeFocused();
  await amount.fill('5000');
  await expect(main(admin).locator('[data-kasl-correction-sum]')).toContainText(
    '정정한 뒤의 환급 합계: 5,000원',
  );
  await main(admin).getByRole('radio', { name: '그 밖의 이유', exact: true }).check();
  const reason = '구매자가 확인한 계산 결과에 맞춰 금액을 정정합니다.';
  await main(admin)
    .getByRole('textbox', { name: /^구매자에게 알릴 정정 이유/ })
    .fill(reason);
  await main(admin).getByRole('radio', { name: '결제대행 업체에 환급을 요청' }).check();
  await expectNoViolations(admin);
  await submit.click();
  const dialog = admin.getByRole('alertdialog', { name: '환급 금액을 정정할 내용 확인' });
  await expect(dialog).toContainText(reason);
  await expectNoViolations(admin);
  await dialog.getByRole('button', { name: '환급 금액 정정', exact: true }).click();
  await settled(
    admin,
    admin.getByText('환급 금액을 정정하고 결제대행 업체에 환급을 요청했습니다.').first(),
  );
  await eventually(admin, async () => {
    await expect(refundRow(admin, '환급 완료')).toHaveCount(1, { timeout: 1_000 });
  });
  await expect(refundRow(admin, '환급 완료')).toContainText('5,000원');
  await inspected(admin, `주문 ${number}`);

  await page.goto(`/orders/${number}`);
  await expect(main(page)).toContainText('판매자가 5,000원의 환급을 마쳤습니다.');
  // 이메일을 받지 못한 구매자도 정정한 금액과 근거, 이유를 확인할 수 있다
  const corrections = main(page).locator('[data-kasl-refund-corrections]');
  await expect(corrections).toContainText(
    '정정하기 전 환급 금액: 9,000원, 정정한 환급 금액: 5,000원, 그 가운데 정정할 때까지 환급한 금액: 0원',
  );
  await expect(corrections).toContainText('판매자가 금액을 정정한 근거: 그 밖의 이유');
  await expect(corrections).toContainText(`판매자가 작성한 정정 이유: ${reason}`);
  await inspected(page, '주문 상세');
  const mail = await latestMail(
    email,
    orderMail('판매자가 환급 금액을 정정했습니다', number),
    OUTBOX_WAIT,
  );
  expect(mail.text).toContain(reason);
});

test('환급 권한이 없는 관리자는 주문을 조회하지만 환급하지 못한다', async ({
  page: owner,
  browser,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page } = await openBuyer('refund');
  const number = await buy(page, { product: 'ebook' });

  await loginAsAdmin(owner, signedIn);
  const role = `주문 조회 ${number}`;
  await (await menuLink(owner, '역할과 권한')).click();
  await reauthenticate(owner);
  await owner.getByRole('link', { name: '역할 만들기' }).click();
  await owner.getByLabel('역할 이름').fill(role);
  await owner.getByRole('checkbox', { name: '주문, 조회', exact: true }).check();
  await owner.getByRole('checkbox', { name: '청약철회·환급, 조회', exact: true }).check();
  await owner.getByRole('button', { name: '역할 만들기' }).click();
  const reason = owner.getByRole('dialog', { name: '역할 만들기' });
  await reason.getByLabel('사유').fill('E2E: 주문을 조회만 하는 역할');
  await reason.getByRole('button', { name: '역할 만들기' }).click();
  await expect(notices(owner)).toContainText(`${role} 역할을 만들었습니다.`);
  const viewer = await inviteAdmin(owner, browser, 'orders', { role, reauthenticated: true });

  await openAdminOrder(viewer.page, number);
  await expect(main(viewer.page)).toContainText('처리하는 권한이 없어 내용만 확인할 수 있습니다.');
  await expect(
    main(viewer.page).getByRole('button', { name: '환급 요청', exact: true }),
  ).toHaveCount(0);
  await inspected(viewer.page, `주문 ${number}`);
  const orderId = Number(/\/commerce-orders\/(\d+)/.exec(viewer.page.url())?.[1]);
  const refused = await viewer.page.request.post('/api/admin/commerce/refunds', {
    data: { orderId, amountWon: 9_000, reason: 'AGREEMENT', reasonText: null },
    headers: { 'X-XSRF-TOKEN': await csrf(viewer.page) },
  });
  expect(refused.status()).toBe(403);
  expect(((await refused.json()) as { code?: string }).code).not.toBe('reauth-required');
  await viewer.page.reload();
  await expect(h1(viewer.page, `주문 ${number}`)).toBeVisible();
  await expect(main(viewer.page)).toContainText('이 주문에서 환급한 내역이 없습니다.');
  await viewer.context.close();
});
