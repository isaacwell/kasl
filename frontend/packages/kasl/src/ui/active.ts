/*
 * 활성 항목의 세로 막대. 목록 상자·자동 완성 목록·트리 보기·메뉴의 활성 항목(키보드 위치. 떠 있는 목록과 메뉴는 포인터를
 * 올린 항목도)은 한 단 올린 바탕(메뉴는 `surface-raised`, 목록·트리는 반투명 겹침 `kasl-overlay-fill`, 고른 항목이면 고른
 * 바탕 그대로)에 더해 시작 쪽의 세로 막대로 보인다.
 *
 * - 막대: 항목 바탕의 시작 쪽에서 7px 띄운 3px 초점 색 막대(둥근 끝), 위아래는 10px 들인다. 막대에서 글까지 7px이라
 *   항목의 양쪽 여백은 17px이다(끝 쪽도 같게 해 좌우가 맞는다).
 * - 바탕만 바뀌면 바탕끼리의 대비가 낮아 위치를 알아보기 어렵다(WCAG 1.4.11, 2.4.7). 막대는 초점 색이라 바탕과 3:1 이상이고
 *   모양이 있어 색만으로 구별하지 않는다(KWCAG 5.4.1).
 * - 테두리로 그려 Windows 대비 테마에서도 남는다(바탕은 지워진다).
 * - 막대 자리(`::before`)는 늘 있되 숨겨 두고, 부품이 조건 변형으로 `before:block`을 더해 보인다:
 *   목록 상자 `data-active:before:block`, 메뉴 `focus-visible:before:block` 등.
 * - 쓸 수 없는 항목에도 막대는 보인다(APG: 쓸 수 없는 항목도 활성이 될 수 있다).
 */
export const ACTIVE_BAR_CLASS =
  'relative px-4.25 before:pointer-events-none before:absolute before:inset-y-2.5 before:start-1.75 before:hidden before:w-0 before:rounded-full before:border-s-3 before:border-focus-ring';
