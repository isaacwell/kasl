import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  FormListTitleHiddenRequest,
  FormReplyRequest,
  FormStatusRequest,
  FormSubmissionDetail,
  FormSubmissionStatus,
  FormSubmissionSummary,
  FormSummary,
  PageResponse,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';
import type { Tone } from '../StatusBadge.tsx';

export const FORMS_URL = '/api/admin/forms';
export const FORMS_PATH = '/forms';
/** 폼마다 하나인 관리자 메뉴 키의 앞부분 (`PublicForm.MENU_PREFIX`) */
export const FORM_MENU_PREFIX = 'form-';

export const formPath = (key: string) => `${FORMS_PATH}/${encodeURIComponent(key)}`;
export const submissionPath = (key: string, id: number) => `${formPath(key)}/${id}`;
export const formMenu = (key: string) => `${FORM_MENU_PREFIX}${key}`;

const submissionsBase = (key: string) => `${FORMS_URL}/${encodeURIComponent(key)}/submissions`;

/** 관리자가 폼 제출을 직접 파기하는 까닭. 기본값이 없다 */
export const FORM_PURGE_CAUSES = ['DATA_SUBJECT_REQUEST', 'PURPOSE_ACHIEVED', 'OTHER'] as const;
export type FormPurgeCause = (typeof FORM_PURGE_CAUSES)[number];

/** 접수 목록의 주소. 쿼리 키와 호출이 같은 주소를 쓴다 */
export function submissionsUrl(key: string, status: string, page: number, size: number): string {
  return listUrl(submissionsBase(key), { page, size }, { status });
}

export const submissionUrl = (key: string, id: number) => `${submissionsBase(key)}/${id}`;

/** 처리 상태의 표시. 색만이 아니라 글자와 아이콘으로 알린다 (5.4.1) */
export const SUBMISSION_STATUS = {
  RECEIVED: { tone: 'info', label: 'kasl.forms.status.received' },
  IN_PROGRESS: { tone: 'warning', label: 'kasl.forms.status.inProgress' },
  ANSWERED: { tone: 'success', label: 'kasl.forms.status.answered' },
  CLOSED: { tone: 'neutral', label: 'kasl.forms.status.closed' },
} as const satisfies Record<FormSubmissionStatus, { tone: Tone; label: string }>;

/** 목록 필터에 쓰는 상태. "답변 완료"는 답변하는 폼에만 있다 */
export const SUBMISSION_STATUSES = ['RECEIVED', 'IN_PROGRESS', 'ANSWERED', 'CLOSED'] as const;

/** 상태 변경에서 고를 수 있는 상태. "답변 완료"는 답변을 쓰면 정해지므로 답변이 있을 때만 고른다 */
export function selectableStatuses(replyable: boolean, answered: boolean): FormSubmissionStatus[] {
  return SUBMISSION_STATUSES.filter((value) => value !== 'ANSWERED' || (replyable && answered));
}

const withSignal = (signal?: AbortSignal): RequestOptions =>
  signal === undefined ? {} : { signal };

/**
 * 공개 폼 접수의 관리자 API (`FormAdminController`).
 * 권한은 폼마다의 메뉴(`form-<이름>`)로 서버가 본다. 개인정보를 받는 폼의 목록·상세 조회는 서버가 열람 기록을 남긴다.
 * 내려받기 API는 없다.
 */
export function createFormsApi(client: ApiClient) {
  return {
    /** 이 관리자가 조회 권한을 가진 폼과 상태별 접수 수 */
    forms: (signal?: AbortSignal) => client.get<FormSummary[]>(FORMS_URL, withSignal(signal)),
    submissions: (key: string, status: string, page: number, size: number, signal?: AbortSignal) =>
      client.get<PageResponse<FormSubmissionSummary>>(
        submissionsUrl(key, status, page, size),
        withSignal(signal),
      ),
    submission: (key: string, id: number, signal?: AbortSignal) =>
      client.get<FormSubmissionDetail>(submissionUrl(key, id), withSignal(signal)),
    /** 처리 상태를 바꾼다. 다른 사람이 먼저 바꿨으면 409 */
    changeStatus: (key: string, id: number, body: FormStatusRequest) =>
      client.post<FormSubmissionDetail>(`${submissionUrl(key, id)}/status`, body),
    /**
     * 접수 목록에서 제목(목록에 보이는 한 줄 글 항목)을 가리거나 다시 보인다. 원문은 상세에 남는다.
     * 처리 상태 변경과 같은 수정 권한이다. 가리기·풀기는 감사 로그에 남고 제목 내용은 남지 않는다
     */
    setListTitleHidden: (key: string, id: number, body: FormListTitleHiddenRequest) =>
      client.put<FormSubmissionDetail>(`${submissionUrl(key, id)}/list-title-hidden`, body),
    /** 답변을 쓰거나 고친다. 처음 쓰면 상태가 "답변 완료"가 되고 문의자에게 알린다. 다른 사람이 먼저 바꿨으면 409 */
    reply: (key: string, id: number, body: FormReplyRequest) =>
      client.put<FormSubmissionDetail>(`${submissionUrl(key, id)}/reply`, body),
    /**
     * 파기한다. 바로 지워지고 되돌릴 수 없다. 까닭의 종류는 꼭 보낸다. "기타"이거나 근거가 "기타"인
     * 자동 삭제 보류가 걸린 제출은 까닭의 글도 꼭 보낸다. 감사 로그와 파기 기록에 남는다
     */
    purge: (key: string, id: number, cause: FormPurgeCause, reason?: string) =>
      client.request<undefined>('DELETE', submissionUrl(key, id), {
        cause,
        ...(reason === undefined ? {} : { reason }),
      }),
  };
}

export type FormsApi = ReturnType<typeof createFormsApi>;

export function useFormsApi(): FormsApi {
  const { client } = useAuth();
  return useMemo(() => createFormsApi(client), [client]);
}
