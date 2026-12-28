import { useT } from '@isaacwell/kasl/headless';
import { PageTitle } from '@isaacwell/kasl/site-ui';
import { i18n } from '../i18n.ts';

export function AboutPage() {
  const t = useT(i18n);
  return <PageTitle lead={t('about.body')}>{t('about.title')}</PageTitle>;
}
