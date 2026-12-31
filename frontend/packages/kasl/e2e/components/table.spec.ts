import { type Locator, expect, test } from '@playwright/test';
import {
  TOKEN_SETS,
  focusPatternStart,
  focusProblem,
  openCatalogue,
  pattern,
} from '../components-helpers.ts';

/*
 * APG Table (https://www.w3.org/WAI/ARIA/apg/patterns/table/): 기본 요소 표의 구조와,
 * 좁은 화면에서 표 상자 안에서만 가로로 스크롤하는지(WCAG 1.4.10)를 실제 너비로 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`표 (${tokens} 토큰)`, () => {
    test('표 제목이 표의 이름이고, 열 제목과 행 제목이 있다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'table')).toMatchAriaSnapshot(`
        - heading "표" [level=2]
        - table "2026년 상반기 모임 일정":
          - caption: 2026년 상반기 모임 일정
          - rowgroup:
            - row "날짜 모임 장소 진행 정원(명) 참가비":
              - columnheader "날짜"
              - columnheader "모임"
              - columnheader "장소"
              - columnheader "진행"
              - columnheader "정원(명)"
              - columnheader "참가비"
          - rowgroup:
            - row "1월 10일 새해 계획 세우기 본관 2층 회의실 김하늘 30 무료":
              - rowheader "1월 10일"
              - cell "새해 계획 세우기"
              - cell "본관 2층 회의실"
              - cell "김하늘"
              - cell "30"
              - cell "무료"
            - row /2월 14일/
            - row /3월 7일/
      `);
    });

    test('넓은 화면에서는 표 상자가 초점을 받지 않는다 (넘치지 않으면 Tab이 멈추지 않는다)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const box = pattern(page, 'table').locator('[data-kasl-table-box]');

      await expect(box).not.toHaveAttribute('tabindex');
      await expect(box).not.toHaveAttribute('role');
    });

    test('좁은 화면(320px): 표 상자 안에서만 가로로 스크롤하고, 상자는 표 제목의 region으로 초점을 받아 화살표로 스크롤한다', async ({
      page,
    }) => {
      await page.setViewportSize({ width: 320, height: 800 });
      await openCatalogue(page, tokens);
      const section = pattern(page, 'table');
      const box = section.getByRole('region', { name: '2026년 상반기 모임 일정' });

      await expect(box).toHaveAttribute('tabindex', '0');
      const pageOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
      );
      expect(pageOverflow).toBeLessThanOrEqual(0);
      expect(await box.evaluate((element) => element.scrollWidth > element.clientWidth)).toBe(true);

      await focusPatternStart(page, 'table');
      await page.keyboard.press('Tab');
      await expect(box).toBeFocused();
      expect(await focusProblem(page)).toBeNull();
      await page.keyboard.press('ArrowRight');
      await page.keyboard.press('ArrowRight');
      await expect.poll(() => box.evaluate((element) => element.scrollLeft)).toBeGreaterThan(0);
    });

    test('좁은 화면(360px): nowrap을 지정한 열은 한 줄이고, 나머지 열도 한 글자씩 나뉘지 않는다', async ({
      page,
    }) => {
      await page.setViewportSize({ width: 360, height: 800 });
      await openCatalogue(page, tokens);
      const row = pattern(page, 'table').getByRole('row', { name: /새해 계획 세우기/ });
      /** 칸의 글이 그려진 줄 수와 가장 넓은 줄의 폭(px) */
      const lines = (cell: Locator) =>
        cell.evaluate((element) => {
          const range = document.createRange();
          range.selectNodeContents(element);
          const boxes = [...range.getClientRects()];
          return {
            count: new Set(boxes.map((box) => Math.round(box.top))).size,
            width: Math.max(...boxes.map((box) => box.width)),
            fontSize: Number.parseFloat(getComputedStyle(element).fontSize),
          };
        });

      for (const cell of [
        row.getByRole('rowheader', { name: '1월 10일' }),
        row.getByRole('cell', { name: '김하늘' }),
        row.getByRole('cell', { name: '무료' }),
      ]) {
        expect((await lines(cell)).count).toBe(1);
      }
      const title = await lines(row.getByRole('cell', { name: '새해 계획 세우기' }));
      expect(title.width).toBeGreaterThan(title.fontSize * 1.5);
    });
  });
}
