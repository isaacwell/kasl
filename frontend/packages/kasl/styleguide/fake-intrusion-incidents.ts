import type { ContentRequest } from './fake-content.ts';
import { type Reply, conflict, fieldError, forbidden, notFound, paged } from './fake-http.ts';
import type { PrivacyIncidentsState } from './fake-privacy-incidents.ts';
import type { PrivacyHost } from './fake-privacy.ts';
import type { components } from '../src/api/generated/schema.ts';

/**
 * 가짜 침해사고 기록(`/api/admin/intrusion-incidents`, 최고관리자+재인증). 화면의 흐름과 접근성을 보는 데만 사용한다.
 * 처음 상태: 대응 중인 "메인 화면 변조"(5시간 전에 앎, 장애 3시간, 신고 전)와 종결한 "로그인 화면 서비스 거부 공격".
 * 서버의 검사는 백엔드 테스트가 보고, 여기서는 화면이 기대는 것(필수 값, 기한, 통지 대상, 종결 조건, 유출 사고와의 연결)만 흉내 낸다.
 */

type Api = components['schemas'];
type View = Api['IntrusionIncidentView'];
type Values = Api['IntrusionValues'];
/** 서버가 계산해 넣는 값은 응답할 때 `view`로 붙인다 */
type Incident = Omit<
  View,
  'reportDeadline' | 'reliefDeadline' | 'noticeTargets' | 'closeBlockers' | 'privacyIncidents'
>;

export interface IntrusionIncidentsState {
  incidents: Incident[];
  nextId: number;
}

const HOUR = 3_600_000;
const DAY = 24 * HOUR;
const BASE = '/api/admin/intrusion-incidents';
const iso = (at: number) => new Date(at).toISOString();
/** 한국 날짜 */
const kstDate = (at: number) => iso(at + 9 * HOUR).slice(0, 10);
const addDays = (date: string, days: number) => iso(Date.parse(date) + days * DAY).slice(0, 10);

/** 가짜 서버의 법정 값(서버에서는 `ComplianceDefaults`) */
const PROFILE: Api['IntrusionProfile'] = {
  reportDeadlineHours: 24,
  noticeMinOutageHours: 2,
  reliefDeadlineDays: 14,
  reliefMaxExtensionDays: 14,
  retentionYears: 3,
};

export function createIntrusionIncidents(now: number): IntrusionIncidentsState {
  const knownAt = now - 5 * HOUR;
  const past = now - 40 * DAY;
  const empty = {
    lateReason: null,
    followUpReportNote: null,
    reliefExtendedUntil: null,
    userInfoNote: null,
  };
  return {
    incidents: [
      {
        id: 1,
        values: {
          ...empty,
          title: '메인 화면 변조',
          knownAt: iso(knownAt),
          knownHow: '담당자가 메인 화면에 다른 글과 그림이 보이는 것을 발견했습니다.',
          occurredNote: null,
          cause: null,
          damage: null,
          response: null,
          prevention: null,
          outage: 'YES',
          outageFrom: iso(knownAt),
          outageUntil: iso(knownAt + 3 * HOUR),
          userInfoImpact: 'NONE',
          reportStatus: 'PENDING',
          reportedAt: null,
          reportNote: null,
          userNoticeStatus: 'PENDING',
          userNoticedAt: null,
          userNoticeNote: null,
          reliefStatus: null,
          reliefSubmittedOn: null,
          reliefNote: null,
        },
        status: 'OPEN',
        closedAt: null,
        createdByName: '김관리',
        createdAt: iso(knownAt + HOUR / 2),
        updatedByName: null,
        updatedAt: null,
        version: 0,
      },
      {
        id: 2,
        values: {
          ...empty,
          title: '로그인 화면 서비스 거부 공격',
          knownAt: iso(past),
          knownHow: '접속이 되지 않는다는 이용자의 전화를 받고 접속 기록을 확인했습니다.',
          occurredNote: '알게 되기 약 1시간 전부터 시작되었습니다.',
          cause: '여러 주소에서 로그인 주소로 짧은 시간에 많은 요청을 보냈습니다.',
          damage: '로그인과 회원 화면을 3시간 동안 이용할 수 없었습니다.',
          response: '요청이 많은 주소를 차단하고 요청 수 제한을 낮췄습니다.',
          prevention: '같은 유형의 요청을 자동으로 차단하는 규칙을 추가했습니다.',
          outage: 'YES',
          outageFrom: iso(past - HOUR),
          outageUntil: iso(past + 2 * HOUR),
          userInfoImpact: 'NONE',
          reportStatus: 'REPORTED',
          reportedAt: iso(past + 4 * HOUR),
          reportNote: '한국인터넷진흥원 보호나라에 신고',
          userNoticeStatus: 'NOTIFIED',
          userNoticedAt: iso(past + 5 * HOUR),
          userNoticeNote: '홈페이지 공지사항에 30일 동안 게시하고 회원에게 이메일로 알렸습니다.',
          reliefStatus: 'SUBMITTED',
          reliefSubmittedOn: kstDate(past + 10 * DAY),
          reliefNote: null,
        },
        status: 'CLOSED',
        closedAt: iso(past + 12 * DAY),
        createdByName: '김관리',
        createdAt: iso(past + HOUR),
        updatedByName: '김관리',
        updatedAt: iso(past + 12 * DAY),
        version: 4,
      },
    ],
    nextId: 3,
  };
}

function targetsOf(values: Values): View['noticeTargets'] {
  const until = values.outageUntil === null ? Date.now() : Date.parse(values.outageUntil);
  return [
    ...(values.outageFrom !== null &&
    until - Date.parse(values.outageFrom) >= PROFILE.noticeMinOutageHours * HOUR
      ? (['OUTAGE'] as const)
      : []),
    ...(values.userInfoImpact === 'NONE' ? [] : (['USER_INFO'] as const)),
  ];
}

/** 응답: 서버처럼 기한, 통지 대상, 종결하지 못하는 이유, 연결한 유출 사고를 붙인다 */
function view(incident: Incident, privacy: PrivacyIncidentsState): View {
  const { values } = incident;
  const linked = privacy.incidents.filter((item) => item.intrusionIncidentId === incident.id);
  const reportDeadline = Date.parse(values.knownAt) + PROFILE.reportDeadlineHours * HOUR;
  const late = values.reportedAt !== null && Date.parse(values.reportedAt) > reportDeadline;
  const checks: [boolean, View['closeBlockers'][number]][] = [
    [values.occurredNote === null, 'OCCURRED_NOTE'],
    [values.cause === null, 'CAUSE'],
    [values.damage === null, 'DAMAGE'],
    [values.response === null, 'RESPONSE'],
    [values.outage === 'YES' && values.outageUntil === null, 'OUTAGE_UNTIL'],
    [values.userInfoImpact === 'UNKNOWN', 'USER_INFO_IMPACT'],
    [
      values.userInfoImpact === 'PERSONAL' && linked.length === 0 && values.userInfoNote === null,
      'PRIVACY_INCIDENT_MISSING',
    ],
    [values.reportStatus === 'PENDING', 'REPORT'],
    [late && values.lateReason === null, 'LATE_REASON'],
    [values.userNoticeStatus === 'PENDING', 'USER_NOTICE'],
    [values.reliefStatus === 'PENDING', 'RELIEF'],
    [values.prevention === null, 'PREVENTION'],
    [linked.some((item) => item.status === 'OPEN'), 'PRIVACY_INCIDENT_OPEN'],
  ];
  return {
    ...incident,
    reportDeadline: iso(reportDeadline),
    reliefDeadline:
      values.reliefExtendedUntil ??
      (values.reportedAt === null
        ? null
        : addDays(kstDate(Date.parse(values.reportedAt)), PROFILE.reliefDeadlineDays)),
    noticeTargets: targetsOf(values),
    closeBlockers: checks.filter(([blocked]) => blocked).map(([, blocker]) => blocker),
    privacyIncidents: linked.map(({ id, title, status }) => ({ id, title, status })),
  };
}

const record = (value: unknown): Record<string, unknown> =>
  typeof value === 'object' && value !== null && !Array.isArray(value)
    ? (value as Record<string, unknown>)
    : {};

/** 화면이 보낸 값을 확인한다 (`IntrusionIncidents.check`의 흉내) */
function readValues(value: unknown): Values {
  const form = record(value) as unknown as Api['IntrusionForm'];
  if (!form.title) throw fieldError('title', '사고를 가리킬 제목을 200자 안으로 입력해 주세요.');
  if (form.knownAt === null || Date.parse(form.knownAt) > Date.now()) {
    throw fieldError('knownAt', '침해사고를 알게 된 일시를 입력해 주세요.');
  }
  if (!form.knownHow) throw fieldError('knownHow', '침해사고를 알게 된 경위를 입력해 주세요.');
  if (form.outage === null) {
    throw fieldError('outage', '서비스 장애나 기능 중단이 있었는지 선택해 주세요.');
  }
  if (form.userInfoImpact === null) {
    throw fieldError('userInfoImpact', '이용자 정보에 영향이 있는지 선택해 주세요.');
  }
  if (form.reportStatus === null) {
    throw fieldError('reportStatus', '침해사고를 신고했는지 선택해 주세요.');
  }
  if (form.userNoticeStatus === null) {
    throw fieldError('userNoticeStatus', '침해사고를 이용자에게 통지했는지 선택해 주세요.');
  }
  return {
    ...form,
    title: form.title,
    knownAt: form.knownAt,
    knownHow: form.knownHow,
    outage: form.outage,
    userInfoImpact: form.userInfoImpact,
    reportStatus: form.reportStatus,
    userNoticeStatus: form.userNoticeStatus,
    reliefStatus:
      form.reportStatus === 'REPORTED' || form.reportStatus === 'COVERED'
        ? (form.reliefStatus ?? 'PENDING')
        : null,
  };
}

/** 유출 사고를 연결하고, 거기 입력된 침해사고 신고를 비워 돌려준다 */
function linkPrivacy(privacy: PrivacyIncidentsState, ref: unknown, intrusionId: number) {
  const { id, version } = record(ref);
  const incident = privacy.incidents.find((item) => item.id === id);
  if (incident === undefined) throw notFound();
  if (incident.version !== version) {
    throw conflict('다른 사람이 먼저 고쳤습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.');
  }
  if (
    incident.status !== 'OPEN' ||
    incident.intrusionIncidentId !== null ||
    incident.externalIntrusion === 'NO'
  ) {
    throw conflict('이미 침해사고 기록과 연결한 유출 사고입니다.');
  }
  const cleared = {
    status: incident.intrusionReportStatus,
    at: incident.intrusionReportedAt,
    note: incident.intrusionReportNote,
    late: incident.lateReason,
  };
  Object.assign(incident, {
    intrusionIncidentId: intrusionId,
    intrusionReportStatus: null,
    intrusionReportedAt: null,
    intrusionReportNote: null,
    version: incident.version + 1,
  });
  return cleared;
}

/** 이 묶음의 주소가 아니면 null */
export function routeIntrusionIncidents(
  state: IntrusionIncidentsState,
  privacy: PrivacyIncidentsState,
  host: PrivacyHost,
  request: ContentRequest,
): Reply | null {
  const { method, path, url, body } = request;
  if (path !== BASE && !path.startsWith(`${BASE}/`)) return null;
  if (!host.superAdmin) throw forbidden('이 기능은 최고관리자만 사용할 수 있습니다.');
  host.requireReauth();
  const reply = (incident: Incident, status = 200): Reply => ({
    status,
    body: view(incident, privacy),
  });

  if (path === BASE && method === 'GET') {
    const status = url.searchParams.get('status');
    const items = state.incidents
      .filter((item) => status === null || item.status === status)
      .sort((a, b) => Date.parse(b.values.knownAt) - Date.parse(a.values.knownAt));
    return {
      status: 200,
      body: paged(
        items.map((item) => view(item, privacy)),
        url,
      ),
    };
  }
  if (path === BASE && method === 'POST') {
    const incident: Incident = {
      id: state.nextId,
      values: readValues(body['values']),
      status: 'OPEN',
      closedAt: null,
      createdByName: '김관리',
      createdAt: iso(Date.now()),
      updatedByName: null,
      updatedAt: null,
      version: 0,
    };
    if (body['privacyIncident'] !== null && body['privacyIncident'] !== undefined) {
      linkPrivacy(privacy, body['privacyIncident'], incident.id);
    }
    state.nextId += 1;
    state.incidents.push(incident);
    return reply(incident, 201);
  }
  if (path === `${BASE}/profile` && method === 'GET') return { status: 200, body: PROFILE };

  const match = /^\/api\/admin\/intrusion-incidents\/(\d+)(?:\/([a-z-]+))?$/.exec(path);
  if (match === null) return null;
  const incident = state.incidents.find((item) => item.id === Number(match[1]));
  if (incident === undefined) throw notFound();
  const action = match[2];
  if (action === undefined && method === 'GET') return reply(incident);
  if (body['version'] !== incident.version) {
    throw conflict('다른 사람이 먼저 고쳤습니다. 화면을 새로 고친 뒤 다시 시도해 주세요.');
  }
  const change = (next: Partial<Incident>) => {
    Object.assign(incident, next, {
      version: incident.version + 1,
      updatedByName: '김관리',
      updatedAt: iso(Date.now()),
    });
    return reply(incident);
  };
  if (action === 'reopen' && method === 'POST') return change({ status: 'OPEN', closedAt: null });
  if (incident.status !== 'OPEN') {
    throw conflict('종결한 침해사고 기록은 수정할 수 없습니다. 종결을 취소한 뒤 수정해 주세요.');
  }
  if (action === undefined && method === 'PUT') {
    return change({ values: readValues(body['values']) });
  }
  if (action === 'close' && method === 'POST') {
    if (view(incident, privacy).closeBlockers.length > 0) {
      throw conflict('종결하기 전에 채울 항목이 남아 있습니다.');
    }
    return change({ status: 'CLOSED', closedAt: iso(Date.now()) });
  }
  if (action === 'privacy-incidents' && method === 'POST') {
    const cleared = linkPrivacy(privacy, body['privacyIncident'], incident.id);
    const { values } = incident;
    const moved =
      values.reportStatus === 'PENDING' && cleared.status !== null && cleared.status !== 'PENDING';
    return change(
      moved && cleared.status !== null
        ? {
            values: {
              ...values,
              reportStatus: cleared.status,
              reportedAt: cleared.at,
              reportNote: cleared.note,
              lateReason: values.lateReason ?? cleared.late,
              reliefStatus: cleared.status === 'NOT_APPLICABLE' ? null : 'PENDING',
            },
          }
        : {},
    );
  }
  return null;
}
