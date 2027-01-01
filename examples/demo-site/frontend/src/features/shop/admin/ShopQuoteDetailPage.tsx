import {
  ActionStatus,
  AdminForm,
  Button,
  DataTable,
  ErrorState,
  LoadingState,
  NumberField,
  PageHeader,
  PersonalDataNotice,
  TextField,
  TextLink,
  useActionStatus,
  useAuth,
  useCan,
  useSaveFailure,
  useUnsavedInput,
} from '@isaacwell/kasl/admin';
import { apiKey, isApiError, isLoadFailed } from '@isaacwell/kasl/api';
import { commerceOrderPath } from '@isaacwell/kasl/commerce/admin';
import { formatDateTime, formatNumber, useForm, useLocale, useT } from '@isaacwell/kasl/headless';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId } from 'react';
import { useParams } from 'react-router';
import { shopAdminI18n } from './messages.ts';
import type { ShopQuoteView } from '../api.ts';
import { useWon } from '../parts.tsx';
import { SHOP_QUOTES_PATH, shopQuotePriceUrl, shopQuoteStatus, shopQuoteUrl } from './api.ts';
import { ShopQuoteStatusBadge } from './parts.tsx';

/** 확정할 수 있는 금액의 상한(원). 서버의 `ShopDtos.MAX_QUOTE_WON`과 같다 */
const QUOTE_MAX = 10_000_000;

/** 견적 요청 상세 (`/shop-quotes/:id`): 금액을 확정하거나 변경하고 주문 이력을 확인한다 */
export function ShopQuoteDetailPage() {
  const { client } = useAuth();
  const { id } = useParams();
  const quote = useQuery({
    queryKey: apiKey(shopQuoteUrl(id)),
    queryFn: ({ signal }) => client.get<ShopQuoteView>(shopQuoteUrl(id), { signal }),
    // 조회할 때마다 열람 기록이 남는다: 창으로 돌아올 때마다 다시 받지 않는다
    refetchOnWindowFocus: false,
  });
  if (quote.isPending) return <LoadingState />;
  if (isLoadFailed(quote)) return <ErrorState onRetry={() => void quote.refetch()} />;
  return <Detail quote={quote.data} reload={() => quote.refetch()} />;
}

function Detail({ quote, reload }: { quote: ShopQuoteView; reload: () => Promise<unknown> }) {
  const t = useT(shopAdminI18n);
  const locale = useLocale();
  const won = useWon();
  const formId = useId();
  const ordersId = useId();
  const canUpdate = useCan('shop-quote:UPDATE');
  const canOrders = useCan('commerce-orders:VIEW');
  const status = shopQuoteStatus(quote);
  const confirmed = status === 'CONFIRMED' || status === 'COMPLETED';
  return (
    <>
      <PageHeader
        title={t('site.shop.admin.quote.work.value', {
          work: quote.workLabel,
          quantity: quote.quantity,
        })}
        parent={{ to: SHOP_QUOTES_PATH, label: t('site.shop.admin.quote.back') }}
      />
      <PersonalDataNotice />
      <dl className="mb-8 grid gap-x-6 gap-y-2 sm:grid-cols-4">
        <dt className="font-bold">{t('site.shop.admin.quote.member')}</dt>
        <dd className="sm:col-span-3">
          {quote.nickname ?? t('site.shop.admin.quote.member.left')}
        </dd>
        <dt className="font-bold">{t('site.shop.admin.quote.requestedAt')}</dt>
        <dd className="sm:col-span-3">{formatDateTime(quote.requestedAt, locale)}</dd>
        <dt className="font-bold">{t('site.shop.admin.quote.status')}</dt>
        <dd className="sm:col-span-3">
          <ShopQuoteStatusBadge status={status} />
        </dd>
      </dl>
      {canUpdate && (
        <section aria-labelledby={formId} className="mb-10">
          <h2 id={formId} className="mb-3 text-xl font-bold">
            {t(
              status === 'PENDING'
                ? 'site.shop.admin.quote.form.change'
                : 'site.shop.admin.quote.form',
            )}
          </h2>
          {confirmed ? (
            <p>{t('site.shop.admin.quote.form.confirmed')}</p>
          ) : (
            <PriceForm quote={quote} changing={status === 'PENDING'} reload={reload} />
          )}
        </section>
      )}
      <section aria-labelledby={ordersId}>
        <h2 id={ordersId} className="mb-3 text-xl font-bold">
          {t('site.shop.admin.quote.orders')}
        </h2>
        <DataTable
          caption={t('site.shop.admin.quote.orders')}
          captionHidden
          empty={t('site.shop.admin.quote.orders.empty')}
          columns={[
            {
              id: 'number',
              header: t('site.shop.admin.quote.order.number'),
              rowHeader: true,
              cell: (order) =>
                canOrders ? (
                  <TextLink to={commerceOrderPath(order.orderId)}>{order.orderNumber}</TextLink>
                ) : (
                  order.orderNumber
                ),
            },
            {
              id: 'price',
              header: t('site.shop.admin.quote.price'),
              cell: (order) => won(order.totalWon),
            },
            {
              id: 'status',
              header: t('site.shop.admin.quote.status'),
              cell: (order) => <ShopQuoteStatusBadge status={order.status} />,
            },
            {
              id: 'placedAt',
              header: t('site.shop.admin.quote.order.placedAt'),
              cell: (order) => formatDateTime(order.placedAt, locale),
            },
            {
              id: 'reason',
              header: t('site.shop.admin.quote.order.reason'),
              cell: (order) => order.voidReason ?? '-',
            },
          ]}
          rows={quote.orders}
          getRowId={(order) => String(order.orderId)}
          getRowName={(order) => order.orderNumber}
        />
      </section>
    </>
  );
}

interface PriceValues {
  totalWon: string;
  reason: string;
}

function PriceForm({
  quote,
  changing,
  reload,
}: {
  quote: ShopQuoteView;
  /** 회원이 확인하지 않은 주문의 금액을 변경하는지. 이유를 입력해야 한다 */
  changing: boolean;
  reload: () => Promise<unknown>;
}) {
  const t = useT(shopAdminI18n);
  const locale = useLocale();
  const { client } = useAuth();
  const queryClient = useQueryClient();
  const status = useActionStatus();
  const failure = useSaveFailure<PriceValues>({ status, fields: ['totalWon', 'reason'] });
  const form = useForm<PriceValues>({
    initialValues: { totalWon: '', reason: '' },
    validate: ({ totalWon, reason }) => ({
      ...(/^\d+$/.test(totalWon) && Number(totalWon) >= 1 && Number(totalWon) <= QUOTE_MAX
        ? {}
        : {
            totalWon: t('site.shop.admin.quote.amount.invalid', {
              max: formatNumber(QUOTE_MAX, locale),
            }),
          }),
      ...(changing && reason.trim() === ''
        ? { reason: t('site.shop.admin.quote.reason.required') }
        : {}),
    }),
    onSubmit: (values) =>
      failure.run(async () => {
        status.start();
        try {
          const next = await client.put<ShopQuoteView>(shopQuotePriceUrl(quote.id), {
            totalWon: Number(values.totalWon),
            reason: changing ? values.reason : null,
          });
          form.reset();
          queryClient.setQueryData(apiKey(shopQuoteUrl(quote.id)), next);
          status.finish(t('site.shop.admin.quote.saved'));
        } catch (error) {
          // 그사이 회원이 주문을 확인했거나, 처음 확정하는 화면을 열어 둔 사이에 다른 담당자가 금액을 확정했을 수 있다. 지금 상태를 표시한다.
          // 뒤의 경우에는 이유를 입력하라는 서버의 오류를 표시할 입력란이 다시 불러온 뒤에 생긴다
          if (isApiError(error, 'conflict') || !changing) await reload();
          throw error;
        }
      }),
  });
  useUnsavedInput(form.values.totalWon !== '' || form.values.reason !== '');
  return (
    <AdminForm onSubmit={form.handleSubmit}>
      {changing && <p>{t('site.shop.admin.quote.form.change.help')}</p>}
      <NumberField label={t('site.shop.admin.quote.amount')} required {...form.field('totalWon')} />
      {changing && (
        <TextField
          label={t('site.shop.admin.quote.reason')}
          help={t('site.shop.admin.quote.reason.help')}
          required
          maxLength={200}
          autoComplete="off"
          {...form.field('reason')}
        />
      )}
      <div>
        <Button type="submit" variant="primary" aria-disabled={form.submitting ? true : undefined}>
          {t(changing ? 'site.shop.admin.quote.submit.change' : 'site.shop.admin.quote.submit')}
        </Button>
      </div>
      <ActionStatus state={status.state} />
    </AdminForm>
  );
}
