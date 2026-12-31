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

/** 테마를 바꾸면 버튼의 색이 전환되는 화면. 버튼은 닫힌 `<details>` 안과 밖에 하나씩 있다. */
async function openWithTransitions(page: Page): Promise<void> {
  await page.setContent(`<!doctype html>
    <html lang="ko">
      <head>
        <title>전환 견본</title>
        <style>
          :root { color-scheme: light dark; }
          body, button { color: light-dark(#111, #eee); background: light-dark(#fff, #222); }
          button { min-width: 44px; min-height: 44px; transition: color 150ms, background-color 150ms; }
        </style>
      </head>
      <body><main>
        <h1>전환 견본</h1>
        <button type="button">표시된 버튼</button>
        <details><summary>상세 조건</summary><button type="button">접힌 버튼</button></details>
      </main></body>
    </html>`);
}

test('닫힌 details 안에서 시작하지 않는 전환은 기다리지 않는다', async ({ page }) => {
  await openWithTransitions(page);
  await expectNoViolationsInThemes(page);
});

test('끝나지 않는 애니메이션이 있으면 멈추지 않고 무엇이 끝나지 않았는지 알리며 실패한다', async ({
  page,
}) => {
  await openWithTransitions(page);
  await page.evaluate(() => {
    const animation = document
      .querySelector('main > button')
      ?.animate([{ opacity: 0.5 }, { opacity: 1 }], { duration: 500, id: '되감는 견본' });
    setInterval(() => {
      if (animation) animation.currentTime = 0;
    }, 50);
  });
  await expect(expectNoViolationsInThemes(page)).rejects.toThrow(
    /애니메이션이 끝나지 않아[^\n]*visibilityState: visible[\s\S]*되감는 견본: <button>/,
  );
});
