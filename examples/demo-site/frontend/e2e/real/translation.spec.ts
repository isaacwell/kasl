import { fillEvent } from './admin-helpers.ts';
import type { Page } from '@playwright/test';
import {
  editorArea,
  expect,
  h1,
  loginAsAdmin,
  notices,
  publishPanel,
  statusLine,
  test,
  unique,
  menuLink,
} from './helpers.ts';
import { expectChosen } from '../select-helpers.ts';

/*
 * 번역 만들기를 실제 서버로 본다. 데모는 한국어와 영어를 켠다.
 * 한국어 글에서 영어판을 만들면 같은 묶음의 임시 글이 되고, 따로 공개하면 영어판 주소에 나온다.
 * AI 번역 초안은 AI를 켠 둘째 구성에서 본다(`alt/ai-admin.spec.ts`).
 */

const titleField = (page: Page) => page.getByRole('textbox', { name: /^제목/ });
const panel = (page: Page) => page.locator('[data-kasl-translations]');
const postId = (page: Page) => /\/example-posts\/(\d+)$/.exec(new URL(page.url()).pathname)?.[1];

test('행사 안내의 영어판 만들기: 원문을 참고해 번역하고, 임시 글을 공개하면 영어판에 나온다', async ({
  page,
  signedIn,
}) => {
  const title = unique('번역할 글');
  const english = unique('Translated post');
  await loginAsAdmin(page, signedIn);

  // 원문(한국어)을 써서 공개한다
  await (await menuLink(page, '행사 안내', { exact: true })).click();
  await page.getByRole('link', { name: '새 글' }).click();
  await expect(editorArea(page)).toBeVisible();
  await titleField(page).fill(title);
  await fillEvent(page);
  await editorArea(page).click();
  await page.keyboard.type('원문의 첫 문단입니다.');
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const sourceId = postId(page);
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);

  // 언어판: 켠 언어마다 한 줄. 영어판이 아직 없다
  await expect(panel(page).locator('[data-locale="ko"]')).toContainText('(이 글)');
  await expect(panel(page).locator('[data-locale="en"]')).toContainText('없음');
  // 번역이 아직 없으면 원문 표시도 없다
  await expect(panel(page).locator('[data-kasl-original-mark]')).toHaveCount(0);
  await panel(page).getByRole('link', { name: '영어 번역 만들기' }).click();
  await expect(h1(page, '번역 만들기')).toBeVisible();

  // 원문 보기: 서버가 그린 출력본이 참고용으로 보인다
  const original = page.locator('[data-kasl-original]');
  await original.locator('summary').click();
  await expect(original).toContainText(title);
  await expect(original.locator('[data-kasl-body] p')).toHaveText('원문의 첫 문단입니다.');

  // 폼은 원문으로 채워져 있다. 영어로 고쳐 저장하면 임시 글이 생기고 그 글의 편집 화면으로 간다
  await expectChosen(page.getByRole('combobox', { name: /번역할 언어/ }), 'en');
  await expect(titleField(page)).toHaveValue(title);
  await titleField(page).fill(english);
  await editorArea(page).click();
  await page.keyboard.press('ControlOrMeta+A');
  await page.keyboard.type('The first paragraph in English.');
  await page.getByRole('button', { name: '번역 글 만들기' }).click();
  await expect(notices(page)).toContainText('영어 번역을 임시 저장 글로 만들었습니다.');
  await expect(h1(page, '행사 안내 편집')).toBeVisible();
  const translatedId = postId(page);
  expect(translatedId).not.toBe(sourceId);
  await expect(titleField(page)).toHaveValue(english);
  await expect(statusLine(page)).toHaveText(/임시/);

  // 번역 글에서 본 언어판: 한국어 줄이 원문이고 원문의 편집 화면으로 이어진다
  await expect(panel(page).locator('[data-locale="en"]')).toContainText('(이 글)');
  const korean = panel(page).locator('[data-locale="ko"]');
  await expect(korean.locator('[data-kasl-original-mark]')).toHaveText('원문');
  await expect(korean.getByRole('link', { name: title })).toHaveAttribute(
    'href',
    new RegExp(`/example-posts/${String(sourceId)}$`),
  );

  // 임시 글은 영어판에 나오지 않는다. 공개하면 영어판 주소에 나오고 한국어판 목록에는 없다
  expect((await page.request.get(`/en/example-posts/${String(translatedId)}`)).status()).toBe(404);
  await publishPanel(page).getByRole('button', { name: '공개', exact: true }).click();
  await expect(statusLine(page)).toHaveText(/공개\s*게시 시각/);
  const detail = await page.request.get(`/en/example-posts/${String(translatedId)}`);
  expect(detail.status()).toBe(200);
  const html = await detail.text();
  expect(html).toContain('<html lang="en"');
  expect(html).toContain('The first paragraph in English.');
  // 서로의 언어판을 hreflang으로 알린다
  expect(html).toContain(`/example-posts/${String(sourceId)}`);
  expect((await page.request.get(`/example-posts/${String(translatedId)}`)).status()).toBe(404);

  // 같은 언어의 번역을 또 만들 수는 없다
  const token = (await page.request.get('/api/public/csrf-token')).headers()['x-xsrf-token'] ?? '';
  const again = await page.request.post(
    `/api/admin/translations/example-post/${String(sourceId)}/drafts`,
    { data: { locale: 'en' }, headers: { 'X-XSRF-TOKEN': token } },
  );
  expect(again.status()).toBe(400);
});
