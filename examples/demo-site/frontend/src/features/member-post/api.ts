import type { components } from '../../generated/site-api.ts';

/*
 * 회원 글 견본의 주소와 모양 (백엔드 `org.example.demo.memberpost`).
 * 회원만 보는 콘텐츠라 API가 회원 영역(`/api/member/**`)에 있다: 로그인 없이는 401이고 응답은 `no-store`다.
 */

/** 공개 화면의 주소 (언어 접두어 제외). 백엔드 `MemberPostFeature.PAGE`의 패턴과 같은 글자다 */
export const MEMBER_POSTS_PATH = '/member-posts';
export const MEMBER_POST_PATH = '/member-posts/:id';
export const MEMBER_POST_WRITE_PATH = '/member-posts/new';
export const MEMBER_POST_EDIT_PATH = '/member-posts/:id/edit';
export const memberPostPath = (id: number) => `${MEMBER_POSTS_PATH}/${id}`;
export const memberPostEditPath = (id: number) => `${memberPostPath(id)}/edit`;

export const MEMBER_POSTS_URL = '/api/member/member-posts';
export const memberPostsUrl = (page: number) => `${MEMBER_POSTS_URL}?page=${page}`;
/** 내가 쓴 글만. 바뀐 이용약관에 아직 동의하지 않은 회원도 볼 수 있는 주소다(그 회원에게 위의 목록과 상세는 403이다) */
export const MY_MEMBER_POSTS_URL = `${MEMBER_POSTS_URL}/mine`;
export const myMemberPostsUrl = (page: number) => `${MY_MEMBER_POSTS_URL}?page=${page}`;
export const myMemberPostUrl = (id: string | number | undefined) =>
  `${MY_MEMBER_POSTS_URL}/${id ?? ''}`;
export const memberPostUrl = (id: string | number | undefined) => `${MEMBER_POSTS_URL}/${id ?? ''}`;

/** 새 글을 이메일로 알릴지 정하는 회원의 설정. 바뀐 이용약관에 아직 동의하지 않은 회원에게도 연다 */
export const MEMBER_POST_NOTICE_URL = `${MEMBER_POSTS_URL}/notice`;

/** 신고의 `targetType` (`MemberPostFeature.TYPE`) */
export const MEMBER_POST_REPORT_TYPE = 'member-post';

/*
 * 타입은 백엔드의 API 명세에서 만든 것(`src/generated/site-api.ts`, `./kasl build`)에 이름을 붙인 것이다.
 * 신고에 따라 조치한 글(`measure`가 `BLOCKED`·`REMOVED`)과 관리자가 숨긴 다른 회원의 글(`HIDDEN`)은 제목·본문이 오지 않는다:
 * 화면이 조치한 사실을 보여 준다. `HIDDEN`이면 글쓴이도 오지 않는다.
 * `authorName`은 탈퇴한 회원이면 null이다. `renderedHtml`은 서버가 정화한 HTML이고(본문의 이미지는 서명된 임시 주소) `editBody`는
 * 글쓴이의 편집기에 넣을 본문이다.
 */
type Schemas = components['schemas'];

export type MemberPostItem = Schemas['MemberPostItem'];
export type MemberPostMeasure = NonNullable<MemberPostItem['measure']>;
export type MemberPostDetail = Schemas['MemberPostDetail'];
export type BodyView = NonNullable<MemberPostDetail['editBody']>;
export type MemberPostList = Schemas['PageResponseMemberPostItem'];
export type MemberPostNoticeSetting = Schemas['MemberPostNoticeSetting'];
export type MemberPostRequest = Schemas['MemberPostRequest'];
export type MemberPostEditRequest = Schemas['MemberPostEditRequest'];
