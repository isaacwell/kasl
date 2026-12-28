import { useKaslAdminT } from '../messages/index.ts';
import { useEffect } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { apiKey } from '../../api/query.ts';
import { BodyHtml } from '../../site/BodyHtml.tsx';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { PageHeading } from '../../routing/RouterShell.tsx';
import { useMe } from '../auth/AuthProvider.tsx';
import { hasFeature } from '../auth/permissions.ts';
import { TextLink } from '../Button.tsx';
import { EmptyState, ErrorState, LoadingState } from '../parts.tsx';
import {
  FEATURE_REVIEWS,
  MENU_ALERTS_URL,
  PLAN_REVIEW_PATH,
  REVIEW_ALERTS_URL,
} from '../review/review-api.ts';
import { INTERNAL_PLAN_DOCUMENTS_PATH, INTERNAL_PLAN_URL, useSiteApi } from './site-api.ts';

/**
 * 시행 중인 내부 관리계획 (`/internal-plan`, 모든 관리자).
 *
 * 안전성 확보조치 기준 안내서는 승인받은 내부 관리계획을 모든 임직원과 관련자에게 알려 지키게 하라고 한다.
 * 그래서 시행 중인 버전의 본문만 읽기 전용으로 보인다. 초안·이전 버전·승인 기록은 최고관리자의 "내부 관리계획" 화면(`InternalPlanDocumentsPage`)에 있다.
 *
 * 본문을 보이면 이 관리자가 그 버전을 열었다고 서버에 적는다. 새 버전이 시행되면 대시보드에 뜨는
 * 새 버전 읽기 알림이 이 관리자에게서 사라진다.
 *
 * 메뉴 "내부 관리계획"은 최고관리자가 아닌 관리자에게 이 화면을, 최고관리자에게 관리 화면을 연다. 최고관리자는 관리 화면의
 * 링크와 대시보드의 새 버전 알림에서 이리로 오고, 여기에는 관리 화면으로 돌아가는 링크가 있다.
 * 연간 이행 점검 화면(`/reviews/plan`)으로 가는 링크는 그 화면에 들어갈 수 있는 관리자에게만 보인다.
 */
export function InternalPlanPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useSiteApi();
  const me = useMe();
  const canReview = hasFeature(me, FEATURE_REVIEWS);
  const plan = useQuery({
    queryKey: apiKey(INTERNAL_PLAN_URL),
    queryFn: ({ signal }) => api.internalPlan(signal),
  });
  const queryClient = useQueryClient();
  const shownVersion = plan.data?.current?.version;
  useEffect(() => {
    if (shownVersion === undefined) return;
    // 적지 못해도(그 사이 새 버전이 시행되어 409 등) 화면은 그대로 둔다. 알림이 남아 다시 열게 된다
    api.markInternalPlanRead(shownVersion).then(
      () => {
        void queryClient.invalidateQueries({ queryKey: [REVIEW_ALERTS_URL] });
        void queryClient.invalidateQueries({ queryKey: [MENU_ALERTS_URL] });
      },
      () => undefined,
    );
  }, [api, queryClient, shownVersion]);

  return (
    <>
      <header className="mb-6 flex flex-col gap-2">
        <PageHeading className="text-2xl font-bold">{t('kasl.internalPlan.title')}</PageHeading>
        <p className="text-text-muted">{t('kasl.internalPlan.description')}</p>
        {me.superAdmin && (
          <p>
            <TextLink to={INTERNAL_PLAN_DOCUMENTS_PATH}>
              {t('kasl.internalPlanDocuments.backToList')}
            </TextLink>
          </p>
        )}
        {canReview && (
          <p>
            <TextLink to={PLAN_REVIEW_PATH}>{t('kasl.internalPlan.reviewLink')}</TextLink>
          </p>
        )}
      </header>
      {plan.isPending ? (
        <LoadingState />
      ) : plan.isError ? (
        <ErrorState onRetry={() => void plan.refetch()} />
      ) : plan.data.current === null ? (
        // 아직 시행한 버전이 없는 것은 정상 상태다. API도 실패가 아니라 `current: null`로 답한다.
        // 생략하기로 기록했으면 그렇다고 말한다: 다른 관리자가 계획을 빠뜨린 것으로 오해하지 않는다
        plan.data.omittedAt === null ? (
          <EmptyState
            title={t('kasl.internalPlan.none')}
            description={t('kasl.internalPlan.noneBody')}
          />
        ) : (
          <EmptyState
            title={t('kasl.internalPlan.omitted')}
            description={t('kasl.internalPlan.omittedBody', {
              date: formatDate(plan.data.omittedAt, locale),
            })}
          />
        )
      ) : (
        <article>
          <p className="mb-4">
            {t('kasl.internalPlan.meta', {
              version: plan.data.current.version,
              date: formatDate(plan.data.current.effectiveFrom, locale),
            })}
          </p>
          <BodyHtml html={plan.data.current.renderedHtml} className="max-w-prose" />
        </article>
      )}
    </>
  );
}
