import { useT } from '@isaacwell/kasl/headless';
import { PageHeading } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';

export function HomePage() {
  const t = useT(i18n);
  return (
    <>
      <PageHeading>{t('home.title')}</PageHeading>
      <p>{t('home.description')}</p>
    </>
  );
}
