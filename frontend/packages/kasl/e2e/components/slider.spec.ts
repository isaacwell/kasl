import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Slider의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/slider/).
 * 기본 요소 `<input type="range">`라 키 처리는 브라우저가 한다. 여기서는 그 동작과 보이는 값 글이 따라가는지 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`슬라이더 (${tokens} 토큰)`, () => {
    test('화살표·Home·End로 값을 바꾸고 보이는 값 글이 따라간다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'slider');
      const size = section.getByRole('slider', { name: '글자 크기' });
      const shown = section.locator('output').first();

      await size.focus();
      await page.keyboard.press('ArrowRight');
      await expect(size).toHaveValue('110');
      await expect(size).toHaveAttribute('aria-valuetext', '110%');
      await expect(shown).toHaveText('110%');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowLeft');
      await expect(size).toHaveValue('90');
      await page.keyboard.press('End');
      await expect(shown).toHaveText('200%');
      await page.keyboard.press('Home');
      await expect(shown).toHaveText('80%');
      await expect(size).toBeFocused();
    });

    test('손잡이는 24×24px 이상이다 (WCAG 2.5.8)', async ({ page }) => {
      await openCatalogue(page, tokens);
      const size = pattern(page, 'slider').getByRole('slider', { name: '글자 크기' });

      const box = await size.boundingBox();
      expect(box?.height).toBeGreaterThanOrEqual(24);
    });

    test('손잡이는 세로 알약이고 초점 선은 손잡이를 따른다', async ({ page }) => {
      await openCatalogue(page, tokens);
      // 손잡이 의사 요소는 계산 스타일로 읽을 수 없어, 그 엔진이 읽은 손잡이 규칙(크기, 초점의 둘레)을 스타일시트에서 찾는다
      const rules = await page.evaluate(() => {
        const found: { selector: string; width: string; height: string; shadow: string }[] = [];
        const walk = (list: CSSRuleList) => {
          for (const rule of list) {
            if (rule instanceof CSSStyleRule && rule.selectorText.includes('kasl-range')) {
              found.push({
                selector: rule.selectorText,
                width: rule.style.width,
                height: rule.style.height,
                shadow: rule.style.boxShadow,
              });
            }
            if ('cssRules' in rule) walk((rule as CSSGroupingRule).cssRules);
          }
        };
        for (const sheet of document.styleSheets) walk(sheet.cssRules);
        return found;
      });
      const thumb = rules.find(
        (rule) =>
          /range-thumb|slider-thumb/.test(rule.selector) &&
          !rule.selector.includes(':hover') &&
          rule.width !== '',
      );
      expect(thumb).toMatchObject({ width: '14px', height: '28px' });
      const focus = rules.find((rule) =>
        /focus-visible::-(?:webkit-slider|moz-range)-thumb/.test(rule.selector),
      );
      expect(focus?.shadow).toContain('2px');
      const size = pattern(page, 'slider').getByRole('slider', { name: '글자 크기' });
      await size.focus();
      expect(await size.evaluate((input) => input.matches(':focus-visible'))).toBe(true);
    });

    test('구조: 레이블과 값', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'slider')).toMatchAriaSnapshot(`
        - heading "슬라이더" [level=2]
        - text: 글자 크기
        - slider "글자 크기": "100"
        - text: 음량
        - slider "음량": "7"
        - paragraph: 0은 소리 없음입니다.
      `);
    });
  });
}
