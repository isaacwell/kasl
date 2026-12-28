import { type Page, expect, test } from '@playwright/test';
import { expectNoViolations } from './axe.ts';
import {
  TEXT_SPACING_CSS,
  TOKEN_SETS,
  clippedText,
  focusProblem,
  openCatalogue,
  smallTargets,
} from './components-helpers.ts';

/*
 * 기본 UI 부품 목록 전체에 대한 공통 검사. 부품을 더하면(`styleguide/components/registry.ts`) 저절로 검사 대상이 된다.
 * 같은 부품을 관리자 토큰(`/components`)과 공개 토큰(`/public.html`)으로 그려 둘 다 본다.
 * 부품마다의 키보드·ARIA 시나리오는 `e2e/components/<패턴>.spec.ts`에 있다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`${tokens} 토큰`, () => {
    for (const theme of ['light', 'dark'] as const) {
      test(`${theme} 테마: axe 위반이 없다`, async ({ page }) => {
        await openCatalogue(page, tokens, theme);

        await expectNoViolations(page);
      });
    }

    test('대비 증가(prefers-contrast: more), 어두운 테마: axe 위반이 없다', async ({ page }) => {
      await page.emulateMedia({ contrast: 'more' });
      await openCatalogue(page, tokens, 'dark');

      await expectNoViolations(page);
    });

    // axe는 돌리지 않는다: 시스템이 색을 정하고 Firefox는 배경색까지 바꿔 그려 axe의 대비 계산이 뜻이 없다
    test('Windows 대비 테마(forced-colors): Tab으로 지나는 요소마다 초점 표시가 보인다', async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);

      await expectFocusVisibleThroughCatalogue(page);
    });

    test('Tab으로 지나는 요소마다 초점 표시가 있고 가려지지 않는다 (6.1.2, WCAG 2.4.11)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);

      await expectFocusVisibleThroughCatalogue(page);
    });

    for (const width of [1280, 320]) {
      test(`조작 요소는 24×24px 이상이다 (화면 폭 ${String(width)}px, WCAG 2.5.8)`, async ({
        page,
      }) => {
        await page.setViewportSize({ width, height: 900 });
        await openCatalogue(page, tokens);

        expect(await smallTargets(page)).toEqual([]);
      });
    }

    test('좁은 화면(320px)에서 가로 스크롤이 없다 (WCAG 1.4.10)', async ({ page }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openCatalogue(page, tokens);

      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(overflow).toBeLessThanOrEqual(0);
    });

    test('글자 간격을 늘려도 잘리는 글이 없다 (WCAG 1.4.12)', async ({ page }) => {
      await openCatalogue(page, tokens);
      await page.addStyleTag({ content: TEXT_SPACING_CSS });

      expect(await clippedText(page)).toEqual([]);
    });
  });
}

/** 부품 목록의 처음부터 Tab을 눌러 가며 초점 표시와 가림을 본다 */
async function expectFocusVisibleThroughCatalogue(page: Page): Promise<void> {
  // 부품 목록 전체를 Tab 한 번에 한 요소씩 지나므로(한 걸음에 브라우저 왕복 셋) 걸리는 시간이 부품 수에 비례한다.
  // 기본 제한 시간(30초)으로는 모자랄 수 있어 세 배로 둔다
  test.slow();
  await page.locator('[data-pattern]').first().locator('h2').click();
  const problems: string[] = [];
  // 목록 밖으로 나갈 때까지 돈다. 한도는 끝없이 돌지 않게 하는 안전장치라, 닿으면 뒤쪽 부품을 못 본 것이므로 실패로 둔다
  const limit = 500;
  let left = false;
  // 피드는 끝 가까운 글에 초점이 오면 글을 더 불러온다(견본은 300ms 뒤). 불러오는 동안 Tab으로 피드를 떠나면
  // 새 글이 초점 받은 요소 위에 끼어 그 요소를 아래로 밀어낸다. 언제 끼어드는지가 Tab 속도에 달리지 않게,
  // 불러오기(aria-busy)가 끝난 뒤에 다음 Tab을 누른다
  const busy = page.locator('[data-pattern] [aria-busy="true"]');
  for (let step = 0; step < limit; step += 1) {
    await expect(busy).toHaveCount(0);
    await page.keyboard.press('Tab');
    const inside = await page.evaluate(
      () => document.activeElement?.closest('[data-pattern]') !== null,
    );
    if (!inside) {
      left = true;
      break;
    }
    const problem = await focusProblem(page);
    if (problem !== null) problems.push(problem);
  }
  expect(
    left,
    `Tab ${limit}번 안에 부품 목록을 다 지나지 못했습니다(화면의 부품이 늘었으면 한도를 늘리세요)`,
  ).toBe(true);
  expect(problems).toEqual([]);
}
