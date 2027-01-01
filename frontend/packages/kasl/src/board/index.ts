/*
 * `@isaacwell/kasl/board`: 기본 게시판(선택 모듈 `kasl-board`)의 **공개 화면**.
 * 관리자 화면은 `@isaacwell/kasl/board/admin`에 있다: 공개 번들에 관리자 코드가 섞이지 않게 진입점을 나눈다.
 */
export {
  type BoardClassNames,
  type BoardOptions,
  type BoardPostArticleProps,
  BoardPostArticle,
} from './BoardPublic.tsx';
export { createBoardRoutes } from './routes.tsx';
export {
  BOARD_PATH,
  BOARD_POST_PATH,
  boardPath,
  boardPostPath,
  boardPostUrl,
  boardPostsUrl,
  boardUrl,
  categoryOf,
} from './api.ts';
export {
  type BoardCategoryView,
  type BoardDocument,
  type BoardPostDetail,
  type BoardPostSummary,
  type BoardView,
} from './types.ts';
// 기본 게시판 공개 화면의 문구 (코어 공개 사전 + 이 모듈의 문구). 사이트의 배치가 이 모듈의 문구를 쓸 때도 이것을 쓴다
export { type BoardMessageKey, boardI18n, useBoardT } from './messages/index.ts';
