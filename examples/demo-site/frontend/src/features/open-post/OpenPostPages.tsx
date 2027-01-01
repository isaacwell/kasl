import { apiQuery, isLoadFailed } from '@isaacwell/kasl/api';
import { focusByCode, useT } from '@isaacwell/kasl/headless';
import { useMemberHint } from '@isaacwell/kasl/member';
import { memberClassNames } from '@isaacwell/kasl/member/site';
import { ReportDialog, useLegalBlockText } from '@isaacwell/kasl/moderation';
import { BodyHtml, Image, pageNumberOf, useApiUrl, useLocalePath } from '@isaacwell/kasl/site';
import {
  DateText,
  LoadFailed,
  Loading,
  NotFoundPage,
  PageNav,
  PageTitle,
  isNotFound,
  linkClass,
  primaryButtonClass,
  standaloneLinkClass,
  subtleButtonClass,
} from '@isaacwell/kasl/site-ui';
import { useQuery } from '@tanstack/react-query';
import { useId, useLayoutEffect, useRef, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  MY_OPEN_POSTS_PATH,
  OPEN_POSTS_PATH,
  OPEN_POST_REPORT_TYPE,
  OPEN_POST_WRITE_PATH,
  type OpenPostDetail,
  type OpenPostItem,
  type OpenPostList,
  type OpenPostViewer,
  myOpenPostPath,
  openPostPath,
  openPostViewerUrl,
  publicOpenPostUrl,
  publicOpenPostsUrl,
} from './api.ts';

/** 숨긴 글의 자리에 표시할 문구의 키. 목록에는 근거가 오지 않으므로 이유를 알리지 않는다 */
const placeKey = (post: OpenPostItem | OpenPostDetail) =>
  post.measure === 'REMOVED' ? 'site.open-post.removed' : 'site.open-post.hidden';

/**
 * 회원 이야기 목록 (`/open-posts`). 누구나 열람하며, 처음 들어올 때는 서버가 첫 HTML에 넣은 초기 데이터를 사용한다.
 * 숨긴 글은 목록에서 제외하지 않고 자리를 남겨 숨긴 사실만 알린다(정보통신망법 제44조의2 ②).
 * [이야기 등록]과 [내가 작성한 이야기]는 회원 전용 화면이고, 로그인하지 않았으면 로그인 화면을 거친다.
 */
export function OpenPostListPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const listId = useId();
  const [params] = useSearchParams();
  const page = pageNumberOf(params);
  const posts = useQuery(apiQuery<OpenPostList>(apiUrl(publicOpenPostsUrl(page))));

  if (posts.isPending) return <Loading />;
  if (posts.data === undefined) return <LoadFailed onRetry={() => void posts.refetch()} />;
  const { items, totalItems, totalPages } = posts.data;
  const pagePath = (next: number) =>
    to(next <= 1 ? OPEN_POSTS_PATH : `${OPEN_POSTS_PATH}?page=${next}`);
  return (
    <>
      <PageTitle lead={t('site.open-post.lead')}>{t('site.open-post.title')}</PageTitle>
      <p className="mb-4 flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <Link to={to(MY_OPEN_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.open-post.mine.title')}
        </Link>
        <Link to={to(OPEN_POST_WRITE_PATH)} className={primaryButtonClass}>
          {t('site.open-post.write.title')}
        </Link>
      </p>
      <p id={listId} className="text-text-muted mb-4">
        {t('site.open-post.total', { total: totalItems })}
      </p>
      {items.length === 0 && totalItems > 0 ? (
        // 마지막 페이지를 넘은 주소(`?page=99`)
        <p>
          {t('site.open-post.noSuchPage')}{' '}
          <Link to={pagePath(1)} className={linkClass}>
            {t('site.open-post.firstPage')}
          </Link>
        </p>
      ) : items.length === 0 ? (
        <p>{t('site.open-post.empty')}</p>
      ) : (
        <ul className="border-line divide-line divide-y border-y" data-site-open-posts="">
          {items.map((post) => (
            <li key={post.id} className="flex flex-wrap items-center gap-4 py-4">
              {post.cover !== null && (
                <div className="w-32 shrink-0">
                  {/* 목록에서는 이미지 내용의 펼침을 두지 않는다: 상세의 이미지 뒤에 있다 */}
                  <Image
                    file={post.cover}
                    slot="content"
                    sizes="8rem"
                    longDescription={false}
                    className="rounded-card h-24 w-32 object-cover"
                  />
                </div>
              )}
              <div className="min-w-0 flex-1 basis-60">
                {post.title === null ? (
                  <p className="text-text-muted text-lg" data-site-open-post-measure="">
                    {t(placeKey(post))}
                  </p>
                ) : (
                  <Link
                    to={to(openPostPath(post.id))}
                    className="text-lg underline-offset-4 hover:underline"
                  >
                    {post.title}
                  </Link>
                )}
                <p className="text-text-muted">
                  {/* 숨긴 글에는 작성자가 오지 않는다: 탈퇴한 회원의 글이라고 표시하지 않는다 */}
                  {post.measure === null &&
                    `${post.authorName ?? t('site.open-post.withdrawnAuthor')} · `}
                  <DateText value={post.createdAt} />
                  {post.editedAt !== null && ` · ${t('site.open-post.editedMark')}`}
                </p>
              </div>
            </li>
          ))}
        </ul>
      )}
      {totalPages > 1 && (
        <PageNav page={page} pageCount={totalPages} hrefOf={pagePath} listId={listId} />
      )}
    </>
  );
}

/** 숨긴 글의 자리: 숨긴 사실과, 법적 요청에 따른 것이면 그 근거를 알린다. 신고가 있었는지와 신고의 사유는 알리지 않는다 */
function HiddenPlace({ post }: { post: OpenPostDetail }) {
  const t = useT(i18n);
  const legal = useLegalBlockText(post.measure === 'BLOCKED' ? post.blockBasis : null);
  return (
    <>
      <PageTitle>{t(placeKey(post))}</PageTitle>
      <p data-site-open-post-measure="">
        {legal ??
          t(
            post.measure === 'REMOVED'
              ? 'site.open-post.removed.body'
              : post.measure === 'HIDDEN'
                ? 'site.open-post.hidden.body'
                : 'site.open-post.blocked.body',
          )}
      </p>
    </>
  );
}

/**
 * 회원 이야기 상세 (`/open-posts/:id`). 누구나 열람하고 누구나 신고한다.
 *
 * 공개 응답은 로그인 여부와 관계없이 같으므로, 내 글인지는 로그인한 흔적(`useMemberHint`)이 있을 때만 따로 조회한다. 내 글이면 [내 글에서
 * 관리하기]를, 아니면 [이 글 신고]를 표시한다. 조회하는 동안에는 둘 다 표시하지 않고, 조회하지 못하면(로그인이 끝남) 비회원처럼 신고할 수 있게 한다.
 */
export function OpenPostDetailPage() {
  // 다른 글로 이동하면 신고 대화상자를 닫힌 상태로 시작한다
  const { id } = useParams();
  return <Detail key={id} id={id} />;
}

function Detail({ id }: { id: string | undefined }) {
  const t = useT(i18n);
  const to = useLocalePath();
  const apiUrl = useApiUrl();
  const hinted = useMemberHint();
  const post = useQuery(apiQuery<OpenPostDetail>(apiUrl(publicOpenPostUrl(id))));
  const viewer = useQuery({
    ...apiQuery<OpenPostViewer>(openPostViewerUrl(id)),
    enabled: hinted && post.data?.measure === null,
    retry: false,
    staleTime: 0,
  });
  const [reporting, setReporting] = useState(false);
  // 신고한 글이 바로 숨겨지면 신고 버튼도 사라진다: 대화상자를 닫은 뒤 초점이 갈 곳이 없으면 새 제목으로 옮긴다 (KWCAG 6.1.2)
  const reported = useRef(false);
  const hidden = post.data !== undefined && post.data.measure !== null;
  useLayoutEffect(() => {
    if (!reported.current || !hidden || reporting) return;
    reported.current = false;
    const heading = document.querySelector<HTMLElement>('[data-kasl-heading]');
    if (heading === null || document.activeElement !== document.body) return;
    heading.tabIndex = -1;
    focusByCode(heading);
  }, [hidden, reporting]);

  if (post.isPending) return <Loading />;
  if (isLoadFailed(post)) {
    return isNotFound(post.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void post.refetch()} />
    );
  }
  const data = post.data;
  const signedIn = hinted && viewer.data !== undefined;
  const mine = signedIn && viewer.data.mine;
  const settled = !hinted || !viewer.isLoading;
  return (
    <>
      {data.measure !== null ? (
        <HiddenPlace post={data} />
      ) : (
        <>
          <article data-site-open-post="">
            <PageTitle
              lead={
                <>
                  {data.authorName ?? t('site.open-post.withdrawnAuthor')} ·{' '}
                  <DateText value={data.createdAt} />
                  {data.editedAt !== null && ` · ${t('site.open-post.editedMark')}`}
                </>
              }
            >
              {data.title}
            </PageTitle>
            {data.cover !== null && (
              <div className="mb-6">
                <Image file={data.cover} slot="content" className="rounded-card" />
              </div>
            )}
            <BodyHtml html={data.renderedHtml} />
          </article>
          {settled && (
            <div className="border-line mt-10 border-t pt-6">
              {mine ? (
                <p data-site-open-post-own="">
                  {t('site.open-post.own')}{' '}
                  <Link to={to(myOpenPostPath(data.id))} className={standaloneLinkClass}>
                    {t('site.open-post.own.manage')}
                  </Link>
                </p>
              ) : (
                <button
                  type="button"
                  className={subtleButtonClass}
                  aria-haspopup="dialog"
                  onClick={() => {
                    setReporting(true);
                  }}
                >
                  {t('site.open-post.report.open')}
                </button>
              )}
            </div>
          )}
        </>
      )}
      <p className="mt-8">
        <Link to={to(OPEN_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.open-post.backToList')}
        </Link>
      </p>
      {/* 불법촬영물로 신고해 숨겨진 글을 다시 조회해도 입력하던 정식 신고서가 사라지지 않게 글의 상태와 관계없이 둔다 */}
      <ReportDialog
        open={reporting}
        title={t('site.open-post.report.title')}
        targetType={OPEN_POST_REPORT_TYPE}
        targetId={data.id}
        signedIn={signedIn}
        classNames={memberClassNames}
        onReported={() => {
          reported.current = true;
          void post.refetch();
        }}
        onClose={() => {
          setReporting(false);
        }}
      />
    </>
  );
}
