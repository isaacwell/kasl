import type { Page } from '@playwright/test';
import { SAVED_AT, actionStatus, editorArea, expect, h1, main } from './helpers.ts';
import { confirmPolicy, enforce, openEnforce } from './policy-enforce.ts';

/*
 * 첫 이용약관을 화면으로 작성하고 시행하는 순서. setup(`first-admin.setup.ts`)이 쓴다.
 */

/** 이용약관의 본문 */
export const TERMS_TEXT = '이 약관은 홈페이지의 이용 조건과 절차를 정합니다.';

/** 이용약관 화면에서 빈 화면으로 시작해 초안을 저장한다 */
export async function draftTerms(page: Page): Promise<void> {
  await main(page).getByRole('button', { name: '이용약관: 빈 화면으로 시작' }).click();
  await expect(h1(page, /^이용약관 버전 \d+$/)).toBeVisible();
  await editorArea(page).click();
  await page.keyboard.type(TERMS_TEXT);
  await page.getByRole('button', { name: '저장', exact: true }).click();
  await expect(actionStatus(page, SAVED_AT)).toBeVisible();
}

/** 저장한 초안을 오늘 시행한다. 공개 준비의 단계에서는 시행 화면으로 바로 온다 */
export async function enforceTerms(page: Page): Promise<void> {
  await openEnforce(page, '이용약관');
  await confirmPolicy(page);
  await enforce(page, '이용약관');
}
