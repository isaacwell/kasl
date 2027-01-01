import { Link, useSearchParams } from 'react-router';
import { formatNumber } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { pageNumberOf, useLocalePath } from '../routing/RouterShell.tsx';
import { PageNav, PageTitle, standaloneLinkClass } from '../site-ui/parts.tsx';
import { StatusBadge } from '../ui/StatusBadge.tsx';
import { ORDERS_PATH, type MyOrderPage, myOrdersUrl, orderPath } from './api.ts';
import { useCommerceT } from './messages/index.ts';
import {
  type CommercePageProps,
  DateTimeText,
  Facts,
  mutedClass,
  pageClass,
  useMemberData,
  useWon,
} from './parts.tsx';
import { ORDER_STATE_TONE, orderState } from './state.ts';
import { SubscriptionsLink } from './subscription/SubscriptionsLink.tsx';

const LIST_ID = 'kasl-order-list';

/**
 * 주문 내역(`/orders`). 최근에 주문한 순서이고, 주문마다 상세로 이동하는 링크의 이름이 다르다(주문 번호를 넣는다). 상태는 글자와 아이콘으로 표시한다.
 */
export function OrderListPage(page: CommercePageProps) {
  const t = useCommerceT();
  const locale = useLocale();
  const to = useLocalePath();
  const won = useWon();
  const [params] = useSearchParams();
  const orders = useMemberData<MyOrderPage>(myOrdersUrl(pageNumberOf(params)), page);
  if (orders.data === undefined) return orders.view;
  const { items, totalItems, totalPages } = orders.data;
  return (
    <div className={pageClass}>
      <PageTitle>{t('kasl.commerce.list.title')}</PageTitle>
      {totalItems === 0 ? (
        <p>{t('kasl.commerce.list.empty')}</p>
      ) : (
        <>
          <SubscriptionsLink
            found={items.some((order) => order.subscriptionId !== null)}
            morePages={totalPages > 1}
            page={page}
          />
          <p id={LIST_ID} className={mutedClass}>
            {t('kasl.commerce.list.count', { total: totalItems })}
          </p>
          <ul className="flex flex-col gap-3">
            {items.map((order) => {
              const state = orderState(order);
              return (
                <li
                  key={order.orderNumber}
                  className="border-line rounded-card flex flex-col gap-3 border p-4"
                  data-kasl-order={order.orderNumber}
                >
                  <div className="flex flex-wrap items-start justify-between gap-x-4 gap-y-2">
                    <h2 className="min-w-0 font-bold wrap-anywhere">
                      {order.itemCount > 1
                        ? t('kasl.commerce.list.more', {
                            name: order.firstItem,
                            count: formatNumber(order.itemCount - 1, locale),
                          })
                        : order.firstItem}
                    </h2>
                    <StatusBadge tone={ORDER_STATE_TONE[state]} wrap>
                      {t(`kasl.commerce.state.${state}`)}
                    </StatusBadge>
                  </div>
                  <Facts
                    items={[
                      [
                        t('kasl.commerce.field.placedAt'),
                        <DateTimeText key="placedAt" value={order.placedAt} />,
                      ],
                      [t('kasl.commerce.amounts.total'), won(order.totalWon)],
                      order.refundedWon > 0
                        ? [t('kasl.commerce.field.refunded'), won(order.refundedWon)]
                        : null,
                      order.cycleNo === null
                        ? null
                        : [
                            t('kasl.commerce.field.cycle'),
                            t('kasl.commerce.field.cycleValue', { count: order.cycleNo }),
                          ],
                    ]}
                  />
                  <p>
                    <Link to={to(orderPath(order.orderNumber))} className={standaloneLinkClass}>
                      {t('kasl.commerce.list.order', { number: order.orderNumber })}
                    </Link>
                  </p>
                </li>
              );
            })}
          </ul>
          <PageNav
            page={orders.data.page}
            pageCount={totalPages}
            hrefOf={(next) => `${to(ORDERS_PATH)}${next > 1 ? `?page=${String(next)}` : ''}`}
            listId={LIST_ID}
          />
        </>
      )}
    </div>
  );
}
