import { expect, test } from '@playwright/test';
import { openCatalogue } from './components-helpers.ts';

/*
 * 본문 폭: `max-w-prose`가 Tailwind의 기본값(65ch)이 아니라 공개 토큰 `--container-prose`를 따르는지 실제 화면에서 본다.
 */

test.describe('공개 화면의 본문 폭', () => {
  test.beforeEach(async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 800 });
    await openCatalogue(page, 'public');
  });

  test('max-w-prose의 폭은 토큰의 값이고, 한 줄은 한글 40자 안팎이다', async ({ page }) => {
    const sample = page.locator('[data-prose-sample]');

    await expect(sample).toHaveCSS('max-width', '640px');
    // 줄마다 띄어쓰기를 뺀 글자 수. 글꼴마다 글자 폭이 다르고 어절 단위로 줄을 바꾸므로 범위로 본다. 마지막 줄은 짧으므로 뺀다
    const counts = await sample.evaluate((element) => {
      const text = element.firstChild as Text;
      const lines = new Map<number, number>();
      const range = document.createRange();
      for (let index = 0; index < text.length; index += 1) {
        if (/\s/.test(text.data[index] ?? '')) continue;
        range.setStart(text, index);
        range.setEnd(text, index + 1);
        const top = Math.round(range.getBoundingClientRect().top);
        lines.set(top, (lines.get(top) ?? 0) + 1);
      }
      return [...lines.values()].slice(0, -1);
    });
    expect(counts.length).toBeGreaterThan(0);
    for (const count of counts) {
      expect(count).toBeGreaterThanOrEqual(30);
      expect(count).toBeLessThanOrEqual(45);
    }
  });

  test('사이트가 --container-prose를 바꾸면 본문 폭이 달라지고, --max-width-prose로 전의 폭(65ch)을 쓸 수 있다', async ({
    page,
  }) => {
    const sample = page.locator('[data-prose-sample]');

    await page.addStyleTag({ content: ':root { --container-prose: 30rem; }' });
    await expect(sample).toHaveCSS('max-width', '480px');
    await page.addStyleTag({ content: ':root { --max-width-prose: 65ch; }' });
    await expect(sample).not.toHaveCSS('max-width', '480px');
  });
});
