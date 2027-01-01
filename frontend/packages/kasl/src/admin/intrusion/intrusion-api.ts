import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { instantToKst } from '../content/kst.ts';
import { listUrl } from '../content/list.tsx';

/** 침해사고 기록의 화면 주소와 기능 키 */
export const INTRUSION_INCIDENTS_PATH = '/intrusion-incidents';
export const INTRUSION_INCIDENT_NEW_PATH = `${INTRUSION_INCIDENTS_PATH}/new`;
export const FEATURE_INTRUSION_INCIDENTS = 'intrusion-incidents';

/*
 * 침해사고 기록 (`IntrusionIncidentController`). 최고관리자 전용이고 조회까지 재인증이 필요하다. 신고·이용자 통지·피해구제 사항 제출을
 * 사고 하나에 기록한다. 개인정보에 영향이 있는 사고는 유출 사고와 연결해 두 기록이 함께 남는다. 타입은 백엔드 명세에서 만든 것에 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

export const INTRUSION_INCIDENTS_URL = '/api/admin/intrusion-incidents';
export const INTRUSION_INCIDENT_PROFILE_URL = `${INTRUSION_INCIDENTS_URL}/profile`;

export const intrusionIncidentUrl = (id: number) => `${INTRUSION_INCIDENTS_URL}/${id}`;
export const intrusionIncidentsUrl = (page: number, size: number) =>
  listUrl(INTRUSION_INCIDENTS_URL, { page, size });
/** 유출 사고와 연결할 수 있는 기록. 열린 침해사고는 많아야 몇 건이라 한 쪽만 받는다 */
export const openIntrusionIncidentsUrl = () =>
  listUrl(INTRUSION_INCIDENTS_URL, { page: 1, size: 100 }, { status: 'OPEN' });
export const intrusionIncidentPath = (id: number) => `${INTRUSION_INCIDENTS_PATH}/${id}`;
/** 유출 사고의 값을 채운 채 여는 등록 화면. 등록하면 그 유출 사고와 이어진다 */
export const intrusionFromPrivacyPath = (privacyIncidentId: number) =>
  `${INTRUSION_INCIDENT_NEW_PATH}?privacy=${privacyIncidentId}`;

export type IntrusionIncident = Schemas['IntrusionIncidentView'];
export type IntrusionRequestValues = Schemas['IntrusionForm'];
/** 입력 확인에 사용하는 법정 값과 보관 햇수. 원본은 서버의 `ComplianceDefaults` */
export type IntrusionRules = Schemas['IntrusionProfile'];
export type Outage = IntrusionIncident['values']['outage'];
export type UserInfoImpact = IntrusionIncident['values']['userInfoImpact'];
export type ReportStatus = IntrusionIncident['values']['reportStatus'];
export type UserNoticeStatus = IntrusionIncident['values']['userNoticeStatus'];
export type ReliefStatus = NonNullable<IntrusionIncident['values']['reliefStatus']>;
export type NoticeTarget = IntrusionIncident['noticeTargets'][number];

export const OUTAGES = ['YES', 'NO'] as const satisfies readonly Outage[];
export const USER_INFO_IMPACTS = [
  'NONE',
  'PERSONAL',
  'OTHER',
  'UNKNOWN',
] as const satisfies readonly UserInfoImpact[];
export const USER_NOTICE_STATUSES = [
  'NOTIFIED',
  'PENDING',
  'COVERED',
  'NOT_REQUIRED',
] as const satisfies readonly UserNoticeStatus[];
export const RELIEF_STATUSES = [
  'SUBMITTED',
  'PENDING',
  'NOT_SUBMITTED',
] as const satisfies readonly ReliefStatus[];

const HOUR = 3_600_000;
const DAY = 24 * HOUR;

/** 날짜(`YYYY-MM-DD`)에 날수를 더한다 */
export const addDays = (date: string, days: number): string =>
  new Date(Date.parse(date) + days * DAY).toISOString().slice(0, 10);

/** 이용자 통지 대상에 드는 이유(서버의 `IntrusionIncident.noticeTargets`와 같은 판단). 저장하기 전의 입력에 사용한다 */
export function noticeTargetsOf(
  values: {
    outageFrom: string | null;
    outageUntil: string | null;
    userInfoImpact: UserInfoImpact | '';
  },
  rules: Pick<IntrusionRules, 'noticeMinOutageHours'>,
  now: number,
): NoticeTarget[] {
  const from = values.outageFrom === null ? NaN : Date.parse(values.outageFrom);
  const until = values.outageUntil === null ? now : Date.parse(values.outageUntil);
  return [
    ...(until - from >= rules.noticeMinOutageHours * HOUR ? (['OUTAGE'] as const) : []),
    ...(values.userInfoImpact !== '' && values.userInfoImpact !== 'NONE'
      ? (['USER_INFO'] as const)
      : []),
  ];
}

/** 제출 기한이 지났는지. 마지막 날까지는 지나지 않은 것이다(한국 날짜) */
export const reliefOverdue = (deadline: string, now: number): boolean =>
  instantToKst(now).date > deadline;

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/** 연결할 유출 사고와 화면이 읽은 버전 */
type PrivacyRef = Schemas['PrivacyIncidentRef'];

export function createIntrusionIncidentsApi(client: ApiClient) {
  return {
    list: (page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<IntrusionIncident>>(
        intrusionIncidentsUrl(page, size),
        withSignal(signal),
      ),
    listOpen: (signal?: AbortSignal) =>
      client.get<PageResponse<IntrusionIncident>>(openIntrusionIncidentsUrl(), withSignal(signal)),
    get: (id: number, signal?: AbortSignal) =>
      client.get<IntrusionIncident>(intrusionIncidentUrl(id), withSignal(signal)),
    profile: (signal?: AbortSignal) =>
      client.get<IntrusionRules>(INTRUSION_INCIDENT_PROFILE_URL, withSignal(signal)),
    /** 등록한다. 유출 사고에서 만들면 함께 연결하고, 유출 사고에 입력한 침해사고 신고는 비워진다 */
    open: (values: IntrusionRequestValues, privacyIncident: PrivacyRef | null) =>
      client.post<IntrusionIncident>(INTRUSION_INCIDENTS_URL, { values, privacyIncident }),
    update: (id: number, values: IntrusionRequestValues, version: number) =>
      client.put<IntrusionIncident>(intrusionIncidentUrl(id), { values, version }),
    /** 이미 있는 유출 사고와 연결한다. 되돌릴 수 없다 */
    link: (id: number, privacyIncident: PrivacyRef, version: number) =>
      client.post<IntrusionIncident>(`${intrusionIncidentUrl(id)}/privacy-incidents`, {
        privacyIncident,
        version,
      }),
    close: (id: number, version: number) =>
      client.post<IntrusionIncident>(`${intrusionIncidentUrl(id)}/close`, { version }),
    reopen: (id: number, version: number) =>
      client.post<IntrusionIncident>(`${intrusionIncidentUrl(id)}/reopen`, { version }),
  };
}

export type IntrusionIncidentsApi = ReturnType<typeof createIntrusionIncidentsApi>;

export function useIntrusionIncidentsApi(): IntrusionIncidentsApi {
  const { client } = useAuth();
  return useMemo(() => createIntrusionIncidentsApi(client), [client]);
}
