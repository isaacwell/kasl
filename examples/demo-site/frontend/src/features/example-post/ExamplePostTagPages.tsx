import { apiQuery } from '@isaacwell/kasl/api';
import { announce, useT } from '@isaacwell/kasl/headless';
import { pageNumberOf, useApiUrl, useLocalePath, usePagedTitle } from '@isaacwell/kasl/site';
import {
  DateText,
  LoadFailed,
  Loading,
  NotFoundPage,
  PageNav,
  PageTitle,
  isNotFound,
  linkClass,
  standaloneLinkClass,
  tagLinkClass,
} from '@isaacwell/kasl/site-ui';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { useEffect } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  EXAMPLE_POSTS_PATH,
  EXAMPLE_POST_TAGS_PATH,
  EXAMPLE_POST_TAGS_URL,
  examplePostTagPath,
  examplePostTagUrl,
} from './api.ts';
import { ExamplePostEvent } from './ExamplePostEvent.tsx';
import type { ExamplePostTagCount, ExamplePostTagPage as TagPageData } from './types.ts';

/**
 * 견본 게시물의 태그 목록 (`/example-posts/tags`, 데이터 페이지). 그 언어의 공개 글에 붙은 태그만 나온다(서버가 거른다).
 * 태그마다 글 수를 링크 글자에 넣어 함께 읽히게 한다.
 */
export function ExamplePostTagsPage() {
  const t = useT(i18n);
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const tags = useQuery(apiQuery<ExamplePostTagCount[]>(apiUrl(EXAMPLE_POST_TAGS_URL)));

  if (tags.isPending) return <Loading />;
  if (tags.isError) return <LoadFailed onRetry={() => void tags.refetch()} />;
  return (
    <>
      <PageTitle>{t('site.example-post.tags.title')}</PageTitle>
      <p className="mb-4">{t('site.example-post.tags.lead')}</p>
      {tags.data.length === 0 ? (
        <p>{t('site.example-post.tags.empty')}</p>
      ) : (
        <ul className="flex flex-wrap gap-2" data-kasl-tags="">
          {tags.data.map((tag) => (
            <li key={tag.name}>
              <Link to={to(examplePostTagPath(tag.name))} className={tagLinkClass}>
                {t('site.example-post.tags.count', { tag: tag.name, count: tag.count })}
              </Link>
            </li>
          ))}
        </ul>
      )}
      <p className="mt-8">
        <Link to={to(EXAMPLE_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.example-post.public.backToList')}
        </Link>
      </p>
    </>
  );
}

/**
 * 태그별 목록 (`/example-posts/tags/:tag`, 데이터 페이지). 공개 글에 붙은 적이 없는 태그는 404다.
 * 쪽 번호(`?page=`)는 주소에 두고, 2쪽부터 제목에 쪽 번호가 붙는다(자리 값이 있는 목록이라 `usePagedTitle`).
 */
export function ExamplePostTagPage() {
  const t = useT(i18n);
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const { tag = '' } = useParams();
  const [searchParams] = useSearchParams();
  const page = pageNumberOf(searchParams);
  // 자리 값이 있는 목록이라 2쪽부터 제목에 쪽 번호를 붙인다(서버의 PageMeta.withPaging과 같다)
  usePagedTitle();
  const found = useQuery({
    ...apiQuery<TagPageData>(apiUrl(examplePostTagUrl(tag, page))),
    placeholderData: keepPreviousData,
  });

  const total = found.data?.posts.totalItems;
  const shownPage = found.data?.posts.page;
  const name = found.data?.tag;
  const settled = !found.isPlaceholderData;
  // 마지막 페이지를 넘은 주소(`?page=99`)
  const beyond = total !== undefined && total > 0 && found.data?.posts.items.length === 0;
  useEffect(() => {
    if (total === undefined || shownPage === undefined || name === undefined || !settled) return;
    if (beyond) {
      announce(t('site.example-post.public.noSuchPage'));
      return;
    }
    announce(t('site.example-post.tag.summary', { tag: name, count: total, page: shownPage }));
  }, [beyond, name, settled, shownPage, t, total]);

  if (found.isPending) return <Loading />;
  if (found.isError) {
    return isNotFound(found.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void found.refetch()} />
    );
  }
  const { posts } = found.data;
  const hrefOf = (target: number) =>
    `${to(examplePostTagPath(tag))}${target > 1 ? `?page=${String(target)}` : ''}`;
  return (
    <>
      <PageTitle>{t('site.example-post.tag.title', { tag: found.data.tag })}</PageTitle>
      <p className="text-text-muted mb-4">
        {t('site.example-post.tag.total', { tag: found.data.tag, count: posts.totalItems })}
      </p>
      {beyond && (
        <p>
          {t('site.example-post.public.noSuchPage')}{' '}
          <Link to={hrefOf(1)} className={linkClass}>
            {t('site.example-post.public.firstPage')}
          </Link>
        </p>
      )}
      <ul className="border-line divide-line divide-y border-y">
        {posts.items.map((post) => (
          <li key={post.id} className="flex flex-wrap items-baseline justify-between gap-x-4 py-3">
            <Link
              to={to(`${EXAMPLE_POSTS_PATH}/${String(post.id)}`)}
              className="text-lg underline-offset-4 hover:underline"
            >
              {post.title}
            </Link>
            {post.publishedAt !== null && (
              <span className="text-text-muted">
                {t('site.example-post.public.publishedAt')} <DateText value={post.publishedAt} />
              </span>
            )}
            <ExamplePostEvent post={post} className="basis-full" />
          </li>
        ))}
      </ul>
      <PageNav page={page} pageCount={posts.totalPages} hrefOf={hrefOf} />
      <p className="mt-8 flex flex-wrap gap-x-6 gap-y-2">
        <Link to={to(EXAMPLE_POST_TAGS_PATH)} className={standaloneLinkClass}>
          {t('site.example-post.tags.all')}
        </Link>
        <Link to={to(EXAMPLE_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.example-post.public.backToList')}
        </Link>
      </p>
    </>
  );
}
