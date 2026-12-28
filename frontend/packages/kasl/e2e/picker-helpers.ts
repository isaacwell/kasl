import { type Locator, type Page, expect } from '@playwright/test';

/** 찾기 대화상자를 연다. `scope` 안에 같은 이름의 버튼은 하나다 */
export async function openPicker(page: Page, scope: Locator, button: string): Promise<Locator> {
  await scope.getByRole('button', { name: button, exact: true }).click();
  const dialog = page.getByRole('dialog', { name: button, exact: true });
  await expect(searchBox(dialog)).toBeFocused();
  return dialog;
}

export const searchBox = (dialog: Locator) =>
  dialog.getByRole('searchbox', { name: '검색어 (필수)' });

/** 대화상자에서 검색해 이름이 `row`인 행을 고른다. [선택]은 누르지 않는다 */
export async function checkRow(dialog: Locator, words: string, row: string): Promise<void> {
  await searchBox(dialog).fill(words);
  await dialog.getByRole('button', { name: '검색', exact: true }).click();
  await dialog.getByLabel(`${row} 선택`, { exact: true }).check();
}

/** 찾기 버튼을 눌러 검색하고, 행 하나를 골라 [선택]을 누른다 */
export async function pickFrom(
  page: Page,
  scope: Locator,
  button: string,
  words: string,
  row: string,
): Promise<void> {
  const dialog = await openPicker(page, scope, button);
  await checkRow(dialog, words, row);
  await dialog.getByRole('button', { name: '선택', exact: true }).click();
  await expect(dialog).toHaveCount(0);
  await expect(scope.getByRole('button', { name: `${row} 제거`, exact: true })).toBeVisible();
}
