import { useT } from '@isaacwell/kasl/headless';
import { useLocalePath } from '@isaacwell/kasl/site';
import { useId } from 'react';
import { Link } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  PageTitle,
  PopupZoneSlot,
  standaloneLinkClass,
  popupSlotSize,
} from '@isaacwell/kasl/site-ui';

/** 첫 화면에서 안내하는 곳. 순서는 주 메뉴와 같다 */
const SECTIONS = [
  { path: '/about', title: 'site.nav.about', body: 'site.home.section.about' },
  {
    path: '/example-posts',
    title: 'site.nav.examplePosts',
    body: 'site.home.section.examplePosts',
  },
  {
    path: '/example-ordered',
    title: 'site.nav.exampleOrdered',
    body: 'site.home.section.exampleOrdered',
  },
  { path: '/example-page', title: 'site.nav.examplePage', body: 'site.home.section.examplePage' },
  { path: '/contact', title: 'site.nav.contact', body: 'site.home.section.contact' },
] as const;

/**
 * 첫 화면 (`/`, 섞인 페이지: 고정 내용 + 팝업존).
 * 고정 내용은 빌드할 때 HTML로 만들고(`render: 'prerender'`), 팝업존의 공지는 DB에서 온다.
 * 공지 팝업은 쓰지 않는다: 공지는 처음부터 화면 배치 안에 있는 팝업존에 보인다.
 */
export function HomePage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const sectionsId = useId();
  return (
    <>
      <PageTitle lead={t('site.home.lead')}>{t('site.home.title')}</PageTitle>
      <PopupZoneSlot
        placement="CONTENT"
        fallback={
          <div
            className={`border-line bg-selected rounded-card flex flex-col justify-center gap-3 border p-8 md:p-12 ${popupSlotSize}`}
          >
            <p className="text-2xl font-extrabold tracking-tight md:text-3xl">
              {t('site.home.welcome.title')}
            </p>
            <p className="text-text-muted max-w-prose text-lg">{t('site.home.welcome.body')}</p>
          </div>
        }
      />
      <section aria-labelledby={sectionsId} className="mt-14">
        <h2 id={sectionsId} className="mb-5 text-2xl font-extrabold tracking-tight">
          {t('site.home.sections')}
        </h2>
        <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {SECTIONS.map((section) => (
            <li
              key={section.path}
              className="border-line bg-surface rounded-card shadow-card hover:border-line-strong hover:shadow-raised flex flex-col gap-2 border p-5 transition-shadow"
            >
              <h3 className="text-lg font-bold">
                <Link to={to(section.path)} className={standaloneLinkClass}>
                  {t(section.title)}
                </Link>
              </h3>
              <p className="text-text-muted">{t(section.body)}</p>
            </li>
          ))}
        </ul>
      </section>
    </>
  );
}
