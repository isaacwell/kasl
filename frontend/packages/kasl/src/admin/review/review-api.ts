import { isoDate } from '../../i18n/format.ts';
import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  AccessReviewRecord,
  AccessReviewRequest,
  AccessReviewSummary,
  AccountReviewCurrent,
  AccountReviewRecord,
  AccountReviewRequest,
  AccountReviewSchedule,
  AccountReviewScheduleRequest,
  BlockedScheduleView,
  DormantAccountList,
  DormantKeepRecord,
  HolidayList,
  ImageSlotChange,
  RequestedDescriptionPost,
  OperatorTaskView,
  PageResponse,
  PlanReviewDetail,
  PlanActionRequest,
  PlanFollowUp,
  PlanReviewForm,
  PlanReviewRecord,
  PlanReviewRequest,
  PrivacyTrainingRecord,
  PrivacyTrainingOverview,
  PrivacyTrainingRequest,
  ScaleDutyRecord,
  ScaleDutyRequest,
  ScaleDutyView,
  UsageNoticeForm,
  PrivacyTrainingSchedule,
  PrivacyTrainingScheduleRequest,
  UsageNoticeRecord,
  UsageNoticeRequest,
  UsageNoticeTargetAnswer,
  UsageNoticeTargetRequest,
  ReviewAlertView,
  RecentActivity,
  ReviewRetentionView,
  ReviewExportKind,
  HolidayView,
  SiteHolidayRequest,
  WeeklyCountsView,
  WorkHoursExemption,
  WorkHoursExemptionRequest,
  WorkHoursPage,
  WorkHoursRequest,
  WorkHoursVersion,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

/** 최고관리자 전용 기능의 키 (`SuperAdminFeature.REVIEWS`) */
export const FEATURE_REVIEWS = 'reviews';
/** 개인정보 이용·제공 내역 통지 화면의 키 (`SuperAdminFeature.USAGE_NOTICES`) */
export const FEATURE_USAGE_NOTICES = 'usage-notices';

export const REVIEW_ALERTS_URL = '/api/admin/dashboard/review-alerts';
/** 메뉴 담당자가 볼 점검 알림(신고의 처리 기한 등). 최고관리자가 아닌 관리자의 대시보드가 부른다 */
export const MENU_ALERTS_URL = '/api/admin/dashboard/menu-alerts';
export const BLOCKED_SCHEDULES_URL = '/api/admin/dashboard/blocked-schedules';
/** 설명을 기다리는 이미지가 있는 글(그 종류의 수정 권한이 있는 것만) */
export const IMAGE_DESCRIPTIONS_URL = '/api/admin/image-descriptions/requested';
export const IMAGE_SLOT_CHANGES_URL = '/api/admin/dashboard/image-slot-changes';
/** 운영자 정기 작업(서버 접속기록 점검, 복원 연습)의 마지막 실시와 다음 기한 */
export const OPERATOR_TASKS_URL = '/api/admin/dashboard/operator-tasks';
/** 대시보드의 "이번 주" 숫자: 볼 수 있는 메뉴의 새 접수·가입·신고·댓글 건수 */
export const WEEKLY_COUNTS_URL = '/api/admin/dashboard/weekly-counts';
/** 대시보드의 최근 활동: 감사 로그의 최근 행위 몇 건(최고관리자, 개인정보 없음) */
export const RECENT_ACTIVITY_URL = '/api/admin/dashboard/recent-activity';
export const ACCESS_REVIEWS_URL = '/api/admin/reviews/access';
export const ACCESS_SUMMARY_URL = `${ACCESS_REVIEWS_URL}/summary`;
export const ACCOUNT_REVIEWS_URL = '/api/admin/reviews/accounts';
export const ACCOUNT_REVIEW_CURRENT_URL = `${ACCOUNT_REVIEWS_URL}/current`;
export const ACCOUNT_REVIEW_SCHEDULE_URL = `${ACCOUNT_REVIEWS_URL}/schedule`;
export const DORMANT_ACCOUNTS_URL = '/api/admin/reviews/dormant-accounts';
export const PLAN_REVIEWS_URL = '/api/admin/reviews/plan';
/** 개인정보취급자 교육: 일정, 관리자별 현황 */
export const PRIVACY_TRAINING_URL = '/api/admin/reviews/training';
export const PRIVACY_TRAINING_SCHEDULE_URL = `${PRIVACY_TRAINING_URL}/schedule`;
export const PRIVACY_TRAININGS_URL = `${PRIVACY_TRAINING_URL}/records`;
/** 개인정보 이용·제공 내역 통지 기록 */
export const USAGE_NOTICES_URL = '/api/admin/usage-notices';
/** 통지 화면의 자료: 해마다의 답, 이 사이트가 개인정보를 보관하는 사람의 수, 보내는 경로 */
export const USAGE_NOTICE_FORM_URL = `${USAGE_NOTICES_URL}/form`;
/** 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 기록. 기관의 법적 성격 화면이 쓴다 */
export const SCALE_DUTIES_URL = '/api/admin/legal-profile/scale-duties';
/** 이행 점검 화면이 물을 것: 다섯 묶음의 지금 값과 확인할 것 */
export const PLAN_REVIEW_FORM_URL = `${PLAN_REVIEWS_URL}/form`;
export const REVIEW_EXPORT_URL = '/api/admin/reviews/export';
/** 점검 기록의 보관 기간(보기만). 사이트 설정 "정기 점검" 탭의 구역과 점검 화면의 보관 문구가 쓴다 */
export const REVIEW_RETENTION_URL = '/api/admin/reviews/retention';
/** 근무 시간 외 판정의 휴일: KASL이 규칙으로 넣는 법정 공휴일과 최고관리자가 추가한 날 */
export const HOLIDAYS_URL = '/api/admin/reviews/holidays';
/** 근무 시간 외 판정의 기관 근무 시간 이력과 계정별 제외 */
export const WORK_HOURS_URL = '/api/admin/reviews/work-hours';

export const REVIEWS_PATH = '/reviews';
export const ACCESS_REVIEW_PATH = `${REVIEWS_PATH}/access`;
export const ACCOUNT_REVIEW_PATH = `${REVIEWS_PATH}/accounts`;
export const DORMANT_ACCOUNTS_PATH = `${REVIEWS_PATH}/dormant-accounts`;
export const PLAN_REVIEW_PATH = `${REVIEWS_PATH}/plan`;
/** 이행 점검을 하는 화면(폼) */
export const PLAN_REVIEW_FORM_PATH = '/reviews/plan/new';
/** 개인정보 이용·제공 내역 통지 화면. 보내기 화면은 그 아래(`/<경로>`)다 */
export const USAGE_NOTICES_PATH = '/privacy/usage-notices';
export const PRIVACY_TRAINING_PATH = `${REVIEWS_PATH}/training`;
export const PRIVACY_TRAINING_NEW_PATH = `${PRIVACY_TRAINING_PATH}/new`;
export const REVIEW_RECORDS_PATH = `${REVIEWS_PATH}/records`;
/** 설명을 기다리는 이미지. 대시보드의 할 일에서 연다(메뉴에는 없다) */
export const IMAGE_DESCRIPTIONS_PATH = '/image-descriptions';
export const HOLIDAYS_PATH = `${ACCESS_REVIEW_PATH}/holidays`;
export const WORK_HOURS_PATH = `${ACCESS_REVIEW_PATH}/work-hours`;
/** 근무 시간 외 판정의 새 기준 추가 */
export const WORK_HOURS_NEW_PATH = `${WORK_HOURS_PATH}/new`;

/** 이력의 기준 하나의 값으로 채운 새 기준 추가 */
export function workHoursNewPath(from: number): string {
  return `${WORK_HOURS_NEW_PATH}?from=${String(from)}`;
}

export const EXPORT_KINDS = [
  'ACCESS_REVIEW',
  'ACCOUNT_REVIEW',
  'PLAN_REVIEW',
  'PRIVACY_TRAINING',
  'USAGE_NOTICE',
  'SCALE_DUTY',
  'DORMANT_KEEP',
  'MALWARE_SCAN',
  'DESTRUCTION_REGISTER',
  'AUDIT_CHECK',
] as const satisfies readonly ReviewExportKind[];

/** 접속기록 점검 요약의 주소. 기간을 주지 않으면 서버가 아직 점검하지 않은 끝난 달들로 잡는다 */
export function accessSummaryUrl(from: string, to: string): string {
  const params = new URLSearchParams();
  if (from !== '') params.set('from', from);
  if (to !== '') params.set('to', to);
  const query = params.toString();
  return query === '' ? ACCESS_SUMMARY_URL : `${ACCESS_SUMMARY_URL}?${query}`;
}

/** 점검 기록 내보내기의 주소. 사유는 쿼리 `reason`으로 보낸다 */
export function reviewExportUrl(
  from: string,
  to: string,
  kinds: readonly ReviewExportKind[],
  reason: string,
): string {
  const params = new URLSearchParams();
  if (from !== '') params.set('from', from);
  if (to !== '') params.set('to', to);
  for (const kind of kinds) params.append('kinds', kind);
  params.set('reason', reason);
  return `${REVIEW_EXPORT_URL}?${params.toString()}`;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 정기 점검의 API. 모두 최고관리자 전용이다
 * (`blocked-schedules`만 로그인한 누구나). 권한 점검·장기 미사용 계정·내보내기는 재인증이 필요하다.
 */
export function createReviewApi(client: ApiClient) {
  const page = (base: string, number: number, size: number) =>
    listUrl(base, { page: number, size });
  return {
    alerts: (signal?: AbortSignal) =>
      client.get<ReviewAlertView[]>(REVIEW_ALERTS_URL, withSignal(signal)),
    menuAlerts: (signal?: AbortSignal) =>
      client.get<ReviewAlertView[]>(MENU_ALERTS_URL, withSignal(signal)),
    blockedSchedules: (signal?: AbortSignal) =>
      client.get<BlockedScheduleView[]>(BLOCKED_SCHEDULES_URL, withSignal(signal)),
    requestedDescriptions: (signal?: AbortSignal) =>
      client.get<RequestedDescriptionPost[]>(IMAGE_DESCRIPTIONS_URL, withSignal(signal)),
    imageSlotChanges: (signal?: AbortSignal) =>
      client.get<ImageSlotChange[]>(IMAGE_SLOT_CHANGES_URL, withSignal(signal)),

    accessSummary: (from: string, to: string, signal?: AbortSignal) =>
      client.get<AccessReviewSummary>(accessSummaryUrl(from, to), withSignal(signal)),
    saveAccessReview: (body: AccessReviewRequest) =>
      client.post<AccessReviewRecord>(ACCESS_REVIEWS_URL, body),
    accessReviews: (number: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<AccessReviewRecord>>(
        page(ACCESS_REVIEWS_URL, number, size),
        withSignal(signal),
      ),

    accountReviewCurrent: (signal?: AbortSignal) =>
      client.get<AccountReviewCurrent>(ACCOUNT_REVIEW_CURRENT_URL, withSignal(signal)),
    saveAccountReview: (body: AccountReviewRequest) =>
      client.post<AccountReviewRecord>(ACCOUNT_REVIEWS_URL, body),
    accountReviews: (number: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<AccountReviewRecord>>(
        page(ACCOUNT_REVIEWS_URL, number, size),
        withSignal(signal),
      ),
    accountReviewSchedule: (signal?: AbortSignal) =>
      client.get<AccountReviewSchedule>(ACCOUNT_REVIEW_SCHEDULE_URL, withSignal(signal)),
    saveAccountReviewSchedule: (body: AccountReviewScheduleRequest) =>
      client.put<AccountReviewSchedule>(ACCOUNT_REVIEW_SCHEDULE_URL, body),

    dormantAccounts: (signal?: AbortSignal) =>
      client.get<DormantAccountList>(DORMANT_ACCOUNTS_URL, withSignal(signal)),
    keepDormant: (id: number, reason: string) =>
      client.post<DormantKeepRecord>(`${DORMANT_ACCOUNTS_URL}/${id}/keep`, { reason }),

    planReviewForm: (signal?: AbortSignal) =>
      client.get<PlanReviewForm>(PLAN_REVIEW_FORM_URL, withSignal(signal)),
    savePlanReview: (body: PlanReviewRequest) =>
      client.post<PlanReviewRecord>(PLAN_REVIEWS_URL, body),
    recordPlanAction: (itemId: number, body: PlanActionRequest) =>
      client.post<PlanFollowUp>(`${PLAN_REVIEWS_URL}/items/${String(itemId)}/actions`, body),
    planReview: (id: number, signal?: AbortSignal) =>
      client.get<PlanReviewDetail>(`${PLAN_REVIEWS_URL}/${String(id)}`, withSignal(signal)),
    planReviews: (number: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<PlanReviewRecord>>(
        page(PLAN_REVIEWS_URL, number, size),
        withSignal(signal),
      ),

    privacyTraining: (signal?: AbortSignal) =>
      client.get<PrivacyTrainingOverview>(PRIVACY_TRAINING_URL, withSignal(signal)),
    savePrivacyTrainingSchedule: (body: PrivacyTrainingScheduleRequest) =>
      client.put<PrivacyTrainingSchedule>(PRIVACY_TRAINING_SCHEDULE_URL, body),
    savePrivacyTraining: (body: PrivacyTrainingRequest) =>
      client.post<PrivacyTrainingRecord>(PRIVACY_TRAININGS_URL, body),
    privacyTrainings: (number: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<PrivacyTrainingRecord>>(
        page(PRIVACY_TRAININGS_URL, number, size),
        withSignal(signal),
      ),

    usageNoticeForm: (signal?: AbortSignal) =>
      client.get<UsageNoticeForm>(USAGE_NOTICE_FORM_URL, withSignal(signal)),
    /** 그 해에 알릴 의무가 있는지의 답을 적는다. 화면이 물은 해가 지금의 해와 다르면 409 */
    saveUsageNoticeTarget: (body: UsageNoticeTargetRequest) =>
      client.post<UsageNoticeTargetAnswer>(`${USAGE_NOTICES_URL}/target`, body),
    saveUsageNotice: (body: UsageNoticeRequest) =>
      client.post<UsageNoticeRecord>(USAGE_NOTICES_URL, body),
    usageNotices: (number: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<UsageNoticeRecord>>(
        page(USAGE_NOTICES_URL, number, size),
        withSignal(signal),
      ),

    /** 이 기관이 대상인 의무와 마지막 답. 대상이 아닌 의무는 없다 */
    scaleDuties: (signal?: AbortSignal) =>
      client.get<ScaleDutyView[]>(SCALE_DUTIES_URL, withSignal(signal)),
    saveScaleDuty: (body: ScaleDutyRequest) => client.post<ScaleDutyRecord>(SCALE_DUTIES_URL, body),

    operatorTasks: (signal?: AbortSignal) =>
      client.get<OperatorTaskView[]>(OPERATOR_TASKS_URL, withSignal(signal)),
    weeklyCounts: (signal?: AbortSignal) =>
      client.get<WeeklyCountsView>(WEEKLY_COUNTS_URL, withSignal(signal)),
    recentActivity: (signal?: AbortSignal) =>
      client.get<RecentActivity[]>(RECENT_ACTIVITY_URL, withSignal(signal)),

    retention: (signal?: AbortSignal) =>
      client.get<ReviewRetentionView>(REVIEW_RETENTION_URL, withSignal(signal)),
    holidays: (signal?: AbortSignal) => client.get<HolidayList>(HOLIDAYS_URL, withSignal(signal)),
    /** 휴일(기관 휴무일, 임시공휴일, 선거일)을 추가한다(재인증) */
    addHoliday: (body: SiteHolidayRequest) => client.post<HolidayView>(HOLIDAYS_URL, body),
    /** 최고관리자가 추가한 오늘 이후의 휴일을 삭제한다(재인증). 오늘 이전과 법정 공휴일은 409 */
    removeHoliday: (id: number) => client.delete<undefined>(`${HOLIDAYS_URL}/${id}`),
    /** 그 해의 공휴일을 확인했다고 기록한다 */
    confirmHolidayYear: (year: number) =>
      client.post<HolidayList>(`${HOLIDAYS_URL}/checks`, { year }),

    workHours: (signal?: AbortSignal) =>
      client.get<WorkHoursPage>(WORK_HOURS_URL, withSignal(signal)),
    /** 새 근무 시간 기준을 적용 시작일과 함께 추가한다(재인증). 기관 전체 끄기도 이것으로 한다 */
    changeWorkHours: (body: WorkHoursRequest) =>
      client.post<WorkHoursVersion>(WORK_HOURS_URL, body),
    /** 아직 적용되지 않은 기준을 삭제한다(재인증). 이미 적용된 기준은 409 */
    removeWorkHours: (id: number) => client.delete<undefined>(`${WORK_HOURS_URL}/${id}`),
    /** 계정 하나를 지금부터 근무 시간 외 판정에서 제외한다(재인증, 사유 필수) */
    exemptFromWorkHours: (body: WorkHoursExemptionRequest) =>
      client.post<WorkHoursExemption>(`${WORK_HOURS_URL}/exemptions`, body),
    /** 제외한 계정을 지금부터 다시 판정한다(재인증) */
    endWorkHoursExemption: (id: number) =>
      client.post<WorkHoursExemption>(`${WORK_HOURS_URL}/exemptions/${id}/end`),

    /** 점검 기록을 zip으로 내려받는다(재인증, 사유 필수) */
    exportRecords: (from: string, to: string, kinds: readonly ReviewExportKind[], reason: string) =>
      client.download(reviewExportUrl(from, to, kinds, reason)),
  };
}

export type ReviewApi = ReturnType<typeof createReviewApi>;

export function useReviewApi(): ReviewApi {
  const { client } = useAuth();
  return useMemo(() => createReviewApi(client), [client]);
}

/** 내려받은 파일을 브라우저의 저장으로 넘긴다. 임시 링크를 눌렀다가 바로 지운다 */
export function saveBlob(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  link.hidden = true;
  document.body.append(link);
  link.click();
  link.remove();
  // 저장이 시작된 뒤에 주소를 거둔다
  setTimeout(() => {
    URL.revokeObjectURL(url);
  }, 1000);
}

/** 한국 시간의 날짜(`2026-11-27`)를 그날 0시의 시각(UTC)으로 바꾼다. `days`만큼 뒤의 날을 줄 수 있다 */
export function kstDayStart(date: string, days = 0): string {
  const at = Date.parse(`${date}T00:00:00+09:00`) + days * 24 * 60 * 60 * 1000;
  return new Date(at).toISOString();
}

/** `kstDayStart(date, 1)`로 만든 끝 시각을 끝 날짜로 되돌린다. 한국 시간의 0시가 아니면(시각까지 정한 끝) null */
export function lastDayOf(end: string): string | null {
  const last = isoDate(new Date(Date.parse(end) - 1).toISOString());
  return Date.parse(kstDayStart(last, 1)) === Date.parse(end) ? last : null;
}
