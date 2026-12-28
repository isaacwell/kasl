// @vitest-environment jsdom
import { act, cleanup, fireEvent, render, renderHook, screen } from '@testing-library/react';
import { type KeyboardEvent, useMemo, useRef } from 'react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { useActiveDescendant } from '../../src/headless/a11y/active-descendant.ts';
import {
  listMoveOf,
  matchesTypeahead,
  moveListIndex,
  useTypeahead,
  valueStepOf,
} from '../../src/headless/a11y/keys.ts';
import { computePopupPosition, useDismiss } from '../../src/headless/a11y/popup.ts';
import { useControllableState } from '../../src/headless/state.ts';

/* 여러 패턴 부품이 함께 쓰는 도우미. 패턴 부품의 테스트는 이 도우미를 다시 테스트하지 않는다. */

afterEach(() => {
  cleanup();
});

describe('listMoveOf, moveListIndex', () => {
  it('방향에 맞는 화살표만 이동으로 읽고, 오른쪽에서 왼쪽으로 쓰는 문서는 좌·우를 바꾼다', () => {
    expect(listMoveOf('ArrowDown', 'vertical')).toBe('next');
    expect(listMoveOf('ArrowRight', 'vertical')).toBeNull();
    expect(listMoveOf('ArrowRight', 'horizontal')).toBe('next');
    expect(listMoveOf('ArrowRight', 'horizontal', { rtl: true })).toBe('previous');
    expect(listMoveOf('PageDown', 'vertical')).toBeNull();
    expect(listMoveOf('PageDown', 'vertical', { paging: true })).toBe('pageDown');
    expect(listMoveOf('Home', 'both')).toBe('first');
  });

  it('쓸 수 없는 항목을 건너뛰고, loop가 아니면 끝에서 멈춘다', () => {
    const isDisabled = (index: number) => index === 1;
    expect(moveListIndex(0, 'next', { count: 4, isDisabled })).toBe(2);
    expect(moveListIndex(3, 'next', { count: 4 })).toBe(3);
    expect(moveListIndex(3, 'next', { count: 4, loop: true })).toBe(0);
    expect(moveListIndex(-1, 'previous', { count: 4 })).toBe(3);
    expect(moveListIndex(2, 'first', { count: 4, isDisabled: (index) => index === 0 })).toBe(1);
    expect(moveListIndex(0, 'pageDown', { count: 30 })).toBe(10);
    expect(moveListIndex(5, 'pageUp', { count: 30 })).toBe(0);
    expect(moveListIndex(0, 'next', { count: 0 })).toBe(-1);
  });
});

describe('valueStepOf', () => {
  it('화살표는 한 칸, PageUp·PageDown은 큰 칸, Home·End는 끝값이고 범위 밖으로 나가지 않는다', () => {
    const range = { min: 0, max: 100, step: 5 };
    expect(valueStepOf('ArrowRight', 50, range)).toBe(55);
    expect(valueStepOf('ArrowDown', 50, range)).toBe(45);
    expect(valueStepOf('PageUp', 80, range)).toBe(100);
    expect(valueStepOf('Home', 50, range)).toBe(0);
    expect(valueStepOf('End', 50, range)).toBe(100);
    expect(valueStepOf('ArrowRight', 50, { ...range, rtl: true })).toBe(45);
    expect(valueStepOf('ArrowRight', 50, { ...range, horizontal: false })).toBeNull();
    expect(valueStepOf('ArrowUp', 0.2, { min: 0, max: 1, step: 0.1 })).toBe(0.3);
    expect(valueStepOf('Enter', 50, range)).toBeNull();
  });
});

describe('type-ahead', () => {
  it('matchesTypeahead: 앞부분이 같거나 한글 첫소리가 같으면 맞는다', () => {
    expect(matchesTypeahead('Seoul', 'se')).toBe(true);
    expect(matchesTypeahead('  서울', '서')).toBe(true);
    expect(matchesTypeahead('서울', 'ㅅ')).toBe(true);
    expect(matchesTypeahead('서울', 'ㅅㅇ')).toBe(true);
    expect(matchesTypeahead('부산', 'ㅅ')).toBe(false);
  });

  it('같은 글자를 거듭 치면 그 글자로 시작하는 항목을 돌고, 이어 치면 그 글자들로 시작하는 항목으로 간다', () => {
    vi.useFakeTimers();
    const labels = ['Apple', 'Banana', 'Blueberry', 'Cherry', null, 'Blackberry'];
    const { result } = renderHook(() => useTypeahead(() => labels));
    const key = (value: string) => new window.KeyboardEvent('keydown', { key: value });

    expect(result.current(key('b'), 0)).toBe(1);
    expect(result.current(key('b'), 1)).toBe(2);
    expect(result.current(key('b'), 2)).toBe(5);
    vi.advanceTimersByTime(600);
    expect(result.current(key('b'), 0)).toBe(1);
    expect(result.current(key('l'), 1)).toBe(2);
    expect(result.current(key('a'), 2)).toBe(5);
    vi.advanceTimersByTime(600);
    // 맞는 것이 없으면 그 자리에 머문다. 버퍼가 빈 Space와 글자가 아닌 키는 넘긴다
    expect(result.current(key('z'), 3)).toBe(3);
    vi.advanceTimersByTime(600);
    expect(result.current(key(' '), 3)).toBeNull();
    expect(result.current(key('ArrowDown'), 3)).toBeNull();
    vi.useRealTimers();
  });
});

describe('useActiveDescendant', () => {
  function Listbox({ onActive }: { onActive?: (index: number) => void }) {
    const options = ['One', 'Two', 'Three'];
    const active = useActiveDescendant({
      count: options.length,
      isDisabled: (index) => index === 1,
      ...(onActive === undefined ? {} : { onActiveChange: onActive }),
    });
    return (
      <div
        role="listbox"
        aria-label="Numbers"
        tabIndex={0}
        aria-activedescendant={active.activeId}
        onKeyDown={(event: KeyboardEvent) => {
          active.onKeyDown(event);
        }}
      >
        {options.map((option, index) => (
          <div
            key={option}
            id={active.idOf(index)}
            role="option"
            aria-selected={index === active.activeIndex}
          >
            {option}
          </div>
        ))}
      </div>
    );
  }

  it('초점은 묶음에 남고 화살표로 aria-activedescendant만 옮긴다. 쓸 수 없는 항목은 건너뛴다', () => {
    const onActive = vi.fn();
    render(<Listbox onActive={onActive} />);
    const listbox = screen.getByRole('listbox');
    listbox.focus();

    expect(listbox.hasAttribute('aria-activedescendant')).toBe(false);
    fireEvent.keyDown(listbox, { key: 'ArrowDown' });
    expect(listbox.getAttribute('aria-activedescendant')).toBe(
      screen.getByRole('option', { name: 'One' }).id,
    );
    fireEvent.keyDown(listbox, { key: 'ArrowDown' });
    expect(listbox.getAttribute('aria-activedescendant')).toBe(
      screen.getByRole('option', { name: 'Three' }).id,
    );
    fireEvent.keyDown(listbox, { key: 'Home' });
    expect(onActive).toHaveBeenLastCalledWith(0);
    expect(document.activeElement).toBe(listbox);
  });
});

describe('computePopupPosition', () => {
  const anchor = (top: number, left = 100) => new DOMRect(left, top, 120, 40);
  const viewport = { width: 1000, height: 800 };

  it('아래에 놓고, 자리가 모자라면 위로 뒤집는다', () => {
    expect(computePopupPosition(anchor(100), { width: 200, height: 300 }, viewport, {})).toEqual(
      expect.objectContaining({ side: 'bottom', top: 144, left: 100 }),
    );
    const flipped = computePopupPosition(anchor(600), { width: 200, height: 300 }, viewport, {});
    expect(flipped.side).toBe('top');
    expect(flipped.top).toBe(296);
  });

  it('화면 가장자리 밖으로 나가지 않게 안쪽으로 당긴다 (좁은 화면)', () => {
    const result = computePopupPosition(
      anchor(100, 300),
      { width: 200, height: 100 },
      { width: 320, height: 800 },
      {},
    );
    expect(result.left).toBe(112);
  });
});

describe('useDismiss', () => {
  function Popup({ onDismiss, onOuterKey }: { onDismiss: () => void; onOuterKey: () => void }) {
    const ref = useRef<HTMLDivElement>(null);
    const refs = useMemo(() => [ref], []);
    useDismiss(refs, { enabled: true, onDismiss });
    return (
      // 대화상자처럼 Esc를 받는 바깥 요소
      // eslint-disable-next-line jsx-a11y/no-static-element-interactions
      <div
        onKeyDown={(event) => {
          if (event.key === 'Escape') onOuterKey();
        }}
      >
        <div ref={ref}>
          <button type="button">Inside</button>
        </div>
        <button type="button">Outside</button>
      </div>
    );
  }

  it('Esc는 떠 있는 요소만 닫고 바깥(대화상자)으로 퍼지지 않는다', () => {
    const onDismiss = vi.fn();
    const onOuterKey = vi.fn();
    render(<Popup onDismiss={onDismiss} onOuterKey={onOuterKey} />);

    fireEvent.keyDown(screen.getByRole('button', { name: 'Inside' }), { key: 'Escape' });
    expect(onDismiss).toHaveBeenCalledWith('escape');
    expect(onOuterKey).not.toHaveBeenCalled();
  });

  it('바깥을 누르거나 초점이 바깥으로 나가면 닫는다', () => {
    const onDismiss = vi.fn();
    render(<Popup onDismiss={onDismiss} onOuterKey={vi.fn()} />);

    fireEvent.pointerDown(screen.getByRole('button', { name: 'Inside' }));
    expect(onDismiss).not.toHaveBeenCalled();
    fireEvent.pointerDown(screen.getByRole('button', { name: 'Outside' }));
    expect(onDismiss).toHaveBeenLastCalledWith('outside');
    act(() => {
      screen.getByRole('button', { name: 'Outside' }).focus();
    });
    expect(onDismiss).toHaveBeenCalledTimes(2);
  });
});

describe('useControllableState', () => {
  it('value가 없으면 안에서 쥐고, 있으면 onChange만 부른다', () => {
    const onChange = vi.fn();
    const inner = renderHook(() => useControllableState<string | undefined>(undefined, 'a'));
    act(() => {
      inner.result.current[1]('b');
    });
    expect(inner.result.current[0]).toBe('b');

    const outer = renderHook(() => useControllableState<string>('x', 'a', onChange));
    act(() => {
      outer.result.current[1]('y');
    });
    expect(outer.result.current[0]).toBe('x');
    expect(onChange).toHaveBeenCalledWith('y');
  });
});
