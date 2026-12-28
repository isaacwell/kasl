import {
  ErrorState,
  LinkButton,
  LoadingState,
  PageHeader,
  PreviewFrame,
} from '@isaacwell/kasl/admin';
import { apiKey } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router';
import { i18n } from '../../../i18n.ts';
// 공개 상세 화면이 그리는 것과 같은 부품이다. 기능의 공개 진입 파일이 내보낸 것만 쓴다
import { ExamplePostArticle } from '../index.ts';
import {
  EXAMPLE_POSTS_PATH,
  examplePostPath,
  examplePostPreviewUrl,
  examplePostUrl,
  useExamplePostApi,
} from './api.ts';

/**
 * 견본 게시물 미리보기 (`/preview/example-post/:id`). 공개되지 않은 글도 관리자 화면 안에서만 본다.
 * 데이터는 미리보기 API(공개 상세와 같은 모양)에서 받는다. 띠에 적을 공개 상태는 관리자 상세에서 읽는다.
 *
 * 내용은 이 기능의 **공개 상세 부품**(`../index.ts`의 `ExamplePostArticle`)으로 그린다: 방문자가 볼 제목 구조와 본문 그대로다.
 * 색은 관리자 화면의 토큰으로 보인다(공개 화면의 토큰과 이름이 같은 것만 쓴다).
 */
export function ExamplePostPreviewPage() {
  const t = useT(i18n);
  const api = useExamplePostApi();
  const id = Number(useParams()['id']);
  const preview = useQuery({
    queryKey: apiKey(examplePostPreviewUrl(id)),
    queryFn: ({ signal }) => api.preview(id, { signal }),
  });
  const post = useQuery({
    queryKey: apiKey(examplePostUrl(id)),
    queryFn: ({ signal }) => api.get(id, { signal }),
  });

  if (preview.isPending) return <LoadingState />;
  if (preview.isError) {
    return (
      <>
        <PageHeader
          title={t('site.example-post.preview')}
          actions={
            <LinkButton to={EXAMPLE_POSTS_PATH}>{t('site.example-post.backToList')}</LinkButton>
          }
        />
        <ErrorState error={preview.error} onRetry={() => void preview.refetch()} />
      </>
    );
  }
  return (
    <PreviewFrame
      editTo={examplePostPath(id)}
      status={post.data?.status}
      onRefresh={() => {
        void preview.refetch();
        void post.refetch();
      }}
    >
      <ExamplePostArticle post={preview.data} />
    </PreviewFrame>
  );
}
