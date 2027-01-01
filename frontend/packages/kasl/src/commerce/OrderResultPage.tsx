import { useQuery } from '@tanstack/react-query';
import { type ReactNode, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';
import { api } from '../api/client.ts';
import { apiQuery } from '../api/query.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import {
  PageTitle,
  primaryButtonClass,
  standaloneLinkClass,
  subtleButtonClass,
} from '../site-ui/parts.tsx';
import { type NoticeTone, ToneIcon, noticeClass } from '../ui/Alert.tsx';
import {
  type BuyerPaymentState,
  type MyOrderDetail,
  type PaymentStatus,
  memberOrderUrl,
  orderPath,
} from './api.ts';
import { useCommerceT } from './messages/index.ts';
import { useSubscriptionT } from './subscription/messages/index.ts';
import {
  type CommercePageProps,
  Facts,
  SellerHelp,
  ToList,
  actionsClass,
  mutedClass,
  pageClass,
  useMemberData,
  useWon,
} from './parts.tsx';

/** 결과가 나올 때까지 다시 조회하는 간격과 횟수(3분). 그 뒤에는 구매자가 [다시 확인]을 누른다 */
const POLL_INTERVAL = 5_000;
const POLL_COUNT = 36;

/** 곧 다른 상태로 바뀌는 상태. 이 동안에는 다시 결제할 수 없다 */
const WAITING_STATES: ReadonlySet<BuyerPaymentState> = new Set([
  'CHECKING',
  'PROCESSING',
  'CANCELLING',
]);

interface Outcome {
  tone: NoticeTone;
  title: string;
  body: ReactNode;
  /** 구매자가 주문 확인 화면에서 다시 결제할 수 있는지 */
  again?: boolean;
  /** 주문이 접수되었는지. 결제한 금액과 계약 문서를 보낸 곳을 표시한다 */
  done?: boolean;
  /** 판매자의 문의처를 표시할지 */
  help?: boolean;
}

/**
 * 결제 결과(`/orders/:orderNumber/result`). 결제창에서 돌아온 구매자가 처음 보는 화면이다.
 *
 * - 결과를 확인하는 동안에는 자동으로 다시 조회하고, 상태가 바뀌면 `role="status"`로 읽힌다. 초점은 옮기지 않는다.
 * - 결과를 모르는 동안에는 다시 결제하는 버튼을 두지 않는다: 대금이 두 번 결제될 수 있다.
 * - 결제되지 않았으면 결제되지 않았다고 표시하고, 판매자가 알린 이유와 다음에 할 일을 함께 표시한다.
 */
export function OrderResultPage(page: CommercePageProps) {
  const { orderNumber = '' } = useParams();
  const payment = useQuery({
    ...apiQuery<PaymentStatus>(memberOrderUrl(orderNumber, 'payment'), page.client ?? api),
    retry: false,
    staleTime: 0,
  });
  const order = useMemberData<MyOrderDetail>(memberOrderUrl(orderNumber), page);
  const state = payment.data?.state;
  const waiting = state !== undefined && WAITING_STATES.has(state);
  const [polls, setPolls] = useState(0);
  const { refetch } = payment;
  useEffect(() => {
    if (!waiting || polls >= POLL_COUNT) return undefined;
    const timer = window.setTimeout(() => {
      void refetch().finally(() => {
        setPolls((current) => current + 1);
      });
    }, POLL_INTERVAL);
    return () => {
      window.clearTimeout(timer);
    };
  }, [waiting, polls, refetch]);
  // 상태가 바뀌면 주문도 다시 받는다: 주문이 접수되면 결제한 금액과 계약 문서가 생긴다
  const refetchOrder = order.data === undefined ? null : order.refetch;
  const stale = order.data !== undefined && state !== undefined && order.data.payment !== state;
  useEffect(() => {
    if (stale && refetchOrder !== null) void refetchOrder();
    // eslint-disable-next-line react-hooks/exhaustive-deps -- 결제의 상태가 바뀐 때에만 한 번 다시 받는다
  }, [state, stale]);
  if (order.data === undefined) return order.view;
  return (
    <Result
      order={order.data}
      payment={
        payment.data ?? {
          state: order.data.payment,
          failure: null,
          reason: null,
          replacedBy: null,
          enrollmentFailed: false,
        }
      }
      waiting={waiting}
      auto={polls < POLL_COUNT}
      onRecheck={async () => (await refetch()).data}
    />
  );
}

function useOutcome(): (order: MyOrderDetail, payment: PaymentStatus) => Outcome {
  const t = useSubscriptionT();
  const notPaid = <p>{t('kasl.commerce.result.notPaid')}</p>;
  return (order, payment) => {
    const free = order.totalWon === 0;
    const notStarted: Outcome = {
      tone: 'warning',
      title: t(
        free ? 'kasl.commerce.result.NOT_STARTED.free' : 'kasl.commerce.result.NOT_STARTED.title',
      ),
      body: free ? null : notPaid,
      again: true,
    };
    const ended: Outcome = {
      tone: 'warning',
      title: t('kasl.commerce.result.ORDER_ENDED.title'),
      body: (
        <p>
          {order.voidCause === null
            ? t('kasl.commerce.result.notPaid')
            : t(`kasl.commerce.void.${order.voidCause}`)}
        </p>
      ),
      help: true,
    };
    switch (payment.state) {
      case 'NOT_REQUIRED':
        if (order.status === 'PENDING') return notStarted;
        if (order.status === 'VOID') return ended;
        return {
          tone: 'success',
          title: t('kasl.commerce.result.DONE.title'),
          body: <p>{t('kasl.commerce.result.DONE.free')}</p>,
          done: true,
        };
      case 'DONE':
        return {
          tone: 'success',
          title: t('kasl.commerce.result.DONE.title'),
          body: <p>{t('kasl.commerce.result.DONE.body')}</p>,
          done: true,
        };
      case 'CHECKING':
      case 'PROCESSING':
      case 'CANCELLING':
        return {
          tone: 'info',
          title: t(`kasl.commerce.result.${payment.state}.title`),
          body: <p>{t(`kasl.commerce.result.${payment.state}.body`)}</p>,
        };
      case 'NOT_STARTED':
        return notStarted;
      case 'WAITING':
        return {
          tone: 'warning',
          title: t('kasl.commerce.result.WAITING.title'),
          body: <p>{t('kasl.commerce.result.WAITING.body')}</p>,
          again: true,
        };
      case 'FAILED':
        return {
          tone: 'danger',
          title: t(
            payment.enrollmentFailed
              ? 'kasl.subscription.result.title'
              : 'kasl.commerce.result.FAILED.title',
          ),
          body: (
            <>
              <p>
                {t(
                  payment.enrollmentFailed
                    ? `kasl.subscription.result.${payment.failure ?? 'OTHER'}`
                    : `kasl.commerce.result.FAILED.${payment.failure ?? 'OTHER'}`,
                )}
              </p>
              {payment.reason !== null && <p className="whitespace-pre-line">{payment.reason}</p>}
              {notPaid}
            </>
          ),
          again: true,
        };
      case 'REFUSED_BY_SITE':
        return {
          tone: 'danger',
          title: t('kasl.commerce.result.REFUSED_BY_SITE.title'),
          body: (
            <>
              <p>{t('kasl.commerce.result.REFUSED_BY_SITE.body')}</p>
              {payment.reason !== null && (
                <p className="whitespace-pre-line">
                  {t('kasl.commerce.result.REFUSED_BY_SITE.reason', { reason: payment.reason })}
                </p>
              )}
            </>
          ),
          again: true,
          help: true,
        };
      case 'ORDER_CHANGED':
        // 새 주문의 구매자가 다른 사람이면 서버가 새 주문을 알리지 않는다. 그때는 취소되었다고만 표시한다
        return payment.replacedBy === null
          ? { ...ended, body: notPaid }
          : {
              tone: 'warning',
              title: t('kasl.commerce.result.ORDER_CHANGED.title'),
              body: <p>{t('kasl.commerce.result.ORDER_CHANGED.body')}</p>,
            };
      case 'ORDER_ENDED':
        return ended;
    }
  };
}

function Result({
  order,
  payment,
  waiting,
  auto,
  onRecheck,
}: {
  order: MyOrderDetail;
  payment: PaymentStatus;
  waiting: boolean;
  auto: boolean;
  onRecheck: () => Promise<PaymentStatus | undefined>;
}) {
  const t = useCommerceT();
  const to = useLocalePath();
  const won = useWon();
  const outcomeOf = useOutcome();
  const outcome = outcomeOf(order, payment);
  const [checking, setChecking] = useState(false);
  const [rechecked, setRechecked] = useState(false);
  const recheck = () => {
    if (checking) return;
    setChecking(true);
    setRechecked(false);
    void onRecheck()
      .then((next) => {
        // 상태가 그대로이면 화면이 바뀌지 않아 눌린 것을 알 수 없다
        if (next?.state === payment.state) {
          setRechecked(true);
          announce(t('kasl.commerce.result.rechecked', { state: outcome.title }));
        }
      })
      .finally(() => {
        setChecking(false);
      });
  };
  return (
    <div className={pageClass} data-kasl-order-result={payment.state}>
      <PageTitle>{t('kasl.commerce.result.title')}</PageTitle>
      <div
        role="status"
        aria-atomic="true"
        className={noticeClass(outcome.tone)}
        data-kasl-order-outcome=""
      >
        <ToneIcon tone={outcome.tone} />
        <div className="text-text flex min-w-0 flex-1 flex-col gap-1">
          <p className="font-bold">{outcome.title}</p>
          {outcome.body}
        </div>
      </div>
      {waiting && (
        <div className="flex flex-col items-start gap-3">
          <p className={mutedClass}>
            {t(auto ? 'kasl.commerce.result.auto' : 'kasl.commerce.result.autoEnded')}
          </p>
          <button
            type="button"
            className={subtleButtonClass}
            aria-disabled={checking ? true : undefined}
            onClick={recheck}
          >
            {t('kasl.commerce.result.recheck')}
          </button>
          {rechecked && <p>{t('kasl.commerce.result.rechecked', { state: outcome.title })}</p>}
        </div>
      )}
      <Facts
        items={[
          [t('kasl.commerce.field.number'), order.orderNumber],
          outcome.done === true && order.paid !== null
            ? [t('kasl.commerce.paid.amount'), won(order.paid.amountWon)]
            : [t('kasl.commerce.amounts.total'), won(order.totalWon)],
        ]}
      />
      {outcome.done === true && order.buyer.email !== null && (
        <p className="wrap-anywhere">
          {t('kasl.commerce.result.contractMail', { email: order.buyer.email })}
        </p>
      )}
      {outcome.help === true && <SellerHelp />}
      <div className={actionsClass}>
        {payment.replacedBy !== null && (
          <Link to={to(orderPath(payment.replacedBy, 'confirm'))} className={primaryButtonClass}>
            {t('kasl.commerce.confirm.changed.link')}
          </Link>
        )}
        {outcome.again === true && (
          <Link to={to(orderPath(order.orderNumber, 'confirm'))} className={primaryButtonClass}>
            {t('kasl.commerce.result.toConfirm')}
          </Link>
        )}
        <Link to={to(orderPath(order.orderNumber))} className={standaloneLinkClass}>
          {t('kasl.commerce.toDetail')}
        </Link>
        <ToList />
      </div>
    </div>
  );
}
