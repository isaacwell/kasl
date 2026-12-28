// @vitest-environment jsdom
import { QueryClient } from '@tanstack/react-query';
import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  ApiError,
  type ApiErrorKind,
  INITIAL_DATA_ELEMENT_ID,
  ProblemCode,
  apiKey,
  apiQuery,
  createApiClient,
  isClientError,
  isLoadFailed,
  readInitialData,
  seedInitialData,
} from '../src/api/index.ts';
import { isLocaleBoundKey } from '../src/api/query.ts';

function setInitialData(text: string): void {
  const script = document.createElement('script');
  script.type = 'application/json';
  script.id = INITIAL_DATA_ELEMENT_ID;
  script.textContent = text;
  document.body.append(script);
}

afterEach(() => {
  document.body.replaceChildren();
});

describe('apiKey', () => {
  it('경로와 쿼리 문자열로 키를 만든다', () => {
    expect(apiKey('/api/public/notices/123')).toEqual(['/api/public/notices/123', '']);
  });

  it('쿼리 순서가 달라도 같은 키다', () => {
    expect(apiKey('/api/public/notices?page=2&q=a')).toEqual(
      apiKey('/api/public/notices?q=a&page=2'),
    );
  });

  it('쿼리 값이 다르면 다른 키다', () => {
    expect(apiKey('/api/public/notices?page=2')).not.toEqual(apiKey('/api/public/notices?page=3'));
  });

  it('출처가 붙은 주소도 경로만 쓴다', () => {
    expect(apiKey('https://example.org/api/public/notices?b=1&a=2')).toEqual([
      '/api/public/notices',
      'a=2&b=1',
    ]);
  });
});

describe('isLocaleBoundKey', () => {
  it('관리자 API가 아니고 키에 언어가 없는 조회만 참이다', () => {
    expect(isLocaleBoundKey(apiKey('/api/member/me'))).toBe(true);
    expect(isLocaleBoundKey(apiKey('/api/public/notices?page=2'))).toBe(true);
    expect(isLocaleBoundKey(apiKey('/api/public/notices?locale=en'))).toBe(false);
    expect(isLocaleBoundKey(apiKey('/api/admin/me'))).toBe(false);
    expect(isLocaleBoundKey(['site-own-key'])).toBe(false);
  });
});

describe('apiQuery', () => {
  it('키와 호출 주소를 같은 주소에서 만든다', async () => {
    // Given
    const fetchMock = vi.fn<typeof fetch>(() => Promise.resolve(Response.json({ id: 1 })));
    const client = createApiClient({ fetch: fetchMock, readCookies: () => '' });
    const queryClient = new QueryClient();

    // When
    const data = await queryClient.query(apiQuery('/api/public/notices/1', client));

    // Then
    expect(data).toEqual({ id: 1 });
    expect(fetchMock.mock.calls[0]![0]).toBe('/api/public/notices/1');
    expect(queryClient.getQueryData(apiKey('/api/public/notices/1'))).toEqual({ id: 1 });
  });
});

describe('readInitialData', () => {
  it('첫 HTML에 서버가 넣은 초기 데이터를 읽는다', () => {
    setInitialData('{"queries":[{"url":"/api/public/notices/1","data":{"id":1}}]}');

    expect(readInitialData()).toEqual([{ url: '/api/public/notices/1', data: { id: 1 } }]);
  });

  it('초기 데이터가 없으면 빈 배열이다', () => {
    expect(readInitialData()).toEqual([]);
  });

  it('깨진 JSON이면 빈 배열이다', () => {
    setInitialData('{"queries":');

    expect(readInitialData()).toEqual([]);
  });

  it('모양이 다른 항목은 버린다', () => {
    setInitialData('{"queries":[{"url":1,"data":{}},{"url":"/api/public/a","data":null}]}');

    expect(readInitialData()).toEqual([{ url: '/api/public/a', data: null }]);
  });
});

describe('seedInitialData', () => {
  it('넣은 데이터는 화면이 붙을 때 API를 다시 부르지 않는다 (staleTime 지정)', async () => {
    // Given
    const queryClient = new QueryClient();
    const queryFn = vi.fn(() => Promise.resolve({ id: 1, title: 'from api' }));
    seedInitialData(queryClient, [
      { url: '/api/public/notices/1?b=2&a=1', data: { id: 1, title: 'from server' } },
    ]);

    // When: 화면은 쿼리 순서가 다른 같은 주소로 읽는다
    const data = await queryClient.query({
      queryKey: apiKey('/api/public/notices/1?a=1&b=2'),
      queryFn,
    });

    // Then
    expect(data).toEqual({ id: 1, title: 'from server' });
    expect(queryFn).not.toHaveBeenCalled();
  });

  it('staleTime 없이 데이터만 넣으면 다시 부른다 (지정이 필요한 이유)', async () => {
    // Given
    const queryClient = new QueryClient();
    const queryFn = vi.fn(() => Promise.resolve({ id: 1, title: 'from api' }));
    queryClient.setQueryData(apiKey('/api/public/notices/1'), { id: 1, title: 'from server' });

    // When
    await queryClient.query({ queryKey: apiKey('/api/public/notices/1'), queryFn });

    // Then
    expect(queryFn).toHaveBeenCalledOnce();
  });

  it('지정한 시간이 지나면 다시 부른다', async () => {
    // Given
    vi.useFakeTimers();
    try {
      const queryClient = new QueryClient();
      const queryFn = vi.fn(() => Promise.resolve({ id: 1 }));
      seedInitialData(queryClient, [{ url: '/api/public/notices/1', data: { id: 1 } }], 1000);

      // When
      vi.advanceTimersByTime(1001);
      await queryClient.query({ queryKey: apiKey('/api/public/notices/1'), queryFn });

      // Then
      expect(queryFn).toHaveBeenCalledOnce();
    } finally {
      vi.useRealTimers();
    }
  });
});

describe('조회가 실패했을 때 화면을 오류 안내로 바꿀지', () => {
  const failed = (data: unknown, kind: ApiErrorKind, status: number, code?: string) => ({
    isError: true,
    data,
    error: new ApiError(kind, status, code === undefined ? {} : { code }),
  });

  it('받아 둔 내용이 없으면 어떤 실패든 바꾼다', () => {
    expect(isLoadFailed(failed(undefined, 'server', 500))).toBe(true);
    expect(isLoadFailed(failed(undefined, 'network', 0))).toBe(true);
    expect(isLoadFailed(failed(undefined, 'unauthorized', 401))).toBe(true);
    expect(isLoadFailed({ isError: false, data: undefined, error: null })).toBe(false);
  });

  it('받아 둔 내용이 있으면 서버·연결 문제로는 바꾸지 않는다', () => {
    expect(isLoadFailed(failed({ id: 1 }, 'server', 500))).toBe(false);
    expect(isLoadFailed(failed({ id: 1 }, 'network', 0))).toBe(false);
    // 화면이 null을 내용으로 받는 조회도 받은 것이다
    expect(isLoadFailed(failed(null, 'server', 503))).toBe(false);
  });

  it('이제 없거나 볼 수 없는 내용이면 받아 둔 것이 있어도 바꾼다', () => {
    expect(isLoadFailed(failed({ id: 1 }, 'not-found', 404))).toBe(true);
    expect(isLoadFailed(failed({ id: 1 }, 'forbidden', 403))).toBe(true);
  });

  it('다시 로그인·인증하거나 기다리면 풀리는 4xx로는 바꾸지 않는다: 그 자리에서 이어서 쓴다', () => {
    expect(isLoadFailed(failed({ id: 1 }, 'unauthorized', 401))).toBe(false);
    expect(isLoadFailed(failed({ id: 1 }, 'rate-limited', 429))).toBe(false);
    expect(isLoadFailed(failed({ id: 1 }, 'forbidden', 403, ProblemCode.reauthRequired))).toBe(
      false,
    );
    expect(isLoadFailed(failed({ id: 1 }, 'forbidden', 403, ProblemCode.csrf))).toBe(false);
  });

  it('4xx만 클라이언트 오류로 본다(다시 불러도 같다)', () => {
    expect(isClientError(new ApiError('not-found', 404, {}))).toBe(true);
    expect(isClientError(new ApiError('rate-limited', 429, {}))).toBe(true);
    expect(isClientError(new ApiError('server', 500, {}))).toBe(false);
    expect(isClientError(new ApiError('network', 0, {}))).toBe(false);
    expect(isClientError(new Error('화면의 오류'))).toBe(false);
  });
});
