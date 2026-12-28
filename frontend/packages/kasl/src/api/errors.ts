/** 필드 하나의 검증 오류. 서버가 요청의 언어로 풀어낸 글을 보낸다(메시지 키가 아니다). */
export interface FieldError {
  /** 요청 본문의 필드 이름 (예: `title`, `items[0].name`) */
  field: string;
  /** 사용자에게 그대로 보일 글 (예: "이름을 입력해 주세요.") */
  message: string;
}

/** RFC 9457 `application/problem+json` 본문. */
export interface ProblemDetail {
  type?: string;
  title?: string;
  status?: number;
  /** 사용자에게 그대로 보일 글 */
  detail?: string;
  instance?: string;
  /** 오류 종류의 고정된 이름 (`validation`, `csrf`, `reauth-required` 등). 화면은 글이 아니라 이 값으로 가른다 */
  code?: string;
  /** 5xx에 붙는 추적 번호. 운영 담당자에게 알릴 때 쓴다 */
  traceId?: string;
  /** 입력 검증 오류일 때 필드별 오류 */
  errors?: FieldError[];
  [extension: string]: unknown;
}

/** 서버가 쓰는 오류 종류 이름 가운데 화면이 따로 대응하는 것 (`ProblemKind`, `AuthExceptions`) */
export const ProblemCode = {
  csrf: 'csrf',
  validation: 'validation',
  loginFailed: 'login-failed',
  reauthRequired: 'reauth-required',
  reauthFailed: 'reauth-failed',
  passkeyRejected: 'passkey-rejected',
  recoveryMailUnavailable: 'recovery-mail-unavailable',
  recoverySessionExpired: 'recovery-session-expired',
  recoveryExtensionLimit: 'recovery-extension-limit',
  superAdminRequired: 'super-admin-required',
  /** 처리방침을 시행하기 전이라 가입·양식·비회원 댓글을 받지 않는다(409). 화면은 양식 대신 "준비 중"을 보인다 */
  privacyPolicyRequired: 'privacy-policy-required',
  /** 양식을 연 사이 처리방침의 새 버전이 시행됐다(409). 화면은 양식의 안내를 다시 읽어 와 다시 동의받는다 */
  privacyPolicyChanged: 'privacy-policy-changed',
  /** 화면이 보여 준 이용약관이 지금 시행 중인 버전이 아니다(409). 약관을 다시 읽어 와 다시 동의받는다 */
  termsChanged: 'terms-changed',
  /** 회원에게 불리한 약관 변경이 시행된 뒤 아직 다시 동의하지 않았다(403). 동의할 때까지 회원 기능을 쓸 수 없다 */
  termsAgreementRequired: 'terms-agreement-required',
  /** 제공 대장의 묶음: 확인한 인원이 지금 명단과 다르다(409). 인원을 다시 미리 보게 한다 */
  groupCountChanged: 'group-count-changed',
  /** 답하지 않은 질문이나 빈 설정이 있어 답으로 초안을 만들지 않았다(409). `missing`에 빠진 항목이 있다 */
  policyDraftIncomplete: 'policy-draft-incomplete',
  policyEnforceReviewChanged: 'policy-enforce-review-changed',
} as const;

/**
 * 화면이 다르게 대응해야 하는 오류의 종류.
 *
 * - `unauthorized`(401): 로그인이 없거나 세션이 끝남 → 다시 로그인
 * - `forbidden`(403): 권한 없음. 재인증 필요·CSRF 거부도 403이고 `code`로 가른다
 * - `conflict`(409): 지금 상태에서는 할 수 없음(다른 곳에서 먼저 수정, 마지막 패스키 등) → `detail` 뒤에 화면이 한 일을 붙인다
 *
 * 문장의 역할: 왜 실패했는지는 서버의 글(`detail`, 필드 오류의 `message`)이 말하고, 화면이 한 일과 사용자가 할 일
 * (다시 불러왔음, 새로 고침)은 화면의 글이 말한다. 서버의 글에는 화면 동작에 기대는 지시를 넣지 않는다.
 * - `validation`(400·422에 `errors`가 있음): 필드 옆에 오류 표시
 * - `rate-limited`(429): 횟수 제한. `retryAfter`초 뒤 다시
 * - `network`: 응답을 받지 못함
 */
export type ApiErrorKind =
  | 'unauthorized'
  | 'forbidden'
  | 'not-found'
  | 'conflict'
  | 'validation'
  | 'rate-limited'
  | 'client'
  | 'server'
  | 'network';

/**
 * API 호출 실패. 상태 코드를 화면마다 해석하지 않도록 종류(`kind`)를 붙여 한 타입으로 던진다.
 */
export class ApiError extends Error {
  override readonly name = 'ApiError';
  readonly kind: ApiErrorKind;
  /** HTTP 상태 코드. 응답을 받지 못했으면 0 */
  readonly status: number;
  /** 서버가 보낸 problem 본문. 형식이 다르거나 응답이 없으면 빈 객체 */
  readonly problem: ProblemDetail;
  /** `Retry-After`를 초로 읽은 값. 없으면 undefined */
  readonly retryAfter: number | undefined;

  constructor(
    kind: ApiErrorKind,
    status: number,
    problem: ProblemDetail,
    options: { cause?: unknown; retryAfter?: number | undefined } = {},
  ) {
    super(problem.detail ?? problem.title ?? `HTTP ${status}`, { cause: options.cause });
    this.kind = kind;
    this.status = status;
    this.problem = problem;
    this.retryAfter = options.retryAfter;
  }

  /** 오류 종류의 고정된 이름. 서버가 보내지 않았으면 undefined */
  get code(): string | undefined {
    return this.problem.code;
  }

  /** 사용자에게 보일 실패 이유(서버가 풀어낸 것). 없으면 undefined이고 화면이 자기 문구를 쓴다. 할 일은 화면이 덧붙인다 */
  get detail(): string | undefined {
    return this.problem.detail;
  }

  /** 5xx의 추적 번호 */
  get traceId(): string | undefined {
    return this.problem.traceId;
  }

  /** 필드별 검증 오류. 없으면 빈 배열 */
  get fieldErrors(): readonly FieldError[] {
    return this.problem.errors ?? [];
  }
}

/** 잡은 값이 `ApiError`인지(선택하면 특정 종류인지) 확인한다. */
export function isApiError(error: unknown, kind?: ApiErrorKind): error is ApiError {
  return error instanceof ApiError && (kind === undefined || error.kind === kind);
}

/** 잡은 값이 그 `code`의 `ApiError`인지 확인한다. */
export function hasProblemCode(error: unknown, code: string): error is ApiError {
  return error instanceof ApiError && error.code === code;
}

/** 401: 로그인이 없거나 세션이 끝났다(만료, 강제 종료). 로그인 실패(`login-failed`)는 세션 종료가 아니다. */
export function isSessionEnded(error: unknown): error is ApiError {
  return isApiError(error, 'unauthorized') && error.code !== ProblemCode.loginFailed;
}

/**
 * 401 `login-failed`에 `unknownCredential: true`가 붙었다: 보낸 패스키가 이 사이트에 등록되어 있지 않다(기기에 남은 예전 패스키).
 * 등록된 패스키의 다른 실패(틀린 서명, 잠긴 계정 등)에는 붙지 않는다.
 */
export function isUnknownCredential(error: unknown): error is ApiError {
  return (
    isApiError(error, 'unauthorized') &&
    error.code === ProblemCode.loginFailed &&
    error.problem['unknownCredential'] === true
  );
}

/** 403 `reauth-required`: 패스키로 다시 인증해야 하는 작업이다. */
export function isReauthRequired(error: unknown): error is ApiError {
  return isApiError(error, 'forbidden') && error.code === ProblemCode.reauthRequired;
}

/** 403 `csrf`: CSRF 토큰이 없거나 세션의 토큰과 다르다. */
export function isCsrfRejected(error: unknown): error is ApiError {
  return isApiError(error, 'forbidden') && error.code === ProblemCode.csrf;
}

/** 4xx: 바로 다시 불러도 같다(없음, 권한 없음, 지금 할 수 없음, 횟수 제한). 연결 문제와 5xx는 아니다 */
export function isClientError(error: unknown): error is ApiError {
  return isApiError(error) && error.status >= 400 && error.status < 500;
}

/**
 * 받아 둔 내용을 이제 볼 수 없다고 서버가 답했는지(없어졌거나 권한이 없다 등).
 * 사용자가 다시 로그인·인증하거나 기다리면 풀리는 것(401, 재인증 요구, 토큰 거부, 시간 초과, 횟수 제한)은 아니다.
 */
export function isNoLongerAvailable(error: unknown): error is ApiError {
  return (
    isClientError(error) &&
    ![401, 408, 429].includes(error.status) &&
    !isReauthRequired(error) &&
    !isCsrfRejected(error)
  );
}

/** 409: 지금 상태에서는 할 수 없다. */
export function isConflict(error: unknown): error is ApiError {
  return isApiError(error, 'conflict');
}

/** 409 `policy-draft-incomplete`: 답이나 설정이 비어 답으로 초안을 만들거나 바꾸지 않았다. 빠진 항목은 `error.problem['missing']`에 있다. */
export function isPolicyDraftIncomplete(error: unknown): error is ApiError {
  return isConflict(error) && error.code === ProblemCode.policyDraftIncomplete;
}

/** 429: 횟수 제한. 기다릴 시간은 `error.retryAfter`(초)에 있다. */
export function isRateLimited(error: unknown): error is ApiError {
  return isApiError(error, 'rate-limited');
}

function kindOf(status: number, problem: ProblemDetail): ApiErrorKind {
  if (status === 401) return 'unauthorized';
  if (status === 403) return 'forbidden';
  if (status === 404) return 'not-found';
  if (status === 409) return 'conflict';
  if (status === 429) return 'rate-limited';
  if ((status === 400 || status === 422) && (problem.errors?.length ?? 0) > 0) return 'validation';
  return status >= 500 ? 'server' : 'client';
}

function isFieldError(value: unknown): value is FieldError {
  if (typeof value !== 'object' || value === null) return false;
  const candidate = value as Record<string, unknown>;
  return typeof candidate['field'] === 'string' && typeof candidate['message'] === 'string';
}

/** 서버가 보낸 값을 믿지 않고 모양을 확인해 problem으로 읽는다. */
function toProblem(body: unknown): ProblemDetail {
  if (typeof body !== 'object' || body === null || Array.isArray(body)) return {};
  const { type, title, status, detail, instance, code, traceId, errors, ...extensions } =
    body as Record<string, unknown>;
  return {
    ...extensions,
    ...(typeof type === 'string' ? { type } : {}),
    ...(typeof title === 'string' ? { title } : {}),
    ...(typeof status === 'number' ? { status } : {}),
    ...(typeof detail === 'string' ? { detail } : {}),
    ...(typeof instance === 'string' ? { instance } : {}),
    ...(typeof code === 'string' ? { code } : {}),
    ...(typeof traceId === 'string' ? { traceId } : {}),
    ...(Array.isArray(errors) ? { errors: errors.filter(isFieldError) } : {}),
  };
}

/**
 * `Retry-After` 헤더를 초로 읽는다. 초(숫자)와 HTTP 날짜 두 형식을 모두 받는다.
 *
 * @param now 날짜 형식을 초로 바꿀 때의 기준 시각(ms)
 */
export function parseRetryAfter(
  value: string | null,
  now: number = Date.now(),
): number | undefined {
  if (value === null || value.trim() === '') return undefined;
  if (/^\d+$/.test(value.trim())) return Number(value.trim());
  const at = Date.parse(value);
  return Number.isNaN(at) ? undefined : Math.max(0, Math.ceil((at - now) / 1000));
}

/**
 * 실패한 응답을 `ApiError`로 바꾼다.
 * 본문이 `application/problem+json`이 아니어도(프록시의 HTML 오류 등) 상태 코드로 종류를 정한다.
 */
export async function errorFromResponse(response: Response): Promise<ApiError> {
  let problem: ProblemDetail = {};
  const contentType = response.headers.get('Content-Type') ?? '';
  if (/^application\/(?:problem\+)?json\b/i.test(contentType)) {
    try {
      problem = toProblem(await response.json());
    } catch {
      // 본문이 깨져 있으면 상태 코드만으로 판단한다
    }
  }
  return new ApiError(kindOf(response.status, problem), response.status, problem, {
    retryAfter: parseRetryAfter(response.headers.get('Retry-After')),
  });
}

/** 응답을 받지 못한 실패(연결 끊김, 차단)를 `ApiError`로 바꾼다. */
export function networkError(cause: unknown): ApiError {
  return new ApiError('network', 0, {}, { cause });
}
