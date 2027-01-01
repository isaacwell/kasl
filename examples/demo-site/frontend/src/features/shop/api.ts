import type { components } from '../../generated/site-api.ts';

/*
 * 상점 견본의 주소와 타입 (백엔드 `org.example.demo.shop`). 주문 확인, 결제 결과, 주문 내역의 화면은 주문·결제 모듈의 것이다(`/orders`).
 */

/** 상품 화면의 주소(언어 접두어 제외). 백엔드 `ShopPublicPages`의 패턴과 같다 */
export const SHOP_PATH = '/shop';
export const SHOP_PRODUCT_PATH = `${SHOP_PATH}/:id`;
/** 회원 전용 화면의 주소. 백엔드 `ShopFeature`의 `MemberOnlyPages.of(…)`와 같다 */
export const SHOP_ORDER_PATH = `${SHOP_PATH}/:id/order`;
export const SHOP_LIBRARY_PATH = '/shop-library';
export const shopProductPath = (id: string) => `${SHOP_PATH}/${id}`;
export const shopOrderPath = (id: string) => `${shopProductPath(id)}/order`;

/** 공개 조회. 첫 HTML의 초기 데이터와 주소가 같아야 하므로 화면에서는 `useApiUrl`로 언어를 붙여 사용한다 */
export const SHOP_PRODUCTS_URL = '/api/public/shop/products';
export const shopProductUrl = (id: string | undefined) => `${SHOP_PRODUCTS_URL}/${id ?? ''}`;

const MEMBER_SHOP_URL = '/api/member/shop';
export const SHOP_ORDERS_URL = `${MEMBER_SHOP_URL}/orders`;
export const SHOP_QUOTES_URL = `${MEMBER_SHOP_URL}/quotes`;
export const SHOP_ENTITLEMENTS_URL = `${MEMBER_SHOP_URL}/entitlements`;
export const shopEntitlementOpenUrl = (id: number) => `${SHOP_ENTITLEMENTS_URL}/${id}/open`;

type Schemas = components['schemas'];

export type ShopProductItem = Schemas['ShopProductItem'];
export type ShopProductDetail = Schemas['ShopProductDetail'];
export type ShopOrderRequest = Schemas['ShopOrderRequest'];
export type ShopOrderPlaced = Schemas['ShopOrderPlaced'];
export type ShopQuoteRequest = Schemas['ShopQuoteRequest'];
export type ShopQuoteWork = ShopQuoteRequest['work'];
export type ShopEntitlementItem = Schemas['ShopEntitlementItem'];
export type ShopContent = Schemas['ShopContent'];
export type ShopQuoteView = Schemas['ShopQuoteView'];
export type ShopQuoteList = Schemas['PageResponseShopQuoteView'];
export type ShopOrderTrial = Schemas['ShopOrderTrial'];
