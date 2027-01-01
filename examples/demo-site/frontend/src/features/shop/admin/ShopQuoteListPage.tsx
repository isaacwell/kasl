import {
  DataTable,
  ErrorState,
  LoadingState,
  PageHeader,
  PersonalDataNotice,
  TextLink,
  paginationOf,
  useAuth,
  useListParams,
} from '@isaacwell/kasl/admin';
import { apiKey } from '@isaacwell/kasl/api';
import { formatDateTime, useLocale, useT } from '@isaacwell/kasl/headless';
import { useQuery } from '@tanstack/react-query';
import { shopAdminI18n } from './messages.ts';
import type { ShopQuoteList, ShopQuoteView } from '../api.ts';
import { useWon } from '../parts.tsx';
import { shopQuotePath, shopQuoteStatus, shopQuotesUrl } from './api.ts';
import { ShopQuoteStatusBadge } from './parts.tsx';

/** 견적 요청 목록 (`/shop-quotes`). 금액을 확정해야 하는 요청을 글자로 표시한다 */
export function ShopQuoteListPage() {
  const t = useT(shopAdminI18n);
  const locale = useLocale();
  const won = useWon();
  const { client } = useAuth();
  const list = useListParams();
  const url = shopQuotesUrl(list.page, list.size);
  const quotes = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => client.get<ShopQuoteList>(url, { signal }),
    placeholderData: (previous) => previous,
  });
  const nameOf = (quote: ShopQuoteView) =>
    t('site.shop.admin.quote.work.value', { work: quote.workLabel, quantity: quote.quantity });

  if (quotes.isPending) return <LoadingState />;
  return (
    <>
      <PageHeader
        title={t('site.shop.admin.quote.title')}
        description={t('site.shop.admin.quote.description')}
      />
      <PersonalDataNotice />
      {quotes.isError ? (
        <ErrorState onRetry={() => void quotes.refetch()} />
      ) : (
        <DataTable
          busy={quotes.isPlaceholderData}
          caption={t('site.shop.admin.quote.caption')}
          summary={t('site.shop.admin.quote.summary', { total: quotes.data.totalItems })}
          empty={t('site.shop.admin.quote.empty')}
          columns={[
            {
              id: 'work',
              header: t('site.shop.admin.quote.work'),
              rowHeader: true,
              cell: (quote) => <TextLink to={shopQuotePath(quote.id)}>{nameOf(quote)}</TextLink>,
            },
            {
              id: 'member',
              header: t('site.shop.admin.quote.member'),
              cell: (quote) => quote.nickname ?? t('site.shop.admin.quote.member.left'),
            },
            {
              id: 'price',
              header: t('site.shop.admin.quote.price'),
              nowrap: true,
              align: 'end',
              cell: (quote) =>
                quote.orders[0] === undefined
                  ? t('site.shop.admin.quote.price.none')
                  : won(quote.orders[0].totalWon),
            },
            {
              id: 'status',
              header: t('site.shop.admin.quote.status'),
              cell: (quote) => <ShopQuoteStatusBadge status={shopQuoteStatus(quote)} />,
            },
            {
              id: 'requestedAt',
              header: t('site.shop.admin.quote.requestedAt'),
              nowrap: true,
              cell: (quote) => formatDateTime(quote.requestedAt, locale),
            },
          ]}
          rows={quotes.data.items}
          getRowId={(quote) => String(quote.id)}
          getRowName={nameOf}
          pagination={paginationOf(list, quotes.data)}
        />
      )}
    </>
  );
}
