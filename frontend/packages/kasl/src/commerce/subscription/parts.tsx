import { useQuery } from '@tanstack/react-query';
import { type ReactNode, useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router';
import { api } from '../../api/client.ts';
import { isApiError } from '../../api/errors.ts';
import { apiQuery, isLoadFailed } from '../../api/query.ts';
import { formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { announce } from '../../headless/a11y/live-region.tsx';
import { useMemberLoginRedirect } from '../../member/login-redirect.ts';
import { useApiUrl, useLocalePath, usePageTitle } from '../../routing/RouterShell.tsx';
import { NotFoundPage, PageTitle, standaloneLinkClass } from '../../site-ui/parts.tsx';
import { Notice } from '../../ui/Alert.tsx';
import { StatusBadge } from '../../ui/StatusBadge.tsx';
import type { Tone } from '../../ui/tone.ts';
import {
  type CommercePageProps,
  type Fact,
  type Loaded,
  describeFailure,
  useDay,
  useWon,
} from '../parts.tsx';
import {
  MEMBER_SUBSCRIPTIONS_URL,
  type MySubscriptionDetail,
  type MySubscriptionSummary,
  SUBSCRIPTIONS_PATH,
  type SubscriptionStatus,
  memberSubscriptionUrl,
  subscriptionPath,
} from './api.ts';
import { useSubscriptionT } from './messages/index.ts';

export const SUBSCRIPTION_TONE: Record<SubscriptionStatus, Tone> = {
  ACTIVE: 'success',
  PAYMENT_FAILED: 'danger',
  CANCEL_SCHEDULED: 'warning',
  ENDED: 'neutral',
};

/** 상태. 색조마다 아이콘의 모양이 다르고 상태를 글자로 표시한다 */
export function SubscriptionStatusBadge({ status }: { status: SubscriptionStatus }) {
  const t = useSubscriptionT();
  return (
    <StatusBadge tone={SUBSCRIPTION_TONE[status]} wrap>
      {t(`kasl.subscription.status.${status}`)}
    </StatusBadge>
  );
}

/** 목록과 상세가 함께 표시하는 값: 금액, 주기, 이용 기간, 다음 결제일 */
export function useSummaryFacts(): (subscription: MySubscriptionSummary) => (Fact | null)[] {
  const t = useSubscriptionT();
  const won = useWon();
  const day = useDay();
  const locale = useLocale();
  return (subscription) => {
    const { status, nextChargeOn, nextChargeWon } = subscription;
    const ended = status === 'ENDED';
    return [
      [t('kasl.subscription.field.amount'), won(subscription.amountWon)],
      [
        t('kasl.subscription.field.cycle'),
        t(`kasl.commerce.recurring.cycle.${subscription.cycleUnit}`, {
          count: subscription.cycleCount,
        }),
      ],
      [
        t(ended ? 'kasl.subscription.field.lastPeriod' : 'kasl.subscription.field.period'),
        t('kasl.subscription.field.periodValue', {
          from: day(subscription.currentPeriodStart),
          to: day(subscription.currentPeriodEnd),
        }),
      ],
      status === 'CANCEL_SCHEDULED'
        ? [t('kasl.subscription.field.endsOn'), day(subscription.currentPeriodEnd)]
        : null,
      // 결제하지 못한 동안의 결제일은 상세의 "다시 결제하는 날"로 표시한다
      status === 'PAYMENT_FAILED'
        ? null
        : [
            t('kasl.subscription.field.nextCharge'),
            ended || status === 'CANCEL_SCHEDULED'
              ? t('kasl.subscription.field.noCharge')
              : nextChargeOn !== null && nextChargeWon !== null
                ? t('kasl.subscription.field.nextChargeValue', {
                    date: day(nextChargeOn),
                    amount: formatNumber(nextChargeWon, locale),
                  })
                : // 결제 예정일이 지나 동의를 기다리거나, 결제하는 중이거나, 동의하지 않아 종료될 때다
                  t(
                    subscription.consentRequested
                      ? 'kasl.subscription.field.awaitingConsent'
                      : 'kasl.subscription.field.notScheduled',
                  ),
          ],
    ];
  };
}

/**
 * 정기 결제 하나를 조회한다. 동의하는 문구가 화면의 언어로 와야 하므로 주소에 언어를 붙이고, 읽는 도중에 문구가 변경되지 않게 창에 돌아와도
 * 다시 받지 않는다.
 */
export function useSubscription(id: string, page: CommercePageProps): Loaded<MySubscriptionDetail> {
  const { loading: Loading, failed: Failed, client } = page;
  const url = useApiUrl()(memberSubscriptionUrl(id));
  const query = useQuery({
    ...apiQuery<MySubscriptionDetail>(url, client ?? api),
    retry: false,
    staleTime: 0,
    refetchOnWindowFocus: false,
  });
  const redirecting = useMemberLoginRedirect(query.error);
  if (query.isPending || redirecting) return { data: undefined, view: <Loading /> };
  if (isLoadFailed(query)) {
    // 숫자가 아닌 번호는 서버가 잘못된 요청(400)으로 답한다
    const missing = isApiError(query.error, 'not-found') || !/^\d+$/.test(id);
    return {
      data: undefined,
      view: missing ? (
        <SubscriptionMissing page={page} />
      ) : (
        <Failed onRetry={() => void query.refetch()} />
      ),
    };
  }
  return { data: query.data, view: null, refetch: () => query.refetch() };
}

/** 정기 결제를 제공하지 않는 사이트에서 이 주소를 직접 열었을 때: 사이트의 없는 페이지와 같은 화면과 제목이다 */
export function NotOffered() {
  usePageTitle(useSubscriptionT()('kasl.route.notFound'));
  return <NotFoundPage />;
}

/**
 * 정기 결제를 찾지 못했을 때. 이 정기 결제만 없는지, 사이트가 정기 결제를 제공하지 않는지는 목록의 응답으로 구분한다: 제공하지 않는 사이트에
 * 없는 기능의 이름과 목록 링크를 표시하지 않는다.
 */
function SubscriptionMissing({ page }: { page: CommercePageProps }) {
  const { loading: Loading, client } = page;
  const list = useQuery({
    ...apiQuery<MySubscriptionSummary[]>(MEMBER_SUBSCRIPTIONS_URL, client ?? api),
    retry: false,
  });
  if (list.isPending) return <Loading />;
  return isApiError(list.error, 'not-found') ? <NotOffered /> : <SubscriptionNotFound />;
}

function SubscriptionNotFound() {
  const t = useSubscriptionT();
  return (
    <div className="flex flex-col items-start gap-4">
      <PageTitle lead={t('kasl.subscription.notFound.body')}>
        {t('kasl.subscription.notFound.title')}
      </PageTitle>
      <ToSubscriptions />
    </div>
  );
}

export function ToSubscriptions() {
  const t = useSubscriptionT();
  const to = useLocalePath();
  return (
    <Link to={to(SUBSCRIPTIONS_PATH)} className={standaloneLinkClass}>
      {t('kasl.subscription.toList')}
    </Link>
  );
}

export function ToSubscription({ id, children }: { id: number; children?: ReactNode }) {
  const t = useSubscriptionT();
  const to = useLocalePath();
  return (
    <Link to={to(subscriptionPath(id))} className={standaloneLinkClass}>
      {children ?? t('kasl.subscription.toDetail')}
    </Link>
  );
}

/** 등록 창에서 돌아왔는데 결제 수단이 등록되지 않은 이유. 그 뒤에 등록하면 서버가 이유를 내려 주지 않는다 */
export function MethodFailure({ detail }: { detail: MySubscriptionDetail }) {
  const t = useSubscriptionT();
  if (detail.paymentMethodFailure === null) return null;
  return (
    <Notice tone="danger" title={t('kasl.subscription.result.title')}>
      <p>{t(`kasl.subscription.result.${detail.paymentMethodFailure}`)}</p>
      {detail.paymentMethod !== null && <p>{t('kasl.subscription.result.unchanged')}</p>}
    </Notice>
  );
}

/** 처리하지 못한 이유를 읽는 자리. 비어 있어도 미리 둔다: 나중에 생긴 알림 영역의 글은 읽히지 않는 화면 낭독기가 있다 */
export function FailureArea({ error }: { error: unknown }) {
  const t = useSubscriptionT();
  return (
    <div role="alert" data-kasl-subscription-failure="">
      {error !== null && <Notice tone="danger">{describeFailure(error, t)}</Notice>}
    </div>
  );
}

export interface Action {
  busy: boolean;
  /** 결제 수단 등록 창으로 이동하는 중인지 */
  leaving: boolean;
  error: unknown;
  /** 요청을 보낸다. 이동할 주소를 반환하면 문서를 그 주소로 이동한다. 겹쳐 누른 것은 무시한다 */
  run: (send: () => Promise<string | null>) => void;
}

/** 결제 수단 등록 창으로 이동하는 중이라는 안내. 누른 버튼의 아래에 표시한다(낭독기에는 `useAction`이 같은 글을 알린다) */
export function LeavingNote({ action }: { action: Action }) {
  const t = useSubscriptionT();
  return action.leaving ? <p>{t('kasl.subscription.leaving')}</p> : null;
}

const IDLE = { busy: false, leaving: false, error: null };

/**
 * 누르면 바로 처리하는 요청. 등록 창에서 [뒤로]로 돌아오면 브라우저가 이동하던 중의 화면을 그대로 되살리므로 처음 상태로 되돌리고 `onRestored`를
 * 부른다.
 */
export function useAction(onRestored: () => void): Action {
  const t = useSubscriptionT();
  const running = useRef(false);
  const [state, setState] = useState<Omit<Action, 'run'>>(IDLE);
  const restored = useRef(onRestored);
  useEffect(() => {
    restored.current = onRestored;
  });
  useEffect(() => {
    const shown = (event: PageTransitionEvent) => {
      if (!event.persisted) return;
      running.current = false;
      setState(IDLE);
      restored.current();
    };
    window.addEventListener('pageshow', shown);
    return () => {
      window.removeEventListener('pageshow', shown);
    };
  }, []);
  const run = useCallback(
    (send: () => Promise<string | null>) => {
      if (running.current) return;
      running.current = true;
      setState({ ...IDLE, busy: true });
      send().then(
        (launchPath) => {
          if (launchPath === null) {
            running.current = false;
            setState(IDLE);
            return;
          }
          // 등록 창은 이 사이트의 화면이 아니므로 문서를 이동한다. 이동하는 동안에는 다시 누르지 못한다
          setState({ busy: true, leaving: true, error: null });
          announce(t('kasl.subscription.leaving'));
          window.location.assign(launchPath);
        },
        (error: unknown) => {
          running.current = false;
          setState({ ...IDLE, error });
        },
      );
    },
    [t],
  );
  return { ...state, run };
}
