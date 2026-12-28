import { expectNoViolationsInThemes } from '@isaacwell/kasl/testing/axe';
import {
  adminPath,
  expect,
  h1,
  loginAsAdmin,
  menuLink,
  test,
} from '@isaacwell/kasl/testing/e2e-real';

/*
 * 사이트 템플릿의 실제 서버 E2E: 첫 화면, 관리자 로그인, 기능 하나(팝업존 공지), 화면의 axe 접근성 검사. 사이트에 기능을 더하면
 * 그 흐름을 이 폴더에 더하고 화면의 주소를 아래 목록에 더한다. 모든 테스트는 CSP 위반·잡히지 않은 예외·5xx 응답이 없어야 끝난다.
 */

test('첫 화면이 프리렌더한 HTML로 열리고 소개 페이지로 이어진다', async ({ page }) => {
  const response = await page.goto('/');
  expect(response?.status()).toBe(200);
  await expect(page.locator('html')).toHaveAttribute('lang', 'ko');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();

  await page.goto('/about');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
});

test('관리자가 패스키로 로그인한다', async ({ page, signedIn }) => {
  await loginAsAdmin(page, signedIn);
  await expect(page).toHaveURL(new RegExp(`${adminPath()}/?$`));
});

test('관리자가 메뉴에서 팝업존 화면을 연다', async ({ page, signedIn }) => {
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '팝업존', { exact: true })).click();
  await expect(h1(page, '팝업존')).toBeVisible();
  await expect(page.getByRole('main').getByRole('alert')).toHaveCount(0);
});

/*
 * 첫 화면을 직접 만들면서 팝업존 자리(`PopupZoneSlot`)를 빠뜨리면 이 테스트가 실패한다: 관리자가 등록한 공지를 아무도 보지
 * 못한다.
 */
test('팝업존 공지를 등록하면 첫 화면에 보이고, 휴지통으로 옮기면 사라진다', async ({
  page,
  signedIn,
}) => {
  const title = `팝업존 공지 ${Date.now().toString(36)}`;
  const main = page.getByRole('main');
  const zone = main.getByRole('region', { name: '알림' });
  /** 서버가 처음 낸 첫 화면의 HTML(스크립트가 돌기 전) */
  const firstHtml = async () => (await page.request.get('/')).text();

  // 공지가 없으면 빈 구역이 없다
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
  await expect(zone).toHaveCount(0);

  await loginAsAdmin(page, signedIn);
  await page.goto(`${adminPath()}/popup-zone/new`);
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await page.getByRole('textbox', { name: /^내용/ }).fill('첫 화면에 보일 공지입니다.');
  await page.getByRole('textbox', { name: /^시작 날짜/ }).fill('2026-01-05');
  await page.getByRole('textbox', { name: /^시작 시각/ }).fill('09:00');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '팝업존')).toBeVisible();
  await expect(main.getByRole('listitem').filter({ hasText: title })).toBeVisible();

  // 첫 HTML에 공지가 실려 오고 화면에 보인다
  expect(await firstHtml()).toContain(title);
  await page.goto('/');
  await expect(zone.getByText(title).first()).toBeVisible();
  await expectNoViolationsInThemes(page);

  await page.goto(`${adminPath()}/popup-zone`);
  await page.getByRole('button', { name: `${title} 휴지통으로` }).click();
  await page.getByRole('alertdialog').getByRole('button', { name: '휴지통으로 옮기기' }).click();
  await expect(main.getByRole('listitem').filter({ hasText: title })).toHaveCount(0);
  expect(await firstHtml()).not.toContain(title);
});

/*
 * axe 접근성 검사: 위반이 하나도 없어야 한다. 어두운 테마가 있는 화면은 두 테마를 모두 본다(관리자 화면은 언제나 있다).
 * 화면을 더하면 주소를 한 줄 더한다. 데이터를 만들거나 무엇을 열어야 보이는 화면은 그 기능의 spec에서
 * `await expectNoViolationsInThemes(page);`를 부른다.
 */
const PUBLIC_PAGES = ['/', '/about'];

/** 관리자 주소 뒤의 경로와 그 화면의 큰 제목(`<h1>`) */
const ADMIN_PAGES = [
  { path: '', title: '대시보드' },
  { path: '/popup-zone', title: '팝업존' },
  { path: '/popup-zone/new', title: '새 공지' },
  { path: '/site-settings', title: '사이트 설정' },
];

for (const path of PUBLIC_PAGES) {
  test(`공개 화면 ${path}에 axe 위반이 없다`, async ({ page }) => {
    const response = await page.goto(path);
    expect(response?.status()).toBe(200);
    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();
    await expectNoViolationsInThemes(page);
  });
}

for (const { path, title } of ADMIN_PAGES) {
  test(`관리자 화면 "${title}"에 axe 위반이 없다`, async ({ page, signedIn }) => {
    await loginAsAdmin(page, signedIn);
    await page.goto(`${adminPath()}${path}`);
    // 없는 주소도 화면은 열리므로(404 안내) 제목으로 그 화면인지 본다
    await expect(h1(page, title)).toBeVisible();
    await expectNoViolationsInThemes(page);
  });
}
