import { PAGINATION_ARROWS } from '../ui/pagination.tsx';
import { keepPreviousData, useQuery } from '@tanstack/react-query';
import { type ComponentType, type SyntheticEvent, useEffect, useId } from 'react';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router';
import { isApiError } from '../api/errors.ts';
import { apiQuery, isLoadFailed } from '../api/query.ts';
import type { PageResponse } from '../api/types.ts';
import { announce } from '../headless/a11y/live-region.tsx';
import { useField } from '../headless/form.ts';
import { BodyHtml } from '../site/BodyHtml.tsx';
import { useSearchDraft } from '../site/search-draft.ts';
import { ContentEnd } from '../site/context.tsx';
import { Pagination } from '../headless/Pagination.tsx';
import { formatBytes, formatDate, isoDate } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import { useBoardT } from './messages/index.ts';
import {
  PageHeading,
  pageNumberOf,
  useApiUrl,
  useLocalePath,
  usePagedTitle,
  useSearchTitle,
} from '../routing/RouterShell.tsx';
import { type PublicRoute, dataTitle } from '../routing/routes.ts';
import {
  BOARD_PATH,
  BOARD_POST_PATH,
  boardPath,
  boardPostPath,
  boardPostUrl,
  boardPostsUrl,
  boardUrl,
  categoryOf,
} from './api.ts';
import type { BoardPostDetail, BoardPostSummary, BoardView } from './types.ts';

/*
 * 기본 게시판의 공개 화면 (`kasl-board`): 목록(`/boards/:slug`)과 상세(`/boards/:slug/:id`).
 *
 * 주소·첫 HTML·공개 API는 선택 모듈의 백엔드(`BoardPublicPages`, `BoardPublicController`)가 내놓는다.
 * 사이트는 `createBoardRoutes()`가 돌려준 라우트를 공개 라우트 목록에 더하고 모양(불러오는 중·실패·404 화면, 클래스 이름)만 넘긴다.
 * 더하지 않으면 그 주소는 404다(`routeRequired`가 거짓인 제공자).
 */

export interface BoardClassNames {
  header?: string;
  title?: string;
  /** 게시판 설명, 글의 게시일·분류 줄 */
  lead?: string;
  /** 분류 고르기(`nav`) */
  categories?: string;
  categoryList?: string;
  /** 분류 링크. 지금 고른 분류는 `aria-current="true"`다 */
  categoryLink?: string;
  search?: string;
  searchField?: string;
  searchLabel?: string;
  searchInput?: string;
  searchButton?: string;
  /** 검색어가 한도를 넘었을 때 검색란 아래에 보이는 오류 */
  error?: string;
  /** "모두 N건" */
  total?: string;
  empty?: string;
  list?: string;
  item?: string;
  /** 글 제목 링크 */
  itemLink?: string;
  /** 고정 글 표시와 분류 이름 */
  badge?: string;
  /** 상세의 AI 도움 표시("AI 번역" 등) */
  aiAssist?: string;
  date?: string;
  pagination?: {
    nav?: string;
    list?: string;
    item?: string;
    link?: string;
    gap?: string;
  };
  /** 본문(`[data-kasl-body]`) */
  body?: string;
  attachments?: string;
  attachmentsTitle?: string;
  attachmentList?: string;
  link?: string;
  /** 본문 아래의 목록으로 돌아가는 줄 */
  back?: string;
}

export interface BoardOptions {
  /** 불러오는 동안 그릴 사이트의 화면 */
  loading: ComponentType;
  /** 불러오지 못했을 때 그릴 사이트의 화면 */
  failed: ComponentType<{ onRetry: () => void }>;
  /** 없는 게시판·없는 글·공개가 아닌 글일 때 그릴 사이트의 404 화면 */
  notFound: ComponentType;
  classNames?: BoardClassNames;
}

/** 검색어의 글자 수 한도. 서버는 넘는 부분을 잘라 내고 찾는다 (백엔드 `SearchPattern.MAX_LENGTH`) */
const SEARCH_MAX = 100;

const noRef = () => undefined;

const isNotFound = (error: unknown) => isApiError(error, 'not-found');

/**
 * 글자의 언어가 둘레의 언어와 다르면 그 언어(`lang`에 넣는다). 다른 언어의 이름이 없어 기본 언어의 이름으로 대체한 게시판·분류
 * 이름에 붙인다 (WCAG 3.1.2)
 */
function langOf(value: string, around: string): string | undefined {
  return value === around ? undefined : value;
}

/** 결과는 있는데 이 페이지에는 없는지(마지막 페이지를 넘은 주소) */
function isBeyondLastPage(list: PageResponse<unknown>): boolean {
  return list.items.length === 0 && list.totalItems > 0;
}

/**
 * 게시판의 글 목록 (`/boards/:slug`). 쪽 번호(`?page=`), 분류(`?category=`), 검색어(`?q=`)는 주소에 둔다.
 * 분류를 고르거나 쪽을 넘기는 것은 같은 페이지 안의 변화다: 초점을 옮기지 않고 결과를 `aria-live`로 알린다.
 * 고정 글은 목록 맨 위에 오고 "공지"라고 글자로 적는다.
 */
function BoardListPage({
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames = {},
}: BoardOptions) {
  const t = useBoardT();
  const locale = useLocale();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const navigate = useNavigate();
  const { slug = '' } = useParams();
  const [searchParams] = useSearchParams();
  const page = pageNumberOf(searchParams);
  const category = categoryOf(searchParams.get('category'));
  const q = searchParams.get('q') ?? '';
  // 검색 결과의 문서 제목: "'검색어' 검색 결과 - 게시판" (서버의 `PageMeta.withSearch`와 같다)
  useSearchTitle(q);
  // 자리 값(slug)이 있는 주소의 목록: 2쪽부터 "게시판 2쪽" (서버의 `PageMeta.withPaging`과 같다)
  usePagedTitle();
  const [typed, setTyped] = useSearchDraft(q);
  const searchField = useField({});
  const searchCount = usePublicCount({
    value: typed,
    max: SEARCH_MAX,
    controlProps: searchField.controlProps,
    inputRef: noRef,
    errorClassName: classNames.error,
  });
  const board = useQuery(apiQuery<BoardView>(apiUrl(boardUrl(slug))));
  const posts = useQuery({
    ...apiQuery<PageResponse<BoardPostSummary>>(apiUrl(boardPostsUrl(slug, page, category, q))),
    placeholderData: keepPreviousData,
  });

  const total = posts.data?.totalItems;
  const shownPage = posts.data?.page;
  const settled = !posts.isPlaceholderData;
  // 글은 있는데 마지막 페이지를 넘은 주소다: "아직 글이 없습니다"는 사실이 아니다
  const beyond = posts.data !== undefined && isBeyondLastPage(posts.data);
  useEffect(() => {
    if (total === undefined || shownPage === undefined || !settled) return;
    if (beyond) {
      announce(t('kasl.board.public.noSuchPage'));
      return;
    }
    announce(
      q.trim() === ''
        ? t('kasl.board.public.summary', { count: total, page: shownPage })
        : t('kasl.board.public.searchSummary', { q: q.trim(), count: total, page: shownPage }),
    );
  }, [beyond, q, settled, shownPage, t, total]);

  if (board.isPending || posts.isPending) return <Loading />;
  if (board.isError || posts.isError) {
    return isNotFound(board.error) || isNotFound(posts.error) ? (
      <NotFound />
    ) : (
      <Failed
        onRetry={() => {
          void board.refetch();
          void posts.refetch();
        }}
      />
    );
  }

  const hrefOf = (target: number, chosen: number | null = category, query: string = q) => {
    const params = new URLSearchParams();
    if (target > 1) params.set('page', String(target));
    if (chosen !== null) params.set('category', String(chosen));
    if (query.trim() !== '') params.set('q', query);
    const search = params.toString();
    return `${to(boardPath(slug))}${search === '' ? '' : `?${search}`}`;
  };
  const onSearch = (event: SyntheticEvent) => {
    event.preventDefault();
    // 검색하면 1쪽부터 다시 본다. 고른 분류는 지킨다
    void navigate(hrefOf(1, category, typed.trim()));
  };
  const { name, nameLocale, description, descriptionLocale, categories } = board.data;
  const { items, totalItems, totalPages } = posts.data;
  const categoryLinks: { id: number | null; label: string; lang?: string | undefined }[] = [
    { id: null, label: t('kasl.board.public.allCategories') },
    ...categories.map((item) => ({
      id: item.id,
      label: item.name,
      lang: langOf(item.locale, locale),
    })),
  ];

  return (
    <>
      <header className={classNames.header}>
        <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
          <span lang={langOf(nameLocale, locale)}>{name}</span>
        </PageHeading>
        {description !== '' && (
          <p className={classNames.lead} lang={langOf(descriptionLocale, locale)}>
            {description}
          </p>
        )}
      </header>
      {categories.length > 0 && (
        <nav aria-label={t('kasl.board.public.categories')} className={classNames.categories}>
          <ul className={classNames.categoryList}>
            {categoryLinks.map((item) => (
              <li key={item.id ?? 'all'}>
                <Link
                  to={hrefOf(1, item.id, q)}
                  aria-current={item.id === category ? 'true' : undefined}
                  className={classNames.categoryLink}
                  lang={item.lang}
                >
                  {item.label}
                </Link>
              </li>
            ))}
          </ul>
        </nav>
      )}
      <form
        role="search"
        aria-label={t('kasl.board.public.search', { board: name })}
        className={classNames.search}
        onSubmit={onSearch}
      >
        <div className={classNames.searchField}>
          <label {...searchField.labelProps} className={classNames.searchLabel}>
            {t('kasl.board.public.searchLabel')}
          </label>
          <input
            {...searchCount.inputProps}
            type="search"
            name="q"
            value={typed}
            className={classNames.searchInput}
            onChange={(event) => {
              setTyped(event.target.value);
            }}
          />
          {searchCount.notes}
        </div>
        <button type="submit" className={classNames.searchButton}>
          {t('kasl.board.public.searchSubmit')}
        </button>
      </form>
      <p className={classNames.total}>
        {q.trim() === ''
          ? t('kasl.board.public.total', { count: totalItems })
          : t('kasl.board.public.searchTotal', { q: q.trim(), count: totalItems })}
      </p>
      {beyond ? (
        <p className={classNames.empty}>
          {t('kasl.board.public.noSuchPage')}{' '}
          <Link to={hrefOf(1)} className={classNames.link}>
            {t('kasl.board.public.firstPage')}
          </Link>
        </p>
      ) : items.length === 0 ? (
        <p className={classNames.empty}>
          {q.trim() === '' ? t('kasl.board.public.empty') : t('kasl.board.public.emptySearch')}
        </p>
      ) : (
        <ul className={classNames.list}>
          {items.map((post) => (
            <li key={post.id} className={classNames.item}>
              <span>
                {post.pinned && (
                  <span className={classNames.badge}>{t('kasl.board.public.pinned')} </span>
                )}
                {post.category !== null && (
                  <span className={classNames.badge} lang={langOf(post.category.locale, locale)}>
                    {post.category.name}{' '}
                  </span>
                )}
                <Link to={to(boardPostPath(slug, post.id))} className={classNames.itemLink}>
                  {post.title}
                </Link>
              </span>
              {post.publishedAt !== null && (
                <time dateTime={isoDate(post.publishedAt)} className={classNames.date}>
                  <DateLabel value={post.publishedAt} />
                </time>
              )}
            </li>
          ))}
        </ul>
      )}
      <Pagination
        page={page}
        pageCount={totalPages}
        getHref={(target) => hrefOf(target)}
        renderLink={(props) => (
          <Link
            to={props.href}
            aria-label={props['aria-label']}
            aria-current={props['aria-current']}
            className={props.className}
          >
            {props.children}
          </Link>
        )}
        {...PAGINATION_ARROWS}
        {...(classNames.pagination === undefined ? {} : { classNames: classNames.pagination })}
      />
    </>
  );
}

/** 문구 안에서 게시판 이름 자리를 가르는 표시(사람이 쓰는 글에 나오지 않는 글자) */
const NAME_SLOT = '\u0000';

/**
 * "〈게시판〉 목록으로". 이름이 기본 언어로 대체되었으면 이름 부분에만 그 언어를 붙인다(문구는 화면의 언어다, WCAG 3.1.2)
 */
function BackToListLabel({ board }: { board: BoardPostDetail['board'] }) {
  const t = useBoardT();
  const locale = useLocale();
  const lang = langOf(board.nameLocale, locale);
  if (lang === undefined) return <>{t('kasl.board.public.backToList', { board: board.name })}</>;
  const [before = '', after = ''] = t('kasl.board.public.backToList', { board: NAME_SLOT }).split(
    NAME_SLOT,
  );
  return (
    <>
      {before}
      <span lang={lang}>{board.name}</span>
      {after}
    </>
  );
}

function DateLabel({ value }: { value: string }) {
  const locale = useLocale();
  return <>{formatDate(value, locale)}</>;
}

export interface BoardPostArticleProps {
  post: BoardPostDetail;
  classNames?: BoardClassNames;
}

/**
 * 게시글의 상세 내용: 제목, 게시일·분류, 본문, 첨부 파일. 공개 상세 화면과 관리자 미리보기가 같은 부품을 쓴다.
 * 데이터를 스스로 부르지 않고 값으로 받는다.
 */
export function BoardPostArticle({ post, classNames = {} }: BoardPostArticleProps) {
  const t = useBoardT();
  const locale = useLocale();
  const attachmentsId = useId();
  return (
    // 글의 언어가 화면의 언어와 다르면 알린다 (WCAG 3.1.2)
    <article lang={post.locale === locale ? undefined : post.locale} data-kasl-board-post="">
      <header className={classNames.header}>
        <PageHeading {...(classNames.title === undefined ? {} : { className: classNames.title })}>
          {post.title}
        </PageHeading>
        <p className={classNames.lead}>
          {post.pinned && (
            <span className={classNames.badge}>{t('kasl.board.public.pinned')} </span>
          )}
          {/* 글 안의 언어는 글의 언어다. 분류 이름이 기본 언어로 대체되었으면 그 언어를 붙인다 */}
          {post.category !== null && (
            <span className={classNames.badge} lang={langOf(post.category.locale, post.locale)}>
              {post.category.name}{' '}
            </span>
          )}
          {post.publishedAt === null ? (
            t('kasl.board.public.unpublished')
          ) : (
            <time dateTime={isoDate(post.publishedAt)}>{formatDate(post.publishedAt, locale)}</time>
          )}
        </p>
        {/* AI 번역 글은 늘, 작성 보조 글은 사이트가 켰을 때만 서버가 값을 싣는다 */}
        {(post.aiAssist === 'TRANSLATION' || post.aiAssist === 'WRITING') && (
          <p className={classNames.aiAssist} lang={locale} data-kasl-ai-assist={post.aiAssist}>
            {t(`kasl.aiAssist.public.${post.aiAssist}`)}
          </p>
        )}
      </header>
      <BodyHtml
        html={post.renderedHtml}
        {...(classNames.body === undefined ? {} : { className: classNames.body })}
      />
      {post.attachments.length > 0 && (
        <section aria-labelledby={attachmentsId} className={classNames.attachments}>
          <h2 id={attachmentsId} className={classNames.attachmentsTitle}>
            {t('kasl.board.public.attachments')}
          </h2>
          <ul className={classNames.attachmentList}>
            {post.attachments.map((file) => (
              <li key={file.url}>
                <a href={file.url} download={file.name} className={classNames.link}>
                  {file.name}
                </a>
                {` (${formatBytes(file.sizeBytes, locale)})`}
              </li>
            ))}
          </ul>
        </section>
      )}
    </article>
  );
}

/** 게시글 상세 (`/boards/:slug/:id`). 다른 게시판의 주소로는 닿지 않는다(같은 글이 여러 주소로 보이지 않게) */
function BoardPostPage({
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames = {},
}: BoardOptions) {
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const { slug = '', id } = useParams();
  const valid = id !== undefined && /^[0-9]{1,18}$/.test(id);
  const post = useQuery({
    ...apiQuery<BoardPostDetail>(apiUrl(boardPostUrl(valid ? Number(id) : id))),
    enabled: valid,
  });

  if (!valid) return <NotFound />;
  if (post.isPending) return <Loading />;
  // 다시 받기에 실패해도 글 뒤에서 쓰던 댓글을 지우지 않는다
  if (isLoadFailed(post)) {
    return isNotFound(post.error) ? <NotFound /> : <Failed onRetry={() => void post.refetch()} />;
  }
  if (post.data.board.slug !== slug) return <NotFound />;
  return (
    <>
      <BoardPostArticle post={post.data} classNames={classNames} />
      {/* 선택 모듈이 글 뒤에 더하는 자리(댓글 등). 댓글 모듈이 없거나 이 게시판의 댓글을 껐으면 아무것도 없다 */}
      <ContentEnd type="board-post" id={post.data.id} />
      <p className={classNames.back}>
        <Link to={to(boardPath(slug))} className={classNames.link}>
          <BackToListLabel board={post.data.board} />
        </Link>
      </p>
    </>
  );
}

/**
 * 기본 게시판의 공개 라우트 둘(`/boards/:slug`, `/boards/:slug/:id`)을 만든다. 사이트의 공개 라우트 목록에 펼쳐 넣는다.
 * 둘 다 데이터 페이지(`render: 'server'`)이고 제목은 서버의 것과 같다(게시판 이름, 글 제목).
 */
export function createBoardRoutes(options: BoardOptions): PublicRoute[] {
  const List = () => <BoardListPage {...options} />;
  const Post = () => <BoardPostPage {...options} />;
  return [
    {
      path: BOARD_PATH,
      page: List,
      render: 'server',
      title: dataTitle<BoardView>({
        api: (params) => boardUrl(params['slug']),
        from: (board) => board.name,
      }),
    },
    {
      path: BOARD_POST_PATH,
      page: Post,
      render: 'server',
      title: dataTitle<BoardPostDetail>({
        api: (params) => {
          const id = params['id'];
          return boardPostUrl(id !== undefined && /^[0-9]{1,18}$/.test(id) ? Number(id) : id);
        },
        from: (post) => post.title,
      }),
    },
  ];
}
