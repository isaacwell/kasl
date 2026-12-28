import { ACTIVE_BAR_CLASS } from './active.ts';

/*
 * 선택지 목록의 모양 (토큰만 쓴다). 목록 상자(`Listbox`), 콤보 상자(`Combobox`)의 자동 완성 목록, 선택 칸(`SelectField`)과
 * 편집기 도구 모음의 "문단 모양"이 여는 목록이 함께 쓴다. 공개 화면의 헤드리스 폼(문의·신청 폼, 신고 폼)도 이 클래스를 넘긴다.
 * - 선택지는 40px 높이다 (2.5.8).
 * - 고른 선택지는 바탕(`selected`, 보조)에 더해 굵은 글자와 끝의 체크 표시(대표 색, 바탕과 3:1)로 보인다 (KWCAG 5.4.1).
 *   체크는 고른 선택지에만 그리고 앞쪽에 빈 자리를 두지 않는다. Windows 대비 테마에서는 바탕이 사라져도 체크 표시가 남는다.
 * - 쓸 수 없는 선택지는 흐리게 하지 않고 보조 글자 색이다.
 * - 활성 선택지는 시작 쪽 세로 막대(초점 색)와 한 단 올린 바탕으로 그린다(`ACTIVE_BAR_CLASS`). 실제 초점은 목록 상자나 칸에 있다 (6.1.2).
 *   떠 있는 목록은 포인터를 올린 선택지가 활성이라 마우스 올림 바탕을 따로 그리지 않는다 (`LISTBOX_OPTION_CLASS`).
 *   따로 놓인 목록 상자(`STANDING_OPTION_CLASS`)는 마우스를 올린 선택지(`data-hover`)를 활성 선택지와 같은 모양(막대 + 겹친
 *   바탕, 고른 선택지는 고른 바탕을 한 단 진하게)으로 그리고, 마우스가 활성 선택지가 아닌 선택지 위에 있는 동안만 활성 표시를
 *   숨긴다(headless가 `data-active`를 떼어 둔다). 쓸 수 없는 선택지에는 마우스 표시를 그리지 않는다. 표시는 늘 하나다.
 * - 한 단 올린 바탕은 반투명 겹침(`kasl-overlay-fill`, `kasl-hover-mark`)이라 회색 상자 위나 고른 바탕 위에서도 보인다.
 * - 선택지는 줄어들지 않는다(`shrink-0`): 목록 높이가 모자랄 때 두 줄 선택지가 아래 선택지와 겹치지 않고 목록이 스크롤된다.
 */
const OPTION_BASE_CLASS = `${ACTIVE_BAR_CLASS} rounded-control text-text data-selected:bg-selected data-active:before:block flex min-h-10 shrink-0 cursor-pointer items-center gap-2 py-1 group data-selected:font-bold aria-disabled:cursor-not-allowed aria-disabled:kasl-text-disabled`;
/** 떠 있는 목록(콤보 상자, 선택 칸, 도구 모음 선택 칸)의 선택지. 고른 선택지가 활성이면 고른 바탕 그대로다 */
export const LISTBOX_OPTION_CLASS = `${OPTION_BASE_CLASS} data-active:not-data-selected:kasl-overlay-fill`;
/** 따로 놓인 목록 상자(`Listbox`)의 선택지. 마우스 표시는 활성 표시와 같은 모양이다 */
export const STANDING_OPTION_CLASS = `${OPTION_BASE_CLASS} data-active:kasl-overlay-fill data-hover:not-aria-disabled:before:block data-hover:not-aria-disabled:kasl-hover-mark`;
export const LISTBOX_INDICATOR_CLASS =
  'text-primary order-last ms-auto hidden shrink-0 group-data-selected:flex';

/*
 * 칸 아래에 떠 있는 목록 (콤보 상자의 자동 완성 목록, 선택 칸과 도구 모음 선택 칸의 목록): 둥근 판에 알아봐야 하는 선
 * (`line-strong`, 1.4.11)과 그림자. 칸 아래에 칸 폭 이상으로 놓이고, 화면에 남은 높이까지만 늘어난 뒤 안에서 스크롤한다.
 */
export const POPUP_LISTBOX_CLASS =
  'rounded-card border-line-strong bg-surface z-30 m-0 flex list-none flex-col gap-0.5 overflow-auto border p-1 shadow-lg';

/** 칸 안쪽 끝의 꺾쇠(⌄ 20px, 끝에서 10px 들임). 콤보 상자의 열기 버튼 아이콘과 같은 크기다 */
export const SELECT_CHEVRON_CLASS =
  'text-text group-aria-disabled:kasl-text-disabled pointer-events-none absolute end-2.5 top-1/2 flex size-5 -translate-y-1/2 [&>svg]:size-5';
