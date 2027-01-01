import { Link, useParams } from 'react-router';
import { formatDate, formatDateTime, formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import {
  PageTitle,
  primaryButtonClass,
  standaloneLinkClass,
  subtleButtonClass,
} from '../site-ui/parts.tsx';
import { Notice } from '../ui/Alert.tsx';
import { StatusBadge } from '../ui/StatusBadge.tsx';
import { type MyOrderDetail, memberOrderUrl, orderPath } from './api.ts';
import { useCommerceT } from './messages/index.ts';
import {
  type CommercePageProps,
  ContactFacts,
  DateTimeText,
  Facts,
  OrderAmounts,
  OrderLines,
  RecurringTerms,
  Section,
  SellerHelp,
  ToList,
  actionsClass,
  pageClass,
  useMemberData,
  useWon,
} from './parts.tsx';
import { ORDER_STATE_TONE, canPay, orderState } from './state.ts';
import { ToSubscription } from './subscription/parts.tsx';
import {
  RefundCorrections,
  ReturnCost,
  WithdrawalPeriod,
  WithdrawalRequests,
} from './withdrawal-parts.tsx';

/**
 * 주문 상세(`/orders/:orderNumber`). 구매자가 결제 내용, 공급의 진행, 계약 내용을 적은 문서, 청약철회를 확인한다(전자상거래법 제6조 ②, 제13조 ②, 제17조).
 * 계약 문서와 청약철회의 링크는 찾기 쉽게 주문의 상태 바로 아래에 둔다.
 */
export function OrderDetailPage(page: CommercePageProps) {
  const { orderNumber = '' } = useParams();
  const order = useMemberData<MyOrderDetail>(memberOrderUrl(orderNumber), page);
  if (order.data === undefined) return order.view;
  return <Detail order={order.data} page={page} onChanged={order.refetch} />;
}

function Detail({
  order,
  page,
  onChanged,
}: {
  order: MyOrderDetail;
  page: CommercePageProps;
  onChanged: () => Promise<unknown>;
}) {
  const t = useCommerceT();
  const locale = useLocale();
  const to = useLocalePath();
  const won = useWon();
  const state = orderState(order);
  const free = order.totalWon === 0;
  const { withdrawal, paid } = order;
  return (
    <div className={pageClass} data-kasl-order-detail={order.status}>
      <PageTitle>{t('kasl.commerce.detail.title')}</PageTitle>
      <div className="flex flex-col gap-4">
        <Facts
          items={[
            [t('kasl.commerce.field.number'), order.orderNumber],
            [
              t('kasl.commerce.field.status'),
              <StatusBadge key="state" tone={ORDER_STATE_TONE[state]} wrap>
                {t(`kasl.commerce.state.${state}`)}
              </StatusBadge>,
            ],
            [
              t('kasl.commerce.field.placedAt'),
              <DateTimeText key="placedAt" value={order.placedAt} />,
            ],
            order.cycleNo === null
              ? null
              : [
                  t('kasl.commerce.field.cycle'),
                  t('kasl.commerce.field.cycleValue', { count: order.cycleNo }),
                ],
          ]}
        />
        <StateNotice order={order} />
        <div className={actionsClass}>
          {canPay(order) && (
            <Link to={to(orderPath(order.orderNumber, 'confirm'))} className={primaryButtonClass}>
              {t(free ? 'kasl.commerce.detail.toConfirmFree' : 'kasl.commerce.detail.toConfirm')}
            </Link>
          )}
          {(state === 'checking' || state === 'processing') && (
            <Link to={to(orderPath(order.orderNumber, 'result'))} className={primaryButtonClass}>
              {t('kasl.commerce.confirm.inProgress.link')}
            </Link>
          )}
          {order.contractAvailable && (
            <Link to={to(orderPath(order.orderNumber, 'contract'))} className={subtleButtonClass}>
              {t('kasl.commerce.contract.link')}
            </Link>
          )}
          {withdrawal?.open === true && (
            <Link to={to(orderPath(order.orderNumber, 'withdrawal'))} className={subtleButtonClass}>
              {t('kasl.commerce.withdrawal.link')}
            </Link>
          )}
        </div>
      </div>
      <OrderLines lines={order.lines} supply={order.confirmedAt !== null} />
      <OrderAmounts
        lines={order.lines}
        charges={order.charges}
        totalWon={order.totalWon}
        refundedWon={order.refundedWon}
      />
      {order.recurring !== null && (
        <RecurringTerms recurring={order.recurring} totalWon={order.totalWon} />
      )}
      {order.subscriptionId !== null && (
        <p>
          <ToSubscription id={order.subscriptionId} />
        </p>
      )}
      {paid !== null && (
        <Section title={t('kasl.commerce.detail.payment')}>
          <Facts
            items={[
              [t('kasl.commerce.paid.amount'), won(paid.amountWon)],
              paid.method === null
                ? null
                : [t('kasl.commerce.paid.method'), t(`kasl.commerce.paid.method.${paid.method}`)],
              paid.installmentMonths === null
                ? null
                : [
                    t('kasl.commerce.paid.installment'),
                    paid.installmentMonths > 1
                      ? t('kasl.commerce.paid.installment.months', {
                          count: paid.installmentMonths,
                        })
                      : t('kasl.commerce.paid.installment.once'),
                  ],
              paid.approvedAt === null
                ? null
                : [
                    t('kasl.commerce.paid.approvedAt'),
                    <DateTimeText key="approvedAt" value={paid.approvedAt} />,
                  ],
              [t('kasl.commerce.paid.approvalNumber'), paid.approvalNumber],
            ]}
          />
        </Section>
      )}
      {(order.refunds.length > 0 || order.refundCorrections.length > 0) && (
        <Section title={t('kasl.commerce.refunds.title')}>
          {order.refunds.length > 0 && (
            <ul className="flex list-disc flex-col gap-1 ps-6">
              {order.refunds.map((refund, index) => (
                <li key={`${refund.requestedAt}-${String(index)}`}>
                  {t(
                    refund.completed
                      ? 'kasl.commerce.refunds.completed'
                      : 'kasl.commerce.refunds.requested',
                    {
                      date: formatDate(refund.completedAt ?? refund.requestedAt, locale),
                      amount: formatNumber(refund.amountWon, locale),
                    },
                  )}
                </li>
              ))}
            </ul>
          )}
          {order.refundCorrections.length > 0 && (
            <>
              <RefundCorrections corrections={order.refundCorrections} />
              <p>{t('kasl.commerce.refunds.amountHelp')}</p>
            </>
          )}
          {paid?.method === 'CARD' && <p>{t('kasl.commerce.refunds.card')}</p>}
        </Section>
      )}
      {withdrawal !== null && (
        <Section title={t('kasl.commerce.withdrawal.section')}>
          {withdrawal.open ? (
            <WithdrawalPeriod order={order} />
          ) : (
            // 신청이 있으면 아래의 신청 내역이 상태를 알린다
            withdrawal.requests.length === 0 && (
              <>
                <p>{t('kasl.commerce.withdrawal.closed.body')}</p>
                <SellerHelp />
              </>
            )
          )}
          <ReturnCost order={order} />
          <WithdrawalRequests
            requests={withdrawal.requests}
            returnCost={order.returnCost}
            page={page}
            onChanged={onChanged}
          />
        </Section>
      )}
      <ContactFacts title={t('kasl.commerce.buyer.title')} contact={order.buyer} />
      {order.recipient !== null && (
        <ContactFacts title={t('kasl.commerce.recipient.title')} contact={order.recipient} />
      )}
      <div className="flex flex-col gap-2">
        <SellerHelp />
        <ToList />
      </div>
    </div>
  );
}

/** 주문의 상태에 따른 안내: 결제할 기한, 취소된 이유, 새 주문 */
function StateNotice({ order }: { order: MyOrderDetail }) {
  const t = useCommerceT();
  const locale = useLocale();
  const to = useLocalePath();
  if (canPay(order)) {
    return order.payableUntil === null ? null : (
      <Notice tone="warning">
        {t(
          order.totalWon === 0
            ? 'kasl.commerce.confirm.payableUntilFree'
            : 'kasl.commerce.confirm.payableUntil',
          { date: formatDateTime(order.payableUntil, locale) },
        )}
      </Notice>
    );
  }
  if (order.payment === 'CANCELLING') {
    return (
      <Notice tone="info" title={t('kasl.commerce.result.CANCELLING.title')}>
        {t('kasl.commerce.result.CANCELLING.body')}
      </Notice>
    );
  }
  if (order.voidCause === null) return null;
  return (
    <Notice
      tone="info"
      {...(order.replacedBy === null
        ? {}
        : {
            actions: (
              <Link to={to(orderPath(order.replacedBy, 'confirm'))} className={standaloneLinkClass}>
                {t('kasl.commerce.confirm.changed.link')}
              </Link>
            ),
          })}
    >
      {order.replacedBy === null
        ? t(`kasl.commerce.void.${order.voidCause}`)
        : t('kasl.commerce.void.replacedBy')}
    </Notice>
  );
}
