import { useQuery } from '@tanstack/react-query';
import { useCan } from '../../../admin/auth/AuthProvider.tsx';
import { LinkButton } from '../../../admin/Button.tsx';
import { DataTable } from '../../../admin/DataTable.tsx';
import { paginationOf, usePagingParams } from '../../../admin/paging.ts';
import { ErrorState, LoadingState, PageHeader } from '../../../admin/parts.tsx';
import { apiKey, isLoadFailed } from '../../../api/query.ts';
import { useShown } from '../../admin/parts.tsx';
import {
  COMMERCE_PRICE_CHANGE_NEW_PATH,
  COMMERCE_SUBSCRIPTIONS_MENU,
  COMMERCE_SUBSCRIPTIONS_PATH,
  adminPriceChangesUrl,
  useSubscriptionAdminApi,
} from './api.ts';
import { useSubscriptionAdminT } from './messages/index.ts';

/** 금액 변경의 예고와 구매자가 동의한 현황(`/commerce-subscriptions/price-changes`) */
export function CommercePriceChangeListPage() {
  const t = useSubscriptionAdminT();
  const api = useSubscriptionAdminApi();
  const { won, day, time, none } = useShown();
  const canUpdate = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:UPDATE`);
  const paging = usePagingParams();
  const list = useQuery({
    queryKey: apiKey(adminPriceChangesUrl(paging.page, paging.size)),
    queryFn: ({ signal }) => api.priceChanges(paging.page, paging.size, { signal }),
    placeholderData: (previous) => previous,
  });
  return (
    <>
      <PageHeader
        title={t('kasl.subscriptionAdmin.changes.title')}
        description={t('kasl.subscriptionAdmin.changes.description')}
        parent={{ to: COMMERCE_SUBSCRIPTIONS_PATH, label: t('kasl.subscriptionAdmin.list.title') }}
        actions={
          canUpdate && (
            <LinkButton to={COMMERCE_PRICE_CHANGE_NEW_PATH}>
              {t('kasl.subscriptionAdmin.announce.title')}
            </LinkButton>
          )
        }
      />
      {list.isPending ? (
        <LoadingState />
      ) : isLoadFailed(list) ? (
        <ErrorState onRetry={() => void list.refetch()} />
      ) : (
        <DataTable
          busy={list.isPlaceholderData}
          caption={t('kasl.subscriptionAdmin.changes.caption')}
          summary={t('kasl.subscriptionAdmin.changes.summary', { total: list.data.totalItems })}
          columns={[
            {
              id: 'announcedAt',
              header: t('kasl.subscriptionAdmin.changes.announcedAt'),
              rowHeader: true,
              nowrap: true,
              cell: (change) => time(change.announcedAt),
            },
            {
              id: 'targets',
              header: t('kasl.subscriptionAdmin.changes.targets'),
              cell: (change) =>
                change.siteItemReference === null
                  ? t('kasl.subscriptionAdmin.changes.targetsValue', { count: change.targets })
                  : t('kasl.subscriptionAdmin.changes.targetsItem', {
                      reference: change.siteItemReference,
                      count: change.targets,
                    }),
            },
            {
              id: 'amount',
              header: t('kasl.subscriptionAdmin.consents.amount'),
              align: 'end',
              nowrap: true,
              cell: (change) => won(change.newPriceWon),
            },
            {
              id: 'effectiveOn',
              header: t('kasl.subscriptionAdmin.changes.effectiveOn'),
              nowrap: true,
              cell: (change) => day(change.effectiveOn),
            },
            {
              id: 'answers',
              header: t('kasl.subscriptionAdmin.changes.answers'),
              cell: ({ consented, declined, pending, lapsed }) =>
                t('kasl.subscriptionAdmin.changes.answersValue', {
                  consented,
                  declined,
                  pending,
                  lapsed,
                }),
            },
            {
              id: 'withoutConsent',
              header: t('kasl.subscriptionAdmin.changes.withoutConsent'),
              cell: (change) => t(`kasl.subscriptionAdmin.withoutConsent.${change.withoutConsent}`),
            },
            {
              id: 'reason',
              header: t('kasl.subscriptionAdmin.changes.reason'),
              cell: (change) => change.reason ?? none,
            },
          ]}
          rows={list.data.items}
          getRowId={(change) => String(change.id)}
          getRowName={(change) => time(change.announcedAt)}
          empty={t('kasl.subscriptionAdmin.changes.empty')}
          pagination={paginationOf(paging, list.data)}
        />
      )}
    </>
  );
}
