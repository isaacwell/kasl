import type { AdminNavItem } from '../../admin/AdminLayout.tsx';
import type { AdminExtensions } from '../../admin/extensions.tsx';
import { BoardCommentSummary } from './BoardCommentSummary.tsx';
import { PostCommentStatus } from './CommentClosing.tsx';
import type { AdminRoute } from '../../routing/routes.ts';
import {
  COMMENT_INCIDENT_NOTICE_PATH,
  COMMENT_SETTINGS_MENU,
  COMMENT_SETTINGS_PATH,
  COMMENTS_MENU,
  COMMENTS_PATH,
} from './api.ts';
import { CommentIncidentNoticePage } from './CommentIncidentNoticePage.tsx';
import { CommentDetailPage, CommentListPage, CommentThreadPage } from './CommentPages.tsx';
import { CommentSettingsPage } from './CommentSettingsPage.tsx';
import { commentAdminI18n } from './messages/index.ts';

/**
 * `@isaacwell/kasl/comment/admin`: 댓글 모듈(선택 모듈 `kasl-comment`)의 관리자 화면. 사이트의 관리자 진입 파일이
 * `createCommentAdmin()`이 돌려준 메뉴와 라우트를 등록한다(`site.ts`에 `comment()`를 넣으면 자동).
 * 화면: 댓글 목록(`/comments`, 처음에는 승인 대기)·상세(`/comments/:id`)·글별 댓글(`/comments/threads/:type/:id`)은 메뉴 `comments`,
 * 설정(`/comment-settings`: 댓글을 쓸 수 있는 사람·검토 방식, 금지어, 막은 방문자)은 메뉴 `comment-settings`다.
 * 유출 사고의 비회원 댓글 작성자 메일 통지(`/privacy-incidents/:id/comment-notices`)는 최고관리자 전용이고 메뉴 항목 없이
 * 코어 유출 사고 상세의 링크로 온다.
 */
export interface CommentAdminModule {
  nav: AdminNavItem[];
  routes: AdminRoute[];
  /** 다른 화면에 끼우는 부품: 게시판 편집 화면의 "이 게시판의 댓글" 줄, 글 편집 화면의 "댓글" 구역 */
  extensions: AdminExtensions;
}

/** 댓글 모듈의 관리자 메뉴와 라우트를 만든다 */
export function createCommentAdmin(): CommentAdminModule {
  return {
    extensions: { boardCommentSummary: BoardCommentSummary, postCommentStatus: PostCommentStatus },
    nav: [
      {
        to: COMMENTS_PATH,
        label: commentAdminI18n.text('kasl.comments.title'),
        description: commentAdminI18n.text('kasl.comments.menuHint'),
        menu: COMMENTS_MENU,
      },
      {
        to: COMMENT_SETTINGS_PATH,
        label: commentAdminI18n.text('kasl.commentSettings.title'),
        description: commentAdminI18n.text('kasl.commentSettings.menuHint'),
        menu: COMMENT_SETTINGS_MENU,
      },
    ],
    routes: [
      {
        path: COMMENTS_PATH,
        page: CommentListPage,
        title: commentAdminI18n.text('kasl.comments.title'),
        menu: COMMENTS_MENU,
      },
      {
        path: `${COMMENTS_PATH}/threads/:type/:id`,
        page: CommentThreadPage,
        title: commentAdminI18n.text('kasl.comments.thread.title'),
        menu: COMMENTS_MENU,
      },
      {
        path: `${COMMENTS_PATH}/:id`,
        page: CommentDetailPage,
        title: commentAdminI18n.text('kasl.comments.detail.title'),
        menu: COMMENTS_MENU,
      },
      {
        path: COMMENT_SETTINGS_PATH,
        page: CommentSettingsPage,
        title: commentAdminI18n.text('kasl.commentSettings.title'),
        menu: COMMENT_SETTINGS_MENU,
      },
      {
        path: COMMENT_INCIDENT_NOTICE_PATH,
        page: CommentIncidentNoticePage,
        title: commentAdminI18n.text('kasl.commentIncident.title'),
        superAdmin: true,
      },
    ],
  };
}

export {
  type AdminComment,
  type AdminCommentQuery,
  type AdminCommentStatus,
  type CommentAdminAction,
  type CommentAdminApi,
  type CommentAdminReason,
  type CommentBannedWord,
  type CommentBlock,
  type CommentClosedMode,
  type CommentClosedRequest,
  type CommentSetting,
  type CommentNoticePreview,
  type CommentNoticeRequest,
  type CommentNoticeTarget,
  type CommentThread,
  COMMENT_INCIDENT_NOTICE_PATH,
  COMMENTS_MENU,
  COMMENTS_PATH,
  COMMENT_SETTINGS_MENU,
  COMMENT_SETTINGS_PATH,
  commentActions,
  commentPath,
  commentThreadPath,
  createCommentAdminApi,
  useCommentAdminApi,
} from './api.ts';
export { PostCommentStatus } from './CommentClosing.tsx';
export { CommentDetailPage, CommentListPage, CommentThreadPage } from './CommentPages.tsx';
export { CommentIncidentNoticePage } from './CommentIncidentNoticePage.tsx';
export { CommentSettingsPage } from './CommentSettingsPage.tsx';
export { commentAdminI18n, useCommentAdminT } from './messages/index.ts';
