import type { AdminNavItem } from '../../admin/AdminLayout.tsx';
import type { AdminExtensions } from '../../admin/extensions.tsx';
import type { AdminRoute } from '../../routing/routes.ts';
import { REPORT_AGENCY_PATH, REPORTS_MENU, REPORTS_PATH } from './api.ts';
import { AlertOnReceiptSection } from './AlertOnReceiptSection.tsx';
import { COPYRIGHT_AGENT_SETTING_KEYS, CopyrightAgentSection } from './CopyrightAgentSection.tsx';
import { LEGAL_REQUEST_NEW_PATH, LEGAL_REQUESTS_PATH } from './legal-api.ts';
import {
  LegalRequestCreatePage,
  LegalRequestDetailPage,
  LegalRequestListPage,
} from './LegalRequestPages.tsx';
import { reportsAdminI18n } from './messages/index.ts';
import { OBJECTION_SETTING_KEYS, ObjectionSettingsSection } from './ObjectionSettingsSection.tsx';
import { ReportDetailPage, ReportListPage } from './ReportPages.tsx';
import { ReportAgencyPage } from './ReportRegisterPage.tsx';

/**
 * `@isaacwell/kasl/moderation/admin`: 신고 처리 관리자 화면. 사이트의 관리자 진입 파일이 `createModerationAdmin()`이
 * 돌려준 메뉴와 라우트를 등록한다(`site.ts`에 `moderation()`을 넣으면 자동). 메뉴 `reports`는 서버가 신고를 받는 콘텐츠가 있는 사이트에만 낸다.
 * 화면: 신고 목록(`/reports`)·상세(`/reports/:id`)·기관 요청 등록(`/reports/agency`), 법에 근거한 기관 요청과 저작권 게시중단
 * (`/legal-requests`). 사이트 설정의 "저작권" 탭 맨 위에 저작권 수령인 구역을 놓는다.
 */
export interface ModerationAdminModule {
  nav: AdminNavItem[];
  routes: AdminRoute[];
  extensions: AdminExtensions;
}

/** 신고 모듈의 관리자 메뉴와 라우트를 만든다 */
export function createModerationAdmin(): ModerationAdminModule {
  return {
    nav: [
      {
        to: REPORTS_PATH,
        label: reportsAdminI18n.text('kasl.reports.title'),
        description: reportsAdminI18n.text('kasl.reports.menuHint'),
        menu: REPORTS_MENU,
      },
      {
        to: LEGAL_REQUESTS_PATH,
        label: reportsAdminI18n.text('kasl.legalRequests.title'),
        description: reportsAdminI18n.text('kasl.legalRequests.menuHint'),
        // 권한은 신고 처리 메뉴의 것이고 이름은 "기관 요청"이다(서버 메뉴 이름을 쓰면 "신고 처리"가 둘 보인다)
        menu: REPORTS_MENU,
        ownLabel: true,
      },
    ],
    routes: [
      {
        path: REPORTS_PATH,
        page: ReportListPage,
        title: reportsAdminI18n.text('kasl.reports.title'),
        menu: REPORTS_MENU,
      },
      {
        path: REPORT_AGENCY_PATH,
        page: ReportAgencyPage,
        title: reportsAdminI18n.text('kasl.reports.agency.title'),
        menu: REPORTS_MENU,
      },
      {
        path: `${REPORTS_PATH}/:id`,
        page: ReportDetailPage,
        title: reportsAdminI18n.text('kasl.reports.detail.title'),
        menu: REPORTS_MENU,
      },
      {
        path: LEGAL_REQUESTS_PATH,
        page: LegalRequestListPage,
        title: reportsAdminI18n.text('kasl.legalRequests.title'),
        menu: REPORTS_MENU,
      },
      {
        path: LEGAL_REQUEST_NEW_PATH,
        page: LegalRequestCreatePage,
        title: reportsAdminI18n.text('kasl.legalRequests.new.title'),
        menu: REPORTS_MENU,
      },
      {
        path: `${LEGAL_REQUESTS_PATH}/:id`,
        page: LegalRequestDetailPage,
        title: reportsAdminI18n.text('kasl.legalRequests.detail.title'),
        menu: REPORTS_MENU,
      },
    ],
    extensions: {
      settingsSections: [
        { group: 'report', keys: [], component: AlertOnReceiptSection, superAdminOnly: true },
        {
          group: 'report',
          keys: OBJECTION_SETTING_KEYS,
          component: ObjectionSettingsSection,
          superAdminOnly: true,
        },
        {
          group: 'copyright',
          keys: COPYRIGHT_AGENT_SETTING_KEYS,
          component: CopyrightAgentSection,
          superAdminOnly: true,
        },
      ],
    },
  };
}

export {
  type AdminReport,
  type ReportAction,
  type ReportHandleRequest,
  type ReportStatus,
  type ReportsAdminApi,
  REPORTS_MENU,
  REPORTS_PATH,
  REPORT_AGENCY_PATH,
  createReportsAdminApi,
  reportActions,
  reportPath,
  useReportsAdminApi,
} from './api.ts';
export { ReportDetailPage, ReportListPage } from './ReportPages.tsx';
export { ReportAgencyPage } from './ReportRegisterPage.tsx';
export {
  type LegalRequest,
  type LegalRequestsApi,
  LEGAL_REQUESTS_PATH,
  createLegalRequestsApi,
  legalRequestPath,
  useLegalRequestsApi,
} from './legal-api.ts';
export {
  LegalRequestCreatePage,
  LegalRequestDetailPage,
  LegalRequestListPage,
} from './LegalRequestPages.tsx';
export { reportsAdminI18n, useReportsAdminT } from './messages/index.ts';
export { COPYRIGHT_AGENT_SETTING_KEYS, CopyrightAgentSection } from './CopyrightAgentSection.tsx';
