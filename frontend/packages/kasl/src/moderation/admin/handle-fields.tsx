import { type RefObject, useId, useState } from 'react';
import {
  CheckboxField,
  RadioGroupField,
  TextAreaField,
  TextField,
} from '../../admin/AdminForm.tsx';
import { useLawBasis } from '../../admin/legal-basis.ts';
import { formatDate, isoDate } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { CheckboxGroupError, HelpParagraph } from '../../ui/form.tsx';
import {
  type AgencyChannel,
  type ApplicantNotice,
  ILLEGAL_FILMING_KINDS,
  type IllegalFilmingKind,
  PERSONAL_CHANNELS,
} from './api.ts';
import { useReportsAdminT } from './messages/index.ts';

/* 신고 처리 대화상자와 요청 등록·직접 조치 화면이 함께 사용하는 입력란 */

type Translate = ReturnType<typeof useReportsAdminT>;

/** 불법촬영물등의 세부 사유(하나 이상) */
export function KindsField({
  value,
  error,
  inputRef,
  onChange,
  legend,
}: {
  value: ReadonlySet<IllegalFilmingKind>;
  error: string | undefined;
  inputRef: RefObject<HTMLInputElement | null>;
  onChange: (value: ReadonlySet<IllegalFilmingKind>) => void;
  /** 묶음의 이름. 없으면 "신고·삭제 요청 사유" */
  legend?: string;
}) {
  const t = useReportsAdminT();
  const errorId = useId();
  return (
    <fieldset className="flex flex-col gap-2">
      <legend className="mb-1 font-bold">
        {legend ?? t('kasl.reports.field.illegalKinds')}
        {` (${t('kasl.a11y.required')})`}
      </legend>
      {ILLEGAL_FILMING_KINDS.map((kind, index) => (
        <CheckboxField
          key={kind}
          label={t(`kasl.report.illegalKind.${kind}`)}
          value={value.has(kind)}
          {...(index === 0 ? { inputRef } : {})}
          error={error}
          errorAt={errorId}
          announceError={index === 0}
          onChange={(checked) => {
            const next = new Set(value);
            if (checked) next.add(kind);
            else next.delete(kind);
            onChange(next);
          }}
        />
      ))}
      <CheckboxGroupError id={errorId} error={error} />
    </fieldset>
  );
}

/** 수사기관 신고 기록의 입력값 */
export interface InvestigatorValue {
  on: string;
  agency: string;
  receipt: string;
}

interface InvestigatorErrors {
  investigatorReportedOn?: string | undefined;
  investigatorAgency?: string | undefined;
}

/** 수사기관 신고 기록에서 빠진 것 */
export function investigatorErrors(
  value: InvestigatorValue,
  today: string,
  t: Translate,
): InvestigatorErrors {
  return {
    ...(value.on === '' || value.on > today
      ? { investigatorReportedOn: t('kasl.reports.investigator.date.required') }
      : {}),
    ...(value.agency.trim() === ''
      ? { investigatorAgency: t('kasl.reports.investigator.agency.required') }
      : {}),
  };
}

/** 요청에 넣을 수사기관 신고 기록 */
export const investigatorRequest = (value: InvestigatorValue) => ({
  investigatorReportedOn: value.on,
  investigatorAgency: value.agency.trim(),
  ...(value.receipt.trim() === '' ? {} : { investigatorReceipt: value.receipt.trim() }),
});

/** 수사기관 신고 기록(아청법 제34조 ②). 신고의무 기관이 아동·청소년성착취물을 삭제할 때만 보인다 */
export function InvestigatorFields({
  value,
  errors,
  onRef,
  agencyRef,
  onChange,
}: {
  value: InvestigatorValue;
  errors: InvestigatorErrors;
  onRef: RefObject<HTMLInputElement | null>;
  agencyRef: RefObject<HTMLInputElement | null>;
  onChange: (value: InvestigatorValue) => void;
}) {
  const t = useReportsAdminT();
  const [today] = useState(() => isoDate(Date.now()));
  const lawBasis = useLawBasis();
  return (
    <fieldset
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-report-investigator=""
    >
      <legend className="px-1 font-bold">{t('kasl.reports.investigator.legend')}</legend>
      <HelpParagraph
        subject={t('kasl.reports.investigator.legend')}
        moreHelp={t('kasl.reports.investigator.help.more')}
        basis={lawBasis(
          'youthSexProtectionAct',
          t('kasl.reports.investigator.help.basis.article'),
          t('kasl.reports.investigator.help.basis.summary'),
        )}
      >
        {t('kasl.reports.investigator.help')}
      </HelpParagraph>
      <TextField
        label={t('kasl.reports.investigator.date')}
        width="sm"
        required
        type="date"
        autoComplete="off"
        max={today}
        value={value.on}
        error={errors.investigatorReportedOn}
        inputRef={onRef}
        onChange={(on) => {
          onChange({ ...value, on });
        }}
      />
      <TextField
        label={t('kasl.reports.investigator.agency')}
        help={t('kasl.reports.investigator.agency.help')}
        required
        maxLength={200}
        autoComplete="off"
        value={value.agency}
        error={errors.investigatorAgency}
        inputRef={agencyRef}
        onChange={(agency) => {
          onChange({ ...value, agency });
        }}
      />
      <TextField
        label={t('kasl.reports.investigator.receipt')}
        help={t('kasl.reports.investigator.receipt.help')}
        maxLength={100}
        autoComplete="off"
        value={value.receipt}
        onChange={(receipt) => {
          onChange({ ...value, receipt });
        }}
      />
    </fieldset>
  );
}

/** 요청한 사람에게 결과를 알린 기록의 입력값 */
export interface ApplicantNoticeValue {
  told: 'YES' | 'NO' | '';
  on: string;
  channel: AgencyChannel | '';
  reason: string;
}

interface ApplicantNoticeErrors {
  applicantTold?: string | undefined;
  applicantNotifiedOn?: string | undefined;
  applicantNoticeChannel?: string | undefined;
  applicantNoticeSkipReason?: string | undefined;
}

/** 요청한 사람에게 결과를 알린 기록에서 빠진 것 */
export function applicantNoticeErrors(
  value: ApplicantNoticeValue,
  minDate: string,
  today: string,
  t: Translate,
): ApplicantNoticeErrors {
  if (value.told === '') return { applicantTold: t('kasl.reports.applicant.told.required') };
  if (value.told === 'NO') {
    return value.reason.trim() === ''
      ? { applicantNoticeSkipReason: t('kasl.reports.applicant.reason.required') }
      : {};
  }
  return {
    ...(value.on === '' || value.on > today || value.on < minDate
      ? { applicantNotifiedOn: t('kasl.reports.applicant.date.required') }
      : {}),
    ...(value.channel === ''
      ? { applicantNoticeChannel: t('kasl.reports.applicant.channel.required') }
      : {}),
  };
}

/** 요청에 넣을, 요청한 사람에게 결과를 알린 기록 */
export const applicantNoticeRequest = (value: ApplicantNoticeValue) =>
  value.told === 'NO'
    ? { applicantNoticeSkipReason: value.reason.trim() }
    : {
        applicantNotifiedOn: value.on,
        ...(value.channel === '' ? {} : { applicantNoticeChannel: value.channel }),
      };

/**
 * 관리자가 대신 등록한 개인의 권리침해 요청에서 요청한 사람에게 결과를 알린 기록(정보통신망법 제44조의2 ②).
 * 연락처를 저장하지 않아 이메일로 알리지 못하므로 관리자가 요청받은 경로로 직접 알리고 적는다
 */
export function ApplicantNoticeFields({
  value,
  errors,
  minDate,
  toldRef,
  onRef,
  channelRef,
  reasonRef,
  onChange,
}: {
  value: ApplicantNoticeValue;
  errors: ApplicantNoticeErrors;
  /** 요청을 등록한 날 */
  minDate: string;
  toldRef: RefObject<HTMLInputElement | null>;
  onRef: RefObject<HTMLInputElement | null>;
  channelRef: RefObject<HTMLInputElement | null>;
  reasonRef: RefObject<HTMLTextAreaElement | null>;
  onChange: (value: ApplicantNoticeValue) => void;
}) {
  const t = useReportsAdminT();
  const [today] = useState(() => isoDate(Date.now()));
  const lawBasis = useLawBasis();
  return (
    <fieldset
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-report-applicant=""
    >
      <legend className="px-1 font-bold">{t('kasl.reports.applicant.legend')}</legend>
      <HelpParagraph
        subject={t('kasl.reports.applicant.legend')}
        basis={lawBasis(
          'networkAct',
          t('kasl.reports.applicant.basis.article'),
          t('kasl.reports.applicant.basis.summary'),
        )}
      >
        {t('kasl.reports.applicant.help')}
      </HelpParagraph>
      <RadioGroupField
        label={t('kasl.reports.applicant.told')}
        name="applicantTold"
        required
        value={value.told}
        error={errors.applicantTold}
        inputRef={toldRef}
        onChange={(told) => {
          onChange({ ...value, told: told as ApplicantNoticeValue['told'] });
        }}
        options={(['YES', 'NO'] as const).map((told) => ({
          value: told,
          label: t(`kasl.reports.applicant.told.${told}`),
        }))}
      />
      {value.told === 'YES' && (
        <>
          <TextField
            label={t('kasl.reports.applicant.date')}
            width="sm"
            required
            type="date"
            autoComplete="off"
            min={minDate}
            max={today}
            value={value.on}
            error={errors.applicantNotifiedOn}
            inputRef={onRef}
            onChange={(on) => {
              onChange({ ...value, on });
            }}
          />
          <RadioGroupField
            label={t('kasl.reports.applicant.channel')}
            name="applicantNoticeChannel"
            required
            value={value.channel}
            error={errors.applicantNoticeChannel}
            inputRef={channelRef}
            onChange={(channel) => {
              onChange({ ...value, channel: channel as AgencyChannel });
            }}
            options={PERSONAL_CHANNELS.map((channel) => ({
              value: channel,
              label: t(`kasl.reports.agency.channel.${channel}`),
            }))}
          />
        </>
      )}
      {value.told === 'NO' && (
        <TextAreaField
          label={t('kasl.reports.applicant.reason')}
          help={t('kasl.reports.applicant.reason.help')}
          required
          rows={2}
          maxLength={500}
          autoComplete="off"
          value={value.reason}
          error={errors.applicantNoticeSkipReason}
          inputRef={reasonRef}
          onChange={(reason) => {
            onChange({ ...value, reason });
          }}
        />
      )}
    </fieldset>
  );
}

/** 요청한 사람에게 결과를 알린 기록을 글로 표시한다 */
export function ApplicantNoticeText({ notice }: { notice: ApplicantNotice }) {
  const t = useReportsAdminT();
  const locale = useLocale();
  return notice.notifiedOn === null || notice.channel === null
    ? t('kasl.reports.applicant.skipped', { reason: notice.skipReason ?? '' })
    : t('kasl.reports.applicant.notified', {
        on: formatDate(notice.notifiedOn, locale),
        channel: t(`kasl.reports.agency.channel.${notice.channel}`),
      });
}
