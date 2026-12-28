import { expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Tooltip과 WCAG 1.4.13(마우스 올림·초점으로 나타나는 콘텐츠)의 세 조건을 실제 포인터·키 입력으로 본다
 * (https://www.w3.org/WAI/ARIA/apg/patterns/tooltip/, `docs/recipes/components.md` "툴팁").
 * - 닫을 수 있음: 포인터나 초점을 옮기지 않고 Esc로 닫힌다
 * - 옮겨도 남음: 포인터를 툴팁 위로 옮겨도 사라지지 않는다
 * - 유지됨: 초점·포인터가 떠나거나 Esc를 누를 때까지 저절로 사라지지 않는다
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`툴팁 (${tokens} 토큰)`, () => {
    test('초점을 받으면 뜨고 설명으로 읽힌다. Esc로 닫히고 초점은 그대로다 (1.4.13 닫을 수 있음)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tooltip');
      const refresh = section.getByRole('button', { name: '새로 고침' });
      const tooltip = page.getByRole('tooltip', { name: '저장하지 않은 내용은 사라집니다' });

      await expect(refresh).toHaveAccessibleDescription('저장하지 않은 내용은 사라집니다');
      await expect(tooltip).toBeHidden();
      // 키보드로 들어온다(초점 표시가 보이게): 옆 버튼에서 Shift+Tab
      await section.getByRole('button', { name: '공개로 바꾸기' }).focus();
      await page.keyboard.press('Shift+Tab');
      await expect(refresh).toBeFocused();
      await expect(tooltip).toBeVisible();
      expect(await focusProblem(page)).toBeNull();

      await page.keyboard.press('Escape');
      await expect(tooltip).toBeHidden();
      await expect(refresh).toBeFocused();

      // 떠났다 돌아오면 다시 뜬다
      await page.keyboard.press('Tab');
      await expect(tooltip).toBeHidden();
      await page.keyboard.press('Shift+Tab');
      await expect(tooltip).toBeVisible();
    });

    test('포인터를 올리면 뜨고, 툴팁 위로 옮겨도 남으며, 시간이 지나도 저절로 사라지지 않는다 (1.4.13 옮겨도 남음·유지됨)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tooltip');
      const publish = section.getByRole('button', { name: '공개로 바꾸기' });
      const tooltip = page.getByRole('tooltip', { name: '모든 사람이 볼 수 있게 됩니다' });

      await publish.hover();
      await expect(tooltip).toBeVisible();
      const box = await tooltip.boundingBox();
      if (box === null) throw new Error('툴팁의 자리를 알 수 없습니다');
      // 기준 요소에서 툴팁으로 천천히 옮긴다(가운데 → 툴팁 안)
      await page.mouse.move(box.x + box.width / 2, box.y + box.height / 2, { steps: 8 });
      await expect(tooltip).toBeVisible();
      await page.waitForTimeout(3000);
      await expect(tooltip).toBeVisible();

      await section.getByRole('heading').hover();
      await expect(tooltip).toBeHidden();
    });

    test('포인터를 올려 둔 채 Esc를 누르면 닫힌다 (포인터를 옮기지 않고 닫을 수 있음)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tooltip');
      const tooltip = page.getByRole('tooltip', { name: '저장하지 않은 내용은 사라집니다' });

      await section.getByRole('button', { name: '새로 고침' }).hover();
      await expect(tooltip).toBeVisible();
      await page.keyboard.press('Escape');
      await expect(tooltip).toBeHidden();
    });

    test('뜬 툴팁: axe 위반이 없고 툴팁 안에 조작 요소가 없다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'tooltip');
      await section.getByRole('button', { name: '공개로 바꾸기' }).focus();
      const tooltip = page.getByRole('tooltip', { name: '모든 사람이 볼 수 있게 됩니다' });
      await expect(tooltip).toBeVisible();

      await expect(tooltip.locator('a, button, input, select, textarea, [tabindex]')).toHaveCount(
        0,
      );
      await expectNoViolations(page);
    });

    test('구조: 버튼의 이름은 툴팁이 아니라 버튼이 갖는다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'tooltip')).toMatchAriaSnapshot(`
        - heading "툴팁" [level=2]
        - button "새로 고침"
        - button "공개로 바꾸기"
      `);
    });
  });
}
