import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

/** 제공 기록·대장의 API */
export const PRIVACY_PROVISIONS_PATH = '/privacy-provisions';
export const FEATURE_PRIVACY_PROVISIONS = 'privacy-provisions';

type Schemas = components['schemas'];

/** 대장의 한 행 (`PrivacyProvision`) */
export type PrivacyProvision = Schemas['PrivacyProvision'];
/** 적기·고치기 요청 (`ProvisionRequest`) */
export type ProvisionRequest = Schemas['ProvisionRequest'];
/** 고를 수 있는 근거와 오늘 (`ProvisionProfile`) */
export type ProvisionProfile = Schemas['ProvisionProfile'];
/**
 * 근거 하나(조문과 호): 고를 수 있는지, 공공기관 전용인지, 계약(제15조 ① 4호)이라 고를 수 없는 줄인지, 제공받는 자 목록에서만
 * 고르는지, 근거 조문 칸과 판단 글이 꼭 있는지
 */
export type ProvisionBasisView = ProvisionProfile['bases'][number];
/** 근거 조문 (`WARRANT`, `A17_1_1`, `A17_1_2`, `A17_4`, `A18_2`). 제공하지 않은 요청의 행에는 없다(null) */
export type ProvisionBasisArticle = NonNullable<PrivacyProvision['basisArticle']>;
export type ProvisionUseType = PrivacyProvision['useType'];
export type ProvisionStatus = PrivacyProvision['status'];
export type ProvisionRequestType = NonNullable<PrivacyProvision['requestType']>;
export type ProvisionVisibility = NonNullable<PrivacyProvision['visibility']>;
/** 대상 구역 하나: 고른 사람 `PICKED`, 묶음 `GROUP`, 사이트 기록 밖의 사람 `UNLISTED` */
export type ProvisionScope = Schemas['Scope'];
export type ProvisionScopeMethod = ProvisionScope['method'];
/** 적기·고치기의 대상 구역. 이미 있는 구역은 `id`를 보낸다 */
export type ProvisionScopeRequest = Schemas['ScopeRequest'];
/** 같은 정기 제공의 회차들 */
export type ProvisionSeries = Schemas['SeriesView'];
/** 묶음 구역의 명단 다시 만들기 */
export interface ProvisionRebuildRequest {
  /** 새 조건. null이면 지금 조건 */
  condition: Record<string, string> | null;
  asOf: string;
  confirmedCount: number;
  reason: string;
  version: number;
}
/** 제공받는 자 목록의 항목 */
export type ProvisionRecipient = Schemas['ProvisionRecipient'];
/** 목록에 적기·고치기 요청 */
export type RecipientRequest = Schemas['RecipientRequest'];
/** 목록 항목 끝내기 요청 */
export type RecipientEndRequest = Schemas['RecipientEndRequest'];
export type RecipientDelivery = ProvisionRecipient['delivery'];
export type RecipientConsentSource = NonNullable<ProvisionRecipient['consentSource']>;
/** 이용·제공 내역 통지의 점검 표 */
export type NoticeReview = Schemas['NoticeReview'];
export type NoticeGroup = Schemas['NoticeGroup'];
/** 화면이 고르게 하는 이용 구분, 처리 상태, 수사기관 요청의 종류, 열람 표시(화면의 순서) */
export const PROVISION_USE_TYPES: readonly ProvisionUseType[] = ['PURPOSE_OUT_USE', 'THIRD_PARTY'];
export const PROVISION_STATUSES: readonly ProvisionStatus[] = [
  'PROVIDED',
  'WARRANT_REQUESTED',
  'REFUSED',
];
/**
 * 그 요청에 고를 수 있는 처리 상태(서버 `ProvisionLedger`와 같은 규칙). 영장은 수사기관이 영장 없이 요청했을 때(임의제출)만 요구한다.
 * 수사기관의 요청이 아니면(`null`) 뺀다
 */
export const provisionStatusesFor = (requestType: string | null): readonly ProvisionStatus[] =>
  PROVISION_STATUSES.filter(
    (status) => status !== 'WARRANT_REQUESTED' || requestType === 'VOLUNTARY',
  );
export const PROVISION_REQUEST_KINDS = ['WARRANT', 'VOLUNTARY'] as const;
export const PROVISION_VISIBILITIES: readonly ProvisionVisibility[] = ['SHOWN', 'HIDDEN'];
/** 한 행에 둘 수 있는 대상 구역 수 (서버 `PrivacyFeature.PROVISION_MAX_SCOPES`) */
export const PROVISION_MAX_SCOPES = 10;

export const PRIVACY_PROVISIONS_URL = '/api/admin/privacy-provisions';
export const PRIVACY_PROVISION_PROFILE_URL = `${PRIVACY_PROVISIONS_URL}/profile`;

export const PROVISION_RECIPIENTS_URL = `${PRIVACY_PROVISIONS_URL}/recipients`;
export const PROVISION_NOTICE_REVIEW_URL = `${PRIVACY_PROVISIONS_URL}/notice-review`;
/** 제공받는 자 목록 화면의 주소 */
export const PROVISION_RECIPIENTS_PATH = `${PRIVACY_PROVISIONS_PATH}/recipients`;

export function provisionRecipientUrl(id: number): string {
  return `${PROVISION_RECIPIENTS_URL}/${String(id)}`;
}

export function privacyProvisionsUrl(page: number, size: number): string {
  return listUrl(PRIVACY_PROVISIONS_URL, { page, size });
}

export function privacyProvisionUrl(id: number): string {
  return `${PRIVACY_PROVISIONS_URL}/${id}`;
}

/** 대장 내려받기의 주소. 사유는 감사 로그에 남는다 */
export function privacyProvisionsExportUrl(from: string, to: string, reason: string): string {
  const params = new URLSearchParams({ from, to, reason });
  return `${PRIVACY_PROVISIONS_URL}/export?${params.toString()}`;
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 제공 기록·대장 API (`ProvisionLedgerController`). 최고관리자 전용이고 조회까지 재인증이 필요하다.
 * 자동 삭제 보류 화면에서 넘긴 자료도 같은 대장의 행이다(`holdId`).
 */
export function createProvisionsApi(client: ApiClient) {
  return {
    profile: (signal?: AbortSignal) =>
      client.get<ProvisionProfile>(PRIVACY_PROVISION_PROFILE_URL, withSignal(signal)),
    list: (page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<PrivacyProvision>>(
        privacyProvisionsUrl(page, size),
        withSignal(signal),
      ),
    get: (id: number, signal?: AbortSignal) =>
      client.get<PrivacyProvision>(privacyProvisionUrl(id), withSignal(signal)),
    create: (body: ProvisionRequest) => client.post<PrivacyProvision>(PRIVACY_PROVISIONS_URL, body),
    update: (id: number, body: ProvisionRequest) =>
      client.put<PrivacyProvision>(privacyProvisionUrl(id), body),
    /** 같은 정기 제공의 회차들(제공한 날 순서) */
    series: (id: number, signal?: AbortSignal) =>
      client.get<ProvisionSeries>(`${privacyProvisionUrl(id)}/series`, withSignal(signal)),
    /** "이 기록으로 다음 회차 기록"의 입력(저장하지 않는다). 제공한 날과 묶음의 기준일·확인한 인원은 비어 온다 */
    next: (id: number, signal?: AbortSignal) =>
      client.get<ProvisionRequest>(`${privacyProvisionUrl(id)}/next`, withSignal(signal)),
    /** 묶음 구역의 명단을 다시 만든다(사유 필수, 감사 로그) */
    rebuild: (id: number, scopeId: number, body: ProvisionRebuildRequest) =>
      client.post<PrivacyProvision>(`${privacyProvisionUrl(id)}/scopes/${scopeId}/rebuild`, body),
    /** 제공받는 자 목록(쓰는 중인 것 먼저) */
    recipients: (signal?: AbortSignal) =>
      client.get<ProvisionRecipient[]>(PROVISION_RECIPIENTS_URL, withSignal(signal)),
    recipient: (id: number, signal?: AbortSignal) =>
      client.get<ProvisionRecipient>(provisionRecipientUrl(id), withSignal(signal)),
    registerRecipient: (body: RecipientRequest) =>
      client.post<ProvisionRecipient>(PROVISION_RECIPIENTS_URL, body),
    /** 고친다(사유 필수). 제공받는 자·연락처·목적·항목·보유 기간·거부 불이익을 바꾸면 버전이 오른다 */
    updateRecipient: (id: number, body: RecipientRequest) =>
      client.put<ProvisionRecipient>(provisionRecipientUrl(id), body),
    /** 끝낸다(끝난 날과 사유). 지우지 않는다 */
    endRecipient: (id: number, body: RecipientEndRequest) =>
      client.post<ProvisionRecipient>(`${provisionRecipientUrl(id)}/end`, body),
    /** 이용·제공 내역 통지의 점검 표(기본은 지난 1년) */
    noticeReview: (signal?: AbortSignal) =>
      client.get<NoticeReview>(PROVISION_NOTICE_REVIEW_URL, withSignal(signal)),
    /** 기간의 대장을 CSV로 내려받는다(재인증, 사유 필수, 감사 로그) */
    exportLedger: (from: string, to: string, reason: string) =>
      client.download(privacyProvisionsExportUrl(from, to, reason)),
  };
}

export type ProvisionsApi = ReturnType<typeof createProvisionsApi>;

export function useProvisionsApi(): ProvisionsApi {
  const { client } = useAuth();
  return useMemo(() => createProvisionsApi(client), [client]);
}
