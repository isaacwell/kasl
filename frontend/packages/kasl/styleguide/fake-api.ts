import { randomBytes } from 'node:crypto';
import type { IncomingMessage, ServerResponse } from 'node:http';
import type { Plugin } from 'vite';
import type {
  AdminAccount,
  AdminMe,
  AdminMenuView,
  AdminPasskey,
  AdminRole,
  AdminSession,
  LoginRecord,
  PermissionAction,
  RoleMenu,
} from '../src/api/types.ts';
import {
  type ContentState,
  type FakeContentPatch,
  type FakeForm,
  applyContentPatch,
  createContent,
  postTranslations,
  readMultipart,
  renderMemberBody,
  routeContent,
  routeFakeAsset,
  routePublicContent,
  saveMemberBody,
  LOCALES as CONTENT_LOCALES,
  VIDEO_PROVIDERS,
} from './fake-content.ts';
import {
  type AiHost,
  type AiState,
  type FakeAiPatch,
  aiAlerts,
  aiSettingsHost,
  applyAiPatch,
  createAi,
  routeAi,
  routePublicAi,
  routeTranslations,
} from './fake-ai.ts';
import {
  type FakeFeaturePatch,
  type FeatureState,
  POPUP_ZONE_MENU,
  applyFeaturePatch,
  createFeatures,
  formMenus,
  popupZoneTrash,
  routeFeatures,
  routePublicFeatures,
  ADMIN_THEME_STYLESHEET,
  fakeAdminThemeStylesheet,
} from './fake-features.ts';
import {
  type FakeReviewPatch,
  type ReviewHost,
  type ReviewState,
  applyReviewPatch,
  createReview,
  routeReview,
  FAKE_TYPE_NAMES,
} from './fake-review.ts';
import { type RetentionState, createRetention, routeRetention } from './fake-retention.ts';
import {
  type LegalRequestState,
  createLegalRequests,
  routeLegalRequests,
  routePublicLegal,
} from './fake-legal-requests.ts';
import { type PrivacyState, createPrivacy, routePrivacy } from './fake-privacy.ts';
import { routePublicPrivacyRequests } from './fake-privacy-requests.ts';
import { type DataSubjectHost, routeDataSubjects } from './fake-data-subjects.ts';
import {
  type ExposureState,
  checkWrite,
  createExposure,
  recordConfirmed,
  routeExposure,
} from './fake-exposure.ts';
import {
  type BoardState,
  type FakeBoardPatch,
  applyBoardPatch,
  boardTrash,
  boardTranslations,
  createBoard,
  routeBoard,
  routePublicBoard,
} from './fake-board.ts';
import {
  type FakeMemberPatch,
  MEMBER_COOKIE,
  type MemberState,
  applyMemberPatch,
  createMember,
  requireTermsAgreed,
  routeMember,
} from './fake-member.ts';
import { MEMBERS_MENU, REPORTS_MENU, memberAlerts, routeMemberAdmin } from './fake-member-admin.ts';
import {
  COMMENTS_MENU,
  COMMENT_SETTINGS_MENU,
  type CommentHost,
  type CommentState,
  type FakeCommentPatch,
  applyCommentPatch,
  createComments,
  routeComment,
  routeCommentAdmin,
} from './fake-comment.ts';
import { fakeSocialAuthorize } from './fake-member-more.ts';
import {
  type FakeSitePatch,
  type SiteState,
  addMovedRedirect,
  applySitePatch,
  processorNameOf,
  createSite,
  legalNotices,
  guestTermsPending,
  privacyPolicyPending,
  signupTerms,
  termsReconsentVersion,
  upcomingAdverseTerms,
  routePublicSite,
  routeSite,
  siteAlerts,
} from './fake-site.ts';
import {
  type FakeSalesPatch,
  type SalesState,
  applySalesPatch,
  createSalesState,
  routeSales,
} from './fake-sales.ts';
import {
  LAUNCH_COVERED_KINDS,
  type LaunchState,
  createLaunch,
  routeLaunch,
} from './fake-launch.ts';
import {
  Problem,
  type Reply,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';

/**
 * 개발용 가짜 관리자 API. 스타일 가이드의 개발 서버와 미리보기 서버(E2E의 개발 모드 번들)에 끼워 백엔드 없이 인증 화면을 보고 E2E를 돌린다.
 *
 * 응답의 모양(경로, 상태 코드, `code`, 쿠키 이름, CSRF 검사 순서)은 백엔드 컨트롤러
 * (`AdminAuthController`, `AdminSetupController`, `AdminDeviceController`, `AdminRecoveryController`,
 * `AdminMeController`, `AdminAccountController`, `AdminRoleController`, `CsrfTokenController`)에 맞췄다.
 * 패스키 서명은 검증하지 않는다(challenge와 종류, 등록된 키인지만 본다). 실제 검증은 백엔드 테스트의 몫이다.
 *
 * 브라우저마다(쿠키 `kasl-fake-world`) 따로 상태를 가진다. 처음 온 브라우저는 최고관리자로 로그인된 상태다.
 * E2E는 `POST /__fake/world`로 상황을 바꾼다(로그아웃 상태, 설정 링크, 세션 종료, 로그인 시각 등).
 * 다른 브라우저(새 기기)가 링크의 토큰을 들고 오면 그 링크를 만든 쪽의 상태로 잇는다. 로그인 여부는 세션 쿠키로 가른다.
 *
 * 파일·에디터·휴지통과 데모 사이트의 견본 API는 `fake-content.ts`에 있다(로그인과 CSRF 검사는 여기서 먼저 한다).
 * 플러그인 옵션 `site`로 사이트 구역의 메뉴를 고른다(`FakeAdminApiOptions`).
 *
 * 메일은 보내지 않고 쌓아 둔다. 테스트는 `GET /__fake/mails`로 꺼내 본다(제품의 API가 아니다).
 */

const WORLD_COOKIE = 'kasl-fake-world';
const SESSION_COOKIE = 'KASL-SESSION';
const RECOVERY_COOKIE = 'KASL-FAKE-RECOVERY';
const CSRF_COOKIE = 'XSRF-TOKEN';
const IDLE_SECONDS = 15 * 60;
const MAX_SECONDS = 8 * 60 * 60;
const REAUTH_SECONDS = 5 * 60;
const DEVICE_LINK_SECONDS = 10 * 60;
const RECOVERY_SESSION_SECONDS = 15 * 60;
/** 제한 세션을 연장할 수 있는 횟수와 시작부터의 최대 수명 */
const RECOVERY_MAX_EXTENSIONS = 10;
const RECOVERY_MAX_LIFETIME_SECONDS = RECOVERY_SESSION_SECONDS * (1 + RECOVERY_MAX_EXTENSIONS);
const RECOVERY_FAILURE_LIMIT = 5;
const DAY = 24 * 60 * 60 * 1000;
const SUPER_ADMIN_ROLE = 1;

interface FakePasskey {
  id: number;
  name: string;
  /** 브라우저가 만든 credential id(base64url). 미리 넣어 둔 견본은 null이라 로그인에 쓸 수 없다 */
  credentialId: string | null;
  createdAt: number;
  lastUsedAt: number | null;
  suspended: boolean;
  synced: boolean;
}

interface FakeLink {
  kind: 'INVITE' | 'RESET' | 'ADD_DEVICE' | 'EMAIL_VERIFY' | 'RECOVERY_CONFIRM';
  emailRequired: boolean;
  used: boolean;
  /** 링크의 계정. 1은 이 브라우저의 관리자 자신이다 */
  accountId: number;
  expiresAt?: number;
  /** 복구 확인 링크가 쓸 복구 코드의 자리 */
  codeIndex?: number;
}

/** 관리 화면에 보이는 다른 계정. 로그인은 하지 못한다(목록과 상세를 보이는 데만 쓴다) */
type ManagedAccount = Omit<AdminAccount, 'roleName' | 'superAdmin'>;

interface FakeRole {
  id: number;
  name: string;
  description: string | null;
  system: boolean;
  permissions: string[];
  orphanedPermissions: string[];
  version: number;
}

interface World {
  site: FakeSite;
  menus: RoleMenu[];
  /** "최고관리자만 씀"으로 표시한 메뉴의 키 */
  superAdminOnlyMenus: string[];
  /** 파일, 휴지통, 데모 견본의 상태 (`fake-content.ts`) */
  content: ContentState;
  /** 팝업존과 공개 폼의 상태 (`fake-features.ts`) */
  features: FeatureState;
  /** 감사 로그, 정기 점검, IP 접근 제어의 상태 (`fake-review.ts`) */
  review: ReviewState;
  /** 법적 보류의 상태 (`fake-retention.ts`) */
  retention: RetentionState;
  /** 정보주체 요구, 유출 사고, 제공 대장, 기록 보존 기간의 상태 (`fake-privacy.ts`) */
  privacy: PrivacyState;
  /** 개인정보 노출 점검의 상태 (`fake-exposure.ts`) */
  exposure: ExposureState;
  /** 처리방침·내부 관리계획, 사이트 설정, 옛 주소 연결의 상태 (`fake-site.ts`) */
  siteOps: SiteState;
  /** 파는 사이트의 사업자 정보 */
  sales: SalesState;
  /** 사이트 공개 준비의 미룬 단계와 내부 관리계획의 생략 기록 (`fake-launch.ts`) */
  launch: LaunchState;
  /** 기본 게시판(선택 모듈)의 상태 (`fake-board.ts`) */
  board: BoardState;
  /** 회원 모듈(선택 모듈)의 공개 API 상태 (`fake-member.ts`) */
  member: MemberState;
  /** 신고 모듈의 기관 요청 */
  legalRequests: LegalRequestState;
  /** 댓글 모듈(선택 모듈)의 상태 (`fake-comment.ts`) */
  comment: CommentState;
  /** AI 모듈(선택 모듈)의 상태와 각본 (`fake-ai.ts`). 처음에는 꺼져 있다 */
  ai: AiState;
  account: {
    displayName: string;
    username: string;
    email: string | null;
    emailVerified: boolean;
    pendingEmail: string | null;
    version: number;
    superAdmin: boolean;
    /** 최고관리자가 아닐 때의 권한 (`메뉴:동작`) */
    permissions: string[];
  };
  passkeys: FakePasskey[];
  nextPasskeyId: number;
  session: {
    id: string;
    loginAt: number;
    lastActivityAt: number;
    reauthAt: number | null;
    passkeyId: number | null;
  } | null;
  csrf: string | null;
  challenge: { value: string; purpose: 'login' | 'reauth' | 'setup' | 'add' } | null;
  links: Map<string, FakeLink>;
  otherSessions: number;
  /** 0보다 크면 로그인 시작이 429를 준다(남은 횟수) */
  loginRateLimited: number;
  others: ManagedAccount[];
  nextAccountId: number;
  roles: FakeRole[];
  nextRoleId: number;
  mails: FakeMail[];
  recoveryCodes: { code: string; used: boolean }[];
  codeGeneration: number;
  /** 복구 확인 링크로 시작한 제한 세션 */
  recovery: { id: string; startedAt: number; expiresAt: number; extensions: number } | null;
  recoveryFailures: number;
  /** 메일 장애 상태: 복구 요청이 503을 준다 */
  mailOutage: boolean;
  /** 초대·재설정 메일이 발송에 실패한다(계정에 "발송 실패"가 남는다) */
  inviteMailFails: boolean;
}

/** 가짜 서버가 보낸 것으로 치고 쌓아 둔 메일 (`GET /__fake/mails`, 오래된 것이 먼저) */
export interface FakeMail {
  to: string;
  subject: string;
  text: string;
}

/** E2E가 `POST /__fake/world`로 보내는 값. 준 것만 바꾼다 */
export interface FakeWorldPatch
  extends
    FakeContentPatch,
    FakeFeaturePatch,
    FakeReviewPatch,
    FakeSitePatch,
    FakeSalesPatch,
    FakeBoardPatch,
    FakeMemberPatch,
    FakeCommentPatch,
    FakeAiPatch {
  /** true면 처음 상태(로그인된 최고관리자)로 되돌린 뒤 나머지를 적용한다 */
  reset?: boolean;
  loggedIn?: boolean;
  /** 견본 패스키를 지운다(계정을 처음 설정하는 상황) */
  clearPasskeys?: boolean;
  /** 이미 등록된 것으로 둘 패스키(가상 인증기에 미리 넣은 키의 id). 첫 번째가 지금 세션의 패스키가 된다 */
  passkeys?: { credentialId: string; name: string; suspended?: boolean }[];
  /** 쓸 수 있는 설정 링크의 토큰 */
  links?: { token: string; emailRequired?: boolean }[];
  email?: string | null;
  emailVerified?: boolean;
  superAdmin?: boolean;
  permissions?: string[];
  /** 서버에서 세션을 끝낸다(강제 종료). 다음 요청이 401을 받는다 */
  endSession?: boolean;
  /** 로그인한 지 이만큼 지난 것으로 한다(최대 유지 시간 경고) */
  loginAgoSeconds?: number;
  /** 재인증한 것으로 한다 */
  reauthenticated?: boolean;
  loginRateLimited?: number;
  /** 남은 복구 코드의 수(나머지는 쓴 것으로 둔다) */
  recoveryCodesRemaining?: number;
  mailOutage?: boolean;
  inviteMailFails?: boolean;
  /** 복구 요청이 이미 이만큼 틀린 것으로 둔다(5번이면 429) */
  recoveryFailures?: number;
  /** 제한 세션을 끝낸다(15분이 지난 상황) */
  expireRecovery?: boolean;
  /** 계정을 이만큼 더 만든다(쪽 나눔을 보려고) */
  extraAccounts?: number;
  /** 다른 관리자가 그 계정을 먼저 고친 상황(버전이 올라간다) */
  touchAccount?: number;
}

/** 가짜 서버가 흉내 낼 사이트. 사이트 구역의 메뉴(와 견본 역할의 권한)가 달라진다 */
export type FakeSite = 'styleguide' | 'demo';

export interface FakeAdminApiOptions {
  /**
   * `styleguide`(기본): 스타일 가이드의 견본 메뉴(`notice`, `event`, `inquiry`).
   * `demo`: 데모 사이트의 메뉴(`example-post`, `example-ordered`, `example-page`).
   * 견본 API(`/api/admin/example-*`)와 휴지통·파일 API는 두 경우 모두 있다.
   */
  site?: FakeSite;
}

const CONTENT_ACTIONS: PermissionAction[] = ['VIEW', 'CREATE', 'UPDATE', 'DELETE'];

const siteMenu = (
  key: string,
  label: string,
  order: number,
  actions: PermissionAction[],
  overrides: Partial<RoleMenu> = {},
): RoleMenu => ({
  key,
  label,
  group: 'CONTENT',
  zone: 'SITE',
  order,
  personalData: false,
  actions,
  ...overrides,
});

/** 지금 내놓는 메뉴. AI를 켜지 않은 사이트에는 번역 용어집 메뉴가 없다(`withheldMenuKeys`) */
function shownMenus(world: World): RoleMenu[] {
  const ai = world.ai.mode === 'on' || world.ai.mode === 'paused';
  return ai ? world.menus : world.menus.filter((menu) => menu.key !== 'ai-glossary');
}

/** 등록된 메뉴와 메뉴가 쓰는 동작. 데모 사이트의 메뉴 이름은 그 사이트의 기능 문구 파일(`messages/site/<기능>.properties`)과 같다 */
function menusOf(site: FakeSite): RoleMenu[] {
  const popupZone: RoleMenu = {
    key: POPUP_ZONE_MENU,
    label: '팝업존',
    group: 'CONTENT',
    zone: 'CORE',
    order: 10,
    personalData: false,
    actions: CONTENT_ACTIONS,
  };
  // 옛 주소 연결 (`KaslSiteAutoConfiguration.redirectMenu`): 코어 구역, 설정 묶음
  const redirect: RoleMenu = {
    key: 'redirect',
    label: '옛 주소 연결',
    group: 'SETTINGS',
    zone: 'CORE',
    order: 800,
    personalData: false,
    actions: ['VIEW', 'CREATE', 'DELETE'],
  };
  // 정보주체 요구 (`KaslPrivacyAutoConfiguration.privacyRequestsMenu`): 코어 구역의 개인정보 묶음, 접수·처리는 CREATE·UPDATE
  const privacyRequests: RoleMenu = {
    key: 'privacy-requests',
    label: '정보주체 요구',
    group: 'PRIVACY',
    zone: 'CORE',
    order: 30,
    personalData: true,
    actions: ['VIEW', 'CREATE', 'UPDATE'],
  };
  // 개인정보 노출 점검 (`KaslExposureAutoConfiguration.exposureMenu`): 코어 구역의 개인정보 묶음, 개인정보 처리 메뉴
  const exposure: RoleMenu = {
    key: 'exposure',
    label: '개인정보 노출 점검',
    group: 'PRIVACY',
    zone: 'CORE',
    order: 35,
    personalData: true,
    actions: ['VIEW', 'UPDATE'],
  };
  // 기본 게시판(선택 모듈, `KaslBoardAutoConfiguration`): 글과 게시판 설정의 메뉴가 따로다
  const boardMenus: RoleMenu[] = [
    { ...popupZone, key: 'board', label: '게시판', order: 200 },
    {
      ...redirect,
      key: 'board-settings',
      label: '게시판 설정',
      order: 210,
      // 게시판의 추가·삭제는 사이트 설정이 정한다
      actions: ['VIEW', 'UPDATE'],
    },
  ];
  // 회원 모듈(선택 모듈, `KaslMemberAutoConfiguration`): 회원 관리는 개인정보 처리 메뉴다
  const memberMenus: RoleMenu[] = [
    {
      key: MEMBERS_MENU,
      label: '회원 관리',
      group: 'ENGAGEMENT',
      zone: 'CORE',
      order: 300,
      personalData: true,
      actions: ['VIEW', 'UPDATE', 'DELETE'],
    },
    {
      key: REPORTS_MENU,
      label: '신고 처리',
      group: 'ENGAGEMENT',
      zone: 'CORE',
      order: 310,
      // 백엔드 `KaslModerationAutoConfiguration`과 같다: 개인정보 처리 메뉴, 신고·기관 요청 기록 내려받기(EXPORT)
      personalData: true,
      actions: ['VIEW', 'UPDATE', 'EXPORT'],
    },
  ];
  // 댓글 모듈(선택 모듈, `KaslCommentAutoConfiguration`): 댓글 관리와 댓글 설정의 메뉴가 따로다
  const commentMenus: RoleMenu[] = [
    {
      ...popupZone,
      key: COMMENTS_MENU,
      label: '댓글 관리',
      order: 400,
      actions: ['VIEW', 'UPDATE', 'DELETE'],
    },
    {
      ...redirect,
      key: COMMENT_SETTINGS_MENU,
      label: '댓글 설정',
      order: 401,
      actions: ['VIEW', 'UPDATE'],
    },
  ];
  // AI 모듈(선택 모듈, `KaslAiAutoConfiguration.aiGlossaryMenu`): 번역 용어집은 코어 구역의 설정 묶음 메뉴다
  const aiMenus: RoleMenu[] = [
    {
      ...popupZone,
      key: 'ai-glossary',
      label: 'AI 번역 용어집',
      group: 'SETTINGS',
      order: 400,
      actions: ['VIEW', 'UPDATE'],
    },
  ];
  if (site === 'demo') {
    return [
      popupZone,
      privacyRequests,
      exposure,
      ...boardMenus,
      ...memberMenus,
      ...commentMenus,
      ...aiMenus,
      redirect,
      siteMenu('example-post', '행사 안내', 10, CONTENT_ACTIONS),
      siteMenu('example-ordered', '사업 분야', 20, CONTENT_ACTIONS),
      siteMenu('example-page', '인사말', 30, ['VIEW', 'UPDATE']),
    ];
  }
  return [
    popupZone,
    privacyRequests,
    exposure,
    ...boardMenus,
    ...memberMenus,
    ...commentMenus,
    ...aiMenus,
    redirect,
    siteMenu('notice', '공지 관리', 10, CONTENT_ACTIONS),
    siteMenu('event', '행사 신청 관리', 20, [...CONTENT_ACTIONS, 'EXPORT'], {
      personalData: true,
    }),
    siteMenu('inquiry', '문의 관리', 30, ['VIEW', 'EXPORT'], {
      group: 'ENGAGEMENT',
      personalData: true,
    }),
  ];
}

const token = () => randomBytes(18).toString('base64url');

function recoveryCodes(generation: number): { code: string; used: boolean }[] {
  const head = generation === 0 ? 'FAKE' : `NEW${generation % 10}`;
  return Array.from({ length: 10 }, (_unused, index) => ({
    code: `${head}-${String(index).padStart(4, '0')}-CODE`,
    used: false,
  }));
}

const normalizeCode = (code: string) => code.replace(/[\s-]/g, '').toUpperCase();

function managed(
  id: number,
  username: string,
  displayName: string,
  roleId: number,
  overrides: Partial<ManagedAccount> = {},
): ManagedAccount {
  return {
    id,
    username,
    displayName,
    email: `${username}@example.org`,
    emailVerified: true,
    roleId,
    status: 'ACTIVE',
    lockedUntil: null,
    expiresOn: null,
    lastLoginAt: new Date(Date.now() - id * DAY).toISOString(),
    passkeyCount: 2,
    pendingEmail: null,
    linkMailStatus: 'SENT',
    version: 0,
    ...overrides,
  };
}

function createWorld(site: FakeSite): World {
  const now = Date.now();
  const demo = site === 'demo';
  const day = DAY;
  const dateOf = (at: number) => new Date(at).toISOString().slice(0, 10);
  const features = createFeatures(now);
  // 폼마다 메뉴가 하나씩 생긴다: 사이트 구역, 운영 분류, 조회·수정(처리 상태)·삭제(파기) (`PublicForms.adminMenus`)
  const formMenuList = formMenus(features).map((menu, index) =>
    siteMenu(menu.key, menu.label, 900 + index, ['VIEW', 'UPDATE', 'DELETE'], {
      group: 'ENGAGEMENT',
      personalData: menu.personalData,
    }),
  );
  const content = createContent(now);
  // 팝업존 공지를 지우면 휴지통 화면에 보인다
  content.trashSources.push(popupZoneTrash(features));
  const board = createBoard(now, demo);
  content.trashSources.push(boardTrash(board));
  return {
    site,
    menus: [...menusOf(site), ...formMenuList],
    superAdminOnlyMenus: [],
    content,
    ai: createAi(),
    features,
    review: createReview(site, now),
    retention: createRetention(now),
    privacy: createPrivacy(now),
    exposure: createExposure(now),
    siteOps: createSite(site, now),
    sales: createSalesState(),
    launch: createLaunch(),
    board,
    member: createMember(now),
    legalRequests: createLegalRequests(),
    // 견본 게시물의 첫 공개 글과 첫 게시판에 댓글을 붙인다
    comment: createComments(
      content.posts.find((post) => post.status === 'PUBLISHED' && post.locale === 'ko')?.id ?? 1,
      board.boards[0]?.id ?? null,
      now,
    ),
    account: {
      displayName: '김관리',
      username: 'manager',
      email: 'manager@example.org',
      emailVerified: true,
      pendingEmail: null,
      version: 0,
      superAdmin: true,
      permissions: [],
    },
    passkeys: [
      {
        id: 1,
        name: '사무실 PC',
        credentialId: null,
        createdAt: now - 30 * day,
        lastUsedAt: now,
        suspended: false,
        synced: false,
      },
      {
        id: 2,
        name: '내 휴대폰',
        credentialId: null,
        createdAt: now - 20 * day,
        lastUsedAt: now - 2 * day,
        suspended: false,
        synced: true,
      },
    ],
    nextPasskeyId: 3,
    session: { id: token(), loginAt: now, lastActivityAt: now, reauthAt: null, passkeyId: 1 },
    csrf: null,
    challenge: null,
    links: new Map(),
    otherSessions: 2,
    loginRateLimited: 0,
    others: [
      managed(2, 'writer', '이글쓴', 2),
      managed(3, 'events', '박행사', 3, {
        status: 'PENDING',
        passkeyCount: 0,
        lastLoginAt: null,
        emailVerified: false,
        linkMailStatus: 'FAILED',
      }),
      managed(4, 'former', '최퇴직', 2, { status: 'DISABLED' }),
      managed(5, 'temp', '정임시', 2, { expiresOn: dateOf(now - 3 * day) }),
      managed(6, 'locked', '한잠김', 2, {
        lockedUntil: new Date(now + 20 * 60_000).toISOString(),
      }),
    ],
    nextAccountId: 7,
    roles: [
      {
        id: SUPER_ADMIN_ROLE,
        name: '최고관리자',
        description: '모든 권한',
        system: true,
        permissions: [],
        orphanedPermissions: [],
        version: 0,
      },
      {
        id: 2,
        name: '콘텐츠 담당자',
        description: '콘텐츠를 쓰고 고치는 사람',
        system: false,
        permissions: CONTENT_ACTIONS.map(
          (action) => `${demo ? 'example-post' : 'notice'}:${action}`,
        ),
        orphanedPermissions: [],
        version: 0,
      },
      {
        id: 3,
        name: '행사 담당',
        description: null,
        system: false,
        permissions: demo
          ? ['example-ordered:VIEW', 'example-ordered:UPDATE']
          : ['event:VIEW', 'event:UPDATE', 'event:EXPORT'],
        orphanedPermissions: ['sermon:VIEW', 'sermon:UPDATE'],
        version: 0,
      },
      {
        id: 4,
        name: '빈 역할',
        description: '쓰는 계정이 없는 역할',
        system: false,
        permissions: [],
        orphanedPermissions: [],
        version: 0,
      },
    ],
    nextRoleId: 5,
    mails: [],
    recoveryCodes: recoveryCodes(0),
    codeGeneration: 0,
    recovery: null,
    recoveryFailures: 0,
    mailOutage: false,
    inviteMailFails: false,
  };
}

function applyPatch(world: World, patch: FakeWorldPatch): World {
  const next = patch.reset === true ? createWorld(world.site) : world;
  const now = Date.now();
  if (patch.clearPasskeys === true) next.passkeys = [];
  if (patch.passkeys !== undefined) {
    next.passkeys = patch.passkeys.map((passkey, index) => ({
      id: index + 1,
      name: passkey.name,
      credentialId: passkey.credentialId,
      createdAt: now - 24 * 60 * 60 * 1000,
      lastUsedAt: now,
      suspended: passkey.suspended ?? false,
      synced: false,
    }));
    next.nextPasskeyId = next.passkeys.length + 1;
    if (next.session !== null) next.session.passkeyId = next.passkeys[0]?.id ?? null;
  }
  if (patch.loggedIn === false || patch.endSession === true) next.session = null;
  if (patch.loggedIn === true && next.session === null) {
    next.session = {
      id: token(),
      loginAt: now,
      lastActivityAt: now,
      reauthAt: null,
      passkeyId: next.passkeys[0]?.id ?? null,
    };
  }
  for (const link of patch.links ?? []) {
    next.links.set(link.token, {
      kind: 'INVITE',
      emailRequired: link.emailRequired === true,
      used: false,
      accountId: 1,
    });
  }
  if (patch.email !== undefined) next.account.email = patch.email;
  if (patch.emailVerified !== undefined) next.account.emailVerified = patch.emailVerified;
  if (patch.superAdmin !== undefined) next.account.superAdmin = patch.superAdmin;
  if (patch.permissions !== undefined) next.account.permissions = patch.permissions;
  if (patch.loginAgoSeconds !== undefined && next.session !== null) {
    next.session.loginAt = now - patch.loginAgoSeconds * 1000;
  }
  if (patch.reauthenticated === true && next.session !== null) next.session.reauthAt = now;
  if (patch.loginRateLimited !== undefined) next.loginRateLimited = patch.loginRateLimited;
  if (patch.recoveryCodesRemaining !== undefined) {
    const remaining = patch.recoveryCodesRemaining;
    next.recoveryCodes.forEach((entry, index) => {
      entry.used = index >= remaining;
    });
  }
  if (patch.mailOutage !== undefined) next.mailOutage = patch.mailOutage;
  if (patch.inviteMailFails !== undefined) next.inviteMailFails = patch.inviteMailFails;
  if (patch.recoveryFailures !== undefined) next.recoveryFailures = patch.recoveryFailures;
  if (patch.expireRecovery === true && next.recovery !== null) next.recovery.expiresAt = now - 1;
  for (let index = 0; index < (patch.extraAccounts ?? 0); index += 1) {
    const id = next.nextAccountId;
    next.nextAccountId += 1;
    next.others.push(managed(id, `user${String(id).padStart(2, '0')}`, `직원 ${id}`, 2));
  }
  if (patch.touchAccount !== undefined) {
    const target = next.others.find((account) => account.id === patch.touchAccount);
    if (target !== undefined) target.version += 1;
  }
  applyContentPatch(next.content, patch);
  applyFeaturePatch(next.features, patch);
  applyReviewPatch(next.review, patch);
  applySitePatch(next.siteOps, patch);
  applySalesPatch(next.sales, patch);
  if (patch.policyReady !== undefined) next.retention.accessResponse.choice = 'OMIT';
  applyBoardPatch(next.board, patch);
  applyAiPatch(next.ai, patch);
  // 초대(메일을 보내야 하는 것)는 `/__fake/world`를 받는 곳에서 따로 적용한다
  applyMemberPatch(next.member, patch);
  applyCommentPatch(next.comment, patch);
  return next;
}

function sessionView(world: World): AdminSession {
  const now = Date.now();
  const session = world.session;
  const loginAt = session?.loginAt ?? now;
  const lastActivityAt = session?.lastActivityAt ?? now;
  const reauthAt = session?.reauthAt ?? null;
  const reauthUntil = reauthAt === null ? null : reauthAt + REAUTH_SECONDS * 1000;
  const iso = (at: number) => new Date(at).toISOString();
  return {
    now: iso(now),
    loginAt: iso(loginAt),
    lastActivityAt: iso(lastActivityAt),
    idleExpiresAt: iso(lastActivityAt + IDLE_SECONDS * 1000),
    maxExpiresAt: iso(loginAt + MAX_SECONDS * 1000),
    idleTimeoutSeconds: IDLE_SECONDS,
    maxLifetimeSeconds: MAX_SECONDS,
    reauthValidUntil: reauthUntil !== null && reauthUntil > now ? iso(reauthUntil) : null,
    reauthValiditySeconds: REAUTH_SECONDS,
  };
}

const salesHost = (world: World) => ({
  superAdmin: world.account.superAdmin,
  tradeName: processorNameOf(world.siteOps),
});

function meView(world: World): AdminMe {
  const { account } = world;
  const menus: AdminMenuView[] = shownMenus(world)
    .map((menu) => ({
      ...menu,
      actions: menu.actions.filter(
        (action) => account.superAdmin || account.permissions.includes(`${menu.key}:${action}`),
      ),
    }))
    .filter((menu) => menu.actions.includes('VIEW'));
  return {
    id: 1,
    username: account.username,
    displayName: account.displayName,
    email: account.email,
    emailVerified: account.emailVerified,
    pendingEmail: account.pendingEmail,
    role: account.superAdmin ? { id: 1, name: '최고관리자' } : { id: 2, name: '콘텐츠 담당자' },
    superAdmin: account.superAdmin,
    permissions: account.superAdmin
      ? shownMenus(world).flatMap((menu) => menu.actions.map((action) => `${menu.key}:${action}`))
      : [...account.permissions].sort(),
    menus,
    // 휴지통을 쓰는 종류의 삭제 권한이 하나라도 있는지. 견본의 다른 메뉴(정보주체 요구 등)에는 삭제 권한이 없다
    trash: account.superAdmin || account.permissions.some((each) => each.endsWith(':DELETE')),
    superAdminFeatures: account.superAdmin
      ? [
          { key: 'accounts', label: '계정 관리' },
          { key: 'roles', label: '역할과 권한' },
          { key: 'audit-log', label: '감사 로그' },
          { key: 'reviews', label: '정기 점검' },
          { key: 'security-settings', label: 'IP 접근 제어' },
          { key: 'permanent-delete', label: '영구 삭제' },
          { key: 'policy-documents', label: '개인정보 처리방침' },
          { key: 'internal-plan-documents', label: '내부 관리계획' },
          { key: 'site-settings', label: '사이트 설정' },
          { key: 'system-info', label: '버전 정보' },
          { key: 'retention-holds', label: '법적 보류' },
          { key: 'maintenance-notice', label: '시스템 점검 예정 안내' },
          { key: 'legal-profile', label: '운영 주체의 법적 성격' },
          { key: 'accessibility-mark', label: '웹 접근성 인증마크' },
          { key: 'privacy-incidents', label: '유출 사고 대응' },
          { key: 'intrusion-incidents', label: '침해사고 기록' },
          { key: 'privacy-provisions', label: '제공 기록·대장' },
          { key: 'usage-notices', label: '개인정보 이용·제공 내역 통지' },
          // 물건이나 유료 서비스를 파는 사이트에만 있다
          ...(world.siteOps.legal.sales === null
            ? []
            : [
                { key: 'business-info', label: '사업자 정보' },
                { key: 'trade-records', label: '분리 보관한 거래 기록' },
              ]),
        ]
      : [],
    credentialId: world.session?.passkeyId ?? null,
    passkeyCount: world.passkeys.length,
    recoveryCodesRemaining: world.recoveryCodes.filter((entry) => !entry.used).length,
    session: sessionView(world),
  };
}

function passkeyView(world: World, passkey: FakePasskey): AdminPasskey {
  return {
    id: passkey.id,
    name: passkey.name,
    createdAt: new Date(passkey.createdAt).toISOString(),
    lastUsedAt: passkey.lastUsedAt === null ? null : new Date(passkey.lastUsedAt).toISOString(),
    suspended: passkey.suspended,
    synced: passkey.synced,
    current: world.session?.passkeyId === passkey.id,
  };
}

const loginFailed = () =>
  new Problem(401, 'login-failed', '로그인하지 못했습니다. 다시 시도해 주세요.');
const unauthenticated = () => new Problem(401, 'unauthenticated', '로그인이 필요합니다.');
const linkInvalid = () => new Problem(404, 'not-found', '사용할 수 없는 링크입니다.');
const rejected = () =>
  new Problem(
    400,
    'passkey-rejected',
    '패스키 등록 응답을 확인하지 못했습니다. 다시 시도해 주세요.',
  );
function readCookies(request: IncomingMessage): Map<string, string> {
  const cookies = new Map<string, string>();
  for (const part of (request.headers.cookie ?? '').split(';')) {
    const at = part.indexOf('=');
    if (at !== -1) cookies.set(part.slice(0, at).trim(), part.slice(at + 1).trim());
  }
  return cookies;
}

async function readRaw(request: IncomingMessage): Promise<Buffer> {
  const chunks: Buffer[] = [];
  for await (const chunk of request) chunks.push(chunk as Buffer);
  return Buffer.concat(chunks);
}

function parseJson(raw: Buffer): Record<string, unknown> {
  if (raw.length === 0) return {};
  try {
    const parsed: unknown = JSON.parse(raw.toString('utf8'));
    return typeof parsed === 'object' && parsed !== null ? (parsed as Record<string, unknown>) : {};
  } catch {
    return {};
  }
}

/** 패스키 응답(JSON)의 clientDataJSON에서 종류와 challenge를 읽는다 */
function readClientData(
  credential: unknown,
): { type: string; challenge: string; id: string } | null {
  if (typeof credential !== 'object' || credential === null) return null;
  const { id, response } = credential as { id?: unknown; response?: { clientDataJSON?: unknown } };
  if (typeof id !== 'string' || typeof response?.clientDataJSON !== 'string') return null;
  try {
    const data = JSON.parse(Buffer.from(response.clientDataJSON, 'base64url').toString('utf8')) as {
      type?: unknown;
      challenge?: unknown;
    };
    if (typeof data.type !== 'string' || typeof data.challenge !== 'string') return null;
    return { type: data.type, challenge: data.challenge, id };
  } catch {
    return null;
  }
}

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;
const USERNAME = /^[a-z0-9._-]{3,32}$/;

function text(body: Record<string, unknown>, field: string): string {
  const value = body[field];
  return typeof value === 'string' ? value.trim() : '';
}

/** 역할에 권한을 줬거나 "최고관리자만 씀"으로 표시한 메뉴의 키: 배정되지 않은 메뉴 알림에서 빠진다 */
function grantedOrMarked(world: World): Set<string> {
  return new Set([
    ...world.roles
      .filter((role) => !role.system)
      .flatMap((role) => role.permissions.map((permission) => permission.split(':')[0] ?? '')),
    ...world.superAdminOnlyMenus,
  ]);
}

function requireReason(body: Record<string, unknown>): string {
  const reason = text(body, 'reason');
  if (reason === '') throw fieldError('reason', '사유를 입력해야 합니다.');
  return reason;
}

function createHandler(site: FakeSite) {
  const worlds = new Map<string, World>();
  /** 링크의 토큰 → 그 링크를 만든 상태. 다른 브라우저(새 기기)가 링크를 열 때 잇는다 */
  const linkOwners = new Map<string, string>();

  function requestOptions(world: World, host: string, purpose: 'login' | 'reauth') {
    const challenge = token();
    world.challenge = { value: challenge, purpose };
    return {
      publicKey: {
        challenge,
        timeout: 300_000,
        rpId: host,
        allowCredentials:
          purpose === 'login'
            ? []
            : world.passkeys
                .filter((passkey) => passkey.credentialId !== null && !passkey.suspended)
                .map((passkey) => ({ type: 'public-key', id: passkey.credentialId })),
        userVerification: 'required',
      },
    };
  }

  /** @param other 다른 계정(초대받은 사람)의 등록이면 그 계정. 이 브라우저의 관리자 패스키는 제외 목록에 넣지 않는다 */
  function creationOptions(
    world: World,
    host: string,
    purpose: 'setup' | 'add',
    other?: ManagedAccount,
  ) {
    const challenge = token();
    world.challenge = { value: challenge, purpose };
    return {
      rp: { id: host, name: host },
      user: {
        id: Buffer.from(`kasl-fake-user-${other?.id ?? 1}`).toString('base64url'),
        name: other?.username ?? world.account.username,
        displayName: other?.displayName ?? world.account.displayName,
      },
      challenge,
      pubKeyCredParams: [
        { type: 'public-key', alg: -7 },
        { type: 'public-key', alg: -257 },
      ],
      timeout: 300_000,
      excludeCredentials:
        other === undefined
          ? world.passkeys
              .filter((passkey) => passkey.credentialId !== null)
              .map((passkey) => ({ type: 'public-key', id: passkey.credentialId }))
          : [],
      authenticatorSelection: {
        residentKey: 'required',
        requireResidentKey: true,
        userVerification: 'required',
      },
      attestation: 'none',
    };
  }

  /** challenge를 꺼내며 지운다. 용도와 값이 맞아야 한다 */
  function takeChallenge(
    world: World,
    purpose: NonNullable<World['challenge']>['purpose'],
    credential: unknown,
    type: 'webauthn.get' | 'webauthn.create',
  ): string | null {
    const expected = world.challenge;
    world.challenge = null;
    const data = readClientData(credential);
    if (expected === null || data === null) return null;
    if (expected.purpose !== purpose || data.challenge !== expected.value || data.type !== type) {
      return null;
    }
    return data.id;
  }

  /** 등록 응답을 확인하고 credential id를 돌려준다 */
  function verifyRegistration(
    world: World,
    body: Record<string, unknown>,
    purpose: 'setup' | 'add',
  ): { name: string; credentialId: string } {
    const name = text(body, 'name');
    if (name === '') throw fieldError('name', '패스키 이름을 입력해 주세요.');
    if (name.length > 50) throw fieldError('name', '패스키 이름은 50자까지 사용할 수 있습니다.');
    const credentialId = takeChallenge(world, purpose, body['credential'], 'webauthn.create');
    if (credentialId === null) throw rejected();
    return { name, credentialId };
  }

  function register(world: World, body: Record<string, unknown>, purpose: 'setup' | 'add') {
    const { name, credentialId } = verifyRegistration(world, body, purpose);
    const passkey: FakePasskey = {
      id: world.nextPasskeyId,
      name,
      credentialId,
      createdAt: Date.now(),
      lastUsedAt: null,
      suspended: false,
      synced: false,
    };
    world.nextPasskeyId += 1;
    world.passkeys.push(passkey);
    return passkey;
  }

  function findPasskey(world: World, id: string): FakePasskey {
    const passkey = world.passkeys.find((candidate) => candidate.id === Number(id));
    if (passkey === undefined) throw notFound();
    return passkey;
  }

  /** 링크를 만들고 다른 브라우저에서도 찾을 수 있게 적어 둔다 */
  function issueLink(world: World, worldId: string, link: Omit<FakeLink, 'used'>): string {
    const value = token();
    world.links.set(value, { ...link, used: false });
    linkOwners.set(value, worldId);
    return value;
  }

  function usableLink(world: World, body: Record<string, unknown>, kinds: FakeLink['kind'][]) {
    const value = typeof body['token'] === 'string' ? body['token'] : '';
    const link = world.links.get(value);
    if (link === undefined || link.used || !kinds.includes(link.kind)) throw linkInvalid();
    if (link.expiresAt !== undefined && link.expiresAt < Date.now()) throw linkInvalid();
    return link;
  }

  /** 댓글 모듈이 다른 영역을 보는 창: 견본 게시물·게시판의 공개 글, 로그인한 회원, 신고 */
  function commentHost(world: World, origin: string, cookies: Map<string, string>): CommentHost {
    const member = world.member;
    return {
      scopeOf: (type, id) => {
        if (type !== 'board-post') return '*';
        const post = world.board.posts.find((item) => item.id === id && item.deletedAt === null);
        return post === undefined ? null : String(post.boardId);
      },
      lookup: (type, id) => {
        if (type === 'example-post') {
          const post = world.content.posts.find(
            (item) => item.id === id && item.status === 'PUBLISHED' && item.deletedAt === null,
          );
          return post === undefined
            ? null
            : { title: post.title, path: `/example-posts/${id}`, scope: '*', menu: 'example-post' };
        }
        if (type === 'board-post') {
          const post = world.board.posts.find(
            (item) => item.id === id && item.status === 'PUBLISHED' && item.deletedAt === null,
          );
          const owner = world.board.boards.find((item) => item.id === post?.boardId);
          return post === undefined || owner === undefined
            ? null
            : {
                title: post.title,
                path: `/boards/${owner.slug}/${id}`,
                scope: String(owner.id),
                menu: 'board',
              };
        }
        if (type === 'member-post') {
          // 데모의 회원 글: 회원만 보는 콘텐츠. 조치한 글에는 댓글을 열지 않는다
          const post = member.posts.find((item) => item.id === id && item.measure === null);
          return post === undefined
            ? null
            : {
                title: post.title,
                path: `/member-posts/${id}`,
                scope: '*',
                menu: 'comments',
                membersOnly: true,
              };
        }
        return null;
      },
      targets: () => [
        { type: 'example-post', menu: 'example-post', scope: '*', scopeLabel: null },
        { type: 'member-post', menu: 'comments', scope: '*', scopeLabel: null, membersOnly: true },
        ...world.board.boards
          .filter((owner) => owner.open)
          .map((owner) => ({
            type: 'board-post',
            menu: 'board',
            scope: String(owner.id),
            scopeLabel: owner.names['ko'] ?? owner.slug,
          })),
      ],
      author: (type, id) => {
        if (type !== 'member-post') return null;
        const post = member.posts.find((item) => item.id === id);
        const found = member.members.find((item) => item.id === post?.authorId);
        return found === undefined ? null : { id: found.id, email: found.email };
      },
      member: () => {
        const session = member.session;
        if (session === null || cookies.get(MEMBER_COOKIE) !== session.id) return null;
        const found = member.members.find((item) => item.id === session.memberId);
        return found === undefined
          ? null
          : { id: found.id, nickname: found.nickname, email: found.email };
      },
      // 이용약관이 비회원만 다루는 사이트는 회원 모듈이 없는 사이트다
      get membersAvailable() {
        return world.siteOps.termsAudience !== 'GUESTS';
      },
      origin,
      token,
      sendMail: (to, subject, lines) => {
        sendMail(world, to, subject, lines);
      },
      can: () => false,
      underReport: (id) =>
        member.reports.some(
          (report) =>
            report.targetType === 'comment' && report.targetId === id && report.status === 'OPEN',
        ),
      pendingReportId: (id) =>
        member.reports
          .filter(
            (report) =>
              report.targetType === 'comment' &&
              report.targetId === id &&
              (report.status === 'OPEN' || report.status === 'BLOCKED'),
          )
          .reduce<number | null>((latest, report) => Math.max(latest ?? 0, report.id), null),
      reportState: (id) => {
        const found = member.reports.find(
          (report) =>
            report.targetType === 'comment' &&
            report.targetId === id &&
            (report.status === 'BLOCKED' || report.status === 'REMOVED'),
        );
        return found === undefined ? null : found.status === 'BLOCKED' ? 'BLOCKED' : 'REMOVED';
      },
    };
  }

  function sendMail(world: World, to: string, subject: string, lines: string[]): void {
    world.mails.push({ to, subject, text: lines.join('\n') });
  }

  const roleOf = (world: World, id: number) => world.roles.find((role) => role.id === id);
  const selfRoleId = (world: World) => (world.account.superAdmin ? SUPER_ADMIN_ROLE : 2);

  function accountView(world: World, account: ManagedAccount): AdminAccount {
    const role = roleOf(world, account.roleId);
    return { ...account, roleName: role?.name ?? '', superAdmin: role?.system === true };
  }

  function selfView(world: World): AdminAccount {
    const { account } = world;
    return accountView(world, {
      id: 1,
      username: account.username,
      displayName: account.displayName,
      email: account.email,
      emailVerified: account.emailVerified,
      roleId: selfRoleId(world),
      status: 'ACTIVE',
      lockedUntil: null,
      expiresOn: null,
      lastLoginAt: new Date(world.session?.loginAt ?? Date.now()).toISOString(),
      passkeyCount: world.passkeys.length,
      pendingEmail: account.pendingEmail,
      linkMailStatus: null,
      version: account.version,
    });
  }

  const allAccounts = (world: World): AdminAccount[] =>
    [selfView(world), ...world.others.map((account) => accountView(world, account))].sort((a, b) =>
      a.username.localeCompare(b.username),
    );

  function roleView(world: World, role: FakeRole): AdminRole {
    return {
      ...role,
      accountCount: allAccounts(world).filter((account) => account.roleId === role.id).length,
    };
  }

  function parsePermissions(world: World, body: Record<string, unknown>): string[] {
    const list = Array.isArray(body['permissions']) ? body['permissions'] : [];
    const granted: string[] = [];
    for (const item of list) {
      const [menuKey, action] = String(item).split(':');
      const menu = shownMenus(world).find((candidate) => candidate.key === menuKey);
      if (menu === undefined || !menu.actions.includes(action as PermissionAction)) {
        throw fieldError('permissions', `부여할 수 없는 권한입니다: ${String(item)}`);
      }
      granted.push(String(item));
    }
    return [...new Set(granted)];
  }

  /** 초대·재설정 링크를 만들어 메일로 보낸다. 발송 실패 상황이면 링크를 버리고 "발송 실패"를 남긴다 */
  function sendSetupLink(
    world: World,
    worldId: string,
    account: ManagedAccount,
    kind: 'INVITE' | 'RESET',
    origin: string,
  ): void {
    for (const link of world.links.values()) {
      if (link.accountId === account.id) link.used = true;
    }
    if (world.inviteMailFails) {
      account.linkMailStatus = 'FAILED';
      return;
    }
    const value = issueLink(world, worldId, { kind, emailRequired: false, accountId: account.id });
    account.linkMailStatus = 'SENT';
    sendMail(
      world,
      account.email ?? '',
      kind === 'INVITE' ? '관리자 계정 초대' : '관리자 계정 재설정',
      [
        // 서버의 초대·재설정 메일(kasl.mail.auth.invite, reset)과 같은 안내
        kind === 'INVITE'
          ? `${account.displayName}님, 관리자 계정(${account.username})이 만들어졌습니다. 아래 링크에서 패스키를 등록하면 로그인할 수 있습니다. 48시간 동안 한 번만 사용할 수 있습니다.`
          : `${account.displayName}님, 관리자 계정(${account.username})이 재설정되었습니다. 기존 패스키와 복구 코드는 더 사용할 수 없습니다. 아래 링크에서 패스키를 다시 등록하세요. 48시간 동안 한 번만 사용할 수 있습니다.`,
        `${origin}/setup#${value}`,
        kind === 'INVITE'
          ? '다른 관리자가 계정을 만들어 보낸 이메일입니다. 관리자로 초대받을 일이 없다면 링크를 누르지 말고 이 이메일은 무시하세요.'
          : '다른 관리자가 계정을 재설정하고 보낸 이메일입니다. 재설정을 부탁한 적이 없다면 링크를 누르지 말고 다른 관리자나 운영 담당자에게 확인하세요.',
      ],
    );
  }

  function sendVerification(world: World, worldId: string, id: number, to: string, origin: string) {
    const value = issueLink(world, worldId, {
      kind: 'EMAIL_VERIFY',
      emailRequired: false,
      accountId: id,
    });
    sendMail(world, to, '이메일 주소 확인', [
      '아래 링크를 눌러 이메일 주소를 확인해 주세요.',
      `${origin}/verify-email#${value}`,
      '방금 요청하지 않았다면 링크를 누르지 마세요.',
    ]);
  }

  /** 로그인 기록 견본: 최신 순, 일곱 번에 한 번은 실패 */
  function loginHistory(world: World): LoginRecord[] {
    const base = world.session?.loginAt ?? Date.now();
    const reasons = ['SIGNATURE', 'UNKNOWN_KEY', 'USER_VERIFICATION', 'OTHER'] as const;
    return Array.from({ length: 45 }, (_unused, index) => {
      const success = index % 7 !== 3;
      return {
        at: new Date(base - index * 5 * 60 * 60 * 1000).toISOString(),
        success,
        ip: index % 5 === 4 ? '2001:db8::17' : '203.0.113.10',
        reason: success ? null : (reasons[index % reasons.length] ?? null),
      };
    });
  }

  function manageAccounts(
    world: World,
    worldId: string,
    method: string,
    path: string,
    url: URL,
    body: Record<string, unknown>,
    origin: string,
  ): Reply | null {
    const base = '/api/admin/accounts';
    if (path === `${base}/super-admins/active-count` && method === 'GET') {
      const count = allAccounts(world).filter(
        (account) => account.superAdmin && account.status === 'ACTIVE',
      ).length;
      return { status: 200, body: { count } };
    }
    if (path === base && method === 'GET') {
      const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
      const found = allAccounts(world).filter(
        (account) =>
          q === '' ||
          account.username.includes(q) ||
          account.displayName.toLowerCase().includes(q) ||
          (account.email ?? '').toLowerCase().includes(q),
      );
      return { status: 200, body: paged(found, url) };
    }
    if (path === base && method === 'POST') {
      const username = text(body, 'username');
      const displayName = text(body, 'displayName');
      const email = text(body, 'email');
      const roleId = Number(body['roleId']);
      if (!USERNAME.test(username)) {
        throw fieldError(
          'username',
          '아이디는 영문 소문자, 숫자, 점(.), 밑줄(_), 하이픈(-)으로 3~32자여야 합니다.',
        );
      }
      if (allAccounts(world).some((account) => account.username === username)) {
        throw fieldError('username', '이미 사용하는 아이디입니다.');
      }
      if (displayName === '') throw fieldError('displayName', '값을 입력해 주세요.');
      if (!EMAIL.test(email)) throw fieldError('email', '이메일 주소의 형식이 맞지 않습니다.');
      if (roleOf(world, roleId) === undefined) throw fieldError('roleId', '없는 역할입니다.');
      requireReason(body);
      const created = managed(world.nextAccountId, username, displayName, roleId, {
        email,
        emailVerified: false,
        status: 'PENDING',
        passkeyCount: 0,
        lastLoginAt: null,
        expiresOn: typeof body['expiresOn'] === 'string' ? body['expiresOn'] : null,
        linkMailStatus: 'SENDING',
      });
      world.nextAccountId += 1;
      world.others.push(created);
      sendSetupLink(world, worldId, created, 'INVITE', origin);
      return { status: 201, body: accountView(world, created) };
    }
    const match = /^\/api\/admin\/accounts\/(\d+)(\/[a-z/-]+)?$/.exec(path);
    if (match === null) return null;
    const id = Number(match[1]);
    const action = match[2] ?? '';
    const self = id === 1;
    const target = world.others.find((account) => account.id === id);
    if (!self && target === undefined) throw notFound();
    const view = () => (target === undefined ? selfView(world) : accountView(world, target));
    if (action === '' && method === 'GET') return { status: 200, body: view() };

    requireReason(body);
    const version = target?.version ?? world.account.version;
    const checkVersion = (required: boolean) => {
      const sent = body['version'];
      if (sent === undefined || sent === null) {
        if (required) throw fieldError('version', '값을 입력해 주세요.');
        return;
      }
      if (Number(sent) !== version) {
        throw conflict('다른 곳에서 먼저 수정했습니다.');
      }
    };
    const bump = () => {
      if (target === undefined) world.account.version += 1;
      else target.version += 1;
    };
    const activeSuperAdmins = () =>
      allAccounts(world).filter((account) => account.superAdmin && account.status !== 'DISABLED');
    const lastSuperAdmin = () =>
      view().superAdmin && activeSuperAdmins().length <= 1
        ? conflict(
            '최고관리자가 한 명도 없으면 사이트를 관리할 수 없으므로 마지막 최고관리자는 정지하거나 다른 역할로 변경할 수 없습니다.',
          )
        : null;

    if (action === '' && method === 'PATCH') {
      checkVersion(true);
      const displayName = text(body, 'displayName');
      const email = text(body, 'email');
      if (displayName === '') throw fieldError('displayName', '값을 입력해 주세요.');
      if (email !== '' && !EMAIL.test(email)) {
        throw fieldError('email', '이메일 주소의 형식이 맞지 않습니다.');
      }
      const expiresOn = typeof body['expiresOn'] === 'string' ? body['expiresOn'] : null;
      if (target === undefined) {
        world.account.displayName = displayName;
        if (email !== (world.account.email ?? '')) {
          world.account.email = email === '' ? null : email;
          world.account.emailVerified = false;
        }
      } else {
        const changed = email !== (target.email ?? '');
        target.displayName = displayName;
        target.expiresOn = expiresOn;
        if (changed) {
          target.email = email === '' ? null : email;
          target.emailVerified = false;
          if (email !== '') sendVerification(world, worldId, target.id, email, origin);
        }
      }
      bump();
      return { status: 200, body: view() };
    }
    if (action === '/role' && method === 'PUT') {
      checkVersion(true);
      if (self || target === undefined)
        throw forbidden('스스로 권한을 높이는 것을 방지하기 위해 자기 역할은 변경할 수 없습니다.');
      const roleId = Number(body['roleId']);
      if (roleOf(world, roleId) === undefined) throw fieldError('roleId', '없는 역할입니다.');
      const blocked = lastSuperAdmin();
      if (blocked !== null && roleId !== target.roleId) throw blocked;
      target.roleId = roleId;
      bump();
      return { status: 200, body: view() };
    }
    if (action === '/expiry' && method === 'PUT') {
      checkVersion(true);
      if (target !== undefined) {
        target.expiresOn = typeof body['expiresOn'] === 'string' ? body['expiresOn'] : null;
      }
      bump();
      return { status: 200, body: view() };
    }
    if (method !== 'POST') return null;
    if (action === '/suspend' || action === '/resume') {
      checkVersion(false);
      if (self || target === undefined)
        throw forbidden(
          '실수로 자기 계정을 잠그는 것을 방지하기 위해 자기 계정은 정지할 수 없습니다.',
        );
      if (action === '/suspend') {
        const blocked = lastSuperAdmin();
        if (blocked !== null) throw blocked;
        target.status = 'DISABLED';
      } else {
        target.status = target.passkeyCount > 0 ? 'ACTIVE' : 'PENDING';
      }
      bump();
      return { status: 200, body: view() };
    }
    if (action === '/invite/resend' || action === '/reset-link') {
      if (target === undefined) throw forbidden('자기 계정에는 사용할 수 없습니다.');
      if ((target.email ?? null) === null) {
        throw conflict('이메일 주소가 없는 계정입니다. 먼저 이메일을 등록해 주세요.');
      }
      if (target.status === 'DISABLED') {
        throw conflict('정지된 계정입니다. 먼저 계정의 정지를 해제해 주세요.');
      }
      if (action === '/invite/resend' && target.status !== 'PENDING') {
        throw conflict('이미 설정을 마친 계정입니다. 재설정 링크를 발급해 주세요.');
      }
      if (action === '/reset-link') {
        target.status = 'PENDING';
        target.passkeyCount = 0;
      }
      sendSetupLink(world, worldId, target, action === '/reset-link' ? 'RESET' : 'INVITE', origin);
      bump();
      return { status: 200, body: view() };
    }
    if (action === '/links/revoke') {
      let count = 0;
      for (const link of world.links.values()) {
        if (link.accountId === id && !link.used) {
          link.used = true;
          count += 1;
        }
      }
      return { status: 200, body: { count } };
    }
    if (action === '/sessions/terminate') {
      return { status: 200, body: { count: view().status === 'ACTIVE' && !self ? 1 : 0 } };
    }
    return null;
  }

  function manageRoles(
    world: World,
    method: string,
    path: string,
    body: Record<string, unknown>,
  ): Reply | null {
    const base = '/api/admin/roles';
    const sorted = () =>
      [...world.roles].sort(
        (a, b) => Number(b.system) - Number(a.system) || a.name.localeCompare(b.name),
      );
    if (path === base && method === 'GET') {
      return { status: 200, body: sorted().map((role) => roleView(world, role)) };
    }
    const catalog = () => {
      const settled = grantedOrMarked(world);
      return {
        status: 200,
        body: {
          menus: [...shownMenus(world)].sort(
            (a, b) => Number(b.zone === 'CORE') - Number(a.zone === 'CORE') || a.order - b.order,
          ),
          unassignedMenus: shownMenus(world)
            .filter((menu) => !settled.has(menu.key))
            .map((menu) => menu.key),
          superAdminOnlyMenus: [...world.superAdminOnlyMenus].sort(),
        },
      };
    };
    if (path === `${base}/menus` && method === 'GET') return catalog();
    const mark = /^\/api\/admin\/roles\/menus\/([^/]+)\/super-admin-only$/.exec(path);
    if (mark !== null && method === 'PUT') {
      const menuKey = decodeURIComponent(mark[1] ?? '');
      requireReason(body);
      if (!shownMenus(world).some((menu) => menu.key === menuKey)) {
        throw new Problem(404, 'not-found', '없는 메뉴입니다.');
      }
      world.superAdminOnlyMenus = world.superAdminOnlyMenus.filter((each) => each !== menuKey);
      if (body['superAdminOnly'] === true) world.superAdminOnlyMenus.push(menuKey);
      return catalog();
    }
    const readRole = () => {
      const name = text(body, 'name');
      const description = text(body, 'description');
      if (name === '') throw fieldError('name', '값을 입력해 주세요.');
      const permissions = parsePermissions(world, body);
      requireReason(body);
      return { name, description: description === '' ? null : description, permissions };
    };
    if (path === base && method === 'POST') {
      const input = readRole();
      if (world.roles.some((role) => role.name === input.name)) {
        throw fieldError('name', '이미 있는 역할 이름입니다.');
      }
      const created: FakeRole = {
        id: world.nextRoleId,
        ...input,
        system: false,
        orphanedPermissions: [],
        version: 0,
      };
      world.nextRoleId += 1;
      world.roles.push(created);
      return { status: 201, body: roleView(world, created) };
    }
    const match = /^\/api\/admin\/roles\/(\d+)$/.exec(path);
    if (match === null) return null;
    const role = roleOf(world, Number(match[1]));
    if (role === undefined) throw notFound();
    if (method === 'GET') return { status: 200, body: roleView(world, role) };
    if (role.system)
      throw forbidden('최고관리자 역할은 고정 역할이라 수정하거나 삭제할 수 없습니다.');
    if (method === 'PUT') {
      const input = readRole();
      if (world.roles.some((other) => other !== role && other.name === input.name)) {
        throw fieldError('name', '이미 있는 역할 이름입니다.');
      }
      const sent = body['version'];
      if (sent !== undefined && sent !== null && Number(sent) !== role.version) {
        throw conflict('다른 곳에서 먼저 수정했습니다.');
      }
      Object.assign(role, input, { orphanedPermissions: [], version: role.version + 1 });
      return { status: 200, body: roleView(world, role) };
    }
    if (method === 'DELETE') {
      requireReason(body);
      if (roleView(world, role).accountCount > 0) {
        throw conflict('이 역할을 가진 계정이 있어 삭제할 수 없습니다.');
      }
      world.roles = world.roles.filter((candidate) => candidate !== role);
      return { status: 204 };
    }
    return null;
  }

  /** 챗봇과 방문자 AI의 도구가 쓰는 사이트의 상태: 게시판의 공개 글 */
  const aiHost = (world: World): AiHost => ({
    publishedPosts: () =>
      world.board.posts
        .filter(
          (post) => post.deletedAt === null && post.status === 'PUBLISHED' && post.locale === 'ko',
        )
        .sort((a, b) => (b.publishedAt ?? 0) - (a.publishedAt ?? 0) || b.id - a.id)
        .map((post) => ({ id: post.id, title: post.title })),
    hidePost: (id) => {
      const post = world.board.posts.find(
        (candidate) => candidate.id === id && candidate.deletedAt === null,
      );
      if (post === undefined) return false;
      post.status = 'HIDDEN';
      post.version += 1;
      return true;
    },
  });
  /** "번역 만들기"를 지원하는 종류: 견본 게시물과 게시글 */
  const translationSources = (world: World) => [
    postTranslations(world.content),
    boardTranslations(world.board, world.content),
  ];

  function route(
    world: World,
    worldId: string,
    request: IncomingMessage,
    url: URL,
    host: string,
    origin: string,
    cookies: Map<string, string>,
    body: Record<string, unknown>,
    form: FakeForm | null,
  ): Reply {
    const path = url.pathname;
    const method = request.method ?? 'GET';
    const write = method !== 'GET' && method !== 'HEAD';
    const now = Date.now();
    // 처리방침을 시행하기 전에는 가입·개인정보를 받는 양식·비회원 댓글·방문자 AI의 질문을 받지 않는다: 각 기능의 가짜 서버가 이 값을 본다
    const privacyPending = privacyPolicyPending(world.siteOps);
    world.features.privacyPolicyPending = privacyPending;
    world.member.privacyPolicyPending = privacyPending;
    world.member.signupTerms = signupTerms(world.siteOps);
    world.member.termsReconsentVersion = termsReconsentVersion(world.siteOps);
    world.member.upcomingAdverseTerms = upcomingAdverseTerms(world.siteOps);
    world.comment.privacyPolicyPending =
      privacyPending || world.siteOps.privacyGaps.includes('GUEST_COMMENTS');
    world.ai.privacyPolicyPending =
      privacyPending || world.siteOps.privacyGaps.includes('VISITOR_AI');
    world.comment.termsPending = guestTermsPending(world.siteOps);

    // 가짜 소셜 제공자의 인가 화면: 곧바로 사이트의 돌아오는 주소로 보낸다
    if (method === 'GET' && path === '/__fake/social/authorize') return fakeSocialAuthorize(url);
    if (method === 'GET' && path === '/api/public/csrf-token') {
      world.csrf = token();
      // 토큰은 쿠키와 함께 응답 헤더로도 준다
      return {
        status: 204,
        cookies: [`${CSRF_COOKIE}=${world.csrf}; Path=/; SameSite=Lax`],
        headers: { 'X-XSRF-TOKEN': world.csrf },
      };
    }
    if (method === 'GET' && path === '/__fake/mails') return { status: 200, body: world.mails };

    requireTermsAgreed(world.member, cookies, method, path);

    // 댓글 모듈(선택 모듈)의 공개·회원 API. 관리자 세션과 관계없고 쓰기는 CSRF를 본다
    if (path.startsWith('/api/public/comments') || path.startsWith('/api/member/comments')) {
      if (write && (world.csrf === null || request.headers['x-xsrf-token'] !== world.csrf)) {
        throw new Problem(403, 'csrf', '요청을 확인하지 못했습니다. 다시 시도해 주세요.');
      }
      const commentReply = routeComment(world.comment, commentHost(world, origin, cookies), {
        method,
        path,
        url,
        body,
      });
      if (commentReply !== null) return commentReply;
      throw notFound();
    }

    // 회원 모듈(선택 모듈)의 공개 API와 신고 접수. 관리자 세션과 관계없고 CSRF만 본다
    if (
      path.startsWith('/api/member/') ||
      (method === 'POST' && path === '/api/public/reports') ||
      (method === 'GET' &&
        (path === '/api/public/reports/overseas-transfers' ||
          path === '/api/public/reports/options'))
    ) {
      if (write && (world.csrf === null || request.headers['x-xsrf-token'] !== world.csrf)) {
        throw new Problem(403, 'csrf', '요청을 확인하지 못했습니다. 다시 시도해 주세요.');
      }
      const memberReply = routeMember(
        world.member,
        {
          origin,
          rpId: host,
          cookies,
          token,
          sendMail: (to, subject, lines) => {
            sendMail(world, to, subject, lines);
          },
          reviewProvision: legalNotices(world.siteOps.legal).illegalFilmingReview,
          // 회원이 올린 이미지도 관리자의 이미지 올리기와 같은 검사를 거쳐 같은 저장소에 들어간다
          saveBody: (sent, before, isOwn) => saveMemberBody(world.content, sent, before, isOwn),
          renderBody: (html, images) => renderMemberBody(world.content, html, images),
          fileName: (fileId) => world.content.files.get(fileId)?.name ?? `${fileId}.png`,
          videoProviders: VIDEO_PROVIDERS,
          uploadImage: (upload) =>
            (routeContent(world.content, {
              method: 'POST',
              path: '/api/admin/files/images',
              url,
              body: {},
              form: upload,
              superAdmin: true,
              can: () => true,
            })?.body ?? {}) as Record<string, unknown>,
          checkExposure: (type, fields) => {
            const found = checkWrite(
              world.exposure,
              fields,
              request.headers['x-kasl-exposure-confirmed'] === 'true',
            );
            return found === null
              ? null
              : (id, title) => {
                  recordConfirmed(world.exposure, type, id, title, found);
                };
          },
        },
        { method, path, url, body, form },
      );
      if (memberReply !== null) return memberReply;
      throw notFound();
    }

    // 방문자가 로그인 없이 부르는 공개 API: 데모 견본, 팝업존, 폼 정의, 저작권 수령인
    if (method === 'GET' && path.startsWith('/api/public/')) {
      const publicReply =
        routePublicContent(world.content, { method, path, url }) ??
        routePublicFeatures(world.features, world.content, { method, path, url, body }) ??
        routePublicSite(world.siteOps, { method, path, url }) ??
        routeSales(world.sales, world.siteOps.legal.sales, salesHost(world), {
          method,
          path,
          url,
          body,
        }) ??
        routePublicBoard(world.board, world.content, { method, path, url }) ??
        routePublicLegal({ method, path }) ??
        routePublicPrivacyRequests(world.privacy.requests, { method, path, body }) ??
        routePublicAi(world.ai, aiHost(world), { method, path, url, body });
      if (publicReply !== null) return publicReply;
      throw notFound();
    }
    // 방문자 AI의 질문: `/api/public`의 "GET만" 규칙의 예외다. 로그인은 보지 않고 CSRF만 본다
    if (method === 'POST' && path === '/api/public/ai/chat') {
      if (world.csrf === null || request.headers['x-xsrf-token'] !== world.csrf) {
        throw new Problem(403, 'csrf', '요청을 확인하지 못했습니다. 다시 시도해 주세요.');
      }
      const answered = routePublicAi(world.ai, aiHost(world), { method, path, url, body });
      if (answered !== null) return answered;
      throw notFound();
    }
    // 공개 폼 제출과 답변 보기·링크 다시 받기: `/api/public`의 "GET만" 규칙의 예외다. 로그인은 보지 않고 CSRF만 본다
    if (
      method === 'POST' &&
      (/^\/api\/public\/forms\/[^/]+\/submissions$/.test(path) ||
        path === '/api/public/form-replies/view' ||
        path === '/api/public/form-replies/links' ||
        path === '/api/public/privacy-requests')
    ) {
      if (world.csrf === null || request.headers['x-xsrf-token'] !== world.csrf) {
        throw new Problem(403, 'csrf', '요청을 확인하지 못했습니다. 다시 시도해 주세요.');
      }
      // 홈페이지 개인정보 요구: 제출이 바로 요구 기록이 된다
      const requested = routePublicPrivacyRequests(world.privacy.requests, { method, path, body });
      if (requested !== null) return requested;
      const submitted = routePublicFeatures(world.features, world.content, {
        method,
        path,
        url,
        body,
      });
      if (submitted !== null) return submitted;
      throw notFound();
    }
    // 그 밖의 `/api/public/**`는 GET만 받는다
    if (path.startsWith('/api/public/')) {
      throw new Problem(405, 'method-not-allowed', '허용하지 않는 요청입니다.');
    }

    // 세션 만료: 비활동 15분, 최대 8시간
    if (
      world.session !== null &&
      (now - world.session.lastActivityAt > IDLE_SECONDS * 1000 ||
        now - world.session.loginAt > MAX_SECONDS * 1000)
    ) {
      world.session = null;
    }

    const anonymousApi =
      /^\/api\/admin\/(?:auth\/login|setup|device|auth\/recovery|auth\/email)\//.test(path) &&
      write;
    // 세션 쿠키가 있는 브라우저만 로그인한 것이다(링크로 이어진 새 기기는 로그인하지 않았다)
    const session =
      world.session !== null && cookies.get(SESSION_COOKIE) === world.session.id
        ? world.session
        : null;

    if (write) {
      const header = request.headers['x-xsrf-token'];
      if (world.csrf === null || header !== world.csrf) {
        // 로그인이 필요한 API를 로그인 없이 불러 토큰 검사에 걸리면 403이 아니라 401이다
        if (!anonymousApi && session === null) throw unauthenticated();
        throw new Problem(403, 'csrf', '요청을 확인하지 못했습니다. 다시 시도해 주세요.');
      }
    }
    if (!anonymousApi && session === null) throw unauthenticated();
    if (write && session !== null) session.lastActivityAt = now;

    const key = `${method} ${path}`;

    // 로그인 없이 부르는 API
    if (key === 'POST /api/admin/auth/login/options') {
      if (world.loginRateLimited > 0) {
        world.loginRateLimited -= 1;
        throw new Problem(
          429,
          'rate-limited',
          '요청이 너무 많습니다. 잠시 뒤 다시 시도해 주세요.',
          {},
          { 'Retry-After': '120' },
        );
      }
      return { status: 200, body: requestOptions(world, host, 'login') };
    }
    if (key === 'POST /api/admin/auth/login/verify') {
      const credentialId = takeChallenge(world, 'login', body['credential'], 'webauthn.get');
      const passkey = world.passkeys.find(
        (candidate) => candidate.credentialId !== null && candidate.credentialId === credentialId,
      );
      // 등록되지 않은 패스키에만 표시를 붙인다. 일시 중지 같은 다른 실패는 표시 없는 같은 응답이다
      if (passkey === undefined) {
        throw new Problem(401, 'login-failed', loginFailed().detail, { unknownCredential: true });
      }
      if (passkey.suspended) throw loginFailed();
      passkey.lastUsedAt = now;
      world.session = {
        id: token(),
        loginAt: now,
        lastActivityAt: now,
        reauthAt: null,
        passkeyId: passkey.id,
      };
      // 로그인하면 세션 ID와 CSRF 토큰이 바뀐다
      world.csrf = token();
      return {
        status: 200,
        body: meView(world),
        cookies: [
          `${SESSION_COOKIE}=${world.session.id}; Path=/; HttpOnly; SameSite=Lax`,
          `${CSRF_COOKIE}=${world.csrf}; Path=/; SameSite=Lax`,
        ],
      };
    }
    const linkMatch = /^\/api\/admin\/(setup|device)\/(options|register)$/.exec(path);
    if (method === 'POST' && linkMatch !== null) {
      const device = linkMatch[1] === 'device';
      const link = usableLink(world, body, device ? ['ADD_DEVICE'] : ['INVITE', 'RESET']);
      const invited = world.others.find((account) => account.id === link.accountId);
      if (linkMatch[2] === 'options') {
        return {
          status: 200,
          body: {
            account: {
              username: invited?.username ?? world.account.username,
              displayName: invited?.displayName ?? world.account.displayName,
            },
            kind: link.kind,
            emailRequired: link.emailRequired,
            publicKey: creationOptions(world, host, 'setup', invited),
          },
        };
      }
      const email = text(body, 'email');
      if (link.emailRequired && !/^[^@\s]+@[^@\s]+$/.test(email)) {
        throw fieldError('email', '이메일 주소를 확인해 주세요.');
      }
      if (invited === undefined) {
        register(world, body, 'setup');
      } else {
        // 다른 계정의 패스키는 수만 센다(그 계정으로 로그인하는 것까지는 흉내 내지 않는다)
        verifyRegistration(world, body, 'setup');
        invited.passkeyCount += 1;
        invited.status = 'ACTIVE';
        invited.emailVerified = true;
        invited.version += 1;
      }
      link.used = true;
      if (device) return { status: 204 };
      if (link.emailRequired) {
        world.account.email = email;
        world.account.emailVerified = false;
      }
      if (invited === undefined) {
        world.codeGeneration = 0;
        world.recoveryCodes = recoveryCodes(0);
      }
      return {
        status: 200,
        body: {
          recoveryCodes: recoveryCodes(0).map((entry) => entry.code),
          emailVerificationSent: link.emailRequired,
        },
      };
    }
    if (key === 'POST /api/admin/auth/email/verify') {
      const link = usableLink(world, body, ['EMAIL_VERIFY']);
      link.used = true;
      const target = world.others.find((account) => account.id === link.accountId);
      if (target !== undefined) {
        target.emailVerified = true;
      } else {
        if (world.account.pendingEmail !== null) world.account.email = world.account.pendingEmail;
        world.account.pendingEmail = null;
        world.account.emailVerified = true;
      }
      return { status: 204 };
    }
    if (key === 'POST /api/admin/auth/recovery/request') {
      const username = text(body, 'username');
      const code = normalizeCode(text(body, 'code'));
      if (username === '') throw fieldError('username', '값을 입력해 주세요.');
      if (code === '') throw fieldError('code', '값을 입력해 주세요.');
      if (world.recoveryFailures >= RECOVERY_FAILURE_LIMIT) {
        throw new Problem(
          429,
          'rate-limited',
          '요청이 너무 많습니다. 잠시 뒤 다시 시도해 주세요.',
          {},
          { 'Retry-After': '1800' },
        );
      }
      // 메일 장애 중에는 코드가 맞든 틀리든 같은 문구다
      if (world.mailOutage) {
        throw new Problem(
          503,
          'recovery-mail-unavailable',
          '복구 이메일을 보낼 수 없습니다. 다른 최고관리자나 운영자에게 요청해 주세요.',
        );
      }
      const codeIndex = world.recoveryCodes.findIndex(
        (entry) => !entry.used && normalizeCode(entry.code) === code,
      );
      const { account } = world;
      if (
        username === account.username &&
        codeIndex !== -1 &&
        account.email !== null &&
        account.emailVerified
      ) {
        const value = issueLink(world, worldId, {
          kind: 'RECOVERY_CONFIRM',
          emailRequired: false,
          accountId: 1,
          expiresAt: now + DEVICE_LINK_SECONDS * 1000,
          codeIndex,
        });
        sendMail(world, account.email, '복구 확인 링크', [
          '복구 코드로 로그인을 요청했습니다. 아래 링크를 열어 새 패스키를 등록해 주세요. 10분 동안 사용할 수 있습니다.',
          `${origin}/recovery#${value}`,
          '방금 요청하지 않았다면 링크를 누르지 마세요.',
        ]);
      } else {
        world.recoveryFailures += 1;
      }
      // 계정이 없거나 코드가 틀려도 같은 응답이다
      return { status: 204 };
    }
    if (key === 'POST /api/admin/auth/recovery/confirm') {
      const link = usableLink(world, body, ['RECOVERY_CONFIRM']);
      link.used = true;
      const used = world.recoveryCodes[link.codeIndex ?? -1];
      if (used !== undefined) used.used = true;
      world.recovery = {
        id: token(),
        startedAt: now,
        expiresAt: now + RECOVERY_SESSION_SECONDS * 1000,
        extensions: 0,
      };
      return {
        status: 200,
        body: {
          account: {
            username: world.account.username,
            displayName: world.account.displayName,
          },
          expiresAt: new Date(world.recovery.expiresAt).toISOString(),
          expiresInSeconds: RECOVERY_SESSION_SECONDS,
          extensionsLeft: RECOVERY_MAX_EXTENSIONS,
        },
        cookies: [`${RECOVERY_COOKIE}=${world.recovery.id}; Path=/; HttpOnly; SameSite=Lax`],
      };
    }
    if (
      key === 'POST /api/admin/auth/recovery/options' ||
      key === 'POST /api/admin/auth/recovery/register' ||
      key === 'POST /api/admin/auth/recovery/extend'
    ) {
      const recovery = world.recovery;
      if (
        recovery === null ||
        recovery.expiresAt < now ||
        cookies.get(RECOVERY_COOKIE) !== recovery.id
      ) {
        throw new Problem(
          401,
          'recovery-session-expired',
          '복구 시간이 지났습니다. 복구 코드 입력부터 다시 해 주세요.',
        );
      }
      if (key.endsWith('/extend')) {
        // 지금부터 15분, 10번까지, 시작부터 165분까지. 늘어나는 것이 없으면 세지 않는다
        const cap = recovery.startedAt + RECOVERY_MAX_LIFETIME_SECONDS * 1000;
        if (recovery.extensions >= RECOVERY_MAX_EXTENSIONS || recovery.expiresAt >= cap) {
          throw new Problem(
            409,
            'recovery-extension-limit',
            '복구 시간을 더 연장할 수 없습니다. 끝나기 전에 패스키를 등록하거나, 끝나면 복구 코드 입력부터 다시 해 주세요.',
          );
        }
        const next = Math.min(now + RECOVERY_SESSION_SECONDS * 1000, cap);
        if (next > recovery.expiresAt) {
          recovery.expiresAt = next;
          recovery.extensions += 1;
        }
        return {
          status: 200,
          body: {
            expiresAt: new Date(recovery.expiresAt).toISOString(),
            expiresInSeconds: Math.round((recovery.expiresAt - now) / 1000),
            extensionsLeft: RECOVERY_MAX_EXTENSIONS - recovery.extensions,
          },
        };
      }
      if (key.endsWith('/options')) {
        return {
          status: 200,
          body: {
            account: {
              username: world.account.username,
              displayName: world.account.displayName,
            },
            kind: 'RECOVERY_CONFIRM',
            emailRequired: false,
            publicKey: creationOptions(world, host, 'setup'),
          },
        };
      }
      // 복구로 등록하면 기존 패스키와 세션, 이전 복구 코드가 모두 무효가 된다.
      // 새 패스키 하나만 남고, 새 복구 코드는 이 응답에만 실린다. 로그인은 되지 않는다
      const added = register(world, body, 'setup');
      world.passkeys = [added];
      world.session = null;
      world.otherSessions = 0;
      world.csrf = null;
      world.recovery = null;
      world.codeGeneration += 1;
      world.recoveryCodes = recoveryCodes(world.codeGeneration);
      return {
        status: 200,
        body: { recoveryCodes: world.recoveryCodes.map((entry) => entry.code) },
        cookies: [
          `${RECOVERY_COOKIE}=; Path=/; Max-Age=0`,
          `${SESSION_COOKIE}=; Path=/; Max-Age=0`,
          `${CSRF_COOKIE}=; Path=/; Max-Age=0`,
        ],
      };
    }
    if (session === null) throw notFound();

    // 로그인이 필요한 API
    if (key === 'GET /api/admin/auth/me') return { status: 200, body: meView(world) };
    if (key === 'POST /api/admin/auth/keepalive') return { status: 200, body: sessionView(world) };
    if (key === 'POST /api/admin/auth/logout') {
      world.session = null;
      world.csrf = null;
      return { status: 204, cookies: [`${SESSION_COOKIE}=; Path=/; Max-Age=0`] };
    }
    if (key === 'POST /api/admin/auth/reauth/options') {
      return { status: 200, body: requestOptions(world, host, 'reauth') };
    }
    if (key === 'POST /api/admin/auth/reauth/verify') {
      const credentialId = takeChallenge(world, 'reauth', body['credential'], 'webauthn.get');
      const known = world.passkeys.some(
        (candidate) =>
          candidate.credentialId !== null &&
          candidate.credentialId === credentialId &&
          !candidate.suspended,
      );
      if (!known) throw new Problem(403, 'reauth-failed', '본인 확인을 하지 못했습니다.');
      session.reauthAt = now;
      return { status: 200, body: sessionView(world) };
    }
    if (key === 'GET /api/admin/me/passkeys') {
      return { status: 200, body: world.passkeys.map((passkey) => passkeyView(world, passkey)) };
    }
    // 목록의 언어 열과 언어 필터의 언어. 가짜 서버의 글은 모두 사이트 언어로 썼다
    if (key === 'GET /api/admin/content-locales') {
      return { status: 200, body: { locales: [...CONTENT_LOCALES], disabled: [] } };
    }
    // 종류 키의 이름. 로그인한 관리자 누구나
    if (key === 'GET /api/admin/type-names') {
      return { status: 200, body: { ...FAKE_TYPE_NAMES } };
    }
    if (key === 'GET /api/admin/me/recovery-codes') {
      const remaining = world.recoveryCodes.filter((entry) => !entry.used).length;
      return { status: 200, body: { remaining, low: remaining <= 3 } };
    }

    // 파일, 에디터, 휴지통, 데모 견본. 권한은 메뉴의 동작으로 본다
    const contentRequest = {
      method,
      path,
      url,
      body,
      form,
      superAdmin: world.account.superAdmin,
      can: (menu: string, action: string) =>
        world.account.superAdmin || world.account.permissions.includes(`${menu}:${action}`),
    };
    // 본문을 저장하는 요청의 개인정보 노출 검사 (`HtmlBodies.save` → `Exposures.checkWrite`)
    const savedBody = body['body'];
    const exposed =
      (method === 'POST' || method === 'PUT') &&
      typeof savedBody === 'object' &&
      savedBody !== null &&
      typeof (savedBody as { html?: unknown }).html === 'string'
        ? checkWrite(
            world.exposure,
            {
              ...(typeof body['title'] === 'string' ? { title: body['title'] } : {}),
              body: (savedBody as { html: string }).html,
            },
            request.headers['x-kasl-exposure-confirmed'] === 'true',
          )
        : null;
    const content =
      routeContent(world.content, contentRequest) ??
      routeFeatures(world.features, world.content, contentRequest) ??
      routeBoard(
        world.board,
        world.content,
        {
          moved: (oldPath, newPath, prefix) => {
            addMovedRedirect(world.siteOps, 'board', oldPath, newPath, prefix);
          },
        },
        contentRequest,
      ) ??
      // 번역 묶음(코어)과 AI 모듈(선택 모듈). AI 모듈이 없는 사이트(`absent`)에는 `/api/admin/ai/**`가 없다
      routeTranslations(
        translationSources(world),
        world.ai.mode !== 'absent',
        world.content,
        contentRequest,
      ) ??
      routeAi(world.ai, world.content, translationSources(world), aiHost(world), contentRequest);
    if (content !== null && exposed !== null && content.status < 300) {
      const saved = content.body as { id?: unknown } | undefined;
      const fromPath = /\/(\d+)$/.exec(path)?.[1];
      const id = typeof saved?.id === 'number' ? saved.id : Number(fromPath ?? 0);
      const type = /^\/api\/admin\/example-posts/.test(path)
        ? 'example-post'
        : /^\/api\/admin\/board-posts/.test(path)
          ? 'board-post'
          : 'content';
      recordConfirmed(
        world.exposure,
        type,
        id,
        typeof body['title'] === 'string' ? body['title'] : '',
        exposed,
      );
    }
    if (content !== null) return content;

    const requireReauth = () => {
      if (session.reauthAt === null || now - session.reauthAt > REAUTH_SECONDS * 1000) {
        throw new Problem(403, 'reauth-required', '계속하려면 패스키로 다시 인증해 주세요.');
      }
    };
    // 댓글 모듈(선택 모듈)의 관리자 API: 댓글 관리, 댓글 설정
    const commentAdmin = routeCommentAdmin(
      world.comment,
      { ...commentHost(world, origin, cookies), can: contentRequest.can },
      { method, path, url, body },
    );
    if (commentAdmin !== null) return commentAdmin;

    // 신고 모듈(선택 모듈)의 기관 요청과 저작권 게시중단. 신고 처리의 게시물 종류(`/api/admin/reports/target-types`)도 여기서 준다
    const legal = routeLegalRequests(
      world.legalRequests,
      {
        can: contentRequest.can,
        requireReauth,
        me: { displayName: world.account.displayName },
      },
      contentRequest,
    );
    if (legal !== null) return legal;

    // 회원 모듈(선택 모듈)의 관리자 API: 회원 관리, 신고 처리, 유출 통지
    const memberAdmin = routeMemberAdmin(
      world.member,
      {
        superAdmin: world.account.superAdmin,
        can: contentRequest.can,
        requireReauth,
        me: { id: 1, displayName: world.account.displayName },
        origin,
        token,
        sendMail: (to, subject, lines) => {
          sendMail(world, to, subject, lines);
        },
        reviewAllowed: legalNotices(world.siteOps.legal).illegalFilmingReview,
      },
      contentRequest,
    );
    if (memberAdmin !== null) return memberAdmin;

    // 감사 로그, 정기 점검, IP 접근 제어. 재인증이 필요한 API는 그쪽이 `requireReauth`로 묻는다
    const reviewHost: ReviewHost = {
      superAdmin: world.account.superAdmin,
      me: {
        id: 1,
        displayName: world.account.displayName,
        roleName: roleOf(world, selfRoleId(world))?.name ?? '',
      },
      requireReauth,
      accounts: () => allAccounts(world),
      roles: () => world.roles,
      changeRole: (accountId, roleId) => {
        const target = world.others.find((account) => account.id === accountId);
        if (target !== undefined) {
          target.roleId = roleId;
          target.version += 1;
        }
      },
      suspend: (accountId) => {
        const target = world.others.find((account) => account.id === accountId);
        if (target !== undefined) {
          target.status = 'DISABLED';
          target.version += 1;
        }
      },
      // 공개 준비가 맡은 알림은 서버처럼 할 일에서 뺀다
      extraAlerts: () => [
        ...siteAlerts(world.siteOps).filter(
          (alert) => !LAUNCH_COVERED_KINDS.has(String(alert['kind'])),
        ),
        ...memberAlerts(world.member),
        ...aiAlerts(world.ai),
      ],
      internalPlanOmission: () => world.launch.omission,
      scaleDuties: () => {
        const notices = legalNotices(world.siteOps.legal);
        return { damageGuarantee: notices.damageGuaranteeDuty, ciso: notices.cisoDuty };
      },
    };
    const review = routeReview(world.review, reviewHost, contentRequest);
    if (review !== null) return review;
    // 사이트 공개 준비와 내부 관리계획의 생략 기록 (최고관리자)
    const launch = routeLaunch(
      world.launch,
      world.siteOps,
      world.sales,
      world.review.trainingsPurged && world.review.trainedOn.size === 0
        ? 'purged'
        : world.review.trainedOn.size > 0,
      world.retention.accessResponse.choice !== 'UNDECIDED',
      { superAdmin: world.account.superAdmin, me: { displayName: world.account.displayName } },
      contentRequest,
    );
    if (launch !== null) return launch;
    // 법적 보류 (최고관리자 전용, 조회도 재인증)
    const retention = routeRetention(
      world.retention,
      { superAdmin: world.account.superAdmin, requireReauth },
      contentRequest,
    );
    if (retention !== null) return retention;
    // 정보주체 찾기: 회원·폼 제출·비회원 댓글을 이름표로 찾는다. 권한은 쓰는 자리(context)마다 다르다
    const subjectHost: DataSubjectHost = {
      superAdmin: world.account.superAdmin,
      can: contentRequest.can,
      requireReauth,
      members: () => world.member.members,
      forms: () =>
        world.features.forms.map((form) => ({
          key: form.key,
          name: form.label['ko'] ?? form.key,
        })),
      submissions: () =>
        world.features.submissions.map((submission) => {
          const form = world.features.forms.find((each) => each.key === submission.formKey);
          const name = submission.values['name'];
          const email = submission.values['email'];
          return {
            id: submission.id,
            formKey: submission.formKey,
            formName: form?.label['ko'] ?? submission.formKey,
            name: name === undefined || name === '' ? null : name,
            email: email === undefined || email === '' ? null : email,
            status: submission.status,
            receivedAt: submission.receivedAt,
          };
        }),
      guestComments: () =>
        world.comment.comments
          .filter((comment) => comment.authorKind === 'GUEST')
          .map((comment) => ({
            id: comment.id,
            nickname: comment.nickname ?? '',
            body: comment.body,
            createdAt: comment.createdAt,
          })),
    };
    const dataSubjects = routeDataSubjects(subjectHost, contentRequest);
    if (dataSubjects !== null) return dataSubjects;
    // 개인정보 기록: 정보주체 요구(메뉴 권한), 유출 사고·제공 대장·기록 보존 기간(최고관리자, 재인증)
    const privacy = routePrivacy(
      world.privacy,
      {
        superAdmin: world.account.superAdmin,
        can: contentRequest.can,
        requireReauth,
        subjects: subjectHost,
      },
      contentRequest,
    );
    if (privacy !== null) return privacy;
    // 개인정보 노출 점검 (메뉴 권한)
    const exposure = routeExposure(world.exposure, contentRequest, world.account.displayName);
    if (exposure !== null) return exposure;

    // 처리방침·내부 관리계획, 사이트 설정, AI 크롤러, 옛 주소 연결
    const siteReply = routeSite(
      world.siteOps,
      {
        superAdmin: world.account.superAdmin,
        me: { id: 1 },
        requireReauth: reviewHost.requireReauth,
        ai: aiSettingsHost(world.ai),
        accessNoticeDecided: world.retention.accessResponse.choice !== 'UNDECIDED',
      },
      contentRequest,
    );
    if (siteReply !== null) return siteReply;
    // 파는 사이트의 사업자 정보
    const salesReply = routeSales(
      world.sales,
      world.siteOps.legal.sales,
      { ...salesHost(world), requireReauth },
      contentRequest,
    );
    if (salesReply !== null) return salesReply;

    // 여기부터는 재인증이 필요하다
    const manage = /^\/api\/admin\/(?:accounts|roles)(?:\/|$)/.test(path);
    const mine = path.startsWith('/api/admin/me/');
    if (manage && !world.account.superAdmin) {
      throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
    }
    if (
      (manage || mine) &&
      (session.reauthAt === null || now - session.reauthAt > REAUTH_SECONDS * 1000)
    ) {
      throw new Problem(403, 'reauth-required', '계속하려면 패스키로 다시 인증해 주세요.');
    }
    if (path.startsWith('/api/admin/accounts')) {
      const reply = manageAccounts(world, worldId, method, path, url, body, origin);
      if (reply !== null) return reply;
    }
    if (key === 'GET /api/admin/dashboard/unassigned-menus') {
      // 대시보드 안내용. 최고관리자 전용이고 재인증을 요구하지 않는다
      if (!meView(world).superAdmin) throw forbidden('최고관리자만 볼 수 있습니다.');
      const granted = grantedOrMarked(world);
      return {
        status: 200,
        body: shownMenus(world)
          .filter((menu) => !granted.has(menu.key))
          .sort(
            (a, b) => Number(b.zone === 'CORE') - Number(a.zone === 'CORE') || a.order - b.order,
          )
          .map(({ key: menuKey, label, group, personalData }) => ({
            key: menuKey,
            label,
            group,
            personalData,
          })),
      };
    }
    if (path.startsWith('/api/admin/roles')) {
      const reply = manageRoles(world, method, path, body);
      if (reply !== null) return reply;
    }
    if (key === 'GET /api/admin/me/login-history') {
      return { status: 200, body: paged(loginHistory(world), url) };
    }
    if (mine && write) {
      const endIfCurrent = (passkey: FakePasskey): string[] => {
        if (session.passkeyId !== passkey.id) return [];
        world.session = null;
        return [`${SESSION_COOKIE}=; Path=/; Max-Age=0`];
      };
      if (key === 'POST /api/admin/me/passkeys/options') {
        if (world.passkeys.length >= 10) {
          throw new Problem(409, 'conflict', '패스키는 10개까지 등록할 수 있습니다.');
        }
        return { status: 200, body: { publicKey: creationOptions(world, host, 'add') } };
      }
      if (key === 'POST /api/admin/me/passkeys/register') {
        return { status: 200, body: passkeyView(world, register(world, body, 'add')) };
      }
      if (key === 'POST /api/admin/me/sessions/terminate-others') {
        const terminated = world.otherSessions;
        world.otherSessions = 0;
        return { status: 200, body: { terminated } };
      }
      if (key === 'POST /api/admin/me/device-link') {
        // 다시 만들면 앞의 링크는 취소된다
        for (const link of world.links.values()) {
          if (link.kind === 'ADD_DEVICE') link.used = true;
        }
        const expiresAt = now + DEVICE_LINK_SECONDS * 1000;
        const value = issueLink(world, worldId, {
          kind: 'ADD_DEVICE',
          emailRequired: false,
          accountId: 1,
          expiresAt,
        });
        return {
          status: 200,
          body: { url: `${origin}/device#${value}`, expiresAt: new Date(expiresAt).toISOString() },
        };
      }
      if (key === 'POST /api/admin/me/recovery-codes/regenerate') {
        world.codeGeneration += 1;
        world.recoveryCodes = recoveryCodes(world.codeGeneration);
        return { status: 200, body: { codes: world.recoveryCodes.map((entry) => entry.code) } };
      }
      if (key === 'POST /api/admin/me/email') {
        const email = text(body, 'email');
        if (!EMAIL.test(email)) throw fieldError('email', '이메일 주소의 형식이 맞지 않습니다.');
        // 지금 주소를 그대로 보내면 확인 메일을 다시 보내는 것이다
        world.account.pendingEmail = email === world.account.email ? null : email;
        sendVerification(world, worldId, 1, email, origin);
        return { status: 202 };
      }
      const match = /^\/api\/admin\/me\/passkeys\/(\d+)(\/suspend|\/resume)?$/.exec(path);
      if (match !== null) {
        const passkey = findPasskey(world, match[1] ?? '');
        if (method === 'PATCH' && match[2] === undefined) {
          const name = text(body, 'name');
          if (name === '') throw fieldError('name', '패스키 이름을 입력해 주세요.');
          passkey.name = name;
          return { status: 200, body: passkeyView(world, passkey) };
        }
        if (method === 'DELETE' && match[2] === undefined) {
          if (world.passkeys.length <= 1) {
            throw new Problem(409, 'conflict', '마지막 패스키는 삭제할 수 없습니다.');
          }
          world.passkeys = world.passkeys.filter((candidate) => candidate !== passkey);
          return { status: 204, cookies: endIfCurrent(passkey) };
        }
        if (method === 'POST' && match[2] === '/suspend') {
          passkey.suspended = true;
          const view = passkeyView(world, passkey);
          return { status: 200, body: view, cookies: endIfCurrent(passkey) };
        }
        if (method === 'POST' && match[2] === '/resume') {
          passkey.suspended = false;
          return { status: 200, body: passkeyView(world, passkey) };
        }
      }
    }
    throw notFound();
  }

  /** 세션 쿠키를 지금 상태에 맞춘다(상태를 바꾼 뒤, 처음 온 브라우저) */
  const sessionCookie = (world: World) =>
    world.session === null
      ? `${SESSION_COOKIE}=; Path=/; Max-Age=0`
      : `${SESSION_COOKIE}=${world.session.id}; Path=/; HttpOnly; SameSite=Lax`;

  return async function handle(
    request: IncomingMessage,
    response: ServerResponse,
    next: () => void,
  ): Promise<void> {
    const url = new URL(request.url ?? '/', 'http://fake.invalid');
    const path = url.pathname;
    // 관리자 화면의 테마 스타일도 가짜 서버가 준다: 관리자 주소 아래의 파일이다
    const themeStylesheet = path.endsWith(`/${ADMIN_THEME_STYLESHEET}`);
    if (!path.startsWith('/api/') && !path.startsWith('/__fake/') && !themeStylesheet) {
      next();
      return;
    }
    const hostHeader = request.headers.host ?? 'localhost';
    const host = hostHeader.replace(/:\d+$/, '');
    const origin = `http://${hostHeader}`;
    const cookies = readCookies(request);
    const method = request.method ?? 'GET';
    const contentType = request.headers['content-type'] ?? '';
    const multipart = contentType.startsWith('multipart/form-data');
    const raw = method === 'GET' || method === 'HEAD' ? Buffer.alloc(0) : await readRaw(request);
    const body = multipart ? {} : parseJson(raw);
    const form = multipart ? await readMultipart(raw, contentType) : null;
    let worldId = cookies.get(WORLD_COOKIE);
    const setCookies: string[] = [];
    // 링크의 토큰을 들고 온 다른 브라우저(새 기기)는 그 링크를 만든 쪽의 상태로 잇는다
    const owner = typeof body['token'] === 'string' ? linkOwners.get(body['token']) : undefined;
    if (owner !== undefined && owner !== worldId && worlds.has(owner) && path.startsWith('/api/')) {
      worldId = owner;
      setCookies.push(`${WORLD_COOKIE}=${worldId}; Path=/; HttpOnly; SameSite=Lax`);
    }
    if (worldId === undefined || !worlds.has(worldId)) {
      worldId = token();
      const created = createWorld(site);
      worlds.set(worldId, created);
      setCookies.push(`${WORLD_COOKIE}=${worldId}; Path=/; HttpOnly; SameSite=Lax`);
      setCookies.push(sessionCookie(created));
      // 처음 온 브라우저의 이 요청은 방금 만든 세션으로 본다
      if (created.session !== null) cookies.set(SESSION_COOKIE, created.session.id);
    }
    const world = worlds.get(worldId) ?? createWorld(site);

    let reply: Reply;
    let problem: Problem | null = null;
    try {
      if (path === '/__fake/world' && method === 'POST') {
        const patched = applyPatch(world, body);
        worlds.set(worldId, patched);
        const invite = (body as FakeWorldPatch).memberInvite;
        if (invite !== undefined) {
          applyMemberPatch(
            patched.member,
            { memberInvite: invite },
            {
              origin,
              token,
              sendMail: (to, subject, lines) => {
                sendMail(patched, to, subject, lines);
              },
            },
          );
        }
        reply = { status: 204, cookies: [sessionCookie(patched)] };
      } else if (themeStylesheet) {
        reply = {
          status: 200,
          raw: {
            contentType: 'text/css; charset=utf-8',
            data: fakeAdminThemeStylesheet(world.features),
          },
        };
      } else {
        reply =
          (path.startsWith('/__fake/') ? routeFakeAsset(world.content, method, path) : null) ??
          route(world, worldId, request, url, host, origin, cookies, body, form);
      }
    } catch (error) {
      if (!(error instanceof Problem)) throw error;
      problem = error;
      reply = {
        status: error.status,
        body: {
          type: 'about:blank',
          title: error.code,
          status: error.status,
          detail: error.detail,
          code: error.code,
          ...error.extra,
        },
      };
    }
    response.statusCode = reply.status;
    response.setHeader('Cache-Control', 'no-store');
    const allCookies = [...setCookies, ...(reply.cookies ?? [])];
    if (allCookies.length > 0) response.setHeader('Set-Cookie', allCookies);
    for (const [name, value] of Object.entries({ ...reply.headers, ...problem?.headers })) {
      response.setHeader(name, value);
    }
    if (reply.raw !== undefined) {
      response.setHeader('Content-Type', reply.raw.contentType);
      response.end(reply.raw.data);
      return;
    }
    if (reply.body === undefined) {
      response.end();
      return;
    }
    response.setHeader(
      'Content-Type',
      problem === null ? 'application/json' : 'application/problem+json',
    );
    response.end(JSON.stringify(reply.body));
  };
}

/** 가짜 관리자 API를 개발 서버와 미리보기 서버에 끼우는 Vite 플러그인. */
export function fakeAdminApi(options: FakeAdminApiOptions = {}): Plugin {
  const handle = createHandler(options.site ?? 'styleguide');
  const middleware = (request: IncomingMessage, response: ServerResponse, next: () => void) => {
    handle(request, response, next).catch((error: unknown) => {
      response.statusCode = 500;
      response.end(String(error));
    });
  };
  return {
    name: 'kasl-fake-admin-api',
    configureServer(server) {
      server.middlewares.use(middleware);
    },
    configurePreviewServer(server) {
      server.middlewares.use(middleware);
    },
  };
}
