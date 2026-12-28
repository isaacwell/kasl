import { useShowFailure } from '../../admin/Failure.tsx';
import { useBoardAdminT } from './messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { AdminForm, SelectField, TextField } from '../../admin/AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { LinkButton, TextLink } from '../../admin/Button.tsx';
import { MoveToTrashDialog } from '../../admin/content/edit.tsx';
import { PublishStatusCell, useListParams } from '../../admin/content/list.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { Notice, useNotify } from '../../admin/Notice.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../../admin/parts.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import { AiAssistBadge } from '../../admin/translation/AiAssistBadge.tsx';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import type { MenuAction } from '../../headless/MenuButton.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import {
  BOARD_CHOICES_URL,
  BOARD_MENU,
  BOARD_POSTS_URL,
  BOARD_POST_NEW_PATH,
  type BoardPostAdminItem,
  boardPostAdminPath,
  boardPostPreviewPath,
  boardPostsAdminUrl,
  useBoardAdminApi,
} from './api.ts';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../../admin/FilterBar.tsx';
import { paginationOf } from '../../admin/paging.ts';
import { useFilterDraft } from '../../admin/filter-draft.ts';
import {
  LocaleFilterField,
  openPublicPage,
  setLocaleFilter,
  useListLocales,
} from '../../admin/content/locales.tsx';
import { boardPostPath } from '../api.ts';
import { useKaslAdminT } from '../../admin/messages/index.ts';

/** 게시판 필터의 "전체" */
const ALL = '';

/**
 * 게시글 목록 (`/board-posts`, 메뉴 `board`). 모든 게시판의 글을 한 화면에서 다루고 게시판으로 거른다.
 * 게시판 필터·검색어·쪽은 주소 쿼리에 둔다. 필터와 검색어는 고르거나 적는 것만으로 바뀌지 않고 [적용] 하나로 함께 바꾼다 (KWCAG 7.2.1).
 * [새 글]은 `CREATE`, [휴지통으로]는 `DELETE` 권한이 있을 때만 보인다.
 */
export function BoardPostListPage() {
  const t = useBoardAdminT();
  const kaslT = useKaslAdminT();
  const locale = useLocale();
  const api = useBoardAdminApi();
  const list = useListParams();
  const navigate = useNavigate();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canCreate = useCan(`${BOARD_MENU}:CREATE`);
  const canDelete = useCan(`${BOARD_MENU}:DELETE`);
  const [params, setParams] = useSearchParams();
  const boardParam = params.get('boardId') ?? ALL;
  const boardId = /^[0-9]{1,18}$/.test(boardParam) ? Number(boardParam) : null;
  const locales = useListLocales();
  const filter = { board: boardParam, locale: locales.current, q: list.q };
  const { draft, setDraft, willApply } = useFilterDraft(
    filter,
    `${filter.board}|${filter.locale}|${filter.q}`,
  );
  const [trashing, setTrashing] = useState<BoardPostAdminItem | null>(null);
  const [busy, setBusy] = useState(false);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);

  const query = { page: list.page, size: list.size, q: list.q };
  const posts = useQuery({
    queryKey: apiKey(boardPostsAdminUrl(query, boardId, locales.current)),
    queryFn: ({ signal }) => api.posts(query, boardId, { signal }, locales.current),
    placeholderData: (previous) => previous,
  });
  // 게시판 목록은 필터의 선택지다. 글의 조회 권한으로 받는다. 받지 못하면 필터 없이 전체만 본다
  const boards = useQuery({
    queryKey: apiKey(BOARD_CHOICES_URL),
    queryFn: ({ signal }) => api.boardChoices({ signal }),
    retry: false,
  });
  // 게시판·언어 목록이 늦게 오면 머리말 아래에 필터 폼이 생겨 검색 폼과 표를 민다: 첫 응답이 모두 온 뒤 한 번에
  // 보인다
  const settled = useFirstLoadsSettled(!posts.isPending);

  const { page, setPage } = list;
  const lastPage = posts.data?.totalPages ?? 0;
  useEffect(() => {
    if (lastPage > 0 && page > lastPage) setPage(lastPage);
  }, [lastPage, page, setPage]);

  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    const q = draft.q.trim();
    willApply(`${draft.board}|${draft.locale}|${q}`);
    setParams((current) => {
      const next = new URLSearchParams(current);
      if (draft.board === ALL) next.delete('boardId');
      else next.set('boardId', draft.board);
      setLocaleFilter(next, draft.locale);
      if (q === '') next.delete('q');
      else next.set('q', q);
      next.delete('page');
      return next;
    });
  };

  const moveToTrash = () => {
    if (trashing === null || busy) return;
    const post = trashing;
    setBusy(true);
    api
      .removePost(post.id)
      .then(
        async () => {
          await queryClient.invalidateQueries({ queryKey: [BOARD_POSTS_URL] });
          setTrashing(null);
          notify(t('kasl.board.post.trashed', { title: post.title }));
          focusList();
        },
        (error: unknown) => {
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
      });
  };

  /** 사이트 설정에서 빠진 게시판은 이름 뒤에 표시한다: 공개 상태여도 방문자에게 보이지 않는다 */
  const boardLabel = (name: string, open: boolean) =>
    open ? name : t('kasl.board.post.board.closed', { board: name });

  const publicAction = (post: BoardPostAdminItem): MenuAction[] => {
    const board = boards.data?.find((each) => each.id === post.boardId);
    if (post.status !== 'PUBLISHED' || board?.open !== true) return [];
    const href = locales.publicPath(boardPostPath(board.slug, post.id), post.locale);
    return [
      {
        id: 'public',
        label: kaslT('kasl.content.publish.viewPublic.newWindow'),
        onSelect: () => {
          openPublicPage(href);
        },
      },
    ];
  };

  const rowActions = (post: BoardPostAdminItem): MenuAction[] => [
    {
      id: 'edit',
      label: t('kasl.board.post.action.edit'),
      onSelect: () => void navigate(boardPostAdminPath(post.id)),
    },
    {
      id: 'preview',
      label: t('kasl.board.post.action.preview'),
      onSelect: () => void navigate(boardPostPreviewPath(post.id)),
    },
    // 공개한 글은 홈페이지에서 실제 모습을 연다(새 창)
    ...publicAction(post),
    ...(canDelete
      ? [
          {
            id: 'trash',
            label: t('kasl.board.post.action.trash'),
            onSelect: () => {
              setTrashing(post);
            },
          },
        ]
      : []),
  ];

  const newPost = canCreate && (
    <LinkButton
      to={boardId === null ? BOARD_POST_NEW_PATH : `${BOARD_POST_NEW_PATH}?boardId=${boardId}`}
      variant="primary"
    >
      {t('kasl.board.post.new')}
    </LinkButton>
  );
  if (posts.isPending) return <WhenSettled settled={false} />;
  const boardList = boards.data ?? [];
  // 게시판이 하나도 없으면 글을 쓸 수 없다: 누구에게 요청하는지 알린다
  const noBoards = boards.isSuccess && boardList.length === 0 && boardId === null;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.board.post.title')}
        description={t('kasl.board.post.description')}
        actions={newPost}
      />
      {noBoards && (
        <div className="mb-4">
          <Notice tone="info" title={t('kasl.board.post.boards.none.title')}>
            {t('kasl.board.post.boards.none.body')}
          </Notice>
        </div>
      )}
      <AdminForm
        role="search"
        aria-label={t('kasl.board.post.filter.form')}
        className="mb-4"
        onSubmit={applyFilter}
      >
        <FilterBar>
          {(boardList.length > 0 || boardId !== null) && (
            <SelectField
              label={t('kasl.board.post.filter.label')}
              value={draft.board}
              onChange={(board) => {
                setDraft((current) => ({ ...current, board }));
              }}
              options={[
                { value: ALL, label: t('kasl.board.post.filter.all') },
                ...boardList.map((board) => ({
                  value: String(board.id),
                  label: boardLabel(board.name, board.open),
                })),
                ...(boardId !== null && !boardList.some((board) => board.id === boardId)
                  ? [{ value: boardParam, label: t('kasl.board.post.filter.unknown') }]
                  : []),
              ]}
            />
          )}
          {locales.shown && (
            <LocaleFilterField
              locales={locales}
              value={draft.locale}
              onChange={(locale) => {
                setDraft((current) => ({ ...current, locale }));
              }}
            />
          )}
          <TextField
            label={t('kasl.board.post.search')}
            type="search"
            autoComplete="off"
            value={draft.q}
            onChange={(q) => {
              setDraft((current) => ({ ...current, q }));
            }}
          />
          <FilterBarControls>
            <FilterApplyButton />
          </FilterBarControls>
        </FilterBar>
      </AdminForm>
      {isLoadFailed(posts) ? (
        <ErrorState onRetry={() => void posts.refetch()} />
      ) : (
        <DataTable
          busy={posts.isPlaceholderData}
          captionRef={listRef}
          caption={t('kasl.board.post.list.caption')}
          summary={t('kasl.board.post.list.summary', { total: posts.data.totalItems })}
          columns={[
            {
              id: 'title',
              header: t('kasl.board.post.field.title'),
              rowHeader: true,
              cell: (post) => (
                <span className="flex flex-wrap items-center gap-2">
                  <TextLink to={boardPostAdminPath(post.id)} lang={post.locale}>
                    {post.title}
                  </TextLink>
                  {post.pinned && (
                    <StatusBadge tone="info">{t('kasl.board.post.pinned')}</StatusBadge>
                  )}
                  <AiAssistBadge value={post.aiAssist} />
                </span>
              ),
            },
            {
              id: 'board',
              header: t('kasl.board.post.field.board'),
              cell: (post) =>
                post.category === null
                  ? boardLabel(post.boardName, post.boardOpen)
                  : t('kasl.board.post.boardAndCategory', {
                      board: boardLabel(post.boardName, post.boardOpen),
                      category: post.category.name,
                    }),
            },
            ...(locales.shown
              ? [
                  {
                    id: 'locale',
                    nowrap: true,
                    header: t('kasl.content.locale.column'),
                    cell: (post: BoardPostAdminItem) => locales.label(post.locale),
                  },
                ]
              : []),
            {
              id: 'status',
              nowrap: true,
              header: t('kasl.board.post.column.status'),
              cell: (post) => (
                <PublishStatusCell status={post.status} scheduledAt={post.scheduledAt} />
              ),
            },
            {
              id: 'updatedAt',
              nowrap: true,
              header: t('kasl.board.post.column.updatedAt'),
              cell: (post) => formatDateTime(post.updatedAt, locale),
            },
          ]}
          rows={posts.data.items}
          getRowId={(post) => String(post.id)}
          getRowName={(post) => post.title}
          rowActions={rowActions}
          empty={
            list.q !== ''
              ? t('kasl.board.post.emptySearch', { q: list.q })
              : noBoards
                ? t('kasl.board.post.empty.noBoards')
                : t('kasl.board.post.empty')
          }
          pagination={paginationOf(list, posts.data)}
        />
      )}
      <MoveToTrashDialog
        open={trashing !== null}
        name={trashing?.title ?? ''}
        busy={busy}
        onConfirm={moveToTrash}
        onCancel={() => {
          if (!busy) setTrashing(null);
        }}
      />
    </WhenSettled>
  );
}
