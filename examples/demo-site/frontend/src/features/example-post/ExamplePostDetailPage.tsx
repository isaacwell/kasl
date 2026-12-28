import { apiQuery, isLoadFailed } from '@isaacwell/kasl/api';
import { useT } from '@isaacwell/kasl/headless';
import { ContentEnd, useApiUrl, useLocalePath } from '@isaacwell/kasl/site';
import { useQuery } from '@tanstack/react-query';
import { Link, useParams } from 'react-router';
import { i18n } from '../../i18n.ts';
import {
  LoadFailed,
  Loading,
  NotFoundPage,
  TagList,
  isNotFound,
  standaloneLinkClass,
} from '@isaacwell/kasl/site-ui';
import { EXAMPLE_POSTS_PATH, examplePostTagPath, examplePostUrl } from './api.ts';
import { ExamplePostArticle } from './ExamplePostArticle.tsx';
import type { ExamplePostView } from './types.ts';

/**
 * 견본 게시물 상세 (`/example-posts/:id`, 데이터 페이지).
 * 처음 들어올 때는 서버가 첫 HTML에 넣은 초기 데이터를 그대로 쓰고(API를 다시 부르지 않는다),
 * 화면 안에서 이동해 올 때는 공개 API를 부른다. 없는 글·공개가 아닌 글은 404 화면이다.
 * 본문 뒤에는 댓글이 온다(선택 모듈 `kasl-comment`, 백엔드의 `ExamplePostComments`).
 */
export function ExamplePostDetailPage() {
  const t = useT(i18n);
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const { id } = useParams();
  const post = useQuery(apiQuery<ExamplePostView>(apiUrl(examplePostUrl(id))));

  if (post.isPending) return <Loading />;
  // 다시 받기에 실패해도 글 뒤에서 쓰던 댓글을 지우지 않는다
  if (isLoadFailed(post)) {
    return isNotFound(post.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void post.refetch()} />
    );
  }
  return (
    <>
      <ExamplePostArticle post={post.data} />
      {/* 글의 태그: 태그마다 태그별 목록으로 간다 */}
      <TagList tags={post.data.tags} hrefOf={(tag) => to(examplePostTagPath(tag))} />
      {/* 본문 뒤의 자리: 댓글 모듈(`comment()`)이 이 글의 댓글을 그린다. 댓글은 첫 HTML에 넣지 않는다 */}
      <ContentEnd type="example-post" id={post.data.id} />
      <p className="mt-8">
        <Link to={to(EXAMPLE_POSTS_PATH)} className={standaloneLinkClass}>
          {t('site.example-post.public.backToList')}
        </Link>
      </p>
    </>
  );
}
