import { type QueryClient, queryOptions } from '@tanstack/react-query';
import { type ApiClient, api } from './client.ts';
import { isNoLongerAvailable } from './errors.ts';

export { localizedApiUrl } from './localized-url.ts';

/** 쿼리 키: `[경로, 정렬한 쿼리 문자열]` */
export type ApiKey = readonly [path: string, query: string];

/** 초기 데이터를 신선하다고 보는 기본 시간(60초) */
export const INITIAL_DATA_STALE_TIME = 60_000;

/** 첫 HTML에서 초기 데이터가 담긴 `<script type="application/json">`의 id */
export const INITIAL_DATA_ELEMENT_ID = 'kasl-data';

/**
 * API 주소로 TanStack Query 키를 만든다.
 * 서버가 첫 HTML에 넣는 초기 데이터 표시("GET /api/public/notices/123의 응답")와 화면의 `useQuery`가
 * 같은 키를 쓰게 하려고, 키를 주소 하나에서만 만든다. 쿼리 순서가 달라도 같은 키가 되도록 정렬한다.
 */
export function apiKey(url: string): ApiKey {
  const parsed = new URL(url, 'http://kasl.invalid');
  parsed.searchParams.sort();
  return [parsed.pathname, parsed.searchParams.toString()] as const;
}

/**
 * 응답이 요청의 언어로 오는데 키에 언어가 없는 조회인지(공개·회원 API이고 쿼리에 `locale`이 없다).
 * 화면의 언어가 바뀌면 이런 조회를 다시 받는다. 키에 언어가 있는 조회는 언어마다 따로 캐시된다.
 */
export function isLocaleBoundKey(key: readonly unknown[]): boolean {
  const [path, query] = key;
  if (typeof path !== 'string' || !path.startsWith('/api/') || path.startsWith('/api/admin/')) {
    return false;
  }
  return !(typeof query === 'string' && new URLSearchParams(query).has('locale'));
}

/**
 * GET 요청 하나의 쿼리 옵션. `useQuery(apiQuery<Notice>('/api/public/notices/1'))`처럼 쓴다.
 * 키와 호출 주소가 어긋나지 않도록 둘을 한 함수에서 만든다.
 */
export function apiQuery<T>(url: string, client: ApiClient = api) {
  return queryOptions({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => client.get<T>(url, { signal }),
  });
}

/**
 * 조회의 실패로 화면을 오류 안내로 바꿔야 하는지. 입력란이 있는 화면은 `query.isError` 대신 이것을 본다.
 * 조회는 창으로 돌아오거나 연결이 돌아왔을 때 뒤에서 다시 받고, 그때 실패하면 받아 둔 내용이 있어도 `isError`가 된다.
 * 그것만 보고 화면을 바꾸면 쓰던 폼이 사라져 입력한 내용을 잃는다. 그래서 받아 둔 내용이 없거나, 이제 없거나 볼 수 없다고
 * 서버가 답했을 때만 참이다.
 *
 * ```tsx
 * if (post.isPending) return <LoadingState />;
 * if (isLoadFailed(post)) return <ErrorState error={post.error} onRetry={() => void post.refetch()} />;
 * ```
 */
export function isLoadFailed<Query extends { isError: boolean; data: unknown; error: unknown }>(
  query: Query,
): query is Extract<Query, { isError: true; data: undefined }> {
  return query.isError && (query.data === undefined || isNoLongerAvailable(query.error));
}

/** 초기 데이터 한 건: 어느 API 주소의 응답인지와 그 내용 */
export interface InitialDataEntry {
  url: string;
  data: unknown;
}

function isEntry(value: unknown): value is InitialDataEntry {
  return (
    typeof value === 'object' &&
    value !== null &&
    typeof (value as Record<string, unknown>)['url'] === 'string' &&
    'data' in value
  );
}

/**
 * 첫 HTML에 서버가 넣은 초기 데이터를 읽는다.
 * 형식: `<script type="application/json" id="kasl-data">{"queries":[{"url":"…","data":…}]}</script>`.
 * 없거나 깨져 있으면 빈 배열을 돌려준다(화면은 API를 불러 그리면 된다).
 */
export function readInitialData(root: Document = document): InitialDataEntry[] {
  const text = root.getElementById(INITIAL_DATA_ELEMENT_ID)?.textContent;
  if (!text) return [];
  try {
    const parsed = JSON.parse(text) as { queries?: unknown };
    return Array.isArray(parsed.queries) ? parsed.queries.filter(isEntry) : [];
  } catch {
    return [];
  }
}

/**
 * 초기 데이터를 쿼리 캐시에 넣는다.
 * TanStack Query는 기본 `staleTime`이 0이라 데이터만 넣으면 화면이 붙을 때 API를 다시 부른다.
 * 그래서 넣는 키마다 `staleTime`을 함께 지정한다.
 */
export function seedInitialData(
  client: QueryClient,
  entries: readonly InitialDataEntry[],
  staleTime: number = INITIAL_DATA_STALE_TIME,
): void {
  for (const entry of entries) {
    const key = apiKey(entry.url);
    client.setQueryDefaults(key, { staleTime });
    client.setQueryData(key, entry.data);
  }
}
