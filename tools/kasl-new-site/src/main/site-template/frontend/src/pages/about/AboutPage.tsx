import { useT } from '@isaacwell/kasl/headless';
import { i18n } from '../../i18n.ts';
import { PageTitle } from '@isaacwell/kasl/site-ui';

/**
 * 고정 페이지 견본 (`/about`, `render: 'prerender'`). DB 내용이 없어 기능이 아니고 `src/pages/`에 둔다.
 *
 * 빌드할 때 React가 HTML을 미리 만들므로 그리는 도중에 `window`·`document` 같은 브라우저 전용 값을 쓰지 않는다
 * (쓰면 빌드가 실패한다). 문구는 사전에서 읽는다: 켜진 언어마다 HTML이 하나씩 만들어진다.
 * 관리자가 직접 고쳐야 하는 내용이면 고정 페이지가 아니라 단일 페이지형 기능(`example-page`)으로 만든다.
 */
export function AboutPage() {
  const t = useT(i18n);
  return (
    <article className="max-w-prose">
      <PageTitle lead={t('site.about.lead')}>{t('site.about.title')}</PageTitle>
      <div className="flex flex-col gap-6">
        <section className="flex flex-col gap-2">
          <h2 className="text-2xl font-bold">{t('site.about.what.title')}</h2>
          <p>{t('site.about.what.body')}</p>
        </section>
        <section className="flex flex-col gap-2">
          <h2 className="text-2xl font-bold">{t('site.about.how.title')}</h2>
          <ul className="flex list-disc flex-col gap-1 ps-6">
            <li>{t('site.about.how.prerender')}</li>
            <li>{t('site.about.how.server')}</li>
            <li>{t('site.about.how.popupZone')}</li>
          </ul>
        </section>
      </div>
    </article>
  );
}
