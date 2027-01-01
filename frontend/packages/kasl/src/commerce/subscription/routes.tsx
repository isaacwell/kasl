import type { ComponentType } from 'react';
import { useServedNotFound } from '../../routing/RouterShell.tsx';
import type { CommercePageProps } from '../parts.tsx';
import { SUBSCRIPTIONS_PATH } from './api.ts';
import type { koSubscriptionShell } from './messages/ko.shell.ts';
import { subscriptionShellI18n } from './messages/shell.ts';

const page = (
  path: string,
  title: keyof typeof koSubscriptionShell,
  load: () => Promise<ComponentType<CommercePageProps>>,
) => ({
  path: `${SUBSCRIPTIONS_PATH}${path}`,
  title: subscriptionShellI18n.text(title),
  load: async () => offered(await load(), (await import('./parts.tsx')).NotOffered),
});

/**
 * 정기 결제를 제공하지 않는 사이트는 서버가 이 주소를 404로 응답한다. 로그인해도 없는 화면이므로 로그인 화면으로 이동하지 않고 없는 페이지로
 * 표시한다.
 */
const offered = (Page: ComponentType<CommercePageProps>, NotOffered: ComponentType) =>
  function OfferedPage(props: CommercePageProps) {
    return useServedNotFound() ? <NotOffered /> : <Page {...props} />;
  };

/** 정기 결제의 구매자 화면. 주소는 백엔드의 `MemberOnlyPages` 등록과 같아야 한다 */
export const SUBSCRIPTION_PAGES = [
  page(
    '',
    'kasl.subscription.list.title',
    async () => (await import('./SubscriptionListPage.tsx')).SubscriptionListPage,
  ),
  page(
    '/:id',
    'kasl.subscription.detail.title',
    async () => (await import('./SubscriptionDetailPage.tsx')).SubscriptionDetailPage,
  ),
  page(
    '/:id/cancel',
    'kasl.subscription.cancel.title',
    async () => (await import('./SubscriptionCancelPage.tsx')).SubscriptionCancelPage,
  ),
  page(
    '/:id/price-change',
    'kasl.subscription.price.title',
    async () => (await import('./SubscriptionPricePage.tsx')).SubscriptionPricePage,
  ),
];
