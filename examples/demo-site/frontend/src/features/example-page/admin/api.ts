import { useAuth } from '@isaacwell/kasl/admin';
import type { ApiClient, RequestOptions } from '@isaacwell/kasl/api';
import { useMemo } from 'react';
import type { ExamplePage, ExamplePageRequest } from '../types.ts';

/** 관리자 화면의 주소(관리자 주소 아래). 언어판은 쿼리 `?locale=`로 고른다 */
export const EXAMPLE_PAGE_PATH = '/example-page';

/** 관리자 API의 주소 (`ExamplePageAdminController.BASE`). 레코드가 하나라 주소에 id가 없다 */
export const EXAMPLE_PAGE_URL = '/api/admin/example-page';
/** 그 언어판을 읽는 주소 */
export const examplePageUrl = (locale: string) =>
  `${EXAMPLE_PAGE_URL}?locale=${encodeURIComponent(locale)}`;

/** 견본 페이지의 관리자 API. 권한은 메뉴 `example-page`의 동작(`VIEW`, `UPDATE`)으로 서버가 검사한다 */
export function createExamplePageApi(client: ApiClient) {
  return {
    /** 그 언어판. 아직 저장한 적이 없으면 빈 값과 `version: null`이 온다 */
    get: (locale: string, options?: RequestOptions) =>
      client.get<ExamplePage>(examplePageUrl(locale), options),
    /** 저장한다(바로 공개된다). 처음 저장이면 `version` 없이 보낸다. 화면이 읽은 것과 지금이 다르면 409 */
    save: (request: ExamplePageRequest) => client.put<ExamplePage>(EXAMPLE_PAGE_URL, request),
  };
}

/** 이 화면의 API 클라이언트(재인증·세션 종료 처리를 함께 받는다)로 만든 API */
export function useExamplePageApi() {
  const { client } = useAuth();
  return useMemo(() => createExamplePageApi(client), [client]);
}
