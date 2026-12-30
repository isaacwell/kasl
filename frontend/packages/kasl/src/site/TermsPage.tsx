import { useQuery } from '@tanstack/react-query';
import { isApiError } from '../api/errors.ts';
import { apiQuery } from '../api/query.ts';
import type { PublicTermsView } from '../api/types.ts';
import { useApiUrl } from '../routing/RouterShell.tsx';
import { PolicyCurrentView } from './policy-public.tsx';
import { TERMS, TERMS_URL, type TermsOptions } from './Terms.tsx';

/** 시행 중인 이용약관 (`/terms`). 약관을 둘 수 없는 서버면(공개 API 404) 사이트의 404 화면이다 */
export function TermsPage({
  loading: Loading,
  failed: Failed,
  notFound: NotFound,
  classNames,
}: TermsOptions) {
  const apiUrl = useApiUrl();
  const terms = useQuery(apiQuery<PublicTermsView>(apiUrl(TERMS_URL)));

  if (terms.isPending) return <Loading />;
  if (terms.isError) {
    return isApiError(terms.error, 'not-found') ? (
      <NotFound />
    ) : (
      <Failed onRetry={() => void terms.refetch()} />
    );
  }
  return <PolicyCurrentView doc={TERMS} policy={terms.data.current} classNames={classNames} />;
}
