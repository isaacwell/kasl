import { type Page, expect, test } from '@playwright/test';
import { openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 날짜 입력란(DateField)을 브라우저의 날짜 입력으로 본다. 부분마다의 순서와 보이는 모양은 브라우저가 정하므로 값과 오류로 본다.
 * 견본은 `styleguide/components/DateFieldDemo.tsx`. 규칙의 세부는 Vitest(`test/ui-date-field.test.tsx`)가 본다.
 */

const visit = (page: Page) => pattern(page, 'date-field').getByLabel('방문할 날짜');
const saved = (page: Page) => pattern(page, 'date-field').getByTestId('date-value');

test.describe('날짜 입력란', () => {
  test.beforeEach(async ({ page }) => {
    await openCatalogue(page, 'admin');
  });

  test('날짜를 넣으면 YYYY-MM-DD로 넘기고, 받는 범위가 칸의 설명으로 읽힌다', async ({ page }) => {
    await expect(visit(page)).toHaveAccessibleDescription(
      /2026\. 1\. 1\.부터 2026\. 12\. 31\.까지/,
    );
    await visit(page).fill('2026-05-06');
    await expect(saved(page)).toHaveText('2026-05-06');
  });

  test('화살표 키로 일부만 채우고 떠나면 오류로 알리고, 비우면 남은 숫자까지 지운다', async ({
    page,
  }) => {
    await visit(page).focus();
    await page.keyboard.press('ArrowUp');
    await page.getByRole('button', { name: '날짜 비우기' }).focus();
    await expect(visit(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(visit(page)).toHaveAccessibleDescription(/연도, 월, 일을 모두 입력해 주세요/);
    await expect(saved(page)).toHaveText('incomplete');

    await page.keyboard.press('Enter');
    await expect(saved(page)).toHaveText('');
    await expect(visit(page)).not.toHaveAttribute('aria-invalid', 'true');
    expect(await visit(page).evaluate((input: HTMLInputElement) => input.validity.badInput)).toBe(
      false,
    );
  });

  test('일부만 채운 칸에서 Enter로 보내면 빈칸으로 받지 않는다', async ({ page }) => {
    await visit(page).focus();
    await page.keyboard.press('ArrowUp');
    await page.keyboard.press('Enter');
    await expect(visit(page)).toHaveAttribute('aria-invalid', 'true');
    await expect(saved(page)).toHaveText('incomplete');
  });
});
