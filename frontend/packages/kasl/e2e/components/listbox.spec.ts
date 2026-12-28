import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * APG Listbox의 키보드 표(단일 선택, 다중 선택의 권장 모델)를 실제 브라우저 키 입력으로 본다
 * (https://www.w3.org/WAI/ARIA/apg/patterns/listbox/). 역할·속성의 세부는 Vitest(`test/components/listbox.test.tsx`)가 본다.
 */

for (const tokens of TOKEN_SETS) {
  test.describe(`목록 상자 (${tokens} 토큰)`, () => {
    test('단일 선택: Tab으로 들어오면 고른 선택지가 활성이고, 화살표·Home·End·글자로 옮기며 고른다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const listbox = pattern(page, 'listbox').getByRole('listbox', { name: '게시판 분류' });
      const option = (name: string) => listbox.getByRole('option', { name });

      // 다음 목록 상자에서 Shift+Tab으로 들어온다(목록 상자는 Tab이 한 번만 멈춘다)
      await pattern(page, 'listbox').getByRole('listbox', { name: '받을 알림' }).focus();
      await page.keyboard.press('Shift+Tab');
      await expect(listbox).toBeFocused();
      await expect(option('행사')).toHaveAttribute('data-active');

      await page.keyboard.press('ArrowDown');
      await expect(option('교육')).toHaveAttribute('aria-selected', 'true');
      await expect(option('행사')).not.toHaveAttribute('aria-selected');
      await page.keyboard.press('End');
      await expect(option('Q&A')).toHaveAttribute('aria-selected', 'true');
      await page.keyboard.press('Home');
      await expect(option('공지')).toHaveAttribute('aria-selected', 'true');
      // 글자로 찾기. 한글 첫소리와 입력기 조합 중인 키의 처리는 Vitest가 본다(Playwright는 한글 키를 keydown으로 보내지 못한다)
      await page.keyboard.press('q');
      await expect(option('Q&A')).toHaveAttribute('aria-selected', 'true');
      await expect(listbox).toHaveAttribute(
        'aria-activedescendant',
        (await option('Q&A').getAttribute('id')) ?? '',
      );

      // Tab은 목록 상자를 떠나 다음 목록 상자로 간다(한 번만 멈춘다)
      await page.keyboard.press('Tab');
      await expect(
        pattern(page, 'listbox').getByRole('listbox', { name: '받을 알림' }),
      ).toBeFocused();
    });

    test('다중 선택: Space로 고르고 풀고, Shift+화살표로 이어 고르고, Ctrl+A로 모두 고른다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const listbox = pattern(page, 'listbox').getByRole('listbox', { name: '받을 알림' });
      const selected = listbox.locator('[role="option"][aria-selected="true"]');

      await listbox.focus();
      await expect(listbox).toHaveAttribute('aria-multiselectable', 'true');
      await expect(selected).toHaveText(['공지', '소식지']);

      await page.keyboard.press('Space');
      await expect(selected).toHaveText(['소식지']);
      await page.keyboard.press('Shift+ArrowDown');
      await page.keyboard.press('Shift+ArrowDown');
      await expect(selected).toHaveText(['행사', '교육', '소식지']);

      await page.keyboard.press('ControlOrMeta+a');
      await expect(selected).toHaveText(['공지', '행사', '교육', '봉사', '소식지', 'Q&A']);
      await page.keyboard.press('ControlOrMeta+a');
      await expect(selected).toHaveCount(0);
    });

    test('선택지를 누르면 고르고 목록 상자가 초점을 받는다', async ({ page }) => {
      await openCatalogue(page, tokens);
      const listbox = pattern(page, 'listbox').getByRole('listbox', { name: '게시판 분류' });

      await listbox.getByRole('option', { name: '소식지' }).click();
      await expect(listbox).toBeFocused();
      await expect(listbox.getByRole('option', { name: '소식지' })).toHaveAttribute(
        'aria-selected',
        'true',
      );
    });

    test('Windows 대비 테마에서도 고른 선택지는 체크 표시로 보인다 (색만으로 보이지 않음)', async ({
      page,
    }) => {
      await page.emulateMedia({ forcedColors: 'active' });
      await openCatalogue(page, tokens);
      const listbox = pattern(page, 'listbox').getByRole('listbox', { name: '받을 알림' });

      await expect(listbox.getByRole('option', { name: '공지' }).locator('svg')).toBeVisible();
      await expect(listbox.getByRole('option', { name: '행사' }).locator('svg')).toBeHidden();
    });

    test('구조: 이름 있는 목록 상자와 선택지', async ({ page }) => {
      await openCatalogue(page, tokens);

      await expect(pattern(page, 'listbox')).toMatchAriaSnapshot(`
        - heading "목록 상자" [level=2]
        - text: 게시판 분류
        - listbox "게시판 분류":
          - option "공지"
          - option "행사" [selected]
          - option "교육"
          - option "봉사"
          - option "지난 자료 (닫힘)" [disabled]
          - option "소식지"
          - option "Q&A"
        - text: 받을 알림
        - listbox "받을 알림":
          - option "공지" [selected]
          - option "행사"
          - option "교육"
          - option "봉사"
          - option "지난 자료 (닫힘)" [disabled]
          - option "소식지" [selected]
          - option "Q&A"
        - paragraph: /Space로 고르고/
      `);
    });
  });
}
