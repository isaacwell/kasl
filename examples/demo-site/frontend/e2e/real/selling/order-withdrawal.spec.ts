import { OUTBOX_WAIT, h1, latestMail, loginAsAdmin, main } from '../helpers.ts';
import {
  agreeAll,
  choosePayment,
  SCENARIO,
  buy,
  eventually,
  expect,
  expectResult,
  inspected,
  openAdminOrder,
  openWithdrawalProcess,
  orderMail,
  orderNumberIn,
  outcome,
  pay,
  payButton,
  placeOrder,
  requestWithdrawal,
  settled,
  test,
} from './shop-helpers.ts';

/*
 * 구매자가 주문서를 작성해 결제하고 청약철회를 신청하면 관리자가 상품마다 수락하거나 거절하고 환급한다.
 */

test('머그컵과 전자책: 확인하지 않으면 결제하지 않고, 결제하면 계약 문서를 보내며, 머그컵만 청약철회해 환급받고 전자책은 계속 열람한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(240_000);
  const { page, email } = await openBuyer('order');

  await page.goto('/shop');
  await inspected(page, '상점');
  await main(page)
    .getByRole('link', { name: /^견본 머그컵/ })
    .click();
  await inspected(page, '견본 머그컵');
  await main(page).getByRole('link', { name: '주문하기' }).click();
  await expect(h1(page, '주문서 작성')).toBeVisible();
  const toConfirm = main(page).getByRole('button', { name: '다음: 주문 내용 확인' });
  await toConfirm.click();
  await expect(main(page)).toContainText('배송받는 주소를 입력해 주세요.');
  await expect(main(page).getByLabel(/^이름/)).toBeFocused();
  await inspected(page, '주문서 작성');
  await main(page).getByLabel(/^수량/).fill('2');
  await main(page)
    .getByRole('checkbox', { name: /^견본 전자책.* 1개를 함께 주문합니다/ })
    .check();
  await main(page).getByLabel(/^이름/).fill('홍길동');
  await main(page)
    .getByLabel(/^전화번호/)
    .fill('010-0000-0000');
  await main(page).getByLabel(/^주소/).fill('데모시 중앙로 1');
  await expect(main(page)).toContainText('총금액: 36,000원 (배송비 3,000원 포함)');
  await toConfirm.click();
  await inspected(page, '주문 확인');
  const number = orderNumberIn(page);

  // 확인란을 선택하지 않으면 결제창으로 이동하지 않고 첫 확인란으로 초점을 옮긴다
  await payButton(page).click();
  await expect(main(page).getByText('내용을 확인하고 선택해 주세요.').first()).toBeVisible();
  await expect(main(page).getByRole('checkbox').first()).toBeFocused();
  await inspected(page, '주문 확인');
  await agreeAll(page);
  await expect(payButton(page)).toHaveText('36,000원 결제');
  await payButton(page).click();
  await choosePayment(page, SCENARIO.approve);
  await expectResult(page, '주문이 완료되었습니다');
  await inspected(page, '결제 결과');

  const contract = await latestMail(
    email,
    orderMail('주문이 확인되었습니다', number),
    OUTBOX_WAIT + 30_000,
  );
  expect(contract.text).toContain('총금액: 36,000원');
  await page.goto('/orders');
  await inspected(page, '주문 내역');
  await main(page)
    .getByRole('link', { name: `주문 ${number} 상세 보기` })
    .click();
  await inspected(page, '주문 상세');
  await main(page).getByRole('link', { name: '계약 내용을 적은 문서 보기' }).click();
  await inspected(page, '계약 내용을 적은 문서');
  await expect(main(page)).toContainText('총금액: 36,000원');
  await expect(main(page)).toContainText('견본 전자책');
  // 약관이 변경된 뒤에도 주문할 때의 약관을 확인하도록 문서에 그 버전의 주소가 있다. 이메일과 화면의 문서가 같은 버전이다
  const document = await main(page).locator('[data-kasl-order-contract-text]').innerText();
  const [, version, address] =
    /이용약관\(버전 (\d+)\)이 적용됩니다[\s\S]*?(https?:\/\/\S+\/terms\/\d+)/.exec(document) ?? [];
  expect(address).toMatch(new RegExp(`/terms/${String(version)}$`));
  expect(contract.text).toContain(address);
  await page.goto(address ?? '');
  await inspected(page, `이용약관 버전 ${String(version)}`);

  await loginAsAdmin(admin, signedIn);
  await openAdminOrder(admin, number);
  await inspected(admin, `주문 ${number}`);
  await main(admin).getByRole('button', { name: '공급 기록', exact: true }).click();
  const supply = admin.getByRole('dialog', { name: '공급 기록' });
  const mug = supply.getByRole('radio', { name: /^견본 머그컵/ });
  if ((await mug.count()) > 0) await mug.check();
  await supply.getByRole('radio', { name: '구매자가 상품을 받음' }).check();
  await supply.getByRole('button', { name: /지금/ }).click();
  await supply.getByRole('button', { name: '기록 저장' }).click();
  await settled(admin, outcome(admin, '상품의 공급을 기록했습니다.'));

  await page.goto(`/orders/${number}/withdrawal`);
  await inspected(page, '청약철회 신청');
  await main(page)
    .getByRole('checkbox', { name: /^견본 전자책/ })
    .uncheck();
  await main(page).getByRole('radio', { name: '마음이 바뀌었습니다' }).check();
  await main(page).getByRole('button', { name: '청약철회 신청', exact: true }).click();
  await expect(
    main(page).getByRole('heading', { name: '청약철회 신청을 접수했습니다' }),
  ).toBeVisible();
  await latestMail(email, orderMail('청약철회 신청을 접수했습니다', number), OUTBOX_WAIT);

  await admin.reload();
  await main(admin)
    .getByRole('region', { name: '청약철회 내역' })
    .getByRole('link')
    .first()
    .click();
  await inspected(admin, `주문 ${number}의 청약철회`);
  const returned = main(admin).getByRole('button', { name: '상품을 돌려받은 날 기록' });
  await returned.click();
  const dialog = admin.getByRole('dialog', { name: '상품을 돌려받은 날 기록' });
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Seoul' }).format(new Date());
  await dialog.getByLabel(/돌려받은 날/).fill(today);
  await dialog.getByRole('button', { name: '기록 저장' }).click();
  await settled(admin, outcome(admin, '판매자가 상품을 돌려받은 날을 기록했습니다.'));
  await expect(returned).toHaveCount(0);

  await main(admin).getByRole('link', { name: '청약철회 처리', exact: true }).click();
  await inspected(admin, '청약철회 처리');
  await main(admin).getByRole('radio', { name: '수락', exact: true }).check();
  const amount = main(admin).getByRole('textbox', { name: /^환급할 금액/ });
  const accept = main(admin).getByRole('button', { name: '수락하고 환급 요청' });
  await amount.fill('36001');
  await accept.click();
  await expect(main(admin)).toContainText(
    '환급할 수 있는 남은 금액보다 많습니다. 36,000원 이하로 입력해 주세요.',
  );
  await expect(amount).toBeFocused();
  await amount.fill('24000');
  await inspected(admin, '청약철회 처리');
  await accept.click();
  await settled(admin, outcome(admin, '구매자의 청약철회를 수락했습니다.'));

  // 환급은 수락한 뒤에 결제대행 업체에 요청한다
  await page.goto(`/orders/${number}`);
  await eventually(page, async () => {
    await expect(main(page)).toContainText('판매자가 24,000원의 환급을 마쳤습니다.', {
      timeout: 1_000,
    });
  });
  await expect(main(page)).toContainText('판매자가 청약철회를 수락했습니다');
  await inspected(page, '주문 상세');
  await latestMail(email, orderMail('판매자가 청약철회를 수락했습니다', number), OUTBOX_WAIT);

  await page.goto('/shop-library');
  await inspected(page, '내 콘텐츠');
  await main(page)
    .getByRole('button', { name: /^견본 전자책.* 열람하기$/ })
    .first()
    .click();
  await expect(page.getByRole('alertdialog')).toContainText('청약철회');
  await page.getByRole('button', { name: '열람 시작' }).click();
  await expect(main(page).locator('[data-site-shop-content]')).toContainText('1장.');
});

test('이름 새김 머그컵: 개별 제작의 동의를 따로 받고, 관리자가 근거와 이유를 알리며 청약철회를 거절한다', async ({
  page: admin,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(180_000);
  const { page, email } = await openBuyer('order');
  const number = await placeOrder(page, { product: 'engraved-mug', engraving: '하늘' });
  await expect(main(page)).toContainText('하늘');
  const consent = main(page).getByRole('checkbox', { name: /^이름을 새긴 머그컵/ });
  await expect(consent).toHaveCount(1);
  await agreeAll(page);
  await consent.uncheck();
  await payButton(page).click();
  await expect(consent).toBeFocused();
  await expect(h1(page, '주문 확인')).toBeVisible();
  await pay(page);
  await expectResult(page, '주문이 완료되었습니다');

  await requestWithdrawal(page, number);

  await loginAsAdmin(admin, signedIn);
  await openWithdrawalProcess(admin, number);
  await main(admin).getByRole('radio', { name: '거절', exact: true }).check();
  const reject = main(admin).getByRole('button', { name: '청약철회 거절', exact: true });
  await reject.click();
  await expect(main(admin)).toContainText('거절하는 근거를 선택해 주세요.');
  await expect(main(admin)).toContainText('구매자에게 알릴 거절 이유를 입력해 주세요.');
  await main(admin)
    .getByRole('radio', { name: /^주문에 따라 개별적으로 만든 상품이고/ })
    .check();
  const reason = '이름을 이미 새겨 다른 구매자에게 판매할 수 없습니다.';
  await main(admin)
    .getByRole('textbox', { name: /^구매자에게 알릴 거절 이유/ })
    .fill(reason);
  await inspected(admin, '청약철회 처리');
  await reject.click();
  await settled(admin, outcome(admin, '구매자의 청약철회를 거절했습니다.'));

  await page.goto(`/orders/${number}`);
  await expect(main(page)).toContainText('판매자가 청약철회를 거절했습니다');
  await expect(main(page)).toContainText(
    '판매자가 거절한 근거: 주문에 따라 개별적으로 만든 상품이고',
  );
  await expect(main(page)).toContainText(`판매자가 알린 거절 이유: ${reason}`);
  await inspected(page, '주문 상세');
  const mail = await latestMail(
    email,
    orderMail('판매자가 청약철회를 거절했습니다', number),
    OUTBOX_WAIT,
  );
  expect(mail.text).toContain(reason);
});

test('무료 자료: 결제창 없이 주문이 확정되고 바로 열람한다', async ({ openBuyer }) => {
  test.setTimeout(90_000);
  const { page } = await openBuyer('order');
  await placeOrder(page, { product: 'free-guide' });
  await agreeAll(page);
  await inspected(page, '주문 확인');
  await main(page).getByRole('button', { name: '주문 확정', exact: true }).click();
  await expectResult(page, '주문이 완료되었습니다');
  await expect(main(page)).toContainText('결제할 금액이 없는 주문이며');
  await page.goto('/shop-library');
  await main(page)
    .getByRole('button', { name: /^무료.* 열람하기$/ })
    .first()
    .click();
  await expect(main(page).locator('[data-site-shop-content]')).toBeVisible();
});

test('다른 회원의 주문은 번호를 알아도 조회할 수 없다', async ({ openBuyer }) => {
  test.setTimeout(120_000);
  const owner = await openBuyer('order');
  const number = await buy(owner.page, { product: 'ebook' });
  const other = await openBuyer('refund');
  for (const path of ['', '/confirmation', '/payment', '/contract']) {
    const response = await other.page.request.get(`/api/member/commerce/orders/${number}${path}`);
    expect(response.status(), path).toBe(404);
  }
  await other.page.goto(`/orders/${number}`);
  await inspected(other.page, '주문을 찾을 수 없습니다');
  await expect(main(other.page)).not.toContainText('견본 전자책');
});
