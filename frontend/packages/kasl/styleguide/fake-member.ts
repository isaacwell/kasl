import { REPORT_REASONS } from '../src/moderation/api.ts';
import {
  type MemberConsentOption,
  type MemberExtensionField,
  type MemberExtensionOption,
  type MemberSignupMode,
  type MemberStatus,
  type MemberUnder14,
} from '../src/member/types.ts';
import type { components as ModerationComponents } from '../src/moderation/generated/schema.ts';
import type { components } from '../src/member/generated/schema.ts';
import type { FakeForm, ImageDescription } from './fake-content.ts';
import { Problem, type Reply, fieldError, notFound } from './fake-http.ts';
import {
  type FakeMemberPost,
  type MorePatch,
  applyMorePatch,
  maskEmail,
  needsTwoStep,
  notActive,
  removeMember,
  requireTwoStep,
  suspendedReply,
  takeChallenge,
  twoStepMember,
  twoStepMethods,
  twoStepRequired,
  createPosts,
  routeMemberAuthMore,
  routeMemberMore,
} from './fake-member-more.ts';

/*
 * 회원 모듈(`kasl-member`)의 가짜 백엔드: 공개 화면이 부르는 `/api/member/**`와 신고 접수(`POST /api/public/reports`).
 * 메일은 가짜 서버가 쌓아 두고(`GET /__fake/mails`), 링크의 토큰은 `#` 뒤에, 인증 코드는 본문의 `인증 코드: 123456` 줄에 있다. 견본 데이터의 주소는 모두 `example.com`이다.
 * 관리자 API(회원 관리, 신고 처리, 유출 통지)는 `fake-member-admin.ts`, 패스키·소셜·본인인증·회원 업로드와
 * 데모의 회원 글 견본은 `fake-member-more.ts`에 있다. 셋이 이 파일의 상태(`MemberState`)를 함께 쓴다.
 */

/** 응답의 모양은 백엔드 명세에서 만든 타입으로 검사한다: 가짜가 실제와 벌어지면 컴파일되지 않는다 */
type Api = components['schemas'];
/** 신고의 모양은 신고 모듈(kasl-moderation)의 명세에 있다 */
type CoreApi = ModerationComponents['schemas'];

/** 개발 환경의 회원 세션 쿠키 (운영은 `__Host-KASL-MEMBER`) */
export const MEMBER_COOKIE = 'KASL-MEMBER';
/** 처음부터 있는 견본 회원 */
export const FAKE_MEMBER_EMAIL = 'member@example.com';
export const FAKE_MEMBER_PASSWORD = 'Correct-Horse-Battery-1';

const IDLE_MS = 60 * 60_000;
const DAY = 86_400_000;
const PASSWORD_MIN = 15;
const PASSWORD_MAX = 128;
const POLICY_VERSION = 2;
const REPORT_TARGET = 'member-post';

export interface FakeMember {
  id: number;
  version: number;
  statusChangedAt: number;
  /** 정지한 시각. 정지 중이 아니면 null */
  suspendedAt: number | null;
  /** 복원 뒤 이메일이 이전 값으로 돌아가 정지됐다: 본인 확인 전에는 탈퇴·삭제의 화면도 열지 않는다 */
  identityCheck?: boolean;
  lockedUntil: number | null;
  /** 2단계 로그인을 켠 시각. 사용하지 않으면 없거나 null */
  twoStepAt?: number | null;
  /** 데모의 동호회 게시판에 새 글이 등록되면 메일로 알려 달라고 했는지 */
  postNotice?: boolean;
  emailVerifiedAt: number;
  passkeys: {
    id: number;
    name: string;
    credentialId: string;
    createdAt: number;
    lastUsedAt: number | null;
  }[];
  social: { provider: string; linkedAt: number }[];
  identity: { provider: string; verifiedAt: number; name: string | null; di: string } | null;
  /** 올린 이미지: 파일 id → 크기와 미리보기 */
  uploads: Map<
    string,
    { sizeBytes: number; url: string; width: number; height: number; alt: string }
  >;
  email: string;
  password: string;
  nickname: string;
  locale: string;
  status: MemberStatus;
  createdAt: number;
  lastLoginAt: number | null;
  policyVersion: number;
  /** 가입할 때 동의한 이용약관의 버전과 시각 */
  termsVersion: number;
  termsAgreedAt: number;
  /** 바뀐 약관에 다시 동의하기 전에 동의했던 버전과 시각. 뒤의 버전부터 나오고 마지막이 가입할 때의 것이다 */
  termsPrevious: { version: number; agreedAt: number }[];
  /** 동의한 항목 → 동의한 시각 */
  consents: Map<string, number>;
  extensions: Record<string, Record<string, unknown> | null>;
  /** "아동 가입"(보호자가 동의함)과 "만 14세가 되었습니다"로 바꾼 시각. 아동 가입이 아니면 null */
  child: { consentedAt: number; turned14At: number | null; basis: 'signup' | 'restore' } | null;
  /** "만 14세 미만 확인됨"의 보호자 동의 기한. 표시되지 않았으면 null */
  guardianDeadline: number | null;
}

type TokenKind = 'reset' | 'invite';

/** 시작한 보호자 본인인증(하나만 둔다, 10분) */
interface FakeGuardianRequest {
  purpose: 'SIGNUP' | 'RESTORE' | 'CONSENT';
  provider: string;
  memberId: number | null;
  item: string | null;
  expiresAt: number;
}

/** 인증 코드의 용도: 가입, 이메일 변경, 로그인의 두 번째 확인, 2단계 로그인 설정 */
/** 로그인한 회원이 한 번 더 확인하고 하려는 일 */
type SecondCheckAction =
  'TWO_STEP_ENABLE' | 'TWO_STEP_DISABLE' | 'PASSKEY_REGISTER' | 'EMAIL_CHANGE' | 'WITHDRAW';
type CodePurpose = 'SIGNUP' | 'EMAIL_CHANGE' | 'LOGIN' | `CHECK:${SecondCheckAction}`;

const SECOND_CHECK_SUBJECTS: Record<SecondCheckAction, string> = {
  TWO_STEP_ENABLE: '2단계 로그인을 활성화하는 인증 코드',
  TWO_STEP_DISABLE: '2단계 로그인을 비활성화하는 인증 코드',
  PASSKEY_REGISTER: '패스키를 등록하는 인증 코드',
  EMAIL_CHANGE: '이메일을 변경하는 인증 코드',
  WITHDRAW: '회원 탈퇴를 확인하는 인증 코드',
};

/** 보낸 인증 코드. 이 가짜는 브라우저가 하나라 용도마다 하나만 둔다(실제 서버는 세션마다 하나) */
interface FakeCode {
  email: string;
  code: string;
  expiresAt: number;
  attempts: number;
  /** 만든 시각. 연장해도 이때부터 100분(기한의 10배, KWCAG 6.2.1)을 넘지 않는다 */
  createdAt: number;
  /** 기한을 늘린 횟수(10번까지) */
  extensions: number;
  /** 가입 코드를 맞힌 뒤 가입을 마쳐야 하는 기한. 맞히기 전이면 null */
  verifiedUntil: number | null;
  /** 가입 코드를 맞힌 시각. 확인된 상태를 늘려도 이때부터 300분(기한의 10배, KWCAG 6.2.1)을 넘지 않는다 */
  verifiedAt: number | null;
  /** 확인된 상태를 늘린 횟수(10번까지) */
  verifiedExtensions: number;
  locale: string;
}

interface FakeToken {
  kind: TokenKind;
  memberId: number | null;
  email: string;
  expiresAt: number;
}

/** 불법촬영물 등의 세부 사유 */
const ILLEGAL_KINDS = [
  'NONCONSENSUAL_FILMING',
  'NONCONSENSUAL_DISTRIBUTION',
  'SYNTHETIC_MEDIA',
  'SYNTHETIC_MEDIA_DISTRIBUTION',
  'CHILD_SEXUAL_EXPLOITATION',
] as const satisfies CoreApi['ReportView']['illegalKinds'];

/** 신고 하나 (`ReportView`와 같은 칸) */
export interface FakeReport {
  id: number;
  targetType: string;
  targetId: number;
  reason: CoreApi['ReportView']['reason'];
  illegalKinds: CoreApi['ReportView']['illegalKinds'];
  detail: string | null;
  reporter: 'MEMBER' | 'GUEST';
  /** 정식 신고서를 받았는지 */
  formal: boolean;
  status: 'OPEN' | 'BLOCKED' | 'REMOVED' | 'DISMISSED' | 'RESTORED';
  autoBlocked: boolean;
  /** 접수하면서 가리지 않은 까닭. 없으면 null로 답한다 */
  autoBlockSkipped?: CoreApi['ReportView']['autoBlockSkipped'];
  measureUntil: number | null;
  handledByName: string | null;
  handledAt: number | null;
  handleNote: string | null;
  createdAt: number;
  version: number;
  /** 신고의무 기관의 성착취물 신고라서 삭제할 때 수사기관 신고 기록을 꼭 받는지 */
  investigatorRequired?: boolean;
  /** 수사기관에 신고한 기록 */
  investigatorReport?: { reportedOn: string; agency: string; receipt: string | null } | null;
  /** 다른 사유로 접수된 신고를 처리 중에 불법촬영물등으로 표시한 시각 */
  illegalMarkedAt?: number | null;
  /** 위원회에 심의를 요청한 기록과 결과 */
  review?: CoreApi['ReportView']['review'];
  /** 처리한 순서대로의 이력. 없으면 비어 있다 */
  history?: CoreApi['ReportView']['history'];
}

/** 불법촬영물등 신고인지: 접수 사유이거나 처리 중에 표시했다 */
export function illegalReport(report: FakeReport): boolean {
  return report.reason === 'ILLEGAL_FILMING' || (report.illegalMarkedAt ?? null) !== null;
}

/** 세부 사유의 이름 */
export const FAKE_ILLEGAL_KINDS = ILLEGAL_KINDS;

export interface FakeInvite {
  id: number;
  email: string;
  locale: string;
  createdAt: number;
  expiresAt: number;
  token: string;
}

export interface MemberState {
  /** 시행 중인 처리방침이 없어 가입·개인정보를 받는 양식·비회원 댓글을 받지 않는지. 요청마다 가짜 서버가 처리방침 상태로 맞춘다 */
  privacyPolicyPending: boolean;
  /** 가입할 때 동의를 받는 이용약관. 시행 중인 약관이 없으면 null(가입을 받지 않는다). 요청마다 가짜 서버가 약관 상태로 맞춘다 */
  signupTerms: { version: number; effectiveFrom: string } | null;
  /** 회원에게 다시 동의받아야 하는 마지막 약관 버전(없으면 0). 요청마다 이용약관의 상태에서 받는다 */
  termsReconsentVersion: number;
  /** 시행 예정인 불리한 약관 변경(문서 쪽에서 옮겨 온다) */
  upcomingAdverseTerms: { version: number; effectiveFrom: string } | null;
  signupMode: MemberSignupMode;
  /** 만 14세 미만의 가입 (`kasl.member.under-14`). 법정대리인 동의는 본인인증 업체가 있어야 받는다 */
  under14: MemberUnder14;
  /** 시작한 보호자 본인인증 */
  guardianRequest: FakeGuardianRequest | null;
  /** 이 브라우저에서 보호자가 가입에 동의한 시각(30분 유효). 없으면 null */
  guardianSignupAt: number | null;
  /** "만 14세 미만 확인됨" 계정이 이 브라우저에서 비밀번호를 맞혔다(보호자 동의 화면만 쓸 수 있다) */
  guardianRestoreFor: number | null;
  /** 이용이 정지된 회원이 이 브라우저에서 로그인 수단을 확인했다(자기 글 삭제와 탈퇴만 할 수 있는 15분의 표) */
  suspendedFor: number | null;
  /** 2단계 로그인을 사용하는 회원이 첫 확인을 마쳤다(두 번째 확인만 할 수 있는 표) */
  twoStep: { memberId: number; firstStep: 'password' | 'social' } | null;
  /** 사이트가 로그인 유지를 제공하는지 (`kasl.member.keep-login.enabled`) */
  keepLoginEnabled: boolean;
  members: FakeMember[];
  tokens: Map<string, FakeToken>;
  /** 보낸 인증 코드(용도마다 하나) */
  codes: Map<CodePurpose, FakeCode>;
  session: { id: string; memberId: number; lastActivityAt: number } | null;
  reports: FakeReport[];
  /** 이 브라우저가 접수한 신고 수(IP별 10분에 5건의 횟수 제한을 흉내 낸다) */
  reportsReceived: number;
  nextReportId: number;
  /** 신고 화면에 국외 이전을 안내하는지 */
  reportTransfers: boolean;
  invites: FakeInvite[];
  nextInviteId: number;
  /** 데모의 회원 글 견본 */
  posts: FakeMemberPost[];
  nextPostId: number;
  nextPasskeyId: number;
  /** 패스키 등록·로그인이 기다리는 challenge */
  passkeyChallenge: string | null;
  /** 시작한 본인인증 요청(하나만 둔다. 10분, 꺼내는 순간 지운다) */
  identityRequest: {
    provider: string;
    memberId: number;
    requestId: string;
    expiresAt: number;
  } | null;
  /** 소셜 로그인·연결이 기다리는 state */
  socialPending: { provider: string; state: string; purpose: 'login' | 'link' } | null;
  /** 이 사이트가 쓰는 소셜 제공자와 본인인증 업체(비었으면 쓰지 않는 사이트) */
  socialProviders: string[];
  identityProviders: string[];
  /** 회원 업로드: 꺼 둔 사이트면 null */
  upload: { quotaBytes: number; maxFileBytes: number } | null;
  /** 점검 알림에 회원 모듈의 알림(승인 대기, 신고)을 낼지 */
  alerts: boolean;
  /** 내 정보의 열람 안내에 견본 제공 기록과 안내 문구를 보일지 */
  accessInfo: boolean;
  /** 운영 주체가 이용·제공 내역을 정보주체에게 알릴 의무가 있다고 답했는지 */
  usageNoticeApplies: boolean;
  /** 통지를 거부한 회원: 회원 id → 적은 시각, 받은 길, 관리자가 대신 적었으면 받은 날 */
  usageNoticeRefusals: Map<
    number,
    { refusedAt: number; method: string; receivedOn: string | null }
  >;
  /** 회원에게 이메일로 보낸 이용·제공 내역 통지(마지막 것이 맨 뒤) */
  usageNoticesSent: { id: number; recordedAt: string; recipientCount: number }[];
  nextId: number;
}

export interface FakeMemberPatch extends MorePatch {
  /** 다른 관리자가 그 회원을 먼저 바꾼 상황(버전이 올라간다) */
  touchMember?: number;
  /** 다른 관리자가 그 신고를 먼저 처리한 상황(버전이 올라간다) */
  touchReport?: number;
  /** 시행 중인 처리방침에 신고한 사람의 정보에 닿는 국외 이전(해외 서버)이 있는 상황 */
  reportTransfers?: boolean;
  /** 점검 알림에 회원 모듈의 알림(승인 대기, 신고)을 낸다 */
  memberAlerts?: boolean;
  memberSignupMode?: MemberSignupMode;
  /** 만 14세 미만의 가입(`kasl.member.under-14`). 법정대리인 동의를 받으려면 `memberIdentity`도 켠다 */
  memberUnder14?: MemberUnder14;
  /** 견본 회원을 "아동 가입"으로 둔다(만 14세 전) */
  memberChild?: boolean;
  /** 사이트가 로그인 유지를 끈 상황(`kasl.member.keep-login.enabled: false`) */
  memberKeepLogin?: boolean;
  /** 견본 회원의 처리방침 확인을 옛 버전으로 둔다(다시 확인이 필요한 상황) */
  memberReconsent?: boolean;
  /** 견본 회원이 불리하게 바뀐 약관에 이미 다시 동의한 상황: 다시 동의한 버전들. `terms: 'adverse'`(버전 2까지)·`'adverse-again'`(3까지)과 함께 쓴다 */
  memberTermsReagreed?: readonly number[];
  /** 이 주소로 초대를 보낸 상황. 초대 메일이 가짜 서버의 메일에 쌓인다 */
  memberInvite?: string;
  /** 견본 회원의 상태를 바꾼다(정지, 승인 대기) */
  memberStatus?: MemberStatus;
  /** 견본 회원이 2단계 로그인을 사용하는 상황 */
  memberTwoStep?: boolean;
  /** 견본 회원을 복원 뒤 본인 확인이 필요한 정지로 둔다 */
  memberIdentityCheck?: boolean;
  /** 정지된 회원의 화면을 쓸 수 있는 15분이 지난 상황 */
  memberSuspendedEnded?: boolean;
  /** 회원 세션의 마지막 활동을 이만큼 전으로 둔다(만료 예고) */
  memberIdleSeconds?: number;
  /** 내 정보에 본인에게 보이기로 고른 제공 기록 하나와 열람 요구에 답변할 때 넣는 안내 문구가 있는 상황 */
  memberAccessInfo?: boolean;
  /**
   * 사이트가 이용·제공 내역 통지 대상인 상황. 내 정보와 회원 상세에 구역이 보이고, 메일의 받지 않기 링크
   * (`/member/usage-notice#fake-usage-<회원 id>`)를 쓸 수 있다
   */
  memberUsageNotice?: boolean;
  /**
   * 신고 2번을 성착취물 신고로 둔다. 사이트가 아청법 신고의무 기관이면(`legal: 'child-protection'`과 함께 쓴다)
   * 삭제할 때 수사기관 신고 기록을 꼭 받는다
   */
  memberCseReport?: boolean;
}

export interface MemberHost {
  origin: string;
  /** 패스키의 RP ID(포트 없는 호스트 이름) */
  rpId: string;
  cookies: Map<string, string>;
  sendMail: (to: string, subject: string, lines: string[]) => void;
  token: () => string;
  /** 신고서의 정보가 심의 요청 때 위원회에 전달될 수 있는 사이트인지(부가통신사업자) */
  reviewProvision: boolean;
  /** 회원 글의 본문을 검사해 저장할 값으로 (`MemberBodies.save`) */
  saveBody: (
    body: Record<string, unknown>,
    before: ImageDescription[],
    isOwn: (fileId: string) => boolean,
  ) => { html: string; images: ImageDescription[] };
  /** 회원 글의 출력본 (`MemberBodies.render`) */
  renderBody: (html: string, images: ImageDescription[]) => string;
  /** 올린 이미지의 이름 */
  fileName: (fileId: string) => string;
  /** 본문에 넣을 수 있는 동영상 출처 */
  videoProviders: Api['MemberVideoProvider'][];
  /** 이미지를 파일 저장소에 올린다(관리자의 이미지 올리기와 같은 검사). 거부는 `Problem`으로 던진다 */
  uploadImage: (form: FakeForm | null) => Record<string, unknown>;
  /**
   * 공개되는 글을 저장할 때의 개인정보 노출 검사 (`Exposures.checkWrite`). 확인 없이 보낸 글에 노출 후보가 있으면
   * 422 `exposure-warning`을 던지고, 확인하고 보냈으면 저장한 뒤 부를 함수를 돌려준다(점검 목록에 올린다). 없으면 null
   */
  checkExposure: (
    type: string,
    fields: Record<string, string>,
  ) => ((id: number, title: string) => void) | null;
}

export interface MemberRequest {
  method: string;
  path: string;
  url: URL;
  body: Record<string, unknown>;
  form: FakeForm | null;
}

/** 견본 회원 한 사람. 주소는 모두 `example.com`이다 */
function sample(
  id: number,
  name: string,
  nickname: string,
  status: MemberStatus,
  now: number,
  change: Partial<FakeMember> = {},
): FakeMember {
  const createdAt = now - (50 - id * 9) * DAY;
  return {
    id,
    version: 0,
    email: `${name}@example.com`,
    password: FAKE_MEMBER_PASSWORD,
    nickname,
    locale: 'ko',
    status,
    createdAt,
    statusChangedAt: createdAt,
    suspendedAt: null,
    lockedUntil: null,
    emailVerifiedAt: createdAt + 60_000,
    lastLoginAt: status === 'ACTIVE' ? now - id * 2 * DAY : null,
    policyVersion: POLICY_VERSION,
    termsVersion: 1,
    termsAgreedAt: createdAt,
    termsPrevious: [],
    consents: new Map(),
    extensions: {},
    passkeys: [],
    social: [],
    identity: null,
    uploads: new Map(),
    child: null,
    guardianDeadline: null,
    ...change,
  };
}

/** 상태 줄과 버튼에 쓰는 짧은 이름. 가입 화면은 문구(`label`)만 받는다 */
const CONSENT_NAMES: Record<string, string> = {
  interest: '관심 분야 수집·이용',
  'sensitive-profile': '민감정보(직분) 수집·이용',
  'provision-1': '개인정보 제3자 제공(데모손해보험)',
};

const CONSENTS: MemberConsentOption[] = [
  {
    item: 'interest',
    label: '관심 분야 수집·이용',
    version: '1',
    provision: null,
  },
  {
    item: 'sensitive-profile',
    label: '민감정보(직분)의 수집·이용에 동의합니다.',
    version: '1',
    provision: null,
  },
  // 제공받는 자 목록에서 만든 동의 항목: 다섯 사항을 함께 보인다
  {
    item: 'provision-1',
    label:
      '개인정보 제3자 제공 동의: 데모손해보험에 아래와 같이 개인정보를 제공하는 데 동의합니다.',
    version: '1',
    provision: {
      recipient: '데모손해보험',
      contact: '고객지원팀 1588-0000',
      purpose: '회원 대상 상해보험 가입',
      items: '이름, 생년월일, 휴대전화번호',
      retention: '보험 계약 종료 뒤 5년',
      refusalDisadvantage:
        '동의하지 않을 수 있으며, 동의하지 않아도 회원 가입과 이용에 불이익이 없습니다.',
    },
  },
];

const consentName = (consent: MemberConsentOption): string =>
  CONSENT_NAMES[consent.item] ?? consent.label;

/** 부가 정보의 칸. 적지 않은 것은 선택으로 받는 한 줄 글의 값이다 */
function extensionField(
  field: Pick<MemberExtensionField, 'name' | 'label'> & Partial<MemberExtensionField>,
): MemberExtensionField {
  return {
    sensitive: false,
    required: false,
    requiredToSave: false,
    type: 'TEXT',
    options: [],
    maxLength: null,
    min: null,
    max: null,
    ...field,
  };
}

const EXTENSIONS: MemberExtensionOption[] = [
  {
    key: 'profile',
    requiredAtSignup: false,
    sensitiveConsent: 'sensitive-profile',
    fields: [
      extensionField({ name: 'affiliation', label: '소속', maxLength: 50 }),
      extensionField({
        name: 'region',
        label: '활동 지역',
        type: 'SELECT',
        options: [
          { value: 'SEOUL', label: '서울' },
          { value: 'BUSAN', label: '부산' },
        ],
      }),
      extensionField({ name: 'joinedOn', label: '활동을 시작한 날', type: 'DATE' }),
      extensionField({ name: 'term', label: '기수', type: 'NUMBER', min: 1, max: 99 }),
      extensionField({ name: 'mentor', label: '새 회원 안내를 맡을 수 있음', type: 'CHECKBOX' }),
      extensionField({ name: 'intro', label: '소개', type: 'MULTILINE', maxLength: 200 }),
      extensionField({ name: 'position', label: '직분', sensitive: true, maxLength: 50 }),
    ],
  },
];

function report(
  id: number,
  targetId: number,
  reason: FakeReport['reason'],
  createdAt: number,
  change: Partial<FakeReport> = {},
): FakeReport {
  return {
    id,
    targetType: REPORT_TARGET,
    targetId,
    reason,
    illegalKinds: [],
    detail: null,
    reporter: 'GUEST',
    formal: false,
    status: 'OPEN',
    autoBlocked: false,
    measureUntil: null,
    handledByName: null,
    handledAt: null,
    handleNote: null,
    createdAt,
    version: 0,
    ...change,
  };
}

export function createMember(now: number = Date.now()): MemberState {
  return {
    privacyPolicyPending: false,
    signupTerms: null,
    termsReconsentVersion: 0,
    upcomingAdverseTerms: null,
    signupMode: 'OPEN',
    under14: 'BLOCK',
    guardianRequest: null,
    guardianSignupAt: null,
    guardianRestoreFor: null,
    suspendedFor: null,
    twoStep: null,
    keepLoginEnabled: true,
    members: [
      sample(1, 'member', '김회원', 'ACTIVE', now, {
        createdAt: now - 40 * DAY,
        lastLoginAt: now - 2 * DAY,
        consents: new Map([['interest', now - 40 * DAY]]),
        extensions: { profile: { affiliation: '데모 독서회', position: null } },
      }),
      sample(2, 'lee.wait', '이대기', 'APPROVAL_PENDING', now, {
        extensions: { profile: { affiliation: '중앙 지회', position: '총무' } },
        consents: new Map([['sensitive-profile', now - 30 * DAY]]),
      }),
      sample(3, 'park.stop', '박정지', 'SUSPENDED', now, {
        statusChangedAt: now - 3 * DAY,
        suspendedAt: now - 3 * DAY,
      }),
      sample(4, 'choi.new', '최새내기', 'ACTIVE', now, { createdAt: now - 3_600_000 }),
      sample(5, 'jung.lock', '정잠김', 'ACTIVE', now, { lockedUntil: now + 20 * 60_000 }),
    ],
    tokens: new Map(),
    codes: new Map(),
    session: null,
    reports: [
      report(1, 2, 'RIGHTS_INFRINGEMENT', now - 5 * 3_600_000, {
        detail: '제 사진을 허락 없이 올렸습니다.',
        reporter: 'MEMBER',
      }),
      report(2, 3, 'ILLEGAL_FILMING', now - 2 * 3_600_000, {
        status: 'BLOCKED',
        autoBlocked: true,
      }),
      report(3, 4, 'SPAM', now - 12 * DAY, {
        status: 'BLOCKED',
        measureUntil: now - 2 * DAY,
        handledByName: '김관리',
        handledAt: now - 12 * DAY + 3_600_000,
        handleNote: '광고인지 확인하는 동안 가립니다.',
        version: 1,
      }),
      report(4, 5, 'ABUSE', now - 20 * DAY, {
        status: 'DISMISSED',
        handledByName: '김관리',
        handledAt: now - 19 * DAY,
        handleNote: '욕설로 보기 어렵습니다.',
        version: 1,
      }),
      report(5, 6, 'RIGHTS_INFRINGEMENT', now - 3 * DAY, {
        status: 'REMOVED',
        handledByName: '김관리',
        handledAt: now - 3 * DAY + 3_600_000,
        handleNote: '권리침해가 맞습니다.',
        version: 1,
      }),
    ],
    reportsReceived: 0,
    nextReportId: 6,
    reportTransfers: false,
    invites: [
      {
        id: 1,
        email: 'guest.one@example.com',
        locale: 'ko',
        createdAt: now - 2 * DAY,
        expiresAt: now + 5 * DAY,
        token: 'seed-invite-1',
      },
    ],
    nextInviteId: 2,
    posts: createPosts(now),
    nextPostId: 8,
    nextPasskeyId: 1,
    passkeyChallenge: null,
    identityRequest: null,
    socialPending: null,
    socialProviders: [],
    identityProviders: [],
    upload: null,
    alerts: false,
    accessInfo: false,
    usageNoticeApplies: false,
    usageNoticeRefusals: new Map(),
    usageNoticesSent: [],
    nextId: 6,
  };
}

/** `host`가 있어야 메일을 보낼 수 있다(초대). 없으면 초대는 건너뛴다 */
export function applyMemberPatch(
  state: MemberState,
  patch: FakeMemberPatch,
  host?: Pick<MemberHost, 'origin' | 'sendMail' | 'token'>,
): void {
  const [sample] = state.members;
  applyMorePatch(state, patch);
  if (patch.reportTransfers !== undefined) state.reportTransfers = patch.reportTransfers;
  if (patch.memberAlerts !== undefined) state.alerts = patch.memberAlerts;
  for (const member of state.members) if (member.id === patch.touchMember) member.version += 1;
  for (const item of state.reports) if (item.id === patch.touchReport) item.version += 1;
  if (patch.memberSignupMode !== undefined) state.signupMode = patch.memberSignupMode;
  if (patch.memberUnder14 !== undefined) state.under14 = patch.memberUnder14;
  if (patch.memberKeepLogin !== undefined) state.keepLoginEnabled = patch.memberKeepLogin;
  if (patch.memberReconsent === true && sample !== undefined) sample.policyVersion = 1;
  for (const version of patch.memberTermsReagreed ?? []) {
    if (sample !== undefined) agreeTermsAgain(sample, version, Date.now());
  }
  if (patch.memberStatus !== undefined && sample !== undefined) {
    sample.status = patch.memberStatus;
    // "만 14세 미만 확인됨"은 기한(5일)과 함께 둔다
    sample.guardianDeadline =
      patch.memberStatus === 'GUARDIAN_REQUIRED' ? Date.now() + 5 * 86_400_000 : null;
  }
  if (patch.memberTwoStep !== undefined && sample !== undefined) {
    sample.twoStepAt = patch.memberTwoStep ? Date.now() - 86_400_000 : null;
  }
  if (patch.memberIdentityCheck === true && sample !== undefined) {
    sample.status = 'SUSPENDED';
    sample.suspendedAt = Date.now();
    sample.identityCheck = true;
  }
  if (patch.memberSuspendedEnded === true) state.suspendedFor = null;
  if (patch.memberChild === true && sample !== undefined) {
    sample.child = { consentedAt: Date.now() - 30 * 86_400_000, turned14At: null, basis: 'signup' };
  }
  if (patch.memberAccessInfo !== undefined) state.accessInfo = patch.memberAccessInfo;
  if (patch.memberUsageNotice !== undefined) state.usageNoticeApplies = patch.memberUsageNotice;
  if (patch.memberCseReport === true) {
    const cse = state.reports.find((item) => item.id === 2);
    if (cse !== undefined) {
      cse.illegalKinds = ['CHILD_SEXUAL_EXPLOITATION'];
      cse.investigatorRequired = true;
    }
  }
  if (patch.memberIdleSeconds !== undefined && state.session !== null) {
    state.session.lastActivityAt = Date.now() - patch.memberIdleSeconds * 1000;
  }
  if (patch.memberInvite !== undefined && host !== undefined) {
    const token = host.token();
    state.tokens.set(token, {
      kind: 'invite',
      memberId: null,
      email: patch.memberInvite,
      expiresAt: Date.now() + 7 * 86_400_000,
    });
    host.sendMail(patch.memberInvite, '[데모문화재단] 회원 초대', [
      '아래 링크에서 가입해 주세요.',
      `${host.origin}/member/invite#${token}`,
    ]);
  }
}

export function iso(at: number): string;
export function iso(at: number | null): string | null;
export function iso(at: number | null): string | null {
  return at === null ? null : new Date(at).toISOString();
}
/** 선택 수집 항목과 부가 정보의 틀. 관리자의 회원 상세가 같은 것을 쓴다 */
export const memberConsents = (): readonly (MemberConsentOption & { name: string })[] =>
  CONSENTS.map((consent) => ({ ...consent, name: consentName(consent) }));
export const memberExtensions = (): readonly MemberExtensionOption[] => EXTENSIONS;
const text = (value: unknown) => (typeof value === 'string' ? value : '');
const loginFailed = () => new Problem(401, 'login-failed', '이메일이나 비밀번호가 맞지 않습니다.');
const unauthenticated = () => new Problem(401, 'unauthenticated', '로그인이 필요합니다.');

function passwordError(value: string): string | null {
  if (!/^[\x20-\x7e]+$/.test(value))
    return '비밀번호에는 영문, 숫자, 특수문자만 사용할 수 있습니다.';
  if (value.length < PASSWORD_MIN || value.length > PASSWORD_MAX) {
    return `비밀번호는 ${PASSWORD_MIN}~${PASSWORD_MAX}자여야 합니다.`;
  }
  const kinds = [/[a-z]/, /[A-Z]/, /[0-9]/, /[^a-zA-Z0-9]/].filter((kind) => kind.test(value));
  if (kinds.length < 2) return '두 종류 이상의 글자를 섞어 주세요.';
  // 유출된 비밀번호 목록(서버만 안다)의 견본
  if (value === 'Password123456789')
    return '유출된 적이 있는 비밀번호입니다. 다른 비밀번호를 써 주세요.';
  return null;
}

/** 바뀐 약관에 다시 동의한다. 전에 동의한 버전과 시각을 남긴다 */
function agreeTermsAgain(member: FakeMember, version: number, now: number): void {
  member.termsPrevious.unshift({ version: member.termsVersion, agreedAt: member.termsAgreedAt });
  member.termsVersion = version;
  member.termsAgreedAt = now;
}

export const termsAgreementRequired = (state: MemberState, member: FakeMember): boolean =>
  member.termsVersion < state.termsReconsentVersion;

/**
 * 바뀐 이용약관에 아직 동의하지 않은 회원의 요청을 403으로 막는다 (`MemberSessionFilter`, `MemberTermsInterceptor`). 내 정보와
 * 인증, `whileTermsUnagreed`를 붙인 주소(내 것을 보고 지우기, 댓글 알림 설정)는 연다
 */
export function requireTermsAgreed(
  state: MemberState,
  cookies: Map<string, string>,
  method: string,
  path: string,
): void {
  if (!path.startsWith('/api/member/') || /^\/api\/member\/(me|auth)(\/|$)/.test(path)) return;
  if (state.session === null || cookies.get(MEMBER_COOKIE) !== state.session.id) return;
  const memberId = state.session.memberId;
  const member = state.members.find((item) => item.id === memberId);
  if (member === undefined || !termsAgreementRequired(state, member)) return;
  const own =
    path === '/api/member/comments/settings' ||
    path === '/api/member/member-posts/notice' ||
    (method === 'GET' && /^\/api\/member\/(comments|member-posts)\/mine(\/\d+)?$/.test(path)) ||
    (method === 'DELETE' && /^\/api\/member\/(comments|member-posts)\/\d+$/.test(path));
  if (own) return;
  throw new Problem(
    403,
    'terms-agreement-required',
    '변경된 이용약관에 동의한 뒤에 이용할 수 있습니다.',
  );
}

export function meView(state: MemberState, member: FakeMember): Api['MemberMe'] {
  const now = Date.now();
  return {
    id: member.id,
    email: member.email,
    nickname: member.nickname,
    version: member.version,
    locale: member.locale,
    status: member.status,
    createdAt: iso(member.createdAt),
    lastLoginAt: iso(member.lastLoginAt),
    consents: CONSENTS.map((consent) => {
      const agreedAt = member.consents.get(consent.item) ?? null;
      return {
        ...consent,
        name: consentName(consent),
        agreed: agreedAt !== null,
        agreedAt: iso(agreedAt),
        agreedVersion: agreedAt === null ? null : consent.version,
        reconsentRequired: false,
      };
    }),
    terms: {
      currentVersion: state.signupTerms?.version ?? null,
      currentEffectiveFrom: state.signupTerms?.effectiveFrom ?? null,
      agreedVersion: member.termsVersion,
      agreedAt: iso(member.termsAgreedAt),
      agreementRequired: termsAgreementRequired(state, member),
      upcomingAdverse: state.upcomingAdverseTerms,
      previousAgreements: member.termsPrevious.map(({ version, agreedAt }) => ({
        version,
        agreedAt: iso(agreedAt),
      })),
    },
    policy: {
      // 실제 서버는 처리방침의 버전 번호를 글자로 낸다
      agreedVersion: String(member.policyVersion),
      currentVersion: String(POLICY_VERSION),
      reconsentRequired: member.policyVersion < POLICY_VERSION,
    },
    twoStep: {
      enabled: (member.twoStepAt ?? null) !== null,
      enabledAt: iso(member.twoStepAt ?? null),
    },
    child:
      member.child === null
        ? null
        : {
            consentedAt: iso(member.child.consentedAt),
            turned14At: iso(member.child.turned14At),
          },
    session: {
      now: iso(now),
      idleExpiresAt: iso((state.session?.lastActivityAt ?? now) + IDLE_MS),
      // 테스트 화면은 최대 유지 시간(24시간)과 로그인 유지를 흉내 내지 않는다
      maxExpiresAt: iso(now + 24 * 60 * 60_000),
      keepLogin: false,
    },
    extensions: Object.fromEntries(
      EXTENSIONS.map((extension) => [extension.key, member.extensions[extension.key] ?? null]),
    ),
    unreadableExtensions: [],
  };
}

/** 부가 정보의 값을 검사해 저장할 모양으로 돌려준다. 모르는 칸·동의 없는 민감정보는 400 */
function extensionValue(
  key: string,
  value: unknown,
  consented: (item: string) => boolean,
): Record<string, unknown> {
  const extension = EXTENSIONS.find((item) => item.key === key);
  if (extension === undefined || typeof value !== 'object' || value === null) {
    throw fieldError(`extensions.${key}`, '부가 정보를 확인해 주세요.');
  }
  const result: Record<string, unknown> = {};
  for (const [name, entered] of Object.entries(value)) {
    const field = extension.fields.find((item) => item.name === name);
    if (field === undefined) throw fieldError(`extensions.${key}`, '모르는 칸이 있습니다.');
    const path = `extensions.${key}.${name}`;
    const given: unknown = typeof entered === 'string' ? entered.trim() : entered;
    const filled = given !== null && given !== undefined && given !== '';
    if (filled && field.sensitive && !consented(extension.sensitiveConsent ?? '')) {
      throw fieldError('consents', '민감정보를 적으려면 동의가 필요합니다.');
    }
    if (filled && typeof given === 'string') {
      if (field.maxLength !== null && given.length > field.maxLength) {
        throw fieldError(path, `크기가 0에서 ${String(field.maxLength)} 사이여야 합니다`);
      }
      if (field.type === 'DATE' && Number.isNaN(Date.parse(given))) {
        throw fieldError(path, '연도, 월, 일을 모두 입력해 주세요. 달력에 있는 날짜여야 합니다.');
      }
    }
    if (filled && field.type === 'NUMBER' && !Number.isInteger(given)) {
      throw fieldError(path, '소수점 없이 정수로 입력해 주세요.');
    }
    result[name] = filled ? given : null;
  }
  return result;
}

/** 보호자가 체크하는 확인 문구의 버전(서버의 `MemberGuardians.STATEMENT_VERSION`) */
const GUARDIAN_STATEMENT_VERSION = '3';

/** 법정대리인 동의로 만 14세 미만 가입을 받을 수 있는지(설정과 본인인증 업체) */
function guardianAvailable(state: MemberState): boolean {
  return state.under14 === 'GUARDIAN_CONSENT' && state.identityProviders.length > 0;
}

/** 다른 회원이 사용하는 닉네임은 받지 않는다(서버의 `NicknameKeys`처럼 대소문자와 띄어쓰기는 구분하지 않는다) */
function requireFreeNickname(state: MemberState, nickname: string, ownId?: number): void {
  const keyOf = (value: string) =>
    value
      .normalize('NFKC')
      .replace(/[\p{Cf}\s]/gu, '')
      .toLowerCase();
  if (
    state.members.some(({ id, nickname: used }) => id !== ownId && keyOf(used) === keyOf(nickname))
  ) {
    throw fieldError(
      'nickname',
      '다른 회원이 이미 사용하고 있는 닉네임입니다. 대문자와 소문자, 띄어쓰기만 다른 닉네임도 같은 닉네임으로 봅니다. 다른 닉네임을 입력해 주세요.',
    );
  }
}

function joinFields(state: MemberState, body: Record<string, unknown>, guardianAllowed = false) {
  const termsVersion = body['termsVersion'];
  if (typeof termsVersion !== 'number') {
    throw fieldError('termsVersion', '이용약관에 동의해야 가입할 수 있습니다.');
  }
  const nickname = text(body['nickname']).trim();
  if (nickname === '') throw fieldError('nickname', '닉네임을 입력해 주세요.');
  if (nickname.length > 20) throw fieldError('nickname', '닉네임은 20자까지 입력할 수 있습니다.');
  requireFreeNickname(state, nickname);
  // 화면을 연 뒤 새 버전이 시행됐다: 회원이 본 것과 다른 약관에 동의한 것으로 적지 않는다
  if (termsVersion !== state.signupTerms?.version) {
    throw new Problem(
      409,
      'terms-changed',
      '이용약관이 방금 변경되었습니다. 변경된 약관을 확인하고 다시 동의해 주세요.',
    );
  }
  const password = passwordError(text(body['password']));
  if (password !== null) throw fieldError('password', password);
  if (body['ageOver14'] !== true && !guardianAllowed) {
    throw new Problem(403, 'under-14-not-allowed', '만 14세 미만은 가입할 수 없습니다.');
  }
  const consents = Array.isArray(body['consents'])
    ? body['consents'].filter((item): item is string => typeof item === 'string')
    : [];
  if (consents.some((item) => !CONSENTS.some((consent) => consent.item === item))) {
    throw fieldError('consents', '모르는 동의 항목입니다.');
  }
  const extensions: Record<string, Record<string, unknown> | null> = {};
  const given = body['extensions'];
  if (typeof given === 'object' && given !== null) {
    for (const [key, value] of Object.entries(given)) {
      extensions[key] = extensionValue(key, value, (item) => consents.includes(item));
    }
  }
  return { nickname, password: text(body['password']), consents, extensions, termsVersion };
}

function addMember(
  state: MemberState,
  email: string,
  fields: ReturnType<typeof joinFields>,
  status: MemberStatus,
  locale: string,
): FakeMember {
  const now = Date.now();
  const member: FakeMember = {
    id: state.nextId,
    version: 0,
    statusChangedAt: now,
    suspendedAt: null,
    lockedUntil: null,
    emailVerifiedAt: now,
    passkeys: [],
    social: [],
    identity: null,
    uploads: new Map(),
    child: null,
    guardianDeadline: null,
    email,
    password: fields.password,
    nickname: fields.nickname,
    locale,
    status,
    createdAt: now,
    lastLoginAt: null,
    policyVersion: POLICY_VERSION,
    termsVersion: fields.termsVersion,
    termsAgreedAt: now,
    termsPrevious: [],
    consents: new Map(fields.consents.map((item) => [item, now])),
    extensions: fields.extensions,
  };
  state.nextId += 1;
  state.members.push(member);
  return member;
}

function takeToken(state: MemberState, body: Record<string, unknown>, kind: TokenKind): FakeToken {
  const value = text(body['token']);
  const found = state.tokens.get(value);
  if (found === undefined || found.kind !== kind || found.expiresAt < Date.now()) throw notFound();
  return found;
}

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 지금 상태와 맞지 않는 요청의 409 응답 */
function conflictProblem(detail: string): Problem {
  return new Problem(409, 'conflict', detail);
}

/** 회원의 견본 문의(1:1 문의, 답변 완료). 가입한 다음 날에 냈고 그다음 날 답변을 받았다 */
function sampleMemberInquiry(createdAt: number) {
  const day = 24 * 60 * 60 * 1000;
  return {
    id: 301,
    form: '문의하기',
    receivedAt: iso(createdAt + day),
    values: [
      { label: '이메일', value: 'member@example.org' },
      { label: '문의 내용', value: '회원 행사의 신청 방법이 궁금합니다.' },
    ],
    answered: true,
    reply: '행사 안내 글의 신청 단추로 신청할 수 있습니다.',
    repliedAt: iso(createdAt + 2 * day),
    purgeAt: iso(createdAt + 366 * day),
    linkExpiresAt: null,
    formPage: '/contact',
  };
}

/** 신고 화면의 국외 이전 안내 (`ReportTransfers.view`). 서버를 국외에 둔 사이트의 것이다 */
function reportTransfer(
  step: 'rights' | 'formal',
  english: boolean,
): NonNullable<CoreApi['ReportTransfersView']['rights']> {
  const text = (ko: string, en: string) => (english ? en : ko);
  return {
    consentRequired: false,
    items: [
      {
        recipient: 'Example Cloud, Inc.',
        contact: 'privacy@cloud.example.com',
        country: text('일본', 'Japan'),
        sentItems:
          step === 'rights'
            ? text(
                '신고 사유와 자세한 내용, 처리 결과를 받을 이메일 주소',
                'The reason for and details of your report, and the email address for the result',
              )
            : text(
                '이 신고서에 입력한 성명, 휴대폰 번호, 이메일 주소, 생년월일',
                'The name, mobile phone number, email address and date of birth you enter in this form',
              ),
        whenHow: text(
          '이 양식을 보내는 때 암호화된 통신으로 전송',
          'Sent over an encrypted connection when you submit this form',
        ),
        purpose: text('사이트 서버 운영', 'Running the servers of this site'),
        retention: text('신고 기록을 삭제할 때까지', 'Until the report record is deleted'),
      },
    ],
    refusal:
      step === 'rights'
        ? text(
            '이메일 주소를 해외로 보내는 것을 원하지 않으면 이메일 주소를 입력하지 않고 신고하실 수 있습니다. 이때는 처리 결과를 알려 드리지 못합니다.',
            'If you do not want your email address to be sent overseas, you can report without entering it. In that case we cannot tell you the result.',
          )
        : text(
            '입력한 정보를 해외로 보내는 것을 원하지 않으면 이 신고서를 제출하지 않으시면 됩니다. 앞서 하신 신고는 그대로 접수되어 있습니다.',
            'If you do not want the information you enter to be sent overseas, please do not submit this form. Your earlier report stays received.',
          ),
  };
}

/**
 * 회원 API와 신고 접수를 처리한다. 맡지 않는 주소면 null. CSRF 검사는 부르는 쪽(`fake-api.ts`)이 먼저 한다.
 */
export function routeMember(
  state: MemberState,
  host: MemberHost,
  request: MemberRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const now = Date.now();
  const key = `${method} ${path}`;

  if (key === 'POST /api/public/reports') {
    // 신고를 받는 종류: 회원 글과 댓글(선택 모듈 `kasl-comment`, 댓글 번호의 확인은 하지 않는다)
    const targetType = text(body['targetType']);
    if (targetType !== REPORT_TARGET && targetType !== 'comment') {
      throw fieldError('targetType', '신고할 수 없는 종류입니다.');
    }
    const rawId = body['targetId'];
    const targetId = typeof rawId === 'number' ? String(rawId) : text(rawId);
    if (!/^[0-9]+$/.test(targetId) || targetId === '404') {
      throw fieldError('targetId', '없는 글입니다.');
    }
    if (state.reportsReceived >= 5) {
      throw new Problem(
        429,
        'too-many-requests',
        '요청이 너무 잦습니다.',
        {},
        { 'Retry-After': '600' },
      );
    }
    const detail = text(body['detail']).trim();
    state.reportsReceived += 1;
    // 실제 서버는 모르는 사유를 400으로 거부한다
    const reason = REPORT_REASONS.find((item) => item === text(body['reason']));
    if (reason === undefined) throw fieldError('reason', '신고 사유를 선택해 주세요.');
    const post =
      targetType === REPORT_TARGET
        ? state.posts.find((item) => item.id === Number(targetId))
        : undefined;
    // 불법촬영물 신고는 세부 사유가 하나 이상 있어야 한다
    const rawKinds = Array.isArray(body['illegalKinds']) ? (body['illegalKinds'] as unknown[]) : [];
    const illegalKinds = ILLEGAL_KINDS.filter((kind) => rawKinds.includes(kind));
    if (reason === 'ILLEGAL_FILMING' && illegalKinds.length === 0) {
      throw fieldError('illegalKinds', '신고 사유를 하나 이상 선택해 주세요.');
    }
    // 불법촬영물 등의 신고는 접수하면서 그 글을 바로 가린다
    const urgent = reason === 'ILLEGAL_FILMING';
    if (urgent && post !== undefined && post.measure === null) post.measure = 'BLOCKED';
    const reporting =
      state.session !== null && host.cookies.get(MEMBER_COOKIE) === state.session.id;
    state.reports.unshift(
      report(state.nextReportId, Number(targetId), reason, now, {
        detail: detail === '' ? null : detail,
        reporter: reporting ? 'MEMBER' : 'GUEST',
        targetType,
        status: urgent ? 'BLOCKED' : 'OPEN',
        autoBlocked: urgent,
        ...(urgent ? { illegalKinds } : {}),
      }),
    );
    state.nextReportId += 1;
    // 불법촬영물 신고는 정식 신고를 이어 낼 일회용 값을 준다(30분). 가짜는 신고의 번호를 값으로 쓴다
    return {
      status: 201,
      body: {
        receivedAt: iso(now),
        formalToken: urgent ? `formal-${String(state.nextReportId - 1)}` : null,
        formalExpiresAt: urgent ? iso(now + 30 * 60 * 1000) : null,
        reviewProvision: host.reviewProvision,
      } satisfies CoreApi['ReportReceipt'],
    };
  }
  if (key === 'GET /api/public/reports/options') {
    return {
      status: 200,
      body: {
        reasons: [
          'RIGHTS_INFRINGEMENT',
          'ILLEGAL_FILMING',
          'ILLEGAL_CONTENT',
          'SPAM',
          'ABUSE',
          'OTHER',
        ],
      } satisfies CoreApi['ReportOptionsView'],
    };
  }
  if (key === 'GET /api/public/reports/overseas-transfers') {
    const english = url.searchParams.get('locale') === 'en';
    return {
      status: 200,
      body: {
        rights: state.reportTransfers ? reportTransfer('rights', english) : null,
        formal: state.reportTransfers ? reportTransfer('formal', english) : null,
      } satisfies CoreApi['ReportTransfersView'],
    };
  }
  if (key === 'POST /api/public/reports/formal') {
    const found = state.reports.find((item) => `formal-${String(item.id)}` === text(body['token']));
    if (found === undefined || found.formal) {
      throw fieldError('token', '정식 신고를 제출할 수 있는 시간이 지났습니다.');
    }
    if (body['consent'] !== true) throw fieldError('consent', '동의해야 합니다.');
    found.formal = true;
    return {
      status: 201,
      body: {
        receivedAt: iso(now),
        noticeDueOn: iso(now + 14 * 24 * 60 * 60 * 1000).slice(0, 10),
      } satisfies CoreApi['ReportFormalReceipt'],
    };
  }
  if (!path.startsWith('/api/member/')) return null;

  // 비활동 60분이 지난 세션은 끝난 것이다
  if (state.session !== null && now - state.session.lastActivityAt > IDLE_MS) state.session = null;
  const session =
    state.session !== null && host.cookies.get(MEMBER_COOKIE) === state.session.id
      ? state.session
      : null;
  const byEmail = (email: string) =>
    state.members.find((member) => member.email.toLowerCase() === email.toLowerCase());
  const issue = (kind: TokenKind, memberId: number | null, email: string, minutes: number) => {
    const token = host.token();
    state.tokens.set(token, { kind, memberId, email, expiresAt: now + minutes * 60_000 });
    return token;
  };
  /** 6자리 코드를 만들어 그 주소로 보낸다. 같은 용도의 앞 코드는 사용할 수 없게 된다 */
  const sendCode = (purpose: CodePurpose, email: string, locale: string, subject: string) => {
    const code = String(
      parseInt(
        host
          .token()
          .replace(/[^0-9a-f]/gi, '')
          .slice(0, 8),
        16,
      ) % 1_000_000,
    ).padStart(6, '0');
    state.codes.set(purpose, {
      email,
      code,
      expiresAt: now + 10 * 60_000,
      attempts: 0,
      createdAt: now,
      extensions: 0,
      verifiedUntil: null,
      verifiedAt: null,
      verifiedExtensions: 0,
      locale,
    });
    host.sendMail(email, subject, [
      '아래 인증 코드를 화면에 입력해 주세요. 10분 동안 요청한 브라우저에서만 사용할 수 있습니다.',
      `인증 코드: ${code}`,
    ]);
  };
  /** 코드를 비교한다. 맞으면 그 코드를, 틀리면 400 `code-invalid`, 쓸 수 없으면 400 `code-expired`를 던진다 */
  const checkCode = (purpose: CodePurpose): FakeCode => {
    const found = state.codes.get(purpose);
    if (found === undefined || found.expiresAt <= now || found.attempts >= 5) {
      throw new Problem(
        400,
        'code-expired',
        '사용할 수 있는 인증 코드가 없습니다. 기한이 지났거나, 여러 번 틀렸거나, 다른 브라우저에서 요청한 코드입니다. 새 코드를 받아 주세요.',
      );
    }
    if (text(body['code']).trim() !== found.code) {
      found.attempts += 1;
      const left = 5 - found.attempts;
      if (left <= 0) {
        throw new Problem(
          400,
          'code-expired',
          '인증 코드를 다섯 번 틀려 더 사용할 수 없습니다. 새 코드를 받아 주세요.',
        );
      }
      throw new Problem(
        400,
        'code-invalid',
        `인증 코드가 맞지 않습니다. ${left}번 더 입력할 수 있습니다.`,
        { attemptsLeft: left },
      );
    }
    return found;
  };

  /**
   * 같은 코드의 기한을 지금부터 10분으로 늘린다. 코드 하나에 10번, 만든 때부터 100분까지다.
   * 늘어나는 것이 없으면(받자마자 누름) 세지 않는다. 더 늘릴 수 없으면 409 `code-extension-limit`
   */
  const extendCode = (purpose: CodePurpose) => {
    const found = state.codes.get(purpose);
    if (
      found === undefined ||
      found.expiresAt <= now ||
      found.attempts >= 5 ||
      found.verifiedUntil !== null
    ) {
      throw new Problem(
        400,
        'code-expired',
        '사용할 수 있는 인증 코드가 없습니다. 기한이 지났거나, 여러 번 틀렸거나, 다른 브라우저에서 요청한 코드입니다. 새 코드를 받아 주세요.',
      );
    }
    const cap = found.createdAt + 100 * 60_000;
    if (found.extensions >= 10 || found.expiresAt >= cap) {
      throw new Problem(
        409,
        'code-extension-limit',
        '이 인증 코드는 더 연장할 수 없습니다(코드 하나에 10번까지). [코드 다시 받기]를 눌러 새 코드를 받아 주세요.',
      );
    }
    const next = Math.min(now + 10 * 60_000, cap);
    if (next > found.expiresAt) {
      found.expiresAt = next;
      found.extensions += 1;
    }
    return {
      status: 200,
      body: {
        expiresAt: new Date(found.expiresAt).toISOString(),
        expiresInSeconds: Math.floor((found.expiresAt - now) / 1000),
        extensionsLeft: 10 - found.extensions,
      } satisfies Api['MemberCodeExtension'],
    };
  };

  /** 보호자 본인인증을 시작한다: 요청 하나만 둔다(10분) */
  const startGuardian = (
    purpose: FakeGuardianRequest['purpose'],
    memberId: number | null,
    item: string | null,
  ): Reply => {
    const provider = text(body['provider']);
    if (!state.identityProviders.includes(provider)) throw notFound();
    state.guardianRequest = { purpose, provider, memberId, item, expiresAt: now + 10 * 60_000 };
    return {
      status: 200,
      body: {
        provider,
        requestId: host.token(),
        expiresAt: iso(now + 10 * 60_000),
        parameters: {},
      } satisfies Api['MemberIdentityStart'],
    };
  };
  /** 시작한 보호자 본인인증을 꺼낸다(한 번만). 없거나 기한이 지났으면 400 `request` */
  const takeGuardian = (purpose: FakeGuardianRequest['purpose']): FakeGuardianRequest => {
    const started = state.guardianRequest;
    state.guardianRequest = null;
    if (
      started === null ||
      started.purpose !== purpose ||
      started.provider !== text(body['provider']) ||
      started.expiresAt <= now
    ) {
      throw fieldError('request', '본인인증을 시작하지 않았거나 시간이 지났습니다.');
    }
    return started;
  };

  if (key === 'GET /api/member/auth/signup-options') {
    return {
      status: 200,
      body: {
        signupMode: state.signupMode,
        under14: state.under14,
        passwordMinLength: PASSWORD_MIN,
        passwordMaxLength: PASSWORD_MAX,
        consents: CONSENTS,
        policyVersion: state.privacyPolicyPending ? null : String(POLICY_VERSION),
        privacyPolicyPending: state.privacyPolicyPending,
        termsVersion: state.signupTerms?.version ?? null,
        termsEffectiveFrom: state.signupTerms?.effectiveFrom ?? null,
        termsPending: state.signupTerms === null,
        extensions: EXTENSIONS,
        // 기본(30일)과 다른 값: 로그인 화면의 안내가 설정값을 따르는지 E2E가 본다
        keepLoginDays: 14,
        keepLoginEnabled: state.keepLoginEnabled,
        // 기본(30분)과 다른 값: 로그인 실패 안내가 설정값을 따르는지 E2E가 본다
        loginLockMinutes: 60,
        guardianConsentAvailable: guardianAvailable(state),
        guardianStatementVersion: GUARDIAN_STATEMENT_VERSION,
        guardianProviders: guardianAvailable(state) ? state.identityProviders : [],
      } satisfies Api['MemberSignupOptions'],
    };
  }
  // 처리방침과 이용약관을 시행하기 전에는 가입(새 계정을 만드는 모든 길)을 받지 않는다
  const joining =
    key === 'POST /api/member/auth/signup/code' ||
    key === 'POST /api/member/auth/signup' ||
    key === 'POST /api/member/auth/invite/accept' ||
    (key === 'POST /api/member/auth/guardian/start' && body['purpose'] !== 'RESTORE');
  if (joining && state.privacyPolicyPending) {
    throw new Problem(
      409,
      'privacy-policy-required',
      '이 기능에 적용할 개인정보 처리방침을 준비하고 있어, 지금은 이 기능으로 개인정보를 받지 않습니다. 나중에 다시 이용해 주세요.',
    );
  }
  if (joining && state.signupTerms === null) {
    throw new Problem(
      409,
      'terms-required',
      '이용약관을 준비하고 있어 지금은 회원 가입을 받지 않습니다.',
    );
  }
  if (key === 'POST /api/member/auth/signup/code') {
    if (state.signupMode === 'CLOSED' || state.signupMode === 'INVITE') {
      throw new Problem(403, 'signup-closed', '지금은 가입을 받지 않습니다.');
    }
    const email = text(body['email']).trim();
    if (!EMAIL.test(email)) throw fieldError('email', '이메일 주소를 확인해 주세요.');
    // 이미 가입된 주소여도 응답은 같다. 코드 대신 그 주소로 안내만 간다
    if (byEmail(email) !== undefined) {
      state.codes.delete('SIGNUP');
      host.sendMail(email, '[데모문화재단] 이미 가입된 주소입니다', [
        '이미 가입된 주소입니다. 로그인하시거나 비밀번호 찾기를 이용하세요.',
      ]);
      return { status: 204 };
    }
    sendCode('SIGNUP', email, text(body['locale']) || 'ko', '[데모문화재단] 가입 인증 코드');
    return { status: 204 };
  }
  if (key === 'POST /api/member/auth/signup/code/extend') {
    return extendCode('SIGNUP');
  }
  if (key === 'POST /api/member/auth/signup/code/verify') {
    const found = checkCode('SIGNUP');
    if (byEmail(found.email) !== undefined) {
      throw new Problem(
        409,
        'email-taken',
        '이미 가입된 주소입니다. 로그인하시거나 비밀번호 찾기를 이용하세요.',
      );
    }
    found.verifiedAt ??= now;
    found.verifiedUntil ??= now + 30 * 60_000;
    return {
      status: 200,
      body: {
        email: found.email,
        expiresAt: new Date(found.verifiedUntil).toISOString(),
        expiresInSeconds: Math.floor((found.verifiedUntil - now) / 1000),
        extensionsLeft: 10 - found.verifiedExtensions,
      } satisfies Api['MemberSignupCodeVerified'],
    };
  }
  // 확인된 상태를 지금부터 30분으로 늘린다: 10번까지, 맞힌 때부터 300분까지
  if (key === 'POST /api/member/auth/signup/extend') {
    const found = state.codes.get('SIGNUP');
    if (
      found?.verifiedUntil === null ||
      found?.verifiedAt === null ||
      found === undefined ||
      found.verifiedUntil <= now
    ) {
      throw new Problem(
        409,
        'verification-required',
        '이메일 인증이 끝나지 않았거나 인증한 뒤 가입을 마칠 시간이 지났습니다. 이메일 인증부터 다시 해 주세요.',
      );
    }
    const cap = found.verifiedAt + 300 * 60_000;
    if (found.verifiedExtensions >= 10 || found.verifiedUntil >= cap) {
      throw new Problem(409, 'code-extension-limit', '더 연장할 수 없습니다.');
    }
    const next = Math.min(now + 30 * 60_000, cap);
    if (next > found.verifiedUntil) {
      found.verifiedUntil = next;
      found.verifiedExtensions += 1;
    }
    return {
      status: 200,
      body: {
        expiresAt: new Date(found.verifiedUntil).toISOString(),
        expiresInSeconds: Math.floor((found.verifiedUntil - now) / 1000),
        extensionsLeft: 10 - found.verifiedExtensions,
      } satisfies Api['MemberCodeExtension'],
    };
  }
  if (key === 'POST /api/member/auth/signup') {
    if (state.signupMode === 'CLOSED' || state.signupMode === 'INVITE') {
      throw new Problem(403, 'signup-closed', '지금은 가입을 받지 않습니다.');
    }
    const verified = state.codes.get('SIGNUP');
    if (
      verified?.verifiedUntil === null ||
      verified === undefined ||
      verified.verifiedUntil <= now
    ) {
      throw new Problem(
        409,
        'verification-required',
        '이메일 인증이 끝나지 않았거나 인증한 뒤 가입을 마칠 시간이 지났습니다. 이메일 인증부터 다시 해 주세요.',
      );
    }
    const child = body['ageOver14'] !== true && guardianAvailable(state);
    const fields = joinFields(state, body, child);
    // 만 14세 미만은 보호자가 이 브라우저에서 먼저 동의했어야 한다(30분)
    const consentedAt = state.guardianSignupAt;
    if (child && (consentedAt === null || consentedAt + 30 * 60_000 <= now)) {
      throw new Problem(
        403,
        'guardian-consent-required',
        '보호자(법정대리인)의 동의가 먼저 필요합니다. 보호자 동의 단계부터 다시 진행해 주세요.',
      );
    }
    state.codes.delete('SIGNUP');
    const status = state.signupMode === 'APPROVAL' ? 'APPROVAL_PENDING' : 'ACTIVE';
    const member = addMember(
      state,
      verified.email,
      fields,
      status,
      text(body['locale']) || verified.locale,
    );
    if (child && consentedAt !== null) {
      member.child = { consentedAt, turned14At: null, basis: 'signup' };
      state.guardianSignupAt = null;
    }
    return { status: 200, body: { status } satisfies Api['MemberSignupResult'] };
  }
  if (key === 'POST /api/member/auth/login') {
    const member = byEmail(text(body['email']).trim());
    state.twoStep = null;
    if (member === undefined || member.password !== text(body['password'])) throw loginFailed();
    if (member.lockedUntil !== null && member.lockedUntil > now) throw loginFailed();
    if (needsTwoStep(member)) throw twoStepRequired(state, member, 'password');
    if (member.status === 'GUARDIAN_REQUIRED') {
      // 세션은 열지 않고 이 브라우저에 보호자 동의 화면만 쓸 수 있는 표를 둔다
      if (guardianAvailable(state)) state.guardianRestoreFor = member.id;
      throw new Problem(403, 'member-not-active', '지금은 로그인할 수 없는 계정입니다.', {
        memberStatus: member.status,
        guardianConsentAvailable: guardianAvailable(state),
        guardianDeadline: iso(member.guardianDeadline),
      });
    }
    if (member.status !== 'ACTIVE') throw notActive(state, member);
    member.lastLoginAt = now;
    state.session = { id: host.token(), memberId: member.id, lastActivityAt: now };
    return {
      status: 200,
      body: meView(state, member),
      cookies: [`${MEMBER_COOKIE}=${state.session.id}; Path=/; HttpOnly; SameSite=Lax`],
    };
  }
  if (path.startsWith('/api/member/auth/suspended/'))
    return suspendedReply(state, method, path, url, body);
  if (key === 'POST /api/member/auth/logout') {
    state.session = null;
    state.suspendedFor = null;
    state.twoStep = null;
    return { status: 204, cookies: [`${MEMBER_COOKIE}=; Path=/; Max-Age=0`] };
  }
  if (key === 'POST /api/member/auth/password-reset/request') {
    const member = byEmail(text(body['email']).trim());
    if (member !== undefined) {
      const token = issue('reset', member.id, member.email, 30);
      host.sendMail(member.email, '[데모문화재단] 비밀번호 재설정', [
        '아래 링크에서 새 비밀번호를 설정해 주세요. 30분 동안 한 번만 사용할 수 있습니다.',
        `${host.origin}/member/reset-password#${token}`,
      ]);
    }
    return { status: 204 };
  }
  // 링크를 열 때 쓸 수 있는지만 본다: 토큰을 쓰지 않는다
  if (key === 'POST /api/member/auth/password-reset/check') {
    const token = takeToken(state, body, 'reset');
    if (!state.members.some((item) => item.id === token.memberId)) throw notFound();
    return {
      status: 200,
      body: {
        expiresAt: new Date(token.expiresAt).toISOString(),
      } satisfies Api['MemberResetCheck'],
    };
  }
  if (key === 'POST /api/member/auth/password-reset/confirm') {
    const token = takeToken(state, body, 'reset');
    const member = state.members.find((item) => item.id === token.memberId);
    if (member === undefined) throw notFound();
    const problem = passwordError(text(body['password']));
    // 규칙을 어긴 비밀번호는 링크를 쓰지 않는다: 같은 링크로 다시 보낼 수 있다
    if (problem !== null) throw fieldError('password', problem);
    state.tokens.delete(text(body['token']));
    member.password = text(body['password']);
    // 메일 링크로 하는 재설정은 계정을 되찾는 절차다: 연결된 소셜 계정과 패스키를 모두 해제한다
    member.passkeys = [];
    member.social = [];
    state.session = null;
    return { status: 204 };
  }
  if (key === 'POST /api/member/auth/guardian/start') {
    const purpose = body['purpose'] === 'RESTORE' ? 'RESTORE' : 'SIGNUP';
    if (!guardianAvailable(state)) {
      throw new Problem(403, 'under-14-not-allowed', '만 14세 미만은 가입할 수 없습니다.');
    }
    if (body['statementVersion'] !== GUARDIAN_STATEMENT_VERSION) {
      throw fieldError('statementVersion', '확인 문구가 변경되었습니다. 화면을 새로 읽어 주세요.');
    }
    if (purpose === 'RESTORE' && state.guardianRestoreFor === null) {
      throw fieldError('login', '다시 로그인한 뒤 보호자 동의를 진행해 주세요.');
    }
    return startGuardian(purpose, purpose === 'RESTORE' ? state.guardianRestoreFor : null, null);
  }
  if (key === 'POST /api/member/auth/guardian/verify') {
    // 가짜 업체는 결과를 검증하지 않는다: 실제 검증(요청 번호, 세션, 성인)은 백엔드의 테스트가 본다
    const started = takeGuardian(body['purpose'] === 'RESTORE' ? 'RESTORE' : 'SIGNUP');
    if (started.purpose === 'SIGNUP') {
      state.guardianSignupAt = now;
      return {
        status: 200,
        body: {
          purpose: 'SIGNUP',
          validUntil: iso(now + 30 * 60_000),
          status: null,
        } satisfies Api['MemberGuardianResult'],
      };
    }
    const member = state.members.find((item) => item.id === started.memberId);
    if (member === undefined || member.status !== 'GUARDIAN_REQUIRED') throw notFound();
    member.status = 'ACTIVE';
    member.statusChangedAt = now;
    member.version += 1;
    member.guardianDeadline = null;
    member.child = { consentedAt: now, turned14At: null, basis: 'restore' };
    state.guardianRestoreFor = null;
    return {
      status: 200,
      body: {
        purpose: 'RESTORE',
        validUntil: null,
        status: 'ACTIVE',
      } satisfies Api['MemberGuardianResult'],
    };
  }
  // 통지 메일의 받지 않기 링크. 가짜는 서명 대신 `fake-usage-<회원 id>`를 받는다. 쓸 수 없는 링크는 모두 404
  if (
    key === 'POST /api/member/auth/usage-notice/check' ||
    key === 'POST /api/member/auth/usage-notice/choose'
  ) {
    const found = /^fake-usage-(\d+)$/.exec(text(body['token']));
    const member =
      found === null ? undefined : state.members.find((item) => item.id === Number(found[1]));
    if (member === undefined) throw notFound();
    if (!state.usageNoticeApplies) {
      throw new Problem(
        409,
        'conflict',
        '이 사이트는 개인정보 이용·제공 내역 통지 대상이 아닙니다.',
      );
    }
    if (key.endsWith('/choose')) {
      if (body['refuse'] === true) {
        if (!state.usageNoticeRefusals.has(member.id)) {
          state.usageNoticeRefusals.set(member.id, {
            refusedAt: now,
            method: 'MAIL_LINK',
            receivedOn: null,
          });
        }
      } else {
        state.usageNoticeRefusals.delete(member.id);
      }
    }
    return { status: 200, body: { refused: state.usageNoticeRefusals.has(member.id) } };
  }
  if (key === 'POST /api/member/auth/invite/check') {
    const token = takeToken(state, body, 'invite');
    return {
      status: 200,
      body: {
        email: token.email,
        expiresAt: iso(token.expiresAt),
      } satisfies Api['MemberInviteInfo'],
    };
  }
  if (key === 'POST /api/member/auth/invite/accept') {
    const token = takeToken(state, body, 'invite');
    const fields = joinFields(state, body);
    state.tokens.delete(text(body['token']));
    state.invites = state.invites.filter((invite) => invite.token !== text(body['token']));
    // 초대 링크가 이메일 확인을 겸한다
    addMember(state, token.email, fields, 'ACTIVE', text(body['locale']) || 'ko');
    return { status: 204 };
  }
  const me =
    session === null ? undefined : state.members.find((item) => item.id === session.memberId);
  /** 로그인한 것으로 한다: 세션과 쿠키, 로그인과 같은 응답 */
  const signIn = (member: FakeMember): Reply => {
    member.lastLoginAt = now;
    state.session = { id: host.token(), memberId: member.id, lastActivityAt: now };
    return {
      status: 200,
      body: meView(state, member),
      cookies: [`${MEMBER_COOKIE}=${state.session.id}; Path=/; HttpOnly; SameSite=Lax`],
    };
  };
  if (key === 'GET /api/member/auth/two-step') {
    const waiting = twoStepMember(state);
    if (state.twoStep === null || waiting === null) return { status: 204 };
    const sent = state.codes.get('LOGIN');
    return {
      status: 200,
      body: {
        firstStep: state.twoStep.firstStep,
        methods: twoStepMethods(waiting),
        expiresInSeconds: 6000,
        emailCode:
          sent === undefined || sent.expiresAt <= now
            ? null
            : {
                emailHint: maskEmail(waiting.email),
                expiresInSeconds: Math.floor((sent.expiresAt - now) / 1000),
                extensionsLeft: 10 - sent.extensions,
              },
      } satisfies Api['MemberTwoStepStatus'],
    };
  }
  if (key === 'POST /api/member/auth/two-step/email-code') {
    const waiting = requireTwoStep(state);
    sendCode('LOGIN', waiting.email, waiting.locale, '[데모문화재단] 로그인 인증 코드');
    return {
      status: 200,
      body: {
        emailHint: maskEmail(waiting.email),
        expiresInSeconds: 600,
        extensionsLeft: 10,
      } satisfies Api['MemberTwoStepCode'],
    };
  }
  if (key === 'POST /api/member/auth/two-step/email-code/extend') {
    requireTwoStep(state);
    return extendCode('LOGIN');
  }
  if (key === 'POST /api/member/auth/two-step/email-code/verify') {
    const waiting = requireTwoStep(state);
    try {
      checkCode('LOGIN');
    } catch (error) {
      if ((state.codes.get('LOGIN')?.attempts ?? 0) < 5) throw error;
      // 코드를 한도만큼 틀리면 비밀번호 로그인을 잠근다
      waiting.lockedUntil = now + 30 * 60_000;
      state.twoStep = null;
      state.codes.delete('LOGIN');
      throw new Problem(
        401,
        'two-step-locked',
        '인증 코드가 여러 번 틀려 비밀번호와 소셜 계정 로그인을 잠갔습니다. 30분 뒤에 다시 로그인해 주세요. 계정의 이메일로 이 사실을 알렸습니다. 패스키를 등록했다면 패스키 로그인은 지금도 사용할 수 있습니다.',
      );
    }
    state.codes.delete('LOGIN');
    state.twoStep = null;
    if (waiting.status !== 'ACTIVE') throw notActive(state, waiting);
    return signIn(waiting);
  }
  if (path.startsWith('/api/member/auth/')) {
    return routeMemberAuthMore(state, host, request, { me: me ?? null, signIn, loginFailed });
  }

  // 여기부터는 회원 세션이 필요하다: 회원 영역은 로그인 없이는 401이다
  if (session === null || me === undefined) throw unauthenticated();
  // 조회 요청은 시간을 늘리지 않는다
  if (method !== 'GET') session.lastActivityAt = now;
  const view = (): Reply => ({ status: 200, body: meView(state, me) });
  const checkPassword = (field: string) => {
    if (text(body[field]) !== me.password)
      throw fieldError(field, '현재 비밀번호가 맞지 않습니다.');
  };

  if (key === 'GET /api/member/me') return view();
  // 내 문의: 회원마다 견본 문의 하나(답변 완료). 다른 번호는 404다(다른 사람의 문의를 볼 수 없다)
  if (key === 'GET /api/member/me/inquiries') {
    const inquiry = sampleMemberInquiry(me.createdAt);
    return {
      status: 200,
      body: [
        {
          id: inquiry.id,
          form: inquiry.form,
          receivedAt: inquiry.receivedAt,
          answered: true,
          repliedAt: inquiry.repliedAt,
        },
      ],
    };
  }
  if (method === 'GET' && path.startsWith('/api/member/me/inquiries/')) {
    const inquiry = sampleMemberInquiry(me.createdAt);
    if (path !== `/api/member/me/inquiries/${inquiry.id}`) throw notFound();
    return { status: 200, body: inquiry };
  }
  if (key === 'PUT /api/member/me') {
    const nickname = text(body['nickname']).trim();
    if (nickname === '') throw fieldError('nickname', '닉네임을 입력해 주세요.');
    if (nickname.length > 20) throw fieldError('nickname', '닉네임은 20자까지 입력할 수 있습니다.');
    requireFreeNickname(state, nickname, me.id);
    if (body['version'] !== me.version) throw conflictProblem('다른 곳에서 먼저 수정했습니다.');
    me.nickname = nickname;
    me.version += 1;
    return view();
  }
  if (key === 'POST /api/member/me/keepalive') {
    return {
      status: 200,
      body: {
        now: iso(now),
        idleExpiresAt: iso(session.lastActivityAt + IDLE_MS),
        maxExpiresAt: iso(now + 24 * 60 * 60_000),
        keepLogin: false,
      } satisfies Api['MemberSessionState'],
    };
  }
  if (key === 'POST /api/member/me/password') {
    checkPassword('currentPassword');
    if (text(body['newPassword']) === me.password) {
      throw fieldError(
        'newPassword',
        '지금 사용하는 비밀번호와 같습니다. 다른 비밀번호를 입력해 주세요.',
      );
    }
    const problem = passwordError(text(body['newPassword']));
    if (problem !== null) throw fieldError('newPassword', problem);
    me.password = text(body['newPassword']);
    return { status: 204 };
  }
  /** 코드나 패스키의 서명으로 확인한다. 오지 않았으면 거짓 */
  const checkSecond = (action: SecondCheckAction): boolean => {
    if (body['credential'] !== undefined && action !== 'TWO_STEP_ENABLE') {
      const credentialId = takeChallenge(state, body['credential'], 'webauthn.get');
      if (!me.passkeys.some((passkey) => passkey.credentialId === credentialId)) {
        throw fieldError('credential', '패스키로 확인하지 못했습니다.');
      }
      return true;
    }
    if (text(body['code']) === '') return false;
    checkCode(`CHECK:${action}`);
    state.codes.delete(`CHECK:${action}`);
    return true;
  };
  const secondCheckRequired = () =>
    new Problem(
      403,
      'second-check-required',
      '2단계 로그인을 사용 중이라 이메일로 받은 인증 코드나 등록한 패스키로 한 번 더 확인해야 합니다. 화면을 새로 고친 뒤 다시 시도해 주세요.',
    );
  /** 패스키 등록과 이메일 변경 앞의 본인 확인. 2단계 로그인을 켠 회원은 비밀번호만으로는 모자란다 */
  const confirmIdentity = (action: SecondCheckAction) => {
    if (checkSecond(action)) return;
    checkPassword('currentPassword');
    if ((me.twoStepAt ?? null) !== null) throw secondCheckRequired();
  };
  if (key === 'POST /api/member/me/two-step/code') {
    checkPassword('currentPassword');
    const action = body['action'] as SecondCheckAction;
    sendCode(
      `CHECK:${action}`,
      me.email,
      me.locale,
      `[데모문화재단] ${SECOND_CHECK_SUBJECTS[action]}`,
    );
    return { status: 204 };
  }
  if (key === 'POST /api/member/me/two-step/extend') {
    return extendCode(`CHECK:${body['action'] as SecondCheckAction}`);
  }
  if (key === 'POST /api/member/me/two-step/confirm') {
    const enabled = body['enabled'] === true;
    if (!checkSecond(enabled ? 'TWO_STEP_ENABLE' : 'TWO_STEP_DISABLE')) throw secondCheckRequired();
    me.twoStepAt = enabled ? now : null;
    return view();
  }
  if (key === 'POST /api/member/me/email') {
    const email = text(body['newEmail']).trim();
    if (!EMAIL.test(email)) throw fieldError('newEmail', '이메일 주소를 확인해 주세요.');
    if (email.toLowerCase() === me.email.toLowerCase()) {
      throw fieldError('newEmail', '지금 사용하는 주소와 같습니다.');
    }
    confirmIdentity('EMAIL_CHANGE');
    // 이미 가입된 주소여도 응답은 같다(코드는 가지 않고 그 주소로 안내만 간다)
    if (byEmail(email) === undefined) {
      sendCode('EMAIL_CHANGE', email, me.locale, '[데모문화재단] 이메일 변경 인증 코드');
    } else {
      state.codes.delete('EMAIL_CHANGE');
      host.sendMail(email, '[데모문화재단] 이메일 변경 요청 안내', [
        '다른 계정이 이 주소로 이메일을 바꾸려 했지만 이미 가입된 주소라 바꾸지 않았습니다.',
      ]);
    }
    return { status: 204 };
  }
  if (key === 'POST /api/member/me/email/extend') {
    return extendCode('EMAIL_CHANGE');
  }
  if (key === 'POST /api/member/me/email/confirm') {
    const found = checkCode('EMAIL_CHANGE');
    if (byEmail(found.email) !== undefined) {
      throw new Problem(
        409,
        'email-taken',
        '이미 가입된 주소입니다. 로그인하시거나 비밀번호 찾기를 이용하세요.',
      );
    }
    state.codes.delete('EMAIL_CHANGE');
    host.sendMail(me.email, '[데모문화재단] 이메일이 바뀌었습니다', [
      '회원 정보의 이메일이 바뀌었습니다. 직접 하지 않았다면 관리자에게 알려 주세요.',
    ]);
    me.email = found.email;
    // 이메일이 바뀌면 그 회원의 세션이 모두 끝난다
    state.session = null;
    return {
      status: 204,
      cookies: [`${MEMBER_COOKIE}=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax`],
    };
  }
  const childNeedsGuardian = me.child !== null && me.child.turned14At === null;
  if (key === 'POST /api/member/me/guardian/start') {
    const item = text(body['item']);
    if (!CONSENTS.some((option) => option.item === item)) throw notFound();
    if (!childNeedsGuardian) throw conflictProblem('보호자 동의가 필요한 계정이 아닙니다.');
    return startGuardian('CONSENT', me.id, item);
  }
  if (key === 'POST /api/member/me/guardian/consent') {
    const started = takeGuardian('CONSENT');
    if (started.memberId !== me.id || started.item === null) {
      throw fieldError('request', '본인인증을 시작하지 않았거나 시간이 지났습니다.');
    }
    me.consents.set(started.item, now);
    return view();
  }
  if (key === 'POST /api/member/me/turned-14') {
    if (!childNeedsGuardian || me.child === null) {
      throw conflictProblem('보호자 동의가 필요한 계정이 아닙니다.');
    }
    me.child.turned14At = now;
    return view();
  }
  const consent = /^\/api\/member\/me\/consents\/([^/]+)$/.exec(path);
  if (consent !== null && (method === 'PUT' || method === 'DELETE')) {
    const item = decodeURIComponent(consent[1] ?? '');
    if (!CONSENTS.some((option) => option.item === item)) throw notFound();
    if (method === 'PUT' && childNeedsGuardian) {
      // 만 14세가 되기 전의 아동 회원은 보호자와 함께 동의한다
      throw new Problem(
        403,
        'guardian-consent-required',
        '만 14세가 되기 전에는 보호자(법정대리인)가 함께 동의해야 합니다.',
      );
    }
    if (method === 'PUT') me.consents.set(item, now);
    else {
      // 비울 값이 없어도 버전을 올린다: 그 전에 연 탭의 저장을 거부한다
      if (me.consents.delete(item)) me.version += 1;
      // 민감정보 동의를 철회하면 그 칸을 바로 비운다
      for (const extension of EXTENSIONS.filter((option) => option.sensitiveConsent === item)) {
        const value = me.extensions[extension.key];
        if (value === null || value === undefined) continue;
        for (const field of extension.fields.filter((option) => option.sensitive)) {
          value[field.name] = null;
        }
      }
    }
    return view();
  }
  if (key === 'POST /api/member/me/terms-agreement') {
    if (body['version'] !== state.signupTerms?.version) {
      throw new Problem(
        409,
        'terms-changed',
        '그사이 이용약관이 변경되었습니다. 변경된 약관을 확인하고 다시 동의해 주세요.',
      );
    }
    if (me.termsVersion < Number(body['version']))
      agreeTermsAgain(me, Number(body['version']), now);
    return view();
  }
  if (key === 'POST /api/member/me/policy-acknowledgement') {
    me.policyVersion = POLICY_VERSION;
    return view();
  }
  const extension = /^\/api\/member\/me\/extensions\/([^/]+)$/.exec(path);
  if (extension !== null && method === 'PUT') {
    const name = decodeURIComponent(extension[1] ?? '');
    if (!EXTENSIONS.some((option) => option.key === name)) throw notFound();
    const value = extensionValue(name, body, (item) => me.consents.has(item));
    if (url.searchParams.get('version') !== String(me.version)) {
      throw conflictProblem('다른 곳에서 먼저 수정했습니다.');
    }
    me.extensions[name] = { ...me.extensions[name], ...value };
    me.version += 1;
    return view();
  }
  if (key === 'GET /api/member/me/withdrawal-notices') return { status: 200, body: [] };
  if (key === 'POST /api/member/me/withdrawal') {
    if (body['contentChoice'] !== 'KEEP' && body['contentChoice'] !== 'DELETE') {
      throw fieldError('contentChoice', '내가 쓴 글을 남길지 삭제할지 선택해 주세요.');
    }
    confirmIdentity('WITHDRAW');
    removeMember(state, me.id, body['contentChoice']);
    state.session = null;
    return { status: 204, cookies: [`${MEMBER_COOKIE}=; Path=/; Max-Age=0`] };
  }
  // 로그인 유지의 기기 목록: 테스트 화면은 로그인 유지를 흉내 내지 않아 늘 비어 있다. 끈 사이트에는 없다
  if (key.endsWith(' /api/member/me/devices') && !state.keepLoginEnabled) {
    throw new Problem(404, 'not-found', '찾을 수 없습니다.');
  }
  // 열람 안내: 처음에는 제공 기록이 없고 안내 문구를 보이지 않는다. `memberAccessInfo`면 제3자 제공 하나, 추가로 이용한 목적 하나와 안내 문구
  if (key === 'GET /api/member/me/access-info') {
    const body: Api['MemberAccessInfo'] = state.accessInfo
      ? {
          provisions: [
            {
              providedOn: iso(Date.now() - 20 * DAY).slice(0, 10),
              recipient: '시험경찰서 수사과',
              purpose: '범죄 수사',
              items: '작성한 글 3건과 접속 기록',
              basisArticle: 'WARRANT',
              basisItem: null,
            },
          ],
          additionalUses: [
            {
              providedOn: iso(Date.now() - 40 * DAY).slice(0, 10),
              recipient: '시험시 보건소',
              purpose: '감염병 역학조사',
              items: '행사 방문 기록',
              basisArticle: 'A18_2',
              basisItem: 10,
            },
          ],
          continuous: [
            {
              recipientId: 2,
              recipient: '시험시 자원봉사센터',
              purpose: '자원봉사 활동 실적 관리',
              items: '이름, 봉사 시간',
              basisArticle: 'A17_1_2',
              basisItem: 2,
              recipientRetention: null,
              startedOn: iso(Date.now() - 200 * DAY).slice(0, 10),
              endedOn: null,
              consentPeriods: [],
            },
          ],
          accessResponseNotice:
            '법령에 따라 수사기관 등에 제공한 사실을 알릴 수 없는 경우에는 이 기록에 나오지 않을 수 있습니다.',
        }
      : { provisions: [], additionalUses: [], continuous: [], accessResponseNotice: null };
    return { status: 200, body };
  }
  // 이용·제공 내역 통지: 견본 사이트는 처음에 통지 대상이 아니라 내 정보에 구역이 없다(`memberUsageNotice`로 켠다)
  if (key === 'GET /api/member/me/usage-notice') {
    const refusal = state.usageNoticeRefusals.get(me.id);
    return {
      status: 200,
      body: {
        applies: state.usageNoticeApplies,
        refusedAt: refusal === undefined ? null : iso(refusal.refusedAt),
      },
    };
  }
  if (key === 'PUT /api/member/me/usage-notice') {
    if (!state.usageNoticeApplies) {
      throw new Problem(
        409,
        'conflict',
        '이 사이트는 개인정보 이용·제공 내역 통지 대상이 아닙니다.',
      );
    }
    if (body['refuse'] === true) {
      if (!state.usageNoticeRefusals.has(me.id)) {
        state.usageNoticeRefusals.set(me.id, { refusedAt: now, method: 'SELF', receivedOn: null });
      }
    } else {
      state.usageNoticeRefusals.delete(me.id);
    }
    const refusal = state.usageNoticeRefusals.get(me.id);
    return {
      status: 200,
      body: { applies: true, refusedAt: refusal === undefined ? null : iso(refusal.refusedAt) },
    };
  }
  if (key === 'GET /api/member/me/devices') {
    return { status: 200, body: [] satisfies Api['MemberKeepLoginDevice'][] };
  }
  if (key === 'DELETE /api/member/me/devices') return { status: 204 };
  const more = routeMemberMore(state, host, request, me, checkPassword, confirmIdentity);
  if (more !== null) return more;
  throw notFound();
}
