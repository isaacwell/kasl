import {
  type ApiError,
  ProblemCode,
  errorFromResponse,
  isCsrfRejected,
  isReauthRequired,
  isSessionEnded,
  networkError,
} from './errors.ts';
import { localizedApiUrl } from './localized-url.ts';

/** CSRF 쿠키의 이름. 운영은 `__Host-` 접두어를 쓴다. */
export const CSRF_COOKIE = '__Host-XSRF-TOKEN';
/** 개발 환경(http://localhost)의 CSRF 쿠키 이름. `__Host-` 접두어는 https에서만 쓸 수 있다 */
export const CSRF_COOKIE_DEV = 'XSRF-TOKEN';
export const CSRF_HEADER = 'X-XSRF-TOKEN';
/** CSRF 토큰을 쿠키와 응답 헤더(`X-XSRF-TOKEN`)로 내려 주는 주소(204). 토큰은 필요할 때만 만들어진다 */
export const CSRF_TOKEN_PATH = '/api/public/csrf-token';

const JSON_ACCEPT = 'application/json, application/problem+json';
/** 파일 응답: 무엇이든 받되 실패는 problem+json으로 받는다 */
const FILE_ACCEPT = '*/*, application/problem+json';

const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS']);

/** 응답 헤더로 토큰을 받지 못했을 때 쿠키가 보일 때까지 기다리는 간격(ms)과 횟수. 다 합쳐 0.2초를 넘지 않는다 */
const COOKIE_WAIT_STEP = 20;
const COOKIE_WAIT_TRIES = 10;

export interface ApiClientOptions {
  /** 테스트에서 바꿔 끼울 fetch. 기본은 전역 fetch */
  fetch?: typeof fetch;
  /** 쿠키 문자열을 읽는 함수. 기본은 `document.cookie` */
  readCookies?: () => string;
  /** CSRF 쿠키 이름. 앞에 있는 이름부터 찾는다. 기본은 운영 이름, 개발 이름 순서 */
  csrfCookies?: readonly string[];
  csrfHeader?: string;
  csrfTokenPath?: string;
}

export interface RequestOptions {
  signal?: AbortSignal;
  headers?: Record<string, string>;
  /**
   * false면 403 `reauth-required`를 받아도 재인증 창을 띄우지 않고 그대로 던진다.
   * 기본은 재인증한 뒤 같은 요청을 한 번 다시 보낸다.
   */
  reauth?: boolean;
  /**
   * false면 401을 받아도 "세션이 끝났다"고 알리지 않는다.
   * 로그인 전 화면의 요청(로그인 시도, 첫 `me` 확인)에 쓴다.
   */
  notifyUnauthorized?: boolean;
  /** 브라우저 캐시를 쓰는 방법(`fetch`의 `cache`). 응답에 `max-age`가 있어도 지금 값을 받아야 하면 `'no-cache'`를 준다 */
  cache?: RequestCache;
}

export interface DownloadOptions extends RequestOptions {
  /** 주면 GET 대신 이 값을 JSON 본문으로 담아 POST로 부른다(보낸 내용으로 파일을 만들어 돌려주는 API) */
  body?: unknown;
}

/** 앱이 클라이언트에 끼우는 처리기. 관리자 앱의 인증 흐름이 등록한다. */
export interface ApiHandlers {
  /**
   * 403 `reauth-required`를 받았을 때 불린다. 패스키 재인증을 마치면 true, 취소하면 false를 돌려준다.
   * true면 원래 요청을 한 번 다시 보내고, false면 원래 오류를 던진다.
   */
  reauth?: () => Promise<boolean>;
  /**
   * 응답 문구의 언어(BCP 47). 요청을 보내기 직전에 불리고, 값이 있으면 주소에 쿼리 `locale`이 붙는다(`localizedApiUrl`).
   * 기본 언어의 화면이면 null을 돌려준다. 관리자 API와 이미 `locale`이 있는 주소는 그대로다. 공개 화면의 `RouterShell`이 등록한다.
   * 캐시 키에 언어가 들어가야 하는 조회는 이것에 기대지 않고 `useApiUrl()`로 주소를 만든다.
   */
  requestLocale?: () => string | null;
  /** 401(세션 만료·강제 종료)을 받았을 때 불린다. 오류는 그대로 던져진다 */
  onUnauthorized?: (error: ApiError) => void;
  /** 403 `terms-agreement-required`(바뀐 이용약관에 아직 동의하지 않은 회원)를 받았을 때 불린다. 오류는 그대로 던져진다 */
  onTermsAgreementRequired?: (error: ApiError) => void;
  /**
   * 422 `exposure-warning`(저장하려는 글에 개인정보로 보이는 값이 있다)을 받았을 때 불린다.
   * 경고를 보이고 [그대로 저장]·[그대로 등록]을 고르면 true, [수정]이면 false를 돌려준다.
   * true면 같은 요청을 확인 헤더(`X-Kasl-Exposure-Confirmed: true`)와 함께 한 번 다시 보내고, false면 원래 오류를 던진다.
   */
  exposureWarning?: (error: ApiError) => Promise<boolean>;
  /**
   * 관리자 API(`/api/admin/` 아래)의 쓰기 요청(GET·HEAD·OPTIONS가 아닌 것)이 성공한 뒤에 불린다. 응답을 바꾸지 않고 기다리지도 않는다.
   * 저장하면 다른 화면의 상태가 바뀌는 것을 알아야 하는 곳(사이트 공개 준비의 따라가기 막대)이 쓴다.
   * 다른 처리기와 달리 등록한 것이 **모두** 불린다(알림만 받으므로 하나가 다른 것을 가리지 않는다). 처리기의 예외는 요청에 영향을 주지 않는다.
   */
  onWrite?: (write: { method: string; url: string }) => void;
}

/** `onWrite`가 보는 관리자 API의 주소 앞부분 */
const ADMIN_API_PREFIX = '/api/admin/';

/** 저장하려는 글에 개인정보 노출 후보가 있다는 422의 `code` (`ExposureWarningException`) */
export const EXPOSURE_WARNING = 'exposure-warning';

/** 노출 경고를 보고 그대로 올린다는 요청 헤더 (`ExposureFeature.CONFIRM_HEADER`) */
export const EXPOSURE_CONFIRM_HEADER = 'X-Kasl-Exposure-Confirmed';

export interface ApiClient {
  /** 메서드와 본문을 직접 정해 호출한다. 본문이 없는 응답(204)은 `undefined`를 돌려준다. */
  request<T>(method: string, url: string, body?: unknown, options?: RequestOptions): Promise<T>;
  get<T>(url: string, options?: RequestOptions): Promise<T>;
  post<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T>;
  put<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T>;
  patch<T>(url: string, body?: unknown, options?: RequestOptions): Promise<T>;
  delete<T>(url: string, options?: RequestOptions): Promise<T>;
  /**
   * 첨부 파일로 오는 응답(`Content-Disposition`)을 받는다 (점검 기록 내보내기 등). GET이고, `body`를 주면 POST다.
   * 재인증·세션 종료 처리는 다른 요청과 같다. 파일 이름은 응답 헤더에서 읽고 없으면 `null`이다.
   */
  download(url: string, options?: DownloadOptions): Promise<DownloadedFile>;
  /**
   * 재인증과 세션 종료 등의 처리기를 등록한다. 같은 종류는 나중에 등록한 것이 쓰인다(`onWrite`만은 모두 불린다).
   *
   * @returns 등록을 푸는 함수
   */
  use(handlers: ApiHandlers): () => void;
}

/** 내려받은 파일 */
export interface DownloadedFile {
  blob: Blob;
  /** `Content-Disposition`의 파일 이름. 없으면 null */
  filename: string | null;
}

/** `Content-Disposition`에서 파일 이름을 읽는다(`filename*=UTF-8''…`가 먼저다). 없으면 null */
export function filenameFromDisposition(header: string | null): string | null {
  if (header === null) return null;
  const extended = /filename\*\s*=\s*UTF-8''([^;]+)/i.exec(header);
  if (extended?.[1] !== undefined) {
    try {
      return decodeURIComponent(extended[1].trim());
    } catch {
      // 아래의 일반 이름으로 물러난다
    }
  }
  const plain = /filename\s*=\s*(?:"([^"]*)"|([^;]+))/i.exec(header);
  const name = (plain?.[1] ?? plain?.[2])?.trim();
  return name === undefined || name === '' ? null : name;
}

/** 쿠키 문자열에서 이름이 같은 값을 읽는다. 없으면 null */
export function readCookie(cookies: string, name: string): string | null {
  for (const part of cookies.split(';')) {
    const at = part.indexOf('=');
    if (at !== -1 && part.slice(0, at).trim() === name) {
      const raw = part.slice(at + 1).trim();
      try {
        return decodeURIComponent(raw);
      } catch {
        return raw;
      }
    }
  }
  return null;
}

/** 화면의 언어를 붙일 주소인지: 이 사이트의 API이고 쿼리에 언어가 아직 없다 */
function takesRequestLocale(url: string): boolean {
  const [path = '', query = ''] = (url.split('#', 1)[0] ?? '').split('?', 2);
  return path.startsWith('/api/') && !new URLSearchParams(query).has('locale');
}

/**
 * API 클라이언트를 만든다.
 *
 * - 같은 출처로만 부르고 쿠키를 함께 보낸다(세션).
 * - 쓰기 요청에는 CSRF 쿠키의 값을 헤더로 다시 보낸다. 서버는 이 값을 세션의 토큰과 대조한다.
 *   쿠키가 없으면 먼저 `GET /api/public/csrf-token`으로 받는다(응답 헤더의 값을 쓴다). 서버가 토큰을 거부하면(403 `csrf`, 세션이 바뀐 경우)
 *   토큰을 다시 받아 **한 번만** 다시 보낸다.
 * - 403 `reauth-required`면 등록된 처리기로 재인증한 뒤 같은 요청을 한 번 다시 보낸다.
 * - 422 `exposure-warning`이면 등록된 처리기로 경고를 보이고, 그대로 저장하기로 하면 확인 헤더를 붙여 한 번 다시 보낸다.
 * - 실패는 모두 `ApiError`로 던진다. 화면은 `kind`와 `code`로 구분한다.
 */
export function createApiClient(options: ApiClientOptions = {}): ApiClient {
  const {
    readCookies = () => (typeof document === 'undefined' ? '' : document.cookie),
    csrfCookies = [CSRF_COOKIE, CSRF_COOKIE_DEV],
    csrfHeader = CSRF_HEADER,
    csrfTokenPath = CSRF_TOKEN_PATH,
  } = options;
  const handlerStack: ApiHandlers[] = [];
  let csrfRequest: Promise<string | null> | null = null;

  const doFetch: typeof fetch = (input, init) => (options.fetch ?? globalThis.fetch)(input, init);

  function readCsrfToken(): string | null {
    const cookies = readCookies();
    for (const name of csrfCookies) {
      const token = readCookie(cookies, name);
      if (token !== null && token !== '') return token;
    }
    return null;
  }

  /**
   * 토큰을 받는다. 동시에 여러 요청이 필요로 해도 한 번만 부른다.
   * 서버는 토큰을 쿠키와 함께 응답 헤더로도 준다. 헤더의 값을 돌려준다(없으면 null).
   */
  function fetchCsrfToken(): Promise<string | null> {
    csrfRequest ??= doFetch(csrfTokenPath, { method: 'GET', credentials: 'same-origin' })
      .then(
        (response) => {
          const token = response.headers.get(csrfHeader);
          return token === null || token === '' ? null : token;
        },
        // 받지 못했으면 원래 요청이 서버의 거부나 연결 오류로 실패를 알린다
        () => null,
      )
      .finally(() => {
        csrfRequest = null;
      });
    return csrfRequest;
  }

  /**
   * 토큰을 새로 받아 돌려준다.
   * 응답 헤더로 온 값을 바로 쓴다. 응답의 쿠키는 `document.cookie`에 바로 보이지 않는 브라우저가 있어서다
   * (쿠키 저장소가 다른 프로세스에 있다). 이 값은 이번 요청에만 쓰고 기억하지 않는다: 다음 요청은 쿠키를 읽으므로
   * 로그인으로 토큰이 바뀌어도 낡은 값을 들고 있지 않는다.
   * 응답에 헤더가 없으면 쿠키에 새 값이 보일 때까지 잠깐 기다린다. `rejected`는 서버가 방금 거부한 값이다.
   */
  async function freshCsrfToken(rejected: string | null): Promise<string | null> {
    const fromHeader = await fetchCsrfToken();
    if (fromHeader !== null) return fromHeader;
    for (let tries = 0; ; tries += 1) {
      const token = readCsrfToken();
      if ((token !== null && token !== rejected) || tries >= COOKIE_WAIT_TRIES) return token;
      await new Promise((resolve) => setTimeout(resolve, COOKIE_WAIT_STEP));
    }
  }

  function handler<Name extends keyof ApiHandlers>(name: Name): ApiHandlers[Name] | undefined {
    return handlerStack.findLast((handlers) => handlers[name] !== undefined)?.[name];
  }

  /** 성공한 관리자 API 쓰기를 등록한 처리기 모두에 알린다. 처리기의 예외는 요청의 결과를 바꾸지 않는다 */
  function notifyWrite(method: string, url: string): void {
    const path = url.startsWith('/') ? url : new URL(url, 'http://localhost').pathname;
    if (!path.startsWith(ADMIN_API_PREFIX)) return;
    for (const handlers of [...handlerStack]) {
      try {
        handlers.onWrite?.({ method, url });
      } catch {
        // 알림을 받는 쪽의 문제로 저장이 실패한 것처럼 보이지 않게 한다
      }
    }
  }

  async function send(
    method: string,
    url: string,
    body: unknown,
    requestOptions: RequestOptions,
    csrfToken: string | null,
    accept: string,
  ): Promise<Response> {
    const headers = new Headers(requestOptions.headers);
    headers.set('Accept', accept);
    if (csrfToken !== null) headers.set(csrfHeader, csrfToken);

    let payload: BodyInit | null = null;
    if (body instanceof FormData || body instanceof Blob) {
      // 파일 올리기: 브라우저가 Content-Type(경계 포함)을 정한다
      payload = body;
    } else if (body !== undefined) {
      headers.set('Content-Type', 'application/json');
      payload = JSON.stringify(body);
    }

    try {
      return await doFetch(url, {
        method,
        headers,
        body: payload,
        credentials: 'same-origin',
        signal: requestOptions.signal ?? null,
        ...(requestOptions.cache === undefined ? {} : { cache: requestOptions.cache }),
      });
    } catch (cause) {
      // 취소는 오류가 아니라 호출한 쪽의 뜻이므로 그대로 올린다
      if (cause instanceof DOMException && cause.name === 'AbortError') throw cause;
      throw networkError(cause);
    }
  }

  /** 화면의 언어를 붙인 주소. 호출한 쪽이 이미 언어를 정했으면 그대로 둔다 */
  function withRequestLocale(url: string): string {
    const locale = handler('requestLocale')?.() ?? null;
    if (locale === null || !takesRequestLocale(url)) return url;
    return localizedApiUrl(url, locale, '');
  }

  /** 요청을 보내 성공한 응답을 돌려준다. CSRF 재시도, 재인증, 세션 종료 알림을 여기서 한다 */
  async function exchange(
    method: string,
    url: string,
    body: unknown,
    requestOptions: RequestOptions,
    accept: string,
  ): Promise<Response> {
    const upperMethod = method.toUpperCase();
    const requestUrl = withRequestLocale(url);
    const unsafe = !SAFE_METHODS.has(upperMethod);
    /** 서버가 거부한 토큰. 아직 거부된 적이 없으면 undefined */
    let rejectedToken: string | null | undefined;
    let reauthRetried = false;
    let exposureConfirmed = false;
    let sendOptions = requestOptions;

    for (;;) {
      let csrfToken: string | null = null;
      if (unsafe) {
        csrfToken = readCsrfToken();
        if (csrfToken === null || rejectedToken !== undefined) {
          csrfToken = await freshCsrfToken(rejectedToken ?? null);
        }
      }
      const response = await send(upperMethod, requestUrl, body, sendOptions, csrfToken, accept);
      if (response.ok) {
        if (unsafe) notifyWrite(upperMethod, url);
        return response;
      }

      const error = await errorFromResponse(response);
      if (isCsrfRejected(error) && rejectedToken === undefined && unsafe) {
        // 세션이 바뀌어 쿠키의 토큰이 낡았다. 새로 받아 한 번만 다시 보낸다
        rejectedToken = csrfToken;
        continue;
      }
      if (isReauthRequired(error) && !reauthRetried && requestOptions.reauth !== false) {
        const reauth = handler('reauth');
        if (reauth !== undefined) {
          reauthRetried = true;
          if (await reauth()) continue;
        }
      }
      if (error.status === 422 && error.code === EXPOSURE_WARNING && !exposureConfirmed && unsafe) {
        const confirm = handler('exposureWarning');
        if (confirm !== undefined && (await confirm(error))) {
          exposureConfirmed = true;
          sendOptions = {
            ...requestOptions,
            headers: { ...requestOptions.headers, [EXPOSURE_CONFIRM_HEADER]: 'true' },
          };
          continue;
        }
      }
      if (isSessionEnded(error) && requestOptions.notifyUnauthorized !== false) {
        handler('onUnauthorized')?.(error);
      }
      if (error.code === ProblemCode.termsAgreementRequired) {
        handler('onTermsAgreementRequired')?.(error);
      }
      throw error;
    }
  }

  async function request<T>(
    method: string,
    url: string,
    body?: unknown,
    requestOptions: RequestOptions = {},
  ): Promise<T> {
    const response = await exchange(method, url, body, requestOptions, JSON_ACCEPT);
    if (response.status === 204 || response.headers.get('Content-Length') === '0') {
      return undefined as T;
    }
    const text = await response.text();
    return (text === '' ? undefined : JSON.parse(text)) as T;
  }

  async function download(
    url: string,
    { body, ...requestOptions }: DownloadOptions = {},
  ): Promise<DownloadedFile> {
    const method = body === undefined ? 'GET' : 'POST';
    const response = await exchange(method, url, body, requestOptions, FILE_ACCEPT);
    return {
      blob: await response.blob(),
      filename: filenameFromDisposition(response.headers.get('Content-Disposition')),
    };
  }

  return {
    request,
    download,
    get: (url, requestOptions) => request('GET', url, undefined, requestOptions),
    post: (url, body, requestOptions) => request('POST', url, body, requestOptions),
    put: (url, body, requestOptions) => request('PUT', url, body, requestOptions),
    patch: (url, body, requestOptions) => request('PATCH', url, body, requestOptions),
    delete: (url, requestOptions) => request('DELETE', url, undefined, requestOptions),
    use(handlers) {
      handlerStack.push(handlers);
      return () => {
        const at = handlerStack.indexOf(handlers);
        if (at !== -1) handlerStack.splice(at, 1);
      };
    },
  };
}

/** 기본 클라이언트. 특별한 이유가 없으면 이것을 쓴다. */
export const api: ApiClient = createApiClient();
