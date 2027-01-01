import type { AdminNavItem } from '../../admin/AdminLayout.tsx';
import type { AdminExtensions } from '../../admin/extensions.tsx';
import type { AdminRoute } from '../../routing/routes.ts';
import {
  COMMERCE_ORDERS_MENU,
  COMMERCE_ORDERS_PATH,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_REFUNDS_PATH,
  COMMERCE_WITHDRAWALS_PATH,
  COMMERCE_WITHDRAWAL_NEW_PATH,
} from './api.ts';
import { subscriptionAdmin } from '../subscription/admin/index.ts';
import { commerceAdminI18n } from './messages/index.ts';
import { CommerceOrderDetailPage } from './OrderDetailPage.tsx';
import { CommerceOrderListPage } from './OrderListPage.tsx';
import { CommerceRefundCorrectionPage } from './RefundCorrectionPage.tsx';
import { CommerceRefundListPage } from './RefundListPage.tsx';
import { CommerceWithdrawalProcessPage } from './WithdrawalProcessPage.tsx';
import { CommerceWithdrawalDetailPage } from './WithdrawalDetailPage.tsx';
import { CommerceWithdrawalListPage } from './WithdrawalListPage.tsx';
import { CommerceWithdrawalRegisterPage } from './WithdrawalRegisterPage.tsx';

/**
 * `@isaacwell/kasl/commerce/admin`: 주문·결제 모듈(선택 모듈 `kasl-commerce`)의 관리자 화면. 사이트의 관리자 진입 파일이
 * `createCommerceAdmin()`이 반환한 메뉴와 라우트를 등록한다(`site.ts`에 `commerce()`를 넣으면 자동).
 * 화면: 주문 목록(`/commerce-orders`)과 상세(`/commerce-orders/:id`)는 메뉴 `commerce-orders`, 청약철회의 목록(`/commerce-refunds`)과
 * 등록·상세·수락, 환급 목록(`/commerce-refunds/refunds`)은 메뉴 `commerce-refunds`다.
 * 정기 결제를 제공하는 사이트에는 정기 결제의 목록과 상세, 금액 변경의 예고(`/commerce-subscriptions`, 메뉴 `commerce-subscriptions`)가 있다.
 */
export interface CommerceAdminModule {
  nav: AdminNavItem[];
  routes: AdminRoute[];
  extensions: AdminExtensions;
}

/** 주문·결제 모듈의 관리자 메뉴와 라우트를 만든다 */
export function createCommerceAdmin(): CommerceAdminModule {
  return {
    extensions: subscriptionAdmin.extensions,
    nav: [
      {
        to: COMMERCE_ORDERS_PATH,
        label: commerceAdminI18n.text('kasl.commerceAdmin.orders.title'),
        description: commerceAdminI18n.text('kasl.commerceAdmin.orders.menuHint'),
        menu: COMMERCE_ORDERS_MENU,
      },
      {
        to: COMMERCE_WITHDRAWALS_PATH,
        label: commerceAdminI18n.text('kasl.commerceAdmin.withdrawals.title'),
        description: commerceAdminI18n.text('kasl.commerceAdmin.withdrawals.menuHint'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      ...subscriptionAdmin.nav,
    ],
    routes: [
      {
        path: COMMERCE_ORDERS_PATH,
        page: CommerceOrderListPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.orders.title'),
        menu: COMMERCE_ORDERS_MENU,
      },
      {
        path: `${COMMERCE_ORDERS_PATH}/:id`,
        page: CommerceOrderDetailPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.order.title'),
        menu: COMMERCE_ORDERS_MENU,
      },
      {
        path: COMMERCE_WITHDRAWALS_PATH,
        page: CommerceWithdrawalListPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.withdrawals.title'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      {
        path: COMMERCE_REFUNDS_PATH,
        page: CommerceRefundListPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.refunds.title'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      {
        path: COMMERCE_WITHDRAWAL_NEW_PATH,
        page: CommerceWithdrawalRegisterPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.register.title'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      {
        path: `${COMMERCE_WITHDRAWALS_PATH}/withdrawals/:id`,
        page: CommerceWithdrawalDetailPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.withdrawal.title'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      {
        path: `${COMMERCE_WITHDRAWALS_PATH}/withdrawals/:id/process`,
        page: CommerceWithdrawalProcessPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.process.title'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      {
        path: `${COMMERCE_REFUNDS_PATH}/:id/correction`,
        page: CommerceRefundCorrectionPage,
        title: commerceAdminI18n.text('kasl.commerceAdmin.correct.title'),
        menu: COMMERCE_REFUNDS_MENU,
      },
      ...subscriptionAdmin.routes,
    ],
  };
}

export {
  type AdminOrderDetail,
  type AdminOrderSummary,
  type AdminRefund,
  type AdminWithdrawalDetail,
  type AdminWithdrawalSummary,
  COMMERCE_ORDERS_MENU,
  COMMERCE_ORDERS_PATH,
  COMMERCE_REFUNDS_MENU,
  COMMERCE_REFUNDS_PATH,
  COMMERCE_WITHDRAWALS_PATH,
  type CommerceAdminApi,
  commerceOrderPath,
  commerceWithdrawalPath,
  createCommerceAdminApi,
  useCommerceAdminApi,
} from './api.ts';
export { commerceAdminI18n, useCommerceAdminT } from './messages/index.ts';
export { CommerceOrderDetailPage } from './OrderDetailPage.tsx';
export { CommerceOrderListPage } from './OrderListPage.tsx';
export { CommerceRefundCorrectionPage } from './RefundCorrectionPage.tsx';
export { CommerceRefundListPage } from './RefundListPage.tsx';
export { CommerceWithdrawalProcessPage } from './WithdrawalProcessPage.tsx';
export { CommerceWithdrawalDetailPage } from './WithdrawalDetailPage.tsx';
export { CommerceWithdrawalListPage } from './WithdrawalListPage.tsx';
export { CommerceWithdrawalRegisterPage } from './WithdrawalRegisterPage.tsx';
