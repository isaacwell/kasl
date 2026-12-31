import { api, apiKey, apiQuery, isLoadFailed } from '@isaacwell/kasl/api';
import { announce, useT } from '@isaacwell/kasl/headless';
import {
  MEMBER_ME_PATH,
  useMemberLoginRedirect,
  useMemberTermsUnagreed,
} from '@isaacwell/kasl/member';
import { AuthorMeasureNotice } from '@isaacwell/kasl/moderation';
import { reportObjectionClassNames } from '@isaacwell/kasl/moderation/site';
import {
  BodyHtml,
  Image,
  TERMS_PATH,
  pageNumberOf,
  useLocalePath,
  useNavigateWithNotice,
} from '@isaacwell/kasl/site';
import {
  ConfirmDialog,
  DateText,
  ExposureHiddenNotice,
  LoadFailed,
  Loading,
  NotFoundPage,
  PageNav,
  PageTitle,
  alertClass,
  isNotFound,
  linkClass,
  primaryButtonClass,
  standaloneLinkClass,
  subtleButtonClass,
} from '@isaacwell/kasl/site-ui';
import { ToneIcon } from '@isaacwell/kasl/ui';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useRef, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  MY_OPEN_POSTS_PATH,
  MY_OPEN_POSTS_URL,
  OPEN_POSTS_PATH,
  OPEN_POST_REPORT_TYPE,
  OPEN_POST_WRITE_PATH,
  type OpenPostMine,
  type OpenPostMineItem,
  type OpenPostMineList,
  PUBLIC_OPEN_POSTS_URL,
  memberOpenPostUrl,
  myOpenPostPath,
  myOpenPostUrl,
  myOpenPostsUrl,
  openPostEditPath,
  openPostMeasuresConfirmUrl,
  openPostPath,
  publicOpenPostUrl,
} from './api.ts';

/** 회원 영역의 조회: 401이면 다시 호출하지 않고 바로 로그인 화면으로 보낸다 */
const MEMBER_QUERY = { retry: false, staleTime: 0 } as const;

/** 변경된 이용약관에 아직 동의하지 않은 회원에게 표시하는 안내. 내 글의 조회와 삭제, 의견 제출은 동의하지 않아도 할 수 있다 */
export function TermsUnagreed() {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <p className="mb-4" data-site-open-post-terms="">
      {t('site.open-post.termsUnagreed')}{' '}
      <Link to={to(MEMBER_ME_PATH)} className={standaloneLinkClass}>
        {t('site.open-post.termsLink')}
      </Link>
    </p>
  );
}

/** 내 글의 상태를 글자로 표시한다. 공개된 글이면 표시하지 않는다 */
function statusKey(post: OpenPostMineItem) {
  if (post.measure === 'REMOVED') return 'site.open-post.removed';
  if (post.measure !== null) return 'site.open-post.hidden';
  if (!post.exposureHidden) return null;
  return post.exposureEdited
    ? 'site.open-post.mine.exposureEdited'
    : 'site.open-post.mine.exposureHidden';
}

/**
 * 내 글 목록 (`/open-posts/mine`). 숨기거나 삭제한 글도 남아 있고, 아직 확인하지 않은 조치가 있는 글을 글자로 표시한다. 이메일을 받지
 * 못했거나 읽지 않은 작성자도 사이트에서 조치를 알 수 있어야 한다.
 */
export function MyOpenPostListPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const listId = useId();
  const [params] = useSearchParams();
  const page = pageNumberOf(params);
  const unagreed = useMemberTermsUnagreed();
  const posts = useQuery({ ...apiQuery<OpenPostMineList>(myOpenPostsUrl(page)), ...MEMBER_QUERY });
  const redirecting = useMemberLoginRedirect(posts.error);

  if (posts.isPending || redirecting) return <Loading />;
  if (posts.data === undefined) return <LoadFailed onRetry={() => void posts.refetch()} />;
  const { items, totalItems, totalPages } = posts.data;
  const pagePath = (next: number) =>
    to(next <= 1 ? MY_OPEN_POSTS_PATH : `${MY_OPEN_POSTS_PATH}?page=${next}`);
  return (
    <>
      <PageTitle lead={t('site.open-post.mine.lead')}>{t('site.open-post.mine.title')}</PageTitle>
      {unagreed && <TermsUnagreed />}
      <p className="mb-4 flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <Link to={to(OPEN_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.open-post.backToList')}
        </Link>
        {!unagreed && (
          <Link to={to(OPEN_POST_WRITE_PATH)} className={primaryButtonClass}>
            {t('site.open-post.write.title')}
          </Link>
        )}
      </p>
      <p id={listId} className="text-text-muted mb-4">
        {t('site.open-post.total', { total: totalItems })}
      </p>
      {items.length === 0 && totalItems > 0 ? (
        <p>
          {t('site.open-post.noSuchPage')}{' '}
          <Link to={pagePath(1)} className={linkClass}>
            {t('site.open-post.firstPage')}
          </Link>
        </p>
      ) : items.length === 0 ? (
        <p>{t('site.open-post.mine.empty')}</p>
      ) : (
        <ul className="border-line divide-line divide-y border-y" data-site-my-open-posts="">
          {items.map((post) => {
            const status = statusKey(post);
            return (
              <li key={post.id} className="py-3">
                <Link
                  to={to(myOpenPostPath(post.id))}
                  className="text-lg underline-offset-4 hover:underline"
                >
                  {post.title ?? t('site.open-post.mine.untitled')}
                </Link>
                <p className="text-text-muted">
                  <DateText value={post.createdAt} />
                  {post.editedAt !== null && ` · ${t('site.open-post.editedMark')}`}
                  {status !== null && <strong className="text-text"> · {t(status)}</strong>}
                </p>
                {post.unreadMeasure && (
                  <p className="mt-1 flex items-center gap-1" data-site-open-post-unread="">
                    <ToneIcon tone="info" />
                    {t('site.open-post.mine.unread')}
                  </p>
                )}
              </li>
            );
          })}
        </ul>
      )}
      {totalPages > 1 && (
        <PageNav page={page} pageCount={totalPages} hrefOf={pagePath} listId={listId} />
      )}
    </>
  );
}

/**
 * 이 글에 대한 조치 내역: 신고 모듈이 작성자에게 알려도 된다고 정한 것만 표시한다. 의견을 제출할 수 있는 조치에는 의견 제출 버튼이 있고,
 * 의견 제출 화면을 사용하지 않는 사이트에서는 이용약관의 문의처를 안내한다. [확인한 것으로 표시]을 누르면 목록의 표시가 사라진다
 */
function Measures({ post, onChanged }: { post: OpenPostMine; onChanged: () => Promise<unknown> }) {
  const t = useT(i18n);
  const to = useLocalePath();
  const titleId = useId();
  const titleRef = useRef<HTMLHeadingElement>(null);
  const [confirming, setConfirming] = useState(false);
  const [failed, setFailed] = useState(false);
  if (post.measures.length === 0) return null;
  const contact =
    post.measure !== null && post.measures.every((measure) => (measure.objection ?? null) === null);

  const confirm = () => {
    if (confirming) return;
    setConfirming(true);
    setFailed(false);
    api
      .post(openPostMeasuresConfirmUrl(post.id))
      .then(async () => {
        await onChanged();
        announce(t('site.open-post.measures.confirmed'));
        // 버튼이 사라지므로 이 구역의 제목으로 초점을 옮긴다
        titleRef.current?.focus();
      })
      .catch(() => {
        setFailed(true);
      })
      .finally(() => {
        setConfirming(false);
      });
  };
  return (
    <section aria-labelledby={titleId} className="mb-8 flex flex-col gap-3">
      <h2 id={titleId} ref={titleRef} tabIndex={-1} className="text-2xl font-bold">
        {t('site.open-post.measures')}
      </h2>
      {post.measures.map((measure, index) => (
        <AuthorMeasureNotice
          key={`${measure.startedAt ?? ''}-${index}`}
          measure={measure}
          target={{ type: OPEN_POST_REPORT_TYPE, id: post.id }}
          classNames={reportObjectionClassNames}
          onObjectionSubmitted={() => {
            void onChanged();
          }}
        />
      ))}
      {contact && (
        <p>
          {t('site.open-post.measures.contact')}{' '}
          <Link to={to(TERMS_PATH)} className={standaloneLinkClass}>
            {t('site.open-post.measures.terms')}
          </Link>
        </p>
      )}
      <p role="alert" className={failed ? alertClass : undefined}>
        {failed && <ToneIcon tone="danger" />}
        {failed && t('site.open-post.measures.confirmFailed')}
      </p>
      {post.unreadMeasure && (
        <p>
          <button
            type="button"
            className={subtleButtonClass}
            aria-disabled={confirming || undefined}
            onClick={confirm}
          >
            {t('site.open-post.measures.confirm')}
          </button>
        </p>
      )}
    </section>
  );
}

/**
 * 내 글 하나 (`/open-posts/mine/:id`). 조치 내역과 의견 제출, 개인정보 노출로 숨긴 이유, 글의 내용, 수정과 삭제를 한 화면에 둔다.
 * 공개 상세에는 작성자에게만 알릴 값이 오지 않으므로 화면을 나눈다. 조치된 글은 내용이 오지 않고 삭제만 할 수 있다
 */
export function MyOpenPostPage() {
  const { id } = useParams();
  return <Mine key={id} id={id} />;
}

function Mine({ id }: { id: string | undefined }) {
  const t = useT(i18n);
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const unagreed = useMemberTermsUnagreed();
  const post = useQuery({ ...apiQuery<OpenPostMine>(myOpenPostUrl(id)), ...MEMBER_QUERY });
  const redirecting = useMemberLoginRedirect(post.error);
  const [confirming, setConfirming] = useState(false);
  const [deleting, setDeleting] = useState(false);
  const [failed, setFailed] = useState(false);

  if (post.isPending || redirecting) return <Loading />;
  if (isLoadFailed(post)) {
    return isNotFound(post.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void post.refetch()} />
    );
  }
  const data = post.data;
  const measured = data.measure !== null;
  const changed = async () => {
    await post.refetch();
    await queryClient.invalidateQueries({ queryKey: [MY_OPEN_POSTS_URL] });
  };
  const remove = () => {
    setDeleting(true);
    setFailed(false);
    api.delete(memberOpenPostUrl(data.id)).then(
      async () => {
        queryClient.removeQueries({ queryKey: apiKey(myOpenPostUrl(data.id)) });
        queryClient.removeQueries({ queryKey: [publicOpenPostUrl(data.id)] });
        await queryClient.invalidateQueries({ queryKey: [MY_OPEN_POSTS_URL] });
        await queryClient.invalidateQueries({ queryKey: [PUBLIC_OPEN_POSTS_URL] });
        await navigateWithNotice(to(MY_OPEN_POSTS_PATH), t('site.open-post.deleted'));
      },
      () => {
        setDeleting(false);
        setFailed(true);
      },
    );
  };
  return (
    <>
      <PageTitle
        lead={
          <>
            <DateText value={data.createdAt} />
            {data.editedAt !== null && ` · ${t('site.open-post.editedMark')}`}
          </>
        }
      >
        {data.title ?? t('site.open-post.mine.untitled')}
      </PageTitle>
      <Measures post={data} onChanged={changed} />
      {data.hiddenNotice !== null && (
        <ExposureHiddenNotice
          found={data.hiddenNotice.found}
          authorEdited={data.hiddenNotice.authorEditedAt !== null}
        />
      )}
      {measured ? (
        <div data-site-open-post-measure="">
          <p className="font-bold">
            {t(
              data.measure === 'REMOVED'
                ? 'site.open-post.mine.removed'
                : 'site.open-post.mine.blocked',
            )}
          </p>
          <p className="mt-2">
            {t(
              data.measure === 'REMOVED'
                ? 'site.open-post.mine.removed.body'
                : 'site.open-post.mine.blocked.body',
            )}
          </p>
        </div>
      ) : (
        <article data-site-my-open-post="">
          {data.cover !== null && (
            <div className="mb-6">
              <Image file={data.cover} slot="content" className="rounded-card" />
            </div>
          )}
          <BodyHtml html={data.renderedHtml} />
        </article>
      )}
      <div className="border-line mt-10 flex flex-wrap items-center gap-2 border-t pt-6">
        {!measured && unagreed && <TermsUnagreed />}
        {!measured && !unagreed && (
          <Link to={to(openPostEditPath(data.id))} className={subtleButtonClass}>
            {t('site.open-post.edit')}
          </Link>
        )}
        <button
          type="button"
          className={subtleButtonClass}
          aria-haspopup="dialog"
          onClick={() => {
            setFailed(false);
            setConfirming(true);
          }}
        >
          {t('site.open-post.delete')}
        </button>
        {!measured && (
          <Link to={to(openPostPath(data.id))} className={standaloneLinkClass}>
            {t('site.open-post.mine.viewPublic')}
          </Link>
        )}
      </div>
      <ConfirmDialog
        open={confirming}
        danger
        title={t('site.open-post.delete.title')}
        description={t('site.open-post.delete.confirm')}
        confirmLabel={t('site.open-post.delete.yes')}
        busy={deleting}
        error={failed ? t('site.open-post.error.delete') : null}
        onConfirm={remove}
        onCancel={() => {
          setConfirming(false);
        }}
      />
      <p className="mt-8">
        <Link to={to(MY_OPEN_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.open-post.mine.backToList')}
        </Link>
      </p>
    </>
  );
}
