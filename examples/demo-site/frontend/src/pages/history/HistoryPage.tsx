import { useT } from '@isaacwell/kasl/headless';
import { i18n } from '../../i18n.ts';
import { PageTitle } from '@isaacwell/kasl/site-ui';

/**
 * 한 언어로만 제공하는 고정 페이지 견본 (`/history`, `locales: ['ko']`).
 *
 * 라우트에 `locales`를 적으면 그 언어로만 주소·프리렌더 HTML·sitemap이 생기고, 다른 언어의 메뉴에서 숨는다.
 * 영어 주소(`/en/history`)로 오면 서버와 화면이 한국어 주소로 보내고 배치가 "This page is only available in Korean"을 보인다.
 */
export function HistoryPage() {
  const t = useT(i18n);
  return (
    <article className="max-w-prose">
      <PageTitle lead={t('site.history.lead')}>{t('site.history.title')}</PageTitle>
      <ul className="flex list-disc flex-col gap-1 ps-6">
        <li>{t('site.history.item.start')}</li>
        <li>{t('site.history.item.locales')}</li>
      </ul>
    </article>
  );
}
