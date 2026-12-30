import type { SiteModule } from '../site/define.ts';
import { fieldErrorClass, sharedPageClassNames } from '../site-ui/classes.ts';
import {
  LoadFailed,
  Loading,
  NotFoundPage,
  primaryButtonClass,
  inputClass,
} from '../site-ui/parts.tsx';
import { PAGINATION_CLASS_NAMES } from '../ui/pagination.tsx';
import type { BoardClassNames, BoardOptions } from './BoardPublic.tsx';
import { createBoardRoutes } from './routes.tsx';

/*
 * `@isaacwell/kasl/board/site`: 기본 게시판(선택 모듈 `kasl-board`)의 사이트 묶음.
 * `defineSite({ modules: [board()] })`로 넣으면 공개 라우트(`/boards/:slug`, `/boards/:slug/:id`)가 기본 모양으로 붙고,
 * 관리자 화면(게시글, 게시판 설정)과 "번역 만들기"의 게시글 종류는 관리자 진입 파일이 `@isaacwell/kasl/board/admin`에서 불러온다.
 * 백엔드 `build.gradle.kts`에 `kasl-board` 의존성이 함께 있어야 한다(`checkKaslModules`).
 */

/** 기본 게시판(`/boards/:slug`, `/boards/:slug/:id`) */
export const boardClassNames: BoardClassNames = {
  ...sharedPageClassNames,
  lead: 'text-text-muted text-lg',
  categories: 'mb-4',
  categoryList: 'flex flex-wrap gap-1',
  // 지금 고른 분류는 색이 아니라 굵기와 테두리로 알린다 (KWCAG 5.4.1)
  categoryLink:
    'rounded-control inline-flex min-h-10 items-center px-3 underline-offset-4 hover:underline aria-[current=true]:border-primary aria-[current=true]:border-2 aria-[current=true]:font-bold',
  // 격자: 레이블, 칸, 오류가 첫 열의 세 줄이고 [검색]은 칸과 같은 줄이다. 오류가 보여도 버튼이 칸에서 어긋나지 않는다
  search: 'mb-6 grid search-row-cols gap-x-2 gap-y-1',
  searchField: 'contents *:col-start-1',
  searchInput: inputClass,
  searchButton: `${primaryButtonClass} col-start-2 row-start-2`,
  error: fieldErrorClass,
  total: 'text-text-muted mb-4',
  list: 'border-line divide-line divide-y border-y',
  item: 'flex flex-wrap items-baseline justify-between gap-x-4 py-3',
  itemLink: 'inline-block min-h-6 text-lg underline-offset-4 hover:underline',
  badge: 'font-bold',
  date: 'text-text-muted',
  // 쪽 이동은 관리자 목록 표와 같은 모양이다
  pagination: { ...PAGINATION_CLASS_NAMES, nav: 'mt-8' },
  body: 'max-w-prose',
  attachments: 'border-line mt-8 border-t pt-6',
  attachmentsTitle: 'mb-2 text-xl font-bold',
  attachmentList: 'flex list-disc flex-col gap-1 ps-6',
};

/** `board()`의 옵션: 기본 화면을 사이트의 것으로 바꾼다 */
export type BoardSiteOptions = Partial<BoardOptions>;

/** 기본 게시판의 사이트 묶음 */
export function board(options: BoardSiteOptions = {}): SiteModule {
  return {
    id: 'board',
    routes: createBoardRoutes({
      loading: options.loading ?? Loading,
      failed: options.failed ?? LoadFailed,
      notFound: options.notFound ?? NotFoundPage,
      classNames: options.classNames ?? boardClassNames,
    }),
  };
}
