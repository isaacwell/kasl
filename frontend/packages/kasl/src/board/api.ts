/*
 * 기본 게시판의 공개 주소 (`BoardPublicController`, `BoardPublicPages`).
 *
 * 서버가 첫 HTML에 넣는 초기 데이터의 주소와 **같은 글자**여야 화면이 API를 다시 부르지 않는다:
 * 목록은 `board`와 `page`를 언제나 적고(1쪽도), 분류는 고른 것이 수일 때만, 검색어는 비어 있지 않을 때만 적는다.
 * 쿼리의 순서는 달라도 된다(쿼리 키가 정렬한다). 언어(`locale`)는 화면이 `useApiUrl()`로 붙인다.
 */

/** 공개 화면의 주소 (언어 접두어 제외). 백엔드 `BoardPublicPages`의 패턴과 같은 글자다 */
export const BOARD_PATH = '/boards/:slug';
export const BOARD_POST_PATH = '/boards/:slug/:id';
export const boardPath = (slug: string) => `/boards/${slug}`;
export const boardPostPath = (slug: string, id: number) => `/boards/${slug}/${id}`;

export const boardUrl = (slug: string | undefined) => `/api/public/boards/${slug ?? ''}`;
export const boardPostUrl = (id: string | number | undefined) =>
  `/api/public/board-posts/${id ?? ''}`;

/** 주소의 `category` 값을 분류 id로 읽는다. 수가 아니면 분류를 고르지 않은 것이다 (`BoardPublicPages.categoryOf`) */
export function categoryOf(value: string | null): number | null {
  return value !== null && /^[0-9]{1,18}$/.test(value) ? Number(value) : null;
}

export function boardPostsUrl(
  slug: string,
  page: number,
  category: number | null,
  q: string,
): string {
  const params = new URLSearchParams({ board: slug, page: String(page) });
  if (category !== null) params.set('category', String(category));
  // 빈 검색어는 보내지 않는다. 검색어는 다듬지 않고 주소에 있는 그대로 보낸다(서버가 다듬는다)
  if (q.trim() !== '') params.set('q', q);
  return `/api/public/board-posts?${params.toString()}`;
}
