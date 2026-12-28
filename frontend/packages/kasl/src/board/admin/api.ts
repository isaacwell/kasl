import { useMemo } from 'react';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { PageResponse } from '../../api/types.ts';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import { type ListQuery, listUrl } from '../../admin/content/list.tsx';
import type { PublishStatusRequest } from '../../admin/content/types.ts';
import type { components } from '../generated/schema.ts';
import type { BoardPostDetail } from '../types.ts';

type Schemas = components['schemas'];

/** 서버의 메뉴 키 (`BoardFeature.MENU`, `SETTINGS_MENU`). 글의 권한과 게시판 설정(설명과 분류)의 권한이 따로다 */
export const BOARD_MENU = 'board';
export const BOARD_SETTINGS_MENU = 'board-settings';
/** 번역 묶음과 휴지통에서 쓰는 종류 이름 (`BoardFeature.POST_TYPE`) */
export const BOARD_POST_TYPE = 'board-post';

/** 관리자 화면의 주소(관리자 주소 아래) */
export const BOARD_SETTINGS_PATH = '/board-settings';
export const boardSettingsPath = (id: number) => `${BOARD_SETTINGS_PATH}/${id}`;
export const BOARD_POSTS_PATH = '/board-posts';
export const BOARD_POST_NEW_PATH = `${BOARD_POSTS_PATH}/new`;
export const boardPostAdminPath = (id: number) => `${BOARD_POSTS_PATH}/${id}`;
export const boardPostPreviewPath = (id: number) => `/preview/board-post/${id}`;

/** 관리자 API의 주소 (`BoardAdminController.BASE`, `BoardPostAdminController.BASE`) */
export const BOARDS_URL = '/api/admin/boards';
export const BOARD_POSTS_URL = '/api/admin/board-posts';
/** 글을 쓰는 화면이 고를 게시판과 분류. 게시판 설정의 권한이 아니라 글의 조회 권한(`board:VIEW`)으로 받는다 */
export const BOARD_CHOICES_URL = `${BOARD_POSTS_URL}/boards`;
export const boardAdminUrl = (id: number) => `${BOARDS_URL}/${id}`;
export const boardPostAdminUrl = (id: number) => `${BOARD_POSTS_URL}/${id}`;
export const boardPostPreviewUrl = (id: number) => `${boardPostAdminUrl(id)}/preview`;
/** 게시글 목록의 주소. 언어(`locale`)가 빈 값이면 모든 언어다 */
export const boardPostsAdminUrl = (query: ListQuery, boardId: number | null, locale = '') =>
  listUrl(BOARD_POSTS_URL, query, {
    boardId: boardId === null ? undefined : String(boardId),
    locale: locale === '' ? undefined : locale,
  });

/**
 * 게시판의 관리용 모습 (`BoardAdminView`). 이름과 주소는 사이트 설정의 값이라 읽기만 한다. `open`이 거짓이면 사이트 설정에서 빠진
 * 게시판이고 글이 방문자에게 보이지 않는다. `postCount`는 이 게시판의 글 수(휴지통의 글 제외)다
 */
export type BoardAdmin = Schemas['BoardAdminView'];

/**
 * 관리용 분류 (`BoardCategoryAdminView`). `name`은 기본 언어 이름, `names`는 다른 언어의 이름(넣은 언어만),
 * `postCount`는 그 분류의 글 수(휴지통의 글 제외)다
 */
export type BoardCategoryAdmin = Schemas['BoardCategoryAdminView'];

/** 지울 분류와 그 분류의 글을 옮길 분류(`moveTo`, 없으면 분류 없음). 글이 있는 분류는 꼭 보낸다 */
export type BoardCategoryRemoval = Schemas['BoardCategoryRemovalRequest'];

/** 글을 쓰는 화면이 고르는 게시판 (`GET /api/admin/board-posts/boards`). `open`이 거짓이면 새 글을 넣거나 글을 공개할 수 없다 */
export type BoardChoice = Schemas['BoardChoice'];

/** 게시판 수정 요청 (`BoardRequest`): 설명과 분류. `categories`의 순서가 분류의 순서이고, 목록에 없는 분류는 지워진다 */
export type BoardRequest = Schemas['BoardRequest'];

/** 관리자 목록의 한 줄 (`BoardPostAdminItem`) */
export type BoardPostAdminItem = Schemas['BoardPostAdminItem'];

/** 관리자 상세: 편집 화면에 넣는 값 (`BoardPostAdminDetail`). 공개 상태 부품이 읽는 값(`PublishState`)을 갖는다 */
export type BoardPostAdmin = Schemas['BoardPostAdminDetail'];

/**
 * 게시글 등록·수정 요청 (`BoardPostRequest`). `locale`은 등록할 때만, `version`은 수정할 때만 본다.
 * `aiAssist`는 AI가 만든 제안을 받아 저장하는 요청이면 `WRITING`이고 보내지 않으면 그대로 둔다
 */
export type BoardPostRequest = Schemas['BoardPostRequest'];

/**
 * 기본 게시판의 관리자 API. 게시판의 설명과 분류는 메뉴 `board-settings`, 글은 메뉴 `board`의 동작으로 서버가 검사한다.
 */
export function createBoardAdminApi(client: ApiClient) {
  return {
    boards: (options?: RequestOptions) => client.get<BoardAdmin[]>(BOARDS_URL, options),
    board: (id: number, options?: RequestOptions) =>
      client.get<BoardAdmin>(boardAdminUrl(id), options),
    updateBoard: (id: number, request: BoardRequest) =>
      client.put<BoardAdmin>(boardAdminUrl(id), request),

    /** 글의 화면(목록의 필터, 편집의 게시판·분류 칸)이 고를 게시판. 순서대로 온다 */
    boardChoices: (options?: RequestOptions) =>
      client.get<BoardChoice[]>(BOARD_CHOICES_URL, options),
    /** 언어(`locale`)가 빈 값이면 모든 언어의 글이다. 사이트 언어에서 꺼진 언어도 거를 수 있다 */
    posts: (query: ListQuery, boardId: number | null, options?: RequestOptions, locale = '') =>
      client.get<PageResponse<BoardPostAdminItem>>(
        boardPostsAdminUrl(query, boardId, locale),
        options,
      ),
    post: (id: number, options?: RequestOptions) =>
      client.get<BoardPostAdmin>(boardPostAdminUrl(id), options),
    /** 공개 상세와 같은 모양. 이미지·첨부의 주소는 서명된 임시 주소다 */
    previewPost: (id: number, options?: RequestOptions) =>
      client.get<BoardPostDetail>(boardPostPreviewUrl(id), options),
    createPost: (request: BoardPostRequest) =>
      client.post<BoardPostAdmin>(BOARD_POSTS_URL, request),
    updatePost: (id: number, request: BoardPostRequest) =>
      client.put<BoardPostAdmin>(boardPostAdminUrl(id), request),
    changePostStatus: (id: number, request: PublishStatusRequest) =>
      client.post<BoardPostAdmin>(`${boardPostAdminUrl(id)}/status`, request),
    /** 휴지통으로 옮긴다. 복구와 영구 삭제는 코어의 휴지통 화면이 한다 */
    removePost: (id: number) => client.delete<undefined>(boardPostAdminUrl(id)),
  };
}

export type BoardAdminApi = ReturnType<typeof createBoardAdminApi>;

export function useBoardAdminApi(): BoardAdminApi {
  const { client } = useAuth();
  return useMemo(() => createBoardAdminApi(client), [client]);
}
