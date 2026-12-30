// @vitest-environment jsdom
import { cleanup, fireEvent, render, screen } from '@testing-library/react';
import { useState } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  INCOMPLETE_DATE,
  dateErrorText,
  dateRangeText,
  isDateText,
  numberErrorText,
  numberRangeText,
} from '../src/headless/index.ts';
import { DateField, type DateFieldProps } from '../src/ui/DateField.tsx';

/*
 * 날짜 입력란: 일부만 입력한 칸을 빈칸과 구분한다. 브라우저마다 다른 실제 입력은 `e2e/components/date-field.spec.ts`가 본다.
 * jsdom은 일부만 입력한 상태(`validity.badInput`)를 만들지 못해 그 값만 정해 준다.
 */

afterEach(() => {
  cleanup();
  document.body.replaceChildren();
});

function Demo({
  onValue,
  ...rest
}: Partial<DateFieldProps> & { onValue?: (value: string) => void }) {
  const [value, setValue] = useState('');
  return (
    <DateField
      label="참가일"
      {...rest}
      value={value}
      onChange={(next) => {
        setValue(next);
        onValue?.(next);
      }}
    />
  );
}

const input = () => screen.getByLabelText<HTMLInputElement>(/참가일/);
const partlyTyped = (badInput: boolean) => {
  Object.defineProperty(input(), 'validity', { configurable: true, value: { badInput } });
};

describe('DateField', () => {
  it('날짜를 YYYY-MM-DD로 넘기고, 필수·도움말·범위를 칸에 잇는다', () => {
    const onValue = vi.fn();
    const range = { min: '2026-01-01', max: '2026-12-31' };
    render(<Demo onValue={onValue} required {...range} help={dateRangeText(range, 'ko')} />);
    expect(input().type).toBe('date');
    expect(input().min).toBe('2026-01-01');
    expect(input().max).toBe('2026-12-31');
    expect(input().required).toBe(true);
    const help = document.getElementById(input().getAttribute('aria-describedby') ?? '');
    expect(help?.textContent).toContain('2026. 1. 1.부터 2026. 12. 31.까지');
    fireEvent.change(input(), { target: { value: '2026-05-06' } });
    expect(onValue).toHaveBeenLastCalledWith('2026-05-06');
  });

  it('일부만 입력하고 떠나면 빈 글이 아닌 값을 넘기고 오류를 칸에 잇는다. 고치면 거둔다', () => {
    const onValue = vi.fn();
    render(<Demo onValue={onValue} />);
    partlyTyped(true);
    fireEvent.blur(input());
    expect(onValue).toHaveBeenLastCalledWith(INCOMPLETE_DATE);
    expect(input().getAttribute('aria-invalid')).toBe('true');
    const error = document.getElementById(input().getAttribute('aria-describedby') ?? '');
    expect(error?.textContent).toContain('연도, 월, 일을 모두 입력해 주세요');
    partlyTyped(false);
    fireEvent.change(input(), { target: { value: '2026-05-06' } });
    expect(input().hasAttribute('aria-invalid')).toBe(false);
  });

  it('Enter로 보내려 할 때도 일부만 입력한 것을 먼저 알린다', () => {
    const onValue = vi.fn();
    render(<Demo onValue={onValue} />);
    partlyTyped(true);
    fireEvent.keyDown(input(), { key: 'Enter' });
    expect(onValue).toHaveBeenLastCalledWith(INCOMPLETE_DATE);
  });
});

describe('날짜와 수의 검사', () => {
  it('달력에 없는 날짜와 다른 모양은 날짜가 아니다', () => {
    expect(isDateText('2028-02-29')).toBe(true);
    expect(isDateText('2026-02-29')).toBe(false);
    expect(isDateText('2026-2-1')).toBe(false);
    expect(isDateText(INCOMPLETE_DATE)).toBe(false);
    expect(isDateText('')).toBe(false);
  });

  it('범위의 양 끝은 받고, 벗어나면 받는 범위를 적은 오류를 돌려준다', () => {
    const range = { min: '2026-01-01', max: '2026-12-31' };
    expect(dateErrorText('', range, 'ko')).toBeUndefined();
    expect(dateErrorText('2026-01-01', range, 'ko')).toBeUndefined();
    expect(dateErrorText('2026-12-31', range, 'ko')).toBeUndefined();
    expect(dateErrorText('2027-01-01', range, 'ko')).toBe(
      '2026. 1. 1.부터 2026. 12. 31.까지의 날짜를 입력해 주세요.',
    );
    expect(dateErrorText('2025-12-31', { min: '2026-01-01' }, 'en')).toBe(
      'Enter Jan 1, 2026 or a later date.',
    );
    expect(dateErrorText(INCOMPLETE_DATE, range, 'ko')).toContain('연도, 월, 일');
    expect(dateRangeText({}, 'ko')).toBeUndefined();
  });

  it('수도 형식과 범위를 함께 본다', () => {
    const range = { min: 1, max: 1000 };
    expect(numberErrorText('', range, 'ko')).toBeUndefined();
    expect(numberErrorText('1000', range, 'ko')).toBeUndefined();
    expect(numberErrorText('1001', range, 'ko')).toBe('1부터 1,000까지의 수를 입력해 주세요.');
    expect(numberErrorText('0', { min: 1 }, 'ko')).toBe('1 이상의 수를 입력해 주세요.');
    expect(numberErrorText('1.5', range, 'ko')).toContain('소수점');
    expect(numberErrorText('-1', { negative: true, max: 0 }, 'ko')).toBeUndefined();
    expect(numberErrorText('-', { negative: true }, 'ko')).toBeDefined();
    expect(numberRangeText(range, 'ko')).toBe('1부터 1,000까지 입력할 수 있습니다.');
  });
});
