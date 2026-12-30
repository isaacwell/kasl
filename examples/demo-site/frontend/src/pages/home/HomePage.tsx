import { type PageResponse, apiQuery } from '@isaacwell/kasl/api';
import {
  type BoardPostSummary,
  boardPath,
  boardPostPath,
  boardPostsUrl,
} from '@isaacwell/kasl/board';
import { useT } from '@isaacwell/kasl/headless';
import { DataSection, useApiUrl, useLocalePath } from '@isaacwell/kasl/site';
import { useQuery } from '@tanstack/react-query';
import { useId } from 'react';
import { Link } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  DateText,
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

/** 최근 글을 보일 게시판과 글의 수. 백엔드의 `HomePublicPages`가 같은 값으로 초기 데이터를 싣는다 */
const NOTICE_BOARD = 'notice';
const NOTICE_COUNT = 5;

/**
 * 첫 화면 (`/`, 섞인 페이지: 고정 내용 + 팝업존 + 게시판의 최근 글).
 * 고정 내용은 빌드할 때 HTML로 만들고(`render: 'prerender'`), 팝업존의 공지와 최근 글은 DB에서 온다.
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
      <RecentNotices />
    </>
  );
}

/**
 * 게시판의 최근 글. 서버가 첫 HTML에 초기 데이터로 실으므로 화면이 API를 다시 부르지 않는다. 미리 만든 HTML에는 글이 없어
 * `DataSection`이 그 자리(글 다섯 줄의 높이)를 잡아 둔다: 글이 나와도 푸터가 밀리지 않는다.
 */
function RecentNotices() {
  const t = useT(i18n);
  const to = useLocalePath();
  const titleId = useId();
  return (
    <section aria-labelledby={titleId} className="mt-14">
      <h2 id={titleId} className="mb-5 text-2xl font-extrabold tracking-tight">
        {t('site.home.notices')}
      </h2>
      <div className="min-h-60">
        <DataSection placeholder={null}>{() => <NoticeList />}</DataSection>
      </div>
      <Link to={to(boardPath(NOTICE_BOARD))} className={standaloneLinkClass}>
        {t('site.home.notices.all')}
      </Link>
    </section>
  );
}

function NoticeList() {
  const t = useT(i18n);
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  // 목록의 주소에 글의 수만 더한다. 쿼리의 순서는 서버가 실은 주소와 달라도 같은 데이터로 본다
  const url = `${boardPostsUrl(NOTICE_BOARD, 1, null, '')}&size=${String(NOTICE_COUNT)}`;
  const { data, isError } = useQuery(apiQuery<PageResponse<BoardPostSummary>>(apiUrl(url)));
  if (isError) return <p className="text-text-muted">{t('site.home.notices.failed')}</p>;
  if (data === undefined) return null;
  if (data.items.length === 0) return <p>{t('site.home.notices.empty')}</p>;
  return (
    <ul>
      {data.items.map((post) => (
        <li
          key={post.id}
          className="border-line flex flex-wrap items-baseline justify-between gap-x-4 border-b py-2"
        >
          <Link to={to(boardPostPath(post.boardSlug, post.id))} className={standaloneLinkClass}>
            {post.title}
          </Link>
          {post.publishedAt !== null && (
            <span className="text-text-muted">
              <DateText value={post.publishedAt} />
            </span>
          )}
        </li>
      ))}
    </ul>
  );
}
