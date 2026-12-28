import { useQuery } from '@tanstack/react-query';
import { type RefObject } from 'react';
import type { ReactNode } from 'react';
import { useMe } from '../../admin/auth/AuthProvider.tsx';
import { describeAuthError } from '../../admin/auth/errors.ts';
import { TextLink } from '../../admin/Button.tsx';
import { Notice } from '../../admin/Notice.tsx';
import { ErrorState, PageHeader } from '../../admin/parts.tsx';
import { POLICY_DOCUMENTS_PATH, TERMS_DOCUMENTS_PATH } from '../../admin/site/site-api.ts';
import { StatusBadge, type Tone } from '../../admin/StatusBadge.tsx';
import { isReauthRequired } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import {
  type AdminComment,
  type AdminCommentStatus,
  COMMENT_FLAG_REASONS,
  type GuestStatus,
  useCommentAdminApi,
} from './api.ts';
import { useCommentAdminT } from './messages/index.ts';

type Translate = ReturnType<typeof useCommentAdminT>;

const STATUS_TONE: Record<AdminCommentStatus, Tone> = {
  PENDING: 'warning',
  PUBLISHED: 'success',
  HIDDEN: 'neutral',
  DELETED: 'neutral',
};

/** 비회원 댓글이 막혀 있는지. 화면은 주 조회와 함께 기다렸다가 그린다(늦게 나타나 아래의 버튼을 밀지 않게) */
export function useGuestStatusQuery(url: string) {
  const api = useCommentAdminApi();
  return useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => api.guestStatus(url, { signal }),
    retry: false,
  });
}

/**
 * 비회원 댓글을 켰는데 그것을 다루는 이용약관이나 개인정보 처리방침이 시행 중이 아니라 받지 않는다는 안내. 두 문서는 최고관리자만
 * 시행하므로 링크는 최고관리자에게만 둔다. 막혀 있지 않거나 받지 못했으면 아무것도 그리지 않는다. 회원이 없는 사이트의
 * 이용약관에는 비회원 댓글의 조항이 따로 없어 시행하라고만 알린다.
 */
export function GuestBlockedNotice({ status }: { status: GuestStatus | undefined }) {
  const t = useCommentAdminT();
  const me = useMe();
  if (status === undefined || !(status.blockedByTerms || status.blockedByPrivacy)) return null;
  return (
    <div className="mb-6 flex max-w-3xl flex-col gap-3" data-kasl-guest-comments-blocked="">
      {status.blockedByTerms && (
        <Notice
          tone="warning"
          actions={
            me.superAdmin ? (
              <TextLink to={TERMS_DOCUMENTS_PATH}>{t('kasl.comments.guestBlocked.link')}</TextLink>
            ) : undefined
          }
        >
          {t(
            status.guestsOnly
              ? 'kasl.comments.guestBlocked.guestsOnly'
              : 'kasl.comments.guestBlocked',
          )}
        </Notice>
      )}
      {status.blockedByPrivacy && (
        <Notice
          tone="warning"
          actions={
            me.superAdmin ? (
              <TextLink to={POLICY_DOCUMENTS_PATH}>
                {t('kasl.comments.guestBlocked.privacy.link')}
              </TextLink>
            ) : undefined
          }
        >
          {t('kasl.comments.guestBlocked.privacy')}
        </Notice>
      )}
    </div>
  );
}

const isStatus = (value: string): value is AdminCommentStatus => value in STATUS_TONE;

/** 댓글의 상태. 신고 조치와 처리 중인 신고도 함께 보인다. 색만이 아니라 글과 아이콘으로 알린다 (KWCAG 5.4.1) */
export function CommentStatusBadges({ comment }: { comment: AdminComment }) {
  const t = useCommentAdminT();
  return (
    <span className="flex flex-wrap items-center gap-2">
      {isStatus(comment.status) && (
        <StatusBadge tone={STATUS_TONE[comment.status]}>
          {t(`kasl.comments.status.${comment.status}`)}
        </StatusBadge>
      )}
      {comment.reportBlocked && (
        <StatusBadge tone="danger">{t('kasl.comments.state.BLOCKED')}</StatusBadge>
      )}
      {comment.reportRemoved && (
        <StatusBadge tone="danger">{t('kasl.comments.state.REMOVED')}</StatusBadge>
      )}
      {comment.underReport && (
        <StatusBadge tone="warning">{t('kasl.comments.underReport')}</StatusBadge>
      )}
    </span>
  );
}

/** 쓴 사람: 비회원 닉네임, 회원의 지금 닉네임, 운영자 */
export function authorName(comment: AdminComment, t: Translate): string {
  if (comment.authorKind === 'ADMIN') return t('kasl.comments.author.ADMIN');
  if (comment.authorKind === 'MEMBER') {
    return comment.authorName === null
      ? t('kasl.comments.author.MEMBER.left')
      : t('kasl.comments.author.MEMBER', { name: comment.authorName });
  }
  return t('kasl.comments.author.GUEST', { name: comment.authorName ?? '' });
}

/** 댓글이 달린 글. 제목을 볼 수 없으면 종류의 이름과 번호 */
export function targetName(
  comment: AdminComment,
  t: Translate,
  typeName: (type: string) => string,
): string {
  return comment.title === null
    ? t('kasl.comments.target.private', {
        typeName: typeName(comment.ownerType),
        id: comment.ownerId,
      })
    : comment.title;
}

/** 승인 대기로 보낸 까닭 */
export function flagText(comment: AdminComment, t: Translate): string {
  return comment.flagReasons
    .map((reason) =>
      reason === 'banned-word' && comment.flagWord !== null
        ? t('kasl.comments.flag.banned-word.word', { word: comment.flagWord })
        : isFlag(reason)
          ? t(`kasl.comments.flag.${reason}`)
          : reason,
    )
    .join(', ');
}

const isFlag = (reason: string): reason is (typeof COMMENT_FLAG_REASONS)[number] =>
  (COMMENT_FLAG_REASONS as readonly string[]).includes(reason);

/** 댓글 본문의 줄임. 지운 댓글은 그렇게 알린다 */
export function bodyPreview(comment: AdminComment, t: Translate, max = 80): string {
  if (comment.body === null) return t('kasl.comments.body.deleted');
  return comment.body.length > max ? `${comment.body.slice(0, max)}…` : comment.body;
}

/** 불러오지 못한 화면. 재인증을 취소한 것이면 그렇게 알리고 [다시 시도]로 재인증 창을 다시 띄운다 */
export function QueryFailed({
  title,
  error,
  onRetry,
}: {
  title: string;
  error: unknown;
  onRetry: () => void;
}) {
  const t = useCommentAdminT();
  return (
    <>
      <PageHeader title={title} />
      <ErrorState
        description={
          isReauthRequired(error) ? t('kasl.manage.reauthNeeded') : describeAuthError(error, t)
        }
        onRetry={onRetry}
      />
    </>
  );
}

export function Section({
  id,
  title,
  headingRef,
  children,
}: {
  id: string;
  title: string;
  /** 제목 요소의 ref. 누른 버튼이 사라진 뒤 초점을 옮길 자리다 */
  headingRef?: RefObject<HTMLHeadingElement | null>;
  children: ReactNode;
}) {
  return (
    <section
      aria-labelledby={id}
      className="border-line mb-8 flex flex-col gap-3 border-b pb-8 last:mb-0 last:border-b-0 last:pb-0"
    >
      <h2 ref={headingRef} id={id} className="text-xl font-bold">
        {title}
      </h2>
      {children}
    </section>
  );
}

export function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex flex-wrap gap-x-4">
      <dt className="text-text-muted w-40 shrink-0">{label}</dt>
      <dd className="flex min-w-0 flex-wrap items-center gap-2 wrap-anywhere whitespace-pre-wrap">
        {children}
      </dd>
    </div>
  );
}
