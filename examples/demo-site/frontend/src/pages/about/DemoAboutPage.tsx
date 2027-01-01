import { useT } from '@isaacwell/kasl/headless';
import { useLocalePath } from '@isaacwell/kasl/site';
import { linkClass } from '@isaacwell/kasl/site-ui';
import { TextLink } from '@isaacwell/kasl/ui';
import { Link } from 'react-router';
import { ESTIMATE_SHEET_PATH } from '../../features/estimate-sheet/index.ts';
import { HelpfulVote } from '../../features/helpful-vote/index.ts';
import { OPEN_POSTS_PATH } from '../../features/open-post/index.ts';
import { i18n } from '../../i18n.ts';
import { AboutPage } from './AboutPage.tsx';

/**
 * 데모의 사이트 소개(`/about`): 고정 페이지 견본(`AboutPage`) 아래에 데모에만 있는 견본의 링크와 투표를 잇는다.
 * `AboutPage.tsx`는 새 사이트의 템플릿과 내용이 같아야 해서 거기에는 넣지 않는다.
 */
export function DemoAboutPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <>
      <AboutPage />
      <div className="mt-6 flex max-w-prose flex-col gap-6">
        <section className="flex flex-col gap-2">
          <h2 className="text-2xl font-bold">{t('site.about.form.title')}</h2>
          <p>
            {t('site.about.form.body')}{' '}
            <Link to={to('/seminar')} className={linkClass}>
              {t('site.seminar.title')}
            </Link>
          </p>
        </section>
        <section className="flex flex-col gap-2">
          <h2 className="text-2xl font-bold">{t('site.about.try.title')}</h2>
          <p>{t('site.about.try.estimateSheet')}</p>
          <p>
            <TextLink href={ESTIMATE_SHEET_PATH}>{t('site.estimate-sheet.title')}</TextLink>
          </p>
          <p>{t('site.about.try.openPost')}</p>
          <p>
            <TextLink href={OPEN_POSTS_PATH}>{t('site.open-post.title')}</TextLink>
          </p>
        </section>
        <HelpfulVote page="ABOUT" />
      </div>
    </>
  );
}
