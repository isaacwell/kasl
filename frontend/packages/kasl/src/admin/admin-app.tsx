import { kaslAdminI18n } from './messages/index.ts';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import type { ComponentType, ReactNode } from 'react';
import { applyAdminSiteName, useAdminSiteName } from './admin-theme.ts';
import { createRoot } from 'react-dom/client';
import { Outlet, type RouteObject, createBrowserRouter } from 'react-router';
import { RouterProvider } from 'react-router/dom';
import type { ApiClient } from '../api/client.ts';
import { isClientError } from '../api/errors.ts';
import { servedSiteName } from '../site/public-app.tsx';
import type { LocalizedText } from '../i18n/dictionary.ts';
import { guardFileDrops } from '../routing/file-drop-guard.ts';
import { RouterShell } from '../routing/RouterShell.tsx';
import { withRouteErrors } from '../routing/RouteError.tsx';
import type { AdminRoute, KaslHandle } from '../routing/routes.ts';
import { ACCESS_RULES_PATH, FEATURE_SECURITY } from './access/access-api.ts';
import { AccessRulesPage } from './access/AccessRulesPage.tsx';
import { RETENTION_HOLD_NEW_PATH, RETENTION_HOLDS_PATH } from './retention/retention-api.ts';
import {
  FEATURE_INTRUSION_INCIDENTS,
  INTRUSION_INCIDENT_NEW_PATH,
  INTRUSION_INCIDENTS_PATH,
} from './intrusion/intrusion-api.ts';
import {
  IntrusionIncidentDetailPage,
  IntrusionIncidentListPage,
  IntrusionIncidentNewPage,
} from './intrusion/IntrusionIncidentPages.tsx';
import { FEATURE_PRIVACY_INCIDENTS, PRIVACY_INCIDENTS_PATH } from './privacy/incidents-api.ts';
import { IncidentNoticeDraftPage } from './privacy/IncidentNoticeDraftPage.tsx';
import {
  FormIncidentNoticePage,
  PrivacyIncidentDetailPage,
  PrivacyIncidentListPage,
  PrivacyIncidentNewPage,
} from './privacy/PrivacyIncidentPages.tsx';
import {
  FEATURE_PRIVACY_PROVISIONS,
  PRIVACY_PROVISIONS_PATH,
  PROVISION_RECIPIENTS_PATH,
} from './privacy/provisions-api.ts';
import {
  ProvisionRecipientDetailPage,
  ProvisionRecipientEditPage,
  ProvisionRecipientListPage,
  ProvisionRecipientNewPage,
} from './privacy/ProvisionRecipientPages.tsx';
import {
  PrivacyProvisionDetailPage,
  PrivacyProvisionEditPage,
  PrivacyProvisionListPage,
  PrivacyProvisionNewPage,
} from './privacy/PrivacyProvisionPages.tsx';
import { PRIVACY_REQUESTS_MENU, PRIVACY_REQUESTS_PATH } from './privacy/requests-api.ts';
import { EXPOSURE_MENU, EXPOSURE_PATH } from './exposure/exposure-api.ts';
import { ExposurePage } from './exposure/ExposurePage.tsx';
import { ExposureWarning } from './exposure/ExposureWarning.tsx';
import {
  PrivacyRequestDetailPage,
  PrivacyRequestEditPage,
  PrivacyRequestListPage,
  PrivacyRequestNewPage,
} from './privacy/PrivacyRequestPages.tsx';
import { RetentionHoldDetailPage } from './retention/RetentionHoldDetail.tsx';
import { RetentionHoldNewPage } from './retention/RetentionHoldNewPage.tsx';
import { RetentionProvisionNewPage } from './retention/RetentionProvisionNewPage.tsx';
import { RetentionHoldsPage } from './retention/RetentionHoldsPage.tsx';
import type { AdminNavItem } from './AdminLayout.tsx';
import {
  AUDIT_EXPLANATIONS_PATH,
  AUDIT_LOGS_PATH,
  AUDIT_SEALS_PATH,
  FEATURE_AUDIT_LOG,
} from './audit/audit-api.ts';
import { AuditExplanationsPage } from './audit/AuditExplanationsPage.tsx';
import { AuditLogPage } from './audit/AuditLogPage.tsx';
import { AuditSealsPage } from './audit/AuditSealsPage.tsx';
import { AccountPage } from './auth/AccountPage.tsx';
import { ALL_MENUS_PATH, AllMenusPage } from './AllMenusPage.tsx';
import { AdminShell } from './auth/AdminShell.tsx';
import {
  ACCOUNT_PATH,
  AuthProvider,
  DEVICE_PATH,
  LOGIN_PATH,
  RECOVERY_PATH,
  SETUP_PATH,
  VERIFY_EMAIL_PATH,
} from './auth/AuthProvider.tsx';
import { captureLinkToken } from './auth/link-token.ts';
import { LoginPage, MEMBER_ADMIN_MENU } from './auth/LoginPage.tsx';
import {
  AdminNotFoundPage,
  AuthLayout,
  RequireAuth,
  RequireMenu,
  SellingOnly,
} from './auth/pages.tsx';
import { RecoveryPage, VerifyEmailPage } from './auth/RecoveryPage.tsx';
import { DevicePage, SetupPage } from './auth/SetupPage.tsx';
import { FORMS_PATH, FORM_MENU_PREFIX } from './forms/forms-api.ts';
import { FormListPage } from './forms/FormListPage.tsx';
import { FormSubmissionDetailPage } from './forms/FormSubmissionDetailPage.tsx';
import { FormSubmissionsPage } from './forms/FormSubmissionsPage.tsx';
import { AccountCreatePage } from './manage/AccountCreatePage.tsx';
import { AccountDetailPage } from './manage/AccountDetailPage.tsx';
import { ACCOUNTS_PATH, AccountListPage } from './manage/AccountListPage.tsx';
import { DefaultDashboard } from './manage/reminders.tsx';
import {
  type AdminExtensions,
  AdminExtensionsProvider,
  type TranslationType,
} from './extensions.tsx';
import {
  POPUP_ZONE_MENU,
  POPUP_ZONE_NEW_PATH,
  POPUP_ZONE_PATH,
} from './popupzone/popup-zone-api.ts';
import { PopupZoneEditPage } from './popupzone/PopupZoneEditPage.tsx';
import { PopupZoneListPage } from './popupzone/PopupZoneListPage.tsx';
import { AccessReviewPage } from './review/AccessReviewPage.tsx';
import { AccountReviewPage } from './review/AccountReviewPage.tsx';
import { DormantAccountsPage } from './review/DormantAccountsPage.tsx';
import { HolidaysPage } from './review/HolidaysPage.tsx';
import { ImageDescriptionRequestsPage } from './review/ImageDescriptionRequestsPage.tsx';
import { WorkHoursNewPage } from './review/WorkHoursNewPage.tsx';
import { WorkHoursPage } from './review/WorkHoursPage.tsx';
import { PlanReviewDetailPage } from './review/PlanReviewDetailPage.tsx';
import { PlanReviewFormPage } from './review/PlanReviewFormPage.tsx';
import { PlanReviewPage } from './review/PlanReviewPage.tsx';
import { UsageNoticePage } from './privacy/UsageNoticePage.tsx';
import { PrivacyTrainingNewPage } from './review/PrivacyTrainingNewPage.tsx';
import { PrivacyTrainingPage } from './review/PrivacyTrainingPage.tsx';
import {
  ACCESS_REVIEW_PATH,
  ACCOUNT_REVIEW_PATH,
  DORMANT_ACCOUNTS_PATH,
  FEATURE_REVIEWS,
  HOLIDAYS_PATH,
  IMAGE_DESCRIPTIONS_PATH,
  WORK_HOURS_NEW_PATH,
  WORK_HOURS_PATH,
  PLAN_REVIEW_FORM_PATH,
  PLAN_REVIEW_PATH,
  USAGE_NOTICES_PATH,
  FEATURE_USAGE_NOTICES,
  PRIVACY_TRAINING_NEW_PATH,
  PRIVACY_TRAINING_PATH,
  REVIEWS_PATH,
  REVIEW_RECORDS_PATH,
} from './review/review-api.ts';
import { ReviewHomePage } from './review/ReviewHomePage.tsx';
import { ReviewRecordsPage } from './review/ReviewRecordsPage.tsx';
import { RoleEditPage } from './manage/RoleEditPage.tsx';
import { ROLES_PATH, RoleListPage } from './manage/RoleListPage.tsx';
import { InternalPlanDocumentsPage } from './site/InternalPlanDocumentsPage.tsx';
import { InternalPlanPage } from './site/InternalPlanPage.tsx';
import { SystemInfoPage } from './site/SystemInfoPage.tsx';
import { SystemNoticesPage } from './site/SystemNoticesPage.tsx';
import { AccessibilityMarkPage } from './site/AccessibilityMarkPage.tsx';
import { FEATURE_TRADE_RECORDS, TRADE_RECORDS_PATH } from './sales/trade-records-api.ts';
import { TradeRecordsPage } from './sales/TradeRecordsPage.tsx';
import { BusinessInfoPage } from './site/BusinessInfoPage.tsx';
import { MaintenanceSchedulePage } from './site/MaintenanceSchedulePage.tsx';
import { LegalProfilePage } from './site/LegalProfilePage.tsx';
import { PolicyComparisonPage } from './site/PolicyComparisonPage.tsx';
import { PolicyDetailPage } from './site/PolicyDetailPage.tsx';
import { PolicyDocumentsPage } from './site/PolicyDocumentsPage.tsx';
import { TermsDocumentsPage } from './site/TermsDocumentsPage.tsx';
import { PolicyEnforcePage } from './site/PolicyEnforcePage.tsx';
import { PolicyQuestionsPage } from './site/PolicyQuestionsPage.tsx';
import { PolicySectionsPage } from './site/PolicySectionsPage.tsx';
import { RedirectsPage } from './site/RedirectsPage.tsx';
import {
  INTERNAL_PLAN_DOCUMENTS_PATH,
  INTERNAL_PLAN_PATH,
  INTERNAL_PLAN_QUESTIONS_PATH,
  LEGAL_PROFILE_PATH,
  ACCESSIBILITY_MARK_PATH,
  BUSINESS_INFO_PATH,
  FEATURE_BUSINESS_INFO,
  MAINTENANCE_NOTICE_PATH,
  SYSTEM_INFO_PATH,
  SYSTEM_NOTICES_PATH,
  POLICY_DOCUMENTS_PATH,
  POLICY_QUESTIONS_PATH,
  REPORTS_ADMIN_MENU,
  TERMS_DOCUMENTS_PATH,
  TERMS_QUESTIONS_PATH,
  REDIRECTS_PATH,
  REDIRECT_MENU,
  SETTINGS_PATH,
} from './site/site-api.ts';
import { SiteSettingsPage } from './site/SiteSettingsPage.tsx';
import { TRANSLATION_NEW_PATH } from './translation/translation-api.ts';
import { TranslationCreatePage } from './translation/TranslationCreatePage.tsx';
import { TRASH_PATH } from './trash/trash-api.ts';
import { TrashPage } from './trash/TrashPage.tsx';

/** 서버가 관리자 화면 응답에 넣어 주는 관리자 주소의 메타 이름 */
export const ADMIN_BASE_META = 'kasl-admin-base';

/** 토큰이 든 링크가 가리키는 경로 */
const LINK_PATHS: readonly string[] = [SETUP_PATH, DEVICE_PATH, VERIFY_EMAIL_PATH, RECOVERY_PATH];

/** 최고관리자 전용 기능의 키 (`SuperAdminFeature`) */
const FEATURE_ACCOUNTS = 'accounts';
const FEATURE_ROLES = 'roles';

/** 관리자 화면은 한국어만 제공한다 */
const ADMIN_LOCALE = 'ko';

export interface AdminAppOptions {
  /** 각 기능의 `admin/index.ts`가 내보낸 메뉴 항목 */
  nav: readonly AdminNavItem[];
  /** 각 기능의 `admin/index.ts`가 내보낸 관리자 라우트 */
  routes: readonly AdminRoute[];
  /** 대시보드 화면. 없으면 제목과 내 계정 안내만 있는 기본 대시보드 */
  dashboard?: ComponentType;
  /** 제목 뒤에 붙는 이름. 서버가 HTML에 적은 사이트 이름이 있으면 그것이 우선이고, 둘 다 없으면 "관리자"다 */
  siteName?: LocalizedText;
  /** API 클라이언트. 기본은 공용 클라이언트(`api`)이고 테스트에서 바꿔 끼운다 */
  client?: ApiClient;
  /**
   * 사이트의 언어(`siteConfig.i18n.locales`, 첫 번째가 기본 언어). 코어의 콘텐츠 화면(팝업존)이
   * 새 글의 언어를 고르는 칸에 쓴다. 주지 않으면 한국어 하나다.
   */
  locales?: readonly string[];
  /**
   * 선택 모듈이 코어 화면에 끼우는 부품(`createAiAdmin().extensions`). 주지 않으면 그 자리는 비어 있고,
   * 그 모듈의 코드와 API 호출이 관리자 화면에 없다.
   */
  extensions?: AdminExtensions;
  /**
   * "번역 만들기"를 지원하는 콘텐츠 종류(`createBoardAdmin().translations`, 사이트 기능의 것).
   * 번역 현황의 링크와 번역 글을 만든 뒤 옮겨 갈 편집 화면의 주소를 여기서 안다.
   */
  translations?: readonly TranslationType[];
}

export interface AdminApp {
  routes: RouteObject[];
  /**
   * 브라우저에서 관리자 화면을 시작한다. 기본 자리는 `#root`.
   * 돌려준 함수는 화면을 내리고 라우터와 조회 캐시를 정리한다(테스트가 테스트마다 내린다. 내리지 않으면 남은 렌더가 jsdom을 내린 뒤에 돈다)
   */
  mount: (root?: HTMLElement) => () => void;
}

/**
 * 서버가 넣어 준 관리자 주소를 읽는다.
 * 관리자 주소는 빌드 값이 아니라 서버 실행 설정이라 어떤 빌드 파일에도 없다.
 */
export function readAdminBase(root: Document = document): string {
  const base = root.querySelector<HTMLMetaElement>(`meta[name="${ADMIN_BASE_META}"]`)?.content;
  if (base === undefined || !base.startsWith('/')) {
    throw new Error(
      `<meta name="${ADMIN_BASE_META}">가 없습니다. 관리자 화면은 서버가 내려 준 HTML에서만 열립니다.`,
    );
  }
  return base;
}

/** 창 제목의 사이트 이름도 머리글과 같이 사이트 설정에서 저장한 이름을 따른다 */
function AdminRouterShell({
  siteName,
  children,
}: {
  siteName: LocalizedText;
  children: ReactNode;
}) {
  return <RouterShell siteName={useAdminSiteName(siteName)}>{children}</RouterShell>;
}

/**
 * 관리자 화면 앱을 만든다. 사이트의 관리자 진입 파일이 기능마다 한 줄씩 등록해 부른다:
 * `createAdminApp({ nav, routes, dashboard }).mount()`.
 *
 * 코어가 넣는 화면: 로그인(`/login`), 링크로 설정(`/setup`), 기기 추가(`/device`), 복구(`/recovery`),
 * 이메일 확인(`/verify-email`), 내 계정(`/account`), 전체 메뉴(`/all-menus`), 휴지통(`/trash`), 팝업존(`/popup-zone`, 메뉴 `popup-zone`),
 * 폼 접수(`/forms`, 메뉴 `form-<이름>`), 계정 관리(`/accounts`)와 역할 관리(`/roles`), 감사 로그(`/audit-logs`),
 * 점검(`/reviews`), IP 접근 제어(`/access-rules`), 정보주체 요구(`/privacy-requests`, 메뉴 `privacy-requests`),
 * 개인정보 노출 점검(`/exposure`, 메뉴 `exposure`),
 * 유출 사고(`/privacy-incidents`), 침해사고 기록(`/intrusion-incidents`), 제공 기록·대장(`/privacy-provisions`), 이용·제공 내역 통지(`/privacy/usage-notices`), 처리방침과 아동용 안내(`/policy-documents`),
 * 내부 관리계획(`/internal-plan-documents`),
 * 이용약관(`/terms-documents`, 회원이나 신고 모듈의 관리자 화면을 등록한 앱만),
 * 법적 보류(`/retention-holds`), 시스템 점검 예정 안내(`/maintenance-notice`), 웹 접근성 인증마크(`/accessibility-mark`), 파는 사이트의 사업자 정보(`/business-info`)와 분리 보관한 거래 기록(`/trade-records`, 이상 최고관리자 전용),
 * 시행 중인 내부 관리계획 읽기(`/internal-plan`, 모든 관리자. 메뉴는 최고관리자가 아닌 관리자에게만 있다),
 * 사이트 설정(`/site-settings`, 메뉴는 최고관리자에게만 보이고 화면은 바꿀 수 있는 키가 있는 누구나),
 * 옛 주소 리다이렉트(`/redirects`, 메뉴 `redirect`), 번역 만들기(`/translations/:type/:id/new`, 권한은 서버가 그 종류의 메뉴로 본다),
 * 대시보드, 없는 주소.
 * 로그인하지 않았으면 로그인 화면으로 보내고, 사이트의 메뉴와 라우트는 서버가 준 메뉴·권한(`me`)에 따라 그린다:
 * 메뉴 항목과 라우트에 서버의 메뉴 키(`menu`)를 적으면 조회 권한이 없는 사람에게는 메뉴가 보이지 않고
 * 주소로 들어와도 "접근 권한 없음"이 나온다.
 */
export function createAdminApp(options: AdminAppOptions): AdminApp {
  const { client, dashboard: Dashboard = DefaultDashboard } = options;
  const locales = options.locales ?? [ADMIN_LOCALE];
  // 회원 모듈의 화면이 등록되었으면 로그인 화면이 "회원용 패스키를 고르셨다면"을 안내한다
  const memberModule = options.routes.some((route) => route.menu === MEMBER_ADMIN_MENU);
  // 회원이 없어도 방문자의 게시물을 신고받는 사이트는 조치의 내용과 절차를 약관에 밝힌다 (정보통신망법 제44조의2 ⑤)
  const termsModule =
    memberModule || options.routes.some((route) => route.menu === REPORTS_ADMIN_MENU);
  // 서버가 관리자 화면의 HTML에 적은 사이트 이름(설정 저장소의 값)이 있으면 그것을 쓴다. 비었거나 서버가 채우지 않은
  // HTML(개발 서버)이면 앱을 만들 때 받은 이름, 그것도 없으면 "관리자"다
  // 앱을 새로 만들면 서버가 HTML에 적은 이름부터 다시 시작한다
  applyAdminSiteName(null);
  const served = typeof document === 'undefined' ? null : servedSiteName();
  const siteName =
    served !== null && served !== ''
      ? served
      : (options.siteName ?? kaslAdminI18n.text('kasl.admin.name'));
  const handleOf = (title: KaslHandle['title']): KaslHandle => ({
    locale: ADMIN_LOCALE,
    prefix: '',
    title,
  });
  const core = (path: string, page: RouteObject['element'], title: KaslHandle['title']) => ({
    path: path.replace(/^\//, ''),
    element: page,
    handle: handleOf(title),
  });
  /** 최고관리자 전용 코어 화면. 기능을 쓸 수 없는 사람에게는 "접근 권한 없음"을 그린다 */
  const exclusive = (
    path: string,
    feature: string,
    page: RouteObject['element'],
    title: KaslHandle['title'],
  ) => core(path, <RequireMenu feature={feature}>{page}</RequireMenu>, title);
  /** 메뉴 권한이 있는 코어 화면. 그 메뉴의 조회 권한이 없는 사람에게는 "접근 권한 없음"을 그린다 */
  const menu = (
    path: string,
    key: string,
    page: RouteObject['element'],
    title: KaslHandle['title'],
  ) => core(path, <RequireMenu menu={key}>{page}</RequireMenu>, title);

  /** 최고관리자만 쓰는 코어 화면(서버의 전용 기능 목록에 키가 없는 것) */
  const superOnly = (path: string, page: RouteObject['element'], title: KaslHandle['title']) =>
    core(path, <RequireMenu superAdmin>{page}</RequireMenu>, title);

  /** 이용약관의 화면. 회원도 신고 모듈도 없으면 물건이나 유료 서비스를 파는 사이트에만 있다 */
  const terms = (path: string, page: RouteObject['element'], title: KaslHandle['title']) =>
    superOnly(path, termsModule ? page : <SellingOnly>{page}</SellingOnly>, title);

  // 코어의 메뉴 항목과 들어갈 묶음. 이름은 서버의 메뉴 등록·최고관리자 전용 기능 목록을 따르고(`resolveNav`),
  // 메뉴 키가 있는 항목의 묶음은 서버의 메뉴 등록(`AdminMenuGroup`)이 정한다(권한 표와 같은 값).
  // 묶음 안의 순서는 코어 메뉴 → 사이트 메뉴 → 최고관리자 전용 기능 → 최고관리자 화면(아래 선언 순서) → 키가 없는 화면이다.
  // 사이트가 같은 주소의 항목을 넘겼으면 코어의 것을 쓴다
  const coreNav: AdminNavItem[] = [
    // 메뉴 키가 있는 코어 화면. 서버가 준 메뉴(조회 권한)에 있을 때만 보인다
    {
      to: POPUP_ZONE_PATH,
      label: kaslAdminI18n.text('kasl.popupZone.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.popupZone'),
      menu: POPUP_ZONE_MENU,
    },
    {
      to: REDIRECTS_PATH,
      label: kaslAdminI18n.text('kasl.redirects.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.redirects'),
      menu: REDIRECT_MENU,
    },
    // 정보주체 요구 기록: 메뉴 권한. 민원 담당도 접수한다
    {
      to: PRIVACY_REQUESTS_PATH,
      label: kaslAdminI18n.text('kasl.privacyRequests.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.privacyRequests'),
      menu: PRIVACY_REQUESTS_MENU,
    },
    // 개인정보 노출 점검: 메뉴 권한
    {
      to: EXPOSURE_PATH,
      label: kaslAdminI18n.text('kasl.exposure.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.exposure'),
      menu: EXPOSURE_MENU,
    },
    // 폼마다 메뉴가 하나씩 생긴다(`form-<이름>`). 그 가운데 하나라도 볼 수 있으면 화면 하나로 잇는다
    {
      to: FORMS_PATH,
      label: kaslAdminI18n.text('kasl.forms.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.forms'),
      menuPrefix: FORM_MENU_PREFIX,
    },
    // 최고관리자 전용 기능(서버의 목록에 있을 때만 보인다)
    {
      to: ACCOUNTS_PATH,
      label: kaslAdminI18n.text('kasl.accounts.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.accounts'),
      feature: FEATURE_ACCOUNTS,
      group: 'security',
    },
    {
      to: ROLES_PATH,
      label: kaslAdminI18n.text('kasl.roles.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.roles'),
      feature: FEATURE_ROLES,
      group: 'security',
    },
    {
      to: AUDIT_LOGS_PATH,
      label: kaslAdminI18n.text('kasl.audit.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.audit'),
      feature: FEATURE_AUDIT_LOG,
      group: 'security',
    },
    {
      to: REVIEWS_PATH,
      label: kaslAdminI18n.text('kasl.review.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.review'),
      feature: FEATURE_REVIEWS,
      group: 'security',
    },
    // 유출 사고, 제공 기록·대장: 최고관리자 전용 기능, 재인증
    {
      to: PRIVACY_INCIDENTS_PATH,
      label: kaslAdminI18n.text('kasl.privacyIncidents.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.privacyIncidents'),
      feature: FEATURE_PRIVACY_INCIDENTS,
      group: 'privacy',
    },
    // 침해사고: 개인정보에 영향이 없는 공격도 기록한다. 유출 사고와 이어서 쓰므로 그 옆에 둔다
    {
      to: INTRUSION_INCIDENTS_PATH,
      label: kaslAdminI18n.text('kasl.intrusionIncidents.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.intrusionIncidents'),
      feature: FEATURE_INTRUSION_INCIDENTS,
      group: 'privacy',
    },
    {
      to: PRIVACY_PROVISIONS_PATH,
      label: kaslAdminI18n.text('kasl.privacyProvisions.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.privacyProvisions'),
      feature: FEATURE_PRIVACY_PROVISIONS,
      group: 'privacy',
    },
    // 탈퇴한 구매자의 거래 기록: 물건이나 유료 서비스를 파는 사이트에만 있다
    {
      to: TRADE_RECORDS_PATH,
      label: kaslAdminI18n.text('kasl.tradeRecords.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.tradeRecords'),
      feature: FEATURE_TRADE_RECORDS,
      group: 'privacy',
    },
    {
      to: USAGE_NOTICES_PATH,
      label: kaslAdminI18n.text('kasl.review.usageNotice.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.usageNotices'),
      feature: FEATURE_USAGE_NOTICES,
      group: 'privacy',
    },
    {
      to: ACCESS_RULES_PATH,
      label: kaslAdminI18n.text('kasl.access.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.access'),
      feature: FEATURE_SECURITY,
      group: 'security',
    },
    // 이름을 화면이 정하는 최고관리자 화면. 서버의 전용 기능 목록에도 키가 있지만
    // 메뉴는 그 목록과 관계없이 최고관리자에게 보인다
    {
      to: POLICY_DOCUMENTS_PATH,
      label: kaslAdminI18n.text('kasl.policy.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.policy'),
      superAdmin: true,
      group: 'privacy',
    },
    // 작성하고 시행하는 화면. 메뉴 "내부 관리계획"은 누구에게나 하나만 보인다: 다른 관리자의 메뉴는 시행 중인 버전을 읽는 화면을
    // 연다(아래 `openCoreNav`). 최고관리자가 그 읽기 화면에 있을 때는 이 메뉴가 지금 위치다
    {
      to: INTERNAL_PLAN_DOCUMENTS_PATH,
      label: kaslAdminI18n.text('kasl.internalPlanDocuments.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.internalPlanDocuments'),
      currentPaths: [INTERNAL_PLAN_PATH],
      superAdmin: true,
      group: 'privacy',
    },
    {
      to: TERMS_DOCUMENTS_PATH,
      label: kaslAdminI18n.text('kasl.terms.title'),
      description: kaslAdminI18n.text(
        memberModule
          ? 'kasl.admin.menuHint.terms'
          : termsModule
            ? 'kasl.admin.menuHint.terms.guest'
            : 'kasl.admin.menuHint.terms.buyers',
      ),
      // 회원도 신고 모듈도 없으면 물건이나 유료 서비스를 파는 사이트에만 약관이 있다(서버의 기능 목록이 안다)
      ...(termsModule ? { superAdmin: true } : { feature: FEATURE_BUSINESS_INFO, ownLabel: true }),
      group: 'privacy',
    },
    // 자동 삭제 보류: 최고관리자 전용, 조회까지 재인증
    {
      to: RETENTION_HOLDS_PATH,
      label: kaslAdminI18n.text('kasl.retention.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.retention'),
      superAdmin: true,
      group: 'privacy',
    },
    // 설정 묶음의 최고관리자 화면: 자주 쓰는 사이트 설정이 먼저, 드물게 바꾸는 것(법적 성격, 인증마크, 버전 정보)이 뒤다
    {
      to: SETTINGS_PATH,
      label: kaslAdminI18n.text('kasl.settings.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.settings'),
      superAdmin: true,
      group: 'settings',
    },
    // 사업자 정보: 물건이나 유료 서비스를 파는 사이트에만 있다(서버의 기능 목록에 있을 때만 보인다)
    {
      to: BUSINESS_INFO_PATH,
      label: kaslAdminI18n.text('kasl.businessInfo.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.businessInfo'),
      feature: FEATURE_BUSINESS_INFO,
      group: 'settings',
    },
    // 시스템 점검 예정 안내: 최고관리자 전용, 재인증 없음(옛 주소 리다이렉트처럼 되돌릴 수 있는 설정)
    {
      to: MAINTENANCE_NOTICE_PATH,
      label: kaslAdminI18n.text('kasl.maintenanceSchedule.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.maintenanceSchedule'),
      superAdmin: true,
      group: 'settings',
    },
    // 운영 주체의 법적 성격: 최고관리자 전용, 바꿀 때 재인증과 사유
    {
      to: LEGAL_PROFILE_PATH,
      label: kaslAdminI18n.text('kasl.legal.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.legal'),
      superAdmin: true,
      group: 'settings',
    },
    // 웹 접근성 인증마크: 최고관리자 전용, 재인증 없음(공개 화면의 표시 하나를 바꾸는 되돌릴 수 있는 설정)
    {
      to: ACCESSIBILITY_MARK_PATH,
      label: kaslAdminI18n.text('kasl.accessibilityMark.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.accessibilityMark'),
      superAdmin: true,
      group: 'settings',
    },
    // 버전 정보와 오픈소스 고지: KASL 버전과 릴리스 정보만. 전체 오픈소스 목록은 서버에서 본다
    {
      to: SYSTEM_INFO_PATH,
      label: kaslAdminI18n.text('kasl.systemInfo.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.systemInfo'),
      superAdmin: true,
      group: 'settings',
    },
  ];
  // 메뉴 키가 없는 코어 화면. 로그인한 누구에게나 보인다.
  // 휴지통은 서버가 삭제 권한이 있는 종류만 주므로, 그런 종류가 없으면 메뉴에도 두지 않는다(`resolveNav`).
  // 시행 중인 내부 관리계획은 모든 관리자가 읽는다(안전성 확보조치 기준 안내서: 모든 임직원에게 알린다). 최고관리자에게는
  // 같은 이름의 관리 화면 메뉴가 있으므로 이 항목을 두지 않는다(`resolveNav`). 주소는 최고관리자도 열 수 있다
  const openCoreNav: AdminNavItem[] = [
    {
      to: TRASH_PATH,
      label: kaslAdminI18n.text('kasl.trash.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.trash'),
      group: 'content',
    },
    {
      to: INTERNAL_PLAN_PATH,
      label: kaslAdminI18n.text('kasl.internalPlan.title'),
      description: kaslAdminI18n.text('kasl.admin.menuHint.internalPlan'),
      group: 'privacy',
    },
  ];
  const own = [...coreNav, ...openCoreNav];
  const nav = [
    ...coreNav,
    ...options.nav.filter((item) => !own.some((core) => core.to === item.to)),
  ];

  const shellRoutes: RouteObject[] = [
    {
      element: (
        <AdminRouterShell siteName={siteName}>
          <AuthProvider {...(client === undefined ? {} : { client })}>
            <AdminExtensionsProvider
              extensions={options.extensions}
              translationTypes={options.translations}
            >
              <Outlet />
              {/* 글을 저장할 때의 개인정보 노출 경고: 어느 편집 화면의 저장이든 받는다 */}
              <ExposureWarning />
            </AdminExtensionsProvider>
          </AuthProvider>
        </AdminRouterShell>
      ),
      children: [
        {
          path: '/',
          element: <AuthLayout siteName={siteName} />,
          children: [
            core(
              LOGIN_PATH,
              <LoginPage memberPasskeys={memberModule} />,
              kaslAdminI18n.text('kasl.login.title'),
            ),
            core(SETUP_PATH, <SetupPage />, kaslAdminI18n.text('kasl.setup.title')),
            core(DEVICE_PATH, <DevicePage />, kaslAdminI18n.text('kasl.account.device.title')),
            core(RECOVERY_PATH, <RecoveryPage />, kaslAdminI18n.text('kasl.recovery.title')),
            core(
              VERIFY_EMAIL_PATH,
              <VerifyEmailPage />,
              kaslAdminI18n.text('kasl.verifyEmail.title'),
            ),
          ],
        },
        {
          path: '/',
          element: (
            <RequireAuth>
              <AdminShell nav={nav} coreNav={openCoreNav} siteName={siteName} />
            </RequireAuth>
          ),
          // 로그인 여부를 확인하는 동안에도 제목이 있어야 한다
          handle: handleOf(siteName),
          children: [
            {
              index: true,
              element: <Dashboard />,
              handle: handleOf(kaslAdminI18n.text('kasl.admin.dashboard.title')),
            },
            core(ACCOUNT_PATH, <AccountPage />, kaslAdminI18n.text('kasl.account.title')),
            // 전체 메뉴 (WCAG 2.4.5): 로그인한 누구나. 목록은 그 사람에게 보이는 메뉴 그대로다
            core(ALL_MENUS_PATH, <AllMenusPage />, kaslAdminI18n.text('kasl.admin.allMenus.title')),
            core(TRASH_PATH, <TrashPage />, kaslAdminI18n.text('kasl.trash.title')),
            // 받은 소명 요청: 요청받은 관리자 본인이 역할과 관계없이 연다
            core(
              AUDIT_EXPLANATIONS_PATH,
              <AuditExplanationsPage />,
              kaslAdminI18n.text('kasl.auditCheck.explanations.title'),
            ),
            core(
              IMAGE_DESCRIPTIONS_PATH,
              <ImageDescriptionRequestsPage />,
              kaslAdminI18n.text('kasl.imageRequests.title'),
            ),
            core(
              INTERNAL_PLAN_PATH,
              <InternalPlanPage />,
              kaslAdminI18n.text('kasl.internalPlan.title'),
            ),
            // 번역 만들기: 어느 종류의 글이든 이 화면 하나로 만든다. 권한(그 종류 메뉴의 `CREATE`)은 서버가 본다
            core(
              TRANSLATION_NEW_PATH,
              <TranslationCreatePage />,
              kaslAdminI18n.text('kasl.translation.new.title'),
            ),
            menu(
              POPUP_ZONE_PATH,
              POPUP_ZONE_MENU,
              <PopupZoneListPage />,
              kaslAdminI18n.text('kasl.popupZone.title'),
            ),
            menu(
              POPUP_ZONE_NEW_PATH,
              POPUP_ZONE_MENU,
              <PopupZoneEditPage locales={locales} />,
              kaslAdminI18n.text('kasl.popupZone.new'),
            ),
            menu(
              `${POPUP_ZONE_PATH}/:id`,
              POPUP_ZONE_MENU,
              <PopupZoneEditPage locales={locales} />,
              kaslAdminI18n.text('kasl.popupZone.edit'),
            ),
            // 폼의 조회 권한은 폼마다 다르다. 목록은 서버가 걸러 주고, 접수 화면은 서버의 403을 "접근 권한 없음"으로 그린다
            core(
              FORMS_PATH,
              <RequireMenu menuPrefix={FORM_MENU_PREFIX}>
                <FormListPage />
              </RequireMenu>,
              kaslAdminI18n.text('kasl.forms.title'),
            ),
            core(
              `${FORMS_PATH}/:key`,
              <RequireMenu menuPrefix={FORM_MENU_PREFIX}>
                <FormSubmissionsPage />
              </RequireMenu>,
              kaslAdminI18n.text('kasl.forms.submissions.caption'),
            ),
            core(
              `${FORMS_PATH}/:key/:id`,
              <RequireMenu menuPrefix={FORM_MENU_PREFIX}>
                <FormSubmissionDetailPage />
              </RequireMenu>,
              kaslAdminI18n.text('kasl.forms.submission.title'),
            ),
            exclusive(
              AUDIT_LOGS_PATH,
              FEATURE_AUDIT_LOG,
              <AuditLogPage />,
              kaslAdminI18n.text('kasl.audit.title'),
            ),
            exclusive(
              AUDIT_SEALS_PATH,
              FEATURE_AUDIT_LOG,
              <AuditSealsPage />,
              kaslAdminI18n.text('kasl.audit.seals.title'),
            ),
            exclusive(
              REVIEWS_PATH,
              FEATURE_REVIEWS,
              <ReviewHomePage />,
              kaslAdminI18n.text('kasl.review.title'),
            ),
            exclusive(
              ACCESS_REVIEW_PATH,
              FEATURE_REVIEWS,
              <AccessReviewPage />,
              kaslAdminI18n.text('kasl.review.access.title'),
            ),
            exclusive(
              HOLIDAYS_PATH,
              FEATURE_REVIEWS,
              <HolidaysPage />,
              kaslAdminI18n.text('kasl.holidays.title'),
            ),
            exclusive(
              WORK_HOURS_PATH,
              FEATURE_REVIEWS,
              <WorkHoursPage />,
              kaslAdminI18n.text('kasl.workHours.title'),
            ),
            exclusive(
              WORK_HOURS_NEW_PATH,
              FEATURE_REVIEWS,
              <WorkHoursNewPage />,
              kaslAdminI18n.text('kasl.workHours.form.title'),
            ),
            exclusive(
              ACCOUNT_REVIEW_PATH,
              FEATURE_REVIEWS,
              <AccountReviewPage />,
              kaslAdminI18n.text('kasl.review.accounts.title'),
            ),
            exclusive(
              DORMANT_ACCOUNTS_PATH,
              FEATURE_REVIEWS,
              <DormantAccountsPage />,
              kaslAdminI18n.text('kasl.review.dormant.title'),
            ),
            exclusive(
              PLAN_REVIEW_PATH,
              FEATURE_REVIEWS,
              <PlanReviewPage />,
              kaslAdminI18n.text('kasl.review.plan.title'),
            ),
            exclusive(
              PLAN_REVIEW_FORM_PATH,
              FEATURE_REVIEWS,
              <PlanReviewFormPage />,
              kaslAdminI18n.text('kasl.review.plan.form.title'),
            ),
            exclusive(
              `${PLAN_REVIEW_PATH}/:id`,
              FEATURE_REVIEWS,
              <PlanReviewDetailPage />,
              kaslAdminI18n.text('kasl.review.plan.detail.pageTitle'),
            ),
            exclusive(
              PRIVACY_TRAINING_PATH,
              FEATURE_REVIEWS,
              <PrivacyTrainingPage />,
              kaslAdminI18n.text('kasl.review.training.title'),
            ),
            exclusive(
              PRIVACY_TRAINING_NEW_PATH,
              FEATURE_REVIEWS,
              <PrivacyTrainingNewPage />,
              kaslAdminI18n.text('kasl.review.training.add'),
            ),
            exclusive(
              REVIEW_RECORDS_PATH,
              FEATURE_REVIEWS,
              <ReviewRecordsPage />,
              kaslAdminI18n.text('kasl.review.records.title'),
            ),
            menu(
              PRIVACY_REQUESTS_PATH,
              PRIVACY_REQUESTS_MENU,
              <PrivacyRequestListPage />,
              kaslAdminI18n.text('kasl.privacyRequests.title'),
            ),
            menu(
              `${PRIVACY_REQUESTS_PATH}/new`,
              PRIVACY_REQUESTS_MENU,
              <PrivacyRequestNewPage />,
              kaslAdminI18n.text('kasl.privacyRequests.new'),
            ),
            menu(
              `${PRIVACY_REQUESTS_PATH}/:id`,
              PRIVACY_REQUESTS_MENU,
              <PrivacyRequestDetailPage />,
              kaslAdminI18n.text('kasl.privacyRequests.detail.title'),
            ),
            menu(
              `${PRIVACY_REQUESTS_PATH}/:id/edit`,
              PRIVACY_REQUESTS_MENU,
              <PrivacyRequestEditPage />,
              kaslAdminI18n.text('kasl.privacyRequests.edit.action'),
            ),
            menu(
              EXPOSURE_PATH,
              EXPOSURE_MENU,
              <ExposurePage />,
              kaslAdminI18n.text('kasl.exposure.title'),
            ),
            exclusive(
              PRIVACY_INCIDENTS_PATH,
              FEATURE_PRIVACY_INCIDENTS,
              <PrivacyIncidentListPage />,
              kaslAdminI18n.text('kasl.privacyIncidents.title'),
            ),
            exclusive(
              `${PRIVACY_INCIDENTS_PATH}/new`,
              FEATURE_PRIVACY_INCIDENTS,
              <PrivacyIncidentNewPage />,
              kaslAdminI18n.text('kasl.privacyIncidents.new'),
            ),
            exclusive(
              `${PRIVACY_INCIDENTS_PATH}/:id`,
              FEATURE_PRIVACY_INCIDENTS,
              <PrivacyIncidentDetailPage />,
              kaslAdminI18n.text('kasl.privacyIncidents.detail.title'),
            ),
            exclusive(
              `${PRIVACY_INCIDENTS_PATH}/:id/notice-draft`,
              FEATURE_PRIVACY_INCIDENTS,
              <IncidentNoticeDraftPage />,
              kaslAdminI18n.text('kasl.privacyIncidents.draft.page.title'),
            ),
            exclusive(
              `${PRIVACY_INCIDENTS_PATH}/:id/form-notices`,
              FEATURE_PRIVACY_INCIDENTS,
              <FormIncidentNoticePage />,
              kaslAdminI18n.text('kasl.privacyIncidents.formNotice.title'),
            ),
            exclusive(
              INTRUSION_INCIDENTS_PATH,
              FEATURE_INTRUSION_INCIDENTS,
              <IntrusionIncidentListPage />,
              kaslAdminI18n.text('kasl.intrusionIncidents.title'),
            ),
            exclusive(
              INTRUSION_INCIDENT_NEW_PATH,
              FEATURE_INTRUSION_INCIDENTS,
              <IntrusionIncidentNewPage />,
              kaslAdminI18n.text('kasl.intrusionIncidents.new'),
            ),
            exclusive(
              `${INTRUSION_INCIDENTS_PATH}/:id`,
              FEATURE_INTRUSION_INCIDENTS,
              <IntrusionIncidentDetailPage />,
              kaslAdminI18n.text('kasl.intrusionIncidents.detail.title'),
            ),
            exclusive(
              PRIVACY_PROVISIONS_PATH,
              FEATURE_PRIVACY_PROVISIONS,
              <PrivacyProvisionListPage />,
              kaslAdminI18n.text('kasl.privacyProvisions.title'),
            ),
            exclusive(
              `${PRIVACY_PROVISIONS_PATH}/new`,
              FEATURE_PRIVACY_PROVISIONS,
              <PrivacyProvisionNewPage />,
              kaslAdminI18n.text('kasl.privacyProvisions.new'),
            ),
            exclusive(
              `${PRIVACY_PROVISIONS_PATH}/:id`,
              FEATURE_PRIVACY_PROVISIONS,
              <PrivacyProvisionDetailPage />,
              kaslAdminI18n.text('kasl.privacyProvisions.detail.title'),
            ),
            exclusive(
              `${PRIVACY_PROVISIONS_PATH}/:id/edit`,
              FEATURE_PRIVACY_PROVISIONS,
              <PrivacyProvisionEditPage />,
              kaslAdminI18n.text('kasl.privacyProvisions.edit.document'),
            ),
            exclusive(
              USAGE_NOTICES_PATH,
              FEATURE_USAGE_NOTICES,
              <UsageNoticePage />,
              kaslAdminI18n.text('kasl.review.usageNotice.title'),
            ),
            exclusive(
              PROVISION_RECIPIENTS_PATH,
              FEATURE_PRIVACY_PROVISIONS,
              <ProvisionRecipientListPage />,
              kaslAdminI18n.text('kasl.provisionRecipients.title'),
            ),
            exclusive(
              `${PROVISION_RECIPIENTS_PATH}/new`,
              FEATURE_PRIVACY_PROVISIONS,
              <ProvisionRecipientNewPage />,
              kaslAdminI18n.text('kasl.provisionRecipients.new'),
            ),
            exclusive(
              `${PROVISION_RECIPIENTS_PATH}/:id`,
              FEATURE_PRIVACY_PROVISIONS,
              <ProvisionRecipientDetailPage />,
              kaslAdminI18n.text('kasl.provisionRecipients.detail.title'),
            ),
            exclusive(
              `${PROVISION_RECIPIENTS_PATH}/:id/edit`,
              FEATURE_PRIVACY_PROVISIONS,
              <ProvisionRecipientEditPage />,
              kaslAdminI18n.text('kasl.provisionRecipients.edit.document'),
            ),
            exclusive(
              ACCESS_RULES_PATH,
              FEATURE_SECURITY,
              <AccessRulesPage />,
              kaslAdminI18n.text('kasl.access.title'),
            ),
            superOnly(
              POLICY_DOCUMENTS_PATH,
              <PolicyDocumentsPage />,
              kaslAdminI18n.text('kasl.policy.title'),
            ),
            superOnly(
              POLICY_QUESTIONS_PATH,
              <PolicyQuestionsPage />,
              kaslAdminI18n.text('kasl.policy.title'),
            ),
            superOnly(
              `${POLICY_DOCUMENTS_PATH}/:id`,
              <PolicyDetailPage />,
              kaslAdminI18n.text('kasl.policy.title'),
            ),
            superOnly(
              `${POLICY_DOCUMENTS_PATH}/:id/enforce`,
              <PolicyEnforcePage />,
              kaslAdminI18n.text('kasl.policy.title'),
            ),
            superOnly(
              `${POLICY_DOCUMENTS_PATH}/:id/sections`,
              <PolicySectionsPage />,
              kaslAdminI18n.text('kasl.policy.sections.title'),
            ),
            superOnly(
              `${POLICY_DOCUMENTS_PATH}/:id/comparison`,
              <PolicyComparisonPage />,
              kaslAdminI18n.text('kasl.policy.compare.pageTitle'),
            ),
            superOnly(
              INTERNAL_PLAN_DOCUMENTS_PATH,
              <InternalPlanDocumentsPage />,
              kaslAdminI18n.text('kasl.internalPlanDocuments.title'),
            ),
            superOnly(
              INTERNAL_PLAN_QUESTIONS_PATH,
              // 처리방침의 도우미와 같은 컴포넌트라, 두 화면을 오갈 때 앞의 답과 단계가 남지 않게 따로 둔다
              <PolicyQuestionsPage key="internal-plan" kind="INTERNAL_PLAN" />,
              kaslAdminI18n.text('kasl.internalPlanDocuments.title'),
            ),
            superOnly(
              `${INTERNAL_PLAN_DOCUMENTS_PATH}/:id`,
              <PolicyDetailPage />,
              kaslAdminI18n.text('kasl.internalPlanDocuments.title'),
            ),
            superOnly(
              `${INTERNAL_PLAN_DOCUMENTS_PATH}/:id/enforce`,
              <PolicyEnforcePage />,
              kaslAdminI18n.text('kasl.internalPlanDocuments.title'),
            ),
            superOnly(
              `${INTERNAL_PLAN_DOCUMENTS_PATH}/:id/sections`,
              <PolicySectionsPage />,
              kaslAdminI18n.text('kasl.policy.sections.title'),
            ),
            superOnly(
              `${INTERNAL_PLAN_DOCUMENTS_PATH}/:id/comparison`,
              <PolicyComparisonPage kind="INTERNAL_PLAN" />,
              kaslAdminI18n.text('kasl.policy.compare.pageTitle'),
            ),
            terms(
              TERMS_DOCUMENTS_PATH,
              <TermsDocumentsPage />,
              kaslAdminI18n.text('kasl.terms.title'),
            ),
            terms(
              TERMS_QUESTIONS_PATH,
              // 처리방침의 도우미와 같은 컴포넌트라, 두 화면을 오갈 때 앞의 답과 단계가 남지 않게 따로 둔다
              <PolicyQuestionsPage key="terms" kind="TERMS" />,
              kaslAdminI18n.text('kasl.terms.title'),
            ),
            terms(
              `${TERMS_DOCUMENTS_PATH}/:id`,
              <PolicyDetailPage />,
              kaslAdminI18n.text('kasl.terms.title'),
            ),
            terms(
              `${TERMS_DOCUMENTS_PATH}/:id/enforce`,
              <PolicyEnforcePage />,
              kaslAdminI18n.text('kasl.terms.title'),
            ),
            terms(
              `${TERMS_DOCUMENTS_PATH}/:id/sections`,
              <PolicySectionsPage />,
              kaslAdminI18n.text('kasl.policy.sections.title'),
            ),
            terms(
              `${TERMS_DOCUMENTS_PATH}/:id/comparison`,
              <PolicyComparisonPage kind="TERMS" />,
              kaslAdminI18n.text('kasl.policy.compare.pageTitle'),
            ),
            superOnly(
              RETENTION_HOLDS_PATH,
              <RetentionHoldsPage />,
              kaslAdminI18n.text('kasl.retention.title'),
            ),
            superOnly(
              RETENTION_HOLD_NEW_PATH,
              <RetentionHoldNewPage />,
              kaslAdminI18n.text('kasl.retention.add.title'),
            ),
            superOnly(
              `${RETENTION_HOLDS_PATH}/:id`,
              <RetentionHoldDetailPage />,
              kaslAdminI18n.text('kasl.retention.detail.pageTitle'),
            ),
            superOnly(
              `${RETENTION_HOLDS_PATH}/:id/provisions/new`,
              <RetentionProvisionNewPage />,
              kaslAdminI18n.text('kasl.retention.provision.new'),
            ),
            superOnly(
              LEGAL_PROFILE_PATH,
              <LegalProfilePage />,
              kaslAdminI18n.text('kasl.legal.title'),
            ),
            superOnly(
              MAINTENANCE_NOTICE_PATH,
              <MaintenanceSchedulePage locales={locales} />,
              kaslAdminI18n.text('kasl.maintenanceSchedule.title'),
            ),
            exclusive(
              TRADE_RECORDS_PATH,
              FEATURE_TRADE_RECORDS,
              <TradeRecordsPage />,
              kaslAdminI18n.text('kasl.tradeRecords.title'),
            ),
            exclusive(
              BUSINESS_INFO_PATH,
              FEATURE_BUSINESS_INFO,
              <BusinessInfoPage />,
              kaslAdminI18n.text('kasl.businessInfo.title'),
            ),
            superOnly(
              ACCESSIBILITY_MARK_PATH,
              <AccessibilityMarkPage />,
              kaslAdminI18n.text('kasl.accessibilityMark.title'),
            ),
            superOnly(
              SYSTEM_INFO_PATH,
              <SystemInfoPage />,
              kaslAdminI18n.text('kasl.systemInfo.title'),
            ),
            superOnly(
              SYSTEM_NOTICES_PATH,
              <SystemNoticesPage />,
              kaslAdminI18n.text('kasl.systemInfo.notices'),
            ),
            // 설정 목록은 서버가 이 관리자가 바꿀 수 있는 키만 준다. 메뉴는 최고관리자에게만 보인다
            core(SETTINGS_PATH, <SiteSettingsPage />, kaslAdminI18n.text('kasl.settings.title')),
            menu(
              REDIRECTS_PATH,
              REDIRECT_MENU,
              <RedirectsPage />,
              kaslAdminI18n.text('kasl.redirects.title'),
            ),
            exclusive(
              ACCOUNTS_PATH,
              FEATURE_ACCOUNTS,
              <AccountListPage />,
              kaslAdminI18n.text('kasl.accounts.title'),
            ),
            exclusive(
              `${ACCOUNTS_PATH}/new`,
              FEATURE_ACCOUNTS,
              <AccountCreatePage />,
              kaslAdminI18n.text('kasl.accounts.create'),
            ),
            exclusive(
              `${ACCOUNTS_PATH}/:id`,
              FEATURE_ACCOUNTS,
              <AccountDetailPage />,
              kaslAdminI18n.text('kasl.accounts.detail.title'),
            ),
            exclusive(
              ROLES_PATH,
              FEATURE_ROLES,
              <RoleListPage />,
              kaslAdminI18n.text('kasl.roles.title'),
            ),
            exclusive(
              `${ROLES_PATH}/new`,
              FEATURE_ROLES,
              <RoleEditPage />,
              kaslAdminI18n.text('kasl.roles.create'),
            ),
            exclusive(
              `${ROLES_PATH}/:id`,
              FEATURE_ROLES,
              <RoleEditPage />,
              kaslAdminI18n.text('kasl.roles.edit.title'),
            ),
            ...options.routes.map((route): RouteObject => {
              const Page = route.page;
              return {
                path: route.path.replace(/^\//, ''),
                element: (
                  <RequireMenu
                    menu={route.menu}
                    feature={route.feature}
                    superAdmin={route.superAdmin}
                  >
                    <Page />
                  </RequireMenu>
                ),
                handle: handleOf(route.title),
              };
            }),
            {
              path: '*',
              element: <AdminNotFoundPage />,
              handle: handleOf(kaslAdminI18n.text('kasl.route.notFound')),
            },
          ],
        },
      ],
    },
  ];
  // 화면을 그리다 난 예외는 그 화면 자리에 한국어 안내로 보인다(머리글·메뉴는 남는다)
  const routes = withRouteErrors(shellRoutes, true);

  function mount(root: HTMLElement | null = document.getElementById('root')): () => void {
    if (root === null) throw new Error('#root가 없습니다');
    const basename = readAdminBase();
    // 링크의 토큰을 가장 먼저 주소에서 지운다(라우터가 주소를 읽기 전에). 토큰은 그 화면이 메모리에서 꺼내 쓴다
    const path = window.location.pathname.slice(basename.replace(/\/$/, '').length);
    if (LINK_PATHS.includes(path)) captureLinkToken();
    const router = createBrowserRouter(routes, { basename });
    const queryClient = new QueryClient({
      defaultOptions: {
        queries: {
          // 4xx는 다시 불러도 같다(권한 없음, 없는 자료). 연결 문제와 5xx만 한 번 더 시도한다
          retry: (count, error) => count < 1 && !isClientError(error),
        },
      },
    });
    const releaseDrops = guardFileDrops();
    const reactRoot = createRoot(root);
    reactRoot.render(
      <QueryClientProvider client={queryClient}>
        <RouterProvider router={router} />
      </QueryClientProvider>,
    );
    return () => {
      releaseDrops();
      reactRoot.unmount();
      router.dispose();
      queryClient.clear();
    };
  }

  return { routes, mount };
}
