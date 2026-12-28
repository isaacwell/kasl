/*
 * `@isaacwell/kasl/board/admin`: 기본 게시판(선택 모듈 `kasl-board`)의 관리자 화면.
 * 사이트의 관리자 진입 파일이 `createBoardAdmin()`이 돌려준 메뉴와 라우트를 한 줄씩 등록한다:
 *
 * ```ts
 * const board = createBoardAdmin({ locales: siteConfig.i18n.locales });
 * createAdminApp({
 *   nav: [...board.nav, …],
 *   routes: [...board.routes, …],
 *   translations: [...board.translations, …],
 * }).mount();
 * ```
 */
import { boardAdminI18n } from './messages/index.ts';
import { createElement } from 'react';
import type { AdminNavItem } from '../../admin/AdminLayout.tsx';
import type { TranslationType } from '../../admin/extensions.tsx';
import { type AdminRoute, dataTitle } from '../../routing/routes.ts';
import type { BoardPostDetail } from '../types.ts';
import {
  BOARD_MENU,
  BOARD_POSTS_PATH,
  BOARD_POST_NEW_PATH,
  BOARD_POST_TYPE,
  BOARD_SETTINGS_MENU,
  BOARD_SETTINGS_PATH,
  boardPostAdminPath,
  boardPostPreviewUrl,
} from './api.ts';
import { BoardPostEditPage } from './BoardPostEditPage.tsx';
import { BoardPostListPage } from './BoardPostListPage.tsx';
import { BoardPostPreviewPage } from './BoardPostPreviewPage.tsx';
import { BoardSettingsEditPage } from './BoardSettingsEditPage.tsx';
import { BoardSettingsListPage } from './BoardSettingsListPage.tsx';

export interface BoardAdminOptions {
  /**
   * 사이트의 언어(`siteConfig.i18n.locales`, 첫 번째가 기본 언어). 새 글의 언어를 고르는 칸과 게시판 편집의 언어 탭에
   * 쓴다. 기본은 한국어 하나
   */
  locales?: readonly string[];
}

export interface BoardAdminModule {
  /** 관리자 메뉴 항목. 이름·구역·순서는 서버의 메뉴 등록(`board`, `board-settings`)을 따른다 */
  nav: AdminNavItem[];
  routes: AdminRoute[];
  /** "번역 만들기"가 아는 종류(게시글). `createAdminApp({ translations })`에 넘긴다 */
  translations: TranslationType[];
}

/**
 * 기본 게시판의 관리자 메뉴와 라우트를 만든다. 글은 메뉴 `board`, 게시판의 설명과 분류는 메뉴 `board-settings`의 권한으로 열린다.
 * 화면: 게시글 목록(`/board-posts`)·만들기·편집·미리보기(`/preview/board-post/:id`), 게시판 설정(`/board-settings`)·편집.
 * 게시판의 추가·삭제와 주소·이름·순서는 화면이 없다: 사이트 설정(`kasl.board.boards`)이 정한다.
 */
export function createBoardAdmin(options: BoardAdminOptions = {}): BoardAdminModule {
  const locales = options.locales ?? ['ko'];
  const PostEdit = () => createElement(BoardPostEditPage, { locales });
  const SettingsEdit = () => createElement(BoardSettingsEditPage, { locales });
  return {
    translations: [
      {
        type: BOARD_POST_TYPE,
        label: boardAdminI18n.text('kasl.board.post.kind'),
        editPath: boardPostAdminPath,
      },
    ],
    nav: [
      {
        to: BOARD_POSTS_PATH,
        label: boardAdminI18n.text('kasl.board.post.title'),
        description: boardAdminI18n.text('kasl.board.post.menuHint'),
        menu: BOARD_MENU,
      },
      {
        to: BOARD_SETTINGS_PATH,
        label: boardAdminI18n.text('kasl.board.settings.title'),
        description: boardAdminI18n.text('kasl.board.settings.menuHint'),
        menu: BOARD_SETTINGS_MENU,
      },
    ],
    routes: [
      {
        path: BOARD_POSTS_PATH,
        page: BoardPostListPage,
        title: boardAdminI18n.text('kasl.board.post.title'),
        menu: BOARD_MENU,
      },
      {
        path: BOARD_POST_NEW_PATH,
        page: PostEdit,
        title: boardAdminI18n.text('kasl.board.post.new'),
        menu: BOARD_MENU,
      },
      {
        path: `${BOARD_POSTS_PATH}/:id`,
        page: PostEdit,
        title: boardAdminI18n.text('kasl.board.post.edit'),
        menu: BOARD_MENU,
      },
      {
        // 미리보기의 제목은 글의 제목이다(화면의 <h1>과 같다)
        path: '/preview/board-post/:id',
        page: BoardPostPreviewPage,
        title: dataTitle<BoardPostDetail>({
          api: (params) => boardPostPreviewUrl(Number(params['id'])),
          from: (post, locale) =>
            boardAdminI18n.t(locale, 'kasl.board.post.previewOf', { title: post.title }),
        }),
        menu: BOARD_MENU,
      },
      {
        path: BOARD_SETTINGS_PATH,
        page: BoardSettingsListPage,
        title: boardAdminI18n.text('kasl.board.settings.title'),
        menu: BOARD_SETTINGS_MENU,
      },
      {
        path: `${BOARD_SETTINGS_PATH}/:id`,
        page: SettingsEdit,
        title: boardAdminI18n.text('kasl.board.settings.edit'),
        menu: BOARD_SETTINGS_MENU,
      },
    ],
  };
}

export {
  type BoardAdminApi,
  type BoardPostAdmin,
  type BoardPostAdminItem,
  type BoardPostRequest,
  type BoardRequest,
  BOARD_MENU,
  BOARD_POSTS_PATH,
  BOARD_POST_TYPE,
  BOARD_SETTINGS_MENU,
  BOARD_SETTINGS_PATH,
  boardPostAdminPath,
  boardSettingsPath,
  createBoardAdminApi,
  useBoardAdminApi,
} from './api.ts';
export { BoardPostEditPage } from './BoardPostEditPage.tsx';
export { BoardPostListPage } from './BoardPostListPage.tsx';
export { BoardPostPreviewPage } from './BoardPostPreviewPage.tsx';
export { BoardSettingsEditPage } from './BoardSettingsEditPage.tsx';
export { BoardSettingsListPage } from './BoardSettingsListPage.tsx';
// 기본 게시판 관리자 화면의 문구 (코어 공개·관리자 사전 + 이 모듈의 공개·관리자 문구)
export { type BoardAdminMessageKey, boardAdminI18n, useBoardAdminT } from './messages/index.ts';
