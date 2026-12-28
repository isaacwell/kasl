import { useT } from '@isaacwell/kasl/headless';
import { PageHeading } from '@isaacwell/kasl/site';
import { defineFeatureAdmin } from '@isaacwell/kasl/site/admin';
import { i18n } from '../../../i18n.ts';

function NoticeAdminListPage() {
  const t = useT(i18n);
  return <PageHeading>{t('notice.manage')}</PageHeading>;
}

export default defineFeatureAdmin({
  nav: [{ to: '/notices', label: i18n.text('notice.manage') }],
  routes: [{ path: '/notices', page: NoticeAdminListPage, title: i18n.text('notice.manage') }],
});
