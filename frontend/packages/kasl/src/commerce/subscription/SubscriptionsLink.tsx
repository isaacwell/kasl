import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { api } from '../../api/client.ts';
import { apiQuery } from '../../api/query.ts';
import { useLocalePath } from '../../routing/RouterShell.tsx';
import { standaloneLinkClass } from '../../site-ui/parts.tsx';
import type { CommercePageProps } from '../parts.tsx';
import { MEMBER_SUBSCRIPTIONS_URL, type MySubscriptionSummary, SUBSCRIPTIONS_PATH } from './api.ts';
import { useSubscriptionT } from './messages/index.ts';

/**
 * 주문 내역의 위에 두는 정기 결제 목록의 링크. 이 쪽의 주문에 정기 결제가 있으면 표시한다. 다른 쪽에만 있을 수 있으면 목록을 조회해 확인한다:
 * 정기 결제를 제공하지 않는 사이트에는 표시하지 않는다.
 */
export function SubscriptionsLink({
  found,
  morePages,
  page,
}: {
  found: boolean;
  morePages: boolean;
  page: CommercePageProps;
}) {
  const t = useSubscriptionT();
  const to = useLocalePath();
  const others = useQuery({
    ...apiQuery<MySubscriptionSummary[]>(MEMBER_SUBSCRIPTIONS_URL, page.client ?? api),
    enabled: !found && morePages,
    retry: false,
  });
  if (!found && (others.data ?? []).length === 0) return null;
  return (
    <p>
      <Link to={to(SUBSCRIPTIONS_PATH)} className={standaloneLinkClass}>
        {t('kasl.subscription.fromOrders')}
      </Link>
    </p>
  );
}
