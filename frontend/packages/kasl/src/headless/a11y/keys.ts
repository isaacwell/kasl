import { type KeyboardEvent as ReactKeyboardEvent, useCallback, useRef } from 'react';

/** 목록 안에서 옮겨 갈 곳 */
export type ListMove = 'next' | 'previous' | 'first' | 'last' | 'pageDown' | 'pageUp';

export type ListOrientation = 'horizontal' | 'vertical' | 'both';

/**
 * 키를 목록 이동으로 읽는다 (APG의 화살표·Home·End·PageUp·PageDown 규칙). 해당 없는 키는 null.
 * 오른쪽에서 왼쪽으로 쓰는 문서(`dir="rtl"`)는 부르는 쪽이 `rtl`을 넘겨 좌·우를 바꾼다.
 */
export function listMoveOf(
  key: string,
  orientation: ListOrientation,
  { rtl = false, paging = false }: { rtl?: boolean; paging?: boolean } = {},
): ListMove | null {
  const horizontal = orientation !== 'vertical';
  const vertical = orientation !== 'horizontal';
  const forward = rtl ? 'ArrowLeft' : 'ArrowRight';
  const backward = rtl ? 'ArrowRight' : 'ArrowLeft';
  if ((key === forward && horizontal) || (key === 'ArrowDown' && vertical)) return 'next';
  if ((key === backward && horizontal) || (key === 'ArrowUp' && vertical)) return 'previous';
  if (key === 'Home') return 'first';
  if (key === 'End') return 'last';
  if (paging && key === 'PageDown') return 'pageDown';
  if (paging && key === 'PageUp') return 'pageUp';
  return null;
}

export interface ListIndexOptions {
  count: number;
  /** 끝에서 처음으로 이어질지. 기본 false */
  loop?: boolean;
  /** 건너뛸 항목 (쓸 수 없는 항목을 초점에서 빼는 패턴만. APG는 대개 쓸 수 없는 항목도 초점을 받게 한다) */
  isDisabled?: (index: number) => boolean;
  /** PageUp·PageDown이 옮기는 칸 수. 기본 10 */
  pageSize?: number;
}

/**
 * 지금 자리(`from`, 없으면 -1)에서 `move`로 옮긴 자리를 돌려준다. 갈 곳이 없으면 `from` 그대로.
 * 쓸 수 없는 항목은 건너뛴다.
 */
export function moveListIndex(
  from: number,
  move: ListMove,
  { count, loop = false, isDisabled, pageSize = 10 }: ListIndexOptions,
): number {
  if (count === 0) return -1;
  const usable = (index: number) => isDisabled?.(index) !== true;
  const scan = (start: number, step: 1 | -1, wrap: boolean): number => {
    let index = start;
    for (let tried = 0; tried < count; tried += 1) {
      if (index < 0 || index >= count) {
        if (!wrap) return from;
        index = (index + count) % count;
      }
      if (usable(index)) return index;
      index += step;
    }
    return from;
  };
  switch (move) {
    case 'next':
      return scan(from + 1, 1, loop);
    case 'previous':
      return scan(from < 0 ? count - 1 : from - 1, -1, loop);
    case 'first':
      return scan(0, 1, false);
    case 'last':
      return scan(count - 1, -1, false);
    case 'pageDown':
      return scan(Math.min(Math.max(from, 0) + pageSize, count - 1), -1, false);
    case 'pageUp':
      return scan(Math.max(from - pageSize, 0), 1, false);
  }
}

/**
 * 입력기가 한글 같은 글자를 조합하는 데 쓰는 키인지. 이때의 Esc는 조합을 취소하고 Enter는 조합을 끝내는 키라서, 창을 닫거나 고르는 일로 읽으면 안 된다.
 * Safari는 조합을 끝낸 뒤에 그 키를 `isComposing` 없이 keyCode 229로 보낸다.
 */
export function isComposingKey(event: KeyboardEvent | ReactKeyboardEvent): boolean {
  const native = 'nativeEvent' in event ? event.nativeEvent : event;
  // eslint-disable-next-line @typescript-eslint/no-deprecated -- 조합을 끝낸 바로 뒤의 키를 아는 다른 값이 없다
  return native.isComposing || native.keyCode === 229;
}

/** 한 글자 입력으로 보는 키인지 (조합 중인 한글, 단축키 조합은 빼고) */
function printableKey(event: KeyboardEvent | ReactKeyboardEvent): string | null {
  const native = 'nativeEvent' in event ? event.nativeEvent : event;
  if (native.isComposing || event.ctrlKey || event.metaKey || event.altKey) return null;
  return event.key.length === 1 ? event.key : null;
}

/** 한글 음절의 첫소리(초성)를 호환 자모(ㄱ~ㅎ)로 돌려준다. 음절이 아니면 그 글자 그대로 */
const INITIALS = 'ㄱㄲㄴㄷㄸㄹㅁㅂㅃㅅㅆㅇㅈㅉㅊㅋㅌㅍㅎ';
function initialOf(char: string): string {
  const code = char.charCodeAt(0) - 0xac00;
  if (code < 0 || code > 11171) return char;
  return INITIALS[Math.floor(code / 588)] ?? char;
}

/** `label`이 입력한 글자들로 시작하는지. 첫소리(ㄱ, ㄴ…)만 쳐도 그 소리로 시작하는 항목에 맞는다 */
export function matchesTypeahead(label: string, typed: string): boolean {
  const text = label.trim().toLocaleLowerCase();
  if (text.startsWith(typed)) return true;
  // 한글 음절과 호환 자모는 모두 한 글자(UTF-16 한 칸)라 위치로 비교한다
  for (let index = 0; index < typed.length; index += 1) {
    const char = typed.charAt(index);
    if (!INITIALS.includes(char) || initialOf(text.charAt(index)) !== char) return false;
  }
  return typed.length > 0;
}

export interface TypeaheadOptions {
  /** 입력이 끊긴 것으로 보는 시간(ms). 기본 500 */
  timeout?: number;
}

/**
 * 글자를 쳐서 항목으로 옮겨 가기 (APG의 type-ahead). Listbox, Menu, Tree View, 선택형 Combobox가 함께 쓴다.
 *
 * - 같은 글자를 거듭 치면 그 글자로 시작하는 항목을 차례로 돈다.
 * - 여러 글자를 이어 치면(시간 안에) 그 글자들로 시작하는 첫 항목으로 간다.
 * - 한글은 입력기가 조합하는 동안의 키를 쓰지 않는다. 완성된 글자나 첫소리(ㄱ, ㄴ…)를 친 경우에 맞춘다.
 *   입력기 상태에 따라 한글 type-ahead가 안 될 수 있으므로 화살표 이동을 늘 함께 둔다.
 *
 * @param labels 항목의 보이는 글. 쓸 수 없어 건너뛸 항목은 null
 * @returns 키 처리기. 옮겨 갈 자리를 돌려주고, 해당 없는 키면 null(그때 부르는 쪽이 키를 처리한다)
 */
export function useTypeahead(
  labels: () => readonly (string | null)[],
  { timeout = 500 }: TypeaheadOptions = {},
): (event: KeyboardEvent | ReactKeyboardEvent, current: number) => number | null {
  const buffer = useRef('');
  const last = useRef(0);
  return useCallback(
    (event, current) => {
      const char = printableKey(event);
      if (char === null) return null;
      const now = Date.now();
      if (now - last.current > timeout) buffer.current = '';
      last.current = now;
      // 버퍼가 비었을 때의 Space는 고르기 키다(type-ahead가 아니다)
      if (char === ' ' && buffer.current === '') return null;
      buffer.current += char.toLocaleLowerCase();
      const typed = buffer.current;
      const all = labels();
      const repeated = typed === (typed[0] ?? '').repeat(typed.length);
      // 같은 글자 반복: 그 글자 하나로 다음 항목을 찾는다. 여러 글자: 지금 항목부터 찾는다
      const query = repeated ? (typed[0] ?? '') : typed;
      const start = repeated || typed.length === 1 ? current + 1 : current;
      for (let offset = 0; offset < all.length; offset += 1) {
        const index = (Math.max(start, 0) + offset) % all.length;
        const label = all[index];
        if (label !== null && label !== undefined && matchesTypeahead(label, query)) return index;
      }
      return current;
    },
    [labels, timeout],
  );
}

export interface ValueStepOptions {
  min: number;
  max: number;
  /** 화살표 한 번의 크기. 기본 1 */
  step?: number;
  /** PageUp·PageDown 한 번의 크기. 기본 `step`의 10배 */
  pageStep?: number;
  /** 가로 슬라이더처럼 좌·우 화살표도 값을 바꿀지. 기본 true. 오른쪽에서 왼쪽으로 쓰는 문서는 `rtl` */
  horizontal?: boolean;
  rtl?: boolean;
}

/**
 * 값 하나를 키로 바꾸는 위젯(Slider, 범위 슬라이더, Spinbutton, Window Splitter)의 키 규칙 (APG).
 * 오른쪽·위 화살표는 한 칸 올리고, 왼쪽·아래 화살표는 한 칸 내린다. PageUp·PageDown은 큰 칸, Home·End는 최솟값·최댓값.
 *
 * @returns 바뀐 값(범위 안으로 맞춘다). 해당 없는 키면 null
 */
export function valueStepOf(
  key: string,
  value: number,
  { min, max, step = 1, pageStep = step * 10, horizontal = true, rtl = false }: ValueStepOptions,
): number | null {
  const up = horizontal ? (rtl ? 'ArrowLeft' : 'ArrowRight') : null;
  const down = horizontal ? (rtl ? 'ArrowRight' : 'ArrowLeft') : null;
  let next: number;
  if (key === 'ArrowUp' || key === up) next = value + step;
  else if (key === 'ArrowDown' || key === down) next = value - step;
  else if (key === 'PageUp') next = value + pageStep;
  else if (key === 'PageDown') next = value - pageStep;
  else if (key === 'Home') next = min;
  else if (key === 'End') next = max;
  else return null;
  // 소수 칸(0.1 등)의 부동소수점 오차를 칸 단위로 맞춘다
  const decimals = (String(step).split('.')[1] ?? '').length;
  return Math.min(Math.max(Number(next.toFixed(decimals)), min), max);
}
