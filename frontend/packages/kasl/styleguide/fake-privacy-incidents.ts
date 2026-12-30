import type { ContentRequest } from './fake-content.ts';
import { type Reply, conflict, fieldError, forbidden, notFound, paged } from './fake-http.ts';
import {
  type Draft,
  channelNotice,
  manualText,
  routeNoticeDraft,
  sendingText,
} from './fake-incident-notice-draft.ts';
import type { PrivacyHost } from './fake-privacy.ts';
import type { components } from '../src/api/generated/schema.ts';

/**
 * 가짜 유출 사고와 통지 경로(`/api/admin/privacy-incidents`, 최고관리자+재인증). 화면의 흐름과 접근성을 보는 데만 쓴다.
 * 처음 상태: 개인정보보호위원회·침해사고 신고를 기다리는 열린 사고 하나(안 때 30시간 전, 외부 접근 모름, 통지 없음).
 * 통지문은 `fake-incident-notice-draft.ts`가 맡는다. 메일 경로 셋(폼 제출자 `form-mail`, 회원 `member-mail`, 비회원 댓글 `comment-mail`)의 미리 보기·보내기도 여기서 흉내 낸다.
 * 경로가 사고의 통지를 함께 적어야 해서 회원·댓글 모듈의 가짜 대신 이 파일이 맡고, 대상은 이 파일의 견본(제출, 회원, 비회원 댓글)에서 센다.
 * 서버의 검사는 백엔드 테스트가 보고, 여기서는 화면이 기대는 것(필수 값, 신고 기준, 게시 30일, 종결 조건)만 흉내 낸다.
 */

type Api = components['schemas'];
/** 서버가 셈해 넣는 값(기한, 신고 대상 여부)은 응답할 때 `view`로 붙인다 */
type Incident = Omit<
  Api['PrivacyIncident'],
  | 'noticeDeadline'
  | 'breachNoticeDeadline'
  | 'reportDeadline'
  | 'intrusionReportDeadline'
  | 'reportRequired'
  | 'tally'
  | 'untoldFailedMails'
>;
type Notice = Api['Notice'];

const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;
const BASE = '/api/admin/privacy-incidents';
const GROUPS = ['MEMBERS', 'FORM_SUBMITTERS', 'GUEST_COMMENTERS', 'REPORTERS', 'ADMINS', 'OTHER'];
const POSTING_MIN_DAYS = 30;

const CHANNELS: Api['ChannelView'][] = [
  {
    key: 'form-mail',
    label: '폼 제출자에게 이메일',
    group: 'FORM_SUBMITTERS',
    path: `${BASE}/{id}/form-notices`,
  },
  {
    key: 'member-mail',
    label: '회원에게 이메일',
    group: 'MEMBERS',
    path: `${BASE}/{id}/member-notices`,
  },
  {
    key: 'comment-mail',
    label: '비회원 댓글 작성자에게 이메일',
    group: 'GUEST_COMMENTERS',
    path: `${BASE}/{id}/comment-notices`,
  },
];

/** 고를 수 있는 폼: 답변 폼(항목 고정), 이메일 항목이 둘인 폼(고르기), 이메일 항목이 없는 폼(연락처 모름) */
const FORMS: Api['FormChoice'][] = [
  {
    key: 'contact',
    label: '문의하기',
    emailFields: [{ name: 'email', label: '답변 받을 이메일' }],
    fixedField: 'email',
  },
  {
    key: 'recommend',
    label: '추천 신청',
    emailFields: [
      { name: 'applicantEmail', label: '신청인 이메일' },
      { name: 'refereeEmail', label: '추천인 이메일' },
    ],
    fixedField: null,
  },
  { key: 'survey', label: '만족도 조사', emailFields: [], fixedField: null },
];

interface Submission {
  form: string;
  at: number;
  status: string;
  values: Record<string, string>;
}

interface Member {
  id: number;
  status: string;
  at: number;
  email: string;
}

interface GuestComment {
  at: number;
  email: string | null;
}

export interface PrivacyIncidentsState {
  now: number;
  incidents: Incident[];
  /** 사고마다 하나인 통지문 */
  drafts: Map<number, Draft>;
  nextId: number;
  nextNoticeId: number;
  submissions: Submission[];
  members: Member[];
  comments: GuestComment[];
}

const iso = (at: number) => new Date(at).toISOString();

export function createPrivacyIncidents(now: number): PrivacyIncidentsState {
  const knownAt = now - 30 * HOUR;
  const incident: Incident = {
    id: 1,
    title: '문의 게시판 첨부파일 공개 설정 오류',
    kind: 'BREACH',
    knownAt: iso(knownAt),
    breachConfirmedAt: null,
    knownHow: '방문자가 다른 사람의 첨부파일이 열린다고 전화로 알려 왔습니다.',
    occurredNote: null,
    affectedGroups: ['FORM_SUBMITTERS', 'MEMBERS'],
    subjectEstimate: 40,
    sensitiveOrUnique: 'NO',
    externalIntrusion: 'UNKNOWN',
    reportStatus: 'PENDING',
    reportedAt: null,
    reportNote: null,
    intrusionReportStatus: 'PENDING',
    intrusionReportedAt: null,
    intrusionReportNote: null,
    intrusionIncidentId: null,
    mitigation: null,
    lateReason: null,
    status: 'OPEN',
    closedAt: null,
    createdByName: '김관리',
    createdAt: iso(knownAt + HOUR),
    updatedByName: null,
    updatedAt: null,
    version: 1,
    notices: [],
  };
  const submissions: Submission[] = [
    ...['a', 'b', 'c', 'c', 'd', ''].map((name, index) => ({
      form: 'contact',
      at: now - (index + 2) * DAY,
      status: index % 2 === 0 ? 'RECEIVED' : 'ANSWERED',
      values: { email: name === '' ? '' : `${name}@example.org` },
    })),
    ...['e', 'f', 'g'].map((name, index) => ({
      form: 'recommend',
      at: now - (index + 3) * DAY,
      status: 'RECEIVED',
      values: { applicantEmail: `${name}@example.org`, refereeEmail: `ref-${name}@example.org` },
    })),
    ...[0, 1].map((index) => ({
      form: 'survey',
      at: now - (index + 4) * DAY,
      status: 'CLOSED',
      values: {},
    })),
  ];
  const members: Member[] = [
    { id: 1, status: 'ACTIVE', at: now - 90 * DAY, email: 'kim@example.org' },
    { id: 2, status: 'ACTIVE', at: now - 40 * DAY, email: 'lee@example.org' },
    {
      id: 3,
      status: 'APPROVAL_PENDING',
      at: now - 3 * DAY,
      email: 'park@example.org',
    },
    { id: 4, status: 'SUSPENDED', at: now - 60 * DAY, email: 'choi@example.org' },
    { id: 5, status: 'ACTIVE', at: now - 10 * DAY, email: 'jung@example.org' },
  ];
  const comments: GuestComment[] = [
    { at: now - 2 * DAY, email: 'guest1@example.org' },
    { at: now - 3 * DAY, email: 'guest1@example.org' },
    { at: now - 4 * DAY, email: null },
    { at: now - 5 * DAY, email: 'guest2@example.org' },
  ];
  return {
    now,
    incidents: [incident],
    drafts: new Map(),
    nextId: 2,
    nextNoticeId: 1,
    submissions,
    members,
    comments,
  };
}

const text = (value: unknown) => (typeof value === 'string' ? value.trim() : '');
const optional = (value: unknown) => (text(value) === '' ? null : text(value));
const object = (value: unknown): Record<string, unknown> =>
  typeof value === 'object' && value !== null && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : {};
const instant = (value: unknown) => (typeof value === 'string' ? Date.parse(value) : NaN);
const answerOf = (value: unknown) =>
  (['YES', 'NO', 'UNKNOWN'] as const).find((answer) => answer === value);

/**
 * 가짜 서버의 법정 값(서버에서는 `ComplianceDefaults`). 화면은 이 값을 사고 응답과 프로필로만 받는다.
 * 데모문화재단은 민감정보를 다루지 않는다
 */
const PROFILE: Api['IncidentProfile'] = {
  noticeDeadlineHours: 72,
  reportDeadlineHours: 72,
  intrusionReportDeadlineHours: 24,
  reportMinSubjects: 1000,
  postingMinDays: 30,
  retentionYears: 3,
};

/** 개인정보보호위원회 신고 대상인지 (시행령 제40조 ① 1~3호) */
function reportRequired(
  kind: Incident['kind'],
  sensitive: string,
  intrusion: string,
  subjects: number,
): boolean {
  return (
    kind === 'BREACH' &&
    (sensitive !== 'NO' || intrusion !== 'NO' || subjects >= PROFILE.reportMinSubjects)
  );
}

const isResult = (kind: Notice['kind']) => kind === 'BREACH' || kind === 'NOT_LEAKED';

/** 겹쳤는지 모르는 수들의 가장 적은 합과 가장 많은 합 */
const rangeOf = (notices: readonly Notice[], mailed: (people: Api['NoticePeople']) => number) => {
  const byChannel = new Map<string, number>();
  const manual: number[] = [];
  for (const { channel, people, recipientCount } of notices) {
    if (people !== null) byChannel.set(channel, (byChannel.get(channel) ?? 0) + mailed(people));
    else if (recipientCount !== null) manual.push(recipientCount);
  }
  const counts = [...byChannel.values(), ...manual];
  return {
    least: Math.max(0, ...counts),
    most: counts.reduce((total, count) => total + count, 0),
  };
};

/**
 * 유출 가능성을 이메일로 받고 결과를 받지 못한 사람 수. 가짜는 누가 받았는지 남기지 않으므로 유출 가능성 통지끼리는 받는 사람이 모두
 * 겹치고 결과 통지끼리는 겹치지 않는다고 본다
 */
function awaitingOf(notices: readonly Notice[]): number {
  const waiting = new Map<string, number>();
  const told = new Map<string, number>();
  for (const { kind, channel, people, recipientCount } of notices) {
    if (people === null) continue;
    const count = recipientCount ?? 0;
    if (kind === 'POSSIBILITY') waiting.set(channel, Math.max(waiting.get(channel) ?? 0, count));
    else if (isResult(kind)) told.set(channel, (told.get(channel) ?? 0) + count);
  }
  return [...waiting].reduce(
    (total, [channel, count]) => total + Math.max(0, count - (told.get(channel) ?? 0)),
    0,
  );
}

/** 통지한 사람 수 (`NoticeTally.of`의 흉내) */
export function tallyOf(estimate: number | null, notices: readonly Notice[]): Api['NoticeTally'] {
  const breach = notices.filter((notice) => notice.kind === 'BREACH');
  const unknown = breach.reduce((total, notice) => total + (notice.unknownContactCount ?? 0), 0);
  const people = rangeOf(notices, ({ firstNoticed }) => firstNoticed);
  const subjects = rangeOf(breach, ({ firstBreachNoticed }) => firstBreachNoticed);
  const mostSubjects = subjects.most + unknown;
  const outside = notices.filter((notice) => notice.people === null);
  return {
    leastPeople: people.least,
    mostPeople: people.most,
    subjects: estimate !== null && estimate >= subjects.least ? estimate : mostSubjects,
    leastSubjects: subjects.least,
    mostSubjects,
    awaitingResult: awaitingOf(notices),
    possibilityOutsideMail: outside.some((notice) => notice.kind === 'POSSIBILITY'),
    resultOutsideMail: outside.some((notice) => isResult(notice.kind)),
  };
}

/** 이메일 통지의 사람 수. 가짜는 누가 받았는지 남기지 않으므로, 같은 경로의 앞선 통지와 받는 사람이 겹친다고 본다 */
function peopleOf(
  incident: Incident,
  channel: string,
  kind: Notice['kind'],
  count: number,
): Api['NoticePeople'] {
  const before = tallyOf(
    null,
    incident.notices.filter((notice) => notice.channel === channel),
  );
  return {
    firstNoticed: Math.max(0, count - before.leastPeople),
    firstBreachNoticed: kind === 'BREACH' ? Math.max(0, count - before.leastSubjects) : 0,
  };
}

/** 보호위원회 신고의 기한. 유출된 것을 안 때부터 세고, 유출 가능성만 있으면 없다 */
const reportDeadlineOf = (
  kind: Incident['kind'],
  knownAt: string,
  confirmedAt: string | null,
): string | null =>
  kind === 'BREACH'
    ? iso(Date.parse(confirmedAt ?? knownAt) + PROFILE.reportDeadlineHours * HOUR)
    : null;

/** 응답: 서버처럼 기한과 신고 대상 여부를 붙인다 */
function view(incident: Incident): Api['PrivacyIncident'] {
  const known = Date.parse(incident.knownAt);
  const tally = tallyOf(incident.subjectEstimate, incident.notices);
  return {
    ...incident,
    noticeDeadline: iso(known + PROFILE.noticeDeadlineHours * HOUR),
    breachNoticeDeadline:
      incident.breachConfirmedAt === null ||
      !incident.notices.some((notice) => notice.kind === 'POSSIBILITY')
        ? null
        : iso(Date.parse(incident.breachConfirmedAt) + PROFILE.noticeDeadlineHours * HOUR),
    reportDeadline: reportDeadlineOf(incident.kind, incident.knownAt, incident.breachConfirmedAt),
    intrusionReportDeadline:
      incident.intrusionIncidentId === null
        ? iso(known + PROFILE.intrusionReportDeadlineHours * HOUR)
        : null,
    reportRequired: reportRequired(
      incident.kind,
      incident.sensitiveOrUnique,
      incident.externalIntrusion,
      tally.subjects,
    ),
    tally,
    // 가짜의 이메일은 모두 전송된다
    untoldFailedMails: 0,
  };
}

/** 사고 열기·고치기의 값을 확인한다 (`PrivacyIncidents.check`의 흉내) */
function readForm(
  body: Record<string, unknown>,
  before: Incident | null = null,
  linked = before !== null && before.intrusionIncidentId !== null,
) {
  const title = text(body['title']);
  if (title === '') throw fieldError('title', '사고를 가리킬 제목을 입력해 주세요.');
  const kind = (['BREACH', 'POSSIBILITY'] as const).find((value) => value === body['kind']);
  if (kind === undefined) throw fieldError('kind', '사고의 종류를 선택해 주세요.');
  const knownAt = instant(body['knownAt']);
  if (Number.isNaN(knownAt) || knownAt > Date.now()) {
    throw fieldError(
      'knownAt',
      '유출 등을 알게 된 일시를 입력해 주세요. 지금이거나 그 전이어야 합니다.',
    );
  }
  let confirmedAt: string | null = null;
  if (
    kind === 'BREACH' &&
    before !== null &&
    (before.kind === 'POSSIBILITY' || before.breachConfirmedAt !== null)
  ) {
    const confirmed = instant(body['breachConfirmedAt']);
    if (Number.isNaN(confirmed) || confirmed > Date.now() || confirmed < knownAt) {
      throw fieldError('breachConfirmedAt', '유출을 확인한 일시를 입력해 주세요.');
    }
    confirmedAt = iso(confirmed);
  }
  const knownHow = text(body['knownHow']);
  if (knownHow === '') throw fieldError('knownHow', '어떻게 알게 됐는지 입력해 주세요.');
  const groups = Array.isArray(body['affectedGroups'])
    ? body['affectedGroups'].filter((group): group is Incident['affectedGroups'][number] =>
        GROUPS.includes(String(group)),
      )
    : [];
  if (groups.length === 0) {
    throw fieldError('affectedGroups', '유출 대상 정보주체를 한 가지 이상 선택해 주세요.');
  }
  const estimate = typeof body['subjectEstimate'] === 'number' ? body['subjectEstimate'] : null;
  const sensitive = answerOf(body['sensitiveOrUnique']);
  if (sensitive === undefined) {
    throw fieldError('sensitiveOrUnique', '민감정보·고유식별정보가 들어 있는지 선택해 주세요.');
  }
  const intrusion = answerOf(body['externalIntrusion']);
  if (intrusion === undefined) {
    throw fieldError('externalIntrusion', '외부의 불법 접근으로 생긴 사고인지 선택해 주세요.');
  }
  const reportStatus = (['REPORTED', 'PENDING', 'NOT_REQUIRED', 'MITIGATED'] as const).find(
    (value) => value === body['reportStatus'],
  );
  if (reportStatus === undefined) {
    throw fieldError('reportStatus', '개인정보보호위원회 신고를 했는지 선택해 주세요.');
  }
  const reportNote = optional(body['reportNote']);
  let reportedAt: number | null = null;
  if (reportStatus === 'REPORTED') {
    reportedAt = instant(body['reportedAt']);
    if (Number.isNaN(reportedAt) || reportedAt > Date.now() || reportedAt < knownAt) {
      throw fieldError(
        'reportedAt',
        '신고 일시를 입력해 주세요. 알게 된 일시와 현재 시각 사이여야 합니다.',
      );
    }
  }
  if (
    reportStatus === 'NOT_REQUIRED' &&
    reportRequired(kind, sensitive, intrusion, tallyOf(estimate, before?.notices ?? []).subjects)
  ) {
    throw fieldError(
      'reportStatus',
      '이 사고는 개인정보보호위원회나 한국인터넷진흥원에 신고해야 합니다.',
    );
  }
  if ((reportStatus === 'NOT_REQUIRED' || reportStatus === 'MITIGATED') && reportNote === null) {
    throw fieldError('reportNote', '신고하지 않는 까닭을 기재해 주세요.');
  }
  let intrusionStatus: Incident['intrusionReportStatus'] = null;
  let intrusionAt: number | null = null;
  // 침해사고 기록과 이었으면 신고는 그 기록에서 관리한다
  const asked = intrusion !== 'NO' && !linked;
  const intrusionNote = asked ? optional(body['intrusionReportNote']) : null;
  if (asked) {
    intrusionStatus =
      (['REPORTED', 'PENDING', 'COVERED', 'NOT_APPLICABLE'] as const).find(
        (value) => value === body['intrusionReportStatus'],
      ) ?? null;
    if (intrusionStatus === null) {
      throw fieldError('intrusionReportStatus', '침해사고 신고를 했는지 골라 주세요.');
    }
    if (intrusionStatus === 'REPORTED') {
      intrusionAt = instant(body['intrusionReportedAt']);
      if (Number.isNaN(intrusionAt) || intrusionAt > Date.now() || intrusionAt < knownAt) {
        throw fieldError('intrusionReportedAt', '침해사고 신고 일시를 입력해 주세요.');
      }
    } else if (intrusionStatus !== 'PENDING' && intrusionNote === null) {
      throw fieldError('intrusionReportNote', '갈음한 신고나 해당하지 않는 까닭을 기재해 주세요.');
    }
  }
  const lateReason = optional(body['lateReason']);
  const reportDue = reportDeadlineOf(kind, iso(knownAt), confirmedAt);
  const late =
    (reportedAt !== null && reportDue !== null && reportedAt > Date.parse(reportDue)) ||
    (intrusionAt !== null && intrusionAt > knownAt + 24 * HOUR);
  if (late && lateReason === null)
    throw fieldError('lateReason', '기한을 넘긴 사유를 입력해 주세요.');
  return {
    title,
    kind,
    knownAt: iso(knownAt),
    breachConfirmedAt: confirmedAt,
    knownHow,
    occurredNote: optional(body['occurredNote']),
    affectedGroups: [...new Set(groups)],
    subjectEstimate: estimate,
    sensitiveOrUnique: sensitive,
    externalIntrusion: intrusion,
    reportStatus,
    reportedAt: reportedAt === null ? null : iso(reportedAt),
    reportNote,
    intrusionReportStatus: intrusionStatus,
    intrusionReportedAt: intrusionAt === null ? null : iso(intrusionAt),
    intrusionReportNote: intrusionNote,
    lateReason,
  } satisfies Partial<Incident>;
}

function requireOpen(state: PrivacyIncidentsState, id: number): Incident {
  const incident = state.incidents.find((item) => item.id === id);
  if (incident === undefined) throw notFound();
  if (incident.status !== 'OPEN') {
    throw conflict('종결한 사고는 대응을 마친 증빙이므로 수정하거나 통지를 추가할 수 없습니다.');
  }
  return incident;
}

/** 통지는 화면이 읽은 버전으로만 적는다: 두 번 눌러도 한 번만 나간다 */
function requireVersion(
  state: PrivacyIncidentsState,
  id: number,
  body: Record<string, unknown>,
): Incident {
  const incident = requireOpen(state, id);
  if (body['version'] !== incident.version) {
    throw conflict('다른 사람이 먼저 고쳤습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.');
  }
  return incident;
}

function addNotice(
  state: PrivacyIncidentsState,
  incident: Incident,
  notice: Omit<Notice, 'id' | 'sentAt' | 'createdByName' | 'people'>,
  sentAt = iso(Date.now()),
): void {
  incident.notices.push({
    ...notice,
    id: state.nextNoticeId,
    sentAt,
    createdByName: '김관리',
    people:
      notice.mail === null
        ? null
        : peopleOf(incident, notice.channel, notice.kind, notice.recipientCount ?? 0),
  });
  state.nextNoticeId += 1;
  incident.version += 1;
}

/** 제출 기간을 읽는다(시작 포함, 끝 넣지 않음) */
function readPeriod(target: Record<string, unknown>, from: string, until: string) {
  const start = instant(target[from]);
  const end = instant(target[until]);
  if (Number.isNaN(start) || Number.isNaN(end) || start >= end) {
    throw fieldError(
      `target.${from}`,
      '기간의 시작과 끝을 입력해 주세요. 시작이 끝보다 앞서야 합니다.',
    );
  }
  return { start, end };
}

/** 폼 경로의 대상: 제출 수, 주소(같은 주소는 하나), 연락처 모름 수 */
function selectForms(state: PrivacyIncidentsState, value: unknown) {
  const target = object(value);
  const chosen = Array.isArray(target['forms']) ? target['forms'].map(object) : [];
  if (chosen.length === 0)
    throw fieldError('target.forms', '통지할 폼을 한 개 이상 선택해 주세요.');
  const { start, end } = readPeriod(target, 'from', 'until');
  const statuses = Array.isArray(target['statuses']) ? target['statuses'].map(String) : [];
  let submissions = 0;
  let unknown = 0;
  const addresses = new Set<string>();
  chosen.forEach((selection, index) => {
    const form = FORMS.find((item) => item.key === selection['formKey']);
    if (form === undefined)
      throw fieldError('target.forms', '통지할 폼을 한 개 이상 선택해 주세요.');
    let field: string | null = form.fixedField;
    if (field === null && form.emailFields.length === 1) field = form.emailFields[0]?.name ?? null;
    if (field === null && form.emailFields.length > 1) {
      field = text(selection['emailField']);
      if (!form.emailFields.some((item) => item.name === field)) {
        throw fieldError(
          `target.forms[${index}].emailField`,
          '이메일 항목이 여럿인 폼은 통지에 사용할 항목을 선택해 주세요.',
        );
      }
    }
    for (const submission of state.submissions) {
      if (submission.form !== form.key || submission.at < start || submission.at >= end) continue;
      if (statuses.length > 0 && !statuses.includes(submission.status)) continue;
      submissions += 1;
      const address = field === null ? '' : (submission.values[field] ?? '');
      if (address === '') unknown += 1;
      else addresses.add(address.toLowerCase());
    }
  });
  return {
    submissions,
    unknown,
    mails: addresses.size,
    labels: chosen.map((item) => FORMS.find((form) => form.key === item['formKey'])?.label ?? ''),
  };
}

/** 회원 경로의 대상 (`MemberIncidentChannel.select`의 흉내) */
function selectMembers(state: PrivacyIncidentsState, value: unknown): Member[] {
  const target = object(value);
  const scope = target['scope'];
  if (scope === 'ALL') return state.members;
  if (scope === 'MEMBERS') {
    const ids = Array.isArray(target['memberIds']) ? target['memberIds'] : [];
    if (ids.length === 0 || ids.length > 1000) {
      throw fieldError('target.memberIds', '통지 대상을 정해 주세요.');
    }
    return state.members.filter((member) => ids.includes(member.id));
  }
  if (scope === 'FILTER') {
    const statuses = Array.isArray(target['statuses']) ? target['statuses'].map(String) : [];
    const from = instant(target['signedUpFrom']);
    const to = instant(target['signedUpTo']);
    if (statuses.length === 0 && Number.isNaN(from) && Number.isNaN(to)) {
      throw fieldError('target', '통지 대상을 정해 주세요.');
    }
    return state.members.filter(
      (member) =>
        (statuses.length === 0 || statuses.includes(member.status)) &&
        (Number.isNaN(from) || member.at >= from) &&
        (Number.isNaN(to) || member.at < to),
    );
  }
  throw fieldError('target.scope', '통지 대상을 정해 주세요.');
}

/** 댓글 경로의 대상: 기간 안의 비회원 댓글 수, 주소 수, 이메일 없는 댓글 수 */
function selectComments(state: PrivacyIncidentsState, value: unknown) {
  const { start, end } = readPeriod(object(value), 'from', 'until');
  const inRange = state.comments.filter((comment) => comment.at >= start && comment.at < end);
  const addresses = new Set(
    inRange.flatMap((comment) => (comment.email === null ? [] : [comment.email])),
  );
  return {
    comments: inRange.length,
    mails: addresses.size,
    unknown: inRange.filter((comment) => comment.email === null).length,
  };
}

/** 메일 경로의 미리 보기·보내기. 맡지 않는 주소면 null */
function routeChannel(
  state: PrivacyIncidentsState,
  id: number,
  channel: string,
  preview: boolean,
  body: Record<string, unknown>,
): Reply | null {
  const draft = state.drafts.get(id);
  const noticeOf = (group: Incident['affectedGroups'][number], count: number) => {
    const incident = state.incidents.find((item) => item.id === id);
    if (incident === undefined) throw notFound();
    return channelNotice(draft, incident, group, count);
  };
  if (channel === 'form-notices') {
    if (preview) {
      const found = selectForms(state, body);
      return {
        status: 200,
        body: {
          submissionCount: found.submissions,
          mailCount: found.mails,
          unknownContactCount: found.unknown,
          postingMinimumDays: POSTING_MIN_DAYS,
          notice: noticeOf('FORM_SUBMITTERS', found.mails),
        } satisfies Api['FormNoticePreview'],
      };
    }
    const incident = requireVersion(state, id, body);
    const found = selectForms(state, body['target']);
    if (found.mails === 0) throw fieldError('target', '선택한 기준에 맞는 제출이 없습니다.');
    const written = sendingText(draft, incident, 'FORM_SUBMITTERS', found.mails, body);
    addNotice(state, incident, {
      ...written,
      channel: 'form-mail',
      audience: found.labels.join(', '),
      recipientCount: found.mails,
      mail: { pending: 0, sent: found.mails, failed: 0 },
      unknownContactCount: found.unknown,
      manualMethod: null,
      postingLocation: null,
      postingFrom: null,
      postingUntil: null,
    });
    return { status: 200, body: view(incident) };
  }
  if (channel === 'member-notices') {
    if (preview) {
      const found = selectMembers(state, body);
      return {
        status: 200,
        body: {
          recipientCount: found.length,
          postingMinimum: `P${POSTING_MIN_DAYS}D`,
          notice: noticeOf('MEMBERS', found.length),
        },
      };
    }
    const incident = requireVersion(state, id, body);
    const found = selectMembers(state, body['target']);
    if (found.length === 0) throw fieldError('target', '고른 기준에 맞는 회원이 없습니다.');
    const written = sendingText(draft, incident, 'MEMBERS', found.length, body);
    addNotice(state, incident, {
      ...written,
      channel: 'member-mail',
      audience: { ALL: '모든 회원', FILTER: '조건으로 선택한 회원', MEMBERS: '직접 선택한 회원' }[
        text(object(body['target'])['scope']) as 'ALL' | 'FILTER' | 'MEMBERS'
      ],
      recipientCount: found.length,
      mail: { pending: 0, sent: found.length, failed: 0 },
      unknownContactCount: null,
      manualMethod: null,
      postingLocation: null,
      postingFrom: null,
      postingUntil: null,
    });
    return { status: 200, body: view(incident) };
  }
  if (channel === 'comment-notices') {
    if (preview) {
      const found = selectComments(state, body);
      return {
        status: 200,
        body: {
          commentCount: found.comments,
          mailCount: found.mails,
          unknownContactCount: found.unknown,
          postingMinimum: `P${POSTING_MIN_DAYS}D`,
          notice: noticeOf('GUEST_COMMENTERS', found.mails),
        },
      };
    }
    const incident = requireVersion(state, id, body);
    const found = selectComments(state, body['target']);
    if (found.mails === 0) throw fieldError('target', '고른 기준에 맞는 댓글이 없습니다.');
    const written = sendingText(draft, incident, 'GUEST_COMMENTERS', found.mails, body);
    addNotice(state, incident, {
      ...written,
      channel: 'comment-mail',
      audience: '비회원 댓글 작성자',
      recipientCount: found.mails,
      mail: { pending: 0, sent: found.mails, failed: 0 },
      unknownContactCount: found.unknown,
      manualMethod: null,
      postingLocation: null,
      postingFrom: null,
      postingUntil: null,
    });
    return { status: 200, body: view(incident) };
  }
  return null;
}

/** 이 묶음의 주소가 아니면 null */
export function routePrivacyIncidents(
  state: PrivacyIncidentsState,
  host: PrivacyHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  if (path !== BASE && !path.startsWith(`${BASE}/`)) return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  host.requireReauth();

  if (path === BASE && method === 'GET') {
    const items = [...state.incidents].sort(
      (a, b) => Date.parse(b.knownAt) - Date.parse(a.knownAt),
    );
    return { status: 200, body: paged(items.map(view), url) };
  }
  if (path === BASE && method === 'POST') {
    const intrusionId =
      typeof body['intrusionIncidentId'] === 'number' ? body['intrusionIncidentId'] : null;
    const form = readForm(body, null, intrusionId !== null);
    const incident: Incident = {
      ...form,
      id: state.nextId,
      intrusionIncidentId: intrusionId,
      mitigation: null,
      status: 'OPEN',
      closedAt: null,
      createdByName: '김관리',
      createdAt: iso(Date.now()),
      updatedByName: null,
      updatedAt: null,
      version: 0,
      notices: [],
    };
    state.nextId += 1;
    state.incidents.push(incident);
    return { status: 201, body: view(incident) };
  }
  if (path === `${BASE}/profile` && method === 'GET') return { status: 200, body: PROFILE };
  if (path === `${BASE}/channels` && method === 'GET') return { status: 200, body: CHANNELS };
  if (path === `${BASE}/channels/form-mail/forms` && method === 'GET') {
    return { status: 200, body: FORMS };
  }

  const draftMatch = /^\/api\/admin\/privacy-incidents\/(\d+)\/notice-draft(?:\/([a-z-]+))?$/.exec(
    path,
  );
  if (draftMatch !== null) {
    const incident = state.incidents.find((item) => item.id === Number(draftMatch[1]));
    if (incident === undefined) throw notFound();
    return routeNoticeDraft(
      state.drafts,
      incident,
      incident.status === 'OPEN',
      method,
      draftMatch[2] ?? '',
      body,
    );
  }

  const match = /^\/api\/admin\/privacy-incidents\/(\d+)(?:\/([a-z-]+))?(\/preview)?$/.exec(path);
  if (match === null) return null;
  const id = Number(match[1]);
  const action = match[2];
  if (action === undefined) {
    const incident = state.incidents.find((item) => item.id === id);
    if (incident === undefined) throw notFound();
    if (method === 'GET') return { status: 200, body: view(incident) };
    if (method === 'PUT') {
      requireOpen(state, id);
      if (body['version'] !== incident.version) {
        throw conflict('다른 사람이 먼저 고쳤습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.');
      }
      Object.assign(incident, readForm(body, incident), {
        version: incident.version + 1,
        updatedByName: '김관리',
        updatedAt: iso(Date.now()),
      });
      return { status: 200, body: view(incident) };
    }
    return null;
  }
  if (method !== 'POST') return null;
  if (action === 'notices' && match[3] === undefined) {
    const incident = requireVersion(state, id, body);
    const channel = body['channel'];
    const written = manualText(state.drafts.get(id), channel === 'POSTING', body);
    const at = instant(body['noticedAt']);
    if (channel === 'MANUAL' || channel === 'POSTING') {
      if (Number.isNaN(at) || at > Date.now() || at < Date.parse(incident.knownAt)) {
        throw fieldError(
          'noticedAt',
          `${channel === 'MANUAL' ? '통지' : '게시 시작'} 일시는 유출을 알게 된 일시와 지금 사이의 시각으로 입력해 주세요.`,
        );
      }
    }
    if (channel === 'MANUAL') {
      const methodText = text(body['manualMethod']);
      if (methodText === '') throw fieldError('manualMethod', '직접 알린 방법을 입력해 주세요.');
      const count = typeof body['recipientCount'] === 'number' ? body['recipientCount'] : null;
      addNotice(
        state,
        incident,
        {
          ...written,
          channel,
          audience: optional(body['audience']),
          recipientCount: count,
          unknownContactCount: null,
          mail: null,
          manualMethod: methodText,
          postingLocation: null,
          postingFrom: null,
          postingUntil: null,
        },
        iso(at),
      );
    } else if (channel === 'POSTING') {
      const location = text(body['postingLocation']);
      if (location === '') throw fieldError('postingLocation', '게시한 곳을 입력해 주세요.');
      // 게시 시작 날짜는 게시를 시작한 때의 한국 날짜다
      const from = iso(at + 9 * 3_600_000).slice(0, 10);
      const until = text(body['postingUntil']);
      if (until === '') throw fieldError('postingUntil', '게시를 끝낼 날을 입력해 주세요.');
      if (Date.parse(until) < Date.parse(from) + POSTING_MIN_DAYS * DAY) {
        throw fieldError('postingUntil', '홈페이지에 게시하는 통지는 30일 이상 게시해야 합니다.');
      }
      addNotice(
        state,
        incident,
        {
          ...written,
          channel,
          audience: optional(body['audience']),
          recipientCount: null,
          mail: null,
          unknownContactCount: null,
          manualMethod: null,
          postingLocation: location,
          postingFrom: from,
          postingUntil: until,
        },
        iso(at),
      );
    } else {
      throw fieldError('channel', '통지의 경로를 골라 주세요.');
    }
    return { status: 200, body: view(incident) };
  }
  if (action === 'close' && match[3] === undefined) {
    const incident = requireOpen(state, id);
    const mitigation = text(body['mitigation']);
    if (mitigation === '') throw fieldError('mitigation', '피해 최소화 조치 내역을 입력해 주세요.');
    if (incident.notices.length === 0) {
      throw conflict('통지 기록이 없는 사고는 종결할 수 없습니다.');
    }
    if (incident.kind === 'BREACH' && incident.reportStatus === 'PENDING') {
      throw conflict('신고를 "아직 안 함"으로 표시한 사고는 종결할 수 없습니다.');
    }
    if (incident.reportStatus === 'NOT_REQUIRED' && view(incident).reportRequired) {
      throw conflict(
        '신고해야 하는데 "신고 대상 아님"으로 기록되어 있습니다. 신고한 뒤 신고 기록을 수정해 주세요.',
      );
    }
    if (
      incident.externalIntrusion !== 'NO' &&
      incident.intrusionIncidentId === null &&
      (incident.intrusionReportStatus === null || incident.intrusionReportStatus === 'PENDING')
    ) {
      throw conflict('침해사고 신고를 "아직 안 함"으로 표시한 사고는 종결할 수 없습니다.');
    }
    if (body['version'] !== incident.version) {
      throw conflict('다른 사람이 먼저 고쳤습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.');
    }
    const outsideMail = incident.notices.some(
      (notice) => notice.channel === 'MANUAL' || notice.channel === 'POSTING',
    );
    const uncovered = incident.affectedGroups.some(
      (group) =>
        !CHANNELS.some(
          (channel) =>
            channel.group === group &&
            incident.notices.some((notice) => notice.channel === channel.key),
        ),
    );
    if (
      !outsideMail &&
      (uncovered || incident.notices.some((notice) => (notice.unknownContactCount ?? 0) > 0))
    ) {
      throw conflict('알린 기록이 없는 유출 대상이 있어 종결할 수 없습니다.');
    }
    if (uncovered && body['noticeCoverageConfirmed'] !== true) {
      throw fieldError(
        'noticeCoverageConfirmed',
        '이메일 통지 기록이 없는 유출 대상에게 알렸는지 확인해 주세요.',
      );
    }
    const { awaitingResult, possibilityOutsideMail } = tallyOf(null, incident.notices);
    if (
      (awaitingResult > 0 || possibilityOutsideMail) &&
      body['possibilityResultConfirmed'] !== true
    ) {
      throw fieldError(
        'possibilityResultConfirmed',
        '유출 가능성만 알린 정보주체에게 결과를 알렸는지 확인해 주세요.',
      );
    }
    const late = optional(body['lateReason']) ?? incident.lateReason;
    const first = Math.min(...incident.notices.map((notice) => Date.parse(notice.sentAt)));
    if (first > Date.parse(incident.knownAt) + 72 * HOUR && late === null) {
      throw fieldError('lateReason', '기한을 넘긴 사유를 입력해 주세요.');
    }
    Object.assign(incident, {
      mitigation,
      lateReason: late,
      status: 'CLOSED',
      closedAt: iso(Date.now()),
      version: incident.version + 1,
      updatedByName: '김관리',
      updatedAt: iso(Date.now()),
    });
    return { status: 200, body: view(incident) };
  }
  if (action === 'reopen' && match[3] === undefined) {
    const incident = state.incidents.find((item) => item.id === id);
    if (incident === undefined) throw notFound();
    if (incident.status !== 'CLOSED') throw conflict('이미 열려 있는 사고입니다.');
    if (body['version'] !== incident.version) {
      throw conflict('다른 사람이 먼저 고쳤습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.');
    }
    Object.assign(incident, {
      status: 'OPEN',
      closedAt: null,
      version: incident.version + 1,
      updatedByName: '김관리',
      updatedAt: iso(Date.now()),
    });
    return { status: 200, body: view(incident) };
  }
  return routeChannel(state, id, action, match[3] !== undefined, body);
}
