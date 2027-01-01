import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import { apiKey } from '../../api/query.ts';
import type {
  AccessibilityMark,
  AccessibilityMarkRequest,
  AccessibilityMarkState,
  AiCrawlerStatus,
  InternalPlanCurrent,
  LegalNotices,
  BusinessInfoUpdateRequest,
  BusinessInfoView,
  LegalProfileView,
  MaintenanceSchedule,
  MaintenanceScheduleRequest,
  MaintenanceScheduleState,
  NoticeData,
  PageResponse,
  PolicyComparison,
  PolicyContactsUpdateRequest,
  PolicyContactsView,
  PolicyDocumentDetail,
  PolicyDocumentSummary,
  PolicyDraftRequest,
  PolicyEnforceRequest,
  PolicyEnforcementView,
  PolicyKind,
  PolicyKindsView,
  PolicyAnswersUpdateRequest,
  PolicyComposeRequest,
  PolicyMissingItems,
  PolicyPreviewRequest,
  PolicyPreviewView,
  PolicyQuestionsView,
  PolicyRenameView,
  PolicySectionRequest,
  PolicySectionsView,
  PolicyUpdateRequest,
  RedirectRequest,
  RedirectRule,
  SettingItem,
  SettingFormRequest,
  SettingResetRequest,
  SettingUpdateRequest,
  SystemInfo,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';
import { tabPath } from '../tab-param.ts';

/* ---------- 개인정보 처리방침·아동용 개인정보 안내, 내부 관리계획, 이용약관 ---------- */

export const POLICY_DOCUMENTS_URL = '/api/admin/policy-documents';
/** 개인정보 처리방침과 아동용 개인정보 안내의 목록 */
export const POLICY_DOCUMENTS_PATH = '/policy-documents';
/** 내부 관리계획의 목록(최고관리자). 모든 관리자가 시행 중인 버전을 읽는 화면은 `INTERNAL_PLAN_PATH`다 */
export const INTERNAL_PLAN_DOCUMENTS_PATH = '/internal-plan-documents';
/** 이용약관의 목록. 처리방침 화면과 메뉴를 나눈다. 회원이나 신고 모듈의 관리자 화면을 등록한 앱에만 있다 */
export const TERMS_DOCUMENTS_PATH = '/terms-documents';
/**
 * 신고 모듈의 관리자 메뉴 키(서버 `ReportLookup.MENU`). 관리자 앱은 이 메뉴의 화면이 등록되었으면 게시물을 신고받는 사이트로 보고 이용약관
 * 메뉴를 둔다. 신고 모듈의 관리자 화면(`moderation/admin`)도 이 값을 쓴다
 */
export const REPORTS_ADMIN_MENU = 'reports';
/** 그 종류의 버전 목록이 있는 화면 */
export const policyListPath = (kind?: PolicyKind) =>
  kind === 'TERMS'
    ? TERMS_DOCUMENTS_PATH
    : kind === 'INTERNAL_PLAN'
      ? INTERNAL_PLAN_DOCUMENTS_PATH
      : POLICY_DOCUMENTS_PATH;
/** 그 종류의 버전 목록이 있는 화면의 이름(메뉴 이름과 같다) */
export const policyListTitle = (kind?: PolicyKind) =>
  kind === 'TERMS'
    ? 'kasl.terms.title'
    : kind === 'INTERNAL_PLAN'
      ? 'kasl.internalPlanDocuments.title'
      : 'kasl.policy.title';
/** 편집기를 열 때 갈 작성할 자리를 적는 주소 값의 이름 */
export const FILL_IN_PARAM = 'fillIn';
/** 버전 하나의 편집·조회 화면. 종류를 주면 그 종류의 메뉴 아래 주소다(같은 화면이고, 메뉴의 지금 위치가 맞게 보인다) */
export const policyDocumentPath = (id: number, kind?: PolicyKind) =>
  `${policyListPath(kind)}/${id}`;
/** 초안에서 바뀌는 항목만 골라 넣는 화면 */
export const policySectionsPath = (id: number, kind?: PolicyKind) =>
  `${policyDocumentPath(id, kind)}/sections`;
/** 초안을 시행하는 화면 */
export const policyEnforcePath = (id: number, kind?: PolicyKind) =>
  `${policyDocumentPath(id, kind)}/enforce`;
/** 초안의 편집기를 열고 본문에서 `index`번째(0부터) 작성할 자리로 가는 주소 */
export const policyFillInPath = (id: number, kind: PolicyKind, index: number) =>
  `${policyDocumentPath(id, kind)}?${FILL_IN_PARAM}=${index}`;
export const policyComparisonPath = (id: number, kind?: PolicyKind) =>
  `${policyDocumentPath(id, kind)}/comparison`;

/** 시행한 뒤 목록으로 옮길 때 이동 기록에 싣는 값: 목록이 그 버전의 줄로 초점을 옮긴다 */
export const enforcedState = (kind: PolicyKind, version: number) => ({
  [ENFORCED_STATE]: { kind, version },
});
const ENFORCED_STATE = 'kaslEnforcedPolicy';

/** 이동 기록에 실려 온 방금 시행한 버전 가운데 그 종류의 것. 없으면 null */
export function enforcedVersion(state: unknown, kind: PolicyKind): number | null {
  if (state === null || typeof state !== 'object') return null;
  const value = (state as Record<string, unknown>)[ENFORCED_STATE];
  if (value === null || typeof value !== 'object') return null;
  const enforced = value as { kind?: unknown; version?: unknown };
  return enforced.kind === kind && typeof enforced.version === 'number' ? enforced.version : null;
}

/** 새로 고치거나 뒤로 가기로 돌아왔을 때 초점을 다시 옮기지 않게 이동 기록에서 지운다 */
export function forgetEnforced(): void {
  const state: unknown = window.history.state;
  if (state !== null && typeof state === 'object' && 'usr' in state) {
    window.history.replaceState({ ...state, usr: null }, '');
  }
}

export function policyListUrl(kind: PolicyKind, page: number, size: number): string {
  return listUrl(POLICY_DOCUMENTS_URL, { page, size }, { kind });
}
export const policyDocumentUrl = (id: number) => `${POLICY_DOCUMENTS_URL}/${id}`;
/**
 * 고쳐서 저장하는 화면(버전의 편집기, 초안 작성 도우미, 항목 선택)이 자료를 읽는 방식: 열 때마다 새로 받고, 편집하는 동안에는
 * 뒤에서 다시 받지 않는다. 앞서 받은 자료로 화면을 연 뒤에 다시 받으면 내용은 옛것 그대로인데 잠금 값만 최신이 되어, 다른 관리자의
 * 수정을 저장 충돌 없이 덮어쓴다.
 */
export const EDIT_QUERY = { staleTime: Infinity, gcTime: 0 } as const;
export const editKey = (id: number) => [...apiKey(policyDocumentUrl(id)), 'edit'] as const;
export const policyEnforcementUrl = (id: number) => `${POLICY_DOCUMENTS_URL}/${id}/enforcement`;
export const policyComparisonUrl = (id: number) => `${POLICY_DOCUMENTS_URL}/${id}/comparison`;
/** 시행 중인 내부 관리계획(읽기 전용). 모든 관리자가 부른다 */
export const INTERNAL_PLAN_URL = `${POLICY_DOCUMENTS_URL}/internal-plan/current`;
export const INTERNAL_PLAN_PATH = '/internal-plan';
/** 이 사이트의 문서 종류와 아동용 안내의 확인 상태 */
export const POLICY_KINDS_URL = `${POLICY_DOCUMENTS_URL}/kinds`;
export const CHILD_PRIVACY_CHECK_URL = `${POLICY_DOCUMENTS_URL}/child-privacy/check`;
/** 처리방침에 적는 사이트의 값. 사이트 설정의 기본 정보 탭에 있는 구역이 쓴다 */
export const POLICY_CONTACTS_URL = '/api/admin/policy-contacts';
/** 사이트 설정에서 그 구역의 id. 처리방침 화면의 "설정에서 입력" 링크가 이 자리로 간다 */
export const POLICY_CONTACTS_SECTION_ID = 'kasl-policy-contacts';
/** 초안 작성 도우미. 답은 사이트에 한 벌만 두고 모든 문서가 함께 쓴다 */
export const POLICY_QUESTIONS_URL = '/api/admin/policy-questions';
export const POLICY_QUESTIONS_PATH = `${POLICY_DOCUMENTS_PATH}/questions`;
/** 이용약관의 도우미. 종류가 하나뿐이라 주소에 종류를 적지 않는다 */
export const TERMS_QUESTIONS_PATH = `${TERMS_DOCUMENTS_PATH}/questions`;
/** 내부 관리계획의 도우미. 이것도 종류가 하나뿐이다 */
export const INTERNAL_PLAN_QUESTIONS_PATH = `${INTERNAL_PLAN_DOCUMENTS_PATH}/questions`;
export const policyQuestionsUrl = (kind: PolicyKind) =>
  `${POLICY_QUESTIONS_URL}?kind=${encodeURIComponent(kind)}`;
/** 답으로 그 종류의 초안을 만들기 전에 채워야 하는 질문과 설정 */
export const policyMissingUrl = (kind: PolicyKind) =>
  `${POLICY_QUESTIONS_URL}/missing?kind=${encodeURIComponent(kind)}`;
/** 도우미 화면. 초안의 편집기에서 열면 그 번호를 붙여 답을 그 초안에 넣고, 번호가 없으면 답을 저장하거나 첫 초안을 만든다. `question`을 주면 그 질문의 단계를 열고 그 칸으로 간다 */
export const policyQuestionsPath = (kind: PolicyKind, draft?: number, question?: string) => {
  const own =
    kind === 'TERMS'
      ? TERMS_QUESTIONS_PATH
      : kind === 'INTERNAL_PLAN'
        ? INTERNAL_PLAN_QUESTIONS_PATH
        : null;
  const query = [
    ...(own === null ? [`kind=${encodeURIComponent(kind)}`] : []),
    ...(draft === undefined ? [] : [`draft=${draft}`]),
    ...(question === undefined ? [] : [`question=${question}`]),
  ].join('&');
  return `${own ?? POLICY_QUESTIONS_PATH}${query === '' ? '' : `?${query}`}`;
};
export const policySectionsUrl = (id: number) => `${POLICY_DOCUMENTS_URL}/${id}/sections`;
export const policyRenameUrl = (id: number) => `${POLICY_DOCUMENTS_URL}/${id}/processor-rename`;

/* ---------- 사이트 설정과 AI 크롤러 ---------- */

export const SETTINGS_URL = '/api/admin/settings';
export const SETTINGS_PATH = '/site-settings';
/** 코어의 기본 설정 묶음 id (`SettingGroup`) */
export const SETTING_GROUPS = {
  basic: 'basic',
  privacy: 'privacy',
  search: 'search',
  security: 'security',
  review: 'review',
  ai: 'ai',
  other: 'other',
} as const;

/** 사이트 설정 화면의 한 탭으로 바로 가는 주소 (예: `/site-settings?tab=ai`) */
export function settingsTabPath(group: string): string {
  return tabPath(SETTINGS_PATH, group);
}
/** 사이트 설정 "개인정보 처리방침" 탭. 처리방침에 적는 정보와 열람 요구에 답변할 때 넣는 안내 문구가 있다 */
export const PRIVACY_SETTINGS_PATH = settingsTabPath(SETTING_GROUPS.privacy);
/** 사이트 이름을 정하는 사이트 설정의 탭 */
export const SITE_NAME_PATH = settingsTabPath(SETTING_GROUPS.basic);
/** 사이트 설정의 "개인정보 처리방침에 적는 정보" 구역 */
export const POLICY_CONTACTS_PATH = `${PRIVACY_SETTINGS_PATH}#${POLICY_CONTACTS_SECTION_ID}`;
/** 사이트 설정의 "개인정보 열람 요구에 답변할 때 넣는 안내 문구" 구역의 id(제목의 id다) */
export const ACCESS_NOTICE_SECTION_ID = 'kasl-retention-access-response';
export const ACCESS_NOTICE_PATH = `${PRIVACY_SETTINGS_PATH}#${ACCESS_NOTICE_SECTION_ID}`;
export const AI_CRAWLERS_STATUS_URL = `${SETTINGS_URL}/ai-crawlers/status`;
/** AI 크롤러 설정의 키. 이 키의 값이 바뀌면 앞단(CDN·WAF) 반영 대기 상태가 생긴다(kasl.seo.ai-crawlers-edge-sync를 끈 사이트는 생기지 않는다) */
export const AI_CRAWLERS_KEY = 'kasl.seo.ai-crawlers';
/**
 * 값이 월-일(`MM-dd`) 목록인 키. 사이트 설정 화면이 글 상자 대신 날짜를 고르는 칸으로 그린다.
 * 서버가 목록 항목의 형식을 알려 주지 않아 키로 가른다
 */
export const MONTH_DAY_LIST_KEYS: ReadonlySet<string> = new Set(['kasl.account-review.dates']);
/** 전용 화면에서만 바꾸는 키를 범용 API로 바꾸려 할 때의 `code` (409) */
export const SETTING_READ_ONLY = 'setting-read-only';

/* ---------- 버전 정보와 오픈소스 고지 ---------- */

export const SYSTEM_INFO_URL = '/api/admin/system/info';
export const SYSTEM_NOTICES_URL = '/api/admin/system/notices';
export const SYSTEM_NOTICE_DATA_URL = '/api/admin/system/notices/data';
/** 화면 고지 원문 파일(공개 주소, Vite 플러그인이 쓴다) */
export const BROWSER_NOTICES_FILE_URL = '/assets/licenses.txt';
export const SYSTEM_INFO_PATH = '/system-info';
export const SYSTEM_NOTICES_PATH = `${SYSTEM_INFO_PATH}/notices`;

/* ---------- 옛 주소 리다이렉트 ---------- */

export const REDIRECTS_URL = '/api/admin/redirects';
export const REDIRECTS_PATH = '/redirects';
/** 서버의 메뉴 키 (`Redirects.MENU`) */
export const REDIRECT_MENU = 'redirect';

export function redirectsUrl(q: string, page: number, size: number): string {
  return listUrl(REDIRECTS_URL, { page, size, q });
}

/* ---------- 시스템 점검 예정 안내 ---------- */

export const MAINTENANCE_SCHEDULE_URL = '/api/admin/maintenance-schedule';
export const MAINTENANCE_NOTICE_PATH = '/maintenance-notice';

/* ---------- 운영 주체의 법적 성격 ---------- */

export const LEGAL_PROFILE_URL = '/api/admin/legal-profile';
/** 다른 화면(신고 처리, 댓글 설정, 유출 통지, 처리방침)이 안내 문구를 고르는 판단. 모든 관리자가 읽는다 */
export const LEGAL_NOTICES_URL = `${LEGAL_PROFILE_URL}/notices`;
export const LEGAL_PROFILE_PATH = '/legal-profile';

/* ---------- 웹 접근성 인증마크 ---------- */

export const ACCESSIBILITY_MARK_URL = '/api/admin/accessibility-mark';
export const ACCESSIBILITY_MARK_PATH = '/accessibility-mark';

/* ---------- 사업자 정보(물건이나 유료 서비스를 파는 사이트) ---------- */

export const BUSINESS_INFO_URL = '/api/admin/business-info';
export const BUSINESS_INFO_PATH = '/business-info';
/** 최고관리자 전용 기능의 키. 파는 사이트의 서버만 준다 */
export const FEATURE_BUSINESS_INFO = 'business-info';

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 사이트 운영 쪽 관리자 API: 처리방침·내부 관리계획(최고관리자, 시행·예약 취소·삭제는 재인증. 시행 중인 내부 관리계획의
 * 읽기만 모든 관리자),
 * 사이트 설정(이 관리자가 바꿀 수 있는 키만 온다), AI 크롤러(최고관리자), 옛 주소 리다이렉트(메뉴 `redirect`),
 * 시스템 점검 예정 안내·웹 접근성 인증마크(최고관리자, 재인증 없음).
 */
export function createSiteApi(client: ApiClient) {
  return {
    policies: (kind: PolicyKind, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<PolicyDocumentSummary>>(
        policyListUrl(kind, page, size),
        withSignal(signal),
      ),
    policy: (id: number, signal?: AbortSignal) =>
      client.get<PolicyDocumentDetail>(policyDocumentUrl(id), withSignal(signal)),
    /** 직전 버전과 이 버전의 출력본. 비교표는 화면이 만든다 */
    policyComparison: (id: number, signal?: AbortSignal) =>
      client.get<PolicyComparison>(policyComparisonUrl(id), withSignal(signal)),
    /** 새 초안. 진행 중인 버전(초안이나 시행 예정)이 있으면 409 */
    createPolicy: (request: PolicyDraftRequest) =>
      client.post<PolicyDocumentDetail>(POLICY_DOCUMENTS_URL, request),
    updatePolicy: (id: number, request: PolicyUpdateRequest) =>
      client.put<PolicyDocumentDetail>(policyDocumentUrl(id), request),
    /** 시행한다(재인증). 시행일이 오늘이면 바로 시행 중, 뒤면 시행 예정이 된다 */
    policyEnforcement: (id: number, signal?: AbortSignal) =>
      client.get<PolicyEnforcementView>(policyEnforcementUrl(id), withSignal(signal)),
    enforcePolicy: (id: number, request: PolicyEnforceRequest) =>
      client.post<PolicyDocumentDetail>(`${policyDocumentUrl(id)}/enforce`, request),
    /** 시행 예정을 취소해 초안으로 되돌린다(재인증) */
    cancelPolicySchedule: (id: number) =>
      client.post<PolicyDocumentDetail>(`${policyDocumentUrl(id)}/cancel-schedule`),
    /** 초안을 지운다(재인증) */
    deletePolicy: (id: number) => client.delete<undefined>(policyDocumentUrl(id)),
    /** 만들 수 있는 문서 종류(아동용 안내는 14세 미만 가입을 켠 사이트만)와 아동용 안내의 확인 상태 */
    policyKinds: (signal?: AbortSignal) =>
      client.get<PolicyKindsView>(POLICY_KINDS_URL, withSignal(signal)),
    /** 처리방침이 바뀐 뒤 아동용 안내가 맞는지 확인했다고 적는다. 확인할 것이 없으면 409 */
    confirmChildPrivacy: () => client.post<PolicyKindsView>(CHILD_PRIVACY_CHECK_URL),
    /** 처리방침에 적는 값 */
    policyContacts: (signal?: AbortSignal) =>
      client.get<PolicyContactsView>(POLICY_CONTACTS_URL, withSignal(signal)),
    /** 값을 바꾼다. 빈 칸은 지운다. 화면이 읽은 뒤 다른 사람이 먼저 바꿨으면 409 */
    updatePolicyContacts: (request: PolicyContactsUpdateRequest) =>
      client.put<PolicyContactsView>(POLICY_CONTACTS_URL, request),

    policyQuestions: (kind: PolicyKind, signal?: AbortSignal) =>
      client.get<PolicyQuestionsView>(policyQuestionsUrl(kind), withSignal(signal)),

    policyMissing: (kind: PolicyKind, signal?: AbortSignal) =>
      client.get<PolicyMissingItems>(policyMissingUrl(kind), withSignal(signal)),

    updatePolicyAnswers: (request: PolicyAnswersUpdateRequest) =>
      client.put<PolicyQuestionsView>(POLICY_QUESTIONS_URL, request),

    /** 저장하지 않고 보낸 답으로 미리보기를 만든다 */
    previewPolicyAnswers: (request: PolicyPreviewRequest, signal?: AbortSignal) =>
      client.post<PolicyPreviewView>(
        `${POLICY_QUESTIONS_URL}/preview`,
        request,
        withSignal(signal),
      ),

    policySections: (id: number, signal?: AbortSignal) =>
      client.get<PolicySectionsView>(policySectionsUrl(id), withSignal(signal)),

    regeneratePolicySection: (id: number, request: PolicySectionRequest) =>
      client.post<PolicyDocumentDetail>(`${policySectionsUrl(id)}/regenerate`, request),
    /** 현재 설정에는 필요 없는 항목(`RETIRED`)을 초안에서 지운다 */
    removePolicySection: (id: number, request: PolicySectionRequest) =>
      client.post<PolicyDocumentDetail>(`${policySectionsUrl(id)}/remove`, request),
    /** 초안의 본문 전체를 도우미의 답으로 만든 본문으로 바꾼다 */
    composePolicy: (id: number, request: PolicyComposeRequest) =>
      client.post<PolicyDocumentDetail>(`${policyDocumentUrl(id)}/compose`, request),
    /** "이름만 바꾼 새 버전" 도우미: 옛 처리자 이름을 지금 이름으로 바꾼 본문(저장하지 않는다) */
    policyRename: (id: number, signal?: AbortSignal) =>
      client.get<PolicyRenameView>(policyRenameUrl(id), withSignal(signal)),
    /** 시행 중인 내부 관리계획. 아직 시행한 버전이 없으면 `current`가 null */
    internalPlan: (signal?: AbortSignal) =>
      client.get<InternalPlanCurrent>(INTERNAL_PLAN_URL, withSignal(signal)),
    /** 시행 중인 내부 관리계획의 그 버전을 열었다고 적는다. 그 관리자의 대시보드 알림 "새 버전(버전 N)이 시행되었습니다"가 사라진다 */
    markInternalPlanRead: (version: number) =>
      client.post<undefined>(`${POLICY_DOCUMENTS_URL}/internal-plan/${version}/read`),

    settings: (signal?: AbortSignal) => client.get<SettingItem[]>(SETTINGS_URL, withSignal(signal)),
    updateSetting: (key: string, request: SettingUpdateRequest) =>
      client.put<SettingItem>(`${SETTINGS_URL}/${encodeURIComponent(key)}`, request),
    /** 기본값으로 되돌린다 */
    resetSetting: (key: string, request: SettingResetRequest) =>
      client.request<SettingItem>('DELETE', `${SETTINGS_URL}/${encodeURIComponent(key)}`, request),
    /** 묶음 폼의 키를 사유 하나로 함께 저장한다. 감사 기록은 키마다 남는다 */
    updateSettingForm: (form: string, request: SettingFormRequest) =>
      client.put<SettingItem[]>(`${SETTINGS_URL}/forms/${encodeURIComponent(form)}`, request),
    aiCrawlers: (signal?: AbortSignal) =>
      client.get<AiCrawlerStatus>(AI_CRAWLERS_STATUS_URL, withSignal(signal)),
    /** [반영 완료]: 운영자가 앞단 설정을 맞췄음을 확인한다 */
    confirmAiCrawlers: () => client.post<AiCrawlerStatus>(`${SETTINGS_URL}/ai-crawlers/confirm`),

    /** KASL 버전과 릴리스 정보(최고관리자) */
    systemInfo: (signal?: AbortSignal) =>
      client.get<SystemInfo>(SYSTEM_INFO_URL, withSignal(signal)),
    /** 서버 오픈소스 고지 원문 파일(평문, 내려받기용, 최고관리자) */
    systemNotices: (signal?: AbortSignal) =>
      client.download(SYSTEM_NOTICES_URL, withSignal(signal)),
    /** 오픈소스 고지의 구조(서버와 화면, 최고관리자) */
    systemNoticeData: (signal?: AbortSignal) =>
      client.get<NoticeData>(SYSTEM_NOTICE_DATA_URL, withSignal(signal)),

    redirects: (q: string, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<RedirectRule>>(redirectsUrl(q, page, size), withSignal(signal)),
    addRedirect: (request: RedirectRequest) => client.post<RedirectRule>(REDIRECTS_URL, request),
    removeRedirect: (id: number) => client.delete<undefined>(`${REDIRECTS_URL}/${id}`),

    maintenanceSchedule: (signal?: AbortSignal) =>
      client.get<MaintenanceScheduleState>(MAINTENANCE_SCHEDULE_URL, withSignal(signal)),
    saveMaintenanceSchedule: (request: MaintenanceScheduleRequest) =>
      client.put<MaintenanceSchedule>(MAINTENANCE_SCHEDULE_URL, request),
    deleteMaintenanceSchedule: () => client.delete<undefined>(MAINTENANCE_SCHEDULE_URL),

    legalProfile: (signal?: AbortSignal) =>
      client.get<LegalProfileView>(LEGAL_PROFILE_URL, withSignal(signal)),
    legalNotices: (signal?: AbortSignal) =>
      client.get<LegalNotices>(LEGAL_NOTICES_URL, withSignal(signal)),
    accessibilityMark: (signal?: AbortSignal) =>
      client.get<AccessibilityMarkState>(ACCESSIBILITY_MARK_URL, withSignal(signal)),
    saveAccessibilityMark: (request: AccessibilityMarkRequest) =>
      client.put<AccessibilityMark>(ACCESSIBILITY_MARK_URL, request),
    businessInfo: (signal?: AbortSignal) =>
      client.get<BusinessInfoView>(BUSINESS_INFO_URL, withSignal(signal)),
    saveBusinessInfo: (request: BusinessInfoUpdateRequest) =>
      client.put<BusinessInfoView>(BUSINESS_INFO_URL, request),
    deleteAccessibilityMark: () => client.delete<undefined>(ACCESSIBILITY_MARK_URL),
  };
}

export type SiteApi = ReturnType<typeof createSiteApi>;

export function useSiteApi(): SiteApi {
  const { client } = useAuth();
  return useMemo(() => createSiteApi(client), [client]);
}
