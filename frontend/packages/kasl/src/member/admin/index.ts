/*
 * `@isaacwell/kasl/member/admin`: 회원 모듈(선택 모듈 `kasl-member`)의 관리자 화면: 회원 관리, 초대, 유출 사고의 회원 메일 통지.
 * 공개 화면은 `@isaacwell/kasl/member`에 있다: 공개 번들에 관리자 코드가 섞이지 않게 진입점을 나눈다.
 * 사이트의 관리자 진입 파일이 `createMemberAdmin()`이 돌려준 메뉴와 라우트를 한 줄씩 등록한다:
 *
 * ```ts
 * const member = createMemberAdmin({ locales: siteConfig.i18n.locales });
 * createAdminApp({ nav: [...member.nav, …], routes: [...member.routes, …] }).mount();
 * ```
 */
import { memberAdminI18n } from './messages/index.ts';
import { createElement } from 'react';
import type { AdminNavItem } from '../../admin/AdminLayout.tsx';
import type { AdminRoute } from '../../routing/routes.ts';
import {
  MEMBERS_MENU,
  MEMBERS_PATH,
  MEMBER_INCIDENT_NOTICE_PATH,
  MEMBER_INVITES_PATH,
  MEMBER_USAGE_NOTICE_ADMIN_PATH,
} from './api.ts';
import { MemberUsageNoticePage } from './MemberUsageNoticePage.tsx';
import { MemberIncidentNoticePage } from './MemberIncidentNoticePage.tsx';
import { MemberDetailPage } from './MemberDetailPage.tsx';
import { MemberInvitesPage } from './MemberInvitesPage.tsx';
import { MemberListPage } from './MemberListPage.tsx';

export interface MemberAdminOptions {
  /** 사이트의 언어(`siteConfig.i18n.locales`, 첫 번째가 기본 언어). 초대 메일의 언어를 고르는 칸에 쓴다. 기본은 한국어 하나 */
  locales?: readonly string[];
}

export interface MemberAdminModule {
  /** 관리자 메뉴 항목. 회원 관리의 이름·구역·순서는 서버의 메뉴 등록(`members`)을 따른다. 신고 처리는 신고 모듈(`moderation/admin`)의 화면이다 */
  nav: AdminNavItem[];
  routes: AdminRoute[];
}

/**
 * 회원 모듈의 관리자 메뉴와 라우트를 만든다.
 * 화면: 회원 목록(`/members`)·상세(`/members/:id`)·초대(`/members/invites`)는 메뉴 `members`,
 * 유출 사고의 회원 메일 통지(`/privacy-incidents/:id/member-notices`)는 최고관리자 전용이다. 메뉴 항목은 없고
 * 코어 유출 사고 상세의 "회원에게 메일" 링크로 온다. 개인정보 이용·제공 내역 통지의 회원 메일(`/privacy/usage-notices/member-mail`)도
 * 최고관리자 전용이고 코어의 통지 화면(`/privacy/usage-notices`)의 링크로 온다.
 */
export function createMemberAdmin(options: MemberAdminOptions = {}): MemberAdminModule {
  const locales = options.locales ?? ['ko'];
  const Invites = () => createElement(MemberInvitesPage, { locales });
  return {
    nav: [
      {
        to: MEMBERS_PATH,
        label: memberAdminI18n.text('kasl.members.title'),
        description: memberAdminI18n.text('kasl.members.menuHint'),
        menu: MEMBERS_MENU,
      },
    ],
    routes: [
      {
        path: MEMBERS_PATH,
        page: MemberListPage,
        title: memberAdminI18n.text('kasl.members.title'),
        menu: MEMBERS_MENU,
      },
      {
        path: MEMBER_INVITES_PATH,
        page: Invites,
        title: memberAdminI18n.text('kasl.members.invites.title'),
        menu: MEMBERS_MENU,
      },
      {
        path: `${MEMBERS_PATH}/:id`,
        page: MemberDetailPage,
        title: memberAdminI18n.text('kasl.members.detail.title'),
        menu: MEMBERS_MENU,
      },
      {
        path: MEMBER_INCIDENT_NOTICE_PATH,
        page: MemberIncidentNoticePage,
        title: memberAdminI18n.text('kasl.breach.title'),
        superAdmin: true,
      },
      {
        path: MEMBER_USAGE_NOTICE_ADMIN_PATH,
        page: MemberUsageNoticePage,
        title: memberAdminI18n.text('kasl.usageNotice.title'),
        superAdmin: true,
      },
    ],
  };
}

export {
  type MemberAdminApi,
  type MemberDetail,
  type MemberInvite,
  type MemberListQuery,
  type MemberNoticePreview,
  type MemberNoticeRequest,
  type MemberNoticeScope,
  type MemberNoticeTarget,
  type MemberStats,
  type MemberSummary,
  type MemberUsageNoticePreview,
  type MemberUsageNoticeRequest,
  MEMBERS_MENU,
  MEMBERS_PATH,
  MEMBER_INCIDENT_NOTICE_PATH,
  MEMBER_INVITES_PATH,
  MEMBER_USAGE_NOTICE_ADMIN_PATH,
  createMemberAdminApi,
  memberPath,
  periodAmount,
  useMemberAdminApi,
} from './api.ts';
export { MemberIncidentNoticePage } from './MemberIncidentNoticePage.tsx';
export { MemberUsageNoticePage } from './MemberUsageNoticePage.tsx';
export { MemberDetailPage } from './MemberDetailPage.tsx';
export { MemberInvitesPage } from './MemberInvitesPage.tsx';
export { MemberListPage } from './MemberListPage.tsx';
// 회원 관리자 화면의 문구 (코어 공개·관리자 사전 + 이 모듈의 공개·관리자 문구)
export { type MemberAdminMessageKey, memberAdminI18n, useMemberAdminT } from './messages/index.ts';
