import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useState } from 'react';
import { ActionStatus, useActionStatus } from '../../../admin/ActionStatus.tsx';
import { ConfirmDialog } from '../../../admin/AdminDialog.tsx';
import { useCan } from '../../../admin/auth/AuthProvider.tsx';
import { Button, TextLink } from '../../../admin/Button.tsx';
import { DataTable } from '../../../admin/DataTable.tsx';
import { useManageAction } from '../../../admin/manage/actions.ts';
import { Notice } from '../../../admin/Notice.tsx';
import { apiKey, isLoadFailed } from '../../../api/query.ts';
import { useHeadingFocus } from '../../../headless/a11y/focus.tsx';
import {
  COMMERCE_ORDERS_MENU,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_WITHDRAWALS_PATH,
  commerceOrderPath,
} from '../../admin/api.ts';
import { Facts, Section, actorText, useShown } from '../../admin/parts.tsx';
import { RestoreConfirmForm } from '../../admin/restore.tsx';
import {
  type AdminSubscriptionDetail,
  COMMERCE_SUBSCRIPTIONS_MENU,
  COMMERCE_SUBSCRIPTIONS_PATH,
  RESTORE_HOLD_URL,
  type RestoreHold,
  type RestoreReview,
  useSubscriptionAdminApi,
} from './api.ts';
import { useSubscriptionAdminT } from './messages/index.ts';

/* 백업에서 복원한 뒤의 화면: 자동 결제의 보류와 해제, 결제대행 업체에서 발견한 결제의 확인, 환급 여부의 확인 */

export function useRestoreHold() {
  const api = useSubscriptionAdminApi();
  return useQuery({
    queryKey: apiKey(RESTORE_HOLD_URL),
    queryFn: ({ signal }) => api.restoreHold({ signal }),
  });
}

/**
 * 정기 결제 목록의 위쪽. 보류하고 있거나 확인할 정기 결제가 남아 있을 때만 표시한다. 보류하는 동안은 결제일이 지나도 결제하지 않으므로, 상태를
 * 불러오지 못하면 보류하지 않는 것으로 오인하지 않게 알린다
 */
export function RestoreHoldArea() {
  const t = useSubscriptionAdminT();
  const hold = useRestoreHold();
  const queryClient = useQueryClient();
  const api = useSubscriptionAdminApi();
  const status = useActionStatus();
  const [released, setReleased] = useState(false);
  const [headingRef, focusHeading] = useHeadingFocus();
  const { busy, runAt } = useManageAction({ onConflict: () => hold.refetch() });
  if (hold.isPending) return null;
  if (isLoadFailed(hold)) {
    return (
      <div className="mb-8">
        <Notice
          tone="warning"
          title={t('kasl.subscriptionAdmin.hold.loadFailed.title')}
          actions={
            <Button onClick={() => void hold.refetch()}>
              {t('kasl.subscriptionAdmin.hold.loadFailed.retry')}
            </Button>
          }
        >
          {t('kasl.subscriptionAdmin.hold.loadFailed.body')}
        </Notice>
      </div>
    );
  }
  const { data } = hold;
  const remaining = data.reviews + data.refundChecks + data.unappliedRefunds;
  if (!data.held && remaining === 0 && !released) return null;
  const release = (detectedAt: string) => {
    runAt(status, async () => {
      const updated = await api.releaseRestoreHold(detectedAt);
      queryClient.setQueryData(apiKey(RESTORE_HOLD_URL), updated);
      // 확인란과 버튼이 사라진다
      setReleased(true);
      focusHeading();
      return t('kasl.subscriptionAdmin.hold.release.done');
    });
  };
  return (
    <Section
      title={t(
        data.held
          ? 'kasl.subscriptionAdmin.hold.title'
          : 'kasl.subscriptionAdmin.hold.releasedTitle',
      )}
      headingRef={headingRef}
    >
      {data.held ? (
        <Held
          // 새로 시작한 보류는 다시 확인받는다
          key={data.detectedAt}
          hold={data}
          busy={busy}
          onRelease={release}
        />
      ) : (
        <Counts hold={data} />
      )}
      <ActionStatus state={status.state} />
    </Section>
  );
}

/** 보류의 상태와 자동으로 확인한 결과. 확인할 정기 결제가 있으면 아래 목록에 그것만 표시하는 링크가 있다 */
function Counts({ hold }: { hold: RestoreHold }) {
  const t = useSubscriptionAdminT();
  const { time } = useShown();
  const canRefunds = useCan(`${COMMERCE_REFUNDS_MENU}:VIEW`);
  const count = (value: number) => t('kasl.subscriptionAdmin.hold.count', { count: value });
  const filtered = (value: number, filter: 'RESTORE_REVIEW' | 'REFUND_CHECK') =>
    value === 0 ? (
      count(0)
    ) : (
      <TextLink to={`${COMMERCE_SUBSCRIPTIONS_PATH}?filter=${filter}`}>
        {t(`kasl.subscriptionAdmin.hold.show.${filter}`, { count: value })}
      </TextLink>
    );
  return (
    <Facts
      items={[
        [t('kasl.subscriptionAdmin.hold.detectedAt'), time(hold.detectedAt)],
        hold.held
          ? [
              t('kasl.subscriptionAdmin.hold.logUntil'),
              hold.logUntil === null
                ? t('kasl.subscriptionAdmin.hold.logUntil.none')
                : t('kasl.subscriptionAdmin.hold.logUntil.value', { time: time(hold.logUntil) }),
            ]
          : null,
        hold.held || hold.releasedAt === null
          ? null
          : [
              t('kasl.subscriptionAdmin.hold.releasedAt'),
              t('kasl.commerceAdmin.order.by', {
                time: time(hold.releasedAt),
                actor: actorText(hold.releasedBy, t),
              }),
            ],
        [t('kasl.subscriptionAdmin.hold.adopted'), count(hold.adopted)],
        hold.held ? [t('kasl.subscriptionAdmin.hold.waiting'), count(hold.waiting)] : null,
        [t('kasl.subscriptionAdmin.hold.reviews'), filtered(hold.reviews, 'RESTORE_REVIEW')],
        [
          t('kasl.subscriptionAdmin.hold.refundChecks'),
          filtered(hold.refundChecks, 'REFUND_CHECK'),
        ],
        hold.matchedRefunds === 0
          ? null
          : [
              t('kasl.subscriptionAdmin.hold.matchedRefunds'),
              t('kasl.subscriptionAdmin.hold.matchedRefunds.value', {
                count: hold.matchedRefunds,
              }),
            ],
        hold.unappliedRefunds === 0
          ? null
          : [
              t('kasl.subscriptionAdmin.hold.unapplied'),
              canRefunds ? (
                <TextLink key="unapplied" to={COMMERCE_WITHDRAWALS_PATH}>
                  {t('kasl.subscriptionAdmin.hold.unapplied.show', {
                    count: hold.unappliedRefunds,
                  })}
                </TextLink>
              ) : (
                t('kasl.subscriptionAdmin.hold.unapplied.value', { count: hold.unappliedRefunds })
              ),
            ],
      ]}
    />
  );
}

function Held({
  hold,
  busy,
  onRelease,
}: {
  hold: RestoreHold;
  busy: boolean;
  onRelease: (detectedAt: string) => void;
}) {
  const t = useSubscriptionAdminT();
  const { time } = useShown();
  const canUpdate = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:UPDATE`);
  const { detectedAt, logUntil, source, waiting } = hold;
  // 복원 뒤에 실행해야 하는 작업의 기록이 없다. 복원이 아니라 서버의 이전일 수도 있다
  const unsure = source !== 'REPLAY';
  const steps = [
    unsure ? t('kasl.subscriptionAdmin.hold.step.operator') : null,
    logUntil === null
      ? t('kasl.subscriptionAdmin.hold.step.cancelsSinceBackup', { to: time(detectedAt) })
      : t('kasl.subscriptionAdmin.hold.step.cancels', {
          from: time(logUntil),
          to: time(detectedAt),
        }),
    t('kasl.subscriptionAdmin.hold.step.end'),
    t('kasl.subscriptionAdmin.hold.step.refunds'),
    unsure ? t('kasl.subscriptionAdmin.hold.step.moved') : null,
  ].filter((step) => step !== null);
  return (
    <>
      <Notice tone="warning" title={t('kasl.subscriptionAdmin.hold.notice.title')}>
        <p>
          {t(`kasl.subscriptionAdmin.hold.source.${source ?? 'MARK'}`)}{' '}
          {t('kasl.subscriptionAdmin.hold.why')}
        </p>
        {unsure && <p>{t('kasl.subscriptionAdmin.hold.operator')}</p>}
      </Notice>
      <Counts hold={hold} />
      <h3 className="font-bold">{t('kasl.subscriptionAdmin.hold.scope')}</h3>
      <Facts
        items={[
          [
            t('kasl.subscriptionAdmin.hold.scope.stopped'),
            t('kasl.subscriptionAdmin.hold.scope.stopped.value'),
          ],
          [
            t('kasl.subscriptionAdmin.hold.scope.continued'),
            t('kasl.subscriptionAdmin.hold.scope.continued.value'),
          ],
        ]}
      />
      <h3 className="font-bold">{t('kasl.subscriptionAdmin.hold.steps')}</h3>
      <ol className="flex list-decimal flex-col gap-1 ps-6">
        {steps.map((step) => (
          <li key={step}>{step}</li>
        ))}
      </ol>
      <h3 className="font-bold">{t('kasl.subscriptionAdmin.hold.after')}</h3>
      <p>
        {waiting === 0
          ? t('kasl.subscriptionAdmin.hold.after.none')
          : t('kasl.subscriptionAdmin.hold.after.waiting', { count: waiting })}{' '}
        {t('kasl.subscriptionAdmin.hold.after.review')}
      </p>
      {canUpdate ? (
        <RestoreConfirmForm
          label={t('kasl.subscriptionAdmin.hold.confirm')}
          help={t('kasl.subscriptionAdmin.hold.confirm.help')}
          required={t('kasl.subscriptionAdmin.hold.confirm.required')}
          submit={t('kasl.subscriptionAdmin.hold.release')}
          working={t('kasl.content.working')}
          busy={busy}
          onConfirm={() => {
            if (detectedAt !== null) onRelease(detectedAt);
          }}
        />
      ) : (
        <p>{t('kasl.subscriptionAdmin.hold.noPermission')}</p>
      )}
    </>
  );
}

/** 상세에서 여는 확인 대화상자 */
export type RestoreDialog = 'clear' | 'refund' | 'refunded';

interface RestoreSectionProps {
  detail: AdminSubscriptionDetail;
  onOpen: (dialog: RestoreDialog) => void;
}

/** 확인을 끝내는 동작의 이름과 설명. 해지를 예약했거나 종료한 정기 결제는 새로 결제하지 않는다 */
function clearKind({ summary }: AdminSubscriptionDetail): 'charge' | 'scheduled' | 'ended' {
  if (summary.status === 'ENDED') return 'ended';
  return summary.status === 'CANCEL_SCHEDULED' ? 'scheduled' : 'charge';
}

/** 결제대행 업체에서 발견한 결제. 업체의 관리 화면에서 찾을 수 있게 번호를 함께 표시한다 */
function FoundPayments({ payments }: { payments: RestoreReview['payments'] }) {
  const t = useSubscriptionAdminT();
  const { won, none } = useShown();
  return (
    <DataTable
      caption={t('kasl.subscriptionAdmin.review.payments')}
      columns={[
        {
          id: 'attemptRef',
          header: t('kasl.subscriptionAdmin.review.attemptRef'),
          rowHeader: true,
          cell: (payment) => <span className="wrap-anywhere">{payment.attemptRef}</span>,
        },
        {
          id: 'providerPaymentId',
          header: t('kasl.subscriptionAdmin.review.providerPaymentId'),
          cell: (payment) => (
            <span className="wrap-anywhere">{payment.providerPaymentId ?? none}</span>
          ),
        },
        {
          id: 'paidWon',
          header: t('kasl.subscriptionAdmin.review.paid'),
          align: 'end',
          nowrap: true,
          cell: (payment) => won(payment.paidWon),
        },
        {
          id: 'refundedWon',
          header: t('kasl.subscriptionAdmin.review.refunded'),
          align: 'end',
          nowrap: true,
          cell: (payment) => won(payment.refundedWon),
        },
      ]}
      rows={payments}
      getRowId={(payment) => payment.attemptRef}
      getRowName={(payment) => payment.attemptRef}
    />
  );
}

/** 결제대행 업체에서 발견한 결제의 확인. 확인할 때까지 이 정기 결제는 결제하지 않는다 */
export function RestoreReviewSection({ detail, onOpen }: RestoreSectionProps) {
  const t = useSubscriptionAdminT();
  const { won } = useShown();
  const canUpdate = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:UPDATE`);
  const review = detail.restoreReview;
  if (review === null) return null;
  const { reason, cycleNo, expectedWon, payments, clearable } = review;
  const kind = clearKind(detail);
  return (
    <Section title={t('kasl.subscriptionAdmin.review.title')}>
      <Notice tone="warning" title={t(`kasl.subscriptionAdmin.review.reason.${reason}`)}>
        {t(
          reason === 'ATTEMPTS_EXHAUSTED'
            ? 'kasl.subscriptionAdmin.review.bodyExhausted'
            : 'kasl.subscriptionAdmin.review.body',
          { count: cycleNo },
        )}
      </Notice>
      <Facts
        items={[
          [
            t('kasl.subscriptionAdmin.cycles.number'),
            t('kasl.commerce.field.cycleValue', { count: cycleNo }),
          ],
          reason === 'ATTEMPTS_EXHAUSTED'
            ? null
            : [
                t('kasl.subscriptionAdmin.review.expected'),
                expectedWon === null
                  ? t('kasl.subscriptionAdmin.review.expected.none')
                  : won(expectedWon),
              ],
        ]}
      />
      {payments.length > 0 && <FoundPayments payments={payments} />}
      <h3 className="font-bold">{t('kasl.subscriptionAdmin.review.how')}</h3>
      {kind === 'ended' ? (
        <p>{t('kasl.subscriptionAdmin.review.how.ended')}</p>
      ) : (
        <ul className="flex list-disc flex-col gap-1 ps-6">
          {clearable && <li>{t(`kasl.subscriptionAdmin.review.how.${kind}`)}</li>}
          <li>
            {t(
              clearable
                ? 'kasl.subscriptionAdmin.review.how.cancel'
                : 'kasl.subscriptionAdmin.review.how.cancelOnly',
            )}
          </li>
        </ul>
      )}
      {clearable && canUpdate && (
        <div>
          <Button
            onClick={() => {
              onOpen('clear');
            }}
          >
            {t(`kasl.subscriptionAdmin.review.clear.${kind}`)}
          </Button>
        </div>
      )}
    </Section>
  );
}

/**
 * 복원하면서 종료 상태로 되돌렸거나, 종료했는데 업체에 결제가 남아 있는 정기 결제의 환급 여부 확인. 업체에서 발견한 결제는 이 사이트에 주문이 없어
 * 이 사이트에서 환급할 수 없다. 확인한 뒤에는 그 기록을 표시한다
 */
export function RefundCheckSection({ detail, onOpen }: RestoreSectionProps) {
  const t = useSubscriptionAdminT();
  const { won, time } = useShown();
  const canUpdate = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:UPDATE`);
  const canOrders = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  const check = detail.refundCheck;
  if (check === null) return null;
  const { since, orderId, orderNumber, refundWon, checkedAt, checkedBy, decision } = check;
  const { foundPayments } = check;
  const pending = checkedAt === null;
  const found = foundPayments.length > 0;
  const how = t(
    refundWon > 0
      ? 'kasl.subscriptionAdmin.refundCheck.how'
      : found
        ? 'kasl.subscriptionAdmin.refundCheck.howFound'
        : 'kasl.subscriptionAdmin.refundCheck.howNothing',
  );
  return (
    <Section title={t('kasl.subscriptionAdmin.refundCheck.title')}>
      {pending && (
        <Notice tone="warning" title={t('kasl.subscriptionAdmin.refundCheck.notice.title')}>
          {t(
            found
              ? 'kasl.subscriptionAdmin.refundCheck.notice.found'
              : 'kasl.subscriptionAdmin.refundCheck.notice.body',
          )}
        </Notice>
      )}
      <Facts
        items={[
          [t('kasl.subscriptionAdmin.refundCheck.since'), time(since)],
          [
            t('kasl.subscriptionAdmin.refundCheck.order'),
            canOrders ? (
              <TextLink key="order" to={commerceOrderPath(orderId)}>
                {orderNumber}
              </TextLink>
            ) : (
              orderNumber
            ),
          ],
          pending ? [t('kasl.subscriptionAdmin.refundCheck.amount'), won(refundWon)] : null,
          decision === null
            ? null
            : [
                t('kasl.subscriptionAdmin.refundCheck.decision'),
                t(`kasl.subscriptionAdmin.refundCheck.decision.${decision}`),
              ],
          pending
            ? null
            : [
                t('kasl.subscriptionAdmin.refundCheck.checkedAt'),
                t('kasl.commerceAdmin.order.by', {
                  time: time(checkedAt),
                  actor: actorText(checkedBy, t),
                }),
              ],
        ]}
      />
      {found && <FoundPayments payments={foundPayments} />}
      {pending &&
        (found ? (
          <ol className="flex list-decimal flex-col gap-1 ps-6">
            <li>{t('kasl.subscriptionAdmin.refundCheck.found.refund')}</li>
            <li>{how}</li>
          </ol>
        ) : (
          <p>{how}</p>
        ))}
      {pending && canUpdate && (
        <div className="flex flex-wrap gap-2">
          {refundWon > 0 && (
            <Button
              onClick={() => {
                onOpen('refund');
              }}
            >
              {t('kasl.subscriptionAdmin.refundCheck.request')}
            </Button>
          )}
          <Button
            onClick={() => {
              onOpen('refunded');
            }}
          >
            {t(
              refundWon > 0
                ? 'kasl.subscriptionAdmin.refundCheck.confirm'
                : 'kasl.subscriptionAdmin.refundCheck.confirmNothing',
            )}
          </Button>
        </div>
      )}
    </Section>
  );
}

/** 위의 두 구역에서 여는 확인 대화상자 */
export function RestoreDialogs({
  detail,
  dialog,
  busy,
  onClose,
  onClear,
  onCheckRefund,
}: {
  detail: AdminSubscriptionDetail;
  dialog: RestoreDialog | null;
  busy: boolean;
  onClose: () => void;
  /** 확인을 끝낸 뒤의 내용에 따라 알릴 글이 다르다 */
  onClear: (message: (updated: AdminSubscriptionDetail) => string) => void;
  /** 환급을 요청하면 화면에 표시한 금액, 환급할 것이 없음을 확인하면 null */
  onCheckRefund: (refundWon: number | null, message: string) => void;
}) {
  const t = useSubscriptionAdminT();
  const { won } = useShown();
  const kind = clearKind(detail);
  const refundWon = detail.refundCheck?.refundWon ?? 0;
  const found = (detail.refundCheck?.foundPayments.length ?? 0) > 0;
  // 환급을 요청하거나 확인했다고 기록하면 업체에서 발견한 결제의 표시도 끝난다
  const withFound = (body: string) =>
    found ? `${body} ${t('kasl.subscriptionAdmin.refundCheck.found.first')}` : body;
  const confirm = t(
    refundWon > 0
      ? 'kasl.subscriptionAdmin.refundCheck.confirm'
      : 'kasl.subscriptionAdmin.refundCheck.confirmNothing',
  );
  return (
    <>
      <ConfirmDialog
        open={dialog === 'clear'}
        title={t(`kasl.subscriptionAdmin.review.clear.${kind}`)}
        description={t(`kasl.subscriptionAdmin.review.clear.${kind}.body`)}
        confirmLabel={t(`kasl.subscriptionAdmin.review.clear.${kind}`)}
        busy={busy}
        onCancel={onClose}
        onConfirm={() => {
          onClear((updated) =>
            t(
              kind === 'ended' && updated.summary.refundCheckNeeded
                ? 'kasl.subscriptionAdmin.review.clear.ended.refundCheck'
                : `kasl.subscriptionAdmin.review.clear.${kind}.done`,
            ),
          );
        }}
      />
      <ConfirmDialog
        open={dialog === 'refund'}
        title={t('kasl.subscriptionAdmin.refundCheck.request')}
        description={withFound(
          t('kasl.subscriptionAdmin.refundCheck.request.body', { amount: won(refundWon) }),
        )}
        confirmLabel={t('kasl.subscriptionAdmin.refundCheck.request')}
        busy={busy}
        onCancel={onClose}
        onConfirm={() => {
          onCheckRefund(refundWon, t('kasl.subscriptionAdmin.refundCheck.request.done'));
        }}
      />
      <ConfirmDialog
        open={dialog === 'refunded'}
        title={confirm}
        description={withFound(
          t(
            refundWon > 0
              ? 'kasl.subscriptionAdmin.refundCheck.confirm.body'
              : 'kasl.subscriptionAdmin.refundCheck.confirmNothing.body',
            { amount: won(refundWon) },
          ),
        )}
        confirmLabel={confirm}
        busy={busy}
        onCancel={onClose}
        onConfirm={() => {
          onCheckRefund(null, t('kasl.subscriptionAdmin.refundCheck.confirm.done'));
        }}
      />
    </>
  );
}
