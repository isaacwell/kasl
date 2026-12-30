import { type PageResponse, apiQuery } from '@isaacwell/kasl/api';
import { announce, useCharacterCount, useField, useT } from '@isaacwell/kasl/headless';
import {
  pageNumberOf,
  useApiUrl,
  useLocalePath,
  useSearchDraft,
  useSearchTitle,
} from '@isaacwell/kasl/site';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { type SyntheticEvent, useEffect, useId } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  DateText,
  LoadFailed,
  Loading,
  PageNav,
  PageTitle,
  fieldErrorClass,
  primaryButtonClass,
  inputClass,
  linkClass,
  standaloneLinkClass,
} from '@isaacwell/kasl/site-ui';
import { FieldErrorIcon } from '@isaacwell/kasl/ui';
import { EXAMPLE_POSTS_PATH, EXAMPLE_POST_TAGS_PATH, examplePostListUrl } from './api.ts';
import { ExamplePostEvent } from './ExamplePostEvent.tsx';
import type { ExamplePostSummary } from './types.ts';

/** 검색어의 글자 수 한도. 서버(`SearchPattern.MAX_LENGTH`)는 넘는 부분을 잘라 내고 찾는다 */
const SEARCH_MAX = 100;

/**
 * 견본 게시물 목록 (`/example-posts`, 데이터 페이지). 쪽 번호(`?page=`)와 검색어(`?q=`)는 주소에 둔다:
 * 주소로 그 쪽을 바로 열 수 있고, 2쪽부터는 탭 제목에 쪽 번호가 붙는다(코어가 붙인다, KWCAG 6.4.2).
 *
 * 검색어가 바뀌는 것은 같은 페이지 안의 변화다: 초점을 옮기지 않고 결과를 `aria-live`로 알린다. 쪽을 넘기면 `PageNav`가 목록의
 * 처음(`listId`)으로 스크롤과 초점을 옮긴다.
 */
export function ExamplePostListPage() {
  const t = useT(i18n);
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();
  const listId = useId();
  const page = pageNumberOf(searchParams);
  const q = searchParams.get('q') ?? '';
  // 검색 결과의 문서 제목("'검색어' 검색 결과 - 목록"). 서버의 첫 HTML은 `PageMeta.withSearch`가 같은 제목을 넣는다
  useSearchTitle(q);
  // 입력 중인 검색어. 다른 주소로 옮기면(뒤로 가기 등) 그 주소의 검색어로 맞춘다
  const [typed, setTyped] = useSearchDraft(q);
  // 브라우저 maxLength로 자르지 않는다: 붙여 넣은 검색어의 뒤가 말없이 사라진다
  const over = typed.length - SEARCH_MAX;
  const tooLong =
    over > 0 ? t('site.example-post.public.searchTooLong', { max: SEARCH_MAX, over }) : undefined;
  const searchField = useField({ error: tooLong });
  // 넘친 동안 검색을 막고 검색란으로 초점을 옮긴다. 넘은 것을 화면 낭독기에도 알린다
  const count = useCharacterCount({
    value: typed,
    max: SEARCH_MAX,
    controlId: searchField.controlProps.id,
  });

  const list = useQuery({
    ...apiQuery<PageResponse<ExamplePostSummary>>(apiUrl(examplePostListUrl(page, q))),
    // 쪽을 넘기는 동안 앞 쪽의 목록을 그대로 두어 화면이 깜빡이거나 밀리지 않게 한다
    placeholderData: keepPreviousData,
  });

  const total = list.data?.totalItems;
  const shownPage = list.data?.page;
  const settled = !list.isPlaceholderData;
  // 글은 있는데 마지막 페이지를 넘은 주소다: "아직 글이 없습니다"는 사실이 아니다
  const beyond = total !== undefined && total > 0 && list.data?.items.length === 0;
  useEffect(() => {
    if (total === undefined || shownPage === undefined || !settled) return;
    if (beyond) {
      announce(t('site.example-post.public.noSuchPage'));
      return;
    }
    // 같은 페이지 안의 변화(쪽 이동, 검색)를 화면 낭독기에 알린다
    announce(
      q.trim() === ''
        ? t('site.example-post.public.summary', { count: total, page: shownPage })
        : t('site.example-post.public.searchSummary', {
            q: q.trim(),
            count: total,
            page: shownPage,
          }),
    );
  }, [beyond, q, settled, shownPage, t, total]);

  const hrefOf = (target: number, query: string = q) => {
    const params = new URLSearchParams();
    if (target > 1) params.set('page', String(target));
    if (query.trim() !== '') params.set('q', query);
    const search = params.toString();
    return `${to(EXAMPLE_POSTS_PATH)}${search === '' ? '' : `?${search}`}`;
  };

  const onSearch = (event: SyntheticEvent) => {
    event.preventDefault();
    // 검색하면 1쪽부터 다시 본다
    void navigate(hrefOf(1, typed.trim()));
  };

  if (list.isPending) return <Loading />;
  if (list.isError) return <LoadFailed onRetry={() => void list.refetch()} />;
  const { items, totalItems, totalPages } = list.data;

  return (
    <>
      <PageTitle>{t('site.example-post.title')}</PageTitle>
      <form
        role="search"
        aria-label={t('site.example-post.public.search')}
        className="search-row-cols mb-8 grid gap-x-2 gap-y-1"
        onSubmit={onSearch}
      >
        {/* 레이블, 칸, 오류는 첫 열의 세 줄이고 [검색]은 칸과 같은 줄이다. 오류가 보여도 버튼이 어긋나지 않는다 */}
        <div className="contents *:col-start-1">
          <label {...searchField.labelProps}>{t('site.example-post.public.searchLabel')}</label>
          <input
            {...searchField.controlProps}
            ref={count?.ref}
            type="search"
            name="q"
            value={typed}
            className={inputClass}
            onChange={(event) => {
              setTyped(event.target.value);
            }}
          />
          {tooLong !== undefined && (
            <p {...searchField.errorProps} className={fieldErrorClass}>
              <FieldErrorIcon />
              {tooLong}
            </p>
          )}
        </div>
        <button type="submit" className={`${primaryButtonClass} col-start-2 row-start-2`}>
          {t('site.example-post.public.searchSubmit')}
        </button>
      </form>
      <p id={listId} className="text-text-muted mb-4">
        {q.trim() === ''
          ? t('site.example-post.public.total', { count: totalItems })
          : t('site.example-post.public.searchTotal', { q: q.trim(), count: totalItems })}
      </p>
      {beyond ? (
        <p>
          {t('site.example-post.public.noSuchPage')}{' '}
          <Link to={hrefOf(1)} className={linkClass}>
            {t('site.example-post.public.firstPage')}
          </Link>
        </p>
      ) : items.length === 0 ? (
        <p>
          {q.trim() === ''
            ? t('site.example-post.public.empty')
            : t('site.example-post.public.emptySearch')}
        </p>
      ) : (
        <ul className="border-line divide-line rounded-card bg-surface shadow-card divide-y border">
          {items.map((post) => (
            <li
              key={post.id}
              className="hover:bg-surface-raised flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1 px-5 py-4 transition-colors"
            >
              <Link
                to={to(`${EXAMPLE_POSTS_PATH}/${post.id}`)}
                className="hover:text-link text-lg font-medium underline-offset-4 hover:underline"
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
      )}
      <PageNav
        page={page}
        pageCount={totalPages}
        hrefOf={(target) => hrefOf(target)}
        listId={listId}
      />
      <p className="mt-8">
        <Link to={to(EXAMPLE_POST_TAGS_PATH)} className={standaloneLinkClass}>
          {t('site.example-post.tags.all')}
        </Link>
      </p>
    </>
  );
}
