import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { components } from '../../api/generated/schema.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';

/*
 * 정보주체 찾기 API (`DataSubjectController`). 관리자가 내부 번호(`member:42`) 대신 이름표로 정보주체를 찾아 고른다.
 * 요청·응답 타입은 백엔드 명세에서 만든 타입(`api/generated/schema.ts`)이다. 부품과 화면은 이 파일의 이름만 가져온다.
 */

type Schemas = components['schemas'];

/** 부품을 쓰는 자리. 서버는 자리마다 권한과 고를 수 있는 종류를 다르게 준다 */
export type DataSubjectContext = 'provisions' | 'privacy-requests' | 'breach' | 'audit';

/** 묶음 조건 칸 하나의 선택지 */
export type DataSubjectGroupOption = Schemas['OptionView'];

/** 묶음 조건 칸 하나(화면이 이것으로 칸을 그린다). `kind`는 `date`·`select`·`text` */
export type DataSubjectGroupField = Schemas['GroupFieldView'];

/** 정보주체 종류 하나 (회원, 폼 제출, 비회원 댓글, 사이트 종류). `canGroup`은 묶음(전체·조건)으로 고를 수 있는지 */
export type DataSubjectKind = Schemas['KindView'];

export type DataSubjectKindList = Schemas['KindsView'];

/**
 * 찾은 정보주체 하나. `ref`는 `<종류>:<id>`, `label`은 이름표(닉네임, 폼 이름 등), `secondary`는 가린 보조 정보
 * (`ab***@example.com`, 본문 앞부분), `date`는 가입·제출 날짜(한국 날짜), `status`는 상태의 이름표다
 */
export type DataSubjectCandidate = Schemas['SubjectView'];

/** 최근 것부터 한 페이지와 전체 건수 */
export type DataSubjectSearchResult = PageResponse<DataSubjectCandidate>;

export interface DataSubjectDescribeRequest {
  context: DataSubjectContext;
  /** 정보주체 요구의 상세이면 그 요구. 조회 권한만 있는 사람은 그 요구에 이어진 기록만 볼 수 있다 */
  requestId?: number;
  refs: string[];
}

/** 다시 보인 기록과, 원천이 파기되어 찾지 못한 참조(`missing`) */
export type DataSubjectDescribeResult = Schemas['DescribeView'];

/** 묶음 조건의 값: 칸 이름 → 입력한 값(빈 칸은 넣지 않는다) */
export type DataSubjectCondition = Record<string, string>;

export interface DataSubjectGroupPreviewRequest {
  context: DataSubjectContext;
  type: string;
  condition: DataSubjectCondition;
  /** 명단 기준일(한국 날짜) */
  asOf: string;
  /** 제공받는 자 목록의 회차이면 그 항목. 동의 근거 항목이면 동의한 사람만 센다 */
  recipientId?: number;
}

/** 인원과 사람이 읽는 조건 요약 */
export type DataSubjectGroupPreview = Schemas['GroupPreview'];

export const DATA_SUBJECTS_URL = '/api/admin/data-subjects';
/** 검색어의 최소 글자 수 */
export const DATA_SUBJECT_QUERY_MIN = 2;
/** 한 번에 고를 수 있는 사람 수(유출 통지 `MAX_MEMBER_IDS`와 같다) */
export const DATA_SUBJECT_PICK_MAX = 1000;

export const dataSubjectKindsUrl = (context: DataSubjectContext) =>
  `${DATA_SUBJECTS_URL}/kinds?${new URLSearchParams({ context }).toString()}`;

export const dataSubjectSearchUrl = (
  context: DataSubjectContext,
  type: string,
  q: string,
  page = 1,
  size = 20,
) =>
  `${DATA_SUBJECTS_URL}/search?${new URLSearchParams({
    context,
    type,
    q,
    page: String(page),
    size: String(size),
  }).toString()}`;

/** 참조(`member:42`)를 종류와 번호로 나눈다. 모양이 다르면 null */
export function parseSubjectRef(ref: string): { type: string; id: number } | null {
  const match = /^([a-z][a-z0-9-]{0,49}):([0-9]{1,18})$/.exec(ref);
  if (match === null) return null;
  return { type: match[1] ?? '', id: Number(match[2]) };
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

export function createDataSubjectsApi(client: ApiClient) {
  return {
    kinds: (context: DataSubjectContext, signal?: AbortSignal) =>
      client.get<DataSubjectKindList>(dataSubjectKindsUrl(context), withSignal(signal)),
    search: (
      context: DataSubjectContext,
      type: string,
      q: string,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<DataSubjectSearchResult>(
        dataSubjectSearchUrl(context, type, q, page, size),
        withSignal(signal),
      ),
    describe: (body: DataSubjectDescribeRequest) =>
      client.post<DataSubjectDescribeResult>(`${DATA_SUBJECTS_URL}/describe`, body),
    groupPreview: (body: DataSubjectGroupPreviewRequest) =>
      client.post<DataSubjectGroupPreview>(`${DATA_SUBJECTS_URL}/group-preview`, body),
  };
}

export type DataSubjectsApi = ReturnType<typeof createDataSubjectsApi>;

export function useDataSubjectsApi(): DataSubjectsApi {
  const { client } = useAuth();
  return useMemo(() => createDataSubjectsApi(client), [client]);
}
