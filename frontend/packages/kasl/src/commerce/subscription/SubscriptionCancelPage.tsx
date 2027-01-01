import { useQuery, useQueryClient } from '@tanstack/react-query';
import { type RefObject, useMemo, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api } from '../../api/client.ts';
import { isApiError } from '../../api/errors.ts';
import { apiKey, apiQuery, isLoadFailed } from '../../api/query.ts';
import { useHeadingFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useApiUrl, useLocalePath } from '../../routing/RouterShell.tsx';
import { PageTitle, standaloneLinkClass, subtleButtonClass } from '../../site-ui/parts.tsx';
import { Notice } from '../../ui/Alert.tsx';
import {
  type CommercePageProps,
  Facts,
  Section,
  SellerHelp,
  mutedClass,
  pageClass,
  sectionTitleClass,
  useDay,
  useWon,
} from '../parts.tsx';
import {
  type CancellationOption,
  type CancellationPage,
  type MySubscriptionDetail,
  type RefundCalculation,
  createSubscriptionApi,
  memberSubscriptionUrl,
  subscriptionPath,
} from './api.ts';
import { useSubscriptionT } from './messages/index.ts';
import {
  FailureArea,
  SubscriptionStatusBadge,
  ToSubscription,
  useAction,
  useSubscription,
  useSummaryFacts,
} from './parts.tsx';

/**
 * 정기 결제의 해지(`/orders/subscriptions/:id/cancel`). 가입만큼 쉬워야 하므로 화면 하나에서 끝난다.
 *
 * - 방법마다 종료일과 환급액을 표시하고, 같은 크기와 모양의 버튼을 둔다. 어느 방법도 미리 선택하거나 권하지 않는다.
 * - 화면을 연 뒤에 환급액이 달라졌으면(날짜가 변경됨 등) 해지하지 않고 새 금액과 이유를 표시한다. 구매자가 확인하지 않은 금액으로 처리하지 않는다.
 * - 이유를 묻거나 다시 확인하지 않는다. 결과를 이 화면에 모두 표시하므로 화면 자체가 확인 단계다.
 */
export function SubscriptionCancelPage(page: CommercePageProps) {
  const { id = '' } = useParams();
  const t = useSubscriptionT();
  const to = useLocalePath();
  const queryClient = useQueryClient();
  const detailUrl = useApiUrl()(memberSubscriptionUrl(id));
  const { loading: Loading, failed: Failed } = page;
  const subscription = useSubscription(id, page);
  const [done, setDone] = useState<CancellationOption | null>(null);
  const [doneRef, focusDone] = useHeadingFocus();
  const { data } = subscription;
  const options = useQuery({
    ...apiQuery<CancellationPage>(memberSubscriptionUrl(id, 'cancellation'), page.client ?? api),
    retry: false,
    staleTime: 0,
    enabled: data !== undefined && data.summary.status !== 'ENDED' && done === null,
  });
  if (data === undefined) return subscription.view;
  const { summary } = data;

  if (done !== null) {
    return (
      <div className={pageClass} data-kasl-subscription-cancelled={done.choice}>
        <PageTitle>{t('kasl.subscription.cancel.title')}</PageTitle>
        <div className="flex flex-col gap-3">
          <h2 ref={doneRef} className={sectionTitleClass}>
            {t(`kasl.subscription.cancel.done.${done.choice}`)}
          </h2>
          <DoneBody done={done} />
          <p>{t('kasl.subscription.cancel.done.mail')}</p>
        </div>
        <SellerHelp />
        <ToSubscription id={summary.id} />
      </div>
    );
  }
  if (summary.status === 'ENDED') {
    return (
      <div className={pageClass}>
        <PageTitle>{t('kasl.subscription.cancel.title')}</PageTitle>
        <Notice tone="info" title={t('kasl.subscription.cancel.ended.title')}>
          {summary.endReason === null
            ? t('kasl.subscription.field.noCharge')
            : t(`kasl.subscription.endReason.${summary.endReason}`)}
        </Notice>
        <ToSubscription id={summary.id} />
      </div>
    );
  }
  if (options.isPending) return <Loading />;
  if (isLoadFailed(options)) {
    return (
      <Failed
        onRetry={() => {
          void subscription.refetch();
          void options.refetch();
        }}
      />
    );
  }
  return (
    <div className={pageClass} data-kasl-subscription-cancel="">
      <PageTitle
        lead={t(
          options.data.options.length > 1
            ? 'kasl.subscription.cancel.lead'
            : 'kasl.subscription.cancel.leadOne',
        )}
      >
        {t('kasl.subscription.cancel.title')}
      </PageTitle>
      <Subscription detail={data} />
      <Options
        id={summary.id}
        cancellation={options.data}
        page={page}
        onDone={(option, updated) => {
          setDone(option);
          queryClient.setQueryData(apiKey(detailUrl), updated);
          focusDone();
          announce(t(`kasl.subscription.cancel.done.${option.choice}`));
        }}
        reload={async () => {
          const [, reloaded] = await Promise.all([subscription.refetch(), options.refetch()]);
          return reloaded.data;
        }}
      />
      <Link to={to(subscriptionPath(summary.id))} className={standaloneLinkClass}>
        {t('kasl.subscription.cancel.back')}
      </Link>
    </div>
  );
}

function DoneBody({ done }: { done: CancellationOption }) {
  const t = useSubscriptionT();
  const locale = useLocale();
  const day = useDay();
  if (done.choice === 'PERIOD_END') {
    return <p>{t('kasl.subscription.cancel.done.PERIOD_END.body', { date: day(done.endsOn) })}</p>;
  }
  return (
    <p>
      {done.refundWon === 0
        ? t('kasl.subscription.cancel.done.IMMEDIATE_REFUND.noRefund')
        : t('kasl.subscription.cancel.done.IMMEDIATE_REFUND.body', {
            amount: formatNumber(done.refundWon, locale),
          })}
    </p>
  );
}

/** 해지하는 정기 결제 */
function Subscription({ detail }: { detail: MySubscriptionDetail }) {
  const t = useSubscriptionT();
  const factsOf = useSummaryFacts();
  return (
    <Facts
      items={[
        [t('kasl.subscription.field.name'), detail.summary.name],
        [
          t('kasl.commerce.field.status'),
          <SubscriptionStatusBadge key="status" status={detail.summary.status} />,
        ],
        ...factsOf(detail.summary),
      ]}
    />
  );
}

/** 환급액이 달라져 해지하지 않은 결과 */
interface RefundChange {
  choice: CancellationOption['choice'];
  refundWon: number;
  /** 이용한 일수가 늘었으면 전과 뒤의 일수. 다른 이유(그 사이의 환급)면 null */
  days: { from: number; to: number } | null;
}

const refundingOf = (cancellation: CancellationPage | undefined) =>
  cancellation?.options.find((option) => option.calculation !== null);

/** 서버가 환급액이 달라져 거부했으면 그 내용, 다른 오류면 null */
function refundChange(
  error: unknown,
  choice: CancellationOption['choice'],
  before: CancellationPage,
  after: CancellationPage | undefined,
): RefundChange | null {
  if (!isApiError(error, 'conflict') || error.code !== 'refund-changed') return null;
  const refundWon = error.problem['refundWon'];
  if (typeof refundWon !== 'number') return null;
  const from = refundingOf(before)?.calculation?.usedDays;
  const now = refundingOf(after);
  const to = now?.calculation?.usedDays;
  return {
    choice,
    // 다시 조회한 화면의 금액과 안내의 금액이 다르지 않게 한다
    refundWon: now?.refundWon ?? refundWon,
    days: from !== undefined && to !== undefined && to > from ? { from, to } : null,
  };
}

/** 환급액이 달라진 이유와 새 금액. 초점을 여기로 옮기므로 알림 영역으로 만들지 않는다(두 번 읽힌다) */
function RefundChanged({
  change,
  headingRef,
}: {
  change: RefundChange;
  headingRef: RefObject<HTMLHeadingElement | null>;
}) {
  const t = useSubscriptionT();
  const locale = useLocale();
  return (
    <Notice tone="warning">
      <h3 ref={headingRef} className="font-bold" data-kasl-refund-changed="">
        {t('kasl.subscription.cancel.changed.title')}
      </h3>
      <p>
        {change.days === null
          ? t('kasl.subscription.cancel.changed.other')
          : t('kasl.subscription.cancel.changed.days', change.days)}
      </p>
      <p>
        {t('kasl.subscription.cancel.changed.body', {
          amount: formatNumber(change.refundWon, locale),
          button: t(`kasl.subscription.cancel.${change.choice}.submit`),
        })}
      </p>
    </Notice>
  );
}

function Options({
  id,
  cancellation,
  page,
  onDone,
  reload,
}: {
  id: number;
  cancellation: CancellationPage;
  page: CommercePageProps;
  onDone: (option: CancellationOption, updated: MySubscriptionDetail) => void;
  reload: () => Promise<CancellationPage | undefined>;
}) {
  const t = useSubscriptionT();
  const day = useDay();
  const won = useWon();
  const apiUrl = useApiUrl();
  const subscriptions = useMemo(
    () => createSubscriptionApi(page.client, apiUrl),
    [page.client, apiUrl],
  );
  const action = useAction(() => void reload());
  const { options } = cancellation;
  const refunding = refundingOf(cancellation);
  const [changed, setChanged] = useState<RefundChange | null>(null);
  const [changedRef, focusChanged] = useHeadingFocus();
  const cancel = (option: CancellationOption) => {
    if (action.busy) return;
    setChanged(null);
    action.run(async () => {
      try {
        onDone(option, await subscriptions.cancel(id, option));
      } catch (error) {
        // 다른 창에서 먼저 해지했을 수 있으므로 지금 상태를 다시 받는다
        const change = refundChange(error, option.choice, cancellation, await reload());
        if (change === null) throw error;
        setChanged(change);
        focusChanged();
      }
      return null;
    });
  };
  return (
    <>
      <Section title={t('kasl.subscription.cancel.options')}>
        <FailureArea error={action.error} />
        {changed !== null && <RefundChanged change={changed} headingRef={changedRef} />}
        <ul className={`grid gap-4 ${options.length > 1 ? 'md:grid-cols-2' : ''}`.trim()}>
          {options.map((option) => {
            const { choice } = option;
            const helpId = `kasl-cancel-${choice}`;
            return (
              <li
                key={choice}
                className="border-line-strong rounded-card flex flex-col gap-3 border p-4"
                data-kasl-cancel-option={choice}
              >
                <h3 className="font-bold">{t(`kasl.subscription.cancel.${choice}.title`)}</h3>
                <div id={helpId} className="flex flex-col gap-3">
                  <Facts
                    items={[
                      [t('kasl.subscription.cancel.endsOn'), day(option.endsOn)],
                      [t('kasl.subscription.cancel.refund'), won(option.refundWon)],
                    ]}
                  />
                  <p>
                    {t(
                      choice === 'IMMEDIATE_REFUND' && option.refundWon === 0
                        ? 'kasl.subscription.cancel.IMMEDIATE_REFUND.noRefund'
                        : `kasl.subscription.cancel.${choice}.body`,
                    )}
                  </p>
                </div>
                {/* 두 버튼은 크기와 모양이 같다: 한쪽을 강조하면 구매자의 선택을 유도한다 */}
                <button
                  type="button"
                  className={`${subtleButtonClass} mt-auto w-full`}
                  aria-describedby={helpId}
                  aria-disabled={action.busy ? true : undefined}
                  onClick={() => {
                    cancel(option);
                  }}
                >
                  {t(`kasl.subscription.cancel.${choice}.submit`)}
                </button>
              </li>
            );
          })}
        </ul>
        <p role="status">{action.busy ? t('kasl.subscription.cancel.working') : ''}</p>
      </Section>
      {refunding !== undefined && refunding.calculation !== null && (
        <Calculation
          calculation={refunding.calculation}
          refundWon={refunding.refundWon}
          decided={cancellation.settingsDecided}
        />
      )}
    </>
  );
}

/** 환급액의 계산 내역. 구매자가 금액을 직접 확인할 수 있게 계산에 사용한 값을 모두 표시한다 */
function Calculation({
  calculation,
  refundWon,
  decided,
}: {
  calculation: RefundCalculation;
  refundWon: number;
  decided: boolean;
}) {
  const t = useSubscriptionT();
  const won = useWon();
  if (calculation.paidWon === 0) {
    return (
      <Section title={t('kasl.subscription.cancel.calculation')}>
        <p>{t('kasl.subscription.cancel.calculation.unpaid')}</p>
      </Section>
    );
  }
  return (
    <Section title={t('kasl.subscription.cancel.calculation')}>
      <p className={mutedClass}>{t('kasl.subscription.cancel.calculation.body')}</p>
      <Facts
        items={[
          [t('kasl.subscription.cancel.calculation.paid'), won(calculation.paidWon)],
          [
            t('kasl.subscription.cancel.calculation.days'),
            t('kasl.subscription.cancel.calculation.daysValue', {
              period: calculation.periodDays,
              used: calculation.usedDays,
            }),
          ],
          [
            t('kasl.subscription.cancel.calculation.day'),
            t(
              calculation.cancelDayUsed
                ? 'kasl.subscription.cancel.calculation.day.used'
                : 'kasl.subscription.cancel.calculation.day.unused',
            ),
          ],
          calculation.refundedWon === 0
            ? null
            : [t('kasl.subscription.cancel.calculation.refunded'), won(calculation.refundedWon)],
          [
            t('kasl.subscription.cancel.calculation.rounding'),
            t(
              calculation.roundedUp
                ? 'kasl.subscription.cancel.calculation.rounding.up'
                : 'kasl.subscription.cancel.calculation.rounding.down',
            ),
          ],
          [t('kasl.subscription.cancel.refund'), won(refundWon)],
        ]}
      />
      {!decided && <Notice tone="warning">{t('kasl.subscription.cancel.undecided')}</Notice>}
    </Section>
  );
}
