import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 글자 수 (TextField·TextAreaField의 maxLength, GOV.UK Design System "Character count"를 따름):
 * 칸 아래에 "지금/한도"를 보이고, 붙여 넣은 글이 넘쳐도 자르지 않고 오류로 알리며 제출을 막는다.
 * 견본(`styleguide/components/CharacterCountDemo.tsx`): 제목 20자, 메모 40자.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`글자 수 (${tokens} 토큰)`, () => {
    test('칸 아래에 글자 수를 보이고, 한도는 칸의 설명으로 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'character-count');
      const title = section.getByRole('textbox', { name: '제목' });

      await expect(section.getByText('0/20')).toBeVisible();
      await expect(title).toHaveAccessibleDescription('최대 20자까지 입력할 수 있습니다.');
      await expect(title).not.toHaveAttribute('maxlength');
      await title.fill('여름 행사 안내');
      await expect(section.getByText('8/20')).toBeVisible();
    });

    test('붙여 넣은 글이 넘쳐도 자르지 않고, 글로 된 오류를 보이며 제출을 막고 그 칸으로 초점을 옮긴다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'character-count');
      const memo = section.getByRole('textbox', { name: '메모' });
      const long = '가'.repeat(43);

      // fill은 붙여 넣기처럼 값을 한 번에 넣는다(maxLength가 있으면 뒤가 잘린다)
      await memo.fill(long);

      await expect(memo).toHaveValue(long);
      await expect(section.getByText('43/40')).toBeVisible();
      await expect(memo).toHaveAttribute('aria-invalid', 'true');
      const error = section.getByText('40자를 3자 넘었습니다. 3자를 줄여 주세요.');
      await expect(error).toBeVisible();
      await expect(memo).toHaveAccessibleDescription(/40자를 3자 넘었습니다/);

      await section.getByRole('textbox', { name: '제목' }).focus();
      await section.getByRole('button', { name: '저장' }).click();
      await expect(memo).toBeFocused();
      await expect(section.getByRole('status')).toHaveText('');

      await memo.fill('가'.repeat(40));
      await expect(error).toHaveCount(0);
      await section.getByRole('button', { name: '저장' }).click();
      await expect(section.getByRole('status')).toHaveText('저장했습니다.');
    });

    test('Windows 대비 테마(forced-colors)에서도 넘침을 글과 아이콘으로 알린다', async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      const section = pattern(page, 'character-count');
      const memo = section.getByRole('textbox', { name: '메모' });

      await memo.fill('가'.repeat(41));

      const error = section.getByText('40자를 1자 넘었습니다. 1자를 줄여 주세요.');
      await expect(error).toBeVisible();
      await expect(error.locator('svg')).toBeVisible();
    });

    test('200% 확대(640px 폭)에서 글자 수와 오류가 칸 밖으로 넘치지 않는다 (WCAG 1.4.4·1.4.10)', async ({
      page,
    }) => {
      await page.setViewportSize({ width: 640, height: 900 });
      await openCatalogue(page, tokens);
      const section = pattern(page, 'character-count');
      await section.getByRole('textbox', { name: '메모' }).fill('가'.repeat(45));
      await expect(section.getByText('45/40')).toBeVisible();

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBeLessThanOrEqual(0);
    });
  });
}
