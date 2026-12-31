import type { Browser, Page } from '@playwright/test';
import {
  ADMIN,
  actionStatus,
  expect,
  h1,
  loginAsAdmin,
  menuLink,
  notices,
  reauthenticate,
  test,
} from '../helpers.ts';
import { chooseOption } from '../../select-helpers.ts';

/*
 * IP 접근 제어를 방문자 IP를 바꿔 가며 본다 (셋째 구성). 서버는 이 PC에서 온 연결을 앞단 서버로 믿고 전달 헤더의 IP로 판정한다.
 * 국내 IP 목록은 실행 명령이 만든 것이다(`E2eReal.KR_IP_RANGES`): 문서용 대역(RFC 5737) 203.0.113.0/24는 국내, 목록에 없는
 * 198.51.100.0/24는 국외다. "국내만"은 처음부터 켜져 있다(목록이 있으면 바로 막는다). 끝날 때 켜 두고 규칙은 모두 거둔다.
 */

const CLIENT_IP_HEADER = 'CF-Connecting-IP';
const OWNER_IP = '203.0.113.10';
/** 자기 IP가 막히는 변경을 거부하는 글 */
const SELF_LOCK = /지금 접속한 IP\(.*저장하지 않았습니다\./;
const from = (ip: string) => ({ [CLIENT_IP_HEADER]: ip });

// 최고관리자는 국내에서 접속한다
test.use({ extraHTTPHeaders: from(OWNER_IP) });

const state = (page: Page) => page.getByRole('region', { name: '현재 상태' });
/** [규칙 추가]로 연 대화상자 */
const add = (page: Page) => page.getByRole('dialog', { name: '규칙 추가' });
const openAdd = (page: Page) =>
  page.getByRole('main').getByRole('button', { name: '규칙 추가' }).click();
const ruleRow = (page: Page, range: string) =>
  page
    .getByRole('table', { name: /IP 규칙/ })
    .getByRole('row')
    .filter({ hasText: range });

async function openRules(page: Page): Promise<void> {
  await (await menuLink(page, 'IP 접근 제어')).click();
  await reauthenticate(page);
  await expect(h1(page, 'IP 접근 제어')).toBeVisible();
}

/** "국내만"을 사유와 함께 켜거나 끈다 */
async function toggleDomestic(
  page: Page,
  action: '국내 IP만 허용' | '국내 IP만 허용 해제',
): Promise<void> {
  await state(page).getByRole('button', { name: action, exact: true }).click();
  const dialog = page.getByRole('dialog', { name: action, exact: true });
  await dialog.getByLabel('사유').fill('E2E: 국외 접속 막기 확인');
  await dialog.getByRole('button', { name: action, exact: true }).click();
}

async function removeRule(page: Page, range: string): Promise<void> {
  await ruleRow(page, range).getByRole('button').click();
  await page.getByRole('menuitem', { name: '규칙 삭제' }).click();
  const dialog = page.getByRole('dialog', { name: '규칙 삭제' });
  await dialog.getByLabel('사유').fill('E2E: 정리');
  await dialog.getByRole('button', { name: '규칙 삭제' }).click();
  await expect(ruleRow(page, range)).toHaveCount(0);
}

/** 그 IP에서 본 상태 코드: 관리자 화면, 관리자 API, 공개 화면 */
async function seenFrom(browser: Browser, ip: string) {
  const context = await browser.newContext({ locale: 'ko-KR', extraHTTPHeaders: from(ip) });
  const status = async (path: string) => (await context.request.get(path)).status();
  const seen = {
    admin: await status(`${ADMIN}/login`),
    api: await status('/api/admin/auth/me'),
    site: await status('/about'),
  };
  await context.close();
  return seen;
}

/** 관리자 영역이 열려 있다: 로그인 화면이 나오고 API는 로그인하라고 한다(401) */
const OPEN = { admin: 200, api: 401, site: 200 };
/** 관리자 영역만 막혔다: 주소가 있다는 것도 알리지 않는다(404) */
const ADMIN_HIDDEN = { admin: 404, api: 404, site: 200 };

test('관리자 접속은 국내 IP만: 켜져 있으면 국외에서는 관리자 주소가 없는 주소처럼 보이고, 예외로 허용한 IP만 들어온다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const abroad = '198.51.100.7';
  await loginAsAdmin(page, signedIn);
  await openRules(page);
  await expect(state(page)).toContainText(OWNER_IP);
  await expect(state(page)).toContainText('IPv4 대역 2개');
  // 켜진 상태에서 시작한다. 앞선 실행이 도중에 멈춰 꺼 둔 채면 다시 켠다
  const turnOn = state(page).getByRole('button', { name: '국내 IP만 허용', exact: true });
  await expect(
    turnOn.or(state(page).getByRole('button', { name: '국내 IP만 허용 해제' })),
  ).toBeVisible();
  if (await turnOn.isVisible()) await toggleDomestic(page, '국내 IP만 허용');
  await expect(state(page).getByText('사용', { exact: true })).toBeVisible();
  expect(await seenFrom(browser, abroad)).toEqual(ADMIN_HIDDEN);

  await toggleDomestic(page, '국내 IP만 허용 해제');
  await expect(notices(page)).toContainText('"관리자 접속은 국내 IP만"을 비활성화했습니다.');
  await expect(state(page).getByText('사용하지 않음', { exact: true })).toBeVisible();
  expect(await seenFrom(browser, abroad)).toEqual(OPEN);

  // 국외에서 접속한 관리자는 다시 켤 수 없다: 켜는 순간 자기가 잠긴다
  await page.setExtraHTTPHeaders(from(abroad));
  await toggleDomestic(page, '국내 IP만 허용');
  await expect(page.getByText(SELF_LOCK).first()).toBeVisible();
  await page.setExtraHTTPHeaders(from(OWNER_IP));
  await page.reload();
  await expect(state(page).getByText('사용하지 않음', { exact: true })).toBeVisible();
  expect(await seenFrom(browser, abroad)).toEqual(OPEN);

  await toggleDomestic(page, '국내 IP만 허용');
  await expect(notices(page)).toContainText('"관리자 접속은 국내 IP만"을 활성화했습니다.');
  await expect(state(page).getByText('사용', { exact: true })).toBeVisible();
  expect(await seenFrom(browser, abroad)).toEqual(ADMIN_HIDDEN);
  expect(await seenFrom(browser, '203.0.113.200')).toEqual(OPEN);
  // 이미 로그인한 브라우저도 국외로 나가면 막히고, 돌아오면 이어서 쓴다
  await page.setExtraHTTPHeaders(from(abroad));
  expect((await page.request.get('/api/admin/auth/me', { headers: from(abroad) })).status()).toBe(
    404,
  );
  expect((await page.goto(`${ADMIN}/`))?.status()).toBe(404);
  await page.setExtraHTTPHeaders(from(OWNER_IP));
  await page.goto(`${ADMIN}/access-rules`);
  await expect(h1(page, 'IP 접근 제어')).toBeVisible();

  // 출장 간 관리자의 IP 하나만 기한을 두고 연다
  await openAdd(page);
  await chooseOption(add(page).getByRole('combobox', { name: '종류' }), { label: '예외 허용' });
  await add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' }).fill(abroad);
  // 만료일은 지금부터 이틀 뒤(한국 날짜): 자정을 넘겨도 만료되지 않는다
  await add(page)
    .getByLabel('만료일')
    .fill(new Date(Date.now() + 9 * 3_600_000 + 2 * 86_400_000).toISOString().slice(0, 10));
  await add(page).getByRole('textbox', { name: '사유 (필수)' }).fill('E2E: 출장');
  await add(page).getByRole('button', { name: '규칙 추가' }).click();
  await expect(actionStatus(page, `예외 허용 규칙 ${abroad}`)).toBeVisible();
  expect(await seenFrom(browser, abroad)).toEqual(OPEN);
  expect(await seenFrom(browser, '198.51.100.8')).toEqual(ADMIN_HIDDEN);

  await removeRule(page, abroad);
  expect(await seenFrom(browser, abroad)).toEqual(ADMIN_HIDDEN);
});

test('IP 차단 규칙: 막은 IP만 거부되고 자기 IP가 든 대역은 막을 수 없으며, 지우면 다시 열린다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const site = '203.0.113.77';
  const admin = '203.0.113.78';
  const block = async (range: string, scope: 'ADMIN' | 'SITE') => {
    await openAdd(page);
    await chooseOption(add(page).getByRole('combobox', { name: '적용 범위' }), scope);
    await add(page).getByRole('textbox', { name: 'IP 주소나 대역 (필수)' }).fill(range);
    await add(page).getByRole('textbox', { name: '사유 (필수)' }).fill('E2E: 반복 공격 차단');
    await add(page).getByRole('button', { name: '규칙 추가' }).click();
  };
  await loginAsAdmin(page, signedIn);
  await openRules(page);

  // 자기 IP가 든 대역은 저장하지 않는다
  await block('203.0.113.0/24', 'ADMIN');
  await expect(add(page).getByText(SELF_LOCK)).toBeVisible();
  await add(page).getByRole('button', { name: '취소' }).click();
  await add(page).getByRole('button', { name: '저장하지 않고 닫기' }).click();
  await expect(ruleRow(page, '203.0.113.0/24')).toHaveCount(0);

  await block(site, 'SITE');
  await expect(actionStatus(page, `차단 규칙 ${site}`)).toBeVisible();
  await block(admin, 'ADMIN');
  await expect(actionStatus(page, `차단 규칙 ${admin}`)).toBeVisible();
  expect(await seenFrom(browser, admin)).toEqual(ADMIN_HIDDEN);
  expect(await seenFrom(browser, site)).toMatchObject({ site: 403 });
  expect(await seenFrom(browser, '203.0.113.79')).toEqual(OPEN);
  // 최고관리자는 잠기지 않는다
  await page.reload();
  await expect(ruleRow(page, site)).toContainText('사이트 전체');
  await expect(ruleRow(page, admin)).toContainText('관리자 화면');

  // 막힌 방문자의 화면: 막혔다는 안내뿐이다
  const context = await browser.newContext({ locale: 'ko-KR', extraHTTPHeaders: from(site) });
  const visitor = await context.newPage();
  expect((await visitor.goto('/'))?.status()).toBe(403);
  await expect(visitor.locator('body')).toContainText(/접속|차단/);
  await expect(visitor.locator('body')).not.toContainText(site);

  await removeRule(page, site);
  await removeRule(page, admin);
  expect((await visitor.goto('/'))?.status()).toBe(200);
  await expect(visitor.getByRole('banner')).toBeVisible();
  expect(await seenFrom(browser, admin)).toEqual(OPEN);
  await context.close();
});
