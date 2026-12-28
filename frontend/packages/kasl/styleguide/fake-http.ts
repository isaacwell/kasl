/**
 * 가짜 관리자 API(`fake-api.ts`, `fake-content.ts`)가 함께 쓰는 응답과 오류의 모양.
 * 오류는 백엔드와 같은 problem+json(`code`, `detail`, 입력 오류면 `errors[]`)으로 나간다.
 */

export class Problem extends Error {
  readonly status: number;
  readonly code: string;
  readonly detail: string;
  readonly extra: Record<string, unknown>;
  readonly headers: Record<string, string>;

  constructor(
    status: number,
    code: string,
    detail: string,
    extra: Record<string, unknown> = {},
    headers: Record<string, string> = {},
  ) {
    super(detail);
    this.status = status;
    this.code = code;
    this.detail = detail;
    this.extra = extra;
    this.headers = headers;
  }
}

export interface Reply {
  status: number;
  body?: unknown;
  /** JSON이 아닌 응답(올린 파일의 내용 등). 있으면 `body` 대신 이것을 보낸다 */
  raw?: { contentType: string; data: Buffer | string };
  cookies?: string[];
  headers?: Record<string, string>;
}

/** 다른 곳에서 먼저 수정했을 때의 문구 (`kasl.error.conflict`). 이유만 말한다 */
export const STALE_VERSION = '다른 곳에서 먼저 수정했습니다.';

export const notFound = () => new Problem(404, 'not-found', '찾을 수 없습니다.');
export const conflict = (detail: string) => new Problem(409, 'conflict', detail);
export const forbidden = (detail: string) => new Problem(403, 'forbidden', detail);
export const fieldError = (field: string, message: string) =>
  new Problem(400, 'validation', '입력한 내용을 확인해 주세요.', { errors: [{ field, message }] });

/** 쪽 나눔 응답(`PageResponse`). 쪽 번호는 1부터, 크기는 1~100(없으면 20) */
export function paged<Item>(items: Item[], url: URL) {
  const page = Math.max(1, Number(url.searchParams.get('page') ?? '1') || 1);
  const size = Math.min(100, Math.max(1, Number(url.searchParams.get('size') ?? '20') || 20));
  return {
    items: items.slice((page - 1) * size, page * size),
    page,
    size,
    totalItems: items.length,
    totalPages: Math.max(1, Math.ceil(items.length / size)),
  };
}
