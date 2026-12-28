import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  AccessResponseNoticeChoice,
  AccessResponseNoticeView,
  PageResponse,
  ProvisionProfileView,
  RetentionHoldCandidateView,
  RetentionHoldRequest,
  RetentionHoldTypeView,
  RetentionHoldView,
  RetentionNoticePreview,
  RetentionProfileView,
  RetentionAccessRequest,
  RetentionProvisionRequest,
  RetentionSnapshotContent,
  RetentionSnapshotFileContent,
  RetentionSnapshotPreview,
  RetentionSnapshotView,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';
import { targetSearchParams } from '../paging.ts';

export const RETENTION_HOLDS_URL = '/api/admin/retention-holds';
export const RETENTION_HOLD_TYPES_URL = `${RETENTION_HOLDS_URL}/types`;
export const RETENTION_HOLDS_PATH = '/retention-holds';
/** 새 보류 등록 화면 */
export const RETENTION_HOLD_NEW_PATH = `${RETENTION_HOLDS_PATH}/new`;
/**
 * 대상을 채운 새 보류 등록 주소. 회원·폼 제출의 상세에서 바로 건다: 종류와 번호로 찾기를 미리 돌려 결과에서 고른
 * 상태로 연다. 등록은 그대로 그 화면에서 확인하고 누른다
 */
export function retentionHoldNewPathFor(type: string, id: number): string {
  return `${RETENTION_HOLD_NEW_PATH}?${new URLSearchParams({ targetType: type, targetId: String(id) }).toString()}`;
}
/** 보류 하나의 상세 화면 */
export function retentionHoldPath(id: number): string {
  return `${RETENTION_HOLDS_PATH}/${id}`;
}
/** 보류에 이어 수사기관에 제공한 자료를 추가하는 화면 */
export function retentionProvisionNewPath(id: number): string {
  return `${retentionHoldPath(id)}/provisions/new`;
}
export function retentionHoldUrl(id: number): string {
  return `${RETENTION_HOLDS_URL}/${id}`;
}
export const RETENTION_PROFILE_URL = `${RETENTION_HOLDS_URL}/profile`;
export const RETENTION_ACCESS_RESPONSE_URL = `${RETENTION_HOLDS_URL}/access-response-notice`;
/** 보류를 걸 대상을 찾는 주소. 결과를 보면 개인정보 열람으로 기록된다 */
export function retentionTargetsUrl(
  type: string,
  query: string,
  page: number,
  size: number,
): string {
  return `${RETENTION_HOLDS_URL}/targets/${encodeURIComponent(type)}?${targetSearchParams(query, page, size)}`;
}
/** 넘긴 자료의 근거(제18조 ② 호)와 고를 수 있는지. 제공 기록·대장의 것을 함께 쓴다 */
export const PROVISION_PROFILE_URL = '/api/admin/privacy-provisions/profile';

/** 등록하면 따로 보관할 내용의 미리 보기 */
export const RETENTION_PREVIEW_URL = `${RETENTION_HOLDS_URL}/preview`;
/** 보류를 걸 때 따로 보관한 사본의 목록(내용 없이) */
export function retentionSnapshotsUrl(holdId: number): string {
  return `${RETENTION_HOLDS_URL}/${holdId}/snapshots`;
}
const withReason = (url: string, reason: string): string =>
  reason.trim() === ''
    ? url
    : `${url}?${new URLSearchParams({ reason: reason.trim() }).toString()}`;
/** 사본 하나를 여는 주소. 열람 제한 사본은 사유가 꼭 있다 */
export function retentionSnapshotUrl(holdId: number, snapshotId: number, reason: string): string {
  return withReason(`${retentionSnapshotsUrl(holdId)}/${snapshotId}`, reason);
}
/** 사본의 파일 하나를 푸는 주소 */
export function retentionSnapshotFileUrl(
  holdId: number,
  snapshotId: number,
  fileId: number,
  reason: string,
): string {
  return withReason(`${retentionSnapshotsUrl(holdId)}/${snapshotId}/files/${fileId}`, reason);
}
/** 수사기관 제출용 내보내기(사유 필수) */
export function retentionSnapshotExportUrl(holdId: number, reason: string): string {
  return `${retentionSnapshotsUrl(holdId)}/export?${new URLSearchParams({ reason: reason.trim() }).toString()}`;
}

export function retentionHoldsUrl(includeEnded: boolean, page: number, size: number): string {
  return listUrl(
    RETENTION_HOLDS_URL,
    { page, size },
    { includeEnded: includeEnded ? 'true' : undefined },
  );
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 자동 삭제 보류 API (`RetentionHoldController`). 최고관리자 전용이고 조회까지 재인증이 필요하다.
 * 등록·연장·해제는 사유가 필수이고 감사 로그에 남는다. 보류 목록에는 대상의 내용이 없다.
 * 영장·법원 명령이나 법령상 보존 의무의 보류는 걸 때 대상의 사본을 따로 보관하고, 보류 상세에서 하나씩 열거나
 * 수사기관 제출용으로 내보낸다(열 때마다 감사 로그와 개인정보 열람 기록).
 * 본인 통지의 기록·발송, 열람 요구, 자료 제공 기록, 열람 요구에 답변할 때 넣는 안내 문구도 여기서 다룬다.
 */
export function createRetentionApi(client: ApiClient) {
  return {
    holds: (includeEnded: boolean, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<RetentionHoldView>>(
        retentionHoldsUrl(includeEnded, page, size),
        withSignal(signal),
      ),
    hold: (id: number, signal?: AbortSignal) =>
      client.get<RetentionHoldView>(retentionHoldUrl(id), withSignal(signal)),
    types: (signal?: AbortSignal) =>
      client.get<RetentionHoldTypeView[]>(RETENTION_HOLD_TYPES_URL, withSignal(signal)),
    searchTargets: (
      type: string,
      query: string,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<PageResponse<RetentionHoldCandidateView>>(
        retentionTargetsUrl(type, query, page, size),
        withSignal(signal),
      ),
    /** 대상 상세에서 온 번호의 대상 하나(없으면 404) */
    target: (type: string, id: string) =>
      client.get<RetentionHoldCandidateView>(
        `${RETENTION_HOLDS_URL}/targets/${encodeURIComponent(type)}/${encodeURIComponent(id)}`,
      ),
    register: (body: RetentionHoldRequest) =>
      client.post<RetentionHoldView>(RETENTION_HOLDS_URL, body),
    /** 등록하면 따로 보관할 내용의 수와 크기. 아무것도 남기지 않는다 */
    previewSnapshots: (body: RetentionHoldRequest) =>
      client.post<RetentionSnapshotPreview>(RETENTION_PREVIEW_URL, body),
    snapshots: (holdId: number, signal?: AbortSignal) =>
      client.get<RetentionSnapshotView[]>(retentionSnapshotsUrl(holdId), withSignal(signal)),
    /** 사본 하나를 연다. 열 때마다 감사 로그와 개인정보 열람 기록에 남는다 */
    openSnapshot: (holdId: number, snapshotId: number, reason: string) =>
      client.get<RetentionSnapshotContent>(retentionSnapshotUrl(holdId, snapshotId, reason)),
    /** 사본의 파일 하나를 푼다(Base64). 저장하지 않는다 */
    openSnapshotFile: (holdId: number, snapshotId: number, fileId: number, reason: string) =>
      client.get<RetentionSnapshotFileContent>(
        retentionSnapshotFileUrl(holdId, snapshotId, fileId, reason),
      ),
    /** 수사기관 제출용 ZIP(칸, 파일, manifest.json) */
    exportSnapshots: (holdId: number, reason: string) =>
      client.download(retentionSnapshotExportUrl(holdId, reason)),
    extend: (id: number, expiresOn: string, reason: string, version: number) =>
      client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/extend`, {
        expiresOn,
        reason,
        version,
      }),
    release: (id: number, reason: string, version: number) =>
      client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/release`, { reason, version }),
    profile: (signal?: AbortSignal) =>
      client.get<RetentionProfileView>(RETENTION_PROFILE_URL, withSignal(signal)),
    recordNotice: (
      id: number,
      body: { answer: string | null; permitted: boolean; record: string | null; version: number },
    ) => client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/notice`, body),
    /** 보전조치 결과를 수사기관에 통보한 날과 메모 (형사소송법 제215조의2 ⑤). 법령상 보존 의무의 보류만 받는다(그 밖은 409) */
    recordAgencyNotice: (
      id: number,
      body: { agencyNotifiedOn: string; agencyNote: string | null; version: number },
    ) => client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/agency-notice`, body),
    noticePreview: (id: number) =>
      client.get<RetentionNoticePreview>(`${RETENTION_HOLDS_URL}/${id}/notice/preview`),
    sendNotice: (id: number, version: number) =>
      client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/notice/send`, { version }),
    /**
     * 본인의 열람 요구를 정보주체 요구 기록에 적는다. 이 보류의 가장 최근 요구가 열려 있으면 그것을 고치고,
     * 답한 날을 적으면 종결한다. 해제한 보류에는 새 요구를 적지 않는다(409)
     */
    accessRequest: (id: number, body: RetentionAccessRequest) =>
      client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/access-request`, body),
    provisionProfile: (signal?: AbortSignal) =>
      client.get<ProvisionProfileView>(PROVISION_PROFILE_URL, withSignal(signal)),
    provision: (id: number, body: RetentionProvisionRequest) =>
      client.post<RetentionHoldView>(`${RETENTION_HOLDS_URL}/${id}/provisions`, body),
    accessResponseNotice: (signal?: AbortSignal) =>
      client.get<AccessResponseNoticeView>(RETENTION_ACCESS_RESPONSE_URL, withSignal(signal)),
    saveAccessResponseNotice: (choice: AccessResponseNoticeChoice, text: string) =>
      client.put<AccessResponseNoticeView>(RETENTION_ACCESS_RESPONSE_URL, { choice, text }),
  };
}

export type RetentionApi = ReturnType<typeof createRetentionApi>;

export function useRetentionApi(): RetentionApi {
  const { client } = useAuth();
  return useMemo(() => createRetentionApi(client), [client]);
}
