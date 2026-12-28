import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useEffect, useId, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router';
import { hasProblemCode, isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import type { TrashedItem } from '../../api/types.ts';
import { focusByCode, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import type { MenuAction } from '../../headless/MenuButton.tsx';
import { formatDate, formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { AdminDialog, ConfirmDialog, ReasonDialog, useCloseGuard } from '../AdminDialog.tsx';
import { AdminForm, SelectField, TextField } from '../AdminForm.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { Button, LinkButton } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { RETENTION_HOLDS_PATH } from '../retention/retention-api.ts';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  RESTORE_SLUG,
  RESTORE_SLUG_MAX,
  SLUG_CONFLICT,
  TRASH_PATH,
  TRASH_TYPES_URL,
  TRASH_URL,
  trashUrl,
  useTrashApi,
} from './trash-api.ts';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { keepSize, paginationOf, usePagingParams } from '../paging.ts';
import { useFilterDraft } from '../filter-draft.ts';
import {
  ALL_LOCALES,
  LocaleFilterField,
  setLocaleFilter,
  useListLocales,
} from '../content/locales.tsx';

/** 종류 필터의 "전체" */
const ALL = '';

type Pending = { action: 'restore' | 'purge'; item: TrashedItem };

/** 새 slug를 받아 다시 복구하려는 글. `taken`은 겹친 값이다 */
interface SlugRetry {
  item: TrashedItem;
  taken: string;
}

/**
 * 휴지통. 모든 기능의 휴지통을 한 화면에서 다룬다.
 *
 * - 목록에는 이 관리자가 삭제 권한을 가진 종류의 글만 온다(서버가 거른다). 메뉴는 로그인한 누구에게나 보인다.
 * - 종류 필터의 선택지는 서버의 종류 목록(`/trash/types`)이다: 글이 없는 종류도 나오고 글 수를 함께 보인다.
 * - 공개 상태가 있는 종류는 복구해도 다시 공개되지 않고, 공개 상태가 없는 종류(팝업존 등)는 복구하면 방문자에게 다시 보인다. 서버가 준
 *   종류의 성질(`publishable`)로 갈라, 바로 다시 보이는 종류만 복구하기 전에 묻고 알림의 글을 달리한다. 고유값이 겹쳐 복구할 수 없으면(409 `conflict`) 서버의 글을 보이고 목록은 그대로 둔다.
 * - 같은 주소 이름(slug)의 글이 그사이 생겼으면(409 `slug-conflict`) 새 주소 이름을 입력받아 다시 복구한다. 저절로 `-2`를 붙이지 않는다(주소가 관리자 모르게 바뀐다).
 * - 영구 삭제는 최고관리자에게만 보인다. 되돌릴 수 없어 위험 확인을 거친다.
 * - 그 글이나 그 글의 댓글에 처리 중인 신고나 자동 삭제 보류가 있으면 영구 삭제해도 내용이 남는다: 목록에 "삭제 보류 중 보존"으로 남고, 복구도 영구 삭제도 할 수 없다.
 *   신고 처리가 끝나면 서버가 지운다.
 * - 자동 삭제 보류가 걸린 글: 근거가 영장·법원 명령, 법령상 보존 의무이면 영구 삭제를 막고(누르기 전에 막혔다고 알리고 보류 화면으로 잇는다),
 *   근거가 "기타"이면 경고와 함께 까닭을 받아 보낸다(감사 로그에 남는다).
 * - 글이 목록에서 사라지면 누른 버튼도 사라지므로 초점을 목록 제목으로 옮긴다.
 */
export function TrashPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const me = useMe();
  const api = useTrashApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const queryClient = useQueryClient();
  const [params, setParams] = useSearchParams();
  const type = params.get('type') ?? ALL;
  const paging = usePagingParams();
  const { page, setPage } = paging;
  const locales = useListLocales();
  const filter = { type, locale: locales.current };
  const filterKey = `${type}|${locales.current}`;
  const { draft, setDraft, willApply } = useFilterDraft(filter, filterKey);
  const [pending, setPending] = useState<Pending | null>(null);
  const [busy, setBusy] = useState(false);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLTableCaptionElement>(ADMIN_MAIN_ID);
  const [slugRetry, setSlugRetry] = useState<SlugRetry | null>(null);
  const [slug, setSlug] = useState('');
  const [slugError, setSlugError] = useState<string>();
  const slugRef = useRef<HTMLInputElement>(null);
  const slugFormId = useId();
  const slugGuard = useCloseGuard(busy, () => {
    setSlugRetry(null);
    setSlugError(undefined);
  });

  const url = trashUrl(type, page, paging.size, locales.current);
  const trash = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.list(type, page, paging.size, signal, locales.current),
    placeholderData: (previous) => previous,
  });
  // 종류 목록을 받지 못해도 휴지통은 쓸 수 있다(필터만 빠진다)
  const typeList = useQuery({
    queryKey: apiKey(TRASH_TYPES_URL),
    queryFn: ({ signal }) => api.types(signal),
  });

  // 마지막 쪽의 글이 모두 빠졌으면 앞 쪽으로 간다
  const lastPage = trash.data?.totalPages ?? 0;
  useEffect(() => {
    if (lastPage > 0 && page > lastPage) setPage(lastPage);
  }, [lastPage, page, setPage]);

  const header = (
    <PageHeader title={t('kasl.trash.title')} description={t('kasl.trash.description')} />
  );
  // 종류·언어 목록이 늦게 오면 필터 폼이 표 위에 생겨 행의 [복구]·[영구 삭제]를 민다: 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!trash.isPending);
  if (trash.isPending) return <WhenSettled settled={false} />;
  if (isLoadFailed(trash)) {
    return (
      <>
        {header}
        <ErrorState
          onRetry={() => {
            void trash.refetch();
          }}
        />
      </>
    );
  }
  const data = trash.data;

  // 종류 필터의 선택지: 서버가 준 종류(삭제 권한이 있는 종류, 글이 없는 종류 포함)
  const types = typeList.data ?? [];
  const typeLabel = (key: string) =>
    types.find((candidate) => candidate.type === key)?.typeLabel ??
    data.items.find((candidate) => candidate.type === key)?.typeLabel ??
    key;
  const refresh = () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: [TRASH_URL] }),
      queryClient.invalidateQueries({ queryKey: apiKey(TRASH_TYPES_URL) }),
    ]);

  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    willApply(`${draft.type}|${draft.locale}`);
    const next = new URLSearchParams({
      ...(draft.type === ALL ? {} : { type: draft.type }),
      ...keepSize(params),
    });
    setLocaleFilter(next, draft.locale);
    setParams(next);
  };

  const deletedBy = (item: TrashedItem): string => {
    if (item.deletedBy === null) return t('kasl.trash.deletedBy.unknown');
    if (item.deletedBy === me.id) return t('kasl.trash.deletedBy.me', { name: me.displayName });
    // 이름은 옮긴 관리자의 지금 이름이다. 계정이 없어졌으면 id만 남는다
    return item.deletedByName ?? t('kasl.trash.deletedBy.admin', { id: item.deletedBy });
  };

  const act = ({ action, item }: Pending, reason?: string) => {
    if (busy) return;
    setBusy(true);
    // 글이 목록에서 빠졌는지. 대화상자를 닫는 것과 같은 때에 초점을 맞춘다
    let gone = false;
    (action === 'restore' ? api.restore(item.type, item.id) : api.purge(item.type, item.id, reason))
      .then(
        async () => {
          await refresh();
          // 영구 삭제를 눌렀는데 목록에 남아 있으면 신고 처리 중이라 남겨 둔 글이다 (202)
          const kept =
            action === 'purge' &&
            (queryClient
              .getQueryData<typeof data>(apiKey(url))
              ?.items.some(
                (candidate) =>
                  candidate.type === item.type &&
                  candidate.id === item.id &&
                  candidate.purgeHeldAt !== null,
              ) ??
              false);
          if (kept) {
            setPending(null);
            showFailure(t('kasl.trash.purge.held', { title: item.title }));
            return;
          }
          setPending(null);
          notify(
            action === 'restore'
              ? t(item.publishable ? 'kasl.trash.restore.done' : 'kasl.trash.restore.done.live', {
                  title: item.title,
                })
              : t('kasl.trash.purge.done', { title: item.title }),
          );
          gone = true;
        },
        async (error: unknown) => {
          if (action === 'restore' && hasProblemCode(error, SLUG_CONFLICT)) {
            // 같은 주소 이름의 글이 그사이 생겼다. 새 주소 이름을 받아 다시 복구한다
            const taken = error.problem['slug'];
            setPending(null);
            setSlug('');
            setSlugError(undefined);
            slugGuard.reset();
            setSlugRetry({ item, taken: typeof taken === 'string' ? taken : '' });
            return;
          }
          if (isApiError(error, 'conflict')) {
            // 같은 고유값을 쓰는 글이 이미 있다. 서버의 글을 그대로 보이고 목록은 건드리지 않는다
            showFailure(error.detail ?? t('kasl.trash.restore.conflict'));
            return;
          }
          if (isApiError(error, 'not-found')) {
            // 다른 관리자가 먼저 복구했거나 지웠다
            await refresh();
            setPending(null);
            showFailure(t('kasl.trash.gone', { title: item.title }));
            gone = true;
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
        if (gone) focusList();
      });
  };

  const confirm = (reason?: string) => {
    if (pending !== null) act(pending, reason);
  };

  const failSlug = (message: string) => {
    setSlugError(message);
    if (slugRef.current !== null) focusByCode(slugRef.current);
  };

  const submitSlug = (event: SyntheticEvent) => {
    event.preventDefault();
    if (slugRetry === null || busy) return;
    const { item } = slugRetry;
    const next = slug.trim();
    if (next === '') {
      failSlug(t('kasl.trash.slug.required'));
      return;
    }
    if (next.length > RESTORE_SLUG_MAX || !RESTORE_SLUG.test(next)) {
      failSlug(t('kasl.trash.slug.invalid'));
      return;
    }
    setBusy(true);
    let gone = false;
    let close = false;
    api
      .restore(item.type, item.id, next)
      .then(
        async () => {
          await refresh();
          notify(
            t(
              item.publishable
                ? 'kasl.trash.restore.doneWithSlug'
                : 'kasl.trash.restore.doneWithSlug.live',
              { title: item.title, slug: next },
            ),
          );
          gone = true;
          close = true;
        },
        async (error: unknown) => {
          if (hasProblemCode(error, SLUG_CONFLICT)) {
            failSlug(t('kasl.trash.slug.taken', { slug: next }));
            return;
          }
          const field = isApiError(error, 'validation')
            ? error.fieldErrors.find((candidate) => candidate.field === 'slug')
            : undefined;
          if (field !== undefined) {
            failSlug(field.message);
            return;
          }
          if (isApiError(error, 'not-found')) {
            await refresh();
            close = true;
            showFailure(t('kasl.trash.gone', { title: item.title }));
            gone = true;
            return;
          }
          if (isApiError(error, 'conflict')) {
            showFailure(error.detail ?? t('kasl.trash.restore.conflict'));
            return;
          }
          showFailure(error);
        },
      )
      .finally(() => {
        setBusy(false);
        if (close) setSlugRetry(null);
        if (gone) focusList();
      });
  };

  const liveActions = (item: TrashedItem): MenuAction[] => [
    {
      id: 'restore',
      label: t('kasl.trash.restore.action'),
      onSelect: () => {
        // 공개 상태가 있는 글은 복구해도 공개되지 않아 묻지 않는다. 없는 종류는 바로 방문자에게 보이므로 먼저 묻는다
        if (item.publishable) act({ action: 'restore', item });
        else setPending({ action: 'restore', item });
      },
    },
    ...(me.superAdmin
      ? [
          {
            id: 'purge',
            label: t('kasl.trash.purge.action'),
            onSelect: () => {
              setPending({ action: 'purge', item });
            },
          },
        ]
      : []),
  ];
  const rowActions = (item: TrashedItem): MenuAction[] =>
    // 신고 처리 중이라 남겨 둔 글은 복구도 영구 삭제도 할 수 없다
    item.purgeHeldAt !== null ? [] : liveActions(item);

  const empty = data.totalItems === 0;
  return (
    <WhenSettled settled={settled}>
      {header}
      {/* 휴지통이 통째로 비었으면 거를 것이 없다 */}
      {(types.some((candidate) => candidate.count > 0) ||
        type !== ALL ||
        locales.current !== ALL_LOCALES) && (
        <AdminForm role="search" className="mb-4" onSubmit={applyFilter}>
          <FilterBar>
            <SelectField
              label={t('kasl.trash.filter.label')}
              value={draft.type}
              onChange={(chosen) => {
                setDraft((current) => ({ ...current, type: chosen }));
              }}
              options={[
                { value: ALL, label: t('kasl.trash.filter.all') },
                ...types.map((candidate) => ({
                  value: candidate.type,
                  label: t('kasl.trash.filter.option', {
                    label: candidate.typeLabel,
                    count: candidate.count,
                  }),
                })),
                // 주소로 들어온 종류가 목록에 없어도(권한 없음, 없는 종류) 고른 값이 보이게 한다
                ...(type !== ALL && !types.some((candidate) => candidate.type === type)
                  ? [{ value: type, label: typeLabel(type) }]
                  : []),
              ]}
            />
            {locales.shown && (
              <LocaleFilterField
                locales={locales}
                value={draft.locale}
                onChange={(chosen) => {
                  setDraft((current) => ({ ...current, locale: chosen }));
                }}
              />
            )}
            <FilterBarControls>
              <FilterApplyButton />
            </FilterBarControls>
          </FilterBar>
        </AdminForm>
      )}
      {empty && type === ALL && locales.current === ALL_LOCALES && (
        <EmptyState title={t('kasl.trash.empty')} description={t('kasl.trash.emptyBody')} />
      )}
      {empty && type === ALL && locales.current !== ALL_LOCALES && (
        <EmptyState
          title={t('kasl.trash.emptyLocale', { language: locales.label(locales.current) })}
          action={<LinkButton to={TRASH_PATH}>{t('kasl.trash.filter.showAllLocales')}</LinkButton>}
        />
      )}
      {empty && type !== ALL && (
        <EmptyState
          title={t('kasl.trash.emptyType', { typeName: typeLabel(type) })}
          action={<LinkButton to={TRASH_PATH}>{t('kasl.trash.filter.showAll')}</LinkButton>}
        />
      )}
      {!empty && (
        <DataTable
          busy={trash.isPlaceholderData}
          captionRef={listRef}
          caption={t('kasl.trash.caption')}
          summary={t('kasl.trash.summary', { total: data.totalItems })}
          columns={[
            {
              id: 'title',
              header: t('kasl.trash.column.title'),
              rowHeader: true,
              // 제목은 그 글의 언어로 썼다 (WCAG 3.1.2)
              cell: (item) =>
                item.locale === null ? item.title : <span lang={item.locale}>{item.title}</span>,
            },
            {
              id: 'type',
              nowrap: true,
              header: t('kasl.trash.column.type'),
              cell: (item) => item.typeLabel,
            },
            ...(locales.shown
              ? [
                  {
                    id: 'locale',
                    nowrap: true,
                    header: t('kasl.content.locale.column'),
                    // 언어가 없는 종류(공개 상태가 없는 글)는 비운다
                    cell: (item: TrashedItem) =>
                      item.locale === null ? '' : locales.label(item.locale),
                  },
                ]
              : []),
            {
              id: 'deletedBy',
              // 사람 이름은 한 줄로 묶지 않는다: 짧은 이름은 낱말 단위 줄바꿈(break-keep)으로 한 줄이고, 긴 이름만 줄을 바꾼다
              header: t('kasl.trash.column.deletedBy'),
              cell: deletedBy,
            },
            {
              id: 'deletedAt',
              nowrap: true,
              header: t('kasl.trash.column.deletedAt'),
              cell: (item) => formatDateTime(item.deletedAt, locale),
            },
            {
              id: 'purgeAt',
              nowrap: true,
              header: t('kasl.trash.column.purgeAt'),
              cell: (item) =>
                item.purgeHeldAt !== null ? (
                  <StatusBadge tone="warning">{t('kasl.trash.purgeHeld')}</StatusBadge>
                ) : item.purgeCheck === 'FREE' ? (
                  formatDate(item.purgeAt, locale)
                ) : (
                  <span className="flex flex-col items-start gap-1">
                    {formatDate(item.purgeAt, locale)}
                    <StatusBadge tone="warning">
                      {t(`kasl.trash.retention.${item.purgeCheck}`)}
                    </StatusBadge>
                    {me.superAdmin && (
                      <Link to={RETENTION_HOLDS_PATH} className="text-sm underline">
                        {t('kasl.trash.retention.link')}
                      </Link>
                    )}
                  </span>
                ),
            },
          ]}
          rows={data.items}
          getRowId={(item) => `${item.type}:${item.id}`}
          getRowName={(item) => item.title}
          rowActions={rowActions}
          pagination={paginationOf(paging, data)}
        />
      )}
      <p role="status">{busy ? t('kasl.content.working') : ''}</p>
      <ConfirmDialog
        open={pending?.action === 'restore'}
        title={t('kasl.trash.restore.action')}
        description={t('kasl.trash.restore.body.live', { title: pending?.item.title ?? '' })}
        confirmLabel={t('kasl.trash.restore.action')}
        busy={busy}
        onConfirm={() => {
          confirm();
        }}
        onCancel={() => {
          if (!busy) setPending(null);
        }}
      />
      <ConfirmDialog
        open={pending?.action === 'purge' && pending.item.purgeCheck !== 'REASON_REQUIRED'}
        title={t('kasl.trash.purge.action')}
        description={t('kasl.trash.purge.body', { title: pending?.item.title ?? '' })}
        confirmLabel={t('kasl.trash.purge.action')}
        danger
        busy={busy}
        onConfirm={() => {
          confirm();
        }}
        onCancel={() => {
          if (!busy) setPending(null);
        }}
      />
      {/* 근거가 "기타"인 자동 삭제 보류가 걸린 글: 경고와 함께 까닭을 받는다 */}
      <ReasonDialog
        open={pending?.action === 'purge' && pending.item.purgeCheck === 'REASON_REQUIRED'}
        title={t('kasl.trash.purge.action')}
        description={t('kasl.trash.retention.reasonBody', { title: pending?.item.title ?? '' })}
        reasonExample={t('kasl.reason.example.purgeHeld')}
        confirmLabel={t('kasl.trash.purge.action')}
        danger
        busy={busy}
        onConfirm={confirm}
        onCancel={() => {
          if (!busy) setPending(null);
        }}
      />
      <AdminDialog
        open={slugRetry !== null}
        onClose={slugGuard.close}
        closeGuard={slugGuard}
        title={t('kasl.trash.slug.title')}
        description={
          slugRetry === null
            ? ''
            : slugRetry.taken === ''
              ? t('kasl.trash.slug.bodyUnknown', { title: slugRetry.item.title })
              : t('kasl.trash.slug.body', { title: slugRetry.item.title, slug: slugRetry.taken })
        }
        initialFocus={slugRef}
        footer={
          <>
            <Button aria-disabled={busy ? true : undefined} onClick={slugGuard.close}>
              {t('kasl.confirm.cancel')}
            </Button>
            <Button
              type="submit"
              form={slugFormId}
              variant="primary"
              aria-disabled={busy ? true : undefined}
            >
              {t('kasl.trash.slug.confirm')}
            </Button>
          </>
        }
      >
        <form id={slugFormId} noValidate onSubmit={submitSlug}>
          <TextField
            label={t('kasl.trash.slug.label')}
            help={t('kasl.trash.slug.help')}
            required
            value={slug}
            error={slugError}
            inputRef={slugRef}
            autoComplete="off"
            autoCapitalize="none"
            spellCheck={false}
            maxLength={RESTORE_SLUG_MAX}
            onChange={(value) => {
              setSlug(value);
              setSlugError(undefined);
            }}
          />
        </form>
      </AdminDialog>
    </WhenSettled>
  );
}
