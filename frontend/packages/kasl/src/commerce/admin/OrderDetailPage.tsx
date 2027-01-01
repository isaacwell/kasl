import { useQuery, useQueryClient } from '@tanstack/react-query';
import { Fragment, type Ref, useLayoutEffect, useState } from 'react';
import { useLocation, useNavigate, useParams } from 'react-router';
import { ActionStatus, useActionStatus } from '../../admin/ActionStatus.tsx';
import { ADMIN_MAIN_ID } from '../../admin/AdminLayout.tsx';
import { ConfirmDialog, ReasonDialog } from '../../admin/AdminDialog.tsx';
import { useCan } from '../../admin/auth/AuthProvider.tsx';
import { Button, LinkButton, TextLink } from '../../admin/Button.tsx';
import { DataTable } from '../../admin/DataTable.tsx';
import { LeaveGuardScope } from '../../admin/LeaveGuardScope.tsx';
import { useManageAction } from '../../admin/manage/actions.ts';
import { Notice } from '../../admin/Notice.tsx';
import { BackLink, LoadingState, PageHeader, useBodyShown } from '../../admin/parts.tsx';
import { PersonalDataNotice } from '../../admin/PersonalDataNotice.tsx';
import { useLanguageName } from '../../admin/type-names.ts';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { focusByCode, useHeadingFocus, useRemovedRowFocus } from '../../headless/a11y/focus.tsx';
import type { MenuAction } from '../../headless/a11y/menu.tsx';
import { useLocale } from '../../i18n/react.tsx';
import { returnCostText } from '../withdrawal-items.tsx';
import {
  ADMIN_ORDERS_URL,
  type AdminOrderDetail,
  type AdminPayment,
  type AdminRefund,
  COMMERCE_ORDERS_MENU,
  COMMERCE_ORDERS_PATH,
  COMMERCE_REFUNDS_MENU,
  ORDER_REFUNDS_ID,
  adminOrderUrl,
  commerceOrderPath,
  orderRefundAnchor,
  commerceWithdrawalNewPathFor,
  commerceRefundCorrectionPath,
  commerceWithdrawalPath,
  useCommerceAdminApi,
} from './api.ts';
import {
  COMMERCE_SUBSCRIPTIONS_MENU,
  commerceSubscriptionPath,
} from '../subscription/admin/api.ts';
import { useSubscriptionAdminT } from '../subscription/admin/messages/index.ts';
import { useCommerceAdminT } from './messages/index.ts';
import { SupplyDialog } from './SupplyDialog.tsx';
import {
  WithdrawalDue,
  type Fact,
  Facts,
  LineTable,
  OrderStatusBadge,
  QueryFailed,
  DelayInterestNotice,
  ProviderRefundNotice,
  Section,
  WithdrawalStatusBadge,
  actorText,
  chargeFacts,
  owesDelayInterest,
  useRefundColumns,
  useShown,
} from './parts.tsx';
import {
  DelayInterestDialog,
  ManualRefundDialog,
  ManualReplacementDialog,
  RefundDialog,
  RefundDismissalDialog,
} from './RefundDialogs.tsx';

/** 주문 상세(`/commerce-orders/:id`, 메뉴 `commerce-orders`). 구매자의 연락처가 있어 열람 기록이 남는다 */
export function CommerceOrderDetailPage() {
  const t = useCommerceAdminT();
  const api = useCommerceAdminApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const order = useQuery({
    queryKey: apiKey(adminOrderUrl(id)),
    queryFn: ({ signal }) => api.order(id, { signal }),
    enabled: valid,
    // 열 때마다 열람 기록이 남는 화면이라 저절로 다시 받지 않는다
    refetchOnWindowFocus: false,
  });
  if (!valid || isApiError(order.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.commerceAdmin.order.notFound')}
          description={t('kasl.commerceAdmin.order.notFound.body')}
        />
        <BackLink to={COMMERCE_ORDERS_PATH} label={t('kasl.commerceAdmin.orders.title')} />
      </>
    );
  }
  if (order.isPending) return <LoadingState />;
  if (isLoadFailed(order)) {
    return (
      <QueryFailed
        title={t('kasl.commerceAdmin.order.title')}
        error={order.error}
        onRetry={() => void order.refetch()}
      />
    );
  }
  return (
    <LeaveGuardScope>
      <Detail key={id} order={order.data} reload={() => order.refetch()} />
    </LeaveGuardScope>
  );
}

type Opened =
  | 'supply'
  | 'retry'
  | 'cancelPayment'
  | 'resend'
  | 'refund'
  | 'manualRefund'
  | { retry: AdminRefund }
  | { same: AdminRefund }
  /** 다시 조회하면 금액이 달라질 수 있어 번호만 보관한다 */
  | { replace: number }
  | { interest: number }
  | { dismiss: number };

function Detail({ order, reload }: { order: AdminOrderDetail; reload: () => Promise<unknown> }) {
  const t = useCommerceAdminT();
  const locale = useLocale();
  const api = useCommerceAdminApi();
  const queryClient = useQueryClient();
  const languageName = useLanguageName();
  const { won, time } = useShown();
  const canUpdate = useCan(`${COMMERCE_ORDERS_MENU}:UPDATE`);
  const canRefund = useCan(`${COMMERCE_REFUNDS_MENU}:UPDATE`);
  const [opened, setOpened] = useState<Opened | null>(null);
  const status = useActionStatus();
  const { busy, runAt } = useManageAction({ onConflict: reload });
  const [actionsRef, focusActions] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  const [refundsRef, focusRefunds] = useHeadingFocus();
  const { hash, key } = useLocation();
  const shown = useBodyShown();
  // 환급 내역이나 환급 하나로 이동하는 링크로 왔으면 그 제목이나 행으로 초점을 옮긴다. 화면을 감춰 둔 동안에는 옮길 수 없다
  useLayoutEffect(() => {
    if (!shown) return;
    if (hash === `#${ORDER_REFUNDS_ID}` && refundsRef.current !== null) {
      refundsRef.current.tabIndex = -1;
      refundsRef.current.scrollIntoView({ block: 'start' });
      focusByCode(refundsRef.current);
    } else if (hash.startsWith(`#${orderRefundAnchor('')}`)) {
      const row = document.getElementById(hash.slice(1));
      row?.scrollIntoView({ block: 'center' });
      if (row !== null) focusByCode(row);
    }
    // 같은 링크를 다시 눌러도 옮긴다
  }, [shown, hash, key, refundsRef]);
  const showRefunds = () => {
    setOpened(null);
    focusRefunds();
  };
  const { actions } = order;
  const close = () => {
    setOpened(null);
  };

  /** 처리를 마쳤다: 최신 내용을 표시하고, 버튼이 사라질 수 있으므로 구역의 제목으로 초점을 옮긴다 */
  const finished = async (message: string, updated?: AdminOrderDetail) => {
    if (updated === undefined) await reload();
    else queryClient.setQueryData(apiKey(adminOrderUrl(order.id)), updated);
    await queryClient.invalidateQueries({ queryKey: [ADMIN_ORDERS_URL], refetchType: 'none' });
    setOpened(null);
    focusActions();
    status.finish(message);
  };
  const act = (send: () => Promise<AdminOrderDetail>, message: string) => {
    runAt(status, async () => {
      try {
        await finished(message, await send());
      } catch (error) {
        // 처리에 실패하면 실패 횟수와 오류가 달라지므로 다시 받는다
        await reload();
        throw error;
      }
      return null;
    });
  };
  const record = typeof opened === 'object' ? opened : null;
  const retryRefund = record !== null && 'retry' in record ? record.retry : null;
  const sameRefund = record !== null && 'same' in record ? record.same : null;
  const refundOf = (id: number | null) => order.refunds.find((refund) => refund.id === id);
  const replaced = refundOf(record !== null && 'replace' in record ? record.replace : null);
  const owing = refundOf(record !== null && 'interest' in record ? record.interest : null);
  const dismissed = refundOf(record !== null && 'dismiss' in record ? record.dismiss : null);

  const updatable =
    canUpdate &&
    (actions.supply || actions.checkPayment || actions.retry || actions.resendContract);
  const refundable = canRefund && (actions.cancelPayment || actions.refund);
  const registrable =
    canRefund &&
    order.confirmedAt !== null &&
    // 처리하는 중인 신청이 있어도 남은 상품은 따로 신청할 수 있다
    order.lines.some((line) => line.quantity > line.withdrawnQuantity);
  return (
    <>
      <PageHeader
        title={t('kasl.commerceAdmin.order.heading', { number: order.orderNumber })}
        parent={{ to: COMMERCE_ORDERS_PATH, label: t('kasl.commerceAdmin.orders.title') }}
      />
      <PersonalDataNotice />
      <Problems order={order} />

      <Section title={t('kasl.commerceAdmin.order.actions')} headingRef={actionsRef}>
        {!updatable && !refundable && !registrable ? (
          <p>{t('kasl.commerceAdmin.order.noActions')}</p>
        ) : (
          <div className="flex flex-wrap gap-2">
            {canUpdate && actions.supply && (
              <Button
                onClick={() => {
                  setOpened('supply');
                }}
              >
                {t('kasl.commerceAdmin.supply.title')}
              </Button>
            )}
            {canUpdate && actions.checkPayment && (
              <Button
                aria-disabled={busy ? true : undefined}
                onClick={() => {
                  act(
                    () => api.checkPayment(order.id),
                    t('kasl.commerceAdmin.order.checkPayment.done'),
                  );
                }}
              >
                {t('kasl.commerceAdmin.order.checkPayment')}
              </Button>
            )}
            {canUpdate && actions.retry && (
              <Button
                onClick={() => {
                  setOpened('retry');
                }}
              >
                {t('kasl.commerceAdmin.order.retry')}
              </Button>
            )}
            {canUpdate && actions.resendContract && (
              <Button
                onClick={() => {
                  setOpened('resend');
                }}
              >
                {t('kasl.commerceAdmin.contract.resend')}
              </Button>
            )}
            {registrable && (
              <LinkButton to={commerceWithdrawalNewPathFor(order.id)}>
                {t('kasl.commerceAdmin.register.title')}
              </LinkButton>
            )}
            {canRefund && actions.refund && (
              <>
                <Button
                  onClick={() => {
                    setOpened('refund');
                  }}
                >
                  {t('kasl.commerceAdmin.refund.create')}
                </Button>
                <Button
                  onClick={() => {
                    setOpened('manualRefund');
                  }}
                >
                  {t('kasl.commerceAdmin.manual.title')}
                </Button>
              </>
            )}
            {canRefund && actions.cancelPayment && (
              <Button
                variant="danger"
                onClick={() => {
                  setOpened('cancelPayment');
                }}
              >
                {t('kasl.commerceAdmin.order.cancelPayment')}
              </Button>
            )}
          </div>
        )}
        {!canUpdate && !canRefund && <p>{t('kasl.commerceAdmin.order.noPermission')}</p>}
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
        <ActionStatus state={status.state} />
      </Section>

      <Section title={t('kasl.commerceAdmin.order.section')}>
        <Facts
          items={[
            [t('kasl.commerceAdmin.field.status'), <OrderStatusBadge key="status" order={order} />],
            order.voidCause === null
              ? null
              : [
                  t('kasl.commerceAdmin.order.voidCause'),
                  t(`kasl.commerceAdmin.order.void.${order.voidCause}`),
                ],
            order.voidReason === null
              ? null
              : [t('kasl.commerceAdmin.order.voidReason'), order.voidReason],
            order.voidedAt === null
              ? null
              : [
                  t('kasl.commerceAdmin.order.voidedAt'),
                  t('kasl.commerceAdmin.order.by', {
                    time: time(order.voidedAt),
                    actor: actorText(order.voidedBy, t),
                  }),
                ],
            [
              t('kasl.commerceAdmin.order.placedAt'),
              t('kasl.commerceAdmin.order.by', {
                time: time(order.placedAt),
                actor: actorText(order.placedBy, t),
              }),
            ],
            [
              t('kasl.commerceAdmin.order.payableUntil'),
              order.payableUntil === null
                ? t('kasl.commerceAdmin.order.flag.noDeadline')
                : time(order.payableUntil),
            ],
            [
              t('kasl.commerceAdmin.order.confirmedAt'),
              order.confirmedAt === null
                ? t('kasl.commerceAdmin.order.notConfirmed')
                : time(order.confirmedAt),
            ],
            order.completedAt === null
              ? null
              : [
                  // 계약이 취소된 주문도 끝난 시각을 같은 값으로 받는다. 공급하지 않았으므로 이름을 구분한다
                  order.status === 'CANCELLED'
                    ? t('kasl.commerceAdmin.order.cancelledAt')
                    : t('kasl.commerceAdmin.order.completedAt'),
                  time(order.completedAt),
                ],
            order.cycleNo === null
              ? null
              : [
                  t('kasl.commerce.field.cycle'),
                  t('kasl.commerce.field.cycleValue', { count: order.cycleNo }),
                ],
            order.siteReference === null
              ? null
              : [t('kasl.commerceAdmin.order.siteReference'), order.siteReference],
            [t('kasl.commerceAdmin.order.locale'), languageName(order.locale)],
          ]}
        />
        <SubscriptionLink id={order.subscriptionId} />
        {/* 금액이나 내용을 변경하면 새 주문으로 대체한다: 이전 주문과 새 주문을 서로 연결해 표시한다 */}
        {(order.replaces !== null || order.replacedBy !== null) && (
          <ul className="flex flex-col gap-2" data-kasl-order-history="">
            {order.replaces !== null && (
              <li>
                {t('kasl.commerceAdmin.order.replaces')}{' '}
                <TextLink to={commerceOrderPath(order.replaces.id)}>
                  {t('kasl.commerceAdmin.order.related', {
                    number: order.replaces.orderNumber,
                    amount: won(order.replaces.totalWon),
                    time: time(order.replaces.placedAt),
                  })}
                </TextLink>
              </li>
            )}
            {order.replacedBy !== null && (
              <li>
                {t('kasl.commerceAdmin.order.replacedBy')}{' '}
                <TextLink to={commerceOrderPath(order.replacedBy.id)}>
                  {t('kasl.commerceAdmin.order.related', {
                    number: order.replacedBy.orderNumber,
                    amount: won(order.replacedBy.totalWon),
                    time: time(order.replacedBy.placedAt),
                  })}
                </TextLink>
              </li>
            )}
          </ul>
        )}
      </Section>

      <Section title={t('kasl.commerce.lines.title')}>
        <LineTable lines={order.lines} />
        <Facts
          items={[
            ...chargeFacts(order.charges, t, locale),
            [t('kasl.commerce.amounts.total'), won(order.totalWon)],
            [t('kasl.commerce.paid.amount'), won(order.paidWon)],
            [t('kasl.commerce.field.refunded'), won(order.refundedWon)],
          ]}
        />
        {order.returnCost !== null && <p>{returnCostText(order.returnCost, t, locale)}</p>}
      </Section>

      <Section title={t('kasl.commerce.buyer.title')}>
        <Contact
          contact={order.buyer}
          before={[
            [
              t('kasl.commerceAdmin.order.member'),
              order.memberId === null
                ? order.memberWithdrawn
                  ? t('kasl.commerceAdmin.order.memberLeft')
                  : t('kasl.commerceAdmin.none')
                : t('kasl.commerceAdmin.actor.member', { id: order.memberId }),
            ],
          ]}
        />
        {order.recipient !== null && (
          <>
            <h3 className="font-bold">{t('kasl.commerce.recipient.title')}</h3>
            <Contact contact={order.recipient} />
          </>
        )}
      </Section>

      <Payments payments={order.payments} />
      <Refunds order={order} canRetry={canRefund} headingRef={refundsRef} onOpen={setOpened} />
      <Withdrawals order={order} />
      <Contract order={order} />

      {opened === 'supply' && (
        <SupplyDialog
          order={order}
          onClose={close}
          onFailed={() => void reload()}
          onDone={(updated) => finished(t('kasl.commerceAdmin.supply.done'), updated)}
        />
      )}
      {opened === 'refund' && (
        <RefundDialog
          order={order}
          onClose={close}
          onFailed={() => void reload()}
          onShowRefunds={showRefunds}
          onDone={() => finished(t('kasl.commerceAdmin.refund.done'))}
        />
      )}
      {opened === 'manualRefund' && (
        <ManualRefundDialog
          order={order}
          onClose={close}
          onFailed={() => void reload()}
          onShowRefunds={showRefunds}
          onDone={() => finished(t('kasl.commerceAdmin.manual.done'))}
        />
      )}
      {replaced !== undefined && (
        <ManualReplacementDialog
          refund={replaced}
          onClose={close}
          onFailed={() => void reload()}
          onDone={(message) => finished(message)}
        />
      )}
      {dismissed !== undefined && (
        <RefundDismissalDialog
          refund={dismissed}
          onClose={close}
          onFailed={() => void reload()}
          onDone={(message) => finished(message)}
        />
      )}
      {owing !== undefined && (
        <DelayInterestDialog
          refund={owing}
          onClose={close}
          onFailed={() => void reload()}
          onDone={(message) => finished(message)}
        />
      )}
      <ConfirmDialog
        open={opened === 'retry'}
        title={t('kasl.commerceAdmin.order.retry')}
        description={t('kasl.commerceAdmin.order.retry.body')}
        confirmLabel={t('kasl.commerceAdmin.order.retry')}
        busy={busy}
        onCancel={close}
        onConfirm={() => {
          act(() => api.retryOrder(order.id), t('kasl.commerceAdmin.order.retry.done'));
        }}
      />
      <ConfirmDialog
        open={opened === 'resend'}
        title={t('kasl.commerceAdmin.contract.resend')}
        description={t(
          order.contract?.sellerAddressIncluded === false
            ? 'kasl.commerceAdmin.contract.resend.rewrite'
            : 'kasl.commerceAdmin.contract.resend.body',
          { email: order.buyer.email ?? t('kasl.commerceAdmin.none') },
        )}
        confirmLabel={t('kasl.commerceAdmin.contract.resend')}
        busy={busy}
        onCancel={close}
        onConfirm={() => {
          act(() => api.resendContract(order.id), t('kasl.commerceAdmin.contract.resend.done'));
        }}
      />
      <ReasonDialog
        open={opened === 'cancelPayment'}
        title={t('kasl.commerceAdmin.order.cancelPayment')}
        description={t('kasl.commerceAdmin.order.cancelPayment.body', {
          amount: won(order.paidWon),
        })}
        confirmLabel={t('kasl.commerceAdmin.order.cancelPayment')}
        reasonHelp={t('kasl.commerceAdmin.order.cancelPayment.reasonHelp')}
        danger
        busy={busy}
        onCancel={close}
        onConfirm={(reason) => {
          act(
            () => api.cancelPayment(order.id, reason),
            t('kasl.commerceAdmin.order.cancelPayment.done'),
          );
        }}
      />
      <ConfirmDialog
        open={retryRefund !== null}
        title={t('kasl.commerceAdmin.refund.retry')}
        description={t(
          (retryRefund?.confirmableWon ?? 0) > 0
            ? 'kasl.commerceAdmin.refund.retry.found'
            : 'kasl.commerceAdmin.refund.retry.body',
          {
            amount: won(retryRefund?.amountWon ?? null),
            found: won(retryRefund?.confirmableWon ?? null),
          },
        )}
        confirmLabel={t('kasl.commerceAdmin.refund.retry')}
        busy={busy}
        onCancel={close}
        onConfirm={() => {
          if (retryRefund === null) return;
          runAt(status, async () => {
            await api.retryRefund(retryRefund.id);
            await finished(t('kasl.commerceAdmin.refund.retry.done'));
            return null;
          });
        }}
      />
      <ConfirmDialog
        open={sameRefund !== null}
        title={t('kasl.commerceAdmin.same.title')}
        description={t('kasl.commerceAdmin.same.body')}
        confirmLabel={t('kasl.commerceAdmin.same.submit')}
        busy={busy}
        onCancel={close}
        onConfirm={() => {
          if (sameRefund === null) return;
          runAt(status, async () => {
            await api.confirmProviderRefund(sameRefund.id);
            await finished(t('kasl.commerceAdmin.same.done'));
            return null;
          });
        }}
      >
        <Facts
          items={[
            [t('kasl.commerceAdmin.same.failed'), won(sameRefund?.manualAmountWon ?? null)],
            [t('kasl.commerceAdmin.same.found'), won(sameRefund?.confirmableWon ?? null)],
            [
              t('kasl.commerceAdmin.same.rest'),
              won((sameRefund?.manualAmountWon ?? 0) - (sameRefund?.confirmableWon ?? 0)),
            ],
          ]}
        />
      </ConfirmDialog>
    </>
  );
}

/** 처리하지 못한 것과 그 오류, 관리자가 할 수 있는 일 */
function Problems({ order }: { order: AdminOrderDetail }) {
  const t = useCommerceAdminT();
  const { time, none } = useShown();
  const paidPending = order.status === 'PENDING' && order.paidWon > 0;
  const failure = order.followupFailure;
  const guard = order.guardFailure;
  if (!paidPending && failure === null && guard === null) return null;
  return (
    <div className="mb-6 flex flex-col gap-3" data-kasl-order-problems="">
      {(paidPending || failure !== null) && (
        <Notice
          tone={failure === null ? 'warning' : 'danger'}
          title={t(
            paidPending
              ? 'kasl.commerceAdmin.order.status.PAID_PENDING'
              : 'kasl.commerceAdmin.order.flag.followup',
          )}
        >
          {paidPending && <p>{t('kasl.commerceAdmin.order.followup.body')}</p>}
          {failure !== null && (
            <p>
              {t('kasl.commerceAdmin.order.followup.failed', {
                count: failure.count,
                time: time(failure.failedAt),
                error: failure.error ?? none,
              })}
            </p>
          )}
        </Notice>
      )}
      {guard !== null && (
        <Notice tone="warning" title={t('kasl.commerceAdmin.order.guard.title')}>
          <p>
            {t('kasl.commerceAdmin.order.guard.body', {
              time: time(guard.failedAt),
              error: guard.error ?? none,
            })}
          </p>
        </Notice>
      )}
    </div>
  );
}

function Contact({
  contact,
  before = [],
}: {
  contact: AdminOrderDetail['buyer'];
  before?: readonly Fact[];
}) {
  const t = useCommerceAdminT();
  const { none } = useShown();
  const erased =
    contact.name === null &&
    contact.email === null &&
    contact.phone === null &&
    contact.address === null;
  return (
    <Facts
      items={[
        ...before,
        // 이름을 받지 않은 주문은 이메일 주소로 구매자를 구분한다
        [
          t('kasl.commerce.contact.name'),
          contact.name ??
            (erased
              ? t('kasl.commerceAdmin.contact.erased')
              : t('kasl.commerceAdmin.contact.noName')),
        ],
        contact.email === null ? null : [t('kasl.commerce.contact.email'), contact.email],
        contact.phone === null && erased
          ? null
          : [t('kasl.commerce.contact.phone'), contact.phone ?? none],
        contact.address === null ? null : [t('kasl.commerce.contact.address'), contact.address],
      ]}
    />
  );
}

/** 결제 시도. 실패한 시도도 남긴다: 구매자의 문의에 답하려면 언제 어떻게 끝났는지 확인해야 한다 */
function Payments({ payments }: { payments: readonly AdminPayment[] }) {
  const t = useCommerceAdminT();
  const { won, time, none } = useShown();
  return (
    <Section title={t('kasl.commerceAdmin.payment.title')}>
      <DataTable
        caption={t('kasl.commerceAdmin.payment.title')}
        captionHidden
        empty={t('kasl.commerceAdmin.payment.empty')}
        columns={[
          {
            id: 'createdAt',
            header: t('kasl.commerceAdmin.payment.createdAt'),
            rowHeader: true,
            nowrap: true,
            cell: (payment) => time(payment.createdAt),
          },
          {
            id: 'status',
            header: t('kasl.commerceAdmin.field.status'),
            cell: (payment) => (
              <span className="flex flex-col">
                <span>{t(`kasl.commerceAdmin.payment.status.${payment.status}`)}</span>
                {payment.failure !== null && (
                  <span>{t(`kasl.commerce.result.FAILED.${payment.failure}`)}</span>
                )}
                {payment.failureText !== null && <span>{payment.failureText}</span>}
                {payment.failureCode !== null && (
                  <span className="text-text-muted">
                    {t('kasl.commerceAdmin.payment.failureCode', { code: payment.failureCode })}
                  </span>
                )}
                {payment.lastCheckedAt !== null && payment.closedAt === null && (
                  <span className="text-text-muted">
                    {t('kasl.commerceAdmin.payment.checkedAt', {
                      time: time(payment.lastCheckedAt),
                    })}
                  </span>
                )}
              </span>
            ),
          },
          {
            id: 'amount',
            header: t('kasl.commerceAdmin.payment.amount'),
            nowrap: true,
            align: 'end',
            cell: (payment) => won(payment.capturedWon ?? payment.amountWon),
          },
          {
            id: 'method',
            header: t('kasl.commerce.paid.method'),
            cell: (payment) => (
              <span className="flex flex-col">
                <span>
                  {payment.method === null
                    ? none
                    : t(`kasl.commerce.paid.method.${payment.method}`)}
                </span>
                {payment.installmentMonths !== null && (
                  <span>
                    {payment.installmentMonths > 1
                      ? t('kasl.commerceAdmin.payment.installment', {
                          count: payment.installmentMonths,
                        })
                      : t('kasl.commerce.paid.installment.once')}
                  </span>
                )}
                {payment.origin === 'RECURRING' && (
                  <span>{t('kasl.commerceAdmin.payment.recurring')}</span>
                )}
              </span>
            ),
          },
          {
            id: 'reference',
            header: t('kasl.commerceAdmin.payment.reference'),
            cell: (payment) => (
              <span className="flex flex-col wrap-anywhere">
                {payment.approvalNumber !== null && (
                  <span>
                    {t('kasl.commerceAdmin.payment.approvalNumber', {
                      number: payment.approvalNumber,
                    })}
                  </span>
                )}
                {payment.providerPaymentId !== null && (
                  <span>
                    {t('kasl.commerceAdmin.payment.providerId', { id: payment.providerPaymentId })}
                  </span>
                )}
                <span>
                  {t('kasl.commerceAdmin.payment.attemptRef', { ref: payment.attemptRef })}
                </span>
              </span>
            ),
          },
        ]}
        rows={payments}
        getRowId={(payment) => String(payment.id)}
        getRowName={(payment) => time(payment.createdAt)}
      />
    </Section>
  );
}

function Refunds({
  order,
  canRetry,
  headingRef,
  onOpen,
}: {
  order: AdminOrderDetail;
  canRetry: boolean;
  headingRef: Ref<HTMLHeadingElement>;
  onOpen: (opened: Opened) => void;
}) {
  const t = useCommerceAdminT();
  const { time } = useShown();
  const columns = useRefundColumns(false);
  const navigate = useNavigate();
  const actionsOf = (refund: AdminRefund): MenuAction[] => [
    ...(refund.confirmableWon !== null
      ? [
          {
            id: 'same',
            label: t('kasl.commerceAdmin.same.title'),
            onSelect: () => {
              onOpen({ same: refund });
            },
          },
        ]
      : []),
    ...(refund.retryable
      ? [
          {
            id: 'retry',
            label: t('kasl.commerceAdmin.refund.retry'),
            onSelect: () => {
              onOpen({ retry: refund });
            },
          },
        ]
      : []),
    ...(refund.manuallyReplaceable
      ? [
          {
            id: 'replace',
            label: t('kasl.commerceAdmin.replace.title'),
            onSelect: () => {
              onOpen({ replace: refund.id });
            },
          },
        ]
      : []),
    ...(refund.correctable
      ? [
          {
            id: 'correct',
            label: t('kasl.commerceAdmin.correct.title'),
            onSelect: () => {
              void navigate(commerceRefundCorrectionPath(refund.id));
            },
          },
        ]
      : []),
    ...(refund.dismissible
      ? [
          {
            id: 'dismiss',
            label: t('kasl.commerceAdmin.dismiss.title'),
            onSelect: () => {
              onOpen({ dismiss: refund.id });
            },
          },
        ]
      : []),
    ...(owesDelayInterest(refund)
      ? [
          {
            id: 'interest',
            label: t('kasl.commerceAdmin.interest.title'),
            onSelect: () => {
              onOpen({ interest: refund.id });
            },
          },
        ]
      : []),
  ];
  return (
    <Section
      title={t('kasl.commerceAdmin.refunds.title')}
      anchor={ORDER_REFUNDS_ID}
      headingRef={headingRef}
    >
      <DelayInterestNotice refunds={order.refunds} />
      <ProviderRefundNotice refunds={order.refunds} />
      <DataTable
        caption={t('kasl.commerceAdmin.refunds.title')}
        captionHidden
        empty={t('kasl.commerceAdmin.refunds.emptyOrder')}
        columns={columns}
        rows={order.refunds}
        getRowId={(refund) => String(refund.id)}
        getRowName={(refund) => time(refund.requestedAt)}
        {...(canRetry && order.refunds.some((refund) => actionsOf(refund).length > 0)
          ? { rowActions: actionsOf }
          : {})}
      />
    </Section>
  );
}

function Withdrawals({ order }: { order: AdminOrderDetail }) {
  const t = useCommerceAdminT();
  const { day, time } = useShown();
  const canView = useCan(`${COMMERCE_REFUNDS_MENU}:VIEW`);
  return (
    <Section title={t('kasl.commerceAdmin.order.withdrawals')}>
      <DataTable
        caption={t('kasl.commerceAdmin.order.withdrawals')}
        captionHidden
        empty={t('kasl.commerceAdmin.order.withdrawals.empty')}
        columns={[
          {
            id: 'receivedAt',
            header: t('kasl.commerceAdmin.withdrawals.receivedAt'),
            rowHeader: true,
            nowrap: true,
            cell: (withdrawal) =>
              canView ? (
                <TextLink to={commerceWithdrawalPath(withdrawal.id)}>
                  {time(withdrawal.receivedAt)}
                </TextLink>
              ) : (
                time(withdrawal.receivedAt)
              ),
          },
          {
            id: 'declaredOn',
            header: t('kasl.commerceAdmin.withdrawal.declaredOn'),
            nowrap: true,
            cell: (withdrawal) => day(withdrawal.declaredOn),
          },
          {
            id: 'status',
            header: t('kasl.commerceAdmin.field.status'),
            cell: (withdrawal) => (
              <WithdrawalStatusBadge
                status={withdrawal.status}
                partlyRejected={withdrawal.partlyRejected}
              />
            ),
          },
          {
            id: 'ground',
            header: t('kasl.commerce.withdrawal.ground'),
            cell: (withdrawal) => t(`kasl.commerceAdmin.withdrawal.ground.${withdrawal.ground}`),
          },
          {
            id: 'due',
            header: t('kasl.commerceAdmin.withdrawal.dueOn'),
            cell: (withdrawal) => <WithdrawalDue withdrawal={withdrawal} />,
          },
        ]}
        rows={order.withdrawals}
        getRowId={(withdrawal) => String(withdrawal.id)}
        getRowName={(withdrawal) => time(withdrawal.receivedAt)}
      />
    </Section>
  );
}

/** 계약 문서 하나를 작성한 시각과 발송 결과 */
function ContractFacts({ contract }: { contract: NonNullable<AdminOrderDetail['contract']> }) {
  const t = useCommerceAdminT();
  const { time } = useShown();
  return (
    <Facts
      items={[
        [t('kasl.commerceAdmin.contract.createdAt'), time(contract.createdAt)],
        [
          t('kasl.commerceAdmin.contract.sentAt'),
          contract.sentAt === null
            ? t('kasl.commerceAdmin.contract.notSent')
            : time(contract.sentAt),
        ],
        contract.deliveryFailedAt === null
          ? null
          : [
              t('kasl.commerceAdmin.contract.failedAt'),
              t('kasl.commerceAdmin.contract.failed', { time: time(contract.deliveryFailedAt) }),
            ],
      ]}
    />
  );
}

/** 계약 내용을 적은 문서의 발송과, 구매자가 확인한 문구의 기록 */
function Contract({ order }: { order: AdminOrderDetail }) {
  const t = useCommerceAdminT();
  const { time } = useShown();
  const languageName = useLanguageName();
  const { contract, earlierContracts } = order;
  const lineName = (seq: number | null) =>
    seq === null ? null : (order.lines.find((line) => line.seq === seq)?.name ?? null);
  return (
    <Section title={t('kasl.commerceAdmin.contract.title')}>
      {contract === null ? (
        <p>{t('kasl.commerceAdmin.contract.none')}</p>
      ) : (
        <>
          <ContractFacts contract={contract} />
          {!contract.sellerAddressIncluded && (
            <Notice tone="warning">{t('kasl.commerceAdmin.contract.noAddress')}</Notice>
          )}
          {earlierContracts.length > 0 && <p>{t('kasl.commerceAdmin.contract.rewritten')}</p>}
          {earlierContracts.map((earlier) => (
            <Fragment key={earlier.createdAt}>
              <h3 className="font-bold">{t('kasl.commerceAdmin.contract.earlier')}</h3>
              <ContractFacts contract={earlier} />
            </Fragment>
          ))}
        </>
      )}
      <h3 className="font-bold">{t('kasl.commerceAdmin.confirmations.title')}</h3>
      <DataTable
        caption={t('kasl.commerceAdmin.confirmations.title')}
        captionHidden
        empty={t('kasl.commerceAdmin.confirmations.empty')}
        columns={[
          {
            id: 'item',
            header: t('kasl.commerceAdmin.confirmations.item'),
            rowHeader: true,
            cell: ({ item, lineSeq }) => (
              <span className="flex flex-col">
                <span>{itemText(item, t)}</span>
                {lineName(lineSeq) !== null && (
                  <span className="text-text-muted font-normal">{lineName(lineSeq)}</span>
                )}
              </span>
            ),
          },
          {
            id: 'confirmedAt',
            header: t('kasl.commerceAdmin.confirmations.confirmedAt'),
            nowrap: true,
            cell: (confirmation) => time(confirmation.confirmedAt),
          },
          {
            id: 'locale',
            header: t('kasl.commerceAdmin.order.locale'),
            cell: (confirmation) => languageName(confirmation.locale),
          },
        ]}
        rows={order.confirmations}
        getRowId={({ item, lineSeq }) => `${item}-${String(lineSeq)}`}
        getRowName={({ item }) => itemText(item, t)}
      />
    </Section>
  );
}

/** 확인한 문구의 이름. 이름을 추가하지 않은 항목은 식별자를 표시하지 않고, 테스트가 서버의 항목과 대조한다 */
function itemText(item: string, t: ReturnType<typeof useCommerceAdminT>): string {
  switch (item) {
    case 'order-contents':
      return t('kasl.commerceAdmin.confirmations.item.contents');
    case 'minor-notice':
      return t('kasl.commerceAdmin.confirmations.item.minor');
    case 'withdrawal-period':
      return t('kasl.commerceAdmin.confirmations.item.period');
    case 'return-cost':
      return t('kasl.commerceAdmin.confirmations.item.returnCost');
    case 'withdrawal-limit':
      return t('kasl.commerceAdmin.confirmations.item.limit');
    case 'made-to-order':
      return t('kasl.commerceAdmin.confirmations.item.madeToOrder');
    case 'recurring-terms':
      return t('kasl.commerceAdmin.confirmations.item.recurring');
    case 'terms-of-use':
      return t('kasl.commerceAdmin.confirmations.item.termsOfUse');
    default:
      return t('kasl.commerceAdmin.unnamed');
  }
}

/** 이 주문이 속한 정기 결제 */
function SubscriptionLink({ id }: { id: number | null }) {
  const t = useSubscriptionAdminT();
  const canView = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:VIEW`);
  if (id === null || !canView) return null;
  return (
    <p>
      <TextLink to={commerceSubscriptionPath(id)}>
        {t('kasl.subscriptionAdmin.detail.title')}
      </TextLink>
    </p>
  );
}
