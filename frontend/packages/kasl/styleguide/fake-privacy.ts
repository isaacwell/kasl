import type { ContentRequest } from './fake-content.ts';
import type { DataSubjectHost } from './fake-data-subjects.ts';
import type { Reply } from './fake-http.ts';
import {
  type IntrusionIncidentsState,
  createIntrusionIncidents,
  routeIntrusionIncidents,
} from './fake-intrusion-incidents.ts';
import {
  type PrivacyIncidentsState,
  createPrivacyIncidents,
  routePrivacyIncidents,
} from './fake-privacy-incidents.ts';
import {
  type PrivacyProvisionsState,
  createPrivacyProvisions,
  fakeLedger,
  routePrivacyProvisions,
} from './fake-privacy-provisions.ts';
import {
  type PrivacyRequestsState,
  createPrivacyRequests,
  routePrivacyRequests,
} from './fake-privacy-requests.ts';

/**
 * 가짜 개인정보 기록 API: 정보주체 요구(`/api/admin/privacy-requests`, 메뉴 `privacy-requests`),
 * 유출 사고와 통지 경로(`/api/admin/privacy-incidents`, 최고관리자+재인증), 침해사고 기록(`/api/admin/intrusion-incidents`), 제공 기록·대장(`/api/admin/privacy-provisions`).
 * 화면의 흐름과 접근성을 보는 데만 쓴다. 서버의 검사는 백엔드 테스트가 본다.
 */

/** 화면 묶음이 따로 채우는 상태 (`fake-privacy-requests.ts`, `fake-privacy-incidents.ts`, `fake-intrusion-incidents.ts`, `fake-privacy-provisions.ts`) */
export interface PrivacyState {
  requests: PrivacyRequestsState;
  incidents: PrivacyIncidentsState;
  intrusions: IntrusionIncidentsState;
  provisions: PrivacyProvisionsState;
}

/** 관리자 API가 묻는 것 */
export interface PrivacyHost {
  superAdmin: boolean;
  /** 메뉴 권한 (`privacy-requests:VIEW` 등) */
  can: (menu: string, action: string) => boolean;
  /** 재인증이 지났으면 403 `reauth-required`를 던진다 */
  requireReauth: () => void;
  /** 정보주체의 원천(대장의 대상 정보주체, 요구의 기록 고르기) */
  subjects: DataSubjectHost;
}

export function createPrivacy(now: number = Date.now()): PrivacyState {
  return {
    requests: createPrivacyRequests(now),
    incidents: createPrivacyIncidents(now),
    intrusions: createIntrusionIncidents(now),
    provisions: createPrivacyProvisions(now),
  };
}

/** 관리자 API. 이 묶음의 주소가 아니면 null */
export function routePrivacy(
  state: PrivacyState,
  host: PrivacyHost,
  request: ContentRequest,
): Reply | null {
  return (
    routePrivacyRequests(state.requests, host, request, fakeLedger(state.provisions, host)) ??
    routePrivacyIncidents(state.incidents, host, request) ??
    routeIntrusionIncidents(state.intrusions, state.incidents, host, request) ??
    routePrivacyProvisions(state.provisions, host, request)
  );
}
