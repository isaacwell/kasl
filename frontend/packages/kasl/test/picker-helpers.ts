import { fireEvent, screen, waitFor, within } from '@testing-library/react';

/** 찾기 API의 응답 한 페이지 */
export const foundPage = <T>(
  items: readonly T[],
  page = 1,
  totalItems = items.length,
  size = 20,
) => ({
  items,
  page,
  size,
  totalItems,
  totalPages: Math.max(1, Math.ceil(totalItems / size)),
});

/** 찾기 대화상자를 연다. 종류를 받는 동안은 버튼이 막혀 있어 기다린다 */
export async function openPicker(button: string) {
  const opener = await screen.findByRole('button', { name: button });
  await waitFor(() => {
    if (opener.getAttribute('aria-disabled') === 'true') throw new Error('아직 막힌 버튼입니다');
  });
  // 실제 브라우저의 누름은 버튼에 초점을 준다. 닫힐 때 그 자리로 돌아온다
  opener.focus();
  fireEvent.click(opener);
  return within(await screen.findByRole('dialog', { name: button }));
}

/** 연 대화상자에서 검색한다 */
export function searchPicker(dialog: Awaited<ReturnType<typeof openPicker>>, words: string) {
  const box = dialog.getByRole<HTMLInputElement>('searchbox', { name: '검색어(필수)' });
  fireEvent.change(box, { target: { value: words } });
  if (box.form !== null) fireEvent.submit(box.form);
}

/** [찾기] 버튼을 눌러 검색하고, 이름이 `rows`인 행을 골라 [선택]을 누른다 */
export async function pickFrom(button: string, words: string, rows: readonly string[]) {
  const dialog = await openPicker(button);
  searchPicker(dialog, words);
  for (const row of rows) {
    fireEvent.click(await dialog.findByLabelText(`${row} 선택`));
  }
  fireEvent.click(dialog.getByRole('button', { name: '선택' }));
}
