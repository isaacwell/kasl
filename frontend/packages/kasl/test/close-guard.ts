import {
  type BoundFunctions,
  fireEvent,
  type queries,
  screen,
  waitFor,
  within,
} from '@testing-library/react';
import { expect } from 'vitest';

/** `within`이 돌려주는 조회 묶음 */
export type Scope = BoundFunctions<typeof queries>;

interface CloseGuardCheck {
  /** 대화상자의 제목 */
  name: string | RegExp;
  /** 대화상자를 연다. 여러 번 부른다 */
  open: () => void;
  /** 살펴볼 칸 */
  field: (dialog: Scope) => HTMLElement;
  /** 칸에 적을 글. 라디오·체크박스는 누르므로 없다 */
  value?: string;
  /** 닫는 버튼의 이름. 기본은 [취소] */
  cancel?: string;
  /** 입력한 것을 버리고 닫는 버튼의 이름 */
  discard?: string;
}

/** 칸에 든 것: 고르는 칸은 고른 상태, 그 밖은 글 */
const contentOf = (field: HTMLElement) =>
  field instanceof HTMLInputElement && ['radio', 'checkbox'].includes(field.type)
    ? field.checked
    : (field as HTMLInputElement | HTMLTextAreaElement).value;

/**
 * 입력하는 대화상자가 닫힐 때의 규칙을 모두 본다: 손대지 않았으면 묻지 않고 닫힌다. 입력했으면 Esc와 [취소]가 먼저 묻고, 묻는 중의
 * Esc는 글과 초점을 그대로 둔 채 쓰던 칸으로 돌아간다. 버리고 닫은 뒤 다시 열면 처음 값이고, 묻지 않고 닫힌다.
 */
export async function expectCloseGuarded({
  name,
  open,
  field,
  value,
  cancel = '취소',
  discard = '저장하지 않고 닫기',
}: CloseGuardCheck): Promise<void> {
  const element = () =>
    [
      ...screen.queryAllByRole('dialog', { name }),
      ...screen.queryAllByRole('alertdialog', { name }),
    ][0];
  const opened = async () => {
    open();
    return waitFor(() => {
      const found = element();
      if (found === undefined) throw new Error(`대화상자가 열리지 않았습니다: ${String(name)}`);
      return found;
    });
  };
  const closed = () =>
    waitFor(() => {
      if (element() !== undefined) throw new Error(`닫히지 않았습니다: ${String(name)}`);
    });
  const press = (target: HTMLElement) => fireEvent.keyDown(target, { key: 'Escape' });

  // 손대지 않았으면 바로 닫힌다
  const initial = contentOf(field(within(await opened())));
  press(element() as HTMLElement);
  await closed();

  const dialog = await opened();
  const input = field(within(dialog));
  input.focus();
  if (value === undefined) fireEvent.click(input);
  else fireEvent.change(input, { target: { value } });
  const entered = contentOf(input);
  expect(entered).not.toBe(initial);

  // Esc로 묻고, 묻는 중의 Esc는 쓰던 칸으로 돌아간다
  press(input);
  const keep = await within(dialog).findByRole('button', { name: '계속 입력' });
  await waitFor(() => {
    expect(document.activeElement).toBe(keep);
  });
  press(keep);
  await waitFor(() => {
    expect(document.activeElement).toBe(input);
  });
  expect(within(dialog).queryByRole('button', { name: '계속 입력' })).toBeNull();
  expect(contentOf(input)).toBe(entered);

  // [취소]도 묻는다. 버리고 닫으면 다시 열 때 남지 않는다
  // 모서리의 닫기 버튼과 이름이 같을 수 있어 글자가 보이는 버튼을 누른다
  const button = within(dialog)
    .getAllByRole('button', { name: cancel })
    .find((each) => each.textContent === cancel);
  if (button === undefined) throw new Error(`[${cancel}] 버튼이 없습니다`);
  fireEvent.click(button);
  fireEvent.click(await within(dialog).findByRole('button', { name: discard }));
  await closed();
  expect(contentOf(field(within(await opened())))).toBe(initial);
  press(element() as HTMLElement);
  await closed();
}

/** 화면에 펼친 폼을 닫기 전에 묻는 확인 창 */
export const formLeaveQuestion = () =>
  screen.findByRole('alertdialog', { name: '저장하지 않은 변경이 있습니다' });
