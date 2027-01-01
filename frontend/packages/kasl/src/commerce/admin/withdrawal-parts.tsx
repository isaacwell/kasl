import { useQuery } from '@tanstack/react-query';
import type { ReactNode } from 'react';
import { useParams } from 'react-router';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { Notice } from '../../admin/Notice.tsx';
import { BackLink, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { returnCostText } from '../withdrawal-items.tsx';
import {
  type AdminOrderDetail,
  type AdminWithdrawalDetail,
  COMMERCE_ORDERS_MENU,
  COMMERCE_WITHDRAWALS_PATH,
  type RejectionBasis,
  type ShortfallBasis,
  adminOrderUrl,
  adminWithdrawalUrl,
  useCommerceAdminApi,
} from './api.ts';
import { useCommerceAdminT } from './messages/index.ts';
import {
  Facts,
  LineTable,
  WithdrawalDue,
  QueryFailed,
  Section,
  chargeFacts,
  useShown,
} from './parts.tsx';

type Translate = ReturnType<typeof useCommerceAdminT>;

/** 청약철회 하나를 불러와 그린다. 상세와 처리 화면이 함께 사용한다 */
export function WithdrawalScreen({
  children,
}: {
  children: (withdrawal: AdminWithdrawalDetail, reload: () => Promise<unknown>) => ReactNode;
}) {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const withdrawal = useQuery({
    queryKey: apiKey(adminWithdrawalUrl(id)),
    queryFn: ({ signal }) => api.withdrawal(id, { signal }),
    enabled: valid,
    // 열 때마다 열람 기록이 남는 화면이라 저절로 다시 받지 않는다
    refetchOnWindowFocus: false,
  });
  if (!valid || isApiError(withdrawal.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.commerceAdmin.withdrawal.notFound')}
          description={t('kasl.commerceAdmin.withdrawal.notFound.body')}
        />
        <BackLink
          to={COMMERCE_WITHDRAWALS_PATH}
          label={t('kasl.commerceAdmin.withdrawals.title')}
        />
      </>
    );
  }
  if (withdrawal.isPending) return <LoadingState />;
  if (isLoadFailed(withdrawal)) {
    return (
      <QueryFailed
        title={t('kasl.commerceAdmin.withdrawal.title')}
        error={withdrawal.error}
        onRetry={() => void withdrawal.refetch()}
      />
    );
  }
  return <>{children(withdrawal.data, () => withdrawal.refetch())}</>;
}

/** 청약철회의 주문. 주문 메뉴의 권한이 없으면 조회하지 않는다. 할부인지와 일부 환급을 할 수 있는지 확인하는 데 사용한다 */
export function useWithdrawalOrder(orderId: number): AdminOrderDetail | null {
  const api = useCommerceAdminApi();
  const allowed = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  const order = useQuery({
    queryKey: apiKey(adminOrderUrl(orderId)),
    queryFn: ({ signal }) => api.order(orderId, { signal }),
    enabled: allowed,
    retry: false,
    refetchOnWindowFocus: false,
  });
  return order.data ?? null;
}

/** 결제한 카드의 할부 개월 수. 알 수 없으면 null */
export function installmentOf(order: AdminOrderDetail | null): number | null {
  return order?.payments.find((payment) => payment.status === 'PAID')?.installmentMonths ?? null;
}

/**
 * 환급할 금액을 정할 때 확인하는 값. 금액은 계산하지 않는다: 이미 사용한 부분이나 제공한 용역의 대가는 법령이 숫자로 정하지 않아 계산한 값을 표시하면
 * 근거 없는 금액이 기준처럼 보인다.
 */
export function WithdrawalReference({
  withdrawal,
  order,
}: {
  withdrawal: AdminWithdrawalDetail;
  order: AdminOrderDetail | null;
}) {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const { won, day } = useShown();
  const { summary } = withdrawal;
  const months = installmentOf(order);
  const mixed = summary.refundDueRule === 'MIXED';
  const late = (summary.businessDaysLeft ?? 0) < 0 && summary.closedAt === null;
  return (
    <>
      <Section title={t('kasl.commerceAdmin.reference.title')}>
        <Facts
          items={[
            [
              t('kasl.commerce.withdrawal.ground'),
              t(`kasl.commerceAdmin.withdrawal.ground.${summary.ground}`),
            ],
            [t('kasl.commerceAdmin.withdrawal.declaredOn'), day(summary.declaredOn)],
            [
              t('kasl.commerceAdmin.withdrawal.dueOn'),
              <WithdrawalDue key="due" withdrawal={summary} />,
            ],
            [t('kasl.commerce.paid.amount'), won(withdrawal.paidWon)],
            [t('kasl.commerce.field.refunded'), won(withdrawal.refundedWon)],
            [t('kasl.commerceAdmin.amount.pending'), won(withdrawal.refundPendingWon)],
            [t('kasl.commerceAdmin.reference.left'), won(withdrawal.refundableWon)],
            months === null
              ? null
              : [
                  t('kasl.commerce.paid.installment'),
                  months > 1
                    ? t('kasl.commerce.paid.installment.months', { count: months })
                    : t('kasl.commerce.paid.installment.once'),
                ],
          ]}
        />
        {late && (
          <Notice
            tone="danger"
            title={t(
              mixed
                ? 'kasl.commerceAdmin.reference.late.mixed.title'
                : 'kasl.commerceAdmin.reference.late.title',
            )}
          >
            <p>
              {withdrawal.delayInterestWon === null
                ? t('kasl.commerceAdmin.reference.late.unknown')
                : t(
                    mixed
                      ? 'kasl.commerceAdmin.reference.late.mixed.body'
                      : 'kasl.commerceAdmin.reference.late.body',
                    {
                      amount: won(withdrawal.delayInterestWon),
                    },
                  )}
            </p>
          </Notice>
        )}
      </Section>
      <Section title={t('kasl.commerce.lines.title')}>
        <LineTable lines={withdrawal.lines} />
        {withdrawal.charges.length > 0 && (
          <Facts items={chargeFacts(withdrawal.charges, t, locale)} />
        )}
        {withdrawal.returnCost !== null && (
          <p>{returnCostText(withdrawal.returnCost, t, locale)}</p>
        )}
      </Section>
    </>
  );
}

/** 청약철회한 상품의 주문 내용 */
export function withdrawnLines({ items, lines }: AdminWithdrawalDetail) {
  return lines.filter((line) => items.some(({ item }) => item.lineSeq === line.seq));
}

/** 환급할 금액에 관한 법령의 안내(전자상거래법 제18조, 할부거래법 제10조) */
export function RefundLaw({
  withdrawal,
  order,
}: {
  withdrawal: AdminWithdrawalDetail;
  order: AdminOrderDetail | null;
}) {
  const t = useCommerceAdminT();
  const lawBasis = useLawBasis();
  const asAgreed = withdrawal.summary.ground === 'CHANGE_OF_MIND';
  const lines = withdrawnLines(withdrawal);
  const goods = lines.some((line) => line.kind === 'GOODS');
  const services = lines.some((line) => line.kind === 'SERVICE' || line.kind === 'DIGITAL');
  const months = installmentOf(order);
  // 할부거래법의 청약철회에 해당하지 않는 것을 알면 안내하지 않는다. 알 수 없으면 조건과 함께 안내한다
  const installment = asAgreed && goods && (months === null || months >= 3);
  return (
    <Notice title={t('kasl.commerceAdmin.law.title')}>
      <ul className="mb-2 flex list-disc flex-col gap-1 ps-6">
        <li>{t('kasl.commerceAdmin.law.used')}</li>
        {(asAgreed || !goods) && <li>{t('kasl.commerceAdmin.law.noPenalty')}</li>}
        {goods && (
          <li>
            {t(
              withdrawal.returnCost?.kind === 'SELLER'
                ? 'kasl.commerceAdmin.law.returnBySellerTerms'
                : asAgreed
                  ? 'kasl.commerceAdmin.law.returnByBuyer'
                  : 'kasl.commerceAdmin.law.returnBySeller',
            )}
          </li>
        )}
        {services && <li>{t('kasl.commerceAdmin.law.service')}</li>}
        {installment && <li>{t('kasl.commerceAdmin.law.installment')}</li>}
      </ul>
      <HelpParagraph
        subject={t('kasl.commerceAdmin.law.title')}
        basis={lawBasis(
          'ecommerceAct',
          t('kasl.commerceAdmin.law.basis.article'),
          t('kasl.commerceAdmin.law.basis.summary'),
        )}
      >
        {t('kasl.commerceAdmin.law.notCalculated')}
      </HelpParagraph>
    </Notice>
  );
}

/** 적게 환급하는 근거의 이름. API의 타입에 근거가 추가되었는데 문구가 없으면 컴파일되지 않는다 */
export function shortfallText(basis: ShortfallBasis, t: Translate): string {
  return t(`kasl.commerceAdmin.accept.shortfall.${basis}`);
}

/** 거절하는 근거의 이름. API의 타입에 근거가 추가되었는데 문구가 없으면 컴파일되지 않는다 */
export function basisText(basis: RejectionBasis, t: Translate): string {
  return t(`kasl.commerceAdmin.reject.basis.${basis}`);
}
