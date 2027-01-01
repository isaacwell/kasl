/**
 * `@isaacwell/kasl/comment`: 댓글(선택 모듈 `kasl-comment`)의 공개 부품 (`docs/recipes/modules.md` "댓글").
 * 기능의 상세 화면이 본문 뒤에 `<Comments target={{ type: 'notice', id }} />`를 둔다. 사이트 묶음 `comment()`는
 * `@isaacwell/kasl/comment/site`, 관리자 화면은 `@isaacwell/kasl/comment/admin`에 있다.
 * 이 진입점은 `react-router`와 `@tanstack/react-query`가 있어야 한다.
 */
export { type CommentsProps, Comments } from './Comments.tsx';
export { type WriteFormProps, WriteForm } from './CommentForm.tsx';
export type { GuestContact, WrittenValues } from './GuestDialog.tsx';
export { CommentNoticeSettings } from './NoticeSettings.tsx';
export { MyComments } from './MyComments.tsx';
export { type CommentPagesOptions, CommentDeletePage, CommentNoticeOffPage } from './pages.tsx';
export { createCommentRoutes } from './routes.tsx';
export { type CommentClassNames, BodyText } from './parts.tsx';
export { type TextPiece, findLinks, splitLinks } from './links.ts';
export {
  type CommentApi,
  type CommentAuthor,
  type CommentEditRequest,
  type CommentNoticeSettings as CommentNoticeSettingsValue,
  type CommentPage,
  type CommentPolicy,
  type CommentReceipt,
  type CommentState,
  type CommentTargetRef,
  type CommentView,
  type GuestCreateRequest,
  type GuestEditRequest,
  type MemberCreateRequest,
  type MyComment,
  type MyCommentPage,
  COMMENTS_URL,
  COMMENT_DELETE_PATH,
  COMMENT_NOTICE_OFF_PATH,
  MEMBER_COMMENTS_MINE_URL,
  MEMBER_COMMENTS_URL,
  commentsUrl,
  createCommentApi,
  memberCommentsUrl,
  myCommentsUrl,
} from './api.ts';
export { type CommentMessageKey, commentI18n, useCommentT } from './messages/index.ts';
