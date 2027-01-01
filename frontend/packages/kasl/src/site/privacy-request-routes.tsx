import { kaslI18n } from '../i18n/messages/index.ts';
import type { PublicRoute } from '../routing/routes.ts';
import { lazyPage } from './lazy-page.tsx';
import { PRIVACY_REQUEST_PATH } from './policy-routes.tsx';
import type { PrivacyRequestPageProps } from './PrivacyRequest.tsx';

/**
 * 요구 화면의 공개 라우트(`/privacy-request`). 내용이 코드에 있는 화면이라 첫 HTML은 빌드할 때 만든다(`prerender`).
 * 코어가 사이트의 공개 라우트에 늘 더한다(`createSitePublicApp`).
 */
export function createPrivacyRequestRoutes(options: PrivacyRequestPageProps): PublicRoute[] {
  const Page = lazyPage(async () => {
    const { PrivacyRequestPage } = await import('./PrivacyRequest.tsx');
    return () => <PrivacyRequestPage {...options} />;
  }, options.loading);
  return [
    {
      path: PRIVACY_REQUEST_PATH,
      page: Page,
      render: 'prerender',
      title: kaslI18n.text('kasl.privacyRequest.title'),
      description: kaslI18n.text('kasl.privacyRequest.description'),
    },
  ];
}
