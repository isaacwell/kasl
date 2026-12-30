import { useKaslAdminT } from '../messages/index.ts';
import { useQuery } from '@tanstack/react-query';
import { useState } from 'react';
import type { FieldError } from '../../api/errors.ts';
import { apiKey } from '../../api/query.ts';
import { focusByCode } from '../../headless/a11y/focus.tsx';
import { RequiredMark, FieldError as ErrorText } from '../../ui/form.tsx';
import {
  CheckboxField,
  RadioGroupField,
  TextAreaField,
  NumberField,
  TextField,
} from '../AdminForm.tsx';
import { kstLocal, kstLocalInstant } from '../content/kst.ts';
import { DateTimeField } from '../DateTimeField.tsx';
import {
  INCIDENT_ANSWERS,
  INCIDENT_GROUPS,
  INCIDENT_KINDS,
  INTRUSION_REPORT_STATUSES,
  type IncidentAnswer,
  type IncidentGroup,
  type IncidentKind,
  type IncidentRules,
  type IncidentRequest,
  type IntrusionReportStatus,
  type PrivacyIncident,
  REPORT_STATUSES,
  type ReportStatus,
  PRIVACY_INCIDENT_PROFILE_URL,
  reportRequired,
  type LateDuty,
  reportStatusKey,
  usePrivacyIncidentsApi,
} from './incidents-api.ts';
import { type FieldValues, useFieldErrors } from './field-errors.ts';
import { useLawBasis } from '../legal-basis.ts';
import { LinkedIntrusionNotice } from './IncidentIntrusionLink.tsx';
import { ProviderConflictNotice } from './ProviderConflictNotice.tsx';
import { type ProviderFacts, useSiteLegalFacts } from './provider-facts.ts';
import { ReportPlace } from './ReportPlace.tsx';
import { HelpParagraph } from '../../ui/form.tsx';

/*
 * 사고 열기·고치기의 칸. 열 때는 일곱 칸만 받고, 상세에서는 "사고 정보"와 "신고 기록"을 나눠 고친다.
 * 예·아니요·모름과 신고 기록의 라디오는 기본값이 없다. 필수 칸마다 왜 묻는지를 도움말로 보인다.
 */

type Translate = ReturnType<typeof useKaslAdminT>;

export interface IncidentValues {
  title: string;
  kind: IncidentKind | '';
  knownAt: string;
  /** 유출 가능성으로 적은 사고에서 유출을 확인한 때. 종류를 유출로 바꿀 때만 묻는다 */
  breachConfirmedAt: string;
  knownHow: string;
  occurredNote: string;
  affectedGroups: readonly IncidentGroup[];
  subjectEstimate: string;
  sensitiveOrUnique: IncidentAnswer | '';
  externalIntrusion: IncidentAnswer | '';
  reportStatus: ReportStatus | '';
  reportedAt: string;
  reportNote: string;
  intrusionReportStatus: IntrusionReportStatus | '';
  intrusionReportedAt: string;
  intrusionReportNote: string;
  lateReason: string;
}

export type IncidentField = keyof IncidentValues;
export type IncidentErrors = Partial<Record<IncidentField, string>>;

/** 칸의 차례(첫 오류로 초점을 옮길 때 쓴다) */
const FIELD_ORDER: readonly IncidentField[] = [
  'title',
  'kind',
  'knownAt',
  'breachConfirmedAt',
  'knownHow',
  'occurredNote',
  'affectedGroups',
  'subjectEstimate',
  'sensitiveOrUnique',
  'externalIntrusion',
  'reportStatus',
  'reportedAt',
  'reportNote',
  'intrusionReportStatus',
  'intrusionReportedAt',
  'intrusionReportNote',
  'lateReason',
];

const REPORT_FIELDS: readonly IncidentField[] = [
  'reportStatus',
  'reportedAt',
  'reportNote',
  'intrusionReportStatus',
  'intrusionReportedAt',
  'intrusionReportNote',
  'lateReason',
];

export const isIncidentField = (field: string): field is IncidentField =>
  (FIELD_ORDER as readonly string[]).includes(field);

export const emptyIncidentValues = (): IncidentValues => ({
  title: '',
  kind: '',
  knownAt: '',
  breachConfirmedAt: '',
  knownHow: '',
  occurredNote: '',
  affectedGroups: [],
  subjectEstimate: '',
  sensitiveOrUnique: '',
  externalIntrusion: '',
  reportStatus: '',
  reportedAt: '',
  reportNote: '',
  intrusionReportStatus: '',
  intrusionReportedAt: '',
  intrusionReportNote: '',
  lateReason: '',
});

/** 사고의 지금 값을 칸의 값으로 */
export function incidentValues(incident: PrivacyIncident): IncidentValues {
  return {
    title: incident.title,
    kind: incident.kind,
    knownAt: kstLocal(incident.knownAt),
    breachConfirmedAt:
      incident.breachConfirmedAt === null ? '' : kstLocal(incident.breachConfirmedAt),
    knownHow: incident.knownHow,
    occurredNote: incident.occurredNote ?? '',
    affectedGroups: incident.affectedGroups,
    subjectEstimate: incident.subjectEstimate === null ? '' : String(incident.subjectEstimate),
    sensitiveOrUnique: incident.sensitiveOrUnique,
    externalIntrusion: incident.externalIntrusion,
    reportStatus: incident.reportStatus,
    reportedAt: incident.reportedAt === null ? '' : kstLocal(incident.reportedAt),
    reportNote: incident.reportNote ?? '',
    intrusionReportStatus: incident.intrusionReportStatus ?? '',
    intrusionReportedAt:
      incident.intrusionReportedAt === null ? '' : kstLocal(incident.intrusionReportedAt),
    intrusionReportNote: incident.intrusionReportNote ?? '',
    lateReason: incident.lateReason ?? '',
  };
}

/**
 * 유출을 확인한 때를 묻는지: 유출 가능성으로 적은 사고를 유출로 바꿀 때다. 유출 가능성을 이미 알렸으면 그때부터 72시간 안에 유출
 * 통지를 한다. 처음부터 유출인 사고에는 묻지 않는다
 */
export const asksConfirmedAt = (
  values: Pick<IncidentValues, 'kind'>,
  original: Pick<PrivacyIncident, 'kind' | 'breachConfirmedAt'> | null,
): boolean =>
  values.kind === 'BREACH' &&
  original !== null &&
  (original.kind === 'POSSIBILITY' || original.breachConfirmedAt !== null);

/** 이 사이트의 법적 성격과 입력 확인에 사용하는 법정 값. 민감정보를 다루는 사이트인지는 신고 기준을, 정보통신서비스 제공자인지는 침해사고 신고의 의무를 정한다 */
export interface LegalFacts extends ProviderFacts {
  sensitive: boolean;
  rules: IncidentRules;
}

export function useLegalFacts(): LegalFacts | null {
  const incidents = usePrivacyIncidentsApi();
  const site = useSiteLegalFacts();
  const rules = useQuery({
    queryKey: apiKey(PRIVACY_INCIDENT_PROFILE_URL),
    queryFn: ({ signal }) => incidents.profile(signal),
  });
  return site === null || rules.data === undefined ? null : { ...site, rules: rules.data };
}

const HOUR = 3_600_000;

/**
 * 기한(프로필의 시간)을 넘긴 신고. 넘겼으면 늦은 까닭을 받는다 (시행령 제40조 ① 단서). 보호위원회 신고는 유출된 것을 안 때부터
 * 센다: 유출을 확인한 때가 있으면 그때부터이고, 유출 가능성만 있으면 기한이 없다. 침해사고 신고는 유출과 상관없이 침해사고를 안 때부터다
 */
function lateReports(
  values: IncidentValues,
  rules: IncidentRules,
  original: PrivacyIncident | null,
  linked: boolean,
): Extract<LateDuty, 'report' | 'intrusion'>[] {
  const known = kstLocalInstant(values.knownAt);
  if (known === null) return [];
  const leakKnown = asksConfirmedAt(values, original)
    ? kstLocalInstant(values.breachConfirmedAt)
    : known;
  const at = (local: string, from: string | null, hours: number) => {
    const instant = kstLocalInstant(local);
    return (
      instant !== null && from !== null && Date.parse(instant) > Date.parse(from) + hours * HOUR
    );
  };
  const report =
    values.kind !== 'POSSIBILITY' &&
    values.reportStatus === 'REPORTED' &&
    at(values.reportedAt, leakKnown, rules.reportDeadlineHours);
  const intrusion =
    !linked &&
    values.externalIntrusion !== 'NO' &&
    values.intrusionReportStatus === 'REPORTED' &&
    at(values.intrusionReportedAt, known, rules.intrusionReportDeadlineHours);
  return [...(report ? (['report'] as const) : []), ...(intrusion ? (['intrusion'] as const) : [])];
}

/**
 * 신고 대상인지 판단할 정보주체 수(서버의 `NoticeTally.subjects`와 같은 셈). 입력한 수가 이미 유출 통지를 받은 사람의 가장 적은 수보다
 * 적거나 입력하지 않았으면, 통지 기록에서 가장 많게 센 수로 본다: 겹친 사람을 몰라도 신고 대상을 놓치지 않는다
 */
const subjectsOf = (values: IncidentValues, original: PrivacyIncident | null) => {
  const least = original?.tally.leastSubjects ?? 0;
  const entered = /^\d+$/.test(values.subjectEstimate) ? Number(values.subjectEstimate) : null;
  return entered !== null && entered >= least ? entered : (original?.tally.mostSubjects ?? 0);
};

/** 침해사고 기록과 연결한 사고인지. 연결했으면 침해사고 신고 입력란을 묻지 않는다 */
const isLinked = (original: PrivacyIncident | null): boolean =>
  original !== null && original.intrusionIncidentId !== null;

/**
 * 칸의 값을 확인해 요청으로 만든다(`version`은 부르는 쪽이 붙인다). 서버의 검사(`PrivacyIncidents.check`)와 같은 규칙이다.
 * 틀렸으면 오류를 돌려준다
 */
export function readIncident(
  values: IncidentValues,
  t: Translate,
  context: {
    sensitiveOrganization: boolean;
    rules: IncidentRules;
    now: number;
    /** 고치기 전의 사고. 새로 기록하면 null */
    original: PrivacyIncident | null;
    /** 새로 기록하면서 연결할 침해사고 기록. 연결하면 침해사고 신고는 그 기록에서만 관리한다 */
    intrusionIncidentId?: number | null;
  },
): { request: Omit<IncidentRequest, 'version'> } | { errors: IncidentErrors } {
  const errors: IncidentErrors = {};
  const linkTo = context.intrusionIncidentId ?? null;
  const linked = linkTo !== null || isLinked(context.original);
  const title = values.title.trim();
  if (title === '') errors.title = t('kasl.privacyIncidents.error.title');
  if (values.kind === '') errors.kind = t('kasl.privacyIncidents.error.kind');
  const knownAt = kstLocalInstant(values.knownAt);
  if (knownAt === null || Date.parse(knownAt) > context.now) {
    errors.knownAt = t('kasl.privacyIncidents.error.knownAt');
  }
  const knownHow = values.knownHow.trim();
  if (knownHow === '') errors.knownHow = t('kasl.privacyIncidents.error.knownHow');
  if (values.affectedGroups.length === 0) {
    errors.affectedGroups = t('kasl.privacyIncidents.error.affectedGroups');
  }
  const estimate = values.subjectEstimate.trim();
  if (estimate !== '' && !/^\d{1,9}$/.test(estimate)) {
    errors.subjectEstimate = t('kasl.privacyIncidents.error.subjectEstimate');
  }
  if (values.sensitiveOrUnique === '') {
    errors.sensitiveOrUnique = t('kasl.privacyIncidents.error.sensitiveOrUnique');
  }
  if (values.externalIntrusion === '') {
    errors.externalIntrusion = t('kasl.privacyIncidents.error.externalIntrusion');
  }
  const required = reportRequired(
    {
      kind: values.kind,
      sensitiveOrUnique: values.sensitiveOrUnique,
      externalIntrusion: values.externalIntrusion,
      subjects: subjectsOf(values, context.original),
    },
    context.sensitiveOrganization,
    context.rules,
  );
  const between = (local: string) => {
    const instant = kstLocalInstant(local);
    if (instant === null || Date.parse(instant) > context.now) return null;
    if (knownAt !== null && Date.parse(instant) < Date.parse(knownAt)) return null;
    return instant;
  };
  let breachConfirmedAt: string | null = null;
  if (asksConfirmedAt(values, context.original)) {
    breachConfirmedAt = between(values.breachConfirmedAt);
    if (breachConfirmedAt === null) {
      errors.breachConfirmedAt = t('kasl.privacyIncidents.error.breachConfirmedAt');
    }
  }
  const reportNote = values.reportNote.trim();
  let reportedAt: string | null = null;
  if (values.reportStatus === '') {
    errors.reportStatus = t('kasl.privacyIncidents.error.reportStatus');
  } else if (values.reportStatus === 'REPORTED') {
    reportedAt = between(values.reportedAt);
    if (reportedAt === null) errors.reportedAt = t('kasl.privacyIncidents.error.reportedAt');
  } else if (values.reportStatus === 'NOT_REQUIRED') {
    if (required) errors.reportStatus = t('kasl.privacyIncidents.error.reportRequired');
    else if (reportNote === '') errors.reportNote = t('kasl.privacyIncidents.error.reportNote');
  } else if (values.reportStatus === 'MITIGATED' && reportNote === '') {
    errors.reportNote = t('kasl.privacyIncidents.error.reportMitigatedNote');
  }
  const intrusionExpected =
    !linked && values.externalIntrusion !== '' && values.externalIntrusion !== 'NO';
  const intrusionNote = values.intrusionReportNote.trim();
  let intrusionReportedAt: string | null = null;
  if (intrusionExpected) {
    if (values.intrusionReportStatus === '') {
      errors.intrusionReportStatus = t('kasl.privacyIncidents.error.intrusionReportStatus');
    } else if (values.intrusionReportStatus === 'REPORTED') {
      intrusionReportedAt = between(values.intrusionReportedAt);
      if (intrusionReportedAt === null) {
        errors.intrusionReportedAt = t('kasl.privacyIncidents.error.intrusionReportedAt');
      }
    } else if (values.intrusionReportStatus !== 'PENDING' && intrusionNote === '') {
      errors.intrusionReportNote = t('kasl.privacyIncidents.error.intrusionReportNote');
    }
  }
  const lateReason = values.lateReason.trim();
  if (
    lateReports(values, context.rules, context.original, linked).length > 0 &&
    lateReason === ''
  ) {
    errors.lateReason = t('kasl.privacyIncidents.error.lateReason');
  }
  if (Object.keys(errors).length > 0 || values.kind === '' || knownAt === null) return { errors };
  if (values.sensitiveOrUnique === '' || values.externalIntrusion === '') return { errors };
  if (values.reportStatus === '') return { errors };
  const optional = (text: string) => (text === '' ? null : text);
  return {
    request: {
      title,
      kind: values.kind,
      knownAt,
      breachConfirmedAt,
      knownHow,
      occurredNote: optional(values.occurredNote.trim()),
      affectedGroups: [...values.affectedGroups],
      subjectEstimate: estimate === '' ? null : Number(estimate),
      sensitiveOrUnique: values.sensitiveOrUnique,
      externalIntrusion: values.externalIntrusion,
      reportStatus: values.reportStatus,
      reportedAt,
      reportNote: optional(reportNote),
      intrusionReportStatus:
        intrusionExpected && values.intrusionReportStatus !== ''
          ? values.intrusionReportStatus
          : null,
      intrusionReportedAt,
      intrusionReportNote: intrusionExpected ? optional(intrusionNote) : null,
      lateReason: optional(lateReason),
      intrusionIncidentId: linkTo,
    },
  };
}

/**
 * 사고 기록을 시작할 때의 신고 기록. 시작 폼은 신고했는지를 묻지 않고 "아직 안 함"으로 시작한다: 신고할 때까지 기한 시계와
 * 대시보드 알림이 뜨는 쪽이다. 이미 신고했으면 상세 화면의 신고 기록에서 고친다
 */
export const startedValues = (values: IncidentValues): IncidentValues => ({
  ...values,
  reportStatus: 'PENDING',
  intrusionReportStatus:
    values.externalIntrusion === '' || values.externalIntrusion === 'NO' ? '' : 'PENDING',
});

/** 서버의 오류를 칸의 오류로. 칸이 없는 오류는 `rest`로 돌려준다 */
export function incidentErrorsFrom(fieldErrors: readonly FieldError[]): {
  errors: IncidentErrors;
  rest: FieldError[];
} {
  const errors: IncidentErrors = {};
  const rest: FieldError[] = [];
  for (const fieldError of fieldErrors) {
    if (isIncidentField(fieldError.field)) errors[fieldError.field] ??= fieldError.message;
    else rest.push(fieldError);
  }
  return { errors, rest };
}

/** 사고 칸의 오류. 값을 고친 칸의 오류는 지운다. 다른 칸의 답에 달린 오류는 그 답과 함께 본다 */
export function useIncidentErrors(values: IncidentValues) {
  const report = `${values.reportStatus} ${values.kind} ${values.knownAt} ${values.breachConfirmedAt}`;
  const intrusion = `${values.externalIntrusion} ${values.intrusionReportStatus} ${values.knownAt}`;
  const watched: FieldValues<IncidentErrors> = {
    ...values,
    // 신고해야 하는지는 사고의 종류, 정보주체 수, 민감정보, 외부 불법 접근의 답으로 정해진다
    reportStatus: [
      values.reportStatus,
      values.kind,
      values.subjectEstimate,
      values.sensitiveOrUnique,
      values.externalIntrusion,
    ].join(' '),
    breachConfirmedAt: `${values.kind} ${values.knownAt} ${values.breachConfirmedAt}`,
    reportedAt: `${report} ${values.reportedAt}`,
    reportNote: `${values.reportStatus} ${values.reportNote}`,
    intrusionReportStatus: `${values.externalIntrusion} ${values.intrusionReportStatus}`,
    intrusionReportedAt: `${intrusion} ${values.intrusionReportedAt}`,
    intrusionReportNote: `${values.externalIntrusion} ${values.intrusionReportStatus} ${values.intrusionReportNote}`,
    lateReason: `${report} ${values.reportedAt} ${intrusion} ${values.intrusionReportedAt} ${values.lateReason}`,
  };
  return useFieldErrors<IncidentErrors>(watched);
}

/** 칸마다의 요소. 첫 오류 칸으로 초점을 옮기는 데 쓴다 */
export function useIncidentFieldRefs() {
  const [elements] = useState(() => new Map<IncidentField, HTMLElement>());
  const refFor = (field: IncidentField) => (element: HTMLElement | null) => {
    if (element === null) elements.delete(field);
    else elements.set(field, element);
  };
  /** 첫 오류 칸의 요소. 오류가 생겨야 나타나는 칸이 있으면 그린 뒤에 부른다(`useFocusAfterRender`) */
  const firstError = (errors: IncidentErrors) => {
    const first = FIELD_ORDER.find((field) => errors[field] !== undefined);
    return first === undefined ? null : (elements.get(first) ?? null);
  };
  const focusFirst = (errors: IncidentErrors) => {
    const element = firstError(errors);
    if (element !== null) focusByCode(element);
  };
  return { refFor, focusFirst, firstError };
}

export type IncidentFieldRefs = ReturnType<typeof useIncidentFieldRefs>;

/**
 * 사고의 칸. `parts.info`는 사고 정보(제목부터 외부 불법 접근까지), `parts.report`는 보호위원회 신고·침해사고 신고·늦은 까닭이다.
 * `parts.starting`이면 시작할 때 대개 모르는 칸(유출 시점과 경위, 정보주체 수)을 뺀다: 상세 화면과 통지문의 질문에서 받는다.
 * 사고 정보만 고칠 때도 신고 기록에 오류가 생기면(예: 외부 접근을 "예"로 바꿔 침해사고 신고를 골라야 할 때) 신고 칸을 함께 보인다
 */
export function IncidentFields({
  values,
  errors,
  refs,
  parts,
  facts,
  original = null,
  onChange,
}: {
  values: IncidentValues;
  errors: IncidentErrors;
  refs: IncidentFieldRefs;
  parts: { info: boolean; report: boolean; starting?: boolean };
  facts: LegalFacts;
  /** 고치기 전의 사고. 새로 기록하면 null */
  original?: PrivacyIncident | null;
  onChange: (values: IncidentValues) => void;
}) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const set = <Field extends IncidentField>(field: Field, value: IncidentValues[Field]) => {
    onChange({ ...values, [field]: value });
  };
  const { refFor } = refs;
  const showReport = parts.report || REPORT_FIELDS.some((field) => errors[field] !== undefined);
  const linked = isLinked(original);
  const late = lateReports(values, facts.rules, original, linked);
  const required = reportRequired(
    {
      kind: values.kind,
      sensitiveOrUnique: values.sensitiveOrUnique,
      externalIntrusion: values.externalIntrusion,
      subjects: subjectsOf(values, original),
    },
    facts.sensitive,
    facts.rules,
  );
  // 유출 가능성만 있으면 신고 의무가 없다: 이미 신고한 사실만 기록한다. 앞서 유출로 적었던 답은 바꾸기 전까지 그대로 보인다
  const possibility = values.kind === 'POSSIBILITY';
  const reportStatuses = REPORT_STATUSES.filter(
    (status) =>
      !possibility ||
      status === 'REPORTED' ||
      status === 'PENDING' ||
      status === values.reportStatus,
  );
  const intrusionExpected =
    !linked && values.externalIntrusion !== '' && values.externalIntrusion !== 'NO';
  const answerOptions = INCIDENT_ANSWERS.map((answer) => ({
    value: answer,
    label: t(`kasl.privacyIncidents.answer.${answer}`),
    ...(answer === 'UNKNOWN' ? { help: t('kasl.privacyIncidents.answer.UNKNOWN.help') } : {}),
  }));
  return (
    <>
      {parts.info && (
        <>
          <TextField
            label={t('kasl.privacyIncidents.field.title')}
            help={t('kasl.privacyIncidents.field.title.help')}
            moreHelp={t('kasl.privacyIncidents.field.title.help.more')}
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
          <RadioGroupField
            label={t('kasl.privacyIncidents.field.kind')}
            help={t('kasl.privacyIncidents.field.kind.help')}
            moreHelp={t('kasl.privacyIncidents.field.kind.help.more')}
            basis={lawBasis(
              'pipa',
              t('kasl.privacyIncidents.field.kind.help.basis.article'),
              t('kasl.privacyIncidents.field.kind.help.basis.summary'),
            )}
            name="incidentKind"
            required
            value={values.kind}
            error={errors.kind}
            inputRef={refFor('kind')}
            onChange={(value) => {
              set('kind', value as IncidentKind);
            }}
            options={INCIDENT_KINDS.map((kind) => ({
              value: kind,
              label: t(`kasl.privacyIncidents.kind.${kind}`),
              help: t(`kasl.privacyIncidents.kind.${kind}.help`),
            }))}
          />
          <DateTimeField
            label={t('kasl.privacyIncidents.field.knownAt')}
            help={t('kasl.privacyIncidents.field.knownAt.help')}
            basis={lawBasis(
              'pipaDecree',
              t('kasl.privacyIncidents.field.knownAt.help.basis.article'),
              t('kasl.privacyIncidents.field.knownAt.help.basis.summary'),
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
          {asksConfirmedAt(values, original) && (
            <DateTimeField
              label={t('kasl.privacyIncidents.field.breachConfirmedAt')}
              help={t('kasl.privacyIncidents.field.breachConfirmedAt.help')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.field.breachConfirmedAt.help.basis.article'),
                t('kasl.privacyIncidents.field.breachConfirmedAt.help.basis.summary'),
              )}
              required
              nowButton
              value={values.breachConfirmedAt}
              error={errors.breachConfirmedAt}
              inputRef={refFor('breachConfirmedAt')}
              onChange={(value) => {
                set('breachConfirmedAt', value);
              }}
            />
          )}
          <TextAreaField
            label={t('kasl.privacyIncidents.field.knownHow')}
            help={t('kasl.privacyIncidents.field.knownHow.help')}
            moreHelp={t('kasl.privacyIncidents.field.knownHow.help.more')}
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
          {parts.starting !== true && (
            <TextAreaField
              label={t('kasl.privacyIncidents.field.occurredNote')}
              help={t('kasl.privacyIncidents.field.occurredNote.help')}
              moreHelp={t('kasl.privacyIncidents.field.occurredNote.help.more')}
              rows={3}
              maxLength={500}
              autoComplete="off"
              value={values.occurredNote}
              error={errors.occurredNote}
              inputRef={refFor('occurredNote')}
              onChange={(value) => {
                set('occurredNote', value);
              }}
            />
          )}
          <fieldset
            ref={refFor('affectedGroups')}
            tabIndex={-1}
            aria-describedby={
              errors.affectedGroups === undefined
                ? 'kasl-incident-groups-help'
                : 'kasl-incident-groups-help kasl-incident-groups-error'
            }
            className="border-line rounded-card flex flex-col gap-3 border p-4"
            data-kasl-incident-groups=""
          >
            <legend className="px-1 font-bold">
              {t('kasl.privacyIncidents.field.affectedGroups')}
              <RequiredMark />
            </legend>
            <p id="kasl-incident-groups-help">
              {t('kasl.privacyIncidents.field.affectedGroups.help')}
            </p>
            <div className="flex flex-wrap gap-x-6 gap-y-2">
              {INCIDENT_GROUPS.map((group) => (
                <CheckboxField
                  key={group}
                  label={t(`kasl.privacyIncidents.group.${group}`)}
                  value={values.affectedGroups.includes(group)}
                  onChange={(checked) => {
                    set(
                      'affectedGroups',
                      checked
                        ? [...values.affectedGroups, group]
                        : values.affectedGroups.filter((item) => item !== group),
                    );
                  }}
                />
              ))}
            </div>
            {errors.affectedGroups !== undefined && (
              <ErrorText id="kasl-incident-groups-error">{errors.affectedGroups}</ErrorText>
            )}
          </fieldset>
          {parts.starting !== true && (
            <NumberField
              label={t('kasl.privacyIncidents.field.subjectEstimate')}
              unit={t('kasl.unit.people')}
              maxDigits={9}
              help={t('kasl.privacyIncidents.field.subjectEstimate.help')}
              moreHelp={t('kasl.privacyIncidents.field.subjectEstimate.help.more')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.field.subjectEstimate.help.basis.article'),
                t('kasl.privacyIncidents.field.subjectEstimate.help.basis.summary'),
              )}
              value={values.subjectEstimate}
              error={errors.subjectEstimate}
              inputRef={refFor('subjectEstimate')}
              onChange={(value) => {
                set('subjectEstimate', value);
              }}
            />
          )}
          <RadioGroupField
            label={t('kasl.privacyIncidents.field.sensitiveOrUnique')}
            subject={t('kasl.privacyIncidents.field.sensitiveOrUnique.short')}
            help={t('kasl.privacyIncidents.field.sensitiveOrUnique.help')}
            basis={lawBasis(
              'pipaDecree',
              t('kasl.privacyIncidents.field.sensitiveOrUnique.help.basis.article'),
              t('kasl.privacyIncidents.field.sensitiveOrUnique.help.basis.summary'),
            )}
            name="sensitiveOrUnique"
            required
            value={values.sensitiveOrUnique}
            error={errors.sensitiveOrUnique}
            inputRef={refFor('sensitiveOrUnique')}
            onChange={(value) => {
              set('sensitiveOrUnique', value as IncidentAnswer);
            }}
            options={answerOptions}
          />
          <RadioGroupField
            label={t('kasl.privacyIncidents.field.externalIntrusion')}
            subject={t('kasl.privacyIncidents.field.externalIntrusion.short')}
            help={t('kasl.privacyIncidents.field.externalIntrusion.help')}
            moreHelp={t('kasl.privacyIncidents.field.externalIntrusion.help.more')}
            basis={lawBasis(
              'pipaDecree',
              t('kasl.privacyIncidents.field.externalIntrusion.help.basis.article'),
              t('kasl.privacyIncidents.field.externalIntrusion.help.basis.summary'),
            )}
            name="externalIntrusion"
            required
            value={values.externalIntrusion}
            error={errors.externalIntrusion}
            inputRef={refFor('externalIntrusion')}
            onChange={(value) => {
              set('externalIntrusion', value as IncidentAnswer);
            }}
            options={answerOptions}
          />
        </>
      )}
      {showReport && (
        <>
          <fieldset
            className="border-line rounded-card flex flex-col gap-4 border p-4"
            data-kasl-incident-report=""
          >
            <legend className="px-1 font-bold">{t('kasl.privacyIncidents.report.legend')}</legend>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.report.legend')}
              moreHelp={t('kasl.privacyIncidents.report.threshold.general.more')}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.report.threshold.general.basis.article'),
                t('kasl.privacyIncidents.report.threshold.general.basis.summary'),
              )}
            >
              {t(
                possibility
                  ? 'kasl.privacyIncidents.report.threshold.possibility'
                  : facts.sensitive
                    ? 'kasl.privacyIncidents.report.threshold.sensitive'
                    : 'kasl.privacyIncidents.report.threshold.general',
              )}
            </HelpParagraph>
            <ReportPlace kind="report" />
            <RadioGroupField
              label={t('kasl.privacyIncidents.field.reportStatus')}
              help={t('kasl.privacyIncidents.field.reportStatus.help')}
              {...(possibility
                ? {}
                : { moreHelp: t('kasl.privacyIncidents.field.reportStatus.help.more') })}
              basis={lawBasis(
                'pipaDecree',
                t('kasl.privacyIncidents.field.reportStatus.help.basis.article'),
                t('kasl.privacyIncidents.field.reportStatus.help.basis.summary'),
              )}
              name="reportStatus"
              required
              value={values.reportStatus}
              error={errors.reportStatus}
              inputRef={refFor('reportStatus')}
              onChange={(value) => {
                set('reportStatus', value as ReportStatus);
              }}
              options={reportStatuses.map((status) => ({
                value: status,
                label: t(reportStatusKey({ kind: values.kind || 'BREACH', reportStatus: status })),
                help:
                  possibility && status === 'PENDING'
                    ? t('kasl.privacyIncidents.reportStatus.PENDING.possibility.help')
                    : status === 'NOT_REQUIRED' && required
                      ? t(
                          facts.sensitive
                            ? 'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.blocked.sensitive'
                            : 'kasl.privacyIncidents.reportStatus.NOT_REQUIRED.blocked',
                        )
                      : t(`kasl.privacyIncidents.reportStatus.${status}.help`),
                disabled: status === 'NOT_REQUIRED' && required,
              }))}
            />
            {values.reportStatus === 'REPORTED' && (
              <DateTimeField
                label={t('kasl.privacyIncidents.field.reportedAt')}
                help={t('kasl.privacyIncidents.field.reportedAt.help')}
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
            {values.reportStatus !== '' && (
              <TextAreaField
                label={t(`kasl.privacyIncidents.field.reportNote.${values.reportStatus}`)}
                help={t(`kasl.privacyIncidents.field.reportNote.${values.reportStatus}.help`)}
                {...(values.reportStatus === 'NOT_REQUIRED'
                  ? { moreHelp: t('kasl.privacyIncidents.field.reportNote.NOT_REQUIRED.help.more') }
                  : {})}
                required={
                  values.reportStatus === 'NOT_REQUIRED' || values.reportStatus === 'MITIGATED'
                }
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
          </fieldset>
          {original !== null && original.intrusionIncidentId !== null && (
            <LinkedIntrusionNotice intrusionIncidentId={original.intrusionIncidentId} />
          )}
          {intrusionExpected && (
            <fieldset
              className="border-line rounded-card flex flex-col gap-4 border p-4"
              data-kasl-incident-intrusion=""
            >
              <legend className="px-1 font-bold">
                {t('kasl.privacyIncidents.intrusion.legend')}
              </legend>
              <ProviderConflictNotice conflict={facts.providerConflict} />
              <HelpParagraph
                subject={t('kasl.privacyIncidents.intrusion.legend')}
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
              {/* 침해사고의 이용자 통지(정보통신망법 제48조의3 ④, 시행령 제58조의9): 신고와 따로 이용자에게도 알린다 */}
              <HelpParagraph
                subject={t('kasl.privacyIncidents.intrusion.userNotice.subject')}
                moreHelp={t('kasl.privacyIncidents.intrusion.userNotice.more')}
                basis={lawBasis(
                  'networkAct',
                  t('kasl.privacyIncidents.intrusion.userNotice.basis.article'),
                  t('kasl.privacyIncidents.intrusion.userNotice.basis.summary'),
                )}
              >
                <span data-kasl-incident-user-notice="">
                  {t(
                    facts.provider
                      ? 'kasl.privacyIncidents.intrusion.userNotice'
                      : 'kasl.privacyIncidents.intrusion.userNotice.voluntary',
                  )}
                </span>
              </HelpParagraph>
              {/* 신고한 뒤의 제출(정보통신망법 제48조의10 ②, 시행령 제60조의16): 신고만 하고 잊지 않게 신고 칸 옆에 둔다 */}
              <HelpParagraph
                subject={t('kasl.privacyIncidents.intrusion.relief.subject')}
                basis={lawBasis(
                  'networkActDecree',
                  t('kasl.privacyIncidents.intrusion.relief.basis.article'),
                  t('kasl.privacyIncidents.intrusion.relief.basis.summary'),
                )}
              >
                <span data-kasl-incident-relief="">
                  {t(
                    facts.provider
                      ? 'kasl.privacyIncidents.intrusion.relief'
                      : 'kasl.privacyIncidents.intrusion.relief.voluntary',
                  )}
                </span>
              </HelpParagraph>
              <RadioGroupField
                label={t('kasl.privacyIncidents.field.intrusionReportStatus')}
                help={t('kasl.privacyIncidents.field.intrusionReportStatus.help')}
                moreHelp={t('kasl.privacyIncidents.field.intrusionReportStatus.help.more')}
                basis={lawBasis(
                  'networkAct',
                  t('kasl.privacyIncidents.field.intrusionReportStatus.help.basis.article'),
                  t('kasl.privacyIncidents.field.intrusionReportStatus.help.basis.summary'),
                )}
                name="intrusionReportStatus"
                required
                value={values.intrusionReportStatus}
                error={errors.intrusionReportStatus}
                inputRef={refFor('intrusionReportStatus')}
                onChange={(value) => {
                  set('intrusionReportStatus', value as IntrusionReportStatus);
                }}
                options={INTRUSION_REPORT_STATUSES.map((status) => ({
                  value: status,
                  label: t(`kasl.privacyIncidents.intrusionStatus.${status}`),
                  help: t(`kasl.privacyIncidents.intrusionStatus.${status}.help`),
                }))}
              />
              {values.intrusionReportStatus === 'REPORTED' && (
                <DateTimeField
                  label={t('kasl.privacyIncidents.field.intrusionReportedAt')}
                  help={t('kasl.privacyIncidents.field.reportedAt.help')}
                  required
                  nowButton
                  value={values.intrusionReportedAt}
                  error={errors.intrusionReportedAt}
                  inputRef={refFor('intrusionReportedAt')}
                  onChange={(value) => {
                    set('intrusionReportedAt', value);
                  }}
                />
              )}
              {values.intrusionReportStatus !== '' && (
                <TextAreaField
                  label={t(
                    `kasl.privacyIncidents.field.intrusionReportNote.${values.intrusionReportStatus}`,
                  )}
                  help={t('kasl.privacyIncidents.field.intrusionReportNote.help')}
                  required={
                    values.intrusionReportStatus === 'COVERED' ||
                    values.intrusionReportStatus === 'NOT_APPLICABLE'
                  }
                  rows={2}
                  maxLength={500}
                  autoComplete="off"
                  value={values.intrusionReportNote}
                  error={errors.intrusionReportNote}
                  inputRef={refFor('intrusionReportNote')}
                  onChange={(value) => {
                    set('intrusionReportNote', value);
                  }}
                />
              )}
            </fieldset>
          )}
          {(late.length > 0 || values.lateReason !== '' || errors.lateReason !== undefined) && (
            <TextAreaField
              label={t('kasl.privacyIncidents.field.lateReason')}
              help={(late.length > 0 ? late : (['report'] as const))
                .map((duty) => t(`kasl.privacyIncidents.field.lateReason.help.${duty}`))
                .join(' ')}
              moreHelp={t('kasl.privacyIncidents.field.lateReason.help.more')}
              basis={
                late.length === 1 && late[0] === 'intrusion'
                  ? lawBasis(
                      'networkAct',
                      t('kasl.privacyIncidents.clock.intrusion.basis.basis.article'),
                      t('kasl.privacyIncidents.clock.intrusion.basis.basis.summary'),
                    )
                  : lawBasis(
                      'pipaDecree',
                      t('kasl.privacyIncidents.field.lateReason.help.report.basis.article'),
                      t('kasl.privacyIncidents.field.lateReason.help.report.basis.summary'),
                    )
              }
              required={late.length > 0}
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
        </>
      )}
    </>
  );
}
