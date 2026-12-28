import { useMemo } from 'react';
import type { ApiClient } from '../../api/client.ts';
import type { PageResponse, TrashedItem, TrashedType } from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';
import { listUrl } from '../content/list.tsx';

export const TRASH_URL = '/api/admin/trash';
export const TRASH_TYPES_URL = `${TRASH_URL}/types`;
export { TRASH_PATH } from './trash-path.ts';

/** 복구가 slug 충돌로 거부된 409의 `code`. 응답의 `slug`가 겹친 값이다 */
export const SLUG_CONFLICT = 'slug-conflict';

/** 복구할 때 코어가 받는 새 slug의 형식: 영문 소문자·숫자와 그 사이의 붙임표, 100자 이하 (`TrashOperations.restore`) */
export const RESTORE_SLUG = /^[a-z0-9]+(?:-[a-z0-9]+)*$/;
export const RESTORE_SLUG_MAX = 100;

/** 휴지통 목록의 주소. 쿼리 키와 호출이 같은 주소를 쓴다 */
export function trashUrl(type: string, page: number, size: number, locale = ''): string {
  return listUrl(TRASH_URL, { page, size }, { type, locale });
}

/**
 * 휴지통 API. 목록에는 이 관리자가 삭제 권한을 가진 종류의 글만 온다.
 * 복구는 그 글의 메뉴의 삭제 권한, 영구 삭제는 최고관리자만 할 수 있다.
 */
export function createTrashApi(client: ApiClient) {
  const item = (type: string, id: number) => `${TRASH_URL}/${encodeURIComponent(type)}/${id}`;
  return {
    /** 언어(`locale`)가 빈 값이면 모든 언어. 주면 언어가 없는 종류의 글은 빠진다 */
    list: (type: string, page: number, size: number, signal?: AbortSignal, locale = '') =>
      client.get<PageResponse<TrashedItem>>(
        trashUrl(type, page, size, locale),
        signal === undefined ? {} : { signal },
      ),
    /** 종류 필터: 이 관리자가 삭제 권한을 가진 종류와 휴지통에 든 글 수(글이 없는 종류도 온다) */
    types: (signal?: AbortSignal) =>
      client.get<TrashedType[]>(TRASH_TYPES_URL, signal === undefined ? {} : { signal }),
    /**
     * 복구한다. 글은 돌아오지만 다시 공개되지는 않는다. 같은 slug의 글이 그사이 생겼으면 409 `slug-conflict`이고,
     * 새 slug를 받아 `slug`와 함께 다시 부른다. 그 밖의 고유값 충돌은 409 `conflict`다.
     */
    restore: (type: string, id: number, slug?: string) =>
      slug === undefined
        ? client.post<undefined>(`${item(type, id)}/restore`)
        : client.post<undefined>(`${item(type, id)}/restore`, { slug }),
    /** 영구 삭제한다. 되돌릴 수 없다 */
    // 근거가 "기타"인 자동 삭제 보류가 걸린 글은 까닭을 함께 보낸다
    purge: (type: string, id: number, reason?: string) =>
      reason === undefined
        ? client.delete<undefined>(item(type, id))
        : client.request<undefined>('DELETE', item(type, id), { reason }),
  };
}

export type TrashApi = ReturnType<typeof createTrashApi>;

export function useTrashApi(): TrashApi {
  const { client } = useAuth();
  return useMemo(() => createTrashApi(client), [client]);
}
