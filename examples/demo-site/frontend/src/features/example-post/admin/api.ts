import { type ListQuery, type PublishStatusRequest, listUrl, useAuth } from '@isaacwell/kasl/admin';
import type { ApiClient, PageResponse, RequestOptions } from '@isaacwell/kasl/api';
import { useMemo } from 'react';
import type {
  ExamplePost,
  ExamplePostListItem,
  ExamplePostRequest,
  ExamplePostView,
} from '../types.ts';

/** 관리자 화면의 주소(관리자 주소 아래). 미리보기는 `/preview/<기능>/<id>`다 (`docs/recipes/admin-screen.md` "미리보기") */
export const EXAMPLE_POSTS_PATH = '/example-posts';
export const EXAMPLE_POST_NEW_PATH = `${EXAMPLE_POSTS_PATH}/new`;
export const examplePostPath = (id: number) => `${EXAMPLE_POSTS_PATH}/${id}`;
export const examplePostPreviewPath = (id: number) => `/preview/example-post/${id}`;

/** 관리자 API의 주소 (`ExamplePostAdminController.BASE`) */
export const EXAMPLE_POSTS_URL = '/api/admin/example-posts';

/** 목록 API의 주소. 쿼리 키(`apiKey`)와 호출이 같은 주소를 쓴다. 언어(`locale`)가 빈 값이면 모든 언어다 */
export const examplePostsUrl = (query: ListQuery, locale = '') =>
  listUrl(EXAMPLE_POSTS_URL, query, { locale });
export const examplePostUrl = (id: number) => `${EXAMPLE_POSTS_URL}/${id}`;
export const examplePostPreviewUrl = (id: number) => `${examplePostUrl(id)}/preview`;

/** 견본 게시물의 관리자 API. 권한은 메뉴 `example-post`의 동작으로 서버가 검사한다 */
export function createExamplePostApi(client: ApiClient) {
  return {
    /** 언어(`locale`)가 빈 값이면 모든 언어의 글이다. 사이트 언어에서 꺼진 언어도 거를 수 있다 */
    list: (query: ListQuery, options?: RequestOptions, locale = '') =>
      client.get<PageResponse<ExamplePostListItem>>(examplePostsUrl(query, locale), options),
    get: (id: number, options?: RequestOptions) =>
      client.get<ExamplePost>(examplePostUrl(id), options),
    /** 공개 상세와 같은 모양. 이미지·첨부의 주소는 서명된 임시 주소다 */
    preview: (id: number, options?: RequestOptions) =>
      client.get<ExamplePostView>(examplePostPreviewUrl(id), options),
    /** 등록한다. 새 글은 임시 상태다 */
    create: (request: ExamplePostRequest) => client.post<ExamplePost>(EXAMPLE_POSTS_URL, request),
    /** 수정한다. 화면이 읽은 `version`과 지금이 다르면 409 */
    update: (id: number, request: ExamplePostRequest) =>
      client.put<ExamplePost>(examplePostUrl(id), request),
    changeStatus: (id: number, request: PublishStatusRequest) =>
      client.post<ExamplePost>(`${examplePostUrl(id)}/status`, request),
    /** 휴지통으로 옮긴다. 복구와 영구 삭제는 코어의 휴지통 화면이 한다 */
    remove: (id: number) => client.delete<undefined>(examplePostUrl(id)),
  };
}

/** 이 화면의 API 클라이언트(재인증·세션 종료 처리를 함께 받는다)로 만든 API */
export function useExamplePostApi() {
  const { client } = useAuth();
  return useMemo(() => createExamplePostApi(client), [client]);
}
