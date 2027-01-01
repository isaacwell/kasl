import type { ContentRequest } from './fake-content.ts';
import {
  type Reply,
  Problem,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import { refuseIdNumber } from './fake-id-number.ts';
import type { FakeLedger } from './fake-privacy-provisions.ts';
import type { PrivacyHost } from './fake-privacy.ts';

/**
 * 가짜 정보주체 요구(`/api/admin/privacy-requests`, 메뉴 `privacy-requests`). 화면의 흐름과 접근성을 보는 데만 쓴다.
 * 처음 상태: 기한이 사흘 남은 열린 열람 요구 하나, 법적 보류(회원 41번)에 이어진 열린 열람 요구 하나, 종결한 삭제 요구 하나.
 * 사이트는 공공기관이 아니다(통지를 적으면 연락처 원문을 지운다). 서버의 검사는 백엔드 테스트가 보고, 여기서는 화면이 기대는 것만 흉내 낸다.
 */

const DAY = 24 * 60 * 60 * 1000;
const BASE = '/api/admin/privacy-requests';
const MENU = 'privacy-requests';
const DEADLINE_DAYS = 10;
const ALERT_DAYS = 3;

const REFUSAL_BASES = [
  { basis: 'A35_4_1', publicOnly: false, kinds: ['ACCESS'] },
  { basis: 'A35_4_2', publicOnly: false, kinds: ['ACCESS'] },
  { basis: 'A35_4_3', publicOnly: true, kinds: ['ACCESS'] },
  { basis: 'A36_1', publicOnly: false, kinds: ['DELETION'] },
  { basis: 'A37_2_1', publicOnly: false, kinds: ['SUSPENSION', 'CONSENT_WITHDRAWAL'] },
  { basis: 'A37_2_2', publicOnly: false, kinds: ['SUSPENSION', 'CONSENT_WITHDRAWAL'] },
  { basis: 'A37_2_3', publicOnly: true, kinds: ['SUSPENSION', 'CONSENT_WITHDRAWAL'] },
  { basis: 'A37_2_4', publicOnly: false, kinds: ['SUSPENSION', 'CONSENT_WITHDRAWAL'] },
  {
    basis: 'OTHER_LAW',
    publicOnly: false,
    kinds: ['ACCESS', 'CORRECTION', 'DELETION', 'SUSPENSION', 'CONSENT_WITHDRAWAL', 'OTHER'],
  },
];

interface FakeRequest {
  id: number;
  receivedOn: string;
  channel: string;
  kinds: string[];
  relation: string;
  requestDetail: string | null;
  identityCheck: string | null;
  representativeProof: string | null;
  representativeProofNote: string | null;
  subject: string | null;
  /** 이 요구의 정보주체 기록 */
  subjectRefs: string[];
  /** 결정 때 적은 원본 명단 확인 */
  unlistedChecks: {
    provisionId: number;
    recipientOrg: string;
    included: boolean;
    checkedByName: string;
    checkedAt: string;
  }[];
  /** 결정 때 적은 계속 제공의 원본 확인 */
  recipientChecks: {
    recipientId: number;
    recipientName: string;
    included: boolean;
    checkedByName: string;
    checkedAt: string;
  }[];
  requesterName: string | null;
  requesterContact: string | null;
  holdId: number | null;
  dueOn: string;
  deferredReason: string | null;
  deferredNotifiedOn: string | null;
  outcome: string | null;
  refusalBasis: string | null;
  refusalNote: string | null;
  objectionMethod: string | null;
  actionNote: string | null;
  notifiedOn: string | null;
  noticeMethod: string | null;
  closedAt: string | null;
  /** 확인되지 않아 닫았으면 그 사유와 확인을 요청한 기록 */
  unverifiedReason: string | null;
  verificationRequests: { requestedOn: string; channel: string; method: string }[];
  createdByName: string;
  createdAt: string;
  updatedByName: string | null;
  updatedAt: string | null;
  version: number;
}

export interface PrivacyRequestsState {
  now: number;
  requests: FakeRequest[];
  nextId: number;
  /** 홈페이지 요구 제출의 수(횟수 제한 흉내) */
  onlineSubmissions: number;
}

/** 한국 날짜 (`YYYY-MM-DD`) */
function kstDate(at: number): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date(at));
}

function plusDays(date: string, days: number): string {
  return new Date(Date.parse(`${date}T00:00:00Z`) + days * DAY).toISOString().slice(0, 10);
}

function blank(id: number, now: number, receivedOn: string): FakeRequest {
  return {
    id,
    receivedOn,
    channel: 'EMAIL',
    kinds: ['ACCESS'],
    relation: 'SELF',
    requestDetail: null,
    identityCheck: null,
    representativeProof: null,
    representativeProofNote: null,
    subject: null,
    subjectRefs: [],
    unlistedChecks: [],
    recipientChecks: [],
    requesterName: null,
    requesterContact: null,
    holdId: null,
    dueOn: plusDays(receivedOn, DEADLINE_DAYS),
    deferredReason: null,
    deferredNotifiedOn: null,
    outcome: null,
    refusalBasis: null,
    refusalNote: null,
    objectionMethod: null,
    actionNote: null,
    notifiedOn: null,
    noticeMethod: null,
    closedAt: null,
    unverifiedReason: null,
    verificationRequests: [],
    createdByName: '김관리',
    createdAt: new Date(now).toISOString(),
    updatedByName: null,
    updatedAt: null,
    version: 0,
  };
}

export function createPrivacyRequests(now: number): PrivacyRequestsState {
  const today = kstDate(now);
  const closedOn = plusDays(today, -40);
  return {
    now,
    requests: [
      {
        ...blank(1, now, plusDays(today, -7)),
        requestDetail: '문의 폼으로 보낸 내용과 처리 기록의 열람',
        requesterName: '시험 요청인',
        requesterContact: 'requester@example.com',
      },
      {
        ...blank(2, now, plusDays(today, -2)),
        channel: 'PHONE',
        requestDetail: '내 회원 정보와 쓴 글의 열람',
        subject: 'member:41',
        subjectRefs: ['member:41'],
        holdId: 1,
        requesterName: '회원 사십일',
        requesterContact: '010-0000-0041',
      },
      {
        ...blank(3, now, closedOn),
        channel: 'LETTER',
        kinds: ['DELETION'],
        requestDetail: '행사 신청서 삭제',
        identityCheck: '신청할 때 받은 전화번호로 회신해 확인',
        outcome: 'DONE',
        actionNote: '행사 신청 제출 12번 파기',
        notifiedOn: plusDays(closedOn, 3),
        noticeMethod: '전자우편',
        closedAt: new Date(now - 37 * DAY).toISOString(),
        version: 2,
      },
    ],
    nextId: 4,
    onlineSubmissions: 0,
  };
}

function stateOf(request: FakeRequest, today: string): string {
  if (request.closedAt !== null) return 'CLOSED';
  if (request.deferredReason !== null) return 'DEFERRED';
  if (request.dueOn < today) return 'OVERDUE';
  if (request.dueOn <= plusDays(today, ALERT_DAYS)) return 'DUE_SOON';
  return 'OPEN';
}

/** 홈페이지로 받고 본인 확인을 아직 적지 않은 열린 요구인지 */
const onlineUnverified = (request: FakeRequest): boolean =>
  request.channel === 'ONLINE' &&
  request.identityCheck === null &&
  request.closedAt === null &&
  request.outcome === null;

/** "요구가 아님"으로 지울 수 있는지 (서버 `PrivacyRequests.dismissible`과 같다) */
const dismissible = (request: FakeRequest): boolean =>
  onlineUnverified(request) && request.deferredReason === null && request.holdId === null;

function detail(request: FakeRequest, host: PrivacyHost, today: string) {
  return {
    ...request,
    onlineUnverified: onlineUnverified(request),
    dismissible: dismissible(request),
    state: stateOf(request, today),
    superAdminRequired: request.holdId !== null,
    holdId: host.superAdmin ? request.holdId : null,
    // 견본 사이트의 가짜 API는 탈퇴 회원 글의 요구를 다루지 않는다
    withdrawnContent: false,
    withdrawnChoice: null,
    withdrawnReason: null,
    contents: [],
  };
}

function summary(request: FakeRequest, host: PrivacyHost, today: string) {
  return {
    id: request.id,
    receivedOn: request.receivedOn,
    channel: request.channel,
    kinds: request.kinds,
    relation: request.relation,
    dueOn: request.dueOn,
    state: stateOf(request, today),
    outcome: request.outcome,
    superAdminRequired: request.holdId !== null,
    holdId: host.superAdmin ? request.holdId : null,
    onlineUnverified: onlineUnverified(request),
  };
}

/**
 * 방문자의 홈페이지 요구 (`/api/public/privacy-requests`). 제출이 바로 요구 기록이 된다(받은 날 오늘, 경로 홈페이지).
 * 서버의 검사(`PrivacyRequests.receiveOnline`) 가운데 화면이 기대는 것만 흉내 낸다. 넷째 제출부터 429다(10분에 3번)
 */
export function routePublicPrivacyRequests(
  state: PrivacyRequestsState,
  request: Pick<ContentRequest, 'method' | 'path' | 'body'>,
): Reply | null {
  const { method, path, body } = request;
  const now = Date.now();
  const today = kstDate(now);
  if (method === 'GET' && path === '/api/public/privacy-requests/profile') {
    return { status: 200, body: { deadlineDays: DEADLINE_DAYS, retentionYears: 3 } };
  }
  if (method !== 'POST' || path !== '/api/public/privacy-requests') return null;
  state.onlineSubmissions += 1;
  if (state.onlineSubmissions > 3) {
    throw new Problem(429, 'rate-limited', '요청이 너무 많습니다.', {}, { 'Retry-After': '600' });
  }
  const dueOn = plusDays(today, DEADLINE_DAYS);
  if (text(body['website']) !== null) {
    return { status: 201, body: { id: null, receivedOn: today, dueOn } };
  }
  const errors: { field: string; message: string }[] = [];
  const kinds = Array.isArray(body['kinds'])
    ? body['kinds'].filter((kind): kind is string => typeof kind === 'string')
    : [];
  if (kinds.length === 0) {
    errors.push({ field: 'kinds', message: '요구하실 내용을 한 가지 이상 선택해 주세요.' });
  }
  const relation = typeof body['relation'] === 'string' ? body['relation'] : null;
  if (relation === null) {
    errors.push({
      field: 'relation',
      message: '요구하시는 분이 본인인지 대리인인지 선택해 주세요.',
    });
  }
  const detailText = text(body['requestDetail']);
  if (detailText === null)
    errors.push({ field: 'requestDetail', message: '요구 내용을 입력해 주세요.' });
  const name = text(body['requesterName']);
  if (name === null) errors.push({ field: 'requesterName', message: '이름을 입력해 주세요.' });
  const contact = text(body['requesterContact']);
  if (contact === null) {
    errors.push({
      field: 'requesterContact',
      message: '결과를 받으실 이메일 주소나 전화번호를 입력해 주세요.',
    });
  }
  if (errors.length > 0 || relation === null) {
    throw new Problem(400, 'validation', '입력한 값을 확인해 주세요.', { errors });
  }
  const created: FakeRequest = {
    ...blank(state.nextId, now, today),
    channel: 'ONLINE',
    kinds,
    relation,
    requestDetail: detailText,
    requesterName: name,
    requesterContact: contact,
    createdByName: '홈페이지 접수',
  };
  state.nextId += 1;
  state.requests.push(created);
  return { status: 201, body: { id: created.id, receivedOn: today, dueOn } };
}

const text = (value: unknown): string | null =>
  typeof value === 'string' && value.trim() !== '' ? value.trim() : null;

const date = (value: unknown): string | null =>
  typeof value === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(value) ? value : null;

function requireText(value: unknown, field: string, message: string): string {
  const found = text(value);
  if (found === null) throw fieldError(field, message);
  return found;
}

/** 접수·고치기의 칸 (백엔드 `kasl.privacy.error.*`의 문구) */
function readEntry(body: Record<string, unknown>, today: string) {
  const receivedOn = date(body['receivedOn']);
  if (receivedOn === null || receivedOn > today) {
    throw fieldError(
      'receivedOn',
      '요구를 받은 날을 입력해 주세요. 오늘이거나 그 전이어야 합니다. 답할 기한(받은 날부터 10일)이 이 날로 정해집니다.',
    );
  }
  const channel = text(body['channel']);
  if (channel === null || channel === 'UNRECORDED') {
    throw fieldError('channel', '요구를 받은 경로를 선택해 주세요. 기본값은 없습니다.');
  }
  const kinds = Array.isArray(body['kinds'])
    ? body['kinds'].filter((kind): kind is string => typeof kind === 'string')
    : [];
  if (kinds.length === 0) {
    throw fieldError('kinds', '요구의 종류를 한 가지 이상 선택해 주세요.');
  }
  const relation = requireText(
    body['relation'],
    'relation',
    '요구한 사람이 본인인지 대리인인지 선택해 주세요.',
  );
  const requestDetail = requireText(
    body['requestDetail'],
    'requestDetail',
    '무엇을 요구했는지 1,000자 안으로 입력해 주세요.',
  );
  // 고른 기록: 회원은 하나까지이고 그 회원이 요구의 회원이 된다
  const refs = Array.isArray(body['subjectRefs'])
    ? [...new Set(body['subjectRefs'].filter((ref): ref is string => typeof ref === 'string'))]
    : [];
  if (refs.length > 100)
    throw fieldError('subjectRefs', '정보주체 기록은 100개까지 고를 수 있습니다.');
  const members = refs.filter((ref) => ref.startsWith('member:'));
  if (members.length > 1) throw fieldError('subjectRefs', '회원은 한 명만 고를 수 있습니다.');
  const memberId =
    typeof body['memberId'] === 'number'
      ? body['memberId']
      : members[0] === undefined
        ? null
        : Number(members[0].slice('member:'.length));
  // 서버처럼 본인이면 비우고 위임받은 대리인은 위임장으로 적는다
  const proof =
    relation === 'SELF'
      ? null
      : relation === 'DELEGATE'
        ? 'POWER_OF_ATTORNEY'
        : text(body['representativeProof']);
  refuseIdNumber('identityCheck', text(body['identityCheck']));
  refuseIdNumber('representativeProofNote', text(body['representativeProofNote']));
  return {
    receivedOn,
    channel,
    kinds: [...new Set(kinds)],
    relation,
    requestDetail,
    identityCheck: text(body['identityCheck']),
    representativeProof: proof,
    representativeProofNote: proof === 'OTHER' ? text(body['representativeProofNote']) : null,
    subject: memberId === null ? null : `member:${String(memberId)}`,
    subjectRefs:
      memberId === null || refs.includes(`member:${String(memberId)}`)
        ? refs
        : [`member:${String(memberId)}`, ...refs],
    requesterName: text(body['requesterName']),
    requesterContact: text(body['requesterContact']),
    dueOn: plusDays(receivedOn, DEADLINE_DAYS),
  };
}

/** 결정·연기·통지할 수 있는 요구. 종결했거나, 보류에 이어졌는데 최고관리자가 아니면 409 */
function lockable(request: FakeRequest, host: PrivacyHost, body: Record<string, unknown>) {
  if (request.closedAt !== null) {
    throw conflict('종결한 요구는 수정할 수 없습니다. 새 요구로 접수해 주세요.');
  }
  if (request.holdId !== null && !host.superAdmin) {
    // 서버처럼 따로 된 code로 막고, 까닭(보류)은 드러내지 않는다
    throw new Problem(
      409,
      'super-admin-required',
      '이 요구는 최고관리자의 확인이 필요합니다. 최고관리자에게 처리를 요청해 주세요.',
    );
  }
  if (body['version'] !== request.version) {
    throw conflict('다른 곳에서 먼저 수정했습니다.');
  }
}

function touch(request: FakeRequest, now: number) {
  request.updatedByName = '김관리';
  request.updatedAt = new Date(now).toISOString();
  request.version += 1;
}

/** 이 묶음의 주소가 아니면 null */
export function routePrivacyRequests(
  state: PrivacyRequestsState,
  host: PrivacyHost,
  request: ContentRequest,
  ledger: FakeLedger,
): Reply | null {
  const { method, path, body, url } = request;
  if (path !== BASE && !path.startsWith(`${BASE}/`)) return null;
  const now = Date.now();
  const today = kstDate(now);
  const rest = path.slice(BASE.length);
  if (method === 'GET' && rest === '/profile') {
    return {
      status: 200,
      body: {
        deadlineDays: DEADLINE_DAYS,
        alertDaysBefore: ALERT_DAYS,
        refusalBases: REFUSAL_BASES,
        today,
        withdrawnContentTypes: [],
        contentLimit: 50,
        retentionYears: 3,
        verificationRequestsMax: 10,
      },
    };
  }
  const allow = (action: 'VIEW' | 'CREATE' | 'UPDATE') => {
    if (!host.can(MENU, action)) throw forbidden('이 작업을 할 권한이 없습니다.');
  };
  if (method === 'GET' && rest === '') {
    allow('VIEW');
    const filter = url.searchParams.get('state');
    const subject = url.searchParams.get('subject');
    const rows = state.requests
      .filter((each) => subject === null || each.subject === subject)
      .filter(
        (each) =>
          filter === null ||
          (filter === 'open'
            ? each.closedAt === null
            : filter !== 'closed' || each.closedAt !== null),
      )
      .sort((a, b) => b.receivedOn.localeCompare(a.receivedOn) || b.id - a.id)
      .map((each) => summary(each, host, today));
    return { status: 200, body: paged(rows, url) };
  }
  if (method === 'POST' && rest === '') {
    allow('CREATE');
    const entry = readEntry(body, today);
    const created: FakeRequest = {
      ...blank(state.nextId, now, entry.receivedOn),
      ...entry,
      // 회원 41번에게는 법적 보류가 걸려 있다(`fake-retention.ts`의 보류 1번)
      holdId: entry.subject === 'member:41' ? 1 : null,
    };
    state.nextId += 1;
    state.requests.push(created);
    return { status: 201, body: detail(created, host, today) };
  }
  const match = /^\/(\d+)(\/(defer|decision|notice|provisions|dismiss|close-unverified))?$/.exec(
    rest,
  );
  if (match === null) return null;
  const found = state.requests.find((each) => each.id === Number(match[1]));
  const action = match[3];
  // 열람 응답에 나갈 제공 현황: 고른 기록에 이어진 "보임" 행과 원본 명단에서 확인할 행. 숨김 행은 건수도 없다
  if (method === 'GET' && action === 'provisions') {
    allow('VIEW');
    if (found === undefined) throw notFound();
    const view = ledger.accessView(found.subjectRefs);
    return {
      status: 200,
      body: {
        requestId: found.id,
        ...view,
        unlisted: ledger.unlisted().map((item) => ({
          ...item,
          check:
            found.unlistedChecks.find((check) => check.provisionId === item.provisionId) ?? null,
        })),
        outsideContinuous: ledger.outsideContinuous().map((item) => ({
          ...item,
          check:
            found.recipientChecks.find((check) => check.recipientId === item.recipientId) ?? null,
        })),
      },
    };
  }
  if (method === 'GET' && action === undefined) {
    allow('VIEW');
    if (found === undefined) throw notFound();
    return { status: 200, body: detail(found, host, today) };
  }
  allow(method === 'PUT' || action !== undefined ? 'UPDATE' : 'VIEW');
  if (found === undefined) throw notFound();
  if (method === 'PUT' && action === undefined) {
    if (found.closedAt !== null) {
      throw conflict('종결한 요구는 수정할 수 없습니다. 새 요구로 접수해 주세요.');
    }
    if (body['version'] !== found.version) {
      throw conflict('다른 곳에서 먼저 수정했습니다.');
    }
    const entry = readEntry(body, today);
    // 결과를 정한 요구(취하함 말고)는 확인 방법·서류를 비울 수 없다(서버 PrivacyRequests.update와 같다)
    if (found.outcome !== null && found.outcome !== 'WITHDRAWN') {
      if (entry.identityCheck === null) {
        throw fieldError(
          'identityCheck',
          '결과를 정한 요구라 본인(대리인) 확인 방법을 비울 수 없습니다. 결과를 정할 때의 근거가 된 기록입니다. 수정할 내용이 있으면 수정해 주세요.',
        );
      }
      if (entry.relation !== 'SELF' && entry.representativeProof === null) {
        throw fieldError(
          'representativeProof',
          '대리인의 요구입니다. 대리권을 확인한 서류를 선택해 주세요. 결정하기 전에 꼭 있어야 합니다(시행령 제45조 제2항).',
        );
      }
    }
    // 처리 메모는 접수 고치기 화면에 없다: 비워 보내면 있던 메모를 둔다
    Object.assign(found, entry, { actionNote: text(body['actionNote']) ?? found.actionNote });
    touch(found, now);
    return { status: 200, body: detail(found, host, today) };
  }
  if (method !== 'POST') return null;
  // "요구가 아님": 홈페이지 접수이고 본인 확인·결정 전이면 지운다
  if (action === 'dismiss') {
    if (!dismissible(found)) {
      throw conflict('이 요구는 "요구가 아님"으로 삭제할 수 없습니다.');
    }
    if (body['version'] !== found.version) throw conflict('다른 곳에서 먼저 수정했습니다.');
    requireText(
      body['reason'],
      'dismissReason',
      '요구가 아니라고 판단한 사유를 500자 안으로 입력해 주세요.',
    );
    state.requests = state.requests.filter((each) => each !== found);
    return { status: 204 };
  }
  lockable(found, host, body);
  if (action === 'close-unverified') {
    closeUnverified(found, body, today, now);
    touch(found, now);
    return { status: 200, body: detail(found, host, today) };
  }
  if (action === 'defer') {
    if (!found.kinds.includes('ACCESS')) {
      throw conflict('연기는 열람 요구에만 할 수 있습니다(제35조 제3항).');
    }
    found.deferredReason = requireText(
      body['reason'],
      'deferredReason',
      '열람을 연기하는 사유를 500자 안으로 입력해 주세요.',
    );
    const notifiedOn = date(body['notifiedOn']);
    if (notifiedOn === null || notifiedOn > today || notifiedOn < found.receivedOn) {
      throw fieldError('deferredNotifiedOn', '연기를 알린 날을 입력해 주세요.');
    }
    found.deferredNotifiedOn = notifiedOn;
    found.objectionMethod = requireText(
      body['objectionMethod'],
      'objectionMethod',
      '이의제기 방법을 500자 안으로 입력해 주세요.',
    );
  } else if (action === 'decision') {
    // 취하함이면 확인 방법·서류는 선택이고 취하한 경로와 사유가 꼭 있다(서버 PrivacyRequests.decide와 같다)
    const withdrawing = body['outcome'] === 'WITHDRAWN';
    const identity = text(body['identityCheck']) ?? found.identityCheck;
    if (identity === null && !withdrawing) {
      throw fieldError(
        'identityCheck',
        '본인(대리인) 확인 방법을 500자 안으로 입력해 주세요. 본인이 아닌 사람에게 개인정보를 제공하지 않았음을 증명하는 기록입니다.',
      );
    }
    refuseIdNumber('identityCheck', identity);
    refuseIdNumber('representativeProofNote', text(body['representativeProofNote']));
    const proof =
      text(body['representativeProof']) ?? (withdrawing ? null : found.representativeProof);
    if (found.relation !== 'SELF' && proof === null && !withdrawing) {
      throw fieldError(
        'representativeProof',
        '대리인의 요구입니다. 대리권을 확인한 서류를 선택해 주세요. 결정하기 전에 꼭 있어야 합니다(시행령 제45조 제2항).',
      );
    }
    const outcome = requireText(body['outcome'], 'outcome', '처리 결과를 선택해 주세요.');
    if (outcome === 'UNVERIFIED') {
      throw fieldError(
        'outcome',
        '"본인(대리인) 확인이 되지 않아 처리하지 못함"은 결과 선택이 아니라 [확인되지 않아 종결]로 정합니다.',
      );
    }
    if (outcome === 'NO_DATA' && found.holdId !== null) {
      throw conflict(
        '법적 보류에 연결된 요구에는 "처리하는 정보가 없음"을 선택할 수 없습니다. 보류로 남긴 정보도 처리하는 정보입니다.',
      );
    }
    const refusing = outcome === 'PARTIAL' || outcome === 'REFUSED';
    const basis = refusing
      ? requireText(
          body['refusalBasis'],
          'refusalBasis',
          '거절하거나 일부를 제한한 법적 근거를 선택해 주세요.',
        )
      : null;
    const objection = text(body['objectionMethod']) ?? found.objectionMethod;
    if (refusing && objection === null) {
      throw fieldError('objectionMethod', '이의제기 방법을 500자 안으로 입력해 주세요.');
    }
    const action = text(body['actionNote']) ?? found.actionNote;
    if (withdrawing && action === null) {
      throw fieldError(
        'actionNote',
        '요구를 취하한 경로와 사유를 500자 안으로 입력해 주세요. 본인 확인 없이 종결하는 결과라, 다른 사람이 본인인 척 취하하지 않았는지 나중에 확인할 수 있게 남깁니다.',
      );
    }
    // 원본 명단 확인: 열람 요구를 거절·취하함이 아닌 결과로 정하면 기록 밖 행마다 꼭 있다
    const unlisted = ledger.unlisted();
    if (
      found.kinds.includes('ACCESS') &&
      outcome !== 'REFUSED' &&
      outcome !== 'WITHDRAWN' &&
      unlisted.length > 0
    ) {
      const given = Array.isArray(body['unlistedChecks'])
        ? (body['unlistedChecks'] as Record<string, unknown>[])
        : [];
      const checks = unlisted.map((item) => {
        const check = given.find((each) => each['provisionId'] === item.provisionId);
        if (check === undefined || typeof check['included'] !== 'boolean') {
          throw fieldError(
            'unlistedChecks',
            '원본 명단에서 확인할 제공마다 확인한 결과를 선택해 주세요.',
          );
        }
        return {
          provisionId: item.provisionId,
          recipientOrg: item.provision.recipient,
          included: check['included'],
          checkedByName: '김관리',
          checkedAt: new Date(now).toISOString(),
        };
      });
      found.unlistedChecks = checks;
    }
    // 계속 제공의 원본 확인: 사이트 밖 동의·기록 밖의 사람에게 계속 제공하는 항목마다 꼭 있다
    const outside = ledger.outsideContinuous();
    if (
      found.kinds.includes('ACCESS') &&
      outcome !== 'REFUSED' &&
      outcome !== 'WITHDRAWN' &&
      outside.length > 0
    ) {
      const given = Array.isArray(body['recipientChecks'])
        ? (body['recipientChecks'] as Record<string, unknown>[])
        : [];
      found.recipientChecks = outside.map((item) => {
        const check = given.find((each) => each['recipientId'] === item.recipientId);
        if (check === undefined || typeof check['included'] !== 'boolean') {
          throw fieldError(
            'recipientChecks',
            '원본에서 확인할 계속 제공마다 확인한 결과를 선택해 주세요.',
          );
        }
        return {
          recipientId: item.recipientId,
          recipientName: item.recipient,
          included: check['included'],
          checkedByName: '김관리',
          checkedAt: new Date(now).toISOString(),
        };
      });
    }
    found.identityCheck = identity;
    if (text(body['representativeProof']) !== null) {
      found.representativeProof = proof;
      found.representativeProofNote =
        proof === 'OTHER' ? text(body['representativeProofNote']) : null;
    }
    found.outcome = outcome;
    found.refusalBasis = basis;
    found.refusalNote = refusing ? text(body['refusalNote']) : null;
    found.objectionMethod = objection;
    found.actionNote = action;
  } else {
    if (found.outcome === null) {
      throw conflict('결과를 먼저 정해 주세요. 결과를 정한 뒤에 알린 날을 입력할 수 있습니다.');
    }
    const notifiedOn = date(body['notifiedOn']);
    if (notifiedOn === null || notifiedOn > today || notifiedOn < found.receivedOn) {
      throw fieldError(
        'notifiedOn',
        '결과를 알린 날을 입력해 주세요. 받은 날과 오늘 사이여야 합니다.',
      );
    }
    found.noticeMethod = requireText(
      body['method'],
      'noticeMethod',
      '결과를 알린 방법을 200자 안으로 입력해 주세요.',
    );
    found.notifiedOn = notifiedOn;
    found.closedAt = new Date(now).toISOString();
    // 공공기관이 아니므로 연락처 원문을 지운다
    found.requesterName = null;
    found.requesterContact = null;
  }
  touch(found, now);
  return { status: 200, body: detail(found, host, today) };
}

/**
 * 확인되지 않아 닫기 (서버 `PrivacyRequests.closeUnverified`와 같다): 결과를 정하지 않은 요구만, 확인을 요청한 기록
 * 하나 이상(받은 날과 오늘 사이), 사유, 이의제기 방법, 지금 닫는 사유, 안내 확인, 알린 날(마지막 요청과 오늘 사이)·방법
 */
function closeUnverified(
  found: FakeRequest,
  body: Record<string, unknown>,
  today: string,
  now: number,
) {
  if (found.outcome !== null) {
    throw conflict('결과를 이미 정한 요구는 확인되지 않아 종결할 수 없습니다.');
  }
  if (found.relation === 'SELF' && found.identityCheck !== null) {
    throw conflict('본인 확인 방법이 기록되어 있는 본인의 요구입니다.');
  }
  const given = Array.isArray(body['verificationRequests'])
    ? (body['verificationRequests'] as Record<string, unknown>[])
    : [];
  if (given.length === 0) {
    throw fieldError(
      'verificationRequests',
      '본인(대리인) 확인을 요청한 기록을 하나 이상 입력해 주세요.',
    );
  }
  const requests = given.map((item, index) => {
    const requestedOn = date(item['requestedOn']);
    if (requestedOn === null || requestedOn > today || requestedOn < found.receivedOn) {
      throw fieldError(
        `verificationRequests[${String(index)}].requestedOn`,
        '확인을 요청한 날을 입력해 주세요. 요구를 받은 날과 오늘 사이여야 합니다.',
      );
    }
    const channel = requireText(
      item['channel'],
      `verificationRequests[${String(index)}].channel`,
      '확인을 요청한 연락 경로를 선택해 주세요.',
    );
    const method = requireText(
      item['method'],
      `verificationRequests[${String(index)}].method`,
      '요청한 확인 방법을 200자 안으로 입력해 주세요.',
    );
    refuseIdNumber(`verificationRequests[${String(index)}].method`, method);
    return { requestedOn, channel, method };
  });
  requests.sort((left, right) => left.requestedOn.localeCompare(right.requestedOn));
  const reason = requireText(
    body['reason'],
    'unverifiedReason',
    '확인되지 않은 사유를 선택해 주세요.',
  );
  const objection = requireText(
    body['objectionMethod'],
    'objectionMethod',
    '이의제기 방법을 500자 안으로 입력해 주세요.',
  );
  const note = requireText(
    body['closingNote'],
    'closingNote',
    '지금 닫는 사유를 500자 안으로 입력해 주세요.',
  );
  if (body['acknowledged'] !== true) {
    throw fieldError('acknowledged', '안내를 읽고 확인란을 선택해 주세요.');
  }
  const latest = requests[requests.length - 1]?.requestedOn ?? found.receivedOn;
  const notifiedOn = date(body['notifiedOn']);
  if (notifiedOn === null || notifiedOn > today || notifiedOn < latest) {
    throw fieldError(
      'notifiedOn',
      '결과를 알린 날을 입력해 주세요. 마지막으로 확인을 요청한 날과 오늘 사이여야 합니다.',
    );
  }
  found.noticeMethod = requireText(
    body['noticeMethod'],
    'noticeMethod',
    '결과를 알린 방법을 200자 안으로 입력해 주세요.',
  );
  found.outcome = 'UNVERIFIED';
  found.unverifiedReason = reason;
  found.verificationRequests = requests;
  found.refusalBasis = null;
  found.refusalNote = null;
  found.objectionMethod = objection;
  found.actionNote = note;
  found.notifiedOn = notifiedOn;
  found.closedAt = new Date(now).toISOString();
  found.requesterName = null;
  found.requesterContact = null;
}
