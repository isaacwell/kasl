import { useAuth } from '@isaacwell/kasl/admin';
import type { ApiClient, RequestOptions } from '@isaacwell/kasl/api';
import { useMemo } from 'react';
import type { ExampleOrderedItem, ExampleOrderedRequest } from '../types.ts';

/** 관리자 화면의 주소(관리자 주소 아래) */
export const EXAMPLE_ORDERED_PATH = '/example-ordered-items';
export const EXAMPLE_ORDERED_NEW_PATH = `${EXAMPLE_ORDERED_PATH}/new`;
export const exampleOrderedPath = (id: number) => `${EXAMPLE_ORDERED_PATH}/${id}`;

/** 관리자 API의 주소 (`ExampleOrderedAdminController.BASE`) */
export const EXAMPLE_ORDERED_URL = '/api/admin/example-ordered-items';
export const exampleOrderedUrl = (id: number) => `${EXAMPLE_ORDERED_URL}/${id}`;

/** 견본 정렬 항목의 관리자 API. 권한은 메뉴 `example-ordered`의 동작으로 서버가 검사한다 */
export function createExampleOrderedApi(client: ApiClient) {
  return {
    /** 순서대로 놓인 전부. 쪽을 나누지 않는다 */
    list: (options?: RequestOptions) =>
      client.get<ExampleOrderedItem[]>(EXAMPLE_ORDERED_URL, options),
    get: (id: number, options?: RequestOptions) =>
      client.get<ExampleOrderedItem>(exampleOrderedUrl(id), options),
    /** 등록한다. 새 항목은 맨 끝에 놓인다 */
    create: (request: ExampleOrderedRequest) =>
      client.post<ExampleOrderedItem>(EXAMPLE_ORDERED_URL, request),
    /** 수정한다. 화면이 읽은 `version`과 지금이 다르면 409 */
    update: (id: number, request: ExampleOrderedRequest) =>
      client.put<ExampleOrderedItem>(exampleOrderedUrl(id), request),
    /** 순서를 바꾼다. 지금 있는 항목의 id를 빠짐없이 한 번씩 담는다(요청 전에 목록이 달라졌으면 400) */
    reorder: (ids: number[]) =>
      client.put<ExampleOrderedItem[]>(`${EXAMPLE_ORDERED_URL}/order`, { ids }),
    /** 휴지통으로 옮긴다. 복구와 영구 삭제는 코어의 휴지통 화면이 한다 */
    remove: (id: number) => client.delete<undefined>(exampleOrderedUrl(id)),
  };
}

/** 이 화면의 API 클라이언트(재인증·세션 종료 처리를 함께 받는다)로 만든 API */
export function useExampleOrderedApi() {
  const { client } = useAuth();
  return useMemo(() => createExampleOrderedApi(client), [client]);
}
