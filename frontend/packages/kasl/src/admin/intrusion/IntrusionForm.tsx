import { type ReactNode, useState } from 'react';
import type { FieldError } from '../../api/errors.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { formatDate, formatNumber } from '../../i18n/format.ts';
import { useLocale } from '../../i18n/react.tsx';
import { HelpParagraph } from '../../ui/form.tsx';
import { RadioGroupField, TextAreaField, TextField } from '../AdminForm.tsx';
import { instantToKst, kstLocal, kstLocalInstant, splitKstLocal } from '../content/kst.ts';
import { DateTimeField } from '../DateTimeField.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { OptionalDateField, type OptionalDateMode } from '../OptionalDateField.tsx';
import { useFieldErrors } from '../privacy/field-errors.ts';
import { INTRUSION_REPORT_STATUSES, type PrivacyIncident } from '../privacy/incidents-api.ts';
import { ProviderConflictNotice } from '../privacy/ProviderConflictNotice.tsx';
import type { ProviderFacts } from '../privacy/provider-facts.ts';
import { ReportPlace } from '../privacy/ReportPlace.tsx';
import {
  type IntrusionIncident,
  type IntrusionRequestValues,
  type IntrusionRules,
  OUTAGES,
  type Outage,
  RELIEF_STATUSES,
  type ReliefStatus,
  type ReportStatus,
  USER_INFO_IMPACTS,
  USER_NOTICE_STATUSES,
  type UserInfoImpact,
  type UserNoticeStatus,
  addDays,
  noticeTargetsOf,
} from './intrusion-api.ts';

/*
 * 침해사고 등록·수정의 입력란. 등록할 때는 아는 것(제목, 알게 된 때와 경위, 장애와 이용자 정보의 영향, 신고, 이용자 통지)만 받고, 나머지는 수정에서 받는다.
 * 라디오는 기본값이 없다. 법정 의무와 통지 대상인지에 따라 문구와 경고만 달라지고 선택지를 제한하지 않는다: 침해사고인지, 장애가 공격 때문인지는
 * 화면이 알 수 없어 운영 주체가 판단하고 사유를 남긴다.
 */

type Translate = ReturnType<typeof useKaslAdminT>;

export interface IntrusionFormValues {
  title: string;
  knownAt: string;
  knownHow: string;
  occurredNote: string;
  cause: string;
  damage: string;
  response: string;
  prevention: string;
  outage: Outage | '';
  outageFrom: string;
  outageUntil: string;
  userInfoImpact: UserInfoImpact | '';
  userInfoNote: string;
  reportStatus: ReportStatus | '';
  reportedAt: string;
  reportNote: string;
  followUpReportNote: string;
  lateReason: string;
  userNoticeStatus: UserNoticeStatus | '';
  userNoticedAt: string;
  userNoticeNote: string;
  reliefStatus: ReliefStatus;
  reliefSubmittedOn: string;
  reliefExtended: OptionalDateMode;
  reliefExtendedUntil: string;
  reliefNote: string;
}

export type IntrusionField = Exclude<keyof IntrusionFormValues, 'reliefExtended'>;
export type IntrusionErrors = Partial<Record<IntrusionField, string>>;

/** 입력란의 차례(첫 오류로 초점을 옮길 때 사용한다) */
const FIELD_ORDER: readonly IntrusionField[] = [
  'title',
  'knownAt',
  'knownHow',
  'occurredNote',
  'cause',
  'damage',
  'response',
  'outage',
  'outageFrom',
  'outageUntil',
  'userInfoImpact',
  'userInfoNote',
  'reportStatus',
  'reportedAt',
  'reportNote',
  'followUpReportNote',
  'lateReason',
  'userNoticeStatus',
  'userNoticedAt',
  'userNoticeNote',
  'reliefStatus',
  'reliefSubmittedOn',
  'reliefExtendedUntil',
  'reliefNote',
  'prevention',
];

export const emptyIntrusionValues = (): IntrusionFormValues => ({
  title: '',
  knownAt: '',
  knownHow: '',
  occurredNote: '',
  cause: '',
  damage: '',
  response: '',
  prevention: '',
  outage: '',
  outageFrom: '',
  outageUntil: '',
  userInfoImpact: '',
  userInfoNote: '',
  reportStatus: '',
  reportedAt: '',
  reportNote: '',
  followUpReportNote: '',
  lateReason: '',
  userNoticeStatus: '',
  userNoticedAt: '',
  userNoticeNote: '',
  reliefStatus: 'PENDING',
  reliefSubmittedOn: '',
  reliefExtended: 'none',
  reliefExtendedUntil: '',
  reliefNote: '',
});

const local = (instant: string | null): string => (instant === null ? '' : kstLocal(instant));

/** 기록의 지금 값을 입력란의 값으로 */
export function intrusionFormValues({ values }: IntrusionIncident): IntrusionFormValues {
  return {
    title: values.title,
    knownAt: kstLocal(values.knownAt),
    knownHow: values.knownHow,
    occurredNote: values.occurredNote ?? '',
    cause: values.cause ?? '',
    damage: values.damage ?? '',
    response: values.response ?? '',
    prevention: values.prevention ?? '',
    outage: values.outage,
    outageFrom: local(values.outageFrom),
    outageUntil: local(values.outageUntil),
    userInfoImpact: values.userInfoImpact,
    userInfoNote: values.userInfoNote ?? '',
    reportStatus: values.reportStatus,
    reportedAt: local(values.reportedAt),
    reportNote: values.reportNote ?? '',
    followUpReportNote: values.followUpReportNote ?? '',
    lateReason: values.lateReason ?? '',
    userNoticeStatus: values.userNoticeStatus,
    userNoticedAt: local(values.userNoticedAt),
    userNoticeNote: values.userNoticeNote ?? '',
    reliefStatus: values.reliefStatus ?? 'PENDING',
    reliefSubmittedOn: values.reliefSubmittedOn ?? '',
    reliefExtended: values.reliefExtendedUntil === null ? 'none' : 'date',
    reliefExtendedUntil: values.reliefExtendedUntil ?? '',
    reliefNote: values.reliefNote ?? '',
  };
}

/** 유출 사고에서 만들 때 채우는 값. 유출 사고에 입력한 침해사고 신고도 옮겨 기록한다: 등록하면 유출 사고 쪽은 비워진다 */
export function valuesFromPrivacyIncident(incident: PrivacyIncident): IntrusionFormValues {
  return {
    ...emptyIntrusionValues(),
    title: incident.title,
    knownAt: kstLocal(incident.knownAt),
    knownHow: incident.knownHow,
    userInfoImpact: 'PERSONAL',
    reportStatus: incident.intrusionReportStatus ?? '',
    reportedAt: local(incident.intrusionReportedAt),
    reportNote: incident.intrusionReportNote ?? '',
    lateReason:
      incident.intrusionReportedAt !== null &&
      incident.intrusionReportDeadline !== null &&
      Date.parse(incident.intrusionReportedAt) > Date.parse(incident.intrusionReportDeadline)
        ? (incident.lateReason ?? '')
        : '',
  };
}

const HOUR = 3_600_000;

/** 신고했거나 다른 신고로 갈음했을 때만 피해구제 사항 제출을 묻는다 */
const asksRelief = (status: ReportStatus | '') => status === 'REPORTED' || status === 'COVERED';

/** 신고가 기한을 넘겼는지. 넘겼으면 사유를 받는다 */
function reportLate(values: IntrusionFormValues, rules: IntrusionRules): boolean {
  const known = kstLocalInstant(values.knownAt);
  const reported = kstLocalInstant(values.reportedAt);
  return (
    values.reportStatus === 'REPORTED' &&
    known !== null &&
    reported !== null &&
    Date.parse(reported) > Date.parse(known) + rules.reportDeadlineHours * HOUR
  );
}

/** 연장받지 않은 제출 기한(신고한 날부터 14일)과 연장받을 수 있는 날의 처음과 끝. 신고한 날을 모르면 null */
function reliefDates(values: IntrusionFormValues, rules: IntrusionRules) {
  if (values.reportStatus !== 'REPORTED' || kstLocalInstant(values.reportedAt) === null) {
    return null;
  }
  const deadline = addDays(splitKstLocal(values.reportedAt).date, rules.reliefDeadlineDays);
  return {
    deadline,
    from: addDays(deadline, 1),
    until: addDays(deadline, rules.reliefMaxExtensionDays),
  };
}

const optional = (text: string): string | null => (text.trim() === '' ? null : text.trim());

/**
 * 입력란의 값을 확인해 요청으로 만든다. 서버의 검사(`IntrusionIncidents.check`)와 같은 규칙이다. 틀렸으면 오류를 돌려준다
 */
export function readIntrusion(
  values: IntrusionFormValues,
  t: Translate,
  context: { rules: IntrusionRules; now: number; date: (day: string) => string },
): { request: IntrusionRequestValues } | { errors: IntrusionErrors } {
  const { now, rules } = context;
  const errors: IntrusionErrors = {};
  const past = (text: string) => {
    const instant = kstLocalInstant(text);
    return instant === null || Date.parse(instant) > now ? null : instant;
  };
  if (values.title.trim() === '') errors.title = t('kasl.intrusionIncidents.error.title');
  const knownAt = past(values.knownAt);
  if (knownAt === null) errors.knownAt = t('kasl.intrusionIncidents.error.knownAt');
  if (values.knownHow.trim() === '') {
    errors.knownHow = t('kasl.intrusionIncidents.error.knownHow');
  }
  const sinceKnown = (text: string) => {
    const instant = past(text);
    return instant === null || (knownAt !== null && Date.parse(instant) < Date.parse(knownAt))
      ? null
      : instant;
  };

  let outageFrom: string | null = null;
  let outageUntil: string | null = null;
  if (values.outage === '') {
    errors.outage = t('kasl.intrusionIncidents.error.outage');
  } else if (values.outage === 'YES') {
    outageFrom = past(values.outageFrom);
    if (outageFrom === null) errors.outageFrom = t('kasl.intrusionIncidents.error.outageFrom');
    if (values.outageUntil !== '') {
      outageUntil = past(values.outageUntil);
      if (
        outageUntil === null ||
        (outageFrom !== null && Date.parse(outageUntil) < Date.parse(outageFrom))
      ) {
        errors.outageUntil = t('kasl.intrusionIncidents.error.outageUntil');
      }
    }
  }

  if (values.userInfoImpact === '') {
    errors.userInfoImpact = t('kasl.intrusionIncidents.error.userInfoImpact');
  } else if (values.userInfoImpact === 'OTHER' && values.userInfoNote.trim() === '') {
    errors.userInfoNote = t('kasl.intrusionIncidents.error.userInfoNote');
  }

  let reportedAt: string | null = null;
  if (values.reportStatus === '') {
    errors.reportStatus = t('kasl.intrusionIncidents.error.reportStatus');
  } else if (values.reportStatus === 'REPORTED') {
    reportedAt = sinceKnown(values.reportedAt);
    if (reportedAt === null) errors.reportedAt = t('kasl.intrusionIncidents.error.reportedAt');
  } else if (values.reportStatus !== 'PENDING' && values.reportNote.trim() === '') {
    errors.reportNote = t(`kasl.intrusionIncidents.error.reportNote.${values.reportStatus}`);
  }
  if (reportLate(values, rules) && values.lateReason.trim() === '') {
    errors.lateReason = t('kasl.intrusionIncidents.error.lateReason');
  }

  let userNoticedAt: string | null = null;
  if (values.userNoticeStatus === '') {
    errors.userNoticeStatus = t('kasl.intrusionIncidents.error.userNoticeStatus');
  } else if (values.userNoticeStatus === 'NOTIFIED') {
    userNoticedAt = sinceKnown(values.userNoticedAt);
    if (userNoticedAt === null) {
      errors.userNoticedAt = t('kasl.intrusionIncidents.error.userNoticedAt');
    }
  } else if (values.userNoticeStatus !== 'PENDING' && values.userNoticeNote.trim() === '') {
    errors.userNoticeNote = t(
      `kasl.intrusionIncidents.error.userNoticeNote.${values.userNoticeStatus}`,
    );
  }

  const relief = asksRelief(values.reportStatus);
  const dates = reliefDates(values, rules);
  const extended = dates !== null && values.reliefExtended === 'date';
  if (relief) {
    if (values.reliefStatus === 'SUBMITTED') {
      const since = values.reportStatus === 'REPORTED' ? values.reportedAt : values.knownAt;
      if (
        values.reliefSubmittedOn === '' ||
        values.reliefSubmittedOn > instantToKst(now).date ||
        values.reliefSubmittedOn < splitKstLocal(since).date
      ) {
        errors.reliefSubmittedOn = t('kasl.intrusionIncidents.error.reliefSubmittedOn');
      }
    }
    if (values.reliefStatus === 'NOT_SUBMITTED' && values.reliefNote.trim() === '') {
      errors.reliefNote = t('kasl.intrusionIncidents.error.reliefNote');
    }
    if (
      extended &&
      (values.reliefExtendedUntil === '' ||
        values.reliefExtendedUntil < dates.from ||
        values.reliefExtendedUntil > dates.until)
    ) {
      errors.reliefExtendedUntil = t('kasl.intrusionIncidents.error.reliefExtendedUntil', {
        from: context.date(dates.from),
        until: context.date(dates.until),
      });
    }
  }
  if (Object.keys(errors).length > 0) return { errors };
  return {
    request: {
      title: values.title.trim(),
      knownAt,
      knownHow: values.knownHow.trim(),
      occurredNote: optional(values.occurredNote),
      cause: optional(values.cause),
      damage: optional(values.damage),
      response: optional(values.response),
      prevention: optional(values.prevention),
      outage: values.outage || null,
      outageFrom,
      outageUntil,
      userInfoImpact: values.userInfoImpact || null,
      userInfoNote: values.userInfoImpact === 'NONE' ? null : optional(values.userInfoNote),
      reportStatus: values.reportStatus || null,
      reportedAt,
      reportNote: optional(values.reportNote),
      followUpReportNote: optional(values.followUpReportNote),
      lateReason: optional(values.lateReason),
      userNoticeStatus: values.userNoticeStatus || null,
      userNoticedAt,
      userNoticeNote: optional(values.userNoticeNote),
      reliefStatus: relief ? values.reliefStatus : null,
      reliefSubmittedOn:
        relief && values.reliefStatus === 'SUBMITTED' ? values.reliefSubmittedOn : null,
      reliefExtendedUntil: relief && extended ? values.reliefExtendedUntil : null,
      reliefNote: relief ? optional(values.reliefNote) : null,
    },
  };
}

const isIntrusionField = (field: string): field is IntrusionField =>
  (FIELD_ORDER as readonly string[]).includes(field);

/** 서버의 오류를 입력란의 오류로. 입력란이 없는 오류는 `rest`로 돌려준다 */
export function intrusionErrorsFrom(fieldErrors: readonly FieldError[]): {
  errors: IntrusionErrors;
  rest: FieldError[];
} {
  const errors: IntrusionErrors = {};
  const rest: FieldError[] = [];
  for (const fieldError of fieldErrors) {
    // 서버는 값 묶음(`values`) 안의 입력란 이름을 그대로 돌려준다
    const field = fieldError.field.replace(/^values\./, '');
    if (isIntrusionField(field)) errors[field] ??= fieldError.message;
    else rest.push(fieldError);
  }
  return { errors, rest };
}

/** 입력란의 오류. 값을 수정한 입력란의 오류는 지운다. 다른 입력란의 답에 달린 오류는 그 답과 함께 본다 */
export function useIntrusionErrors(values: IntrusionFormValues) {
  const report = `${values.reportStatus} ${values.knownAt} ${values.reportedAt}`;
  return useFieldErrors<IntrusionErrors>({
    ...values,
    outageFrom: `${values.outage} ${values.outageFrom}`,
    outageUntil: `${values.outage} ${values.outageFrom} ${values.outageUntil}`,
    userInfoNote: `${values.userInfoImpact} ${values.userInfoNote}`,
    reportedAt: report,
    reportNote: `${values.reportStatus} ${values.reportNote}`,
    lateReason: `${report} ${values.lateReason}`,
    userNoticedAt: `${values.userNoticeStatus} ${values.knownAt} ${values.userNoticedAt}`,
    userNoticeNote: `${values.userNoticeStatus} ${values.userNoticeNote}`,
    reliefSubmittedOn: `${report} ${values.reliefStatus} ${values.reliefSubmittedOn}`,
    reliefExtendedUntil: `${report} ${values.reliefExtended} ${values.reliefExtendedUntil}`,
    reliefNote: `${values.reliefStatus} ${values.reliefNote}`,
  });
}

/** 입력란마다의 요소. 첫 오류 입력란으로 초점을 옮기는 데 사용한다 */
export function useIntrusionFieldRefs() {
  const [elements] = useState(() => new Map<IntrusionField, HTMLElement>());
  const refFor = (field: IntrusionField) => (element: HTMLElement | null) => {
    if (element === null) elements.delete(field);
    else elements.set(field, element);
  };
  const focusFirst = (errors: IntrusionErrors) => {
    const first = FIELD_ORDER.find((field) => errors[field] !== undefined);
    const element = first === undefined ? undefined : elements.get(first);
    if (element !== undefined) focusByCode(element);
  };
  return { refFor, focusFirst };
}

function Group({ name, legend, children }: { name: string; legend: string; children: ReactNode }) {
  return (
    <fieldset
      className="border-line rounded-card flex flex-col gap-4 border p-4"
      data-kasl-intrusion-group={name}
    >
      <legend className="px-1 font-bold">{legend}</legend>
      {children}
    </fieldset>
  );
}

/** 장애가 이어진 시간을 시간과 분으로 */
const span = (from: number, until: number) => {
  const minutes = Math.max(0, Math.floor((until - from) / 60_000));
  return { hours: Math.floor(minutes / 60), minutes: minutes % 60 };
};

export function IntrusionFields({
  values,
  errors,
  refs,
  facts,
  rules,
  starting = false,
  onChange,
}: {
  values: IntrusionFormValues;
  errors: IntrusionErrors;
  refs: Pick<ReturnType<typeof useIntrusionFieldRefs>, 'refFor'>;
  facts: ProviderFacts;
  rules: IntrusionRules;
  /** 등록할 때는 대개 모르는 입력란(발생 일시, 원인, 피해, 대응, 재발 방지, 제출)을 제외한다 */
  starting?: boolean;
  onChange: (values: IntrusionFormValues) => void;
}) {
  const t = useKaslAdminT();
  const locale = useLocale();
  const lawBasis = useLawBasis();
  const { refFor } = refs;
  const [now] = useState(() => Date.now());
  const set = <Field extends keyof IntrusionFormValues>(
    field: Field,
    value: IntrusionFormValues[Field],
  ) => {
    onChange({ ...values, [field]: value });
  };
  const outageFrom = values.outage === 'YES' ? kstLocalInstant(values.outageFrom) : null;
  const outageUntil = values.outage === 'YES' ? kstLocalInstant(values.outageUntil) : null;
  const outageSpan =
    outageFrom === null
      ? null
      : span(Date.parse(outageFrom), outageUntil === null ? now : Date.parse(outageUntil));
  const targets = noticeTargetsOf(
    { outageFrom, outageUntil, userInfoImpact: values.userInfoImpact },
    rules,
    now,
  );
  const answered = values.outage !== '' && values.userInfoImpact !== '';
  const late = reportLate(values, rules);
  const dates = reliefDates(values, rules);

  const longText = (field: 'occurredNote' | 'cause' | 'damage' | 'response', maxLength: number) => (
    <TextAreaField
      label={t(`kasl.intrusionIncidents.field.${field}`)}
      help={t(`kasl.intrusionIncidents.field.${field}.help`)}
      basis={lawBasis(
        'networkActDecree',
        t('kasl.intrusionIncidents.field.facts.basis.article'),
        t('kasl.intrusionIncidents.field.facts.basis.summary'),
      )}
      rows={3}
      maxLength={maxLength}
      autoComplete="off"
      value={values[field]}
      error={errors[field]}
      inputRef={refFor(field)}
      onChange={(value) => {
        set(field, value);
      }}
    />
  );

  return (
    <>
      {/* 등록 화면은 위의 안내에 이미 있다 */}
      {!starting && (
        <p data-kasl-intrusion-no-personal="">{t('kasl.intrusionIncidents.noPersonalData')}</p>
      )}
      <TextField
        label={t('kasl.intrusionIncidents.field.title')}
        help={t('kasl.intrusionIncidents.field.title.help')}
        required
        maxLength={200}
        autoComplete="off"
        value={values.title}
        error={errors.title}
        inputRef={refFor('title')}
        onChange={(value) => {
          set('title', value);
        }}
      />
      <DateTimeField
        label={t('kasl.intrusionIncidents.field.knownAt')}
        help={t('kasl.intrusionIncidents.field.knownAt.help')}
        basis={lawBasis(
          'networkAct',
          t('kasl.intrusionIncidents.field.knownAt.help.basis.article'),
          t('kasl.intrusionIncidents.field.knownAt.help.basis.summary'),
        )}
        required
        nowButton
        value={values.knownAt}
        error={errors.knownAt}
        inputRef={refFor('knownAt')}
        onChange={(value) => {
          set('knownAt', value);
        }}
      />
      <TextAreaField
        label={t('kasl.intrusionIncidents.field.knownHow')}
        help={t('kasl.intrusionIncidents.field.knownHow.help')}
        required
        rows={3}
        maxLength={500}
        autoComplete="off"
        value={values.knownHow}
        error={errors.knownHow}
        inputRef={refFor('knownHow')}
        onChange={(value) => {
          set('knownHow', value);
        }}
      />
      {!starting && (
        <>
          {longText('occurredNote', 500)}
          {longText('cause', 1000)}
          {longText('damage', 1000)}
          {longText('response', 1000)}
        </>
      )}

      <Group name="outage" legend={t('kasl.intrusionIncidents.outage.legend')}>
        <RadioGroupField
          label={t('kasl.intrusionIncidents.field.outage')}
          subject={t('kasl.intrusionIncidents.field.outage.short')}
          help={t('kasl.intrusionIncidents.field.outage.help', {
            hours: rules.noticeMinOutageHours,
          })}
          basis={lawBasis(
            'networkActDecree',
            t('kasl.intrusionIncidents.field.outage.help.basis.article'),
            t('kasl.intrusionIncidents.field.outage.help.basis.summary'),
          )}
          name="outage"
          required
          value={values.outage}
          error={errors.outage}
          inputRef={refFor('outage')}
          onChange={(value) => {
            set('outage', value as Outage);
          }}
          options={OUTAGES.map((outage) => ({
            value: outage,
            label: t(`kasl.intrusionIncidents.outage.${outage}`),
          }))}
        />
        {values.outage === 'YES' && (
          <>
            <DateTimeField
              label={t('kasl.intrusionIncidents.field.outageFrom')}
              help={t('kasl.intrusionIncidents.field.outageFrom.help')}
              required
              nowButton
              value={values.outageFrom}
              error={errors.outageFrom}
              inputRef={refFor('outageFrom')}
              onChange={(value) => {
                set('outageFrom', value);
              }}
            />
            <DateTimeField
              label={t('kasl.intrusionIncidents.field.outageUntil')}
              help={t('kasl.intrusionIncidents.field.outageUntil.help')}
              nowButton
              value={values.outageUntil}
              error={errors.outageUntil}
              inputRef={refFor('outageUntil')}
              onChange={(value) => {
                set('outageUntil', value);
              }}
            />
            {outageSpan !== null && (
              <p className="font-bold" data-kasl-intrusion-outage-span="">
                {t(
                  outageUntil === null
                    ? 'kasl.intrusionIncidents.outage.ongoing'
                    : 'kasl.intrusionIncidents.outage.duration',
                  {
                    hours: formatNumber(outageSpan.hours, locale),
                    minutes: outageSpan.minutes,
                  },
                )}
              </p>
            )}
          </>
        )}
      </Group>

      <Group name="impact" legend={t('kasl.intrusionIncidents.impact.legend')}>
        <RadioGroupField
          label={t('kasl.intrusionIncidents.field.userInfoImpact')}
          subject={t('kasl.intrusionIncidents.field.userInfoImpact.short')}
          help={t('kasl.intrusionIncidents.field.userInfoImpact.help')}
          basis={lawBasis(
            'networkActDecree',
            t('kasl.intrusionIncidents.field.userInfoImpact.help.basis.article'),
            t('kasl.intrusionIncidents.field.userInfoImpact.help.basis.summary'),
          )}
          name="userInfoImpact"
          required
          value={values.userInfoImpact}
          error={errors.userInfoImpact}
          inputRef={refFor('userInfoImpact')}
          onChange={(value) => {
            set('userInfoImpact', value as UserInfoImpact);
          }}
          options={USER_INFO_IMPACTS.map((impact) => ({
            value: impact,
            label: t(`kasl.intrusionIncidents.impact.${impact}`),
            help: t(`kasl.intrusionIncidents.impact.${impact}.help`),
          }))}
        />
        {values.userInfoImpact !== '' && values.userInfoImpact !== 'NONE' && (
          <TextAreaField
            label={t('kasl.intrusionIncidents.field.userInfoNote')}
            help={t(`kasl.intrusionIncidents.field.userInfoNote.help.${values.userInfoImpact}`)}
            required={values.userInfoImpact === 'OTHER'}
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={values.userInfoNote}
            error={errors.userInfoNote}
            inputRef={refFor('userInfoNote')}
            onChange={(value) => {
              set('userInfoNote', value);
            }}
          />
        )}
      </Group>

      <Group name="report" legend={t('kasl.intrusionIncidents.report.legend')}>
        <ProviderConflictNotice conflict={facts.providerConflict} />
        <HelpParagraph
          subject={t('kasl.intrusionIncidents.report.legend')}
          basis={lawBasis(
            'networkAct',
            t('kasl.privacyIncidents.intrusion.duty.basis.article'),
            t('kasl.privacyIncidents.intrusion.duty.basis.summary'),
          )}
        >
          {t(
            facts.provider
              ? 'kasl.privacyIncidents.intrusion.duty'
              : 'kasl.privacyIncidents.intrusion.voluntary',
          )}
        </HelpParagraph>
        <ReportPlace kind="intrusion" />
        <RadioGroupField
          label={t('kasl.intrusionIncidents.field.reportStatus')}
          help={t('kasl.intrusionIncidents.field.reportStatus.help')}
          name="reportStatus"
          required
          value={values.reportStatus}
          error={errors.reportStatus}
          inputRef={refFor('reportStatus')}
          onChange={(value) => {
            set('reportStatus', value as ReportStatus);
          }}
          options={INTRUSION_REPORT_STATUSES.map((status) => ({
            value: status,
            label: t(`kasl.privacyIncidents.intrusionStatus.${status}`),
            help: t(
              status === 'COVERED'
                ? 'kasl.intrusionIncidents.reportStatus.COVERED.help'
                : `kasl.privacyIncidents.intrusionStatus.${status}.help`,
            ),
          }))}
        />
        {values.reportStatus === 'REPORTED' && (
          <DateTimeField
            label={t('kasl.intrusionIncidents.field.reportedAt')}
            help={t('kasl.intrusionIncidents.field.reportedAt.help')}
            required
            nowButton
            value={values.reportedAt}
            error={errors.reportedAt}
            inputRef={refFor('reportedAt')}
            onChange={(value) => {
              set('reportedAt', value);
            }}
          />
        )}
        {(late || errors.lateReason !== undefined || values.lateReason !== '') && (
          <TextAreaField
            label={t('kasl.intrusionIncidents.field.lateReason')}
            help={t('kasl.intrusionIncidents.field.lateReason.help')}
            required={late}
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={values.lateReason}
            error={errors.lateReason}
            inputRef={refFor('lateReason')}
            onChange={(value) => {
              set('lateReason', value);
            }}
          />
        )}
        {values.reportStatus !== '' && (
          <TextAreaField
            label={t(`kasl.intrusionIncidents.field.reportNote.${values.reportStatus}`)}
            help={t(`kasl.intrusionIncidents.field.reportNote.help.${values.reportStatus}`)}
            required={values.reportStatus === 'COVERED' || values.reportStatus === 'NOT_APPLICABLE'}
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={values.reportNote}
            error={errors.reportNote}
            inputRef={refFor('reportNote')}
            onChange={(value) => {
              set('reportNote', value);
            }}
          />
        )}
        {!starting && asksRelief(values.reportStatus) && (
          <TextAreaField
            label={t('kasl.intrusionIncidents.field.followUpReportNote')}
            help={t('kasl.intrusionIncidents.field.followUpReportNote.help')}
            basis={lawBasis(
              'networkActDecree',
              t('kasl.intrusionIncidents.field.followUpReportNote.help.basis.article'),
              t('kasl.intrusionIncidents.field.followUpReportNote.help.basis.summary'),
            )}
            rows={2}
            maxLength={1000}
            autoComplete="off"
            value={values.followUpReportNote}
            error={errors.followUpReportNote}
            inputRef={refFor('followUpReportNote')}
            onChange={(value) => {
              set('followUpReportNote', value);
            }}
          />
        )}
      </Group>

      <Group name="notice" legend={t('kasl.intrusionIncidents.notice.legend')}>
        <HelpParagraph
          subject={t('kasl.intrusionIncidents.notice.legend')}
          basis={lawBasis(
            'networkAct',
            t('kasl.privacyIncidents.intrusion.userNotice.basis.article'),
            t('kasl.privacyIncidents.intrusion.userNotice.basis.summary'),
          )}
        >
          {t(
            facts.provider
              ? 'kasl.intrusionIncidents.notice.duty'
              : 'kasl.intrusionIncidents.notice.voluntary',
          )}
        </HelpParagraph>
        {targets.length > 0 && (
          <Notice tone="info" title={t('kasl.intrusionIncidents.notice.target.title')}>
            <span data-kasl-intrusion-targets={targets.join(' ')}>
              {targets
                .map((target) =>
                  t(`kasl.intrusionIncidents.notice.target.${target}`, {
                    hours: rules.noticeMinOutageHours,
                  }),
                )
                .join(' ')}
            </span>
          </Notice>
        )}
        {targets.length === 0 && answered && (
          <HelpParagraph
            subject={t('kasl.intrusionIncidents.notice.noTarget.subject')}
            basis={lawBasis(
              'networkActDecree',
              t('kasl.intrusionIncidents.notice.noTarget.basis.article'),
              t('kasl.intrusionIncidents.notice.noTarget.basis.summary'),
            )}
          >
            {t('kasl.intrusionIncidents.notice.noTarget')}
          </HelpParagraph>
        )}
        <NoticeGuide />
        <RadioGroupField
          label={t('kasl.intrusionIncidents.field.userNoticeStatus')}
          help={t('kasl.intrusionIncidents.field.userNoticeStatus.help')}
          name="userNoticeStatus"
          required
          value={values.userNoticeStatus}
          error={errors.userNoticeStatus}
          inputRef={refFor('userNoticeStatus')}
          onChange={(value) => {
            set('userNoticeStatus', value as UserNoticeStatus);
          }}
          options={USER_NOTICE_STATUSES.map((status) => ({
            value: status,
            label: t(`kasl.intrusionIncidents.noticeStatus.${status}`),
            help: t(`kasl.intrusionIncidents.noticeStatus.${status}.help`),
          }))}
        />
        {values.userNoticeStatus === 'COVERED' && (
          <Notice tone="info" title={t('kasl.intrusionIncidents.notice.covered.title')}>
            {t('kasl.intrusionIncidents.notice.covered.body')}
          </Notice>
        )}
        {values.userNoticeStatus === 'NOT_REQUIRED' && targets.length > 0 && (
          <div data-kasl-intrusion-not-required="">
            <Notice tone="warning" title={t('kasl.intrusionIncidents.notice.notRequired.title')}>
              {facts.provider ? (
                <HelpParagraph
                  subject={t('kasl.intrusionIncidents.notice.notRequired.title')}
                  basis={lawBasis(
                    'networkAct',
                    t('kasl.intrusionIncidents.notice.notRequired.basis.article'),
                    t('kasl.intrusionIncidents.notice.notRequired.basis.summary'),
                  )}
                >
                  {t('kasl.intrusionIncidents.notice.notRequired.provider')}
                </HelpParagraph>
              ) : (
                t('kasl.intrusionIncidents.notice.notRequired.voluntary')
              )}
            </Notice>
          </div>
        )}
        {values.userNoticeStatus === 'NOTIFIED' && (
          <DateTimeField
            label={t('kasl.intrusionIncidents.field.userNoticedAt')}
            help={t('kasl.intrusionIncidents.field.userNoticedAt.help')}
            required
            nowButton
            value={values.userNoticedAt}
            error={errors.userNoticedAt}
            inputRef={refFor('userNoticedAt')}
            onChange={(value) => {
              set('userNoticedAt', value);
            }}
          />
        )}
        {values.userNoticeStatus !== '' && (
          <TextAreaField
            label={t(`kasl.intrusionIncidents.field.userNoticeNote.${values.userNoticeStatus}`)}
            help={t(`kasl.intrusionIncidents.field.userNoticeNote.help.${values.userNoticeStatus}`)}
            required={
              values.userNoticeStatus === 'COVERED' || values.userNoticeStatus === 'NOT_REQUIRED'
            }
            rows={3}
            maxLength={1000}
            autoComplete="off"
            value={values.userNoticeNote}
            error={errors.userNoticeNote}
            inputRef={refFor('userNoticeNote')}
            onChange={(value) => {
              set('userNoticeNote', value);
            }}
          />
        )}
      </Group>

      {!starting && asksRelief(values.reportStatus) && (
        <Group name="relief" legend={t('kasl.intrusionIncidents.relief.legend')}>
          <HelpParagraph
            subject={t('kasl.intrusionIncidents.relief.legend')}
            basis={lawBasis(
              'networkActDecree',
              t('kasl.privacyIncidents.intrusion.relief.basis.article'),
              t('kasl.privacyIncidents.intrusion.relief.basis.summary'),
            )}
          >
            {t(
              facts.provider
                ? 'kasl.privacyIncidents.intrusion.relief'
                : 'kasl.privacyIncidents.intrusion.relief.voluntary',
            )}
          </HelpParagraph>
          {dates !== null && (
            <p className="font-bold">
              {t('kasl.intrusionIncidents.relief.deadline', {
                date: formatDate(dates.deadline, locale),
                days: rules.reliefDeadlineDays,
              })}
            </p>
          )}
          {values.reportStatus === 'COVERED' && (
            <p>{t('kasl.intrusionIncidents.relief.covered')}</p>
          )}
          <RadioGroupField
            label={t('kasl.intrusionIncidents.field.reliefStatus')}
            help={t('kasl.intrusionIncidents.field.reliefStatus.help')}
            name="reliefStatus"
            required
            value={values.reliefStatus}
            error={errors.reliefStatus}
            inputRef={refFor('reliefStatus')}
            onChange={(value) => {
              set('reliefStatus', value as ReliefStatus);
            }}
            options={RELIEF_STATUSES.map((status) => ({
              value: status,
              label: t(`kasl.intrusionIncidents.reliefStatus.${status}`),
              help: t(`kasl.intrusionIncidents.reliefStatus.${status}.help`),
            }))}
          />
          {values.reliefStatus === 'NOT_SUBMITTED' && facts.provider && (
            <Notice tone="warning" title={t('kasl.intrusionIncidents.relief.notSubmitted.title')}>
              {t('kasl.intrusionIncidents.relief.notSubmitted.provider')}
            </Notice>
          )}
          {values.reliefStatus === 'SUBMITTED' && (
            <TextField
              label={t('kasl.intrusionIncidents.field.reliefSubmittedOn')}
              help={t('kasl.intrusionIncidents.field.reliefSubmittedOn.help')}
              type="date"
              required
              autoComplete="off"
              max={instantToKst(now).date}
              value={values.reliefSubmittedOn}
              error={errors.reliefSubmittedOn}
              inputRef={refFor('reliefSubmittedOn')}
              onChange={(value) => {
                set('reliefSubmittedOn', value);
              }}
            />
          )}
          {dates !== null && (
            <OptionalDateField
              name="reliefExtended"
              label={t('kasl.intrusionIncidents.field.reliefExtended')}
              help={t('kasl.intrusionIncidents.field.reliefExtended.help')}
              noneLabel={t('kasl.intrusionIncidents.reliefExtended.none')}
              dateLabel={t('kasl.intrusionIncidents.reliefExtended.date')}
              dateFieldLabel={t('kasl.intrusionIncidents.field.reliefExtendedUntil')}
              dateHelp={t('kasl.intrusionIncidents.field.reliefExtendedUntil.help', {
                days: rules.reliefMaxExtensionDays,
              })}
              mode={values.reliefExtended}
              onModeChange={(mode) => {
                set('reliefExtended', mode);
              }}
              date={values.reliefExtendedUntil}
              onDateChange={(date) => {
                set('reliefExtendedUntil', date);
              }}
              error={errors.reliefExtendedUntil}
              dateRef={refFor('reliefExtendedUntil')}
              min={dates.from}
              max={dates.until}
            />
          )}
          <TextAreaField
            label={t(
              values.reliefStatus === 'NOT_SUBMITTED'
                ? 'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED'
                : 'kasl.intrusionIncidents.field.reliefNote',
            )}
            help={t(
              values.reliefStatus === 'NOT_SUBMITTED'
                ? 'kasl.intrusionIncidents.field.reliefNote.NOT_SUBMITTED.help'
                : 'kasl.intrusionIncidents.field.reliefNote.help',
            )}
            required={values.reliefStatus === 'NOT_SUBMITTED'}
            rows={2}
            maxLength={500}
            autoComplete="off"
            value={values.reliefNote}
            error={errors.reliefNote}
            inputRef={refFor('reliefNote')}
            onChange={(value) => {
              set('reliefNote', value);
            }}
          />
        </Group>
      )}
      {!starting && (
        <TextAreaField
          label={t('kasl.intrusionIncidents.field.prevention')}
          help={t('kasl.intrusionIncidents.field.prevention.help')}
          basis={lawBasis(
            'networkAct',
            t('kasl.intrusionIncidents.field.prevention.help.basis.article'),
            t('kasl.intrusionIncidents.field.prevention.help.basis.summary'),
          )}
          rows={3}
          maxLength={1000}
          autoComplete="off"
          value={values.prevention}
          error={errors.prevention}
          inputRef={refFor('prevention')}
          onChange={(value) => {
            set('prevention', value);
          }}
        />
      )}
    </>
  );
}

/** 이용자에게 알릴 다섯 가지와 방법 (시행령 제58조의9 ②~⑤) */
export function NoticeGuide() {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  return (
    <div className="flex flex-col gap-2" data-kasl-intrusion-notice-items="">
      <p className="font-bold">{t('kasl.intrusionIncidents.notice.items.title')}</p>
      <ul className="list-disc ps-5">
        {(['what', 'response', 'users', 'relief', 'contact'] as const).map((item) => (
          <li key={item}>{t(`kasl.intrusionIncidents.notice.items.${item}`)}</li>
        ))}
      </ul>
      <HelpParagraph
        subject={t('kasl.intrusionIncidents.notice.how.subject')}
        basis={lawBasis(
          'networkActDecree',
          t('kasl.intrusionIncidents.notice.how.basis.article'),
          t('kasl.intrusionIncidents.notice.how.basis.summary'),
        )}
      >
        {t('kasl.intrusionIncidents.notice.how')}
      </HelpParagraph>
    </div>
  );
}
