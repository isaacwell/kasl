import { useQuery } from '@tanstack/react-query';
import { Link } from 'react-router';
import { apiKey } from '../../api/query.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { PageHeader } from '../parts.tsx';
import { ErrorState, LoadingState } from '../parts.tsx';
import { SYSTEM_INFO_URL, SYSTEM_NOTICES_PATH, useSiteApi } from './site-api.ts';

/**
 * 버전 정보 (`/system-info`, 최고관리자). KASL 버전과 릴리스 정보만 보이고, 그 옆에 오픈소스 고지 링크를 둔다.
 * 전체 오픈소스 목록(SBOM)은 보이지 않는다: 운영자가 서버에서 `kasl-cmd <사이트> sbom`으로 본다.
 */
export function SystemInfoPage() {
  const t = useKaslAdminT();
  const api = useSiteApi();
  const info = useQuery({
    queryKey: apiKey(SYSTEM_INFO_URL),
    queryFn: ({ signal }) => api.systemInfo(signal),
  });
  const none = t('kasl.systemInfo.none');

  return (
    <>
      <PageHeader
        title={t('kasl.systemInfo.title')}
        description={t('kasl.systemInfo.description')}
      />
      {info.isPending ? (
        <LoadingState />
      ) : info.isError ? (
        <ErrorState onRetry={() => void info.refetch()} />
      ) : (
        <dl className="flex flex-col gap-2">
          <div className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-44 shrink-0">{t('kasl.systemInfo.kasl')}</dt>
            <dd className="flex flex-wrap items-center gap-x-4">
              <span>{info.data.kaslVersion ?? none}</span>
              {info.data.noticesAvailable && (
                <Link to={SYSTEM_NOTICES_PATH} className="underline">
                  {t('kasl.systemInfo.notices')}
                </Link>
              )}
            </dd>
          </div>
          <div className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-44 shrink-0">{t('kasl.systemInfo.site')}</dt>
            <dd>{info.data.siteVersion ?? none}</dd>
          </div>
          <div className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-44 shrink-0">{t('kasl.systemInfo.release')}</dt>
            <dd>{info.data.releaseTag ?? t('kasl.systemInfo.devBuild')}</dd>
          </div>
          <div className="flex flex-wrap gap-x-4">
            <dt className="text-text-muted w-44 shrink-0">{t('kasl.systemInfo.commit')}</dt>
            <dd>
              <code>{info.data.releaseCommit ?? none}</code>
            </dd>
          </div>
        </dl>
      )}
    </>
  );
}
