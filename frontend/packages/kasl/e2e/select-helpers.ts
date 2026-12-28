import { type Locator, expect } from '@playwright/test';

/** 고를 선택지: 값(문자열), 보이는 이름(`{ label }`), 몇 번째(`{ index }`, 0부터) */
export type OptionChoice = string | { label: string } | { index: number };

/**
 * 선택 칸(고르기만 하는 콤보 상자)에서 선택지를 고른다: 칸을 눌러 목록을 열고 선택지를 누른다(사용자가 하는 그대로).
 * 기본 `<select>`의 `locator.selectOption()`을 대신한다. 목록은 칸의 `aria-controls`로 찾는다.
 * 목록은 열려 있을 때 칸과 같은 레이블을 가지므로(`getByLabel`이 둘을 찾는다) 목록 id는 열기 전에 읽는다.
 */
export async function chooseOption(combobox: Locator, choice: OptionChoice): Promise<void> {
  const list = combobox
    .page()
    .locator(`[id="${(await combobox.getAttribute('aria-controls')) ?? ''}"]`);
  if ((await combobox.getAttribute('aria-expanded')) !== 'true') await combobox.click();
  const option =
    typeof choice === 'string'
      ? list.locator(`[role="option"][data-value="${choice}"]`)
      : 'label' in choice
        ? list.getByRole('option', { name: choice.label, exact: true })
        : list.getByRole('option').nth(choice.index);
  await option.click();
  await expect(combobox).toHaveAttribute('aria-expanded', 'false');
}

/** 선택 칸의 목록: 칸 바로 뒤의 형제(SelectCombobox의 구조). 닫혀 있으면 숨겨져 있다 */
function listOf(combobox: Locator): Locator {
  return combobox.locator('xpath=following-sibling::*[@role="listbox"][1]');
}

/** 선택 칸의 선택지(닫혀 있어도 찾는다). 기본 `<select>`의 `getByRole('option')`을 대신한다 */
export function optionsOf(combobox: Locator, name?: string): Locator {
  return listOf(combobox).getByRole('option', {
    includeHidden: true,
    ...(name === undefined ? {} : { name, exact: true }),
  });
}

/** 선택 칸에 고른 값. 고른 것이 없으면 null. 기본 `<select>`의 `inputValue()`를 대신한다 */
export async function chosenValue(combobox: Locator): Promise<string | null> {
  const chosen = listOf(combobox).locator('[role="option"][aria-selected="true"]');
  return (await chosen.count()) === 0 ? null : chosen.getAttribute('data-value');
}

/** 선택 칸에 고른 값을 확인한다. 기본 `<select>`의 `toHaveValue()`를 대신한다 */
export async function expectChosen(combobox: Locator, value: string): Promise<void> {
  await expect(listOf(combobox).locator('[role="option"][aria-selected="true"]')).toHaveAttribute(
    'data-value',
    value,
  );
}
