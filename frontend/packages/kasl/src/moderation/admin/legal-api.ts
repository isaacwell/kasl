import { useMemo } from 'react';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import { DEFAULT_PAGE_SIZE } from '../../admin/paging.ts';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { PageResponse } from '../../api/types.ts';
import type { TargetCandidate } from '../../admin/TargetPicker.tsx';
import { reportTargetsUrl } from './api.ts';
import type { components } from '../generated/schema.ts';

/*
 * 기관 등의 게시물 삭제 요청과 저작권 게시중단의 관리자 API (`/api/admin/legal-requests`). 메뉴는 신고 처리(`reports`)와 같다.
 */
type ModerationSchemas = components['schemas'];

/** 관리자 화면의 주소(관리자 주소 아래). 점검 알림의 `legal-requests` 링크가 여기로 온다 */
export const LEGAL_REQUESTS_PATH = '/legal-requests';
export const LEGAL_REQUEST_NEW_PATH = `${LEGAL_REQUESTS_PATH}/new`;
export const legalRequestPath = (id: number) => `${LEGAL_REQUESTS_PATH}/${id}`;

export const LEGAL_REQUESTS_URL = '/api/admin/legal-requests';
export const LEGAL_REQUEST_BASES_URL = `${LEGAL_REQUESTS_URL}/bases`;
/** 끝난 요청의 연락처·서류와 처리 경과가 언제 자동으로 파기되는지 */
export const LEGAL_REQUEST_RETENTION_URL = `${LEGAL_REQUESTS_URL}/retention`;
export const legalRequestUrl = (id: number) => `${LEGAL_REQUESTS_URL}/${id}`;
export const legalRequestsUrl = (
  status: LegalRequestStatus | '',
  page: number,
  size = DEFAULT_PAGE_SIZE,
) => {
  const params = new URLSearchParams({ page: String(page), size: String(size) });
  if (status !== '') params.set('status', status);
  return `${LEGAL_REQUESTS_URL}?${params.toString()}`;
};
/** 공개 API: 저작권 게시중단 요청을 받는 수령인 (저작권법 제103조 ④) */
export const COPYRIGHT_AGENT_URL = '/api/public/copyright-agent';
/** 관리자 API: 수령인 일곱 칸을 한 번에 읽고 저장한다(최고관리자) */
export const COPYRIGHT_AGENT_ADMIN_URL = '/api/admin/copyright-agent';
export type CopyrightAgentPublicView = ModerationSchemas['CopyrightAgentView'];
export type CopyrightAgentAdminView = ModerationSchemas['CopyrightAgentAdminView'];
export type CopyrightAgentUpdateRequest = ModerationSchemas['CopyrightAgentUpdateRequest'];
export type CopyrightFaxStatus = CopyrightAgentAdminView['faxStatus'];

export type LegalRequest = ModerationSchemas['LegalRequestView'];
/** 등록한 결과. 저작권 게시중단은 게시자마다 요청이 나뉘어 여럿일 수 있다 */
export type LegalRequestCreated = ModerationSchemas['LegalRequestCreated'];
export type LegalSplitRequest = ModerationSchemas['LegalSplitRequest'];
export type LegalRequestCreate = ModerationSchemas['LegalRequestCreate'];
export type LegalActionRequest = ModerationSchemas['LegalActionRequest'];
export type LegalSuspensionRequest = ModerationSchemas['LegalSuspensionRequest'];
export type LegalBasisView = ModerationSchemas['BasisView'];
export type LegalMeasureView = ModerationSchemas['MeasureView'];
export type LegalContact = ModerationSchemas['ContactView'];
export type LegalAuthorInfo = ModerationSchemas['AuthorInfoView'];
export type PartyContact = ModerationSchemas['PartyContact'];
export type LegalBasis = LegalRequest['basis'];
export type LegalMeasure = LegalRequest['measure'];
export type LegalAction = LegalActionRequest['action'];
export type LegalOpinion = NonNullable<LegalRequestCreate['opinion']>;
export type LegalObjectionResult = NonNullable<LegalActionRequest['objectionResult']>;
export type LegalRequestStatus = LegalRequest['status'];
export type LegalFile = ModerationSchemas['LegalRequestFileView'];
export type LegalFileKind = LegalFile['kind'];
export type LegalFileContent = ModerationSchemas['FileContent'];
export type LegalRetentionHold = ModerationSchemas['LegalRetentionHold'];
/** 기관 요청 기록의 보관 기간(설정 파일 값, 보기만) */
export type LegalRetentionView = ModerationSchemas['LegalRetentionView'];

/** 받은 서류의 종류. 요청서·재개 요청서는 법이 정한 상대에게 사본을 메일로 붙여 보낸다 */
export const LEGAL_FILE_KINDS = [
  'REQUEST',
  'RESUME_REQUEST',
  'ATTACHMENT',
] as const satisfies readonly LegalFileKind[];

/** 받는 형식(내용으로 확인한다). 파일 고르기 창의 필터다 */
export const LEGAL_FILE_ACCEPT = 'application/pdf,image/jpeg,image/png,.pdf,.jpg,.jpeg,.png';

/** 처리 기록 내려받기(CSV, 근거 열). 재인증과 사유가 필요하다 */
export const LEGAL_REQUESTS_EXPORT_URL = `${LEGAL_REQUESTS_URL}/export`;

export const LEGAL_REQUEST_STATUSES = [
  'OPEN',
  'CLOSED',
] as const satisfies readonly LegalRequestStatus[];

export const LEGAL_OPINIONS = [
  'GIVEN',
  'NOT_GIVEN_URGENT',
  'NOT_GIVEN_UNKNOWN',
  'NOT_GIVEN_PROVEN',
  'WAIVED',
  'NOT_GIVEN_OTHER',
] as const satisfies readonly LegalOpinion[];

/** 저작권 게시중단의 근거 */
export const isTakedown = (basis: LegalBasis): basis is 'COPYRIGHT_TAKEDOWN' =>
  basis === 'COPYRIGHT_TAKEDOWN';

/** 기관 등의 요청 API */
export function createLegalRequestsApi(client: ApiClient) {
  return {
    /** 공지한 저작권 수령인(공개 API라 최고관리자가 아니어도 읽는다). 다 적지 않았으면 `configured`가 거짓이다 */
    announcedCopyrightAgent: (options?: RequestOptions) =>
      client.get<CopyrightAgentPublicView>(COPYRIGHT_AGENT_URL, options),
    /** 저작권 수령인(최고관리자) */
    copyrightAgent: (options?: RequestOptions) =>
      client.get<CopyrightAgentAdminView>(COPYRIGHT_AGENT_ADMIN_URL, options),
    /** 수령인 일곱 칸을 한 번에 저장한다. 바뀐 키마다 감사 기록이 남는다. 읽은 뒤 바뀌었으면 409 */
    updateCopyrightAgent: (request: CopyrightAgentUpdateRequest) =>
      client.put<CopyrightAgentAdminView>(COPYRIGHT_AGENT_ADMIN_URL, request),
    /** 신고를 받는 콘텐츠의 종류(대상 글의 종류) */
    targetTypes: (options?: RequestOptions) =>
      client.get<string[]>('/api/admin/reports/target-types', options),
    /** 대상 글을 제목·닉네임 등으로 찾는다(최근 것부터 한 페이지). 신고 메뉴의 수정 권한이 필요하다 */
    searchTargets: (
      type: string,
      query: string,
      page: number,
      size: number,
      signal?: AbortSignal,
    ) =>
      client.get<PageResponse<TargetCandidate>>(reportTargetsUrl(type, query, page, size), {
        ...(signal === undefined ? {} : { signal }),
      }),
    bases: (options?: RequestOptions) =>
      client.get<LegalBasisView[]>(LEGAL_REQUEST_BASES_URL, options),
    retention: (options?: RequestOptions) =>
      client.get<LegalRetentionView>(LEGAL_REQUEST_RETENTION_URL, options),
    list: (status: LegalRequestStatus | '', page: number, size: number, options?: RequestOptions) =>
      client.get<PageResponse<LegalRequest>>(legalRequestsUrl(status, page, size), options),
    get: (id: number, options?: RequestOptions) =>
      client.get<LegalRequest>(legalRequestUrl(id), options),
    /** 등록하면 따르는 요청의 대상 글을 바로 가린다 */
    create: (request: LegalRequestCreate) =>
      client.post<LegalRequestCreated>(LEGAL_REQUESTS_URL, request),
    /**
     * 받은 서류와 함께 등록한다. 저작권 게시중단이면 작성자에게 보내는 통보에 요청서 사본이 붙는다.
     * 형식이 다르면 415, 너무 크면 413, 악성프로그램이면 422다
     */
    createWithFiles: (
      request: LegalRequestCreate,
      requestDocuments: File[],
      attachments: File[],
    ) => {
      const form = new FormData();
      form.append('request', new Blob([JSON.stringify(request)], { type: 'application/json' }));
      for (const file of requestDocuments) form.append('requestDocuments', file);
      for (const file of attachments) form.append('attachments', file);
      return client.post<LegalRequestCreated>(`${LEGAL_REQUESTS_URL}/with-files`, form);
    },
    /** 처리 중인 요청에 서류를 더한다 */
    addFiles: (id: number, kind: LegalFileKind, files: File[]) => {
      const form = new FormData();
      for (const file of files) form.append('files', file);
      return client.post<LegalRequest>(
        `${legalRequestUrl(id)}/files?${new URLSearchParams({ kind }).toString()}`,
        form,
      );
    },
    /** 받은 서류 하나를 풀어 본다. 재인증이 필요하고 감사 로그에 남는다 */
    file: (id: number, fileId: number) =>
      client.get<LegalFileContent>(`${legalRequestUrl(id)}/files/${fileId}`),
    /** 요청서(작성자에게)·재개 요청서(권리주장자에게)의 사본을 메일로 보낸다 */
    sendCopy: (id: number, kind: LegalFileKind, version: number) =>
      client.post<LegalRequest>(`${legalRequestUrl(id)}/copies`, { kind, version }),
    /** 분쟁·소송 중이라 보관 기간이 지나도 지우지 않게 붙잡아 둔다 */
    holdRetention: (id: number, request: LegalRetentionHold) =>
      client.post<LegalRequest>(`${legalRequestUrl(id)}/retention-hold`, request),
    /** 붙잡아 둔 것을 푼다 */
    releaseRetention: (id: number, version: number) =>
      client.delete<LegalRequest>(
        `${legalRequestUrl(id)}/retention-hold?${new URLSearchParams({ version: String(version) }).toString()}`,
      ),
    /** 받은 날로 고른 기간의 처리 기록(CSV, 근거 열). 재인증과 사유가 필요하다. 연락처는 담지 않는다 */
    exportRecords: (from: string, to: string, reason: string) =>
      client.download(
        `${LEGAL_REQUESTS_EXPORT_URL}?${new URLSearchParams({ from, to, reason }).toString()}`,
      ),
    /** 지금 단계에서 할 수 없는 일이나 `version`이 다르면 409 */
    act: (id: number, request: LegalActionRequest) =>
      client.post<LegalRequest>(`${legalRequestUrl(id)}/actions`, request),
    /** 저작권 게시중단의 글 일부를 새 요청으로 옮긴다. 다시 합칠 수 없다. 원래 요청을 돌려준다 */
    split: (id: number, request: LegalSplitRequest) =>
      client.post<LegalRequest>(`${legalRequestUrl(id)}/split`, request),
    /** 계정 정지를 통지하고 예약한다(통지한 다음 날부터 7일 뒤 0시에 시작) */
    suspend: (id: number, request: LegalSuspensionRequest) =>
      client.post<LegalRequest>(`${legalRequestUrl(id)}/suspension`, request),
    /** 게시자 정보(정보 제공 명령). 재인증과 사유가 필요하고 감사 로그에 남는다 */
    authorInfo: (id: number, reason: string) =>
      client.get<LegalAuthorInfo[]>(
        `${legalRequestUrl(id)}/author-info?${new URLSearchParams({ reason }).toString()}`,
      ),
    /** 권리주장자·재개 요청자의 연락처. 재인증이 필요하고 감사 로그에 남는다 */
    contacts: (id: number) => client.get<LegalContact[]>(`${legalRequestUrl(id)}/contacts`),
  };
}

export type LegalRequestsApi = ReturnType<typeof createLegalRequestsApi>;

/** 로그인한 관리자의 클라이언트로 만든 기관 요청 API */
export function useLegalRequestsApi(): LegalRequestsApi {
  const { client } = useAuth();
  return useMemo(() => createLegalRequestsApi(client), [client]);
}
