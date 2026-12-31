// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { SearchPicker, type SearchPickerProps } from '../src/ui/index.ts';

/*
 * 찾아서 선택하는 칸: 검색, 선택의 이름과 상태, 한도, 폼에 들어가는 시점, 초점. 실제 키보드와 화면은 `e2e/components/search-picker.spec.ts`가
 * 본다.
 */

interface Club {
  id: number;
  name: string;
}

const CLUBS: Club[] = [1, 2, 3, 4].map((id) => ({ id, name: `모임 ${id}` }));

const search = vi.fn<SearchPickerProps<Club>['search']>();

function Demo(props: Partial<SearchPickerProps<Club>>) {
  const [value, setValue] = useState<Club[]>([]);
  return (
    <SearchPicker
      label="모임"
      openLabel="모임 찾기"
      nameHeader="모임 이름"
      getId={(club) => club.id}
      getName={(club) => club.name}
      search={search}
      {...props}
      value={value}
      onChange={(next) => {
        setValue(next);
        props.onChange?.(next);
      }}
    />
  );
}

afterEach(() => {
  cleanup();
  search.mockReset();
});

const page = (items: Club[], at = 1, totalPages = 1) => ({
  items,
  page: at,
  totalPages,
  totalItems: 4,
});

function openAndSearch(words = '모임') {
  fireEvent.click(screen.getByRole('button', { name: '모임 찾기' }));
  const dialog = screen.getByRole('dialog', { name: '모임 찾기' });
  fireEvent.change(within(dialog).getByRole('searchbox'), { target: { value: words } });
  fireEvent.click(within(dialog).getByRole('button', { name: '검색' }));
  return dialog;
}

describe('SearchPicker', () => {
  it('하나를 고르는 칸: 이름이 붙은 라디오로 고르고 [선택]을 눌러야 폼에 들어간다', async () => {
    search.mockResolvedValue(page(CLUBS));
    const onChange = vi.fn();
    const onInput = vi.fn();
    const onSubmit = vi.fn();
    render(
      <form onInput={onInput} onSubmit={onSubmit}>
        <Demo onChange={onChange} />
      </form>,
    );
    const dialog = openAndSearch();
    const radio = await within(dialog).findByRole<HTMLInputElement>('radio', { name: '모임 2' });
    expect(within(dialog).getByRole('status').textContent).toBe('4건을 찾았습니다.');
    fireEvent.click(radio);
    expect(radio.checked).toBe(true);
    // 대화상자 안의 검색과 선택은 바깥 폼의 제출이나 입력이 아니다
    expect(onSubmit).not.toHaveBeenCalled();
    expect(onInput).not.toHaveBeenCalled();
    expect(onChange).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByRole('button', { name: '선택' }));
    expect(onChange).toHaveBeenLastCalledWith([CLUBS[1]]);
    expect(onInput).toHaveBeenCalledTimes(1);
    expect(screen.queryByRole('dialog')).toBeNull();
    expect(within(screen.getByRole('list')).getByText('모임 2')).toBeTruthy();
  });

  it('여럿을 고르는 칸: 한도를 넘겨 고르지 못하고, 다시 검색해도 고른 것이 남으며, 닫기 전에 묻는다', async () => {
    search.mockResolvedValue(page(CLUBS));
    render(<Demo max={2} />);
    const dialog = openAndSearch();
    const box = async (name: string) =>
      within(dialog).findByRole<HTMLInputElement>('checkbox', { name });
    fireEvent.click(await box('모임 1'));
    fireEvent.click(await box('모임 2'));
    fireEvent.click(await box('모임 3'));
    expect((await box('모임 3')).checked).toBe(false);
    expect(within(dialog).getByRole('alert').textContent).toContain('2개까지 선택할 수 있습니다');
    fireEvent.click(within(dialog).getByRole('button', { name: '검색' }));
    expect((await box('모임 1')).checked).toBe(true);
    fireEvent.click(within(dialog).getByRole('button', { name: '취소' }));
    expect(within(dialog).getByRole('button', { name: '계속 선택' })).toBe(document.activeElement);
  });

  it('짧은 검색어와 실패를 알리고, 페이지는 찾은 검색어로 옮긴다', async () => {
    search.mockResolvedValueOnce(page(CLUBS.slice(0, 2), 1, 2));
    render(<Demo />);
    const dialog = openAndSearch(' ');
    const query = within(dialog).getByRole('searchbox');
    expect(search).not.toHaveBeenCalled();
    expect(query.getAttribute('aria-invalid')).toBe('true');
    expect(document.activeElement).toBe(query);
    fireEvent.change(query, { target: { value: '모임' } });
    fireEvent.click(within(dialog).getByRole('button', { name: '검색' }));
    await within(dialog).findByRole('radio', { name: '모임 1' });
    search.mockRejectedValueOnce(new Error('실패'));
    fireEvent.change(query, { target: { value: '다른 글' } });
    fireEvent.click(within(dialog).getByRole('button', { name: '다음 페이지' }));
    await waitFor(() => {
      expect(within(dialog).getByRole('alert').textContent).toContain('검색하지 못했습니다');
    });
    expect(search.mock.lastCall?.[0]).toBe('모임');
    expect(search.mock.lastCall?.[1].page).toBe(2);
  });

  it('제거하면 다음 것의 [제거]로, 남은 것이 없으면 여는 버튼으로 초점이 간다', async () => {
    search.mockResolvedValue(page(CLUBS));
    render(<Demo max={3} minLength={0} />);
    fireEvent.click(screen.getByRole('button', { name: '모임 찾기' }));
    const dialog = screen.getByRole('dialog');
    // 최소 글자 수가 0이면 열 때 첫 페이지가 나온다
    fireEvent.click(await within(dialog).findByRole('checkbox', { name: '모임 1' }));
    fireEvent.click(within(dialog).getByRole('checkbox', { name: '모임 2' }));
    fireEvent.click(within(dialog).getByRole('button', { name: '선택' }));
    fireEvent.click(screen.getByRole('button', { name: '모임 1 제거' }));
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '모임 2 제거' }));
    fireEvent.click(screen.getByRole('button', { name: '모임 2 제거' }));
    expect(document.activeElement).toBe(screen.getByRole('button', { name: '모임 찾기' }));
  });

  it('필수 오류는 여는 버튼의 설명이 된다', () => {
    render(<Demo required error="모임을 선택해 주세요." />);
    const describedBy = screen
      .getByRole('button', { name: '모임 찾기' })
      .getAttribute('aria-describedby');
    const text = (describedBy ?? '')
      .split(' ')
      .map((id) => document.getElementById(id)?.textContent)
      .join(' ');
    expect(text).toContain('필수');
    expect(text).toContain('모임을 선택해 주세요.');
  });
});
