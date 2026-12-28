import { describe, expect, it, vi } from 'vitest';
import { ApiError, isUnknownCredential } from '../src/api/errors.ts';
import {
  CSRF_COOKIE,
  CSRF_COOKIE_DEV,
  CSRF_HEADER,
  CSRF_TOKEN_PATH,
  EXPOSURE_CONFIRM_HEADER,
  EXPOSURE_WARNING,
  createApiClient,
  isApiError,
  isConflict,
  isCsrfRejected,
  isRateLimited,
  isReauthRequired,
  isSessionEnded,
  localizedApiUrl,
  parseRetryAfter,
  readCookie,
} from '../src/api/index.ts';

function jsonResponse(status: number, body: unknown, contentType = 'application/json'): Response {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': contentType } });
}

function problem(status: number, extra: Record<string, unknown> = {}): Response {
  return jsonResponse(status, { status, title: 'problem', ...extra }, 'application/problem+json');
}

/** 응답 하나를 돌려주는 가짜 fetch와, 보낸 요청을 꺼내 보는 함수 */
function createFetch(response: Response | Error) {
  const fetchMock = vi.fn<typeof fetch>(() =>
    response instanceof Error ? Promise.reject(response) : Promise.resolve(response),
  );
  const sent = () => {
    const [url, init] = fetchMock.mock.calls[0]!;
    return { url, init: init!, headers: new Headers(init!.headers) };
  };
  return { fetchMock, sent };
}

async function catchError(promise: Promise<unknown>): Promise<unknown> {
  try {
    await promise;
  } catch (error) {
    return error;
  }
  throw new Error('오류가 나지 않았습니다');
}

describe('readCookie', () => {
  it('이름이 같은 쿠키의 값을 읽는다', () => {
    expect(readCookie(`a=1; ${CSRF_COOKIE}=tok%2Fen; b=2`, CSRF_COOKIE)).toBe('tok/en');
  });

  it('없는 쿠키는 null이다', () => {
    expect(readCookie('a=1', CSRF_COOKIE)).toBeNull();
  });
});

describe('createApiClient의 CSRF 처리', () => {
  it('쓰기 요청에는 쿠키의 CSRF 토큰을 헤더로 다시 보낸다', async () => {
    // Given
    const { fetchMock, sent } = createFetch(jsonResponse(200, { id: 1 }));
    const client = createApiClient({
      fetch: fetchMock,
      readCookies: () => `${CSRF_COOKIE}=token-1`,
    });

    // When
    await client.post('/api/admin/notices', { title: 'a' });

    // Then
    expect(sent().headers.get(CSRF_HEADER)).toBe('token-1');
  });

  it('요청마다 쿠키를 다시 읽는다 (로그인 뒤 토큰이 바뀐다)', async () => {
    // Given
    let cookies = `${CSRF_COOKIE}=before`;
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(200, {})));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => cookies });

    // When
    await client.put('/api/admin/a', {});
    cookies = `${CSRF_COOKIE}=after`;
    await client.delete('/api/admin/a');

    // Then
    const tokens = fetchMock.mock.calls.map(([, init]) =>
      new Headers(init!.headers).get(CSRF_HEADER),
    );
    expect(tokens).toEqual(['before', 'after']);
  });

  it('읽기 요청에는 CSRF 헤더를 붙이지 않는다', async () => {
    const { fetchMock, sent } = createFetch(jsonResponse(200, []));
    const client = createApiClient({
      fetch: fetchMock,
      readCookies: () => `${CSRF_COOKIE}=token-1`,
    });

    await client.get('/api/public/notices');

    expect(sent().headers.has(CSRF_HEADER)).toBe(false);
  });

  it('같은 출처로 쿠키와 함께 JSON 본문을 보낸다', async () => {
    const { fetchMock, sent } = createFetch(jsonResponse(200, {}));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });

    await client.patch('/api/admin/notices/1', { title: '가' });

    expect(sent().init).toMatchObject({
      method: 'PATCH',
      credentials: 'same-origin',
      body: '{"title":"가"}',
    });
    expect(sent().headers.get('Content-Type')).toBe('application/json');
  });

  it('FormData는 Content-Type을 정하지 않고 그대로 보낸다 (브라우저가 경계를 붙인다)', async () => {
    const { fetchMock, sent } = createFetch(jsonResponse(200, {}));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const form = new FormData();

    await client.post('/api/admin/files', form);

    expect(sent().init.body).toBe(form);
    expect(sent().headers.has('Content-Type')).toBe(false);
  });
});

describe('createApiClient의 응답 처리', () => {
  it('성공한 JSON 응답을 돌려준다', async () => {
    const { fetchMock } = createFetch(jsonResponse(200, { id: 7 }));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    await expect(client.get<{ id: number }>('/api/public/notices/7')).resolves.toEqual({ id: 7 });
  });

  it('본문이 없는 204 응답은 undefined다', async () => {
    const { fetchMock } = createFetch(new Response(null, { status: 204 }));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    await expect(client.delete('/api/admin/notices/7')).resolves.toBeUndefined();
  });

  it.each([
    [401, 'unauthorized'],
    [403, 'forbidden'],
    [404, 'not-found'],
    [409, 'conflict'],
    [429, 'rate-limited'],
    [400, 'client'],
    [503, 'server'],
  ] as const)('%i 응답을 %s 오류로 바꾼다', async (status, kind) => {
    const { fetchMock } = createFetch(problem(status, { detail: 'detail text' }));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    const error = await catchError(client.get('/api/admin/x'));

    expect(isApiError(error, kind)).toBe(true);
    expect(error).toMatchObject({ status, message: 'detail text' });
  });

  it('필드 오류가 있는 400 응답은 validation 오류이고 필드별 글을 준다', async () => {
    // Given
    const errors = [{ field: 'title', message: '제목을 입력해 주세요.' }];
    const { fetchMock } = createFetch(problem(400, { errors: [...errors, { broken: true }] }));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    // When
    const error = await catchError(client.post('/api/admin/notices', {}));

    // Then
    expect(isApiError(error, 'validation')).toBe(true);
    expect((error as ApiError).fieldErrors).toEqual(errors);
  });

  it('problem 형식이 아닌 오류 응답(프록시의 HTML)도 상태 코드로 종류를 정한다', async () => {
    const html = new Response('<h1>Bad Gateway</h1>', {
      status: 502,
      headers: { 'Content-Type': 'text/html' },
    });
    const { fetchMock } = createFetch(html);
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    const error = await catchError(client.get('/api/public/x'));

    expect(error).toMatchObject({ kind: 'server', status: 502, problem: {} });
  });

  it('응답을 받지 못하면 network 오류다', async () => {
    const { fetchMock } = createFetch(new TypeError('Failed to fetch'));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    const error = await catchError(client.get('/api/public/x'));

    expect(error).toMatchObject({ kind: 'network', status: 0 });
  });

  it('취소한 요청은 ApiError로 바꾸지 않고 그대로 올린다', async () => {
    const abort = new DOMException('aborted', 'AbortError');
    const { fetchMock } = createFetch(abort);
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    const error = await catchError(client.get('/api/public/x'));

    expect(error).toBe(abort);
  });
});

/** 주소와 메서드를 보고 응답을 고르는 가짜 서버. 보낸 요청을 순서대로 적어 둔다 */
function createServer(respond: (method: string, url: string, headers: Headers) => Response) {
  const calls: { method: string; url: string; token: string | null }[] = [];
  const fetchMock = vi.fn<typeof fetch>((input, init) => {
    const method = init?.method ?? 'GET';
    const headers = new Headers(init?.headers);
    const url = input instanceof Request ? input.url : input.toString();
    calls.push({ method, url, token: headers.get(CSRF_HEADER) });
    return Promise.resolve(respond(method, url, headers));
  });
  return { fetchMock, calls };
}

describe('createApiClient의 CSRF 토큰 받기', () => {
  it('쿠키가 없으면 쓰기 요청 전에 토큰을 먼저 받는다', async () => {
    // Given: 토큰 주소를 부르면 쿠키가 생긴다
    let cookies = '';
    const { fetchMock, calls } = createServer((_method, url) => {
      if (url === CSRF_TOKEN_PATH) {
        cookies = `${CSRF_COOKIE}=fresh`;
        return new Response(null, { status: 204 });
      }
      return jsonResponse(200, {});
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => cookies });

    // When
    await client.post('/api/admin/notices', {});

    // Then
    expect(calls).toEqual([
      { method: 'GET', url: CSRF_TOKEN_PATH, token: null },
      { method: 'POST', url: '/api/admin/notices', token: 'fresh' },
    ]);
  });

  it('받은 쿠키가 조금 늦게 보여도 기다렸다가 토큰을 붙인다', async () => {
    // Given: 응답의 쿠키가 document.cookie에 바로 보이지 않는 브라우저
    let cookies = '';
    const { fetchMock, calls } = createServer((_method, url) => {
      if (url === CSRF_TOKEN_PATH) {
        setTimeout(() => {
          cookies = `${CSRF_COOKIE}=late`;
        }, 30);
        return new Response(null, { status: 204 });
      }
      return jsonResponse(200, {});
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => cookies });

    // When
    await client.post('/api/admin/notices', {});

    // Then
    expect(calls.at(-1)).toEqual({ method: 'POST', url: '/api/admin/notices', token: 'late' });
  });

  it('응답 헤더(X-XSRF-TOKEN)로 온 토큰을 바로 쓴다. 쿠키가 보이기를 기다리지 않는다', async () => {
    // Given: 쿠키는 끝내 보이지 않고 토큰은 응답 헤더에만 있다
    const { fetchMock, calls } = createServer((_method, url) =>
      url === CSRF_TOKEN_PATH
        ? new Response(null, { status: 204, headers: { [CSRF_HEADER]: 'from-header' } })
        : jsonResponse(200, {}),
    );
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    // When
    await client.post('/api/admin/notices', {});

    // Then
    expect(calls.at(-1)).toEqual({
      method: 'POST',
      url: '/api/admin/notices',
      token: 'from-header',
    });
  });

  it('헤더로 받은 토큰을 기억하지 않는다. 로그인으로 쿠키의 토큰이 바뀌면 다음 요청은 새 값을 보낸다', async () => {
    // Given: 로그인 응답이 새 CSRF 쿠키를 싣는다(앞 세션은 무효가 된다)
    let cookies = '';
    const { fetchMock, calls } = createServer((_method, url) => {
      if (url === CSRF_TOKEN_PATH) {
        cookies = `${CSRF_COOKIE}=first`;
        return new Response(null, { status: 204, headers: { [CSRF_HEADER]: 'first' } });
      }
      if (url === '/api/admin/auth/login/verify') cookies = `${CSRF_COOKIE}=after-login`;
      return jsonResponse(200, {});
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => cookies });

    // When
    await client.post('/api/admin/auth/login/verify', {});
    await client.post('/api/admin/notices', {});

    // Then
    expect(calls.map((call) => `${call.url} ${call.token ?? '-'}`)).toEqual([
      `${CSRF_TOKEN_PATH} -`,
      '/api/admin/auth/login/verify first',
      '/api/admin/notices after-login',
    ]);
  });

  it('세션이 끝난 뒤 옛 쿠키로 로그인을 시작해 403 csrf를 받으면 토큰을 다시 받아 한 번 다시 보낸다', async () => {
    // Given: 비활동으로 세션이 끝났고 쿠키에는 옛 토큰이 남아 있다. 로그인 전 화면의 요청 옵션으로 부른다
    const { fetchMock, calls } = createServer((_method, url, headers) => {
      if (url === CSRF_TOKEN_PATH) {
        return new Response(null, { status: 204, headers: { [CSRF_HEADER]: 'fresh' } });
      }
      return headers.get(CSRF_HEADER) === 'fresh'
        ? jsonResponse(200, { publicKey: {} })
        : problem(403, { code: 'csrf' });
    });
    const onUnauthorized = vi.fn();
    const client = createApiClient({
      fetch: fetchMock,
      readCookies: () => `${CSRF_COOKIE}=stale`,
    });
    client.use({ onUnauthorized });

    // When
    const result = await client.post('/api/admin/auth/login/options', undefined, {
      notifyUnauthorized: false,
      reauth: false,
    });

    // Then
    expect(result).toEqual({ publicKey: {} });
    expect(calls.map((call) => `${call.method} ${call.token ?? '-'}`)).toEqual([
      'POST stale',
      'GET -',
      'POST fresh',
    ]);
    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('개발 환경의 쿠키 이름(XSRF-TOKEN)도 읽는다', async () => {
    const { fetchMock, calls } = createServer(() => jsonResponse(200, {}));
    const client = createApiClient({
      fetch: fetchMock,
      readCookies: () => `${CSRF_COOKIE_DEV}=dev-token`,
    });

    await client.post('/api/admin/notices', {});

    expect(calls).toEqual([{ method: 'POST', url: '/api/admin/notices', token: 'dev-token' }]);
  });

  it('읽기 요청은 토큰을 받지 않는다', async () => {
    const { fetchMock, calls } = createServer(() => jsonResponse(200, {}));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });

    await client.get('/api/admin/notices');

    expect(calls).toHaveLength(1);
  });

  it('동시에 보낸 쓰기 요청들은 토큰을 한 번만 받는다', async () => {
    let cookies = '';
    const { fetchMock, calls } = createServer((_method, url) => {
      if (url === CSRF_TOKEN_PATH) {
        cookies = `${CSRF_COOKIE}=fresh`;
        return new Response(null, { status: 204 });
      }
      return jsonResponse(200, {});
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => cookies });

    await Promise.all([client.post('/api/admin/a', {}), client.post('/api/admin/b', {})]);

    expect(calls.filter((call) => call.url === CSRF_TOKEN_PATH)).toHaveLength(1);
  });

  it('서버가 토큰을 거부하면(403 csrf) 토큰을 다시 받아 한 번만 다시 보낸다', async () => {
    // Given: 쿠키의 토큰이 낡았다(세션이 바뀜)
    let cookies = `${CSRF_COOKIE}=stale`;
    const { fetchMock, calls } = createServer((_method, url, headers) => {
      if (url === CSRF_TOKEN_PATH) {
        cookies = `${CSRF_COOKIE}=fresh`;
        return new Response(null, { status: 204 });
      }
      return headers.get(CSRF_HEADER) === 'fresh'
        ? jsonResponse(200, { saved: true })
        : problem(403, { code: 'csrf' });
    });
    const client = createApiClient({ fetch: fetchMock, readCookies: () => cookies });

    // When
    const result = await client.post('/api/admin/notices', { title: 'a' });

    // Then
    expect(result).toEqual({ saved: true });
    expect(calls.map((call) => `${call.method} ${call.token ?? '-'}`)).toEqual([
      'POST stale',
      'GET -',
      'POST fresh',
    ]);
  });

  it('다시 보내도 거부되면 더 시도하지 않고 던진다', async () => {
    const { fetchMock, calls } = createServer((_method, url) =>
      url === CSRF_TOKEN_PATH
        ? new Response(null, { status: 204 })
        : problem(403, { code: 'csrf' }),
    );
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=x` });

    const error = await catchError(client.post('/api/admin/notices', {}));

    expect(isCsrfRejected(error)).toBe(true);
    expect(calls.filter((call) => call.method === 'POST')).toHaveLength(2);
  });

  it('권한이 없어서 받은 403은 다시 보내지 않는다', async () => {
    const { fetchMock, calls } = createServer(() => problem(403, { code: 'forbidden' }));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=x` });

    await catchError(client.post('/api/admin/notices', {}));

    expect(calls).toHaveLength(1);
  });
});

describe('오류 분류', () => {
  const errorOf = async (response: Response) => {
    const { fetchMock } = createFetch(response);
    return catchError(
      createApiClient({ fetch: fetchMock, readCookies: () => '' }).get('/api/admin/x'),
    );
  };

  it('code, detail, traceId를 읽는다', async () => {
    const error = (await errorOf(
      problem(500, { code: 'internal', detail: '서버 오류입니다.', traceId: 'abc123' }),
    )) as ApiError;

    expect(error).toMatchObject({
      code: 'internal',
      detail: '서버 오류입니다.',
      traceId: 'abc123',
    });
  });

  it('401은 세션 종료다. 단, 로그인 실패(login-failed)는 아니다', async () => {
    expect(isSessionEnded(await errorOf(problem(401, { code: 'unauthenticated' })))).toBe(true);
    expect(isSessionEnded(await errorOf(problem(401, { code: 'login-failed' })))).toBe(false);
  });

  it('403은 code로 재인증 필요를 가른다', async () => {
    const reauth = await errorOf(problem(403, { code: 'reauth-required' }));
    const plain = await errorOf(problem(403, { code: 'forbidden' }));

    expect(isReauthRequired(reauth)).toBe(true);
    expect(isReauthRequired(plain)).toBe(false);
  });

  it('409와 429를 구분하고 429는 Retry-After를 초로 준다', async () => {
    const conflict = await errorOf(problem(409, { code: 'conflict' }));
    const limited = (await errorOf(
      new Response(JSON.stringify({ status: 429, code: 'rate-limited' }), {
        status: 429,
        headers: { 'Content-Type': 'application/problem+json', 'Retry-After': '120' },
      }),
    )) as ApiError;

    expect(isConflict(conflict)).toBe(true);
    expect(isRateLimited(limited)).toBe(true);
    expect(limited.retryAfter).toBe(120);
  });

  it('parseRetryAfter: 초와 HTTP 날짜를 모두 읽고, 없거나 틀리면 undefined다', () => {
    const now = Date.parse('2026-11-27T00:00:00Z');

    expect(parseRetryAfter('30', now)).toBe(30);
    expect(parseRetryAfter('Fri, 27 Nov 2026 00:01:00 GMT', now)).toBe(60);
    expect(parseRetryAfter(null, now)).toBeUndefined();
    expect(parseRetryAfter('soon', now)).toBeUndefined();
  });
});

describe('재인증과 세션 종료 처리기', () => {
  const reauthRequired = () => problem(403, { code: 'reauth-required' });

  it('403 reauth-required를 받으면 재인증한 뒤 원래 요청을 다시 보낸다', async () => {
    // Given: 재인증하기 전에는 거부하는 서버
    let reauthenticated = false;
    const { fetchMock, calls } = createServer(() =>
      reauthenticated ? jsonResponse(200, { deleted: true }) : reauthRequired(),
    );
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const reauth = vi.fn(() => {
      reauthenticated = true;
      return Promise.resolve(true);
    });
    client.use({ reauth });

    // When
    const result = await client.request('DELETE', '/api/admin/me/passkeys/3', { reason: 'r' });

    // Then: 같은 주소로 두 번 보냈고 재인증은 한 번 했다
    expect(result).toEqual({ deleted: true });
    expect(reauth).toHaveBeenCalledOnce();
    expect(calls.map((call) => `${call.method} ${call.url}`)).toEqual([
      'DELETE /api/admin/me/passkeys/3',
      'DELETE /api/admin/me/passkeys/3',
    ]);
    expect(fetchMock.mock.calls[1]![1]!.body).toBe('{"reason":"r"}');
  });

  it('재인증을 취소하면 다시 보내지 않고 원래 오류를 던진다', async () => {
    const { fetchMock, calls } = createServer(reauthRequired);
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    client.use({ reauth: () => Promise.resolve(false) });

    const error = await catchError(client.post('/api/admin/me/passkeys/options'));

    expect(isReauthRequired(error)).toBe(true);
    expect(calls).toHaveLength(1);
  });

  it('재인증한 뒤에도 거부되면 한 번만 다시 보내고 던진다', async () => {
    const { fetchMock, calls } = createServer(reauthRequired);
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const reauth = vi.fn(() => Promise.resolve(true));
    client.use({ reauth });

    const error = await catchError(client.post('/api/admin/me/passkeys/options'));

    expect(isReauthRequired(error)).toBe(true);
    expect(reauth).toHaveBeenCalledOnce();
    expect(calls).toHaveLength(2);
  });

  it('reauth: false인 요청과 처리기가 없는 클라이언트는 그대로 던진다', async () => {
    const { fetchMock } = createServer(reauthRequired);
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const reauth = vi.fn(() => Promise.resolve(true));

    const withoutHandler = await catchError(client.post('/api/admin/x'));
    client.use({ reauth });
    const optedOut = await catchError(client.post('/api/admin/x', undefined, { reauth: false }));

    expect(isReauthRequired(withoutHandler)).toBe(true);
    expect(isReauthRequired(optedOut)).toBe(true);
    expect(reauth).not.toHaveBeenCalled();
  });

  it('401을 받으면 세션 종료 처리기를 부르고 오류를 던진다', async () => {
    const { fetchMock } = createServer(() => problem(401, { code: 'unauthenticated' }));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });
    const onUnauthorized = vi.fn();
    client.use({ onUnauthorized });

    const error = await catchError(client.get('/api/admin/notices'));

    expect(isSessionEnded(error)).toBe(true);
    expect(onUnauthorized).toHaveBeenCalledOnce();
  });

  it('로그인 실패와 notifyUnauthorized: false인 요청은 세션 종료로 알리지 않는다', async () => {
    const onUnauthorized = vi.fn();
    const failed = createApiClient({
      fetch: createServer(() => problem(401, { code: 'login-failed' })).fetchMock,
      readCookies: () => `${CSRF_COOKIE}=t`,
    });
    failed.use({ onUnauthorized });
    const anonymous = createApiClient({
      fetch: createServer(() => problem(401, { code: 'unauthenticated' })).fetchMock,
      readCookies: () => '',
    });
    anonymous.use({ onUnauthorized });

    await catchError(failed.post('/api/admin/auth/login/verify', {}));
    await catchError(anonymous.get('/api/admin/auth/me', { notifyUnauthorized: false }));

    expect(onUnauthorized).not.toHaveBeenCalled();
  });

  it('등록을 풀면 처리기를 더 부르지 않는다', async () => {
    const { fetchMock } = createServer(() => problem(401));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });
    const onUnauthorized = vi.fn();
    const remove = client.use({ onUnauthorized });

    remove();
    await catchError(client.get('/api/admin/notices'));

    expect(onUnauthorized).not.toHaveBeenCalled();
  });
});

describe('localizedApiUrl', () => {
  it('기본 언어가 아니면 locale 쿼리를 붙인다', () => {
    expect(localizedApiUrl('/api/public/notices?page=2', 'en', 'ko')).toBe(
      '/api/public/notices?page=2&locale=en',
    );
    expect(localizedApiUrl('/api/public/notices/1', 'zh-Hans', 'ko')).toBe(
      '/api/public/notices/1?locale=zh-Hans',
    );
  });

  it('기본 언어와 관리자 API에는 붙이지 않는다', () => {
    expect(localizedApiUrl('/api/public/notices', 'ko', 'ko')).toBe('/api/public/notices');
    expect(localizedApiUrl('/api/admin/notices', 'en', 'ko')).toBe('/api/admin/notices');
  });
});

describe('개인정보 노출 경고 처리기', () => {
  const warning = () =>
    problem(422, {
      code: EXPOSURE_WARNING,
      findings: [
        { field: 'body', kind: 'RESIDENT_NUMBER', grade: 'CERTAIN', count: 1, list: false },
      ],
    });

  it('그대로 올리기로 하면 확인 헤더를 붙여 같은 요청을 한 번 다시 보낸다', async () => {
    const { fetchMock } = createServer((_method, _url, headers) =>
      headers.get(EXPOSURE_CONFIRM_HEADER) === 'true' ? jsonResponse(200, { id: 1 }) : warning(),
    );
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const exposureWarning = vi.fn(() => Promise.resolve(true));
    client.use({ exposureWarning });

    const result = await client.put('/api/admin/notices/1', { title: 't' });

    expect(result).toEqual({ id: 1 });
    expect(exposureWarning).toHaveBeenCalledOnce();
    expect(fetchMock).toHaveBeenCalledTimes(2);
  });

  it('고치기로 하면 다시 보내지 않고 원래 오류를 던진다', async () => {
    const { fetchMock, calls } = createServer(warning);
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    client.use({ exposureWarning: () => Promise.resolve(false) });

    const error = (await catchError(client.put('/api/admin/notices/1', {}))) as ApiError;

    expect(error.code).toBe(EXPOSURE_WARNING);
    expect(calls).toHaveLength(1);
  });
});

describe('isUnknownCredential', () => {
  it('401 login-failed에 unknownCredential: true가 붙었을 때만 참이다', () => {
    expect(
      isUnknownCredential(
        new ApiError('unauthorized', 401, { code: 'login-failed', unknownCredential: true }),
      ),
    ).toBe(true);
    expect(isUnknownCredential(new ApiError('unauthorized', 401, { code: 'login-failed' }))).toBe(
      false,
    );
    expect(
      isUnknownCredential(
        new ApiError('forbidden', 403, { code: 'reauth-failed', unknownCredential: true }),
      ),
    ).toBe(false);
  });
});

describe('쓰기 알림 처리기 onWrite', () => {
  it('관리자 API의 쓰기가 성공한 뒤에만 등록한 처리기 모두에 알린다', async () => {
    const { fetchMock } = createServer((method, url) =>
      url.endsWith('/fail') ? problem(400) : jsonResponse(200, { ok: method }),
    );
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const first = vi.fn();
    const second = vi.fn(() => {
      throw new Error('알림을 받는 쪽의 오류');
    });
    client.use({ onWrite: first });
    client.use({ onWrite: second });

    await client.get('/api/admin/notices');
    await client.post('/api/public/contact', {});
    await catchError(client.put('/api/admin/fail', {}));
    const saved = await client.put('/api/admin/notices/1', { title: 't' });

    // 처리기의 예외는 저장 결과를 바꾸지 않는다
    expect(saved).toEqual({ ok: 'PUT' });
    expect(first.mock.calls).toEqual([[{ method: 'PUT', url: '/api/admin/notices/1' }]]);
    expect(second).toHaveBeenCalledOnce();
  });

  it('등록을 풀면 더 알리지 않는다', async () => {
    const { fetchMock } = createServer(() => jsonResponse(200, {}));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    const onWrite = vi.fn();
    const release = client.use({ onWrite });
    release();

    await client.delete('/api/admin/notices/1');

    expect(onWrite).not.toHaveBeenCalled();
  });
});

describe('요청의 언어 (requestLocale)', () => {
  function localeClient(locale: string | null) {
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(jsonResponse(200, {})));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => `${CSRF_COOKIE}=t` });
    client.use({ requestLocale: () => locale });
    const urls = () => fetchMock.mock.calls.map(([url]) => url);
    return { client, urls };
  }

  it('처리기가 언어를 주면 읽기와 쓰기, 내려받기의 주소에 붙인다', async () => {
    const { client, urls } = localeClient('en');

    await client.get('/api/member/auth/signup-options');
    await client.post('/api/member/me/withdrawal', {});
    await client.download('/api/member/files/1?original=true');

    expect(urls()).toEqual([
      '/api/member/auth/signup-options?locale=en',
      '/api/member/me/withdrawal?locale=en',
      '/api/member/files/1?original=true&locale=en',
    ]);
  });

  it('관리자 API, 다른 사이트, 이미 언어가 있는 주소는 그대로 둔다', async () => {
    const { client, urls } = localeClient('en');
    const kept = ['/api/admin/me', 'https://example.org/api/x', '/api/public/notices?locale=ja'];

    for (const url of kept) await client.get(url);

    expect(urls()).toEqual(kept);
  });

  it('기본 언어의 화면(null)이면 붙이지 않는다', async () => {
    const { client, urls } = localeClient(null);

    await client.get('/api/member/me');

    expect(urls()).toEqual(['/api/member/me']);
  });
});
