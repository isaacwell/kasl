import { useShowFailure } from '../Failure.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { type SyntheticEvent, useState } from 'react';
import { useSearchParams } from 'react-router';
import { apiKey } from '../../api/query.ts';
import type { PopupZoneItemView, PopupZoneState } from '../../api/types.ts';
import { useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { ADMIN_MAIN_ID } from '../AdminLayout.tsx';
import { AdminForm } from '../AdminForm.tsx';
import {
  ALL_LOCALES,
  LocaleFilterField,
  setLocaleFilter,
  useListLocales,
} from '../content/locales.tsx';
import { useFilterDraft } from '../filter-draft.ts';
import { FilterApplyButton, FilterBar, FilterBarControls } from '../FilterBar.tsx';
import { useCan } from '../auth/AuthProvider.tsx';
import { Button, LinkButton, TextLink } from '../Button.tsx';
import { MoveToTrashDialog } from '../content/edit.tsx';
import { useReorderSave } from '../content/reorder.ts';
import { useNotify } from '../Notice.tsx';
import { EmptyState, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { ReorderList } from '../../ui/ReorderList.tsx';
import { StatusBadge, type Tone } from '../StatusBadge.tsx';
import {
  POPUP_ZONE_ITEMS_URL,
  POPUP_ZONE_MENU,
  POPUP_ZONE_NEW_PATH,
  popupZoneItemPath,
  usePopupZoneApi,
} from './popup-zone-api.ts';

/** 게시 상태의 표시. 색만이 아니라 글자와 아이콘으로 알린다 (5.4.1) */
const STATE = {
  SCHEDULED: { tone: 'info', label: 'kasl.popupZone.state.scheduled' },
  ACTIVE: { tone: 'success', label: 'kasl.popupZone.state.active' },
  ENDED: { tone: 'neutral', label: 'kasl.popupZone.state.ended' },
} as const satisfies Record<PopupZoneState, { tone: Tone; label: string }>;

export const PLACEMENT_LABEL = {
  TOP: 'kasl.popupZone.placement.top',
  LEFT: 'kasl.popupZone.placement.left',
  RIGHT: 'kasl.popupZone.placement.right',
  CONTENT: 'kasl.popupZone.placement.content',
} as const satisfies Record<PopupZoneItemView['placement'], string>;

/**
 * 팝업존 관리 (`/popup-zone`, 메뉴 `popup-zone`). 공지 팝업 대신 쓰는 공지 영역의 공지를 관리한다.
 *
 * 목록이 곧 순서 바꾸기 화면이다(정렬 목록형): 옮기는 즉시 저장한다. 공지마다 게시 상태(예정, 게시 중, 종료)를 글자로 보인다.
 * 상태는 저장하는 값이 아니라 게시 기간과 지금 시각으로 정해지고, 기간이 끝난 공지는 저절로 내려간다.
 * 순서 바꾸기는 `UPDATE`, [새 공지]는 `CREATE`, [휴지통으로]는 `DELETE` 권한이 있을 때만 보인다.
 */
export function PopupZoneListPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = usePopupZoneApi();
  const notify = useNotify();
  const showFailure = useShowFailure();
  const canCreate = useCan(`${POPUP_ZONE_MENU}:CREATE`);
  const canUpdate = useCan(`${POPUP_ZONE_MENU}:UPDATE`);
  const canDelete = useCan(`${POPUP_ZONE_MENU}:DELETE`);
  /** 휴지통으로 옮길지 묻고 있는 공지 */
  const [trashing, setTrashing] = useState<PopupZoneItemView | null>(null);
  const [busy, setBusy] = useState(false);
  // 지운 행의 버튼은 사라진다. 초점이 갈 곳을 잃었으면 목록 제목으로 옮긴다
  const [listRef, focusList] = useRemovedRowFocus<HTMLOListElement>(ADMIN_MAIN_ID);

  const locales = useListLocales();
  const [, setParams] = useSearchParams();
  const { draft, setDraft, willApply } = useFilterDraft(locales.current, locales.current);
  const filtered = locales.current !== ALL_LOCALES;

  const items = useQuery({
    queryKey: apiKey(POPUP_ZONE_ITEMS_URL),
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
          notify(t('kasl.popupZone.trashed', { title: item.title }));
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

  /** 게시 기간을 한국 시간으로 적는다. 끝이 없으면 "내릴 때까지" */
  const period = (item: PopupZoneItemView) =>
    item.endsAt === null
      ? t('kasl.popupZone.period.open', { from: formatDateTime(item.startsAt, locale) })
      : t('kasl.popupZone.period.closed', {
          from: formatDateTime(item.startsAt, locale),
          to: formatDateTime(item.endsAt, locale),
        });

  /** 공지 한 줄: 제목, 게시 상태, 기간·위치·언어, 편집 링크, 휴지통으로 */
  const renderItem = (item: PopupZoneItemView) => (
    <span className="flex flex-wrap items-center gap-x-3 gap-y-1">
      <span className="flex min-w-40 flex-1 flex-col gap-1">
        <span className="flex flex-wrap items-center gap-2">
          <strong lang={item.locale}>{item.title}</strong>
          {/* 화면에 없는 자리의 공지는 게시 기간 안이어도 보이지 않는다: "게시 중" 대신 그렇다고 적는다 */}
          {item.placed ? (
            <StatusBadge tone={STATE[item.state].tone}>{t(STATE[item.state].label)}</StatusBadge>
          ) : (
            <StatusBadge tone="warning" wrap>
              {t('kasl.popupZone.state.notPlaced')}
            </StatusBadge>
          )}
        </span>
        <span className="text-text-muted">{period(item)}</span>
        <span className="text-text-muted">
          {/* 언어는 사이트 언어가 둘 이상일 때만 적는다: 다국어를 쓰지 않는 사이트는 겉으로 달라지는 것이 없다 */}
          {locales.shown
            ? t('kasl.popupZone.item.meta', {
                placement: t(PLACEMENT_LABEL[item.placement]),
                language: locales.label(item.locale),
              })
            : t('kasl.popupZone.item.placement', { placement: t(PLACEMENT_LABEL[item.placement]) })}
        </span>
      </span>
      <TextLink
        to={popupZoneItemPath(item.id)}
        aria-label={t('kasl.popupZone.action.editOf', { title: item.title })}
      >
        {t('kasl.popupZone.action.edit')}
      </TextLink>
      {canDelete && (
        <Button
          size="sm"
          aria-label={t('kasl.popupZone.action.trashOf', { title: item.title })}
          onClick={() => {
            setTrashing(item);
          }}
        >
          {t('kasl.popupZone.action.trash')}
        </Button>
      )}
    </span>
  );

  const newItem = canCreate && (
    <LinkButton to={POPUP_ZONE_NEW_PATH} variant="primary">
      {t('kasl.popupZone.new')}
    </LinkButton>
  );

  const applyFilter = (event: SyntheticEvent) => {
    event.preventDefault();
    willApply(draft);
    setParams((current) => {
      const next = new URLSearchParams(current);
      setLocaleFilter(next, draft);
      return next;
    });
  };

  // 언어 목록이 늦게 오면 여러 언어의 사이트에서 언어 필터 폼이 목록 위에 붙어 목록을 민다: 첫 응답이 모두 온 뒤 한 번에
  // 보인다
  const settled = useFirstLoadsSettled(!items.isPending);

  if (items.isPending) return <WhenSettled settled={false} />;
  // 언어 필터를 적용하면 그 언어의 공지만 보이고 순서는 바꾸지 않는다: 순서는 모든 언어의 공지가 함께 정한다
  const shownItems = filtered
    ? (items.data ?? []).filter((item) => item.locale === locales.current)
    : items.data;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.popupZone.title')}
        description={t('kasl.popupZone.description')}
        actions={newItem}
      />
      {locales.shown && (
        <AdminForm
          role="search"
          aria-label={t('kasl.popupZone.filter.form')}
          className="mb-4"
          onSubmit={applyFilter}
        >
          <FilterBar>
            <LocaleFilterField locales={locales} value={draft} onChange={setDraft} />
            <FilterBarControls>
              <FilterApplyButton />
            </FilterBarControls>
          </FilterBar>
        </AdminForm>
      )}
      {items.isError && <ErrorState onRetry={() => void items.refetch()} />}
      {filtered &&
        shownItems?.length === 0 &&
        items.data !== undefined &&
        items.data.length > 0 && (
          <EmptyState
            title={t('kasl.popupZone.emptyLocale', { language: locales.label(locales.current) })}
          />
        )}
      {filtered && shownItems !== undefined && shownItems.length > 0 && canUpdate && (
        <p className="text-text-muted mb-2">{t('kasl.popupZone.filter.orderNote')}</p>
      )}
      {items.data?.length === 0 && (
        <EmptyState
          title={t('kasl.popupZone.empty')}
          description={t('kasl.popupZone.empty.body')}
          action={newItem}
        />
      )}
      {!filtered && items.data !== undefined && items.data.length > 0 && canUpdate && (
        <ReorderList
          listRef={listRef}
          label={t('kasl.popupZone.list.label')}
          items={order.items}
          getId={(item) => String(item.id)}
          getName={(item) => item.title}
          renderItem={renderItem}
          onReorder={order.reorder}
        />
      )}
      {shownItems !== undefined && shownItems.length > 0 && (filtered || !canUpdate) && (
        // 순서를 바꿀 권한이 없거나 언어 필터를 적용했으면 옮기는 버튼 없이 같은 목록만 보인다
        <ol aria-label={t('kasl.popupZone.list.label')} className="flex flex-col gap-2">
          {shownItems.map((item) => (
            <li key={item.id} className="border-line-strong bg-surface rounded-card border p-2">
              {renderItem(item)}
            </li>
          ))}
        </ol>
      )}
      <p role="status">{order.saving ? t('kasl.popupZone.savingOrder') : ''}</p>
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
