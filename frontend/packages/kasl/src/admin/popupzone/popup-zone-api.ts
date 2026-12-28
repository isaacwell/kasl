import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type {
  PopupZoneItemRequest,
  PopupZoneItemView,
  PopupZonePlacementValue,
} from '../../api/types.ts';
import { useAuth } from '../auth/AuthProvider.tsx';

/** 서버에 등록된 메뉴 키 (`PopupZone.TYPE`). 화면과 권한을 이 키로 묶는다 */
export const POPUP_ZONE_MENU = 'popup-zone';

/** 관리자 화면의 주소(관리자 주소 아래) */
export const POPUP_ZONE_PATH = '/popup-zone';
export const POPUP_ZONE_NEW_PATH = `${POPUP_ZONE_PATH}/new`;
export const popupZoneItemPath = (id: number) => `${POPUP_ZONE_PATH}/${id}`;

/** 관리자 API의 주소 (`PopupZoneAdminController.BASE`) */
export const POPUP_ZONE_ITEMS_URL = '/api/admin/popup-zone-items';
/** 이 사이트의 화면에 있는 팝업존 자리 */
export const POPUP_ZONE_PLACEMENTS_URL = `${POPUP_ZONE_ITEMS_URL}/placements`;
export const popupZoneItemUrl = (id: number) => `${POPUP_ZONE_ITEMS_URL}/${id}`;

/** 팝업존 관리 API. 정렬 목록형 기능의 표준 모양이다. 권한은 메뉴 `popup-zone`의 동작으로 서버가 검사한다 */
export function createPopupZoneApi(client: ApiClient) {
  return {
    /** 공지 전부(예정, 게시 중, 종료), 순서대로 */
    list: (options?: RequestOptions) =>
      client.get<PopupZoneItemView[]>(POPUP_ZONE_ITEMS_URL, options),
    /** 이 사이트의 화면에 있는 자리(서버 설정 `kasl.popup-zone.placements`) */
    placements: (options?: RequestOptions) =>
      client.get<PopupZonePlacementValue[]>(POPUP_ZONE_PLACEMENTS_URL, options),
    get: (id: number, options?: RequestOptions) =>
      client.get<PopupZoneItemView>(popupZoneItemUrl(id), options),
    create: (request: PopupZoneItemRequest) =>
      client.post<PopupZoneItemView>(POPUP_ZONE_ITEMS_URL, request),
    /** 수정한다. 화면이 읽은 `version`과 지금이 다르면 409 */
    update: (id: number, request: PopupZoneItemRequest) =>
      client.put<PopupZoneItemView>(popupZoneItemUrl(id), request),
    /** 순서를 바꾼다. 지금 있는 공지의 id를 빠짐없이 한 번씩 담는다 */
    reorder: (ids: readonly number[]) =>
      client.put<PopupZoneItemView[]>(`${POPUP_ZONE_ITEMS_URL}/order`, { ids }),
    /** 휴지통으로 옮긴다. 복구와 영구 삭제는 휴지통 화면이 한다 */
    remove: (id: number) => client.delete<undefined>(popupZoneItemUrl(id)),
  };
}

/** 이 화면의 API 클라이언트(재인증·세션 종료 처리를 함께 받는다)로 만든 API */
export function usePopupZoneApi() {
  const { client } = useAuth();
  return useMemo(() => createPopupZoneApi(client), [client]);
}
