import {
  type FocusEvent,
  type KeyboardEvent,
  type MouseEvent,
  type PointerEvent,
  type RefObject,
  useCallback,
  useLayoutEffect,
  useMemo,
  useState,
} from 'react';
import { focusByCode } from './focus.tsx';
import { type PointerPresenceProps, movesActive, usePointerPresence } from './pointer.ts';

/**
 * 2차원 이동 도우미 (APG Grid·Treegrid의 "Keyboard Interaction"). Grid와 Treegrid가 함께 쓴다.
 * 1차원 목록 이동은 `listMoveOf`·`moveListIndex`, 묶음에 Tab 한 번은 `useRovingTabIndex`다.
 */

/** 칸 사이의 이동 */
export type GridMove =
  | 'left'
  | 'right'
  | 'up'
  | 'down'
  /** Home: 이 행의 첫 칸 (행에 초점이 있으면 첫 행) */
  | 'rowStart'
  /** End: 이 행의 끝 칸 (행에 초점이 있으면 끝 행) */
  | 'rowEnd'
  /** Ctrl+Home */
  | 'first'
  /** Ctrl+End */
  | 'last'
  | 'pageUp'
  | 'pageDown';

/**
 * 키를 칸 이동으로 읽는다. 해당 없는 키(Shift·Alt를 함께 누른 것 포함)는 null.
 * 오른쪽에서 왼쪽으로 쓰는 문서는 `rtl`로 좌·우를 바꾼다. 입력기 조합 중인 키는 쓰지 않는다.
 */
export function gridMoveOf(
  event: Pick<globalThis.KeyboardEvent, 'key' | 'ctrlKey' | 'metaKey' | 'shiftKey' | 'altKey'> & {
    isComposing?: boolean;
  },
  { rtl = false }: { rtl?: boolean } = {},
): GridMove | null {
  if (event.isComposing === true || event.shiftKey || event.altKey) return null;
  const ctrl = event.ctrlKey || event.metaKey;
  switch (event.key) {
    case 'ArrowRight':
      return ctrl ? null : rtl ? 'left' : 'right';
    case 'ArrowLeft':
      return ctrl ? null : rtl ? 'right' : 'left';
    case 'ArrowUp':
      return ctrl ? null : 'up';
    case 'ArrowDown':
      return ctrl ? null : 'down';
    case 'Home':
      return ctrl ? 'first' : 'rowStart';
    case 'End':
      return ctrl ? 'last' : 'rowEnd';
    case 'PageUp':
      return ctrl ? null : 'pageUp';
    case 'PageDown':
      return ctrl ? null : 'pageDown';
    default:
      return null;
  }
}

/** 칸의 자리. `col`이 -1이면 행 자체(Treegrid의 행 초점) */
export interface GridPosition {
  row: number;
  col: number;
}

export interface GridMoveOptions {
  rowCount: number;
  colCount: number;
  /** PageUp·PageDown이 옮기는 행 수. 기본 5 */
  pageSize?: number;
  /**
   * Ctrl+Home·Ctrl+End가 같은 열의 첫 행·끝 행으로 갈지. 기본 false(Grid: 첫 칸·끝 칸).
   * Treegrid는 true(APG Treegrid: "같은 열의 첫 행")
   */
  keepColumn?: boolean;
}

/**
 * `from`에서 `move`로 옮긴 자리. 가장자리에서는 멈춘다(이어지지 않는다, APG).
 * 행 초점(`col` -1)에서는 좌·우를 부르는 쪽이 처리하므로 그대로 돌려주고, Home·End는 첫 행·끝 행이다.
 */
export function moveGridPosition(
  from: GridPosition,
  move: GridMove,
  { rowCount, colCount, pageSize = 5, keepColumn = false }: GridMoveOptions,
): GridPosition {
  if (rowCount === 0) return from;
  const lastRow = rowCount - 1;
  const lastCol = colCount - 1;
  const row = (next: number) => ({ row: Math.min(Math.max(next, 0), lastRow), col: from.col });
  const rowFocus = from.col < 0;
  switch (move) {
    case 'left':
      return rowFocus ? from : { row: from.row, col: Math.max(from.col - 1, 0) };
    case 'right':
      return rowFocus ? from : { row: from.row, col: Math.min(from.col + 1, lastCol) };
    case 'up':
      return row(from.row - 1);
    case 'down':
      return row(from.row + 1);
    case 'pageUp':
      return row(from.row - pageSize);
    case 'pageDown':
      return row(from.row + pageSize);
    case 'rowStart':
      return rowFocus ? row(0) : { row: from.row, col: 0 };
    case 'rowEnd':
      return rowFocus ? row(lastRow) : { row: from.row, col: lastCol };
    case 'first':
      return rowFocus || keepColumn ? row(0) : { row: 0, col: 0 };
    case 'last':
      return rowFocus || keepColumn ? row(lastRow) : { row: lastRow, col: lastCol };
  }
}

/** 칸 안에서 초점을 대신 받는 조작 요소 (APG: 칸에 위젯이 하나 있으면 칸이 아니라 위젯이 초점을 받는다) */
const CELL_WIDGET =
  'a[href], button, input, select, textarea, [tabindex]:not([data-kasl-grid-cell])';
/** 화살표를 스스로 쓰는 입력 요소. 여기서 누른 키는 칸 이동으로 쓰지 않는다 */
const TEXT_ENTRY = 'input, textarea, select, [contenteditable]:not([contenteditable="false"])';

export const GRID_CELL_ATTRIBUTE = 'data-kasl-grid-cell';
export const GRID_ROW_ATTRIBUTE = 'data-kasl-grid-row';

/** 칸 요소에 붙일 속성 */
export function gridCellAttributes(row: number, col: number): Record<string, string> {
  return { [GRID_CELL_ATTRIBUTE]: `${String(row)}:${String(col)}` };
}

/** 행 요소에 붙일 속성 (행 초점을 쓰는 Treegrid) */
export function gridRowAttributes(row: number): Record<string, string> {
  return { [GRID_ROW_ATTRIBUTE]: String(row) };
}

function positionOf(element: Element, root: HTMLElement, rowFocus: boolean): GridPosition | null {
  const cell = element.closest(`[${GRID_CELL_ATTRIBUTE}]`);
  if (cell !== null && root.contains(cell)) {
    const [row, col] = (cell.getAttribute(GRID_CELL_ATTRIBUTE) ?? '').split(':').map(Number);
    if (row !== undefined && col !== undefined) return { row, col };
  }
  const rowElement = rowFocus ? element.closest(`[${GRID_ROW_ATTRIBUTE}]`) : null;
  if (rowElement !== null && root.contains(rowElement)) {
    return { row: Number(rowElement.getAttribute(GRID_ROW_ATTRIBUTE)), col: -1 };
  }
  return null;
}

function focusTargetOf(element: HTMLElement): HTMLElement {
  if (!element.hasAttribute(GRID_CELL_ATTRIBUTE)) return element;
  return element.querySelector<HTMLElement>(CELL_WIDGET) ?? element;
}

export interface GridFocusOptions extends GridMoveOptions {
  /** 행 자체가 초점을 받을지 (Treegrid). 기본 false */
  rowFocus?: boolean;
}

export interface GridFocus {
  /** Tab이 멈추는 자리 */
  active: GridPosition;
  /**
   * 포인터를 올린 칸. 모양은 이 칸에 초점 표시와 같은 칸 표시를 그린다(칸에 `data-hover`).
   * 초점과 Tab 자리(`active`)는 따라가지 않는다. 포인터가 묶음을 떠나거나, 묶음 안에서 키를 누르거나 눌렀거나,
   * 칸 안에서 편집 중이면 null(포인터가 다시 움직이면 다시 정한다)
   */
  hovered: GridPosition | null;
  /**
   * 자리를 옮기고 그 칸(또는 칸 안의 위젯)에 초점을 준다. 포인터로 옮길 때는 `{ pointer: true }`를 준다:
   * 스크롤하지 않고 사용자의 활동으로 세지 않는다(`focusByCode`)
   */
  focusAt: (position: GridPosition, options?: { pointer?: boolean }) => void;
  /** 묶음(grid) 요소의 `onKeyDown`. 칸 이동 키를 처리했으면 true. 그 밖의 키(Enter, Space…)는 부르는 쪽이 처리한다 */
  onKeyDown: (event: KeyboardEvent<HTMLElement>) => boolean;
  /** 묶음 요소의 `onFocus`. 누르거나 Tab으로 들어온 칸을 활성 자리로 삼는다 */
  onFocus: (event: FocusEvent<HTMLElement>) => void;
  /** 이벤트가 일어난 칸의 자리 */
  positionOfEvent: (event: { target: EventTarget }) => GridPosition | null;
  /**
   * 묶음 요소에 펼쳐 넣는 포인터 처리: 포인터는 표시(`hovered`)만 옮기고 초점과 Tab 자리는 그대로 둔다(누름과
   * 키보드로만 바뀐다). 칸을 누르면 그 칸(칸 안의 위젯)이 초점을 받고 마우스 표시를 지운다. 포인터가 움직이면 묶음에
   * `data-pointer`가 붙고, 묶음 안에서 키를 누르거나, 누르거나, Tab으로 밖에서 들어올 때까지 남는다(포인터가 떠나도 남는다).
   * 모양은 마우스가 초점 칸이 아닌 다른 칸 위에 있는 동안만 초점 표시를 숨긴다(`kasl-grid-marks`). 칸 안의 입력란에서
   * 편집 중이면 붙이지 않는다
   */
  pointerProps: PointerPresenceProps & {
    onPointerDown: () => void;
    onClick: (event: MouseEvent<HTMLElement>) => void;
  };
}

/**
 * 2차원 roving tabindex (APG Grid "Keyboard Interaction"). 묶음에 Tab은 한 번만 멈추고(마지막으로 머문 칸),
 * 안에서는 화살표·Home·End·Ctrl+Home·Ctrl+End·PageUp·PageDown으로 칸을 옮긴다.
 *
 * - 칸 요소에는 `gridCellAttributes(row, col)`, 행 초점을 쓰면 행 요소에 `gridRowAttributes(row)`를 붙인다.
 *   `tabIndex`는 이 도우미가 DOM에 직접 매긴다(부르는 쪽은 칸에 `tabIndex`를 주지 않는다).
 * - 칸 안에 링크·버튼 같은 조작 요소가 있으면 칸 대신 그 요소가 초점을 받는다 (APG).
 * - 입력란 안에서 누른 화살표는 칸 이동으로 쓰지 않는다. 입력기 조합 중인 키도 쓰지 않는다.
 * - 포인터는 표시만 옮기고 초점과 Tab 자리는 옮기지 않는다(`pointerProps`, `hovered`). 누르면 그 칸이 초점을 받는다.
 */
export function useGridFocus(
  rootRef: RefObject<HTMLElement | null>,
  options: GridFocusOptions,
): GridFocus {
  const { rowCount, colCount, pageSize = 5, keepColumn = false, rowFocus = false } = options;
  const [stored, setStored] = useState<GridPosition>({ row: 0, col: rowFocus ? -1 : 0 });
  const activeRow = Math.min(stored.row, Math.max(rowCount - 1, 0));
  const activeCol = Math.min(stored.col, colCount - 1);
  const active = useMemo(() => ({ row: activeRow, col: activeCol }), [activeRow, activeCol]);
  const activeKey = `${String(active.row)}:${String(active.col)}`;

  // 칸을 다시 그릴 때마다 tabIndex를 다시 매긴다(칸 안의 위젯은 부르는 쪽의 내용이라 props로 줄 수 없다)
  useLayoutEffect(() => {
    const root = rootRef.current;
    if (root === null) return;
    const targets = root.querySelectorAll<HTMLElement>(
      rowFocus ? `[${GRID_CELL_ATTRIBUTE}], [${GRID_ROW_ATTRIBUTE}]` : `[${GRID_CELL_ATTRIBUTE}]`,
    );
    for (const element of targets) {
      const key = element.hasAttribute(GRID_CELL_ATTRIBUTE)
        ? element.getAttribute(GRID_CELL_ATTRIBUTE)
        : `${element.getAttribute(GRID_ROW_ATTRIBUTE) ?? ''}:-1`;
      const target = focusTargetOf(element);
      if (target !== element) element.removeAttribute('tabindex');
      target.tabIndex = key === activeKey ? 0 : -1;
    }
  });

  const elementAt = useCallback(
    (position: GridPosition): HTMLElement | null => {
      const root = rootRef.current;
      if (root === null) return null;
      return position.col < 0
        ? root.querySelector<HTMLElement>(`[${GRID_ROW_ATTRIBUTE}="${String(position.row)}"]`)
        : root.querySelector<HTMLElement>(
            `[${GRID_CELL_ATTRIBUTE}="${String(position.row)}:${String(position.col)}"]`,
          );
    },
    [rootRef],
  );

  const focusAt = useCallback(
    (position: GridPosition, { pointer = false }: { pointer?: boolean } = {}) => {
      setStored(position);
      const element = elementAt(position);
      if (element === null) return;
      const target = focusTargetOf(element);
      if (pointer) {
        focusByCode(target, { preventScroll: true });
        return;
      }
      target.focus();
      // jsdom에는 scrollIntoView가 없다
      if (typeof target.scrollIntoView === 'function') target.scrollIntoView({ block: 'nearest' });
    },
    [elementAt],
  );

  const positionOfEvent = useCallback(
    (event: { target: EventTarget }) => {
      const root = rootRef.current;
      if (root === null || !(event.target instanceof Element)) return null;
      return positionOf(event.target, root, rowFocus);
    },
    [rootRef, rowFocus],
  );

  const onKeyDown = useCallback(
    (event: KeyboardEvent<HTMLElement>) => {
      if (event.target instanceof Element && event.target.closest(TEXT_ENTRY) !== null)
        return false;
      const rtl = getComputedStyle(event.currentTarget).direction === 'rtl';
      const move = gridMoveOf(
        {
          key: event.key,
          ctrlKey: event.ctrlKey,
          metaKey: event.metaKey,
          shiftKey: event.shiftKey,
          altKey: event.altKey,
          isComposing: event.nativeEvent.isComposing,
        },
        { rtl },
      );
      if (move === null) return false;
      const from = positionOfEvent(event) ?? active;
      event.preventDefault();
      const next = moveGridPosition(from, move, { rowCount, colCount, pageSize, keepColumn });
      focusAt(next);
      return true;
    },
    [active, colCount, focusAt, keepColumn, pageSize, positionOfEvent, rowCount],
  );

  const [hovered, setHovered] = useState<GridPosition | null>(null);
  const presence = usePointerPresence();
  const { onPointerMove: markPointer, onKeyDownCapture: pointerOff } = presence.props;
  /** 키를 누르거나 칸을 누르면 마우스 모드를 끄고 마우스 칸 표시를 지운다(포인터가 다시 움직이면 다시 그린다) */
  const keyboardUsed = useCallback(() => {
    pointerOff();
    setHovered(null);
  }, [pointerOff]);

  const onFocus = useCallback(
    (event: FocusEvent<HTMLElement>) => {
      const position = positionOfEvent(event);
      if (position === null) return;
      setStored((previous) =>
        previous.row === position.row && previous.col === position.col ? previous : position,
      );
      // Tab으로 밖에서 들어왔으면 키는 밖에서 눌렸으므로 여기서 포인터 쪽 표시를 끈다(표시는 초점 하나)
      const from = event.relatedTarget;
      const entered = !(from instanceof Node && event.currentTarget.contains(from));
      if (entered && event.target instanceof Element && event.target.matches(':focus-visible'))
        keyboardUsed();
    },
    [keyboardUsed, positionOfEvent],
  );
  const onPointerMove = useCallback(
    (event: PointerEvent) => {
      const root = rootRef.current;
      if (root === null || !movesActive(event) || !(event.target instanceof Element)) return;
      const focused = document.activeElement;
      // 칸 안의 입력란·편집 영역에서 편집 중이면 표시하지 않는다(글자 커서 자리의 초점 선이 보여야 한다)
      if (focused !== null && root.contains(focused) && focused.closest(TEXT_ENTRY) !== null) {
        keyboardUsed();
        setHovered(null);
        return;
      }
      markPointer(event);
      const cell = event.target.closest(`[${GRID_CELL_ATTRIBUTE}]`);
      // 포인터는 늘 칸 단위다(행 초점을 쓰는 Treegrid도 칸)
      const position = cell !== null && root.contains(cell) ? positionOf(cell, root, false) : null;
      setHovered((previous) =>
        previous?.row === position?.row && previous?.col === position?.col ? previous : position,
      );
    },
    [keyboardUsed, markPointer, rootRef],
  );
  // 포인터가 떠나면 마우스 칸 표시만 지운다. 초점 표시는 다른 칸 위에 마우스가 있을 때만 숨으므로 다시 보인다
  const onPointerLeave = useCallback(() => {
    setHovered(null);
  }, []);
  // 칸을 눌렀는데 초점이 그 칸에 들어오지 않았으면(칸 안에 위젯이 있어 칸 자체는 초점을 받지 않는다) 그 칸으로 옮긴다
  const onClick = useCallback(
    (event: MouseEvent<HTMLElement>) => {
      const root = rootRef.current;
      if (root === null || !(event.target instanceof Element)) return;
      const cell = event.target.closest(`[${GRID_CELL_ATTRIBUTE}]`);
      if (cell === null || !root.contains(cell) || cell.contains(document.activeElement)) return;
      const position = positionOf(cell, root, false);
      if (position !== null) focusAt(position, { pointer: true });
    },
    [focusAt, rootRef],
  );
  const pointerProps = useMemo(
    () => ({
      ...presence.props,
      onPointerMove,
      onPointerLeave,
      onKeyDownCapture: keyboardUsed,
      onPointerDown: keyboardUsed,
      onClick,
    }),
    [keyboardUsed, onClick, onPointerLeave, onPointerMove, presence.props],
  );

  return { active, hovered, focusAt, onKeyDown, onFocus, positionOfEvent, pointerProps };
}
