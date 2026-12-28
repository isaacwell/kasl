import { type KeyboardEvent, useCallback, useEffect, useId, useRef, useState } from 'react';
import { type ListOrientation, listMoveOf, moveListIndex } from './keys.ts';

export interface ActiveDescendantOptions {
  /** 항목 수 */
  count: number;
  /** 화살표 방향. 기본 `vertical` */
  orientation?: ListOrientation;
  /** 끝에서 처음으로 이어질지. 기본 false (APG Listbox) */
  loop?: boolean;
  /** 건너뛸 항목 */
  isDisabled?: (index: number) => boolean;
  /** PageUp·PageDown을 쓸지. 기본 false */
  paging?: boolean;
  /** 처음 활성 항목. 기본 -1(없음) */
  initialIndex?: number;
  /** 활성 항목이 바뀔 때 (선택이 초점을 따라가는 단일 선택 Listbox 등) */
  onActiveChange?: (index: number) => void;
}

export interface ActiveDescendant {
  /** 지금 활성 항목. 없으면 -1 */
  activeIndex: number;
  /**
   * 활성 항목을 바꾼다. 포인터로 옮길 때는 `{ scroll: false }`를 준다: 포인터 아래 항목을 스크롤하면
   * 목록이 움직여 다른 항목이 포인터 아래로 온다
   */
  setActiveIndex: (index: number, options?: { scroll?: boolean }) => void;
  /** 초점을 쥔 요소(입력란, listbox, grid)에 줄 `aria-activedescendant` 값 */
  activeId: string | undefined;
  /** 항목의 `id` */
  idOf: (index: number) => string;
  /**
   * 초점을 쥔 요소의 키 처리기. 화살표·Home·End(·PageUp·PageDown)를 처리했으면 true.
   * Enter·Space·Esc·글자 입력은 부르는 쪽이 처리한다.
   */
  onKeyDown: (event: KeyboardEvent) => boolean;
}

/**
 * `aria-activedescendant` 방식의 초점 관리 (APG "Managing Focus in Composites").
 * 초점(DOM focus)은 입력란이나 묶음 요소에 남고, 화살표로 고른 "활성 항목"만 바뀐다. Combobox(입력란에 초점이 남아야 한다),
 * Listbox, Grid, Tree View가 함께 쓴다. 항목마다 초점을 옮기는 방식은 `useRovingTabIndex`다.
 *
 * - 활성 항목이 바뀌면 스크롤 상자 안에서 보이게 옮긴다(초점이 가려지지 않게, WCAG 2.4.11).
 * - 활성 항목의 모양은 `data-active` 등으로 부르는 쪽이 입힌다. 초점 테두리와 같은 굵기로 그린다(가상 초점도 보여야 한다, 6.1.2).
 */
export function useActiveDescendant({
  count,
  orientation = 'vertical',
  loop = false,
  isDisabled,
  paging = false,
  initialIndex = -1,
  onActiveChange,
}: ActiveDescendantOptions): ActiveDescendant {
  const baseId = useId();
  const [stored, setStored] = useState(initialIndex);
  const activeIndex = stored >= count ? count - 1 : stored;
  const idOf = useCallback((index: number) => `${baseId}-item-${String(index)}`, [baseId]);
  /** 마지막으로 바꾼 쪽이 스크롤을 원하는지 (포인터로 옮기면 false) */
  const scrollRef = useRef(true);

  const setActiveIndex = useCallback(
    (index: number, options?: { scroll?: boolean }) => {
      scrollRef.current = options?.scroll !== false;
      setStored(index);
      onActiveChange?.(index);
    },
    [onActiveChange],
  );

  useEffect(() => {
    if (activeIndex < 0 || !scrollRef.current) return;
    const element = document.getElementById(idOf(activeIndex));
    // jsdom에는 scrollIntoView가 없다
    if (typeof element?.scrollIntoView === 'function') element.scrollIntoView({ block: 'nearest' });
  }, [activeIndex, idOf]);

  const onKeyDown = useCallback(
    (event: KeyboardEvent) => {
      const rtl =
        event.currentTarget instanceof Element &&
        getComputedStyle(event.currentTarget).direction === 'rtl';
      const move = listMoveOf(event.key, orientation, { rtl, paging });
      if (move === null) return false;
      event.preventDefault();
      const next = moveListIndex(activeIndex, move, {
        count,
        loop,
        ...(isDisabled === undefined ? {} : { isDisabled }),
      });
      if (next !== activeIndex && next >= 0) setActiveIndex(next);
      return true;
    },
    [activeIndex, count, isDisabled, loop, orientation, paging, setActiveIndex],
  );

  return {
    activeIndex,
    setActiveIndex,
    activeId: activeIndex >= 0 ? idOf(activeIndex) : undefined,
    idOf,
    onKeyDown,
  };
}
