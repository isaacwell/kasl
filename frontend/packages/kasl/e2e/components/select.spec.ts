import { type Locator, expect, test } from '@playwright/test';
import { expectNoViolations } from '../axe.ts';
import { TOKEN_SETS, focusProblem, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 선택 칸: APG Select-Only Combobox(https://www.w3.org/WAI/ARIA/apg/patterns/combobox/examples/combobox-select-only/)의
 * 키보드 표를 실제 브라우저 키 입력으로 본다. 키 표의 세부와 속성은 Vitest(`test/components/select-combobox.test.tsx`),
 * 활성 항목의 막대와 대비(네 테마)는 `active-marker.spec.ts`가 본다.
 */

const activeId = async (listbox: Locator, name: string) =>
  (await listbox.getByRole('option', { name, exact: true }).getAttribute('id')) ?? '';

for (const tokens of TOKEN_SETS) {
  test.describe(`선택 칸 (${tokens} 토큰)`, () => {
    test('키보드로 열고 옮겨 Enter로 고른다. 초점은 칸에 남고 고르는 것만으로 제출되지 않는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'select');
      const board = section.getByRole('combobox', { name: '게시판' });
      const listbox = section.getByRole('listbox', { name: '게시판' });

      await expect(board).toHaveText('행사');
      await board.focus();
      await page.keyboard.press('ArrowDown');
      await expect(board).toHaveAttribute('aria-expanded', 'true');
      await expect(board).toHaveAttribute('aria-activedescendant', await activeId(listbox, '행사'));
      await page.keyboard.press('ArrowDown');
      await expect(board).toHaveAttribute('aria-activedescendant', await activeId(listbox, '교육'));
      await page.keyboard.press('Enter');
      await expect(board).toHaveText('교육');
      await expect(board).toHaveAttribute('aria-expanded', 'false');
      await expect(board).toBeFocused();
      await expect(section.getByText('교육 게시판을 엽니다.')).toBeHidden();

      // Space로 열고 Esc로 고르지 않고 닫는다
      await page.keyboard.press('Space');
      await expect(listbox).toBeVisible();
      await page.keyboard.press('End');
      await page.keyboard.press('Escape');
      await expect(board).toHaveAttribute('aria-expanded', 'false');
      await expect(board).toHaveText('교육');
      await expect(board).toBeFocused();
    });

    test('Home·End는 열고 처음·끝으로, 쓸 수 없는 선택지는 활성은 되지만 고를 수 없다. Alt+↑는 고르고 닫는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'select');
      const board = section.getByRole('combobox', { name: '게시판' });
      const listbox = section.getByRole('listbox', { name: '게시판' });

      await board.focus();
      await page.keyboard.press('End');
      await expect(board).toHaveAttribute(
        'aria-activedescendant',
        await activeId(listbox, '소식지'),
      );
      await page.keyboard.press('ArrowUp');
      const closed = listbox.getByRole('option', { name: '지난 자료 (닫힘)' });
      await expect(closed).toHaveAttribute('data-active');
      await page.keyboard.press('Enter');
      await expect(board).toHaveAttribute('aria-expanded', 'true');
      await expect(board).toHaveText('행사');

      await page.keyboard.press('Home');
      await expect(board).toHaveAttribute(
        'aria-activedescendant',
        await activeId(listbox, '공지사항'),
      );
      await page.keyboard.press('Alt+ArrowUp');
      await expect(board).toHaveAttribute('aria-expanded', 'false');
      await expect(board).toHaveText('공지사항');
    });

    test('글자를 치면 열고 그 글자로 시작하는 선택지로 간다. Tab은 가리키던 선택지를 고르고 다음 칸으로 간다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'select');
      const year = section.getByRole('combobox', { name: '연도' });
      const listbox = section.getByRole('listbox', { name: '연도' });

      await year.focus();
      await page.keyboard.type('2015');
      await expect(year).toHaveAttribute('aria-expanded', 'true');
      const target = listbox.getByRole('option', { name: '2015년' });
      await expect(year).toHaveAttribute(
        'aria-activedescendant',
        await activeId(listbox, '2015년'),
      );
      // 목록 안에서 활성 선택지가 보이게 스크롤한다
      await expect(target).toBeInViewport();
      await page.keyboard.press('Tab');
      await expect(year).toHaveText('2015년');
      await expect(year).toHaveAttribute('aria-expanded', 'false');
      await expect(section.getByRole('combobox', { name: /^분류/ })).toBeFocused();
    });

    test('마우스: 칸을 누르면 열리고, 올린 선택지가 활성이며 누르면 고른다. 바깥을 누르면 고르지 않고 닫는다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'select');
      const board = section.getByRole('combobox', { name: '게시판' });
      const listbox = section.getByRole('listbox', { name: '게시판' });

      await board.click();
      await expect(listbox).toBeVisible();
      await listbox.getByRole('option', { name: '소식지' }).hover();
      await expect(listbox.getByRole('option', { name: '소식지' })).toHaveAttribute('data-active');
      await expect(board).toHaveText('행사');
      await section.getByRole('heading', { name: '선택 칸' }).click();
      await expect(board).toHaveAttribute('aria-expanded', 'false');
      await expect(board).toHaveText('행사');

      await board.click();
      await listbox.getByRole('option', { name: '교육' }).click();
      await expect(board).toHaveText('교육');
      await expect(board).toBeFocused();
    });

    test('열린 목록: axe 위반이 없고, 칸 아래에 칸 폭 이상으로 놓여 초점을 가리지 않으며 선택지는 40px 이상이다', async ({
      page,
    }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'select');
      const board = section.getByRole('combobox', { name: '게시판' });

      await board.evaluate((element) => {
        element.scrollIntoView({ block: 'center' });
      });
      await board.focus();
      await page.keyboard.press('ArrowDown');
      const listbox = section.getByRole('listbox', { name: '게시판' });
      await expect(listbox).toBeVisible();

      const field = await board.boundingBox();
      const list = await listbox.boundingBox();
      if (field === null || list === null) throw new Error('칸이나 목록이 화면에 없습니다');
      expect(list.y).toBeGreaterThanOrEqual(field.y + field.height);
      expect(list.width).toBeGreaterThanOrEqual(field.width - 0.5);
      for (const option of await listbox.getByRole('option').all()) {
        expect((await option.boundingBox())?.height ?? 0).toBeGreaterThanOrEqual(40);
      }
      // 꺾쇠는 20px이고 칸 안쪽 끝에서 10px 들어와 있다
      const chevron = await board.locator('[aria-hidden="true"]').last().boundingBox();
      if (chevron === null) throw new Error('꺾쇠가 없습니다');
      expect(Math.round(chevron.width)).toBe(20);
      expect(Math.round(field.x + field.width - (chevron.x + chevron.width))).toBe(10);
      expect(await focusProblem(page)).toBeNull();
      await expectNoViolations(page);
    });

    test('구조: 레이블·도움말·필수·오류가 연결된 칸과 떠 있는 목록', async ({ page }) => {
      await openCatalogue(page, tokens);
      const section = pattern(page, 'select');
      await section.getByRole('combobox', { name: '연도' }).focus();
      await page.keyboard.press('ArrowDown');

      await expect(section.getByRole('combobox', { name: '게시판' })).toHaveAccessibleDescription(
        /글자를 치면/,
      );
      const category = section.getByRole('combobox', { name: '분류 (필수)' });
      await expect(category).toHaveAccessibleDescription('분류를 고르세요.');
      await expect(category).toHaveAttribute('aria-required', 'true');
      await expect(category).toHaveAttribute('aria-invalid', 'true');
      await expect(section.getByRole('combobox', { name: '연도' })).toHaveAttribute(
        'aria-haspopup',
        'listbox',
      );
      await expect(section.getByRole('listbox', { name: '연도' }).getByRole('option')).toHaveCount(
        20,
      );
    });
  });
}
