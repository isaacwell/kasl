import { OUTBOX_WAIT, h1, loginAsAdmin, mailCount, latestMail, main } from '../helpers.ts';
import {
  SCENARIO,
  eventually,
  expect,
  expectResult,
  inspected,
  libraryCount,
  nextMail,
  openAdminOrder,
  orderMail,
  outcome,
  pay,
  placeOrder,
  refundRow,
  settled,
  test,
} from './shop-helpers.ts';

/*
 * 결제창에서 돌아온 뒤의 결과. 결제대행 업체의 통지와 구매자의 복귀는 순서가 정해져 있지 않고, 응답이 오지 않거나 사이트의 처리가 실패할 수 있다.
 */

test('결제되지 않은 결과: 거절하면 이유를 알리고 구매자가 취소하면 주문 확인 화면으로 돌아와 다시 결제하며, 금액이 다르면 결제를 취소하고 전액을 환급한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page, email } = await openBuyer('failed');
  const first = await placeOrder(page, { product: 'ebook' });
  await pay(page, SCENARIO.declined);
  await expectResult(page, '결제하지 못했습니다');
  await expect(main(page)).toContainText('잔액이 부족합니다');
  await expect(main(page)).toContainText('대금은 결제되지 않았습니다.');
  await inspected(page, '결제 결과');

  await main(page).getByRole('link', { name: '주문 확인 화면으로 이동' }).click();
  // 결제창에서 취소하면 결제되지 않았다고 알리고, 주문은 결제하기 전의 상태로 남아 다시 결제할 수 있다
  await pay(page, SCENARIO.cancelled, undefined, '주문 확인');
  const closed = main(page).getByText('결제를 취소했습니다. 결제된 금액은 없습니다.');
  await expect(closed).toBeVisible();
  await expect(main(page)).toContainText('[9,000원 결제] 버튼을 눌러 주세요.');
  await inspected(page, '주문 확인');
  // 안내는 한 번만 표시한다. 새로 고친 화면에서는 그 사이에 결제했을 수 있다
  await expect(page).not.toHaveURL(/window=/);
  await page.reload();
  await expect(h1(page, '주문 확인')).toBeVisible();
  await expect(closed).toHaveCount(0);
  await page.goto(`/orders/${first}`);
  await main(page).getByRole('link', { name: '주문 확인하고 결제하기' }).click();
  await pay(page);
  await expectResult(page, '주문이 완료되었습니다');

  const number = await placeOrder(page, { product: 'ebook' });
  const cancelled = await nextMail(email, /결제가 취소되었습니다/);
  await pay(page, SCENARIO.mismatch);
  await expect(main(page)).not.toContainText('주문이 완료되었습니다');
  await cancelled();
  await loginAsAdmin(admin, signedIn);
  await openAdminOrder(admin, number);
  await eventually(admin, async () => {
    await expect(refundRow(admin, '환급 완료')).toHaveCount(1, { timeout: 1_000 });
  });
  await expect(refundRow(admin, '주문과 맞지 않는 결제의 자동 취소')).toHaveCount(1);
});

test('결제 통지가 먼저 오거나 여러 번 와도 주문은 한 번만 접수된다', async ({ openBuyer }) => {
  test.setTimeout(180_000);
  const { page, email } = await openBuyer('notice');
  const before = await libraryCount(page);
  const numbers: string[] = [];
  for (const scenario of [SCENARIO.noticeFirst, SCENARIO.duplicated]) {
    numbers.push(await placeOrder(page, { product: 'ebook' }));
    await pay(page, scenario);
    await expectResult(page, '주문이 완료되었습니다');
  }
  // 뒤에 접수한 주문의 메일이 왔으면 먼저 접수한 주문의 메일도 모두 왔다
  for (const number of numbers.toReversed()) {
    const subject = orderMail('주문이 확인되었습니다', number);
    await latestMail(email, subject, OUTBOX_WAIT + 30_000);
    expect(await mailCount(email, subject)).toBe(1);
  }
  expect(await libraryCount(page)).toBe(before + 2);
});

test('응답이 오지 않으면 다시 결제하지 않게 안내하고 관리자가 결제 상태를 확인하며, 사이트가 처리하지 못한 주문은 관리자가 다시 처리한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page } = await openBuyer('notice');
  await loginAsAdmin(admin, signedIn);

  const lost = await placeOrder(page, { product: 'ebook' });
  await pay(page, SCENARIO.responseLost);
  await expect(main(page)).toContainText(/결제 결과를 확인하고 있습니다|주문이 완료되었습니다/);
  await openAdminOrder(admin, lost);
  const check = main(admin).getByRole('button', { name: '결제 상태 확인' });
  // 1분마다 실행하는 자동 확인이 먼저 끝냈으면 버튼이 없다
  if ((await check.count()) > 0) {
    await check.click();
    await settled(admin, outcome(admin, '결제대행 업체에 결제 상태를 확인했습니다.'));
  }
  await expectResult(page, '주문이 완료되었습니다');

  const failed = await placeOrder(page, { product: 'ebook' });
  await pay(page, SCENARIO.siteFailure);
  await expectResult(page, '결제는 완료되었고 주문을 처리하고 있습니다');
  await expect(main(page)).toContainText('다시 결제하지 마세요.');
  await expect(main(page).getByRole('link', { name: '주문 확인 화면으로 이동' })).toHaveCount(0);
  await inspected(page, '결제 결과');
  await openAdminOrder(admin, failed);
  await expect(main(admin).locator('[data-kasl-order-problems]')).toContainText(
    '처리에 1번 실패했습니다.',
  );
  await inspected(admin, `주문 ${failed}`);
  await main(admin).getByRole('button', { name: '주문 다시 처리' }).click();
  await admin.getByRole('alertdialog').getByRole('button', { name: '주문 다시 처리' }).click();
  await settled(admin, outcome(admin, '주문을 처리했습니다.'));
  await expectResult(page, '주문이 완료되었습니다');
});
