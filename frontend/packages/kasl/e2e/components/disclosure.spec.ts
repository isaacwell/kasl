import { expect, test } from '@playwright/test';
import { TOKEN_SETS, chevronTransform, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Disclosure의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/disclosure/).
 * 역할·속성의 세부와 상태 규칙은 Vitest(`test/components/disclosure.test.tsx`)가 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`디스클로저 (${tokens} 토큰)`, () => {
    test('Enter와 Space로 펼치고 접으며, 초점은 버튼에 남고 Tab은 펼친 내용 뒤로 간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'disclosure');
      const refund = section.getByRole('button', { name: '환불 규정 자세히 보기' });
      const body = section.getByText('행사 7일 전까지 취소하면 전액을 돌려 드립니다.');

      await expect(body).toBeHidden();
      await refund.focus();
      await page.keyboard.press('Enter');
      await expect(refund).toHaveAttribute('aria-expanded', 'true');
      await expect(body).toBeVisible();
      await expect(refund).toBeFocused();

      await page.keyboard.press('Space');
      await expect(refund).toHaveAttribute('aria-expanded', 'false');
      await expect(body).toBeHidden();
      await expect(refund).toBeFocused();

      await page.keyboard.press('Tab');
      await expect(section.getByRole('button', { name: '준비물' })).toBeFocused();
    });

    test('열린 화살표는 LTR·RTL 모두 아래(⌄)를 가리킨다: RTL은 뒤집은 뒤 -90°', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const icon = pattern(page, 'disclosure')
        .getByRole('button', { name: '준비물' })
        .locator('svg');

      expect(await chevronTransform(page, icon, 'ltr')).toEqual({ rotate: '90deg', scale: 'none' });
      expect(await chevronTransform(page, icon, 'rtl')).toEqual({
        rotate: '-90deg',
        scale: '-1 1',
      });
    });

    test('구조: 버튼과 그 바로 뒤의 내용', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'disclosure')).toMatchAriaSnapshot(`
        - heading "디스클로저" [level=2]
        - button "환불 규정 자세히 보기"
        - button "준비물" [expanded]
        - paragraph: 신분증과 필기도구를 가져오세요.
      `);
    });
  });
}
