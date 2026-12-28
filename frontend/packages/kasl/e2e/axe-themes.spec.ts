import { type Page, expect, test } from '@playwright/test';
import { expectNoViolationsInThemes } from './axe.ts';

/*
 * 사이트의 실제 서버 E2E가 쓰는 `expectNoViolationsInThemes`: 어느 테마를 검사할지 화면의 `color-scheme`으로 정한다.
 * 어두운 테마에서만 대비가 모자란 화면으로 본다.
 */
async function openLowContrastInDark(page: Page, colorScheme: string): Promise<void> {
  await page.setContent(`<!doctype html>
    <html lang="ko">
      <head>
        <title>테마 견본</title>
        <style>
          :root { color-scheme: ${colorScheme}; }
          body { color: light-dark(#111, #333); background: light-dark(#fff, #222); }
        </style>
      </head>
      <body><main><h1>테마 견본</h1><p>어두운 테마에서만 흐린 글</p></main></body>
    </html>`);
}

test('두 테마를 쓰는 화면은 어두운 테마에만 있는 위반도 찾고, 밝은 테마로 돌려놓는다', async ({
  page,
}) => {
  await openLowContrastInDark(page, 'light dark');
  await expect(expectNoViolationsInThemes(page)).rejects.toThrow(
    /어두운 테마의 axe 위반[\s\S]*color-contrast/,
  );
  await expect(page.locator('body')).toHaveCSS('background-color', 'rgb(255, 255, 255)');
});

test('밝은 테마만 쓰는 화면은 밝은 테마만 본다', async ({ page }) => {
  await openLowContrastInDark(page, 'light');
  await expectNoViolationsInThemes(page);
});
