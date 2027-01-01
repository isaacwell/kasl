import type { ShopQuoteView } from '../api.ts';

/** 관리자 화면의 주소(관리자 주소 아래) */
export const SHOP_QUOTES_PATH = '/shop-quotes';
export const SHOP_TRIAL_PATH = '/shop-trial';
export const shopQuotePath = (id: number) => `${SHOP_QUOTES_PATH}/${id}`;

/** 관리자 API의 주소 (`ShopQuoteAdminController.BASE`, `ShopTrialAdminController.BASE`) */
export const SHOP_QUOTES_ADMIN_URL = '/api/admin/shop-quotes';
export const SHOP_TRIAL_URL = '/api/admin/shop-trial';
export const shopQuotesUrl = (page: number, size: number) =>
  `${SHOP_QUOTES_ADMIN_URL}?page=${page}&size=${size}`;
export const shopQuoteUrl = (id: string | number | undefined) =>
  `${SHOP_QUOTES_ADMIN_URL}/${id ?? ''}`;
export const shopQuotePriceUrl = (id: number) => `${shopQuoteUrl(id)}/price`;

/** 견적의 상태는 마지막으로 만든 주문의 상태다. 주문이 없으면 금액을 확정하지 않은 요청이다 */
export const shopQuoteStatus = (quote: ShopQuoteView) => quote.orders[0]?.status ?? 'NONE';
