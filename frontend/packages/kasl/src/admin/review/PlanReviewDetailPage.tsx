import { useQuery } from '@tanstack/react-query';
import { useParams } from 'react-router';
import { isApiError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import type { PlanFollowUp, PlanItemStatus, PlanReviewItemView } from '../../api/types.ts';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { DataTable } from '../DataTable.tsx';
import { useKaslAdminT } from '../messages/index.ts';
import { BackLink, ErrorState, PageHeader, WhenSettled } from '../parts.tsx';
import { PLAN_REVIEW_PATH, PLAN_REVIEWS_URL, useReviewApi } from './review-api.ts';
import { FollowUpHistory, FollowUpStatus } from './PlanFollowUp.tsx';

/**
 * 이행 점검 기록 한 건 (`/reviews/plan/:id`, 최고관리자 전용). 항목마다 확인한 문장·상태·메모·다음 조치·기한과
 * 바로 앞 점검과 달라진 것("지난 점검: 미흡 → 이번: 지키고 있음")을 글로 보인다(색만으로 구분하지 않는다).
 * 고치기로 한 것은 조치 상태(글 + 아이콘)와 조치 기록의 이력을 보인다. 종합 의견도 보인다.
 * 기록은 고치거나 지울 수 없다.
 */
export function PlanReviewDetailPage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const id = Number(useParams()['id']);
  const valid = Number.isSafeInteger(id) && id > 0;
  const detail = useQuery({
    queryKey: apiKey(`${PLAN_REVIEWS_URL}/${String(id)}`),
    queryFn: ({ signal }) => api.planReview(id, signal),
    enabled: valid,
  });
  const back = { to: PLAN_REVIEW_PATH, label: t('kasl.review.plan.detail.back') };
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  if (!valid || isApiError(detail.error, 'not-found')) {
    return (
      <>
        <PageHeader
          title={t('kasl.review.plan.detail.pageTitle')}
          description={t('kasl.review.plan.detail.notFound')}
        />
        <BackLink {...back} />
      </>
    );
  }
  if (detail.isPending) return <WhenSettled settled={false} />;
  if (detail.isError) {
    return (
      <>
        <PageHeader title={t('kasl.review.plan.detail.pageTitle')} parent={back} />
        <ErrorState
          description={t('kasl.review.plan.formError')}
          onRetry={() => void detail.refetch()}
        />
      </>
    );
  }
  const { review, items, previousReviewedOn } = detail.data;
  const status = (value: PlanItemStatus) => t(`kasl.review.plan.status.${value}`);
  const itemName = (item: PlanReviewItemView) => `${String(item.number)}. ${item.title}`;
  /**
   * 고치기로 한 것과 그 조치 상태(조치 이력을 보일 것). 한 가지로 물은 호 여럿은 조치 기록도 하나이므로 첫 행만 보이고,
   * 이름에 그 호의 이름을 모두 넣는다
   */
  const followed: { item: PlanReviewItemView; names: string[]; followUp: PlanFollowUp }[] = [];
  for (const item of items) {
    if (item.followUp === null) continue;
    const same = followed.find((other) => other.item.checkKey === item.checkKey);
    if (same === undefined) {
      followed.push({ item, names: [itemName(item)], followUp: item.followUp });
    } else {
      same.names.push(itemName(item));
    }
  }
  const change = (item: PlanReviewItemView) => {
    if (previousReviewedOn === null) return t('kasl.review.plan.change.none');
    if (item.previousStatus === null) return t('kasl.review.plan.change.new');
    if (item.previousStatus === item.status) return t('kasl.review.plan.change.same');
    return t('kasl.review.plan.change.changed', {
      before: status(item.previousStatus),
      after: status(item.status),
    });
  };
  return (
    <WhenSettled settled>
      <PageHeader
        title={t('kasl.review.plan.detail.title', { date: day(review.reviewedOn) })}
        description={t('kasl.review.plan.detail.description')}
        parent={back}
      />
      <div className="mb-6 flex max-w-3xl flex-col gap-2">
        <p>
          {t('kasl.review.plan.detail.meta', {
            reviewer: `${review.reviewerName} (${review.reviewerRole})`,
            version: review.planVersion,
            revision: review.checklistRevision,
          })}
        </p>
        <p>{t('kasl.review.plan.result.counts', review.counts)}</p>
      </div>
      <DataTable
        caption={t('kasl.review.plan.detail.items')}
        summary={t('kasl.review.plan.detail.items.summary')}
        columns={[
          {
            id: 'item',
            header: t('kasl.review.plan.column.item'),
            rowHeader: true,
            cell: itemName,
          },
          {
            id: 'checkText',
            header: t('kasl.review.plan.column.checkText'),
            cell: (row) => row.checkText,
          },
          {
            id: 'status',
            header: t('kasl.review.plan.column.status'),
            cell: (row) => status(row.status),
          },
          {
            id: 'memo',
            header: t('kasl.review.plan.column.memo'),
            cell: (row) => row.memo ?? t('kasl.audit.none'),
          },
          {
            id: 'action',
            header: t('kasl.review.plan.column.action'),
            cell: (row) => row.action ?? t('kasl.audit.none'),
          },
          {
            id: 'due',
            nowrap: true,
            header: t('kasl.review.plan.column.due'),
            cell: (row) => (row.actionDueOn === null ? t('kasl.audit.none') : day(row.actionDueOn)),
          },
          {
            id: 'followUp',
            header: t('kasl.review.plan.column.followUp'),
            cell: (row) =>
              row.followUp === null ? (
                t('kasl.audit.none')
              ) : (
                <FollowUpStatus followUp={row.followUp} />
              ),
          },
          { id: 'change', header: t('kasl.review.plan.column.change'), cell: change },
        ]}
        rows={items}
        getRowId={(row) => String(row.id)}
        getRowName={itemName}
      />
      {followed.length > 0 && (
        <section aria-labelledby="kasl-plan-detail-history" className="mt-8 max-w-3xl">
          <h2 id="kasl-plan-detail-history" className="mb-2 text-xl font-bold">
            {t('kasl.review.plan.history.title')}
          </h2>
          <div className="flex flex-col gap-4">
            {followed.map(({ item, names, followUp }) => (
              <section key={item.id} aria-labelledby={`kasl-plan-history-${String(item.id)}`}>
                <h3 id={`kasl-plan-history-${String(item.id)}`} className="mb-1 font-bold">
                  {names.join(' · ')}
                </h3>
                <p className="mb-1">
                  <FollowUpStatus followUp={followUp} />
                </p>
                <FollowUpHistory followUp={followUp} />
              </section>
            ))}
          </div>
        </section>
      )}
      <section aria-labelledby="kasl-plan-detail-summary" className="mt-8 max-w-3xl">
        <h2 id="kasl-plan-detail-summary" className="mb-2 text-xl font-bold">
          {t('kasl.review.plan.detail.summary')}
        </h2>
        <p className="whitespace-pre-wrap">
          {review.summary ?? t('kasl.review.plan.detail.summary.none')}
        </p>
      </section>
      <div className="mt-8">
        <BackLink {...back} />
      </div>
    </WhenSettled>
  );
}
