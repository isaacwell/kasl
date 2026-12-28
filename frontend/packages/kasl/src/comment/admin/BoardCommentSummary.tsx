import { useQuery } from '@tanstack/react-query';
import { useAuth, useCan } from '../../admin/auth/AuthProvider.tsx';
import { TextLink } from '../../admin/Button.tsx';
import type { BoardCommentSummaryProps } from '../../admin/extensions.tsx';
import { apiKey } from '../../api/query.ts';
import { COMMENT_SETTINGS_MENU, COMMENT_SETTINGS_PATH, boardCommentSummaryUrl } from './api.ts';
import type { BoardCommentSummaryView } from './api.ts';
import { useCommentAdminT } from './messages/index.ts';

/**
 * 게시판 편집 화면의 "이 게시판의 댓글" 줄: 그 게시판에 지금 적용되는 댓글 설정의 요약과 댓글 설정 화면으로 가는 링크.
 * 요약은 게시판 설정의 보기 권한으로 읽는다(`GET /api/admin/comment-settings/boards/{id}`). 댓글 설정 메뉴의 보기 권한이
 * 없으면 링크 없이 글만 보인다. 읽지 못하면 아무것도 그리지 않는다(게시판 편집을 막지 않는다).
 */
export function BoardCommentSummary({ boardId }: BoardCommentSummaryProps) {
  const t = useCommentAdminT();
  const { client } = useAuth();
  const canOpenSettings = useCan(`${COMMENT_SETTINGS_MENU}:VIEW`);
  const url = boardCommentSummaryUrl(boardId);
  const summary = useQuery({
    queryKey: apiKey(url),
    queryFn: ({ signal }) => client.get<BoardCommentSummaryView>(url, { signal }),
    retry: false,
  });
  if (!summary.isSuccess) return null;
  const { audience, memberReview, guestReview } = summary.data;
  const parts = [
    t('kasl.commentSettings.boardSummary.audience', {
      audience: t(`kasl.commentSettings.audience.${audience}`),
    }),
  ];
  if (audience === 'MEMBERS' || audience === 'BOTH') {
    parts.push(
      t('kasl.commentSettings.boardSummary.review', {
        who: t('kasl.commentSettings.field.memberReview'),
        review: t(`kasl.commentSettings.review.${memberReview}`),
      }),
    );
  }
  if (audience === 'GUESTS' || audience === 'BOTH') {
    parts.push(
      t('kasl.commentSettings.boardSummary.review', {
        who: t('kasl.commentSettings.field.guestReview'),
        review: t(`kasl.commentSettings.review.${guestReview}`),
      }),
    );
  }
  return (
    <p className="flex flex-wrap items-baseline gap-x-2 gap-y-1" data-kasl-board-comments="">
      <span className="font-medium">{t('kasl.commentSettings.boardSummary.label')}</span>
      <span>{parts.join(' · ')}</span>
      {canOpenSettings && (
        <TextLink to={COMMENT_SETTINGS_PATH}>
          {t('kasl.commentSettings.boardSummary.change')}
        </TextLink>
      )}
    </p>
  );
}
