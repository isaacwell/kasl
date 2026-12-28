import {
  type CSSProperties,
  type KeyboardEvent,
  type PointerEvent,
  type ReactNode,
  useId,
  useRef,
} from 'react';
import { valueStepOf } from './a11y/keys.ts';
import { useControllableState } from './state.ts';

export interface WindowSplitterClassNames {
  root?: string;
  /** 첫째 창(크기를 바꾸는 창) */
  primary?: string;
  /** `role="separator"`. 접힌 상태는 `data-collapsed` */
  separator?: string;
  secondary?: string;
}

/** 나눔 막대 이름: 첫째 창에 보이는 제목이 있으면 그 `id`(`labelledBy`), 없으면 `label` */
export type WindowSplitterName =
  { label: string; labelledBy?: never } | { labelledBy: string; label?: never };

export type WindowSplitterProps = WindowSplitterName & {
  /**
   * 나눔 막대의 방향. `vertical`(기본): 세로 막대가 좌·우 창을 나누고 좌·우 화살표로 옮긴다.
   * `horizontal`: 가로 막대가 위·아래 창을 나누고 위·아래 화살표로 옮긴다
   */
  orientation?: 'vertical' | 'horizontal';
  /** 첫째 창의 크기(전체의 %). 주면 밖에서 상태를 쥔다 */
  value?: number;
  /** 기본 50 */
  defaultValue?: number;
  onChange?: (value: number) => void;
  /** 첫째 창이 가장 작을 때(접힘). 기본 0 */
  min?: number;
  /** 첫째 창이 가장 클 때. 기본 100 */
  max?: number;
  /** 화살표 한 번에 옮기는 %. 기본 5. PageUp·PageDown은 그 4배 */
  step?: number;
  /** 첫째 창 (왼쪽 또는 위. 오른쪽에서 왼쪽으로 쓰는 문서에서는 오른쪽) */
  primary: ReactNode;
  secondary: ReactNode;
  classNames?: WindowSplitterClassNames;
};

/**
 * 분할 막대 (APG Window Splitter): 두 창 사이의 막대로 첫째 창의 크기를 바꾼다(목록과 미리보기, 문서와 설명).
 *
 * - 막대는 초점을 받는 `role="separator"`이고 `aria-valuenow`(첫째 창의 %), `aria-valuemin`, `aria-valuemax`,
 *   `aria-controls`(첫째 창)를 갖는다. 이름은 첫째 창의 이름이다.
 * - 키보드(`valueStepOf`): 세로 막대는 좌·우 화살표, 가로 막대는 위·아래 화살표로 한 칸, PageUp·PageDown은 큰 칸,
 *   Home·End는 가장 작게·크게. Enter는 첫째 창을 접고(`min`), 접혀 있으면 접기 전 자리로 되돌린다.
 * - 포인터로 끌어 옮길 수 있다. 끌지 않고 누르기만 하면 Enter와 같이 접고 편다(끌기 없이 한 번 누르는 대안, KWCAG 6.5.1).
 * - 막대의 누르는 폭은 24px 이상이다(모양은 기본 UI가 정한다, 2.5.8). 창의 내용은 고정 높이에 넘친 글을 숨기지 않는다.
 *
 * 사람 확인(국내 화면 낭독기): 막대가 "구분선"·"분할 창" 등으로 이름과 함께 읽히는지, 값(%)이 읽히고 키로 바꿀 때
 * 새 값이 읽히는지, 접었을 때 첫째 창의 내용이 가상 커서에서 빠지는지.
 */
export function WindowSplitter(props: WindowSplitterProps) {
  const {
    orientation = 'vertical',
    value,
    defaultValue = 50,
    onChange,
    min = 0,
    max = 100,
    step = 5,
    primary,
    secondary,
    classNames = {},
  } = props;
  const [size, setSize] = useControllableState(value, defaultValue, onChange);
  const rootRef = useRef<HTMLDivElement>(null);
  // 접기 전의 크기 (Enter로 되돌릴 자리)
  const restoreTo = useRef(size > min ? size : defaultValue);
  const drag = useRef<{ x: number; y: number; moved: boolean } | null>(null);
  const primaryId = useId();
  const vertical = orientation === 'vertical';
  const collapsed = size <= min;

  const change = (next: number) => {
    const clamped = Math.min(Math.max(Math.round(next), min), max);
    if (clamped === size) return;
    if (size > min) restoreTo.current = size;
    setSize(clamped);
  };

  const toggleCollapse = () => {
    if (collapsed) {
      setSize(restoreTo.current > min ? restoreTo.current : Math.min(Math.max(50, min), max));
    } else {
      change(min);
    }
  };

  const onKeyDown = (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.nativeEvent.isComposing || event.altKey || event.ctrlKey || event.metaKey) return;
    if (event.key === 'Enter') {
      event.preventDefault();
      toggleCollapse();
      return;
    }
    // 세로 막대는 좌·우만, 가로 막대는 위·아래만 쓴다. 가로 막대에서 아래 화살표는 막대를 내려 첫째(위) 창을 키운다
    if (vertical && (event.key === 'ArrowUp' || event.key === 'ArrowDown')) return;
    if (!vertical && (event.key === 'ArrowLeft' || event.key === 'ArrowRight')) return;
    const key = vertical
      ? event.key
      : event.key === 'ArrowDown'
        ? 'ArrowUp'
        : event.key === 'ArrowUp'
          ? 'ArrowDown'
          : event.key;
    const rtl = getComputedStyle(event.currentTarget).direction === 'rtl';
    const next = valueStepOf(key, size, {
      min,
      max,
      step,
      pageStep: step * 4,
      horizontal: vertical,
      rtl,
    });
    if (next === null) return;
    event.preventDefault();
    change(next);
  };

  const positionOf = (event: PointerEvent<HTMLDivElement>): number | null => {
    const box = rootRef.current?.getBoundingClientRect();
    if (box === undefined || box.width === 0 || box.height === 0) return null;
    if (!vertical) return ((event.clientY - box.top) / box.height) * 100;
    const rtl = getComputedStyle(event.currentTarget).direction === 'rtl';
    const fromStart = rtl ? box.right - event.clientX : event.clientX - box.left;
    return (fromStart / box.width) * 100;
  };

  const flex = (basis: number): CSSProperties => ({ flex: `0 0 ${String(basis)}%`, minWidth: 0 });

  return (
    <div
      ref={rootRef}
      className={classNames.root}
      style={{ display: 'flex', flexDirection: vertical ? 'row' : 'column' }}
    >
      <div id={primaryId} className={classNames.primary} style={flex(size)} hidden={collapsed}>
        {primary}
      </div>
      {/* 초점을 받는 separator는 위젯이다 (APG Window Splitter) */}
      {/* eslint-disable-next-line jsx-a11y/no-noninteractive-element-interactions */}
      <div
        role="separator"
        // eslint-disable-next-line jsx-a11y/no-noninteractive-tabindex
        tabIndex={0}
        aria-orientation={orientation}
        aria-valuenow={size}
        aria-valuemin={min}
        aria-valuemax={max}
        aria-controls={primaryId}
        aria-label={props.label}
        aria-labelledby={props.labelledBy}
        data-collapsed={collapsed ? '' : undefined}
        className={classNames.separator}
        style={{ flex: '0 0 auto', touchAction: 'none' }}
        onKeyDown={onKeyDown}
        onPointerDown={(event) => {
          if (event.button !== 0) return;
          event.currentTarget.setPointerCapture(event.pointerId);
          drag.current = { x: event.clientX, y: event.clientY, moved: false };
        }}
        onPointerMove={(event) => {
          const state = drag.current;
          if (state === null) return;
          // 누르는 동안의 작은 떨림은 끌기로 보지 않는다(누르기만 하면 접고 편다)
          if (!state.moved && Math.hypot(event.clientX - state.x, event.clientY - state.y) < 4)
            return;
          const next = positionOf(event);
          if (next === null) return;
          state.moved = true;
          change(next);
        }}
        onPointerUp={(event) => {
          const state = drag.current;
          drag.current = null;
          if (event.currentTarget.hasPointerCapture(event.pointerId)) {
            event.currentTarget.releasePointerCapture(event.pointerId);
          }
          if (state !== null && !state.moved) toggleCollapse();
        }}
        onPointerCancel={() => {
          drag.current = null;
        }}
      />
      <div className={classNames.secondary} style={{ flex: '1 1 0', minWidth: 0 }}>
        {secondary}
      </div>
    </div>
  );
}
