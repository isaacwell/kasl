import { useT } from '@isaacwell/kasl/headless';
import { useLocalePath } from '@isaacwell/kasl/site';
import { Link } from 'react-router';
import { i18n } from '../../i18n.ts';
import { PageTitle, linkClass } from '@isaacwell/kasl/site-ui';

/**
 * 방문자 AI의 안내 페이지 (`/assistant`, `render: 'prerender'`, 선택 모듈 `kasl-ai`).
 *
 * 방문자 AI의 버튼과 대화 창은 레이아웃(`SiteLayout`)에 있다: 서버가 첫 HTML의 초기 데이터에 상태를 실어 주므로
 * 모든 페이지에 두어도 화면이 뜬 뒤에 API를 부르지 않는다. 사이트가 방문자 AI를 켜지 않았으면 버튼이 없고,
 * 이 페이지에는 안내 글과 문의 링크만 보인다(사람에게 닿는 길은 AI와 관계없이 늘 있다).
 */
export function AssistantPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <article className="flex max-w-prose flex-col gap-6">
      <PageTitle lead={t('site.assistant.lead')}>{t('site.assistant.title')}</PageTitle>
      <p>
        {t('site.assistant.other')}{' '}
        <Link to={to('/contact')} className={linkClass}>
          {t('site.footer.contact')}
        </Link>
      </p>
    </article>
  );
}
