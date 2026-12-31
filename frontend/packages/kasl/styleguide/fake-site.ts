import type { ContentRequest } from './fake-content.ts';
import type {
  PolicyEnforceAnswer,
  PolicyEnforceItem,
  PolicyEnforceQuestion,
  PolicyEnforcementRecord,
  PolicyEnforcementView,
  PolicyFieldColumn,
  PrivacyPolicyGap,
} from '../src/api/types.ts';
import {
  Problem,
  type Reply,
  STALE_VERSION,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import { withContents } from './fake-policy-contents.ts';
import { rendered } from './rendered-html.ts';

/**
 * 가짜 API 가운데 사이트 운영 쪽: 처리방침·내부 관리계획(공개 API 포함), 사이트 설정, AI 크롤러, 옛 주소 연결,
 * 시스템 점검 예정 안내(공개 API 포함).
 *
 * 응답의 모양(경로, 상태 코드, `code`, `errors[].field`, 문구)은 백엔드에 맞췄다:
 * `PolicyAdminController`·`PolicyPublicController`·`PolicyDocuments`, `SettingController`, `AiCrawlerController`,
 * `RedirectAdminController`·`Redirects`, `MaintenanceScheduleController`·`MaintenanceNoticeController`·`MaintenanceSchedules`.
 * 흉내만 내는 것: 본문 정화(이미지가 들었는지와 빈 본문만 본다), 설정 요약(고정된 견본), 설정 값의 형식 검사(종류별로 간단히),
 * 리다이렉트의 사슬 따라가기(한 단계만), 감사 기록(남기지 않는다).
 *
 * 로그인·CSRF 검사는 `fake-api.ts`가 먼저 한다.
 */

const DAY = 24 * 60 * 60 * 1000;
const KST = 9 * 60 * 60 * 1000;
const LOCALES = ['ko', 'en'];
const PLACEHOLDER = '[작성 필요';
/** 처리방침을 바꿀 때 알리기를 권장하는 일수 (`PolicyNotice`). 더 이르면 사유를 받는다 */
const NOTICE_DAYS = 7;
const MAJOR_NOTICE_DAYS = 30;

const iso = (at: number | null) => (at === null ? null : new Date(at).toISOString());
/** 한국 시간의 날짜 (`KstTime.toDate`) */
const dateOf = (at: number) => new Date(at + KST).toISOString().slice(0, 10);
/** 한국 시간으로 그 날짜의 0시 (`KstTime.startOfDay`) */
const startOfDay = (date: string) => Date.parse(`${date}T00:00:00+09:00`);
const plainText = (html: string) =>
  html
    .replace(/<[^>]*>/g, '')
    .replaceAll('&nbsp;', ' ')
    .replace(/\s+/g, ' ')
    .trim();

/** 본문에 글이 없는지 (`PolicyDocuments.emptyBody`). 시행 검사와 사이트 공개 준비의 초안 단계가 함께 쓴다 */
export const emptyBody = (html: string) => plainText(html) === '';

export type PolicyKind = 'PRIVACY_POLICY' | 'INTERNAL_PLAN' | 'CHILD_PRIVACY' | 'TERMS';
type PolicyStatus = 'DRAFT' | 'SCHEDULED' | 'CURRENT' | 'ARCHIVED';

interface FakeApproval {
  name: string;
  title: string;
  approvedOn: string;
  reference: string | null;
}

interface FakePolicy {
  id: number;
  kind: PolicyKind;
  version: number;
  status: PolicyStatus;
  effectiveFrom: number | null;
  effectiveTo: number | null;
  bodyHtml: string;
  majorChange: boolean;
  reconsentRequired: boolean;
  /** 파는 사이트의 약관을 변경하는 이유. 방문자에게 보인다 */
  changeReason?: string | null;
  approval: FakeApproval | null;
  /** 만들 때의 설정 요약 */
  facts: Record<string, string>;
  /** 아동용 안내가 맞춰 본 처리방침의 버전 (`privacy_checked_version`). 다른 종류는 null */
  privacyChecked?: number | null;
  createdAt: number;
  updatedAt: number;
  lockVersion: number;
  /** 템플릿으로 만들거나 다시 만든 항목(제목 → 그때의 본문). 직전 버전을 복사한 초안은 그 버전의 것을 이어받고, 직접 쓴 문서는 없다 */
  generated?: Record<string, string>;
  /** 시행할 때 시스템이 판정한 것과 관리자가 답한 것. 초안은 없다 */
  enforcement?: PolicyEnforcementRecord;
}

/** 초안의 입력 단계에서 받은 답 (`PolicyAnswer`) */
export interface FakePolicyAnswer {
  /** 칸 이름 → 값: 글, 여러 개 고른 것, 행 (`PolicyAnswer.fields`) */
  fields: Record<string, string | string[] | Record<string, string>[]>;
  reason: string | null;
}

interface SettingDefinition {
  key: string;
  label: string;
  help: string | null;
  /** (?)로 펼치는 보조 도움말(서버의 `.help.more`) */
  moreHelp?: string;
  /** 늘 보이는 도움말의 법 근거(서버의 `.help.basis.*`) */
  basis?: { law: string; article: string; summary: string; href: string };
  /** 사이트 설정 화면의 탭. 서버처럼 제목은 푼 글이다 */
  group: { id: string; title: string; order: number };
  format: 'string' | 'boolean' | 'integer' | 'duration' | 'period' | 'enum' | 'list' | 'json';
  options: string[];
  /** 고를 값의 이름표(서버의 `kasl.settings.key.<키>.option.<값>`). 없으면 빈 것 */
  optionLabels?: Record<string, string>;
  localized: boolean;
  superAdminOnly: boolean;
  permission: string | null;
  requiresReauth: boolean;
  requiresReason: boolean;
  readOnly: boolean;
  /** 꼭 채울 값(서버의 `required`). 없으면 아니다 */
  required?: boolean;
  defaultValue: unknown;
  /** 값을 거부할 이유(문구). 없으면 통과 */
  validate?: (value: unknown) => string | null;
  /** 정수의 범위와 단위(서버의 `range`·`.unit`) */
  min?: number;
  max?: number;
  unit?: string;
  /** 이 키를 바꾸는 전용 화면(서버의 `screen`) */
  screen?: string;
  /** 사유 하나로 함께 저장하는 묶음 폼의 id */
  form?: string;
  /** 읽기 전용 칸의 요약 글(서버의 `summary`) */
  summary?: (value: unknown, host: SiteHost) => string | null;
  /** AI 모듈의 키: 모듈이 없거나 AI를 켜지 않은 사이트(`host.ai === null`)에는 나오지 않는다 */
  ai?: boolean;
}

/** 묶음 폼 (서버의 `SettingFormItem`) */
interface FakeSettingForm {
  title: string;
  help: string | null;
  basis: string[];
  inactive: (host: SiteHost) => string | null;
}

interface StoredSetting {
  value: unknown;
  version: number;
  updatedAt: number;
}

interface FakeRedirect {
  id: number;
  oldPath: string;
  newPath: string;
  prefix: boolean;
  source: string;
  note: string | null;
  createdBy: number | null;
  createdAt: number;
}

/** 점검 일정 하나 (`kasl.maintenance_schedule`) */
interface FakeMaintenance {
  startsAt: number;
  endsAt: number;
  /** 언어 → 내용. 적지 않은 언어는 없다 */
  reasons: Record<string, string>;
  updatedByName: string;
  updatedAt: number;
  version: number;
}

/** 시작 전 안내를 보이는 시간(`kasl.maintenance.notice-lead-time`의 기본값 72시간) */
const MAINTENANCE_LEAD_MS = 72 * 60 * 60 * 1000;
const MAINTENANCE_MAX_MS = 7 * DAY;
const MAINTENANCE_REASON_MAX = 100;
export const MAINTENANCE_SCHEDULE_URL = '/api/admin/maintenance-schedule';
export const MAINTENANCE_NOTICE_URL = '/api/public/maintenance-notice';

export interface SiteState {
  site: 'styleguide' | 'demo';
  policies: FakePolicy[];
  nextPolicyId: number;
  /** 로그인한 관리자가 마지막으로 연 내부 관리계획의 버전. 0이면 연 적이 없다 */
  internalPlanRead: number;
  /** 지금의 설정 요약. 시행 중인 버전을 만들 때의 값과 다르면 "갱신 필요"다 */
  facts: Record<string, string>;
  /** 만 14세 미만 가입을 켰는지(사실 `member.under-14` = `guardian-consent`). 켜면 아동용 개인정보 안내가 생긴다 */
  under14: boolean;
  /** 이용약관을 시행해 두어야 하는 사이트인지 (`PolicyDocuments.termsPurpose`) */
  termsNeeded: boolean;
  /** 이용약관이 누구에게 적용되는지 (`PolicyDocuments.termsAudience`). 처음 값은 회원만 있는 사이트다 */
  termsAudience: 'MEMBERS' | 'GUESTS' | 'BUYERS' | 'BOTH';
  /** 회원 댓글만 받을 때 시행한 이용약관이라 비회원이 쓴 댓글을 다루지 않는지. 새 버전을 시행하면 풀린다 */
  termsGuestsUncovered: boolean;
  /** 켠 기능 가운데 시행 중인 처리방침이 다루지 않아 받지 않는 것. 새 버전을 시행하면 풀린다 */
  privacyGaps: PrivacyPolicyGap[];
  /** 키 → 언어(없으면 빈 글자) → 저장된 값 */
  settings: Map<string, Map<string, StoredSetting>>;
  /** AI 크롤러 설정을 바꾼 뒤 앞단 반영을 기다리는 값 */
  aiPending: { policy: 'BLOCK' | 'ALLOW'; at: number } | null;
  /** 운영 알림 메일을 받는 사람 수 */
  alertRecipients: number;
  redirects: FakeRedirect[];
  nextRedirectId: number;
  /** 점검 일정. 처음에는 없다 */
  maintenance: FakeMaintenance | null;
  /** 운영 주체의 법적 성격의 여섯 답. 처음에는 민간 비영리, 회원 사실이 민감정보가 아님, 규모에 따른 의무 없음 */
  legal: FakeLegal;
  /** 처리방침에 적는 정보. 처음에는 처리자 이름만 있다(설정 파일의 처음 값과 같다) */
  contacts: FakeContacts;
  /** 담당부서가 따로 없다고 골랐는지 */
  contactsNoDepartment: boolean;
  contactsVersion: number;
  /** 처리방침 초안의 입력 단계 답 (`kasl.legal.policy-answers`) */
  policyAnswers: Record<string, FakePolicyAnswer>;
  policyAnswersVersion: number;
  policyAnswersAt: number | null;
}

/** 처리방침에 적는 정보 (`PolicyContactsView`의 값 부분) */
export interface FakeContacts {
  processorName: string;
  officerName: string;
  officerTitle: string;
  officerPhone: string;
  officerEmail: string;
  officerDepartment: string;
  accessDepartment: string;
  accessContact: string;
}

/** 설정 파일의 처음 처리자 이름(`kasl.legal.processor-name`) */
const CONFIGURED_PROCESSOR_NAME = '예시문화재단';
const CONTACT_FIELDS = [
  'processorName',
  'officerName',
  'officerTitle',
  'officerPhone',
  'officerEmail',
  'officerDepartment',
  'accessDepartment',
  'accessContact',
] as const;

/** 운영 주체의 법적 성격의 여섯 답 (`LegalProfileView`의 답 부분) */
export interface FakeLegal {
  organizationType: string;
  childProtectionFacilities: string[];
  sensitiveMembership: string;
  telecomBusiness: string;
  damageGuarantee: string;
  ciso: string;
  preventiveMeasureOperator: string;
  /** 물건이나 유료 서비스의 판매 선언. 팔지 않는 사이트는 null이다 */
  sales: FakeSales | null;
}

/** 판매 선언 (`LegalProfileView.sales`) */
export interface FakeSales {
  kinds: string[];
  guestBuyers: boolean;
  recurring: string;
  nonprofit: boolean;
}

/** `FakeWorldPatch` 가운데 사이트 운영 쪽 항목 */
export interface FakeSitePatch {
  /**
   * `empty`: 처리방침과 내부 관리계획이 하나도 없다. `scheduled`: 처리방침의 다음 버전(중대한 변경)이 시행 예정이다.
   * `draft`: 처리방침의 다음 버전 초안이 있다(빈 자리 표시가 남아 있다).
   */
  policies?: 'empty' | 'scheduled' | 'draft';
  /**
   * 초안 작성 도우미로 초안을 만들 준비. `settings`: 보호책임자와 열람 안내 문구를 정했다(질문만 남는다). `all`: 견본의 모든 질문에도
   * 답했다. 주지 않으면 처음 상태다: 저장하고 초안을 만들려 하면 빠진 항목의 목록이 나온다
   */
  policyReady?: 'settings' | 'all';
  /** 물건이나 유료 서비스를 파는 사이트다(구성 파일의 판매 선언). 주지 않으면 팔지 않는 사이트다 */
  selling?: boolean;
  /** 내부 관리계획 버전 1이 시행 중이다(`/internal-plan`에 본문이 보인다) */
  currentPlan?: boolean;
  /** 다른 관리자가 그 버전을 먼저 고친 상황(잠금 값이 올라간다) */
  touchPolicy?: number;
  /** 처리방침을 만든 뒤 사이트 설정이 달라진 상황("갱신 필요") */
  policyFactsChanged?: boolean;
  /**
   * 아동용 개인정보 안내. `available`: 만 14세 미만 가입을 켰고 아직 버전이 없다. `current`: 버전 1이 시행 중이다.
   * `check`: 버전 1이 시행 중인데 처리방침이 그 뒤에 바뀌어 확인이 필요하다.
   */
  childPrivacy?: 'available' | 'current' | 'check';
  /**
   * 이용약관. `needed`: 가입을 받는데 시행한 버전이 없다(공개 준비 단계와 점검 알림이 생긴다). `current`: 버전 1이 시행 중이다.
   * `upcoming`: 버전 1이 이전 버전, 버전 2가 시행 중이고 버전 3이 시행 예정이다.
   * `adverse`: 회원에게 불리한 변경인 버전 2가 시행 중이다(버전 1에 동의한 견본 회원은 다시 동의해야 한다). `adverse-again`: 그 뒤 버전 3도 시행됐다.
   * `guests-uncovered`: 도우미로 만든 버전 1을 시행한 뒤 비회원 댓글을 켰다(그 조항이 없어 비회원 댓글을 받지 않는다).
   * 주지 않으면 만들 수는 있지만 알리지 않는다
   */
  terms?:
    | 'needed'
    | 'current'
    | 'upcoming'
    | 'upcoming-adverse'
    | 'adverse'
    | 'adverse-again'
    | 'guests-uncovered';
  /**
   * 이용약관이 적용되는 사람. `GUESTS`: 회원 없이 비회원 댓글만 받는 사이트의 확인 목록·도우미·문구, `BOTH`: 회원과 비회원 댓글.
   * `terms`와 함께 쓰면 버전의 표시(다시 동의)도 이 값을 따른다
   */
  termsAudience?: 'MEMBERS' | 'GUESTS' | 'BUYERS' | 'BOTH';
  /** 처리방침을 시행한 뒤 켜서 그 처리방침이 다루지 않는 기능(비회원 댓글, 방문자 AI) */
  privacyGaps?: PrivacyPolicyGap[];
  /** 다른 관리자가 그 설정을 먼저 바꾼 상황(버전이 올라간다) */
  touchSetting?: string;
  /** AI 크롤러 설정을 그 값으로 바꾼 뒤 앞단 반영을 기다리는 상황 */
  aiCrawlersPending?: 'BLOCK' | 'ALLOW';
  /** 운영 알림 메일을 받는 사람이 없는 상황 */
  noAlertRecipients?: boolean;
  /** 리다이렉트 규칙을 모두 비운다 */
  redirects?: 'empty';
  /** 리다이렉트 규칙을 이만큼 더 만든다(쪽 나눔을 보려고) */
  extraRedirects?: number;
  /**
   * 점검 일정. `upcoming`: 하루 뒤 두 시간 동안(안내가 보인다). `ongoing`: 한 시간 전에 시작해 한 시간 뒤 끝난다.
   * `later`: 열흘 뒤(아직 안내 기간 전이다). `ended`: 이미 끝났다(관리자 화면에만 남는다). `none`: 지운다.
   */
  maintenance?: 'upcoming' | 'ongoing' | 'later' | 'ended' | 'none';
  /** 다른 관리자가 점검 일정을 먼저 고친 상황(버전이 올라간다) */
  touchMaintenance?: boolean;
  /**
   * 운영 주체의 법적 성격. `all-duties`: 질문 2~7이 모두 의무가 있는 쪽의 답이다. `child-protection`: 민간 비영리이고
   * 아청법 제34조 ②의 청소년활동시설이다. `sensitive`: 회원 사실이 민감정보다
   */
  legal?: 'all-duties' | 'child-protection' | 'sensitive';
}

/** 계정과 세션의 상태. `fake-api.ts`가 자기 상태로 채워 준다 */
export interface SiteHost {
  superAdmin: boolean;
  me: { id: number };
  /** 재인증이 유효하지 않으면 403 `reauth-required`를 던진다 */
  requireReauth: () => void;
  /** AI 모듈의 상태(사이트 설정의 AI 탭). 모듈이 없거나 켜지 않았으면 null (`aiSettingsHost`) */
  ai?: { visitor: boolean; glossaryTerms: number; glossaryKeep: number } | null;
  /** 열람 요구에 답변할 때 넣는 안내 문구를 표시하는 방법을 정했는지(`fake-retention.ts`) */
  accessNoticeDecided: boolean;
}

/* ---------- 처음 상태 ---------- */

const PRIVACY_SECTIONS: [string, string][] = [
  ['처리 목적', '법 제30조 제1항 제1호'],
  ['처리·보유 기간', '법 제30조 제1항 제2호'],
  ['제3자 제공', '법 제30조 제1항 제3호'],
  ['파기 절차·방법', '법 제30조 제1항 제3호의2'],
  ['처리위탁', '법 제30조 제1항 제4호'],
  ['가명정보', '법 제30조 제1항 제4호의2'],
  ['권리·의무와 행사 방법', '법 제30조 제1항 제5호'],
  ['보호책임자', '법 제30조 제1항 제6호'],
  ['자동 수집 장치', '법 제30조 제1항 제7호'],
  ['처리 항목', '시행령 제31조 제1항 제1호'],
  ['국외 이전', '시행령 제31조 제1항 제2호'],
  ['안전성 확보조치', '시행령 제31조 제1항 제3호'],
  ['국외에서 직접 수집 시 국가', '시행령 제31조 제1항 제4호'],
  ['국내대리인', '법 제31조의2 제4항'],
];
const PLAN_SECTIONS = [
  '보호 조직 구성·운영',
  '보호책임자 자격·지정',
  '보호책임자·취급자의 역할·책임',
  '취급자 관리·감독·교육',
  '접근 권한 관리',
  '접근통제',
  '암호화',
  '접속기록 보관·점검',
  '악성프로그램 방지',
  '취약점 점검',
  '물리적 안전조치',
  '출력·복사 시 안전조치',
  '파기',
  '유출사고 대응 계획',
  '위험 분석·관리',
  '수탁자 관리·감독',
  '수립·변경·승인',
  '그 밖에 필요한 사항',
];

/** 아동용 개인정보 안내의 쉬운 말 제목 (`PolicyTemplates.CHILD_SECTIONS`, 작성지침 부록 2) */
const CHILD_SECTIONS = [
  '내 정보는 무엇에 이용되나요?',
  '어떤 정보를 받나요?',
  '내 정보를 언제까지 보관(저장)하나요?',
  '내 정보는 어떻게 지우나요?',
  '내 정보를 다른 사람에게 주나요?',
  '내 정보가 다른 나라로 가나요?',
  '내 정보를 어떻게 지키나요?',
  '홈페이지가 자동으로 모으는 정보가 있나요?',
  '나는 어떤 권리가 있나요?',
  '도움이 필요하면 어디에 물어보나요?',
];

/** 시행 중인 아동용 안내의 견본 본문(지어낸 글이다) */
/** 이용약관의 견본 본문(지어낸 글이다) */
const termsSample = (purpose: string) =>
  `<h2>제1조(목적)</h2><p>이 약관은 데모문화재단 홈페이지의 ${purpose}을 정합니다.</p>` +
  '<h2>제2조(이용 제한)</h2><p><strong>다른 사람의 권리를 침해한 회원은 이용이 제한될 수 있습니다.</strong></p>';

/** 시행 예정인 이용약관의 견본: 조 하나를 끼워 넣어 뒤의 번호가 밀리고, 항 하나의 글이 바뀐다 */
const TERMS_UPCOMING =
  '<h2>제1조(목적)</h2><p>이 약관은 데모문화재단 홈페이지의 이용 조건과 절차, 책임을 정합니다.</p>' +
  '<h2>제2조(용어)</h2><p>회원은 이 약관에 동의하고 가입한 사람입니다.</p>' +
  '<h2>제3조(이용 제한)</h2><p><strong>다른 사람의 권리를 침해한 회원은 이용이 제한될 수 있습니다.</strong></p>';

const CHILD_SAMPLE =
  '<p>데모문화재단은 어린이 여러분의 개인정보를 소중하게 지켜요.</p>' +
  '<h2>내 정보는 무엇에 이용되나요?</h2><p>회원으로 가입하고 로그인할 수 있게 해요.</p>' +
  '<h2>도움이 필요하면 어디에 물어보나요?</h2><p>윤정호 (전화 02-0000-0000)</p>';

/**
 * 초안 작성 도우미의 질문 (`PolicyQuestions`의 일부). 견본은 처리방침 등의 여섯과 이용약관의 하나만 묻는다:
 * 법의 빈틈인 선택(초대받는 사람의 이메일을 처리하는 근거, 고른 근거에 따라 법령 글 칸), 표의 행(수탁자, 처리방침과 내부 관리계획이 함께 쓴다),
 * 사이트 밖에서 받는 개인정보(근거에 따라 법령 글 칸), 아동용 안내의 파생 질문(수탁자, 처리방침의 답으로 미리 채운다),
 * 내부 관리계획의 질문 둘(보호책임자의 지정 근거, 서버가 있는 곳), 이용약관의 선택(견본은 누구나 가입하는 사이트라 가입할 수
 * 있는 사람은 묻지 않는다). 칸 정의는 서버의 목록 스냅숏(`policy-questions-catalog.txt`)과 같다
 */
const FAKE_QUESTIONS = [
  { id: 'invite-basis', type: 'basis', lawGap: true, kinds: ['PRIVACY_POLICY'], from: null },
  {
    id: 'trustees',
    type: 'rows',
    lawGap: false,
    kinds: ['PRIVACY_POLICY', 'INTERNAL_PLAN'],
    from: null,
  },
  {
    id: 'other-processing',
    type: 'other-processing',
    lawGap: false,
    kinds: ['PRIVACY_POLICY'],
    from: null,
  },
  { id: 'child-trustees', type: 'rows', lawGap: false, kinds: ['CHILD_PRIVACY'], from: 'trustees' },
  { id: 'plan-2', type: 'plan-2', lawGap: false, kinds: ['INTERNAL_PLAN'], from: null },
  { id: 'plan-11', type: 'plan-11', lawGap: false, kinds: ['INTERNAL_PLAN'], from: null },
  {
    id: 'terms-automated-signup',
    type: 'terms-automated',
    lawGap: false,
    kinds: ['TERMS'],
    from: null,
  },
  {
    id: 'terms-sales-withdrawal',
    type: 'terms-withdrawal',
    lawGap: false,
    kinds: ['TERMS'],
    from: null,
  },
  {
    id: 'terms-sales-shipping',
    type: 'terms-shipping',
    lawGap: false,
    kinds: ['TERMS'],
    from: null,
  },
] as const;
type FakeQuestion = (typeof FAKE_QUESTIONS)[number];
/** 파는 사이트의 약관에 들어가는 값 (`PolicyQuestionsView.SalesValues`). 팔지 않으면 null */
const termsSales = (state: SiteState) =>
  state.legal.sales === null
    ? null
    : {
        kinds: state.legal.sales.kinds.map((kind) => kind.toLowerCase()),
        buyers: state.legal.sales.guestBuyers ? 'anyone' : 'members',
        recurring: state.legal.sales.recurring.toLowerCase().replaceAll('_', '-'),
        escrow: state.legal.sales.kinds.includes('GOODS') ? 'deposit' : null,
        contact: '02-0000-0000, shop@example.org',
      };
/** 이용약관의 질문은 그 사이트의 약관에 있는 자리만 묻는다 */
const termsQuestionAsked = (state: SiteState, id: string) => {
  if (id === 'terms-sales-withdrawal') return state.legal.sales !== null;
  if (id === 'terms-sales-shipping') return state.legal.sales?.kinds.includes('GOODS') === true;
  return state.termsAudience === 'MEMBERS' || state.termsAudience === 'BOTH';
};
/** 그 종류에 묻는 질문. 회원이 없는 사이트의 약관은 가입에 관한 것을 묻지 않는다 */
const questionsOf = (state: SiteState, kind: PolicyKind) =>
  FAKE_QUESTIONS.filter(
    (question) =>
      (question.kinds as readonly PolicyKind[]).includes(kind) &&
      (kind !== 'TERMS' || termsQuestionAsked(state, question.id)),
  );
const BASIS_OPTIONS = [
  { id: 'consent', needsText: false },
  { id: 'law', needsText: true },
  { id: 'contract', needsText: false },
  { id: 'vital-interest', needsText: false },
  { id: 'legitimate-interest', needsText: false },
  { id: 'public-safety', needsText: false },
];
const NONE_OR_ROWS = [
  { id: 'none', needsText: false },
  { id: 'rows', needsText: false },
];
const BASIS_TEXT: Record<string, string> = {
  consent: '「개인정보 보호법」 제15조제1항제1호(정보주체의 동의)',
  law: '「개인정보 보호법」 제15조제1항제2호(법률의 특별한 규정·법령상 의무: {0})',
  contract: '「개인정보 보호법」 제15조제1항제4호(계약의 체결·이행)',
  'vital-interest': '「개인정보 보호법」 제15조제1항제5호(급박한 생명·신체·재산의 이익)',
  'legitimate-interest': '「개인정보 보호법」 제15조제1항제6호(개인정보처리자의 정당한 이익)',
  'public-safety': '「개인정보 보호법」 제15조제1항제7호(공중위생 등 공공의 안전)',
};

/**
 * 필수 항목과 그 내용이 적히는 본문의 제목 (`PolicyChecklist`). 제목이 없는 항목은 이 견본에서 해당 사항이 없다. `unknown`은 해당되는지
 * 시스템이 모르는 항목이라 관리자가 "해당 사항 없음"으로 답할 수 있다
 */
const PRIVACY_ITEMS: { id: string; heading?: string; unknown?: boolean }[] = [
  { id: 'privacy-purpose', heading: '처리 목적' },
  { id: 'privacy-retention', heading: '처리·보유 기간' },
  { id: 'privacy-third-party', heading: '제3자 제공', unknown: true },
  { id: 'privacy-destruction', heading: '파기 절차·방법' },
  { id: 'privacy-sensitive' },
  { id: 'privacy-entrustment', heading: '처리위탁', unknown: true },
  { id: 'privacy-pseudonymized', heading: '가명정보', unknown: true },
  { id: 'privacy-rights', heading: '권리·의무와 행사 방법' },
  { id: 'privacy-officer', heading: '보호책임자' },
  { id: 'privacy-auto-collection', heading: '자동 수집 장치' },
  { id: 'privacy-items', heading: '처리 항목' },
  { id: 'privacy-overseas', heading: '국외 이전', unknown: true },
  { id: 'privacy-safety', heading: '안전성 확보조치' },
  { id: 'privacy-overseas-direct' },
];
const PLAN_ITEMS = PLAN_SECTIONS.map((title, index) => ({
  id: `plan-${index + 1}`,
  heading: `${index + 1}. ${title}`,
  unknown: false,
}));
/** 이용약관의 필수 항목. 회원이 없는 사이트는 둘, 구매자만 있는 사이트는 하나뿐이다 */
const termsItems = (state: SiteState): string[] => {
  if (state.termsAudience === 'BUYERS') return ['terms-buyer-important'];
  return state.termsAudience === 'GUESTS'
    ? ['terms-measures', 'terms-guest-important']
    : ['terms-measures', 'terms-restriction', 'terms-important', 'terms-no-deemed-consent'];
};

/** 처리방침의 항목 하나를 지금의 답으로 만든다 */
function privacySection(state: SiteState, title: string, basis: string): string {
  const fill = `<p>[작성 필요: ${title} (${basis})]</p>`;
  const answers = state.policyAnswers;
  if (title === '처리 목적') {
    const invite = answers['invite-basis']?.fields;
    const choice = invite?.['choice'];
    const law = invite?.['text'];
    const text = typeof choice === 'string' ? BASIS_TEXT[choice] : undefined;
    return (
      `<h2>${title}</h2>${fill}` +
      (text === undefined
        ? '<p>초대의 처리 근거: [작성 필요: 초대받는 사람의 이메일을 처리하는 근거]</p>'
        : `<p>초대의 처리 근거: ${text.replace('{0}', typeof law === 'string' ? law : '')}</p>`)
    );
  }
  if (title === '처리위탁') {
    const trustees = answers['trustees']?.fields;
    if (trustees?.['choice'] === 'none') return `<h2>${title}</h2><p>위탁하지 않습니다.</p>`;
    const given = trustees?.['rows'];
    const rows = Array.isArray(given)
      ? given.filter((row): row is Record<string, string> => typeof row === 'object')
      : [];
    return rows.length === 0
      ? `<h2>${title}</h2><p>[작성 필요: 수탁자와 위탁 업무]</p>`
      : `<h2>${title}</h2>${rows.map((row) => `<p>${row['name'] ?? ''}: ${row['task'] ?? ''}</p>`).join('')}`;
  }
  return `<h2>${title}</h2>${fill}`;
}

/** 출력본을 제목(h2)마다 나눈다. 첫 제목 앞은 머리말(제목이 빈 글자)이다 */
function splitSections(html: string): { heading: string; html: string }[] {
  return html
    .split(/(?=<h2[\s>])/)
    .filter((part) => part !== '')
    .map((part) => {
      const match = /^<h2[^>]*>(.*?)<\/h2>/.exec(part);
      return { heading: match === null ? '' : plainText(match[1] ?? ''), html: part };
    });
}

/** 도우미가 만든 항목들(제목마다의 본문). 그 뒤에 손으로 고쳤는지 이것과 비교한다 */
const generatedOf = (html: string) =>
  Object.fromEntries(splitSections(html).map((section) => [section.heading, section.html]));

/** 초안 템플릿: 제목과 `[작성 필요: …]` 자리 (`PolicyTemplates.blank`). 처리방침은 입력 단계의 답을 넣는다 */
function draftTemplate(state: SiteState, kind: PolicyKind): string {
  if (kind === 'TERMS') return termsTemplate(state);
  return kind === 'PRIVACY_POLICY'
    ? PRIVACY_SECTIONS.map(([title, basis]) => privacySection(state, title, basis)).join('')
    : blankTemplate(kind);
}

/** 회원과 비회원의 댓글을 모두 받는 사이트의 약관에만 있는 조 */
const GUEST_ARTICLE = '제18조(비회원이 쓴 댓글)';

/** 이용약관의 초안(지어낸 글이다. 서버는 `terms.properties`의 조항으로 만든다). 답이 들어가는 조항만 둔다 */
function termsTemplate(state: SiteState): string {
  const answer = (id: string, field: string) => {
    const value = state.policyAnswers[id]?.fields[field];
    return typeof value === 'string' ? value : null;
  };
  // 문의를 받는 곳은 묻지 않고 처리방침의 보호책임자 연락처를 쓴다
  const { officerDepartment, officerName, officerPhone } = state.contacts;
  const contact =
    [officerDepartment || officerName, officerPhone].filter(Boolean).join(' ') ||
    '[작성 필요: 문의를 받는 곳]';
  // 서버의 제1조처럼 개인정보처리자 이름을 적는다
  const name = processorNameOf(state);
  const period =
    answer('terms-sales-withdrawal', 'choice') === null
      ? '[작성 필요: 청약철회를 할 수 있는 기간(일)]'
      : `${answer('terms-sales-withdrawal', 'withdrawal-days') ?? '7'}일`;
  const shippingAnswer = answer('terms-sales-shipping', 'choice');
  const shipping = !termsQuestionAsked(state, 'terms-sales-shipping')
    ? ''
    : shippingAnswer === null
      ? ' [작성 필요: 구매자가 마음을 바꾸어 청약철회를 하면 주문할 때 지급한 배송비를 환급하는지]'
      : ` 주문할 때 지급한 배송비를 운영자가 환급${shippingAnswer === 'keep' ? '하지 않습니다' : '합니다'}.`;
  const withdrawal = (number: number) =>
    state.legal.sales === null
      ? ''
      : `<h2>제${number}조(청약철회)</h2><p>구매자는 문서를 받은 날부터 ${period} 안에 청약철회를 할 수 있습니다.${shipping}</p>`;
  if (state.termsAudience === 'BUYERS') {
    return (
      `<h2>제1조(목적)</h2><p>이 약관은 ${name}의 홈페이지에서 상품을 구매하는 조건과 절차를 정합니다.</p>` +
      withdrawal(9) +
      '<h2>제13조(불만의 처리와 분쟁의 해결)</h2><p>구매자의 문의를 다음 연락처로 받습니다: 02-0000-0000, shop@example.org.</p>'
    );
  }
  if (state.termsAudience === 'GUESTS') {
    return (
      `<h2>제1조(목적)</h2><p>이 약관은 ${name}의 홈페이지에서 방문자가 올리는 게시물을 운영하는 기준과 절차를 정합니다.</p>` +
      `<h2>제11조(문의와 분쟁의 해결)</h2><p>문의와 이의는 다음 연락처로 받습니다: ${contact}.</p>` +
      withdrawal(16)
    );
  }
  const automated = answer('terms-automated-signup', 'choice');
  const rule =
    automated === null
      ? '[작성 필요: AI·자동 프로그램에 의한 가입과 이용을 허용하는지]'
      : automated === 'allow'
        ? '자동 프로그램으로 가입할 수 있습니다.'
        : '자동 프로그램으로 가입할 수 없습니다.';
  return (
    `<h2>제1조(목적)</h2><p>이 약관은 ${name}의 홈페이지에서 회원 서비스를 이용하는 조건과 절차를 정합니다.</p>` +
    `<h2>제10조(AI·자동 프로그램에 의한 가입과 이용)</h2><p>${rule}</p>` +
    `<h2>제17조(문의와 분쟁의 해결)</h2><p>문의는 다음 연락처로 받습니다: ${contact}.</p>` +
    (state.termsAudience === 'BOTH'
      ? `<h2>${GUEST_ARTICLE}</h2><p>회원이 아닌 방문자가 쓴 댓글에도 게시물의 신고와 조치에 관한 조항을 적용합니다.</p>`
      : '') +
    withdrawal(state.termsAudience === 'BOTH' ? 23 : 22)
  );
}

function blankTemplate(kind: Exclude<PolicyKind, 'TERMS'>): string {
  if (kind === 'CHILD_PRIVACY') {
    return CHILD_SECTIONS.map(
      (title) => `<h2>${title}</h2><p>[작성 필요: ${title}을(를) 쉬운 말로]</p>`,
    ).join('');
  }
  return kind === 'PRIVACY_POLICY'
    ? PRIVACY_SECTIONS.map(
        ([title, basis]) => `<h2>${title}</h2><p>[작성 필요: ${title} (${basis})]</p>`,
      ).join('')
    : PLAN_SECTIONS.map(
        (title, index) => `<h2>${index + 1}. ${title}</h2><p>[작성 필요: ${title}]</p>`,
      ).join('');
}

/** 견본 본문(지어낸 글이다). 버전마다 한 문단이 다르다 */
const sampleBody = (retention: string, extra = '') =>
  '<h2>처리 목적</h2><p>데모문화재단은 문의에 답하기 위해 개인정보를 처리합니다.</p>' +
  `<h2>처리·보유 기간</h2><p>문의 내용은 접수한 날부터 ${retention} 보관한 뒤 파기합니다.</p>` +
  '<h2>처리 항목</h2><ul><li><p>이름, 이메일 주소</p></li><li><p>전화번호(선택)</p></li></ul>' +
  '<h2>보호책임자</h2><p>보호책임자: 윤정호 (전화 02-0000-0000, privacy@example.org)</p>' +
  extra;

const BASE_FACTS: Record<string, string> = {
  'legal.processor-name': CONFIGURED_PROCESSOR_NAME,
  'form.contact.personal-data': 'true',
  'form.contact.retention': 'P1Y',
  'retention.audit-log': 'P3Y',
  'review.access-interval': 'P1M',
};

/** 코어의 기본 묶음(`SettingGroup`)과 견본 사이트의 묶음. 묶음을 붙이지 않은 키는 "기타"다 */
const GROUP = {
  basic: { id: 'basic', title: '기본 정보', order: 100 },
  privacy: { id: 'privacy', title: '개인정보 처리방침', order: 150 },
  search: { id: 'search', title: '검색·AI 수집', order: 200 },
  security: { id: 'security', title: '보안·접근', order: 300 },
  review: { id: 'review', title: '정기 점검', order: 400 },
  report: { id: 'report', title: '신고 처리', order: 349 },
  copyright: { id: 'copyright', title: '저작권', order: 350 },
  ai: { id: 'ai', title: 'AI', order: 500 },
  sample: { id: 'sample', title: '견본 기능', order: 600 },
  other: { id: 'other', title: '기타', order: 2147483647 },
} as const;

const SETTING_DEFINITIONS: SettingDefinition[] = [
  {
    key: 'kasl.site.name',
    group: GROUP.basic,
    label: '사이트 이름',
    help: '검색 결과와 브라우저 탭의 "페이지 제목 - 사이트 이름"과 사이트가 보내는 이메일에 사용됩니다.',
    format: 'string',
    options: [],
    localized: true,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: false,
    readOnly: false,
    required: true,
    defaultValue: '',
    validate: (value) =>
      String(value).length > 100 ? '사이트 이름은 100자까지 넣을 수 있습니다.' : null,
  },
  {
    key: 'kasl.seo.google-site-verification',
    group: GROUP.search,
    label: 'Google Search Console 소유 확인 값',
    help: 'Search Console이 알려 준 메타 태그의 content 값만 입력합니다.',
    format: 'string',
    options: [],
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: false,
    readOnly: false,
    defaultValue: '',
    validate: (value) =>
      /^[A-Za-z0-9_=.:-]{0,200}$/.test(String(value))
        ? null
        : '소유 확인 값은 영문, 숫자와 _ = . : - 로 200자까지 넣을 수 있습니다.',
  },
  {
    key: 'kasl.seo.ai-crawlers',
    group: GROUP.search,
    label: 'AI 크롤러',
    help: '허용하면 ChatGPT, Claude 등 AI 회사가 이 사이트의 공개 글을 학습에 사용할 수 있습니다. 이미 학습된 내용은 되돌릴 수 없습니다. 검색엔진(Google, 네이버) 노출에는 영향이 없습니다. 이 설정은 robots.txt에 바로 반영됩니다.',
    format: 'enum',
    options: ['BLOCK', 'ALLOW'],
    optionLabels: { BLOCK: '차단', ALLOW: '허용' },
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: true,
    requiresReason: true,
    readOnly: false,
    defaultValue: 'BLOCK',
  },
  {
    key: 'kasl.access.admin-domestic-only',
    group: GROUP.security,
    label: '관리자 접속은 국내 IP만',
    help: '지금 접속한 IP가 차단되지 않는지 먼저 검사해야 해서 전용 화면에서만 변경할 수 있습니다.',
    format: 'boolean',
    options: [],
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: true,
    requiresReason: true,
    readOnly: true,
    defaultValue: true,
  },
  // 열람 요구에 답변할 때 넣는 안내 문구: "개인정보 처리방침" 탭의 전용 구역이 다룬다
  {
    key: 'kasl.retention.access-response-notice',
    group: GROUP.privacy,
    label: '개인정보 열람 요구의 안내 문구를 표시하는 방법',
    help: '개인정보 열람 요구에 대한 답변과 처리방침에 안내 문구를 어떻게 표시할지입니다.',
    format: 'enum',
    options: ['UNDECIDED', 'INCLUDE', 'OMIT'],
    optionLabels: {
      UNDECIDED: '정하지 않음',
      INCLUDE: '누구에게나 항상 안내함',
      OMIT: '숨긴 내역이 있는 사람에게만 안내함',
    },
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: true,
    requiresReason: false,
    readOnly: true,
    defaultValue: 'UNDECIDED',
  },
  {
    key: 'kasl.account-review.dates',
    group: GROUP.review,
    label: '정기 권한 점검 날짜',
    help: '해마다 관리자 권한을 점검할 날짜입니다. 권한 점검 화면에서 바꿉니다.',
    format: 'list',
    options: [],
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: true,
    requiresReason: false,
    readOnly: true,
    screen: '/reviews/accounts',
    defaultValue: ['03-01', '09-01'],
    validate: (value) =>
      (value as unknown[]).every(
        (item) =>
          typeof item === 'string' && /^(0[1-9]|1[0-2])-(0[1-9]|[12][0-9]|3[01])$/.test(item),
      )
        ? null
        : '날짜는 월-일(MM-dd) 모양으로 넣어 주세요. 예: 03-01',
  },
  // 아래 둘은 사이트가 더한 키의 견본이다: 권한으로 여는 키(사이트 묶음)와 법정 기준이 있는 기간(묶음 없음 → 기타)
  {
    key: 'site.sample.page-size',
    group: GROUP.sample,
    label: '목록의 한 쪽 글 수',
    help: '공개 목록의 한 쪽에 보일 글의 수입니다(5~50).',
    format: 'integer',
    options: [],
    localized: false,
    superAdminOnly: false,
    permission: 'popup-zone:UPDATE',
    requiresReauth: false,
    requiresReason: false,
    readOnly: false,
    defaultValue: 20,
    validate: (value) =>
      Number(value) >= 5 && Number(value) <= 50 ? null : '5에서 50 사이의 수를 넣어 주세요.',
  },
  {
    key: 'site.sample.inquiry-retention',
    group: GROUP.other,
    label: '문의 보관 기간',
    help: '1개월보다 짧게 둘 수 없습니다.',
    format: 'period',
    options: [],
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: true,
    readOnly: false,
    defaultValue: 'P1Y',
    validate: (value) =>
      /^P(?:\d+D|[1-9]\d*M|[1-9]\d*Y)$/.test(String(value)) && !/^P\d+D$/.test(String(value))
        ? null
        : '법정 기준보다 느슨한 값은 저장할 수 없습니다.',
  },
  ...moduleSettingDefinitions(),
];

/** 묶음 폼. 문구는 서버의 `kasl.settings.form.<id>.*`와 같다 */
const SETTING_FORMS: Record<string, FakeSettingForm> = {
  'report-auto-block': {
    title: '불법촬영물 등 신고로 바로 숨김 처리되는 글의 수',
    help: '불법촬영물 등으로 신고된 글은 접수하는 즉시 숨김 처리합니다. 거짓 신고로 많은 글이 한꺼번에 숨김 처리되지 않게 그 수를 제한합니다. 상한을 넘은 신고도 접수하지만 글은 숨김 처리하지 않고, 관리자가 바로 확인하도록 점검 알림과 운영 알림 이메일로 알립니다. 욕설, 광고, 권리침해 등 다른 사유의 신고는 접수해도 글을 바로 숨김 처리하지 않으므로 이 값과 관계없습니다.',
    basis: [],
    inactive: () => null,
  },
  'ai-admin-limits': {
    title: '관리자 AI 사용 한도',
    help: '관리자가 AI 기능을 너무 많이 사용해 비용이 늘지 않게 제한하는 한도입니다.',
    basis: [],
    inactive: () => null,
  },
  'ai-visitor-limits': {
    title: '방문자 AI 질문 한도',
    help: '방문자 AI에 질문이 몰려 비용이 늘거나 다른 방문자가 사용하지 못하는 일을 방지하는 한도입니다.',
    basis: [],
    inactive: (host) =>
      host.ai?.visitor === false
        ? '방문자 AI가 비활성화되어 있습니다. 방문자 질문 한도는 방문자 AI를 사용하도록 설정한 뒤에 정합니다.'
        : null,
  },
};

/** 선택 모듈(신고·AI)이 더하는 키. 서버의 문구와 같다 */
function moduleSettingDefinitions(): SettingDefinition[] {
  const base = {
    options: [],
    localized: false,
    superAdminOnly: true,
    permission: null,
    requiresReauth: false,
    requiresReason: false,
  };
  const copyrightDecree = (article: string) => ({
    law: '저작권법 시행령',
    article,
    summary:
      '온라인서비스제공자는 수령인의 성명과 소속부서명, 전화번호, 팩스 번호, 이메일 주소, 우편물을 받을 주소를 모두 자신의 정보통신망에 누구나 쉽게 알 수 있게 표시해야 합니다.',
    href: 'https://www.law.go.kr/법령/저작권법시행령',
  });
  const copyright = (
    key: string,
    label: string,
    help: string,
    extra: Partial<SettingDefinition> = {},
  ): SettingDefinition => ({
    ...base,
    ...extra,
    key: `kasl.copyright.agent.${key}`,
    group: GROUP.copyright,
    label,
    help,
    format: 'string',
    readOnly: true,
    defaultValue: '',
  });
  const limit = (
    key: string,
    label: string,
    help: string | null,
    form: string,
    initial: number,
    min: number,
    max: number,
  ): SettingDefinition => ({
    ...base,
    key: `kasl.ai.${key}`,
    group: GROUP.ai,
    label,
    help,
    format: 'integer',
    requiresReason: true,
    readOnly: true,
    defaultValue: initial,
    min,
    max,
    unit: '회',
    form,
    ai: true,
    validate: (value) =>
      Number(value) >= min && Number(value) <= max
        ? null
        : `${min}에서 ${max} 사이의 수를 넣어 주세요.`,
  });
  const blockLimit = (
    key: string,
    label: string,
    help: string,
    moreHelp: string,
    initial: number,
    max: number,
  ): SettingDefinition => ({
    ...base,
    key: `kasl.report.auto-block.${key}`,
    group: GROUP.report,
    label,
    help,
    moreHelp,
    format: 'integer',
    requiresReason: true,
    readOnly: true,
    defaultValue: initial,
    min: 1,
    max,
    unit: '건',
    form: 'report-auto-block',
    validate: (value) =>
      Number(value) >= 1 && Number(value) <= max
        ? null
        : `1에서 ${String(max)} 사이의 수를 입력해 주세요.`,
  });
  return [
    {
      ...base,
      key: 'kasl.report.show-blocked-titles',
      group: GROUP.report,
      label: '신고 목록에 임시조치하거나 차단한 글의 제목 보이기',
      help: '임시조치하거나 차단한 글의 제목을 신고 목록에 보일지 정합니다. 기본은 숨김입니다.',
      format: 'boolean',
      optionLabels: { true: '표시', false: '숨김' },
      readOnly: false,
      defaultValue: false,
    },
    {
      ...base,
      key: 'kasl.report.objection.channel',
      group: GROUP.report,
      label: '조치에 대한 게시자의 의견을 받는 방법',
      help: '숨김 처리하거나 임시조치하거나 삭제한 게시물의 게시자에게 의견을 어디로 보내도록 안내할지 정합니다.',
      format: 'enum',
      options: ['CONTACT', 'FORM'],
      optionLabels: { CONTACT: '문의처로 안내', FORM: '의견 제출 화면으로 안내' },
      readOnly: true,
      defaultValue: 'CONTACT',
    },
    {
      ...base,
      key: 'kasl.report.objection.removal-days',
      group: GROUP.report,
      label: '삭제를 알린 날부터 의견을 받는 날수',
      help: '삭제한 게시물의 게시자가 의견을 제출할 수 있는 기간입니다.',
      format: 'integer',
      readOnly: true,
      defaultValue: 0,
      min: 0,
      max: 180,
      unit: '일',
    },
    blockLimit(
      'member-per-day',
      '회원 한 명의 신고로 하루에 숨김 처리되는 글의 수',
      '신고한 회원마다 처음 센 신고부터 24시간 동안 셉니다. 정식 신고서를 받아 숨김 처리되는 글은 같은 수까지 따로 셉니다.',
      '값을 늘리면 여러 글을 신고한 피해자가 관리자의 확인을 기다리는 일이 줄지만, 거짓 신고로 숨김 처리되는 정상 글이 늘어날 수 있습니다. 값을 줄이면 거짓 신고의 피해는 줄지만, 불법촬영물이 관리자가 확인할 때까지 방문자에게 표시되는 일이 늘어날 수 있습니다. 이미 숨김 처리된 글, 관리자가 전에 판단한 글, 같은 회원이 같은 글을 다시 신고한 것은 세지 않습니다. 변경한 값은 바로 적용되고, 그동안 센 수는 이어집니다.',
      10,
      100,
    ),
    blockLimit(
      'guest-per-reporter-day',
      '비회원 한 사람의 신고로 하루에 숨김 처리되는 글의 수',
      '같은 인터넷 연결에서 온 비회원의 신고를 한 사람의 신고로 보고, 처음 센 신고부터 24시간 동안 셉니다. 정식 신고서를 받아 숨김 처리되는 글은 같은 수까지 따로 셉니다.',
      '값을 늘리면 여러 글을 신고한 피해자가 관리자의 확인을 기다리는 일이 줄지만, 거짓 신고로 숨김 처리되는 정상 글이 늘어날 수 있습니다. 값을 줄이면 거짓 신고의 피해는 줄지만, 불법촬영물이 관리자가 확인할 때까지 방문자에게 표시되는 일이 늘어날 수 있습니다. 이미 숨김 처리된 글, 관리자가 전에 판단한 글, 같은 사람이 같은 글을 다시 신고한 것은 세지 않습니다. 변경한 값은 바로 적용되고, 그동안 센 수는 이어집니다.',
      3,
      100,
    ),
    blockLimit(
      'guest-per-site-hour',
      '비회원의 신고로 한 시간에 숨김 처리되는 글의 수(사이트 전체)',
      '모든 비회원의 신고를 함께 세고, 정식 신고서를 받아 숨김 처리되는 글도 포함합니다. 회원의 신고는 세지 않습니다. 처음 센 신고부터 한 시간 동안 셉니다.',
      '인터넷 연결을 변경해 가며 사이트의 글을 한꺼번에 숨김 처리하는 일을 방지하는 값입니다. 값을 늘리면 여러 글을 신고한 피해자가 관리자의 확인을 기다리는 일이 줄지만, 거짓 신고로 숨김 처리되는 정상 글이 늘어날 수 있습니다. 값을 줄이면 거짓 신고의 피해는 줄지만, 불법촬영물이 관리자가 확인할 때까지 방문자에게 표시되는 일이 늘어날 수 있습니다. 변경한 값은 바로 적용되고, 그동안 센 수는 이어집니다.',
      10,
      1000,
    ),
    copyright(
      'name',
      '저작권 수령인 성명',
      '복제·전송의 중단과 재개 요구를 받을 사람입니다. 공개 페이지 "저작권 보호 안내"에 표시됩니다. 수령인을 공지하지 않으면 책임 제한을 받지 못할 수 있습니다.',
      {
        moreHelp:
          '수령인을 공지하고 정해진 절차대로 복제·전송을 중단하거나 재개하면 다른 사람의 권리 침해에 대한 책임이 면제됩니다(저작권법 제102조 제1항, 제103조 제5항). 다만 침해를 알게 된 때부터 중단 요구를 받기 전까지 생긴 책임은 제103조 제5항으로 면제되지 않습니다.',
        basis: {
          law: '저작권법',
          article: '제103조 제4항',
          summary:
            '온라인서비스제공자는 복제·전송의 중단과 재개 요구를 받을 사람(수령인)을 지정해 서비스를 이용하는 사람들이 쉽게 알 수 있게 공지해야 합니다.',
          href: 'https://www.law.go.kr/법령/저작권법',
        },
      },
    ),
    copyright('department', '저작권 수령인 소속 부서', '수령인의 소속 부서명입니다.', {
      basis: copyrightDecree('제44조 제1호'),
    }),
    {
      ...copyright(
        'no-department',
        '부서 없음(대표가 직접 받음)',
        '수령인이 속한 부서가 따로 없으면 선택합니다. 소속 부서를 "대표"로 채우고, 선택한 사람과 일시는 변경 기록에 남습니다.',
        {
          moreHelp:
            '시행령은 수령인의 "성명 및 소속부서명"을 표시하라고 하지만 부서가 없는 곳을 따로 정하지 않았습니다. 혼자 운영하면 대표가 수령인이 되어 소속 부서를 "대표"로 기재할 수 있습니다.',
        },
      ),
      format: 'boolean',
      defaultValue: false,
    },
    copyright(
      'phone',
      '저작권 수령인 전화번호',
      '공개 페이지에 표시하고, 중단 통보서의 온라인서비스제공자 연락처로도 사용합니다.',
      { basis: copyrightDecree('제44조 제2호') },
    ),
    {
      ...copyright(
        'fax-status',
        '저작권 수령인 팩스',
        '저작권 수령인이 사용하는 팩스 번호가 있는지 선택합니다. 있으면 번호를 입력합니다.',
        {
          basis: copyrightDecree('제44조 제2호'),
        },
      ),
      format: 'enum',
      options: ['UNSET', 'NUMBER', 'NONE'],
      optionLabels: { UNSET: '아직 고르지 않음', NUMBER: '팩스 번호 있음', NONE: '팩스 없음' },
      defaultValue: 'UNSET',
    },
    copyright(
      'fax',
      '저작권 수령인 팩스 번호',
      '팩스가 없으면 "팩스 없음"을 선택하고 그 이유를 입력합니다.',
      { basis: copyrightDecree('제44조 제2호') },
    ),
    copyright(
      'fax-none-reason',
      '팩스가 없는 사유',
      '법령에 정해진 기준이 없어 직접 정해야 하는 항목입니다. 나중을 위해 사유를 함께 입력해 두시기 바랍니다.',
      {
        moreHelp:
          '시행령은 팩스 번호를 표시 항목으로 들지만 팩스가 없는 경우를 정하지 않았습니다. "팩스 없음"을 골랐다면 이유를 적습니다(예: 팩스가 없어 이메일·우편으로 받음).',
      },
    ),
    copyright(
      'email',
      '저작권 수령인 이메일',
      '공개 페이지에 표시하고, 중단 통보서의 온라인서비스제공자 연락처로도 사용합니다.',
      { basis: copyrightDecree('제44조 제2호') },
    ),
    copyright('address', '우편물을 받을 주소', '공개 페이지에 표시합니다.', {
      basis: copyrightDecree('제44조 제3호'),
    }),
    {
      ...base,
      key: 'kasl.ai.paused',
      group: GROUP.ai,
      label: 'AI 기능',
      help: '멈추면 다시 사용으로 바꿀 때까지 모든 AI 요청을 멈춥니다.',
      format: 'boolean',
      optionLabels: { false: '사용', true: '사용하지 않음' },
      requiresReauth: true,
      requiresReason: true,
      readOnly: false,
      defaultValue: false,
      ai: true,
    },
    limit(
      'admin-daily-requests',
      '관리자 한 사람의 하루 요청 수',
      '작성 보조, 대체 텍스트, 번역 초안, 챗봇의 질문을 함께 셉니다. 0이면 관리자는 AI를 사용할 수 없습니다.',
      'ai-admin-limits',
      200,
      0,
      1000,
    ),
    limit(
      'admin-assistant.max-messages',
      '관리자 챗봇 대화 하나의 질문 수',
      '넘으면 새 대화를 시작합니다.',
      'ai-admin-limits',
      20,
      1,
      200,
    ),
    limit(
      'visitor-assistant.ip-per-minute',
      '방문자 한 사람의 분당 질문 수',
      '같은 인터넷 연결에서 온 질문을 한 사람의 질문으로 함께 셉니다.',
      'ai-visitor-limits',
      5,
      1,
      60,
    ),
    limit(
      'visitor-assistant.ip-per-day',
      '방문자 한 사람의 하루 질문 수',
      '하루는 한국 시간으로 셉니다.',
      'ai-visitor-limits',
      30,
      1,
      1000,
    ),
    limit(
      'visitor-assistant.max-questions',
      '방문자 대화 하나의 질문 수',
      '넘으면 새 대화를 시작합니다.',
      'ai-visitor-limits',
      10,
      1,
      50,
    ),
    {
      ...base,
      key: 'kasl.ai.translation.glossary',
      group: GROUP.ai,
      label: 'AI 번역 용어집',
      help: '원문 용어와 언어별 번역, 번역하지 않을 용어를 AI 번역 용어집 화면의 표에서 수정합니다.',
      format: 'json',
      readOnly: true,
      defaultValue: { terms: [], keep: [] },
      screen: '/ai/glossary',
      ai: true,
      summary: (_value, host) =>
        `용어 ${host.ai?.glossaryTerms ?? 0}개, 번역하지 않을 용어 ${host.ai?.glossaryKeep ?? 0}개`,
    },
  ];
}

export function createSite(site: 'styleguide' | 'demo', now: number = Date.now()): SiteState {
  const policy = (
    id: number,
    version: number,
    status: PolicyStatus,
    from: number | null,
    to: number | null,
    bodyHtml: string,
    change: Partial<FakePolicy> = {},
  ): FakePolicy => ({
    id,
    kind: 'PRIVACY_POLICY',
    version,
    status,
    effectiveFrom: from,
    effectiveTo: to,
    bodyHtml,
    majorChange: false,
    reconsentRequired: false,
    approval: null,
    facts: { ...BASE_FACTS },
    createdAt: (from ?? now) - DAY,
    updatedAt: (from ?? now) - DAY,
    lockVersion: 2,
    ...change,
  });
  return {
    site,
    // 처리방침은 이전 버전 하나와 시행 중인 버전 하나가 있고, 내부 관리계획은 아직 없다
    policies: [
      policy(1, 1, 'ARCHIVED', now - 400 * DAY, now - 100 * DAY, sampleBody('6개월')),
      policy(2, 2, 'CURRENT', now - 100 * DAY, null, sampleBody('1년')),
    ],
    nextPolicyId: 3,
    internalPlanRead: 0,
    facts: { ...BASE_FACTS },
    under14: false,
    termsNeeded: false,
    termsAudience: 'MEMBERS',
    termsGuestsUncovered: false,
    privacyGaps: [],
    settings: new Map([
      [
        'kasl.site.name',
        new Map([
          [
            'ko',
            {
              value: site === 'demo' ? 'KASL 데모' : '데모문화재단',
              version: 1,
              updatedAt: now - 30 * DAY,
            },
          ],
        ]),
      ],
    ]),
    aiPending: null,
    alertRecipients: 2,
    redirects: [
      {
        id: 3,
        oldPath: '/board/free',
        newPath: '/boards/free',
        prefix: true,
        source: 'board',
        note: null,
        createdBy: null,
        createdAt: now - 2 * DAY,
      },
      {
        id: 2,
        oldPath: '/intro',
        newPath: '/about',
        prefix: false,
        source: 'admin',
        note: '옛 소개 주소',
        createdBy: 1,
        createdAt: now - 20 * DAY,
      },
      {
        id: 1,
        oldPath: '/notice',
        newPath: '/example-posts',
        prefix: true,
        source: 'admin',
        note: null,
        createdBy: 1,
        createdAt: now - 40 * DAY,
      },
    ],
    nextRedirectId: 4,
    maintenance: null,
    contacts: {
      processorName: '',
      officerName: '',
      officerTitle: '',
      officerPhone: '',
      officerEmail: '',
      officerDepartment: '',
      accessDepartment: '',
      accessContact: '',
    },
    contactsNoDepartment: false,
    contactsVersion: 0,
    policyAnswers: {},
    policyAnswersVersion: 0,
    policyAnswersAt: null,
    legal: {
      organizationType: 'NONPROFIT',
      childProtectionFacilities: [],
      sensitiveMembership: 'NO',
      telecomBusiness: 'NO',
      damageGuarantee: 'BELOW',
      ciso: 'NOT_PROVIDER',
      preventiveMeasureOperator: 'NO',
      sales: null,
    },
  };
}

export function applySitePatch(state: SiteState, patch: FakeSitePatch): void {
  const now = Date.now();
  if (patch.legal === 'all-duties') {
    state.legal = {
      organizationType: state.legal.organizationType,
      childProtectionFacilities: ['SCHOOL'],
      sensitiveMembership: 'YES',
      telecomBusiness: 'YES',
      damageGuarantee: 'REQUIRED',
      ciso: 'REPORT',
      preventiveMeasureOperator: 'YES',
      sales: state.legal.sales,
    };
  }
  if (patch.selling === true) {
    state.legal = {
      ...state.legal,
      sales: {
        kinds: ['GOODS', 'DIGITAL', 'SERVICE'],
        guestBuyers: true,
        recurring: 'PRORATED_REFUND',
        nonprofit: state.legal.organizationType === 'NONPROFIT',
      },
    };
  }
  if (patch.legal === 'child-protection') {
    state.legal = { ...state.legal, childProtectionFacilities: ['YOUTH_ACTIVITY'] };
  }
  if (patch.legal === 'sensitive') state.legal = { ...state.legal, sensitiveMembership: 'YES' };
  if (patch.policies === 'empty') state.policies = [];
  if (patch.policyReady !== undefined) {
    state.contacts = {
      ...state.contacts,
      officerName: '윤정호',
      officerTitle: '사무국장',
      officerPhone: '02-0000-0000',
      officerEmail: 'privacy@example.org',
    };
    state.contactsNoDepartment = true;
    state.contactsVersion += 1;
  }
  if (patch.policyReady === 'all') {
    const answer = (fields: FakePolicyAnswer['fields'], reason: string | null = null) => ({
      fields,
      reason,
    });
    state.policyAnswers = {
      'invite-basis': answer({ choice: 'consent' }, '초대할 때 동의를 받음'),
      trustees: answer({ choice: 'none' }),
      'other-processing': answer({ choice: 'none' }),
      'child-trustees': answer({ choice: 'none' }),
      'plan-2': answer({ basis: 'small-business' }),
      'plan-11': answer({ server: 'cloud' }),
    };
    state.policyAnswersVersion += 1;
    state.policyAnswersAt = now;
  }
  if (patch.policies === 'scheduled' || patch.policies === 'draft') {
    const scheduled = patch.policies === 'scheduled';
    state.policies.push({
      id: state.nextPolicyId,
      kind: 'PRIVACY_POLICY',
      version: 3,
      status: scheduled ? 'SCHEDULED' : 'DRAFT',
      effectiveFrom: scheduled ? startOfDay(dateOf(now + 40 * DAY)) : null,
      effectiveTo: null,
      bodyHtml: scheduled
        ? sampleBody('2년', '<h2>제3자 제공</h2><p>제3자에게 제공하지 않습니다.</p>')
        : sampleBody(
            '1년',
            '<h2>제3자 제공</h2><p>[작성 필요: 제3자 제공 (법 제30조 제1항 제3호)]</p>',
          ),
      majorChange: scheduled,
      reconsentRequired: false,
      approval: null,
      facts: { ...state.facts },
      createdAt: now - DAY,
      updatedAt: now - DAY,
      lockVersion: 1,
    });
    state.nextPolicyId += 1;
  }
  if (patch.currentPlan === true) {
    state.policies.push({
      id: state.nextPolicyId,
      kind: 'INTERNAL_PLAN',
      version: 1,
      status: 'CURRENT',
      effectiveFrom: startOfDay(dateOf(now - 30 * DAY)),
      effectiveTo: null,
      bodyHtml:
        '<h2>1. 내부 관리계획의 목적</h2><p>데모문화재단이 개인정보를 안전하게 처리하기 위한 계획입니다.</p>' +
        '<h2>2. 개인정보 보호책임자</h2><p>보호책임자: 윤정호</p>' +
        '<h2>4. 교육</h2><ul><li><p>연 1회 이상 개인정보취급자를 교육합니다.</p></li></ul>',
      majorChange: false,
      reconsentRequired: false,
      // 내부 관리계획은 승인 기록이 있어야 시행된다
      approval: {
        name: '강미숙',
        title: '대표',
        approvedOn: dateOf(now - 31 * DAY),
        reference: null,
      },
      facts: { ...state.facts },
      createdAt: now - 31 * DAY,
      updatedAt: now - 31 * DAY,
      lockVersion: 1,
    });
    state.nextPolicyId += 1;
  }
  if (patch.touchPolicy !== undefined) {
    const target = state.policies.find((policy) => policy.id === patch.touchPolicy);
    if (target !== undefined) target.lockVersion += 1;
  }
  if (patch.policyFactsChanged === true) state.facts['form.contact.retention'] = 'P2Y';
  if (patch.childPrivacy !== undefined) {
    state.under14 = true;
    state.facts['member.under-14'] = 'guardian-consent';
    const privacy = currentOf(state, 'PRIVACY_POLICY');
    if (patch.childPrivacy !== 'available') {
      state.policies.push({
        id: state.nextPolicyId,
        kind: 'CHILD_PRIVACY',
        version: 1,
        status: 'CURRENT',
        effectiveFrom: startOfDay(dateOf(now - 20 * DAY)),
        effectiveTo: null,
        bodyHtml: CHILD_SAMPLE,
        majorChange: false,
        reconsentRequired: false,
        approval: null,
        facts: { ...state.facts },
        privacyChecked:
          privacy === undefined
            ? null
            : patch.childPrivacy === 'check'
              ? privacy.version - 1
              : privacy.version,
        createdAt: now - 21 * DAY,
        updatedAt: now - 21 * DAY,
        lockVersion: 1,
      });
      state.nextPolicyId += 1;
    }
  }
  if (patch.termsAudience !== undefined) state.termsAudience = patch.termsAudience;
  if (patch.privacyGaps !== undefined) state.privacyGaps = patch.privacyGaps;
  if (patch.terms !== undefined) {
    state.termsNeeded = true;
    // 같은 화면을 연 채 다시 부르면 그사이 새 버전이 시행된 것이 된다
    state.policies = state.policies.filter((policy) => policy.kind !== 'TERMS');
    // 버전마다 [시작한 날(며칠 전), 끝난 날, 상태]
    const versions: [number, number | null, PolicyStatus][] =
      patch.terms === 'needed'
        ? []
        : patch.terms === 'current' || patch.terms === 'guests-uncovered'
          ? [[20, null, 'CURRENT']]
          : patch.terms === 'adverse'
            ? [
                [200, 0, 'ARCHIVED'],
                [0, null, 'CURRENT'],
              ]
            : patch.terms === 'adverse-again'
              ? [
                  [200, 1, 'ARCHIVED'],
                  [1, 0, 'ARCHIVED'],
                  [0, null, 'CURRENT'],
                ]
              : [
                  [200, 20, 'ARCHIVED'],
                  [20, null, 'CURRENT'],
                  [-10, null, 'SCHEDULED'],
                ];
    const adverse = patch.terms === 'adverse' || patch.terms === 'adverse-again';
    // 시행 중인 버전은 그대로 두고, 예고한 버전만 불리한 변경이다
    const adverseAt = (status: PolicyStatus, index: number) =>
      adverse ? index > 0 : patch.terms === 'upcoming-adverse' && status === 'SCHEDULED';
    versions.forEach(([from, to, status], index) => {
      state.policies.push({
        id: state.nextPolicyId,
        kind: 'TERMS',
        version: index + 1,
        status,
        effectiveFrom: startOfDay(dateOf(now - from * DAY)),
        effectiveTo: to === null ? null : startOfDay(dateOf(now - to * DAY)),
        bodyHtml:
          status === 'SCHEDULED'
            ? TERMS_UPCOMING
            : termsSample(index === 0 ? '이용 조건' : '이용 조건과 절차'),
        majorChange: adverseAt(status, index),
        // 회원이 없는 사이트에는 다시 동의할 사람이 없다
        reconsentRequired:
          adverseAt(status, index) &&
          state.termsAudience !== 'GUESTS' &&
          state.termsAudience !== 'BUYERS',
        approval: null,
        facts: { ...state.facts },
        enforcement: {
          items: termsItems(state).map((id) => ({ id, result: 'SAME' as const })),
          processorName: { name: processorNameOf(state), inBody: true },
          answers: [],
        },
        createdAt: now - 201 * DAY,
        updatedAt: now - 201 * DAY,
        lockVersion: 1,
      });
      state.nextPolicyId += 1;
    });
    state.termsGuestsUncovered = patch.terms === 'guests-uncovered';
    if (state.termsGuestsUncovered) {
      for (const policy of state.policies.filter((item) => item.kind === 'TERMS')) {
        policy.bodyHtml = termsTemplate({ ...state, termsAudience: 'MEMBERS' }).replace(
          /\[작성 필요[^\]]*\]/g,
          '회원지원팀',
        );
        policy.generated = generatedOf(policy.bodyHtml);
      }
      state.termsAudience = 'BOTH';
    }
  }
  if (patch.touchSetting !== undefined) {
    const cells = state.settings.get(patch.touchSetting) ?? new Map<string, StoredSetting>();
    const definition = SETTING_DEFINITIONS.find((item) => item.key === patch.touchSetting);
    const locale = definition?.localized === true ? 'ko' : '';
    const stored = cells.get(locale);
    cells.set(locale, {
      value: stored?.value ?? definition?.defaultValue,
      version: (stored?.version ?? 0) + 1,
      updatedAt: now,
    });
    state.settings.set(patch.touchSetting, cells);
  }
  if (patch.aiCrawlersPending !== undefined) {
    state.settings.set(
      'kasl.seo.ai-crawlers',
      new Map([['', { value: patch.aiCrawlersPending, version: 1, updatedAt: now }]]),
    );
    state.aiPending = { policy: patch.aiCrawlersPending, at: now };
  }
  if (patch.noAlertRecipients === true) state.alertRecipients = 0;
  if (patch.redirects === 'empty') state.redirects = [];
  if (patch.maintenance !== undefined) {
    const hour = 60 * 60 * 1000;
    const starts = {
      upcoming: now + DAY,
      ongoing: now - hour,
      later: now + 10 * DAY,
      ended: now - 3 * hour,
      none: 0,
    }[patch.maintenance];
    state.maintenance =
      patch.maintenance === 'none'
        ? null
        : {
            startsAt: starts,
            endsAt: starts + 2 * hour,
            reasons: { ko: '서버 이전' },
            updatedByName: '최고관리자',
            updatedAt: now - hour,
            version: 0,
          };
  }
  if (patch.touchMaintenance === true && state.maintenance !== null) {
    state.maintenance.version += 1;
    state.maintenance.updatedAt = now;
  }
  for (let index = 0; index < (patch.extraRedirects ?? 0); index += 1) {
    state.redirects.push({
      id: state.nextRedirectId,
      oldPath: `/old/page-${index + 1}`,
      newPath: `/example-posts/${index + 1}`,
      prefix: false,
      source: 'admin',
      note: null,
      createdBy: 1,
      createdAt: now - (50 + index) * DAY,
    });
    state.nextRedirectId += 1;
  }
}

/* ---------- 처리방침·내부 관리계획 ---------- */

/** 시행 시각이 된 시행 예정 버전을 시행한다 (`PolicyDocuments.enforceDue`) */
function enforceDue(state: SiteState, now: number): void {
  for (const policy of state.policies) {
    if (policy.status !== 'SCHEDULED' || policy.effectiveFrom === null) continue;
    if (policy.effectiveFrom > now) continue;
    archiveCurrent(state, policy.kind, policy.effectiveFrom);
    policy.status = 'CURRENT';
  }
}

function archiveCurrent(state: SiteState, kind: PolicyKind, at: number): void {
  if (kind === 'PRIVACY_POLICY') state.privacyGaps = [];
  for (const policy of state.policies) {
    if (policy.kind === kind && policy.status === 'CURRENT') {
      policy.status = 'ARCHIVED';
      policy.effectiveTo = at;
    }
  }
}

export const currentOf = (state: SiteState, kind: PolicyKind) =>
  state.policies.find((policy) => policy.kind === kind && policy.status === 'CURRENT');

/** 처리방침이 다루지 않는 기능의 글 (`kasl.review.alert.privacy-policy-missing.*-uncovered`의 가운데) */
export function privacyGapText(gaps: SiteState['privacyGaps']): string {
  const guests = '댓글을 작성하는 비회원에게서 이 사이트가 받는 개인정보(닉네임, 접속 정보 등)';
  const ai = '이 사이트가 방문자의 질문을 지금 설정한 AI 서비스 업체와 국가로 보내는 것';
  if (gaps.length > 1) {
    return `${guests}와 ${ai}을 다루지 않아 지금은 비회원 댓글과 방문자 AI의 질문을 받지 않습니다.`;
  }
  return gaps[0] === 'GUEST_COMMENTS'
    ? `${guests}를 다루지 않아 지금은 비회원 댓글을 받지 않습니다.`
    : `${ai}을 다루지 않아 지금은 방문자 AI가 방문자의 질문을 받지 않습니다.`;
}

/** 시행 중인 처리방침이 없어 가입·개인정보를 받는 양식·비회원 댓글을 받지 않는지 */
export function privacyPolicyPending(state: SiteState): boolean {
  enforceDue(state, Date.now());
  return currentOf(state, 'PRIVACY_POLICY') === undefined;
}
/**
 * 가입할 때 동의를 받는 이용약관. 시행 중인 약관이 없으면 null이다(가입을 받지 않는다).
 * 약관을 다루지 않는 테스트 화면(`termsNeeded`가 false)은 버전 1을 시행 중인 것으로 본다.
 */
export function signupTerms(state: SiteState): { version: number; effectiveFrom: string } | null {
  if (!state.termsNeeded) return { version: 1, effectiveFrom: new Date(FIRST_TERMS).toISOString() };
  const current = currentOf(state, 'TERMS');
  return current === undefined || current.effectiveFrom === null
    ? null
    : { version: current.version, effectiveFrom: new Date(current.effectiveFrom).toISOString() };
}
/** 시행 예정인 이용약관 가운데 회원에게 불리한 변경이 있는 버전 (`PolicyDocuments.upcomingAdverseTerms`) */
export function upcomingAdverseTerms(
  state: SiteState,
): { version: number; effectiveFrom: string } | null {
  const found = state.policies.find(
    (policy) =>
      policy.kind === 'TERMS' && policy.status === 'SCHEDULED' && policy.reconsentRequired,
  );
  return found === undefined
    ? null
    : { version: found.version, effectiveFrom: iso(found.effectiveFrom) ?? '' };
}

/** 회원에게 다시 동의받아야 하는 마지막 시행 버전 (`PolicyDocuments.termsReconsentVersion`). 없으면 0 */
export const termsReconsentVersion = (state: SiteState): number =>
  Math.max(
    0,
    ...state.policies
      .filter(
        (policy) =>
          policy.kind === 'TERMS' &&
          policy.reconsentRequired &&
          (policy.status === 'CURRENT' || policy.status === 'ARCHIVED'),
      )
      .map((policy) => policy.version),
  );
/** 이용약관을 시행해야 받을 수 있는 것 (`TermsPurpose`) */
export const TERMS_OPENS = {
  MEMBERS: { reason: 'signup', what: '회원 가입을' },
  GUESTS: { reason: 'guest', what: '비회원 댓글을' },
  // 판매는 막지 않는다: 약관을 보이게 해야 하는 의무일 뿐이다
  BUYERS: { reason: 'sales', what: null },
  BOTH: { reason: 'both', what: '회원 가입과 비회원 댓글을' },
} as const;
/** 비회원이 쓴 댓글을 다루는 이용약관이 시행 중이 아니라 비회원 댓글을 받지 않는지 (`Comments.openGuest`) */
export const guestTermsPending = (state: SiteState): boolean =>
  signupTerms(state) === null || state.termsGuestsUncovered;
const FIRST_TERMS = Date.parse('2026-01-01T00:00:00+09:00');
const pendingOf = (state: SiteState, kind: PolicyKind) =>
  state.policies.find(
    (policy) =>
      policy.kind === kind && (policy.status === 'DRAFT' || policy.status === 'SCHEDULED'),
  );
export const placeholders = (html: string) => plainText(html).split(PLACEHOLDER).length - 1;

/** 지금의 처리자 이름: 관리자가 적은 값, 없으면 설정 파일의 값 (`PolicyContacts.processorName`) */
export const processorNameOf = (state: SiteState) =>
  state.contacts.processorName === '' ? CONFIGURED_PROCESSOR_NAME : state.contacts.processorName;

/**
 * 처리방침에 꼭 적어야 하는데 빈 값 (`PolicyContacts.missingRequired`): 처리자 이름, 성명이나 부서 이름 가운데 하나,
 * 전화번호나 이메일 가운데 하나. 가짜 API는 설정 파일의 처리자 이름이 늘 있다
 */
export function missingContacts(state: SiteState): string[] {
  const { contacts } = state;
  const missing: string[] = [];
  if (contacts.officerName === '' && contacts.officerDepartment === '')
    missing.push('officerIdentity');
  if (contacts.officerPhone === '' && contacts.officerEmail === '') missing.push('officerContact');
  return missing;
}

/** 작성지침이 권장하는데 빈 값 (`PolicyContacts.missingRecommended`). 담당부서가 따로 없으면 부서는 보지 않는다 */
function missingRecommendedContacts(state: SiteState): string[] {
  const { contacts } = state;
  const missing: string[] = [];
  if (contacts.officerName === '') missing.push('officerName');
  if (!state.contactsNoDepartment && contacts.officerDepartment === '') {
    missing.push('officerDepartment');
  }
  if (contacts.officerPhone === '') missing.push('officerPhone');
  if (contacts.officerEmail === '') missing.push('officerEmail');
  return missing;
}

function contactsView(state: SiteState) {
  return {
    organizationType: state.legal.organizationType.toLowerCase(),
    processorName: processorNameOf(state),
    processorNameStored: state.contacts.processorName !== '',
    configuredProcessorName: CONFIGURED_PROCESSOR_NAME,
    processorNameInEffect: processorNameInEffect(state),
    ...Object.fromEntries(
      CONTACT_FIELDS.filter((field) => field !== 'processorName').map((field) => [
        field,
        state.contacts[field],
      ]),
    ),
    noDepartment: state.contactsNoDepartment,
    missingRequired: missingContacts(state),
    missingRecommended: missingRecommendedContacts(state),
    version: String(state.contactsVersion),
  };
}

/** 초안의 항목과 항목 다시 만들기 (`/api/admin/policy-documents/{id}/sections`) */
function routeSections(
  state: SiteState,
  request: ContentRequest,
  id: number,
  action: string | undefined,
): Reply | null {
  const policy = state.policies.find((candidate) => candidate.id === id);
  if (policy === undefined) throw notFound();
  if (policy.status !== 'DRAFT') throw conflict(NOT_DRAFT);
  const template = splitSections(draftTemplate(state, policy.kind));
  const regenerated = (heading: string) =>
    template.find((section) => section.heading === heading)?.html ?? null;
  const parts = splitSections(policy.bodyHtml);
  const inBody = (heading: string) => parts.some((section) => section.heading === heading);
  /** 초안에 없는 템플릿의 항목이 들어갈 자리: 템플릿에서 앞선 항목 가운데 초안에 있는 마지막 것의 뒤 */
  const placeOf = (list: { heading: string }[], heading: string) => {
    const before = template.slice(
      0,
      template.findIndex((section) => section.heading === heading),
    );
    const previous = before.map((section) =>
      list.findIndex((item) => item.heading === section.heading),
    );
    return Math.max(-1, ...previous) + 1;
  };
  if (action === undefined && request.method === 'GET') {
    const views: Record<string, unknown>[] = parts.map((section) => {
      const next = regenerated(section.heading);
      const own = policy.generated?.[section.heading];
      return {
        heading: section.heading,
        renderedHtml: section.html,
        regeneratedHtml: next,
        edited: (next === null || next !== section.html) && own !== section.html,
        differs: next !== null && next !== section.html,
        placeholders: placeholders(section.html),
        state: next !== null ? 'PRESENT' : own === undefined ? 'OWN' : 'RETIRED',
      };
    });
    for (const { heading, html } of template.filter((section) => !inBody(section.heading))) {
      views.splice(placeOf(views as { heading: string }[], heading), 0, {
        heading,
        renderedHtml: '',
        regeneratedHtml: html,
        edited: false,
        differs: true,
        placeholders: placeholders(html),
        state: 'MISSING',
      });
    }
    return {
      status: 200,
      body: {
        id: policy.id,
        lockVersion: policy.lockVersion,
        renderedHtml: policy.bodyHtml,
        regeneratedHtml: draftTemplate(state, policy.kind),
        sections: views,
        numbersDiffer: false,
      },
    };
  }
  if (action === undefined || request.method !== 'POST') return null;
  const heading = typeof request.body['heading'] === 'string' ? request.body['heading'] : '';
  if (action === '/remove') {
    const own = policy.generated?.[heading];
    if (!inBody(heading) || own === undefined || regenerated(heading) !== null) {
      throw fieldError(
        'heading',
        '현재 설정으로 만든 초안에는 없는 항목만 여기에서 삭제할 수 있습니다.',
      );
    }
    if (Number(request.body['lockVersion']) !== policy.lockVersion) throw conflict(STALE_VERSION);
    policy.bodyHtml = parts
      .filter((section) => section.heading !== heading)
      .map((section) => section.html)
      .join('');
    policy.generated = Object.fromEntries(
      Object.entries(policy.generated ?? {}).filter(([name]) => name !== heading),
    );
    policy.lockVersion += 1;
    policy.updatedAt = Date.now();
    return { status: 200, body: detail(state, policy) };
  }
  const next = regenerated(heading);
  if (next === null) {
    throw fieldError(
      'heading',
      '지금 설정으로 만든 초안에는 그 제목의 항목이 없어 다시 만들 수 없습니다.',
    );
  }
  if (Number(request.body['lockVersion']) !== policy.lockVersion) throw conflict(STALE_VERSION);
  const now = Date.now();
  const index = parts.findIndex((section) => section.heading === heading);
  if (index < 0) parts.splice(placeOf(parts, heading), 0, { heading, html: next });
  else parts.splice(index, 1, { heading, html: next });
  policy.bodyHtml = parts.map((section) => section.html).join('');
  policy.generated = { ...policy.generated, [heading]: next };
  policy.lockVersion += 1;
  policy.updatedAt = now;
  return { status: 200, body: detail(state, policy) };
}

/** 사이트 설정의 사이트 이름(한국어). 정하지 않았으면 null */
function siteNameValue(state: SiteState): string | null {
  const value = state.settings.get('kasl.site.name')?.get('ko')?.value;
  return typeof value === 'string' && value !== '' ? value : null;
}

function questionsView(state: SiteState, kind: PolicyKind) {
  const contacts = contactsView(state);
  return {
    kind,
    questions: questionsOf(state, kind).map((question) => {
      const answer = state.policyAnswers[question.id] ?? null;
      return {
        id: question.id,
        lawGap: question.lawGap,
        fields: fieldsOf(question),
        answer,
        kinds: question.kinds,
        rev: 1,
        changes: [],
        added: false,
        state: answerState(state, question, answer),
        derivedFrom: question.from,
        derivedAnswer: question.from === null ? null : (state.policyAnswers[question.from] ?? null),
        examples: [],
      };
    }),
    planAgency:
      (state.policyAnswers['plan-agency']?.fields['choice'] as string | undefined) ?? null,
    known: {
      processorName: contacts.processorName,
      officer:
        state.contacts.officerName !== ''
          ? [state.contacts.officerName, state.contacts.officerTitle].filter(Boolean).join(' ')
          : state.contacts.officerDepartment || null,
      officerTitleMissing: state.contacts.officerName !== '' && state.contacts.officerTitle === '',
      accessRequest: state.contacts.accessDepartment || null,
      accessContactMissing:
        state.contacts.accessDepartment !== '' && state.contacts.accessContact === '',
      backupDays: '30',
      privacyRecords: 'P3Y',
      reportRecords: null,
      accessLogDays: '90',
      aiProvider: null,
      aiRecipient: null,
      aiTraining: null,
      aiRetention: null,
      trustees: [],
      plan:
        kind === 'INTERNAL_PLAN'
          ? {
              adminAccounts: 1,
              sessionIdleTimeout: 'PT15M',
              domesticOnly: true,
              allowOnly: false,
              workHours: '월~금 09:00~18:00, 토·일은 쉬는 날',
              trainingInterval: 'YEARLY',
              trainingStart: 'BEFORE_ACCESS',
              trainingMethods: ['ONLINE'],
              incidentReport: false,
              incidentReportReason: '영리를 목적으로 하지 않는 단체',
            }
          : null,
      terms:
        state.termsAudience === 'GUESTS' || state.termsAudience === 'BUYERS'
          ? {
              siteName: siteNameValue(state),
              signupMode: null,
              under14: null,
              approvalRetention: null,
              dormantPurge: null,
              comments: false,
              guestComments: state.termsAudience === 'GUESTS',
              uploads: false,
              audience: state.termsAudience,
              sales: termsSales(state),
            }
          : {
              siteName: siteNameValue(state),
              signupMode: 'open',
              under14: 'block',
              approvalRetention: null,
              dormantPurge: 'P1Y',
              comments: true,
              guestComments: state.termsAudience === 'BOTH',
              uploads: false,
              audience: state.termsAudience,
              sales: termsSales(state),
            },
    },
    version: state.policyAnswersVersion,
    updatedAt:
      state.policyAnswersAt === null ? null : new Date(state.policyAnswersAt).toISOString(),
  };
}

const POLICY_KINDS: readonly PolicyKind[] = [
  'PRIVACY_POLICY',
  'INTERNAL_PLAN',
  'CHILD_PRIVACY',
  'TERMS',
];
const isPolicyKind = (value: unknown): value is PolicyKind =>
  POLICY_KINDS.some((kind) => kind === value);

interface FakeShowWhen {
  question: string | null;
  field: string;
  values: string[];
  negate: boolean;
}

interface FakeField {
  id: string;
  kind: string;
  options: string[];
  required: boolean;
  showWhen: FakeShowWhen | null;
  max: number;
  columns: PolicyFieldColumn[];
}

/** 질문의 칸 (`PolicyField`). 고르는 칸·글 칸·행으로 된 질문이 있다 */
function fieldsOf(question: FakeQuestion): FakeField[] {
  const field = (id: string, kind: string, extra: Partial<FakeField> = {}): FakeField => ({
    id,
    kind,
    options: [],
    required: true,
    showWhen: null,
    max: 0,
    columns: [],
    ...extra,
  });
  const when = (name: string, values: string[]) => ({
    question: null,
    field: name,
    values,
    negate: false,
  });
  const column = (id: string, required: boolean) => ({
    id,
    kind: 'text',
    options: [],
    required,
    max: 200,
    showWhen: null,
    alsoWhen: null,
    auto: null,
  });
  switch (question.type) {
    case 'other-processing':
      return [
        field('choice', 'choice', { options: NONE_OR_ROWS.map((option) => option.id) }),
        field('rows', 'rows', {
          showWhen: when('choice', ['rows']),
          columns: [
            column('purpose', true),
            column('items', true),
            {
              ...column('basis', true),
              kind: 'choice',
              options: [
                'contract',
                'consent',
                'legitimate-interest',
                'law',
                'vital-interest',
                'public-safety',
              ],
            },
            { ...column('law', true), showWhen: when('basis', ['law']) },
            column('retention', true),
          ],
        }),
      ];
    case 'plan-2':
      return [
        field('basis', 'choice', {
          options: ['small-business', 'representative', 'executive', 'department-head'],
        }),
      ];
    case 'plan-11':
      return [field('server', 'choice', { options: ['cloud', 'own-room'] })];
    case 'rows':
      return [
        field('choice', 'choice', { options: NONE_OR_ROWS.map((option) => option.id) }),
        field('rows', 'rows', {
          showWhen: when('choice', ['rows']),
          columns: [column('name', question.from === null), column('task', true)],
        }),
      ];
    case 'terms-automated':
      return [field('choice', 'choice', { options: ['disallow', 'allow'] })];
    case 'terms-shipping':
      return [field('choice', 'choice', { options: ['refund', 'keep'] })];
    case 'terms-withdrawal':
      return [
        field('choice', 'choice', { options: ['statutory', 'longer'] }),
        field('withdrawal-days', 'number', { max: 365, showWhen: when('choice', ['longer']) }),
      ];
    case 'basis': {
      const options = BASIS_OPTIONS;
      const needs = options.filter((option) => option.needsText).map((option) => option.id);
      return [
        field('choice', 'choice', { options: options.map((option) => option.id) }),
        field('text', 'text', { max: 1000, showWhen: when('choice', needs) }),
      ];
    }
  }
}

/** 보이는 칸 (서버 `PolicyQuestions.visible`): 조건이 없거나 조건의 칸 값이 맞을 때 */
function visibleFields(
  state: SiteState,
  question: FakeQuestion,
  fields: FakePolicyAnswer['fields'],
): FakeField[] {
  const chose = (value: unknown, wanted: string) =>
    Array.isArray(value) ? value.includes(wanted) : value === wanted;
  return fieldsOf(question).filter((field) => {
    const condition = field.showWhen;
    if (condition === null) return true;
    const source =
      condition.question === null ? fields : state.policyAnswers[condition.question]?.fields;
    const value = source?.[condition.field];
    return condition.values.some((wanted) => chose(value, wanted)) !== condition.negate;
  });
}

/** 답의 상태: 빈 필수 칸이 있으면 "덜 답함" */
function answerState(state: SiteState, question: FakeQuestion, answer: FakePolicyAnswer | null) {
  if (answer === null) return 'unanswered';
  return missingFields(state, question, answer).length > 0 ? 'incomplete' : 'answered';
}

/**
 * 보이는 필수 칸 가운데 빈 칸(서버 `PolicyQuestions.missing`과 `firstMissing`): 목록은 첫 빈 칸의 이름(`rows[1].task`), "그 밖에"의
 * 글은 `<칸>-other`, 고른 이유를 남겨야 하는 질문의 빈 사유는 `reason`
 */
function missingFields(
  state: SiteState,
  question: FakeQuestion,
  answer: Pick<FakePolicyAnswer, 'fields' | 'reason'>,
): string[] {
  const blank = (value: unknown) =>
    value === undefined || value === null || (typeof value === 'string' && value.trim() === '');
  const found = visibleFields(state, question, answer.fields).flatMap((field) => {
    const value = answer.fields[field.id];
    if (field.kind === 'rows') {
      const rows = (Array.isArray(value) ? value : []) as Record<string, string>[];
      if (rows.every((row) => Object.values(row).every(blank))) return [field.id];
      for (const [index, row] of rows.entries()) {
        const column = field.columns.find(
          (each) =>
            each.required &&
            blank(row[each.id]) &&
            (each.showWhen === null ||
              each.showWhen.values.includes(row[each.showWhen.field] ?? '')),
        );
        if (column !== undefined) return [`${field.id}[${String(index)}].${column.id}`];
      }
      return [];
    }
    if (blank(value) || (Array.isArray(value) && value.length === 0)) {
      return field.required ? [field.id] : [];
    }
    const other = `${field.id}-other`;
    const chosen = Array.isArray(value)
      ? (value as unknown[]).includes('other')
      : value === 'other';
    return chosen && blank(answer.fields[other]) ? [other] : [];
  });
  return question.lawGap && blank(answer.reason) ? [...found, 'reason'] : found;
}

/** 답으로 초안을 만들기 전에 채워야 하는 것 (`PolicyMissingItems`). 견본의 내부 관리계획은 보호책임자의 값을 쓰는 질문을 묻지 않는다 */
function missingItems(state: SiteState, host: SiteHost, kind: PolicyKind) {
  const questions = questionsOf(state, kind).flatMap((question) => {
    const answer = state.policyAnswers[question.id] ?? null;
    const status = answerState(state, question, answer);
    if (status === 'answered') return [];
    const field = missingFields(state, question, answer ?? { fields: {}, reason: null })[0] ?? null;
    return [{ id: question.id, kind, state: status, field }];
  });
  const contacts = missingContacts(state);
  const settings: string[] = [];
  if (kind === 'PRIVACY_POLICY') {
    if (contacts.includes('officerIdentity')) settings.push('OFFICER');
    else if (contacts.includes('officerContact')) settings.push('OFFICER_CONTACT');
    if (!host.accessNoticeDecided) settings.push('ACCESS_NOTICE');
  } else if (kind === 'CHILD_PRIVACY' && contacts.includes('officerContact')) {
    settings.push('OFFICER_CONTACT');
  } else if (kind === 'TERMS' && siteNameValue(state) === null) {
    settings.push('SITE_NAME');
  }
  return { questions, settings };
}

/** 빠진 항목이 있으면 아무것도 바꾸지 않고 그 목록과 함께 거부한다 (`PolicyDocuments.requireComplete`) */
function requireComplete(state: SiteState, host: SiteHost, kind: PolicyKind): void {
  const missing = missingItems(state, host, kind);
  if (missing.questions.length === 0 && missing.settings.length === 0) return;
  throw new Problem(
    409,
    'policy-draft-incomplete',
    '초안을 만들려면 먼저 채워야 할 항목이 있습니다.',
    { missing },
  );
}

/** 초안의 입력 단계 (`/api/admin/policy-questions`, 최고관리자) */
function routeQuestions(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, url, body } = request;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const kindOf = (value: unknown): PolicyKind => {
    const kind = POLICY_KINDS.find((candidate) => candidate === value);
    if (kind === undefined) throw fieldError('kind', '필수 항목입니다.');
    return kind;
  };
  if (method === 'GET') {
    const kind = kindOf(url.searchParams.get('kind'));
    return {
      status: 200,
      body: request.path.endsWith('/missing')
        ? missingItems(state, host, kind)
        : questionsView(state, kind),
    };
  }
  if (method !== 'PUT') return null;
  return saveAnswers(state, kindOf(body['kind']), body);
}

/** 미리보기 (`POST /api/admin/policy-questions/preview`). 가짜 API는 빈 필수 칸을 알리고, 모두 답했으면 문장의 자리만 채운다 */
function routeQuestionsPreview(
  state: SiteState,
  host: SiteHost,
  request: ContentRequest,
): Reply | null {
  if (request.method !== 'POST') return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const answers = (request.body['answers'] ?? {}) as Record<string, FakePolicyAnswer>;
  const given = { ...state, policyAnswers: { ...state.policyAnswers, ...answers } };
  return {
    status: 200,
    body: {
      questions: FAKE_QUESTIONS.filter(({ id }) => id in answers).map((question) => {
        const answer = answers[question.id] as FakePolicyAnswer;
        const missing = missingFields(given, question, answer);
        const answered = Object.keys(answer.fields).length > 0 && missing.length === 0;
        return {
          id: question.id,
          fixed: [],
          paragraphs: answered ? ['이 답변으로 만든 문장이 들어갑니다.'] : [],
          missing,
        };
      }),
      html: null,
    },
  };
}

function saveAnswers(state: SiteState, kind: PolicyKind, body: Record<string, unknown>): Reply {
  const raw = (body['answers'] ?? {}) as Record<
    string,
    { fields?: Record<string, unknown>; reason?: unknown }
  >;
  const found: { field: string; message: string }[] = [];
  const next = new Map(Object.entries(state.policyAnswers));
  const clean = (value: unknown) =>
    typeof value === 'string' && value.trim() !== '' ? value.trim().replace(/\s+/g, ' ') : null;
  for (const [id, answer] of Object.entries(raw)) {
    const field = `answers.${id}`;
    const question = FAKE_QUESTIONS.find(
      (candidate) =>
        candidate.id === id && (candidate.kinds as readonly PolicyKind[]).includes(kind),
    );
    if (question === undefined) {
      found.push({ field, message: '모르는 질문입니다.' });
      continue;
    }
    const given = answer.fields ?? {};
    const reason = clean(answer.reason);
    const fields: FakePolicyAnswer['fields'] = {};
    // 앞 칸의 값이 뒤 칸의 보이는 조건이 되므로 차례대로 본다. 보이지 않는 칸의 값은 버린다
    for (const definition of fieldsOf(question)) {
      const value = given[definition.id];
      const name = `${field}.${definition.id}`;
      if (!visibleFields(state, question, fields).some((each) => each.id === definition.id)) {
        continue;
      }
      if (definition.kind === 'rows') {
        const rows = (Array.isArray(value) ? value : [])
          .map((row: Record<string, unknown>) =>
            Object.fromEntries(
              definition.columns.map((column) => [column.id, clean(row[column.id]) ?? '']),
            ),
          )
          .filter((row) => Object.values(row).some((cell) => cell !== ''));
        if (rows.length > 0) fields[definition.id] = rows;
        continue;
      }
      if (definition.kind === 'checks') {
        const picked = (Array.isArray(value) ? value : []).filter(
          (item): item is string => typeof item === 'string',
        );
        if (picked.some((item) => !definition.options.includes(item))) {
          found.push({ field: name, message: '고를 수 없는 선택지입니다.' });
        } else if (picked.length > 0) {
          fields[definition.id] = picked;
          const other = clean(given[`${definition.id}-other`]);
          if (picked.includes('other') && other !== null) fields[`${definition.id}-other`] = other;
        }
        continue;
      }
      // 수 칸의 값은 수로 온다
      const text = clean(typeof value === 'number' ? String(value) : value);
      if (text === null) continue;
      if (definition.options.length > 0 && !definition.options.includes(text)) {
        found.push({ field: name, message: '고를 수 없는 선택지입니다.' });
        continue;
      }
      // 글 칸에 대괄호·꺾쇠는 받지 않는다 (`PolicyQuestions.FORBIDDEN`)
      if (/[[\]<>]/.test(text)) {
        found.push({
          field: name,
          message: '대괄호([ ])와 꺾쇠(< >), 제어 문자는 입력할 수 없습니다.',
        });
        continue;
      }
      fields[definition.id] = text;
      const other = clean(given[`${definition.id}-other`]);
      if (text === 'other' && other !== null) {
        if (/[[\]<>]/.test(other)) {
          found.push({
            field: `${name}-other`,
            message: '대괄호([ ])와 꺾쇠(< >), 제어 문자는 입력할 수 없습니다.',
          });
        }
        fields[`${definition.id}-other`] = other;
      }
    }
    if (Object.keys(fields).length === 0) {
      // 빈 답은 저장한 답을 지운다
      next.delete(id);
      continue;
    }
    // 빈 필수 칸과 빈 사유는 오류가 아니다: "덜 답함"으로 저장한다
    if (question.lawGap && reason !== null && /[[\]<>]/.test(reason)) {
      found.push({
        field: `${field}.reason`,
        message: '대괄호([ ])와 꺾쇠(< >), 제어 문자는 입력할 수 없습니다.',
      });
    }
    next.set(id, { fields, reason: question.lawGap ? reason : null });
  }
  if (found.length > 0) throw errors(found);
  if (Number(body['version']) !== state.policyAnswersVersion) {
    throw conflict('다른 관리자가 먼저 바꿨습니다. 지금 값을 다시 불러왔습니다.');
  }
  state.policyAnswers = Object.fromEntries(next);
  state.policyAnswersVersion += 1;
  state.policyAnswersAt = Date.now();
  return { status: 200, body: questionsView(state, kind) };
}

/** 시행하거나 예약한 문서가 하나라도 있는지(사이트가 문서로 운영을 시작했는지) */
const processorNameInEffect = (state: SiteState): boolean =>
  state.policies.some((policy) => policy.status !== 'DRAFT');

/** 처리방침에 적는 정보 (`/api/admin/policy-contacts`, 최고관리자) */
function routeContacts(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, body } = request;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  if (method === 'GET') return { status: 200, body: contactsView(state) };
  if (method !== 'PUT') return null;
  if (body['version'] !== String(state.contactsVersion)) {
    throw conflict('다른 관리자가 먼저 바꿨습니다. 지금 값을 다시 불러왔습니다.');
  }
  const next = { ...state.contacts };
  for (const field of CONTACT_FIELDS) {
    const value = body[field];
    next[field] = typeof value === 'string' ? value.trim() : '';
  }
  // 담당부서가 따로 없으면 담당부서 칸만 비운다. 열람 청구를 보호책임자가 함께 받으면 접수 부서의 두 칸을 비운다
  const noDepartment = body['noDepartment'] === true;
  if (noDepartment) next.officerDepartment = '';
  if (body['accessByOfficer'] === true) {
    next.accessDepartment = '';
    next.accessContact = '';
  }
  if (next.officerEmail !== '' && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(next.officerEmail)) {
    throw errors([{ field: 'officerEmail', message: '이메일 형식이 아닙니다.' }]);
  }
  // 접수 부서를 따로 둔다고 했거나 그 연락처만 있는데 부서 이름이 없으면 저장하지 않는다
  if (
    next.accessDepartment === '' &&
    (body['accessByOfficer'] === false || next.accessContact !== '')
  ) {
    throw errors([
      {
        field: 'accessDepartment',
        message:
          '부서 이름을 입력해 주세요. 따로 받는 부서가 없으면 "개인정보 보호책임자(담당부서)의 연락처로 함께 받습니다"를 선택해 주세요.',
      },
    ]);
  }
  // 문서를 시행·예약한 사이트에서 이름을 바꾸면 사유(상호만 바뀜·영업양도·합병 등)를 받는다. 시행·예약한 문서가 없으면 묻지 않는다
  const before = processorNameOf(state);
  const after = next.processorName === '' ? CONFIGURED_PROCESSOR_NAME : next.processorName;
  const nameChange = body['nameChange'];
  if (
    processorNameInEffect(state) &&
    before !== after &&
    nameChange !== 'rename' &&
    nameChange !== 'transfer'
  ) {
    throw errors([
      {
        field: 'nameChange',
        message:
          '이름이 변경된 사유를 골라 주세요. 영업양도·합병으로 개인정보처리자가 변경되면 정보주체에게 따로 알려야 합니다.',
      },
    ]);
  }
  state.contacts = next;
  state.contactsNoDepartment = noDepartment;
  state.contactsVersion += 1;
  state.facts = { ...state.facts, 'legal.processor-name': processorNameOf(state) };
  return { status: 200, body: contactsView(state) };
}

/** 채우기 전에는 시행할 수 없는 것 (`PolicyEnforceChecks.blockers`) */
function blockersOf(policy: FakePolicy): PolicyEnforcementView['blockers'] {
  let firstIndex = 0;
  const places = splitSections(policy.bodyHtml)
    .map((section) => ({ heading: section.heading, count: placeholders(section.html) }))
    .filter((place) => place.count > 0)
    .map((place) => {
      const found = { ...place, firstIndex };
      firstIndex += place.count;
      return found;
    });
  return [
    ...(places.length > 0 ? [{ type: 'PLACEHOLDERS' as const, places }] : []),
    ...(emptyBody(policy.bodyHtml) ? [{ type: 'EMPTY_BODY' as const, places: [] }] : []),
  ];
}

function summary(state: SiteState, policy: FakePolicy) {
  // 고쳐야 하는 버전(시행 예정, 없으면 시행 중)에만 달라진 설정의 이름을 준다 (`PolicyDocuments.updateTarget`)
  const target = latestOf(state, policy.kind)?.id === policy.id;
  return {
    id: policy.id,
    kind: policy.kind,
    version: policy.version,
    status: policy.status,
    effectiveFrom: iso(policy.effectiveFrom),
    effectiveTo: iso(policy.effectiveTo),
    majorChange: policy.majorChange,
    reconsentRequired: policy.reconsentRequired,
    approval: policy.approval,
    createdAt: iso(policy.createdAt),
    updatedAt: iso(policy.updatedAt),
    lockVersion: policy.lockVersion,
    readiness:
      policy.status === 'DRAFT'
        ? {
            blockers: blockersOf(policy).map((blocker) => blocker.type),
            placeholders: placeholders(policy.bodyHtml),
          }
        : null,
    changedSettings: target
      ? factsOf(state, policy)
          .filter((fact) => fact.changed)
          .map((fact) => fact.label)
      : [],
  };
}

/** 이 사이트에서 만들 수 있는 문서 종류 (`PolicyDocuments.kinds`). 견본 사이트에는 회원 모듈이 있다 */
const kindsOf = (state: SiteState): PolicyKind[] =>
  state.under14
    ? ['PRIVACY_POLICY', 'CHILD_PRIVACY', 'INTERNAL_PLAN', 'TERMS']
    : ['PRIVACY_POLICY', 'INTERNAL_PLAN', 'TERMS'];

/** 시행 예정인 버전, 없으면 시행 중인 버전 */
const latestOf = (state: SiteState, kind: PolicyKind) =>
  state.policies.find((policy) => policy.kind === kind && policy.status === 'SCHEDULED') ??
  currentOf(state, kind);

/** 처리방침이 바뀌었거나 바뀔 때 아직 확인하지 않은 아동용 안내 (`PolicyDocuments.childPrivacyCheck`) */
function childCheck(state: SiteState) {
  const privacy = latestOf(state, 'PRIVACY_POLICY');
  const children = state.policies
    .filter(
      (policy) =>
        policy.kind === 'CHILD_PRIVACY' &&
        (policy.status === 'SCHEDULED' || policy.status === 'CURRENT'),
    )
    .sort((a, b) => b.version - a.version);
  if (privacy === undefined || children.length === 0) return null;
  const checked = children.reduce<number | null>((max, policy) => {
    const value = policy.privacyChecked ?? null;
    return value !== null && (max === null || value > max) ? value : max;
  }, null);
  if (checked !== null && checked >= privacy.version) return null;
  return {
    childVersion: children[0]?.version ?? 1,
    privacyVersion: privacy.version,
    privacyStatus: privacy.status,
    privacyEffectiveFrom: iso(privacy.effectiveFrom),
    checkedPrivacyVersion: checked,
  };
}

/** 그 날짜에 시행되는 아동용 안내가 맞춰 본 것으로 볼 처리방침의 버전 (`PolicyDocuments.alignedPrivacyVersion`) */
function alignedPrivacyVersion(state: SiteState, date: string): number | null {
  const scheduled = state.policies.find(
    (policy) => policy.kind === 'PRIVACY_POLICY' && policy.status === 'SCHEDULED',
  );
  if (
    scheduled?.effectiveFrom !== undefined &&
    scheduled.effectiveFrom !== null &&
    date <= dateOf(scheduled.effectiveFrom)
  ) {
    return scheduled.version;
  }
  return currentOf(state, 'PRIVACY_POLICY')?.version ?? null;
}

/** 권장 시행일(처리방침을 바꿀 때 7일·중대한 변경 30일 뒤). 첫 버전, 내부 관리계획, 아동용 안내는 예고가 없다 */
function recommendedDate(
  state: SiteState,
  policy: FakePolicy,
  now: number,
  adverse = false,
): string {
  const notice =
    (policy.kind === 'PRIVACY_POLICY' || policy.kind === 'TERMS') &&
    currentOf(state, policy.kind) !== undefined
      ? adverse
        ? MAJOR_NOTICE_DAYS
        : NOTICE_DAYS
      : 0;
  return dateOf(now + notice * DAY);
}

/** 시행할 때 회원에게 불리한 변경인지 묻는 초안인지: 시행 중인 이용약관이 있는 새 버전 (`PolicyDocuments.adverseAsked`) */
const adverseAsked = (state: SiteState, policy: FakePolicy): boolean =>
  policy.kind === 'TERMS' &&
  policy.status === 'DRAFT' &&
  currentOf(state, policy.kind) !== undefined;

/** 시행할 때 중대한 변경인지 묻는 초안인지: 시행 중인 처리방침이 있는 새 버전 (`PolicyDocuments.majorAsked`) */
const majorAsked = (state: SiteState, policy: FakePolicy): boolean =>
  policy.kind === 'PRIVACY_POLICY' &&
  policy.status === 'DRAFT' &&
  currentOf(state, policy.kind) !== undefined;

/** 설정 요약의 이름표와 값의 말 (`PolicyFactLabels`의 견본) */
const FACT_LABELS: Record<string, string> = {
  'legal.processor-name': '개인정보처리자의 이름',
  'form.contact.personal-data': '"문의" 폼이 개인정보를 받는지',
  'form.contact.retention': '"문의" 폼의 보관 기간',
  'retention.audit-log': '관리자 접속기록의 보관 기간',
  'review.access-interval': '접속기록 점검 주기',
  'member.under-14': '만 14세 미만의 회원 가입',
};
const FACT_VALUES: Record<string, string> = {
  true: '예',
  false: '아니요',
  P1M: '1개월',
  P1Y: '1년',
  P2Y: '2년',
  P3Y: '3년',
  'guardian-consent': '법정대리인의 동의를 받아 가입할 수 있음',
};
const factValue = (value: string | undefined) =>
  value === undefined ? null : (FACT_VALUES[value] ?? value);

function factsOf(state: SiteState, policy: FakePolicy) {
  const keys = [...new Set([...Object.keys(policy.facts), ...Object.keys(state.facts)])].sort();
  return keys.map((key) => ({
    key,
    label: FACT_LABELS[key] ?? key,
    value: policy.facts[key] ?? null,
    valueLabel: factValue(policy.facts[key]),
    currentValue: state.facts[key] ?? null,
    currentValueLabel: factValue(state.facts[key]),
    changed: (policy.facts[key] ?? null) !== (state.facts[key] ?? null),
  }));
}

const changedCount = (state: SiteState, policy: FakePolicy) =>
  factsOf(state, policy).filter((fact) => fact.changed).length;

/** 초안이나 시행 예정인 버전 (`PolicyDocuments.pending`) */
function pendingVersion(state: SiteState, kind: FakePolicy['kind']) {
  const found = state.policies.find(
    (policy) =>
      policy.kind === kind && (policy.status === 'DRAFT' || policy.status === 'SCHEDULED'),
  );
  return found === undefined
    ? null
    : {
        id: found.id,
        version: found.version,
        status: found.status,
        effectiveFrom: iso(found.effectiveFrom),
        changedFacts: changedCount(state, found),
      };
}

function detail(state: SiteState, policy: FakePolicy) {
  const facts = factsOf(state, policy);
  const previous = state.policies
    .filter(
      (candidate) =>
        candidate.kind === policy.kind &&
        candidate.version < policy.version &&
        (candidate.status === 'CURRENT' || candidate.status === 'ARCHIVED'),
    )
    .sort((a, b) => b.version - a.version)[0];
  return {
    ...summary(state, policy),
    bodyHtml: policy.bodyHtml,
    renderedHtml: policy.bodyHtml,
    placeholders: placeholders(policy.bodyHtml),
    facts,
    outdated: facts.some((fact) => fact.changed),
    previousVersion: previous?.version ?? null,
    createdBy: 1,
    processorName: processorNameOf(state),
    processorNameMissing:
      policy.status === 'DRAFT' &&
      plainText(policy.bodyHtml) !== '' &&
      !plainText(policy.bodyHtml).includes(processorNameOf(state)),
    missingContacts: policy.kind === 'TERMS' ? [] : missingContacts(state),
    currentProcessorName: processorNameOf(state),
    renameFrom: renameFrom(state, policy),
    composed: policy.status === 'DRAFT' && policy.generated !== undefined,
    enforcement: policy.status === 'DRAFT' ? null : (policy.enforcement ?? null),
    termsAudience: policy.kind === 'TERMS' ? state.termsAudience : null,
    pending: policy.status === 'CURRENT' ? pendingVersion(state, policy.kind) : null,
  };
}

/** 국외 이전 질문의 답 (`PolicyOverseasView`): 견본은 이메일만 해외 업체로 보낸다. 견본의 문의 양식이 방문자에게 안내하는 것과 같다 */
const FAKE_OVERSEAS = {
  answered: true,
  transfers: [
    {
      use: 'mail',
      recipient: 'Example Mail Inc.',
      contact: 'privacy@mail.example',
      country: '미국',
      whenHow: '이메일을 보낼 때 네트워크로 전송',
      purpose: '이메일 발송',
      retention: '1년',
    },
  ],
  forms: [{ name: '문의하기', consent: true }],
};

/** 수탁자는 없다고, 홈페이지 운영은 맡겼다고 답한 채인 초안인지(아동용 안내는 자기 수탁자 질문을 본다) (`InternalPlanQuestionsB.agencyMismatch`) */
const agencyMismatchOf = (state: SiteState, policy: FakePolicy): boolean =>
  policy.status === 'DRAFT' &&
  policy.kind !== 'TERMS' &&
  state.policyAnswers[policy.kind === 'CHILD_PRIVACY' ? 'child-trustees' : 'trustees']?.fields[
    'choice'
  ] === 'none' &&
  state.policyAnswers['plan-agency']?.fields['choice'] === 'agency';

/** 초안에 없는 비회원이 쓴 댓글의 조항의 제목. 묻지 않으면 null */
const missingGuestSectionOf = (state: SiteState, policy: FakePolicy): string | null =>
  policy.status === 'DRAFT' &&
  policy.kind === 'TERMS' &&
  state.termsAudience === 'BOTH' &&
  !splitSections(policy.bodyHtml).some((section) => section.heading.includes('비회원이 쓴 댓글'))
    ? GUEST_ARTICLE
    : null;

const question = (
  id: string,
  type: PolicyEnforceQuestion['type'],
  values: Partial<PolicyEnforceQuestion> = {},
): PolicyEnforceQuestion => ({
  id,
  type,
  options: ['CONFIRMED'],
  item: null,
  reason: null,
  details: [],
  facts: [],
  ...values,
});

/** 필수 항목 하나의 판정. 물어야 하면 질문도 함께 준다 */
type Finding = [PolicyEnforceItem['result'], Partial<PolicyEnforceQuestion>?];

/**
 * 초안의 판정 (`PolicyEnforceChecks.review`). 항목은 제목이 본문에 있는지와 지금의 초안과 같은지만 보고, 이용약관은 굵은 표시와 고친 조항만
 * 본다. 표의 칸, 국가, 새로 생기거나 지운 항목(`SECTION`)은 흉내 내지 않는다
 */
function reviewOf(state: SiteState, policy: FakePolicy) {
  const blockers = blockersOf(policy);
  const items: PolicyEnforceItem[] = [];
  const questions: PolicyEnforceQuestion[] = [];
  let processorName: PolicyEnforcementView['processorName'] = null;
  if (!emptyBody(policy.bodyHtml)) {
    const body = splitSections(policy.bodyHtml);
    const template = splitSections(draftTemplate(state, policy.kind));
    const fresh = (heading: string) =>
      template.find((section) => section.heading === heading)?.html;
    const add = (id: string, [result, asked]: Finding) => {
      items.push({ id, result });
      if (result === 'ASK') {
        questions.push(question(`item:${id}`, 'ITEM', { item: id, ...asked }));
      }
    };
    if (policy.kind === 'TERMS') {
      const edited = body
        .filter((section) => fresh(section.heading) !== section.html)
        .map((section) => section.heading);
      const kept: Finding = [edited.length === 0 ? 'SAME' : 'KEPT'];
      for (const id of termsItems(state)) {
        const important = id.endsWith('-important');
        if (edited.length > 0 && important && !policy.bodyHtml.includes('<strong>')) {
          add(id, ['ASK', { reason: 'NOT_EMPHASIZED', details: [body[0]?.heading ?? ''] }]);
        } else if (edited.length > 0 && id === 'terms-no-deemed-consent') {
          add(id, ['ASK', { reason: 'EDITED', details: edited }]);
        } else {
          add(id, kept);
        }
      }
    } else if (policy.kind !== 'CHILD_PRIVACY') {
      for (const item of policy.kind === 'PRIVACY_POLICY' ? PRIVACY_ITEMS : PLAN_ITEMS) {
        const { id, heading, unknown } = item;
        const section = body.find((candidate) => candidate.heading === heading);
        if (heading === undefined) {
          add(id, ['NOT_APPLICABLE']);
        } else if (section === undefined) {
          add(id, [
            'ASK',
            {
              reason: 'MISSING',
              details: [heading],
              options: unknown === true ? ['ELSEWHERE', 'NOT_APPLICABLE'] : ['ELSEWHERE'],
            },
          ]);
        } else {
          add(id, [section.html === fresh(heading) ? 'SAME' : 'KEPT']);
        }
      }
    }
    const name = processorNameOf(state);
    const oldName = renameFrom(state, policy);
    const inBody = plainText(policy.bodyHtml).includes(name);
    processorName = { name, inBody: inBody && oldName === null };
    if (!processorName.inBody) {
      questions.push(
        question('processor-name', 'PROCESSOR_NAME', {
          reason: inBody ? 'OLD_NAME' : 'MISSING',
          details: oldName === null ? [] : [oldName],
        }),
      );
    }
    const changed = factsOf(state, policy).filter((fact) => fact.changed);
    if (changed.length > 0) questions.push(question('facts', 'FACTS', { facts: changed }));
    const stale = body
      .filter(
        ({ heading, html }) =>
          policy.generated?.[heading] === html &&
          fresh(heading) !== undefined &&
          fresh(heading) !== html,
      )
      .map((section) => section.heading);
    if (stale.length > 0) questions.push(question('stale', 'STALE', { details: stale }));
    const guest = missingGuestSectionOf(state, policy);
    if (guest !== null) {
      questions.push(question('guest-section', 'GUEST_SECTION', { details: [guest] }));
    }
    if (agencyMismatchOf(state, policy)) {
      questions.push(question('agency-mismatch', 'AGENCY_MISMATCH'));
    }
  }
  const overseas = policy.kind === 'PRIVACY_POLICY' ? FAKE_OVERSEAS : null;
  const review = { blockers, items, processorName, questions, overseas };
  return { ...review, reviewToken: JSON.stringify(review) };
}

/** 파는 사이트가 시행 중인 약관을 바꾸는지: 7일보다 이르게 시행할 수 없고 바꾸는 이유를 받는다 */
const noticeRequired = (state: SiteState, policy: FakePolicy) =>
  adverseAsked(state, policy) && state.legal.sales !== null;

/** 시행 화면의 값 (`PolicyDocuments.enforcement`) */
function enforcementView(state: SiteState, policy: FakePolicy, now: number): PolicyEnforcementView {
  return {
    id: policy.id,
    kind: policy.kind,
    version: policy.version,
    lockVersion: policy.lockVersion,
    renderedHtml: rendered(policy.bodyHtml),
    previousVersion: previousOf(state, policy)?.version ?? null,
    replacesCurrent: currentOf(state, policy.kind) !== undefined,
    termsAudience: policy.kind === 'TERMS' ? state.termsAudience : null,
    ...reviewOf(state, policy),
    recommendedEffectiveDate: recommendedDate(state, policy, now),
    adverseEarliestEffectiveDate: adverseAsked(state, policy)
      ? recommendedDate(state, policy, now, true)
      : null,
    majorRecommendedEffectiveDate: majorAsked(state, policy)
      ? recommendedDate(state, policy, now, true)
      : null,
    approvalRequired: policy.kind === 'INTERNAL_PLAN',
    noticeRequired: noticeRequired(state, policy),
  };
}

/** 직전에 시행된 버전 (`PolicyDocumentRepository.findPrevious`) */
const previousOf = (state: SiteState, policy: FakePolicy) =>
  state.policies
    .filter(
      (candidate) =>
        candidate.kind === policy.kind &&
        candidate.version < policy.version &&
        (candidate.status === 'CURRENT' || candidate.status === 'ARCHIVED'),
    )
    .sort((a, b) => b.version - a.version)[0];

/** "이름만 바꾼 새 버전" 도우미가 바꿀 옛 이름 (`PolicyDocuments.renameFrom`) */
function renameFrom(state: SiteState, policy: FakePolicy): string | null {
  if (policy.status !== 'DRAFT') return null;
  const old = previousOf(state, policy)?.facts['legal.processor-name'];
  const now = processorNameOf(state);
  if (old === undefined || old === now || !plainText(policy.bodyHtml).includes(old)) return null;
  return old;
}

const side = (policy: FakePolicy) => ({
  id: policy.id,
  version: policy.version,
  status: policy.status,
  effectiveFrom: iso(policy.effectiveFrom),
  renderedHtml: policy.bodyHtml,
});

const NOT_DRAFT =
  '초안만 수정하거나 삭제할 수 있습니다. 시행 중인 버전을 변경하려면 새 버전을 만들어 주세요.';
const PENDING_EXISTS =
  '작성 중이거나 시행 예정인 버전이 이미 있습니다. 해당 버전을 시행하거나 삭제한 뒤에 새로 만들어 주세요.';
const errors = (list: { field: string; message: string }[]) =>
  new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', { errors: list });

function routePolicies(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/policy-documents';
  const now = Date.now();
  // 시행 중인 내부 관리계획은 모든 관리자가 읽는다. 아직 없으면 실패가 아니라 `current: null`이다
  if (path === `${base}/internal-plan/current` && method === 'GET') {
    const plan = currentOf(state, 'INTERNAL_PLAN');
    return {
      status: 200,
      body: {
        current:
          plan === undefined
            ? null
            : {
                version: plan.version,
                effectiveFrom: iso(plan.effectiveFrom),
                renderedHtml: plan.bodyHtml,
              },
        omittedAt: null,
      },
    };
  }
  // 그 버전을 열었다고 적는다(모든 관리자). 시행 중인 버전이 아니면 409
  const read = /^\/api\/admin\/policy-documents\/internal-plan\/(\d+)\/read$/.exec(path);
  if (read !== null && method === 'POST') {
    const plan = currentOf(state, 'INTERNAL_PLAN');
    const version = Number(read[1]);
    if (plan?.version !== version) throw new Problem(409, 'conflict', '새 버전이 시행되었습니다.');
    state.internalPlanRead = Math.max(state.internalPlanRead, version);
    return { status: 204 };
  }
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');

  if (path === `${base}/kinds` && method === 'GET') {
    return {
      status: 200,
      body: {
        kinds: kindsOf(state),
        childPrivacyCheck: childCheck(state),
        termsAudience: state.termsAudience,
        guestCommentsBlocked: state.termsAudience !== 'MEMBERS' && guestTermsPending(state),
        privacyGaps: privacyPolicyPending(state) ? [] : state.privacyGaps,
      },
    };
  }
  if (path === `${base}/child-privacy/check` && method === 'POST') {
    const check = childCheck(state);
    if (check === null) throw conflict('확인할 것이 없습니다.');
    for (const policy of state.policies) {
      if (
        policy.kind === 'CHILD_PRIVACY' &&
        (policy.status === 'SCHEDULED' || policy.status === 'CURRENT')
      ) {
        policy.privacyChecked = check.privacyVersion;
      }
    }
    return {
      status: 200,
      body: {
        kinds: kindsOf(state),
        childPrivacyCheck: childCheck(state),
        termsAudience: state.termsAudience,
        guestCommentsBlocked: state.termsAudience !== 'MEMBERS' && guestTermsPending(state),
        privacyGaps: privacyPolicyPending(state) ? [] : state.privacyGaps,
      },
    };
  }

  if (path === base && method === 'GET') {
    const kind = url.searchParams.get('kind');
    if (!isPolicyKind(kind)) {
      throw fieldError('kind', '필수 항목입니다.');
    }
    const list = state.policies
      .filter((policy) => policy.kind === kind)
      .sort((a, b) => b.version - a.version)
      .map((policy) => summary(state, policy));
    return { status: 200, body: paged(list, url) };
  }
  if (path === base && method === 'POST') {
    const kind = body['kind'];
    if (!isPolicyKind(kind)) {
      throw fieldError('kind', '필수 항목입니다.');
    }
    if (!kindsOf(state).includes(kind)) {
      throw fieldError('kind', '이 사이트에서는 만들 수 없는 문서입니다.');
    }
    if (pendingOf(state, kind) !== undefined) throw conflict(PENDING_EXISTS);
    const current = currentOf(state, kind);
    // 무엇으로 시작할지(`PolicyDraftSource`): 도우미의 답으로 채운 본문, 빈 본문, 시행 중인 버전의 복사(없으면 빈 본문)
    const source = body['source'] ?? 'PREVIOUS';
    if (source !== 'PREVIOUS' && source !== 'BLANK' && source !== 'ANSWERS') {
      throw fieldError('source', '값이 올바르지 않습니다.');
    }
    if (source === 'ANSWERS') requireComplete(state, host, kind);
    const answers = source === 'ANSWERS' ? draftTemplate(state, kind) : null;
    const versions = state.policies
      .filter((policy) => policy.kind === kind)
      .map((policy) => policy.version);
    const created: FakePolicy = {
      id: state.nextPolicyId,
      kind,
      version: Math.max(0, ...versions) + 1,
      status: 'DRAFT',
      effectiveFrom: null,
      effectiveTo: null,
      bodyHtml: answers ?? (source === 'BLANK' ? '' : (current?.bodyHtml ?? '')),
      ...(answers !== null
        ? { generated: generatedOf(answers) }
        : source === 'PREVIOUS' && current?.generated !== undefined
          ? { generated: current.generated }
          : {}),
      majorChange: false,
      reconsentRequired: false,
      approval: null,
      facts: { ...state.facts },
      createdAt: now,
      updatedAt: now,
      lockVersion: 0,
    };
    state.nextPolicyId += 1;
    state.policies.push(created);
    return { status: 201, body: detail(state, created) };
  }

  const sections = /^\/api\/admin\/policy-documents\/(\d+)\/sections(\/regenerate|\/remove)?$/.exec(
    path,
  );
  if (sections !== null) return routeSections(state, request, Number(sections[1]), sections[2]);

  const match =
    /^\/api\/admin\/policy-documents\/(\d+)(\/comparison|\/enforcement|\/enforce|\/cancel-schedule|\/compose|\/processor-rename)?$/.exec(
      path,
    );
  if (match === null) return null;
  const action = match[2] ?? '';
  const policy = state.policies.find((candidate) => candidate.id === Number(match[1]));
  if (policy === undefined) throw notFound();

  if (method === 'GET' && action === '') return { status: 200, body: detail(state, policy) };
  if (method === 'GET' && action === '/comparison') {
    const previous = previousOf(state, policy);
    return {
      status: 200,
      body: {
        kind: policy.kind,
        previous: previous === undefined ? null : side(previous),
        target: side(policy),
      },
    };
  }
  if (method === 'GET' && action === '/enforcement') {
    if (policy.status !== 'DRAFT') throw conflict(NOT_DRAFT);
    return { status: 200, body: enforcementView(state, policy, now) };
  }
  if (method === 'PUT' && action === '') {
    if (policy.status !== 'DRAFT') throw conflict(NOT_DRAFT);
    const bodyHtml = body['bodyHtml'];
    if (typeof bodyHtml !== 'string') throw fieldError('bodyHtml', '필수 항목입니다.');
    const found: { field: string; message: string }[] = [];
    if (/<img\b/.test(bodyHtml)) {
      found.push({
        field: 'bodyHtml',
        message:
          '처리방침, 내부 관리계획, 아동용 개인정보 안내는 브라우저 인쇄로 PDF를 만드는 글자 문서이므로 본문에 이미지를 넣을 수 없습니다.',
      });
    }
    if (found.length > 0) throw errors(found);
    if (Number(body['lockVersion']) !== policy.lockVersion) throw conflict(STALE_VERSION);
    Object.assign(policy, {
      bodyHtml,
      updatedAt: now,
      lockVersion: policy.lockVersion + 1,
    });
    return { status: 200, body: detail(state, policy) };
  }
  if (method === 'POST' && action === '/enforce') {
    host.requireReauth();
    if (policy.status !== 'DRAFT') throw conflict(NOT_DRAFT);
    if (Number(body['lockVersion']) !== policy.lockVersion) throw conflict(STALE_VERSION);
    const review = reviewOf(state, policy);
    const left = placeholders(policy.bodyHtml);
    if (left > 0) {
      throw fieldError(
        'bodyHtml',
        `"[작성 필요]"가 ${left}곳 남아 있습니다. 모두 채운 뒤에 시행할 수 있습니다.`,
      );
    }
    if (emptyBody(policy.bodyHtml)) throw fieldError('bodyHtml', '본문이 비어 있습니다.');
    if (body['reviewToken'] !== review.reviewToken) {
      throw new Problem(
        409,
        'policy-enforce-review-changed',
        '확인하는 사이에 확인할 것이 달라졌습니다. 다시 확인해 주세요.',
      );
    }
    const today = dateOf(now);
    const date = typeof body['effectiveDate'] === 'string' ? body['effectiveDate'] : '';
    if (!/^\d{4}-\d{2}-\d{2}$/.test(date) || Number.isNaN(Date.parse(date))) {
      throw fieldError('effectiveDate', '필수 항목입니다.');
    }
    const found: { field: string; message: string }[] = [];
    if (body['bodyConfirmed'] !== true) {
      found.push({ field: 'bodyConfirmed', message: '본문을 읽고 확인해 주세요.' });
    }
    const given =
      typeof body['answers'] === 'object' && body['answers'] !== null
        ? (body['answers'] as Record<string, unknown>)
        : {};
    const answered = review.questions.flatMap(({ id, type, item, details, options }) => {
      const answer = options.find((option: PolicyEnforceAnswer) => option === given[id]);
      if (answer !== undefined) return [{ type, item, details, answer }];
      found.push({ field: `answers.${id}`, message: '확인하고 표시해 주세요.' });
      return [];
    });
    const majorChange = body['majorChange'] === true;
    const reconsentRequired = body['reconsentRequired'] === true;
    if (!majorAsked(state, policy) && (majorChange || reconsentRequired)) {
      found.push({
        field: 'majorChange',
        message:
          '중대한 변경인지는 시행 중인 개인정보 처리방침을 변경할 때만 답합니다. 화면을 다시 불러와 주세요.',
      });
    } else if (reconsentRequired && !majorChange) {
      found.push({
        field: 'reconsentRequired',
        message: '다시 동의가 필요한 변경은 중대한 변경으로 표시해야 합니다.',
      });
    }
    const asked = adverseAsked(state, policy);
    const adverse = body['adverseChange'];
    if (asked && typeof adverse !== 'boolean') {
      found.push({
        field: 'adverseChange',
        message: '회원에게 불리한 변경이 있는지 선택해 주세요.',
      });
    }
    const recommended = recommendedDate(state, policy, now, majorChange || adverse === true);
    const tooEarly = asked && adverse === true && date < recommended;
    const notice = noticeRequired(state, policy);
    const early = !tooEarly && !notice && date >= today && date < recommended;
    const changeReason =
      typeof body['changeReason'] === 'string' ? body['changeReason'].trim() : '';
    if (notice && changeReason === '') {
      found.push({
        field: 'changeReason',
        message: '약관을 변경하는 이유를 입력해 주세요. 방문자에게 표시합니다.',
      });
    }
    const reason = typeof body['earlyReason'] === 'string' ? body['earlyReason'].trim() : '';
    if (tooEarly) {
      found.push({
        field: 'effectiveDate',
        message: `회원에게 불리한 변경은 시행일 30일 전부터 이용약관 화면에 예고해야 합니다. 시행일을 ${recommended} 이후로 정해 주세요.`,
      });
    } else if (date < today) {
      found.push({
        field: 'effectiveDate',
        message: '시행일은 오늘이거나 오늘보다 뒤여야 합니다.',
      });
    } else if (notice && date < recommended) {
      found.push({
        field: 'effectiveDate',
        message: `약관의 변경은 시행일 7일 전부터 구매자에게 알려야 합니다. 시행일을 ${recommended} 이후로 정해 주세요.`,
      });
    } else if (early && reason === '') {
      const days = Math.round((startOfDay(recommended) - startOfDay(today)) / DAY);
      const chosen = Math.round((startOfDay(date) - startOfDay(today)) / DAY);
      found.push({
        field: 'earlyReason',
        message: `문서를 변경할 때는 시행 ${days}일 전에 알리기를 권장합니다. 현재 시행일은 ${chosen}일 뒤입니다(${recommended}부터 권장). 그대로 시행하려면 사유를 입력해 주세요.`,
      });
    }
    const raw = body['approval'];
    const approval =
      typeof raw === 'object' && raw !== null ? (raw as Record<string, unknown>) : null;
    if (approval === null && policy.kind === 'INTERNAL_PLAN') {
      found.push({
        field: 'approval',
        message: '내부 관리계획을 시행하려면 승인 기록(승인자 이름, 직위, 승인일)이 필요합니다.',
      });
    }
    if (approval !== null) {
      for (const field of ['name', 'title', 'approvedOn']) {
        if (typeof approval[field] !== 'string' || approval[field].trim() === '') {
          found.push({ field: `approval.${field}`, message: '필수 항목입니다.' });
        }
      }
      if (typeof approval['approvedOn'] === 'string' && approval['approvedOn'] > today) {
        found.push({
          field: 'approval.approvedOn',
          message: '승인일은 오늘보다 뒤일 수 없습니다.',
        });
      }
    }
    if (found.length > 0) throw errors(found);
    const immediate = date === today;
    if (immediate) archiveCurrent(state, policy.kind, now);
    if (immediate && policy.kind === 'TERMS') state.termsGuestsUncovered = false;
    Object.assign(policy, {
      majorChange: majorChange || adverse === true,
      reconsentRequired:
        reconsentRequired ||
        (adverse === true && ['MEMBERS', 'BOTH'].includes(state.termsAudience)),
      changeReason: notice ? changeReason : null,
      status: immediate ? 'CURRENT' : 'SCHEDULED',
      effectiveFrom: immediate ? now : startOfDay(date),
      approval:
        approval === null
          ? null
          : {
              name: String(approval['name']).trim(),
              title: String(approval['title']).trim(),
              approvedOn: String(approval['approvedOn']),
              reference:
                typeof approval['reference'] === 'string' && approval['reference'].trim() !== ''
                  ? approval['reference'].trim()
                  : null,
            },
      updatedAt: now,
      lockVersion: policy.lockVersion + 1,
      enforcement: {
        items: review.items,
        processorName: review.processorName,
        answers: answered,
      },
      // 제목에는 시행할 때의 이름이 붙는다
      // 달라진 설정을 확인하고 시행했으므로 요약은 지금 값이다
      facts: { ...state.facts, 'legal.processor-name': processorNameOf(state) },
    });
    if (policy.kind === 'CHILD_PRIVACY') policy.privacyChecked = alignedPrivacyVersion(state, date);
    return { status: 200, body: detail(state, policy) };
  }
  // 본문 전체를 도우미의 답으로 만든 본문으로 바꾼다
  if (method === 'POST' && action === '/compose') {
    if (policy.status !== 'DRAFT') throw conflict(NOT_DRAFT);
    if (Number(body['lockVersion']) !== policy.lockVersion) throw conflict(STALE_VERSION);
    requireComplete(state, host, policy.kind);
    policy.bodyHtml = draftTemplate(state, policy.kind);
    policy.generated = generatedOf(policy.bodyHtml);
    policy.facts = { ...state.facts };
    policy.lockVersion += 1;
    policy.updatedAt = now;
    return { status: 200, body: detail(state, policy) };
  }
  // "이름만 바꾼 새 버전" 도우미: 옛 이름을 지금 이름으로 바꾼 본문(저장하지 않는다)
  if (method === 'GET' && action === '/processor-rename') {
    const from = renameFrom(state, policy);
    if (from === null) throw conflict('바꿀 옛 이름이 본문에 없습니다.');
    const to = processorNameOf(state);
    const count = policy.bodyHtml.split(from).length - 1;
    const bodyHtml = policy.bodyHtml.split(from).join(to);
    return { status: 200, body: { from, to, count, bodyHtml, renderedHtml: bodyHtml } };
  }
  if (method === 'POST' && action === '/cancel-schedule') {
    host.requireReauth();
    if (policy.status !== 'SCHEDULED') throw conflict('시행 예정인 버전이 아닙니다.');
    Object.assign(policy, {
      status: 'DRAFT',
      effectiveFrom: null,
      approval: null,
      updatedAt: now,
      lockVersion: policy.lockVersion + 1,
    });
    return { status: 200, body: detail(state, policy) };
  }
  if (method === 'DELETE' && action === '') {
    host.requireReauth();
    if (policy.status !== 'DRAFT') throw conflict(NOT_DRAFT);
    state.policies = state.policies.filter((candidate) => candidate !== policy);
    return { status: 204 };
  }
  return null;
}

/* ---------- 사이트 설정과 AI 크롤러 ---------- */

function allowed(definition: SettingDefinition, host: SiteHost, request: ContentRequest): boolean {
  if (host.superAdmin) return true;
  if (definition.superAdminOnly || definition.permission === null) return false;
  const at = definition.permission.lastIndexOf(':');
  return request.can(definition.permission.slice(0, at), definition.permission.slice(at + 1));
}

function settingItem(state: SiteState, definition: SettingDefinition, host: SiteHost) {
  const cells = state.settings.get(definition.key);
  const cell = (locale: string | null) => {
    const stored = cells?.get(locale ?? '');
    const value = stored?.value ?? definition.defaultValue;
    return {
      locale,
      value,
      stored: stored !== undefined,
      version: stored?.version ?? 0,
      updatedAt: iso(stored?.updatedAt ?? null),
      summary: definition.summary?.(value, host) ?? null,
    };
  };
  const {
    validate: _validate,
    summary: _summary,
    ai: _ai,
    form,
    min,
    max,
    unit,
    screen,
    moreHelp,
    basis,
    required,
    ...view
  } = definition;
  const formView = form === undefined ? undefined : SETTING_FORMS[form];
  return {
    ...view,
    optionLabels: definition.optionLabels ?? {},
    min: min ?? null,
    max: max ?? null,
    unit: unit ?? null,
    screen: screen ?? null,
    moreHelp: moreHelp ?? null,
    basis: basis ?? null,
    required: required ?? false,
    form:
      form === undefined || formView === undefined
        ? null
        : {
            id: form,
            title: formView.title,
            help: formView.help,
            basis: formView.basis,
            inactive: formView.inactive(host),
          },
    values: definition.localized ? LOCALES.map(cell) : [cell(null)],
  };
}

/** 이 사이트에 있는 키(AI 모듈이 없으면 AI 키를 뺀다) */
function presentDefinitions(host: SiteHost): SettingDefinition[] {
  return SETTING_DEFINITIONS.filter(
    (definition) => definition.ai !== true || (host.ai !== undefined && host.ai !== null),
  );
}

/** 값의 형식이 그 종류에 맞는지 (`SettingType.fromJson`) */
function matchesFormat(definition: SettingDefinition, value: unknown): boolean {
  switch (definition.format) {
    case 'string':
      return typeof value === 'string';
    case 'boolean':
      return typeof value === 'boolean';
    case 'integer':
      return typeof value === 'number' && Number.isInteger(value);
    case 'duration':
      return typeof value === 'string' && /^PT(?=\d)(\d+H)?(\d+M)?(\d+S)?$/.test(value);
    case 'period':
      return typeof value === 'string' && /^P(?=\d)(\d+Y)?(\d+M)?(\d+D)?$/.test(value);
    case 'enum':
      return typeof value === 'string' && definition.options.includes(value);
    case 'list':
      return Array.isArray(value);
    case 'json':
      return true;
  }
}

function aiStatus(state: SiteState) {
  const stored = state.settings.get('kasl.seo.ai-crawlers')?.get('');
  return {
    policy: stored?.value ?? 'BLOCK',
    customized: stored !== undefined,
    edgeSync: true,
    edgePending: state.aiPending !== null,
    pendingPolicy: state.aiPending?.policy ?? null,
    changedAt: iso(state.aiPending?.at ?? stored?.updatedAt ?? null),
    alertRecipients: state.alertRecipients,
  };
}

function routeSettings(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, path, body } = request;
  const base = '/api/admin/settings';
  const now = Date.now();

  if (path === `${base}/ai-crawlers/status` || path === `${base}/ai-crawlers/confirm`) {
    if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
    if (method === 'GET' && path.endsWith('/status')) return { status: 200, body: aiStatus(state) };
    if (method === 'POST' && path.endsWith('/confirm')) {
      state.aiPending = null;
      return { status: 200, body: aiStatus(state) };
    }
    return null;
  }
  if (path === base && method === 'GET') {
    return {
      status: 200,
      body: presentDefinitions(host)
        .filter((definition) => allowed(definition, host, request))
        .map((definition) => settingItem(state, definition, host)),
    };
  }
  const formMatch = /^\/api\/admin\/settings\/forms\/([A-Za-z0-9-]+)$/.exec(path);
  if (formMatch !== null && method === 'PUT') {
    return updateSettingForm(state, host, request, formMatch[1] ?? '', now);
  }
  const match = /^\/api\/admin\/settings\/([A-Za-z0-9._-]+)$/.exec(path);
  if (match === null || (method !== 'PUT' && method !== 'DELETE')) return null;
  const definition = presentDefinitions(host).find((candidate) => candidate.key === match[1]);
  if (definition === undefined) throw notFound();
  if (!allowed(definition, host, request)) throw forbidden('이 작업을 할 권한이 없습니다.');
  if (definition.readOnly) {
    throw new Problem(
      409,
      'setting-read-only',
      '이 설정은 여기서 변경할 수 없습니다. 안내에 기재된 전용 화면에서 변경해 주세요.',
    );
  }
  if (definition.requiresReauth) {
    host.requireReauth();
  }
  const sentLocale = typeof body['locale'] === 'string' ? body['locale'].trim() : '';
  if (sentLocale !== '' && (!definition.localized || !LOCALES.includes(sentLocale))) {
    throw fieldError('locale', '이 설정에 맞지 않는 언어 지정입니다.');
  }
  const locale = definition.localized ? (sentLocale === '' ? 'ko' : sentLocale) : '';
  const reason = typeof body['reason'] === 'string' ? body['reason'].trim() : '';
  const cells = state.settings.get(definition.key) ?? new Map<string, StoredSetting>();
  const stored = cells.get(locale);
  const before = stored?.value ?? definition.defaultValue;
  const checkVersion = () => {
    const sent = body['version'];
    if (sent !== undefined && sent !== null && Number(sent) !== (stored?.version ?? 0)) {
      throw conflict(STALE_VERSION);
    }
  };
  const after = (value: unknown) => {
    // AI 크롤러의 적용 값이 달라졌으면 앞단 반영을 기다린다 (`AiCrawlerSync.onSettingChanged`)
    if (definition.key === 'kasl.seo.ai-crawlers' && value !== before) {
      state.aiPending = { policy: value === 'ALLOW' ? 'ALLOW' : 'BLOCK', at: now };
    }
  };

  if (method === 'PUT') {
    const value = body['value'];
    if (value === undefined || value === null) {
      throw fieldError(
        'value',
        '값을 입력해 주세요. 기본값으로 되돌리려면 [기본값으로]를 눌러 주세요.',
      );
    }
    if (!matchesFormat(definition, value)) {
      throw fieldError('value', '이 설정에 입력할 수 없는 형식의 값입니다.');
    }
    const problem = definition.validate?.(value) ?? null;
    if (problem !== null) throw fieldError('value', problem);
    if (definition.requiresReason && reason === '') {
      throw fieldError('reason', '이 설정을 변경하려면 사유를 입력해야 합니다.');
    }
    checkVersion();
    cells.set(locale, { value, version: (stored?.version ?? 0) + 1, updatedAt: now });
    state.settings.set(definition.key, cells);
    after(value);
    return { status: 200, body: settingItem(state, definition, host) };
  }
  if (definition.requiresReason && reason === '') {
    throw fieldError('reason', '이 설정을 변경하려면 사유를 입력해야 합니다.');
  }
  checkVersion();
  cells.delete(locale);
  after(definition.defaultValue);
  return { status: 200, body: settingItem(state, definition, host) };
}

/** 묶음 폼 저장 (`PUT /api/admin/settings/forms/{form}`): 사유 하나로 함께 저장한다. 칸 오류의 field는 키 이름이다 */
function updateSettingForm(
  state: SiteState,
  host: SiteHost,
  request: ContentRequest,
  form: string,
  now: number,
): Reply {
  const definitions = presentDefinitions(host).filter((definition) => definition.form === form);
  if (definitions.length === 0) throw notFound();
  if (!definitions.every((definition) => allowed(definition, host, request))) {
    throw forbidden('이 작업을 할 권한이 없습니다.');
  }
  const { body } = request;
  const values = (body['values'] ?? {}) as Record<string, unknown>;
  const versions = (body['versions'] ?? {}) as Record<string, unknown>;
  const reason = typeof body['reason'] === 'string' ? body['reason'].trim() : '';
  const errors: { field: string; message: string }[] = [];
  for (const definition of definitions) {
    const value = values[definition.key];
    const problem =
      value === undefined || value === null
        ? '값을 입력해 주세요.'
        : !matchesFormat(definition, value)
          ? '이 설정에 입력할 수 없는 형식의 값입니다.'
          : (definition.validate?.(value) ?? null);
    if (problem !== null) errors.push({ field: definition.key, message: problem });
  }
  if (definitions.some((definition) => definition.requiresReason) && reason === '') {
    errors.push({ field: 'reason', message: '이 설정을 변경하려면 사유를 입력해야 합니다.' });
  }
  if (errors.length > 0) {
    throw new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', { errors });
  }
  for (const definition of definitions) {
    const sent = versions[definition.key];
    const stored = state.settings.get(definition.key)?.get('');
    if (sent !== undefined && sent !== null && Number(sent) !== (stored?.version ?? 0)) {
      throw conflict(STALE_VERSION);
    }
  }
  for (const definition of definitions) {
    const cells = state.settings.get(definition.key) ?? new Map<string, StoredSetting>();
    const stored = cells.get('');
    const value = values[definition.key];
    if (value === (stored?.value ?? definition.defaultValue)) continue;
    cells.set('', { value, version: (stored?.version ?? 0) + 1, updatedAt: now });
    state.settings.set(definition.key, cells);
  }
  return {
    status: 200,
    body: definitions.map((definition) => settingItem(state, definition, host)),
  };
}

/* ---------- 저작권 수령인 ---------- */

const COPYRIGHT_FIELDS = [
  ['name', 'kasl.copyright.agent.name'],
  ['department', 'kasl.copyright.agent.department'],
  ['phone', 'kasl.copyright.agent.phone'],
  ['faxStatus', 'kasl.copyright.agent.fax-status'],
  ['fax', 'kasl.copyright.agent.fax'],
  ['faxNoneReason', 'kasl.copyright.agent.fax-none-reason'],
  ['email', 'kasl.copyright.agent.email'],
  ['address', 'kasl.copyright.agent.address'],
] as const;

/** 소속 부서가 없어 대표가 직접 받는지 */
const COPYRIGHT_NO_DEPARTMENT = 'kasl.copyright.agent.no-department';

function storedSetting(state: SiteState, key: string): StoredSetting | undefined {
  return state.settings.get(key)?.get('');
}

function copyrightAgentView(state: SiteState) {
  const value = (key: string, fallback: string) => {
    const stored = storedSetting(state, key)?.value;
    return typeof stored === 'string' ? stored : fallback;
  };
  const view = Object.fromEntries(
    COPYRIGHT_FIELDS.map(([field, key]) => [
      field,
      value(key, field === 'faxStatus' ? 'UNSET' : ''),
    ]),
  ) as Record<(typeof COPYRIGHT_FIELDS)[number][0], string>;
  const filled = (text: string) => text.trim() !== '';
  const complete =
    filled(view.name) &&
    filled(view.department) &&
    filled(view.phone) &&
    filled(view.email) &&
    filled(view.address) &&
    ((view.faxStatus === 'NUMBER' && filled(view.fax)) ||
      (view.faxStatus === 'NONE' && filled(view.faxNoneReason)));
  return {
    ...view,
    noDepartment: storedSetting(state, COPYRIGHT_NO_DEPARTMENT)?.value === true,
    complete,
    publicPath: '/copyright',
    version: COPYRIGHT_FIELDS.map(([, key]) => storedSetting(state, key)?.version ?? 0).join('.'),
  };
}

/** 저작권 수령인 (`GET`·`PUT /api/admin/copyright-agent`, 최고관리자). 일곱 칸을 한 번에 저장한다 */
function routeCopyrightAgent(
  state: SiteState,
  host: SiteHost,
  request: ContentRequest,
): Reply | null {
  const { method, body } = request;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  if (method === 'GET') return { status: 200, body: copyrightAgentView(state) };
  if (method !== 'PUT') return null;
  if (body['version'] !== copyrightAgentView(state).version) throw conflict(STALE_VERSION);
  const text = (field: string) => (typeof body[field] === 'string' ? body[field].trim() : '');
  const faxStatus = text('faxStatus') === '' ? 'UNSET' : text('faxStatus');
  if (faxStatus === 'NUMBER' && text('fax') === '') {
    throw fieldError('fax', '"팩스 번호 있음"을 골랐다면 팩스 번호를 입력해 주세요.');
  }
  if (faxStatus === 'NONE' && text('faxNoneReason') === '') {
    throw fieldError('faxNoneReason', '"팩스 없음"을 골랐다면 팩스가 없는 사유를 입력해 주세요.');
  }
  const email = text('email');
  if (email !== '' && !/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(email)) {
    throw fieldError('email', '이메일 주소 형식이 아닙니다. 예: copyright@example.org');
  }
  // 부서 없음이면 소속 부서를 "대표"로 채운다
  const noDepartment = body['noDepartment'] === true;
  const next: Record<string, string> = {
    name: text('name'),
    department: noDepartment ? '대표' : text('department'),
    phone: text('phone'),
    faxStatus,
    // 고르지 않은 쪽의 칸은 지운다
    fax: faxStatus === 'NUMBER' ? text('fax') : '',
    faxNoneReason: faxStatus === 'NONE' ? text('faxNoneReason') : '',
    email,
    address: text('address'),
  };
  const now = Date.now();
  for (const [field, key] of COPYRIGHT_FIELDS) {
    const stored = storedSetting(state, key);
    const value = next[field] ?? '';
    const before = typeof stored?.value === 'string' ? stored.value : '';
    if (value === (before === '' && field === 'faxStatus' ? 'UNSET' : before)) continue;
    const cells = state.settings.get(key) ?? new Map<string, StoredSetting>();
    cells.set('', { value, version: (stored?.version ?? 0) + 1, updatedAt: now });
    state.settings.set(key, cells);
  }
  const storedChoice = storedSetting(state, COPYRIGHT_NO_DEPARTMENT);
  if ((storedChoice?.value === true) !== noDepartment) {
    const cells = state.settings.get(COPYRIGHT_NO_DEPARTMENT) ?? new Map<string, StoredSetting>();
    cells.set('', {
      value: noDepartment,
      version: (storedChoice?.version ?? 0) + 1,
      updatedAt: now,
    });
    state.settings.set(COPYRIGHT_NO_DEPARTMENT, cells);
  }
  return { status: 200, body: copyrightAgentView(state) };
}

/* ---------- 옛 주소 연결 ---------- */

const REDIRECT_MENU = 'redirect';
const MAX_PATH = 500;

/** 주소를 다듬고 검사한다: 끝의 빗금 제거, 퍼센트 인코딩 풀기 (`Redirects.normalize`) */
function redirectPath(raw: unknown, field: 'oldPath' | 'newPath'): string {
  let path = typeof raw === 'string' ? raw.trim() : '';
  if (path === '') throw fieldError(field, '필수 항목입니다.');
  try {
    path = decodeURIComponent(path);
  } catch {
    throw fieldError(field, '주소로 사용할 수 없는 글자가 들어 있습니다.');
  }
  if (!path.startsWith('/') || path.includes('//') || path.includes('\\')) {
    throw fieldError(
      field,
      '사이트 안의 주소만 입력할 수 있습니다. /로 시작하는 주소를 입력해 주세요. 다른 사이트의 주소는 입력할 수 없습니다.',
    );
  }
  if (/[?#]/.test(path)) {
    throw fieldError(
      field,
      '주소에 ?나 #을 넣을 수 없습니다. 쿼리와 # 뒷부분을 제외하고 입력해 주세요.',
    );
  }
  if (path.length > 1) path = path.replace(/\/+$/, '');
  if (path.length > MAX_PATH) {
    throw fieldError(field, `주소는 ${MAX_PATH}자까지 입력할 수 있습니다.`);
  }
  // eslint-disable-next-line no-control-regex -- 제어 문자를 막는 규칙이다
  if (/[\s\u0000-\u001f\u007f]/.test(path)) {
    throw fieldError(field, '주소로 사용할 수 없는 글자가 들어 있습니다.');
  }
  for (const reserved of ['/api', '/assets', '/admin']) {
    if (path === reserved || path.startsWith(`${reserved}/`)) {
      throw fieldError(
        field,
        '이 주소는 사이트가 내부에서 사용하는 주소(관리자 화면 등)라 옛 주소로 사용할 수 없습니다.',
      );
    }
  }
  if (field === 'oldPath') {
    if (path === '/') throw fieldError(field, '첫 화면(/)은 옛 주소로 사용할 수 없습니다.');
    if (path === '/en' || path.startsWith('/en/')) {
      throw fieldError(
        field,
        '옛 주소는 /en 같은 언어 표시를 제외하고 입력해 주세요. 규칙 하나가 모든 번역본에 적용됩니다.',
      );
    }
  }
  return path;
}

/** 가짜 사이트에 있는 고정 주소. 옛 경로가 여기 있으면 규칙이 적용되지 않고, 새 경로가 여기(나 그 아래)에 없으면 알린다 */
const LIVE_PATHS = ['/', '/about', '/privacy', '/search', '/example-posts', '/boards'];

function redirectView(rule: FakeRedirect) {
  return {
    ...rule,
    createdAt: iso(rule.createdAt),
    oldPathLive: LIVE_PATHS.includes(rule.oldPath),
    newPathKnown: LIVE_PATHS.some(
      (path) => rule.newPath === path || (path !== '/' && rule.newPath.startsWith(`${path}/`)),
    ),
  };
}

function routeRedirects(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/redirects';
  const require = (action: string) => {
    if (!request.can(REDIRECT_MENU, action)) throw forbidden('이 작업을 할 권한이 없습니다.');
  };
  if (path === base && method === 'GET') {
    require('VIEW');
    const q = (url.searchParams.get('q') ?? '').trim().toLowerCase();
    const found = state.redirects
      .filter(
        (rule) =>
          q === '' ||
          [rule.oldPath, rule.newPath, rule.note ?? ''].some((value) =>
            value.toLowerCase().includes(q),
          ),
      )
      .sort((a, b) => b.createdAt - a.createdAt || b.id - a.id)
      .map(redirectView);
    return { status: 200, body: paged(found, url) };
  }
  if (path === base && method === 'POST') {
    require('CREATE');
    const oldPath = redirectPath(body['oldPath'], 'oldPath');
    let newPath = redirectPath(body['newPath'], 'newPath');
    const note = typeof body['note'] === 'string' ? body['note'].trim() : '';
    if (note.length > 200) throw fieldError('note', '200자까지 입력할 수 있습니다.');
    if (oldPath === newPath) throw fieldError('newPath', '옛 주소와 새 주소가 같습니다.');
    // 새 경로가 이미 다른 규칙의 옛 경로면 그 끝으로 바꾼다(사슬을 만들지 않는다)
    const next = state.redirects.find((rule) => rule.oldPath === newPath);
    if (next !== undefined) newPath = next.newPath;
    if (newPath === oldPath) {
      throw fieldError(
        'newPath',
        '이 규칙을 넣으면 주소가 돌고 돕니다. 새 주소가 이미 옛 주소로 돌아오는 규칙에 걸려 있습니다.',
      );
    }
    if (state.redirects.some((rule) => rule.oldPath === oldPath)) {
      throw conflict('같은 옛 주소의 규칙이 이미 있습니다. 먼저 삭제한 뒤 다시 추가해 주세요.');
    }
    const rule: FakeRedirect = {
      id: state.nextRedirectId,
      oldPath,
      newPath,
      prefix: body['prefix'] === true,
      source: 'admin',
      note: note === '' ? null : note,
      createdBy: host.me.id,
      createdAt: Date.now(),
    };
    state.nextRedirectId += 1;
    state.redirects.push(rule);
    return { status: 201, body: redirectView(rule) };
  }
  const match = /^\/api\/admin\/redirects\/(\d+)$/.exec(path);
  if (match === null || method !== 'DELETE') return null;
  require('DELETE');
  const rule = state.redirects.find((candidate) => candidate.id === Number(match[1]));
  if (rule === undefined) throw notFound();
  state.redirects = state.redirects.filter((candidate) => candidate !== rule);
  return { status: 204 };
}

/* ---------- 시스템 점검 예정 안내 ---------- */

function maintenanceView(entry: FakeMaintenance, now: number) {
  return {
    startsAt: iso(entry.startsAt),
    endsAt: iso(entry.endsAt),
    reasons: entry.reasons,
    ended: now >= entry.endsAt,
    updatedByName: entry.updatedByName,
    updatedAt: iso(entry.updatedAt),
    version: entry.version,
  };
}

/** 점검 일정의 관리 API (`MaintenanceScheduleController`, 최고관리자, 재인증 없음) */
function routeMaintenance(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, path, body } = request;
  if (path !== MAINTENANCE_SCHEDULE_URL) return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const now = Date.now();
  if (method === 'GET') {
    return {
      status: 200,
      body: {
        schedule: state.maintenance === null ? null : maintenanceView(state.maintenance, now),
        leadTimeMinutes: MAINTENANCE_LEAD_MS / 60_000,
      },
    };
  }
  if (method === 'DELETE') {
    if (state.maintenance === null) throw notFound();
    state.maintenance = null;
    return { status: 204 };
  }
  if (method !== 'PUT') return null;
  const startsAt = typeof body['startsAt'] === 'string' ? Date.parse(body['startsAt']) : NaN;
  const endsAt = typeof body['endsAt'] === 'string' ? Date.parse(body['endsAt']) : NaN;
  if (Number.isNaN(startsAt)) throw fieldError('startsAt', '값을 입력해 주세요.');
  if (Number.isNaN(endsAt)) throw fieldError('endsAt', '값을 입력해 주세요.');
  if (endsAt <= now) {
    throw fieldError('endsAt', '끝 예정 시각이 이미 지났습니다. 앞으로의 시각을 입력해 주세요.');
  }
  if (startsAt >= endsAt) throw fieldError('endsAt', '끝 예정 시각은 시작 시각보다 뒤여야 합니다.');
  if (endsAt - startsAt > MAINTENANCE_MAX_MS) {
    throw fieldError('endsAt', '점검 기간은 7일을 넘을 수 없습니다.');
  }
  const reasons: Record<string, string> = {};
  for (const [tag, raw] of Object.entries((body['reasons'] ?? {}) as Record<string, unknown>)) {
    const reason = typeof raw === 'string' ? raw.trim() : '';
    if ((reason.match(/./gsu) ?? []).length > MAINTENANCE_REASON_MAX) {
      throw fieldError(`reasons.${tag}`, '내용은 100자 이하로 입력해 주세요.');
    }
    // eslint-disable-next-line no-control-regex -- 서버처럼 제어 문자(줄바꿈 포함)를 거부한다
    if (/[\u0000-\u001f\u007f-\u009f]/.test(reason)) {
      throw fieldError(`reasons.${tag}`, '내용은 한 줄로 입력해 주세요.');
    }
    if (reason !== '') reasons[tag] = reason;
  }
  const version = typeof body['version'] === 'number' ? body['version'] : null;
  const current = state.maintenance;
  if (current === null ? version !== null : version !== current.version) {
    throw conflict(STALE_VERSION);
  }
  state.maintenance = {
    startsAt,
    endsAt,
    reasons,
    updatedByName: '최고관리자',
    updatedAt: now,
    version: current === null ? 0 : current.version + 1,
  };
  return { status: 200, body: maintenanceView(state.maintenance, now) };
}

/* ---------- 운영 주체의 법적 성격 ---------- */

export const LEGAL_PROFILE_URL = '/api/admin/legal-profile';
const LEGAL_NOTICES_URL = `${LEGAL_PROFILE_URL}/notices`;
/** 답에서 끌어낸 판단 (`LegalNotices.of`) */
export function legalNotices(legal: FakeLegal) {
  return {
    provider:
      legal.organizationType === 'COMMERCIAL' ||
      legal.telecomBusiness === 'YES' ||
      legal.ciso !== 'NOT_PROVIDER',
    providerAnswersConflict:
      legal.ciso !== 'NOT_PROVIDER'
        ? null
        : legal.telecomBusiness === 'YES'
          ? 'TELECOM'
          : legal.organizationType === 'COMMERCIAL'
            ? 'COMMERCIAL'
            : null,
    childProtectionReporter: legal.childProtectionFacilities.length > 0,
    sensitive: legal.sensitiveMembership === 'YES',
    communicationsSecrecyBasis: legal.telecomBusiness === 'YES',
    damageGuaranteeDuty: legal.damageGuarantee === 'REQUIRED',
    cisoDuty: legal.ciso === 'REPORT',
    preventiveMeasureDuty: legal.preventiveMeasureOperator === 'YES',
    illegalFilmingReview: legal.telecomBusiness === 'YES',
  } as const;
}

/** 운영 주체의 법적 성격의 보기 API (`LegalProfileController`): 최고관리자. 답은 설정 파일에만 있어 바꾸는 API는 없다 */
function routeLegal(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { method, path } = request;
  if (path === LEGAL_NOTICES_URL && method === 'GET') {
    return { status: 200, body: legalNotices(state.legal) };
  }
  if (path !== LEGAL_PROFILE_URL) return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  const view = () => ({
    ...state.legal,
    notices: legalNotices(state.legal),
  });
  if (method === 'GET') return { status: 200, body: view() };
  return null;
}

/** 지금 보일 시스템 점검 예정 안내 (`MaintenanceSchedules.notice`): 시작 72시간 전부터 끝 예정 전까지 */
export function maintenanceNotice(state: SiteState, now: number = Date.now(), locale = 'ko') {
  const entry = state.maintenance;
  const shown = entry !== null && now >= entry.startsAt - MAINTENANCE_LEAD_MS && now < entry.endsAt;
  return {
    notice: shown
      ? {
          startsAt: iso(entry.startsAt),
          endsAt: iso(entry.endsAt),
          reason: entry.reasons[locale] ?? null,
        }
      : null,
  };
}

/** 주소를 바꾼 기능이 남기는 리다이렉트 (`Redirects.moved`). 같은 옛 경로의 규칙은 새 것으로 바꾼다 */
export function addMovedRedirect(
  state: SiteState,
  source: string,
  oldPath: string,
  newPath: string,
  prefix: boolean,
): void {
  state.redirects = state.redirects.filter((rule) => rule.oldPath !== oldPath);
  state.redirects.push({
    id: state.nextRedirectId,
    oldPath,
    newPath,
    prefix,
    source,
    note: null,
    createdBy: null,
    createdAt: Date.now(),
  });
  state.nextRedirectId += 1;
}

/* ---------- 묶음 ---------- */

/** 사이트 운영 쪽 관리자 API를 처리한다. 맡지 않는 주소면 null */
export function routeSite(state: SiteState, host: SiteHost, request: ContentRequest): Reply | null {
  const { path } = request;
  enforceDue(state, Date.now());
  if (path.startsWith('/api/admin/policy-documents')) return routePolicies(state, host, request);
  if (path === '/api/admin/policy-contacts') return routeContacts(state, host, request);
  if (path === '/api/admin/policy-questions' || path === '/api/admin/policy-questions/missing') {
    return routeQuestions(state, host, request);
  }
  if (path === '/api/admin/policy-questions/preview')
    return routeQuestionsPreview(state, host, request);
  if (path.startsWith('/api/admin/settings')) return routeSettings(state, host, request);
  if (path === '/api/admin/copyright-agent') return routeCopyrightAgent(state, host, request);
  if (path.startsWith('/api/admin/redirects')) return routeRedirects(state, host, request);
  if (path === MAINTENANCE_SCHEDULE_URL) return routeMaintenance(state, host, request);
  if (path.startsWith(LEGAL_PROFILE_URL)) return routeLegal(state, host, request);
  if (path.startsWith('/api/admin/system/')) return routeSystem(host, request);
  return null;
}

/** 버전 정보와 오픈소스 고지 (`SystemInfoController`, 최고관리자) */
function routeSystem(host: SiteHost, request: ContentRequest): Reply | null {
  if (request.method !== 'GET') return null;
  if (
    request.path !== '/api/admin/system/info' &&
    request.path !== '/api/admin/system/notices' &&
    request.path !== '/api/admin/system/notices/data'
  ) {
    return null;
  }
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  if (request.path === '/api/admin/system/info') {
    return {
      status: 200,
      body: {
        kaslVersion: '0.1.0',
        siteVersion: '0.1.0',
        releaseTag: 'v0.1.0',
        releaseCommit: '0123abc',
        noticesAvailable: true,
      },
    };
  }
  if (request.path === '/api/admin/system/notices/data') {
    return { status: 200, body: FAKE_NOTICE_DATA };
  }
  return {
    status: 200,
    raw: {
      contentType: 'text/plain;charset=UTF-8',
      data:
        '사용한 오픈소스와 라이선스 (서버)\n\n==== 구성 요소 (2개) ====\n\n' +
        'org.example:sample 1.0.0 — Apache-2.0\norg.example:bare 2.0.0 — MIT\n',
    },
  };
}

const FAKE_APACHE =
  'Apache License\nVersion 2.0, January 2004\nhttps://www.apache.org/licenses/LICENSE-2.0\n\n' +
  'TERMS AND CONDITIONS FOR USE, REPRODUCTION, AND DISTRIBUTION';
const FAKE_MIT = (holder: string) =>
  `MIT License\n\nCopyright (c) ${holder}\n\nPermission is hereby granted, free of charge, to any person obtaining a copy of this software.`;

/** 오픈소스 고지의 구조 (`SystemInfoController.noticeData`). 서버와 화면, 데이터 출처, 종류별 원문 */
const FAKE_NOTICE_DATA = {
  server: {
    components: [
      {
        name: 'dev.isaacwell.kasl:kasl-core',
        version: '0.1.0',
        license: 'Apache-2.0',
        texts: ['a000000000000001'],
      },
      {
        name: 'org.example:sample',
        version: '1.0.0',
        license: 'Apache-2.0',
        texts: ['a000000000000001', 'n000000000000001'],
      },
      { name: 'org.example:bare', version: '2.0.0', license: 'MIT', texts: [] },
      {
        // 띄어쓰기 없는 긴 버전과 라이선스 주소: 좁은 화면에서 칸 밖으로 나가지 않는지 본다
        name: 'com.example.longname:listenablefuture',
        version: '9999.0-empty-to-avoid-conflict-with-sample',
        license:
          'https://www.example.org/licenses/a-long-license-name-without-spaces/LICENSE-2.0.txt',
        texts: [],
      },
    ],
    dataSources: [
      {
        name: '흔한·유출 비밀번호 목록(회원 비밀번호 검사용)',
        provider: 'dev.isaacwell.kasl:kasl-member',
        description:
          '만든 날짜: 2026-12-03, 개수: 129,380개\n15~128자 비밀번호만 골라 해시로 바꿔 저장했습니다. 비밀번호 글자는 담지 않습니다.\n출처(커밋을 고정한 주소와 SHA-256):\n- https://raw.githubusercontent.com/danielmiessler/SecLists/c4a05c45d5d2120bad53a2e9decdb860b0b516d3/Passwords/Common-Credentials/xato-net-10-million-passwords-1000000.txt (SHA-256 424a3e03a17df0a2bc2b3ca749d81b04e79d59cb7aeec8876a5a3f308d0caf51)',
        texts: ['m000000000000001'],
      },
    ],
    texts: [
      {
        id: 'a000000000000001',
        kind: 'Apache-2.0',
        text: FAKE_APACHE,
        owners: ['dev.isaacwell.kasl:kasl-core 0.1.0', 'org.example:sample 1.0.0'],
      },
      {
        id: 'm000000000000001',
        kind: 'MIT',
        text: FAKE_MIT('2018 Daniel Miessler'),
        owners: ['흔한·유출 비밀번호 목록(회원 비밀번호 검사용)'],
      },
      {
        id: 'n000000000000001',
        kind: 'NOTICE',
        text: 'Sample\nCopyright 2020 Example Foundation',
        owners: ['org.example:sample 1.0.0'],
      },
    ],
  },
  browser: {
    components: [
      {
        name: '@isaacwell/kasl',
        version: '0.1.0',
        license: 'Apache-2.0',
        texts: ['a000000000000001'],
      },
      { name: 'react', version: '19.3.1', license: 'MIT', texts: ['m000000000000002'] },
    ],
    dataSources: [],
    texts: [
      {
        id: 'a000000000000001',
        kind: 'Apache-2.0',
        text: FAKE_APACHE,
        owners: ['@isaacwell/kasl 0.1.0'],
      },
      {
        id: 'm000000000000002',
        kind: 'MIT',
        text: FAKE_MIT('Meta Platforms, Inc. and affiliates.'),
        owners: ['react 19.3.1'],
      },
    ],
  },
};

/** 버전마다 공개하는 문서의 시행 중인 버전 (`PolicyDocuments.publicCurrent`). 없으면 null */
function publicCurrent(state: SiteState, kind: PolicyKind, publicBody: (html: string) => string) {
  const versions = state.policies.filter((policy) => policy.kind === kind);
  const current = versions.find((policy) => policy.status === 'CURRENT');
  if (current === undefined) return null;
  const upcoming = versions.find((policy) => policy.status === 'SCHEDULED');
  return {
    version: current.version,
    effectiveFrom: iso(current.effectiveFrom),
    renderedHtml: publicBody(current.bodyHtml),
    processorName: current.facts['legal.processor-name'] ?? null,
    previousVersions: versions
      .filter((policy) => policy.status === 'ARCHIVED')
      .sort((a, b) => b.version - a.version)
      .map((policy) => ({
        version: policy.version,
        effectiveFrom: iso(policy.effectiveFrom),
        effectiveTo: iso(policy.effectiveTo),
      })),
    upcoming:
      upcoming === undefined
        ? null
        : {
            version: upcoming.version,
            effectiveFrom: iso(upcoming.effectiveFrom),
            majorChange: upcoming.majorChange,
            reconsentRequired: upcoming.reconsentRequired,
            changeReason: upcoming.changeReason ?? null,
          },
  };
}

/** 처리방침·아동용 안내·이용약관의 공개 API (`PolicyPublicController`). 맡지 않는 주소면 null */
export function routePublicSite(
  state: SiteState,
  request: Pick<ContentRequest, 'method' | 'path'> & { url?: URL },
): Reply | null {
  const { method, path } = request;
  if (method !== 'GET') return null;
  // 공개 본문에는 백엔드처럼 제목 id와 목차를 넣는다. 목차의 이름은 화면의 언어다
  const label = request.url?.searchParams.get('locale') === 'en' ? 'Contents' : '목차';
  const publicBody = (html: string) => withContents(html, label);
  const now = Date.now();
  if (path === MAINTENANCE_NOTICE_URL)
    return {
      status: 200,
      body: maintenanceNotice(state, now, request.url?.searchParams.get('locale') ?? 'ko'),
    };
  enforceDue(state, now);
  if (path === '/api/public/privacy-policy') {
    const view = publicCurrent(state, 'PRIVACY_POLICY', publicBody);
    if (view === null) throw notFound();
    return { status: 200, body: view };
  }
  if (path === '/api/public/terms') {
    return { status: 200, body: { current: publicCurrent(state, 'TERMS', publicBody) } };
  }
  if (path === '/api/public/child-privacy') {
    const child = currentOf(state, 'CHILD_PRIVACY');
    if (child === undefined && !state.under14) throw notFound();
    return {
      status: 200,
      body: {
        current:
          child === undefined
            ? null
            : {
                version: child.version,
                effectiveFrom: iso(child.effectiveFrom),
                renderedHtml: publicBody(child.bodyHtml),
              },
      },
    };
  }
  const match = /^\/api\/public\/(privacy-policy|terms)\/versions\/([^/]+)(\/comparison)?$/.exec(
    path,
  );
  if (match === null) return null;
  // 수가 아닌 버전 번호는 형식 오류(400)다
  if (!/^\d{1,9}$/.test(match[2] ?? '')) {
    throw new Problem(400, 'bad-request', '요청을 처리할 수 없습니다.');
  }
  const kind = match[1] === 'terms' ? 'TERMS' : 'PRIVACY_POLICY';
  const found = state.policies.find(
    (policy) =>
      policy.kind === kind && policy.version === Number(match[2]) && policy.status !== 'DRAFT',
  );
  if (found === undefined) throw notFound();
  const previous = previousOf(state, found);
  if (match[3] !== undefined) {
    // 비교할 앞선 버전이 없는 첫 버전은 404다
    if (previous === undefined) throw notFound();
    const side = (policy: FakePolicy) => ({
      version: policy.version,
      status: policy.status,
      effectiveFrom: iso(policy.effectiveFrom),
      renderedHtml: policy.bodyHtml,
    });
    return { status: 200, body: { previous: side(previous), target: side(found) } };
  }
  return {
    status: 200,
    body: {
      version: found.version,
      status: found.status,
      effectiveFrom: iso(found.effectiveFrom),
      effectiveTo: iso(found.effectiveTo),
      renderedHtml: publicBody(found.bodyHtml),
      majorChange: found.majorChange,
      reconsentRequired: found.reconsentRequired,
      changeReason: found.changeReason ?? null,
      currentVersion: currentOf(state, kind)?.version ?? null,
      previousVersion: previous?.version ?? null,
      processorName: found.facts['legal.processor-name'] ?? null,
    },
  };
}

/** 점검 알림: 시행 중인 버전이 없음, 설정이 달라짐, AI 크롤러의 앞단 반영 대기 */
export function siteAlerts(state: SiteState): Record<string, unknown>[] {
  const list: Record<string, unknown>[] = [];
  const alert = (kind: string, label: string, reason: string, message: string, link: string) => {
    list.push({ kind, label, reason, message, count: null, dueOn: null, link });
  };
  const scheduledOf = (kind: FakePolicy['kind']) =>
    state.policies.find((policy) => policy.kind === kind && policy.status === 'SCHEDULED');
  // 시행을 예약했으면 할 일이 끝난 것이라 "없음"을 알리지 않는다
  const missing = (kind: FakePolicy['kind']) =>
    currentOf(state, kind) === undefined && scheduledOf(kind) === undefined;
  if (missing('PRIVACY_POLICY')) {
    alert(
      'privacy-policy-missing',
      '개인정보 처리방침',
      'no-current',
      '시행 중인 개인정보 처리방침이 없습니다. 처리방침을 시행해야 회원 가입, 문의 같은 개인정보를 받는 양식과 비회원 댓글, 방문자 AI의 질문을 받습니다. 초안을 작성해 시행해 주세요.',
      'policy-documents',
    );
  } else if (
    state.privacyGaps.length > 0 &&
    currentOf(state, 'PRIVACY_POLICY') !== undefined &&
    scheduledOf('PRIVACY_POLICY') === undefined
  ) {
    // 켠 기능을 다루지 않아 막혔다고 알리면 갱신하라고 한 번 더 알리지 않는다 (`PlanReviews.privacyGapAlert`)
    alert(
      'privacy-policy-missing',
      '개인정보 처리방침',
      'uncovered',
      `시행 중인 개인정보 처리방침이 ${privacyGapText(state.privacyGaps)} 문서 목록의 [새 버전 만들기]로 달라진 설정을 반영한 새 버전을 만들어 시행해 주세요. 본문에 이미 기재했다면 새 버전을 만들어 그대로 시행하면 됩니다(개인정보 보호법 제28조의8, 제30조).`,
      'policy-documents',
    );
  } else {
    // 시행 예정인 버전이 있으면 그 버전을, 없으면 시행 중인 버전을 지금의 설정과 비교한다 (`PolicyDocuments.update`)
    const privacy = currentOf(state, 'PRIVACY_POLICY');
    const scheduled = scheduledOf('PRIVACY_POLICY');
    const draft = pendingVersion(state, 'PRIVACY_POLICY');
    const compared = scheduled ?? privacy;
    const changed = compared === undefined ? 0 : changedCount(state, compared);
    if (changed > 0) {
      alert(
        'privacy-policy-outdated',
        '개인정보 처리방침 갱신',
        `facts-changed${scheduled !== undefined ? '-scheduled' : draft !== null ? '-draft' : ''}`,
        scheduled !== undefined
          ? `시행 예정인 처리방침(버전 ${scheduled.version}, ${dateOf(scheduled.effectiveFrom ?? 0)} 시행)이 지금의 사이트 설정과 ${changed}곳 다릅니다. 그 버전의 화면에서 시행 예약을 취소하고, 초안에 달라진 설정을 반영해 다시 시행 예약해 주세요.`
          : draft !== null
            ? `시행 중인 처리방침을 만든 뒤 사이트 설정이 ${changed}곳 달라졌습니다. 작성 중인 초안(버전 ${draft.version})에 달라진 설정을 반영해 시행해 주세요.`
            : `시행 중인 처리방침을 만든 뒤 사이트 설정이 ${changed}곳 달라졌습니다. 새 버전을 만들어 시행해 주세요.`,
        'policy-documents',
      );
    }
  }
  if (state.under14 && missing('CHILD_PRIVACY')) {
    alert(
      'child-privacy-missing',
      '아동용 개인정보 안내',
      'no-current',
      '만 14세 미만 가입을 켰지만 시행 중인 아동용 개인정보 안내가 없습니다. 초안을 작성해 시행하기를 권합니다.',
      'policy-documents',
    );
  }
  if (state.termsNeeded && missing('TERMS')) {
    alert(
      'terms-missing',
      '이용약관',
      `no-current-${TERMS_OPENS[state.termsAudience].reason}`,
      state.termsAudience === 'BUYERS'
        ? '시행 중인 이용약관이 없습니다. 물건이나 유료 서비스를 파는 사이트는 구매자가 이용약관을 처음 화면에서 볼 수 있게 해야 합니다(전자상거래법 제10조 ①).'
        : `시행 중인 이용약관이 없습니다. 이용약관을 시행해야 ${TERMS_OPENS[state.termsAudience].what} 받습니다.`,
      'terms-documents',
    );
  }
  const check = childCheck(state);
  if (check !== null) {
    const date =
      check.privacyEffectiveFrom === null ? '' : dateOf(Date.parse(check.privacyEffectiveFrom));
    alert(
      'child-privacy-check',
      '아동용 개인정보 안내 확인',
      check.privacyStatus === 'SCHEDULED' ? 'privacy-scheduled' : 'privacy-changed',
      check.privacyStatus === 'SCHEDULED'
        ? `처리방침이 변경됩니다(버전 ${check.privacyVersion}, ${date} 시행). 아동용 개인정보 안내도 맞는지 확인하세요. 수정할 내용이 있으면 수정한 안내를 같은 날(${date})이나 그 전에 시행하도록 예약하세요.`
        : `처리방침이 변경되었습니다(버전 ${check.privacyVersion}, ${date} 시행). 아동용 개인정보 안내도 맞는지 확인하세요.`,
      'policy-documents',
    );
  }
  const plan = currentOf(state, 'INTERNAL_PLAN');
  if (plan !== undefined && plan.version > state.internalPlanRead) {
    alert(
      'internal-plan-unread',
      '내부 관리계획 새 버전',
      'new-version',
      `내부 관리계획의 새 버전(버전 ${plan.version})이 ${dateOf(plan.effectiveFrom ?? Date.now())}에 시행됐습니다. 읽어 주세요. 안전성 확보조치 기준 제4조에 따라 모든 관리자가 알고 지켜야 하는 계획입니다. 시행 중인 내부 관리계획의 본문을 열면 이 알림이 사라집니다.`,
      'internal-plan',
    );
  }
  if (plan === undefined) {
    alert(
      'internal-plan-missing',
      '내부 관리계획',
      'no-current',
      '시행 중인 내부 관리계획이 없습니다. 초안을 작성해 시행해 주세요.',
      'internal-plan-documents',
    );
  }
  if (state.aiPending !== null) {
    const allow = state.aiPending.policy === 'ALLOW';
    alert(
      'ai-crawlers-edge-pending',
      'AI 크롤러 설정',
      allow ? 'allow' : 'block',
      `AI 크롤러를 ${allow ? '허용' : '차단'}으로 변경했습니다. 운영자가 CDN·웹 방화벽의 AI 봇 설정을 ${allow ? '허용' : '차단'}으로 맞춘 뒤 [반영 완료]를 눌러 주세요.`,
      'site-settings',
    );
  }
  return list;
}
