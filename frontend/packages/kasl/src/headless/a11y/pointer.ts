import { type FocusEvent, type PointerEvent, useCallback, useMemo, useState } from 'react';

/**
 * 포인터로 활성 항목 옮기기. 목록 상자·자동 완성 목록·트리 보기·메뉴·그리드·트리 그리드가 함께 쓴다.
 *
 * 잠깐 열렸다 닫히는 목록(자동 완성 목록, 선택 칸의 목록, 메뉴)은 마우스를 올린 항목이 활성 항목이 된다(메뉴는 초점도 옮긴다).
 * 화면에 늘 떠 있는 부품(그리드·트리 그리드, 트리 보기, 따로 놓인 목록 상자)은 마우스 표시만 옮기고 활성 항목·초점과
 * Tab 자리는 옮기지 않는다(그리드는 `useGridFocus`, 트리 보기·목록 상자는 `usePointerHover`). 마우스 표시는
 * 활성 표시와 같은 모양이고, 마우스가 활성 항목이 아닌 항목 위에 있을 때만 활성 표시를 숨긴다(표시는 늘 하나).
 * 키를 누르면 포인터가 다시 움직일 때까지 포인터 쪽 표시를 끈다(포인터 아래에 남은 항목과 키보드 위치가
 * 둘 다 보이지 않게). 터치는 올림(hover)이 없으므로 쓰지 않는다: 손가락으로 끌어 스크롤할 때 활성 항목이 따라 움직이지 않게.
 */

/** 이 포인터 이벤트로 활성 항목을 옮길지 (터치는 옮기지 않는다) */
export function movesActive(event: Pick<PointerEvent, 'pointerType'>): boolean {
  return event.pointerType !== 'touch';
}

export interface PointerPresenceProps {
  /** 포인터가 묶음 위에서 움직였고 그 뒤로 키를 누르지 않았을 때만 붙는다. 모양은 이 속성으로 포인터 쪽 표시를 켠다 */
  'data-pointer': '' | undefined;
  onPointerMove: (event: PointerEvent) => void;
  onPointerLeave: () => void;
  onKeyDownCapture: () => void;
}

export interface PointerPresence {
  /** 포인터가 묶음 위에 있고, 그 뒤로 키보드를 쓰지 않았다 */
  pointer: boolean;
  /** 묶음 요소(listbox, tree, menu, grid, treegrid)에 펼쳐 넣는다 */
  props: PointerPresenceProps;
}

/** 포인터가 묶음 위에 있는지 (키보드를 쓰면 다시 움직일 때까지 꺼진다) */
export function usePointerPresence(): PointerPresence {
  const [pointer, setPointer] = useState(false);
  const onPointerMove = useCallback((event: PointerEvent) => {
    if (movesActive(event)) setPointer(true);
  }, []);
  const off = useCallback(() => {
    setPointer(false);
  }, []);
  const props = useMemo(
    () => ({
      'data-pointer': pointer ? ('' as const) : undefined,
      onPointerMove,
      onPointerLeave: off,
      onKeyDownCapture: off,
    }),
    [off, onPointerMove, pointer],
  );
  return { pointer, props };
}

export interface PointerHover {
  /** 마우스로 쓰는 중이다(포인터가 움직였고 그 뒤로 묶음 안에서 누르거나 키를 누르거나 키보드로 들어오지 않았다) */
  pointer: boolean;
  /** 마우스를 올린 항목 요소의 `id`. 마우스로 쓰는 중이 아니거나 항목 밖(쓸 수 없는 항목 포함)이면 null */
  hovered: string | null;
  /**
   * 활성 항목의 표시를 숨길지: 마우스가 활성 항목(`activeId`)이 아닌 다른 항목 위에 있을 때만 true.
   * 마우스가 묶음을 떠났거나 활성 항목 위에 있으면 활성 표시가 보인다
   */
  hidesActive: (activeId: string | null | undefined) => boolean;
  /** 묶음 요소에 펼쳐 넣는다 */
  props: PointerPresenceProps;
  /** 묶음 요소의 `onFocus`에서 부른다: 밖에서 키보드로 들어오면 마우스 모드를 끈다 */
  onFocus: (event: FocusEvent<HTMLElement>) => void;
  /**
   * 항목을 눌렀을 때 부른다: 마우스 모드를 끄고 마우스 표시를 지운다. 누른 항목이 활성이 되어 그 표시가 보인다
   * (마우스로 눌러 `:focus-visible`이 아니어도). 포인터가 다시 움직이면 그 자리에 마우스 표시를 다시 그린다
   */
  pressed: () => void;
}

/**
 * 늘 떠 있는 목록(트리 보기, 따로 놓인 목록 상자)의 포인터. 그리드의 `useGridFocus`와 같은 규칙이다.
 *
 * - 마우스는 그 항목에 마우스 표시만 그린다(`hovered`, 항목의 `data-hover`). 활성 항목과 Tab 자리는 누름과 키보드로만 바뀐다.
 *   쓸 수 없는 항목(`aria-disabled`)은 마우스에 반응하지 않는다(`hovered`가 null이라 활성 표시가 그대로 보인다).
 * - 마우스가 움직이면 묶음에 `data-pointer`가 붙는다. 모양은 마우스 표시와 활성 표시를 같은 모양으로 그리고, 마우스가 다른 항목
 *   위에 있는 동안만 활성 표시를 숨긴다(`hidesActive`).
 * - 묶음 안에서 키를 누르거나, 항목을 누르거나, Tab으로 밖에서 들어오면 마우스 모드를 끄고 마우스 표시를 지운다.
 *   마우스가 떠나면 마우스 표시만 지운다(`data-pointer`는 남는다).
 * - `itemOf`는 이벤트가 일어난 요소에서 항목 요소의 `id`를 찾는다(항목 밖이거나 쓸 수 없는 항목이면 null).
 */
export function usePointerHover(itemOf: (target: Element) => string | null): PointerHover {
  const [pointer, setPointer] = useState(false);
  const [hovered, setHovered] = useState<string | null>(null);
  const off = useCallback(() => {
    setPointer(false);
    setHovered(null);
  }, []);
  const onPointerMove = useCallback(
    (event: PointerEvent) => {
      if (!movesActive(event)) return;
      setPointer(true);
      setHovered(event.target instanceof Element ? itemOf(event.target) : null);
    },
    [itemOf],
  );
  const onPointerLeave = useCallback(() => {
    setHovered(null);
  }, []);
  const onFocus = useCallback(
    (event: FocusEvent<HTMLElement>) => {
      const from = event.relatedTarget;
      const entered = !(from instanceof Node && event.currentTarget.contains(from));
      if (entered && event.target instanceof Element && event.target.matches(':focus-visible'))
        off();
    },
    [off],
  );
  const shown = pointer ? hovered : null;
  const hidesActive = useCallback(
    (activeId: string | null | undefined) => shown !== null && shown !== activeId,
    [shown],
  );
  const props = useMemo(
    () => ({
      'data-pointer': pointer ? ('' as const) : undefined,
      onPointerMove,
      onPointerLeave,
      onKeyDownCapture: off,
    }),
    [off, onPointerLeave, onPointerMove, pointer],
  );
  return { pointer, hovered: shown, hidesActive, props, onFocus, pressed: off };
}
