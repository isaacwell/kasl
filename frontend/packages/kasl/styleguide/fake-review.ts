import type { components as CoreComponents } from '../src/api/generated/schema.ts';
import type { ContentRequest } from './fake-content.ts';
import {
  Problem,
  type Reply,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import { PLAN_CHECKED_TEXT, PLAN_REVISION, planGroups } from './fake-plan-review.ts';
import {
  type WorkHoursState,
  initialWorkHours,
  routeWorkHours,
  workHoursStatus,
} from './fake-work-hours.ts';

/**
 * 가짜 API 가운데 감사 로그, 정기 점검(대시보드 알림 포함), IP 접근 제어.
 *
 * 응답의 모양(경로, 상태 코드, `code`, `errors[].field`)은 백엔드에 맞췄다:
 * `AuditLogController`, `ReviewDashboardController`·`ReviewController`, `AccessRuleController`.
 * 흉내만 내는 것: 이상 징후의 계산(고정된 견본), 봉인 검증(상황 스위치로 "기록이 변경됨"을 낸다), 내보내기 파일(빈 zip),
 * 자기 잠금 판정(지금 접속한 IP를 담는 대역인지 글자로만 본다), 열람·조회 기록(남기지 않는다).
 * IP 주소는 모두 문서용 대역(203.0.113.0/24, 198.51.100.0/24, 2001:db8::/32)이고 이름은 지어낸 것이다.
 *
 * 로그인·CSRF 검사는 `fake-api.ts`가 먼저 한다. 계정과 역할은 `fake-api.ts`의 것을 `ReviewHost`로 건네받는다.
 */

type Core = CoreComponents['schemas'];

const MINUTE = 60_000;
const HOUR = 60 * MINUTE;
const DAY = 24 * HOUR;
/** 가짜 서버가 보는 "현재 접속한 IP" */
export const CURRENT_IP = '203.0.113.10';
const DEFAULT_DATES = ['03-01', '09-01'];

/** 이행 점검 체크리스트의 항목 (서버 `InternalPlanItem`): 키와 이름(내부 관리계획의 절 제목) */
const PLAN_ITEMS = [
  ['organization', '보호 조직 구성·운영'],
  ['officer', '보호책임자 자격·지정'],
  ['roles', '보호책임자·취급자의 역할·책임'],
  ['supervision-training', '취급자 관리·감독·교육'],
  ['access-rights', '접근 권한 관리'],
  ['access-control', '접근통제'],
  ['encryption', '암호화'],
  ['access-logs', '접속기록 보관·점검'],
  ['malware', '악성프로그램 방지'],
  ['vulnerability', '취약점 점검'],
  ['physical', '물리적 안전조치'],
  ['output-copy', '출력·복사 시 안전조치'],
  ['destruction', '파기'],
  ['breach-response', '유출사고 대응 계획'],
  ['risk', '위험 분석·관리'],
  ['trustees', '수탁자 관리·감독'],
  ['plan-upkeep', '수립·변경·승인'],
  ['others', '그 밖에 필요한 사항'],
] as const;

interface FakePlanItem {
  id: number;
  key: string;
  number: number;
  title: string;
  basis: string;
  status: 'COMPLIANT' | 'INSUFFICIENT' | 'NOT_APPLICABLE';
  memo: string | null;
  action: string | null;
  actionDueOn: string | null;
  checkKey: string;
  checkText: string;
  /** 덧붙인 조치 기록 */
  actions?: FakePlanAction[];
}

interface FakePlanAction {
  id: number;
  kind: 'DONE' | 'DUE_CHANGED' | 'REOPENED';
  recordedAt: string;
  recordedByName: string;
  recordedByRole: string;
  doneOn: string | null;
  doneBy: string | null;
  note: string;
  evidence: string | null;
  newDueOn: string | null;
}

const at = (value: number) => new Date(value).toISOString();
const dateOf = (value: number) =>
  new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date(value));

/** 한국 시간으로 그 달 1일 0시. `back`이면 그만큼 앞선 달 */
const monthStart = (value: number, back = 0) => {
  const [year = 0, month = 1] = dateOf(value).split('-').map(Number);
  return Date.UTC(year, month - 1 - back, 1) - 9 * HOUR;
};

interface FakeAuditRow {
  id: number;
  occurredAt: number;
  actorType: 'ADMIN' | 'MEMBER' | 'SYSTEM';
  actorId: number | null;
  actorName: string | null;
  channel: 'UI' | 'AI_ASSISTANT' | 'SYSTEM';
  action: string;
  actionLabel: string;
  targetType: string | null;
  targetId: string | null;
  targetLabel: string | null;
  subjectRefs: string[];
  detail: Record<string, unknown>;
  ip: string | null;
  userAgent: string | null;
}

interface FakeIpRule {
  id: number;
  kind: 'ALLOW_ONLY' | 'ALLOW_EXCEPTION' | 'BLOCK';
  range: string;
  scope: 'ADMIN' | 'SITE';
  expiresAt: number | null;
  reason: string;
  createdBy: number | null;
  createdAt: number;
}

interface ReviewerStamp {
  reviewedAt: string;
  reviewerId: number;
  reviewerName: string;
  reviewerRole: string;
}

/** 설명을 기다리는 이미지가 있는 글과 그 종류의 메뉴 */
type FakeImageRequest = Core['RequestedPost'] & { menu: string };

/** 번역 만들기를 지원하는 종류(편집 화면으로 이어진다)와 지원하지 않는 종류 */
const IMAGE_REQUESTS: readonly FakeImageRequest[] = [
  {
    type: 'board-post',
    typeName: '게시글',
    menu: 'board',
    id: 3,
    title: '시설 이용 시간 변경',
    imageCount: 1,
  },
  {
    type: 'content',
    typeName: '팝업존',
    menu: 'popup-zone',
    id: 7,
    title: '가을 후원 행사 안내',
    imageCount: 2,
  },
];

export interface ReviewState {
  site: 'styleguide' | 'demo';
  audit: FakeAuditRow[];
  seals: { seq: number; fromId: number; toId: number; rowCount: number; sealedAt: number }[];
  sealMismatch: number | null;
  /** 봉인마다 마지막 검증(감사 로그에 남은 기록을 흉내 낸다) */
  sealChecks: Record<number, { result: 'OK' | 'MISMATCH'; at: number }>;
  /** 서버 뒤에서 도는 전체 검증. 진행을 물을 때마다 하나씩 나아간다 */
  sealRun: { done: number; total: number } | null;
  /** `none`이면 점검 알림이 하나도 없다 */
  alerts: 'default' | 'none';
  /** 사이트가 고른 점검 기록의 보관 해 수(설정 파일 값) */
  reviewRetentionYears: number;
  accessReviews: ({ id: number; reviewedAt: string } & Record<string, unknown>)[];
  accountReviews: Record<string, unknown>[];
  planReviews: Record<string, unknown>[];
  /** 개인정보취급자 교육 기록 */
  privacyTrainings: Record<string, unknown>[];
  /** 계정마다 마지막 교육 날짜. 처음 있던 계정은 40일 전에 교육받았고, 새로 초대한 계정은 기록이 없다 */
  trainedOn: Map<number, string>;
  /** 교육 기록이 없는 관리자가 첫 교육인지 알 수 없는 상황인지 (`PrivacyTrainingState.NO_RECORD`) */
  trainingsPurged: boolean;
  trainingSchedule: { interval: string; firstTraining: string; methods: string[] };
  usageNotices: Record<string, unknown>[];
  /** 해마다의 답: 이용·제공 내역을 알릴 의무가 있는지 */
  usageNoticeTargets: Core['UsageNoticeTargetAnswer'][];
  /** 규모에 따른 의무의 이행 기록(최근 것부터) */
  scaleDuties: Core['ScaleDutyRecord'][];
  /** 시행 중인 내부 관리계획이 없는 상황. 상황 스위치로만 켠다 */
  planMissing: boolean;
  /** 유지 사유를 남겨 장기 미사용 안내에서 빠진 계정의 id */
  dormantKept: number[];
  schedule: { dates: string[]; customized: boolean; version: number };
  rules: FakeIpRule[];
  nextRuleId: number;
  domesticOnly: boolean;
  krListAvailable: boolean;
  nextRecordId: number;
  /** 감사 기록의 확인 이력(확인 결과, 소명 요청, 소명) */
  checks: FakeCheck[];
  /** 근무 시간 외 판정의 휴일 표. KASL이 넣은 법정 공휴일과 관리자가 추가한 날 */
  holidays: FakeHoliday[];
  /** 이미지 설명을 다른 관리자에게 요청한 글. 상황 스위치로만 켠다 */
  imageRequests: FakeImageRequest[];
  /** 해마다의 공휴일 확인(12월~1월). 상황 스위치로만 켠다 */
  holidayCheck: { year: number; checkedAt: string | null; checkedByName: string | null } | null;
  /** 근무 시간 외 판정에 쓰는 근무 시간 이력과 계정별 제외 */
  workHours: WorkHoursState;
}

/** 휴일 한 행. 서버의 `HolidayView`에서 `removable`을 뺀 모양(응답 때 셈한다) */
interface FakeHoliday {
  id: number;
  date: string;
  name: string;
  kind: 'PUBLIC' | 'SUBSTITUTE' | 'ELECTION' | 'TEMPORARY' | 'ORGANIZATION';
  source: 'KASL' | 'ADMIN';
  createdAt: string;
  createdByName: string | null;
}

/** 확인 이력 한 줄. 서버의 `AuditCheckEntry`와 같은 모양 */
interface FakeCheck {
  id: number;
  recordedAt: string;
  auditLogId: number;
  kind: 'RESULT' | 'REQUEST' | 'EXPLANATION';
  verdict: string | null;
  note: string;
  followUps: string[];
  followUpOther: string | null;
  requestId: number | null;
  subjectAdminId: number | null;
  subjectAdminName: string | null;
  recordedById: number;
  recordedByName: string;
  recordedByRole: string;
  answeredAt: string | null;
}

/** `FakeWorldPatch` 가운데 이 파일이 맡은 항목 */
export interface FakeReviewPatch {
  /** `none`: 점검 알림과 대시보드 목록을 모두 비운다 */
  reviewAlerts?: 'none';
  /** `none`: 개인정보취급자 교육 기록이 하나도 없는 새 사이트 */
  privacyTrainings?: 'none' | 'purged';
  /** 감사 로그를 모두 비운다(빈 상태) */
  auditLogs?: 'empty';
  /** 그 순번의 봉인 검증이 "기록이 변경됨"을 낸다 */
  sealMismatch?: number;
  /** 국내 IP 목록을 쓸 수 없는 상황("국내만"이 적용되지 않는다) */
  krListUnavailable?: boolean;
  /** IP 규칙을 모두 비운다 */
  accessRules?: 'empty';
  /** 다른 관리자가 점검 날짜를 먼저 바꾼 상황(버전이 올라간다) */
  touchReviewSchedule?: boolean;
  /** 시행 중인 내부 관리계획이 없는 상황(이행 점검을 할 수 없다) */
  internalPlanMissing?: boolean;
  /** 지난달까지의 접속기록 점검을 이미 한 상황 */
  accessReviewed?: boolean;
  /** 다른 관리자가 로그인한 관리자(1번)에게 소명을 요청한 상황 */
  explanationRequested?: boolean;
  /** 12월이라 내년 공휴일을 확인해야 하는 상황 */
  holidayCheckDue?: boolean;
  /** 이미지 설명을 다른 관리자에게 요청한 글이 있는 상황(알림과 목록) */
  imageDescriptionsRequested?: boolean;
  /** 사이트가 고른 점검 기록의 보관 해 수. 기본 3년, 1년이면 영향 문장과 정기 권한 점검의 법정 하한이 보인다 */
  reviewRetentionYears?: number;
}

/** 계정과 역할, 세션의 상태. `fake-api.ts`가 자기 상태로 채워 준다 */
export interface ReviewHost {
  superAdmin: boolean;
  me: { id: number; displayName: string; roleName: string };
  /** 재인증이 유효하지 않으면 403 `reauth-required`를 던진다 */
  requireReauth: () => void;
  accounts: () => {
    id: number;
    username: string;
    displayName: string;
    roleId: number;
    roleName: string;
    superAdmin: boolean;
    status: 'PENDING' | 'ACTIVE' | 'DISABLED';
    lastLoginAt: string | null;
    expiresOn: string | null;
    passkeyCount: number;
    version: number;
  }[];
  roles: () => { id: number; name: string; system: boolean }[];
  changeRole: (accountId: number, roleId: number) => void;
  suspend: (accountId: number) => void;
  /** 다른 영역이 내놓는 점검 알림 (`ReviewAlertProvider` 빈들) */
  extraAlerts?: () => Record<string, unknown>[];
  /** 내부 관리계획의 생략 기록 (`fake-launch.ts`). 생략하지 않았으면 null */
  internalPlanOmission?: () => { recordedAt: string; recordedByName: string } | null;
  /** 이행 기록을 받는 규모에 따른 의무 (운영 주체의 법적 성격 질문 5·6). 없으면 둘 다 묻지 않는다 */
  scaleDuties?: () => { damageGuarantee: boolean; ciso: boolean };
}

/** 종류 키의 이름 (`GET /api/admin/type-names`). 서버는 기능·모듈이 등록한 이름에서 찾는다 */
export const FAKE_TYPE_NAMES: Readonly<Record<string, string>> = {
  admin: '관리자',
  'admin-role': '관리자 역할',
  member: '회원',
  'member-post': '회원 글',
  notice: '공지',
  'form-contact': '문의 받기',
  'form-submission': '양식 제출',
  report: '신고',
  comment: '댓글',
  'audit-log': '감사 로그',
  'audit-seal': '감사 로그 일일 기록',
  setting: '사이트 설정',
};

const typeName = (type: string) => FAKE_TYPE_NAMES[type] ?? type;

/** 자동 처리의 이름표 (`kasl.audit.system.*`) */
const SYSTEM_LABELS: Readonly<Record<string, string>> = {
  'audit-purge': '감사 로그 파기',
  'audit-seal-check': '감사 로그 위·변조 매일 검증',
  report: '신고',
};

/** 상세 값의 이름표 (`kasl.audit.field.*`·`kasl.audit.value.*`) */
const FIELD_LABELS: Readonly<Record<string, string>> = {
  reason: '사유',
  from: '변경 전',
  to: '변경 후',
  seals: '일일 기록 수',
  result: '결과',
  run: '검증 방식',
  fromSeq: '처음 일일 기록 번호',
  toSeq: '마지막 일일 기록 번호',
  verified: '검증한 일일 기록 수',
  results: '결과별 일일 기록 수',
  mismatched: '내용이 변경된 일일 기록 번호',
};
const VALUE_LABELS: Readonly<Record<string, string>> = {
  'reason.UNKNOWN_KEY': '등록되지 않은 패스키',
  'result.OK': '이상 없음',
  'result.MISMATCH': '기록이 변경됨',
  'run.daily': '매일 검증',
  'run.all': '전체 검증',
};
const CHANNEL_LABELS = {
  UI: '관리자 화면',
  AI_ASSISTANT: 'AI 도우미',
  SYSTEM: '자동 처리·서버 작업',
};

/** 서버의 `AuditCheckSummary`: 가장 최근 판단, 확인 결과 수, 답을 받지 못한 소명 요청 수 */
function checkSummary(checks: readonly FakeCheck[], auditLogId: number) {
  const mine = checks.filter((check) => check.auditLogId === auditLogId);
  const results = mine.filter((check) => check.kind === 'RESULT');
  const answered = new Set(
    mine.flatMap((check) => (check.requestId === null ? [] : [check.requestId])),
  );
  return {
    verdict: results.at(-1)?.verdict ?? null,
    results: results.length,
    openRequests: mine.filter((check) => check.kind === 'REQUEST' && !answered.has(check.id))
      .length,
  };
}

/** 서버의 `AuditDetail.text`처럼 보인다: 목록은 쉼표로 잇고 비면 "없음", 코드별 수는 "이름표 수" */
function detailText(value: unknown): string | null {
  if (value === null || value === undefined) return null;
  if (typeof value === 'string') return value;
  if (Array.isArray(value)) return value.length === 0 ? '없음' : value.join(', ');
  if (typeof value === 'object') {
    return Object.entries(value)
      .map(([code, count]) => `${VALUE_LABELS[`result.${code}`] ?? code} ${String(count)}`)
      .join(', ');
  }
  return JSON.stringify(value);
}

const valueLabel = (key: string, value: unknown) =>
  typeof value === 'string' ? (VALUE_LABELS[`${key}.${value}`] ?? null) : null;

/** 서버의 `AuditDetail`: 값이 여러 항목이면(코드별 수는 아니다) 항목마다 풀어 `children`에 넣는다 */
function auditDetail(key: string, value: unknown): Core['AuditDetail'] {
  const coded = valueLabel(key, value);
  const isMap = typeof value === 'object' && value !== null && !Array.isArray(value);
  const parts =
    isMap && !Object.values(value).every((part) => typeof part === 'number')
      ? Object.entries(value)
      : [];
  return {
    key,
    label: FIELD_LABELS[key] ?? null,
    value,
    text: coded ?? detailText(value),
    coded: coded !== null,
    children: parts.map(([name, part]) => auditDetail(name, part)),
  };
}

/** 서버의 `AuditLogItem`처럼 이름을 붙인다 */
function auditItem(row: FakeAuditRow, checks: readonly FakeCheck[] = []) {
  const reason = row.detail['reason'];
  return {
    ...row,
    occurredAt: at(row.occurredAt),
    actorLabel:
      row.actorType === 'SYSTEM' && row.actorName !== null
        ? (SYSTEM_LABELS[row.actorName] ?? row.actorName)
        : row.actorName,
    channelLabel: CHANNEL_LABELS[row.channel],
    targetTypeName: row.targetType === null ? null : typeName(row.targetType),
    targetName: row.targetLabel,
    targetSelf:
      row.actorType === 'ADMIN' &&
      row.targetType === 'admin' &&
      row.targetId === String(row.actorId),
    subjects: row.subjectRefs.map((ref) => {
      const [type = '', id = ''] = ref.split(':');
      return { ref, type, typeName: typeName(type), id, name: null };
    }),
    reasonText:
      typeof reason === 'string' && reason !== '' ? (valueLabel('reason', reason) ?? reason) : null,
    details: Object.entries(row.detail).map(([key, value]) => auditDetail(key, value)),
    check: checkSummary(checks, row.id),
  };
}

/** 가짜 매일 봉인 검증의 실행 기록 상세: 봉인 1~3번, 기록이 변경된 봉인은 하나까지 */
function sealRunDetail(mismatch: number | null): Record<string, unknown> {
  const mismatched = mismatch === null ? [] : [mismatch];
  return {
    run: 'daily',
    fromSeq: 1,
    toSeq: 3,
    verified: 3,
    results: mismatch === null ? { OK: 3 } : { OK: 2, MISMATCH: 1 },
    mismatched,
  };
}

/** 감사 로그 필터에서 찾아 고를 수 있는 대상 종류(가짜 서버) */
const AUDIT_SEARCHABLE_TYPES: readonly string[] = ['notice'];

function seedAudit(now: number): FakeAuditRow[] {
  const rows: FakeAuditRow[] = [];
  const agent = 'Mozilla/5.0 (X11; Linux x86_64) Sample/1.0';
  const admin = (id: number) => ({
    actorType: 'ADMIN' as const,
    actorId: id,
    actorName: id === 1 ? '김관리' : '이글쓴',
    channel: 'UI' as const,
    ip: id === 1 ? CURRENT_IP : '198.51.100.24',
    userAgent: agent,
  });
  const none = { targetType: null, targetId: null, targetLabel: null, subjectRefs: [], detail: {} };
  let id = 500;
  const push = (ago: number, row: Omit<FakeAuditRow, 'id' | 'occurredAt'>) => {
    rows.push({ id, occurredAt: now - ago, ...row });
    id -= 1;
  };
  push(2 * MINUTE, { ...admin(1), ...none, action: 'auth.login', actionLabel: '로그인' });
  // 같은 사람이 같은 목록을 5분 안에 넘겨 본 기록 세 줄(화면이 한 줄로 묶는다)
  for (const [index, ago] of [10, 11, 13].entries()) {
    push(ago * MINUTE, {
      ...admin(2),
      ...none,
      action: 'personal-data.list',
      actionLabel: '개인정보 목록 조회',
      targetType: 'form-contact',
      subjectRefs: [0, 1].map((offset) => `form-submission:${24 - index * 2 - offset}`),
    });
  }
  push(30 * MINUTE, {
    ...admin(2),
    ...none,
    action: 'personal-data.view',
    actionLabel: '개인정보 상세 열람',
    targetType: 'form-contact',
    subjectRefs: ['form-submission:12'],
  });
  push(2 * HOUR, {
    ...admin(1),
    action: 'auth.account.role-change',
    actionLabel: '역할 변경',
    targetType: 'admin',
    targetId: '2',
    targetLabel: '이글쓴',
    subjectRefs: [],
    detail: { reason: '담당 업무 변경', from: '행사 담당', to: '콘텐츠 담당자' },
  });
  push(3 * HOUR, {
    actorType: 'SYSTEM',
    actorId: null,
    actorName: null,
    channel: 'SYSTEM',
    ip: null,
    userAgent: null,
    ...none,
    action: 'audit.purge',
    actionLabel: '감사 로그 파기',
    detail: { seals: 0 },
  });
  // 매일 봉인 검증: 실행마다 한 행. 대상은 봉인 전체이고 상세에 범위와 결과가 있다
  push(4 * HOUR, {
    actorType: 'SYSTEM',
    actorId: null,
    actorName: 'audit-seal-check',
    channel: 'SYSTEM',
    ip: null,
    userAgent: null,
    action: 'audit.seal.verify',
    actionLabel: '감사 로그 위·변조 검증',
    targetType: 'audit-seal',
    targetId: null,
    targetLabel: null,
    subjectRefs: [],
    detail: sealRunDetail(null),
  });
  push(5 * HOUR, {
    ...admin(1),
    ...none,
    ip: '198.51.100.77',
    action: 'auth.login.failure',
    actionLabel: '로그인 실패',
    actorId: null,
    actorName: null,
    actorType: 'SYSTEM',
    detail: { reason: 'UNKNOWN_KEY' },
  });
  // 쪽 나눔을 볼 만큼의 글 작업 기록
  for (let index = 0; index < 60; index += 1) {
    push(6 * HOUR + index * 3 * HOUR, {
      ...admin(index % 3 === 0 ? 1 : 2),
      action: index % 2 === 0 ? 'content.publish' : 'content.trash',
      actionLabel: index % 2 === 0 ? '글 공개' : '휴지통으로 이동',
      targetType: 'notice',
      targetId: String(100 - index),
      targetLabel: `공지 ${100 - index} (테스트)`,
      subjectRefs: [],
      detail: {},
    });
  }
  return rows;
}

export function createReview(site: 'styleguide' | 'demo', now: number = Date.now()): ReviewState {
  return {
    site,
    reviewRetentionYears: 3,
    audit: seedAudit(now),
    seals: [3, 2, 1].map((seq) => ({
      seq,
      fromId: (seq - 1) * 150 + 1,
      toId: seq * 150,
      rowCount: 150 - seq,
      sealedAt: now - (4 - seq) * DAY,
    })),
    sealMismatch: null,
    sealChecks: {},
    sealRun: null,
    alerts: 'default',
    accessReviews: [],
    checks: [],
    holidays: kaslHolidays(),
    holidayCheck: null,
    imageRequests: [],
    workHours: initialWorkHours(),
    accountReviews: [],
    planReviews: [],
    privacyTrainings: [],
    trainingsPurged: false,
    trainedOn: new Map([1, 2, 3, 4, 5, 6].map((id) => [id, dateOf(now - 40 * DAY)])),
    trainingSchedule: { interval: 'YEARLY', firstTraining: 'BEFORE_ACCESS', methods: ['ONLINE'] },
    usageNotices: [],
    usageNoticeTargets: [],
    scaleDuties: [],
    planMissing: false,
    dormantKept: [],
    schedule: { dates: [...DEFAULT_DATES], customized: false, version: 0 },
    rules: [
      {
        id: 3,
        kind: 'BLOCK',
        range: '198.51.100.77',
        scope: 'ADMIN',
        expiresAt: null,
        reason: '로그인 시도 반복',
        createdBy: 1,
        createdAt: now - 2 * DAY,
      },
      {
        id: 2,
        kind: 'ALLOW_EXCEPTION',
        range: '2001:db8:10::/48',
        scope: 'ADMIN',
        expiresAt: now + 10 * DAY,
        reason: '해외 출장 중 접속',
        createdBy: 1,
        createdAt: now - 5 * DAY,
      },
      {
        id: 1,
        kind: 'BLOCK',
        range: '198.51.100.0/28',
        scope: 'SITE',
        expiresAt: now - 3 * DAY,
        reason: '공격 대응 (임시)',
        createdBy: null,
        createdAt: now - 20 * DAY,
      },
    ],
    nextRuleId: 4,
    domesticOnly: true,
    krListAvailable: true,
    nextRecordId: 1,
  };
}

export function applyReviewPatch(state: ReviewState, patch: FakeReviewPatch): void {
  if (patch.reviewAlerts === 'none') state.alerts = 'none';
  if (patch.privacyTrainings !== undefined) state.trainedOn.clear();
  // 교육한 기록이 보관 기간이 지나 모두 파기된, 계정을 만든 지 오래된 사이트
  state.trainingsPurged = patch.privacyTrainings === 'purged';
  if (patch.auditLogs === 'empty') state.audit = [];
  if (patch.sealMismatch !== undefined) {
    state.sealMismatch = patch.sealMismatch;
    // 매일 검증의 실행 기록도 그 봉인을 "기록이 변경됨"으로 남겼다
    for (const row of state.audit) {
      if (row.action === 'audit.seal.verify' && row.targetId === null) {
        row.detail = sealRunDetail(patch.sealMismatch);
      }
    }
  }
  if (patch.krListUnavailable !== undefined) state.krListAvailable = !patch.krListUnavailable;
  if (patch.reviewRetentionYears !== undefined) {
    state.reviewRetentionYears = patch.reviewRetentionYears;
  }
  if (patch.accessRules === 'empty') state.rules = [];
  if (patch.touchReviewSchedule === true) state.schedule.version += 1;
  if (patch.internalPlanMissing !== undefined) state.planMissing = patch.internalPlanMissing;
  if (patch.accessReviewed === true) {
    state.accessReviews.unshift({
      id: 0,
      reviewedAt: at(Date.now()),
      periodTo: at(monthStart(Date.now())),
    });
  }
  if (patch.holidayCheckDue === true) {
    state.holidayCheck = {
      year: Number(dateOf(Date.now()).slice(0, 4)) + 1,
      checkedAt: null,
      checkedByName: null,
    };
  }
  if (patch.imageDescriptionsRequested === true) state.imageRequests = [...IMAGE_REQUESTS];
  if (patch.explanationRequested === true) {
    // 1번 관리자가 2시간 전에 한 일에 최고관리자 "박점검"이 소명을 요청했다
    const row = state.audit.find((item) => item.actorId === 1 && item.action !== 'auth.login');
    if (row !== undefined) {
      state.checks.push({
        id: state.nextRecordId,
        recordedAt: at(Date.now() - HOUR),
        auditLogId: row.id,
        kind: 'REQUEST',
        verdict: null,
        note: '근무 시간 외에 한 일입니다. 어떤 업무였는지 적어 주세요.',
        followUps: [],
        followUpOther: null,
        requestId: null,
        subjectAdminId: 1,
        subjectAdminName: row.actorName,
        recordedById: 9,
        recordedByName: '박점검',
        recordedByRole: '최고관리자',
        answeredAt: null,
      });
      state.nextRecordId += 1;
    }
  }
}

/** 한국 시간으로 9시 전이나 18시 뒤, 또는 주말인지 */
const offHoursKst = (value: number) => {
  const kst = new Date(value + 9 * HOUR);
  const hour = kst.getUTCHours();
  const weekday = kst.getUTCDay();
  return hour < 9 || hour >= 18 || weekday === 0 || weekday === 6;
};

const superAdminOnly = (host: ReviewHost) => {
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
};
const textOf = (body: Record<string, unknown>, field: string) => {
  const value = body[field];
  return typeof value === 'string' ? value.trim() : '';
};
const stamp = (host: ReviewHost): ReviewerStamp => ({
  reviewedAt: at(Date.now()),
  reviewerId: host.me.id,
  reviewerName: host.me.displayName,
  reviewerRole: host.me.roleName,
});

/* ---------- 근무 시간 외 판정의 휴일 ---------- */

/** KASL이 규칙으로 넣는 법정 공휴일의 견본: 올해와 내년의 양력 공휴일 몇 개(음력·대체공휴일은 흉내 내지 않는다) */
const FAKE_PUBLIC_HOLIDAYS = [
  ['01-01', '1월 1일'],
  ['03-01', '삼일절'],
  ['05-05', '어린이날'],
  ['06-06', '현충일'],
  ['08-15', '광복절'],
  ['10-03', '개천절'],
  ['10-09', '한글날'],
  ['12-25', '기독탄신일'],
] as const;

function kaslHolidays(): FakeHoliday[] {
  const year = Number(dateOf(Date.now()).slice(0, 4));
  const rows: FakeHoliday[] = [];
  for (const each of [year, year + 1]) {
    for (const [monthDay, name] of FAKE_PUBLIC_HOLIDAYS) {
      rows.push({
        id: 9000 + rows.length,
        date: `${each}-${monthDay}`,
        name,
        kind: 'PUBLIC',
        source: 'KASL',
        createdAt: at(Date.UTC(year, 0, 1)),
        createdByName: null,
      });
    }
  }
  return rows;
}

function routeHolidays(
  state: ReviewState,
  host: ReviewHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, body } = request;
  superAdminOnly(host);
  const today = dateOf(Date.now());
  // 지난 휴일은 추가한 날(한국 날짜)에만 삭제할 수 있다
  const settled = (holiday: FakeHoliday) =>
    holiday.date < today && dateOf(Date.parse(holiday.createdAt)) < today;
  const view = (holiday: FakeHoliday) => ({
    ...holiday,
    removable: holiday.source === 'ADMIN' && !settled(holiday),
  });
  const list = () => ({
    holidayOffHours: true,
    today,
    rulesLastYear: 2050,
    holidays: [...state.holidays].sort((a, b) => a.date.localeCompare(b.date)).map(view),
    yearCheck: state.holidayCheck,
  });
  if (path === '/api/admin/reviews/holidays' && method === 'GET') {
    return { status: 200, body: list() };
  }
  if (path === '/api/admin/reviews/holidays' && method === 'POST') {
    host.requireReauth();
    const date = textOf(body, 'date');
    const name = textOf(body, 'name');
    const kind = textOf(body, 'kind');
    if (name === '') throw fieldError('name', '내용을 입력해야 합니다.');
    if (kind !== 'ORGANIZATION' && kind !== 'TEMPORARY' && kind !== 'ELECTION') {
      throw fieldError('kind', '자체 휴무일, 임시공휴일, 선거일 가운데 하나를 선택해 주세요.');
    }
    const existing = state.holidays.find((holiday) => holiday.date === date);
    if (existing !== undefined) {
      throw fieldError(
        'date',
        existing.source === 'KASL'
          ? '이미 법정 공휴일로 들어 있는 날입니다.'
          : '이미 휴일로 추가한 날입니다.',
      );
    }
    const holiday: FakeHoliday = {
      id: state.nextRecordId,
      date,
      name,
      kind,
      source: 'ADMIN',
      createdAt: at(Date.now()),
      createdByName: host.me.displayName,
    };
    state.nextRecordId += 1;
    state.holidays.push(holiday);
    return { status: 201, body: view(holiday) };
  }
  if (path === '/api/admin/reviews/holidays/checks' && method === 'POST') {
    if (state.holidayCheck !== null && state.holidayCheck.checkedAt === null) {
      state.holidayCheck = {
        ...state.holidayCheck,
        checkedAt: at(Date.now()),
        checkedByName: host.me.displayName,
      };
    }
    return { status: 200, body: list() };
  }
  const match = /^\/api\/admin\/reviews\/holidays\/(\d+)$/.exec(path);
  if (match !== null && method === 'DELETE') {
    host.requireReauth();
    const id = Number(match[1]);
    const index = state.holidays.findIndex((holiday) => holiday.id === id);
    const holiday = state.holidays[index];
    if (holiday === undefined) throw notFound();
    if (holiday.source === 'KASL') {
      throw conflict(
        '법정 공휴일과 대체공휴일은 삭제할 수 없습니다. 법이 정한 휴일이라 근무 시간 외 판정에서 제외하지 않습니다. 이날 근무했다면 해당 기록의 확인 결과에 "정당한 업무"로 입력해 주세요.',
      );
    }
    if (settled(holiday)) {
      throw conflict(
        '오늘 이전의 휴일은 추가한 날에만 삭제할 수 있습니다. 지난 기록의 근무 시간 외 판정이 변경되지 않게 하기 위해서입니다.',
      );
    }
    state.holidays.splice(index, 1);
    return { status: 204, body: null };
  }
  return null;
}

/* ---------- 감사 로그 ---------- */

function routeAudit(state: ReviewState, host: ReviewHost, request: ContentRequest): Reply | null {
  const { method, path, url } = request;
  const base = '/api/admin/audit-logs';
  superAdminOnly(host);
  // 필터의 선택지: 지금 기록에 나온 작업 종류와 대상 종류, 이름순
  if (path === `${base}/filter-options` && method === 'GET') {
    const actions = new Map(state.audit.map((row) => [row.action, row.actionLabel]));
    const targetTypes = new Set(
      state.audit.flatMap((row) => (row.targetType === null ? [] : [row.targetType])),
    );
    const typeOptions = [...targetTypes]
      .map((code) => ({ code, label: typeName(code) }))
      .sort((a, b) => a.label.localeCompare(b.label, 'ko'));
    return {
      status: 200,
      body: {
        actions: [...actions]
          .map(([code, label]) => ({ code, label }))
          .sort((a, b) => a.label.localeCompare(b.label, 'ko')),
        targetTypes: typeOptions,
      },
    };
  }
  // 필터의 행위자·대상 고르기: 관리자는 기록에 나온 관리자, 대상은 콘텐츠 종류(공지)만 찾는다
  if (path === `${base}/admins` && method === 'GET') {
    const admins = new Map<number, string>();
    for (const row of state.audit) {
      if (row.actorType === 'ADMIN' && row.actorId !== null && row.actorName !== null) {
        admins.set(row.actorId, row.actorName);
      }
    }
    return {
      status: 200,
      body: [...admins]
        .sort(([left], [right]) => left - right)
        .map(([id, name]) => ({ id, username: `admin${String(id)}`, displayName: name })),
    };
  }
  if (path === `${base}/target-search-types` && method === 'GET') {
    const recorded = new Set(state.audit.map((row) => row.targetType));
    return { status: 200, body: AUDIT_SEARCHABLE_TYPES.filter((type) => recorded.has(type)) };
  }
  const targetMatch = /^\/api\/admin\/audit-logs\/targets\/([a-z0-9-]+)(?:\/(\d+))?$/.exec(path);
  if (targetMatch !== null && method === 'GET') {
    const type = targetMatch[1] ?? '';
    if (!AUDIT_SEARCHABLE_TYPES.includes(type)) throw notFound();
    const targets = new Map<string, string>();
    for (const row of state.audit) {
      if (row.targetType === type && row.targetId !== null) {
        targets.set(row.targetId, row.targetLabel ?? '');
      }
    }
    const candidates = [...targets]
      .map(([id, label]) => ({
        type,
        id: Number(id),
        label,
        author: null,
        date: null,
        status: null,
        detail: null,
      }))
      .sort((left, right) => right.id - left.id);
    const single = targetMatch[2];
    if (single !== undefined) {
      const found = candidates.find((candidate) => String(candidate.id) === single);
      if (found === undefined) throw notFound();
      return { status: 200, body: found };
    }
    const q = (url.searchParams.get('q') ?? '').trim();
    return {
      status: 200,
      body: paged(
        candidates.filter((candidate) => candidate.label.includes(q) || String(candidate.id) === q),
        url,
      ),
    };
  }
  if (path === base && method === 'GET') {
    const query = url.searchParams;
    const instant = (name: string) => {
      const raw = query.get(name);
      return raw === null ? null : Date.parse(raw);
    };
    const from = instant('from');
    const to = instant('to');
    const equal = (name: string, value: string | null) => {
      const wanted = query.get(name);
      return wanted === null || wanted === value;
    };
    const actions = query.getAll('action');
    const q = (query.get('q') ?? '').trim().toLowerCase();
    const has = (name: string, value: string | null) => {
      const wanted = (query.get(name) ?? '').trim().toLowerCase();
      return wanted === '' || (value ?? '').toLowerCase().includes(wanted);
    };
    const found = state.audit.filter(
      (row) =>
        (from === null || row.occurredAt >= from) &&
        (to === null || row.occurredAt < to) &&
        equal('actorType', row.actorType) &&
        equal('actorId', row.actorId === null ? null : String(row.actorId)) &&
        equal('channel', row.channel) &&
        (actions.length === 0 || actions.includes(row.action)) &&
        equal('targetType', row.targetType) &&
        equal('targetId', row.targetId) &&
        equal('ip', row.ip) &&
        (query.get('subjectRef') === null ||
          row.subjectRefs.includes(query.get('subjectRef') ?? '')) &&
        has('actor', auditItem(row).actorLabel) &&
        (has('target', row.targetLabel) || query.get('target') === row.targetId) &&
        (query.get('subject') === null || row.subjectRefs.includes(query.get('subject') ?? '')) &&
        (q === '' ||
          (row.actorName ?? '').toLowerCase().includes(q) ||
          (row.targetLabel ?? '').toLowerCase().includes(q)),
    );
    const checked = query.get('checked');
    const verdict = query.get('verdict');
    const filtered = found.filter((row) => {
      const summary = checkSummary(state.checks, row.id);
      return (
        (checked === null || (checked === 'true') === summary.results > 0) &&
        (verdict === null || summary.verdict === verdict) &&
        // 근무 시간 외: 한국 시간 9시 전이나 18시 뒤, 또는 주말(가짜 서버는 공휴일을 보지 않는다)
        (query.get('offHours') !== 'true' || offHoursKst(row.occurredAt))
      );
    });
    return {
      status: 200,
      body: paged(
        filtered.map((row) => auditItem(row, state.checks)),
        url,
      ),
    };
  }
  const checksMatch = /^\/api\/admin\/audit-logs\/(\d+)\/(checks|explanation-requests)$/.exec(path);
  if (checksMatch !== null) {
    const auditLogId = Number(checksMatch[1]);
    const row = state.audit.find((item) => item.id === auditLogId);
    if (row === undefined) throw notFound();
    const body = request.body;
    const stampOf = () => ({
      recordedAt: at(Date.now()),
      auditLogId,
      recordedById: host.me.id,
      recordedByName: host.me.displayName,
      recordedByRole: host.me.roleName,
      answeredAt: null,
    });
    const canRequest =
      row.actorType === 'ADMIN' && row.actorId !== null && row.actorId !== host.me.id;
    if (checksMatch[2] === 'checks' && method === 'GET') {
      return {
        status: 200,
        body: {
          auditLogId,
          entries: state.checks
            .filter((check) => check.auditLogId === auditLogId)
            .map((check) => ({
              ...check,
              answeredAt:
                state.checks.find((answer) => answer.requestId === check.id)?.recordedAt ?? null,
            })),
          explanationTarget: canRequest
            ? { adminId: row.actorId, displayName: row.actorName ?? '' }
            : null,
          explanationUnavailable: canRequest
            ? null
            : row.actorType !== 'ADMIN'
              ? 'not-admin'
              : 'self',
        },
      };
    }
    if (checksMatch[2] === 'checks' && method === 'POST') {
      const note = textOf(body, 'note');
      if (note === '') throw fieldError('note', '내용을 입력해야 합니다.');
      const followUps = Array.isArray(body['followUps'])
        ? body['followUps'].filter((value): value is string => typeof value === 'string')
        : [];
      const verdict = textOf(body, 'verdict');
      if (followUps.length === 0 && verdict !== 'INVESTIGATING') {
        throw fieldError(
          'followUps',
          '후속 조치를 하나 이상 선택해 주세요. 아직 정하지 않았으면 판단을 "확인 중"으로 선택해 주세요.',
        );
      }
      const entry: FakeCheck = {
        id: state.nextRecordId,
        ...stampOf(),
        kind: 'RESULT',
        verdict,
        note,
        followUps,
        followUpOther: followUps.includes('OTHER') ? textOf(body, 'followUpOther') : null,
        requestId: null,
        subjectAdminId: null,
        subjectAdminName: null,
      };
      state.nextRecordId += 1;
      state.checks.push(entry);
      return { status: 201, body: entry };
    }
    if (checksMatch[2] === 'explanation-requests' && method === 'POST') {
      const note = textOf(body, 'note');
      if (note === '') throw fieldError('note', '내용을 입력해야 합니다.');
      if (!canRequest) throw fieldError('note', '내가 한 일에는 소명을 요청할 수 없습니다.');
      const entry: FakeCheck = {
        id: state.nextRecordId,
        ...stampOf(),
        kind: 'REQUEST',
        verdict: null,
        note,
        followUps: [],
        followUpOther: null,
        requestId: null,
        subjectAdminId: row.actorId,
        subjectAdminName: row.actorName,
      };
      state.nextRecordId += 1;
      state.checks.push(entry);
      return { status: 201, body: entry };
    }
  }
  if (path === `${base}/seals` && method === 'GET') {
    return {
      status: 200,
      body: {
        retention: 'P3Y',
        items: state.seals.map((seal) => {
          const check = state.sealChecks[seal.seq];
          return {
            ...seal,
            sealedAt: at(seal.sealedAt),
            purgedAt: null,
            lastResult: check?.result ?? null,
            lastCheckedAt: check === undefined ? null : at(check.at),
          };
        }),
      },
    };
  }
  const sealResult = (seq: number): 'OK' | 'MISMATCH' =>
    state.sealMismatch === seq ? 'MISMATCH' : 'OK';
  if (path === `${base}/seals/verify-all` && method === 'POST') {
    if (state.sealRun !== null) {
      throw new Problem(409, 'conflict', '위·변조 검증이 이미 진행 중입니다.');
    }
    state.sealRun = { done: 0, total: state.seals.length };
    return { status: 200, body: { running: true, ...state.sealRun } };
  }
  if (path === `${base}/seals/verify-all` && method === 'GET') {
    const run = state.sealRun;
    if (run === null) return { status: 200, body: { running: false, done: null, total: null } };
    // 오래된 봉인부터 하나씩 검증한 것으로 친다
    const ordered = [...state.seals].sort((a, b) => a.seq - b.seq);
    const next = ordered[run.done];
    if (next !== undefined) {
      state.sealChecks[next.seq] = { result: sealResult(next.seq), at: Date.now() };
      run.done += 1;
    }
    if (run.done >= run.total) {
      state.sealRun = null;
      return { status: 200, body: { running: false, done: null, total: null } };
    }
    return { status: 200, body: { running: true, done: run.done, total: run.total } };
  }
  const match = /^\/api\/admin\/audit-logs\/seals\/(\d+)\/verify$/.exec(path);
  if (match !== null && method === 'POST') {
    const seq = Number(match[1]);
    const known = state.seals.some((seal) => seal.seq === seq);
    if (known) state.sealChecks[seq] = { result: sealResult(seq), at: Date.now() };
    return {
      status: 200,
      body: {
        seq,
        result: !known ? 'NOT_FOUND' : sealResult(seq),
      },
    };
  }
  return null;
}

/* ---------- 대시보드 ---------- */

const DORMANT_IDS: Readonly<Record<number, 'DORMANT' | 'SETUP_EXPIRED'>> = {
  3: 'SETUP_EXPIRED',
  5: 'DORMANT',
};

function dormantItems(state: ReviewState, host: ReviewHost) {
  const now = Date.now();
  return host
    .accounts()
    .filter(
      (account) =>
        DORMANT_IDS[account.id] !== undefined &&
        account.status !== 'DISABLED' &&
        !state.dormantKept.includes(account.id),
    )
    .map((account) => ({
      id: account.id,
      username: account.username,
      displayName: account.displayName,
      roleName: account.roleName,
      superAdmin: account.superAdmin,
      status: account.status,
      kind: DORMANT_IDS[account.id],
      lastLoginAt: account.status === 'PENDING' ? null : at(now - 120 * DAY),
      since: at(now - 120 * DAY),
      version: account.version,
    }));
}

function blockedSchedules(state: ReviewState, request: ContentRequest) {
  if (state.alerts === 'none') return [];
  const menu = state.site === 'demo' ? 'example-post' : 'notice';
  if (!request.can(menu, 'VIEW')) return [];
  return [
    {
      type: menu,
      typeLabel: state.site === 'demo' ? '행사 안내' : '공지',
      menu,
      id: 7,
      title: '겨울 행사 안내',
      failedAt: at(Date.now() - 3 * HOUR),
      imageCount: 2,
    },
  ];
}

/** 호 여럿을 한 가지로 물었으면 조치 기록도 하나다: 확인할 것마다 앞의 호만 남긴다 */
const onePerCheck = (items: readonly FakePlanItem[]) =>
  items.filter((item) => items.find((other) => other.checkKey === item.checkKey) === item);

/** 미흡 항목의 조치 상태: 서버처럼 조치 기록·오늘·가장 최근 점검인지로 계산한다 */
function planFollowUp(item: FakePlanItem, latest: boolean, today: string) {
  if (item.status !== 'INSUFFICIENT' || item.actionDueOn === null) return null;
  const records = item.actions ?? [];
  let dueOn = item.actionDueOn;
  let lastDone: FakePlanAction | undefined;
  for (const record of records) {
    if (record.kind === 'DUE_CHANGED' && record.newDueOn !== null) dueOn = record.newDueOn;
    else if (record.kind !== 'DUE_CHANGED') lastDone = record;
  }
  const base = { dueOn, originalDueOn: item.actionDueOn, records };
  if (lastDone?.kind === 'DONE') {
    return {
      ...base,
      state: 'DONE',
      doneOn: lastDone.doneOn,
      overdueDays: null,
      canRecord: latest,
    };
  }
  if (!latest) {
    return { ...base, state: 'CARRIED', doneOn: null, overdueDays: null, canRecord: false };
  }
  if (dueOn < today) {
    const days = Math.round((Date.parse(today) - Date.parse(dueOn)) / DAY);
    return { ...base, state: 'OVERDUE', doneOn: null, overdueDays: days, canRecord: true };
  }
  return { ...base, state: 'IN_PROGRESS', doneOn: null, overdueDays: null, canRecord: true };
}

/** 날짜(`2026-11-27`)에 달이나 날을 더한다 */
function datePlus(date: string, months: number, days = 0): string {
  const at = new Date(`${date}T00:00:00Z`);
  at.setUTCMonth(at.getUTCMonth() + months);
  at.setUTCDate(at.getUTCDate() + days);
  return at.toISOString().slice(0, 10);
}

const TRAINING_STATES = [
  'FIRST_OVERDUE',
  'OVERDUE',
  'NO_RECORD',
  'FIRST_NEEDED',
  'FIRST_SOON',
  'SOON',
  'DONE',
] as const;

/** 관리자별 교육 현황. 서버처럼 급한 사람이 앞이고 교육 대상이 아닌 사람이 뒤다. 계정은 오늘 만든 것으로 본다 */
function trainingPeople(state: ReviewState, host: ReviewHost) {
  const today = dateOf(Date.now());
  const { interval, firstTraining } = state.trainingSchedule;
  const order = (each: { state: (typeof TRAINING_STATES)[number] | null }) =>
    each.state === null ? TRAINING_STATES.length : TRAINING_STATES.indexOf(each.state);
  return host
    .accounts()
    .filter((account) => account.status !== 'DISABLED')
    .map((account) => {
      const role = host.roles().find((each) => each.id === account.roleId);
      // 개인정보를 다루는 역할: 최고관리자와 행사 담당(신청자)
      const handlesPersonalData = role?.system === true || role?.name === '행사 담당';
      const last = state.trainedOn.get(account.id) ?? null;
      const dueOn =
        last !== null
          ? datePlus(last, interval === 'YEARLY' ? 12 : 6)
          : firstTraining === 'BEFORE_ACCESS' || state.trainingsPurged
            ? null
            : datePlus(today, 0, firstTraining === 'WITHIN_7_DAYS' ? 7 : 30);
      const current: (typeof TRAINING_STATES)[number] =
        last === null
          ? state.trainingsPurged
            ? 'NO_RECORD'
            : dueOn === null
              ? 'FIRST_NEEDED'
              : 'FIRST_SOON'
          : dueOn !== null && dueOn < today
            ? 'OVERDUE'
            : dueOn !== null && datePlus(dueOn, -1) <= today
              ? 'SOON'
              : 'DONE';
      return {
        accountId: account.id,
        displayName: account.displayName,
        username: account.username,
        roleName: account.roleName,
        handlesPersonalData,
        lastTrainedOn: last,
        dueOn: handlesPersonalData ? dueOn : null,
        state: handlesPersonalData ? current : null,
      };
    })
    .sort((a, b) => order(a) - order(b));
}

function alerts(state: ReviewState, host: ReviewHost, request: ContentRequest) {
  if (state.alerts === 'none') return [];
  const now = Date.now();
  const list: Record<string, unknown>[] = [];
  // 끝난 달의 접속기록을 다음 달에 점검한다. 기한은 이번 달 말일이다
  const reviewedUntil = Math.max(
    monthStart(now, 1),
    ...state.accessReviews.map((record) => Date.parse(String(record['periodTo']))),
  );
  if (reviewedUntil < monthStart(now)) {
    const [year, month] = dateOf(monthStart(now, 1)).split('-').map(Number);
    list.push({
      kind: 'access-review-due',
      label: '접속기록 점검',
      reason: 'month-unreviewed',
      message: `${year}년 ${month}월의 접속기록(관리자가 로그인하고 개인정보를 다룬 기록)을 점검해 주세요.`,
      count: null,
      dueOn: dateOf(monthStart(now, -1) - DAY),
      link: 'access-review',
    });
  }
  if (state.holidayCheck !== null && state.holidayCheck.checkedAt === null) {
    list.push({
      kind: 'holidays-check-due',
      label: '공휴일 확인',
      reason: 'next-year',
      message: `${state.holidayCheck.year}년 공휴일을 확인해 주세요. 법정 공휴일과 대체공휴일은 자동으로 추가되지만, 선거일과 정부가 정하는 임시공휴일은 자동으로 추가할 수 없습니다. 휴일 화면에서 선거일·임시공휴일·자체 휴무일을 추가한 뒤 [확인함]을 눌러 주세요.`,
      count: null,
      dueOn: null,
      link: 'holidays',
    });
  }
  if (state.accountReviews.length === 0) {
    list.push({
      kind: 'account-review-due',
      label: '정기 권한 점검',
      reason: 'date-passed',
      message: '정기 권한 점검일이 됐습니다. 모든 계정의 권한을 점검해 주세요.',
      count: null,
      dueOn: dateOf(now - 20 * DAY),
      link: 'account-review',
    });
  }
  const dormant = dormantItems(state, host).length;
  if (dormant > 0) {
    list.push({
      kind: 'dormant-accounts',
      label: '장기 미사용 계정',
      reason: 'found',
      message: `오래 사용하지 않았거나 설정을 마치지 않은 계정이 ${dormant}개 있습니다. 정지하거나 유지하는 사유를 입력해 주세요.`,
      count: dormant,
      dueOn: null,
      link: 'dormant-accounts',
    });
  }
  // 이행 점검에서 조치하기로 한 것의 기한: 기한 지남, 14일 안
  const latest = state.planReviews[0];
  const today = dateOf(now);
  const soonLimit = dateOf(now + 14 * DAY);
  const due = { overdue: [] as string[], soon: [] as string[] };
  for (const item of onePerCheck((latest?.['items'] ?? []) as FakePlanItem[])) {
    const followUp = planFollowUp(item, true, today);
    if (followUp?.state === 'OVERDUE') due.overdue.push(followUp.dueOn);
    if (followUp?.state === 'IN_PROGRESS' && followUp.dueOn <= soonLimit) {
      due.soon.push(followUp.dueOn);
    }
  }
  const actionMessage = {
    overdue: (count: number) =>
      `이행 점검에서 조치하기로 한 것 가운데 ${count}개의 기한이 지났습니다. 이행 점검 화면에서 조치한 것은 조치 완료를 기록하고, 더 걸리면 사유를 입력하고 기한을 변경해 주세요.`,
    soon: (count: number) =>
      `이행 점검에서 조치하기로 한 것 가운데 ${count}개의 기한이 다가옵니다. 조치를 마치면 이행 점검 화면에서 조치 완료를 기록해 주세요.`,
  };
  for (const reason of ['overdue', 'soon'] as const) {
    const dates = due[reason].sort();
    if (dates.length > 0) {
      list.push({
        kind: 'plan-review-action-due',
        label: '이행 점검에서 조치하기로 한 것',
        reason,
        message: actionMessage[reason](dates.length),
        count: dates.length,
        dueOn: dates[0],
        link: 'plan-review',
      });
    }
  }
  const people = trainingPeople(state, host);
  const forgotten = people.filter((each) => each.state === 'NO_RECORD');
  if (forgotten.length > 0) {
    list.push({
      kind: 'privacy-training-due',
      label: '개인정보취급자 교육',
      reason: 'no-record',
      message: `개인정보를 다루는 관리자 ${forgotten.length}명(${forgotten.map((each) => each.displayName).join(', ')})의 보관 중인 교육 기록이 없습니다. 교육을 받은 적이 없거나, 교육받은 기록이 보관 기간이 지나 파기된 것입니다. 이 관리자가 교육을 받게 하고, 교육이 끝나면 정기 점검 > 개인정보취급자 교육 화면에 교육받은 관리자로 기록해 주세요.`,
      count: forgotten.length,
      dueOn: null,
      link: 'privacy-training',
    });
  }
  const untrained = people.filter((each) => each.state === 'FIRST_NEEDED');
  // 기록이 하나도 없는 동안은 서버처럼 할 일이 아니라 사이트 공개 준비의 단계가 안내한다
  if (untrained.length > 0 && state.trainedOn.size > 0) {
    list.push({
      kind: 'privacy-training-due',
      label: '개인정보취급자 교육',
      reason: 'first-needed',
      message: `개인정보를 다루는 관리자 ${untrained.length}명(${untrained.map((each) => each.displayName).join(', ')})의 교육 기록이 없습니다. 이 관리자가 개인정보를 다루기 전에 교육을 받게 하고, 교육이 끝나면 정기 점검 > 개인정보취급자 교육 화면에 교육받은 관리자로 기록해 주세요.`,
      count: untrained.length,
      dueOn: null,
      link: 'privacy-training',
    });
  }
  // 이미지 설명 요청: 콘텐츠 종류마다 하나
  for (const name of new Set(state.imageRequests.map((post) => post.typeName))) {
    const count = state.imageRequests.filter((post) => post.typeName === name).length;
    list.push({
      kind: 'image-description-requested',
      label: '설명을 기다리는 이미지',
      reason: 'found',
      message: `${name}에 설명을 기다리는 이미지가 있는 글이 ${count}건 있습니다. 이미지 설명을 입력해 주세요.`,
      count,
      dueOn: null,
      link: 'image-descriptions',
    });
  }
  // 처리방침·내부 관리계획, AI 크롤러의 알림은 그 영역이 내놓는다 (`fake-site.ts`)
  list.push(...(host.extraAlerts?.() ?? []));
  const blocked = blockedSchedules(state, request).length;
  if (blocked > 0) {
    list.push({
      kind: 'scheduled-publish-blocked',
      label: '예약 공개 실패',
      reason: 'found',
      message: `예약 시각이 됐지만 공개하지 못한 글이 ${blocked}개 있습니다. 이미지 설명을 채운 뒤 다시 공개해 주세요.`,
      count: blocked,
      dueOn: null,
      link: 'blocked-schedules',
    });
  }
  return list;
}

/* ---------- 정기 점검 ---------- */

const ANOMALY_KINDS = [
  'OFF_HOURS_LOGIN',
  'OFF_HOURS_PERSONAL_DATA',
  'REPEATED_FAILURE',
  'BULK_VIEW',
  'NEW_IP',
  'FOREIGN_IP',
  'PERSONAL_DATA_EXPORT',
  'PASSKEY_ANOMALY',
] as const;

function anomalyCounts() {
  const counts: Record<string, number> = {
    OFF_HOURS_LOGIN: 2,
    OFF_HOURS_PERSONAL_DATA: 1,
    REPEATED_FAILURE: 1,
    NEW_IP: 1,
    FOREIGN_IP: 1,
  };
  return ANOMALY_KINDS.map((kind) => ({ kind, count: counts[kind] ?? 0 }));
}

function accessSummary(state: ReviewState, url: URL) {
  const now = Date.now();
  const previous = state.accessReviews[0];
  const previousAt = previous === undefined ? null : Date.parse(previous.reviewedAt);
  const fromRaw = url.searchParams.get('from');
  const toRaw = url.searchParams.get('to');
  // 기본 기간: 앞서 점검한 기간의 끝(없으면 지난달 1일)부터 이번 달 1일까지. 이미 거기까지 점검했으면 지금까지
  const reviewedUntil =
    previous === undefined ? monthStart(now, 1) : Date.parse(String(previous['periodTo']));
  const from = fromRaw === null ? reviewedUntil : Date.parse(fromRaw);
  const to = toRaw === null ? (from < monthStart(now) ? monthStart(now) : now) : Date.parse(toRaw);
  checkPeriod(from, to, now);
  const reviewed = previousAt !== null && fromRaw === null;
  const foreign = {
    ip: '2001:db8:77::5',
    domestic: false,
    logins: 0,
    failures: 6,
    accounts: 0,
    lastSeenAt: at(now - 5 * HOUR),
  };
  return {
    from: at(from),
    to: at(to),
    previousReviewedAt: previousAt === null ? null : at(previousAt),
    anomalies: reviewed ? ANOMALY_KINDS.map((kind) => ({ kind, count: 0 })) : anomalyCounts(),
    thresholds: {
      workHours: workHoursStatus(state.workHours, from, to),
      repeatedFailureCount: 5,
      bulkViewSubjects: 300,
    },
    // 가짜 서버의 사이트는 지난달에 시작했다: 지난달을 점검하지 않았으면 그 한 달이 남는다
    unreviewedMonths:
      reviewedUntil < monthStart(now) ? [dateOf(monthStart(now, 1)).slice(0, 7)] : [],
    foreignIpChecked: state.krListAvailable,
    offHoursPersonalData: reviewed
      ? []
      : [
          {
            auditLogId: 497,
            occurredAt: at(now - 9 * HOUR),
            adminId: 2,
            adminName: '이글쓴',
            action: 'personal-data.view',
            menu: 'members',
            subjects: 1,
            ip: '198.51.100.24',
          },
        ],
    offHoursLogins: reviewed
      ? []
      : [
          { occurredAt: at(now - 9 * HOUR), adminId: 2, adminName: '이글쓴', ip: '198.51.100.24' },
          { occurredAt: at(now - 2 * DAY), adminId: 1, adminName: '김관리', ip: CURRENT_IP },
        ],
    repeatedFailures: reviewed
      ? []
      : [{ date: dateOf(now - 5 * HOUR), ip: '2001:db8:77::5', failures: 6 }],
    bulkViews: [],
    newIps: reviewed
      ? []
      : [
          {
            firstSeenAt: at(now - 9 * HOUR),
            adminId: 2,
            adminName: '이글쓴',
            ip: '198.51.100.24',
          },
        ],
    foreignIps: reviewed || !state.krListAvailable ? [] : [foreign],
    passkeyAnomalies: [],
    loginsByIp: [
      {
        ip: CURRENT_IP,
        domestic: true,
        logins: 14,
        failures: 1,
        accounts: 1,
        lastSeenAt: at(now - 2 * MINUTE),
      },
      {
        ip: '198.51.100.24',
        domestic: true,
        logins: 3,
        failures: 0,
        accounts: 1,
        lastSeenAt: at(now - 9 * HOUR),
      },
      foreign,
    ],
    blockedAccessCount: 1,
    blockedAccesses: [
      {
        occurredAt: at(now - DAY),
        ip: '198.51.100.77',
        adminArea: true,
        verdict: 'BLOCKED',
        ruleId: 3,
      },
    ],
    exports: [],
    actions: {
      ipBlocks: state.rules.filter((rule) => rule.kind === 'BLOCK' && rule.createdAt >= from)
        .length,
      roleChanges: 1,
      suspensions: 0,
    },
    listLimit: 200,
  };
}

function checkPeriod(from: number, to: number, now: number): void {
  if (Number.isNaN(from)) throw fieldError('from', '날짜와 시각을 확인해 주세요.');
  if (Number.isNaN(to)) throw fieldError('to', '날짜와 시각을 확인해 주세요.');
  if (to > now + MINUTE) throw fieldError('to', '기간의 끝은 현재 시각보다 뒤일 수 없습니다.');
  if (from >= to) throw fieldError('from', '기간의 시작이 끝보다 앞이어야 합니다.');
}

const MONTH_DAY = /^(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/;

function validDate(value: string): boolean {
  const match = MONTH_DAY.exec(value);
  if (match === null) return false;
  const date = new Date(Date.UTC(2001, Number(match[1]) - 1, Number(match[2])));
  return date.getUTCMonth() === Number(match[1]) - 1;
}

/** 빈 zip 파일(끝 표시만 있는 22바이트) */
const EMPTY_ZIP = Buffer.concat([Buffer.from([0x50, 0x4b, 0x05, 0x06]), Buffer.alloc(18)]);

function routeReviews(state: ReviewState, host: ReviewHost, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/reviews';
  const key = `${method} ${path}`;
  const now = Date.now();
  superAdminOnly(host);
  const nextId = () => {
    const id = state.nextRecordId;
    state.nextRecordId += 1;
    return id;
  };

  if (key === `GET ${base}/access/summary`) {
    return { status: 200, body: accessSummary(state, url) };
  }
  if (key === `GET ${base}/access`) {
    return {
      status: 200,
      body: paged(
        state.accessReviews.filter((row) => row.id !== 0),
        url,
      ),
    };
  }
  if (key === `POST ${base}/access`) {
    const opinion = textOf(body, 'opinion');
    if (opinion === '') throw fieldError('opinion', '내용을 입력해야 합니다.');
    if (opinion.length > 2000) throw fieldError('opinion', '2000자 이하로 입력해 주세요.');
    const summary = accessSummary(
      state,
      new URL(
        `http://fake.invalid/?${new URLSearchParams(
          Object.entries({ from: textOf(body, 'from'), to: textOf(body, 'to') }).filter(
            ([, value]) => value !== '',
          ),
        ).toString()}`,
      ),
    );
    const record = {
      id: nextId(),
      ...stamp(host),
      periodFrom: summary.from,
      periodTo: summary.to,
      opinion,
      serverAccessChecked: body['serverAccessChecked'] === true,
      // 화면이 보낸 건수는 받지 않고 서버가 다시 센다
      anomalies: summary.anomalies,
      actions: summary.actions,
    };
    state.accessReviews.unshift(record);
    return { status: 201, body: record };
  }

  if (key === `GET ${base}/accounts/schedule`) {
    return { status: 200, body: scheduleView(state) };
  }
  if (key === `PUT ${base}/accounts/schedule`) {
    host.requireReauth();
    const raw = body['dates'];
    const dates = (Array.isArray(raw) ? raw : []).map(String);
    if (dates.some((value) => !validDate(value))) {
      throw fieldError(
        'dates',
        '점검 날짜는 월-일(예: 03-01)로 입력합니다. 해마다 반복하는 날짜이므로 윤년에만 있는 2월 29일은 지정할 수 없습니다.',
      );
    }
    const sent = body['version'];
    if (sent !== undefined && sent !== null && Number(sent) !== state.schedule.version) {
      throw conflict('다른 곳에서 먼저 수정했습니다.');
    }
    state.schedule = {
      dates: dates.length === 0 ? [...DEFAULT_DATES] : [...new Set(dates)].sort(),
      customized: dates.length > 0,
      version: state.schedule.version + 1,
    };
    return { status: 200, body: scheduleView(state) };
  }
  if (key === `GET ${base}/accounts/current`) {
    host.requireReauth();
    const last = state.accountReviews[0];
    return {
      status: 200,
      body: {
        lastReviewedAt: last === undefined ? null : last['reviewedAt'],
        due: last === undefined,
        dueReason: last === undefined ? 'DATE_PASSED' : null,
        dueOn: last === undefined ? dateOf(now - 20 * DAY) : null,
        accounts: host.accounts().map((account) => ({
          id: account.id,
          username: account.username,
          displayName: account.displayName,
          roleId: account.roleId,
          roleName: account.roleName,
          superAdmin: account.superAdmin,
          status: account.status,
          lastLoginAt: account.lastLoginAt,
          createdAt: at(now - (200 + account.id) * DAY),
          expiresOn: account.expiresOn,
          passkeyCount: account.passkeyCount,
        })),
      },
    };
  }
  if (key === `GET ${base}/accounts`) {
    host.requireReauth();
    return { status: 200, body: paged(state.accountReviews, url) };
  }
  if (key === `POST ${base}/accounts`) {
    host.requireReauth();
    return { status: 201, body: saveAccountReview(state, host, body, nextId) };
  }

  if (key === `GET ${base}/dormant-accounts`) {
    host.requireReauth();
    return {
      status: 200,
      body: { dormantDays: 90, autoSuspend: false, items: dormantItems(state, host) },
    };
  }
  const keep = /^\/api\/admin\/reviews\/dormant-accounts\/(\d+)\/keep$/.exec(path);
  if (keep !== null && method === 'POST') {
    host.requireReauth();
    const reason = textOf(body, 'reason');
    if (reason === '') throw fieldError('reason', '사유를 입력해야 합니다.');
    const account = dormantItems(state, host).find((item) => item.id === Number(keep[1]));
    if (account === undefined) {
      throw conflict('지금은 장기 미사용 안내 대상이 아닌 계정입니다.');
    }
    state.dormantKept.push(account.id);
    return {
      status: 201,
      body: {
        id: nextId(),
        accountId: account.id,
        displayName: account.displayName,
        roleName: account.roleName,
        reason,
        decidedAt: at(now),
        nextNoticeAt: at(now + 90 * DAY),
        decidedByName: host.me.displayName,
        decidedByRole: host.me.roleName,
      },
    };
  }

  // 이행 점검: 다섯 묶음의 답을 18개 호의 줄로 펼쳐 남긴다. 기록에는 항목(`items`)을 함께 두고 목록에서는 뺀다
  // 미흡 항목의 조치 상태는 서버처럼 조치 기록·오늘·가장 최근 점검인지로 계산한다
  const today = dateOf(now);
  const followUp = (item: FakePlanItem, latest: boolean) => planFollowUp(item, latest, today);
  const isLatest = (record: Record<string, unknown>) => state.planReviews[0] === record;
  const reviewRow = (record: Record<string, unknown>) => {
    const { items, ...row } = record;
    const counts = { done: 0, inProgress: 0, overdue: 0, carried: 0 };
    for (const item of onePerCheck((items ?? []) as FakePlanItem[])) {
      const state = followUp(item, isLatest(record))?.state;
      if (state === 'DONE') counts.done += 1;
      if (state === 'IN_PROGRESS') counts.inProgress += 1;
      if (state === 'OVERDUE') counts.overdue += 1;
      if (state === 'CARRIED') counts.carried += 1;
    }
    return { ...row, followUpCounts: counts };
  };
  const planActionMatch = /^\/api\/admin\/reviews\/plan\/items\/(\d+)\/actions$/.exec(path);
  if (planActionMatch !== null && method === 'POST') {
    const itemId = Number(planActionMatch[1]);
    const record = state.planReviews.find((review) =>
      (review['items'] as FakePlanItem[]).some((item) => item.id === itemId),
    );
    const item = (record?.['items'] as FakePlanItem[] | undefined)?.find(
      (candidate) => candidate.id === itemId,
    );
    if (record === undefined || item === undefined) throw notFound();
    if (item.status !== 'INSUFFICIENT') {
      throw new Problem(409, 'conflict', '미흡 항목에만 조치를 기록할 수 있습니다.');
    }
    if (!isLatest(record)) {
      throw new Problem(
        409,
        'conflict',
        '다음 점검에서 다시 판단한 항목입니다. 그 점검의 항목에 기록해 주세요.',
      );
    }
    const kind = textOf(body, 'kind') as FakePlanAction['kind'];
    const current = followUp(item, true);
    const done = current?.state === 'DONE';
    if (kind === 'REOPENED' && !done) {
      throw new Problem(409, 'conflict', '조치 완료로 기록하지 않은 항목입니다.');
    }
    if (kind !== 'REOPENED' && done) {
      throw new Problem(
        409,
        'conflict',
        '이미 조치 완료로 기록한 항목입니다. 바꾸려면 먼저 완료 취소를 기록해 주세요.',
      );
    }
    const errors: { field: string; message: string }[] = [];
    const note = textOf(body, 'note').trim();
    if (note === '') errors.push({ field: 'note', message: '사유를 입력해야 합니다.' });
    const newDueOn = kind === 'DUE_CHANGED' ? textOf(body, 'newDueOn') || null : null;
    if (kind === 'DUE_CHANGED' && newDueOn === null) {
      errors.push({ field: 'newDueOn', message: '조치 기한을 입력해 주세요.' });
    }
    if (errors.length > 0) {
      throw new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', { errors });
    }
    const who = stamp(host);
    const actions = [
      ...(item.actions ?? []),
      {
        id: nextId(),
        kind,
        recordedAt: at(now),
        recordedByName: who.reviewerName,
        recordedByRole: who.reviewerRole,
        doneOn: kind === 'DONE' ? textOf(body, 'doneOn') || today : null,
        doneBy: kind === 'DONE' ? textOf(body, 'doneBy') || null : null,
        note,
        evidence: kind === 'DONE' ? textOf(body, 'evidence') || null : null,
        newDueOn,
      },
    ];
    // 같은 확인할 것이 맡은 호에는 같은 조치 기록이 남는다
    for (const other of record['items'] as FakePlanItem[]) {
      if (other.checkKey === item.checkKey) other.actions = actions;
    }
    return { status: 201, body: followUp(item, true) };
  }
  if (key === `GET ${base}/plan`) {
    return { status: 200, body: paged(state.planReviews.map(reviewRow), url) };
  }
  const planDetail = /^\/api\/admin\/reviews\/plan\/(\d+)$/.exec(path);
  if (planDetail !== null && method === 'GET') {
    const index = state.planReviews.findIndex((record) => record['id'] === Number(planDetail[1]));
    const record = state.planReviews[index];
    if (record === undefined) throw notFound();
    const previous = state.planReviews[index + 1];
    const before = (previous?.['items'] ?? []) as FakePlanItem[];
    return {
      status: 200,
      body: {
        review: reviewRow(record),
        items: (record['items'] as FakePlanItem[]).map(({ actions: _actions, ...item }) => ({
          ...item,
          previousStatus: before.find((old) => old.key === item.key)?.status ?? null,
          followUp: followUp({ ...item, actions: _actions ?? [] }, isLatest(record)),
        })),
        previousReviewedOn: previous?.['reviewedOn'] ?? null,
      },
    };
  }
  if (key === `GET ${base}/plan/form`) {
    const latest = state.planReviews[0];
    const last = lastChecks(state, today);
    const omission = host.internalPlanOmission?.() ?? null;
    const ready = omission === null && !state.planMissing;
    const form: Core['PlanReviewForm'] = {
      state: omission !== null ? 'OMITTED' : ready ? 'READY' : 'NO_PLAN',
      omission:
        omission === null
          ? null
          : {
              recordedOn: dateOf(Date.parse(omission.recordedAt)),
              recordedByName: omission.recordedByName,
            },
      checklist: ready
        ? {
            revision: PLAN_REVISION,
            planVersion: 2,
            checkedText: PLAN_CHECKED_TEXT,
            groups: planGroups((checkKey) => last.find((item) => item.key === checkKey) ?? null),
            accounts: host
              .accounts()
              .filter((account) => account.status !== 'DISABLED')
              .map((account) => ({
                name: account.displayName,
                roleName: account.roleName,
                personalData: account.superAdmin,
                lastLoginAt: account.lastLoginAt,
                createdAt: at(now - 300 * DAY + account.id * MINUTE),
              })),
          }
        : null,
      lastReview:
        latest === undefined
          ? null
          : {
              id: Number(latest['id']),
              reviewedOn: String(latest['reviewedOn']),
              checklistRevision: PLAN_REVISION,
            },
      followUps: last,
      actionDueLimitYears: 1,
    };
    return { status: 200, body: form };
  }
  if (key === `POST ${base}/plan`) {
    if (state.planMissing || (host.internalPlanOmission?.() ?? null) !== null) {
      throw new Problem(
        409,
        'conflict',
        '시행 중인 내부 관리계획이 없어 이행 점검을 저장할 수 없습니다.',
      );
    }
    const reviewedOn = textOf(body, 'reviewedOn') || dateOf(now);
    if (reviewedOn > dateOf(now)) {
      throw fieldError('reviewedOn', '오늘보다 뒤의 날짜는 선택할 수 없습니다.');
    }
    const answers = (
      Array.isArray(body['groups']) ? body['groups'] : []
    ) as Core['PlanGroupRequest'][];
    const last = lastChecks(state, today);
    const errors: { field: string; message: string }[] = [];
    const items: FakePlanItem[] = [];
    for (const group of planGroups()) {
      const answer = answers.find((item) => item.key === group.key);
      const chosen = answer?.answer ?? null;
      if (chosen === null) {
        errors.push({
          field: `groups.${group.key}.answer`,
          message: '"모두 그렇습니다"와 "그렇지 않은 것이 있습니다" 가운데 하나를 선택해 주세요.',
        });
        continue;
      }
      const checks = answer?.checks ?? [];
      if (chosen === 'SOME_NOT' && !checks.some((item) => item.notTrue)) {
        errors.push({
          field: `groups.${group.key}.checks`,
          message: '그렇지 않은 것을 하나 이상 선택해 주세요.',
        });
        continue;
      }
      for (const check of group.checks) {
        const sent = checks.find((item) => item.key === check.key);
        const notTrue = chosen === 'SOME_NOT' && sent?.notTrue === true;
        const memo = sent?.memo?.trim() ?? '';
        const open = last.find((item) => item.key === check.key)?.followUp.state;
        if (notTrue && memo === '') {
          errors.push({
            field: `checks.${check.key}.memo`,
            message: '무엇이 다른지 입력해 주세요.',
          });
        }
        if (!notTrue && memo === '' && (open === 'IN_PROGRESS' || open === 'OVERDUE')) {
          errors.push({
            field: `checks.${check.key}.memo`,
            message: '어떻게 조치했는지 입력해 주세요.',
          });
        }
        if (notTrue && (sent.action ?? '') === '') {
          errors.push({
            field: `checks.${check.key}.action`,
            message: '어떻게 조치할지 입력해 주세요.',
          });
        }
        if (notTrue && (sent.actionDueOn ?? '') === '') {
          errors.push({
            field: `checks.${check.key}.actionDueOn`,
            message: '언제까지 조치할지 선택해 주세요.',
          });
        }
        for (const number of check.numbers) {
          const [itemKey, title] = PLAN_ITEMS[number - 1] ?? ['others', check.title];
          items.push({
            id: nextId(),
            key: itemKey,
            number,
            title,
            basis: `개인정보의 안전성 확보조치 기준 제4조 제1항 제${String(number)}호`,
            status: notTrue ? 'INSUFFICIENT' : 'COMPLIANT',
            memo: memo === '' ? null : memo,
            action: notTrue ? (sent.action ?? null) : null,
            actionDueOn: notTrue ? (sent.actionDueOn ?? null) : null,
            checkKey: check.key,
            checkText: check.text,
          });
        }
      }
    }
    if (errors.length > 0) {
      throw new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', { errors });
    }
    items.sort((a, b) => a.number - b.number);
    const count = (status: FakePlanItem['status']) =>
      items.filter((item) => item.status === status).length;
    const record = {
      id: nextId(),
      ...stamp(host),
      reviewedOn,
      planVersion: 2,
      checklistRevision: PLAN_REVISION,
      summary: textOf(body, 'summary') || null,
      counts: {
        compliant: count('COMPLIANT'),
        insufficient: count('INSUFFICIENT'),
        notApplicable: count('NOT_APPLICABLE'),
      },
      items,
    };
    state.planReviews.unshift(record);
    return { status: 201, body: reviewRow(record) };
  }

  if (key === `GET ${base}/training`) {
    const people = trainingPeople(state, host);
    return {
      status: 200,
      body: {
        schedule: state.trainingSchedule,
        duty: people.length > 1 ? 'REQUIRED' : 'DEPENDS',
        people,
      },
    };
  }
  if (key === `PUT ${base}/training/schedule`) {
    const methods = Array.isArray(body['methods']) ? body['methods'].map(String) : [];
    if (methods.length === 0) throw fieldError('methods', '교육 방법을 하나 이상 선택해 주세요.');
    state.trainingSchedule = {
      interval: textOf(body, 'interval'),
      firstTraining: textOf(body, 'firstTraining'),
      methods,
    };
    return { status: 200, body: state.trainingSchedule };
  }
  if (key === `GET ${base}/training/records`) {
    return { status: 200, body: paged(state.privacyTrainings, url) };
  }
  if (key === `POST ${base}/training/records`) {
    const ids = Array.isArray(body['accountIds']) ? body['accountIds'].map(Number) : [];
    const otherAudience = textOf(body, 'otherAudience');
    if (ids.length === 0 && otherAudience === '') {
      throw fieldError(
        'accountIds',
        '교육받은 관리자를 선택하거나, 관리자 계정이 없는 대상을 입력해 주세요.',
      );
    }
    const summary = textOf(body, 'summary');
    if (summary === '') throw fieldError('summary', '내용을 입력해야 합니다.');
    const trainedOn = textOf(body, 'trainedOn') || dateOf(now);
    if (trainedOn > dateOf(now)) {
      throw fieldError('trainedOn', '오늘보다 뒤의 날짜는 선택할 수 없습니다.');
    }
    for (const id of ids) {
      if ((state.trainedOn.get(id) ?? '') < trainedOn) state.trainedOn.set(id, trainedOn);
    }
    const record = {
      id: nextId(),
      recordedAt: at(now),
      trainedOn,
      attendees: host
        .accounts()
        .filter((account) => ids.includes(account.id))
        .map((account) => account.displayName),
      otherAudience: otherAudience === '' ? null : otherAudience,
      summary,
      recordedById: host.me.id,
      recordedByName: host.me.displayName,
      recordedByRole: host.me.roleName,
    };
    state.privacyTrainings.unshift(record);
    return { status: 201, body: record };
  }

  if (key === `GET ${base}/export`) {
    host.requireReauth();
    const reason = (url.searchParams.get('reason') ?? '').trim();
    if (reason === '') throw fieldError('reason', '사유를 입력해야 합니다.');
    const from = url.searchParams.get('from') ?? dateOf(now - 365 * DAY);
    const to = url.searchParams.get('to') ?? dateOf(now);
    // 날짜 입력 상한은 보관 기간과 따로 10년이다 (ReviewSettings.DATE_INPUT_MAX_AGE)
    if (from < dateOf(now - 10 * 366 * DAY)) {
      throw fieldError('from', '너무 오래전 날짜는 선택할 수 없습니다.');
    }
    if (to < from) throw fieldError('from', '기간의 시작이 끝보다 앞이어야 합니다.');
    return {
      status: 200,
      raw: { contentType: 'application/zip', data: EMPTY_ZIP },
      headers: {
        'Content-Disposition': `attachment; filename="review-records-${from}_${to}.zip"`,
      },
    };
  }
  return null;
}

/** 가장 최근 점검에서 조치하기로 한 것과 그 조치 상태 */
function lastChecks(state: ReviewState, today: string): Core['PlanCheckLast'][] {
  const latest = state.planReviews[0];
  const items = (latest?.['items'] ?? []) as FakePlanItem[];
  const titles = planGroups().flatMap((group) => group.checks);
  return onePerCheck(items).flatMap((item) => {
    const followUp = planFollowUp(item, true, today);
    if (followUp === null) return [];
    return [
      {
        itemId: item.id,
        key: item.checkKey,
        title: titles.find((check) => check.key === item.checkKey)?.title ?? item.title,
        numbers: items
          .filter((other) => other.checkKey === item.checkKey)
          .map((other) => other.number),
        reviewedOn: String(latest?.['reviewedOn']),
        memo: item.memo,
        action: item.action,
        actionDueOn: item.actionDueOn,
        followUp: followUp as Core['PlanFollowUp'],
      },
    ];
  });
}

/** 개인정보 이용·제공 내역 통지 (`UsageNoticeController`) */
function routeUsageNotices(
  state: ReviewState,
  host: ReviewHost,
  request: ContentRequest,
): Reply | null {
  const { method: httpMethod, path, url, body } = request;
  const base = '/api/admin/usage-notices';
  const key = `${httpMethod} ${path}`;
  const now = Date.now();
  const year = Number(dateOf(now).slice(0, 4));
  const nextId = () => {
    const id = state.nextRecordId;
    state.nextRecordId += 1;
    return id;
  };
  // 그 밖의 경로(회원 메일)는 그 모듈이 받는다
  if (path !== base && path !== `${base}/form` && path !== `${base}/target`) return null;
  superAdminOnly(host);
  if (key === `GET ${base}/form`) {
    const form: Core['UsageNoticeForm'] = {
      year,
      currentTarget: state.usageNoticeTargets.find((row) => row.forYear === year)?.target ?? null,
      lastTarget: state.usageNoticeTargets[0]?.target ?? null,
      answers: state.usageNoticeTargets,
      counts: [
        { type: 'member', label: '회원', unit: 'PEOPLE', count: 1240 },
        { type: 'form-submission', label: '문의·신청 제출', unit: 'RECORDS', count: 318 },
      ],
      countedTotal: 1558,
      channels: [{ key: 'member-mail', label: '회원에게 이메일', path: 'member-mail' }],
      internalPlanOmitted: (host.internalPlanOmission?.() ?? null) !== null,
    };
    return { status: 200, body: form };
  }
  if (key === `POST ${base}/target`) {
    const target = textOf(body, 'target');
    if (target === '') throw fieldError('target', '내용을 입력해야 합니다.');
    if (Number(body['forYear']) !== year) {
      throw conflict(
        '화면을 여는 사이에 해가 바뀌었습니다. 화면을 새로 고친 뒤 올해의 답변을 선택해 주세요.',
      );
    }
    const record: Core['UsageNoticeTargetAnswer'] = {
      id: nextId(),
      recordedAt: at(now),
      forYear: year,
      target: target as Core['UsageNoticeTargetAnswer']['target'],
      countedTotal: 1558,
      recordedByName: host.me.displayName,
      recordedByRole: host.me.roleName,
    };
    state.usageNoticeTargets.unshift(record);
    return { status: 201, body: record };
  }
  if (key === `GET ${base}`) {
    return { status: 200, body: paged(state.usageNotices, url) };
  }
  if (key === `POST ${base}`) {
    const method = textOf(body, 'method');
    if (method === '') throw fieldError('method', '통지 방법을 선택해 주세요.');
    const summary = textOf(body, 'summary');
    if (summary === '') throw fieldError('summary', '알린 내용을 짧게 입력해 주세요.');
    const noticedOn = textOf(body, 'noticedOn') || dateOf(now);
    if (noticedOn > dateOf(now)) {
      throw fieldError('noticedOn', '통지한 날은 오늘이거나 그 전이어야 합니다.');
    }
    const record = {
      id: nextId(),
      recordedAt: at(now),
      noticedOn,
      method,
      channel: null,
      recipientCount: Number(body['recipientCount'] ?? 0),
      mail: null,
      summary,
      recordedById: host.me.id,
      recordedByName: host.me.displayName,
      recordedByRole: host.me.roleName,
    };
    state.usageNotices.unshift(record);
    return { status: 201, body: record };
  }
  return null;
}

/** 규모에 따른 의무의 이행 기록 (`ScaleDutyController`). 대상인 의무만 준다 */
function routeScaleDuties(state: ReviewState, host: ReviewHost, request: ContentRequest): Reply {
  superAdminOnly(host);
  const asked = host.scaleDuties?.() ?? { damageGuarantee: false, ciso: false };
  const duties = [
    ...(asked.damageGuarantee ? (['DAMAGE_GUARANTEE'] as const) : []),
    ...(asked.ciso ? (['CISO'] as const) : []),
  ];
  if (request.method === 'GET') {
    const body: Core['ScaleDutyView'][] = duties.map((duty) => ({
      duty,
      last: state.scaleDuties.find((row) => row.duty === duty) ?? null,
    }));
    return { status: 200, body };
  }
  const now = Date.now();
  const record: Core['ScaleDutyRecord'] = {
    id: state.nextRecordId,
    recordedAt: at(now),
    duty: textOf(request.body, 'duty') as Core['ScaleDutyRecord']['duty'],
    status: textOf(request.body, 'status') as Core['ScaleDutyRecord']['status'],
    checkedOn: dateOf(now),
    recordedByName: host.me.displayName,
    recordedByRole: host.me.roleName,
  };
  state.nextRecordId += 1;
  state.scaleDuties.unshift(record);
  return { status: 201, body: record };
}

const scheduleView = (state: ReviewState) => ({
  dates: state.schedule.dates,
  customized: state.schedule.customized,
  defaultDates: DEFAULT_DATES,
  maxInterval: 'P6M',
  version: state.schedule.version,
});

function saveAccountReview(
  state: ReviewState,
  host: ReviewHost,
  body: Record<string, unknown>,
  nextId: () => number,
) {
  const accounts = host.accounts().filter((account) => account.status !== 'DISABLED');
  const raw = Array.isArray(body['decisions']) ? body['decisions'] : [];
  const decisions = raw.map((item) => (item ?? {}) as Record<string, unknown>);
  for (const decision of decisions) {
    if (!accounts.some((account) => account.id === Number(decision['accountId']))) {
      throw fieldError('decisions', '없는 계정이거나 정지된 계정이 들어 있습니다.');
    }
  }
  const missing = accounts.filter(
    (account) => !decisions.some((decision) => Number(decision['accountId']) === account.id),
  );
  if (missing.length > 0 || decisions.length !== accounts.length) {
    throw fieldError(
      'decisions',
      `결정하지 않은 계정이 ${missing.length}개 있습니다. 모든 계정에 유지, 권한 변경, 정지 가운데 하나를 선택해 주세요.`,
    );
  }
  const roles = host.roles();
  const items = decisions.map((decision, index) => {
    const account = accounts.find((candidate) => candidate.id === Number(decision['accountId']));
    if (account === undefined) {
      throw fieldError('decisions', '없는 계정이거나 정지된 계정이 들어 있습니다.');
    }
    const reason = textOf(decision, 'reason');
    if (reason === '') throw fieldError(`decisions[${index}].reason`, '사유를 입력해야 합니다.');
    const kind = String(decision['decision']);
    const role = roles.find((candidate) => candidate.id === Number(decision['roleId']));
    if (kind === 'CHANGE_ROLE' && role === undefined) {
      throw fieldError('decisions', `${account.displayName} 계정의 변경할 역할을 선택해 주세요.`);
    }
    if (kind !== 'KEEP' && account.id === host.me.id) {
      throw forbidden(
        kind === 'SUSPEND'
          ? '실수로 자기 계정을 잠그는 것을 방지하기 위해 자기 계정은 정지할 수 없습니다.'
          : '스스로 권한을 높이는 것을 방지하기 위해 자기 역할은 변경할 수 없습니다.',
      );
    }
    if (
      kind !== 'KEEP' &&
      account.superAdmin &&
      accounts.filter((candidate) => candidate.superAdmin).length <= 1
    ) {
      throw conflict(
        '최고관리자가 한 명도 없으면 사이트를 관리할 수 없으므로 마지막 최고관리자는 정지하거나 다른 역할로 변경할 수 없습니다.',
      );
    }
    return { account, kind, role, reason };
  });
  // 거부된 것이 없을 때만 적용한다(하나라도 거부되면 아무것도 저장되지 않는다)
  for (const item of items) {
    if (item.kind === 'SUSPEND') host.suspend(item.account.id);
    if (item.kind === 'CHANGE_ROLE' && item.role !== undefined) {
      host.changeRole(item.account.id, item.role.id);
    }
  }
  const count = (kind: string) => items.filter((item) => item.kind === kind).length;
  const record = {
    id: nextId(),
    ...stamp(host),
    opinion: textOf(body, 'opinion') || null,
    keptCount: count('KEEP'),
    changedCount: count('CHANGE_ROLE'),
    suspendedCount: count('SUSPEND'),
    items: items.map((item) => ({
      accountId: item.account.id,
      username: item.account.username,
      displayName: item.account.displayName,
      roleName: item.account.roleName,
      decision: item.kind,
      newRoleName: item.kind === 'CHANGE_ROLE' ? (item.role?.name ?? null) : null,
      reason: item.reason,
    })),
  };
  state.accountReviews.unshift(record);
  return record;
}

/* ---------- IP 접근 제어 ---------- */

const IPV4 = /^(\d{1,3})(\.\d{1,3}){3}(\/\d{1,2})?$/;
const IPV6 = /^[0-9a-f:]+(\/\d{1,3})?$/i;

/** 그 대역이 지금 접속한 IP를 담는지. 가짜 서버는 글자만 본다: 같은 주소, 또는 같은 /24 안의 대역 */
const coversCurrentIp = (range: string) =>
  range === CURRENT_IP || (range.startsWith('203.0.113.') && range.includes('/'));

const selfLockout = () =>
  new Problem(
    409,
    'ip-self-lockout',
    `이 규칙을 저장하면 지금 접속한 IP(${CURRENT_IP})가 차단되어 관리자 화면에 들어올 수 없게 됩니다. 저장하지 않았습니다.`,
  );

function routeAccess(state: ReviewState, host: ReviewHost, request: ContentRequest): Reply | null {
  const { method, path, url, body } = request;
  const base = '/api/admin/access-rules';
  const now = Date.now();
  superAdminOnly(host);
  host.requireReauth();
  const view = (rule: FakeIpRule) => ({
    ...rule,
    expiresAt: rule.expiresAt === null ? null : at(rule.expiresAt),
    expired: rule.expiresAt !== null && rule.expiresAt <= now,
    createdAt: at(rule.createdAt),
  });
  const allowOnlyStatus = () => {
    const active = state.rules.filter(
      (rule) => rule.kind === 'ALLOW_ONLY' && (rule.expiresAt === null || rule.expiresAt > now),
    );
    const ends = active.map((rule) => rule.expiresAt);
    const last = Math.max(...ends.map((end) => end ?? 0));
    return {
      allowOnlyRules: active.length,
      allowOnlyEndsAt: ends.length === 0 || ends.includes(null) ? null : at(last),
    };
  };
  const status = () => ({
    currentIp: CURRENT_IP,
    currentIpDomestic: state.krListAvailable ? true : null,
    domesticOnly: state.domesticOnly,
    domesticOnlyEnforced: state.domesticOnly && state.krListAvailable,
    ...allowOnlyStatus(),
    krList: {
      configured: true,
      available: state.krListAvailable,
      ipv4Ranges: state.krListAvailable ? 1842 : 0,
      ipv6Ranges: state.krListAvailable ? 196 : 0,
      loadedAt: state.krListAvailable ? at(now - 6 * HOUR) : null,
      fileModifiedAt: state.krListAvailable ? at(now - 7 * HOUR) : null,
      problem: state.krListAvailable ? null : 'MISSING',
      lastUpdate: state.krListAvailable
        ? {
            state: 'OK',
            startedAt: at(now - 7 * HOUR),
            finishedAt: at(now - 7 * HOUR + MINUTE),
            message: null,
            nextExpectedBy: at(now + 2 * DAY),
            overdue: false,
            ranges: 2038,
          }
        : null,
    },
  });

  if (path === base && method === 'GET') {
    const kind = url.searchParams.get('kind');
    const includeExpired = url.searchParams.get('includeExpired') === 'true';
    const found = state.rules
      .filter(
        (rule) =>
          (kind === null || rule.kind === kind) &&
          (includeExpired || rule.expiresAt === null || rule.expiresAt > now),
      )
      .sort((a, b) => b.createdAt - a.createdAt || b.id - a.id);
    return { status: 200, body: paged(found.map(view), url) };
  }
  if (path === `${base}/status` && method === 'GET') return { status: 200, body: status() };
  if (path === `${base}/check` && method === 'POST') {
    const wouldBlock =
      body['change'] === 'ADD_RULE' &&
      body['kind'] === 'BLOCK' &&
      coversCurrentIp(textOf(body, 'range'));
    return {
      status: 200,
      body: {
        currentIp: CURRENT_IP,
        wouldBlock,
        verdict: wouldBlock ? 'BLOCKED' : 'ALLOWED',
      },
    };
  }
  if (path === `${base}/domestic-only` && method === 'PUT') {
    if (textOf(body, 'reason') === '') throw fieldError('reason', '사유를 입력해 주세요.');
    state.domesticOnly = body['enabled'] === true;
    return { status: 200, body: status() };
  }
  if (path === base && method === 'POST') {
    const kind = String(body['kind']);
    const range = textOf(body, 'range').toLowerCase();
    const scope = body['scope'] === 'SITE' ? 'SITE' : 'ADMIN';
    if (!IPV4.test(range) && !(range.includes(':') && IPV6.test(range))) {
      throw fieldError(
        'range',
        'IP 주소나 대역(CIDR)의 표기가 맞지 않습니다. 예: 203.0.113.7, 203.0.113.0/24, 2001:db8::/32',
      );
    }
    const rawExpiry = textOf(body, 'expiresAt');
    const expiresAt = rawExpiry === '' ? null : Date.parse(rawExpiry);
    if (kind === 'ALLOW_EXCEPTION' && expiresAt === null) {
      throw fieldError('expiresAt', '예외 허용에는 만료일이 꼭 있어야 합니다.');
    }
    if (expiresAt !== null && (Number.isNaN(expiresAt) || expiresAt <= now)) {
      throw fieldError('expiresAt', '만료일은 지금보다 뒤여야 합니다.');
    }
    if (scope === 'SITE' && kind !== 'BLOCK') {
      throw fieldError('scope', '사이트 전체 범위는 차단 규칙에만 사용할 수 있습니다.');
    }
    const reason = textOf(body, 'reason');
    if (reason === '') throw fieldError('reason', '사유를 입력해 주세요.');
    if (kind === 'BLOCK' && coversCurrentIp(range)) throw selfLockout();
    if (state.rules.some((rule) => rule.kind === kind && rule.range === range)) {
      throw conflict(`같은 종류에 같은 주소(${range})의 규칙이 이미 있습니다.`);
    }
    const rule: FakeIpRule = {
      id: state.nextRuleId,
      kind: kind as FakeIpRule['kind'],
      range,
      scope,
      expiresAt,
      reason,
      createdBy: host.me.id,
      createdAt: now,
    };
    state.nextRuleId += 1;
    state.rules.push(rule);
    return { status: 201, body: view(rule) };
  }
  const match = /^\/api\/admin\/access-rules\/(\d+)$/.exec(path);
  if (match !== null && method === 'DELETE') {
    if (textOf(body, 'reason') === '') throw fieldError('reason', '사유를 입력해 주세요.');
    const rule = state.rules.find((candidate) => candidate.id === Number(match[1]));
    if (rule === undefined) throw notFound();
    state.rules = state.rules.filter((candidate) => candidate !== rule);
    return { status: 204 };
  }
  return null;
}

/** 점검 기록의 보관 기간 응답 (서버의 `ReviewRetentionView`). 정기 권한 점검은 고른 값이 짧아도 법에 따라 3년이다 */
function reviewRetentionView(state: ReviewState) {
  const floor = 3;
  const chosen = state.reviewRetentionYears;
  return {
    chosenYears: chosen,
    accountReviewYears: Math.max(chosen, floor),
    accountReviewFloorYears: floor,
    reason:
      chosen === 3
        ? '이행 점검·교육·통지가 1년 주기라 한 번 늦어져도 직전 기록이 남게 하기 위해'
        : '점검한 관리자의 이름이 든 기록을 짧게 두기 위해',
    auditLogYears: 3,
    lastChange:
      chosen === 3
        ? null
        : {
            changedAt: new Date(Date.now() - 30 * DAY).toISOString(),
            setting: 'kasl.legal.review-records-retention-years',
            before: '3',
            after: String(chosen),
          },
  };
}

/**
 * 점검·검토 화면의 관리자 API를 처리한다. 맡지 않는 주소면 null을 돌려준다.
 * 부르는 쪽(`fake-api.ts`)이 로그인과 CSRF를 이미 확인했다.
 */
export function routeReview(
  state: ReviewState,
  host: ReviewHost,
  request: ContentRequest,
): Reply | null {
  const { method, path } = request;
  if (path.startsWith('/api/admin/audit-logs')) return routeAudit(state, host, request);
  if (path.startsWith('/api/admin/reviews/holidays')) return routeHolidays(state, host, request);
  // 점검 기록의 보관 기간(설정 파일 값, 보기만). 서버와 같이 최고관리자 전용이다
  if (path === '/api/admin/reviews/retention' && method === 'GET') {
    if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
    return { status: 200, body: reviewRetentionView(state) };
  }
  if (path.startsWith('/api/admin/reviews/work-hours')) {
    return routeWorkHours(state.workHours, host, request);
  }
  // 받은 요청에 소명을 적는다. 요청 하나에 한 번만(서버와 같이)
  const explainMatch = /^\/api\/admin\/audit-explanations\/(\d+)$/.exec(path);
  if (explainMatch !== null && method === 'POST') {
    const requestId = Number(explainMatch[1]);
    const asked = state.checks.find(
      (check) =>
        check.id === requestId && check.kind === 'REQUEST' && check.subjectAdminId === host.me.id,
    );
    if (asked === undefined) throw notFound();
    if (state.checks.some((check) => check.requestId === requestId)) {
      throw conflict('이미 소명한 요청입니다.');
    }
    const note = textOf(request.body, 'note');
    if (note === '') throw fieldError('note', '내용을 입력해야 합니다.');
    const entry: FakeCheck = {
      id: state.nextRecordId,
      recordedAt: at(Date.now()),
      auditLogId: asked.auditLogId,
      kind: 'EXPLANATION',
      verdict: null,
      note,
      followUps: [],
      followUpOther: null,
      requestId,
      subjectAdminId: null,
      subjectAdminName: null,
      recordedById: host.me.id,
      recordedByName: host.me.displayName,
      recordedByRole: host.me.roleName,
      answeredAt: null,
    };
    state.nextRecordId += 1;
    state.checks.push(entry);
    return { status: 201, body: entry };
  }
  // 받은 소명 요청: 로그인한 관리자 누구나
  if (path === '/api/admin/audit-explanations' && method === 'GET') {
    const body = state.checks
      .filter((check) => check.kind === 'REQUEST' && check.subjectAdminId === host.me.id)
      .map((check) => {
        const answer = state.checks.find((item) => item.requestId === check.id);
        const row = state.audit.find((item) => item.id === check.auditLogId);
        return {
          requestId: check.id,
          requestedAt: check.recordedAt,
          requestedByName: check.recordedByName,
          request: check.note,
          auditLogId: check.auditLogId,
          occurredAt: row === undefined ? null : at(row.occurredAt),
          actionLabel: row?.actionLabel ?? null,
          targetName: row?.targetLabel ?? null,
          answeredAt: answer?.recordedAt ?? null,
          explanation: answer?.note ?? null,
        };
      });
    return { status: 200, body };
  }
  if (path.startsWith('/api/admin/usage-notices')) return routeUsageNotices(state, host, request);
  if (path === '/api/admin/legal-profile/scale-duties') {
    return routeScaleDuties(state, host, request);
  }
  if (path.startsWith('/api/admin/reviews/')) return routeReviews(state, host, request);
  if (path.startsWith('/api/admin/access-rules')) return routeAccess(state, host, request);
  if (method !== 'GET') return null;
  if (path === '/api/admin/dashboard/blocked-schedules') {
    return { status: 200, body: blockedSchedules(state, request) };
  }
  if (path === '/api/admin/dashboard/review-alerts') {
    superAdminOnly(host);
    return { status: 200, body: alerts(state, host, request) };
  }
  if (path === '/api/admin/dashboard/menu-alerts') {
    // 서버와 같이: 종류가 메뉴를 정한 알림(지금은 회원 모듈의 신고 알림, 메뉴 `reports`)만, 그 메뉴를 볼 수 있을 때
    const body = alerts(state, host, request).filter(
      (alert) =>
        typeof alert['kind'] === 'string' &&
        // 관리자 한 사람의 알림(새로 시행된 내부 관리계획 읽기)은 메뉴와 관계없이 온다
        (alert['kind'] === 'internal-plan-unread' ||
          (alert['kind'] === 'image-description-requested' &&
            state.imageRequests.some(
              (post) =>
                String(alert['message']).startsWith(post.typeName) &&
                request.can(post.menu, 'UPDATE'),
            )) ||
          (alert['kind'].startsWith('report-') && request.can('reports', 'VIEW'))),
    );
    return { status: 200, body };
  }
  if (path === '/api/admin/image-descriptions/requested') {
    // 그 종류의 메뉴를 고칠 수 있는 관리자에게만
    const body = state.imageRequests
      .filter((post) => request.can(post.menu, 'UPDATE'))
      .map(({ type, typeName: name, id, title, imageCount }) => ({
        type,
        typeName: name,
        id,
        title,
        imageCount,
      }));
    return { status: 200, body };
  }
  if (path === '/api/admin/dashboard/operator-tasks') {
    superAdminOnly(host);
    // 서버 접속기록 점검은 지난달에 했고 기한 안, 복원 연습은 기록이 없다
    const now = Date.now();
    return {
      status: 200,
      body:
        state.alerts === 'none'
          ? []
          : [
              {
                job: 'server-access-review',
                label: '서버 접속기록 점검(매월)',
                lastDoneAt: at(now - 20 * DAY),
                result: 'OK',
                message: '지난달 서버 접속기록 확인, 이상 없음',
                dueBy: at(now + 30 * DAY),
                problem: null,
                problemLabel: null,
              },
              {
                job: 'restore-drill',
                label: '복원 연습(매년)',
                lastDoneAt: null,
                result: null,
                message: null,
                dueBy: at(now + 200 * DAY),
                problem: null,
                problemLabel: null,
              },
            ],
    };
  }
  if (path === '/api/admin/dashboard/weekly-counts') {
    // 서버와 같이: 볼 수 있는 메뉴의 이번 주(한국 시간 월요일 0시부터) 건수만
    const now = Date.now();
    const today = new Date(`${dateOf(now)}T00:00:00+09:00`);
    const monday = today.getTime() - ((today.getUTCDay() + 6) % 7) * DAY;
    const quiet = state.alerts === 'none';
    const items: { key: string; label: string; count: number; link: string }[] = [];
    if (host.superAdmin || request.can('form-feedback', 'VIEW')) {
      items.push({
        key: 'form-submissions',
        label: '새 폼 접수',
        count: quiet ? 0 : 3,
        link: 'forms',
      });
    }
    if (host.superAdmin) {
      items.push({
        key: 'privacy-requests',
        label: '새 정보주체 요구',
        count: quiet ? 0 : 1,
        link: 'privacy-requests',
      });
    }
    if (request.can('reports', 'VIEW')) {
      items.push({
        key: 'reports-received',
        label: '새 신고',
        count: quiet ? 0 : 2,
        link: 'reports',
      });
    }
    return { status: 200, body: { since: at(monday), items } };
  }
  if (path === '/api/admin/dashboard/recent-activity') {
    superAdminOnly(host);
    // 감사 로그의 최근 기록 5건(열람 기록 빼고). 대상의 이름·IP·상세는 싣지 않는다(개인정보가 없어야 열람 기록 없이 보일 수 있다)
    const body = [...state.audit]
      .filter((row) => row.action !== 'audit.view')
      .sort((a, b) => b.occurredAt - a.occurredAt || b.id - a.id)
      .slice(0, 5)
      .map((row) => ({
        id: row.id,
        occurredAt: at(row.occurredAt),
        actorType: row.actorType,
        actorLabel: row.actorType === 'MEMBER' ? '회원' : row.actorName,
        action: row.action,
        actionLabel: row.actionLabel,
        targetTypeName: row.targetType === null ? null : typeName(row.targetType),
      }));
    return { status: 200, body };
  }
  if (path === '/api/admin/dashboard/image-slot-changes') {
    superAdminOnly(host);
    return {
      status: 200,
      body: state.alerts === 'none' ? [] : [{ slot: 'cover', changedAt: at(Date.now() - 2 * DAY) }],
    };
  }
  return null;
}
