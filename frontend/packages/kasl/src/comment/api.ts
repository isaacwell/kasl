import { type ApiClient, api } from '../api/client.ts';
import type { components } from './generated/schema.ts';

/*
 * 댓글 모듈(`kasl-comment`)의 API. 타입은 백엔드 OpenAPI 명세에서 만든 것
 * (`generated/schema.ts`, `./kasl-repo build`)에 화면이 쓰는 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

export type CommentView = Schemas['CommentView'];
export type CommentAuthor = Schemas['CommentAuthor'];
export type CommentPage = Schemas['CommentPage'];
export type CommentPolicy = Schemas['CommentPolicyView'];
export type CommentReceipt = Schemas['CommentReceipt'];
/** 비회원이 확인하는 자기 댓글의 상태 */
export type GuestCommentState = Schemas['GuestStateView']['state'];
export type GuestCreateRequest = Schemas['GuestCreateRequest'];
/** 비회원 이메일의 인증 상태: 이 브라우저가 이미 인증한 주소인지, 아니면 넣을 코드의 남은 시간과 연장 수 */
export type CommentEmailCodeState = Schemas['EmailCodeState'];
/** 늘린 인증 코드의 남은 시간과 연장 수 */
export type CommentEmailCodeExtension = Schemas['EmailCodeExtension'];
export type GuestEditRequest = Schemas['GuestEditRequest'];
export type MemberCreateRequest = Schemas['MemberCreateRequest'];
export type CommentEditRequest = Schemas['EditRequest'];
export type CommentNoticeSettings = Schemas['NoticeSettings'];
export type CommentNoticeToggle = Schemas['NoticeToggle'];
/** 댓글 대상의 공개 범위: 회원만 보는 대상의 종류 */
export type CommentTargets = Schemas['CommentTargets'];
/** 회원의 "내가 쓴 댓글" 한 쪽 */
export type MyCommentPage = Schemas['MyCommentPage'];
/** 내가 쓴 댓글 하나. 지금 그 글을 볼 수 없으면 `target`이 null이다 */
export type MyComment = Schemas['MyComment'];
/** 비회원이 비밀번호로 연, 개인정보 노출로 가린 자기 댓글 */
export type OwnComment = Schemas['OwnComment'];
/** 개인정보 노출로 가린 이유(가릴 때 찾은 종류·건수, 값은 없다) */
export type HiddenNotice = Schemas['HiddenNoticeView'];

/** 공개 목록의 상태. 자리만 남은 댓글은 본문과 이름이 없다 */
export type CommentState = CommentView['state'];

/** 댓글을 다는 글 */
export interface CommentTargetRef {
  /** 글의 종류(백엔드 `CommentTarget`의 종류, `ContentType`과 같은 글자) */
  type: string;
  /** 글의 id */
  id: number;
}

export const COMMENTS_URL = '/api/public/comments';
export const COMMENT_FORM_TOKEN_URL = `${COMMENTS_URL}/form-token`;
/** 댓글 대상의 공개 범위(첫 HTML에 실린다, 백엔드 `CommentTargetsLayoutData`) */
export const COMMENT_TARGETS_URL = `${COMMENTS_URL}/targets`;
export const COMMENT_GUEST_STATES_URL = `${COMMENTS_URL}/guest-states`;
export const COMMENT_DELETE_BY_LINK_URL = `${COMMENTS_URL}/delete-by-link`;
export const COMMENT_NOTICE_OFF_URL = `${COMMENTS_URL}/notice-off`;
export const COMMENT_EMAIL_CODE_URL = `${COMMENTS_URL}/email-code`;
export const COMMENT_EMAIL_REMOVE_URL = `${COMMENTS_URL}/email-remove`;
export const MEMBER_COMMENTS_URL = '/api/member/comments';
export const MEMBER_COMMENT_SETTINGS_URL = `${MEMBER_COMMENTS_URL}/settings`;
export const MEMBER_COMMENTS_PENDING_URL = `${MEMBER_COMMENTS_URL}/pending`;
export const MEMBER_COMMENTS_MINE_URL = `${MEMBER_COMMENTS_URL}/mine`;

/** 비회원 삭제 확인 링크가 여는 화면(백엔드 `CommentMails.DELETE_PAGE`) */
export const COMMENT_DELETE_PATH = '/comment-delete';
/** 댓글 하나의 답글 알림 끄기 링크가 여는 화면(백엔드 `CommentMails.NOTICE_OFF_PAGE`) */
export const COMMENT_NOTICE_OFF_PATH = '/comment-notice-off';
/** 글 하나의 댓글 알림 끄기 링크가 여는 화면(백엔드 `CommentMails.POST_NOTICE_OFF_PAGE`) */
export const COMMENT_POST_NOTICE_OFF_PATH = '/comment-post-notice-off';
/** 비회원이 남긴 이메일 주소를 지우는 링크가 여는 화면(백엔드 `CommentMails.EMAIL_REMOVE_PAGE`) */
export const COMMENT_EMAIL_REMOVE_PATH = '/comment-email-remove';

/** 비회원의 개인정보 요구 화면(코어의 `PRIVACY_REQUEST_PATH`와 같은 주소). 댓글 모듈이 공개 화면의 큰 모듈을 데려오지 않게 주소만 둔다 */
export const PRIVACY_REQUEST_PATH = '/privacy-request';

const query = (target: CommentTargetRef, extra: Record<string, string> = {}) =>
  new URLSearchParams({ type: target.type, id: String(target.id), ...extra }).toString();

/** 목록의 쪽(1부터)과 링크가 가리키는 댓글. 댓글을 주면 서버가 그 댓글이 있는 쪽을 준다 */
const listQuery = (target: CommentTargetRef, page: number, comment: number | null) =>
  query(target, {
    ...(page > 1 ? { page: String(page) } : {}),
    ...(comment === null ? {} : { comment: String(comment) }),
  });

/** 공개 목록의 주소 */
export const commentsUrl = (target: CommentTargetRef, page = 1, comment: number | null = null) =>
  `${COMMENTS_URL}?${listQuery(target, page, comment)}`;

/** 회원 API의 목록 주소(내 댓글 표시, `no-store`) */
export const memberCommentsUrl = (
  target: CommentTargetRef,
  page = 1,
  comment: number | null = null,
) => `${MEMBER_COMMENTS_URL}?${listQuery(target, page, comment)}`;

/** 회원의 "내가 쓴 댓글" 주소(쪽 1부터, `no-store`) */
export const myCommentsUrl = (page = 1) =>
  page > 1 ? `${MEMBER_COMMENTS_MINE_URL}?page=${page}` : MEMBER_COMMENTS_MINE_URL;

/** 댓글 API. 클라이언트를 주지 않으면 코어의 기본 클라이언트(CSRF 포함)를 쓴다 */
export function createCommentApi(client: ApiClient = api) {
  return {
    formToken: (target: CommentTargetRef, url: (path: string) => string = (path) => path) =>
      client.get<{ token: string }>(url(`${COMMENT_FORM_TOKEN_URL}?${query(target)}`)),
    /** 비회원 작성. 봇 함정·막은 방문자는 저장하지 않거나 대기로 받고 응답은 같다 */
    createGuest: (request: GuestCreateRequest, url: (path: string) => string = (path) => path) =>
      client.post<CommentReceipt>(url(COMMENTS_URL), request),
    /**
     * 비회원이 적은 이메일로 인증 코드를 받는다. 서버가 댓글을 먼저 검사하므로 오류는 작성과 같다(칸 이름에는 `comment.`이 붙을 수
     * 있다). 쓸 수 있는 코드가 남아 있으면 다시 보내지 않고(`sent: false`), `resend`면 새 코드를 보낸다
     */
    requestEmailCode: (
      request: GuestCreateRequest,
      resend: boolean,
      url: (path: string) => string = (path) => path,
    ) =>
      client.post<CommentEmailCodeState>(url(COMMENT_EMAIL_CODE_URL), { comment: request, resend }),
    /** 받은 인증 코드를 확인한다. 이 브라우저에서 30분 동안 그 주소로 댓글을 쓸 수 있다 */
    verifyEmailCode: (code: string) =>
      client.post<undefined>(`${COMMENT_EMAIL_CODE_URL}/verify`, { code }),
    /** 넣고 있는 인증 코드의 기한을 늘린다 */
    extendEmailCode: () =>
      client.post<CommentEmailCodeExtension>(`${COMMENT_EMAIL_CODE_URL}/extend`),
    editGuest: (id: number, request: GuestEditRequest) =>
      client.post<CommentReceipt>(`${COMMENTS_URL}/${id}/edit`, request),
    /** 비회원이 비밀번호로 개인정보 노출로 가린 자기 댓글을 연다(본문과 가린 이유) */
    ownGuest: (id: number, password: string) =>
      client.post<OwnComment>(`${COMMENTS_URL}/${id}/own`, { password }),
    /** 이 탭에서 승인 대기로 쓴 비회원 댓글의 상태. 많아야 50개 */
    guestStates: (comments: { id: number; token: string }[]) =>
      client.post<Schemas['GuestStates']>(COMMENT_GUEST_STATES_URL, { comments }),
    deleteGuest: (id: number, password: string) =>
      client.post<undefined>(`${COMMENTS_URL}/${id}/delete`, { password }),
    /** 남긴 통지용 이메일로 삭제 확인 링크를 받는다. 응답은 늘 204다(주소가 맞는지 드러내지 않는다) */
    requestDeleteLink: (id: number, email: string, locale?: string) =>
      client.post<undefined>(`${COMMENTS_URL}/${id}/delete-link`, {
        email,
        ...(locale === undefined ? {} : { locale }),
      }),
    deleteByLink: (token: string) => client.post<undefined>(COMMENT_DELETE_BY_LINK_URL, { token }),
    pending: (target: CommentTargetRef, url: (path: string) => string = (path) => path) =>
      client.get<CommentView[]>(url(`${MEMBER_COMMENTS_PENDING_URL}?${query(target)}`)),
    createMember: (request: MemberCreateRequest, url: (path: string) => string = (path) => path) =>
      client.post<CommentReceipt>(url(MEMBER_COMMENTS_URL), request),
    editMember: (id: number, request: CommentEditRequest) =>
      client.put<CommentReceipt>(`${MEMBER_COMMENTS_URL}/${id}`, request),
    /** 내 댓글을 지운다. 그 글을 볼 권한을 잃었어도 된다 */
    deleteMember: (id: number) => client.delete<undefined>(`${MEMBER_COMMENTS_URL}/${id}`),
    /** 내가 쓴 댓글(최근 것부터) */
    mine: (page = 1) => client.get<MyCommentPage>(myCommentsUrl(page)),
    noticeSettings: () => client.get<CommentNoticeSettings>(MEMBER_COMMENT_SETTINGS_URL),
    updateNoticeSettings: (notice: boolean) =>
      client.put<CommentNoticeSettings>(MEMBER_COMMENT_SETTINGS_URL, { notice }),
    /** 내 원 댓글 하나의 답글 알림 */
    setCommentNotice: (id: number, enabled: boolean) =>
      client.put<CommentNoticeToggle>(`${MEMBER_COMMENTS_URL}/${id}/notice`, { enabled }),
    /** 내가 쓴 글 하나의 댓글 알림 */
    setPostNotice: (target: CommentTargetRef, enabled: boolean) =>
      client.put<CommentNoticeToggle>(`${MEMBER_COMMENTS_URL}/post-notice`, {
        type: target.type,
        id: target.id,
        enabled,
      }),
    /** 메일의 링크로 그 댓글이나 그 글의 알림을 끈다. 무엇을 끄는지는 토큰에 있다 */
    noticeOff: (token: string) => client.post<undefined>(COMMENT_NOTICE_OFF_URL, { token }),
    emailRemove: (token: string) => client.post<undefined>(COMMENT_EMAIL_REMOVE_URL, { token }),
  };
}

export type CommentApi = ReturnType<typeof createCommentApi>;
