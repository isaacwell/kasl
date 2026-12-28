import { createPublicApp } from '@isaacwell/kasl/site';
import { siteConfig } from '../generated/build-settings.ts';
import { i18n } from '../i18n.ts';
import { Layout, NotFoundPage } from './Layout.tsx';
import { routes } from './routes.tsx';

/** 공개 앱. 브라우저 진입 파일과 빌드의 프리렌더가 같은 것을 쓴다. */
export default createPublicApp({
  config: siteConfig,
  siteName: i18n.text('site.name'),
  routes,
  layout: Layout,
  notFound: NotFoundPage,
});
