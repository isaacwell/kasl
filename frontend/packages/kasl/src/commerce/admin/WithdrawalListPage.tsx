import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { LinkButton, TextLink } from '../../admin/Button.tsx';
import { PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { StatusBadge } from '../../admin/StatusBadge.tsx';
import {
  ADMIN_WITHDRAWALS_URL,
  type AdminWithdrawalSummary,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_REFUNDS_PATH,
  COMMERCE_WITHDRAWAL_NEW_PATH,
  WITHDRAWAL_FILTERS,
  commerceWithdrawalPath,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { CommerceList, WithdrawalDue, WithdrawalStatusBadge, useShown } from './parts.tsx';
import { RefundRestoreArea } from './restore.tsx';

/**
 * 청약철회 목록(`/commerce-refunds`, 메뉴 `commerce-refunds`). 환급 기한과 남은 영업일을 표시한다. 처리를 기다리는 신청은 환급 기한이 가까운 순서다.
 * 결제의 점검 알림이 이 화면을 열므로 백업에서 복원한 뒤의 환급 안내도 여기에 표시한다.
 */
export function CommerceWithdrawalListPage() {
  const t = useCommerceAdminT();
  const { day, time } = useShown();
  // 한 주문에 신청이 여러 건 있을 수 있어 주문 번호만으로는 구분되지 않는다
  const nameOf = (row: AdminWithdrawalSummary) =>
    t('kasl.commerceAdmin.withdrawals.name', {
      number: row.orderNumber,
      time: time(row.receivedAt),
    });
  const canUpdate = useCan(`${COMMERCE_REFUNDS_MENU}:UPDATE`);
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.withdrawals.title')}
        description={t('kasl.commerceAdmin.withdrawals.description')}
        actions={
          <>
            <LinkButton to={COMMERCE_REFUNDS_PATH}>
              {t('kasl.commerceAdmin.refunds.title')}
            </LinkButton>
            {canUpdate && (
              <LinkButton to={COMMERCE_WITHDRAWAL_NEW_PATH}>
                {t('kasl.commerceAdmin.register.title')}
              </LinkButton>
            )}
          </>
        }
      />
      <PersonalDataNotice />
      <RefundRestoreArea />
      <CommerceList<AdminWithdrawalSummary>
        url={ADMIN_WITHDRAWALS_URL}
        filters={WITHDRAWAL_FILTERS}
        filterLabel={(filter) =>
          t(
            `kasl.commerceAdmin.withdrawals.filter.${filter as (typeof WITHDRAWAL_FILTERS)[number]}`,
          )
        }
        formLabel={t('kasl.commerceAdmin.withdrawals.form')}
        searchHelp={t('kasl.commerceAdmin.withdrawals.search.help')}
        caption={t('kasl.commerceAdmin.withdrawals.caption')}
        summary={(total, filter) =>
          t(
            filter === 'REQUESTED' || filter === 'REFUNDING'
              ? 'kasl.commerceAdmin.withdrawals.summaryDue'
              : 'kasl.commerceAdmin.withdrawals.summary',
            { total },
          )
        }
        empty={t('kasl.commerceAdmin.withdrawals.empty')}
        columns={[
          {
            id: 'order',
            header: t('kasl.commerce.field.number'),
            rowHeader: true,
            cell: (row) => <TextLink to={commerceWithdrawalPath(row.id)}>{nameOf(row)}</TextLink>,
          },
          {
            id: 'ground',
            header: t('kasl.commerce.withdrawal.ground'),
            cell: (row) => t(`kasl.commerceAdmin.withdrawal.ground.${row.ground}`),
          },
          {
            id: 'status',
            header: t('kasl.commerceAdmin.field.status'),
            cell: (row) => (
              <span className="flex flex-wrap items-center gap-1">
                <WithdrawalStatusBadge status={row.status} partlyRejected={row.partlyRejected} />
                {row.status === 'ACCEPTED' && row.closedAt === null && (
                  <StatusBadge tone="warning">
                    {t('kasl.commerceAdmin.withdrawal.flag.refunding')}
                  </StatusBadge>
                )}
                {row.deliveryFailed && (
                  <StatusBadge tone="danger">
                    {t('kasl.commerceAdmin.withdrawal.flag.delivery')}
                  </StatusBadge>
                )}
              </span>
            ),
          },
          {
            id: 'declaredOn',
            header: t('kasl.commerceAdmin.withdrawal.declaredOn'),
            nowrap: true,
            cell: (row) => day(row.declaredOn),
          },
          {
            id: 'due',
            header: t('kasl.commerceAdmin.withdrawal.dueOn'),
            cell: (row) => <WithdrawalDue withdrawal={row} />,
          },
        ]}
        getRowId={(row) => String(row.id)}
        getRowName={nameOf}
      />
    </>
  );
}
