import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router';
import type { PolicyComparisonSide, PolicyKind } from '../../api/types.ts';
import { isApiError } from '../../api/errors.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { PolicyVersionDiff } from '../../ui/diff/PolicyDiff.tsx';
import { AdminNotFoundPage } from '../auth/pages.tsx';
import { TextLink } from '../Button.tsx';
import { EmptyState, ErrorState, LoadingState } from '../parts.tsx';
import { POLICY_KIND_LABEL } from './PolicyDocumentsPage.tsx';
import { policyComparisonUrl, policyDocumentPath, useSiteApi } from './site-api.ts';

/**
 * 변경 전후 비교 (`/policy-documents/:id/comparison`). 서버가 준 직전 버전과 이 버전의 출력본을 공개 화면과 같은 부품으로 비교한다.
 * 무엇이 "중대한 변경"인지는 화면이 판정하지 않는다: 사람이 이 표를 보고 초안에서 표시한다.
 */
export function PolicyComparisonPage({
  kind,
}: {
  /** 메뉴를 따로 둔 종류(내부 관리계획, 이용약관)의 주소로 열었을 때 그 종류. 돌아가는 링크가 같은 메뉴에 머문다 */
  kind?: PolicyKind;
}) {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const { id: param } = useParams();
  const id = Number(param);
  const valid = Number.isInteger(id) && id > 0;
  const comparison = useQuery({
    queryKey: apiKey(policyComparisonUrl(id)),
    queryFn: ({ signal }) => api.policyComparison(id, signal),
    enabled: valid,
  });

  if (!valid) return <AdminNotFoundPage />;
  if (comparison.isPending) return <LoadingState />;
  if (isLoadFailed(comparison)) {
    return isApiError(comparison.error, 'not-found') ? (
      <AdminNotFoundPage />
    ) : (
      <ErrorState onRetry={() => void comparison.refetch()} />
    );
  }
  const { kind: documentKind, previous, target } = comparison.data;
  const name = t(POLICY_KIND_LABEL[documentKind]);
  const side = ({ version, status, effectiveFrom, renderedHtml }: PolicyComparisonSide) => ({
    version,
    effectiveFrom,
    scheduled: status === 'SCHEDULED',
    html: renderedHtml,
  });

  return (
    <>
      <header className="mb-6 flex flex-col gap-2">
        <PageHeading className="text-2xl font-bold">
          {previous === null
            ? t('kasl.policy.compare.titleFirst', { document: name, version: target.version })
            : t('kasl.policy.compare.title', {
                document: name,
                version: target.version,
                previous: previous.version,
              })}
        </PageHeading>
        <p>
          <TextLink to={policyDocumentPath(target.id, kind)}>
            {t('kasl.policy.compare.back', { version: target.version })}
          </TextLink>
        </p>
      </header>
      {previous === null ? (
        <EmptyState
          title={t('kasl.policy.compare.none')}
          description={t('kasl.policy.compare.noneBody')}
        />
      ) : (
        <PolicyVersionDiff before={side(previous)} after={side(target)} />
      )}
    </>
  );
}
