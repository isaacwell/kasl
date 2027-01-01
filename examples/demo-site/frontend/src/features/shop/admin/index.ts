import { defineFeatureAdmin } from '@isaacwell/kasl/site/admin';
import { shopAdminI18n } from './messages.ts';
import { SHOP_QUOTES_PATH, SHOP_TRIAL_PATH } from './api.ts';
import { ShopQuoteDetailPage } from './ShopQuoteDetailPage.tsx';
import { ShopQuoteListPage } from './ShopQuoteListPage.tsx';
import { ShopTrialPage } from './ShopTrialPage.tsx';

/** 서버에 등록한 메뉴 키 (`ShopFeature.QUOTE_MENU`, `ShopFeature.TRIAL_MENU`) */
const QUOTE_MENU = 'shop-quote';
const TRIAL_MENU = 'shop-trial';

/** 상점의 관리자 쪽: 맞춤 견적과 주문 처리 예약. 주문과 환급의 화면은 주문·결제 모듈에 있다 */
export default defineFeatureAdmin({
  nav: [
    {
      to: SHOP_QUOTES_PATH,
      label: shopAdminI18n.text('site.shop.admin.quote.menu'),
      menu: QUOTE_MENU,
    },
    {
      to: SHOP_TRIAL_PATH,
      label: shopAdminI18n.text('site.shop.admin.trial.title'),
      menu: TRIAL_MENU,
    },
  ],
  routes: [
    {
      path: SHOP_QUOTES_PATH,
      page: ShopQuoteListPage,
      title: shopAdminI18n.text('site.shop.admin.quote.title'),
      menu: QUOTE_MENU,
    },
    {
      path: `${SHOP_QUOTES_PATH}/:id`,
      page: ShopQuoteDetailPage,
      title: shopAdminI18n.text('site.shop.admin.quote.detail'),
      menu: QUOTE_MENU,
    },
    {
      path: SHOP_TRIAL_PATH,
      page: ShopTrialPage,
      title: shopAdminI18n.text('site.shop.admin.trial.title'),
      menu: TRIAL_MENU,
    },
  ],
});
