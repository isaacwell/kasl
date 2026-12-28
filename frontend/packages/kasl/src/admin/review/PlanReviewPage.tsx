import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import { apiKey, isLoadFailed } from '../../api/query.ts';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { LinkButton, TextLink } from '../Button.tsx';
import { DataTable } from '../DataTable.tsx';
import { ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import {
  PLAN_REVIEW_FORM_PATH,
  PLAN_REVIEW_FORM_URL,
  PLAN_REVIEW_PATH,
  PLAN_REVIEWS_URL,
  REVIEWS_PATH,
  useReviewApi,
} from './review-api.ts';
import { useLawBasis } from '../legal-basis.ts';
import { ReviewRetentionNote } from '../site/ReviewRetentionSection.tsx';
import { PlanFollowUpSection, followUpCountsText } from './PlanFollowUp.tsx';
import { PlanUnavailable } from './PlanReviewFormPage.tsx';

const RECENT = 10;

/**
 * 내부 관리계획 이행 점검의 첫 화면 (`/reviews/plan`, 최고관리자 전용, 안전성 확보조치 기준 제4조 제4항).
 *
 * 마지막으로 점검한 날, 지난 점검에서 고치기로 한 것의 조치, 지난 점검 목록을 보인다. 점검은 [이행 점검 시작]으로 여는 화면
 * (`PlanReviewFormPage`)에서 한다. 내부 관리계획을 생략했거나 시행 중인 계획이 없으면 버튼 없이 할 일을 안내한다.
 */
export function PlanReviewPage() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const api = useReviewApi();
  const form = useQuery({
    queryKey: apiKey(PLAN_REVIEW_FORM_URL),
    queryFn: ({ signal }) => api.planReviewForm(signal),
  });
  const records = useQuery({
    queryKey: apiKey(`${PLAN_REVIEWS_URL}?page=1&size=${RECENT}`),
    queryFn: ({ signal }) => api.planReviews(1, RECENT, signal),
  });
  // 점검 기록과 교육 구역은 따로 온다. 늦게 온 것이 위의 구역을 늘려 아래 폼의 칸과 [저장]을 밀지 않게
  // 첫 응답이 모두 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(!form.isPending);
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  if (form.isPending) return <WhenSettled settled={false} />;
  return (
    <WhenSettled settled={settled}>
      <PageHeader
        title={t('kasl.review.plan.title')}
        description={t('kasl.review.plan.description')}
        descriptionBasis={lawBasis(
          'safetyStandard',
          t('kasl.review.plan.description.basis.article'),
          t('kasl.review.plan.description.basis.summary'),
        )}
        parent={{ to: REVIEWS_PATH, label: t('kasl.review.title') }}
        {...(form.data !== undefined && form.data.checklist !== null
          ? {
              actions: (
                <LinkButton to={PLAN_REVIEW_FORM_PATH} variant="primary">
                  {t('kasl.review.plan.start')}
                </LinkButton>
              ),
            }
          : {})}
      />
      {isLoadFailed(form) ? (
        <div className="mb-10 max-w-2xl">
          <ErrorState
            description={t('kasl.review.plan.formError')}
            onRetry={() => void form.refetch()}
          />
        </div>
      ) : (
        <>
          {form.data.checklist !== null ? (
            <p className="mb-8 max-w-3xl" data-kasl-plan-state="">
              {form.data.lastReview === null
                ? t('kasl.review.plan.state.never')
                : t('kasl.review.plan.state.last', { date: day(form.data.lastReview.reviewedOn) })}
            </p>
          ) : (
            <PlanUnavailable form={form.data} />
          )}
          <PlanFollowUpSection form={form.data} />
        </>
      )}
      <section aria-label={t('kasl.review.plan.records')}>
        {records.data === undefined || records.data.items.length === 0 ? (
          <p>
            <strong>{t('kasl.review.plan.records')}</strong>: {t('kasl.review.records.none')}
          </p>
        ) : (
          <DataTable
            caption={t('kasl.review.plan.records')}
            summary={t('kasl.review.records.recent', { count: RECENT })}
            columns={[
              {
                id: 'on',
                nowrap: true,
                header: t('kasl.review.plan.reviewedOn'),
                rowHeader: true,
                cell: (row) => day(row.reviewedOn),
              },
              {
                id: 'reviewer',
                header: t('kasl.review.column.reviewer'),
                cell: (row) => `${row.reviewerName} (${row.reviewerRole})`,
              },
              {
                id: 'version',
                header: t('kasl.review.plan.column.version'),
                cell: (row) => t('kasl.review.plan.version', { version: row.planVersion }),
              },
              {
                id: 'result',
                header: t('kasl.review.plan.column.result'),
                cell: (row) => t('kasl.review.plan.result.counts', row.counts),
              },
              {
                id: 'followUp',
                header: t('kasl.review.plan.column.followUpCounts'),
                cell: (row) =>
                  row.counts.insufficient === 0
                    ? t('kasl.review.plan.followUpCounts.none')
                    : followUpCountsText(row.followUpCounts, t),
              },
              {
                id: 'manage',
                nowrap: true,
                header: t('kasl.review.plan.column.manage'),
                cell: (row) => (
                  <TextLink
                    to={`${PLAN_REVIEW_PATH}/${String(row.id)}`}
                    aria-label={t('kasl.review.plan.detail.linkName', {
                      date: day(row.reviewedOn),
                    })}
                  >
                    {t('kasl.review.plan.detail.link')}
                  </TextLink>
                ),
              },
            ]}
            rows={records.data.items}
            getRowId={(row) => String(row.id)}
            getRowName={(row) => day(row.reviewedOn)}
          />
        )}
        {/* 이행 점검 기록의 보관 문구는 화면에 한 번만 둔다 */}
        <ReviewRetentionNote className="mt-3" />
      </section>
    </WhenSettled>
  );
}
