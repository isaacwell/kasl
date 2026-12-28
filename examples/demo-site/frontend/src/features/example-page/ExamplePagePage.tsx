import { apiQuery } from '@isaacwell/kasl/api';
import { useApiUrl } from '@isaacwell/kasl/site';
import { useQuery } from '@tanstack/react-query';
import {
  LoadFailed,
  Loading,
  NotFoundPage,
  PageTitle,
  Prose,
  isNotFound,
} from '@isaacwell/kasl/site-ui';
import { EXAMPLE_PAGE_URL } from './api.ts';
import type { ExamplePageView } from './types.ts';

/**
 * 견본 페이지 (`/example-page`, 데이터 페이지). 관리자가 고치는 페이지 하나다.
 * 언어마다 언어판이 하나씩이라, 그 언어판을 아직 저장하지 않았으면 그 언어의 주소는 404다(서버의 첫 HTML도 404로 답한다).
 */
export function ExamplePagePage() {
  const apiUrl = useApiUrl();
  const page = useQuery(apiQuery<ExamplePageView>(apiUrl(EXAMPLE_PAGE_URL)));

  if (page.isPending) return <Loading />;
  if (page.isError) {
    return isNotFound(page.error) ? (
      <NotFoundPage />
    ) : (
      <LoadFailed onRetry={() => void page.refetch()} />
    );
  }
  return (
    <article>
      <PageTitle>{page.data.title}</PageTitle>
      <Prose html={page.data.renderedHtml} />
    </article>
  );
}
