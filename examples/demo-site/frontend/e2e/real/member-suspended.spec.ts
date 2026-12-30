import {
  ADMIN,
  OUTBOX_WAIT,
  actionStatus,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  openTab,
  main,
  menuLink,
  reauthenticate,
  test,
} from './helpers.ts';
import { memberLink, memberLogin, memberName, signUp } from './member-helpers.ts';

/*
 * 이용이 정지된 회원의 탈퇴와 삭제를 실제 서버로 본다: 회원이 글과 댓글을 쓴다 → 관리자가 정지한다 → 메일이 길을 알린다 →
 * 회원이 로그인 화면에서 본인 확인을 마치고 댓글을 지운다 → 글까지 모두 삭제하고 탈퇴한다 → 계정과 글이 없다.
 */

test('정지된 회원이 로그인 화면에서 댓글을 지우고 글과 함께 탈퇴한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const { email, nickname } = memberName('halted', stamp);
  const title = `정지 전 글 ${stamp}`;
  const comment = `정지 전 댓글 ${stamp}`;

  const member = await signUp(browser, email, nickname);
  await member.goto('/member-posts/new');
  await expect(h1(member, '글 쓰기')).toBeVisible();
  const write = main(member);
  await write.getByLabel(/^제목( \(필수\))?$/).fill(title);
  await write
    .getByRole('textbox', { name: '내용', exact: true })
    .fill('정지되기 전에 쓴 글입니다.');
  await write.getByRole('button', { name: '글 등록' }).click();
  await expect(h1(member, title)).toBeVisible();
  const form = member.locator('form[data-kasl-comment-form="new"]');
  await form.getByRole('textbox', { name: /^댓글 \(/ }).fill(comment);
  await form.getByRole('button', { name: '등록' }).click();
  await expect(member.locator('[data-kasl-comments]')).toContainText(comment);

  // 관리자: 이용을 정지한다
  await loginAsAdmin(page, signedIn);
  await (await menuLink(page, '회원 관리')).click();
  await main(page).getByRole('link', { name: nickname }).click();
  await reauthenticate(page);
  await expect(h1(page, `회원: ${nickname}`)).toBeVisible();
  await openTab(page, '회원 조치');
  await main(page).getByRole('button', { name: '이용 정지' }).click();
  const suspend = page.getByRole('dialog', { name: '이용 정지' });
  await suspend.getByRole('textbox', { name: /^사유/ }).fill('E2E: 이용 수칙 위반');
  await suspend
    .getByRole('textbox', { name: /^회원에게 알릴 사유/ })
    .fill('E2E: 이용약관을 어겼습니다.');
  await suspend.getByRole('button', { name: '이용 정지' }).click();
  await expect(actionStatus(page, `${nickname} 님의 이용을 정지했습니다.`)).toBeInViewport();
  const mail = await latestMail(email, /회원 이용이 정지되었습니다/, OUTBOX_WAIT);
  expect(mail.text).toContain('탈퇴');

  // 회원: 로그인은 되지 않지만 본인 확인을 마친 화면이 열린다
  await memberLogin(member, email);
  await main(member).getByRole('button', { name: '내가 작성한 글·댓글 삭제, 회원 탈퇴' }).click();
  await expect(h1(member, '이용이 정지된 계정')).toBeFocused();
  expect((await member.request.get('/api/member/me')).status()).toBe(401);
  await expect(main(member)).toContainText(title);
  await main(member)
    .getByRole('button', { name: `${comment} 삭제` })
    .click();
  await member.getByRole('alertdialog').getByRole('button', { name: '삭제' }).click();
  await expect(main(member)).toContainText('삭제했습니다.');
  await expect(main(member)).not.toContainText(comment);

  await main(member)
    .getByRole('radio', { name: /^모두 삭제/ })
    .check();
  await main(member).getByRole('button', { name: '탈퇴하기' }).click();
  await member.getByRole('alertdialog').getByRole('button', { name: '탈퇴하기' }).click();
  await expect(member.locator('[data-kasl-navigation-notice]')).toContainText(
    '탈퇴 처리가 끝났습니다.',
  );
  await expect(memberLink(member)).toHaveText('로그인');

  // 계정이 없어졌다: 관리자 목록에서 찾을 수 없고 같은 로그인도 되지 않는다
  await page.goto(`${ADMIN}/members`);
  await expect(h1(page, '회원 관리')).toBeVisible();
  await expect(main(page).getByRole('link', { name: nickname })).toHaveCount(0);
  await memberLogin(member, email);
  await expect(
    main(member).getByRole('alert').filter({ hasText: '로그인하지 못했습니다' }),
  ).toBeVisible();
  await member.context().close();
});
