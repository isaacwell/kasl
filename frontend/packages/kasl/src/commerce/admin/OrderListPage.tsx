import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { LinkButton, TextLink } from '../../admin/Button.tsx';
import { PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import {
  ADMIN_ORDERS_URL,
  type AdminOrderSummary,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_WITHDRAWALS_PATH,
  ORDER_FILTERS,
  commerceOrderPath,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { CommerceList, OrderStatusBadge, useShown } from './parts.tsx';

/**
 * 주문 목록(`/commerce-orders`, 메뉴 `commerce-orders`). 구매자의 이메일 주소는 일부를 가린 값이다. 처리해야 하는 주문(결제됨·처리 대기, 취소하지 못한
 * 결제, 기한 없음)은 조건으로 모아 확인하고, 목록에서도 글로 표시한다.
 */
export function CommerceOrderListPage() {
  const t = useCommerceAdminT();
  const { won, time, none } = useShown();
  const canRefunds = useCan(`${COMMERCE_REFUNDS_MENU}:VIEW`);
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.orders.title')}
        description={t('kasl.commerceAdmin.orders.description')}
        actions={
          canRefunds && (
            <LinkButton to={COMMERCE_WITHDRAWALS_PATH}>
              {t('kasl.commerceAdmin.withdrawals.title')}
            </LinkButton>
          )
        }
      />
      <PersonalDataNotice />
      <CommerceList<AdminOrderSummary>
        url={ADMIN_ORDERS_URL}
        filters={ORDER_FILTERS}
        filterLabel={(filter) =>
          t(`kasl.commerceAdmin.orders.filter.${filter as (typeof ORDER_FILTERS)[number]}`)
        }
        formLabel={t('kasl.commerceAdmin.orders.form')}
        searchHelp={t('kasl.commerceAdmin.orders.search.help')}
        caption={t('kasl.commerceAdmin.orders.caption')}
        summary={(total, filter) =>
          t(
            filter === 'NO_DEADLINE'
              ? 'kasl.commerceAdmin.orders.summaryOldest'
              : 'kasl.commerceAdmin.orders.summary',
            { total },
          )
        }
        empty={t('kasl.commerceAdmin.orders.empty')}
        columns={[
          {
            id: 'number',
            header: t('kasl.commerce.field.number'),
            rowHeader: true,
            cell: (order) => (
              <TextLink to={commerceOrderPath(order.id)}>{order.orderNumber}</TextLink>
            ),
          },
          {
            id: 'items',
            header: t('kasl.commerce.lines.title'),
            cell: (order) =>
              order.itemCount > 1
                ? t('kasl.commerce.list.more', {
                    name: order.firstItem,
                    count: order.itemCount - 1,
                  })
                : order.firstItem,
          },
          {
            id: 'buyer',
            header: t('kasl.commerceAdmin.orders.buyer'),
            cell: (order) => order.buyerEmailMasked ?? none,
          },
          {
            id: 'total',
            header: t('kasl.commerce.amounts.total'),
            nowrap: true,
            align: 'end',
            cell: (order) => won(order.totalWon),
          },
          {
            id: 'status',
            header: t('kasl.commerceAdmin.field.status'),
            cell: (order) => (
              <span className="flex flex-wrap items-center gap-1">
                <OrderStatusBadge order={order} />
                <OrderFlags order={order} />
              </span>
            ),
          },
          {
            id: 'placedAt',
            header: t('kasl.commerceAdmin.order.placedAt'),
            nowrap: true,
            cell: (order) => time(order.placedAt),
          },
        ]}
        getRowId={(order) => String(order.id)}
        getRowName={(order) => order.orderNumber}
      />
    </>
  );
}

/** 상태 외에 확인하거나 처리할 것 */
function OrderFlags({ order }: { order: AdminOrderSummary }) {
  const t = useCommerceAdminT();
  return (
    <>
      {order.checkingPayment && (
        <StatusBadge tone="info">{t('kasl.commerceAdmin.order.flag.checking')}</StatusBadge>
      )}
      {order.followupFailed && (
        <StatusBadge tone="danger">{t('kasl.commerceAdmin.order.flag.followup')}</StatusBadge>
      )}
      {order.cancelFailed && (
        <StatusBadge tone="danger">{t('kasl.commerceAdmin.order.flag.cancelFailed')}</StatusBadge>
      )}
      {order.withdrawalOpen && (
        <StatusBadge tone="warning">{t('kasl.commerceAdmin.order.flag.withdrawal')}</StatusBadge>
      )}
      {order.status === 'PENDING' && order.payableUntil === null && order.paidWon === 0 && (
        <StatusBadge>{t('kasl.commerceAdmin.order.flag.noDeadline')}</StatusBadge>
      )}
      {order.cycleNo !== null && (
        <StatusBadge>{t('kasl.commerce.field.cycleValue', { count: order.cycleNo })}</StatusBadge>
      )}
    </>
  );
}
