import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Breadcrumb (https://www.w3.org/WAI/ARIA/apg/patterns/breadcrumb/): 키보드 규칙은 링크의 기본 동작뿐이다.
 * 구조와 좁은 화면의 줄 바꿈을 실제 브라우저로 본다. 역할·속성의 세부는 `test/components/breadcrumb.test.tsx`.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`브레드크럼 (${tokens} 토큰)`, () => {
    test('nav 랜드마크 안의 순서 있는 목록이고, 마지막 항목이 지금 페이지다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'breadcrumb')).toMatchAriaSnapshot(`
        - heading "브레드크럼" [level=2]
        - navigation "현재 위치":
          - list:
            - listitem:
              - link "홈"
            - listitem:
              - link "소식"
            - listitem:
              - link "공지사항"
            - listitem: 2026년 정기 총회 안내
      `);
      await expect(pattern(page, 'breadcrumb').getByText('2026년 정기 총회 안내')).toHaveAttribute(
        'aria-current',
        'page',
      );
    });

    test('Tab은 링크만 차례로 지나고 지금 페이지(글자)에는 멈추지 않는다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const nav = pattern(page, 'breadcrumb').getByRole('navigation');

      await nav.getByRole('link', { name: '홈' }).focus();
      await page.keyboard.press('Tab');
      await expect(nav.getByRole('link', { name: '소식' })).toBeFocused();
      await page.keyboard.press('Tab');
      await expect(nav.getByRole('link', { name: '공지사항' })).toBeFocused();
      await page.keyboard.press('Tab');
      await expect(nav.getByRole('link', { name: '공지사항' })).not.toBeFocused();
      expect(await nav.evaluate((element) => element.contains(document.activeElement))).toBe(false);
    });

    test('좁은 화면(320px)에서는 줄을 바꾸고 넘치지 않는다 (WCAG 1.4.10)', async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openCatalogue(page, tokens);
      const list = pattern(page, 'breadcrumb').getByRole('list');

      const overflow = await list.evaluate((element) => element.scrollWidth - element.clientWidth);
      expect(overflow).toBeLessThanOrEqual(0);
    });
  });
}
