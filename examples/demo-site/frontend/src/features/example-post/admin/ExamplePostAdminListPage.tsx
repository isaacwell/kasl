import {
  ADMIN_MAIN_ID,
  AdminForm,
  AiAssistBadge,
  FilterApplyButton,
  FilterBar,
  FilterBarControls,
  LocaleFilterField,
  DataTable,
  ErrorState,
  LinkButton,
  LoadingState,
  type MenuAction,
  MoveToTrashDialog,
  PageHeader,
  PublishStatusCell,
  TextField,
  TextLink,
  useRemovedRowFocus,
  openPublicPage,
  paginationOf,
  setLocaleFilter,
  useCan,
  useFilterDraft,
  useListLocales,
  useListParams,
  useNotify,
  useShowFailure,
  useKaslAdminT,
} from '@isaacwell/kasl/admin';
import { apiKey } from '@isaacwell/kasl/api';
import { formatDateTime, useLocale, useT } from '@isaacwell/kasl/headless';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type SyntheticEvent, useEffect, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';
import { i18n } from '../../../i18n.ts';
import { examplePostPublicPath } from '../api.ts';
// 공개 화면과 같은 날짜 표기다. 기능의 공개 진입 파일이 내보낸 것만 쓴다
import { ExamplePostEventDates } from '../index.ts';
import type { ExamplePostListItem } from '../types.ts';
import {
  EXAMPLE_POSTS_URL,
  EXAMPLE_POST_NEW_PATH,
  examplePostPath,
  examplePostPreviewPath,
  examplePostsUrl,
  useExamplePostApi,
} from './api.ts';

/**
 * 견본 게시물 목록 (게시물형). 검색어와 쪽, 한 쪽의 행 수는 주소 쿼리에 둔다(뒤로 가기와 편집에서 돌아오기에 같은 목록이 보인다).
 * 버튼은 권한에 따라 보인다: [새 글]은 `CREATE`, [휴지통으로]는 `DELETE`. 판단은 서버가 한다.
 */
export function ExamplePostAdminListPage() {
  const t = useT(i18n);
  const kaslT = useKaslAdminT();
  const locale = useLocale();
  const api = useExamplePostApi();
  const list = useListParams();
  const navigate = useNavigate();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const canCreate = useCan('example-post:CREATE');
  const canDelete = useCan('example-post:DELETE');
  /** 휴지통으로 옮길지 묻고 있는 글 */
  const [trashing, setTrashing] = useState<ExamplePostListItem | null>(null);
  const [busy, setBusy] = useState(false);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);

  // 언어 열과 언어 필터는 사이트 언어가 둘 이상이거나 꺼진 언어의 글이 있을 때만 보인다(한국어만 쓰는 사이트는 그대로)
  const locales = useListLocales();
  const [, setParams] = useSearchParams();
  const { draft, setDraft, willApply } = useFilterDraft(
    { locale: locales.current, q: list.q },
    `${locales.current}|${list.q}`,
  );

  const query = { page: list.page, size: list.size, q: list.q };
  const posts = useQuery({
    queryKey: apiKey(examplePostsUrl(query, locales.current)),
    queryFn: ({ signal }) => api.list(query, { signal }, locales.current),
    // 쪽을 넘기는 동안 앞 쪽을 그대로 보인다(표가 사라졌다 나타나지 않게)
    placeholderData: (previous) => previous,
  });

  // 마지막 쪽의 글이 모두 빠졌으면 앞 쪽으로 간다
  const { page, setPage } = list;
  const lastPage = posts.data?.totalPages ?? 0;
  useEffect(() => {
    if (lastPage > 0 && page > lastPage) setPage(lastPage);
  }, [lastPage, page, setPage]);

  // 필터와 검색어는 고르거나 적는 것만으로 바뀌지 않고 [적용]을 눌러야 함께 바뀐다 (KWCAG 7.2.1)
  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    const q = draft.q.trim();
    willApply(`${draft.locale}|${q}`);
    setParams((current) => {
      const next = new URLSearchParams(current);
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
      .remove(post.id)
      .then(
        async () => {
          await queryClient.invalidateQueries({ queryKey: [EXAMPLE_POSTS_URL] });
          setTrashing(null);
          notify(t('site.example-post.trashed', { title: post.title }));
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

  const rowActions = (post: ExamplePostListItem): MenuAction[] => [
    {
      id: 'edit',
      label: t('site.example-post.action.edit'),
      onSelect: () => void navigate(examplePostPath(post.id)),
    },
    {
      id: 'preview',
      label: t('site.example-post.action.preview'),
      onSelect: () => void navigate(examplePostPreviewPath(post.id)),
    },
    // 공개한 글은 홈페이지에서 실제 모습을 연다(새 창)
    ...(post.status === 'PUBLISHED'
      ? [
          {
            id: 'public',
            label: kaslT('kasl.content.publish.viewPublic.newWindow'),
            onSelect: () => {
              openPublicPage(locales.publicPath(examplePostPublicPath(post.id), post.locale));
            },
          },
        ]
      : []),
    ...(canDelete
      ? [
          {
            id: 'trash',
            label: t('site.example-post.action.trash'),
            onSelect: () => {
              setTrashing(post);
            },
          },
        ]
      : []),
  ];

  const newPost = canCreate && (
    <LinkButton to={EXAMPLE_POST_NEW_PATH} variant="primary">
      {t('site.example-post.new')}
    </LinkButton>
  );

  if (posts.isPending) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('site.example-post.title')}
        description={t('site.example-post.description')}
        actions={newPost}
      />
      <AdminForm
        role="search"
        aria-label={t('site.example-post.filter.form')}
        className="mb-4"
        onSubmit={applyFilter}
      >
        <FilterBar>
          {locales.shown && (
            <LocaleFilterField
              locales={locales}
              value={draft.locale}
              onChange={(next) => {
                setDraft((current) => ({ ...current, locale: next }));
              }}
            />
          )}
          <TextField
            label={t('site.example-post.search')}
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
      {posts.isError ? (
        <ErrorState onRetry={() => void posts.refetch()} />
      ) : (
        <DataTable
          busy={posts.isPlaceholderData}
          captionRef={listRef}
          caption={t('site.example-post.list.caption')}
          summary={t('site.example-post.list.summary', { total: posts.data.totalItems })}
          columns={[
            {
              id: 'title',
              header: t('site.example-post.field.title'),
              rowHeader: true,
              cell: (post) => (
                <span className="flex flex-wrap items-center gap-2">
                  <TextLink to={examplePostPath(post.id)} lang={post.locale}>
                    {post.title}
                  </TextLink>
                  <AiAssistBadge value={post.aiAssist} />
                </span>
              ),
            },
            {
              // 날짜와 장소를 한 열에 두어 제목 열이 좁아지지 않게 한다. 날짜 하나하나는 줄이 나뉘지 않는다
              id: 'event',
              header: t('site.example-post.event.datesAndVenue'),
              cell: (post) => (
                <span>
                  <ExamplePostEventDates startsOn={post.startsOn} endsOn={post.endsOn} />
                  <span className="block" lang={post.locale}>
                    {post.venue}
                  </span>
                </span>
              ),
            },
            {
              id: 'status',
              nowrap: true,
              header: t('site.example-post.column.status'),
              cell: (post) => (
                <PublishStatusCell status={post.status} scheduledAt={post.scheduledAt} />
              ),
            },
            ...(locales.shown
              ? [
                  {
                    id: 'locale',
                    nowrap: true,
                    header: t('site.example-post.field.locale'),
                    cell: (post: ExamplePostListItem) => locales.label(post.locale),
                  },
                ]
              : []),
            {
              id: 'updatedAt',
              nowrap: true,
              header: t('site.example-post.column.updatedAt'),
              cell: (post) => formatDateTime(post.updatedAt, locale),
            },
          ]}
          rows={posts.data.items}
          getRowId={(post) => String(post.id)}
          getRowName={(post) => post.title}
          rowActions={rowActions}
          empty={
            list.q === ''
              ? t('site.example-post.empty')
              : t('site.example-post.emptySearch', { q: list.q })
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
    </>
  );
}

/** 언어 태그(`en`)를 화면의 언어로 적은 이름("영어")으로 바꾼다 */
export function languageName(tag: string, displayLocale: string): string {
  return new Intl.DisplayNames([displayLocale], { type: 'language' }).of(tag) ?? tag;
}
