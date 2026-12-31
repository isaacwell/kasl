import type { components } from '../../generated/site-api.ts';

/*
 * 회원 이야기 견본의 주소와 타입 (백엔드 `org.example.demo.openpost`).
 * 비회원에게 공개하는 회원 글이라 API가 둘로 나뉜다: 누구나 조회하는 공개 API(`/api/public/**`)와 작성자의 회원 API(`/api/member/**`).
 */

/** 공개 화면의 주소(언어 접두어 제외). 백엔드 `OpenPostPublicPages`의 패턴과 같다 */
export const OPEN_POSTS_PATH = '/open-posts';
export const OPEN_POST_PATH = '/open-posts/:id';
/** 회원 전용 화면의 주소. 백엔드 `OpenPostFeature`의 `MemberOnlyPages.of(…)`와 같다 */
export const OPEN_POST_WRITE_PATH = '/open-posts/new';
export const MY_OPEN_POSTS_PATH = '/open-posts/mine';
export const MY_OPEN_POST_PATH = '/open-posts/mine/:id';
export const OPEN_POST_EDIT_PATH = '/open-posts/mine/:id/edit';
export const openPostPath = (id: number) => `${OPEN_POSTS_PATH}/${id}`;
export const myOpenPostPath = (id: number | string) => `${MY_OPEN_POSTS_PATH}/${id}`;
export const openPostEditPath = (id: number) => `${myOpenPostPath(id)}/edit`;

/** 공개 조회. 첫 HTML의 초기 데이터와 주소가 같아야 하므로 화면에서는 `useApiUrl`로 언어를 붙여 사용한다 */
export const PUBLIC_OPEN_POSTS_URL = '/api/public/open-posts';
export const publicOpenPostsUrl = (page: number) => `${PUBLIC_OPEN_POSTS_URL}?page=${page}`;
export const publicOpenPostUrl = (id: string | number | undefined) =>
  `${PUBLIC_OPEN_POSTS_URL}/${id ?? ''}`;

export const MEMBER_OPEN_POSTS_URL = '/api/member/open-posts';
export const memberOpenPostUrl = (id: number) => `${MEMBER_OPEN_POSTS_URL}/${id}`;
/** 공개된 글이 내 글인지. 공개 응답은 로그인 여부와 관계없이 같으므로 따로 조회한다 */
export const openPostViewerUrl = (id: string | number | undefined) =>
  `${MEMBER_OPEN_POSTS_URL}/${id ?? ''}/viewer`;
/** 내 글. 변경된 이용약관에 아직 동의하지 않은 회원도 조회할 수 있다 */
export const MY_OPEN_POSTS_URL = `${MEMBER_OPEN_POSTS_URL}/mine`;
export const myOpenPostsUrl = (page: number) => `${MY_OPEN_POSTS_URL}?page=${page}`;
export const myOpenPostUrl = (id: string | number | undefined) =>
  `${MY_OPEN_POSTS_URL}/${id ?? ''}`;
export const openPostMeasuresConfirmUrl = (id: number) => `${myOpenPostUrl(id)}/measures/confirm`;

/** 신고의 `targetType` (`OpenPostFeature.TYPE`) */
export const OPEN_POST_REPORT_TYPE = 'open-post';

/*
 * 타입은 백엔드의 API 명세에서 만든 것(`src/generated/site-api.ts`)에 이름을 붙인 것이다.
 * 숨긴 글(`measure`가 있는 글)의 공개 응답에는 제목·본문·작성자·이미지가 없다. 화면은 숨긴 사실만 표시한다.
 */
type Schemas = components['schemas'];

export type OpenPostItem = Schemas['OpenPostItem'];
export type OpenPostList = Schemas['PageResponseOpenPostItem'];
export type OpenPostDetail = Schemas['OpenPostDetail'];
export type OpenPostMeasure = NonNullable<OpenPostItem['measure']>;
export type OpenPostViewer = Schemas['OpenPostViewer'];
export type OpenPostMineItem = Schemas['OpenPostMineItem'];
export type OpenPostMineList = Schemas['PageResponseOpenPostMineItem'];
export type OpenPostMine = Schemas['OpenPostMine'];
export type OpenPostRequest = Schemas['OpenPostRequest'];
