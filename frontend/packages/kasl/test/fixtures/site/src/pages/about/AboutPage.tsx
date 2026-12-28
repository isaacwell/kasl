import { useT } from '@isaacwell/kasl/headless';
import { PageHeading } from '@isaacwell/kasl/site';
import { i18n } from '../../i18n.ts';

export function AboutPage() {
  const t = useT(i18n);
  return (
    <>
      <PageHeading>{t('about.title')}</PageHeading>
      <p className="text-text-muted">{t('about.body')}</p>
    </>
  );
}
