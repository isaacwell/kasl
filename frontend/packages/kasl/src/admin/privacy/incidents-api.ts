import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

/** 유출 사고의 API */
export const PRIVACY_INCIDENTS_PATH = '/privacy-incidents';
export const FEATURE_PRIVACY_INCIDENTS = 'privacy-incidents';

/*
 * 유출 사고와 통지 (`PrivacyIncidentController`, `FormIncidentNoticeController`). 최고관리자 전용이고 조회까지 재인증이 필요하다.
 * 사고 하나에 통지 여럿을 경로마다 기록한다. 메일 경로(회원·폼·댓글)는 경로마다 미리 보기·보내기 주소가 따로 있고(`/channels`가 알려 준다),
 * 직접 알림·홈페이지 게시는 기록만 한다. 타입은 백엔드 명세에서 만든 것에 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

export const PRIVACY_INCIDENTS_URL = '/api/admin/privacy-incidents';
export const PRIVACY_INCIDENT_CHANNELS_URL = `${PRIVACY_INCIDENTS_URL}/channels`;
export const PRIVACY_INCIDENT_PROFILE_URL = `${PRIVACY_INCIDENTS_URL}/profile`;
export const FORM_NOTICE_CHOICES_URL = `${PRIVACY_INCIDENT_CHANNELS_URL}/form-mail/forms`;

export const privacyIncidentUrl = (id: number) => `${PRIVACY_INCIDENTS_URL}/${id}`;
export const privacyIncidentsUrl = (page: number, size: number) =>
  listUrl(PRIVACY_INCIDENTS_URL, { page, size });
export const failedRecipientsUrl = (id: number, noticeId: number, page: number, size: number) =>
  listUrl(`${privacyIncidentUrl(id)}/notices/${noticeId}/failed-recipients`, { page, size });
export const privacyIncidentPath = (id: number) => `${PRIVACY_INCIDENTS_PATH}/${id}`;
export const noticeDraftUrl = (id: number) => `${privacyIncidentUrl(id)}/notice-draft`;
/** 통지문 작성 화면. `tab`은 2단계에서 열 통지문(`POSTING`이면 홈페이지 게시문), `next`는 다음 통지문을 새로 시작한다 */
export const noticeDraftPath = (id: number, open: { tab?: string; next?: boolean } = {}) =>
  `${privacyIncidentPath(id)}/notice-draft${
    open.next === true
      ? '?next=1'
      : open.tab === undefined
        ? ''
        : `?step=text&tab=${encodeURIComponent(open.tab)}`
  }`;
export const PRIVACY_INCIDENT_NEW_PATH = `${PRIVACY_INCIDENTS_PATH}/new`;
/** 침해사고 기록의 값을 채운 채 여는 등록 화면. 기록을 시작하면 그 침해사고 기록과 이어진다 */
export const privacyIncidentFromIntrusionPath = (intrusionIncidentId: number) =>
  `${PRIVACY_INCIDENT_NEW_PATH}?intrusion=${intrusionIncidentId}`;

export type PrivacyIncident = Schemas['PrivacyIncident'];
export type IncidentNotice = Schemas['Notice'];
export type IncidentChannel = Schemas['ChannelView'];
/** 통지 이메일을 끝내 전송하지 못한 사람. 볼 때마다 개인정보 접속기록에 남는다 */
export type FailedRecipients = Schemas['FailedRecipients'];
export type FailedRecord = Schemas['FailedRecord'];
export type IncidentRequest = Schemas['IncidentRequest'];
export type ManualNoticeRequest = Schemas['ManualNoticeRequest'];
export type FormChoice = Schemas['FormChoice'];
export type FormNoticePreview = Schemas['FormNoticePreview'];
export type FormNoticeTarget = Schemas['FormNoticeTargetRequest'];
export type FormNoticeRequest = Schemas['FormNoticeRequest'];
/** 입력 확인에 쓰는 법정 값(기한 시간, 신고 대상 인원, 게시 일수). 원본은 서버의 `ComplianceDefaults` */
export type IncidentRules = Schemas['IncidentProfile'];

export type IncidentKind = PrivacyIncident['kind'];
export type IncidentGroup = PrivacyIncident['affectedGroups'][number];
export type IncidentAnswer = PrivacyIncident['sensitiveOrUnique'];
export type ReportStatus = PrivacyIncident['reportStatus'];
export type IntrusionReportStatus = NonNullable<PrivacyIncident['intrusionReportStatus']>;
export type NoticeKind = IncidentNotice['kind'];
export type NoticePurpose = NonNullable<IncidentNotice['purpose']>;
export type FormSubmissionStatus = NonNullable<FormNoticeTarget['statuses']>[number];

export const INCIDENT_KINDS = ['BREACH', 'POSSIBILITY'] as const satisfies readonly IncidentKind[];
export const INCIDENT_GROUPS = [
  'MEMBERS',
  'FORM_SUBMITTERS',
  'GUEST_COMMENTERS',
  'REPORTERS',
  'ADMINS',
  'OTHER',
] as const satisfies readonly IncidentGroup[];
/** 예·아니요·모름. 기본값이 없고 모름은 예로 다룬다 */
export const INCIDENT_ANSWERS = [
  'YES',
  'NO',
  'UNKNOWN',
] as const satisfies readonly IncidentAnswer[];
export const REPORT_STATUSES = [
  'REPORTED',
  'PENDING',
  'NOT_REQUIRED',
  'MITIGATED',
] as const satisfies readonly ReportStatus[];
export const INTRUSION_REPORT_STATUSES = [
  'REPORTED',
  'PENDING',
  'COVERED',
  'NOT_APPLICABLE',
] as const satisfies readonly IntrusionReportStatus[];
export const NOTICE_KINDS = [
  'BREACH',
  'POSSIBILITY',
  'FOLLOW_UP',
  'NOT_LEAKED',
] as const satisfies readonly NoticeKind[];
/*
 * 유출 통지문 (`IncidentNoticeDraftController`). 사고 하나에 한 벌이고 이메일 경로, 홈페이지 게시, 직접 알림의 기록이 함께 쓴다.
 * 저장하는 것만으로는 메일이 나가지 않는다. 고치는 주소는 모두 통지문 전체(`NoticeDraftView`)를 돌려준다.
 */
export type NoticeDraftView = Schemas['IncidentNoticeDraftView'];
export type NoticeDraft = Schemas['IncidentNoticeDraft'];
export type NoticeAnswers = Schemas['IncidentNoticeAnswers'];
export type LeakedItem = NoticeAnswers['leakedItems'][string]['items'][number];
export type LeakedMeasure = NoticeAnswers['measures'][number];
/** 사고의 유형: 유출, 분실, 도난, 위조·변조·훼손. 모두 통지 대상이고 통지문의 제목과 문장만 달라진다 */
export type IncidentType = NonNullable<NoticeAnswers['incidentType']>;
export type LanguageChoice = NoticeDraft['languages'][string];
export type NoticeTextPreview = Schemas['TextPreview'];
/** 메일 경로의 미리보기에 딸려 오는, 실제로 나갈 이메일. 통지문이 없으면 null이다 */
export type ChannelNoticePreview = Schemas['ChannelPreview'];

/** 통지문의 대상 이름: 유출된 항목이 모두 같을 때의 한 벌, 홈페이지 게시문. 그 밖에는 유출 대상의 이름이다 */
export const VARIANT_ALL = 'ALL';
export const VARIANT_POSTING = 'POSTING';
/** 화면의 통지문이 아니라 따로 쓴 글로 알린 기록 */
export const VARIANT_OTHER_TEXT = 'OTHER_TEXT';
/** 칸 이름 자리에 쓰는 제목의 이름 */
export const SUBJECT_BLOCK = 'subject';

export const INCIDENT_TYPES = [
  'LEAK',
  'LOSS',
  'THEFT',
  'DAMAGE',
] as const satisfies readonly IncidentType[];
export const LEAKED_ITEMS = [
  'NAME',
  'LOGIN_ID',
  'NICKNAME',
  'EMAIL',
  'PASSWORD',
  'MOBILE',
  'HOME_PHONE',
  'WORK_PHONE',
  'BIRTH_DATE',
  'ADDRESS',
  'INQUIRY',
  'ATTACHMENT',
  'COMMENT',
  'IP',
  'RRN',
  'PASSPORT',
  'DRIVER_LICENSE',
  'ALIEN_REGISTRATION',
  'BANK_ACCOUNT',
  'CARD',
  'MORE_UNKNOWN',
  'UNKNOWN',
] as const satisfies readonly LeakedItem[];
/** 고유식별정보(개인정보 보호법 시행령 제19조). 유출되면 1명이라도 신고 대상이다 */
export const UNIQUE_IDENTIFIERS: readonly LeakedItem[] = [
  'RRN',
  'PASSPORT',
  'DRIVER_LICENSE',
  'ALIEN_REGISTRATION',
];
export const PASSWORD_STATES = [
  'HASHED',
  'PLAIN',
  'UNKNOWN',
] as const satisfies readonly NonNullable<NoticeAnswers['passwordState']>[];
export const LEAKED_MEASURES = [
  'BLOCKED',
  'PATCHED',
  'RETRIEVED',
  'DELETED_CONFIRMED',
  'PASSWORD_RESET',
  'SESSIONS_ENDED',
  'POLICE',
  'NONE_YET',
] as const satisfies readonly LeakedMeasure[];
export const FORM_SUBMISSION_STATUSES = [
  'RECEIVED',
  'IN_PROGRESS',
  'ANSWERED',
  'CLOSED',
] as const satisfies readonly FormSubmissionStatus[];

/** 직접 알림과 홈페이지 게시의 경로 이름 (`Notice.channel`) */
export const MANUAL_CHANNEL = 'MANUAL';
export const POSTING_CHANNEL = 'POSTING';

/*
 * 기한과 신고 대상 여부는 서버가 `ComplianceDefaults`로 셈해 사고 응답에 넣는다. 저장하기 전의 입력 확인에 쓰는 법정 값은
 * 프로필(`/profile`)로 받는다. 화면은 법정 값을 따로 들지 않는다.
 */
export const noticeDeadline = (incident: Pick<PrivacyIncident, 'noticeDeadline'>) =>
  Date.parse(incident.noticeDeadline);
/** 지금 지켜야 하는 통지의 기한. 유출 가능성을 알린 뒤 유출을 확인했으면 확인한 때부터의 72시간이다 */
export const currentNoticeDeadline = (
  incident: Pick<PrivacyIncident, 'noticeDeadline' | 'breachNoticeDeadline'>,
) =>
  incident.breachNoticeDeadline === null
    ? noticeDeadline(incident)
    : Date.parse(incident.breachNoticeDeadline);
/** 보호위원회 신고의 기한. 유출된 것을 안 때부터 세므로 유출 가능성만 있는 동안에는 null이다 */
export const reportDeadline = (incident: Pick<PrivacyIncident, 'reportDeadline'>): number | null =>
  incident.reportDeadline === null ? null : Date.parse(incident.reportDeadline);
/** 신고 상태를 보이는 문구의 키. 유출 가능성만 있는 동안에는 신고 의무가 없으므로 "아직 안 함"이라고 재촉하지 않는다 */
export const reportStatusKey = ({
  kind,
  reportStatus,
}: Pick<PrivacyIncident, 'kind' | 'reportStatus'>) =>
  kind === 'POSSIBILITY' && reportStatus === 'PENDING'
    ? ('kasl.privacyIncidents.reportStatus.PENDING.possibility' as const)
    : (`kasl.privacyIncidents.reportStatus.${reportStatus}` as const);
/** 침해사고 신고의 기한. 침해사고 기록과 연결했으면 그 기록에서 계산하므로 null이다 */
export const intrusionReportDeadline = (
  incident: Pick<PrivacyIncident, 'intrusionReportDeadline'>,
): number | null =>
  incident.intrusionReportDeadline === null ? null : Date.parse(incident.intrusionReportDeadline);
/** 이 유출 사고에서 침해사고 신고를 관리하는지(서버의 `PrivacyIncident.intrusionReportExpected`). 침해사고 기록과 연결했으면 그 기록이 관리한다 */
export const intrusionReportExpected = (
  incident: Pick<PrivacyIncident, 'externalIntrusion' | 'intrusionIncidentId'>,
): boolean => incident.externalIntrusion !== 'NO' && incident.intrusionIncidentId === null;
/** 침해사고 기록과 연결할 수 있는지: 열려 있고, 외부의 불법 접근이 아니라고 하지 않았고, 아직 연결하지 않았다 */
export const intrusionLinkable = (
  incident: Pick<PrivacyIncident, 'status' | 'externalIntrusion' | 'intrusionIncidentId'>,
): boolean => incident.status === 'OPEN' && intrusionReportExpected(incident);

/** 한 통도 전송되지 못한 이메일 통지인지. 아무에게도 닿지 않았으므로 알린 것으로 세지 않는다 */
const undelivered = ({ mail }: Pick<IncidentNotice, 'mail'>): boolean =>
  mail !== null && mail.failed > 0 && mail.sent === 0 && mail.pending === 0;

const earliest = (notices: readonly IncidentNotice[]): number | null => {
  const times = notices
    .filter((notice) => !undelivered(notice))
    .map((notice) => Date.parse(notice.sentAt));
  return times.length === 0 ? null : Math.min(...times);
};

/** 첫 통지(게시 포함)의 시각. 없으면 null */
export const firstNoticeAt = (incident: Pick<PrivacyIncident, 'notices'>): number | null =>
  earliest(incident.notices);

/** 첫 유출 통지의 시각. 유출 가능성만 알렸으면 null */
export const firstBreachNoticeAt = (incident: Pick<PrivacyIncident, 'notices'>): number | null =>
  earliest(incident.notices.filter((notice) => notice.kind === 'BREACH'));

/**
 * 유출 가능성을 이메일로 알린 사람 가운데 결과(유출 통지나 유출되지 않음 통지)를 이메일로 받지 못한 사람 수. 직접 알림이나 게시로
 * 결과를 알린 기록(`tally.resultOutsideMail`)이 있으면 그 가운데 누가 받았는지 셀 수 없으므로, 수는 그대로 보이고 종결할 때 확인받는다
 */
export const awaitingResult = ({ tally }: Pick<PrivacyIncident, 'tally'>): number =>
  tally.awaitingResult;

/**
 * 보호위원회에 신고해야 하는데 하지 않았는지(서버의 `PrivacyIncident.reportMissing`). "신고 대상 아님"으로 기록한 뒤 통지한 사람이
 * 늘어 신고 대상이 된 사고도 아직 신고하지 않은 것이다
 */
export const reportMissing = (
  incident: Pick<PrivacyIncident, 'kind' | 'reportStatus' | 'reportRequired'>,
): boolean =>
  incident.kind === 'BREACH' &&
  (incident.reportStatus === 'PENDING' || reportNowRequired(incident));

/** "신고 대상 아님"으로 기록했는데 지금은 신고 대상인지 */
export const reportNowRequired = (
  incident: Pick<PrivacyIncident, 'reportStatus' | 'reportRequired'>,
): boolean => incident.reportStatus === 'NOT_REQUIRED' && incident.reportRequired;

/** 유출 가능성을 알린 사람 모두에게 결과를 알렸는지 종결할 때 확인받아야 하는지(서버의 `NoticeTally.resultUnconfirmed`) */
export const resultUnconfirmed = ({ tally }: Pick<PrivacyIncident, 'tally'>): boolean =>
  tally.awaitingResult > 0 || tally.possibilityOutsideMail;

/** 유출 가능성을 알린 뒤 유출을 확인했는데 유출 통지를 하지 않았는지 */
export const breachNoticeMissing = (
  incident: Pick<PrivacyIncident, 'notices' | 'breachNoticeDeadline'>,
): boolean => incident.breachNoticeDeadline !== null && firstBreachNoticeAt(incident) === null;

/** 통지로 보낸 이메일 가운데 끝내 전송하지 못한 수와 아직 전송 중인 수 */
export const mailCountOf = (
  incident: Pick<PrivacyIncident, 'notices'>,
  state: 'failed' | 'pending',
): number => incident.notices.reduce((sum, notice) => sum + (notice.mail?.[state] ?? 0), 0);

/** 메일 통지에서 연락처를 몰라 보내지 못한 수. 같은 경로로 여러 번 보냈으면 거듭 세지 않고 가장 큰 수를 쓴다 */
export function unknownContactCount(incident: Pick<PrivacyIncident, 'notices'>): number {
  const byChannel = new Map<string, number>();
  for (const { channel, unknownContactCount: count } of incident.notices) {
    byChannel.set(channel, Math.max(byChannel.get(channel) ?? 0, count ?? 0));
  }
  return [...byChannel.values()].reduce((sum, count) => sum + count, 0);
}

/** 직접 알림이나 홈페이지 게시의 기록이 있는지. 어느 대상에게 닿았는지는 관리자가 적은 글뿐이라 셈할 수 없다 */
export function noticedOutsideMail(incident: Pick<PrivacyIncident, 'notices'>): boolean {
  return incident.notices.some(
    (notice) => notice.channel === MANUAL_CHANNEL || notice.channel === POSTING_CHANNEL,
  );
}

/**
 * 그 대상의 메일 경로로 보낸 통지가 없는(한 통도 전송되지 못한 통지는 세지 않는다) 유출 대상(서버의 `PrivacyIncidents.groupsWithoutMailNotice`와 같은 셈).
 * 그 대상의 경로가 이 사이트에 없어도 든다. 종결할 때 서버가 다시 검사한다
 */
export function groupsWithoutMailNotice(
  incident: Pick<PrivacyIncident, 'affectedGroups' | 'notices'>,
  channels: readonly Pick<IncidentChannel, 'key' | 'group'>[],
): IncidentGroup[] {
  const reached = channels
    .filter((channel) =>
      incident.notices.some((notice) => notice.channel === channel.key && !undelivered(notice)),
    )
    .map((channel) => channel.group);
  return incident.affectedGroups.filter((group) => !reached.includes(group));
}

/** `groupsWithoutMailNotice` 가운데 이메일을 보냈지만 한 통도 전송되지 않은 유출 대상. 통지 표에는 그 기록이 있다 */
export function groupsWithUndeliveredMail(
  incident: Pick<PrivacyIncident, 'affectedGroups' | 'notices'>,
  channels: readonly Pick<IncidentChannel, 'key' | 'group'>[],
): IncidentGroup[] {
  return groupsWithoutMailNotice(incident, channels).filter((group) =>
    channels.some(
      (channel) =>
        channel.group === group &&
        incident.notices.some((notice) => notice.channel === channel.key),
    ),
  );
}

/**
 * 저장하기 전의 입력이 보호위원회 신고 대상인지 (개인정보 보호법 제34조 ④, 시행령 제40조 ① 1~3호, 서버의
 * `PrivacyIncidents.reportRequired`와 같은 판단). 유출된 것을 알았을 때의 의무라 유출 가능성만 있으면 아니다. 유출이면 운영 주체가 민감정보를 다루거나(모름 포함), 민감·고유식별정보가 들었거나(모름 포함),
 * 외부 불법 접근이거나(모름 포함), 프로필의 인원(`reportMinSubjects`) 이상이다. 저장한 사고는 응답의 `reportRequired`를 쓴다
 */
export function reportRequired(
  values: {
    kind: IncidentKind | '';
    sensitiveOrUnique: IncidentAnswer | '';
    externalIntrusion: IncidentAnswer | '';
    subjects: number;
  },
  sensitiveOrganization: boolean,
  rules: Pick<IncidentRules, 'reportMinSubjects'>,
): boolean {
  return (
    values.kind !== 'POSSIBILITY' &&
    (sensitiveOrganization ||
      (values.sensitiveOrUnique !== '' && values.sensitiveOrUnique !== 'NO') ||
      (values.externalIntrusion !== '' && values.externalIntrusion !== 'NO') ||
      values.subjects >= rules.reportMinSubjects)
  );
}

/** 늦은 까닭을 받을 일. 까닭으로 인정되는 것이 다르다 */
export type LateDuty = 'breach' | 'possibility' | 'report' | 'intrusion';

/**
 * 기한을 넘긴 통지나 신고(서버의 `PrivacyIncidents.lateMessage`와 같은 판단). 종결할 때 늦은 까닭을 받는다. 유출 통지는 긴급한 조치도
 * 까닭이 되지만(시행령 제39조 ① 단서), 유출 가능성 통지(제39조의3 ① 단서)와 보호위원회 신고(제40조 ① 단서)는 천재지변이나 부득이한 사유만이다.
 * 침해사고 신고(정보통신망법 제48조의3 ①)에는 늦출 수 있는 사유가 정해져 있지 않다
 */
export function lateDuties(incident: PrivacyIncident): LateDuty[] {
  const first = firstNoticeAt(incident);
  const breach = firstBreachNoticeAt(incident);
  const late = (at: string | null, deadline: number | null) =>
    at !== null && deadline !== null && Date.parse(at) > deadline;
  const firstLate = first !== null && first > noticeDeadline(incident);
  const possibilityFirst = breach === null || (first !== null && first < breach);
  const duties: LateDuty[] = [];
  if (
    (firstLate && !possibilityFirst) ||
    (breach !== null &&
      incident.breachNoticeDeadline !== null &&
      breach > Date.parse(incident.breachNoticeDeadline))
  ) {
    duties.push('breach');
  }
  if (firstLate && possibilityFirst) duties.push('possibility');
  if (late(incident.reportedAt, reportDeadline(incident))) duties.push('report');
  if (late(incident.intrusionReportedAt, intrusionReportDeadline(incident))) {
    duties.push('intrusion');
  }
  return duties;
}

/** 메일 통지 경로의 관리자 화면 주소: 서버가 준 API 주소의 끝(`form-notices` 등)을 사고 주소 뒤에 붙인다 */
export function channelNoticePath(id: number, channel: Pick<IncidentChannel, 'path'>): string {
  const last = channel.path.split('/').pop() ?? '';
  return `${privacyIncidentPath(id)}/${last}`;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/** 유출 사고 API. 모두 최고관리자 전용이고 재인증이 필요하다 (403 `reauth-required`면 클라이언트가 재인증 창을 띄운다) */
export function createPrivacyIncidentsApi(client: ApiClient) {
  return {
    list: (page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<PrivacyIncident>>(
        privacyIncidentsUrl(page, size),
        withSignal(signal),
      ),
    get: (id: number, signal?: AbortSignal) =>
      client.get<PrivacyIncident>(privacyIncidentUrl(id), withSignal(signal)),
    /** 입력 확인에 쓰는 법정 값 */
    profile: (signal?: AbortSignal) =>
      client.get<IncidentRules>(PRIVACY_INCIDENT_PROFILE_URL, withSignal(signal)),
    /** 이 사이트에 켜진 메일 통지 경로 */
    channels: (signal?: AbortSignal) =>
      client.get<IncidentChannel[]>(PRIVACY_INCIDENT_CHANNELS_URL, withSignal(signal)),
    open: (body: IncidentRequest) => client.post<PrivacyIncident>(PRIVACY_INCIDENTS_URL, body),
    /** 사고 정보와 신고 기록을 고친다. 값을 모두 보낸다(`version` 포함) */
    update: (id: number, body: IncidentRequest) =>
      client.put<PrivacyIncident>(privacyIncidentUrl(id), body),
    /** 직접 알림(`MANUAL`)·홈페이지 게시(`POSTING`)를 기록한다 */
    recordNotice: (id: number, body: ManualNoticeRequest) =>
      client.post<PrivacyIncident>(`${privacyIncidentUrl(id)}/notices`, body),
    /** 통지 이메일을 끝내 전송하지 못한 사람 */
    failedRecipients: (
      id: number,
      noticeId: number,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<FailedRecipients>(
        failedRecipientsUrl(id, noticeId, page, size),
        withSignal(signal),
      ),
    close: (
      id: number,
      body: {
        mitigation: string;
        lateReason?: string;
        noticeCoverageConfirmed?: boolean;
        possibilityResultConfirmed?: boolean;
        /** 확인할 때 보인, 전송하지 못한 이메일의 수 */
        failedMailCount?: number;
        version: number;
      },
    ) => client.post<PrivacyIncident>(`${privacyIncidentUrl(id)}/close`, body),
    /** 종결한 사고를 다시 연다(추가 통지·수정) */
    reopen: (id: number, version: number) =>
      client.post<PrivacyIncident>(`${privacyIncidentUrl(id)}/reopen`, { version }),
    noticeDraft: (id: number, signal?: AbortSignal) =>
      client.get<NoticeDraftView>(noticeDraftUrl(id), withSignal(signal)),
    /** 통지문을 새로 시작한다. `version`은 앞선 통지문의 버전이고, 없었으면 보내지 않는다 */
    startNoticeDraft: (id: number, body: Schemas['StartRequest']) =>
      client.post<NoticeDraftView>(`${noticeDraftUrl(id)}/start`, body),
    /** 답을 저장하고 직접 고치지 않은 칸을 다시 만든다 */
    saveNoticeAnswers: (id: number, body: Schemas['AnswersRequest']) =>
      client.put<NoticeDraftView>(`${noticeDraftUrl(id)}/answers`, body),
    saveNoticeTexts: (id: number, body: Schemas['TextsRequest']) =>
      client.put<NoticeDraftView>(`${noticeDraftUrl(id)}/texts`, body),
    /** 직접 고친 칸을 버리고 답에 맞춰 다시 만든다 */
    regenerateNoticeText: (id: number, body: Schemas['RegenerateRequest']) =>
      client.post<NoticeDraftView>(`${noticeDraftUrl(id)}/regenerate`, body),
    /** 지금의 이메일 통지문으로 홈페이지 게시문을 만든다 */
    buildNoticePosting: (id: number, version: number) =>
      client.post<NoticeDraftView>(`${noticeDraftUrl(id)}/posting`, { version }),
    /** 저장하지 않은 글로 미리보기를 만든다 */
    previewNoticeText: (id: number, body: Schemas['TextPreviewRequest'], signal?: AbortSignal) =>
      client.post<NoticeTextPreview>(`${noticeDraftUrl(id)}/preview`, body, withSignal(signal)),
    /** 로그인한 관리자의 확인된 주소로만 한 통을 보낸다. 통지 기록은 남지 않는다 */
    testSendNotice: (id: number, body: Schemas['TestSendRequest']) =>
      client.post<null>(`${noticeDraftUrl(id)}/test-send`, body),
    /** 폼 경로: 고를 수 있는 폼과 이메일 항목 */
    formChoices: (signal?: AbortSignal) =>
      client.get<FormChoice[]>(FORM_NOTICE_CHOICES_URL, withSignal(signal)),
    /** 폼 경로: 보내지 않고 받는 사람 수와 나갈 이메일을 본다 */
    formPreview: (id: number, target: FormNoticeTarget) =>
      client.post<FormNoticePreview>(`${privacyIncidentUrl(id)}/form-notices/preview`, target),
    /** 폼 경로: **되돌릴 수 없다**. 대상에게 메일이 나가고 통지 하나가 사고에 더해진다 */
    formSend: (id: number, request: FormNoticeRequest) =>
      client.post<PrivacyIncident>(`${privacyIncidentUrl(id)}/form-notices`, request),
  };
}

export type PrivacyIncidentsApi = ReturnType<typeof createPrivacyIncidentsApi>;

export function usePrivacyIncidentsApi(): PrivacyIncidentsApi {
  const { client } = useAuth();
  return useMemo(() => createPrivacyIncidentsApi(client), [client]);
}
