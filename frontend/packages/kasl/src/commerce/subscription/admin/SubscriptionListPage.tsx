import { LinkButton, TextLink } from '../../../admin/Button.tsx';
import { PageHeader } from '../../../admin/parts.tsx';
import { PersonalDataNotice } from '../../../admin/PersonalDataNotice.tsx';
import { StatusBadge } from '../../../admin/StatusBadge.tsx';
import { CommerceList, useShown } from '../../admin/parts.tsx';
import { SUBSCRIPTION_TONE } from '../parts.tsx';
import {
  ADMIN_SUBSCRIPTIONS_URL,
  type AdminSubscriptionSummary,
  COMMERCE_PRICE_CHANGES_PATH,
  SUBSCRIPTION_FILTERS,
  commerceSubscriptionPath,
} from './api.ts';
import { useSubscriptionAdminT } from './messages/index.ts';
import { RestoreHoldArea } from './restore.tsx';

/** 상태, 결제에 실패한 횟수, 복원 뒤에 관리자가 확인할 것 */
export function AdminSubscriptionStatus({
  subscription,
}: {
  subscription: Pick<
    AdminSubscriptionSummary,
    'status' | 'chargeFailures' | 'restoreReview' | 'refundCheckNeeded'
  >;
}) {
  const t = useSubscriptionAdminT();
  const { status, chargeFailures, restoreReview, refundCheckNeeded } = subscription;
  return (
    <span className="flex flex-wrap items-center gap-2">
      <StatusBadge tone={SUBSCRIPTION_TONE[status]}>
        {t(`kasl.subscriptionAdmin.status.${status}`)}
      </StatusBadge>
      {status === 'PAYMENT_FAILED' && (
        <span>{t('kasl.subscriptionAdmin.failures', { count: chargeFailures })}</span>
      )}
      {restoreReview !== null && (
        <StatusBadge tone="warning">{t('kasl.subscriptionAdmin.review.needed')}</StatusBadge>
      )}
      {refundCheckNeeded && (
        <StatusBadge tone="warning">{t('kasl.subscriptionAdmin.refundCheck.needed')}</StatusBadge>
      )}
    </span>
  );
}

/** 다음에 자동으로 처리하는 것: 결제, 다시 결제, 종료 */
export function useNextStep(): (subscription: AdminSubscriptionSummary) => string {
  const t = useSubscriptionAdminT();
  const { day, won, none } = useShown();
  return ({
    status,
    nextChargeOn,
    nextChargeWon,
    nextRetryOn,
    currentPeriodEnd,
    restoreReview,
  }) => {
    if (restoreReview !== null && (status === 'ACTIVE' || status === 'PAYMENT_FAILED')) {
      return t('kasl.subscriptionAdmin.next.review');
    }
    switch (status) {
      case 'ENDED':
        return none;
      case 'CANCEL_SCHEDULED':
        return t('kasl.subscriptionAdmin.next.end', { date: day(currentPeriodEnd) });
      case 'PAYMENT_FAILED':
        return nextRetryOn === null
          ? none
          : t('kasl.subscriptionAdmin.next.retry', { date: day(nextRetryOn) });
      case 'ACTIVE':
        return nextChargeOn === null
          ? t('kasl.subscriptionAdmin.next.none')
          : t('kasl.subscriptionAdmin.next.charge', {
              date: day(nextChargeOn),
              amount: won(nextChargeWon),
            });
    }
  };
}

/** 정기 결제 목록(`/commerce-subscriptions`). 결제 실패와 해지 예약은 조건으로 모아 확인하고, 목록에서도 글로 표시한다 */
export function CommerceSubscriptionListPage() {
  const t = useSubscriptionAdminT();
  const { won, none } = useShown();
  const nextStep = useNextStep();
  return (
    <>
      <PageHeader
        title={t('kasl.subscriptionAdmin.list.title')}
        description={t('kasl.subscriptionAdmin.list.description')}
        actions={
          <LinkButton to={COMMERCE_PRICE_CHANGES_PATH}>
            {t('kasl.subscriptionAdmin.changes.title')}
          </LinkButton>
        }
      />
      <PersonalDataNotice />
      <RestoreHoldArea />
      <CommerceList<AdminSubscriptionSummary>
        url={ADMIN_SUBSCRIPTIONS_URL}
        filters={SUBSCRIPTION_FILTERS}
        filterLabel={(filter) =>
          t(`kasl.subscriptionAdmin.filter.${filter as (typeof SUBSCRIPTION_FILTERS)[number]}`)
        }
        formLabel={t('kasl.subscriptionAdmin.list.form')}
        searchHelp={t('kasl.subscriptionAdmin.list.search.help')}
        caption={t('kasl.subscriptionAdmin.list.caption')}
        summary={(total) => t('kasl.subscriptionAdmin.list.summary', { total })}
        empty={t('kasl.subscriptionAdmin.list.empty')}
        columns={[
          {
            id: 'firstOrder',
            header: t('kasl.subscriptionAdmin.field.firstOrder'),
            rowHeader: true,
            cell: (row) => (
              <TextLink to={commerceSubscriptionPath(row.id)}>{row.firstOrderNumber}</TextLink>
            ),
          },
          { id: 'name', header: t('kasl.subscription.field.name'), cell: (row) => row.name },
          {
            id: 'buyer',
            header: t('kasl.commerceAdmin.orders.buyer'),
            cell: (row) => row.buyerEmailMasked ?? none,
          },
          {
            id: 'amount',
            header: t('kasl.subscriptionAdmin.field.amount'),
            align: 'end',
            nowrap: true,
            cell: (row) => won(row.amountWon),
          },
          {
            id: 'status',
            header: t('kasl.commerceAdmin.field.status'),
            cell: (row) => <AdminSubscriptionStatus subscription={row} />,
          },
          { id: 'next', header: t('kasl.subscriptionAdmin.field.next'), cell: nextStep },
        ]}
        getRowId={(row) => String(row.id)}
        getRowName={(row) => row.firstOrderNumber}
      />
    </>
  );
}
