import { type RefObject, useId } from 'react';
import { formatDate, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { FieldError, HelpParagraph, RequiredMark } from '../../ui/form.tsx';
import { RadioGroupField, TextAreaField } from '../AdminForm.tsx';
import { DataTable } from '../DataTable.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { basisLabel } from './ProvisionParts.tsx';
import type { NoticeGroup, NoticeReview } from './provisions-api.ts';

/*
 * 이용·제공 내역 통지의 점검 표 (개인정보 보호법 제20조의2, 시행령 제15조의3). 지난 1년 대장의 제3자 제공 행을 근거별로 묶고
 * 그 기간에 쓰던 계속 제공 항목을 더해 보인다. 통지 항목에서 뺄 수 있는 후보(수사기관 요청, 법령상 의무의 제공)는 따로 표시하고,
 * 통지에 넣었는지를 기본값 없이 고르고 사유를 남긴다(범위가 법의 빈틈이라 운영 주체가 정한다). 회원 통지 보내기 화면이 쓴다.
 */

/** 후보 하나에 고른 것: 넣음(`IN`)·넣지 않음(`OUT`)과 사유 */
export interface NoticeCheckValue {
  include: '' | 'IN' | 'OUT';
  reason: string;
}

export type NoticeCheckValues = Readonly<Record<string, NoticeCheckValue>>;

/** 후보 묶음(넣을지 골라야 하는 것) */
export function noticeCandidates(review: NoticeReview | null): NoticeGroup[] {
  return (review?.groups ?? []).filter((group) => group.candidate !== null);
}

/** 후보마다 고르지 않았거나 사유가 빈 것의 키 */
export function missingNoticeChecks(
  review: NoticeReview | null,
  values: NoticeCheckValues,
): Set<string> {
  return new Set(
    noticeCandidates(review)
      .filter((group) => {
        const value = values[group.key];
        return value === undefined || value.include === '' || value.reason.trim() === '';
      })
      .map((group) => group.key),
  );
}

/** 서버에 보낼 답(후보마다) */
export function noticeDecisions(review: NoticeReview | null, values: NoticeCheckValues) {
  return noticeCandidates(review).map((group) => ({
    key: group.key,
    include: values[group.key]?.include === 'IN',
    reason: (values[group.key]?.reason ?? '').trim(),
  }));
}

/** 묶음의 이름: "제18조 제2항 제2호(…) · 시험시 복지정책과" */
function groupName(t: ReturnType<typeof useKaslAdminT>, group: NoticeGroup): string {
  return t('kasl.noticeReview.group.name', {
    basis: basisLabel(t, group.basisArticle, group.basisItem),
    recipients: group.recipients.join(', '),
  });
}

export function NoticeReviewSection({
  review,
  values,
  missing,
  error,
  containerRef,
  onChange,
}: {
  review: NoticeReview;
  values: NoticeCheckValues;
  /** 저장하려 했을 때 빠진 후보의 키 */
  missing: ReadonlySet<string>;
  error: string | undefined;
  containerRef: RefObject<HTMLDivElement | null>;
  onChange: (key: string, value: NoticeCheckValue) => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const name = useId();
  const day = (value: string) => formatDate(`${value}T00:00:00+09:00`, locale);
  const candidates = noticeCandidates(review);
  const title = t('kasl.noticeReview.title');
  return (
    <section
      aria-labelledby={`${name}-title`}
      className="mb-8 flex flex-col gap-4"
      data-kasl-notice-review=""
    >
      <h2 id={`${name}-title`} className="text-xl font-bold">
        {title}
      </h2>
      <HelpParagraph
        className="text-text-muted"
        subject={title}
        moreHelp={t('kasl.noticeReview.help.more')}
        basis={lawBasis(
          'pipaDecree',
          t('kasl.noticeReview.help.basis.article'),
          t('kasl.noticeReview.help.basis.summary'),
        )}
      >
        {t('kasl.noticeReview.help', { from: day(review.from), to: day(review.to) })}
      </HelpParagraph>
      <DataTable
        caption={t('kasl.noticeReview.caption')}
        summary={t('kasl.noticeReview.summary', { count: review.groups.length })}
        empty={t('kasl.noticeReview.empty')}
        columns={[
          {
            id: 'basis',
            header: t('kasl.privacyProvisions.field.legalBasis'),
            rowHeader: true,
            cell: (group) => basisLabel(t, group.basisArticle, group.basisItem),
          },
          {
            id: 'recipients',
            header: t('kasl.noticeReview.column.recipients'),
            cell: (group) => group.recipients.join(', '),
          },
          {
            id: 'count',
            nowrap: true,
            header: t('kasl.noticeReview.column.count'),
            cell: (group) =>
              group.recipientId !== null && group.rowCount === 0
                ? t('kasl.noticeReview.continuous')
                : t('kasl.noticeReview.count', { count: formatNumber(group.rowCount, locale) }),
          },
          {
            id: 'candidate',
            header: t('kasl.noticeReview.column.candidate'),
            cell: (group) =>
              group.candidate === null
                ? t('kasl.noticeReview.candidate.none')
                : t(`kasl.noticeReview.candidate.${group.candidate}`),
          },
        ]}
        rows={review.groups}
        getRowId={(group) => group.key}
        getRowName={(group) => groupName(t, group)}
      />
      {candidates.length > 0 && (
        <div
          ref={containerRef}
          className="border-line rounded-card flex flex-col gap-6 border p-4"
          data-kasl-notice-review-checks=""
        >
          <div>
            <p className="font-bold">
              {t('kasl.noticeReview.checks.legend')}
              <RequiredMark />
            </p>
            <p className="text-text-muted">{t('kasl.noticeReview.checks.help')}</p>
            {error !== undefined && <FieldError>{error}</FieldError>}
          </div>
          {candidates.map((group) => {
            const value = values[group.key] ?? { include: '', reason: '' };
            const missed = missing.has(group.key);
            return (
              <div key={group.key} className="flex flex-col gap-4">
                <RadioGroupField
                  label={groupName(t, group)}
                  help={
                    group.candidate === null
                      ? undefined
                      : t(`kasl.noticeReview.candidate.${group.candidate}.help`)
                  }
                  required
                  name={`${name}-${group.key}`}
                  value={value.include}
                  error={
                    missed && value.include === ''
                      ? t('kasl.noticeReview.checks.choose')
                      : undefined
                  }
                  onChange={(next) => {
                    if (next === 'IN' || next === 'OUT')
                      onChange(group.key, { ...value, include: next });
                  }}
                  options={[
                    { value: 'IN', label: t('kasl.noticeReview.checks.in') },
                    { value: 'OUT', label: t('kasl.noticeReview.checks.out') },
                  ]}
                />
                <TextAreaField
                  label={t('kasl.noticeReview.checks.reason', { name: groupName(t, group) })}
                  help={t('kasl.noticeReview.checks.reason.help')}
                  required
                  rows={2}
                  maxLength={500}
                  value={value.reason}
                  error={
                    missed && value.reason.trim() === ''
                      ? t('kasl.noticeReview.checks.reason.required')
                      : undefined
                  }
                  onChange={(reason) => {
                    onChange(group.key, { ...value, reason });
                  }}
                />
              </div>
            );
          })}
        </div>
      )}
    </section>
  );
}
