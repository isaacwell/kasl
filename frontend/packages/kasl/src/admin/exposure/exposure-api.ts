import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

/** 개인정보 노출 점검의 화면 주소와 메뉴 */
export const EXPOSURE_PATH = '/exposure';
export const EXPOSURE_MENU = 'exposure';

type Schemas = components['schemas'];

export type ExposureOverview = Schemas['ExposureOverview'];
export type ExposureFindingView = Schemas['ExposureFindingView'];
/** 숨김 해제의 결과: 지금 내용을 다시 검사해 찾은 것이 없으면 `FINISHED`이고 행은 목록에서 빠졌다 */
export type ExposureUnhideView = Schemas['ExposureUnhideView'];
export type ExposureContentView = Schemas['ExposureContentView'];
export type ExposureFinding = Schemas['ExposureFinding'];
export type ExposureAllowedValue = Schemas['ExposureAllowedValue'];
export type ExposureKind = ExposureFinding['kind'];
export type ExposureGrade = ExposureFinding['grade'];
/** 처리 상태: 처리 전, 숨김, 작성자가 고침(다시 확인 필요), 문제없음 */
export type ExposureStatus = 'OPEN' | 'HIDDEN' | 'AUTHOR_EDITED' | 'DISMISSED';

export { EXPOSURE_GRADES, EXPOSURE_KINDS } from '../../api/exposure.ts';
export const EXPOSURE_STATUSES = [
  'OPEN',
  'AUTHOR_EDITED',
  'HIDDEN',
  'DISMISSED',
] as const satisfies readonly ExposureStatus[];

/** 숨긴 글(작성자가 고친 것도)을 처리 기한으로 거르는 값: 다가옴, 지남. 요청에서는 `status` 대신 `hideDeadline`으로 보낸다 */
export const HIDE_DEADLINES = ['SOON', 'OVERDUE'] as const;
export type ExposureHideDeadline = (typeof HIDE_DEADLINES)[number];

const isHideDeadline = (value: ExposureFilter['status']): value is ExposureHideDeadline =>
  value === 'SOON' || value === 'OVERDUE';

/** 목록의 필터. 빈 값은 모두 */
export interface ExposureFilter {
  status: ExposureStatus | ExposureHideDeadline | '';
  grade: ExposureGrade | '';
  kind: ExposureKind | '';
}

export const EXPOSURE_URL = '/api/admin/exposure';
export const EXPOSURE_FINDINGS_URL = `${EXPOSURE_URL}/findings`;
export const EXPOSURE_ALLOWED_URL = `${EXPOSURE_URL}/allowed-values`;

export function exposureFindingsUrl(filter: ExposureFilter, page: number, size: number): string {
  return listUrl(
    EXPOSURE_FINDINGS_URL,
    { page, size },
    {
      status: filter.status === '' || isHideDeadline(filter.status) ? undefined : filter.status,
      hideDeadline: isHideDeadline(filter.status) ? filter.status : undefined,
      grade: filter.grade === '' ? undefined : filter.grade,
      kind: filter.kind === '' ? undefined : filter.kind,
    },
  );
}

export const exposureContentUrl = (id: number) => `${EXPOSURE_FINDINGS_URL}/${id}/content`;

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 개인정보 노출 점검 API (`ExposureController`). 메뉴 `exposure`의 권한으로 쓴다: 조회 VIEW, 숨기기·숨김 해제·숨김 유지·문제없음과
 * 허용 값 UPDATE. 삭제는 UPDATE와 함께 그 글을 다루는 메뉴의 삭제 권한(메뉴가 없는 종류는 최고관리자)이 있어야 한다. 목록은 찾은 값을 담지 않는다(종류·등급·건수와 가린 제목뿐).
 * 관리 화면이 없는 종류(`row.contentViewable`)만 `content`로 글의 내용을 연다. 열면 접속기록에 남는다.
 */
export function createExposureApi(client: ApiClient) {
  const finding = (id: number) => `${EXPOSURE_FINDINGS_URL}/${id}`;
  return {
    overview: (signal?: AbortSignal) =>
      client.get<ExposureOverview>(EXPOSURE_URL, withSignal(signal)),
    findings: (filter: ExposureFilter, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<ExposureFindingView>>(
        exposureFindingsUrl(filter, page, size),
        withSignal(signal),
      ),
    content: (id: number, signal?: AbortSignal) =>
      client.get<ExposureContentView>(exposureContentUrl(id), withSignal(signal)),
    hide: (id: number, version: number) =>
      client.post<ExposureFindingView>(`${finding(id)}/hide`, { version }),
    unhide: (id: number, version: number) =>
      client.post<ExposureUnhideView>(`${finding(id)}/unhide`, { version }),
    /** 숨긴 글을 작성자가 고쳤지만 더 고쳐야 할 때 숨긴 채로 둔다. 처리 기한은 늘지 않고, 지났으면 409다 */
    keepHidden: (id: number, version: number) =>
      client.post<ExposureFindingView>(`${finding(id)}/keep-hidden`, { version }),
    dismiss: (id: number, version: number, note: string) =>
      client.post<ExposureFindingView>(`${finding(id)}/dismiss`, { version, note }),
    /** 관리 화면이 없는 종류의 숨긴 글을 지운다(`row.deletion`이 있을 때만). 처리 중인 신고가 있으면 409다 */
    delete: (id: number, version: number, reason: string) =>
      client.post<undefined>(`${finding(id)}/delete`, { version, reason }),
    allowedValues: (signal?: AbortSignal) =>
      client.get<ExposureAllowedValue[]>(EXPOSURE_ALLOWED_URL, withSignal(signal)),
    addAllowedValue: (value: string, description: string) =>
      client.post<ExposureAllowedValue>(EXPOSURE_ALLOWED_URL, { value, description }),
    removeAllowedValue: (id: number) => client.delete<undefined>(`${EXPOSURE_ALLOWED_URL}/${id}`),
  };
}

export type ExposureApi = ReturnType<typeof createExposureApi>;

export function useExposureApi(): ExposureApi {
  const { client } = useAuth();
  return useMemo(() => createExposureApi(client), [client]);
}
