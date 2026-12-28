import { useBoardAdminT } from './messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { TextLink } from '../../admin/Button.tsx';
import { EmptyState, ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { apiKey } from '../../api/query.ts';
import { boardPath } from '../api.ts';
import { BOARDS_URL, type BoardAdmin, boardSettingsPath, useBoardAdminApi } from './api.ts';

/**
 * 게시판 설정 (`/board-settings`, 메뉴 `board-settings`). 게시판마다 공개 주소와 분류 수, 글 수를 보이고 설명과 분류의 편집으로 잇는다.
 *
 * 게시판의 추가·삭제와 이름·주소·순서는 여기서 바꾸지 않는다: 공개 메뉴와 함께 개발자가 사이트 설정에 정한다. 관리자가 이 화면에서
 * 찾다가 막히지 않게 누구에게 요청하는지를 머리말에 적는다. 사이트 설정에서 빠졌지만 글이 남은 게시판은 끝에 따로 표시한다.
 */
export function BoardSettingsListPage() {
  const t = useBoardAdminT();
  const api = useBoardAdminApi();
  const boards = useQuery({
    queryKey: apiKey(BOARDS_URL),
    queryFn: ({ signal }) => api.boards({ signal }),
  });

  const renderItem = (board: BoardAdmin) => (
    <span className="flex flex-wrap items-center gap-x-3 gap-y-1">
      <span className="flex min-w-40 flex-1 flex-col gap-1">
        <span className="flex flex-wrap items-center gap-2">
          <strong>{board.name}</strong>
          {!board.open && (
            <StatusBadge tone="warning">{t('kasl.board.settings.closed')}</StatusBadge>
          )}
        </span>
        <span className="text-text-muted break-all">
          {board.open
            ? t('kasl.board.settings.item.address', { path: boardPath(board.slug) })
            : t('kasl.board.settings.closed.body')}
        </span>
        <span className="text-text-muted">
          {t('kasl.board.settings.item.meta', {
            categories: board.categories.length,
            posts: board.postCount,
          })}
        </span>
      </span>
      <TextLink
        to={boardSettingsPath(board.id)}
        aria-label={t('kasl.board.settings.action.editOf', { name: board.name })}
      >
        {t('kasl.board.settings.action.edit')}
      </TextLink>
    </span>
  );

  if (boards.isPending) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('kasl.board.settings.title')}
        description={t('kasl.board.settings.description')}
      />
      {boards.isError && <ErrorState onRetry={() => void boards.refetch()} />}
      {boards.data?.length === 0 && (
        <EmptyState
          title={t('kasl.board.settings.empty')}
          description={t('kasl.board.settings.emptyBody')}
        />
      )}
      {boards.data !== undefined && boards.data.length > 0 && (
        <ol aria-label={t('kasl.board.settings.list.label')} className="flex flex-col gap-2">
          {boards.data.map((board) => (
            <li key={board.id} className="border-line-strong bg-surface rounded-card border p-2">
              {renderItem(board)}
            </li>
          ))}
        </ol>
      )}
    </>
  );
}
