/*
 * 견본 게시물의 공개 API 주소 (`ExamplePostPublicController`).
 *
 * 서버가 첫 HTML에 넣는 초기 데이터의 주소(`ExamplePostPublicPages`)와 **같은 글자**여야 화면이 API를 다시 부르지 않는다:
 * 목록은 `page`를 언제나 적고(1쪽도), 검색어가 있을 때만 `q`를 적으며, `size`는 적지 않는다(서버 기본값).
 * 언어(`locale`)는 화면이 `useApiUrl()`로 붙인다.
 */
const BASE = '/api/public/example-posts';

export function examplePostListUrl(page: number, q: string): string {
  const params = new URLSearchParams({ page: String(page) });
  // 빈 검색어는 보내지 않는다. 검색어는 다듬지 않고 주소에 있는 그대로 보낸다(서버가 다듬는다)
  if (q.trim() !== '') params.set('q', q);
  return `${BASE}?${params.toString()}`;
}

export const examplePostUrl = (id: string | undefined) => `${BASE}/${id ?? ''}`;

/** 공개 태그 목록 */
export const EXAMPLE_POST_TAGS_URL = `${BASE}/tags`;

/** 태그별 목록. 서버의 첫 HTML과 같은 글자가 되게 태그는 `encodeURIComponent`로 넣고 `page`는 언제나 적는다 */
export function examplePostTagUrl(tag: string, page: number): string {
  return `${EXAMPLE_POST_TAGS_URL}/${encodeURIComponent(tag)}?page=${String(page)}`;
}

/** 태그별 목록 화면의 주소 (언어 접두어 제외) */
export const examplePostTagPath = (tag: string) => `/example-posts/tags/${encodeURIComponent(tag)}`;

/** 공개 화면의 주소 (언어 접두어 제외). 백엔드 `ExamplePostPublicPages`의 패턴과 같은 글자다 */
export const EXAMPLE_POSTS_PATH = '/example-posts';
export const EXAMPLE_POST_PATH = '/example-posts/:id';
/** 글 하나의 공개 화면 주소 (언어 접두어 제외). 관리자 화면의 [공개 화면에서 보기]가 `publicContentPath`로 접두어를 붙인다 */
export const examplePostPublicPath = (id: number) => `${EXAMPLE_POSTS_PATH}/${String(id)}`;
export const EXAMPLE_POST_TAGS_PATH = '/example-posts/tags';
export const EXAMPLE_POST_TAG_PATH = '/example-posts/tags/:tag';
