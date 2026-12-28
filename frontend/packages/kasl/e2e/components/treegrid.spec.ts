import { expect, test } from '@playwright/test';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Treegrid의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/treegrid/).
 * 행과 칸이 모두 초점을 받는다(행 초점). 세부 규칙은 Vitest(`test/components/treegrid.test.tsx`)가 본다.
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`트리 그리드 (${tokens} 토큰)`, () => {
    test('Tab으로 첫 행에 들어오고, 화살표로 행을 펼치고 접으며 행과 칸 사이를 옮긴다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'treegrid');
      const row = (name: string) => section.getByRole('row', { name: new RegExp(`^${name}`) });
      const cell = (name: string) => section.getByRole('gridcell', { name, exact: true });

      // 구역 제목을 Tab의 출발점으로 삼는다(관리자 화면의 <main>은 tabindex=-1이라 제목을 누르면 Chromium은 <main>에 초점을 준다)
      await section.getByRole('heading', { level: 2 }).evaluate((heading) => {
        heading.setAttribute('tabindex', '-1');
        heading.focus();
      });
      await page.keyboard.press('Tab');
      const first = row('모임 장소가 바뀌었나요?');
      await expect(first).toBeFocused();
      // 행에도 초점 표시가 그려지고 가려지지 않는다
      expect(await focusProblem(page)).toBeNull();
      await expect(first).toHaveAttribute('aria-expanded', 'true');

      await page.keyboard.press('ArrowLeft');
      await expect(first).toHaveAttribute('aria-expanded', 'false');
      await page.keyboard.press('ArrowRight');
      await expect(first).toHaveAttribute('aria-expanded', 'true');
      await expect(first).toBeFocused();
      await page.keyboard.press('ArrowDown');
      const reply = row('본관 2층으로 옮겼습니다');
      await expect(reply).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await page.keyboard.press('ArrowDown');
      await expect(row('고맙습니다')).toBeFocused();
      await page.keyboard.press('ArrowLeft');
      await expect(reply).toBeFocused();

      // 열린 행에서 오른쪽은 첫 칸으로, 칸에서는 이웃 칸으로, 첫 칸에서 왼쪽은 행으로
      await page.keyboard.press('ArrowRight');
      await expect(cell('본관 2층으로 옮겼습니다')).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await expect(cell('사무국')).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await expect(cell('김민수').nth(1)).toBeFocused();
      await page.keyboard.press('Home');
      await expect(cell('고맙습니다')).toBeFocused();
      await page.keyboard.press('ArrowLeft');
      await expect(row('고맙습니다')).toBeFocused();
      await page.keyboard.press('End');
      await expect(row('주차할 곳이 있나요?')).toBeFocused();
    });

    test('Enter는 부모 행을 펼치고 접는다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'treegrid');
      const fee = section.getByRole('row', { name: /^회비 영수증/ });

      await fee.focus();
      await page.keyboard.press('Enter');
      await expect(fee).toHaveAttribute('aria-expanded', 'true');
      await expect(section.getByRole('row', { name: /^메일로 보내 드렸습니다/ })).toBeVisible();
      await page.keyboard.press('Enter');
      await expect(fee).toHaveAttribute('aria-expanded', 'false');
      await expect(section.getByRole('row', { name: /^메일로 보내 드렸습니다/ })).toHaveCount(0);
    });

    test('구조: 열 제목, 행의 단계와 펼침이 읽힌다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'treegrid')).toMatchAriaSnapshot(`
        - heading "트리 그리드" [level=2]
        - treegrid "묻고 답하기":
          - row "제목 쓴 사람 날짜":
            - columnheader "제목"
            - columnheader "쓴 사람"
            - columnheader "날짜"
          - row "모임 장소가 바뀌었나요? 김민수 12월 1일" [expanded]:
            - gridcell "모임 장소가 바뀌었나요?"
            - gridcell "김민수"
            - gridcell "12월 1일"
          - row "본관 2층으로 옮겼습니다 사무국 12월 1일":
            - gridcell "본관 2층으로 옮겼습니다"
            - gridcell "사무국"
            - gridcell "12월 1일"
          - row "회비 영수증을 받을 수 있나요? 이서연 11월 28일":
            - gridcell "회비 영수증을 받을 수 있나요?"
            - gridcell "이서연"
            - gridcell "11월 28일"
          - row "주차할 곳이 있나요? 박지훈 11월 27일":
            - gridcell "주차할 곳이 있나요?"
            - gridcell "박지훈"
            - gridcell "11월 27일"
      `);
      await expect(
        pattern(page, 'treegrid').getByRole('row', { name: /^본관 2층/ }),
      ).toHaveAttribute('aria-level', '2');
    });
  });
}
