import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  AuditCheckEntry,
  AuditCheckHistory,
  AuditCheckRequest,
  AuditCheckVerdict,
  AuditLogItem,
  ExplanationRequestView,
  AuditSubject,
  AuditSealCheckStatus,
  AuditSealItem,
  AuditSealList,
  AuditSealVerification,
  PageResponse,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { targetSearchParams } from '../paging.ts';
import type { TargetCandidate } from '../TargetPicker.tsx';
import { kstDayStart } from '../review/review-api.ts';

/** 최고관리자 전용 기능의 키 (`SuperAdminFeature.AUDIT_LOG`) */
export const FEATURE_AUDIT_LOG = 'audit-log';
export const AUDIT_LOGS_URL = '/api/admin/audit-logs';
export const AUDIT_SEALS_URL = `${AUDIT_LOGS_URL}/seals`;
/** 전체 봉인 검증: POST로 시작, GET으로 진행 */
export const AUDIT_SEALS_VERIFY_ALL_URL = `${AUDIT_SEALS_URL}/verify-all`;
export const AUDIT_FILTER_OPTIONS_URL = `${AUDIT_LOGS_URL}/filter-options`;
/** 행위자로 고를 관리자 계정. 보인 것은 열람 기록에 남는다 */
export const AUDIT_ADMINS_URL = `${AUDIT_LOGS_URL}/admins`;
/** 기록에 나온 대상 종류 가운데 찾아 고를 수 있는 종류 */
export const AUDIT_TARGET_SEARCH_TYPES_URL = `${AUDIT_LOGS_URL}/target-search-types`;

/** 행위자로 고를 관리자 */
export interface AuditAdminOption {
  id: number;
  username: string;
  displayName: string;
}

/** 선택지 하나: 코드와 이름. 서버가 이름을 모르는 코드(없앤 기능의 옛 기록)는 이름도 코드다 */
export interface AuditOption {
  code: string;
  label: string;
}

/** 필터의 선택지: 지금 기록에 나온 작업 종류와 대상 종류(종류 키와 이름), 이름순 */
export interface AuditFilterOptions {
  actions: AuditOption[];
  targetTypes: AuditOption[];
}
export const AUDIT_LOGS_PATH = '/audit-logs';
export const AUDIT_SEALS_PATH = `${AUDIT_LOGS_PATH}/seals`;

/**
 * 화면의 조회 조건. 모두 주소 쿼리에 둔다(빈 글이면 조건 없음). 날짜는 한국 시간의 `YYYY-MM-DD`다.
 * 행위자·대상·정보주체는 이름으로 찾거나(`actor`, `target`, `subject`) 찾아 고른다: 고른 관리자·회원은 `actorId`,
 * 고른 대상은 `targetId`, 고른 정보주체는 `subjectRef`가 된다. 다른 화면의 주소로 들어온 번호도 그대로 받는다.
 */
export interface AuditFilter {
  from: string;
  to: string;
  actorType: string;
  actor: string;
  actorId: string;
  ip: string;
  action: string;
  targetType: string;
  target: string;
  targetId: string;
  subject: string;
  subjectRef: string;
  q: string;
  /** `true`면 근무 시간 외(근무 시간 밖, 주말, 공휴일, 사이트의 휴무일)의 기록만 */
  offHours: string;
  /** `true`면 확인 결과가 있는 기록만, `false`면 없는 기록만 */
  checked: string;
  /** 가장 최근 확인 결과의 판단 */
  verdict: string;
}

export const AUDIT_FILTER_KEYS = [
  'from',
  'to',
  'actorType',
  'actor',
  'actorId',
  'ip',
  'action',
  'targetType',
  'target',
  'targetId',
  'subject',
  'subjectRef',
  'q',
  'offHours',
  'checked',
  'verdict',
] as const satisfies readonly (keyof AuditFilter)[];

export const EMPTY_AUDIT_FILTER: AuditFilter = {
  from: '',
  to: '',
  actorType: '',
  actor: '',
  actorId: '',
  ip: '',
  action: '',
  targetType: '',
  target: '',
  targetId: '',
  subject: '',
  subjectRef: '',
  q: '',
  offHours: '',
  checked: '',
  verdict: '',
};

/** 확인 결과의 판단: 화면에 보이는 순서 */
export const AUDIT_CHECK_VERDICTS = [
  'LEGITIMATE',
  'MISTAKE',
  'IMPROPER',
  'INVESTIGATING',
] as const satisfies readonly AuditCheckVerdict[];

/** 확인 결과의 후속 조치: 화면에 보이는 순서 */
export const AUDIT_CHECK_FOLLOW_UPS = [
  'NONE',
  'TRAINING',
  'REVOKE_PERMISSION',
  'SUSPEND_ACCOUNT',
  'REPORT',
  'OTHER',
] as const;

/** 로그인한 관리자가 받은 소명 요청 */
export const AUDIT_EXPLANATIONS_URL = '/api/admin/audit-explanations';
/** 받은 소명 요청 화면. 역할과 관계없이 로그인한 관리자가 연다 */
export const AUDIT_EXPLANATIONS_PATH = '/audit-explanations';

/** 감사 기록 하나의 확인 이력 주소 */
export const auditChecksUrl = (id: number) => `${AUDIT_LOGS_URL}/${id}/checks`;

/**
 * 감사 로그 조회의 주소. 기간은 한국 시간의 날짜로 받아 시작일 0시부터 끝일 다음 날 0시 앞까지로 보낸다
 * (서버의 기간은 시작 포함·끝 제외다).
 */
export function auditLogsUrl(filter: AuditFilter, page: number, size: number): string {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (filter.from !== '') params.set('from', kstDayStart(filter.from));
  if (filter.to !== '') params.set('to', kstDayStart(filter.to, 1));
  for (const name of AUDIT_FILTER_KEYS) {
    if (name === 'from' || name === 'to') continue;
    const value = filter[name].trim();
    if (value !== '') params.set(name, value);
  }
  return `${AUDIT_LOGS_URL}?${params.toString()}`;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/** 감사 로그 API. 최고관리자 전용이고 재인증은 원래 화면이 재인증을 요구하는 종류의 대상 찾기에만 있다. 조회마다 서버가 `audit.view`를 남긴다. 고치거나 지우는 API는 없다 */
export function createAuditApi(client: ApiClient) {
  return {
    logs: (filter: AuditFilter, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<AuditLogItem>>(auditLogsUrl(filter, page, size), withSignal(signal)),
    filterOptions: (signal?: AbortSignal) =>
      client.get<AuditFilterOptions>(AUDIT_FILTER_OPTIONS_URL, withSignal(signal)),
    /** 행위자로 고를 관리자 계정(아이디 순) */
    admins: (signal?: AbortSignal) =>
      client.get<AuditAdminOption[]>(AUDIT_ADMINS_URL, withSignal(signal)),
    /** 찾아 고를 수 있는 대상 종류 */
    targetSearchTypes: (signal?: AbortSignal) =>
      client.get<string[]>(AUDIT_TARGET_SEARCH_TYPES_URL, withSignal(signal)),
    /** 대상을 이름·제목으로 찾는다(최근 것부터 한 페이지). 검색어는 서버가 남기지 않는다 */
    searchTargets: (
      type: string,
      query: string,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<PageResponse<TargetCandidate>>(
        `${AUDIT_LOGS_URL}/targets/${encodeURIComponent(type)}?${targetSearchParams(query, page, size)}`,
        withSignal(signal),
      ),
    /**
     * 주소로 들어온 대상 번호의 이름(없으면 404). 재인증이 필요한 종류면 화면을 여는 것만으로 재인증 창이 뜨지 않게 403
     * `reauth-required`를 그대로 돌려준다
     */
    target: (type: string, id: string) =>
      client.get<TargetCandidate>(
        `${AUDIT_LOGS_URL}/targets/${encodeURIComponent(type)}/${encodeURIComponent(id)}`,
        { reauth: false },
      ),
    seals: (signal?: AbortSignal) => client.get<AuditSealList>(AUDIT_SEALS_URL, withSignal(signal)),
    verifySeal: (seq: number) =>
      client.post<AuditSealVerification>(`${AUDIT_SEALS_URL}/${seq}/verify`),
    /** 전체 봉인 검증을 서버 뒤에서 시작한다. 이미 돌고 있으면 409 */
    startVerifyAll: () => client.post<AuditSealCheckStatus>(AUDIT_SEALS_VERIFY_ALL_URL),
    /** 전체 봉인 검증의 진행. 다른 앱이 돌리고 있으면 `done`·`total`이 비어 있다 */
    verifyAllStatus: (signal?: AbortSignal) =>
      client.get<AuditSealCheckStatus>(AUDIT_SEALS_VERIFY_ALL_URL, withSignal(signal)),
    /** 확인 이력(확인 결과, 소명 요청, 소명). 조회한 사실이 감사 로그에 남는다 */
    checks: (id: number, signal?: AbortSignal) =>
      client.get<AuditCheckHistory>(auditChecksUrl(id), withSignal(signal)),
    /** 확인 결과를 덧붙인다(고치거나 지우는 API는 없다) */
    recordCheck: (id: number, request: AuditCheckRequest) =>
      client.post<AuditCheckEntry>(auditChecksUrl(id), request),
    /** 그 기록을 한 관리자에게 사유 확인(소명)을 요청한다 */
    requestExplanation: (id: number, note: string) =>
      client.post<AuditCheckEntry>(`${AUDIT_LOGS_URL}/${id}/explanation-requests`, { note }),
    /** 로그인한 관리자가 받은 소명 요청(역할과 관계없이) */
    explanations: (signal?: AbortSignal) =>
      client.get<ExplanationRequestView[]>(AUDIT_EXPLANATIONS_URL, withSignal(signal)),
    /** 받은 요청에 소명을 적는다. 요청 하나에 한 번만 */
    explain: (requestId: number, note: string) =>
      client.post<AuditCheckEntry>(`${AUDIT_EXPLANATIONS_URL}/${requestId}`, { note }),
  };
}

export type AuditApi = ReturnType<typeof createAuditApi>;

export function useAuditApi(): AuditApi {
  const { client } = useAuth();
  return useMemo(() => createAuditApi(client), [client]);
}

/**
 * 화면의 한 줄: 감사 로그 한 행, 같은 사람이 같은 목록을 넘겨 본 기록을 묶은 것, 또는 이어진 같은 자동 작업을 묶은 것
 */
export interface AuditRow {
  /** 묶음의 가장 최근 행 */
  item: AuditLogItem;
  /** 묶인 행의 수. 묶지 않았으면 1 */
  count: number;
  /** 이어진 같은 자동 작업(행위자가 시스템)을 묶은 것인지. 목록 조회의 묶음은 거짓이다 */
  automatic: boolean;
  /** 묶음의 가장 이른 시각. 묶지 않았으면 `item.occurredAt` */
  firstAt: string;
  /** 묶인 행들의 정보주체 참조를 겹치지 않게 모은 것 */
  subjectRefs: string[];
  /** 묶인 행들의 정보주체(종류의 이름과 지금 이름)를 겹치지 않게 모은 것 */
  subjects: AuditSubject[];
}

export const LIST_VIEW_ACTION = 'personal-data.list';
const GROUP_WINDOW = 5 * 60 * 1000;

/** 이어진 두 행을 한 줄로 묶을 수 있는가: 같은 목록 조회, 또는 같은 자동 작업 */
function groupable(last: AuditRow, item: AuditLogItem): boolean {
  const head = last.item;
  if (Date.parse(head.occurredAt) - Date.parse(item.occurredAt) > GROUP_WINDOW) return false;
  if (item.action === LIST_VIEW_ACTION) {
    return (
      !last.automatic &&
      head.action === LIST_VIEW_ACTION &&
      head.actorType === item.actorType &&
      head.actorId === item.actorId &&
      head.targetType === item.targetType &&
      head.ip === item.ip
    );
  }
  // 봉인 검증은 행마다 결과가 달라 묶지 않는다
  return (
    (last.automatic || last.count === 1) &&
    item.actorType === 'SYSTEM' &&
    // 비회원이 화면에서 한 일도 행위자가 시스템이고 IP를 남기지 않는다. 서로 다른 사람의 일일 수 있어 묶지 않는다
    (item.channel === 'SYSTEM' || item.ip !== null) &&
    head.actorType === 'SYSTEM' &&
    item.action !== SEAL_VERIFY_ACTION &&
    head.action === item.action &&
    head.actorLabel === item.actorLabel &&
    head.channel === item.channel &&
    head.targetType === item.targetType &&
    head.reasonText === item.reasonText &&
    head.ip === item.ip
  );
}

/**
 * 같은 사람이 같은 목록을 넘겨 본 `personal-data.list`를 5분 단위로 묶는다.
 * 서버는 요청(쪽)마다 한 행을 남기므로(INSERT만 되는 표라 덧붙일 수 없다) 묶는 것은 화면의 일이다.
 * 목록은 최신 순이고, 이어진 행 가운데 행위자·대상 종류·IP가 같고 묶음의 가장 최근 행에서 5분 안인 것만 묶는다.
 * 쪽의 경계는 넘지 않는다.
 *
 * 사이트를 처음 열 때의 공휴일 추가처럼 시스템이 이어서 남긴 같은 자동 작업(작업·행위자 이름·경로·대상 종류·사유·IP가 같고 5분 안. 로그인 실패처럼 IP가 다른 기록과, IP를 남기지 않는 비회원의 신고 같은 기록은 묶지 않는다)도
 * "휴일 추가 25건"처럼 한 줄로 묶는다. 하나하나는 대상 조건으로 거르거나 [자세히]의 가장 최근 행에서 본다.
 */
export function groupAuditRows(items: readonly AuditLogItem[]): AuditRow[] {
  const rows: AuditRow[] = [];
  for (const item of items) {
    const last = rows.at(-1);
    if (last !== undefined && groupable(last, item)) {
      if (item.action !== LIST_VIEW_ACTION) last.automatic = true;
      last.count += 1;
      last.firstAt = item.occurredAt;
      for (const ref of item.subjectRefs) {
        if (!last.subjectRefs.includes(ref)) last.subjectRefs.push(ref);
      }
      for (const subject of item.subjects) {
        if (!last.subjects.some((known) => known.ref === subject.ref)) last.subjects.push(subject);
      }
      continue;
    }
    rows.push({
      item,
      count: 1,
      automatic: false,
      firstAt: item.occurredAt,
      subjectRefs: [...item.subjectRefs],
      subjects: [...item.subjects],
    });
  }
  return rows;
}

/** 봉인 검증 기록의 작업 종류 */
export const SEAL_VERIFY_ACTION = 'audit.seal.verify';

/**
 * 봉인 검증 기록(`audit.seal.verify`)에서 읽은 결과.
 * - `row`: 행마다의 [검증] 한 행. 봉인 하나의 결과
 * - `run`: 매일 검증·[전체 봉인 검증]의 실행 기록 한 행. 검증한 범위, 검증한 수, 기록이 변경된 봉인 번호
 */
export type SealVerifyOutcome =
  | { kind: 'row'; result: AuditSealVerification['result'] }
  | {
      kind: 'run';
      fromSeq: number | null;
      toSeq: number | null;
      checked: number;
      mismatched: number[];
    };

const numberList = (value: unknown): number[] =>
  Array.isArray(value) ? value.filter((item): item is number => typeof item === 'number') : [];

/** 봉인 검증 기록이 아니면 null */
export function sealVerifyOutcome(item: AuditLogItem): SealVerifyOutcome | null {
  if (item.action !== SEAL_VERIFY_ACTION) return null;
  const { detail } = item;
  const result = detail['result'];
  if (result === 'OK' || result === 'MISMATCH' || result === 'PURGED' || result === 'NOT_FOUND') {
    return { kind: 'row', result };
  }
  if (!Array.isArray(detail['mismatched'])) return null;
  const seq = (value: unknown) => (typeof value === 'number' ? value : null);
  const checked = detail['verified'];
  return {
    kind: 'run',
    fromSeq: seq(detail['fromSeq']),
    toSeq: seq(detail['toSeq']),
    checked: typeof checked === 'number' ? checked : 0,
    mismatched: numberList(detail['mismatched']),
  };
}

/**
 * 파기하지 않은 봉인 가운데 감사 로그에 남은 마지막 검증 결과가 "기록이 바뀜"인 것(순번이 작은 것부터).
 * 결과는 새로 고쳐도 남고 시간이 지나도 지우지 않는다.
 */
export function mismatchedSeals(items: readonly AuditSealItem[]): AuditSealItem[] {
  return items
    .filter((seal) => seal.purgedAt === null && seal.lastResult === 'MISMATCH')
    .sort((a, b) => a.seq - b.seq);
}

/** 가장 최근의 검증 시각. 검증한 봉인이 없으면 null */
export function lastCheckedAt(items: readonly AuditSealItem[]): string | null {
  let latest: string | null = null;
  for (const seal of items) {
    const at = seal.lastCheckedAt;
    if (at !== null && (latest === null || Date.parse(at) > Date.parse(latest))) {
      latest = at;
    }
  }
  return latest;
}
