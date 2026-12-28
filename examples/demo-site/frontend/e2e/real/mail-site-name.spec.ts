import type { Page } from '@playwright/test';
import {
  ADMIN,
  type ReceivedMail,
  expect,
  h1,
  latestMail,
  loginAsAdmin,
  main,
  test,
  unique,
} from './helpers.ts';

/*
 * 받은 이메일이 어느 사이트의 것인지: 제목의 앞과 맺음말에 관리자가 정한 사이트 이름이 있고, 이름을 바꾸면 다음 메일부터 바뀐다.
 * 이름의 따옴표와 `&`는 제목과 글에 그대로 보이고, HTML에서는 태그로 읽히지 않게 바뀐다.
 */

async function saveSiteName(page: Page, name: string): Promise<void> {
  await page.goto(`${ADMIN}/site-settings`);
  await expect(h1(page, '사이트 설정')).toBeVisible();
  const card = main(page).getByRole('region', { name: '사이트 이름' });
  await card.getByRole('textbox', { name: '사이트 이름 (한국어)' }).fill(name);
  await card.getByRole('button', { name: '사이트 이름 (한국어) 저장' }).click();
  await expect(card.locator('[role="status"][data-kasl-action-status="done"]')).toContainText(
    /저장했습니다/,
  );
}

/** 새 방문자가 가입 코드를 받아 본 메일 */
async function signUpMail(page: Page, email: string): Promise<ReceivedMail> {
  await page.goto('/member/signup');
  await main(page).getByRole('radio', { name: '만 14세 이상입니다' }).check();
  await main(page).getByRole('button', { name: '다음' }).click();
  await main(page)
    .getByLabel(/^이메일/)
    .fill(email);
  await main(page).getByRole('button', { name: '인증 코드 받기' }).click();
  await expect(main(page).getByRole('heading', { name: '인증 코드 입력' })).toBeFocused();
  return latestMail(email);
}

test('이메일의 제목과 맺음말에 사이트 이름이 있고, 이름을 바꾸면 다음 이메일부터 바뀐다', async ({
  page,
  browser,
  signedIn,
  baseURL,
}) => {
  const stamp = `${test.info().project.name.slice(0, 2)}${Date.now().toString(36)}`;
  const name = `${unique('나무')} & "사람들"`;
  await loginAsAdmin(page, signedIn);
  await page.goto(`${ADMIN}/site-settings`);
  const box = main(page).getByRole('textbox', { name: '사이트 이름 (한국어)' });
  await expect(box).toBeVisible();
  const before = await box.inputValue();
  await saveSiteName(page, name);

  const context = await browser.newContext({ locale: 'ko-KR' });
  const visitor = await context.newPage();
  const mail = await signUpMail(visitor, `named-${stamp}@example.org`);
  const host = new URL(baseURL ?? '').host.replace(/:\d+$/, '');
  expect(mail.subject.startsWith(`[${name}] `), mail.subject).toBe(true);
  expect(mail.text).toMatch(/자동으로 보냈습니다\. 이 주소로는 회신을 받지 않습니다\.\s*$/);
  const footer = mail.text.trimEnd().split('\n').at(-1) ?? '';
  expect(footer).toContain(name);
  expect(footer).toContain(host);
  expect(mail.html).toContain(name.replace('&', '&amp;').replaceAll('"', '&quot;'));
  expect(mail.html).not.toContain(name);

  // 뒷정리로 되돌린 이름이 다음 메일에 바로 쓰인다
  const restored = before === '' ? '데모 사이트' : before;
  await saveSiteName(page, restored);
  const next = await signUpMail(visitor, `renamed-${stamp}@example.org`);
  expect(next.subject.startsWith(`[${restored}] `), next.subject).toBe(true);
  expect(next.text).not.toContain(name);
  await context.close();
});
