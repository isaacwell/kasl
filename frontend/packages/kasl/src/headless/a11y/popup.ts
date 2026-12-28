import { type CSSProperties, type RefObject, useEffect, useLayoutEffect, useState } from 'react';
import { isComposingKey } from './keys.ts';

export interface DismissOptions {
  /** 떠 있는 동안 true */
  enabled: boolean;
  /** 닫기 요청. 이유를 받는다: `escape`면 부르는 쪽이 초점을 연 요소로 돌린다 */
  onDismiss: (reason: 'escape' | 'outside') => void;
  /** Esc로 닫을지. 기본 true */
  escape?: boolean;
  /**
   * Esc를 닫는 데 쓰고 다른 곳으로 퍼지지 않게 할지. 기본 true. false면 닫으면서 Esc가 원래 받을 곳(도구 모음 등)에도 간다:
   * 초점을 받으면 뜨는 툴팁이 도구 모음의 "Esc로 편집 영역에 돌아가기"를 가로채지 않게 한다
   */
  stopEscape?: boolean;
  /** 바깥을 누르면(또는 초점이 바깥으로 나가면) 닫을지. 기본 true */
  outside?: boolean;
}

/**
 * 떠 있는 요소(Combobox 목록, 메뉴, 툴팁, 디스클로저 메뉴)를 Esc와 바깥 누름으로 닫는다.
 *
 * - Esc는 문서에서 **먼저**(capture) 받아 다른 곳으로 퍼지지 않게 한다. 대화상자 안의 목록에서 Esc를 누르면
 *   목록만 닫히고 대화상자는 그대로다(APG: Esc는 가장 안쪽 것부터 닫는다).
 * - 바깥 누름은 `refs`의 어느 요소에도 들어 있지 않은 곳을 누른 것이다(여는 버튼과 떠 있는 요소를 함께 넘긴다).
 * - 초점이 `refs` 밖으로 나가도 바깥으로 본다(Tab으로 떠난 경우).
 *
 * `refs` 배열과 `onDismiss`는 렌더마다 새로 만들지 않는다(`useMemo`·`useCallback`). 새로 만들면 처리기를 매번 다시 단다.
 */
export function useDismiss(
  refs: readonly RefObject<HTMLElement | null>[],
  { enabled, onDismiss, escape = true, outside = true, stopEscape = true }: DismissOptions,
): void {
  useEffect(() => {
    if (!enabled) return undefined;
    const inside = (target: EventTarget | null) =>
      target instanceof Node && refs.some((ref) => ref.current?.contains(target) === true);
    const onKeyDown = (event: KeyboardEvent) => {
      if (!escape || event.key !== 'Escape' || isComposingKey(event)) return;
      if (stopEscape) {
        event.preventDefault();
        event.stopPropagation();
      }
      onDismiss('escape');
    };
    const onPointerDown = (event: PointerEvent) => {
      if (outside && !inside(event.target)) onDismiss('outside');
    };
    const onFocusIn = (event: FocusEvent) => {
      if (outside && !inside(event.target)) onDismiss('outside');
    };
    document.addEventListener('keydown', onKeyDown, true);
    document.addEventListener('pointerdown', onPointerDown);
    document.addEventListener('focusin', onFocusIn);
    return () => {
      document.removeEventListener('keydown', onKeyDown, true);
      document.removeEventListener('pointerdown', onPointerDown);
      document.removeEventListener('focusin', onFocusIn);
    };
  }, [enabled, escape, onDismiss, outside, refs, stopEscape]);
}

export type PopupSide = 'bottom' | 'top' | 'left' | 'right';
export type PopupAlign = 'start' | 'center' | 'end';

export interface AnchoredPositionOptions {
  open: boolean;
  /** 기준 요소의 어느 쪽에 놓을지. 자리가 모자라면 반대쪽으로 뒤집는다. 기본 `bottom` */
  side?: PopupSide;
  /** 기준 요소와 어느 끝을 맞출지. 기본 `start` */
  align?: PopupAlign;
  /** 기준 요소와의 간격(px). 기본 4 */
  offset?: number;
  /** 화면 가장자리와의 최소 간격(px). 기본 8 */
  margin?: number;
  /** 기준 요소의 폭 이상으로 넓힐지 (Combobox 목록). 기본 false */
  matchWidth?: boolean;
}

export interface AnchoredPosition {
  /** 떠 있는 요소에 줄 스타일 (`position: fixed`) */
  style: CSSProperties;
  /** 실제로 놓인 쪽 (뒤집혔으면 반대쪽). `data-side`로 모양(화살표 방향)을 바꿀 때 쓴다 */
  side: PopupSide;
}

const OPPOSITE: Record<PopupSide, PopupSide> = {
  bottom: 'top',
  top: 'bottom',
  left: 'right',
  right: 'left',
};

/** 기준 상자와 떠 있는 요소의 크기로 자리를 계산한다 (화면 좌표). 테스트하기 쉽게 따로 둔다 */
export function computePopupPosition(
  anchor: DOMRect,
  floating: { width: number; height: number },
  viewport: { width: number; height: number },
  {
    side = 'bottom',
    align = 'start',
    offset = 4,
    margin = 8,
  }: Omit<AnchoredPositionOptions, 'open'>,
): { top: number; left: number; side: PopupSide; maxHeight: number } {
  const space: Record<PopupSide, number> = {
    bottom: viewport.height - anchor.bottom - offset - margin,
    top: anchor.top - offset - margin,
    right: viewport.width - anchor.right - offset - margin,
    left: anchor.left - offset - margin,
  };
  const need = side === 'top' || side === 'bottom' ? floating.height : floating.width;
  const placed = space[side] < need && space[OPPOSITE[side]] > space[side] ? OPPOSITE[side] : side;
  const vertical = placed === 'top' || placed === 'bottom';
  let top: number;
  let left: number;
  if (vertical) {
    top = placed === 'bottom' ? anchor.bottom + offset : anchor.top - offset - floating.height;
    left =
      align === 'start'
        ? anchor.left
        : align === 'end'
          ? anchor.right - floating.width
          : anchor.left + (anchor.width - floating.width) / 2;
  } else {
    left = placed === 'right' ? anchor.right + offset : anchor.left - offset - floating.width;
    top =
      align === 'start'
        ? anchor.top
        : align === 'end'
          ? anchor.bottom - floating.height
          : anchor.top + (anchor.height - floating.height) / 2;
  }
  // 화면 밖으로 나가지 않게 가장자리 안쪽으로 당긴다 (좁은 화면, 1.4.10)
  left = Math.min(
    Math.max(left, margin),
    Math.max(viewport.width - floating.width - margin, margin),
  );
  top = Math.min(
    Math.max(top, margin),
    Math.max(viewport.height - floating.height - margin, margin),
  );
  const maxHeight = Math.max(vertical ? space[placed] : viewport.height - 2 * margin, 0);
  return { top, left, side: placed, maxHeight };
}

const useIsomorphicLayoutEffect = typeof window === 'undefined' ? useEffect : useLayoutEffect;

/**
 * 떠 있는 요소를 기준 요소 옆에 놓는다 (Combobox 목록, 메뉴, 툴팁). `position: fixed`라 스크롤 상자에 잘리지 않는다.
 * 스크롤·창 크기·요소 크기가 바뀌면 다시 계산한다. 자리가 모자라면 반대쪽으로 뒤집고, 높이는 남은 자리까지로 줄인다
 * (넘치는 내용은 떠 있는 요소 안에서 스크롤한다).
 *
 * 떠 있는 요소가 초점을 받은 요소를 가리지 않는지(WCAG 2.4.11)는 부품 E2E에서 확인한다.
 */
export function useAnchoredPosition(
  anchorRef: RefObject<HTMLElement | null>,
  floatingRef: RefObject<HTMLElement | null>,
  { open, matchWidth = false, ...options }: AnchoredPositionOptions,
): AnchoredPosition {
  const [state, setState] = useState<AnchoredPosition>({
    style: { position: 'fixed', top: 0, left: 0, visibility: 'hidden' },
    side: options.side ?? 'bottom',
  });
  const { side, align, offset, margin } = options;

  useIsomorphicLayoutEffect(() => {
    if (!open) return undefined;
    const update = () => {
      const anchor = anchorRef.current;
      const floating = floatingRef.current;
      if (anchor === null || floating === null) return;
      const box = anchor.getBoundingClientRect();
      const result = computePopupPosition(
        box,
        { width: floating.offsetWidth, height: floating.offsetHeight },
        { width: document.documentElement.clientWidth, height: window.innerHeight },
        {
          ...(side === undefined ? {} : { side }),
          ...(align === undefined ? {} : { align }),
          ...(offset === undefined ? {} : { offset }),
          ...(margin === undefined ? {} : { margin }),
        },
      );
      setState({
        side: result.side,
        style: {
          position: 'fixed',
          top: result.top,
          left: result.left,
          maxHeight: result.maxHeight,
          ...(matchWidth ? { minWidth: box.width } : {}),
        },
      });
    };
    update();
    window.addEventListener('resize', update);
    window.addEventListener('scroll', update, true);
    const observer = typeof ResizeObserver === 'function' ? new ResizeObserver(update) : null;
    if (anchorRef.current !== null) observer?.observe(anchorRef.current);
    if (floatingRef.current !== null) observer?.observe(floatingRef.current);
    return () => {
      window.removeEventListener('resize', update);
      window.removeEventListener('scroll', update, true);
      observer?.disconnect();
    };
  }, [open, anchorRef, floatingRef, side, align, offset, margin, matchWidth]);

  return state;
}
