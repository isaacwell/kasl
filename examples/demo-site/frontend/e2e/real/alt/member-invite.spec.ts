import {
  actionStatus,
  expect,
  h1,
  latestMail,
  linkIn,
  loginAsAdmin,
  main,
  reauthenticate,
  test,
  menuLink,
} from '../helpers.ts';
import { PASSWORD, agreeTerms, memberLogin, memberName, result } from '../member-helpers.ts';

/*
 * 초대 가입 (가입 방식 invite): 둘째 구성(`./kasl-repo test e2e demo`, `kasl.member.signup-mode=invite`)에서 본다.
 * 관리자가 초대하면 초대 이메일의 링크로만 가입할 수 있고, 가입하면 이메일 확인 없이 바로 로그인한다.
 */

test('초대 가입: 누구나 가입은 막혀 있고, 관리자가 보낸 초대 이메일의 링크로 가입해 로그인한다', async ({
  page,
  browser,
  signedIn,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const { email, nickname } = memberName('invited', stamp);

  // 초대 없이 가입 화면을 열면 가입을 받지 않는다고 알린다
  const context = await browser.newContext({ locale: 'ko-KR' });
  const guest = await context.newPage();
  await guest.goto('/member/signup');
  await expect(h1(guest, '회원 가입')).toBeVisible();
  await expect(main(guest).getByRole('button', { name: '인증 코드 받기' })).toHaveCount(0);
  // 로그인 화면과 머리글에도 회원 가입 링크가 없다
  await guest.goto('/member/login');
  await expect(h1(guest, '로그인')).toBeVisible();
  await expect(guest.locator('a[href*="/member/signup"]')).toHaveCount(0);
  const token = (await guest.request.get('/api/public/csrf-token')).headers()['x-xsrf-token'] ?? '';
  // 가입 코드를 보내지 않는다(가입 신청을 받지 않는다)
  const closed = await guest.request.post('/api/member/auth/signup/code', {
    data: { email },
    headers: { 'X-XSRF-TOKEN': token },
  });
  expect(closed.status()).toBe(403);

  // 관리자: 회원 관리의 초대에서 이메일을 보낸다
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '회원 관리')).click();
  await expect(h1(page, '회원 관리')).toBeVisible();
  await main(page).getByRole('link', { name: /초대/ }).click();
  await expect(h1(page, /초대/)).toBeVisible();
  // 같은 화면에 "이메일 언어" 선택도 있어 입력란으로 좁힌다
  await main(page).getByRole('button', { name: '초대 보내기' }).click();
  const invite = page.getByRole('dialog', { name: '초대 보내기' });
  await invite.getByRole('textbox', { name: /^이메일/ }).fill(email);
  await invite.getByRole('button', { name: '초대 이메일 보내기' }).click();
  await reauthenticate(page);
  await expect(actionStatus(page, '초대 이메일을 보냈습니다')).toBeInViewport();
  // 기다리는 초대 목록에는 이메일이 가려져 보인다
  const pending = main(page).getByRole('table').last();
  await expect(pending.getByRole('row')).not.toHaveCount(1);
  await expect(pending).not.toContainText(email);

  // 초대받은 사람: 이메일의 링크로 가입한다
  const link = linkIn(await latestMail(email, /초대/));
  expect(link).toMatch(/^\/member\/invite#/);
  await guest.goto(link);
  await expect(h1(guest, '초대 가입')).toBeVisible();
  await expect.poll(() => new URL(guest.url()).hash).toBe('');
  await expect(main(guest)).toContainText(`초대받은 이메일: ${email}`);
  await main(guest)
    .getByLabel(/^닉네임/)
    .fill(nickname);
  await main(guest)
    .getByLabel(/^비밀번호 \(/)
    .fill(PASSWORD);
  await main(guest)
    .getByLabel(/^비밀번호 확인/)
    .fill(PASSWORD);
  await agreeTerms(guest);
  await main(guest).getByRole('radio', { name: '만 14세 이상입니다' }).check();
  await main(guest).getByRole('button', { name: '가입하기' }).click();
  await expect(result(guest)).toContainText('가입했습니다');

  // 이메일 확인 없이 바로 로그인한다
  await memberLogin(guest, email);
  await expect(h1(guest, '내 정보')).toBeVisible();
  await expect(main(guest)).toContainText(`${nickname} 님의 회원 정보입니다.`);

  // 같은 초대 링크는 다시 쓸 수 없다
  const again = await browser.newContext({ locale: 'ko-KR' });
  const reused = await again.newPage();
  await reused.goto(link);
  await expect(main(reused).getByRole('alert')).toContainText('사용할 수 없는 링크입니다');
  await again.close();
  await context.close();
});
