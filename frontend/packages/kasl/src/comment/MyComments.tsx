import { PAGINATION_ARROWS } from '../ui/pagination.tsx';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useId, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router';
import { type ApiClient } from '../api/client.ts';
import { apiKey } from '../api/query.ts';
import { focusByCode, useFocusAfterRender } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { Pagination } from '../headless/Pagination.tsx';
import { formatDateTime } from '../i18n/format.ts';
import { useLocale } from '../i18n/react.tsx';
import { useLocalePathFor } from '../routing/RouterShell.tsx';
import { useMemberTermsUnagreed } from '../site/member-terms.ts';
import {
  MEMBER_COMMENTS_MINE_URL,
  type MyComment,
  createCommentApi,
  myCommentsUrl,
} from './api.ts';
import { EditForm } from './Comments.tsx';
import { DeleteDialog } from './DeleteDialog.tsx';
import { useDiscardGuard } from './discard.ts';
import { ExposureHiddenNote } from './ExposureHiddenNote.tsx';
import { legalBlockBasis } from './legal-block.ts';
import { useCommentT } from './messages/index.ts';
import { BodyText, type CommentClassNames } from './parts.tsx';
import { ToneIcon } from '../ui/Alert.tsx';

/**
 * 내 정보의 "내가 작성한 댓글": 내가 작성한 댓글을 최근 것부터 보이고 하나씩 지운다. 회원 모듈의 내 정보 화면이 모듈 구역
 * (`memberSections`)으로 그린다.
 *
 * - 글의 제목과 링크는 지금 그 글을 볼 수 있을 때만 온다. 아니면(권한을 잃음, 글이 비공개·삭제됨) "볼 수 없는 글에 작성한 댓글"이라고만 적고
 *   "공개"로 표시하지 않는다.
 *   그래도 지울 수는 있다: 자기가 쓴 글을 지우는 일은 그 글을 볼 수 있는지와 관계없다.
 * - 지우기는 확인 대화상자를 거친다. 지운 뒤에는 목록의 제목으로 초점을 옮기고 결과를 알리며 제목 아래에도 글로 남긴다.
 *   지우지 못하면 대화상자를 그대로 두고 까닭을 그 안에 글로 보인다.
 * - 댓글마다 버튼의 이름이 다르다(쓴 시각을 넣는다, KWCAG 6.4.3).
 * - 개인정보 노출로 가린 댓글은 가린 이유를 보이고 여기서 고칠 수 있다. 폼을 닫으면 [수정]으로 초점이 돌아간다. 고친 댓글은 관리자가 확인한 뒤 다시 보인다.
 * - 바뀐 이용약관에 아직 동의하지 않았으면 고칠 수 없어 [수정]을 그리지 않는다. 보고 지우는 것은 그대로 된다.
 */
export function MyComments({
  classNames = {},
  client,
}: {
  classNames?: CommentClassNames;
  client?: ApiClient;
}) {
  const t = useCommentT();
  const locale = useLocale();
  const pathFor = useLocalePathFor();
  const api = useMemo(() => createCommentApi(client), [client]);
  const queryClient = useQueryClient();
  const unagreed = useMemberTermsUnagreed();
  const id = useId();
  const [page, setPage] = useState(1);
  const [deleting, setDeleting] = useState<MyComment | null>(null);
  const [result, setResult] = useState<string | null>(null);
  // 고치기 폼을 연 댓글(개인정보 노출로 가린 댓글만). 고치는 사이 다른 창에서 지워 목록에서 빠져도 폼과 쓴 글이 남게 사본과 자리를 든다
  const [editing, setEditing] = useState<{ comment: MyComment; index: number } | null>(null);
  const title = useRef<HTMLHeadingElement>(null);
  const focusTitle = useRef(false);
  const focusAfterRender = useFocusAfterRender();
  const discard = useDiscardGuard(title);
  const editButtonId = (commentId: number) => `${id}-${commentId}-edit`;
  const mine = useQuery({
    queryKey: apiKey(myCommentsUrl(page)),
    queryFn: () => api.mine(page),
    retry: false,
    placeholderData: (previous) => previous,
  });
  const data = mine.data;
  useLayoutEffect(() => {
    if (focusTitle.current && title.current !== null) {
      focusTitle.current = false;
      focusByCode(title.current);
    }
  }, [data]);
  if (data === undefined) return null;
  // 고치기 폼을 닫으면 폼을 뺀 렌더에서 다시 붙은 그 댓글의 [수정]으로 초점을 돌려보낸다. 없으면 구역 제목으로
  const closeEditor = (commentId: number) => {
    setEditing(null);
    focusAfterRender(() => document.getElementById(editButtonId(commentId)) ?? title.current);
  };
  const items =
    editing === null || data.items.some((one) => one.id === editing.comment.id)
      ? data.items
      : [
          ...data.items.slice(0, editing.index),
          editing.comment,
          ...data.items.slice(editing.index),
        ];
  return (
    <section
      aria-labelledby={`${id}-title`}
      className={classNames.section}
      data-kasl-comment-mine=""
    >
      <h2 id={`${id}-title`} ref={title} tabIndex={-1} className={classNames.sectionTitle}>
        {t('kasl.comment.mine.title')}{' '}
        <span className={classNames.count}>{t('kasl.comment.count', { count: data.total })}</span>
      </h2>
      {unagreed && <p className={classNames.help}>{t('kasl.comment.mine.termsUnagreed')}</p>}
      {result !== null && (
        <p className={classNames.status} data-kasl-comment-result="">
          <ToneIcon tone="success" />
          {result}
        </p>
      )}
      {items.length === 0 ? (
        <p className={classNames.help}>{t('kasl.comment.mine.empty')}</p>
      ) : (
        <ol className={classNames.list}>
          {items.map((comment, index) => {
            const when = formatDateTime(comment.createdAt, locale);
            return (
              <li key={comment.id} className={classNames.item}>
                <article
                  aria-labelledby={`${id}-${comment.id}`}
                  className={classNames.article}
                  data-kasl-comment-mine-item={comment.id}
                  data-kasl-comment={comment.state}
                >
                  <header className={classNames.header}>
                    <span id={`${id}-${comment.id}`} className={classNames.author}>
                      {comment.target === null ? (
                        t('kasl.comment.mine.unavailable')
                      ) : comment.target.locale === '' || comment.target.locale === locale ? (
                        <Link
                          to={pathFor(comment.target.path, comment.target.locale)}
                          className={classNames.link}
                        >
                          {comment.target.title}
                        </Link>
                      ) : (
                        // 다른 언어의 글은 그 언어의 화면으로 새로 연다
                        <a
                          href={pathFor(comment.target.path, comment.target.locale)}
                          hrefLang={comment.target.locale}
                          lang={comment.target.locale}
                          className={classNames.link}
                        >
                          {comment.target.title}
                        </a>
                      )}
                    </span>{' '}
                    {comment.reply && (
                      <span className={classNames.tag}>{t('kasl.comment.mine.reply')}</span>
                    )}{' '}
                    {/* 볼 수 없는 글에 작성한 댓글은 공개로 표시하지 않는다: 글이 없으면 댓글도 보이지 않는다 */}
                    {(comment.target !== null || comment.state !== 'PUBLISHED') && (
                      <span className={classNames.tag}>
                        {comment.state === 'BLOCKED' && legalBlockBasis(comment.blockBasis) !== null
                          ? t('kasl.comment.mine.state.LEGAL')
                          : t(
                              `kasl.comment.mine.state.${comment.state as 'PUBLISHED' | 'PENDING' | 'HIDDEN' | 'BLOCKED'}`,
                            )}
                      </span>
                    )}{' '}
                    <time dateTime={comment.createdAt} className={classNames.time}>
                      {when}
                    </time>
                    {comment.edited && (
                      <span className={classNames.tag}> {t('kasl.comment.edited')}</span>
                    )}
                  </header>
                  {comment.exposureHidden !== null && (
                    <ExposureHiddenNote notice={comment.exposureHidden} classNames={classNames} />
                  )}
                  <BodyText text={comment.body} className={classNames.body} />
                  {editing?.comment.id === comment.id && (
                    <EditForm
                      comment={comment}
                      member
                      api={api}
                      maxLength={data.maxLength}
                      classNames={classNames}
                      onReload={async () => {
                        const fresh = await mine.refetch({ throwOnError: true });
                        return fresh.data?.items.find((one) => one.id === comment.id) ?? null;
                      }}
                      onDone={() => {
                        closeEditor(comment.id);
                        const done = t('kasl.comment.result.editHidden');
                        setResult(done);
                        announce(done);
                        void queryClient.invalidateQueries({
                          queryKey: [MEMBER_COMMENTS_MINE_URL],
                        });
                      }}
                      draft={{ guard: discard, place: 'edit' }}
                      onCancel={() => {
                        closeEditor(comment.id);
                      }}
                    />
                  )}
                  <footer className={classNames.footer}>
                    {!unagreed &&
                      comment.exposureHidden !== null &&
                      editing?.comment.id !== comment.id && (
                        <button
                          type="button"
                          id={editButtonId(comment.id)}
                          className={classNames.actionButton}
                          onClick={() => {
                            discard.confirm(() => {
                              setResult(null);
                              setEditing({ comment, index });
                            });
                          }}
                        >
                          {t('kasl.comment.mine.edit', { when })}
                        </button>
                      )}
                    <button
                      type="button"
                      className={classNames.actionButton}
                      onClick={() => {
                        setDeleting(comment);
                      }}
                    >
                      {t('kasl.comment.mine.delete', { when })}
                    </button>
                  </footer>
                </article>
              </li>
            );
          })}
        </ol>
      )}
      <Pagination
        page={data.page}
        pageCount={data.pageCount}
        label={t('kasl.comment.mine.pageLabel')}
        onPageChange={(next) => {
          discard.confirm(() => {
            setPage(next);
            setEditing(null);
            focusTitle.current = true;
            announce(t('kasl.comment.mine.pageAnnounce', { page: next }));
          });
        }}
        {...PAGINATION_ARROWS}
        {...(classNames.pagination === undefined ? {} : { classNames: classNames.pagination })}
      />
      {deleting !== null && (
        <DeleteDialog
          remove={() => api.deleteMember(deleting.id)}
          onDeleted={() => {
            // 고치던 댓글을 지웠으면 수정 폼도 닫는다: 남겨 두면 지운 댓글이 사본으로 다시 그려진다
            setEditing((current) => (current?.comment.id === deleting.id ? null : current));
            setDeleting(null);
            focusTitle.current = true;
            // 쪽마다 키가 다르다(`[경로, 쿼리]`): 경로로 모두 다시 읽는다
            void queryClient
              .invalidateQueries({ queryKey: [MEMBER_COMMENTS_MINE_URL] })
              .then(() => {
                const done = t('kasl.comment.result.deleted');
                setResult(done);
                announce(done);
              });
          }}
          onCancel={() => {
            setDeleting(null);
          }}
          classNames={classNames}
        />
      )}
    </section>
  );
}
