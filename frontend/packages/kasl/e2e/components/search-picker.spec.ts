import { expect, test } from '@playwright/test';
import { TOKEN_SETS, openCatalogue, pattern } from '../components-helpers.ts';

/*
 * 찾아서 선택하는 칸(`SearchPicker`)을 키보드만으로 쓴다. 견본은 `styleguide/components/SearchPickerDemo.tsx`. 규칙의 세부는
 * Vitest(`test/ui-search-picker.test.tsx`)가 본다.
 */

for (const tokens of TOKEN_SETS) {
  test(`키보드로 검색해 선택하고, 닫으면 여는 버튼으로 돌아온다 (${tokens} 토큰)`, async ({
    page,
  }) => {
    await openCatalogue(page, tokens);
    const section = pattern(page, 'search-picker');
    const open = section.getByRole('button', { name: '함께하는 모임 찾기' });
    await open.focus();
    await page.keyboard.press('Enter');
    const dialog = page.getByRole('dialog', { name: '함께하는 모임 찾기' });
    await expect(dialog.getByRole('searchbox')).toBeFocused();
    await page.keyboard.type('걷기');
    await page.keyboard.press('Enter');
    await expect(dialog.getByRole('status')).toHaveText('12건을 찾았습니다.');
    const first = dialog.getByRole('checkbox', { name: '걷기 모임 1', exact: true });
    await first.focus();
    await page.keyboard.press('Space');
    await expect(first).toBeChecked();
    await dialog.getByRole('button', { name: '다음 페이지' }).press('Enter');
    const eleventh = dialog.getByRole('checkbox', { name: '걷기 모임 11', exact: true });
    await eleventh.press('Space');
    await expect(dialog.getByText('2개 선택함 (최대 3개)')).toBeVisible();
    await dialog.getByRole('button', { name: '선택', exact: true }).press('Enter');
    await expect(dialog).toHaveCount(0);
    await expect(open).toBeFocused();
    await expect(section.getByRole('listitem')).toHaveCount(2);
  });
}
