import type { AdminNavItem } from '../../../admin/AdminLayout.tsx';
import type { AdminExtensions } from '../../../admin/extensions.tsx';
import type { AdminRoute } from '../../../routing/routes.ts';
import {
  COMMERCE_PRICE_CHANGES_PATH,
  COMMERCE_PRICE_CHANGE_NEW_PATH,
  COMMERCE_SUBSCRIPTIONS_MENU,
  COMMERCE_SUBSCRIPTIONS_PATH,
} from './api.ts';
import { subscriptionAdminI18n } from './messages/index.ts';
import { CommercePriceChangeCreatePage } from './PriceChangeCreatePage.tsx';
import { CommercePriceChangeListPage } from './PriceChangeListPage.tsx';
import { RECURRING_REFUND_SETTING_KEYS, RefundSettingsSection } from './RefundSettingsSection.tsx';
import { CommerceSubscriptionDetailPage } from './SubscriptionDetailPage.tsx';
import { CommerceSubscriptionListPage } from './SubscriptionListPage.tsx';

const menu = COMMERCE_SUBSCRIPTIONS_MENU;

/** 정기 결제의 관리자 메뉴, 라우트, 설정 구역. 정기 결제를 제공하지 않는 사이트에는 서버의 메뉴와 설정 키가 없어 표시되지 않는다 */
export const subscriptionAdmin: {
  nav: AdminNavItem[];
  routes: AdminRoute[];
  extensions: AdminExtensions;
} = {
  extensions: {
    settingsSections: [
      {
        group: 'basic',
        keys: RECURRING_REFUND_SETTING_KEYS,
        component: RefundSettingsSection,
        superAdminOnly: true,
      },
    ],
  },
  nav: [
    {
      to: COMMERCE_SUBSCRIPTIONS_PATH,
      label: subscriptionAdminI18n.text('kasl.subscriptionAdmin.list.title'),
      description: subscriptionAdminI18n.text('kasl.subscriptionAdmin.list.menuHint'),
      menu,
    },
  ],
  routes: [
    {
      path: COMMERCE_SUBSCRIPTIONS_PATH,
      page: CommerceSubscriptionListPage,
      title: subscriptionAdminI18n.text('kasl.subscriptionAdmin.list.title'),
      menu,
    },
    {
      path: COMMERCE_PRICE_CHANGES_PATH,
      page: CommercePriceChangeListPage,
      title: subscriptionAdminI18n.text('kasl.subscriptionAdmin.changes.title'),
      menu,
    },
    {
      path: COMMERCE_PRICE_CHANGE_NEW_PATH,
      page: CommercePriceChangeCreatePage,
      title: subscriptionAdminI18n.text('kasl.subscriptionAdmin.announce.title'),
      menu,
    },
    {
      path: `${COMMERCE_SUBSCRIPTIONS_PATH}/:id`,
      page: CommerceSubscriptionDetailPage,
      title: subscriptionAdminI18n.text('kasl.subscriptionAdmin.detail.title'),
      menu,
    },
  ],
};
