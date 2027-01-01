import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import path from 'node:path';
import type { Browser, Locator, Page } from '@playwright/test';
import { expectNoViolations } from '@isaacwell/kasl/testing/axe';
import { registerLogLeakMarker } from '@isaacwell/kasl/testing/e2e-real';
import {
  ADMIN,
  OUTBOX_WAIT,
  type Problems,
  test as base,
  expect,
  expectNoProblems,
  h1,
  mailCount,
  main,
  reauthDialog,
  reauthenticate,
  watchProblems,
} from '../helpers.ts';
import { csrf, PASSWORD, signUp } from '../member-helpers.ts';

/*
 * 판매하는 구성의 실제 서버 E2E가 함께 사용하는 도구: 구매자의 가입, 주문, 모의 결제창, 관리자의 주문 조회.
 *
 * 테스트마다 주문을 새로 만들고 관리자는 그 주문 번호로 찾으므로 서로의 데이터를 사용하지 않는다. 다음 주문에 한 번 적용되는 상점의
 * "주문 처리 예약"은 다른 테스트의 주문에 적용될 수 있어 사용하지 않고, 결제마다 모의 결제창에서 결과를 선택한다.
 */

export interface Buyer {
  page: Page;
  email: string;
  nickname: string;
}

/** 모의 결제창의 선택지(화면의 이름) */
export const SCENARIO = {
  approve: '승인',
  declined: '거절: 잔액 부족',
  cancelled: '구매자가 취소하고 돌아감',
  mismatch: '승인: 승인된 금액이 주문과 다름',
  duplicated: '승인: 결제 통지가 세 번 도착함',
  noticeFirst: '승인: 결제 통지가 구매자보다 먼저 도착함',
  responseLost: '승인되었지만 응답이 유실됨',
  siteFailure: '승인: 사이트의 주문 처리가 한 번 실패함',
} as const;

/**
 * 구매자를 여는 도구. 이름마다 회원 하나이며 처음에 가입하고 다음부터 로그인한다(가입을 테스트마다 반복하지 않는다). 그래서 테스트는 회원의 주문 전체가
 * 아니라 그 테스트의 주문만 확인한다. 한 회원은 1분에 결제를 5번까지만 시작할 수 있으므로 결제가 많은 테스트는 이름을 나눈다. 구매자의 브라우저도 화면의
 * 문제(CSP 위반, 오류, 5xx)를 감시하고 끝나면 닫는다.
 */
export const test = base.extend<{ openBuyer: (label: string) => Promise<Buyer> }>({
  openBuyer: async ({ browser, browserName, baseURL }, provide, info) => {
    const opened: { page: Page; problems: Problems }[] = [];
    await provide(async (label) => {
      const file = path.join(
        process.env['KASL_E2E_STATE_DIR'] ?? '',
        'auth',
        `buyer-${info.project.name}-${label}.json`,
      );
      let account: Pick<Buyer, 'email' | 'nickname'>;
      let page: Page;
      if (existsSync(file)) {
        account = JSON.parse(readFileSync(file, 'utf8')) as typeof account;
        page = await logInAgain(browser, account.email);
      } else {
        const stamp = `${info.project.name.slice(0, 2)}${Date.now().toString(36)}`;
        account = { email: `${label}-${stamp}@example.org`, nickname: `${label}${stamp}` };
        page = await signUp(browser, account.email, account.nickname);
        writeFileSync(file, JSON.stringify(account));
      }
      opened.push({ page, problems: await watchProblems(page.context(), browserName, baseURL) });
      return { page, ...account };
    });
    for (const { page, problems } of opened) {
      await page.context().close();
      expectNoProblems(problems);
    }
  },
});

async function logInAgain(browser: Browser, email: string): Promise<Page> {
  registerLogLeakMarker(PASSWORD);
  const page = await (await browser.newContext({ locale: 'ko-KR' })).newPage();
  await page.goto('/member/login');
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(h1(page, '내 정보')).toBeVisible();
  return page;
}

export { expect };

/** 화면의 제목이 보인 뒤 axe로 검사한다 */
export async function inspected(page: Page, title: string | RegExp): Promise<void> {
  await expect(h1(page, title)).toBeVisible();
  await expectNoViolations(page);
}

export interface OrderInput {
  product: string;
  engraving?: string;
  companions?: string[];
}

/**
 * 회원의 주문 API로 주문을 만들고 주문 확인 화면을 연다. 주문서 화면의 입력은 `order-withdrawal.spec.ts`가 확인하므로 결제한 뒤의 흐름을 보는
 * 테스트는 주문서를 다시 작성하지 않는다.
 *
 * @returns 주문 번호
 */
export async function placeOrder(
  page: Page,
  { product, engraving, companions = [] }: OrderInput,
): Promise<string> {
  const shipped = /mug$/.test(product);
  const response = await page.request.post('/api/member/shop/orders', {
    data: {
      product,
      quantity: 1,
      engraving: engraving ?? null,
      recipient: shipped
        ? { name: '홍길동', phone: '010-0000-0000', address: '데모시 중앙로 1' }
        : null,
      companions,
    },
    headers: { 'X-XSRF-TOKEN': await csrf(page) },
  });
  expect(response.status(), await response.text()).toBe(201);
  const { confirmationPath } = (await response.json()) as { confirmationPath: string };
  await page.goto(confirmationPath);
  await expect(h1(page, '주문 확인')).toBeVisible();
  return orderNumberIn(page);
}

/** 지금 주소(`/orders/<주문 번호>/…`)의 주문 번호 */
export function orderNumberIn(page: Page): string {
  const found = /\/orders\/([^/?#]+)/.exec(page.url())?.[1];
  if (found === undefined) throw new Error(`주문 화면이 아닙니다: ${page.url()}`);
  return found;
}

export async function agreeAll(page: Page): Promise<void> {
  await expect(h1(page, '주문 확인')).toBeVisible();
  for (const box of await main(page).getByRole('checkbox').all()) await box.check();
}

export const payButton = (page: Page) => main(page).getByRole('button', { name: /원 결제$/ });

/** 주문 확인 화면에서 확인란을 모두 선택하고 결제창(정기 결제는 등록 창)으로 이동해 결과를 선택한다 */
export async function pay(
  page: Page,
  scenario: string = SCENARIO.approve,
  nextRefund = '정상 처리',
  back = '결제 결과',
): Promise<void> {
  await agreeAll(page);
  await payButton(page).click();
  await choosePayment(page, scenario, nextRefund, back);
}

/** 모의 결제창에서 결과를 선택하고 사이트의 화면(`back`)으로 돌아온다 */
export async function choosePayment(
  page: Page,
  scenario: string,
  nextRefund = '정상 처리',
  back = '결제 결과',
): Promise<void> {
  await expect(h1(page, '모의 결제창')).toBeVisible();
  await page.getByRole('radio', { name: scenario, exact: true }).check();
  const refund = page.getByLabel('이 결제의 다음 환급 한 번의 결과');
  // 정기 결제의 등록 창에는 환급의 선택이 없다
  if ((await refund.count()) > 0) await refund.selectOption(nextRefund);
  await page.getByRole('button', { name: '선택한 결과로 진행' }).click();
  await expect(h1(page, back)).toBeVisible();
}

/** 결제 결과 화면에 이 제목이 표시될 때까지 기다린다. 화면이 5초마다 다시 조회한다 */
export async function expectResult(page: Page, title: string): Promise<void> {
  await expect(main(page).getByText(title, { exact: true })).toBeVisible({ timeout: 30_000 });
}

export async function buy(page: Page, input: OrderInput, nextRefund?: string): Promise<string> {
  const number = await placeOrder(page, input);
  await pay(page, SCENARIO.approve, nextRefund);
  await expectResult(page, '주문이 완료되었습니다');
  return number;
}

/** 관리자의 주문 목록에서 주문 번호로 찾아 상세를 연다 */
export async function openAdminOrder(admin: Page, number: string): Promise<void> {
  await admin.goto(`${ADMIN}/commerce-orders`);
  await main(admin).getByRole('searchbox', { name: '검색어' }).fill(number);
  await main(admin).getByRole('button', { name: '적용', exact: true }).click();
  await main(admin).getByRole('link', { name: number, exact: true }).click();
  await expect(h1(admin, `주문 ${number}`)).toBeVisible();
}

/** 처리를 보낸 뒤 결과를 기다린다. 재인증한 지 오래되었으면 서버가 먼저 재인증을 요구한다 */
export async function settled(admin: Page, done: Locator): Promise<void> {
  const asked = reauthDialog(admin);
  await expect(asked.or(done).first()).toBeVisible();
  if (await asked.isVisible()) await reauthenticate(admin);
  await expect(done).toBeVisible();
}

/** 처리한 뒤 구역의 상태 줄이나 이동한 화면의 알림에 표시하는 결과 */
export const outcome = (admin: Page, text: string): Locator =>
  main(admin).getByText(text, { exact: false }).first();

/** 서버가 뒤에서 처리하는 일의 결과가 화면에 표시될 때까지 화면을 다시 연다 */
export async function eventually(
  page: Page,
  check: () => Promise<void>,
  timeout = 20_000,
): Promise<void> {
  await expect(async () => {
    await page.reload();
    await check();
  }).toPass({ timeout, intervals: [250, 500, 1_000, 2_000] });
}

/** 주문 상세의 환급 내역(최근 요청 순서) */
export const refundRow = (admin: Page, text: string): Locator =>
  main(admin).getByRole('table', { name: '환급 내역' }).getByRole('row').filter({ hasText: text });

/** "내 콘텐츠"에 있는 이용 권한의 수 */
export async function libraryCount(page: Page): Promise<number> {
  await page.goto('/shop-library');
  const empty = main(page).getByText('열람할 수 있는 콘텐츠가 없습니다.');
  const list = main(page).locator('[data-site-shop-library]');
  await expect(empty.or(list)).toBeVisible();
  return list.getByRole('listitem').count();
}

/** 마음이 바뀌었다는 이유로 주문한 상품 모두의 청약철회를 신청한다 */
export async function requestWithdrawal(page: Page, number: string): Promise<void> {
  await page.goto(`/orders/${number}/withdrawal`);
  await main(page).getByRole('radio', { name: '마음이 바뀌었습니다' }).check();
  await main(page).getByRole('button', { name: '청약철회 신청', exact: true }).click();
  await expect(
    main(page).getByRole('heading', { name: '청약철회 신청을 접수했습니다' }),
  ).toBeVisible();
}

/** 관리자가 그 주문의 청약철회를 수락하거나 거절하는 화면을 연다 */
export async function openWithdrawalProcess(admin: Page, number: string): Promise<void> {
  await openAdminOrder(admin, number);
  await main(admin)
    .getByRole('region', { name: '청약철회 내역' })
    .getByRole('link')
    .first()
    .click();
  await main(admin).getByRole('link', { name: '청약철회 처리', exact: true }).click();
  await expect(h1(admin, '청약철회 처리')).toBeVisible();
}

/** 그 주문을 알리는 이메일의 제목. 한 회원이 여러 주문을 하므로 주문 번호까지 확인한다 */
export const orderMail = (subject: string, number: string): RegExp =>
  new RegExp(`${subject}\\(주문 번호 ${number}\\)`);

/** 처리하기 전까지 받은 이메일을 세고, 처리한 뒤에 한 통이 더 오기를 기다리는 함수를 준다. 제목에 주문 번호가 없는 이메일에 사용한다 */
export async function nextMail(email: string, subject: RegExp): Promise<() => Promise<void>> {
  const before = await mailCount(email, subject);
  return async () => {
    await expect
      .poll(() => mailCount(email, subject), { timeout: OUTBOX_WAIT, intervals: [500, 1_000] })
      .toBe(before + 1);
  };
}
