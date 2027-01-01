import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useRef, useState } from 'react';
import { useParams } from 'react-router';
import { ActionStatus, useActionStatus } from '../../../admin/ActionStatus.tsx';
import { ReasonDialog } from '../../../admin/AdminDialog.tsx';
import { ADMIN_MAIN_ID } from '../../../admin/AdminLayout.tsx';
import { useCan } from '../../../admin/auth/AuthProvider.tsx';
import { Button, TextLink } from '../../../admin/Button.tsx';
import { DataTable } from '../../../admin/DataTable.tsx';
import { LeaveGuardScope } from '../../../admin/LeaveGuardScope.tsx';
import { NumberField } from '../../../admin/AdminForm.tsx';
import { useManageAction } from '../../../admin/manage/actions.ts';
import { Notice } from '../../../admin/Notice.tsx';
import { BackLink, LoadingState, PageHeader } from '../../../admin/parts.tsx';
import { PersonalDataNotice } from '../../../admin/PersonalDataNotice.tsx';
import { isApiError } from '../../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../../api/query.ts';
import { useRemovedRowFocus } from '../../../headless/a11y/focus.tsx';
import { numberErrorText } from '../../../headless/number.ts';
import { useLocale } from '../../../i18n/react.tsx';
import { COMMERCE_ORDERS_MENU, commerceOrderPath } from '../../admin/api.ts';
import { Facts, QueryFailed, Section, actorText, useShown } from '../../admin/parts.tsx';
import {
  ADMIN_SUBSCRIPTIONS_URL,
  type AdminSubscriptionDetail,
  COMMERCE_SUBSCRIPTIONS_MENU,
  COMMERCE_SUBSCRIPTIONS_PATH,
  CONSENT_DAYS,
  RESPONSE_DAYS,
  adminSubscriptionUrl,
  useSubscriptionAdminApi,
} from './api.ts';
import { useSubscriptionAdminT } from './messages/index.ts';
import {
  RefundCheckSection,
  type RestoreDialog,
  RestoreDialogs,
  RestoreReviewSection,
  useRestoreHold,
} from './restore.tsx';
import { AdminSubscriptionStatus, useNextStep } from './SubscriptionListPage.tsx';

/** 서버가 받는 앞당길 일수의 범위 */
const ADVANCE_RANGE = { min: 1, max: 3650 };

/** 개발 환경에서만: 입력한 일수만큼 정기 결제의 날짜를 앞당긴다 */
function AdvanceDates({
  disabled,
  onAdvance,
}: {
  disabled: true | undefined;
  onAdvance: (days: number) => void;
}) {
  const t = useSubscriptionAdminT();
  const locale = useLocale();
  const [days, setDays] = useState('');
  const [error, setError] = useState<string>();
  const inputRef = useRef<HTMLInputElement>(null);
  return (
    <form
      noValidate
      className="flex flex-col items-start gap-2"
      onSubmit={(event) => {
        event.preventDefault();
        if (disabled) return;
        const found =
          days === ''
            ? t('kasl.subscriptionAdmin.development.advance.required')
            : numberErrorText(days, ADVANCE_RANGE, locale);
        setError(found);
        if (found === undefined) onAdvance(Number(days));
        else inputRef.current?.focus();
      }}
    >
      <NumberField
        label={t('kasl.subscriptionAdmin.development.advance.days')}
        help={t('kasl.subscriptionAdmin.development.advance.help')}
        moreHelp={t('kasl.subscriptionAdmin.development.advance.more', {
          days: CONSENT_DAYS,
          min: RESPONSE_DAYS,
        })}
        unit={t('kasl.subscriptionAdmin.development.advance.unit')}
        width="sm"
        maxDigits={4}
        required
        value={days}
        onChange={setDays}
        error={error}
        inputRef={inputRef}
      />
      <Button type="submit" aria-disabled={disabled}>
        {t('kasl.subscriptionAdmin.development.advance')}
      </Button>
    </form>
  );
}

/** 정기 결제 상세(`/commerce-subscriptions/:id`). 구매자의 정보가 있어 열람 기록이 남는다 */
export function CommerceSubscriptionDetailPage() {
  const t = useSubscriptionAdminT();
  const api = useSubscriptionAdminApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const subscription = useQuery({
    queryKey: apiKey(adminSubscriptionUrl(id)),
    queryFn: ({ signal }) => api.get(id, { signal }),
    enabled: valid,
    // 열 때마다 열람 기록이 남는 화면이라 자동으로 다시 받지 않는다
    refetchOnWindowFocus: false,
  });
  if (!valid || isApiError(subscription.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.subscriptionAdmin.detail.notFound')}
          description={t('kasl.subscriptionAdmin.detail.notFound.body')}
        />
        <BackLink to={COMMERCE_SUBSCRIPTIONS_PATH} label={t('kasl.subscriptionAdmin.list.title')} />
      </>
    );
  }
  if (subscription.isPending) return <LoadingState />;
  if (isLoadFailed(subscription)) {
    return (
      <QueryFailed
        title={t('kasl.subscriptionAdmin.detail.title')}
        error={subscription.error}
        onRetry={() => void subscription.refetch()}
      />
    );
  }
  return (
    <LeaveGuardScope>
      <Detail key={id} detail={subscription.data} reload={() => subscription.refetch()} />
    </LeaveGuardScope>
  );
}

function Detail({
  detail,
  reload,
}: {
  detail: AdminSubscriptionDetail;
  reload: () => Promise<unknown>;
}) {
  const t = useSubscriptionAdminT();
  const api = useSubscriptionAdminApi();
  const queryClient = useQueryClient();
  const { won, day, time } = useShown();
  const canUpdate = useCan(`${COMMERCE_SUBSCRIPTIONS_MENU}:UPDATE`);
  const [dialog, setDialog] = useState<RestoreDialog | 'cancel' | null>(null);
  const hold = useRestoreHold();
  const status = useActionStatus();
  const { busy, runAt } = useManageAction({ onConflict: reload });
  const [actionsRef, focusActions] = useRemovedRowFocus<HTMLHeadingElement>(ADMIN_MAIN_ID);
  const { summary } = detail;
  const { id } = summary;
  const ended = summary.status === 'ENDED';
  const reviewing = detail.restoreReview !== null;
  // 보류하는 동안에는 결제일이나 다시 결제할 날이 지나도 결제하지 않는다
  const held = hold.data?.held === true && !ended;
  const unchecked = reviewing || summary.refundCheckNeeded;
  // 결제 예정일이 지났는데 구매자가 정상 금액에 응답하지 않아 결제도 종료도 하지 않는 중이다
  const waiting =
    summary.status === 'ACTIVE' &&
    summary.nextChargeOn === null &&
    detail.priceConsents.some((consent) => consent.introEnded && consent.status === 'PENDING');
  const requestFailedAt =
    detail.priceConsents.find((consent) => consent.requestFailedAt !== null)?.requestFailedAt ??
    null;

  const act = (
    send: () => Promise<AdminSubscriptionDetail>,
    message: string | ((updated: AdminSubscriptionDetail) => string),
  ) => {
    runAt(status, async () => {
      const updated = await send();
      queryClient.setQueryData(apiKey(adminSubscriptionUrl(id)), updated);
      await queryClient.invalidateQueries({
        queryKey: [ADMIN_SUBSCRIPTIONS_URL],
        refetchType: 'none',
      });
      if (dialog !== null) {
        // 대화상자를 연 버튼이 사라진다
        setDialog(null);
        focusActions();
      }
      return typeof message === 'string' ? message : message(updated);
    });
  };
  const disabled = busy ? true : undefined;
  const refundWon =
    detail.cancellation.options.find((option) => option.choice === 'IMMEDIATE_REFUND')?.refundWon ??
    0;
  return (
    <>
      <PageHeader
        title={t('kasl.subscriptionAdmin.detail.heading', { name: summary.name })}
        parent={{ to: COMMERCE_SUBSCRIPTIONS_PATH, label: t('kasl.subscriptionAdmin.list.title') }}
      />
      <PersonalDataNotice />
      {(summary.status === 'PAYMENT_FAILED' ||
        waiting ||
        held ||
        detail.inquiryFailedAt !== null ||
        requestFailedAt !== null ||
        detail.revokeFailed) && (
        <div className="mb-8 flex flex-col gap-3">
          {held && (
            <Notice
              tone="warning"
              title={t('kasl.subscriptionAdmin.hold.notice.title')}
              actions={
                <TextLink to={COMMERCE_SUBSCRIPTIONS_PATH}>
                  {t('kasl.subscriptionAdmin.detail.held.link')}
                </TextLink>
              }
            >
              {t('kasl.subscriptionAdmin.detail.held.body')}
            </Notice>
          )}
          {detail.inquiryFailedAt !== null && (
            <Notice tone="warning" title={t('kasl.subscriptionAdmin.detail.inquiry.title')}>
              {t(
                summary.status === 'CANCEL_SCHEDULED'
                  ? 'kasl.subscriptionAdmin.detail.inquiry.bodyScheduled'
                  : 'kasl.subscriptionAdmin.detail.inquiry.body',
                { time: time(detail.inquiryFailedAt) },
              )}
            </Notice>
          )}
          {requestFailedAt !== null && (
            <Notice tone="warning" title={t('kasl.subscriptionAdmin.detail.requestFailed.title')}>
              {t('kasl.subscriptionAdmin.detail.requestFailed.body', {
                time: time(requestFailedAt),
                days: RESPONSE_DAYS,
              })}
            </Notice>
          )}
          {summary.status === 'PAYMENT_FAILED' && (
            <Notice tone="danger" title={t('kasl.subscriptionAdmin.detail.failed.title')}>
              {reviewing || held
                ? t('kasl.subscriptionAdmin.detail.failed.stopped', {
                    count: summary.chargeFailures,
                  })
                : summary.nextRetryOn === null
                  ? t('kasl.subscriptionAdmin.detail.failed.noRetry', {
                      count: summary.chargeFailures,
                    })
                  : t('kasl.subscriptionAdmin.detail.failed.body', {
                      count: summary.chargeFailures,
                      date: day(summary.nextRetryOn),
                    })}
            </Notice>
          )}
          {waiting && (
            <Notice tone="warning" title={t('kasl.subscriptionAdmin.detail.waiting.title')}>
              {t('kasl.subscriptionAdmin.detail.waiting.body', { days: RESPONSE_DAYS })}
            </Notice>
          )}
          {detail.revokeFailed && (
            <Notice tone="warning" title={t('kasl.subscriptionAdmin.detail.revoke.title')}>
              {t('kasl.subscriptionAdmin.detail.revoke.body')}
            </Notice>
          )}
        </div>
      )}

      <RestoreReviewSection detail={detail} onOpen={setDialog} />
      <RefundCheckSection detail={detail} onOpen={setDialog} />

      <Section title={t('kasl.subscriptionAdmin.detail.actions')} headingRef={actionsRef}>
        {ended ? (
          <p>
            {t(
              unchecked
                ? 'kasl.subscriptionAdmin.detail.onlyChecks'
                : 'kasl.subscriptionAdmin.detail.noActions',
            )}
          </p>
        ) : !canUpdate ? (
          <p>{t('kasl.subscriptionAdmin.detail.noPermission')}</p>
        ) : (
          <div>
            <Button
              variant="danger"
              onClick={() => {
                setDialog('cancel');
              }}
            >
              {t('kasl.subscriptionAdmin.cancel')}
            </Button>
          </div>
        )}
        {!ended && canUpdate && detail.developmentActions && (
          <div className="flex flex-col gap-4" data-kasl-development-actions="">
            <h3 className="font-bold">{t('kasl.subscriptionAdmin.development.title')}</h3>
            <p className="text-text-muted">{t('kasl.subscriptionAdmin.development.body')}</p>
            <div className="flex flex-wrap gap-2">
              <Button
                aria-disabled={disabled}
                onClick={() => {
                  act(() => api.chargeNow(id), t('kasl.subscriptionAdmin.development.charge.done'));
                }}
              >
                {t('kasl.subscriptionAdmin.development.charge')}
              </Button>
              <Button
                aria-disabled={disabled}
                onClick={() => {
                  act(
                    () => api.noticesNow(id),
                    t('kasl.subscriptionAdmin.development.notices.done'),
                  );
                }}
              >
                {t('kasl.subscriptionAdmin.development.notices')}
              </Button>
            </div>
            <AdvanceDates
              disabled={disabled}
              onAdvance={(days) => {
                act(
                  () => api.advanceDates(id, days),
                  (updated) =>
                    updated.summary.nextChargeOn === null
                      ? t('kasl.subscriptionAdmin.development.advance.done')
                      : t('kasl.subscriptionAdmin.development.advance.doneNext', {
                          date: day(updated.summary.nextChargeOn),
                        }),
                );
              }}
            />
          </div>
        )}
        <p role="status">{busy ? t('kasl.content.working') : ''}</p>
        <ActionStatus state={status.state} />
      </Section>

      <Information detail={detail} />
      <Cycles detail={detail} />
      <Consents detail={detail} />

      <ReasonDialog
        open={dialog === 'cancel'}
        danger
        title={t('kasl.subscriptionAdmin.cancel')}
        description={
          refundWon === 0
            ? t('kasl.subscriptionAdmin.cancel.bodyNoRefund')
            : t('kasl.subscriptionAdmin.cancel.body', { amount: won(refundWon) })
        }
        confirmLabel={t('kasl.subscriptionAdmin.cancel')}
        reasonHelp={t('kasl.subscriptionAdmin.cancel.reasonHelp')}
        busy={busy}
        onCancel={() => {
          setDialog(null);
        }}
        onConfirm={(reason) => {
          act(() => api.cancel(id, { reason, refundWon }), t('kasl.subscriptionAdmin.cancel.done'));
        }}
      />
      <RestoreDialogs
        detail={detail}
        dialog={dialog === 'cancel' ? null : dialog}
        busy={busy}
        onClose={() => {
          setDialog(null);
        }}
        onClear={(message) => {
          act(() => api.clearRestoreReview(id), message);
        }}
        onCheckRefund={(refundWon, message) => {
          act(() => api.checkRefund(id, refundWon), message);
        }}
      />
    </>
  );
}

function Information({ detail }: { detail: AdminSubscriptionDetail }) {
  const t = useSubscriptionAdminT();
  const { won, day, time, none } = useShown();
  const nextStep = useNextStep();
  const canOrders = useCan(`${COMMERCE_ORDERS_MENU}:VIEW`);
  const { summary } = detail;
  const ended = summary.status === 'ENDED';
  return (
    <Section title={t('kasl.subscriptionAdmin.detail.section')}>
      <Facts
        items={[
          [
            t('kasl.commerceAdmin.field.status'),
            <AdminSubscriptionStatus key="status" subscription={summary} />,
          ],
          summary.endReason === null
            ? null
            : [
                t('kasl.subscriptionAdmin.detail.endReason'),
                t(`kasl.subscription.endReason.${summary.endReason}`),
              ],
          summary.endedAt === null
            ? null
            : [t('kasl.subscription.field.endedAt'), time(summary.endedAt)],
          detail.cancelChoice === null
            ? null
            : [
                t('kasl.subscriptionAdmin.detail.cancelChoice'),
                t(`kasl.subscriptionAdmin.detail.cancelChoice.${detail.cancelChoice}`),
              ],
          detail.cancelRequestedAt === null
            ? null
            : [
                t('kasl.subscriptionAdmin.detail.cancelledBy'),
                t('kasl.commerceAdmin.order.by', {
                  time: time(detail.cancelRequestedAt),
                  actor: actorText(detail.cancelRequestedBy, t),
                }),
              ],
          detail.cancelReason === null
            ? null
            : [t('kasl.subscriptionAdmin.detail.cancelReason'), detail.cancelReason],
          [
            t('kasl.subscriptionAdmin.field.firstOrder'),
            canOrders ? (
              <TextLink key="order" to={commerceOrderPath(summary.firstOrderId)}>
                {summary.firstOrderNumber}
              </TextLink>
            ) : (
              summary.firstOrderNumber
            ),
          ],
          [t('kasl.commerceAdmin.orders.buyer'), summary.buyerEmailMasked ?? none],
          [
            t('kasl.commerceAdmin.order.member'),
            detail.memberId === null
              ? t('kasl.commerceAdmin.order.memberLeft')
              : t('kasl.commerceAdmin.actor.member', { id: detail.memberId }),
          ],
          [t('kasl.subscriptionAdmin.field.amount'), won(summary.amountWon)],
          [
            t('kasl.subscription.field.cycle'),
            t(`kasl.commerce.recurring.cycle.${summary.cycleUnit}`, { count: summary.cycleCount }),
          ],
          detail.introCycles === 0
            ? null
            : [
                t('kasl.subscriptionAdmin.detail.intro'),
                t('kasl.subscriptionAdmin.detail.introValue', {
                  count: detail.introCycles,
                  amount: won(detail.regularPriceWon),
                }),
              ],
          detail.introCycles === 0
            ? null
            : [
                t('kasl.subscriptionAdmin.detail.introWithout'),
                t(`kasl.subscriptionAdmin.withoutConsent.${detail.introWithoutConsent}`),
              ],
          [
            t('kasl.subscriptionAdmin.detail.cycle'),
            t('kasl.commerce.field.cycleValue', { count: summary.currentCycleNo }),
          ],
          [
            t(ended ? 'kasl.subscription.field.lastPeriod' : 'kasl.subscription.field.period'),
            t('kasl.subscription.field.periodValue', {
              from: day(summary.currentPeriodStart),
              to: day(summary.currentPeriodEnd),
            }),
          ],
          ended ? null : [t('kasl.subscriptionAdmin.field.next'), nextStep(summary)],
          // 종료하면 결제 수단을 폐기하므로 이름을 표시하지 않는다
          ended
            ? null
            : [
                t('kasl.subscription.field.method'),
                detail.paymentMethod ?? t('kasl.subscriptionAdmin.detail.method.none'),
              ],
        ]}
      />
    </Section>
  );
}

function Cycles({ detail }: { detail: AdminSubscriptionDetail }) {
  const t = useSubscriptionAdminT();
  const { won, time } = useShown();
  return (
    <Section title={t('kasl.subscriptionAdmin.cycles.title')}>
      <DataTable
        caption={t('kasl.subscriptionAdmin.cycles.title')}
        captionHidden
        columns={[
          {
            id: 'cycle',
            header: t('kasl.subscriptionAdmin.cycles.number'),
            rowHeader: true,
            nowrap: true,
            cell: (cycle) => t('kasl.commerce.field.cycleValue', { count: cycle.cycleNo }),
          },
          {
            id: 'order',
            header: t('kasl.subscriptionAdmin.cycles.order'),
            cell: (cycle) => cycle.orderNumber,
          },
          {
            id: 'amount',
            header: t('kasl.subscriptionAdmin.field.amount'),
            align: 'end',
            nowrap: true,
            cell: (cycle) => won(cycle.amountWon),
          },
          {
            id: 'status',
            header: t('kasl.commerceAdmin.field.status'),
            cell: (cycle) => t(`kasl.commerceAdmin.order.status.${cycle.status}`),
          },
          {
            id: 'paidAt',
            header: t('kasl.subscriptionAdmin.cycles.paidAt'),
            nowrap: true,
            cell: (cycle) => time(cycle.paidAt),
          },
        ]}
        rows={detail.cycles}
        getRowId={(cycle) => cycle.orderNumber}
        getRowName={(cycle) => cycle.orderNumber}
      />
    </Section>
  );
}

function Consents({ detail }: { detail: AdminSubscriptionDetail }) {
  const t = useSubscriptionAdminT();
  const { won, day, time } = useShown();
  return (
    <Section title={t('kasl.subscriptionAdmin.consents.title')}>
      {detail.priceConsents.length === 0 ? (
        <p>{t('kasl.subscriptionAdmin.consents.empty')}</p>
      ) : (
        <DataTable
          caption={t('kasl.subscriptionAdmin.consents.title')}
          captionHidden
          columns={[
            {
              id: 'appliesOn',
              header: t('kasl.subscriptionAdmin.consents.appliesOn'),
              rowHeader: true,
              cell: (consent) => (
                <>
                  {t('kasl.subscriptionAdmin.consents.appliesValue', {
                    count: consent.appliesCycleNo,
                    date: day(consent.appliesOn),
                  })}
                  {consent.postponedFrom !== null && (
                    <span className="text-text-muted block font-normal">
                      {t('kasl.subscriptionAdmin.consents.postponed', {
                        date: day(consent.postponedFrom),
                        days: RESPONSE_DAYS,
                      })}
                    </span>
                  )}
                </>
              ),
            },
            {
              id: 'kind',
              header: t('kasl.subscriptionAdmin.consents.kind'),
              cell: (consent) =>
                t(
                  consent.introEnded
                    ? 'kasl.subscriptionAdmin.consents.kind.intro'
                    : 'kasl.subscriptionAdmin.consents.kind.announced',
                ),
            },
            {
              id: 'amount',
              header: t('kasl.subscriptionAdmin.consents.amount'),
              align: 'end',
              nowrap: true,
              cell: (consent) => won(consent.newPriceWon),
            },
            {
              id: 'status',
              header: t('kasl.subscriptionAdmin.consents.status'),
              cell: (consent) => (
                <>
                  {t(`kasl.subscriptionAdmin.consent.${consent.status}`)}
                  {consent.requestFailedAt !== null && (
                    <span className="block">
                      {t('kasl.subscriptionAdmin.consents.requestFailed', {
                        time: time(consent.requestFailedAt),
                      })}
                    </span>
                  )}
                </>
              ),
            },
            {
              id: 'respondedAt',
              header: t('kasl.subscriptionAdmin.consents.respondedAt'),
              nowrap: true,
              cell: (consent) => time(consent.respondedAt),
            },
          ]}
          rows={detail.priceConsents}
          getRowId={(consent) => String(consent.priceChangeId)}
          getRowName={(consent) => day(consent.appliesOn)}
        />
      )}
    </Section>
  );
}
