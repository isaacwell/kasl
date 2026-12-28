// @vitest-environment jsdom
import { act, renderHook } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { useFieldErrors } from '../src/admin/privacy/field-errors.ts';

interface Errors {
  name?: string;
  day?: string;
}

const render = (initial: { name: string; day: string }) =>
  renderHook((values: { name: string; day: string }) => useFieldErrors<Errors>(values), {
    initialProps: initial,
  });

describe('칸의 오류', () => {
  it('값이 바뀐 칸의 오류만 지우고, 앞의 값으로 되돌려도 다시 보이지 않는다', () => {
    const { result, rerender } = render({ name: '', day: '' });
    act(() => {
      result.current[1]({ name: '이름', day: '날짜' });
    });
    expect(result.current[0]).toEqual({ name: '이름', day: '날짜' });

    rerender({ name: '가', day: '' });
    expect(result.current[0]).toEqual({ day: '날짜' });
    rerender({ name: '', day: '' });
    expect(result.current[0]).toEqual({ day: '날짜' });
  });

  it('보내는 동안 고친 칸에는 늦게 온 서버의 오류를 보이지 않는다', () => {
    const { result, rerender } = render({ name: '가', day: '1' });
    const setAtSend = result.current[1];
    rerender({ name: '나', day: '1' });
    act(() => {
      setAtSend({ name: '이름', day: '날짜' });
    });
    expect(result.current[0]).toEqual({ day: '날짜' });
  });
});
