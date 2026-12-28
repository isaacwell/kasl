import { useQuery } from '@tanstack/react-query';
import { useLayoutEffect, useRef } from 'react';
import { useLocation } from 'react-router';
import { apiKey } from '../../api/query.ts';
import type { ReviewRetentionView } from '../../api/types.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDateTime } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { TextLink } from '../Button.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { ErrorState, useBodyShown } from '../parts.tsx';
import { REVIEW_RETENTION_URL, useReviewApi } from '../review/review-api.ts';
import { SETTING_GROUPS, settingsTabPath } from './site-api.ts';

/** 사이트 설정 "정기 점검" 탭의 점검 기록 보관 기간 구역 */
export const REVIEW_RETENTION_SECTION_ID = 'kasl-review-retention';
/** 점검 화면의 보관 문구가 거는 링크: 사이트 설정 "정기 점검" 탭의 보관 기간 구역 */
export const REVIEW_RETENTION_PATH = `${settingsTabPath(SETTING_GROUPS.review)}#${REVIEW_RETENTION_SECTION_ID}`;

/** 1년을 고르면 다음 점검 기한이 되는 날 직전 기록이 지워진다. 이 해 수일 때만 영향 문장을 보인다 */
const SHORTEST_YEARS = 1;

/** 점검 기록의 보관 기간(최고관리자 전용, 설정 파일 값). 구역과 점검 화면의 보관 문구가 함께 쓴다 */
export function useReviewRetention() {
  const api = useReviewApi();
  return useQuery({
    queryKey: apiKey(REVIEW_RETENTION_URL),
    queryFn: ({ signal }) => api.retention(signal),
    staleTime: Infinity,
  });
}

/**
 * 점검 기록의 보관 기간. 값은 사이트 설정 파일(`kasl.legal.review-records-retention-*`)에만 있어 보기만 한다:
 * 관리자 계정을 다른 사람이 쓰게 되더라도 기간을 줄여 기록을 지울 수 없게 한다. 권장 햇수는 적지 않는다.
 */
export function ReviewRetentionSection() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const retention = useReviewRetention();
  const location = useLocation();
  const headingRef = useRef<HTMLHeadingElement>(null);
  const shown = useBodyShown();
  // 점검 화면의 보관 문구 링크로 왔으면 이 구역의 제목으로 초점을 옮긴다. 화면이 첫 응답을 기다리며 감춰 둔 동안에는 옮길 수 없다
  const loaded = retention.data !== undefined;
  useLayoutEffect(() => {
    if (
      !shown ||
      !loaded ||
      location.hash !== `#${REVIEW_RETENTION_SECTION_ID}` ||
      headingRef.current === null
    ) {
      return;
    }
    headingRef.current.scrollIntoView({ block: 'start' });
    focusByCode(headingRef.current);
  }, [shown, loaded, location.hash]);

  return (
    <section
      aria-labelledby={`${REVIEW_RETENTION_SECTION_ID}-title`}
      id={REVIEW_RETENTION_SECTION_ID}
      className="border-line rounded-card flex flex-col gap-3 border p-4"
      data-kasl-review-retention=""
    >
      <h2
        id={`${REVIEW_RETENTION_SECTION_ID}-title`}
        ref={headingRef}
        tabIndex={-1}
        className="text-lg font-bold"
      >
        {t('kasl.review.retention.title')}
      </h2>
      <HelpParagraph
        className="text-text-muted"
        subject={t('kasl.review.retention.title')}
        moreHelp={t('kasl.review.retention.change.more')}
      >
        {t('kasl.review.retention.change')}
      </HelpParagraph>
      {retention.isError && <ErrorState onRetry={() => void retention.refetch()} />}
      {retention.data !== undefined && <RetentionRows view={retention.data} />}
      <HelpParagraph
        className="text-text-muted"
        subject={t('kasl.review.retention.basis.subject')}
        moreHelp={t('kasl.review.retention.basis.more')}
        basis={lawBasis(
          'pipa',
          t('kasl.review.retention.basis.article'),
          t('kasl.review.retention.basis.summary'),
        )}
      >
        {t('kasl.review.retention.basis')}
      </HelpParagraph>
    </section>
  );
}

function RetentionRows({ view }: { view: ReviewRetentionView }) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const lawBasis = useLawBasis();
  const floored = view.accountReviewYears > view.chosenYears;
  const change = view.lastChange;
  return (
    <>
      <dl className="flex max-w-3xl flex-col gap-1">
        <dt className="font-bold">{t('kasl.review.retention.records.label')}</dt>
        <dd className="mb-2" data-kasl-review-retention-records="">
          <p>
            {floored
              ? t('kasl.review.retention.records.floored', {
                  years: view.chosenYears,
                  floor: view.accountReviewYears,
                })
              : t('kasl.review.retention.records', { years: view.chosenYears })}
          </p>
          {view.reason !== null && (
            <p className="text-text-muted">
              {t('kasl.review.retention.reason', { reason: view.reason })}
            </p>
          )}
          {floored && (
            <HelpParagraph
              className="text-text-muted"
              subject={t('kasl.review.retention.records.label')}
              basis={lawBasis(
                'safetyStandard',
                t('kasl.review.retention.floor.basis.article'),
                t('kasl.review.retention.floor.basis.summary'),
              )}
            >
              {t('kasl.review.retention.floor', { floor: view.accountReviewFloorYears })}
            </HelpParagraph>
          )}
          {view.chosenYears <= SHORTEST_YEARS && (
            <p className="mt-1" data-kasl-review-retention-impact="">
              {t('kasl.review.retention.shortest')}
            </p>
          )}
        </dd>
        <dt className="font-bold">{t('kasl.review.retention.auditFollow.label')}</dt>
        <dd className="mb-2">
          {t('kasl.review.retention.auditFollow', { years: view.auditLogYears })}
        </dd>
        <dt className="font-bold">{t('kasl.review.retention.auditLog.label')}</dt>
        <dd>{t('kasl.review.retention.auditLog', { years: view.auditLogYears })}</dd>
      </dl>
      <p className="text-text-muted max-w-3xl">
        {t('kasl.review.retention.auditLog.note', { years: view.auditLogYears })}
      </p>
      <p className="text-text-muted">
        {change === null
          ? t('kasl.review.retention.lastChange.none')
          : t('kasl.review.retention.lastChange', {
              time: formatDateTime(change.changedAt, locale),
              before: change.before ?? t('kasl.review.retention.lastChange.empty'),
              after: change.after ?? t('kasl.review.retention.lastChange.empty'),
            })}
      </p>
    </>
  );
}

/**
 * 점검 화면의 보관 문구: 고른 해 수와 사이트 설정의 보관 기간 구역 링크. 값이 오기 전이나 실패하면 아무것도 보이지 않는다.
 * `withFloor`면 정기 권한 점검에만 적용하는 법정 하한도 함께 적는다(점검의 첫 화면 `/reviews`).
 */
export function ReviewRetentionNote({
  className,
  withFloor = false,
}: {
  className?: string;
  withFloor?: boolean;
}) {
  const t = useKaslAdminT();
  const retention = useReviewRetention();
  if (retention.data === undefined) return null;
  const view = retention.data;
  return (
    <p className={className} data-kasl-review-retention-note="">
      {withFloor && view.accountReviewYears > view.chosenYears
        ? t('kasl.review.retention.note.floored', {
            years: view.chosenYears,
            floor: view.accountReviewYears,
          })
        : t('kasl.review.retention.note', { years: view.chosenYears })}{' '}
      <TextLink to={REVIEW_RETENTION_PATH}>{t('kasl.review.retention.note.link')}</TextLink>
    </p>
  );
}
