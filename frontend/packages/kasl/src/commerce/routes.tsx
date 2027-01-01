import type { ComponentType } from 'react';
import type { ApiClient } from '../api/client.ts';
import type { PublicRoute } from '../routing/routes.ts';
import { lazyPage } from '../site/lazy-page.tsx';
import { ORDERS_PATH } from './api.ts';
import type { koCommerceShell } from './messages/ko.shell.ts';
import { commerceShellI18n } from './messages/shell.ts';
import type { CommercePageProps } from './parts.tsx';
import { SUBSCRIPTION_PAGES } from './subscription/routes.tsx';

/** 주문 화면의 옵션 */
export interface CommerceRoutesOptions {
  /** 불러오는 동안 표시할 화면 */
  loading: ComponentType;
  /** 불러오지 못했을 때 표시할 화면 */
  failed: ComponentType<{ onRetry: () => void }>;
  /** 기본은 코어의 API 클라이언트 */
  client?: ApiClient;
}

interface CommercePage {
  /** `ORDERS_PATH` 뒤의 주소. 백엔드의 `MemberOnlyPages` 등록과 같아야 한다 */
  path: string;
  title: keyof typeof koCommerceShell;
  load: () => Promise<ComponentType<CommercePageProps>>;
}

/** 주문 화면. 자리 값이 있는 주소보다 고정된 주소(`/orders/subscriptions`)가 먼저 맞으므로 순서는 상관없다 */
const ORDER_PAGES: readonly CommercePage[] = [
  {
    path: '',
    title: 'kasl.commerce.list.title',
    load: async () => (await import('./OrderListPage.tsx')).OrderListPage,
  },
  {
    path: '/:orderNumber',
    title: 'kasl.commerce.detail.title',
    load: async () => (await import('./OrderDetailPage.tsx')).OrderDetailPage,
  },
  {
    path: '/:orderNumber/confirm',
    title: 'kasl.commerce.confirm.title',
    load: async () => (await import('./OrderConfirmPage.tsx')).OrderConfirmPage,
  },
  {
    path: '/:orderNumber/result',
    title: 'kasl.commerce.result.title',
    load: async () => (await import('./OrderResultPage.tsx')).OrderResultPage,
  },
  {
    path: '/:orderNumber/contract',
    title: 'kasl.commerce.contract.title',
    load: async () => (await import('./OrderContractPage.tsx')).OrderContractPage,
  },
  {
    path: '/:orderNumber/withdrawal',
    title: 'kasl.commerce.withdrawal.title',
    load: async () => (await import('./OrderWithdrawalPage.tsx')).OrderWithdrawalPage,
  },
];

/**
 * 구매자 화면의 라우트. 회원만 보는 화면이라 서버는 내용 없는 HTML을 내주고(검색에서 제외) 화면이 회원의 API로 내용을 받는다.
 * 주소는 백엔드가 이메일과 결제창의 복귀에 사용하는 것과 같아야 하므로 옵션으로 변경할 수 없다.
 */
export function createCommerceRoutes(options: CommerceRoutesOptions): PublicRoute[] {
  const orderPages = ORDER_PAGES.map(({ path, title, load }) => ({
    path: `${ORDERS_PATH}${path}`,
    title: commerceShellI18n.text(title),
    load,
  }));
  return [...orderPages, ...SUBSCRIPTION_PAGES].map(({ path, title, load }) => ({
    path,
    page: lazyPage(async () => {
      const Page = await load();
      return () => <Page {...options} />;
    }, options.loading),
    render: 'server',
    title,
  }));
}
