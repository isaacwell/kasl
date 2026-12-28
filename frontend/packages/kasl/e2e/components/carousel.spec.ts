import { expect, test } from '@playwright/test';
import { TOKEN_SETS, focusPatternStart, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Carousel(기본형)과 KWCAG 6.2.2(자동 넘김 정지)를 실제 브라우저로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/carousel/).
 * 시간은 Playwright의 가짜 시계로 넘겨 자동 넘김을 기다리지 않는다(불안정한 대기를 두지 않는다).
 */

const INTERVAL = 5000;

for (const tokens of TOKEN_SETS) {
  test.describe(`캐러셀 (${tokens} 토큰)`, () => {
    test.beforeEach(async ({ page }) => {
      await page.clock.install();
      // 포인터가 캐러셀 위에 있으면 멈추므로 화면 구석에 둔다
      await page.mouse.move(0, 0);
    });

    test('자동으로 넘어가고, Tab이 정지 버튼에 먼저 닿으며 초점이 안에 있는 동안 멈춘다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const carousel = pattern(page, 'carousel').getByRole('region', { name: '주요 소식' });
      const slide = (name: string) => carousel.getByRole('group', { name });

      await expect(slide('1 / 3')).toBeVisible();
      await page.clock.runFor(INTERVAL);
      await expect(slide('2 / 3')).toBeVisible();

      await focusPatternStart(page, 'carousel');
      await page.keyboard.press('Tab');
      await expect(carousel.getByRole('button', { name: '자동 넘김 정지' })).toBeFocused();
      await page.clock.runFor(INTERVAL * 3);
      await expect(slide('2 / 3')).toBeVisible();
    });

    test('정지 버튼(Enter)은 자동 넘김을 멈추고 이름이 "시작"으로 바뀐다. 이전·다음(Space)은 슬라이드를 옮긴다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const carousel = pattern(page, 'carousel').getByRole('region', { name: '주요 소식' });
      const stop = carousel.getByRole('button', { name: '자동 넘김 정지' });

      await stop.focus();
      await page.keyboard.press('Enter');
      const start = carousel.getByRole('button', { name: '자동 넘김 시작' });
      await expect(start).toBeFocused();
      await expect(carousel.locator('[aria-live]')).toHaveAttribute('aria-live', 'polite');

      await page.keyboard.press('Tab');
      await page.keyboard.press('Tab');
      await expect(carousel.getByRole('button', { name: '다음' })).toBeFocused();
      await page.keyboard.press('Space');
      await expect(carousel.getByRole('group', { name: '2 / 3' })).toBeVisible();
      await expect(carousel.getByText('2 / 3', { exact: true })).toBeVisible();
      await page.keyboard.press('Shift+Tab');
      await page.keyboard.press('Space');
      await page.keyboard.press('Space');
      await expect(carousel.getByRole('group', { name: '3 / 3' })).toBeVisible();

      // 초점이 떠나도 사용자가 멈춘 것은 그대로다
      await page.locator('body').click({ position: { x: 1, y: 1 } });
      await page.clock.runFor(INTERVAL * 3);
      await expect(carousel.getByRole('group', { name: '3 / 3' })).toBeVisible();
    });

    test('구조: 이름 있는 슬라이드 쇼, 정지·이전·다음 버튼, 지금 슬라이드', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'carousel')).toMatchAriaSnapshot(`
        - heading "캐러셀" [level=2]
        - region "주요 소식":
          - button "자동 넘김 정지"
          - button "이전"
          - button "다음"
          - paragraph: 1 / 3
          - group "1 / 3":
            - heading "정기 총회" [level=3]
            - paragraph: 12월 20일 오후 2시, 본관 강당에서 열립니다.
      `);
    });
  });
}
