/** 쪽 이동의 링크가 방문 기록에 남기는 표시의 이름 */
const KEY = 'kaslPageNav';

/** 쪽 이동의 링크(`<Link state>`)에 주는 값 */
export interface PageNavState {
  [KEY]: { listId: string | null };
}

/**
 * 같은 주소에서 쪽 번호만 변경하는 링크의 `state`에 준다: `<Link to={href} state={pageNavState(listId)}>`. 이 링크로 이동하면
 * 화면이 목록의 처음으로 스크롤과 초점을 옮긴다. 표시가 없는 이동(검색 조건 변경)과 뒤로·앞으로 가기에서는 옮기지 않는다.
 * `PageNav`(`@isaacwell/kasl/site-ui`)를 쓰면 주지 않아도 된다.
 *
 * @param listId 목록이 시작하는 요소의 `id`. 없으면 페이지의 제목(`PageHeading`)으로, 창은 맨 위로 옮긴다
 */
export function pageNavState(listId?: string): PageNavState {
  return { [KEY]: { listId: listId ?? null } };
}

/** 방문 기록의 `state`에서 표시를 읽는다. 쪽 이동이 아니면 null */
export function readPageNav(state: unknown): { listId: string | null } | null {
  if (typeof state !== 'object' || state === null || !(KEY in state)) return null;
  const mark = (state as Record<typeof KEY, unknown>)[KEY];
  if (typeof mark !== 'object' || mark === null || !('listId' in mark)) return null;
  return { listId: typeof mark.listId === 'string' ? mark.listId : null };
}
