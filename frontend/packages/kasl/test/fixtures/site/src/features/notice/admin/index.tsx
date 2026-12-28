import type { AdminNavItem, AdminRoute } from '@isaacwell/kasl/admin';
import { useT } from '@isaacwell/kasl/headless';
import { PageHeading } from '@isaacwell/kasl/site';
import { i18n } from '../../../i18n.ts';

export function NoticeAdminListPage() {
  const t = useT(i18n);
  return <PageHeading>{t('notice.manage')}</PageHeading>;
}

export const noticeAdminRoutes: AdminRoute[] = [
  { path: '/notices', page: NoticeAdminListPage, title: i18n.text('notice.manage') },
];
export const noticeAdminNav: AdminNavItem[] = [
  { to: '/notices', label: i18n.text('notice.manage') },
];
