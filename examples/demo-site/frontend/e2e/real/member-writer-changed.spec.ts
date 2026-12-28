import { expect, h1, main, test } from './helpers.ts';
import { memberLink, memberLogin, memberName, signUp } from './member-helpers.ts';

/*
 * 글을 쓰는 동안 다른 탭에서 다른 회원이 로그인한 경우를 실제 서버로 본다. 두 탭은 로그인 쿠키를 함께 쓰므로, 막지 않으면 앞 회원의 글이
 * 뒤 회원의 이름으로 올라간다.
 */

test('글을 쓰는 동안 다른 탭에서 다른 회원이 로그인하면 저장하지 않고 이유를 알리며, 처음 회원으로 다시 로그인하면 저장된다', async ({
  browser,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const first = memberName('tabone', stamp);
  const second = memberName('tabtwo', stamp);
  const other = await signUp(browser, second.email, second.nickname);
  await other.context().close();
  const writing = await signUp(browser, first.email, first.nickname);
  const title = `두 탭의 글 ${first.nickname}`;
  const text = '처음 회원이 쓴 본문입니다.';

  await writing.goto('/member-posts/new');
  await expect(h1(writing, '글 쓰기')).toBeVisible();
  const form = main(writing);
  await form.getByLabel(/^제목( \(필수\))?$/).fill(title);
  const body = form.getByRole('textbox', { name: '내용', exact: true });
  await body.fill(text);

  const secondTab = await writing.context().newPage();
  const loginInSecondTab = async (email: string) => {
    await secondTab.goto('/member/me');
    await main(secondTab).getByRole('button', { name: '로그아웃', exact: true }).click();
    await expect(memberLink(secondTab)).toHaveText('로그인');
    await memberLogin(secondTab, email);
    await expect(h1(secondTab, '내 정보')).toBeVisible();
  };
  await loginInSecondTab(second.email);

  const submit = form.getByRole('button', { name: '글 등록' });
  await submit.click();
  await expect(
    form.getByRole('alert').filter({ hasText: '쓰기 시작한 회원과 지금 로그인한 회원이 달라' }),
  ).toContainText('작성한 내용은 이 화면에 남아 있습니다.');
  await expect(form.getByLabel(/^제목( \(필수\))?$/)).toHaveValue(title);
  await expect(body).toContainText(text);
  await secondTab.goto('/member-posts?mine=1');
  await expect(main(secondTab)).toContainText('내가 쓴 글이 없습니다.');

  // 안내대로 다른 탭에서 처음 회원으로 다시 로그인하면 쓰던 화면에서 그대로 저장된다
  await loginInSecondTab(first.email);
  await submit.click();
  await expect(h1(writing, title)).toBeVisible();
  await expect(main(writing)).toContainText(first.nickname);
  await writing.context().close();
});
