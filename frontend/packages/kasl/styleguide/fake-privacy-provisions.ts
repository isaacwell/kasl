import type { ContentRequest } from './fake-content.ts';
import { existingRefs, groupRefs, kindLabelOf } from './fake-data-subjects.ts';
import {
  Problem,
  type Reply,
  conflict,
  fieldError,
  forbidden,
  notFound,
  paged,
} from './fake-http.ts';
import type { PrivacyHost } from './fake-privacy.ts';

/**
 * 가짜 제공 기록·대장(`/api/admin/privacy-provisions`). 화면의 흐름과 접근성을 보는 데만 쓴다. 서버의 검사는 백엔드 테스트가 본다.
 *
 * 처음 상태: 2호로 제공한 행(회원 한 명), 10호로 이용한 행(사이트 기록 밖의 사람), 법적 보류 1번에서 넘긴 영장 행,
 * 정기 제공 두 회차(회원 묶음, 첫 회차에는 그 뒤 파기된 사람이 하나 있다), 제공받는 자 목록의 회차 하나.
 * 대상 정보주체는 명단의 참조를 그대로 들고, 보일 때 지금 남은 참조로 지금 인원을 센다.
 * 공공기관만 쓸 수 있는 근거(제5~9호)는 공공기관을 지원하지 않으므로 화면의 선택지에 없다.
 *
 * 제공받는 자 목록: 회원 동의로 회차마다 제공하는 곳, 법령상 의무로 계속 제공하는 곳, 기록 밖의 사람에게 계속 제공하다 끝낸 곳.
 */

const DAY = 24 * 60 * 60 * 1000;
const ADMIN = '김관리';
/** 제18조 제2항의 호와 공공기관 전용 호 */
const A18_ITEMS = [1, 2, 3, 5, 6, 7, 8, 9, 10];
const A18_PUBLIC_ONLY = new Set([5, 6, 7, 8, 9]);
/** 제17조 제1항 제2호로 제공할 수 있는 제15조 제1항의 호(4호 계약은 고를 수 없는 줄로만 보인다) */
const A15_ITEMS = [2, 3, 5, 6, 7];
const A15_PUBLIC_ONLY = new Set([3]);
const A17_4_FACTORS = ['relevance', 'predictability', 'harm', 'safeguards'];

type Article = 'WARRANT' | 'A17_1_1' | 'A17_1_2' | 'A17_4' | 'A18_2';

/** 서버 프로필의 근거 줄(`ProvisionLedgerController.profile`과 같은 차례) */
function profileBases() {
  const line = (
    article: Article,
    item: number | null,
    fields: { publicOnly?: boolean; contract?: boolean; judgementFields?: string[] } = {},
  ) => ({
    article,
    item,
    publicOnly: fields.publicOnly ?? false,
    contract: fields.contract ?? false,
    selectable: !(fields.publicOnly ?? false) && !(fields.contract ?? false),
    listOnly: article === 'A17_1_1' || article === 'A17_1_2' || article === 'A17_4',
    noteRequired: (article === 'A18_2' || article === 'A17_1_2') && item === 2,
    judgementFields: fields.judgementFields ?? [],
  });
  return [
    line('WARRANT', null),
    line('A17_1_1', null),
    ...A15_ITEMS.flatMap((item) => [
      line('A17_1_2', item, {
        publicOnly: A15_PUBLIC_ONLY.has(item),
        judgementFields: item === 6 ? ['legitimateInterest'] : [],
      }),
      ...(item === 3 ? [line('A17_1_2', 4, { contract: true })] : []),
    ]),
    line('A17_4', null, { judgementFields: A17_4_FACTORS }),
    ...A18_ITEMS.map((item) => line('A18_2', item, { publicOnly: A18_PUBLIC_ONLY.has(item) })),
  ];
}

/** 제공받는 자 목록의 항목(서버 `ProvisionRecipient`) */
type Recipient = Record<string, unknown> & {
  id: number;
  version: number;
  revision: number;
  name: string;
  basisArticle: Article;
  basisItem: number | null;
  subjectType: string | null;
  consentSource: 'MEMBER_ITEM' | 'OUTSIDE' | null;
  delivery: 'PER_ROUND' | 'CONTINUOUS';
  startedOn: string;
  endedOn: string | null;
};

/** 대상 정보주체 하나. `subjectRefs`는 등록 때 고정한 명단이다 */
interface FakeScope {
  id: number;
  method: 'PICKED' | 'GROUP' | 'UNLISTED';
  subjectType: string | null;
  subjectRefs: string[];
  condition: Record<string, string>;
  conditionSummary: string | null;
  asOf: string | null;
  description: string | null;
  sourceLocation: string | null;
  countAtRecord: number | null;
}

type Row = Record<string, unknown> & {
  id: number;
  version: number;
  scopes: FakeScope[];
  seriesOf: number | null;
};

let nextScopeId = 100;

function scope(fields: Partial<FakeScope> & Pick<FakeScope, 'method'>): FakeScope {
  nextScopeId += 1;
  return {
    id: nextScopeId,
    subjectType: null,
    subjectRefs: [],
    condition: {},
    conditionSummary: null,
    asOf: null,
    description: null,
    sourceLocation: null,
    countAtRecord: fields.subjectRefs?.length ?? null,
    ...fields,
  };
}

export interface PrivacyProvisionsState {
  now: number;
  rows: Row[];
  nextId: number;
  recipients: Recipient[];
  nextRecipientId: number;
}

/** 한국 날짜 (`YYYY-MM-DD`) */
function kstDate(at: number): string {
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Seoul' }).format(new Date(at));
}

function row(id: number, now: number, fields: Record<string, unknown>): Row {
  return {
    id,
    holdId: null,
    requestedOn: null,
    requester: null,
    useType: 'THIRD_PARTY',
    status: 'PROVIDED',
    requestType: null,
    recipientOrg: '',
    recipientContact: null,
    purpose: '',
    basisArticle: 'A18_2',
    basisItem: 2,
    basisJudgement: {},
    legalBasisNote: null,
    recipientId: null,
    recipientRevision: null,
    items: '',
    providedOn: null,
    periodNote: null,
    form: null,
    limitationRequest: null,
    scopes: [],
    seriesOf: null,
    visibility: null,
    hiddenBasis: null,
    choiceReason: null,
    createdByName: ADMIN,
    createdAt: new Date(now).toISOString(),
    updatedByName: null,
    updatedAt: null,
    version: 0,
    ...fields,
  };
}

/** 정렬용 제공한 날(없으면 빈 글) */
function dayOf(each: Row): string {
  return typeof each['providedOn'] === 'string' ? each['providedOn'] : '';
}

export function createPrivacyProvisions(now: number): PrivacyProvisionsState {
  const day = (days: number) => kstDate(now + days * DAY);
  const at = (days: number) => new Date(now + days * DAY).toISOString();
  return {
    now,
    rows: [
      row(1, now, {
        useType: 'THIRD_PARTY',
        recipientOrg: '시험시 복지정책과',
        recipientContact: '복지정책과 이담당 02-000-0000',
        purpose: '긴급 복지 지원 대상 확인',
        basisArticle: 'A18_2',
        basisItem: 2,
        legalBasisNote: '긴급복지지원법 제7조',
        items: '이름, 주소 (1명)',
        providedOn: day(-5),
        limitationRequest: '지원 확인 목적 외 이용 금지, 확인 뒤 파기를 문서로 요청',
        scopes: [scope({ method: 'PICKED', subjectType: 'member', subjectRefs: ['member:41'] })],
        visibility: 'SHOWN',
        choiceReason: '본인이 알아도 되는 제공',
        createdAt: at(-5),
        version: 1,
      }),
      row(2, now, {
        useType: 'PURPOSE_OUT_USE',
        recipientOrg: '시험시 보건소',
        purpose: '감염병 역학조사',
        basisArticle: 'A18_2',
        basisItem: 10,
        items: '방문 기록 (12명)',
        providedOn: day(-20),
        limitationRequest: '역학조사 목적 외 이용 금지를 문서로 요청',
        scopes: [
          scope({
            method: 'UNLISTED',
            description: '가을 행사 현장 참가자(종이 명부)',
            sourceLocation: '총무팀 문서함의 행사 참가 명부',
            countAtRecord: 12,
          }),
        ],
        visibility: 'SHOWN',
        choiceReason: '공중위생을 위한 이용',
        createdAt: at(-20),
      }),
      row(3, now, {
        holdId: 1,
        requestedOn: day(-40),
        requester: '시험경찰서 수사과',
        requestType: 'WARRANT',
        recipientOrg: '시험경찰서 수사과',
        purpose: '수사기관 요청',
        basisArticle: 'WARRANT',
        basisItem: null,
        items: '글 3건과 접속 기록',
        providedOn: day(-38),
        scopes: [scope({ method: 'PICKED', subjectType: 'member', subjectRefs: ['member:41'] })],
        visibility: 'HIDDEN',
        hiddenBasis: '수사기관의 비밀유지 요청',
        choiceReason: '수사 중',
        createdAt: at(-38),
      }),
      row(4, now, {
        recipientOrg: '시험시 체육회',
        purpose: '회원 대상 체육 행사 보험 가입',
        basisArticle: 'A18_2',
        basisItem: 1,
        items: '이름, 생년월일',
        providedOn: day(-60),
        periodNote: '분기마다',
        limitationRequest: '보험 가입 목적 외 이용 금지, 가입 뒤 파기를 문서로 요청',
        visibility: 'SHOWN',
        choiceReason: '본인의 별도 동의',
        scopes: [
          scope({
            method: 'GROUP',
            subjectType: 'member',
            condition: { status: 'ACTIVE' },
            conditionSummary: `회원(상태 활성), ${day(-60)} 기준`,
            asOf: day(-60),
            subjectRefs: ['member:1', 'member:9001'],
          }),
        ],
        seriesOf: 4,
        createdAt: at(-60),
      }),
      row(5, now, {
        recipientOrg: '시험시 체육회',
        purpose: '회원 대상 체육 행사 보험 가입',
        basisArticle: 'A18_2',
        basisItem: 1,
        items: '이름, 생년월일',
        providedOn: day(-2),
        periodNote: '분기마다',
        limitationRequest: '보험 가입 목적 외 이용 금지, 가입 뒤 파기를 문서로 요청',
        visibility: 'SHOWN',
        choiceReason: '본인의 별도 동의',
        scopes: [
          scope({
            method: 'GROUP',
            subjectType: 'member',
            condition: { status: 'ACTIVE' },
            conditionSummary: `회원(상태 활성), ${day(-2)} 기준`,
            asOf: day(-2),
            subjectRefs: ['member:1'],
          }),
        ],
        seriesOf: 4,
        createdAt: at(-2),
      }),
      row(6, now, {
        recipientId: 1,
        recipientRevision: 1,
        basisArticle: 'A17_1_1',
        basisItem: null,
        recipientOrg: '데모손해보험',
        recipientContact: '고객지원팀 1588-0000',
        purpose: '회원 대상 상해보험 가입',
        items: '이름, 생년월일, 휴대전화번호',
        providedOn: day(-10),
        visibility: 'SHOWN',
        scopes: [scope({ method: 'PICKED', subjectType: 'member', subjectRefs: ['member:41'] })],
        createdAt: at(-10),
      }),
    ],
    nextId: 7,
    recipients: [
      recipient(1, now, {
        name: '데모손해보험',
        contact: '고객지원팀 1588-0000',
        purpose: '회원 대상 상해보험 가입',
        items: '이름, 생년월일, 휴대전화번호',
        recipientRetention: '보험 계약 종료 뒤 5년',
        basisArticle: 'A17_1_1',
        consentSource: 'MEMBER_ITEM',
        refusalDisadvantage: null,
        basisReason: '회원이 원할 때만 보험에 가입하므로 동의를 받는다',
        subjectType: 'member',
        delivery: 'PER_ROUND',
        deliveryReason: '분기마다 가입 명단을 보낸다',
        startedOn: day(-90),
        createdAt: at(-90),
      }),
      recipient(2, now, {
        name: '시험시 자원봉사센터',
        contact: '봉사관리팀 02-000-1111',
        purpose: '자원봉사 활동 실적 관리',
        items: '이름, 봉사 시간',
        basisArticle: 'A17_1_2',
        basisItem: 2,
        legalBasisNote: '자원봉사활동 기본법',
        basisReason: '법령상 의무로 모은 봉사 실적을 그 목적 범위에서 보낸다',
        subjectType: 'member',
        delivery: 'CONTINUOUS',
        deliveryReason: '실적 관리 시스템으로 날마다 연계한다',
        startedOn: day(-200),
        createdAt: at(-200),
      }),
      recipient(3, now, {
        name: '시험 문화재단',
        purpose: '공동 행사 참가자 안내',
        items: '이름, 연락처',
        basisArticle: 'A17_4',
        basisJudgement: {
          relevance: '행사 참가 안내라는 처음 목적과 같다',
          predictability: '신청서에 공동 주최를 적었다',
          harm: '안내 외에 쓰지 않는다',
          safeguards: '암호화한 파일로 보낸다',
        },
        basisReason: '공동 주최 행사의 안내에 필요하다',
        subjectType: null,
        delivery: 'CONTINUOUS',
        deliveryReason: '행사 기간 동안 명단을 공유한다',
        startedOn: day(-150),
        endedOn: day(-30),
        endReason: '행사 종료',
        createdAt: at(-150),
      }),
    ],
    nextRecipientId: 4,
  };
}

function recipient(id: number, now: number, fields: Record<string, unknown>): Recipient {
  return {
    id,
    name: '',
    contact: null,
    purpose: '',
    items: '',
    recipientRetention: null,
    basisArticle: 'A17_1_1',
    basisItem: null,
    basisJudgement: {},
    legalBasisNote: null,
    consentSource: null,
    consentOutsideNote: null,
    refusalDisadvantage: null,
    basisReason: '',
    subjectType: null,
    delivery: 'PER_ROUND',
    deliveryReason: '',
    overseas: false,
    visibility: 'SHOWN',
    hiddenBasis: null,
    startedOn: kstDate(now),
    endedOn: null,
    endReason: null,
    revision: 1,
    createdByName: ADMIN,
    createdAt: new Date(now).toISOString(),
    updatedByName: null,
    updatedAt: null,
    version: 0,
    ...fields,
  };
}

const PROVISIONS = '/api/admin/privacy-provisions';

const text = (value: unknown): string | null =>
  typeof value === 'string' && value.trim() !== '' ? value.trim() : null;

/** 화면이 보낸 대상 정보주체를 검사하고 명단을 고정한다(서버 `ProvisionLedger.checkScopes`를 흉내 낸다) */
function applyScopes(target: Row, raw: unknown, host: PrivacyHost) {
  const list = Array.isArray(raw) ? (raw as Record<string, unknown>[]) : [];
  if (list.length === 0) throw fieldError('scopes', '대상 정보주체를 하나 이상 추가해 주세요.');
  if (list.length > 10) throw fieldError('scopes', '대상 정보주체는 10개까지 추가할 수 있습니다.');
  const today = kstDate(Date.now());
  const next: FakeScope[] = list.map((form, index) => {
    const field = `scopes[${String(index)}].`;
    const old = target.scopes.find((each) => each.id === form['id']);
    if (form['id'] !== undefined && form['id'] !== null && old === undefined) {
      throw fieldError(`${field}id`, '없는 대상 정보주체입니다.');
    }
    // 묶음은 고치지 않는다(명단 다시 만들기로만)
    if (old?.method === 'GROUP') return old;
    const method = old?.method ?? form['method'];
    if (method !== 'PICKED' && method !== 'GROUP' && method !== 'UNLISTED') {
      throw fieldError(`${field}method`, '고르는 방법을 선택해 주세요. 기본값은 없습니다.');
    }
    const type = old?.subjectType ?? text(form['subjectType']);
    if (method === 'UNLISTED') {
      const description = text(form['description']);
      const sourceLocation = text(form['sourceLocation']);
      if (description === null)
        throw fieldError(`${field}description`, '누구인지 설명을 입력해 주세요.');
      if (sourceLocation === null) {
        throw fieldError(`${field}sourceLocation`, '원본 명단이 있는 곳을 입력해 주세요.');
      }
      const approx = typeof form['approxCount'] === 'number' ? form['approxCount'] : null;
      return {
        ...(old ?? scope({ method })),
        description,
        sourceLocation,
        countAtRecord: approx,
      };
    }
    if (type === null) throw fieldError(`${field}subjectType`, '정보주체 종류를 선택해 주세요.');
    if (method === 'PICKED') {
      const refs = Array.isArray(form['subjectRefs'])
        ? (form['subjectRefs'] as unknown[]).filter((ref): ref is string => typeof ref === 'string')
        : [];
      if (refs.length === 0) {
        throw fieldError(`${field}subjectRefs`, '제공한 정보주체를 한 명 이상 선택해 주세요.');
      }
      if (refs.some((ref) => !ref.startsWith(`${type}:`))) {
        throw fieldError(`${field}subjectRefs`, '구역의 종류와 다른 기록입니다.');
      }
      const fresh = refs.filter((ref) => !(old?.subjectRefs ?? []).includes(ref));
      if (existingRefs(host.subjects, fresh).length !== fresh.length) {
        throw fieldError(`${field}subjectRefs`, '없는 기록이 있습니다.');
      }
      return {
        ...(old ?? scope({ method, subjectType: type })),
        subjectRefs: refs,
        countAtRecord: refs.length,
      };
    }
    const asOf = text(form['asOf']);
    if (asOf === null || asOf > today) {
      throw fieldError(`${field}asOf`, '명단 기준일을 오늘이거나 그 전의 날로 입력해 주세요.');
    }
    const condition = (form['condition'] ?? {}) as Record<string, string>;
    const refs = groupRefs(host.subjects, type, condition, asOf);
    if (refs === null) throw fieldError(`${field}subjectType`, '묶음으로 고를 수 없는 종류입니다.');
    if (typeof form['confirmedCount'] !== 'number') {
      throw fieldError(`${field}confirmedCount`, '인원을 미리 보고 확인해 주세요.');
    }
    if (form['confirmedCount'] !== refs.length) {
      throw new Problem(
        409,
        'group-count-changed',
        `확인한 뒤에 명단이 변경되었습니다(지금 ${String(refs.length)}명).`,
      );
    }
    const parts = Object.entries(condition).filter(([, value]) => value !== '');
    return scope({
      method,
      subjectType: type,
      condition,
      conditionSummary: `${kindLabelOf(host.subjects, type)}${
        parts.length === 0 ? ' 전체' : `(${parts.map(([, value]) => value).join(', ')})`
      }, ${asOf} 기준`,
      asOf,
      subjectRefs: refs,
    });
  });
  target.scopes = next;
}

/** 화면이 보낸 칸을 행에 옮긴다 */
function applyForm(
  target: Row,
  body: Record<string, unknown>,
  host: PrivacyHost,
  state: PrivacyProvisionsState,
) {
  const recipientId = typeof body['recipientId'] === 'number' ? body['recipientId'] : null;
  const roundOf = (target['recipientId'] as number | null) ?? recipientId;
  if (roundOf !== null) {
    applyRound(target, body, host, state, roundOf);
    return;
  }
  const article = body['basisArticle'];
  const item = typeof body['basisItem'] === 'number' ? body['basisItem'] : null;
  if (article === 'A17_1_1' || article === 'A17_1_2' || article === 'A17_4') {
    throw fieldError(
      'basisArticle',
      '제17조의 제공은 제공받는 자 목록에 등록하고 그 회차로 적어 주세요.',
    );
  }
  if (body['status'] === 'WARRANT_REQUESTED' && body['requestType'] !== 'VOLUNTARY') {
    throw fieldError(
      'status',
      '영장을 요구한 기록은 수사기관이 영장 없이 요청했을 때(임의제출)만 남깁니다. 요청의 종류를 확인하거나 거절로 선택해 주세요.',
    );
  }
  const provided = body['status'] === 'PROVIDED';
  if (
    !provided &&
    [article, item, text(body['legalBasisNote'])].some((part) => (part ?? null) !== null)
  ) {
    throw fieldError(
      'basisArticle',
      '제공하지 않은 요청에는 법적 근거를 적지 않습니다. 처리 상태를 확인해 주세요.',
    );
  }
  if (provided && article !== 'WARRANT' && article !== 'A18_2') {
    throw fieldError('basisArticle', '법적 근거를 선택해 주세요.');
  }
  if (article === 'A18_2' && (item === null || !A18_ITEMS.includes(item))) {
    throw fieldError('basisItem', '법적 근거(제18조 제2항의 호)를 선택해 주세요.');
  }
  if (article === 'A18_2' && item !== null && A18_PUBLIC_ONLY.has(item)) {
    throw fieldError(
      'basisItem',
      '선택한 근거(제18조 제2항 제5호부터 제9호)는 공공기관만 적용할 수 있습니다.',
    );
  }
  if (text(body['recipientOrg']) === null) {
    throw fieldError('recipientOrg', '이용한 부서나 제공받는 기관을 입력해 주세요.');
  }
  applyScopes(target, body['scopes'], host);
  Object.assign(target, {
    requestedOn: body['requestedOn'] ?? null,
    requester: text(body['requester']),
    useType: body['useType'],
    status: body['status'],
    requestType: body['requestType'] ?? null,
    recipientOrg: text(body['recipientOrg']),
    recipientContact: text(body['recipientContact']),
    purpose: text(body['purpose']),
    basisArticle: provided ? article : null,
    basisItem: article === 'A18_2' ? item : null,
    legalBasisNote: text(body['legalBasisNote']),
    items: text(body['items']),
    providedOn: provided ? (body['providedOn'] ?? null) : null,
    periodNote: text(body['periodNote']),
    form: text(body['form']),
    limitationRequest: text(body['limitationRequest']),
    visibility: provided ? (body['visibility'] ?? null) : null,
    hiddenBasis: text(body['hiddenBasis']),
    choiceReason: text(body['choiceReason']),
  });
}

/** 목록 항목의 회차: 받는 자·목적·항목·근거·열람 표시는 항목에서 복사한다(서버 `ProvisionLedger`의 회차) */
function applyRound(
  target: Row,
  body: Record<string, unknown>,
  host: PrivacyHost,
  state: PrivacyProvisionsState,
  recipientId: number,
) {
  const source = state.recipients.find((each) => each.id === recipientId);
  if (source === undefined)
    throw fieldError('recipientId', '제공받는 자 목록의 항목을 찾을 수 없습니다.');
  const providedOn = text(body['providedOn']);
  if (providedOn === null) throw fieldError('providedOn', '제공한 날을 입력해 주세요.');
  if (providedOn < source.startedOn || (source.endedOn !== null && providedOn > source.endedOn)) {
    throw fieldError('providedOn', '제공한 날은 그 항목의 시작일과 끝난 날 사이여야 합니다.');
  }
  if (source.basisArticle === 'A18_2' && text(body['limitationRequest']) === null) {
    throw fieldError(
      'limitationRequest',
      '받는 자에게 요청한 이용 제한이나 안전성 확보 조치를 입력해 주세요.',
    );
  }
  applyScopes(target, body['scopes'], host);
  Object.assign(target, {
    recipientId: source.id,
    recipientRevision: source.revision,
    requestType: null,
    requestedOn: null,
    requester: null,
    useType: 'THIRD_PARTY',
    status: 'PROVIDED',
    recipientOrg: source.name,
    recipientContact: source['contact'] ?? null,
    purpose: source['purpose'],
    items: source['items'],
    basisArticle: source.basisArticle,
    basisItem: source.basisItem,
    basisJudgement: source['basisJudgement'],
    legalBasisNote: source['legalBasisNote'] ?? null,
    visibility: source['visibility'],
    hiddenBasis: source['hiddenBasis'] ?? null,
    choiceReason: null,
    providedOn,
    periodNote: text(body['periodNote']),
    form: text(body['form']),
    limitationRequest: text(body['limitationRequest']),
  });
}

/** 화면에 보이는 행: 구역마다 지금 남은 명단과 지금 인원 */
export function provisionView(target: Row, host: PrivacyHost) {
  return {
    ...target,
    scopes: target.scopes.map((each) => {
      const now = existingRefs(host.subjects, each.subjectRefs);
      return {
        ...each,
        subjectRefs: each.method === 'GROUP' ? [] : now,
        countNow: each.method === 'UNLISTED' ? 0 : now.length,
      };
    }),
  };
}

/** 이 묶음의 주소가 아니면 null */
export function routePrivacyProvisions(
  state: PrivacyProvisionsState,
  host: PrivacyHost,
  request: ContentRequest,
): Reply | null {
  const { path } = request;
  if (path === PROVISIONS || path.startsWith(`${PROVISIONS}/`)) {
    if (!host.superAdmin) throw forbidden('최고관리자만 할 수 있습니다.');
    host.requireReauth();
    return routeLedger(state, host, request);
  }
  return null;
}

function routeLedger(
  state: PrivacyProvisionsState,
  host: PrivacyHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  const now = Date.now();
  const rest = path.slice(PROVISIONS.length);
  if (method === 'GET' && rest === '/profile') {
    return {
      status: 200,
      body: {
        bases: profileBases(),
        consentKinds: ['member'],
        today: kstDate(now),
        retentionYears: 3,
      },
    };
  }
  if (rest === '/recipients' || rest.startsWith('/recipients/')) {
    return routeRecipients(state, request, rest.slice('/recipients'.length));
  }
  if (method === 'GET' && rest === '/notice-review') {
    return { status: 200, body: noticeReview(state, now) };
  }
  if (method === 'GET' && rest === '') {
    const sorted = [...state.rows].sort(
      (a, b) => String(b['createdAt']).localeCompare(String(a['createdAt'])) || b.id - a.id,
    );
    return {
      status: 200,
      body: paged(
        sorted.map((each) => provisionView(each, host)),
        url,
      ),
    };
  }
  if (method === 'GET' && rest === '/export') {
    if (text(url.searchParams.get('reason')) === null) {
      throw fieldError(
        'reason',
        '다운로드 사유를 500자 안으로 입력해 주세요. 감사 로그에 남습니다.',
      );
    }
    const from = url.searchParams.get('from') ?? '';
    const to = url.searchParams.get('to') ?? '';
    const lines = [
      '번호,구분,처리,이용 부서·제공받는 기관,목적,법적 근거,항목과 범위,이용·제공한 날,대상 정보주체',
      ...state.rows.map((each) =>
        [
          each.id,
          each['useType'],
          each['status'],
          each['recipientOrg'],
          each['purpose'],
          each['basisArticle'] === null
            ? '해당 없음(제공하지 않음)'
            : [each['basisArticle'], each['basisItem']]
                .filter((part): part is string | number => part !== null)
                .join(' '),
          each['items'],
          each['providedOn'] ?? '',
          each.scopes
            .map((part) =>
              part.method === 'UNLISTED'
                ? `기록 밖의 사람: ${part.description ?? ''}`
                : `${part.method === 'GROUP' ? (part.conditionSummary ?? '') : kindLabelOf(host.subjects, part.subjectType ?? '')} ${String(existingRefs(host.subjects, part.subjectRefs).length)}명`,
            )
            .join(' / '),
        ]
          .map((value) => `"${String(value).replaceAll('"', '""')}"`)
          .join(','),
      ),
    ];
    return {
      status: 200,
      raw: { contentType: 'text/csv; charset=UTF-8', data: `\uFEFF${lines.join('\r\n')}\r\n` },
      headers: {
        'Content-Disposition': `attachment; filename="privacy-provisions-${from}-${to}.csv"`,
      },
    };
  }
  if (method === 'POST' && rest === '') {
    const created = row(state.nextId, now, {});
    applyForm(created, body, host, state);
    const seriesOf = typeof body['seriesOf'] === 'number' ? body['seriesOf'] : null;
    if (seriesOf !== null) {
      const first = state.rows.find((each) => each.id === seriesOf);
      if (first === undefined) throw fieldError('seriesOf', '이을 회차를 찾을 수 없습니다.');
      created.seriesOf = first.seriesOf ?? first.id;
      first.seriesOf ??= first.id;
    }
    state.nextId += 1;
    state.rows.push(created);
    return { status: 201, body: provisionView(created, host) };
  }
  const item = /^\/(\d+)(\/series|\/next|\/scopes\/(\d+)\/rebuild)?$/.exec(rest);
  if (item === null) return null;
  const found = state.rows.find((each) => each.id === Number(item[1]));
  if (found === undefined) throw notFound();
  const tail = item[2];
  if (method === 'GET' && tail === '/series') {
    const head = found.seriesOf ?? found.id;
    const items = state.rows
      .filter((each) => each.id === found.id || (found.seriesOf !== null && each.seriesOf === head))
      .sort((a, b) => dayOf(a).localeCompare(dayOf(b)) || a.id - b.id)
      .map((each) => ({ id: each.id, providedOn: each['providedOn'] ?? null }));
    return { status: 200, body: { items } };
  }
  if (method === 'GET' && tail === '/next') {
    return {
      status: 200,
      body: {
        useType: found['useType'],
        status: found['status'],
        requestType: found['requestType'],
        recipientOrg: found['recipientOrg'],
        recipientContact: found['recipientContact'],
        purpose: found['purpose'],
        basisArticle: found['basisArticle'],
        basisItem: found['basisItem'],
        recipientId: found['recipientId'],
        legalBasisNote: found['legalBasisNote'],
        items: found['items'],
        providedOn: null,
        periodNote: found['periodNote'],
        form: found['form'],
        limitationRequest: found['limitationRequest'],
        visibility: found['visibility'],
        hiddenBasis: found['hiddenBasis'],
        choiceReason: found['choiceReason'],
        seriesOf: found.seriesOf ?? found.id,
        scopes: found.scopes.map((each) => ({
          method: each.method,
          subjectType: each.subjectType,
          subjectRefs:
            each.method === 'PICKED' ? existingRefs(host.subjects, each.subjectRefs) : null,
          condition: each.method === 'GROUP' ? each.condition : null,
          asOf: null,
          confirmedCount: null,
          description: each.description,
          sourceLocation: each.sourceLocation,
          approxCount: each.method === 'UNLISTED' ? each.countAtRecord : null,
        })),
        version: 0,
      },
    };
  }
  if (method === 'POST' && item[3] !== undefined) {
    const target = found.scopes.find((each) => each.id === Number(item[3]));
    if (target === undefined) throw notFound();
    if (target.method !== 'GROUP')
      throw fieldError('scopeId', '묶음 구역만 다시 만들 수 있습니다.');
    if (body['version'] !== found.version) throw conflict('다른 곳에서 먼저 수정했습니다.');
    if (text(body['reason']) === null) throw fieldError('reason', '사유를 입력해 주세요.');
    const probe: Row = { ...found, scopes: [] };
    applyScopes(
      probe,
      [
        {
          method: 'GROUP',
          subjectType: target.subjectType,
          condition: body['condition'] ?? target.condition,
          asOf: body['asOf'],
          confirmedCount: body['confirmedCount'],
        },
      ],
      host,
    );
    const rebuilt = probe.scopes[0];
    if (rebuilt !== undefined) Object.assign(target, { ...rebuilt, id: target.id });
    found.version += 1;
    found['updatedByName'] = ADMIN;
    found['updatedAt'] = new Date(now).toISOString();
    return { status: 200, body: provisionView(found, host) };
  }
  if (tail !== undefined) return null;
  if (method === 'GET') return { status: 200, body: provisionView(found, host) };
  if (method !== 'PUT') return null;
  if (body['version'] !== found.version) {
    throw conflict('다른 곳에서 먼저 수정했습니다.');
  }
  if (text(body['reason']) === null) {
    throw fieldError('reason', '수정 사유를 입력해 주세요. 감사 로그에 남습니다.');
  }
  applyForm(found, body, host, state);
  found.version += 1;
  found['updatedByName'] = ADMIN;
  found['updatedAt'] = new Date(now).toISOString();
  return { status: 200, body: provisionView(found, host) };
}

/** 정보주체 요구가 읽는 대장: "보임"으로 제공(이용)한 행만 */
export interface FakeLedger {
  /** 고른 기록에 이어진 행을 제3자 제공과 추가로 이용한 목적으로 나눈다 */
  accessView: (refs: readonly string[]) => {
    thirdParty: ReturnType<typeof accessItem>[];
    additionalUses: ReturnType<typeof accessItem>[];
    continuous: ReturnType<typeof continuousItem>[];
  };
  /** 원본에서 확인할 계속 제공(사이트 밖 동의, 기록 밖의 사람) */
  outsideContinuous: () => (Omit<
    ReturnType<typeof continuousItem>,
    'consentPeriods' | 'recipientRetention'
  > & {
    consentOutsideNote: string | null;
  })[];
  /** 사이트 기록 밖의 사람 구역이 있는 행(원본 명단에서 확인할 것) */
  unlisted: () => {
    provisionId: number;
    useType: string;
    provision: ReturnType<typeof accessItem>;
    sources: { description: string; sourceLocation: string }[];
  }[];
}

function accessItem(target: Row) {
  return {
    providedOn: (target['providedOn'] as string | null) ?? null,
    recipient: String(target['recipientOrg']),
    purpose: String(target['purpose']),
    items: String(target['items']),
    basisArticle: target['basisArticle'] as Article,
    basisItem: target['basisItem'] as number | null,
  };
}

/** 계속 제공 한 줄(정보주체 요구의 열람·회원 내 정보, 서버 `ContinuousProvision`) */
function continuousItem(each: Recipient) {
  return {
    recipientId: each.id,
    recipient: each.name,
    purpose: String(each['purpose']),
    items: String(each['items']),
    basisArticle: each.basisArticle,
    basisItem: each.basisItem,
    recipientRetention: (each['recipientRetention'] as string | null) ?? null,
    startedOn: each.startedOn,
    endedOn: each.endedOn,
    consentPeriods: [] as { version: string; agreedAt: string; withdrawnAt: string | null }[],
  };
}

export function fakeLedger(state: PrivacyProvisionsState, host: PrivacyHost): FakeLedger {
  const shown = () =>
    state.rows
      .filter((each) => each['status'] === 'PROVIDED' && each['visibility'] === 'SHOWN')
      .sort((a, b) => String(b['providedOn']).localeCompare(String(a['providedOn'])));
  return {
    accessView: (refs) => {
      const linked = shown().filter((each) =>
        each.scopes.some(
          (part) =>
            part.method !== 'UNLISTED' &&
            existingRefs(host.subjects, part.subjectRefs).some((ref) => refs.includes(ref)),
        ),
      );
      const types = new Set(refs.map((ref) => ref.split(':')[0]));
      return {
        thirdParty: linked.filter((each) => each['useType'] === 'THIRD_PARTY').map(accessItem),
        additionalUses: linked
          .filter((each) => each['useType'] === 'PURPOSE_OUT_USE')
          .map(accessItem),
        continuous: state.recipients
          .filter(
            (each) =>
              each.delivery === 'CONTINUOUS' &&
              each['visibility'] === 'SHOWN' &&
              each.subjectType !== null &&
              each.consentSource !== 'OUTSIDE' &&
              types.has(each.subjectType),
          )
          .map(continuousItem),
      };
    },
    outsideContinuous: () =>
      state.recipients
        .filter(
          (each) =>
            each.delivery === 'CONTINUOUS' &&
            each['visibility'] === 'SHOWN' &&
            (each.subjectType === null || each.consentSource === 'OUTSIDE'),
        )
        .map((each) => {
          const {
            consentPeriods: _periods,
            recipientRetention: _retention,
            ...line
          } = continuousItem(each);
          return {
            ...line,
            consentOutsideNote: (each['consentOutsideNote'] as string | null) ?? null,
          };
        }),
    unlisted: () =>
      shown()
        .filter((each) => each.scopes.some((part) => part.method === 'UNLISTED'))
        .map((each) => ({
          provisionId: each.id,
          useType: String(each['useType']),
          provision: accessItem(each),
          sources: each.scopes
            .filter((part) => part.method === 'UNLISTED')
            .map((part) => ({
              description: part.description ?? '',
              sourceLocation: part.sourceLocation ?? '',
            })),
        })),
  };
}

/** 제공받는 자 목록(`/recipients`): 목록, 한 항목, 등록, 고치기(사유), 끝내기 */
function routeRecipients(
  state: PrivacyProvisionsState,
  request: ContentRequest,
  rest: string,
): Reply | null {
  const { method, body } = request;
  const now = Date.now();
  const view = (each: Recipient) => ({
    ...each,
    roundCount: state.rows.filter((row) => row['recipientId'] === each.id).length,
  });
  if (rest === '') {
    if (method === 'GET') return { status: 200, body: state.recipients.map(view) };
    if (method !== 'POST') return null;
    if (body['thirdPartyConfirmed'] !== true) {
      throw fieldError('thirdPartyConfirmed', '위탁이 아닌 제3자 제공인지 확인해 주세요.');
    }
    const created = recipient(state.nextRecipientId, now, {});
    applyRecipient(created, body, true);
    state.nextRecipientId += 1;
    state.recipients.push(created);
    return { status: 201, body: view(created) };
  }
  const match = /^\/(\d+)(\/end)?$/.exec(rest);
  if (match === null) return null;
  const found = state.recipients.find((each) => each.id === Number(match[1]));
  if (found === undefined) throw notFound();
  if (method === 'GET' && match[2] === undefined) return { status: 200, body: view(found) };
  if (found.endedOn !== null) throw conflict('끝난 항목은 고칠 수 없습니다.');
  if (body['version'] !== found.version) throw conflict('다른 곳에서 먼저 수정했습니다.');
  if (method === 'POST' && match[2] !== undefined) {
    const endedOn = text(body['endedOn']);
    if (endedOn === null || endedOn < found.startedOn || endedOn > kstDate(now)) {
      throw fieldError('endedOn', '끝난 날은 시작일 이후이고 오늘이거나 그 전이어야 합니다.');
    }
    const reason = text(body['reason']);
    if (reason === null) throw fieldError('reason', '끝내는 사유를 입력해 주세요.');
    Object.assign(found, { endedOn, endReason: reason });
  } else if (method === 'PUT' && match[2] === undefined) {
    if (text(body['reason']) === null) throw fieldError('reason', '수정 사유를 입력해 주세요.');
    const before = JSON.stringify(NOTICE_FIELDS.map((name) => found[name]));
    applyRecipient(found, body, false);
    if (JSON.stringify(NOTICE_FIELDS.map((name) => found[name])) !== before) found.revision += 1;
  } else {
    return null;
  }
  found.version += 1;
  found['updatedByName'] = ADMIN;
  found['updatedAt'] = new Date(now).toISOString();
  return { status: 200, body: view(found) };
}

/** 바뀌면 버전이 오르는 칸(제17조 ② 1~5호의 사항) */
const NOTICE_FIELDS = [
  'name',
  'contact',
  'purpose',
  'items',
  'recipientRetention',
  'refusalDisadvantage',
];

/** 목록 항목의 칸을 검사해 옮긴다. 고칠 때는 조문·동의를 받는 곳·대상 종류가 그대로다 */
function applyRecipient(target: Recipient, body: Record<string, unknown>, creating: boolean) {
  const need = (name: string, message: string) => {
    const value = text(body[name]);
    if (value === null) throw fieldError(name, message);
    return value;
  };
  const name = need('name', '제공받는 자를 입력해 주세요.');
  const purpose = need('purpose', '제공받는 자의 이용 목적을 입력해 주세요.');
  const items = need('items', '제공하는 항목을 입력해 주세요.');
  const article = (creating ? body['basisArticle'] : target.basisArticle) as Article | null;
  if (
    article !== 'A17_1_1' &&
    article !== 'A17_1_2' &&
    article !== 'A17_4' &&
    article !== 'A18_2'
  ) {
    throw fieldError('basisArticle', '제공의 근거를 선택해 주세요.');
  }
  const item = typeof body['basisItem'] === 'number' ? body['basisItem'] : null;
  const line = profileBases().find((each) => each.article === article && each.item === item);
  if ((article === 'A17_1_2' || article === 'A18_2') && (line === undefined || !line.selectable)) {
    throw fieldError('basisItem', '해당하는 호를 선택해 주세요.');
  }
  const consent = article === 'A17_1_1';
  const source = creating ? body['consentSource'] : target.consentSource;
  if (consent && source !== 'MEMBER_ITEM' && source !== 'OUTSIDE') {
    throw fieldError('consentSource', '동의를 받는 곳을 선택해 주세요.');
  }
  const judgement = (body['basisJudgement'] ?? {}) as Record<string, string>;
  for (const field of line?.judgementFields ?? []) {
    if (text(judgement[field]) === null) {
      throw fieldError(`basisJudgement.${field}`, '판단 글을 입력해 주세요.');
    }
  }
  const delivery = body['delivery'];
  if (delivery !== 'PER_ROUND' && delivery !== 'CONTINUOUS') {
    throw fieldError('delivery', '제공 방식을 선택해 주세요.');
  }
  const startedOn = need('startedOn', '제공 시작일을 입력해 주세요.');
  Object.assign(target, {
    name,
    contact: text(body['contact']),
    purpose,
    items,
    recipientRetention: text(body['recipientRetention']),
    basisArticle: article,
    basisItem: article === 'A17_1_2' || article === 'A18_2' ? item : null,
    basisJudgement: judgement,
    legalBasisNote: text(body['legalBasisNote']),
    consentSource: consent ? source : null,
    consentOutsideNote: consent && source === 'OUTSIDE' ? text(body['consentOutsideNote']) : null,
    refusalDisadvantage:
      consent && body['refusalDisadvantageExists'] === true
        ? text(body['refusalDisadvantage'])
        : null,
    basisReason: need('basisReason', '이 근거를 고른 사유를 입력해 주세요.'),
    subjectType: creating ? text(body['subjectType']) : target.subjectType,
    delivery,
    deliveryReason: need('deliveryReason', '제공 방식을 고른 사유를 입력해 주세요.'),
    overseas: body['overseas'] === true,
    visibility: body['visibility'] === 'HIDDEN' ? 'HIDDEN' : 'SHOWN',
    hiddenBasis: body['visibility'] === 'HIDDEN' ? text(body['hiddenBasis']) : null,
    startedOn,
  });
}

/**
 * 통지 점검 표(서버 `ProvisionLedger.noticeReview`): 지난 1년의 제3자 제공 행을 근거·받는 곳으로 묶고, 그 기간에 쓴 계속 제공 항목을 더한다.
 * 영장·수사기관 요청은 수사기관 후보, 다른 법률의 특별한 규정(2호)은 법령상 의무 후보다.
 */
function noticeReview(state: PrivacyProvisionsState, now: number) {
  const to = kstDate(now);
  const from = kstDate(now - 365 * DAY);
  const groups = new Map<
    string,
    {
      key: string;
      basisArticle: Article;
      basisItem: number | null;
      recipientId: number | null;
      rowCount: number;
      recipients: string[];
      candidate: 'INVESTIGATION' | 'LEGAL_DUTY' | null;
    }
  >();
  for (const each of state.rows) {
    const day = dayOf(each);
    if (each['useType'] !== 'THIRD_PARTY' || each['status'] !== 'PROVIDED') continue;
    if (day < from || day > to) continue;
    const article = each['basisArticle'] as Article;
    const item = each['basisItem'] as number | null;
    const recipientId = each['recipientId'] as number | null;
    const key =
      recipientId === null
        ? `basis:${article}:${String(item ?? '')}`
        : `round:${String(recipientId)}`;
    const group = groups.get(key) ?? {
      key,
      basisArticle: article,
      basisItem: item,
      recipientId,
      rowCount: 0,
      recipients: [],
      candidate:
        each['requestType'] !== null || article === 'WARRANT'
          ? ('INVESTIGATION' as const)
          : item === 2
            ? ('LEGAL_DUTY' as const)
            : null,
    };
    group.rowCount += 1;
    const name = String(each['recipientOrg']);
    if (!group.recipients.includes(name)) group.recipients.push(name);
    groups.set(key, group);
  }
  for (const each of state.recipients) {
    if (each.delivery !== 'CONTINUOUS') continue;
    if (each.startedOn > to || (each.endedOn !== null && each.endedOn < from)) continue;
    groups.set(`recipient:${String(each.id)}`, {
      key: `recipient:${String(each.id)}`,
      basisArticle: each.basisArticle,
      basisItem: each.basisItem,
      recipientId: each.id,
      rowCount: 0,
      recipients: [each.name],
      candidate: each.basisItem === 2 ? 'LEGAL_DUTY' : null,
    });
  }
  return { from, to, groups: [...groups.values()] };
}
