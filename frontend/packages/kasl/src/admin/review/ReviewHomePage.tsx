import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { TextLink } from '../Button.tsx';
import { apiKey } from '../../api/query.ts';
import { useFirstLoadsSettled } from '../../api/first-loads.ts';
import type { ReviewAlertView } from '../../api/types.ts';
import { formatDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { PageHeader, WhenSettled } from '../parts.tsx';
import { ReviewRetentionNote } from '../site/ReviewRetentionSection.tsx';
import { StatusBadge } from '../StatusBadge.tsx';
import {
  ACCESS_REVIEWS_URL,
  ACCESS_REVIEW_PATH,
  ACCOUNT_REVIEW_PATH,
  DORMANT_ACCOUNTS_PATH,
  PLAN_REVIEW_FORM_URL,
  PLAN_REVIEW_PATH,
  PRIVACY_TRAINING_PATH,
  REVIEW_ALERTS_URL,
  REVIEW_RECORDS_PATH,
  useReviewApi,
} from './review-api.ts';

/** 카드마다: 갈 화면, 이름, 설명, 이 점검의 할 일 알림(`link`), 마지막 점검일을 아는지 */
const PAGES = [
  {
    to: ACCESS_REVIEW_PATH,
    title: 'kasl.review.access.title',
    body: 'kasl.review.home.access',
    link: 'access-review',
    last: 'access',
  },
  {
    to: ACCOUNT_REVIEW_PATH,
    title: 'kasl.review.accounts.title',
    body: 'kasl.review.home.accounts',
    link: 'account-review',
    // 정기 권한 점검의 기록은 다시 인증해야 읽는다(RequiresReauth): 이 화면에서 본인 확인 창을 띄우지 않게 할 일만 보인다
    last: null,
  },
  {
    to: DORMANT_ACCOUNTS_PATH,
    title: 'kasl.review.dormant.title',
    body: 'kasl.review.home.dormant',
    link: 'dormant-accounts',
    last: null,
  },
  {
    to: PLAN_REVIEW_PATH,
    title: 'kasl.review.plan.title',
    body: 'kasl.review.home.plan',
    link: 'plan-review',
    last: 'plan',
  },
  {
    to: PRIVACY_TRAINING_PATH,
    title: 'kasl.review.training.title',
    body: 'kasl.review.home.training',
    link: 'privacy-training',
    // 교육 기한은 관리자마다 달라 마지막 한 날짜로 말할 수 없다: 할 일로 보인다
    last: null,
  },
  {
    to: REVIEW_RECORDS_PATH,
    title: 'kasl.review.records.title',
    body: 'kasl.review.home.records',
    link: null,
    last: null,
  },
] as const;

const QUERY = { retry: false, refetchOnWindowFocus: false } as const;

/** 가장 이른 기한(한국 날짜). 기한이 없는 알림뿐이면 null */
function earliestDue(alerts: readonly ReviewAlertView[]): string | null {
  const dates = alerts.map((alert) => alert.dueOn).filter((due) => due !== null);
  return dates.length === 0 ? null : (dates.sort()[0] ?? null);
}

/**
 * 점검 (`/reviews`, 최고관리자 전용). 정기 점검 화면들로 가는 첫 화면이다.
 * 메뉴에는 이 화면 하나만 두어 코어 메뉴가 길어지지 않게 한다.
 *
 * 카드마다 마지막 점검일과 지금 할 일(대시보드 할 일과 같은 알림의 건수·가장 이른 기한)을 글자로 보인다: 여섯 화면을 하나씩 열어
 * 보지 않아도 이번에 남은 점검이 보인다. 할 일은 배지의 글자로도 전한다(색만으로 구분하지 않는다)
 */
export function ReviewHomePage() {
  const t = useKaslAdminT();
  const locale = useLocale();
  const api = useReviewApi();
  const alerts = useQuery({
    queryKey: [REVIEW_ALERTS_URL],
    queryFn: ({ signal }) => api.alerts(signal),
    ...QUERY,
  });
  const access = useQuery({
    queryKey: [ACCESS_REVIEWS_URL, 'latest'],
    queryFn: ({ signal }) => api.accessReviews(1, 1, signal),
    ...QUERY,
  });
  const plan = useQuery({
    queryKey: apiKey(PLAN_REVIEW_FORM_URL),
    queryFn: ({ signal }) => api.planReviewForm(signal),
    ...QUERY,
  });
  const lastOf = {
    access: access.data?.items[0]?.reviewedAt ?? null,
    // 이행 점검은 점검한 날(한국 날짜)을 따로 적는다
    plan:
      plan.data === undefined || plan.data.lastReview === null
        ? null
        : `${plan.data.lastReview.reviewedOn}T00:00:00+09:00`,
  };
  const known = {
    access: access.isSuccess,
    plan: plan.isSuccess,
  };
  // 보관 문구와 상태가 늦게 오면 목록이 밀린다: 첫 응답이 온 뒤 한 번에 보인다
  const settled = useFirstLoadsSettled(true);
  return (
    <WhenSettled settled={settled}>
      <PageHeader title={t('kasl.review.title')} description={t('kasl.review.description')} />
      {/* 보관 기간은 설정 파일 값이다 */}
      <ReviewRetentionNote className="mb-6 max-w-3xl" withFloor />
      <ul className="flex flex-col gap-4">
        {PAGES.map((page) => {
          const todo =
            page.link === null || alerts.data === undefined
              ? null
              : alerts.data.filter(
                  (alert) =>
                    alert.link === page.link ||
                    // 이행 점검을 하라는 알림은 점검하는 화면으로 바로 보낸다. 카드는 같다
                    (page.link === 'plan-review' && alert.link === 'plan-review-form'),
                );
          const due = todo === null ? null : earliestDue(todo);
          const last = page.last === null ? null : lastOf[page.last];
          const planState = page.last === 'plan' ? plan.data?.state : undefined;
          return (
            <li
              key={page.to}
              className="border-line-strong rounded-card flex flex-col gap-1 border p-4"
              data-kasl-review-card={page.link ?? 'records'}
            >
              <TextLink to={page.to} className="text-lg font-bold">
                {t(page.title)}
              </TextLink>
              <span>
                {planState === 'OMITTED' ? t('kasl.review.home.plan.omitted') : t(page.body)}
              </span>
              {(page.last !== null || todo !== null) && (
                <p className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1">
                  {/* 내부 관리계획을 생략했으면 이행 점검을 하지 않으므로 마지막 점검을 보이지 않는다 */}
                  {page.last !== null && known[page.last] && planState !== 'OMITTED' && (
                    <span data-kasl-review-last="">
                      {planState === 'NO_PLAN'
                        ? t('kasl.review.home.plan.noPlan')
                        : last === null
                          ? t('kasl.review.home.last.never')
                          : t('kasl.review.home.last', { date: formatDate(last, locale) })}
                    </span>
                  )}
                  {todo !== null &&
                    (todo.length === 0 ? (
                      <StatusBadge tone="success">{t('kasl.review.home.todo.none')}</StatusBadge>
                    ) : (
                      <StatusBadge tone="warning">
                        {due === null
                          ? t('kasl.review.home.todo', { count: todo.length })
                          : t('kasl.review.home.todo.due', {
                              count: todo.length,
                              date: formatDate(`${due}T00:00:00+09:00`, locale),
                            })}
                      </StatusBadge>
                    ))}
                </p>
              )}
            </li>
          );
        })}
      </ul>
    </WhenSettled>
  );
}
