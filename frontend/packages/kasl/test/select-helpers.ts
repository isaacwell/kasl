import { fireEvent } from '@testing-library/react';

/** 선택 칸(고르기만 하는 콤보 상자)이 여는 목록의 선택지들 */
export function optionsOf(combobox: HTMLElement): HTMLElement[] {
  const list = document.getElementById(combobox.getAttribute('aria-controls') ?? '');
  if (list === null) throw new Error('선택 칸의 목록(aria-controls)이 없습니다');
  return [...list.querySelectorAll<HTMLElement>('[role="option"]')];
}

/**
 * 선택 칸에서 선택지를 고른다: 칸을 눌러 목록을 열고 선택지를 누른다(사용자가 하는 그대로).
 * `choice`는 선택지의 값이나 보이는 이름이다. 기본 `<select>`가 아니라서 `fireEvent.change`로는 고를 수 없다.
 */
export function chooseOption(combobox: HTMLElement, choice: string): void {
  if (combobox.getAttribute('aria-expanded') !== 'true') fireEvent.click(combobox);
  const options = optionsOf(combobox);
  const option =
    options.find((item) => item.getAttribute('data-value') === choice) ??
    options.find((item) => item.textContent === choice);
  if (option === undefined) {
    throw new Error(
      `선택지 "${choice}"가 없습니다: ${options.map((item) => item.getAttribute('data-value') ?? '').join(', ')}`,
    );
  }
  fireEvent.click(option);
}

/** 입력란이면 값을 바꾸고, 선택 칸이면 그 값의 선택지를 고른다 (여러 칸을 한 도우미로 채우는 테스트) */
export function changeValue(element: HTMLElement, value: string): void {
  if (element.getAttribute('aria-haspopup') === 'listbox') chooseOption(element, value);
  else fireEvent.change(element, { target: { value } });
}

/** 선택 칸에서 지금 고른 값 (고른 것이 없으면 null) */
export function chosenValue(combobox: HTMLElement): string | null {
  const selected = optionsOf(combobox).find((item) => item.hasAttribute('data-selected'));
  return selected?.getAttribute('data-value') ?? null;
}
