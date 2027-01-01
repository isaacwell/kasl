import { formatNumber, useLocale, useT } from '@isaacwell/kasl/headless';
import { shopI18n } from './messages.ts';
import type { ShopProductItem } from './api.ts';

/** 원화 금액을 화면의 언어로 표시한다 */
export function useWon(): (amount: number) => string {
  const t = useT(shopI18n);
  const locale = useLocale();
  return (amount) => t('site.shop.won', { amount: formatNumber(amount, locale) });
}

/**
 * 상품의 가격. 가격을 처음 표시하는 화면에 배송비까지 더한 총금액을 함께 표시한다(전자상거래법 제21조의2 제1항 제1호).
 */
export function ShopPrice({ item }: { item: ShopProductItem }) {
  const t = useT(shopI18n);
  const won = useWon();
  if (item.priceWon === null) return <>{t('site.shop.price.quote')}</>;
  if (item.priceWon === 0) return <>{t('site.shop.price.free')}</>;
  const price = won(item.priceWon);
  return (
    <>
      <strong>
        {item.cycle === null ? price : t(`site.shop.price.cycle.${item.cycle}`, { price })}
      </strong>
      {item.shippingWon > 0 && (
        <span className="block">
          {t('site.shop.price.shipping', {
            shipping: won(item.shippingWon),
            total: won(item.priceWon + item.shippingWon),
          })}
        </span>
      )}
    </>
  );
}
