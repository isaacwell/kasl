import { Link } from 'react-router';
import { useLocalePath } from '../../routing/RouterShell.tsx';
import { PageTitle, standaloneLinkClass } from '../../site-ui/parts.tsx';
import { Notice } from '../../ui/Alert.tsx';
import {
  type CommercePageProps,
  Facts,
  ToList,
  actionsClass,
  pageClass,
  useDay,
  useMemberData,
} from '../parts.tsx';
import { MEMBER_SUBSCRIPTIONS_URL, type MySubscriptionSummary, subscriptionPath } from './api.ts';
import { useSubscriptionT } from './messages/index.ts';
import { NotOffered, SubscriptionStatusBadge, ToSubscription, useSummaryFacts } from './parts.tsx';

/**
 * 정기 결제 목록(`/orders/subscriptions`). 상세를 거치지 않고 해지할 수 있게 항목마다 해지 링크를 둔다. 링크의 이름에 상품 이름을 넣고, 이름이 같은
 * 정기 결제가 있으면 이용 기간의 시작일을, 시작일까지 같으면 번호를 넣어 구분한다(KWCAG 6.4.3).
 */
export function SubscriptionListPage(page: CommercePageProps) {
  const t = useSubscriptionT();
  const to = useLocalePath();
  const factsOf = useSummaryFacts();
  const day = useDay();
  const list = useMemberData<MySubscriptionSummary[]>(
    MEMBER_SUBSCRIPTIONS_URL,
    page,
    // 정기 결제를 제공하는 사이트의 목록은 비어 있어도 404가 아니다
    <NotOffered />,
  );
  if (list.data === undefined) return list.view;
  const subscriptions = list.data;
  const linkName = ({ id, name, currentPeriodStart }: MySubscriptionSummary) => {
    const sameName = subscriptions.filter((other) => other.id !== id && other.name === name);
    if (sameName.length === 0) return t('kasl.subscription.list.name', { name });
    const from = day(currentPeriodStart);
    return sameName.some((other) => other.currentPeriodStart === currentPeriodStart)
      ? t('kasl.subscription.list.sameNameAndStart', { name, from, id })
      : t('kasl.subscription.list.sameName', { name, from });
  };
  return (
    <div className={pageClass}>
      <PageTitle>{t('kasl.subscription.list.title')}</PageTitle>
      {subscriptions.length === 0 ? (
        <p>{t('kasl.subscription.list.empty')}</p>
      ) : (
        <ul className="flex flex-col gap-3">
          {subscriptions.map((subscription) => {
            const { id, name, status } = subscription;
            const named = { name: linkName(subscription) };
            return (
              <li
                key={id}
                className="border-line rounded-card flex flex-col gap-3 border p-4"
                data-kasl-subscription={id}
              >
                <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
                  <h2 className="min-w-0 font-bold wrap-anywhere">{name}</h2>
                  <SubscriptionStatusBadge status={status} />
                </div>
                <Facts items={factsOf(subscription)} />
                {subscription.consentRequested && (
                  <Notice
                    tone="warning"
                    actions={
                      <Link
                        to={to(subscriptionPath(id, 'price-change'))}
                        className={standaloneLinkClass}
                      >
                        {t('kasl.subscription.consent.linkOf', named)}
                      </Link>
                    }
                  >
                    {t('kasl.subscription.list.consent')}
                  </Notice>
                )}
                <div className={actionsClass}>
                  <ToSubscription id={id}>
                    {t('kasl.subscription.toDetailOf', named)}
                  </ToSubscription>
                  {(status === 'ACTIVE' || status === 'PAYMENT_FAILED') && (
                    <Link to={to(subscriptionPath(id, 'cancel'))} className={standaloneLinkClass}>
                      {t('kasl.subscription.toCancelOf', named)}
                    </Link>
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
      <ToList />
    </div>
  );
}
