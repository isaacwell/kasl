import { useId } from 'react';
import { Link } from 'react-router';
import { localize } from '../i18n/dictionary.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePath } from '../routing/RouterShell.tsx';
import { type SiteMenuItem, useSite, useSiteMenu } from '../site/context.tsx';
import { PRIVACY_POLICY_PATH } from '../site/PrivacyPolicy.tsx';
import { PRIVACY_REQUEST_PATH } from '../site/PrivacyRequest.tsx';
import { useSiteUiT } from './messages/index.ts';
import { PageTitle, linkClass } from './parts.tsx';

/**
 * 사이트맵 페이지의 주소. 방문자가 읽는 페이지라 검색엔진용 `sitemap.xml`(서버가 만든다)과 이름을 나눈다:
 * 화면은 "사이트맵"(`/site-map`, `SiteMapPage`), 검색엔진용은 `sitemap.xml`이다.
 */
export const SITE_MAP_PATH = '/site-map';

/** 메뉴의 한 단계를 목록으로 그린다. 묶음은 이름 아래에 하위 목록을 둔다(중첩 목록, KWCAG 5.3.2) */
function MenuList({ items, nested = false }: { items: readonly SiteMenuItem[]; nested?: boolean }) {
  return (
    <ul
      className={
        nested ? 'border-line mt-2 flex flex-col gap-2 border-s-2 ps-5' : 'flex flex-col gap-3'
      }
    >
      {items.map((item) => (
        <li key={item.id}>
          {item.href === undefined ? (
            // 묶음에는 주소가 없다: 이름만 적고 하위 목록이 뒤따른다
            <span className="font-bold">{item.label}</span>
          ) : (
            <Link
              to={item.href}
              aria-current={item.current ? 'page' : undefined}
              className={`${linkClass} inline-flex min-h-6 items-center`}
            >
              {item.label}
            </Link>
          )}
          {item.children !== undefined && <MenuList items={item.children} nested />}
        </li>
      ))}
    </ul>
  );
}

/**
 * 사이트맵 (`/site-map`, WCAG 2.4.5 여러 방법). 주 메뉴 말고 페이지를 찾는 둘째 길이다.
 * 코어가 사이트의 메뉴 선언(`defineSite({ menu })` 또는 라우트의 `menu`)으로 만들고 모든 사이트에 있다. 관리자가 따로 관리할 것이 없다.
 *
 * - 주 메뉴의 계층을 그대로 중첩 목록으로 그린다. 메뉴와 같은 함수(`useSiteMenu`)를 써서 지금 언어로 없는 페이지는 메뉴처럼 빠진다.
 * - 그 밖의 페이지: 첫 화면, 푸터의 링크(`defineSite({ footer: { links } })`와 모듈의 `footerLinks`), 개인정보 처리방침.
 *   배치의 자리(`parts.footerLinks`)에 둔 부품은 데이터가 아니라서 여기에 들어가지 않는다.
 * - 고정 페이지(`render: 'prerender'`)라 첫 HTML에 목록이 다 들어 있다. 배치(건너뛰기 링크, 랜드마크)는 다른 페이지와 같다.
 * - 푸터의 링크 줄에서 모든 페이지가 이 페이지로 잇는다(`DefaultLayout`).
 */
export function SiteMapPage() {
  const t = useSiteUiT();
  const { footer } = useSite();
  const items = useSiteMenu();
  const to = useLocalePath();
  const locale = useLocale();
  const menuHeading = useId();
  const moreHeading = useId();
  const more: SiteMenuItem[] = [
    { id: 'home', label: t('kasl.shell.home.title'), href: to('/'), current: false },
    ...footer.links.map((link) => ({
      id: link.id ?? link.path,
      label: localize(link.label, locale),
      href: to(link.path),
      current: false,
    })),
    {
      id: 'privacy',
      label: t('kasl.shell.footer.privacy'),
      href: to(PRIVACY_POLICY_PATH),
      current: false,
    },
    {
      // 홈페이지의 요구 창구: 모든 사이트에 코어가 둔다
      id: 'privacy-request',
      label: t('kasl.shell.siteMap.privacyRequest'),
      href: to(PRIVACY_REQUEST_PATH),
      current: false,
    },
  ];

  return (
    <>
      <PageTitle lead={t('kasl.shell.siteMap.lead')}>{t('kasl.shell.siteMap.title')}</PageTitle>
      <div className="flex flex-col gap-10">
        {items.length > 0 && (
          <section aria-labelledby={menuHeading} className="flex flex-col gap-4">
            <h2 id={menuHeading} className="text-xl font-bold">
              {t('kasl.shell.nav.label')}
            </h2>
            <MenuList items={items} />
          </section>
        )}
        <section aria-labelledby={moreHeading} className="flex flex-col gap-4">
          <h2 id={moreHeading} className="text-xl font-bold">
            {t('kasl.shell.siteMap.more')}
          </h2>
          <MenuList items={more} />
        </section>
      </div>
    </>
  );
}
