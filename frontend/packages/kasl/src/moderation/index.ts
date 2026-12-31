/**
 * `@isaacwell/kasl/moderation`: 신고·임시조치·불법촬영물(선택 모듈 `kasl-moderation`)의 공개 부품.
 * 방문자가 쓴 글(회원 글, 댓글)을 보이는 화면에 신고 대화상자(`ReportDialog`)과 글쓰기 사전 안내(`IllegalFilmingNotice`)를 둔다.
 * 회원 모듈과 댓글 모듈이 이 모듈에 기댄다. 관리자 화면(신고 처리)은 `@isaacwell/kasl/moderation/admin`,
 * 사이트 묶음 `moderation()`은 `@isaacwell/kasl/moderation/site`에 있다. 공개 페이지 "저작권 보호 안내"(`/copyright`)를
 * 직접 붙이려면 `createCopyrightRoutes()`를 쓴다.
 */
export { type ReportDialogProps, ReportDialog } from './ReportDialog.tsx';
export {
  type AuthorMeasure,
  type AuthorMeasureNoticeProps,
  type MeasureState,
  type ObjectionStatus,
  AuthorMeasureNotice,
} from './AuthorMeasureNotice.tsx';
export { IllegalFilmingNotice } from './ReportForm.tsx';
export { type ReportClassNames } from './parts.tsx';
export {
  type IllegalFilmingKind,
  type ReportApi,
  type ReportFormalReceipt,
  type ReportFormalRequest,
  type ReportMemberObjectionRequest,
  type ReportObjectionRequest,
  type ReportReason,
  type ReportReceipt,
  type ReportRequest,
  type ReportTransfers,
  ILLEGAL_FILMING_KINDS,
  MEMBER_REPORT_OBJECTIONS_URL,
  REPORTS_URL,
  REPORT_FORMAL_URL,
  REPORT_OBJECTIONS_URL,
  REPORT_REASONS,
  REPORT_TRANSFERS_URL,
  createReportApi,
} from './api.ts';
export { type ReportMessageKey, reportI18n, useReportT } from './messages/index.ts';
export {
  type LegalBlockBasis,
  LEGAL_BLOCK_BASES,
  legalBlockBasis,
  useLegalBlockText,
} from './legal-block.ts';
export {
  type CopyrightAgent,
  type CopyrightPageClassNames,
  type CopyrightPageOptions,
  COPYRIGHT_AGENT_URL,
  CopyrightPage,
} from './CopyrightPage.tsx';
export {
  type ReportObjectionClassNames,
  type ReportObjectionPageProps,
  ReportObjectionPage,
} from './ReportObjectionPage.tsx';
export {
  type ReportObjectionRoutesOptions,
  COPYRIGHT_PATH,
  createCopyrightRoutes,
  createReportObjectionRoutes,
} from './routes.tsx';
