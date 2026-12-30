import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

/** 정보주체 요구 기록의 API */
export const PRIVACY_REQUESTS_PATH = '/privacy-requests';
/** 정보주체 요구에서 기록의 관리 화면으로 갈 때 붙이는 쿼리(요구 번호). 그 화면 위에 돌아가는 링크가 보인다 */
export const PRIVACY_REQUEST_RETURN_PARAM = 'privacyRequest';
export const PRIVACY_REQUESTS_MENU = 'privacy-requests';

type Schemas = components['schemas'];

export type PrivacyRequestSummary = Schemas['PrivacyRequestSummary'];
export type PrivacyRequestDetail = Schemas['PrivacyRequestDetail'];
export type PrivacyRequestProfile = Schemas['PrivacyRequestProfile'];
export type PrivacyRequestEntry = Schemas['PrivacyRequestEntryRequest'];
export type PrivacyRequestDecision = Schemas['PrivacyDecisionRequest'];
export type PrivacyRequestDeferral = Schemas['PrivacyDeferRequest'];
/** 열람 요구의 "제3자 제공 현황"과 "추가로 이용한 목적", 원본 명단에서 확인할 제공 */
export type PrivacyRequestProvisions = Schemas['AccessProvisionsView'];
export type PrivacyRequestProvisionItem = Schemas['ProvisionItem'];
export type PrivacyRequestUnlistedItem = Schemas['UnlistedItem'];
/** 계속 제공 줄: 동의 근거면 동의한 기간과 함께 */
export type PrivacyRequestContinuousItem = Schemas['ContinuousProvision'];
/** 원본에서 확인할 계속 제공 (사이트 밖 동의·기록 밖 대상) */
export type PrivacyRequestOutsideContinuousItem = Schemas['OutsideContinuousItem'];
export type PrivacyRequestNotice = Schemas['PrivacyNoticeRequest'];
/** "요구가 아님"으로 지우기 */
export type PrivacyRequestDismissal = Schemas['PrivacyDismissRequest'];
/** 확인되지 않아 닫기 */
export type PrivacyRequestUnverifiedClosing = Schemas['PrivacyUnverifiedRequest'];
export type PrivacyRequestChannel = PrivacyRequestDetail['channel'];
export type PrivacyRequestKind = PrivacyRequestDetail['kinds'][number];
export type PrivacyRequestRelation = PrivacyRequestDetail['relation'];
/** 대리권을 확인한 서류의 종류 (시행령 제45조 ②) */
export type RepresentativeProof = NonNullable<PrivacyRequestDetail['representativeProof']>;
export type PrivacyRequestOutcome = NonNullable<PrivacyRequestDetail['outcome']>;
export type PrivacyRefusalBasis = NonNullable<PrivacyRequestDetail['refusalBasis']>;
export type PrivacyRequestState = PrivacyRequestDetail['state'];
/** 탈퇴한 회원이 남긴 글 하나 */
export type WithdrawnContentView = Schemas['WithdrawnContentView'];
export type WithdrawnChoice = NonNullable<PrivacyRequestDetail['withdrawnChoice']>;
export type ContentResult = PrivacyRequestDetail['contents'][number]['result'];
export const WITHDRAWN_CHOICES = [
  'IDENTIFIABLE',
  'UNVERIFIED',
  'KEEP',
] as const satisfies readonly WithdrawnChoice[];
/** 목록의 필터: 모두, 종결 전, 종결 */
export type PrivacyRequestFilter = 'all' | 'open' | 'closed';

/** 새로 고를 수 있는 받은 경로. `UNRECORDED`(법적 보류 화면에서 경로 없이 적은 요구)는 고를 수 없다 */
export const PRIVACY_REQUEST_CHANNELS = [
  'ONLINE',
  'EMAIL',
  'PHONE',
  'LETTER',
  'VISIT',
  'OTHER',
] as const satisfies readonly PrivacyRequestChannel[];
export const PRIVACY_REQUEST_KINDS = [
  'ACCESS',
  'CORRECTION',
  'DELETION',
  'SUSPENSION',
  'CONSENT_WITHDRAWAL',
  'OTHER',
] as const satisfies readonly PrivacyRequestKind[];
export const PRIVACY_REQUEST_RELATIONS = [
  'SELF',
  'LEGAL_REPRESENTATIVE',
  'OTHER_LEGAL_REPRESENTATIVE',
  'DELEGATE',
] as const satisfies readonly PrivacyRequestRelation[];
/** 법정대리인이 고를 수 있는 확인 서류. 위임받은 대리인은 늘 위임장이다 */
export const REPRESENTATIVE_PROOFS = [
  'POWER_OF_ATTORNEY',
  'LEGAL_REPRESENTATION_DOCUMENT',
  'OTHER',
] as const satisfies readonly RepresentativeProof[];
/** "그 밖의 방법"에 적는 방법의 길이(서버 `PrivacyRequests.REPRESENTATIVE_PROOF_NOTE_MAX`) */
export const REPRESENTATIVE_PROOF_NOTE_MAX = 200;
export const PRIVACY_REQUEST_OUTCOMES = [
  'DONE',
  'PARTIAL',
  'REFUSED',
  'NO_DATA',
  'WITHDRAWN',
] as const satisfies readonly PrivacyRequestOutcome[];

/*
 * 서버와 같은 선택지 규칙. 화면이 고르게 한 것을 서버가 거부하지 않게, 두 쪽의 테스트가 같은 표(`test/fixtures/save-choices.json`)를
 * 읽는다. 여기나 서버를 고치면 표도 고친다.
 */

/** 이 요구에 정할 수 없는 결과인지: 일부 제한은 열람 요구에만, 정보 없음은 보류에 이어진 요구가 아닐 때만 정한다 */
export function outcomeBlocked(
  outcome: PrivacyRequestOutcome,
  request: Pick<PrivacyRequestDetail, 'kinds' | 'superAdminRequired'>,
): boolean {
  if (outcome === 'PARTIAL') return !request.kinds.includes('ACCESS');
  return outcome === 'NO_DATA' && request.superAdminRequired;
}

/** 이 요구의 종류에 보일 거절 근거. 공공기관만 쓰는 것(`publicOnly`)은 뺀다(이유는 `notListedBasesFor`로 도움말에 보인다) */
export function refusalBasesFor(
  profile: Pick<PrivacyRequestProfile, 'refusalBases'>,
  kinds: readonly PrivacyRequestKind[],
): PrivacyRequestProfile['refusalBases'] {
  return profile.refusalBases.filter(
    (basis) => !basis.publicOnly && basis.kinds.some((kind) => kinds.includes(kind)),
  );
}

const PUBLIC_ONLY_BASES = ['A35_4_3', 'A37_2_3'] as const;

/** 이 요구의 종류에 해당하는 조문이지만 공공기관만 써서 선택지에 없는 근거: 번호가 건너뛰는 이유를 도움말에 적는다 */
export function notListedBasesFor(
  profile: Pick<PrivacyRequestProfile, 'refusalBases'>,
  kinds: readonly PrivacyRequestKind[],
): (typeof PUBLIC_ONLY_BASES)[number][] {
  return PUBLIC_ONLY_BASES.filter((name) =>
    profile.refusalBases.some(
      (basis) =>
        basis.basis === name &&
        basis.publicOnly &&
        basis.kinds.some((kind) => kinds.includes(kind)),
    ),
  );
}

/** 요구한 사람마다 고를 수 있는 확인 서류. 본인이면 없고 위임받은 대리인은 위임장뿐이다 */
export function proofsFor(relation: PrivacyRequestRelation | ''): readonly RepresentativeProof[] {
  if (relation === 'DELEGATE') return ['POWER_OF_ATTORNEY'];
  return relation === 'LEGAL_REPRESENTATIVE' || relation === 'OTHER_LEGAL_REPRESENTATIVE'
    ? REPRESENTATIVE_PROOFS
    : [];
}

/** 본인(대리인) 확인이 되지 않은 사유 */
export type UnverifiedReason = NonNullable<PrivacyRequestDetail['unverifiedReason']>;
export const UNVERIFIED_REASONS = [
  'NO_RESPONSE',
  'INSUFFICIENT',
  'MISMATCH',
] as const satisfies readonly UnverifiedReason[];
/** 확인을 요청한 연락 경로 */
export type VerificationChannel = PrivacyRequestDetail['verificationRequests'][number]['channel'];
export const VERIFICATION_CHANNELS = [
  'PHONE',
  'TEXT_MESSAGE',
  'EMAIL',
  'LETTER',
  'VISIT',
  'OTHER',
] as const satisfies readonly VerificationChannel[];

export const PRIVACY_REQUESTS_URL = '/api/admin/privacy-requests';
export const PRIVACY_REQUESTS_PROFILE_URL = `${PRIVACY_REQUESTS_URL}/profile`;
export const PRIVACY_REQUEST_NEW_PATH = `${PRIVACY_REQUESTS_PATH}/new`;

export function privacyRequestsUrl(
  filter: PrivacyRequestFilter,
  page: number,
  size: number,
): string {
  return listUrl(
    PRIVACY_REQUESTS_URL,
    { page, size },
    { state: filter === 'all' ? undefined : filter },
  );
}

export function privacyRequestUrl(id: number): string {
  return `${PRIVACY_REQUESTS_URL}/${id}`;
}

export function privacyRequestProvisionsUrl(id: number): string {
  return `${privacyRequestUrl(id)}/provisions`;
}

/** 원본 명단 확인을 받는 결과: 거절·거둬들임은 받지 않는다 */
export const UNLISTED_CHECK_OUTCOMES = ['DONE', 'PARTIAL', 'NO_DATA'] as const;

export function privacyRequestPath(id: number): string {
  return `${PRIVACY_REQUESTS_PATH}/${id}`;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 정보주체 요구 API (`PrivacyRequestController`). 메뉴 `privacy-requests`의 권한으로 쓴다:
 * 조회 VIEW, 접수 CREATE, 고치기·연기·결정·통지 UPDATE. 자동 삭제 보류에 이어진 요구(`superAdminRequired`)는
 * 결정·연기·통지를 최고관리자만 하고(다른 사람은 409), 보류 번호(`holdId`)는 최고관리자에게만 온다.
 * 통지를 적으면 종결하고, 민간 운영 주체은 요구한 사람의 이름·연락처 원문을 지운다.
 */
export function createPrivacyRequestsApi(client: ApiClient) {
  return {
    profile: (signal?: AbortSignal) =>
      client.get<PrivacyRequestProfile>(PRIVACY_REQUESTS_PROFILE_URL, withSignal(signal)),
    list: (filter: PrivacyRequestFilter, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<PrivacyRequestSummary>>(
        privacyRequestsUrl(filter, page, size),
        withSignal(signal),
      ),
    get: (id: number, signal?: AbortSignal) =>
      client.get<PrivacyRequestDetail>(privacyRequestUrl(id), withSignal(signal)),
    register: (body: PrivacyRequestEntry) =>
      client.post<PrivacyRequestDetail>(PRIVACY_REQUESTS_URL, body),
    update: (id: number, body: PrivacyRequestEntry) =>
      client.put<PrivacyRequestDetail>(privacyRequestUrl(id), body),
    /** 열람 응답에 나갈 제공 현황(메뉴 조회 권한). 숨김 행은 건수도 오지 않는다 */
    provisions: (id: number, signal?: AbortSignal) =>
      client.get<PrivacyRequestProvisions>(privacyRequestProvisionsUrl(id), withSignal(signal)),
    defer: (id: number, body: PrivacyRequestDeferral) =>
      client.post<PrivacyRequestDetail>(`${privacyRequestUrl(id)}/defer`, body),
    decide: (id: number, body: PrivacyRequestDecision) =>
      client.post<PrivacyRequestDetail>(`${privacyRequestUrl(id)}/decision`, body),
    notice: (id: number, body: PrivacyRequestNotice) =>
      client.post<PrivacyRequestDetail>(`${privacyRequestUrl(id)}/notice`, body),
    /** 홈페이지로 받은 제출이 요구가 아니면 지운다(본인 확인·결정 전만, 아니면 409). 204 */
    closeUnverified: (id: number, body: PrivacyRequestUnverifiedClosing) =>
      client.post<PrivacyRequestDetail>(`${privacyRequestUrl(id)}/close-unverified`, body),
    dismiss: (id: number, body: PrivacyRequestDismissal) =>
      client.post<undefined>(`${privacyRequestUrl(id)}/dismiss`, body),
    /** 탈퇴한 회원이 남긴 글을 공개 주소로 찾는다(없거나 탈퇴 회원의 글이 아니면 404) */
    withdrawnContent: (address: string) =>
      client.get<WithdrawnContentView>(
        `${PRIVACY_REQUESTS_URL}/withdrawn-content?${new URLSearchParams({ address }).toString()}`,
      ),
  };
}

export type PrivacyRequestsApi = ReturnType<typeof createPrivacyRequestsApi>;

export function usePrivacyRequestsApi(): PrivacyRequestsApi {
  const { client } = useAuth();
  return useMemo(() => createPrivacyRequestsApi(client), [client]);
}

const DAY = 24 * 60 * 60 * 1000;

/** 두 한국 날짜(`YYYY-MM-DD`) 사이의 날 수(`to - from`) */
export function daysBetween(from: string, to: string): number {
  return Math.round((Date.parse(`${to}T00:00:00Z`) - Date.parse(`${from}T00:00:00Z`)) / DAY);
}
