import { expectNoViolations } from '@isaacwell/kasl/testing/axe';
import { ADMIN, h1, loginAsAdmin, main } from '../helpers.ts';
import { csrf } from '../member-helpers.ts';
import { expect, expectResult, inspected, pay, test } from './shop-helpers.ts';

/*
 * 맞춤 견적: 회원이 작업을 의뢰하면 담당자가 금액을 확정해 주문을 만든다. 견적 하나에 결제할 수 있는 주문은 하나뿐이다.
 */
test('맞춤 견적: 금액을 확정하면 주문이 되고, 같은 견적의 두 번째 주문은 거부하며, 이유를 입력해 금액을 변경하고, 결제한 뒤에는 변경하지 못한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page, nickname } = await openBuyer('refund');
  await page.goto('/shop/custom-work/order');
  await expect(h1(page, '견적 요청하기')).toBeVisible();
  await main(page).getByRole('button', { name: '견적 요청', exact: true }).click();
  await expect(main(page)).toContainText('의뢰할 작업을 선택해 주세요.');
  await inspected(page, '견적 요청하기');
  await main(page).getByRole('radio', { name: '안내 책자 디자인' }).check();
  await main(page).getByRole('button', { name: '견적 요청', exact: true }).click();
  await expect(h1(page, '주문 내역')).toBeVisible();
  await expect(page.getByText('견적을 요청했습니다.').first()).toBeVisible();

  await loginAsAdmin(admin, signedIn);
  await admin.goto(`${ADMIN}/shop-quotes`);
  await inspected(admin, '맞춤 견적');
  await main(admin)
    .getByRole('row')
    .filter({ hasText: nickname })
    .getByRole('link', { name: /안내 책자/ })
    .first()
    .click();
  await expect(main(admin)).toContainText(nickname);
  const amountOf = (target: typeof admin) =>
    main(target).getByRole('textbox', { name: /^금액\(원\)/ });
  const saved = main(admin).getByText('금액을 확정했습니다.');

  // 두 담당자가 같은 견적을 열어 두고 차례로 확정하는 경우
  const second = await admin.context().newPage();
  await second.goto(admin.url());
  await amountOf(second).fill('70000');
  await amountOf(admin).fill('50000');
  await main(admin).getByRole('button', { name: '금액 확정', exact: true }).click();
  await expect(saved).toBeVisible();
  await main(second).getByRole('button', { name: '금액 확정', exact: true }).click();
  await expect(main(second)).toContainText('구매자가 아직 확인하지 않은 주문의 금액을 변경합니다.');
  const late = main(second).getByRole('textbox', { name: /^변경하는 이유/ });
  await expect(late).toBeVisible();
  await expectNoViolations(second);
  await second.close();

  await page.goto('/orders');
  await expect(main(page)).toContainText('50,000원');
  await main(page)
    .getByRole('link', { name: /^주문 .+ 상세 보기$/ })
    .first()
    .click();
  await main(page).getByRole('link', { name: '주문 확인하고 결제하기' }).click();
  await inspected(page, '주문 확인');
  const previous = page.url();

  await admin.reload();
  await amountOf(admin).fill('60000');
  await main(admin).getByRole('button', { name: '금액 변경', exact: true }).click();
  await expect(main(admin)).toContainText('변경하는 이유를 입력해 주세요.');
  await main(admin)
    .getByRole('textbox', { name: /^변경하는 이유/ })
    .fill('작업의 범위를 추가했습니다.');
  await inspected(admin, /안내 책자 디자인/);
  await main(admin).getByRole('button', { name: '금액 변경', exact: true }).click();
  await expect(saved).toBeVisible();
  await expect(main(admin).getByRole('table', { name: '주문 이력' })).toContainText(
    '작업의 범위를 추가했습니다.',
  );

  // 이전 금액을 보고 있던 구매자는 결제하지 못하고 새 주문을 확인한다
  await page.goto(previous);
  await inspected(page, '주문 내용이 변경되었습니다');
  await main(page).getByRole('link', { name: '새 주문 확인하기' }).click();
  await expect(h1(page, '주문 확인')).toBeVisible();
  await pay(page);
  await expectResult(page, '주문이 완료되었습니다');

  await admin.reload();
  await expect(main(admin)).toContainText('회원이 확인한 주문이 있어 금액을 변경할 수 없습니다.');
  const id = /\/shop-quotes\/(\d+)/.exec(admin.url())?.[1] ?? '';
  const refused = await admin.request.put(`/api/admin/shop-quotes/${id}/price`, {
    data: { totalWon: 90_000, reason: '늦은 변경' },
    headers: { 'X-XSRF-TOKEN': await csrf(admin) },
  });
  expect(refused.status()).toBe(409);
});
