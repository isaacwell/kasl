import { useT } from '@isaacwell/kasl/headless';
import { PageHeading, useLocalePath } from '@isaacwell/kasl/site';
import { Link, Outlet } from 'react-router';
import { i18n } from '../i18n.ts';

export function Layout() {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <div className="bg-surface text-text min-h-screen">
      <header className="border-line border-b p-4">
        <nav aria-label={t('nav.main')} className="flex gap-4">
          <Link to={to('/')}>{t('nav.home')}</Link>
          <Link to={to('/about')}>{t('nav.about')}</Link>
          <Link to={to('/notices')}>{t('nav.notices')}</Link>
        </nav>
      </header>
      <main className="p-4">
        <Outlet />
      </main>
    </div>
  );
}

export function NotFoundPage() {
  const t = useT(i18n);
  return <PageHeading>{t('notFound.title')}</PageHeading>;
}
