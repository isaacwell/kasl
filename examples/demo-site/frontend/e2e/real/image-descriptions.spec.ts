import type { Page } from '@playwright/test';
import { png } from '../helpers.ts';
import {
  fillEvent,
  inviteAdmin,
  postTitle,
  publishExamplePost,
  saveButton,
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
  menuLink,
  publishPanel,
  statusLine,
  test,
  toolbar,
  unique,
} from './helpers.ts';

/*
 * 설명을 기다리는 이미지: 이미지를 보고 설명을 쓰기 어려운 관리자가 "설명 요청"으로 저장하면, 다른 관리자의 할 일에 뜨고
 * 목록에서 글로 가서 설명을 채운다. 채울 때까지 공개할 수 없고, 채우면 방문자의 첫 HTML에 그 설명이 있다.
 */

/** 대시보드의 할 일. 앞의 몇 건만 보이므로 모두 편다 */
async function openTodo(page: Page) {
  await page.goto(`${ADMIN}/`);
  await expect(h1(page, '대시보드')).toBeVisible();
  const todo = page.getByRole('region', { name: '할 일', exact: true });
  await expect(todo).toBeVisible();
  const showAll = todo.getByRole('button', { name: /^모두 보기/ });
  if (await showAll.isVisible()) await showAll.click();
  return todo;
}

test('설명을 요청한 이미지가 다른 관리자의 할 일과 목록에 나오고, 설명을 채워야 공개되며 방문자가 그 설명을 받는다', async ({
  page,
  browser,
  signedIn,
}) => {
  test.setTimeout(120_000);
  const title = unique('설명을 기다리는 글');
  const alt = '시청 앞 광장에서 시민들이 나무를 심는 모습';
  await loginAsAdmin(page, signedIn);
  const helper = await inviteAdmin(page, browser, 'alt');

  // 쓰는 관리자: 이미지를 넣고 설명은 다른 관리자에게 맡긴다
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(h1(page, '새 글')).toBeVisible();
  await postTitle(page).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type('나무 심기 행사를 알립니다.');
  await toolbar(page).getByRole('button', { name: '이미지', exact: true }).click();
  const insert = page.getByRole('dialog', { name: '이미지 넣기' });
  await insert
    .locator('input[type="file"]')
    .setInputFiles({ name: 'plaza.png', mimeType: 'image/png', buffer: png(640, 480) });
  await expect(insert.getByText(/plaza\.png, 가로 640px/)).toBeVisible();
  await insert.getByLabel('설명 요청').check();
  await insert.getByRole('button', { name: '넣기' }).click();
  await expect(insert).toBeHidden();
  await saveButton(page).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const id = new URL(page.url()).pathname.split('/').pop() ?? '';

  // 설명이 없으면 공개되지 않는다
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(publishPanel(page)).toContainText(/설명/);
  await expect(statusLine(page)).toHaveText(/임시/);
  expect((await page.request.get(`/example-posts/${id}`)).status()).toBe(404);

  // 다른 관리자: 할 일에서 목록으로, 목록에서 글로 간다
  const other = helper.page;
  const todo = await openTodo(other);
  await todo.getByRole('link', { name: /^설명을 기다리는 이미지.* 지금 처리$/ }).click();
  await expect(h1(other, '설명을 기다리는 이미지')).toBeVisible();
  const row = main(other).getByRole('row').filter({ hasText: title });
  await expect(row).toContainText('행사 안내');
  await expect(row).toContainText('1개');
  await row.getByRole('link', { name: title }).click();
  await expect(h1(other, '행사 안내 편집')).toBeVisible();
  await expect(editorArea(other).locator('figure.kasl-image img')).toBeVisible();
  await editorArea(other).getByRole('button', { name: '이미지 설명 편집' }).click();
  const edit = other.getByRole('dialog', { name: '이미지 설명 편집' });
  await edit.getByLabel('대체 텍스트 입력').check();
  await edit.getByRole('textbox', { name: /^대체 텍스트/ }).fill(alt);
  await edit.getByRole('button', { name: '적용' }).click();
  await expect(edit).toBeHidden();
  await saveButton(other).click();
  await expect(actionStatus(other, SAVED_AT)).toBeVisible();

  // 채우면 목록에서 빠지고 공개할 수 있다
  await other.goto(`${ADMIN}/image-descriptions`);
  await expect(h1(other, '설명을 기다리는 이미지')).toBeVisible();
  await expect(main(other).getByRole('row').filter({ hasText: title })).toHaveCount(0);
  await other.goto(`${ADMIN}/example-posts/${id}`);
  await expect(h1(other, '행사 안내 편집')).toBeVisible();
  await publishExamplePost(other);

  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  const response = await visitor.goto(`/example-posts/${id}`);
  expect(await response?.text()).toContain(`alt="${alt}"`);
  await expect(visitor.getByRole('article').getByRole('img', { name: alt })).toBeVisible();
  await context.close();
  await helper.context.close();
});
