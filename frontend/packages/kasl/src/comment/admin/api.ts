import { useMemo } from 'react';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import { type PrivacyIncident, privacyIncidentUrl } from '../../admin/privacy/incidents-api.ts';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { PageResponse } from '../../api/types.ts';
import type { components } from '../generated/schema.ts';

/*
 * 댓글 모듈(`kasl-comment`)의 관리자 API. 메뉴 `comments`(승인 대기, 모든 댓글, 글별 댓글,
 * 관리자 답글, 방문자 막기)와 `comment-settings`(댓글을 쓸 수 있는 사람·검토 방식, 금지어, 막은 방문자).
 * 타입은 이 모듈의 OpenAPI 명세에서 만든 것(`../generated/schema.ts`, `./kasl-repo build`)에 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

/** 서버의 메뉴 키 (`CommentFeature.MENU`, `SETTINGS_MENU`) */
export const COMMENTS_MENU = 'comments';
export const COMMENT_SETTINGS_MENU = 'comment-settings';

/** 관리자 화면의 주소(관리자 주소 아래). 점검 알림의 링크(`comments`)가 이 주소로 온다 */
export const COMMENTS_PATH = '/comments';
export const COMMENT_SETTINGS_PATH = '/comment-settings';
export const commentPath = (id: number) => `${COMMENTS_PATH}/${id}`;
export const commentThreadPath = (type: string, id: number) =>
  `${COMMENTS_PATH}/threads/${encodeURIComponent(type)}/${id}`;

/** 유출 사고의 비회원 댓글 작성자 메일 통지 화면 (코어 사고 상세의 "비회원 댓글 작성자에게 메일" 링크가 온다) */
export const COMMENT_INCIDENT_NOTICE_PATH = '/privacy-incidents/:id/comment-notices';

export const ADMIN_COMMENTS_URL = '/api/admin/comments';
export const ADMIN_COMMENT_SETTINGS_URL = '/api/admin/comment-settings';
export const COMMENT_BANNED_WORDS_URL = `${ADMIN_COMMENT_SETTINGS_URL}/banned-words`;
export const COMMENT_BLOCKS_URL = `${ADMIN_COMMENT_SETTINGS_URL}/blocks`;
/** 게시판 편집 화면의 "이 게시판의 댓글" 요약 (`BoardCommentSummaryController`, 게시판 설정의 보기 권한) */
export const boardCommentSummaryUrl = (boardId: number) =>
  `${ADMIN_COMMENT_SETTINGS_URL}/boards/${boardId}`;
/** 비회원 댓글이 이용약관 때문에 막혀 있는지. 두 메뉴의 권한이 달라 주소도 둘이다 */
export const COMMENTS_GUEST_STATUS_URL = `${ADMIN_COMMENTS_URL}/guest-status`;
export const COMMENT_SETTINGS_GUEST_STATUS_URL = `${ADMIN_COMMENT_SETTINGS_URL}/guest-status`;
export const adminCommentUrl = (id: number) => `${ADMIN_COMMENTS_URL}/${id}`;
export const adminThreadUrl = (type: string, id: number) =>
  `${ADMIN_COMMENTS_URL}/threads/${encodeURIComponent(type)}/${id}`;

/** 한 번에 처리할 수 있는 댓글 수 (`CommentFeature.BULK_LIMIT`) */
export const COMMENT_BULK_LIMIT = 100;

/** 방문자를 막는 기한의 최대(일) */
export const COMMENT_BLOCK_MAX_DAYS = 30;

export type AdminComment = Schemas['CommentAdminView'];
export type CommentThread = Schemas['ThreadView'];
/** 글의 댓글을 닫은 방식: 열림, 새 댓글만 막음, 기존 댓글도 숨김 */
export type CommentClosedMode = CommentThread['mode'];
export type CommentClosedRequest = Schemas['ClosedRequest'];
export type CommentSetting = Schemas['SettingView'];
export type CommentSettingRequest = Schemas['SettingRequest'];
export type GuestStatus = Schemas['GuestStatusView'];
export type CommentBannedWord = Schemas['BannedWordView'];
export type CommentBlock = Schemas['BlockView'];
export type BoardCommentSummaryView = Schemas['BoardCommentSummary'];
export type CommentBulkResult = Schemas['BulkResult'];
export type CommentAdminAction = Schemas['CommentActionRequest']['action'];
export type CommentAdminReason = NonNullable<Schemas['CommentActionRequest']['reason']>;
export type CommentAudienceValue = CommentSetting['audience'];
export type CommentReviewValue = CommentSetting['memberReview'];

/** 댓글의 상태 (`PENDING`, `PUBLISHED`, `HIDDEN`, `DELETED`) */
export const COMMENT_STATUSES = ['PENDING', 'PUBLISHED', 'HIDDEN', 'DELETED'] as const;
export type AdminCommentStatus = (typeof COMMENT_STATUSES)[number];

export const COMMENT_ACTIONS = [
  'APPROVE',
  'HIDE',
  'UNHIDE',
  'DELETE',
] as const satisfies readonly CommentAdminAction[];

export const COMMENT_REASONS = [
  'SPAM',
  'ABUSE',
  'PERSONAL_DATA',
  'RIGHTS',
  'OFF_TOPIC',
  'OTHER',
] as const satisfies readonly CommentAdminReason[];

export const COMMENT_AUDIENCES = [
  'OFF',
  'MEMBERS',
  'GUESTS',
  'BOTH',
] as const satisfies readonly CommentAudienceValue[];

export const COMMENT_REVIEWS = [
  'IMMEDIATE',
  'APPROVAL',
] as const satisfies readonly CommentReviewValue[];

/** 승인 대기로 보낸 까닭 (`CommentGuards`) */
export const COMMENT_FLAG_REASONS = [
  'review',
  'banned-word',
  'links',
  'too-fast',
  'personal-data',
  'blocked-visitor',
] as const;

/** 지금 상태에서 할 수 있는 동작. 신고 조치로 막힌 댓글은 신고 메뉴에서 처리한다 */
export function commentActions(comment: AdminComment): CommentAdminAction[] {
  if (comment.reportBlocked || comment.reportRemoved) return [];
  switch (comment.status) {
    case 'PENDING':
      return ['APPROVE', 'HIDE', 'DELETE'];
    case 'PUBLISHED':
      return ['HIDE', 'DELETE'];
    case 'HIDDEN':
      return ['UNHIDE', 'DELETE'];
    default:
      return [];
  }
}

export interface AdminCommentQuery {
  status: AdminCommentStatus | '';
  page: number;
  /** 한 쪽의 행 수. 없으면 서버 기본(20) */
  size?: number;
  /** 글별 보기 */
  type?: string;
  id?: number;
  /** 이 댓글과 같은 방문자가 쓴 댓글만 */
  sameVisitorOf?: number;
  /** 검색어. 내용이나 작성자 닉네임의 일부, 숫자만이면 댓글 번호도 */
  q?: string;
}

export function adminCommentsUrl(query: AdminCommentQuery): string {
  const params = new URLSearchParams({ page: String(query.page) });
  if (query.size !== undefined) params.set('size', String(query.size));
  if (query.status !== '') params.set('status', query.status);
  if (query.type !== undefined) params.set('type', query.type);
  if (query.id !== undefined) params.set('id', String(query.id));
  if (query.sameVisitorOf !== undefined) params.set('sameVisitorOf', String(query.sameVisitorOf));
  if (query.q !== undefined && query.q !== '') params.set('q', query.q);
  return `${ADMIN_COMMENTS_URL}?${params.toString()}`;
}

/** 댓글 관리와 설정의 API */
export function createCommentAdminApi(client: ApiClient) {
  return {
    comments: (query: AdminCommentQuery, options?: RequestOptions) =>
      client.get<PageResponse<AdminComment>>(adminCommentsUrl(query), options),
    comment: (id: number, options?: RequestOptions) =>
      client.get<AdminComment>(adminCommentUrl(id), options),
    /** 승인·숨김·숨김 되돌림·삭제. 삭제는 메뉴의 `DELETE` 권한이 있어야 한다 */
    act: (
      id: number,
      action: CommentAdminAction,
      version: number,
      reason?: CommentAdminReason,
      holdReason?: string,
    ) =>
      client.post<AdminComment>(`${adminCommentUrl(id)}/actions`, {
        action,
        version,
        ...(reason === undefined ? {} : { reason }),
        // 근거가 "기타"인 자동 삭제 보류가 덮는 댓글을 지울 때의 까닭
        ...(holdReason === undefined ? {} : { holdReason }),
      }),
    /** 여러 댓글을 한 번에. 건마다 결과가 온다(다른 사람이 먼저 바꾼 건은 `conflict`) */
    bulk: (ids: number[], action: CommentAdminAction, reason?: CommentAdminReason) =>
      client.post<CommentBulkResult[]>(`${ADMIN_COMMENTS_URL}/bulk`, {
        ids,
        action,
        ...(reason === undefined ? {} : { reason }),
      }),
    /** "운영자" 이름으로 답글을 단다(바로 공개된다) */
    reply: (id: number, body: string) =>
      client.post<Schemas['CommentReceipt']>(`${adminCommentUrl(id)}/reply`, { body }),
    /**
     * 운영자 답글을 고친다. 방문자·회원의 댓글은 404. 처리 중인 신고가 있으면 409 `under-report`이고
     * 응답의 `reportId`가 그 신고다
     */
    editReply: (id: number, body: string, version: number) =>
      client.put<AdminComment>(adminCommentUrl(id), { body, version }),
    /** 이 댓글을 쓴 방문자(IP 해시)를 기한까지 막는다. IP 해시를 이미 비웠으면 409 */
    blockVisitor: (id: number, days: number, reason?: string) =>
      client.post<CommentBlock>(`${adminCommentUrl(id)}/block-visitor`, {
        days,
        ...(reason === undefined || reason === '' ? {} : { reason }),
      }),
    thread: (type: string, id: number, options?: RequestOptions) =>
      client.get<CommentThread>(adminThreadUrl(type, id), options),
    /**
     * 글의 댓글을 닫거나 다시 연다. 닫을 때(`NEW_ONLY`·`HIDE_ALL`)는 이유가 필수다(없으면 400 `reason`)
     */
    setClosed: (type: string, id: number, request: CommentClosedRequest) =>
      client.put<CommentThread>(`${adminThreadUrl(type, id)}/closed`, request),

    guestStatus: (url: string, options?: RequestOptions) => client.get<GuestStatus>(url, options),
    settings: (options?: RequestOptions) =>
      client.get<CommentSetting[]>(ADMIN_COMMENT_SETTINGS_URL, options),
    updateSetting: (request: CommentSettingRequest) =>
      client.put<CommentSetting>(ADMIN_COMMENT_SETTINGS_URL, request),
    bannedWords: (options?: RequestOptions) =>
      client.get<CommentBannedWord[]>(COMMENT_BANNED_WORDS_URL, options),
    addBannedWord: (word: string) =>
      client.post<CommentBannedWord>(COMMENT_BANNED_WORDS_URL, { word }),
    deleteBannedWord: (id: number) => client.delete<undefined>(`${COMMENT_BANNED_WORDS_URL}/${id}`),
    blocks: (options?: RequestOptions) => client.get<CommentBlock[]>(COMMENT_BLOCKS_URL, options),
    unblock: (id: number) => client.delete<undefined>(`${COMMENT_BLOCKS_URL}/${id}`),

    /** 사고의 비회원 댓글 메일 통지: 보내지 않고 대상 수만 센다 (최고관리자 + 재인증) */
    previewCommentNotice: (incidentId: number, target: CommentNoticeTarget) =>
      client.post<CommentNoticePreview>(`${commentIncidentNoticeUrl(incidentId)}/preview`, target),
    /** 사고의 비회원 댓글 메일 통지. **되돌릴 수 없다**: 메일이 나가고 통지 하나가 사고에 더해진다 */
    sendCommentNotice: (incidentId: number, request: CommentNoticeRequest) =>
      client.post<PrivacyIncident>(commentIncidentNoticeUrl(incidentId), request),
  };
}

/** 사고의 비회원 댓글 메일 통지: 작성 기간으로 대상을 고른다 */
export type CommentNoticeTarget = Schemas['CommentNoticeTargetRequest'];
/** 미리 보기: 기간 안의 비회원 댓글 수, 보낼 주소 수(같은 주소는 한 통), 이메일 없는 댓글 수, 홈페이지 게시의 최소 기간(`P30D`) */
export type CommentNoticePreview = Schemas['CommentNoticePreview'];
export type CommentNoticeRequest = Schemas['CommentNoticeRequest'];

export const commentIncidentNoticeUrl = (incidentId: number) =>
  `${privacyIncidentUrl(incidentId)}/comment-notices`;

export type CommentAdminApi = ReturnType<typeof createCommentAdminApi>;

export function useCommentAdminApi(): CommentAdminApi {
  const { client } = useAuth();
  return useMemo(() => createCommentAdminApi(client), [client]);
}
