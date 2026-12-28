import { useBoardAdminT } from './messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router';
import { PreviewFrame } from '../../admin/content/PreviewFrame.tsx';
import { ErrorState, LoadingState, PageHeader } from '../../admin/parts.tsx';
import { apiKey } from '../../api/query.ts';
// 공개 상세 화면이 그리는 것과 같은 부품이다
import { BoardPostArticle } from '../BoardPublic.tsx';
import {
  BOARD_POSTS_PATH,
  boardPostAdminPath,
  boardPostAdminUrl,
  boardPostPreviewUrl,
  useBoardAdminApi,
} from './api.ts';

const ARTICLE = {
  header: 'border-line mb-4 flex flex-col gap-1 border-b pb-4',
  title: 'text-2xl font-bold',
  lead: 'text-text-muted',
  badge: 'font-bold',
  attachments: 'border-line mt-4 border-t pt-4',
  attachmentsTitle: 'mb-2 text-lg font-bold',
  attachmentList: 'flex flex-col gap-1',
  link: 'text-link underline',
};

/**
 * 게시글 미리보기 (`/preview/board-post/:id`). 공개되지 않은 글도 관리자 화면 안에서만 본다.
 * 내용은 공개 상세와 같은 부품(`BoardPostArticle`)으로 그린다: 방문자가 볼 제목 구조와 본문 그대로다.
 */
export function BoardPostPreviewPage() {
  const t = useBoardAdminT();
  const api = useBoardAdminApi();
  const id = Number(useParams()['id']);
  const preview = useQuery({
    queryKey: apiKey(boardPostPreviewUrl(id)),
    queryFn: ({ signal }) => api.previewPost(id, { signal }),
  });
  const post = useQuery({
    queryKey: apiKey(boardPostAdminUrl(id)),
    queryFn: ({ signal }) => api.post(id, { signal }),
  });

  if (preview.isPending) return <LoadingState />;
  if (preview.isError) {
    return (
      <>
        <PageHeader
          title={t('kasl.board.post.preview')}
          parent={{ to: BOARD_POSTS_PATH, label: t('kasl.board.post.title') }}
        />
        <ErrorState error={preview.error} onRetry={() => void preview.refetch()} />
      </>
    );
  }
  return (
    <PreviewFrame
      editTo={boardPostAdminPath(id)}
      status={post.data?.status}
      onRefresh={() => {
        void preview.refetch();
        void post.refetch();
      }}
    >
      <BoardPostArticle post={preview.data} classNames={ARTICLE} />
    </PreviewFrame>
  );
}
