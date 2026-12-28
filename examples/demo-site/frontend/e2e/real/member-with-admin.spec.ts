import { expect, h1, loginAsAdmin, main, test } from './helpers.ts';
import { PASSWORD, memberLogin, memberName, signUp } from './member-helpers.ts';

/*
 * 한 브라우저에 관리자와 회원으로 함께 로그인한 사람(사이트를 운영하면서 회원 화면도 보는 관리자).
 * 회원으로만 로그아웃하면 관리자 로그인이 남아 있어도 회원만 보는 화면은 로그인하지 않은 방문자와 똑같이 로그인으로 안내한다.
 */

test('관리자로 로그인한 채 회원으로 로그아웃하면 동호회 게시판이 오류 대신 로그인 화면으로 안내하고, 로그인하면 돌아온다', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const { email, nickname } = memberName('both', stamp);
  const joined = await signUp(browser, email, nickname);
  await joined.context().close();

  await loginAsAdmin(page, signedIn);
  await memberLogin(page, email);
  await expect(h1(page, '내 정보')).toBeVisible();
  const board = page.getByRole('navigation').getByRole('link', { name: '동호회 게시판' }).first();
  await board.click();
  await expect(h1(page, '동호회 게시판')).toBeVisible();

  await page.goto('/member/me');
  await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
  await expect(page).toHaveURL(/\/$/);
  // 관리자 로그인은 그대로다
  expect((await page.request.get('/api/admin/auth/me')).status()).toBe(200);

  await board.click();
  await expect(h1(page, '로그인')).toBeVisible();
  await expect(page).toHaveURL(/\/member\/login\?next=%2Fmember-posts$/);

  // 안내받은 로그인 화면에서 그대로 로그인하면 보려던 게시판으로 돌아온다
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await main(page).getByRole('button', { name: '로그인', exact: true }).click();
  await expect(h1(page, '동호회 게시판')).toBeVisible();
});
