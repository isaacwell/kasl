import {
  ADMIN_MAIN_ID,
  Button,
  EmptyState,
  ErrorState,
  LinkButton,
  LoadingState,
  MoveToTrashDialog,
  PageHeader,
  ReorderList,
  TextLink,
  useRemovedRowFocus,
  useCan,
  useNotify,
  useShowFailure,
  useReorderSave,
} from '@isaacwell/kasl/admin';
import { apiKey } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import { i18n } from '../../../i18n.ts';
import type { ExampleOrderedItem } from '../types.ts';
import {
  EXAMPLE_ORDERED_NEW_PATH,
  EXAMPLE_ORDERED_URL,
  exampleOrderedPath,
  useExampleOrderedApi,
} from './api.ts';

/**
 * 견본 정렬 목록 (정렬 목록형). 목록이 곧 순서 바꾸기 화면이다: 옮기는 즉시 저장한다(`useReorderSave`).
 * 순서 바꾸기는 `UPDATE`, [새 항목]은 `CREATE`, [휴지통으로]는 `DELETE` 권한이 있을 때만 보인다.
 */
export function ExampleOrderedAdminListPage() {
  const t = useT(i18n);
  const api = useExampleOrderedApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const canCreate = useCan('example-ordered:CREATE');
  const canUpdate = useCan('example-ordered:UPDATE');
  const canDelete = useCan('example-ordered:DELETE');
  /** 휴지통으로 옮길지 묻고 있는 항목 */
  const [trashing, setTrashing] = useState<ExampleOrderedItem | null>(null);
  const [busy, setBusy] = useState(false);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLOListElement>(ADMIN_MAIN_ID);

  const items = useQuery({
    queryKey: apiKey(EXAMPLE_ORDERED_URL),
    queryFn: ({ signal }) => api.list({ signal }),
  });
  const order = useReorderSave({
    items: items.data ?? [],
    getId: (item) => item.id,
    save: api.reorder,
    // 저장이 끝나면(성공이든 실패든) 서버의 순서로 맞춘다
    onSettled: () => items.refetch(),
  });

  const moveToTrash = () => {
    if (trashing === null || busy) return;
    const item = trashing;
    setBusy(true);
    api
      .remove(item.id)
      .then(
        async () => {
          await items.refetch();
          setTrashing(null);
          notify(t('site.example-ordered.trashed', { name: item.name }));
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

  /** 항목 한 줄: 이름, 설명, 편집 링크, 휴지통으로. 링크와 버튼의 이름에 항목 이름을 넣어 서로 구분한다 */
  const renderItem = (item: ExampleOrderedItem) => (
    <span className="flex flex-wrap items-center gap-x-3 gap-y-1">
      <span className="flex min-w-40 flex-1 flex-col">
        <strong>{item.name}</strong>
        <span className="text-text-muted">{item.description}</span>
      </span>
      <TextLink
        to={exampleOrderedPath(item.id)}
        aria-label={t('site.example-ordered.action.editOf', { name: item.name })}
      >
        {t('site.example-ordered.action.edit')}
      </TextLink>
      {canDelete && (
        <Button
          size="sm"
          aria-label={t('site.example-ordered.action.trashOf', { name: item.name })}
          onClick={() => {
            setTrashing(item);
          }}
        >
          {t('site.example-ordered.action.trash')}
        </Button>
      )}
    </span>
  );

  const newItem = canCreate && (
    <LinkButton to={EXAMPLE_ORDERED_NEW_PATH} variant="primary">
      {t('site.example-ordered.new')}
    </LinkButton>
  );

  if (items.isPending) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('site.example-ordered.title')}
        description={t('site.example-ordered.description')}
        actions={newItem}
      />
      {items.isError && <ErrorState onRetry={() => void items.refetch()} />}
      {items.data?.length === 0 && (
        <EmptyState
          title={t('site.example-ordered.empty')}
          description={t('site.example-ordered.empty.body')}
          action={newItem}
        />
      )}
      {items.data !== undefined && items.data.length > 0 && canUpdate && (
        <ReorderList
          listRef={listRef}
          label={t('site.example-ordered.list.label')}
          items={order.items}
          getId={(item) => String(item.id)}
          getName={(item) => item.name}
          renderItem={renderItem}
          onReorder={order.reorder}
        />
      )}
      {items.data !== undefined && items.data.length > 0 && !canUpdate && (
        // 순서를 바꿀 권한이 없으면 옮기는 버튼 없이 같은 목록만 보인다
        <ol
          ref={listRef}
          aria-label={t('site.example-ordered.list.label')}
          className="flex flex-col gap-2"
        >
          {items.data.map((item) => (
            <li key={item.id} className="border-line-strong bg-surface rounded-card border p-2">
              {renderItem(item)}
            </li>
          ))}
        </ol>
      )}
      <p role="status">{order.saving ? t('site.example-ordered.savingOrder') : ''}</p>
      <MoveToTrashDialog
        open={trashing !== null}
        name={trashing?.name ?? ''}
        busy={busy}
        onConfirm={moveToTrash}
        onCancel={() => {
          if (!busy) setTrashing(null);
        }}
      />
    </>
  );
}
