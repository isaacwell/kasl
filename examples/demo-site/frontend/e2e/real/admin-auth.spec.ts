import type { Page } from '@playwright/test';
import {
  ADMIN,
  ADMIN_USERNAME,
  actionStatus,
  expect,
  h1,
  loginAsAdmin,
  openTab,
  nav,
  reauthDialog,
  seedAdminPasskey,
  test,
} from './helpers.ts';

/*
 * 관리자 인증: 실제 서버의 WebAuthn 검증, 세션 쿠키, CSRF 토큰 교체, 재인증을 브라우저로 통과한다.
 * 첫 설정(링크 → 패스키 등록)은 `first-admin.setup.ts`가 한다.
 */

const liveRegion = (page: Page) => page.locator('[data-kasl-live] [role="status"]');

test('로그인 → 내 계정 → 재인증 → 로그아웃 → 다시 로그인', async ({ page, signedIn }) => {
  // 로그인하지 않고 들어오면 로그인 화면으로 가고, 로그인하면 가려던 화면으로 돌아온다
  await page.goto(`${ADMIN}/account`);
  await expect(h1(page, '관리자 로그인')).toBeVisible();

  await seedAdminPasskey(page, signedIn);
  await page.reload();
  await page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(page, '내 계정')).toBeVisible();
  await expect(page.getByRole('main')).toContainText(ADMIN_USERNAME);

  // 최고관리자는 등록된 모든 메뉴를 본다(견본 기능, 게시판, 회원). 지금 화면의 묶음이 아니면 접혀 있다
  for (const name of ['행사 안내', '사업 분야', '인사말', '게시판', '회원 관리']) {
    await expect(
      nav(page).getByRole('link', { name, exact: true, includeHidden: true }),
    ).toHaveCount(1);
  }

  // 패스키 이름 변경: 재인증이 필요한 요청이라 재인증 창이 뜨고, 인증하면 원래 요청이 다시 간다
  await openTab(page, '로그인 수단');
  const passkeys = page.getByRole('region', { name: '패스키' });
  await expect(passkeys.getByRole('listitem')).toHaveCount(1);
  await expect(passkeys.getByRole('listitem').first()).toContainText('현재 기기');
  await passkeys.getByRole('button', { name: /이름 변경$/ }).click();
  const rename = page.getByRole('dialog', { name: '이름 변경' });
  const newName = `E2E 인증기 ${test.info().project.name}`;
  await rename.getByLabel('패스키 이름').fill(newName);
  await rename.getByRole('button', { name: '이름 변경' }).click();
  await expect(reauthDialog(page).getByRole('button', { name: '패스키로 인증' })).toBeFocused();
  await page.keyboard.press('Enter');
  await expect(reauthDialog(page)).toBeHidden();
  await expect(passkeys.getByRole('heading', { name: new RegExp(newName) })).toBeVisible();
  // 목록이 먼저 바뀌고, 결과 줄이 나올 때 창이 그 자리로 움직인다. 그 뒤에 탭을 누른다
  await expect(actionStatus(page, `패스키 이름을 변경했습니다: ${newName}`)).toBeVisible();

  // 로그인 기록에 방금 로그인이 남는다
  await openTab(page, '로그인 기록');
  await expect(page.getByRole('region', { name: '로그인 기록' })).toContainText('성공');

  // 로그아웃
  await page.getByRole('button', { name: '로그아웃', exact: true }).click();
  await expect(h1(page, '관리자 로그인')).toBeVisible();
  await expect(page.getByText('로그아웃했습니다.')).toBeVisible();
  // 세션이 끝났다: 관리자 API는 401이다
  expect((await page.request.get('/api/admin/auth/me')).status()).toBe(401);

  // 로그아웃 뒤 다시 로그인: 낡은 CSRF 토큰은 화면이 새로 받아 다시 보낸다
  await page.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(page, '대시보드')).toBeVisible();
});

test('등록되지 않은 패스키(회원용이거나 기기에 남은 예전 패스키)면 그 안내와 지우는 법을 보인다', async ({
  page,
  context,
}) => {
  await context.credentials.create('localhost');
  await context.credentials.install();
  await page.goto(`${ADMIN}/login`);
  await page.getByRole('button', { name: '패스키로 로그인' }).click();

  await expect(page.getByRole('main').getByRole('alert')).toContainText('로그인하지 못했습니다.');
  const help = page.getByRole('region', { name: '이 화면에 등록되지 않은 패스키입니다' });
  // 데모 사이트에는 회원 모듈이 있어 회원용 패스키를 고른 것인지 묻는다
  await expect(help).toContainText('회원용 패스키를 선택하셨다면');
  await help.getByText('삭제하는 법 보기').click();
  await expect(help.getByRole('listitem')).toHaveCount(5);
  await expect(h1(page, '관리자 로그인')).toBeVisible();
});

test('세션 만료 예고: 입력 없이 13분이면 알리고 14분이면 경고한다. 계속 작업이 서버의 세션을 잇는다', async ({
  page,
  signedIn,
}) => {
  await page.clock.install();
  await loginAsAdmin(page, signedIn);

  await page.clock.fastForward('13:01');
  await expect(liveRegion(page)).toHaveText('입력이 없어 2분 뒤 자동으로 로그아웃됩니다.');

  await page.clock.fastForward('01:00');
  const warning = page.getByRole('alertdialog', { name: '곧 로그아웃됩니다' });
  await expect(warning.getByRole('button', { name: '계속 작업' })).toBeFocused();
  const keepalive = page.waitForResponse(
    (response) => response.url().endsWith('/api/admin/auth/keepalive') && response.ok(),
  );
  await page.keyboard.press('Enter');
  await keepalive;
  await expect(warning).toBeHidden();
  await expect(liveRegion(page)).toHaveText('로그인 시간을 연장했습니다.');
});

test('없는 관리자 주소는 관리자 404 화면이고, 관리자 API는 로그인 없이 401이다', async ({
  page,
  signedIn,
}) => {
  expect((await page.request.get('/api/admin/accounts')).status()).toBe(401);
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/no-such-screen`);
  await expect(h1(page, '페이지를 찾을 수 없습니다')).toBeVisible();
});
