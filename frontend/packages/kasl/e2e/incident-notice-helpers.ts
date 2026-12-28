import { type Page, expect } from '@playwright/test';
import { h1 } from './auth-helpers.ts';

const main = (page: Page) => page.getByRole('main');

/**
 * 사고의 통지문을 작성한다: 항목(이름, 이메일 주소)과 조치 하나만 답하고 초안을 그대로 둔다.
 * 끝나면 2단계 화면에 있다
 */
export async function writeNotice(page: Page): Promise<void> {
  await expect(h1(page, '통지문 작성')).toBeVisible();
  await main(page).getByRole('radio', { name: '유출', exact: true }).check();
  await main(page).getByRole('checkbox', { name: '이름', exact: true }).first().check();
  await main(page).getByRole('checkbox', { name: '이메일 주소', exact: true }).first().check();
  await main(page)
    .getByRole('checkbox', { name: /^유출된 정보를 회수하거나/ })
    .check();
  await main(page).getByRole('button', { name: '다음: 통지문 확인' }).click();
  await expect(main(page).getByRole('heading', { name: '2단계: 통지문 확인·수정' })).toBeFocused();
}

/** 가짜 서버의 사고에 통지문을 작성해 두고 `path`를 연다. 이미 로그인하고 재인증한 화면에서 부른다 */
export async function writeNoticeThenOpen(
  page: Page,
  incidentId: number,
  path: string,
): Promise<void> {
  await page.goto(`/privacy-incidents/${String(incidentId)}/notice-draft`);
  await writeNotice(page);
  await page.goto(path);
}
