import type { Page } from '@playwright/test';
import { expectNoViolations } from '@isaacwell/kasl/testing/axe';
import {
  ADMIN,
  OUTBOX_WAIT,
  SAVED_AT,
  actionStatus,
  editorArea,
  fillVisibleFields,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  menuLink,
} from '../helpers.ts';
import { draftByHelper } from '../policy-draft.ts';
import { confirmPolicy, enforce, koreanDate, openEnforce } from '../policy-enforce.ts';
import { buy, expect, openAdminOrder, orderMail, outcome, settled, test } from './shop-helpers.ts';

/*
 * 물건과 디지털 콘텐츠를 판매하는 사이트(데모의 프로필 `selling`): 최고관리자가 사업자 정보를 입력하면 모든 공개 화면의 푸터에
 * 표시되고, 그 전에 접수한 주문의 계약 문서를 다시 보낼 수 있으며, 이용약관·개인정보 처리방침·내부 관리계획의 초안에 판매에 관한 내용이 들어가며, 그대로 시행된다.
 * 뒤의 테스트는 앞의 테스트가 입력한 사업자 정보를 쓴다. 시행한 문서는 지울 수 없어 마지막 구성에 둔다.
 */
test.describe.configure({ mode: 'serial' });

const PHONE = '02-0000-0000';
const EMAIL = 'shop@example.org';
const ADDRESS = '서울특별시 중구 세종대로 110';
const NO_ADDRESS = '문서에 판매자의 주소가 없습니다.';

/** 사업자 정보를 입력하기 전에 접수한 주문. 입력한 뒤의 테스트가 이 주문의 계약 문서를 다시 보낸다 */
let early = { number: '', email: '' };

const field = (page: Page, name: RegExp) => main(page).getByRole('textbox', { name });

/** 공개 준비에서 사업자 정보 단계의 상태 */
async function businessStep(page: Page): Promise<string | undefined> {
  const response = await page.request.get('/api/admin/dashboard/launch-checklist');
  expect(response.status()).toBe(200);
  const { steps } = (await response.json()) as { steps: { code: string; state: string }[] };
  return steps.find((step) => step.code === 'business-info')?.state;
}

/** 이용약관의 새 버전을 만들어 도우미의 답으로 본문 전체를 바꾼다 */
async function draftTermsByHelper(page: Page): Promise<void> {
  await page.goto(`${ADMIN}/terms-documents`);
  await main(page)
    .getByRole('button', { name: /새 버전 만들기/ })
    .click();
  await expect(h1(page, /^이용약관 버전 \d+$/)).toBeVisible();
  await main(page).getByRole('link', { name: '초안 작성 도우미', exact: true }).click();
  await expect(h1(page, '이용약관 초안 작성 도우미')).toBeVisible();
  await expect(
    main(page).locator('[data-kasl-policy-question="terms-sales-withdrawal"]'),
  ).toBeVisible();
  await main(page).getByRole('radio', { name: '더 길게' }).check();
  await field(page, /^청약철회를 할 수 있는 기간/).fill('14');
  // 배송하는 물건을 판매해 처음 배송비를 누가 부담하는지도 묻는다
  await main(page)
    .locator('[data-kasl-policy-question="terms-sales-shipping"]')
    .getByRole('radio', { name: /^구매자에게 돌려주지 않습니다/ })
    .check();
  await fillVisibleFields(page);
  await page.getByRole('button', { name: '저장하고 초안에 반영' }).click();
  await page.getByRole('radio', { name: /^전체 변경/ }).check();
  await page.getByRole('dialog').getByRole('button', { name: '다음', exact: true }).click();
  await page.getByRole('button', { name: '전체 변경', exact: true }).click();
  await expect(h1(page, /^이용약관 버전 \d+$/)).toBeVisible();
}

test('사업자 정보를 입력하기 전에 접수한 주문: 관리자 화면이 계약 문서에 판매자의 주소가 없다고 알린다', async ({
  page,
  signedIn,
  openBuyer,
}) => {
  test.setTimeout(120_000);
  const buyer = await openBuyer('order');
  early = { number: await buy(buyer.page, { product: 'ebook' }), email: buyer.email };
  await loginAsAdmin(page, signedIn);
  await openAdminOrder(page, early.number);
  await expect(main(page)).toContainText(NO_ADDRESS);
  await expectNoViolations(page);
});

test('공개 준비에서 사업자 정보를 입력하면 단계가 끝나고, 모든 공개 화면의 푸터에 표시된다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await page.goto('/');
  await expect(page.getByRole('contentinfo').locator('[data-kasl-business-info]')).toBeEmpty();

  await loginAsAdmin(page, signedIn);
  // 문서의 초안에 꼭 들어가는 값이라 사이트 이름부터 저장한다
  await page.goto(`${ADMIN}/site-settings?tab=basic`);
  const siteName = main(page).getByRole('region', { name: '사이트 이름' });
  await siteName.getByRole('textbox', { name: '사이트 이름 (한국어)' }).fill('판매하는 데모');
  await siteName.getByRole('button', { name: '사이트 이름 (한국어) 저장' }).click();
  await expect(siteName.locator('[role="status"][data-kasl-action-status="done"]')).toContainText(
    /저장했습니다/,
  );
  await page.goto(ADMIN);
  expect(await businessStep(page)).toBe('OPEN');
  await page
    .getByRole('region', { name: '사이트 공개 준비' })
    .getByRole('link', { name: /사업자 정보/ })
    .first()
    .click();
  await expect(h1(page, '사업자 정보')).toBeVisible();
  // 호스팅서비스 제공자는 개발자가 설정에 적은 값이 처음부터 들어 있다
  await expect(field(page, /^호스팅서비스 제공자의 상호/)).toHaveValue('주식회사 데모호스팅');
  await field(page, /^대표자 성명/).fill('김하늘');
  await field(page, /^영업소 주소/).fill(ADDRESS);
  await field(page, /^전화번호/).fill(PHONE);
  await field(page, /^전자우편주소/).fill(EMAIL);
  await field(page, /^사업자등록번호/).fill('123-45-67891');
  const choose = (name: RegExp) => main(page).getByRole('radio', { name }).check();
  await choose(/^신고했습니다/);
  await field(page, /^통신판매업 신고번호/).fill('제2026-서울중구-0000호');
  await field(page, /^신고를 받은 기관/).fill('서울특별시 중구청');
  await choose(/^결제대금예치에 가입했습니다/);
  await field(page, /^구매안전서비스 제공 사업자의 이름/).fill('주식회사 견본결제');
  await field(page, /^제공 사업자의 전자금융업 등록번호/).fill('02-000-00000');
  await field(page, /^가입 사실을 확인하는 웹 주소/).fill('https://pay.example.org/check');
  await main(page).getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await expect(main(page)).toContainText('사업자 정보를 모두 입력했고');
  expect(await businessStep(page)).toBe('DONE');
  await menuLink(page, '분리 보관한 거래 기록');

  // 고정 페이지, 관리자가 쓰는 페이지, 영어 화면의 푸터에 같은 정보가 있다
  for (const path of ['/', '/boards/notice', '/en/about']) {
    await page.goto(path);
    const info = page.getByRole('contentinfo').locator('[data-kasl-business-info]');
    await expect(info, path).toContainText('김하늘');
    await expect(info, path).toContainText('123-45-67891');
    await expect(info, path).toContainText('제2026-서울중구-0000호');
    await expect(info, path).toContainText('주식회사 견본결제');
    await expect(info.getByRole('link', { name: EMAIL }), path).toBeVisible();
  }
  await page.setViewportSize({ width: 320, height: 800 });
  await page.goto('/');
  await expect(page.getByRole('contentinfo')).toContainText('김하늘');
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    ),
  ).toBeLessThanOrEqual(0);
});

test('이용약관: 청약철회 기간과 배송비를 답하면 판매의 조가 든 초안이 만들어지고, 바꾸는 이유와 함께 7일 뒤로 예고된다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  await draftTermsByHelper(page);
  const body = editorArea(page);
  await expect(body).toContainText('문서를 받은 날부터 14일 안에');
  await expect(body).toContainText('배송비를 운영자가 환급하지 않습니다');
  await expect(body).toContainText('(정기 결제)');
  await expect(body).toContainText(`${PHONE}, ${EMAIL}`);

  await openEnforce(page, '이용약관');
  await main(page)
    .getByRole('radiogroup', { name: /불리한 변경이 있습니까/ })
    .getByRole('radio', { name: /^아니요/ })
    .check();
  // 시행 중인 약관이 있다. 판매하는 사이트는 7일보다 이르게 바꿀 수 없고, 바꾸는 이유를 방문자에게 알린다
  const date = page.getByRole('textbox', { name: '시행일' });
  await expect(date).toHaveValue(koreanDate(7));
  await date.fill(koreanDate(6));
  await confirmPolicy(page);
  const reason = page.getByRole('textbox', { name: '약관을 변경하는 이유' });
  await reason.fill('상품의 판매를 시작합니다.');
  await page.getByRole('button', { name: '시행 예약', exact: true }).click();
  await expect(main(page)).toContainText('시행일 7일 전부터 구매자에게 알려야 합니다. 시행일을');
  await date.fill(koreanDate(7));
  const version = await enforce(page, '이용약관', true);

  await page.goto('/terms');
  await expect(main(page)).toContainText('변경하는 이유: 상품의 판매를 시작합니다.');
  await main(page).getByRole('link', { name: '시행 예정인 약관 보기' }).click();
  await expect(page).toHaveURL(new RegExp(`/terms/${String(version)}$`));
  await expect(main(page)).toContainText('변경하는 이유: 상품의 판매를 시작합니다.');
  await expect(main(page)).toContainText('문서를 받은 날부터 14일 안에');
  await expect(main(page)).toContainText('사이트에서 판매하는 상품의 판매자는 운영자입니다.');
  await main(page).getByRole('link', { name: /비교/ }).click();
  await expect(page).toHaveURL(new RegExp(`/terms/${String(version)}/comparison$`));
});

test('개인정보 처리방침: 주문 처리와 법령에 따라 보존하는 거래 기록이 초안에 들어가고 시행된다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  await draftByHelper(page, '개인정보 처리방침');
  await expect(editorArea(page)).toContainText('법령에 따라 보존하는 거래 기록');
  await openEnforce(page, '개인정보 처리방침');
  await page.getByRole('textbox', { name: '시행일' }).fill(koreanDate());
  // 도우미가 만든 그대로라 시스템이 필수 항목을 모두 확인한다
  expect(await confirmPolicy(page, 'E2E: 판매를 시작하는 처리방침')).toEqual([]);
  await enforce(page, '개인정보 처리방침');

  await page.goto('/privacy');
  await expect(main(page)).toContainText('계약 또는 청약철회 등에 관한 기록: 5년');
  await expect(main(page)).toContainText('대금결제 및 재화 등의 공급에 관한 기록: 5년');
});

test('내부 관리계획: 질문을 더하지 않고 거래 기록의 분리 보관과 파기를 적으며 시행된다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(180_000);
  await loginAsAdmin(page, signedIn);
  await draftByHelper(page, '내부 관리계획');
  await openEnforce(page, '내부 관리계획');
  expect(await confirmPolicy(page)).toEqual([]);
  await page.getByRole('textbox', { name: '승인자 이름' }).fill('김하늘');
  await page.getByRole('textbox', { name: '승인자 직위' }).fill('대표');
  await page.getByRole('textbox', { name: '승인일' }).fill(koreanDate());
  await enforce(page, '내부 관리계획');
  await page.goto(`${ADMIN}/internal-plan`);
  await expect(main(page)).toContainText('회원에서 탈퇴한 구매자의 거래 기록은 분리해 보관하고');
  await expect(main(page)).toContainText(
    '대금결제 및 재화 등의 공급에 관한 기록 5년)이 지나면 매일 자동으로 파기한다',
  );
});

test('사업자 정보를 입력한 뒤 계약 문서를 다시 보내면 구매자가 판매자의 주소가 있는 문서를 받는다', async ({
  page,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  await openAdminOrder(page, early.number);
  await main(page).getByRole('button', { name: '계약 문서 다시 보내기' }).click();
  await page
    .getByRole('alertdialog')
    .getByRole('button', { name: '계약 문서 다시 보내기' })
    .click();
  await settled(
    page,
    outcome(page, '계약 내용을 적은 문서를 구매자에게 다시 보내도록 요청했습니다.'),
  );
  const mail = await latestMail(
    early.email,
    orderMail('계약 내용을 적은 문서를 다시 보내 드립니다', early.number),
    OUTBOX_WAIT + 30_000,
  );
  expect(mail.text).toContain(ADDRESS);
  await page.reload();
  await expect(h1(page, `주문 ${early.number}`)).toBeVisible();
  await expect(main(page)).toContainText('계약 내용을 적은 문서');
  await expect(main(page)).not.toContainText(NO_ADDRESS);
});
