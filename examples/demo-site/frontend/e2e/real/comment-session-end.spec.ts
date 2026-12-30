import type { Page } from '@playwright/test';
import { fillEvent } from './admin-helpers.ts';
import { EVENTS, changeAudience } from './comment-settings.ts';
import {
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  main,
  menuLink,
  publishPanel,
  statusLine,
  test,
  unique,
} from './helpers.ts';
import { PASSWORD, memberLink, memberLogin, memberName, signUp } from './member-helpers.ts';

/*
 * 회원이 댓글을 쓰는 사이 로그인이 끝난 경우를 실제 서버로 본다(회원과 비회원이 모두 쓰는 글): 다른 탭의 로그아웃, 세션 쿠키의 만료, 다른
 * 회원의 로그인. 쓴 글은 남기되 다른 회원에게는 보이지 않고 그 회원의 이름으로 등록되지도 않는다.
 * 비회원이 쓰는 사이 회원만 쓰는 글이 된 경우도 본다. 바뀐 약관에 동의해야 하는 경우는 가짜 서버의 E2E(`e2e/public/terms-reagree.spec.ts`)가
 * 본다: 불리한 약관은 30일 뒤에야 시행할 수 있다.
 */

/** 서블릿 세션과 회원 로그인의 쿠키 */
const ALL_SESSIONS = /KASL-(?:SESSION|MEMBER)$/;

async function publishEvent(page: Page, title: string): Promise<string> {
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(h1(page, '새 글')).toBeVisible();
  await page.getByRole('textbox', { name: /^제목/ }).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type('회원과 비회원이 댓글을 쓰는 글입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  const id = /\/example-posts\/(\d+)$/.exec(new URL(page.url()).pathname)?.[1];
  if (id === undefined) throw new Error(`편집 화면이 아닙니다: ${page.url()}`);
  return `/example-posts/${id}`;
}

const newForm = (page: Page) => page.locator('form[data-kasl-comment-form="new"]');
const commentBox = (page: Page) => newForm(page).getByRole('textbox', { name: /^댓글 \(/ });
const signedOut = (page: Page) => newForm(page).locator('[data-kasl-comment-signed-out]');
const articles = (page: Page) => page.locator('[data-kasl-comments] article');

async function logout(page: Page): Promise<void> {
  await page.goto('/member/me');
  await main(page).getByRole('button', { name: '로그아웃', exact: true }).click();
  await expect(memberLink(page)).toHaveText('로그인');
}

test('회원이 댓글을 쓰는 사이 로그인이 끝나면 쓴 글을 남기고 길을 알리며, 다른 회원이 로그인하면 앞 회원의 글을 지운다', async ({
  page,
  browser,
  signedIn,
}) => {
  const title = unique('로그인이 끝나는 글');
  await loginAsAdmin(page, signedIn);
  const path = await publishEvent(page, title);

  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const first = memberName('endone', stamp);
  const second = memberName('endtwo', stamp);
  const other = await signUp(browser, second.email, second.nickname);
  await other.context().close();
  const writing = await signUp(browser, first.email, first.nickname);
  const secondTab = await writing.context().newPage();

  await writing.goto(path);
  await expect(h1(writing, title)).toBeVisible();
  await expect(memberLink(writing)).toHaveText('내 정보');
  const text = '첫 회원이 쓰던 댓글입니다.';
  await commentBox(writing).fill(text);

  // 1. 다른 탭에서 로그아웃: 누르기 전에 두 가지 길을 알린다
  await logout(secondTab);
  await expect(signedOut(writing)).toContainText('비회원으로 등록하려면');
  await expect(memberLink(writing)).toHaveText('로그인');
  await expect(commentBox(writing)).toHaveValue(text);

  // 안내의 링크로 새 창에서 로그인하고 돌아오면 이어서 회원으로 등록된다
  const popup = writing.waitForEvent('popup');
  await signedOut(writing)
    .getByRole('link', { name: /^로그인/ })
    .click();
  const login = await popup;
  await expect(h1(login, '로그인')).toBeVisible();
  await login.close();
  await memberLogin(secondTab, first.email);
  await expect(h1(secondTab, '내 정보')).toBeVisible();
  await expect(signedOut(writing)).toHaveCount(0);
  await expect(commentBox(writing)).toHaveValue(text);
  await newForm(writing).getByRole('button', { name: '댓글 등록' }).click();
  await expect(articles(writing).filter({ hasText: text })).toContainText(first.nickname);

  // 2. 서버의 세션만 끝남(쿠키 만료): 등록을 누르면 알리고 머리글도 로그인하지 않은 상태가 된다
  const late = '쿠키가 끝난 뒤 등록한 댓글입니다.';
  await commentBox(writing).fill(late);
  await writing.context().clearCookies({ name: ALL_SESSIONS });
  await newForm(writing).getByRole('button', { name: '댓글 등록' }).click();
  await expect(signedOut(writing)).toContainText('새 창에서 로그인한 뒤');
  await expect(memberLink(writing)).toHaveText('로그인');
  await expect(writing.locator('[data-site-member-countdown]')).toHaveCount(0);
  await expect(commentBox(writing)).toHaveValue(late);

  // 3. 다른 회원이 로그인: 앞 회원의 글을 지우고, 그 회원의 이름으로 등록되지 않는다
  await memberLogin(secondTab, second.email);
  await expect(h1(secondTab, '내 정보')).toBeVisible();
  await expect(writing.locator('[data-kasl-comments]')).toContainText(
    '앞서 로그인한 회원이 이 화면에서 작성하던 내용을 삭제했습니다.',
  );
  await expect(commentBox(writing)).toHaveValue('');
  await expect(articles(writing)).toHaveCount(1);
  await expect(main(writing)).not.toContainText(late);
  await writing.context().close();
});

test('비회원이 쓰는 사이 회원만 쓰는 글이 되면 거절된 자리에서 새 창으로 로그인하고 돌아와 쓴 글을 그대로 등록한다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const title = unique('회원만 쓰게 바뀌는 글');
  await loginAsAdmin(page, signedIn);
  const path = await publishEvent(page, title);
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const member = memberName('audience', stamp);
  await (await signUp(browser, member.email, member.nickname)).context().close();

  const context = await browser.newContext({ locale: 'ko-KR' });
  const writing = await context.newPage();
  await writing.goto(path);
  const text = '비회원이 쓰던 댓글입니다.';
  await commentBox(writing).fill(text);
  await newForm(writing).getByRole('button', { name: '댓글 등록' }).click();
  const dialog = writing.getByRole('dialog', { name: '비회원으로 댓글 등록' });
  await dialog.getByLabel(/^닉네임/).fill('지나가던 손님');
  await dialog.getByLabel(/^비밀번호 \(/).fill(PASSWORD);
  await dialog.getByLabel(/^비밀번호 확인/).fill(PASSWORD);

  await changeAudience(page, '회원과 비회원', '회원만', [EVENTS]);
  try {
    await dialog.getByRole('button', { name: '등록', exact: true }).click();
    await expect(dialog).toHaveCount(0);
    const blocked = newForm(writing).locator('[data-kasl-comment-blocked]');
    await expect(blocked).toContainText('이 글에는 회원만 댓글을 작성할 수 있습니다.');
    await expect(blocked).toContainText('이 화면으로 돌아와 [댓글 등록]을 눌러 주세요.');
    await expect(commentBox(writing)).toHaveValue(text);

    const popup = writing.waitForEvent('popup');
    await blocked.getByRole('link', { name: /^로그인/ }).click();
    const login = await popup;
    await memberLogin(login, member.email);
    await expect(h1(login, '내 정보')).toBeVisible();
    await login.close();
    await expect(blocked).toHaveCount(0);
    await expect(commentBox(writing)).toHaveValue(text);
    await newForm(writing).getByRole('button', { name: '댓글 등록' }).click();
    await expect(articles(writing).filter({ hasText: text })).toContainText(member.nickname);
  } finally {
    // 다른 테스트는 비회원 댓글을 받는 설정에서 시작한다
    await changeAudience(page, '회원만', '회원과 비회원', [EVENTS]);
    await context.close();
  }
});
