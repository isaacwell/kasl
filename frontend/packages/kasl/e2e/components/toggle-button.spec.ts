import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Button의 토글 버튼(toggle button)을 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/button/).
 * Windows 대비 테마에서도 눌린 상태가 색 말고 체크 표시로 보이는지 본다 (KWCAG 5.4.1).
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`토글 버튼 (${tokens} 토큰)`, () => {
    test('Enter와 Space로 눌림 상태가 바뀌고 이름은 그대로이며 초점은 버튼에 남는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const mute = pattern(page, 'toggle-button').getByRole('button', { name: '음소거' });

      await mute.focus();
      await page.keyboard.press('Enter');
      await expect(mute).toHaveAttribute('aria-pressed', 'true');
      await page.keyboard.press('Space');
      await expect(mute).toHaveAttribute('aria-pressed', 'false');
      await expect(mute).toHaveAccessibleName('음소거');
      await expect(mute).toBeFocused();
    });

    test('구조: 눌림 상태가 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'toggle-button')).toMatchAriaSnapshot(`
        - heading "토글 버튼" [level=2]
        - button "음소거"
        - button "자막" [pressed]
        - button "해설" [disabled]
      `);
    });

    test('Windows 대비 테마(forced-colors)에서도 눌린 버튼에 체크 표시가 보인다', async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      const section = pattern(page, 'toggle-button');

      await expect(section.getByRole('button', { name: '자막' }).locator('svg')).toBeVisible();
      await expect(section.getByRole('button', { name: '음소거' }).locator('svg')).toBeHidden();
    });
  });
}
