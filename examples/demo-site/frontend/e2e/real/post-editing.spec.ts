import type { Page } from '@playwright/test';
import {
  fillEvent,
  inviteAdmin,
  postTitle,
  publishExamplePost,
  saveButton,
  writeExamplePost,
} from './admin-helpers.ts';
import {
  ADMIN,
  SAVED_AT,
  actionStatus,
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  main,
  nav,
  pdf,
  test,
  unique,
} from './helpers.ts';
import { csrf } from './member-helpers.ts';

/*
 * 글을 고치다가 내용을 잃을 수 있는 때를 실제 서버로 본다: 두 관리자가 같은 글을 고칠 때와 쓰는 중에 세션이 끝날 때.
 * 글을 쓰고 공개하는 사람은 최고관리자가 아니라 초대한 콘텐츠 담당자다. 세션은 서버의 로그아웃 API로 끝낸다
 * (화면은 다음 요청의 401로 안다).
 */

/** "다른 곳에서 먼저 수정했습니다" 안내 상자 */
const conflictNotice = (page: Page) =>
  page.locator('[data-kasl-notice]').filter({
    has: page.getByRole('button', { name: '최신 내용 다시 불러오기' }),
  });
const endedDialog = (page: Page) => page.getByRole('alertdialog', { name: '로그아웃되었습니다' });

async function openPost(page: Page, id: string): Promise<void> {
  await page.goto(`${ADMIN}/example-posts/${id}`);
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await expect(editorArea(page)).toBeVisible();
}

/** 화면은 그대로 둔 채 이 브라우저의 서버 세션만 끝낸다 */
async function endServerSession(page: Page): Promise<void> {
  const reply = await page.request.post('/api/admin/auth/logout', {
    headers: { 'X-XSRF-TOKEN': await csrf(page) },
  });
  expect(reply.ok()).toBe(true);
  expect((await page.request.get('/api/admin/auth/me')).status()).toBe(401);
}

async function relogin(page: Page): Promise<void> {
  await endedDialog(page).getByRole('button', { name: '패스키로 다시 로그인' }).click();
  await expect(endedDialog(page)).toBeHidden();
}

test('콘텐츠 담당자가 글을 써서 공개하고, 두 관리자가 같은 글을 고치면 늦게 저장한 쪽이 알게 되며 아무 내용도 사라지지 않는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  const writer = await inviteAdmin(page, browser, 'writer');
  const visitorContext = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await visitorContext.newPage();
  const title = unique('함께 고치는 글');
  const first = '담당자가 처음 쓴 문단입니다.';

  // 콘텐츠 담당자에게는 계정 관리가 없고, 글은 쓰고 공개할 수 있다
  await expect(
    nav(writer.page).getByRole('link', { name: '계정 관리', includeHidden: true }),
  ).toHaveCount(0);
  const id = await writeExamplePost(writer.page, title, first);
  const publicPath = `/example-posts/${id}`;
  expect((await visitor.request.get(publicPath)).status()).toBe(404);
  await publishExamplePost(writer.page);
  await openPost(writer.page, id);
  await expect(postTitle(writer.page)).toHaveValue(title);
  await expect(editorArea(writer.page)).toContainText(first);
  await visitor.goto(publicPath);
  await expect(h1(visitor, title)).toBeVisible();
  await expect(main(visitor)).toContainText(first);

  // 최고관리자가 같은 글을 열어 둔 사이에 담당자가 먼저 저장한다
  await openPost(page, id);
  const writerTitle = `${title} 담당자`;
  const writerBody = '담당자가 먼저 고친 본문입니다.';
  await postTitle(writer.page).fill(writerTitle);
  await editorArea(writer.page).fill(writerBody);
  await saveButton(writer.page).click();
  await expect(actionStatus(writer.page, SAVED_AT)).toBeVisible();

  // 늦게 저장한 최고관리자는 충돌을 알게 되고, 적던 내용은 화면에 그대로 있다
  const ownerTitle = `${title} 최고관리자`;
  const ownerBody = '최고관리자가 늦게 적은 본문입니다.';
  await postTitle(page).fill(ownerTitle);
  await editorArea(page).fill(ownerBody);
  await saveButton(page).click();
  await expect(conflictNotice(page)).toBeVisible();
  await expect(postTitle(page)).toHaveValue(ownerTitle);
  await expect(editorArea(page)).toContainText(ownerBody);
  // 다시 눌러도 덮어쓰지 않는다
  const again = page.waitForResponse(
    (response) =>
      response.request().method() === 'PUT' &&
      new URL(response.url()).pathname === `/api/admin/example-posts/${id}`,
  );
  await saveButton(page).click();
  expect((await again).status()).toBe(409);
  await expect(conflictNotice(page)).toBeVisible();
  await expect(editorArea(page)).toContainText(ownerBody);

  // 먼저 저장한 내용이 방문자에게 보인다
  await visitor.reload();
  await expect(h1(visitor, writerTitle)).toBeVisible();
  await expect(main(visitor)).toContainText(writerBody);
  await expect(main(visitor)).not.toContainText(ownerBody);

  // 적던 내용을 옮겨 두고 최신 내용을 불러와, 담당자의 글 뒤에 이어 적는다
  const kept = await editorArea(page).innerText();
  await conflictNotice(page).getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
  await expect(conflictNotice(page)).toHaveCount(0);
  await expect(postTitle(page)).toHaveValue(writerTitle);
  await expect(editorArea(page)).toContainText(writerBody);
  await editorArea(page).fill(`${writerBody} ${kept.trim()}`);
  await saveButton(page).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await visitor.reload();
  await expect(main(visitor)).toContainText(`${writerBody} ${ownerBody}`);
  await openPost(writer.page, id);
  await expect(editorArea(writer.page)).toContainText(`${writerBody} ${ownerBody}`);

  await visitorContext.close();
  await writer.context.close();
});

test('다른 관리자가 태그나 첨부 파일만 바꿔 저장해도 늦게 저장한 쪽이 알게 되고, 그 태그와 첨부가 되돌아가지 않는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  await loginAsAdmin(page, signedIn);
  const writer = await inviteAdmin(page, browser, 'writer');
  const title = unique('태그와 첨부를 더하는 글');
  const id = await writeExamplePost(writer.page, title, '제목과 본문은 그대로 둔다.');
  // 태그는 30자까지라 짧게 만든다
  const tag = `태그${Math.random().toString(36).slice(2, 10)}`;
  const tags = (of: Page) => of.getByRole('list', { name: '붙인 태그 1개' });
  const files = (of: Page) => of.getByRole('list', { name: '첨부 파일 순서' });

  /** 최고관리자가 글을 열어 둔 사이에 담당자가 `change`만 저장하고, 최고관리자가 제목만 바꿔 저장한다 */
  const saveOnBothSides = async (lateTitle: string, change: () => Promise<void>) => {
    await openPost(page, id);
    await openPost(writer.page, id);
    await change();
    await saveButton(writer.page).click();
    await expect(actionStatus(writer.page, SAVED_AT)).toBeVisible();
    await postTitle(page).fill(lateTitle);
    await saveButton(page).click();
    await expect(conflictNotice(page)).toBeVisible();
    await expect(postTitle(page)).toHaveValue(lateTitle);
  };

  await saveOnBothSides(`${title} 태그 뒤`, async () => {
    const field = writer.page.getByRole('combobox', { name: '태그' });
    await field.fill(tag);
    await field.press('Enter');
    await expect(tags(writer.page)).toContainText(tag);
  });
  await page.reload();
  await expect(postTitle(page)).toHaveValue(title);
  await expect(tags(page)).toContainText(tag);

  await saveOnBothSides(`${title} 첨부 뒤`, async () => {
    await writer.page
      .getByRole('group', { name: '첨부 파일', exact: true })
      .locator('input[type="file"]')
      .setInputFiles({ name: '일정표.pdf', mimeType: 'application/pdf', buffer: pdf() });
    await expect(files(writer.page)).toContainText('일정표.pdf');
  });

  // 최신 내용을 불러와 다시 저장하면 담당자의 태그와 첨부가 남은 채로 제목이 바뀐다
  await conflictNotice(page).getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
  await expect(conflictNotice(page)).toHaveCount(0);
  await expect(files(page)).toContainText('일정표.pdf');
  await postTitle(page).fill(`${title} 고침`);
  await saveButton(page).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await openPost(writer.page, id);
  await expect(postTitle(writer.page)).toHaveValue(`${title} 고침`);
  await expect(tags(writer.page)).toContainText(tag);
  await expect(files(writer.page)).toContainText('일정표.pdf');

  await writer.context.close();
});

test('글을 쓰는 중에 세션이 끝나면 그 자리에서 다시 로그인해 적던 글을 저장하고, 그사이 다른 화면이 고친 글은 덮어쓰지 않는다', async ({
  page,
  context,
  signedIn,
}) => {
  test.setTimeout(90_000);
  await loginAsAdmin(page, signedIn);
  const title = unique('세션이 끝난 글');
  const body = '세션이 끝나기 전에 적은 긴 글입니다.';

  // 새 글: [저장]을 눌러서야 세션이 끝난 것을 안다
  await page.goto(`${ADMIN}/example-posts/new`);
  await expect(editorArea(page)).toBeVisible();
  await postTitle(page).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type(body);
  await endServerSession(page);
  await saveButton(page).click();
  await expect(endedDialog(page)).toBeVisible();
  await relogin(page);
  await expect(h1(page, '새 글')).toBeVisible();
  await expect(postTitle(page)).toHaveValue(title);
  await expect(editorArea(page)).toContainText(body);
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  await page.reload();
  await expect(postTitle(page)).toHaveValue(title);
  await expect(editorArea(page)).toContainText(body);
  const id = new URL(page.url()).pathname.split('/').pop() ?? '';

  // 고치는 중에 세션이 끝나고, 다시 로그인하기 전에 다른 탭에서 같은 글을 고쳐 저장한다
  const mine = '다시 로그인하기 전에 적던 내용입니다.';
  const other = '다른 탭에서 먼저 저장한 내용입니다.';
  await editorArea(page).fill(mine);
  await endServerSession(page);
  await saveButton(page).click();
  await expect(endedDialog(page)).toBeVisible();
  const tab = await context.newPage();
  await tab.goto(`${ADMIN}/login`);
  await tab.getByRole('button', { name: '패스키로 로그인' }).click();
  await expect(h1(tab, '대시보드')).toBeVisible();
  await openPost(tab, id);
  await editorArea(tab).fill(other);
  await saveButton(tab).click();
  await expect(actionStatus(tab, SAVED_AT)).toBeVisible();
  await tab.close();

  await relogin(page);
  await expect(editorArea(page)).toContainText(mine);
  await saveButton(page).click();
  await expect(conflictNotice(page)).toBeVisible();
  await expect(editorArea(page)).toContainText(mine);
  await conflictNotice(page).getByRole('button', { name: '최신 내용 다시 불러오기' }).click();
  await expect(editorArea(page)).toContainText(other);
  await editorArea(page).fill(`${other} ${mine}`);
  await saveButton(page).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
  await page.reload();
  await expect(editorArea(page)).toContainText(`${other} ${mine}`);
});
