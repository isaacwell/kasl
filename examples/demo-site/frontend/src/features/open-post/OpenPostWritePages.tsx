import {
  api,
  apiKey,
  apiQuery,
  fieldErrorsFromApi,
  hasProblemCode,
  isApiError,
  isSessionEnded,
} from '@isaacwell/kasl/api';
import {
  type FormErrors,
  NewWindowLink,
  focusByCode,
  unplacedFieldErrorText,
  useField,
  useForm,
  useT,
} from '@isaacwell/kasl/headless';
import {
  MEMBER_LOGIN_PATH,
  MemberBodyField,
  type MemberBodyFieldHandle,
  MemberImageField,
  type MemberImageFieldHandle,
  isMemberBodyError,
  isWriterChanged,
  useMemberLoginRedirect,
  useMemberTermsUnagreed,
} from '@isaacwell/kasl/member';
import { memberClassNames } from '@isaacwell/kasl/member/site';
import { IllegalFilmingNotice } from '@isaacwell/kasl/moderation';
import { useLeaveConfirm, useLocalePath, useNavigateWithNotice } from '@isaacwell/kasl/site';
import {
  ExposureHiddenNotice,
  ExposureWarning,
  LoadFailed,
  Loading,
  NotFoundPage,
  PageTitle,
  alertClass,
  fieldClassNames,
  fieldErrorClass,
  inputClass,
  isNotFound,
  primaryButtonClass,
  standaloneLinkClass,
  subtleButtonClass,
  useExposureWarning,
} from '@isaacwell/kasl/site-ui';
import { FieldErrorIcon, ToneIcon } from '@isaacwell/kasl/ui';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { Link, Navigate, useParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import { TermsUnagreed } from './OpenPostMinePages.tsx';
import {
  MEMBER_OPEN_POSTS_URL,
  MY_OPEN_POSTS_PATH,
  MY_OPEN_POSTS_URL,
  type OpenPostMine,
  type OpenPostMineList,
  type OpenPostRequest,
  PUBLIC_OPEN_POSTS_URL,
  memberOpenPostUrl,
  myOpenPostPath,
  myOpenPostUrl,
  myOpenPostsUrl,
  publicOpenPostUrl,
} from './api.ts';

/*
 * 등록(`/open-posts/new`)과 수정(`/open-posts/mine/:id/edit`) 화면. 폼은 하나를 함께 사용한다.
 * 폼을 표시하기 전에 로그인과 약관 동의를 확인하고, 표시한 뒤에는 로그인이 끝나거나 다시 조회하지 못해도 폼을 없애지 않는다(작성하던 글을 잃는다).
 */

/** 회원 영역의 조회: 401이면 다시 호출하지 않고 바로 로그인 화면으로 보낸다 */
const MEMBER_QUERY = { retry: false, staleTime: 0 } as const;

/** 제목의 글자 수 한도. 서버의 `OpenPostRequest`와 같다 */
const TITLE_MAX = 100;

/** 수정하는 사이 조치되었거나 숨겨진 글: 서버의 409 */
const LOCKED = 'open-post-locked';

interface PostValues {
  title: string;
}

/**
 * 글의 폼: 제목, 대표 이미지, 내용. 본문 밖의 이미지는 `MemberImageField`가 업로드와 이미지 설명을 함께 받는다. 두 입력란의 값은 입력란이
 * 갖고 있고 저장할 때 `read()`로 꺼낸다. 저장하면 내 글의 화면으로 이동한다.
 */
function PostForm({
  post,
  onReload,
}: {
  post: OpenPostMine | null;
  /** 최신 글을 다시 조회해 폼을 새로 시작한다. 수정 화면만 전달한다 */
  onReload?: () => Promise<void>;
}) {
  const t = useT(i18n);
  const to = useLocalePath();
  const navigateWithNotice = useNavigateWithNotice();
  const queryClient = useQueryClient();
  const exposure = useExposureWarning();
  // 폼이 시작한 글. 뒤에서 다시 조회해도 바꾸지 않는다: 확인하지 못한 수정을 덮어쓰지 않는다
  const [initial] = useState(post);
  const cover = useRef<MemberImageFieldHandle>(null);
  const body = useRef<MemberBodyFieldHandle>(null);
  const [changed, setChanged] = useState(false);
  const [bodyError, setBodyError] = useState<unknown>(null);
  const form = useForm<PostValues>({
    initialValues: { title: initial?.title ?? '' },
    validate: (values): FormErrors<PostValues> => {
      const over = values.title.trim().length - TITLE_MAX;
      if (values.title.trim() !== '' && over <= 0) return {};
      return {
        title:
          over > 0
            ? t('site.open-post.error.titleTooLong', { max: TITLE_MAX, over })
            : t('site.open-post.error.title'),
      };
    },
    // 제목에 오류가 있을 때 나머지 입력란의 오류도 함께 표시한다
    checkBody: () => {
      const coverReady = cover.current?.check() ?? true;
      const bodyReady = body.current?.check() ?? true;
      return coverReady && bodyReady;
    },
    onSubmit: async (values) => {
      setBodyError(null);
      setReloadFailed(false);
      const image = cover.current?.read() ?? null;
      if (image === null) {
        // 대표 이미지 입력란이 이유를 표시하고 초점을 옮겼다. 본문의 오류도 함께 표시한다
        body.current?.check();
        return {};
      }
      const content = body.current?.read() ?? null;
      if (content === null) return {};
      const request: OpenPostRequest = {
        title: values.title.trim(),
        cover: image.image,
        body: content,
        version:
          initial === null ? null : (body.current?.baseVersion(initial.version) ?? initial.version),
      };
      try {
        const saved =
          initial === null
            ? await api.post<OpenPostMine>(MEMBER_OPEN_POSTS_URL, request, exposure.options())
            : await api.put<OpenPostMine>(
                memberOpenPostUrl(initial.id),
                request,
                exposure.options(),
              );
        exposure.clear();
        body.current?.saved();
        queryClient.setQueryData(apiKey(myOpenPostUrl(saved.id)), saved);
        await queryClient.invalidateQueries({ queryKey: [MY_OPEN_POSTS_URL] });
        await queryClient.invalidateQueries({ queryKey: [PUBLIC_OPEN_POSTS_URL] });
        queryClient.removeQueries({ queryKey: [publicOpenPostUrl(saved.id)] });
        allowNext();
        await navigateWithNotice(
          to(myOpenPostPath(saved.id)),
          t(
            initial === null
              ? 'site.open-post.created'
              : saved.hiddenNotice !== null
                ? 'site.open-post.edited.hidden'
                : 'site.open-post.edited',
          ),
        );
      } catch (error) {
        if (exposure.warned(error)) return {};
        if (isMemberBodyError(error)) {
          setBodyError(error);
          body.current?.focus();
          return {};
        }
        const errors = fieldErrorsFromApi<PostValues>(error);
        if (errors === undefined) throw error;
        return errors;
      }
      return undefined;
    },
  });
  const { allowNext } = useLeaveConfirm(
    form.values.title !== (initial?.title ?? '') || changed,
    t(initial === null ? 'site.open-post.write.leave' : 'site.open-post.edit.leave'),
    { keptAfterSession: true },
  );
  const { inputRef: titleRef, error: titleError } = form.field('title');
  const titleField = useField({ error: titleError, required: true });
  const failure = form.submitError;
  const [reloadFailed, setReloadFailed] = useState(false);
  const failureText = useFailureText(failure);
  const message = reloadFailed ? t('site.open-post.conflict.reloadFailed') : failureText;
  return (
    <>
      {/* 불법촬영물 등을 올리면 삭제·차단되고 처벌받을 수 있다는 사전 안내 (유통방지 고시 제8조) */}
      <div className="mb-6 max-w-3xl">
        <IllegalFilmingNotice classNames={memberClassNames} />
      </div>
      <p className="mb-6 max-w-3xl" data-site-open-post-public="">
        {t(initial === null ? 'site.open-post.write.public' : 'site.open-post.edit.public')}
      </p>
      <form noValidate className={fieldClassNames.form} onSubmit={form.handleSubmit}>
        <div className={`${fieldClassNames.field} max-w-none`}>
          <label {...titleField.labelProps} className={fieldClassNames.label}>
            {t('site.open-post.field.title')}
            <span className={fieldClassNames.required}>{` (${t('site.open-post.required')})`}</span>
          </label>
          <input
            {...titleField.controlProps}
            ref={titleRef}
            type="text"
            name="title"
            autoComplete="off"
            value={form.values.title}
            className={inputClass}
            onChange={(event) => {
              form.setValue('title', event.target.value);
            }}
          />
          {titleError !== undefined && (
            <p {...titleField.errorProps} className={fieldErrorClass}>
              <FieldErrorIcon />
              {titleError}
            </p>
          )}
        </div>
        {/* 회원에게 허용한 이미지 슬롯은 `content`다(`kasl.member.upload.slots`) */}
        <MemberImageField
          label={t('site.open-post.field.cover')}
          slot="content"
          initialValue={initial?.editCover}
          handleRef={cover}
          onChange={() => {
            setChanged(true);
          }}
        />
        <MemberBodyField
          label={t('site.open-post.field.body')}
          required
          initialValue={initial?.editBody}
          version={initial?.version}
          saveError={bodyError}
          handleRef={body}
          onChange={() => {
            setChanged(true);
            setBodyError(null);
          }}
          draftTitle={form.values.title}
          onRestoreTitle={(title) => {
            form.setValue('title', title);
          }}
        />
        <ExposureWarning
          state={exposure}
          onFix={() => {
            body.current?.focus();
          }}
        />
        <p role="alert" className={message === null ? undefined : alertClass}>
          {message !== null && <ToneIcon tone="danger" />}
          {message !== null && (
            <span>
              {message}
              {isSessionEnded(failure) && (
                <>
                  {' '}
                  {/* 이 창에서 로그인 화면을 열면 작성하던 글을 떠난다 */}
                  <NewWindowLink href={to(MEMBER_LOGIN_PATH)} className={standaloneLinkClass}>
                    {t('site.open-post.error.signedOut.login')}
                  </NewWindowLink>
                </>
              )}
            </span>
          )}
        </p>
        {onReload !== undefined && hasProblemCode(failure, 'conflict') && (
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
              {t('site.open-post.conflict.reload')}
            </button>
          </p>
        )}
        <p className="flex flex-wrap gap-2">
          <Link
            to={to(initial === null ? MY_OPEN_POSTS_PATH : myOpenPostPath(initial.id))}
            className={subtleButtonClass}
          >
            {t('site.open-post.cancel')}
          </Link>
          <button type="submit" className={primaryButtonClass}>
            {t(initial === null ? 'site.open-post.write.submit' : 'site.open-post.edit.submit')}
          </button>
        </p>
      </form>
    </>
  );
}

/** 저장하지 못한 이유. 서버가 이유를 주면 그대로 표시하고, 입력한 내용이 어떻게 되었는지를 덧붙인다 */
function useFailureText(error: unknown): string | null {
  const t = useT(i18n);
  if (error === null || error === undefined) return null;
  if (isSessionEnded(error)) return t('site.open-post.error.signedOut');
  if (isWriterChanged(error)) return t('site.open-post.error.writerChanged');
  const field = unplacedFieldErrorText(error);
  if (field !== null) return field;
  if (
    !isApiError(error) ||
    error.detail === undefined ||
    error.kind === 'server' ||
    error.kind === 'network'
  ) {
    return t('site.open-post.error.save');
  }
  const next = hasProblemCode(error, LOCKED)
    ? 'site.open-post.error.locked'
    : hasProblemCode(error, 'conflict')
      ? 'site.open-post.error.conflict'
      : 'site.open-post.error.kept';
  return `${error.detail} ${t(next)}`;
}

/** 등록 화면 (`/open-posts/new`). 등록하면 바로 공개된다는 것을 입력하기 전에 안내한다 */
export function OpenPostWritePage() {
  const t = useT(i18n);
  const unagreed = useMemberTermsUnagreed();
  const [started, setStarted] = useState(false);
  // 로그인했는지는 내 글을 조회할 수 있는지로 확인한다
  const access = useQuery({
    ...apiQuery<OpenPostMineList>(myOpenPostsUrl(1)),
    ...MEMBER_QUERY,
    enabled: !started,
  });
  if (!started && !unagreed && access.isSuccess && access.isFetchedAfterMount) setStarted(true);
  const redirecting = useMemberLoginRedirect(started ? null : access.error);
  if (!started) {
    if (redirecting) return <Loading />;
    if (access.isError && !access.isFetching) {
      return <LoadFailed onRetry={() => void access.refetch()} />;
    }
    if (!unagreed) return <Loading />;
  }
  return (
    <>
      <PageTitle>{t('site.open-post.write.title')}</PageTitle>
      {started ? <PostForm post={null} /> : <TermsUnagreed />}
    </>
  );
}

/** 수정 화면 (`/open-posts/mine/:id/edit`). 조치된 글은 수정할 수 없으므로 조치를 안내하는 내 글 화면으로 보낸다 */
export function OpenPostEditPage() {
  const { id } = useParams();
  return <Edit key={id} id={id} />;
}

function Edit({ id }: { id: string | undefined }) {
  const t = useT(i18n);
  const to = useLocalePath();
  const unagreed = useMemberTermsUnagreed();
  const [started, setStarted] = useState(false);
  // 폼을 새로 시작한 횟수([최신 내용 다시 불러오기]). 폼의 키라 바뀌면 최신 글로 채운다
  const [restarts, setRestarts] = useState(0);
  const formRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    // 누른 버튼이 사라지므로 초점을 제목 입력란으로 옮긴다
    if (restarts === 0) return;
    const first = formRef.current?.querySelector<HTMLElement>('input[name="title"]');
    if (first !== null && first !== undefined) focusByCode(first);
  }, [restarts]);
  const post = useQuery({
    ...apiQuery<OpenPostMine>(myOpenPostUrl(id)),
    ...MEMBER_QUERY,
    enabled: !started,
  });
  const data = post.data;
  // 앞 화면이 조회해 둔 글이 아니라 지금 조회한 글로 시작한다: 옛 버전으로 시작하면 저장할 때 거부된다
  const ready = post.isSuccess && post.isFetchedAfterMount;
  if (!started && !unagreed && ready && post.data.measure === null) setStarted(true);
  const redirecting = useMemberLoginRedirect(started ? null : post.error);
  if (!started || data === undefined) {
    if (redirecting || post.isFetching) return <Loading />;
    if (post.isError) {
      return isNotFound(post.error) ? (
        <NotFoundPage />
      ) : (
        <LoadFailed onRetry={() => void post.refetch()} />
      );
    }
    if (data !== undefined && data.measure !== null) {
      return <Navigate to={to(myOpenPostPath(data.id))} replace />;
    }
    if (!unagreed) return <Loading />;
  }
  const reload = async () => {
    await post.refetch({ throwOnError: true });
    setRestarts((count) => count + 1);
  };
  return (
    <>
      <PageTitle>{t('site.open-post.edit.title')}</PageTitle>
      {data !== undefined && data.hiddenNotice !== null && (
        <ExposureHiddenNotice
          found={data.hiddenNotice.found}
          authorEdited={data.hiddenNotice.authorEditedAt !== null}
        />
      )}
      {/* 다시 불러온 결과의 알림 자리: 항상 두어야 화면 낭독기가 바뀐 글을 읽는다 */}
      <p role="status" className={restarts === 0 ? undefined : 'mb-4'}>
        {restarts === 0 ? '' : t('site.open-post.conflict.reloaded')}
      </p>
      {started && data !== undefined ? (
        <div ref={formRef}>
          <PostForm key={restarts} post={data} onReload={reload} />
        </div>
      ) : (
        <TermsUnagreed />
      )}
    </>
  );
}
