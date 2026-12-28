import { expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Menu and Menubar의 키보드 표를 실제 브라우저 키 입력으로 본다 (https://www.w3.org/WAI/ARIA/apg/patterns/menubar/).
 * 역할·속성의 세부는 Vitest(`test/components/menubar.test.tsx`)가 본다. 메뉴는 열어야 보이므로 여기서 열고 axe·초점 가림을 본다.
 * 메뉴는 포인터를 올리는 것만으로 열리지 않는다(누르거나 키로 연다). 그래서 1.4.13의 대상이 아니다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`메뉴 막대 (${tokens} 토큰)`, () => {
    test('막대: Tab은 한 번만 멈추고, 좌·우 화살표(끝에서 이어짐)와 Home·End로 옮긴다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const bar = pattern(page, 'menubar').getByRole('menubar', { name: '문서 편집' });
      const item = (name: string) => bar.getByRole('menuitem', { name, exact: true });

      await item('파일').focus();
      await page.keyboard.press('ArrowRight');
      await expect(item('보기')).toBeFocused();
      await page.keyboard.press('End');
      await expect(item('도움말')).toBeFocused();
      await page.keyboard.press('ArrowRight');
      await expect(item('파일')).toBeFocused();
      await page.keyboard.press('ArrowLeft');
      await expect(item('도움말')).toBeFocused();
      await page.keyboard.press('Home');
      await expect(item('파일')).toBeFocused();

      await page.keyboard.press('ArrowRight');
      await page.keyboard.press('Tab');
      await expect(bar.locator(':focus')).toHaveCount(0);
      await page.keyboard.press('Shift+Tab');
      await expect(item('보기')).toBeFocused();
    });

    test('Enter로 메뉴를 열고, 하위 메뉴는 오른쪽 화살표로, 하위 메뉴가 없는 항목의 오른쪽 화살표는 다음 막대 메뉴로 간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menubar');
      const bar = section.getByRole('menubar', { name: '문서 편집' });

      await bar.getByRole('menuitem', { name: '파일', exact: true }).focus();
      await page.keyboard.press('Enter');
      const file = section.getByRole('menu', { name: '파일' });
      await expect(file.getByRole('menuitem', { name: '새 문서' })).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowRight');
      await expect(section.getByRole('menuitem', { name: 'PDF' })).toBeFocused();
      await page.keyboard.press('ArrowLeft');
      await expect(file.getByRole('menuitem', { name: '내보내기' })).toBeFocused();
      await expect(section.getByRole('menu', { name: '내보내기' })).toBeHidden();

      await page.keyboard.press('ArrowRight');
      await page.keyboard.press('ArrowRight');
      await expect(file).toBeHidden();
      const view = section.getByRole('menu', { name: '보기' });
      await expect(view.getByRole('menuitemcheckbox', { name: '줄 바꿈' })).toBeFocused();

      await page.keyboard.press('Space');
      await expect(view.getByRole('menuitemcheckbox', { name: '줄 바꿈' })).toHaveAttribute(
        'aria-checked',
        'false',
      );
      await page.keyboard.press('End');
      await page.keyboard.press('Enter');
      await expect(view).toBeHidden();
      await expect(bar.getByRole('menuitem', { name: '보기' })).toBeFocused();
      await page.keyboard.press('ArrowDown');
      await expect(view.getByRole('menuitemradio', { name: '200%' })).toHaveAttribute(
        'aria-checked',
        'true',
      );

      await page.keyboard.press('Escape');
      await expect(view).toBeHidden();
      await expect(bar.getByRole('menuitem', { name: '보기' })).toBeFocused();
    });

    test('항목을 실행하면 메뉴를 닫고 막대 항목으로 돌아간다. 바깥을 누르면 닫힌다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menubar');
      const fileItem = section.getByRole('menuitem', { name: '파일', exact: true });

      await fileItem.focus();
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('Enter');
      await expect(section.getByText('마지막으로 고른 명령: 저장')).toBeVisible();
      await expect(fileItem).toBeFocused();

      await fileItem.click();
      await expect(section.getByRole('menu', { name: '파일' })).toBeVisible();
      await section.getByText(/마지막으로 고른 명령/).click();
      await expect(section.getByRole('menu')).toBeHidden();
    });

    test('열린 메뉴: axe 위반이 없고 초점 받은 항목이 가려지지 않는다 (WCAG 2.4.11)', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menubar');

      await section.getByRole('menuitem', { name: '파일', exact: true }).focus();
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowDown');
      await page.keyboard.press('ArrowRight');
      await expect(section.getByRole('menu', { name: '내보내기' })).toBeVisible();
      expect(await focusProblem(page)).toBeNull();
      await expectNoViolations(page);
    });

    test('구조: 메뉴 막대와 열린 메뉴', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'menubar');
      await section.getByRole('menuitem', { name: '보기', exact: true }).click();

      await expect(section).toMatchAriaSnapshot(`
        - heading "메뉴 막대" [level=2]
        - menubar "문서 편집":
          - menuitem "파일"
          - menuitem "보기" [expanded]
          - menu "보기":
            - menuitemcheckbox "줄 바꿈" [checked]
            - menuitemcheckbox "눈금자"
            - separator
            - group "확대":
              - menuitemradio "100%" [checked]
              - menuitemradio "150%"
              - menuitemradio "200%"
          - menuitem "도움말"
        - paragraph: "마지막으로 고른 명령: 없음"
      `);
    });
  });
}
