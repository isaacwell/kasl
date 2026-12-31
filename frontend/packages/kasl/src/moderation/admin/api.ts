import { useMemo } from 'react';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import { DEFAULT_PAGE_SIZE } from '../../admin/paging.ts';
import { REPORTS_ADMIN_MENU } from '../../admin/site/site-api.ts';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { isoDate, koreanMonthStart } from '../../i18n/format.ts';
import { targetSearchParams } from '../../admin/paging.ts';
import type { TargetCandidate } from '../../admin/TargetPicker.tsx';

/*
 * 신고 처리의 관리자 API (`/api/admin/reports`). 신고 기능은 선택 모듈 `kasl-moderation`에 있다: 메뉴 `reports`는 신고를 받는
 * 콘텐츠(회원 글, 댓글)가 있는 사이트에만 있다. 타입은 이 모듈의 OpenAPI 명세에서 만든 것에 이름을 붙인 것이다.
 */
type ModerationSchemas = components['schemas'];

/** 서버의 메뉴 키 (`ReportLookup.MENU`) */
export const REPORTS_MENU = REPORTS_ADMIN_MENU;

/** 관리자 화면의 주소(관리자 주소 아래) */
export const REPORTS_PATH = '/reports';
export const reportPath = (id: number) => `${REPORTS_PATH}/${id}`;
export const REPORT_AGENCY_PATH = `${REPORTS_PATH}/agency`;

export const REPORTS_URL = '/api/admin/reports';
export const reportUrl = (id: number) => `${REPORTS_URL}/${id}`;
export const REPORT_TARGET_TYPES_URL = `${REPORTS_URL}/target-types`;
/** 처리를 마친 신고 기록의 보관 햇수(사이트 구성의 값) */
export const REPORT_RETENTION_URL = `${REPORTS_URL}/retention`;

/** 대신 등록하는 요청(기관·개인 요청, 법적 요청)의 대상 글 찾기. 신고 메뉴의 수정 권한이 필요하다 */
export const reportTargetsUrl = (type: string, query: string, page: number, size: number) =>
  `${REPORTS_URL}/targets/${encodeURIComponent(type)}?${targetSearchParams(query, page, size)}`;
export const reportFormalUrl = (id: number) => `${reportUrl(id)}/formal`;
export const reportHeldContentUrl = (id: number) => `${reportUrl(id)}/held-content`;
/** 신고된 글의 본문 미리보기. 접어 둔 것은 [내용 보기]를 눌렀을 때만 부른다(열면 감사 로그에 남는다) */
export const reportPreviewUrl = (id: number) => `${reportUrl(id)}/preview`;
/** 신고된 글과 같은 이미지(sha256)를 쓰는 다른 글 */
export const reportSameImagesUrl = (id: number) => `${reportUrl(id)}/same-images`;
/** 신고 기록 내려받기(불법촬영물 등 신고의 신고기록목록). `reason`은 내려받는 사유(필수) */
export const reportExportUrl = (from: string, to: string, reason: string) => {
  const params = new URLSearchParams({ reason });
  if (from !== '') params.set('from', from);
  if (to !== '') params.set('to', to);
  return `${REPORTS_URL}/export?${params.toString()}`;
};
/**
 * 신고 목록의 필터. `held`는 삭제 요청으로 내용을 잠가 둔, 처리 중인 신고만,
 * `overdue`는 결과 통지 기한을 넘겼는데 아직 결과를 알리지 않은 정식 신고만,
 * `objection`은 게시자의 의견에 아직 회신하지 않은 신고만
 */
export interface ReportListFilters {
  held?: boolean;
  overdue?: boolean;
  objection?: boolean;
}

export const reportsUrl = (
  status: ReportStatus | '',
  page: number,
  filters: ReportListFilters = {},
  size = DEFAULT_PAGE_SIZE,
) => {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (status !== '') params.set('status', status);
  if (filters.held === true) params.set('held', 'true');
  if (filters.overdue === true) params.set('overdue', 'true');
  if (filters.objection === true) params.set('objection', 'true');
  return `${REPORTS_URL}?${params.toString()}`;
};

/** 신고 하나 (`ReportView`). 신고한 사람은 회원·비회원의 구분만 온다. `autoBlocked`는 접수하면서 바로 가린 신고(불법촬영물 등) */
export type AdminReport = ModerationSchemas['ReportView'];
/** 저작권 중단 요청의 신고 행에 서버가 적는 요청한 곳(서버 `LegalRequests.COPYRIGHT_CLAIMANT`). 화면에는 이름으로 바꿔 보인다 */
export const COPYRIGHT_CLAIMANT = 'copyright-claimant';

/** 후보자 요청의 신고 행에 서버가 적는 요청한 곳(서버 `LegalRequests.ELECTION_CANDIDATE`). 후보자의 이름은 기관 요청 상세에서만 본다 */
export const ELECTION_CANDIDATE = 'election-candidate';
export type ReportStatus = AdminReport['status'];
export const REPORT_STATUSES = [
  'OPEN',
  'BLOCKED',
  'REMOVED',
  'DISMISSED',
  'RESTORED',
] as const satisfies readonly ReportStatus[];

/** 신고 처리 요청. `days`는 `TEMPORARY_BLOCK`일 때만: 1~30 */
export type ReportHandleRequest = ModerationSchemas['ReportHandleRequest'];
/** 조치에 대한 게시자의 의견. 같은 글의 다른 신고에 연결된 의견일 수 있다(`reportId`) */
export type ReportObjection = ModerationSchemas['ReportObjectionView'];
export type ReportObjectionAnswerRequest = ModerationSchemas['ReportObjectionAnswerRequest'];
/** 조치에 대한 게시자의 의견을 받는 방법(최고관리자) */
export const REPORT_OBJECTION_SETTINGS_URL = '/api/admin/report-objection-settings';
export type ReportObjectionSettings = ModerationSchemas['ReportObjectionSettingsView'];
export type ReportObjectionSettingsRequest = ModerationSchemas['ReportObjectionSettingsRequest'];
/** 신고 기록의 보관 햇수: 고른 값과 불법촬영물등 신고에 적용하는 값 */
export type ReportRetentionView = ModerationSchemas['ReportRetentionView'];
export type ReportAction = ReportHandleRequest['action'];
export type ReviewResult = NonNullable<ReportHandleRequest['reviewResult']>;
export type IllegalFilmingKind = AdminReport['illegalKinds'][number];
export const ILLEGAL_FILMING_KINDS = [
  'NONCONSENSUAL_FILMING',
  'NONCONSENSUAL_DISTRIBUTION',
  'SYNTHETIC_MEDIA',
  'SYNTHETIC_MEDIA_DISTRIBUTION',
  'CHILD_SEXUAL_EXPLOITATION',
] as const satisfies readonly IllegalFilmingKind[];
export type AgencyChannel = ModerationSchemas['ReportAgencyRequest']['channel'];
/** 기관·단체 요청에서 고르는 경로 */
export const AGENCY_CHANNELS = [
  'EMAIL',
  'DOCUMENT',
  'PHONE',
  'OTHER',
] as const satisfies readonly AgencyChannel[];
/** 개인 요청(피해자 등)에서 고르는 경로 */
export const PERSONAL_CHANNELS = [
  'INQUIRY',
  'EMAIL',
  'PHONE',
  'POST',
  'OTHER',
] as const satisfies readonly AgencyChannel[];
/** 요청한 사람에게 결과를 알린 기록(관리자가 대신 등록한 개인의 권리침해 요청) */
export type ApplicantNotice = ModerationSchemas['ApplicantNotice'];
/** 신고·요청 등록에서 고르는 사유 */
export type AdminReportReason = AdminReport['reason'];
export const ADMIN_REPORT_REASONS = [
  'RIGHTS_INFRINGEMENT',
  'ILLEGAL_FILMING',
  'ILLEGAL_CONTENT',
  'SPAM',
  'ABUSE',
  'OTHER',
] as const satisfies readonly AdminReportReason[];
/** 신고나 요청 없이 운영자가 직접 하는 조치 */
export type ReportOperatorRequest = ModerationSchemas['ReportOperatorRequest'];
export type ReportRegistration = ModerationSchemas['ReportRegistrationView'];
/** 등록 화면이 알아야 하는 것(시행 중인 이용약관이 있는지, 임시조치 기간의 상한) */
export const REPORT_REGISTRATION_URL = `${REPORTS_URL}/registration`;
/** 관리자가 대신 등록하는 요청의 구분 */
export type RequestKind = NonNullable<ModerationSchemas['ReportAgencyRequest']['requestKind']>;
export const REQUEST_KINDS = ['AGENCY', 'PERSONAL'] as const satisfies readonly RequestKind[];
export type ReportAgencyRequest = ModerationSchemas['ReportAgencyRequest'];
export type ReportNoticeExtensionRequest = ModerationSchemas['ReportNoticeExtensionRequest'];
/** 정식 신고·삭제요청서(서식의 칸 순서). 볼 때 재인증하고 열람이 감사 로그에 남는다 */
export type ReportFormal = ModerationSchemas['ReportFormalView'];

/**
 * 삭제 요청을 받고도 신고 처리가 끝날 때까지 잠가 둔 내용. 신고 상세에서만 본다.
 * `context`는 댓글의 신고일 때 그 댓글이 달린 원본 글(글도 잠가 둔 동안만 온다)
 */
export type ReportHeldContent = ModerationSchemas['ReportHeldContentView'];

/**
 * 신고된 글의 본문 미리보기: 본문은 글자만, 이미지·첨부는 이름과 종류만(열지 않는다).
 * 상세의 `targetPreview`가 `SHOWN`이면 바로, `FOLDED`면 [내용 보기]를 눌렀을 때 받는다
 */
export type ReportPreview = ModerationSchemas['ReportPreviewView'];
export type ReportPreviewLink = ReportPreview['links'][number];

/**
 * 신고된 글과 같은 이미지를 쓰는 다른 글. 다른 글에서 복사한 이미지는 원본과 따로인 사본이라 신고 삭제가 함께 지우지 않는다.
 * 불법촬영물등 신고를 삭제로 처리할 때만 서버가 같은 이미지도 함께 격리한다(`illegalFilming`)
 */
export type ReportSameImages = ModerationSchemas['ReportSameImagesView'];

/** 잠가 둔 내용을 아직 볼 수 있는지: 삭제 요청이 있고 신고가 처리 중이다(기한으로 지우지 않는다) */
export const holdsContent = (report: AdminReport) =>
  report.deletion !== null && (report.status === 'OPEN' || report.status === 'BLOCKED');

/**
 * 불법촬영물등 신고인지: 접수 사유가 불법촬영물등이거나, 다른 사유로 접수됐다가 처리 중에 불법촬영물등으로 표시했다.
 * 접수 사유(`reason`)는 신고인이 고른 그대로다
 */
export const isIllegalFilming = (report: AdminReport) => report.illegalFilming;

/** 심의 중인지(요청했고 결과를 아직 적지 않았다). 심의 중에는 차단을 유지한다 */
export const reviewPending = (report: AdminReport) =>
  report.review !== null && report.review.result === null;

/**
 * 지금 할 수 있는 조치 (`AdminReports.handle`).
 * 불법촬영물 사유는 임시조치를 쓰지 않고 삭제·해제·심의 요청으로 정한다. 심의 중이면 결과 적기와 삭제만, "해당" 통보를 받은 글은 풀 수 없다.
 * 접수하면서 가리지 않은 불법촬영물 신고(자동 차단 상한을 넘은 신고 등)는 판단할 때까지 가려 둘 수 있다.
 * 다른 사유의 신고도 불법촬영물등으로 의심되면 표시와 함께 심의를 요청할 수 있다.
 * 심의 요청은 부가통신사업자만 한다(`reviewAllowed`, 전기통신사업법 시행령 제30조의5 ③): 아니면 직접 판단해 정한다.
 * 이미 심의 중인 신고는 그 사이 답이 바뀌었어도 결과를 적어 마칠 수 있다
 */
export function reportActions(report: AdminReport, reviewAllowed: boolean): ReportAction[] {
  return actionsOf(report).filter((action) => action !== 'REVIEW_REQUEST' || reviewAllowed);
}

/**
 * 처리한 뒤에 보일 결과 문구의 키. 해제해도 글이 공개되지 않는 경우(작성자가 삭제를 요청했거나, 다른 신고·기관 요청이 막고
 * 있거나, 그 글을 관리하는 메뉴에서 숨기는 등 다른 사유로 가려져 있음)를 나눈다: 다시 보인다고 알리면 사실과 다르다.
 */
export function handledMessage(
  action: ReportAction,
  reviewResult: ReviewResult | '',
  handled: Pick<AdminReport, 'deletion' | 'blockedByOther' | 'targetVisible'>,
) {
  if (action === 'REVIEW_RESULT') {
    return `kasl.reports.handle.done.REVIEW_RESULT.${reviewResult === '' ? 'NOT_APPLICABLE' : reviewResult}` as const;
  }
  if (action === 'RESTORE' && handled.deletion !== null) {
    return 'kasl.reports.handle.done.RESTORE.deleted' as const;
  }
  if (action === 'RESTORE' && handled.blockedByOther) {
    return 'kasl.reports.handle.done.RESTORE.blockedByOther' as const;
  }
  if (action === 'RESTORE' && handled.targetVisible === false) {
    return 'kasl.reports.handle.done.RESTORE.stillHidden' as const;
  }
  return `kasl.reports.handle.done.${action}` as const;
}

const DAY_MS = 86_400_000;

/**
 * 삭제의 도움말에 "명백할 때 사용합니다"라는 기준을 붙일지. 임시조치의 기준(판단하기 어렵거나 다툼이 예상될 때)과 비교해
 * 선택하게 하는 말이라, 임시조치를 하루도 더 할 수 없으면 붙이지 않는다. 지체 없이 삭제해야 하는 불법촬영물등에는 임시조치가 없다.
 */
export function comparesWithMeasure(
  report: Pick<AdminReport, 'illegalFilming' | 'measureLimit'>,
  now: number,
): boolean {
  return (
    !report.illegalFilming &&
    (report.measureLimit === null || Date.parse(report.measureLimit) - now >= DAY_MS)
  );
}

function actionsOf(report: AdminReport): ReportAction[] {
  // 기관 요청이 만든 신고 행은 그 요청의 흐름(철회·삭제 등)으로만 푼다
  if (report.legalRequestId !== null) return [];
  const illegal = isIllegalFilming(report);
  if (report.status === 'OPEN') {
    return illegal
      ? ['BLOCK', 'REVIEW_REQUEST', 'REMOVE', 'DISMISS']
      : ['TEMPORARY_BLOCK', 'REMOVE', 'DISMISS', 'REVIEW_REQUEST'];
  }
  if (report.status !== 'BLOCKED') return [];
  if (!illegal) return ['RESTORE', 'TEMPORARY_BLOCK', 'REMOVE', 'REVIEW_REQUEST'];
  if (reviewPending(report)) return ['REVIEW_RESULT', 'REMOVE'];
  return report.review === null ? ['REMOVE', 'REVIEW_REQUEST', 'RESTORE'] : ['REMOVE', 'RESTORE'];
}

/** 신고 처리의 관리자 API */
export function createReportsAdminApi(client: ApiClient) {
  return {
    reports: (
      status: ReportStatus | '',
      page: number,
      filters: ReportListFilters,
      size: number,
      options?: RequestOptions,
    ) => client.get<PageResponse<AdminReport>>(reportsUrl(status, page, filters, size), options),
    report: (id: number, options?: RequestOptions) =>
      client.get<AdminReport>(reportUrl(id), options),
    /** 지금 상태에서 할 수 없는 조치나 `version`이 다르면 409 */
    handleReport: (id: number, request: ReportHandleRequest) =>
      client.post<AdminReport>(`${reportUrl(id)}/handle`, request),
    /** 조치는 그대로 두고 게시자의 의견에 회신한다. 이미 회신했거나 `version`이 다르면 409 */
    answerReportObjection: (id: number, request: ReportObjectionAnswerRequest) =>
      client.post<AdminReport>(`${reportUrl(id)}/objection-answer`, request),
    objectionSettings: (options?: RequestOptions) =>
      client.get<ReportObjectionSettings>(REPORT_OBJECTION_SETTINGS_URL, options),
    updateObjectionSettings: (request: ReportObjectionSettingsRequest) =>
      client.put<ReportObjectionSettings>(REPORT_OBJECTION_SETTINGS_URL, request),
    /** 정식 신고서. 재인증이 필요하다(클라이언트가 재인증 창을 띄운다). 신고인 정보를 파기했으면 404 */
    reportFormal: (id: number, options?: RequestOptions) =>
      client.get<ReportFormal>(reportFormalUrl(id), options),
    /** 잠가 둔 내용. 처리가 끝났거나 보존 기한이 지나 비웠으면 404 */
    reportHeldContent: (id: number, options?: RequestOptions) =>
      client.get<ReportHeldContent>(reportHeldContentUrl(id), options),
    /** 신고된 글의 본문 미리보기. 미리 볼 수 없는 글이면 404. 접어 둔 것을 열면 감사 로그에 남는다 */
    reportPreview: (id: number, options?: RequestOptions) =>
      client.get<ReportPreview>(reportPreviewUrl(id), options),
    /** 같은 이미지를 쓰는 다른 글의 종류와 번호 */
    reportSameImages: (id: number, options?: RequestOptions) =>
      client.get<ReportSameImages>(reportSameImagesUrl(id), options),
    /** 처리 결과 통지 기한을 한 번 늘리고 신고인에게 알린다. 이미 늘렸거나 알렸으면 409 */
    extendReportNotice: (id: number, request: ReportNoticeExtensionRequest) =>
      client.post<AdminReport>(`${reportUrl(id)}/notice-extension`, request),
    /** 처리를 마친 신고 기록을 두는 햇수. 기간이 지나면 야간 작업이 파기한다 */
    reportRetention: (options?: RequestOptions) =>
      client.get<ReportRetentionView>(REPORT_RETENTION_URL, options),
    /** 신고를 받는 콘텐츠의 종류 */
    reportTargetTypes: (options?: RequestOptions) =>
      client.get<string[]>(REPORT_TARGET_TYPES_URL, options),
    /** 대상 글을 제목·닉네임 등으로 찾는다(최근 것부터 한 페이지). 결과를 보인 것은 열람 기록에 남는다 */
    searchReportTargets: (
      type: string,
      query: string,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<PageResponse<TargetCandidate>>(reportTargetsUrl(type, query, page, size), {
        ...(signal === undefined ? {} : { signal }),
      }),
    /** 기관·단체의 삭제 요청이나 개인 요청을 등록한다. 그 글이 바로 막힌다 */
    registerAgencyReport: (request: ReportAgencyRequest) =>
      client.post<AdminReport>(`${REPORTS_URL}/agency`, request),
    /** 신고나 요청 없이 운영자가 직접 조치한다. 처리 중인 신고가 있는 글이면 409 */
    registerOperatorMeasure: (request: ReportOperatorRequest) =>
      client.post<AdminReport>(`${REPORTS_URL}/operator`, request),
    reportRegistration: (options?: RequestOptions) =>
      client.get<ReportRegistration>(REPORT_REGISTRATION_URL, options),
    /** 신고 기록 CSV. 메뉴의 `EXPORT`와 재인증이 필요하고 사유가 감사 로그에 남는다 */
    exportReports: (from: string, to: string, reason: string) =>
      client.download(reportExportUrl(from, to, reason)),
  };
}

/** 기록 다운로드에 처음 채워 두는 기간: 이번 달 1일부터 오늘까지 */
export const thisMonth = () => ({ from: koreanMonthStart(), to: isoDate(Date.now()) });

export type ReportsAdminApi = ReturnType<typeof createReportsAdminApi>;

/** 로그인한 관리자의 클라이언트로 만든 신고 처리 API */
export function useReportsAdminApi(): ReportsAdminApi {
  const { client } = useAuth();
  return useMemo(() => createReportsAdminApi(client), [client]);
}
