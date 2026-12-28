import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';
import {
  expectForcedStateMark,
  expectNoForcedStateMark,
  expectNormalFill,
} from '../forced-colors.ts';

/*
 * APG Grid의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/grid/).
 * 역할·속성의 세부와 상태 규칙은 Vitest(`test/components/grid.test.tsx`)가 본다.
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`그리드 (${tokens} 토큰)`, () => {
    test('Tab은 그리드에 한 번 멈추고, 화살표·Home·End·Ctrl+Home·Ctrl+End로 칸을 옮긴다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const grid = pattern(page, 'grid').getByRole('grid', { name: '좌석 고르기' });
      const cell = (name: string) => grid.getByRole('gridcell', { name, exact: true });

      // 구역 제목을 Tab의 출발점으로 삼는다(관리자 화면의 <main>은 tabindex=-1이라 제목을 누르면 Chromium은 <main>에 초점을 준다)
      await pattern(page, 'grid')
        .getByRole('heading', { level: 2 })
        .evaluate((heading) => {
          heading.setAttribute('tabindex', '-1');
          heading.focus();
        });
      await page.keyboard.press('Tab');
      await expect(grid.getByRole('rowheader', { name: 'A줄' })).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await expect(cell('A1')).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await expect(cell('B1')).toBeFocused();
      await page.keyboard.press('End');
      await expect(cell('B4')).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await expect(cell('B4')).toBeFocused();
      // eslint-disable-next-line no-restricted-syntax -- grid 부품이 직접 처리하는 키다(WAI-ARIA APG grid, 모든 OS에서 Control)
      await page.keyboard.press('Control+End');
      await expect(cell('C4')).toBeFocused();
      await page.keyboard.press('PageUp');
      await expect(cell('A4')).toBeFocused();
      // eslint-disable-next-line no-restricted-syntax -- grid 부품이 직접 처리하는 키다(WAI-ARIA APG grid, 모든 OS에서 Control)
      await page.keyboard.press('Control+Home');
      await expect(grid.getByRole('rowheader', { name: 'A줄' })).toBeFocused();

      // 다음 Tab은 그리드를 떠나고, Shift+Tab으로 돌아오면 머물던 칸이다
      await page.keyboard.press('Tab');
      expect(
        await page.evaluate(
          () => document.activeElement?.closest('[aria-label="좌석 고르기"]') === null,
        ),
      ).toBe(true);
      await page.keyboard.press('Shift+Tab');
      await expect(grid.getByRole('rowheader', { name: 'A줄' })).toBeFocused();
    });

    test('다중 선택: Space는 고름을 바꾸고, 찬 자리(쓸 수 없는 칸)는 고르지 않는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const grid = pattern(page, 'grid').getByRole('grid', { name: '좌석 고르기' });
      const cell = (name: string) => grid.getByRole('gridcell', { name, exact: true });

      await expect(cell('A2')).toHaveAttribute('aria-selected', 'true');
      await cell('A3').focus();
      await page.keyboard.press('Space');
      await expect(cell('A3')).toHaveAttribute('aria-selected', 'true');
      await page.keyboard.press('ArrowLeft');
      await page.keyboard.press('Space');
      await expect(cell('A2')).toHaveAttribute('aria-selected', 'false');
      await page.keyboard.press('ArrowDown');
      await expect(cell('B2 찬 자리')).toBeFocused();
      await page.keyboard.press('Space');
      await expect(cell('B2 찬 자리')).toHaveAttribute('aria-selected', 'false');
      await expect(cell('B2 찬 자리')).toHaveAttribute('aria-disabled', 'true');
    });

    test('칸 안의 링크가 초점을 받고 Enter로 따라간다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const grid = pattern(page, 'grid').getByRole('grid', { name: '회의 자료 다운로드' });

      await grid.getByRole('gridcell', { name: '10월', exact: true }).focus();
      await page.keyboard.press('ArrowRight');
      const link = grid.getByRole('link', { name: '10월 안건' });
      await expect(link).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await expect(grid.getByRole('link', { name: '11월 안건' })).toBeFocused();
      await page.keyboard.press('Enter');
      await expect(page).toHaveURL(/#11월-agenda$|#11%EC%9B%94-agenda$/);
    });

    test('구조: 행·열 제목과 고른 칸이 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'grid').getByRole('grid', { name: '좌석 고르기' }))
        .toMatchAriaSnapshot(`
        - grid "좌석 고르기":
          - rowgroup:
            - row "줄 1번 2번 3번 4번":
              - columnheader "줄"
              - columnheader "1번"
              - columnheader "2번"
              - columnheader "3번"
              - columnheader "4번"
          - rowgroup:
            - row "A줄 A1 A2 A3 A4":
              - rowheader "A줄"
              - gridcell "A1"
              - gridcell "A2" [selected]
              - gridcell "A3"
              - gridcell "A4"
            - row /B줄/:
              - rowheader "B줄"
              - gridcell "B1"
              - gridcell "B2 찬 자리" [disabled]
              - gridcell "B3"
              - gridcell "B4"
            - row /C줄/:
              - rowheader "C줄"
              - gridcell "C1"
              - gridcell "C2"
              - gridcell "C3 찬 자리" [disabled]
              - gridcell "C4"
      `);
    });

    test('Windows 대비 테마(forced-colors)에서 고른 칸은 채우지 않고 칸 안쪽의 Highlight 테두리, 체크 표시, 굵은 글자로 보인다', async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      const grid = pattern(page, 'grid').getByRole('grid', { name: '좌석 고르기' });
      const selected = grid.getByRole('gridcell', { name: 'A2', exact: true });
      await expect(selected).toHaveAttribute('aria-selected', 'true');

      // 표시는 칸 안쪽에 그리는 둥근 상자(::before)다. 초점 선(칸 안쪽 2px)과 겹치지 않는다
      await expectForcedStateMark(selected, { box: '::before', weight: 700 });
      await expect(selected.locator('svg')).toBeVisible();
      // 고르지 않은 칸에는 그 테두리가 없다
      await expectNoForcedStateMark(grid.getByRole('gridcell', { name: 'A1', exact: true }), {
        box: '::before',
      });

      // 평소 모양(대표 색 채움)은 그대로다
      await page.emulateMedia({ forcedColors: 'none' });
      await expectNormalFill(selected, { box: '::before' });
    });
  });
}
