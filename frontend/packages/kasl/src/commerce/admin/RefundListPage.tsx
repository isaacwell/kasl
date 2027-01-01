import { PageHeader } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import {
  ADMIN_REFUNDS_URL,
  type AdminRefund,
  COMMERCE_WITHDRAWALS_PATH,
  REFUND_FILTERS,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { CommerceList, useRefundColumns } from './parts.tsx';

/** 환급 목록(`/commerce-refunds/refunds`, 메뉴 `commerce-refunds`). 환급의 실행과 다시 요청은 주문 상세에서 한다 */
export function CommerceRefundListPage() {
  const t = useCommerceAdminT();
  const columns = useRefundColumns(true);
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.refunds.title')}
        description={t('kasl.commerceAdmin.refunds.description')}
        parent={{
          to: COMMERCE_WITHDRAWALS_PATH,
          label: t('kasl.commerceAdmin.withdrawals.title'),
        }}
      />
      <PersonalDataNotice />
      <CommerceList<AdminRefund>
        url={ADMIN_REFUNDS_URL}
        filters={REFUND_FILTERS}
        filterLabel={(filter) =>
          t(`kasl.commerceAdmin.refunds.filter.${filter as (typeof REFUND_FILTERS)[number]}`)
        }
        formLabel={t('kasl.commerceAdmin.refunds.form')}
        searchHelp={t('kasl.commerceAdmin.refunds.search.help')}
        caption={t('kasl.commerceAdmin.refunds.caption')}
        summary={(total) => t('kasl.commerceAdmin.refunds.summary', { total })}
        empty={t('kasl.commerceAdmin.refunds.empty')}
        columns={columns}
        getRowId={(refund) => String(refund.id)}
        getRowName={(refund) => refund.orderNumber}
      />
    </>
  );
}
