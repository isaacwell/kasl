import { api, apiKey, apiQuery, isLoadFailed } from '@isaacwell/kasl/api';
import { focusByCode, useT } from '@isaacwell/kasl/headless';
import {
  BodyHtml,
  ContentEnd,
  pageNumberOf,
  useLocalePath,
  useNavigateWithNotice,
} from '@isaacwell/kasl/site';
import {
  MEMBER_ME_PATH,
  useMemberLoginRedirect,
  useMemberTermsUnagreed,
} from '@isaacwell/kasl/member';
import { ReportDialog } from '@isaacwell/kasl/moderation';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useLayoutEffect, useRef, useState } from 'react';
import { Link, useParams, useSearchParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import { memberClassNames } from '@isaacwell/kasl/member/site';
import {
  ConfirmDialog,
  DateText,
  ExposureHiddenNotice,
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
import { MeasuredPost } from './MeasuredPost.tsx';
import {
  MEMBER_POSTS_PATH,
  MEMBER_POSTS_URL,
  MEMBER_POST_REPORT_TYPE,
  MEMBER_POST_WRITE_PATH,
  MY_MEMBER_POSTS_URL,
  type MemberPostDetail,
  type MemberPostItem,
  type MemberPostList,
  memberPostEditPath,
  memberPostPath,
  memberPostUrl,
  memberPostsUrl,
  myMemberPostUrl,
  myMemberPostsUrl,
} from './api.ts';

/** 회원 영역의 조회: 401이면 다시 부르지 않고 바로 로그인 화면으로 보낸다 */
const MEMBER_QUERY = { retry: false, staleTime: 0 } as const;

/** 조치한 글이 목록에 남긴 자리의 키. 목록에는 근거가 오지 않으므로 어느 제도로, 왜 가렸는지 말하지 않는다 */
const listMeasureKey = (post: MemberPostItem) =>
  post.measure === 'REMOVED' ? 'site.member-post.removed' : 'site.member-post.hidden';

/**
 * 회원 글 목록 (`/member-posts`). **회원만 본다**: 첫 HTML에는 내용이 없고(서버가 빈 HTML 템플릿을 내준다), 화면이 뜬 뒤에 회원 영역의
 * API로 받는다. 로그인하지 않았으면(401) 로그인 화면으로 보내고, 로그인하면 이 화면으로 돌아온다.
 * 글은 여기서 쓰지 않는다: [글 쓰기]가 글 쓰기 화면(`MemberPostWritePage`)으로 간다.
 * 신고로 가리거나 지운 글과 관리자가 개인정보 노출 점검에서 숨긴 다른 회원의 글은 목록에 자리를 남기고 조치한 사실만 보인다.
 * 신고나 기관 요청으로 가린 내 글은 서버가 제목을 준다(불법촬영물 등으로 신고된 글은 빼고): 제목과 조치한 사실을 함께 보인다.
 * 바뀐 이용약관에 아직 동의하지 않은 회원에게는 내가 쓴 글만 보이고 [글 쓰기]는 없다(동의하는 자리는 머리글 아래의 띠가 알린다).
 * [내가 쓴 글만 보기](`?mine=1`)는 내 글만 모아 보인다: 개인정보 노출로 가려진 글도 여기에서 이유를 보고 고치러 간다.
 */
export function MemberPostListPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const [params] = useSearchParams();
  const page = pageNumberOf(params);
  const mineOnly = params.get('mine') === '1';
  const ownOnly = useMemberTermsUnagreed();
  const posts = useQuery({
    ...apiQuery<MemberPostList>(
      ownOnly || mineOnly ? myMemberPostsUrl(page) : memberPostsUrl(page),
    ),
    ...MEMBER_QUERY,
  });
  const redirecting = useMemberLoginRedirect(posts.error);

  if (posts.isPending || redirecting) return <Loading />;
  // 다시 받지 못해도 이미 받은 목록은 둔다
  if (posts.data === undefined) return <LoadFailed onRetry={() => void posts.refetch()} />;
  const { items, totalItems, totalPages } = posts.data;
  const pagePath = (next: number) => {
    const query = [...(mineOnly ? ['mine=1'] : []), ...(next <= 1 ? [] : [`page=${next}`])];
    return to(query.length === 0 ? MEMBER_POSTS_PATH : `${MEMBER_POSTS_PATH}?${query.join('&')}`);
  };
  return (
    <>
      <PageTitle lead={t('site.member-post.lead')}>{t('site.member-post.title')}</PageTitle>
      {ownOnly && <p className="mb-4">{t('site.member-post.termsUnagreed')}</p>}
      {!ownOnly && (
        <p className="mb-4 flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
          <Link
            to={to(mineOnly ? MEMBER_POSTS_PATH : `${MEMBER_POSTS_PATH}?mine=1`)}
            className={standaloneLinkClass}
          >
            {t(mineOnly ? 'site.member-post.showAll' : 'site.member-post.showMine')}
          </Link>
          <Link to={to(MEMBER_POST_WRITE_PATH)} className={primaryButtonClass}>
            {t('site.member-post.write.title')}
          </Link>
        </p>
      )}
      {mineOnly && !ownOnly && <p className="mb-4">{t('site.member-post.showMine.about')}</p>}
      <p className="text-text-muted mb-4">{t('site.member-post.total', { total: totalItems })}</p>
      {items.length === 0 && totalItems > 0 ? (
        // 마지막 페이지를 넘은 주소(`?page=99`)
        <p>
          {t('site.member-post.noSuchPage')}{' '}
          <Link to={pagePath(1)} className={linkClass}>
            {t('site.member-post.firstPage')}
          </Link>
        </p>
      ) : items.length === 0 ? (
        <p>{t(ownOnly || mineOnly ? 'site.member-post.emptyMine' : 'site.member-post.empty')}</p>
      ) : (
        <ul className="border-line divide-line divide-y border-y" data-site-member-posts="">
          {items.map((post) => (
            <li
              key={post.id}
              className="flex flex-wrap items-baseline justify-between gap-x-4 py-3"
            >
              {post.measure === null ? (
                <Link
                  to={to(memberPostPath(post.id))}
                  className="text-lg underline-offset-4 hover:underline"
                >
                  {post.title}
                </Link>
              ) : post.title === null ? (
                <span className="text-text-muted text-lg" data-site-member-post-measure="">
                  {t(listMeasureKey(post))}
                </span>
              ) : (
                // 가린 내 글: 어느 글인지 알 수 있게 제목이 온다. 상세에서 이의를 알릴 곳을 본다
                <span className="flex flex-col">
                  <Link
                    to={to(memberPostPath(post.id))}
                    className="text-lg underline-offset-4 hover:underline"
                  >
                    {post.title}
                  </Link>
                  <span className="text-text-muted" data-site-member-post-measure="">
                    {t(listMeasureKey(post))}
                  </span>
                </span>
              )}
              <span className="text-text-muted">
                {post.exposureHidden && (
                  <strong className="text-text">
                    {t(
                      post.exposureEdited
                        ? 'site.member-post.exposureEdited'
                        : 'site.member-post.exposureHidden',
                    )}{' '}
                    ·{' '}
                  </strong>
                )}
                {post.mine && <strong className="text-text">{t('site.member-post.mine')} </strong>}
                {/* 관리자가 숨긴 글에는 글쓴이가 오지 않는다: 탈퇴한 회원의 글이라고 하지 않는다 */}
                {post.measure !== 'HIDDEN' &&
                  `${post.authorName ?? t('site.member-post.withdrawnAuthor')} · `}
                <DateText value={post.createdAt} />
                {post.editedAt !== null && ` · ${t('site.member-post.editedMark')}`}
              </span>
            </li>
          ))}
        </ul>
      )}
      {totalPages > 1 && <PageNav page={page} pageCount={totalPages} hrefOf={pagePath} />}
    </>
  );
}

/**
 * 회원 글 상세 (`/member-posts/:id`). 가리거나 지운 글은 내용 대신 조치한 사실을 보인다.
 * 내 글이면 [글 수정]과 [글 삭제], 남의 글이면 [이 글 신고]가 보이고 누르면 신고 대화상자(`ReportDialog`)가 열린다. 불법촬영물 신고는 접수하면서 글이 바로 가려진다.
 * [글 삭제]를 누르면 확인 대화상자(`ConfirmDialog`)가 열리고, 지우면 목록으로 간다. 지우지 못하면 열어 둔 채 까닭을 안에 보인다.
 * [글 수정]은 글 수정 화면(`MemberPostEditPage`)으로 간다.
 * 바뀐 이용약관에 아직 동의하지 않은 회원에게는 내 글만 보이고 [글 삭제]만 있다: [글 수정]과 댓글 자리에는 동의하면 할 수 있다는 안내와 동의하는
 * 자리의 링크를 둔다. 댓글을 쓰는 사이 약관이 시행되면 이미 연 글은 그대로 둔다.
 */
export function MemberPostDetailPage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const { id } = useParams();
  const unagreed = useMemberTermsUnagreed();
  // 이미 연 글은 바꾸지 않는다: 댓글을 쓰는 사이 약관이 시행돼도 댓글 폼이 사라져 쓴 것을 잃지 않는다
  const [ownOnly, setOwnOnly] = useState(unagreed);
  const post = useQuery({
    ...apiQuery<MemberPostDetail>(ownOnly ? myMemberPostUrl(id) : memberPostUrl(id)),
    ...MEMBER_QUERY,
  });
  if (ownOnly !== unagreed && (!unagreed || post.data === undefined)) setOwnOnly(unagreed);
  const redirecting = useMemberLoginRedirect(post.error);
  // 삭제 확인 대화상자를 연 글(다른 글로 옮기면 닫힌 채로 시작한다)
  const [confirmingId, setConfirmingId] = useState<string | undefined>(undefined);
  const confirming = id !== undefined && confirmingId === id;
  const [deleting, setDeleting] = useState(false);
  const [failed, setFailed] = useState(false);
  // 신고 대화상자를 연 글(다른 글로 옮기면 닫힌 채로 시작한다)
  const [reportingId, setReportingId] = useState<string | undefined>(undefined);
  const reporting = id !== undefined && reportingId === id;
  // 신고한 글이 가려지면 신고 버튼도 사라진다: 대화상자를 닫은 뒤 초점이 갈 곳을 잃었으면 새 제목으로 옮긴다 (KWCAG 6.1.2)
  const reported = useRef(false);
  const measured = post.data !== undefined && post.data.measure !== null;
  useLayoutEffect(() => {
    if (!reported.current || !measured || reporting) return;
    reported.current = false;
    const heading = document.querySelector<HTMLElement>('[data-kasl-heading]');
    if (heading === null || document.activeElement !== document.body) return;
    heading.tabIndex = -1;
    focusByCode(heading);
  }, [measured, reporting]);

  if (post.isPending || redirecting) return <Loading />;
  // 앞서 받은 글이 있으면 다시 받기에 실패해도 그대로 둔다: 쓰던 댓글이 사라지면 입력한 내용을 잃는다
  if (isLoadFailed(post)) {
    return isNotFound(post.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void post.refetch()} />
    );
  }
  const data = post.data;
  const back = (
    <p className="mt-8">
      <Link to={to(MEMBER_POSTS_PATH)} className={standaloneLinkClass}>
        {t('site.member-post.backToList')}
      </Link>
    </p>
  );
  const reportDialog = (
    <ReportDialog
      key="report"
      open={reporting}
      title={t('site.member-post.report.title')}
      targetType={MEMBER_POST_REPORT_TYPE}
      targetId={data.id}
      // 회원만 보는 화면이라 신고인은 늘 회원이다: 결과는 계정 이메일로 간다
      signedIn
      classNames={memberClassNames}
      onReported={() => {
        reported.current = true;
        void post.refetch();
      }}
      onClose={() => {
        setReportingId(undefined);
      }}
    />
  );
  if (data.measure !== null) {
    return (
      <>
        <MeasuredPost post={data} back={back} />
        {/* 불법촬영물로 신고해 가려진 글을 다시 받아도 적던 정식 신고서가 사라지지 않는다 */}
        {reportDialog}
      </>
    );
  }

  const remove = () => {
    setDeleting(true);
    setFailed(false);
    api.delete(memberPostUrl(data.id)).then(
      async () => {
        queryClient.removeQueries({ queryKey: apiKey(memberPostUrl(data.id)) });
        queryClient.removeQueries({ queryKey: apiKey(myMemberPostUrl(data.id)) });
        await queryClient.invalidateQueries({ queryKey: [MEMBER_POSTS_URL] });
        await queryClient.invalidateQueries({ queryKey: [MY_MEMBER_POSTS_URL] });
        await navigateWithNotice(to(MEMBER_POSTS_PATH), t('site.member-post.deleted'));
      },
      () => {
        // 지우지 못하면 대화상자를 열어 둔 채 까닭을 안에 보인다
        setDeleting(false);
        setFailed(true);
      },
    );
  };
  return (
    <>
      {/* 개인정보 노출로 가린 글: 글쓴이에게만 온다. 왜 가렸는지와 고치면 관리자가 확인한 뒤 다시 보인다는 것을 알린다 */}
      {data.exposureHidden !== null && (
        <ExposureHiddenNotice
          found={data.exposureHidden.found}
          authorEdited={data.exposureHidden.authorEditedAt !== null}
        />
      )}
      <article data-site-member-post="">
        <PageTitle
          lead={
            <>
              {data.authorName ?? t('site.member-post.withdrawnAuthor')} ·{' '}
              <DateText value={data.createdAt} />
              {data.editedAt !== null && ` · ${t('site.member-post.editedMark')}`}
            </>
          }
        >
          {data.title}
        </PageTitle>
        <BodyHtml html={data.renderedHtml} />
      </article>
      {data.mine ? (
        <div className="mt-8 flex flex-wrap items-center gap-2">
          {ownOnly ? (
            <p className="w-full" data-site-member-post-terms="">
              {t('site.member-post.edit.termsUnagreed')}{' '}
              <Link to={to(MEMBER_ME_PATH)} className={standaloneLinkClass}>
                {t('site.member-post.termsLink')}
              </Link>
            </p>
          ) : (
            <Link to={to(memberPostEditPath(data.id))} className={subtleButtonClass}>
              {t('site.member-post.edit')}
            </Link>
          )}
          <button
            type="button"
            className={subtleButtonClass}
            onClick={() => {
              setFailed(false);
              setConfirmingId(id);
            }}
          >
            {t('site.member-post.delete')}
          </button>
          <ConfirmDialog
            open={confirming}
            danger
            title={t('site.member-post.delete.title')}
            description={t('site.member-post.delete.confirm')}
            confirmLabel={t('site.member-post.delete.yes')}
            busy={deleting}
            error={failed ? t('site.member-post.error.delete') : null}
            onConfirm={remove}
            onCancel={() => {
              setConfirmingId(undefined);
            }}
          />
        </div>
      ) : (
        <div className="border-line mt-10 border-t pt-6">
          <button
            type="button"
            className={subtleButtonClass}
            aria-haspopup="dialog"
            onClick={() => {
              setReportingId(id);
            }}
          >
            {t('site.member-post.report.open')}
          </button>
        </div>
      )}
      {/* 회원만 보는 글의 댓글: 백엔드가 알려 준 공개 범위(신고 대상의 `visibility()`)로 회원 영역의 API만 부른다.
          바뀐 약관에 동의하지 않은 회원에게는 댓글 부품이 까닭과 동의하는 자리를 알린다.
          개인정보 노출로 가린 글은 글쓴이만 보고 댓글은 닫힌다(`MemberPostService.commentableTitle`: 댓글 API가 404) */}
      {data.exposureHidden === null && <ContentEnd type={MEMBER_POST_REPORT_TYPE} id={data.id} />}
      {back}
      {reportDialog}
    </>
  );
}
