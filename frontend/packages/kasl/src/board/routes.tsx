import { type PublicRoute, dataTitle } from '../routing/routes.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import { BOARD_PATH, BOARD_POST_PATH, boardPostUrl, boardUrl } from './api.ts';
import type { BoardOptions } from './BoardPublic.tsx';
import type { BoardPostDetail, BoardView } from './types.ts';

/**
 * 기본 게시판의 공개 라우트 둘(`/boards/:slug`, `/boards/:slug/:id`)을 만든다. 사이트의 공개 라우트 목록에 펼쳐 넣는다.
 * 둘 다 데이터 페이지(`render: 'server'`)이고 제목은 서버의 것과 같다(게시판 이름, 글 제목).
 */
export function createBoardRoutes(options: BoardOptions): PublicRoute[] {
  const List = lazyPage(async () => {
    const { BoardListPage } = await import('./BoardPublic.tsx');
    return () => <BoardListPage {...options} />;
  }, options.loading);
  const Post = lazyPage(async () => {
    const { BoardPostPage } = await import('./BoardPublic.tsx');
    return () => <BoardPostPage {...options} />;
  }, options.loading);
  return [
    {
      path: BOARD_PATH,
      page: List,
      render: 'server',
      title: dataTitle<BoardView>({
        api: (params) => boardUrl(params['slug']),
        from: (board) => board.name,
      }),
    },
    {
      path: BOARD_POST_PATH,
      page: Post,
      render: 'server',
      title: dataTitle<BoardPostDetail>({
        api: (params) => {
          const id = params['id'];
          return boardPostUrl(id !== undefined && /^[0-9]{1,18}$/.test(id) ? Number(id) : id);
        },
        from: (post) => post.title,
      }),
    },
  ];
}
