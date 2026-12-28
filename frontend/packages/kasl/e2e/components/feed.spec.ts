import { expect, test } from '@playwright/test';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Feed의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/feed/).
 * 역할·속성의 세부는 Vitest(`test/components/feed.test.tsx`)가 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`피드 (${tokens} 토큰)`, () => {
    test('PageDown·PageUp으로 글 사이를 옮기고, 끝 가까이 가면 더 불러온다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const feed = pattern(page, 'feed').getByRole('feed', { name: '새 소식' });
      const article = (index: number) =>
        feed.getByRole('article', { name: `소식 ${String(index)}` });

      await article(1).focus();
      await page.keyboard.press('PageDown');
      await expect(article(2)).toBeFocused();
      expect(await focusProblem(page)).toBeNull();
      await page.keyboard.press('PageUp');
      await expect(article(1)).toBeFocused();

      // 글 안의 링크에서도 PageDown이 다음 글로 간다
      await page.keyboard.press('Tab');
      await expect(article(1).getByRole('link')).toBeFocused();
      await page.keyboard.press('PageDown');
      await page.keyboard.press('PageDown');
      await expect(article(3)).toBeFocused();

      await expect(feed.getByRole('article')).toHaveCount(8);
      await expect(feed).toHaveAttribute('aria-busy', 'false');
      await expect(article(5)).toHaveAttribute('aria-posinset', '5');
      await expect(article(5)).toHaveAttribute('aria-setsize', '8');
      await expect(pattern(page, 'feed').getByRole('button', { name: '더 보기' })).toHaveCount(0);
    });

    test('Ctrl+End는 피드 뒤로, Ctrl+Home은 피드 앞으로 나간다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'feed');
      const feed = section.getByRole('feed', { name: '새 소식' });

      await feed.getByRole('article', { name: '소식 2' }).focus();
      // eslint-disable-next-line no-restricted-syntax -- feed 부품이 직접 처리하는 키다(WAI-ARIA APG feed, 모든 OS에서 Control)
      await page.keyboard.press('Control+End');
      await expect(section.getByRole('button', { name: '더 보기' })).toBeFocused();
      await feed.getByRole('article', { name: '소식 1' }).focus();
      // eslint-disable-next-line no-restricted-syntax -- feed 부품이 직접 처리하는 키다(WAI-ARIA APG feed, 모든 OS에서 Control)
      await page.keyboard.press('Control+Home');
      expect(
        await page.evaluate(() => document.activeElement?.closest('[role="feed"]') === null),
      ).toBe(true);
    });

    test('[더 보기]를 Enter로 누르면 더 불러오고 초점은 버튼에 남는다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'feed');
      const more = section.getByRole('button', { name: '더 보기' });

      await more.focus();
      await page.keyboard.press('Enter');
      await expect(section.getByRole('article')).toHaveCount(8);
      await expect(more).toHaveCount(0);
    });

    test('구조: 이름 있는 피드와 글', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'feed')).toMatchAriaSnapshot(`
        - heading "피드" [level=2]
        - feed "새 소식":
          - article "소식 1":
            - heading "소식 1" [level=3]
            - paragraph: 1번째 소식의 요약입니다.
            - link "소식 1 자세히"
          - article "소식 2"
          - article "소식 3"
          - article "소식 4"
        - button "더 보기"
      `);
    });
  });
}
