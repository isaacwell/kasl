import { expect, test } from '@playwright/test';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Slider (Multi-Thumb)의 키보드 표를 실제 브라우저 키 입력으로 본다
 * (https://www.w3.org/WAI/ARIA/apg/patterns/slider-multithumb/). 끌기와 막대 누르기도 본다(WCAG 2.5.7의 대안 확인).
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`범위 슬라이더 (${tokens} 토큰)`, () => {
    test('Tab은 낮은 손잡이 → 높은 손잡이 순서이고, 화살표·PageUp·PageDown·Home·End로 값을 바꾼다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'slider-multi');
      const low = section.getByRole('slider', { name: '최저 참가비' });
      const high = section.getByRole('slider', { name: '최고 참가비' });

      await low.focus();
      expect(await focusProblem(page)).toBeNull();
      await page.keyboard.press('ArrowRight');
      await expect(low).toHaveAttribute('aria-valuenow', '11000');
      await expect(low).toHaveAttribute('aria-valuetext', '11,000원');
      await page.keyboard.press('PageUp');
      await expect(low).toHaveAttribute('aria-valuenow', '21000');
      await page.keyboard.press('End');
      await expect(low).toHaveAttribute('aria-valuenow', '50000');
      await expect(section.getByText('50,000원 ~ 50,000원')).toBeVisible();

      await page.keyboard.press('Tab');
      await expect(high).toBeFocused();
      await expect(high).toHaveAttribute('aria-valuemin', '50000');
      await page.keyboard.press('Home');
      await expect(high).toHaveAttribute('aria-valuenow', '50000');
      await page.keyboard.press('End');
      await expect(high).toHaveAttribute('aria-valuenow', '100000');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('PageDown');
      await expect(high).toHaveAttribute('aria-valuenow', '89000');
      await expect(low).toHaveAttribute('aria-valuemax', '89000');
    });

    test('손잡이를 끌거나 막대를 누르면 값이 바뀐다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'slider-multi');
      const low = section.getByRole('slider', { name: '최저 참가비' });
      const high = section.getByRole('slider', { name: '최고 참가비' });
      const rail = low.locator('..');
      await rail.scrollIntoViewIfNeeded();
      const box = (await rail.boundingBox())!;
      const at = (ratio: number) => box.x + box.width * ratio;
      const y = box.y + box.height / 2;

      const thumb = (await high.boundingBox())!;
      await page.mouse.move(thumb.x + thumb.width / 2, thumb.y + thumb.height / 2);
      await page.mouse.down();
      await page.mouse.move(at(0.8), y, { steps: 5 });
      await page.mouse.up();
      await expect(high).toHaveAttribute('aria-valuenow', '80000');
      await expect(high).toBeFocused();

      await page.mouse.click(at(0), y);
      await expect(low).toHaveAttribute('aria-valuenow', '0');
      await expect(low).toBeFocused();
    });

    test('구조: 묶음 이름과 손잡이마다 이름·값', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'slider-multi')).toMatchAriaSnapshot(`
        - heading "범위 슬라이더" [level=2]
        - text: 참가비 범위
        - group "참가비 범위":
          - slider "최저 참가비"
          - slider "최고 참가비"
        - paragraph: /화살표로 1,000원씩/
      `);
    });
  });
}
