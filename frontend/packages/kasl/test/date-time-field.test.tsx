// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen, within } from '@testing-library/react';
import { useRef, useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AdminForm } from '../src/admin/AdminForm.tsx';
import { DateTimeField } from '../src/admin/DateTimeField.tsx';
import { instantToKst } from '../src/admin/content/kst.ts';

/*
 * 날짜와 시각을 함께 받는 칸: 두 칸을 이름 있는 묶음으로 두고, 한 칸만 채웠으면 빈 칸을 짚는다. [지금]은 누를 때만 채운다.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

const RANGE = '지금이거나 그 전이어야 합니다.';

function Demo({ onValue, onEdit }: { onValue?: (value: string) => void; onEdit?: () => void }) {
  const [value, setValue] = useState('');
  const [error, setError] = useState<string>();
  const ref = useRef<HTMLInputElement>(null);
  return (
    <AdminForm
      {...(onEdit === undefined ? {} : { onEdit })}
      onSubmit={(event) => {
        event.preventDefault();
        setError(RANGE);
        ref.current?.focus();
      }}
    >
      <DateTimeField
        label="알게 된 일시"
        help="처음 알게 된 일시를 입력합니다."
        required
        nowButton
        value={value}
        error={error}
        inputRef={ref}
        onChange={(next) => {
          setValue(next);
          onValue?.(next);
        }}
      />
      <button type="submit">저장</button>
    </AdminForm>
  );
}

const group = () => within(screen.getByRole('group', { name: '알게 된 일시' }));
const date = () => group().getByLabelText<HTMLInputElement>(/^날짜/);
const time = () => group().getByLabelText<HTMLInputElement>(/^시각/);
const save = () => {
  fireEvent.click(screen.getByRole('button', { name: '저장' }));
};

describe('날짜와 시각을 함께 받는 칸', () => {
  it('두 칸을 이름과 도움말이 있는 묶음에 두고, 처음에는 비워 둔다', () => {
    render(<Demo />);
    expect(date().type).toBe('date');
    expect(time().type).toBe('time');
    expect([date().value, time().value]).toEqual(['', '']);
    const described = screen.getByRole('group').getAttribute('aria-describedby')!;
    expect(document.getElementById(described)?.textContent).toContain('처음 알게 된 일시를');
  });

  it('시각만 채웠으면 날짜 칸을, 날짜만 채웠으면 시각 칸을 짚고 그 칸으로 초점을 옮긴다', () => {
    render(<Demo />);
    fireEvent.change(time(), { target: { value: '09:30' } });
    save();
    expect(group().getByText('날짜를 입력해 주세요.')).toBeDefined();
    expect(group().queryByText('시각을 입력해 주세요.')).toBeNull();
    expect(date().getAttribute('aria-invalid')).toBe('true');
    expect(time().getAttribute('aria-invalid')).toBeNull();
    expect(document.activeElement).toBe(date());

    fireEvent.change(date(), { target: { value: '2026-12-01' } });
    fireEvent.change(time(), { target: { value: '' } });
    save();
    expect(group().getByText('시각을 입력해 주세요.')).toBeDefined();
    expect(date().getAttribute('aria-invalid')).toBeNull();
    expect(document.activeElement).toBe(time());
  });

  it('둘 다 비었으면 두 칸을 모두 짚고, 다 채웠는데 틀렸으면 화면이 준 이유를 날짜 칸에 보인다', () => {
    const onValue = vi.fn();
    render(<Demo onValue={onValue} />);
    save();
    expect(group().getByText('날짜를 입력해 주세요.')).toBeDefined();
    expect(group().getByText('시각을 입력해 주세요.')).toBeDefined();
    expect(document.activeElement).toBe(date());

    fireEvent.change(date(), { target: { value: '2026-12-01' } });
    fireEvent.change(time(), { target: { value: '09:30' } });
    expect(onValue).toHaveBeenLastCalledWith('2026-12-01T09:30');
    expect(group().getByText(RANGE)).toBeDefined();
    expect(date().getAttribute('aria-invalid')).toBe('true');
  });

  it('오전·오후가 빠진 시각처럼 일부만 입력했으면 빠진 것을 알린다', () => {
    render(<Demo />);
    fireEvent.change(date(), { target: { value: '2026-12-01' } });
    // 브라우저는 일부만 입력한 칸의 값을 빈 글로 주고 badInput으로 알린다. jsdom에는 칸 안의 구획이 없어 흉내 낸다
    Object.defineProperty(time(), 'validity', { value: { badInput: true } });
    fireEvent.keyUp(time(), { key: '0' });
    save();
    expect(group().getByText(/^시각을 끝까지 입력해 주세요/)).toBeDefined();
    expect(group().queryByText('시각을 입력해 주세요.')).toBeNull();
    expect(document.activeElement).toBe(time());
  });

  it('[지금]을 누르면 두 칸이 한국 시간으로 채워지고 폼도 입력한 것으로 안다', () => {
    const onEdit = vi.fn();
    render(<Demo onEdit={onEdit} />);
    const earliest = Date.now() - 60_000;
    fireEvent.click(group().getByRole('button', { name: '알게 된 일시에 지금 일시 입력' }));
    const filled = Date.parse(`${date().value}T${time().value}:00+09:00`);
    expect(filled).toBeGreaterThanOrEqual(earliest);
    expect(filled).toBeLessThanOrEqual(Date.now());
    expect(date().value).toBe(instantToKst(filled).date);
    expect(onEdit).toHaveBeenCalled();
  });
});
