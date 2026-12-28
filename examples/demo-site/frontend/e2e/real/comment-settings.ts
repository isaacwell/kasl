import type { Page } from '@playwright/test';
import { ADMIN, expect, main } from './helpers.ts';

/** 데모에서 비회원 댓글을 받는 글 종류 */
export const EVENTS = '행사 안내';

/** 댓글 설정에서 쓸 수 있는 사람이 `from`인 줄(`only`를 주면 그 줄만)을 `to`로 바꾸고 바꾼 줄의 이름을 준다 */
export async function changeAudience(
  page: Page,
  from: string,
  to: string,
  only?: readonly string[],
): Promise<string[]> {
  await page.goto(`${ADMIN}/comment-settings`);
  const table = main(page).getByRole('table', { name: /글 종류별 댓글 설정/ });
  // 글 종류의 이름은 표보다 늦게 온다. 그 전에 읽으면 이름 대신 종류의 키를 읽는다
  await expect(table.getByRole('rowheader', { name: EVENTS, exact: true })).toBeVisible();
  const targets: string[] = [];
  for (const row of await table.locator('tbody').getByRole('row').all()) {
    if ((await row.getByRole('cell', { name: from, exact: true }).count()) === 0) continue;
    targets.push((await row.getByRole('rowheader').innerText()).trim());
  }
  const changed = only === undefined ? targets : targets.filter((name) => only.includes(name));
  for (const name of changed) {
    const row = table
      .getByRole('row')
      .filter({ has: page.getByRole('rowheader', { name, exact: true }) });
    await row.getByRole('button', { name: / 관리$/ }).click();
    await page.getByRole('menuitem', { name: '변경' }).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('radio', { name: to, exact: true }).check();
    await dialog.getByRole('button', { name: '저장' }).click();
    await expect(dialog).toHaveCount(0);
    await expect(row.getByRole('cell', { name: to, exact: true })).toBeVisible();
  }
  return changed;
}
