import { useMemo, useState } from 'react';
import { Link, useParams } from 'react-router';
import { useHeadingFocus } from '../../headless/a11y/focus.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { formatDate, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { useApiUrl, useLocalePath } from '../../routing/RouterShell.tsx';
import { PageTitle, standaloneLinkClass, subtleButtonClass } from '../../site-ui/parts.tsx';
import { Alert, Notice } from '../../ui/Alert.tsx';
import { orderPath } from '../api.ts';
import { useWindowClosed } from '../window-closed.ts';
import {
  type CommercePageProps,
  DateTimeText,
  Facts,
  Section,
  SellerHelp,
  ToList,
  actionsClass,
  mutedClass,
  pageClass,
  sectionTitleClass,
  useDay,
} from '../parts.tsx';
import {
  type MySubscriptionDetail,
  type SubscriptionCycle,
  createSubscriptionApi,
  subscriptionPath,
} from './api.ts';
import { useSubscriptionT } from './messages/index.ts';
import {
  FailureArea,
  LeavingNote,
  MethodFailure,
  SubscriptionStatusBadge,
  ToSubscriptions,
  useAction,
  useSubscription,
  useSummaryFacts,
} from './parts.tsx';

interface DetailProps {
  detail: MySubscriptionDetail;
  page: CommercePageProps;
  reload: () => Promise<unknown>;
}

/** 정기 결제 상세(`/orders/subscriptions/:id`). 이메일의 링크도 이 화면으로 연결된다. 해지를 다른 변경과 같은 자리의 첫 번째에 둔다 */
export function SubscriptionDetailPage(page: CommercePageProps) {
  const { id = '' } = useParams();
  const subscription = useSubscription(id, page);
  if (subscription.data === undefined) return subscription.view;
  return <Detail detail={subscription.data} page={page} reload={subscription.refetch} />;
}

function Detail({ detail, page, reload }: DetailProps) {
  const t = useSubscriptionT();
  const day = useDay();
  const factsOf = useSummaryFacts();
  const { summary } = detail;
  const ended = summary.status === 'ENDED';
  const closed = useWindowClosed(true);
  return (
    <div className={pageClass} data-kasl-subscription-detail={summary.status}>
      <PageTitle>{t('kasl.subscription.detail.title')}</PageTitle>
      {closed && <ClosedNotice detail={detail} />}
      <div className="flex flex-col gap-4">
        <Facts
          items={[
            [t('kasl.subscription.field.name'), summary.name],
            [
              t('kasl.commerce.field.status'),
              <SubscriptionStatusBadge key="status" status={summary.status} />,
            ],
            ...factsOf(summary),
            detail.nextRetryOn === null
              ? null
              : [t('kasl.subscription.field.retry'), day(detail.nextRetryOn)],
            summary.endedAt === null
              ? null
              : [
                  t('kasl.subscription.field.endedAt'),
                  <DateTimeText key="endedAt" value={summary.endedAt} />,
                ],
            // 종료하면 결제 수단을 폐기하므로 이름을 표시하지 않는다
            ended
              ? null
              : [
                  t('kasl.subscription.field.method'),
                  detail.paymentMethod ?? t('kasl.subscription.method.unnamed'),
                ],
          ]}
        />
        {ended && summary.endReason !== null && (
          <Notice tone="info">{t(`kasl.subscription.endReason.${summary.endReason}`)}</Notice>
        )}
        <MethodFailure detail={detail} />
        <PriceChangeNotice detail={detail} />
      </div>
      {!ended && <Actions detail={detail} page={page} reload={reload} />}
      <Section title={t('kasl.subscription.cycles.title')}>
        <ul className="flex flex-col gap-2">
          {detail.cycles.map((cycle) => (
            <Cycle key={cycle.orderNumber} cycle={cycle} />
          ))}
        </ul>
      </Section>
      <div className="flex flex-col gap-2">
        <SellerHelp />
        <ToSubscriptions />
        <ToList />
      </div>
    </div>
  );
}

/** 결제 수단을 변경하다가 등록 창을 닫고 돌아왔다 */
function ClosedNotice({ detail }: { detail: MySubscriptionDetail }) {
  const t = useSubscriptionT();
  const { status } = detail.summary;
  const changeable = status !== 'ENDED' && status !== 'CANCEL_SCHEDULED';
  const consenting = detail.priceChange?.status === 'PENDING' && detail.priceChange.answerable;
  return (
    <Alert tone="info">
      <p>{t('kasl.subscription.closed.change')}</p>
      {changeable && detail.paymentMethod !== null && (
        <p>{t('kasl.subscription.result.unchanged')}</p>
      )}
      {changeable && (
        <p>
          {t('kasl.subscription.closed.changeAgain', {
            button: t('kasl.subscription.method.change'),
          })}
        </p>
      )}
      {changeable && consenting && <p>{t('kasl.subscription.closed.consent')}</p>}
    </Alert>
  );
}

function Cycle({ cycle }: { cycle: SubscriptionCycle }) {
  const t = useSubscriptionT();
  const locale = useLocale();
  const to = useLocalePath();
  const amount = formatNumber(cycle.amountWon, locale);
  return (
    <li className="flex flex-wrap gap-x-4">
      <Link
        to={to(orderPath(cycle.orderNumber))}
        className={`${standaloneLinkClass} wrap-anywhere`}
      >
        {t('kasl.subscription.cycles.row', { count: cycle.cycleNo, number: cycle.orderNumber })}
      </Link>
      <span>
        {cycle.amountWon === 0
          ? t('kasl.subscription.cycles.free')
          : cycle.paidAt === null
            ? t('kasl.subscription.cycles.unpaid', { amount })
            : t('kasl.subscription.cycles.paid', {
                amount,
                date: formatDate(cycle.paidAt, locale),
              })}
      </span>
    </li>
  );
}

/** 금액 변경의 동의 요청과 구매자의 응답 */
function PriceChangeNotice({ detail }: { detail: MySubscriptionDetail }) {
  const t = useSubscriptionT();
  const locale = useLocale();
  const to = useLocalePath();
  const day = useDay();
  const change = detail.priceChange;
  if (change === null) return null;
  const values = {
    date: day(change.appliesOn),
    current: formatNumber(change.currentPriceWon, locale),
    next: formatNumber(change.newPriceWon, locale),
  };
  const requested = change.status === 'PENDING' && change.answerable;
  // 결제 예정일이 지났는데 응답하지 않아 결제를 미루는 중이다
  const waiting =
    requested && detail.summary.status === 'ACTIVE' && detail.summary.nextChargeOn === null;
  return (
    <Notice
      tone={requested ? 'warning' : 'info'}
      {...(requested
        ? {
            title: t(
              waiting
                ? 'kasl.subscription.consent.waiting.title'
                : 'kasl.subscription.consent.title',
            ),
          }
        : {})}
      actions={
        <Link
          to={to(subscriptionPath(detail.summary.id, 'price-change'))}
          className={standaloneLinkClass}
        >
          {t(requested ? 'kasl.subscription.consent.link' : 'kasl.subscription.consent.view')}
        </Link>
      }
    >
      {change.status === 'CONSENTED'
        ? t('kasl.subscription.consent.consented', values)
        : change.status === 'DECLINED'
          ? t('kasl.subscription.consent.declined')
          : t(
              waiting ? 'kasl.subscription.consent.waiting.body' : 'kasl.subscription.consent.body',
              values,
            )}
    </Notice>
  );
}

function Actions({ detail, page, reload }: DetailProps) {
  const t = useSubscriptionT();
  const to = useLocalePath();
  const day = useDay();
  const apiUrl = useApiUrl();
  const subscriptions = useMemo(
    () => createSubscriptionApi(page.client, apiUrl),
    [page.client, apiUrl],
  );
  const { id, status, currentPeriodEnd } = detail.summary;
  const [undone, setUndone] = useState(false);
  const [headingRef, focusHeading] = useHeadingFocus();
  const action = useAction(() => void reload());
  const scheduled = status === 'CANCEL_SCHEDULED';
  const undo = () => {
    action.run(async () => {
      try {
        await subscriptions.undoCancel(id);
      } finally {
        await reload();
      }
      setUndone(true);
      // 누른 버튼이 사라진다
      focusHeading();
      announce(t('kasl.subscription.undo.done'));
      return null;
    });
  };
  const change = () => {
    action.run(async () => (await subscriptions.changePaymentMethod(id)).launchPath);
  };
  return (
    <section aria-labelledby="kasl-subscription-actions" className="flex flex-col gap-4">
      <h2 id="kasl-subscription-actions" ref={headingRef} className={sectionTitleClass}>
        {t('kasl.subscription.detail.actions')}
      </h2>
      {undone && !scheduled && <Notice tone="success">{t('kasl.subscription.undo.done')}</Notice>}
      {status === 'PAYMENT_FAILED' && (
        <Notice tone="danger" title={t('kasl.subscription.failed.title')}>
          {detail.nextRetryOn === null
            ? t('kasl.subscription.failed.noRetry')
            : t('kasl.subscription.failed.body', { date: day(detail.nextRetryOn) })}
        </Notice>
      )}
      {scheduled && (
        <Notice
          tone="info"
          title={t('kasl.subscription.scheduled.title', { date: day(currentPeriodEnd) })}
        >
          {t('kasl.subscription.scheduled.body')}
        </Notice>
      )}
      <FailureArea error={action.error} />
      <div className={actionsClass}>
        <Link to={to(subscriptionPath(id, 'cancel'))} className={subtleButtonClass}>
          {t(scheduled ? 'kasl.subscription.toCancelNow' : 'kasl.subscription.toCancel')}
        </Link>
        <button
          type="button"
          className={subtleButtonClass}
          aria-disabled={action.busy ? true : undefined}
          aria-describedby="kasl-subscription-action-help"
          onClick={scheduled ? undo : change}
        >
          {t(scheduled ? 'kasl.subscription.undo' : 'kasl.subscription.method.change')}
        </button>
      </div>
      <p id="kasl-subscription-action-help" className={mutedClass}>
        {t(scheduled ? 'kasl.subscription.undo.help' : 'kasl.subscription.method.help')}
      </p>
      <LeavingNote action={action} />
    </section>
  );
}
