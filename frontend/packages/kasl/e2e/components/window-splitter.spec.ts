import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Window Splitter의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/windowsplitter/).
 * 역할·속성의 세부와 값 규칙은 Vitest(`test/components/window-splitter.test.tsx`)가 본다.
 * 공통 검사(axe, 24×24px, 초점 표시, 1.4.10·1.4.12, Windows 대비 테마)는 `e2e/components.spec.ts`가 모든 부품에 한다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`분할 막대 (${tokens} 토큰)`, () => {
    test('세로 막대: 좌·우 화살표로 첫째 창의 폭을 바꾸고, Home·End로 끝까지, Enter로 접고 되돌린다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'window-splitter');
      const bar = section.getByRole('separator', { name: '글 목록' });
      const pane = section.getByText('송년 모임 안내');
      const width = async () => (await pane.boundingBox())?.width ?? 0;

      await bar.focus();
      await expect(bar).toHaveAttribute('aria-valuenow', '40');
      const before = await width();
      await page.keyboard.press('ArrowRight');
      await expect(bar).toHaveAttribute('aria-valuenow', '45');
      expect(await width()).toBeGreaterThan(before);
      await page.keyboard.press('ArrowLeft');
      await page.keyboard.press('ArrowLeft');
      await expect(bar).toHaveAttribute('aria-valuenow', '35');
      // 세로 막대는 위·아래 화살표를 쓰지 않는다
      await page.keyboard.press('ArrowUp');
      await expect(bar).toHaveAttribute('aria-valuenow', '35');

      await page.keyboard.press('Enter');
      await expect(bar).toHaveAttribute('aria-valuenow', '0');
      await expect(pane).toBeHidden();
      await expect(bar).toBeFocused();
      await page.keyboard.press('Enter');
      await expect(bar).toHaveAttribute('aria-valuenow', '35');
      await expect(pane).toBeVisible();

      await page.keyboard.press('End');
      await expect(bar).toHaveAttribute('aria-valuenow', '100');
      await page.keyboard.press('PageDown');
      await expect(bar).toHaveAttribute('aria-valuenow', '80');
    });

    test('가로 막대: 아래 화살표는 막대를 내려 위 창을 키우고, 위 화살표는 줄인다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const bar = pattern(page, 'window-splitter').getByRole('separator', { name: '문서' });

      await bar.focus();
      await expect(bar).toHaveAttribute('aria-orientation', 'horizontal');
      await page.keyboard.press('ArrowDown');
      await expect(bar).toHaveAttribute('aria-valuenow', '65');
      await page.keyboard.press('ArrowUp');
      await page.keyboard.press('ArrowUp');
      await expect(bar).toHaveAttribute('aria-valuenow', '55');
      await page.keyboard.press('ArrowRight');
      await expect(bar).toHaveAttribute('aria-valuenow', '55');
    });

    test('포인터로 끌어 옮기고, 끌지 않고 누르기만 하면 접고 편다(끌기 없는 대안)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const bar = pattern(page, 'window-splitter').getByRole('separator', { name: '글 목록' });
      await bar.scrollIntoViewIfNeeded();
      const box = await bar.boundingBox();
      if (box === null) throw new Error('막대가 보이지 않습니다');
      const x = box.x + box.width / 2;
      const y = box.y + box.height / 2;

      await page.mouse.move(x, y);
      await page.mouse.down();
      await page.mouse.move(x + 40, y, { steps: 4 });
      await page.mouse.up();
      expect(Number(await bar.getAttribute('aria-valuenow'))).toBeGreaterThan(40);

      await bar.click();
      await expect(bar).toHaveAttribute('aria-valuenow', '0');
      await bar.click();
      expect(Number(await bar.getAttribute('aria-valuenow'))).toBeGreaterThan(40);
    });

    test('구조: 막대는 이름과 값이 있는 구분선이다', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'window-splitter')).toMatchAriaSnapshot(`
        - heading "분할 막대" [level=2]
        - list:
          - listitem: 송년 모임 안내
          - listitem: 12월 회의 결과
        - separator "글 목록"
        - paragraph: 송년 모임은 12월 13일 오후 2시에 본관 2층에서 열립니다.
        - paragraph: "회칙 제1조: 이 모임의 이름은 가나다 모임이라 한다."
        - separator "문서"
        - paragraph: "설명: 회칙은 총회에서 고칠 수 있습니다."
      `);
    });
  });
}
