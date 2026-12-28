/*
 * 접고 펴는 것의 화살표: 닫힘 ›(RTL은 ‹), 열림 ⌄.
 *
 * Tailwind의 `-scale-x-100`과 `rotate-90`은 CSS의 `scale`·`rotate` 속성이라 "먼저 뒤집고 그다음 돌린다".
 * RTL에서 ›를 뒤집은 ‹를 시계 방향으로 90° 돌리면 ⌃(위)가 되므로, RTL의 열림은 반시계 방향(-90°)으로 돌려 ⌄를 만든다.
 */

/** 버튼(`group`)의 `aria-expanded`로 방향을 바꾸는 화살표 (아코디언, 디스클로저) */
export const GROUP_EXPAND_CHEVRON =
  'rtl:-scale-x-100 motion-safe:transition-transform ltr:group-aria-expanded:rotate-90 rtl:group-aria-expanded:-rotate-90';

/** 펼침 상태를 직접 받는 화살표 (트리, 트리 표) */
export function expandChevronClass(expanded: boolean): string {
  return `rtl:-scale-x-100 motion-safe:transition-transform${expanded ? ' ltr:rotate-90 rtl:-rotate-90' : ''}`;
}
