import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { apiKey } from '../../api/query.ts';
import type { RequestedDescriptionPost } from '../../api/types.ts';
import { TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { useTranslationTypes } from '../extensions.tsx';
import { usePagingState } from '../paging.ts';
import { EmptyState, ErrorState, LoadingState, PageHeader } from '../parts.tsx';
import { pageOf } from './paged-rows.ts';
import { IMAGE_DESCRIPTIONS_URL, useReviewApi } from './review-api.ts';

/**
 * 설명을 기다리는 이미지 (`/image-descriptions`, 로그인한 관리자 누구나). 대시보드의 할 일에서 연다.
 *
 * 이미지를 보고 설명을 쓰기 어려운 관리자가 "다른 관리자가 입력"으로 저장한 글을 모은다. 메뉴의 수정 권한이 있는 종류의 글만
 * 서버가 준다. 제목을 누르면 그 글의 편집 화면으로 간다. 편집 화면의 주소를 모르는 종류(번역 만들기를 붙이지 않은 종류)는 제목만
 * 보인다. 설명은 여기서 입력하지 않는다: 글의 내용을 함께 봐야 알맞은 설명을 쓸 수 있다.
 */
export function ImageDescriptionRequestsPage() {
  const t = useKaslAdminT();
  const api = useReviewApi();
  const translationTypes = useTranslationTypes();
  const paging = usePagingState();
  const posts = useQuery({
    queryKey: apiKey(IMAGE_DESCRIPTIONS_URL),
    queryFn: ({ signal }) => api.requestedDescriptions(signal),
  });

  const header = (
    <PageHeader
      title={t('kasl.imageRequests.title')}
      description={t('kasl.imageRequests.description')}
    />
  );
  if (posts.isPending) return <LoadingState />;
  if (posts.isError) {
    return (
      <>
        {header}
        <ErrorState onRetry={() => void posts.refetch()} />
      </>
    );
  }
  const titleOf = (post: RequestedDescriptionPost) =>
    post.title === ''
      ? t('kasl.imageRequests.untitled', { typeName: post.typeName, id: post.id })
      : post.title;
  return (
    <>
      {header}
      {posts.data.length === 0 ? (
        <EmptyState title={t('kasl.imageRequests.empty')} />
      ) : (
        <DataTable<RequestedDescriptionPost>
          caption={t('kasl.imageRequests.title')}
          summary={t('kasl.imageRequests.summary', { total: posts.data.length })}
          columns={[
            {
              id: 'title',
              header: t('kasl.imageRequests.column.title'),
              rowHeader: true,
              cell: (post) => {
                const editPath = translationTypes
                  .find((type) => type.type === post.type)
                  ?.editPath(post.id);
                return editPath === undefined ? (
                  titleOf(post)
                ) : (
                  <TextLink to={editPath}>{titleOf(post)}</TextLink>
                );
              },
            },
            {
              id: 'type',
              header: t('kasl.imageRequests.column.type'),
              nowrap: true,
              cell: (post) => post.typeName,
            },
            {
              id: 'images',
              header: t('kasl.imageRequests.column.images'),
              nowrap: true,
              cell: (post) => t('kasl.imageRequests.images', { count: post.imageCount }),
            },
          ]}
          {...pageOf(paging, posts.data)}
          getRowId={(post) => `${post.type}-${String(post.id)}`}
          getRowName={titleOf}
        />
      )}
    </>
  );
}
