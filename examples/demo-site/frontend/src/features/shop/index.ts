import { type PublicRoute, dataTitle, defineFeature, lazyPage } from '@isaacwell/kasl/site';
import { Loading } from '@isaacwell/kasl/site-ui';
import { shopTitles } from './titles.ts';
import {
  SHOP_LIBRARY_PATH,
  SHOP_ORDER_PATH,
  SHOP_PATH,
  SHOP_PRODUCT_PATH,
  type ShopProductDetail,
  shopProductUrl,
} from './api.ts';

/*
 * 상점 견본의 공개 진입 파일: 주문·결제 모듈(`commerce()`)을 사용하는 상품 화면이다. 데모를 판매하는 사이트로 빌드할 때만 `src/site.ts`에 들어간다.
 * 상품 화면과 주문서는 사이트가 만들고, 주문을 만든 뒤의 화면(주문 확인, 결제 결과, 주문 내역, 청약철회)은 모듈이 제공한다.
 */

const ListPage = lazyPage(async () => (await import('./ShopPages.tsx')).ShopListPage, Loading);
const ProductPage = lazyPage(
  async () => (await import('./ShopPages.tsx')).ShopProductPage,
  Loading,
);
const OrderPage = lazyPage(
  async () => (await import('./ShopOrderPage.tsx')).ShopOrderPage,
  Loading,
);
const LibraryPage = lazyPage(
  async () => (await import('./ShopLibraryPage.tsx')).ShopLibraryPage,
  Loading,
);

export const shopRoutes: PublicRoute[] = [
  { path: SHOP_PATH, page: ListPage, render: 'server', title: shopTitles.text('site.shop.title') },
  {
    path: SHOP_PRODUCT_PATH,
    page: ProductPage,
    render: 'server',
    title: dataTitle<ShopProductDetail>({
      api: (params) => shopProductUrl(params['id']),
      from: (product) => product.item.name,
    }),
  },
  {
    path: SHOP_ORDER_PATH,
    page: OrderPage,
    render: 'server',
    title: shopTitles.text('site.shop.order.title'),
  },
  {
    path: SHOP_LIBRARY_PATH,
    page: LibraryPage,
    render: 'server',
    title: shopTitles.text('site.shop.library.title'),
  },
];

export { SHOP_PATH } from './api.ts';
export { shopTitles } from './titles.ts';

/** 사이트 선언(`src/site.ts`의 `features`)에 넣는 기능의 공개 쪽 */
export default defineFeature({ id: 'shop', routes: shopRoutes });
