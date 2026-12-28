import {
  api,
  apiKey,
  apiQuery,
  fieldErrorsFromApi,
  hasProblemCode,
  isApiError,
} from '@isaacwell/kasl/api';
import { focusByCode, useForm, useT } from '@isaacwell/kasl/headless';
import {
  MEMBER_ME_PATH,
  type MemberBodyFieldHandle,
  isMemberBodyError,
  useMemberLoginRedirect,
  useMemberTermsUnagreed,
} from '@isaacwell/kasl/member';
import { memberClassNames } from '@isaacwell/kasl/member/site';
import { IllegalFilmingNotice } from '@isaacwell/kasl/moderation';
import { useLeaveConfirm, useLocalePath, useNavigateWithNotice } from '@isaacwell/kasl/site';
import {
  ExposureHiddenNotice,
  LoadFailed,
  Loading,
  NotFoundPage,
  PageTitle,
  fieldClassNames,
  isNotFound,
  primaryButtonClass,
  standaloneLinkClass,
  subtleButtonClass,
  useExposureWarning,
} from '@isaacwell/kasl/site-ui';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import { MeasuredPost } from './MeasuredPost.tsx';
import {
  PostFields,
  type PostValues,
  SubmitAlert,
  saveFailureText,
  usePostValidate,
} from './MemberPostForm.tsx';
import {
  MEMBER_POSTS_PATH,
  MEMBER_POSTS_URL,
  type MemberPostDetail,
  type MemberPostEditRequest,
  type MemberPostList,
  type MemberPostRequest,
  memberPostPath,
  memberPostUrl,
  memberPostsUrl,
} from './api.ts';

/*
 * 글 쓰기(`/member-posts/new`)와 글 수정(`/member-posts/:id/edit`) 화면. 목록·상세와 화면을 나눠, 읽는 화면에는 입력란이 없고 쓰는
 * 화면에는 쓸 것만 있다.
 *
 * 두 화면은 폼을 보이기 전에 회원 영역의 API로 로그인과 약관 동의를 확인한다: 다 쓴 뒤에야 막히지 않게 한다. 폼을 보인 뒤에는
 * 로그인이 끝나거나 약관이 시행되거나 다시 받기에 실패해도 폼을 치우지 않는다(쓰던 글을 잃는다). 그때는 저장할 때 서버가 까닭을 알린다.
 */

/** 회원 영역의 조회: 401이면 다시 부르지 않고 바로 로그인 화면으로 보낸다 */
const MEMBER_QUERY = { retry: false, staleTime: 0 } as const;

/** 바뀐 이용약관에 아직 동의하지 않은 회원에게 폼 대신 보이는 안내와 동의하는 자리의 링크 */
function TermsFirst({
  text,
  backTo,
  backLabel,
}: {
  text: string;
  backTo: string;
  backLabel: string;
}) {
  const t = useT(i18n);
  const to = useLocalePath();
  return (
    <>
      <p data-site-member-post-terms="">
        {text}{' '}
        <Link to={to(MEMBER_ME_PATH)} className={standaloneLinkClass}>
          {t('site.member-post.termsLink')}
        </Link>
      </p>
      <p className="mt-8">
        <Link to={backTo} className={standaloneLinkClass}>
          {backLabel}
        </Link>
      </p>
    </>
  );
}

function WriteForm() {
  const t = useT(i18n);
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const body = useRef<MemberBodyFieldHandle>(null);
  const [bodyChanged, setBodyChanged] = useState(false);
  const [bodyError, setBodyError] = useState<unknown>(null);
  // 개인정보 노출 경고: 서버가 주민등록번호 등으로 보이는 값을 찾으면 422로 되돌리고, [그대로 등록]이면 확인 헤더를 붙여 다시 보낸다
  const exposure = useExposureWarning();
  const form = useForm<PostValues>({
    initialValues: { title: '' },
    validate: usePostValidate(),
    checkBody: () => body.current?.check() ?? true,
    onSubmit: async (values) => {
      setBodyError(null);
      const content = body.current?.read() ?? null;
      // 본문 칸이 이유를 보이고 고칠 자리로 초점을 옮겼다
      if (content === null) return {};
      const request: MemberPostRequest = { title: values.title.trim(), body: content };
      try {
        const created = await api.post<MemberPostDetail>(
          MEMBER_POSTS_URL,
          request,
          exposure.options(),
        );
        exposure.clear();
        body.current?.saved();
        await queryClient.invalidateQueries({ queryKey: [MEMBER_POSTS_URL] });
        allowNext();
        // 결과는 옮겨 간 화면의 안내 자리에도 보인다(낭독기 알림만 하고 옮기지 않는다)
        await navigateWithNotice(to(memberPostPath(created.id)), t('site.member-post.created'));
      } catch (error) {
        if (exposure.warned(error)) return {};
        if (isMemberBodyError(error)) {
          setBodyError(error);
          body.current?.focus();
          return {};
        }
        const errors = fieldErrorsFromApi<PostValues>(error);
        if (errors === undefined) throw error;
        // 이 폼에 없는 칸의 까닭은 폼 끝의 알림에 그대로 보인다
        return errors;
      }
      return undefined;
    },
  });
  // 쓰던 글이 있으면 떠나기 전에 묻는다([취소], 메뉴, 뒤로 가기, 창 닫기, 새로 고침)
  const { allowNext } = useLeaveConfirm(
    form.values.title !== '' || bodyChanged,
    t('site.member-post.write.leave'),
    { keptAfterSession: true },
  );
  return (
    <>
      {/* 불법촬영물 등을 올리면 삭제·차단되고 처벌받을 수 있다는 사전 안내 (유통방지 고시 제8조) */}
      <div className="mb-6 max-w-3xl">
        <IllegalFilmingNotice classNames={memberClassNames} />
      </div>
      <form noValidate className={fieldClassNames.form} onSubmit={form.handleSubmit}>
        <PostFields
          form={form}
          exposure={exposure}
          body={{
            handle: body,
            initial: null,
            saveError: bodyError,
            onChange: () => {
              setBodyChanged(true);
              setBodyError(null);
            },
          }}
        />
        <SubmitAlert
          error={form.submitError}
          message={
            form.submitError === null
              ? null
              : saveFailureText(
                  form.submitError,
                  t('site.member-post.error.save.kept'),
                  t('site.member-post.error.save'),
                  t('site.member-post.error.writerChanged'),
                  t('site.member-post.error.signedOut'),
                )
          }
        />
        {/* 버튼 순서는 확인 대화상자와 같다: [취소]가 먼저, 등록이 끝 */}
        <p className="flex flex-wrap gap-2">
          <Link to={to(MEMBER_POSTS_PATH)} className={subtleButtonClass}>
            {t('site.member-post.write.cancel')}
          </Link>
          <button type="submit" className={primaryButtonClass}>
            {t('site.member-post.write.submit')}
          </button>
        </p>
      </form>
    </>
  );
}

/** 고치는 사이 글이 잠겼다(신고에 따른 조치, 기관 요청, 보호자 동의 대기): 서버의 409 `member-post-locked` */
const LOCKED = 'member-post-locked';

/**
 * 자기 글 고치기 (`PUT /api/member/member-posts/{id}`). 제목과 본문을 고친다(본문의 이미지는 쓰기와 같은 검사로 넣고, 뺀 이미지는
 * 지울 때처럼 정리된다). 처리 중인 신고가 있으면 서버가 409로 까닭을 알리고, 화면은 수정한 내용이 저장되지 않았다는 것을 덧붙인다.
 * 다른 탭이나 기기에서 먼저 고쳤으면(409 `conflict`) 수정한 내용을 폼에 남기고 까닭과 할 일을 알린다. [최신 내용 다시 불러오기]를 누를 때만
 * 지금 글로 바꾼다(`onReload`). 고치는 사이 글이 조치·가림으로 잠겼으면(`onLocked`, `lockedReason`)
 * 수정한 내용을 복사할 수 있게 폼에 남기고 더 저장할 수 없는 까닭을 알린다. 저장하면 글로 돌아가고 고친 글은 "수정됨"으로 표시된다
 */
function EditForm({
  post,
  lockedReason,
  onLocked,
  onReload,
}: {
  post: MemberPostDetail;
  /** 글이 잠겨 더 저장할 수 없는 까닭. 잠기지 않았으면 undefined */
  lockedReason: string | undefined;
  /** 저장하려다 잠긴 것을 알았다. `reason`은 서버의 글이다 */
  onLocked: (reason: string) => void;
  /** 글을 다시 읽는다. 폼은 새 글로 다시 시작한다 */
  onReload: () => Promise<void>;
}) {
  const t = useT(i18n);
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const exposure = useExposureWarning();
  // 이 폼의 글이 시작한 버전. 글을 뒤에서 다시 받아도 바꾸지 않는다: 바꾸면 못 본 수정을 덮어쓴다
  const [version] = useState(post.version);
  const [reloadFailed, setReloadFailed] = useState(false);
  const body = useRef<MemberBodyFieldHandle>(null);
  const [bodyChanged, setBodyChanged] = useState(false);
  const [bodyError, setBodyError] = useState<unknown>(null);
  // 이 폼이 시작한 내용. 글을 뒤에서 다시 받아도 바꾸지 않는다
  const [initial] = useState(() => ({ title: post.title ?? '', body: post.editBody }));
  const form = useForm<PostValues>({
    initialValues: { title: initial.title },
    validate: usePostValidate(),
    checkBody: () => body.current?.check() ?? true,
    onSubmit: async (values) => {
      setReloadFailed(false);
      setBodyError(null);
      const content = body.current?.read() ?? null;
      if (content === null) return {};
      const request: MemberPostEditRequest = {
        title: values.title.trim(),
        body: content,
        // 자동 보관한 본문을 복구했으면 그 본문이 바탕으로 한 버전이다: 그사이 고친 글을 덮어쓰지 않는다
        version: body.current?.baseVersion(version ?? 0) ?? version,
      };
      try {
        const saved = await api.put<MemberPostDetail>(
          memberPostUrl(post.id),
          request,
          exposure.options(),
        );
        exposure.clear();
        body.current?.saved();
        queryClient.setQueryData(apiKey(memberPostUrl(saved.id)), saved);
        await queryClient.invalidateQueries({ queryKey: [MEMBER_POSTS_URL] });
        allowNext();
        // 결과는 옮겨 간 글 화면의 안내 자리에도 보인다
        await navigateWithNotice(
          to(memberPostPath(saved.id)),
          t(
            saved.exposureHidden !== null
              ? 'site.member-post.edited.hidden'
              : 'site.member-post.edited',
          ),
        );
      } catch (error) {
        if (exposure.warned(error)) return {};
        if (isMemberBodyError(error)) {
          setBodyError(error);
          body.current?.focus();
          return {};
        }
        if (isApiError(error) && error.code === LOCKED) {
          onLocked(error.detail ?? t('site.member-post.edit.locked'));
          return {};
        }
        const errors = fieldErrorsFromApi<PostValues>(error);
        if (errors === undefined) throw error;
        // 이 폼에 없는 칸의 까닭은 폼 끝의 알림에 그대로 보인다
        return errors;
      }
      return undefined;
    },
  });
  // 고친 것이 있으면 떠나기 전에 묻는다([취소], 메뉴, 뒤로 가기, 창 닫기, 새로 고침)
  const { allowNext } = useLeaveConfirm(
    form.values.title !== initial.title || bodyChanged,
    t('site.member-post.edit.leave'),
    { keptAfterSession: true },
  );
  const failure = form.submitError;
  const locked = lockedReason !== undefined;
  const conflict = !locked && hasProblemCode(failure, 'conflict');
  // 왜 실패했는지는 서버의 글(신고 처리 중 등)이 말하고, 화면은 수정한 내용이 저장되지 않았다는 것을 덧붙인다
  const message = locked
    ? `${lockedReason} ${t('site.member-post.edit.locked.body')}`
    : failure === null
      ? null
      : conflict
        ? reloadFailed
          ? t('site.member-post.conflict.reloadFailed')
          : `${failure.detail ?? t('site.member-post.error.edit')} ${t('site.member-post.conflict.body')}`
        : saveFailureText(
            failure,
            t('site.member-post.error.edit.kept'),
            t('site.member-post.error.edit'),
            t('site.member-post.error.writerChanged'),
            t('site.member-post.error.signedOut'),
          );
  return (
    <>
      {/* 고칠 때도 이미지를 붙일 수 있으므로 쓰기와 같은 사전 안내를 둔다 */}
      <div className="mb-6 max-w-3xl">
        <IllegalFilmingNotice classNames={memberClassNames} />
      </div>
      <form
        noValidate
        className={fieldClassNames.form}
        onSubmit={(event) => {
          if (locked) event.preventDefault();
          else form.handleSubmit(event);
        }}
      >
        <PostFields
          form={form}
          exposure={exposure}
          body={{
            handle: body,
            initial: { body: initial.body, version },
            saveError: bodyError,
            onChange: () => {
              setBodyChanged(true);
              setBodyError(null);
            },
          }}
        />
        <SubmitAlert message={message} error={locked ? null : failure} />
        {conflict && (
          <p>
            <button
              type="button"
              className={subtleButtonClass}
              onClick={() => {
                onReload().catch(() => {
                  setReloadFailed(true);
                });
              }}
            >
              {t('site.member-post.conflict.reload')}
            </button>
          </p>
        )}
        {/* 버튼 순서는 확인 대화상자와 같다: [취소]가 먼저, 저장이 끝 */}
        <p className="flex flex-wrap gap-2">
          <Link to={to(memberPostPath(post.id))} className={subtleButtonClass}>
            {t('site.member-post.edit.cancel')}
          </Link>
          <button
            type="submit"
            className={primaryButtonClass}
            aria-disabled={locked ? true : undefined}
          >
            {t('site.member-post.edit.submit')}
          </button>
        </p>
      </form>
    </>
  );
}

/** 글 쓰기 화면 (`/member-posts/new`). 등록하면 새 글로, [취소]하면 목록으로 간다 */
export function MemberPostWritePage() {
  const t = useT(i18n);
  const to = useLocalePath();
  const unagreed = useMemberTermsUnagreed();
  const [started, setStarted] = useState(false);
  // 글을 쓸 수 있는 회원인지는 모든 글의 목록을 받을 수 있는지로 안다(로그인 401, 약관 동의 전 403)
  const access = useQuery({
    ...apiQuery<MemberPostList>(memberPostsUrl(1)),
    ...MEMBER_QUERY,
    enabled: !started,
  });
  if (!started && !unagreed && access.isSuccess && access.isFetchedAfterMount) setStarted(true);
  const redirecting = useMemberLoginRedirect(started ? null : access.error);

  if (started) {
    return (
      <>
        <PageTitle>{t('site.member-post.write.title')}</PageTitle>
        <WriteForm />
      </>
    );
  }
  if (redirecting) return <Loading />;
  if (unagreed) {
    return (
      <>
        <PageTitle>{t('site.member-post.write.title')}</PageTitle>
        <TermsFirst
          text={t('site.member-post.write.termsUnagreed')}
          backTo={to(MEMBER_POSTS_PATH)}
          backLabel={t('site.member-post.backToList')}
        />
      </>
    );
  }
  if (access.isError && !access.isFetching) {
    return <LoadFailed onRetry={() => void access.refetch()} />;
  }
  return <Loading />;
}

/**
 * 글 수정 화면 (`/member-posts/:id/edit`). 내 글만 고친다: 남의 글이면 없는 화면이고, 조치한 글이면 조치한 사실을 보인다.
 * 저장하거나 [취소]하면 그 글로 돌아간다. 개인정보 노출로 가린 글이면 왜 가렸는지를 폼 위에 보인다
 */
export function MemberPostEditPage() {
  // 다른 글의 수정 화면으로 옮기면 처음부터 다시 시작한다
  const { id } = useParams();
  return <EditPage key={id} id={id} />;
}

function EditPage({ id }: { id: string | undefined }) {
  const t = useT(i18n);
  const to = useLocalePath();
  const queryClient = useQueryClient();
  const unagreed = useMemberTermsUnagreed();
  const [started, setStarted] = useState(false);
  // 폼을 처음부터 다시 시작한 횟수([최신 내용 다시 불러오기]). 폼의 키라 바뀌면 새 글로 채운다
  const [restarts, setRestarts] = useState(0);
  // 고치는 사이 글이 잠겨 저장하지 못한 까닭(서버의 글)
  const [lockedReason, setLockedReason] = useState<string | undefined>(undefined);
  const formRef = useRef<HTMLDivElement>(null);
  const post = useQuery({ ...apiQuery<MemberPostDetail>(memberPostUrl(id)), ...MEMBER_QUERY });
  const data = post.data;
  // 상세에서 받아 둔 글이 아니라 지금 받은 글로 시작한다: 옛 버전으로 시작하면 저장할 때 거절된다
  if (
    !started &&
    !unagreed &&
    post.isSuccess &&
    post.isFetchedAfterMount &&
    post.data.mine &&
    post.data.measure === null
  ) {
    setStarted(true);
  }
  const redirecting = useMemberLoginRedirect(started ? null : post.error);

  useEffect(() => {
    // 새 글로 다시 시작하면 누른 버튼이 사라지므로 초점을 제목 칸으로
    if (restarts === 0) return;
    const first = formRef.current?.querySelector<HTMLElement>('input[name="title"]');
    if (first !== null && first !== undefined) focusByCode(first);
  }, [restarts]);

  if (!started || data === undefined) {
    if (redirecting) return <Loading />;
    if (unagreed) {
      return (
        <>
          <PageTitle>{t('site.member-post.edit.title')}</PageTitle>
          <TermsFirst
            text={t('site.member-post.edit.termsUnagreed')}
            backTo={to(`${MEMBER_POSTS_PATH}/${id ?? ''}`)}
            backLabel={t('site.member-post.backToPost')}
          />
        </>
      );
    }
    if (post.isFetching || !post.isFetchedAfterMount) return <Loading />;
    if (post.isError) {
      return isNotFound(post.error) ? (
        <NotFoundPage />
      ) : (
        <LoadFailed onRetry={() => void post.refetch()} />
      );
    }
    if (data?.mine !== true) return <NotFoundPage />;
    return (
      <MeasuredPost
        post={data}
        back={
          <p className="mt-8">
            <Link to={to(MEMBER_POSTS_PATH)} className={standaloneLinkClass}>
              {t('site.member-post.backToList')}
            </Link>
          </p>
        }
      />
    );
  }

  // 고치는 사이 글이 잠겼다: 폼은 두고 글과 목록을 다시 읽는다. 초점은 누른 저장 버튼에 남고 까닭은 그 위의 알림이 읽는다
  const locked = (reason: string) => {
    setLockedReason(reason);
    void queryClient.invalidateQueries({ queryKey: [MEMBER_POSTS_URL] });
    void post.refetch();
  };
  // 다른 곳에서 먼저 고쳤다: 지금 글을 받아 폼을 다시 시작한다. 받지 못하면 폼을 그대로 둔다
  const reload = async () => {
    const latest = await post.refetch({ throwOnError: true });
    // 그사이 조치된 글이면 불러올 내용이 없다: 쓰던 글을 두고 폼이 더 저장할 수 없다고 알린다
    if (latest.data !== undefined && latest.data.measure !== null) return;
    setRestarts((count) => count + 1);
  };
  return (
    <>
      <PageTitle>{t('site.member-post.edit.title')}</PageTitle>
      {/* 개인정보 노출로 가린 글: 무엇을 고쳐야 하는지 폼 위에 알린다 */}
      {data.exposureHidden !== null && (
        <ExposureHiddenNotice
          found={data.exposureHidden.found}
          authorEdited={data.exposureHidden.authorEditedAt !== null}
        />
      )}
      {/* 다시 불러온 결과의 알림 자리: 늘 있어 낭독기가 바뀐 글을 읽는다 */}
      <p role="status" data-site-member-post-result="" className={restarts === 0 ? '' : 'mb-4'}>
        {restarts === 0 ? '' : t('site.member-post.conflict.reloaded')}
      </p>
      <div ref={formRef}>
        <EditForm
          key={restarts}
          post={data}
          lockedReason={
            lockedReason ?? (data.measure === null ? undefined : t('site.member-post.edit.locked'))
          }
          onLocked={locked}
          onReload={reload}
        />
      </div>
    </>
  );
}
