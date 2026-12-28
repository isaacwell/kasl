import { useId, useState } from 'react';
import { announce } from '../../headless/a11y/live-region.tsx';
import { useLocale } from '../../i18n/react.tsx';
import { FieldError as ErrorText, HelpParagraph } from '../../ui/form.tsx';
import { Button } from '../Button.tsx';
import { CheckboxField, RadioGroupField, TextAreaField, TextField } from '../AdminForm.tsx';
import { useLawBasis } from '../legal-basis.ts';
import { useKaslAdminT } from '../messages/index.ts';
import { Notice } from '../Notice.tsx';
import { languageName } from '../translation/TranslationPanel.tsx';
import {
  type IncidentAnswer,
  type IncidentGroup,
  INCIDENT_TYPES,
  type IncidentType,
  LEAKED_ITEMS,
  LEAKED_MEASURES,
  type LanguageChoice,
  type LeakedItem,
  type LeakedMeasure,
  type NoticeAnswers,
  type NoticeDraft,
  type NoticeDraftView,
  type NoticeKind,
  type NoticePurpose,
  PASSWORD_STATES,
  UNIQUE_IDENTIFIERS,
} from './incidents-api.ts';

/*
 * 통지문 작성 도우미의 1단계 질문. 사고 기록과 처리방침에 있는 것은 묻지 않고, 사고의 유형과 통지의 종류 말고는 답하지
 * 않아도 넘어간다.
 * 기본 선택을 두지 않는다: 답하지 않은 것은 통지문에 "아직 확인하지 못했다"로 적힌다.
 */

/** 통지의 종류를 묻는 선택지. 추가 통지는 목적에 따라 글이 달라 둘로 나눈다 */
export type NoticeKindCode = 'BREACH' | 'POSSIBILITY' | 'UPDATE' | 'CORRECTION' | 'NOT_LEAKED';

export const NOTICE_KIND_CODES: readonly NoticeKindCode[] = [
  'BREACH',
  'POSSIBILITY',
  'UPDATE',
  'CORRECTION',
  'NOT_LEAKED',
];

export const kindCode = (kind: NoticeKind, purpose: NoticePurpose | null): NoticeKindCode =>
  kind === 'FOLLOW_UP' ? (purpose ?? 'UPDATE') : kind;

export const kindOf = (
  code: NoticeKindCode,
): { kind: NoticeKind; purpose: NoticePurpose | null } =>
  code === 'UPDATE' || code === 'CORRECTION'
    ? { kind: 'FOLLOW_UP', purpose: code }
    : { kind: code, purpose: null };

export interface LeakedValues {
  items: readonly LeakedItem[];
  /** 그 밖의 항목. 한 줄에 하나 */
  others: string;
  sameAsFirst: boolean;
}

export interface QuestionValues {
  incidentType: IncidentType | '';
  kind: NoticeKindCode | '';
  leaked: Readonly<Partial<Record<IncidentGroup, LeakedValues>>>;
  passwordState: NonNullable<NoticeAnswers['passwordState']> | '';
  whenAndHow: string;
  whenAndHowUnknown: boolean;
  measures: readonly LeakedMeasure[];
  measuresOther: string;
  remedy: string;
  department: string;
  phone: string;
  email: string;
  update: string;
  notLeakedHow: string;
  /** 기본 언어가 아닌 언어마다의 선택 */
  languages: Readonly<Record<string, LanguageChoice>>;
}

const NO_ITEMS: LeakedValues = { items: [], others: '', sameAsFirst: false };

export const leakedOf = (values: QuestionValues, group: IncidentGroup): LeakedValues =>
  values.leaked[group] ?? NO_ITEMS;

/**
 * 저장된 답을 칸의 값으로. 사고 기록의 "유출 시점과 경위"는 미리 채우지 않는다: 내부에서만 볼 메모가 정보주체에게 나갈 수 있어
 * 관리자가 버튼으로 가져온다
 */
export function questionValues(
  draft: NoticeDraft | null,
  known: NoticeDraftView['known'],
): QuestionValues {
  const answers = draft?.answers;
  const leaked: Partial<Record<IncidentGroup, LeakedValues>> = {};
  for (const group of known.groups) {
    const saved = answers?.leakedItems[group];
    if (saved !== undefined) {
      leaked[group] = {
        items: saved.items,
        others: saved.others.join('\n'),
        sameAsFirst: saved.sameAsFirst,
      };
    }
  }
  return {
    incidentType: answers?.incidentType ?? '',
    kind: draft === null ? onlyKind(known) : kindCode(draft.kind, draft.purpose),
    leaked,
    passwordState: answers?.passwordState ?? '',
    whenAndHow: answers?.whenAndHow ?? '',
    whenAndHowUnknown: answers?.whenAndHowUnknown ?? false,
    measures: answers?.measures ?? [],
    measuresOther: answers?.measuresOther ?? '',
    remedy: answers?.remedy ?? '',
    department: answers?.contact?.department ?? '',
    phone: answers?.contact?.phone ?? '',
    email: answers?.contact?.email ?? '',
    update: answers?.update ?? '',
    notLeakedHow: answers?.notLeakedHow ?? '',
    languages: draft?.languages ?? {},
  };
}

/** 고를 수 있는 종류가 하나뿐이면 묻지 않는다 */
export function onlyKind(known: NoticeDraftView['known']): NoticeKindCode | '' {
  const [only] = known.kindChoices;
  return known.kindChoices.length === 1 && only !== undefined
    ? kindCode(only.kind, only.purpose)
    : '';
}

/** 다음 통지문의 값: 앞선 답은 이어 받고, 이번 통지에만 해당하는 답은 비운다 */
export const nextValues = (
  draft: NoticeDraft | null,
  known: NoticeDraftView['known'],
): QuestionValues => ({
  ...questionValues(draft, known),
  kind: onlyKind(known),
  update: '',
  notLeakedHow: '',
});

const lines = (text: string): string[] =>
  text
    .split('\n')
    .map((line) => line.trim())
    .filter((line) => line !== '');

const optional = (text: string): string | null => (text.trim() === '' ? null : text.trim());

const passwordLeaked = (values: QuestionValues, groups: readonly IncidentGroup[]): boolean =>
  groups.some((group) => leakedOf(values, group).items.includes('PASSWORD'));

/**
 * 처리방침의 연락처로 통지문의 "담당부서 및 연락처"(제34조 ① 5호)를 채우는 데 모자란 것(서버의
 * `IncidentNoticeDraftGenerator.whoKnown`·`reachable`과 같은 판단). 저장되어 있는 것은 다시 묻지 않는다
 */
export function contactNeeds({ officer }: Pick<NoticeDraftView['known'], 'officer'>): {
  who: boolean;
  reach: boolean;
} {
  return {
    who: officer.department === null && !(officer.noDepartment && officer.officerName !== null),
    reach: officer.phone === null && officer.email === null,
  };
}

/** 칸의 값을 서버에 보낼 답으로. 화면에 보이지 않는 칸의 값은 보내지 않는다 */
export function answersOf(
  values: QuestionValues,
  known: NoticeDraftView['known'],
): { answers: NoticeAnswers; languages: Record<string, LanguageChoice> } {
  const leakedItems: NoticeAnswers['leakedItems'] = {};
  for (const [index, group] of known.groups.entries()) {
    const leaked = values.leaked[group];
    if (leaked === undefined) continue;
    const same = index > 0 && leaked.sameAsFirst;
    leakedItems[group] = {
      items: same ? [] : [...leaked.items],
      others: same || leaked.items.includes('UNKNOWN') ? [] : lines(leaked.others),
      sameAsFirst: same,
    };
  }
  const needs = contactNeeds(known);
  const contact = {
    department: needs.who ? optional(values.department) : null,
    phone: needs.reach ? optional(values.phone) : null,
    email: needs.reach ? optional(values.email) : null,
  };
  const entered = contact.department !== null || contact.phone !== null || contact.email !== null;
  return {
    answers: {
      incidentType: values.incidentType === '' ? null : values.incidentType,
      leakedItems,
      passwordState:
        passwordLeaked(values, known.groups) && values.passwordState !== ''
          ? values.passwordState
          : null,
      whenAndHow: values.whenAndHowUnknown ? null : optional(values.whenAndHow),
      whenAndHowUnknown: values.whenAndHowUnknown,
      measures: [...values.measures],
      measuresOther: optional(values.measuresOther),
      remedy: optional(values.remedy),
      contact: entered ? contact : null,
      update: optional(values.update),
      notLeakedHow: optional(values.notLeakedHow),
    },
    languages: { ...values.languages },
  };
}

/** 이 종류의 통지에서 답하지 않은 질문의 수. "아직 확인하지 못함"은 답이다. 선택 질문(유출이 아님을 확인한 방법)은 세지 않는다 */
export function skippedCount(values: QuestionValues, known: NoticeDraftView['known']): number {
  if (values.kind === '') return 0;
  const needs = contactNeeds(known);
  const contact =
    (needs.who && values.department.trim() === '') ||
    (needs.reach && values.phone.trim() === '' && values.email.trim() === '');
  if (values.kind === 'NOT_LEAKED') return contact ? 1 : 0;
  const leaked = known.groups.some((group, index) => {
    const answer = leakedOf(values, group);
    return (
      !(index > 0 && answer.sameAsFirst) &&
      answer.items.length === 0 &&
      lines(answer.others).length === 0
    );
  });
  return [
    contact,
    leaked,
    passwordLeaked(values, known.groups) && values.passwordState === '',
    !values.whenAndHowUnknown && values.whenAndHow.trim() === '',
    values.measures.length === 0 && values.measuresOther.trim() === '',
    (values.kind === 'UPDATE' || values.kind === 'CORRECTION') && values.update.trim() === '',
  ].filter(Boolean).length;
}

/** 혼자만 고를 수 있는 선택지가 있는 묶음의 새 값 */
function toggled<Value extends string>(
  current: readonly Value[],
  value: Value,
  checked: boolean,
  alone: Value,
): { next: Value[]; cleared: 'others' | 'alone' | null } {
  if (!checked) return { next: current.filter((item) => item !== value), cleared: null };
  if (value === alone) {
    return { next: [alone], cleared: current.length > 0 ? 'others' : null };
  }
  return {
    next: [...current.filter((item) => item !== alone), value],
    cleared: current.includes(alone) ? 'alone' : null,
  };
}

/** 서버의 오류 칸 이름(`answers.leakedItems.MEMBERS` 등) → 글 */
export type QuestionErrors = Readonly<Record<string, string>>;

/** 화면에 놓인 차례. 첫 오류로 초점을 옮길 때 쓴다 */
export function errorOrder(groups: readonly IncidentGroup[]): string[] {
  return [
    'answers.incidentType',
    'kind',
    'answers.update',
    ...groups.flatMap((group) => [
      `answers.leakedItems.${group}`,
      `answers.leakedItems.${group}.others`,
    ]),
    'answers.whenAndHow',
    'answers.measures',
    'answers.measuresOther',
    'answers.remedy',
    'answers.contact.department',
    'answers.contact.phone',
    'answers.contact.email',
    'answers.notLeakedHow',
  ];
}

export interface IncidentNoticeQuestionsProps {
  view: NoticeDraftView;
  /** 통지의 종류를 고를 수 있는지. 이미 알린 통지문의 종류는 바꾸지 않는다 */
  choosing: boolean;
  /** 종류를 바꾸면 없어지는, 앞서 만든 통지문이 있는지 */
  replacing: boolean;
  sensitiveOrUnique: IncidentAnswer;
  values: QuestionValues;
  errors: QuestionErrors;
  /** `fields`는 값이 바뀐 칸의 이름. 그 칸의 오류를 지운다 */
  onChange: (values: QuestionValues, fields: readonly string[]) => void;
  refFor: (field: string) => (element: HTMLElement | null) => void;
}

const box = 'border-line rounded-card flex flex-col gap-4 border p-4';

export function IncidentNoticeQuestions({
  view,
  choosing,
  replacing,
  sensitiveOrUnique,
  values,
  errors,
  onChange,
  refFor,
}: IncidentNoticeQuestionsProps) {
  const t = useKaslAdminT();
  const lawBasis = useLawBasis();
  const locale = useLocale();
  const { known } = view;
  const set = <Field extends keyof QuestionValues>(
    field: Field,
    value: QuestionValues[Field],
    ...names: string[]
  ) => {
    onChange({ ...values, [field]: value }, names.length === 0 ? [`answers.${field}`] : names);
  };
  const told = (cleared: 'others' | 'alone' | null, option: string) => {
    if (cleared === 'others') announce(t('kasl.privacyIncidents.draft.unknown.clearedOthers'));
    if (cleared === 'alone') announce(t('kasl.privacyIncidents.draft.unknown.cleared', { option }));
  };
  const unknownBasis = lawBasis(
    'pipaDecree',
    t('kasl.privacyIncidents.draft.unknown.help.basis.article'),
    t('kasl.privacyIncidents.draft.unknown.help.basis.summary'),
  );
  const { kind } = values;
  const possible = kind === 'POSSIBILITY';
  const followUp = kind === 'UPDATE' || kind === 'CORRECTION';
  const asksLeak = kind !== '' && kind !== 'NOT_LEAKED';
  // 질문도 통지문처럼 고른 사고의 유형으로 부른다
  const type =
    values.incidentType === '' || values.incidentType === 'LEAK' ? null : values.incidentType;
  const leakedTitle = t(
    possible
      ? type === null
        ? 'kasl.privacyIncidents.draft.q1.possible'
        : `kasl.privacyIncidents.draft.q1.possible.${type}`
      : type === null
        ? 'kasl.privacyIncidents.draft.q1'
        : `kasl.privacyIncidents.draft.q1.${type}`,
  );
  const needs = contactNeeds(known);
  const mismatch =
    asksLeak &&
    sensitiveOrUnique === 'NO' &&
    known.groups.some((group, index) => {
      const answer = leakedOf(values, group);
      return (
        !(index > 0 && answer.sameAsFirst) &&
        answer.items.some((item) => UNIQUE_IDENTIFIERS.includes(item))
      );
    });
  const languages = view.locales.filter((item) => !item.isDefault);
  const defaultTag = view.locales.find((item) => item.isDefault)?.tag ?? 'ko';
  const chosenKinds = NOTICE_KIND_CODES.filter((code) =>
    known.kindChoices.some((choice) => kindCode(choice.kind, choice.purpose) === code),
  );

  return (
    <>
      <RadioGroupField
        label={t('kasl.privacyIncidents.draft.type')}
        help={t('kasl.privacyIncidents.draft.type.reason')}
        basis={lawBasis(
          'pipa',
          t('kasl.privacyIncidents.draft.type.basis.article'),
          t('kasl.privacyIncidents.draft.type.basis.summary'),
        )}
        name="noticeIncidentType"
        required
        value={values.incidentType}
        error={errors['answers.incidentType']}
        inputRef={refFor('answers.incidentType')}
        onChange={(value) => {
          set('incidentType', value as IncidentType);
        }}
        options={INCIDENT_TYPES.map((type) => ({
          value: type,
          label: t(`kasl.privacyIncidents.draft.type.${type}`),
          help: t(`kasl.privacyIncidents.draft.type.${type}.help`),
        }))}
      />
      {choosing && known.kindChoices.length > 1 && (
        <RadioGroupField
          label={t('kasl.privacyIncidents.draft.q0')}
          help={t('kasl.privacyIncidents.draft.q0.reason')}
          name="noticeDraftKind"
          required
          value={kind}
          error={errors['kind']}
          inputRef={refFor('kind')}
          onChange={(value) => {
            set('kind', value as NoticeKindCode, 'kind');
          }}
          options={chosenKinds.map((code) => ({
            value: code,
            label: t(`kasl.privacyIncidents.draft.kind.${code}`),
            help: t(`kasl.privacyIncidents.draft.kind.${code}.help`),
          }))}
        />
      )}
      {replacing && <Notice tone="warning">{t('kasl.privacyIncidents.draft.q0.changing')}</Notice>}
      {followUp && (
        <TextAreaField
          label={t(
            kind === 'UPDATE'
              ? 'kasl.privacyIncidents.draft.q5.update'
              : 'kasl.privacyIncidents.draft.q5.correction',
          )}
          help={t(
            kind === 'UPDATE'
              ? 'kasl.privacyIncidents.draft.q5.update.reason'
              : 'kasl.privacyIncidents.draft.q5.correction.reason',
          )}
          basis={unknownBasis}
          rows={5}
          maxLength={2000}
          autoComplete="off"
          value={values.update}
          error={errors['answers.update']}
          inputRef={refFor('answers.update')}
          onChange={(value) => {
            set('update', value);
          }}
        />
      )}
      {asksLeak && (
        <>
          <section
            aria-label={leakedTitle}
            className="flex flex-col gap-4"
            data-kasl-draft-leaked=""
          >
            <h3 className="text-lg font-bold">{leakedTitle}</h3>
            <HelpParagraph
              subject={leakedTitle}
              moreHelp={t('kasl.privacyIncidents.draft.q1.help.more')}
            >
              {t('kasl.privacyIncidents.draft.q1.help')}{' '}
              {t('kasl.privacyIncidents.draft.q1.reason')}
            </HelpParagraph>
            <HelpParagraph
              subject={t('kasl.privacyIncidents.draft.unknown.option')}
              basis={unknownBasis}
            >
              {t('kasl.privacyIncidents.draft.unknown.help')}
            </HelpParagraph>
            {known.groups.map((group, index) => (
              <LeakedItemsField
                key={group}
                group={group}
                first={index === 0}
                value={leakedOf(values, group)}
                errors={errors}
                refFor={refFor}
                onChange={(value, cleared) => {
                  told(cleared, t('kasl.privacyIncidents.draft.item.UNKNOWN'));
                  set(
                    'leaked',
                    { ...values.leaked, [group]: value },
                    `answers.leakedItems.${group}`,
                    `answers.leakedItems.${group}.others`,
                  );
                }}
              />
            ))}
            {mismatch && (
              <Notice tone="warning">
                {t('kasl.privacyIncidents.draft.q1.sensitiveMismatch')}
              </Notice>
            )}
          </section>
          {passwordLeaked(values, known.groups) && (
            <RadioGroupField
              label={t('kasl.privacyIncidents.draft.q1-1')}
              subject={t('kasl.privacyIncidents.draft.q1-1.short')}
              help={t('kasl.privacyIncidents.draft.q1-1.reason')}
              name="noticeDraftPassword"
              value={values.passwordState}
              onChange={(value) => {
                set('passwordState', value as QuestionValues['passwordState']);
              }}
              options={PASSWORD_STATES.map((state) =>
                state === 'HASHED'
                  ? {
                      value: state,
                      label: t('kasl.privacyIncidents.draft.q1-1.hashed'),
                      help: t('kasl.privacyIncidents.draft.q1-1.hashed.help'),
                    }
                  : state === 'PLAIN'
                    ? {
                        value: state,
                        label: t('kasl.privacyIncidents.draft.q1-1.plain'),
                        help: t('kasl.privacyIncidents.draft.q1-1.plain.help'),
                      }
                    : { value: state, label: t('kasl.privacyIncidents.draft.q1-1.unknown') },
              )}
            />
          )}
          <div className="flex flex-col gap-3">
            {!values.whenAndHowUnknown && (
              <TextAreaField
                label={t(
                  possible
                    ? 'kasl.privacyIncidents.draft.q2.possible'
                    : 'kasl.privacyIncidents.draft.q2',
                )}
                help={`${t('kasl.privacyIncidents.draft.q2.help')} ${t('kasl.privacyIncidents.draft.q2.reason')}`}
                rows={5}
                maxLength={1000}
                autoComplete="off"
                value={values.whenAndHow}
                error={errors['answers.whenAndHow']}
                inputRef={refFor('answers.whenAndHow')}
                onChange={(value) => {
                  set('whenAndHow', value);
                }}
              />
            )}
            {!values.whenAndHowUnknown && known.occurredNote !== null && (
              <RecordedNote
                note={known.occurredNote}
                onTake={(note) => {
                  const written = values.whenAndHow.trim();
                  if (written.includes(note)) return 'already';
                  set('whenAndHow', written === '' ? note : `${written}\n${note}`);
                  return 'taken';
                }}
              />
            )}
            <CheckboxField
              label={`${t(
                possible
                  ? 'kasl.privacyIncidents.draft.q2.possible'
                  : 'kasl.privacyIncidents.draft.q2',
              )}: ${t('kasl.privacyIncidents.draft.unknown.option')}`}
              value={values.whenAndHowUnknown}
              onChange={(value) => {
                set('whenAndHowUnknown', value, 'answers.whenAndHow');
              }}
            />
          </div>
          <MeasuresField
            values={values}
            errors={errors}
            refFor={refFor}
            onMeasures={(value, checked) => {
              const { next, cleared } = toggled(values.measures, value, checked, 'NONE_YET');
              told(cleared, t('kasl.privacyIncidents.draft.measure.NONE_YET'));
              set('measures', next);
            }}
            onOther={(value) => {
              set('measuresOther', value);
            }}
            onRemedy={(value) => {
              set('remedy', value);
            }}
          />
        </>
      )}
      {kind !== '' && (needs.who || needs.reach) && (
        <fieldset className={box} data-kasl-draft-contact="">
          <legend className="px-1 font-bold">{t('kasl.privacyIncidents.draft.q4')}</legend>
          <p>
            {needs.reach && `${t('kasl.privacyIncidents.draft.q4.help')} `}
            {t('kasl.privacyIncidents.draft.q4.reason')}
          </p>
          {needs.who && (
            <TextField
              label={t('kasl.privacyIncidents.draft.q4.department')}
              help={t('kasl.privacyIncidents.draft.q4.department.help')}
              maxLength={200}
              autoComplete="off"
              value={values.department}
              error={errors['answers.contact.department']}
              inputRef={refFor('answers.contact.department')}
              onChange={(value) => {
                set('department', value, 'answers.contact.department');
              }}
            />
          )}
          {needs.reach && (
            <>
              <TextField
                label={t('kasl.privacyIncidents.draft.q4.phone')}
                type="tel"
                maxLength={50}
                autoComplete="off"
                value={values.phone}
                error={errors['answers.contact.phone']}
                inputRef={refFor('answers.contact.phone')}
                onChange={(value) => {
                  set('phone', value, 'answers.contact.phone');
                }}
              />
              <TextField
                label={t('kasl.privacyIncidents.draft.q4.email')}
                type="email"
                maxLength={254}
                autoComplete="off"
                value={values.email}
                error={errors['answers.contact.email']}
                inputRef={refFor('answers.contact.email')}
                onChange={(value) => {
                  set('email', value, 'answers.contact.email');
                }}
              />
            </>
          )}
        </fieldset>
      )}
      {kind === 'NOT_LEAKED' && (
        <TextAreaField
          label={t('kasl.privacyIncidents.draft.q6')}
          help={t('kasl.privacyIncidents.draft.q6.reason')}
          rows={3}
          maxLength={500}
          autoComplete="off"
          value={values.notLeakedHow}
          error={errors['answers.notLeakedHow']}
          inputRef={refFor('answers.notLeakedHow')}
          onChange={(value) => {
            set('notLeakedHow', value);
          }}
        />
      )}
      {kind !== '' &&
        languages.map((item) => {
          const language = languageName(item.tag, locale);
          const fallback = languageName(defaultTag, locale);
          return (
            <RadioGroupField
              key={item.tag}
              label={t('kasl.privacyIncidents.draft.lang.choice', { language })}
              help={t('kasl.privacyIncidents.draft.lang.choice.help', { language })}
              name={`noticeDraftLanguage-${item.tag}`}
              value={values.languages[item.tag] ?? ''}
              onChange={(value) => {
                set('languages', { ...values.languages, [item.tag]: value as LanguageChoice });
              }}
              options={[
                {
                  value: 'WRITE',
                  label: t('kasl.privacyIncidents.draft.lang.write', { language }),
                  help: t('kasl.privacyIncidents.draft.lang.write.help', { language }),
                },
                {
                  value: 'DEFAULT',
                  label: t('kasl.privacyIncidents.draft.lang.default', { default: fallback }),
                },
              ]}
            />
          );
        })}
    </>
  );
}

/** 사고 기록에 적어 둔 시점과 경위. 읽어 보고 버튼으로 가져온다: 내부에서만 볼 메모일 수 있어 저절로 채우지 않는다 */
function RecordedNote({
  note,
  onTake,
}: {
  note: string;
  onTake: (note: string) => 'taken' | 'already';
}) {
  const t = useKaslAdminT();
  const [result, setResult] = useState('');
  const title = t('kasl.privacyIncidents.draft.q2.record');
  return (
    <section aria-label={title} className={box} data-kasl-draft-record="">
      <p className="font-bold">{title}</p>
      <p className="wrap-anywhere whitespace-pre-wrap">{note}</p>
      <p>{t('kasl.privacyIncidents.draft.q2.record.help')}</p>
      <div>
        <Button
          onClick={() => {
            const text =
              onTake(note.trim()) === 'taken'
                ? t('kasl.privacyIncidents.draft.q2.record.taken')
                : t('kasl.privacyIncidents.draft.q2.record.already');
            setResult(text);
            announce(text);
          }}
        >
          {t('kasl.privacyIncidents.draft.q2.record.take')}
        </Button>
      </div>
      {result !== '' && <p>{result}</p>}
    </section>
  );
}

/** 유출 대상 하나의 유출 항목. 유출 대상이 여럿이면 둘째부터 첫 번째와 같다고 답할 수 있다 */
function LeakedItemsField({
  group,
  first,
  value,
  errors,
  refFor,
  onChange,
}: {
  group: IncidentGroup;
  first: boolean;
  value: LeakedValues;
  errors: QuestionErrors;
  refFor: IncidentNoticeQuestionsProps['refFor'];
  onChange: (value: LeakedValues, cleared: 'others' | 'alone' | null) => void;
}) {
  const t = useKaslAdminT();
  const errorId = useId();
  const field = `answers.leakedItems.${group}`;
  const error = errors[field];
  const same = !first && value.sameAsFirst;
  return (
    <fieldset
      ref={refFor(field)}
      tabIndex={-1}
      aria-describedby={error === undefined ? undefined : errorId}
      className={box}
      data-kasl-draft-group={group}
    >
      <legend className="px-1 font-bold">
        {t('kasl.privacyIncidents.draft.q1.perGroup', {
          group: t(`kasl.privacyIncidents.group.${group}`),
        })}
      </legend>
      {!first && (
        <CheckboxField
          label={t('kasl.privacyIncidents.draft.q1.sameAsFirst')}
          value={value.sameAsFirst}
          onChange={(sameAsFirst) => {
            onChange({ ...value, sameAsFirst }, null);
          }}
        />
      )}
      {!same && (
        <>
          <div className="grid grid-cols-1 gap-x-6 gap-y-2 sm:grid-cols-2">
            {LEAKED_ITEMS.map((item) => (
              <CheckboxField
                key={item}
                label={t(`kasl.privacyIncidents.draft.item.${item}`)}
                value={value.items.includes(item)}
                onChange={(checked) => {
                  const { next, cleared } = toggled(value.items, item, checked, 'UNKNOWN');
                  onChange({ ...value, items: next }, cleared);
                }}
              />
            ))}
          </div>
          {!value.items.includes('UNKNOWN') && (
            <TextAreaField
              label={t('kasl.privacyIncidents.draft.q1.other')}
              help={t('kasl.privacyIncidents.draft.q1.other.help')}
              rows={2}
              autoComplete="off"
              value={value.others}
              error={errors[`${field}.others`]}
              inputRef={refFor(`${field}.others`)}
              onChange={(others) => {
                onChange({ ...value, others }, null);
              }}
            />
          )}
        </>
      )}
      {error !== undefined && <ErrorText id={errorId}>{error}</ErrorText>}
    </fieldset>
  );
}

function MeasuresField({
  values,
  errors,
  refFor,
  onMeasures,
  onOther,
  onRemedy,
}: {
  values: QuestionValues;
  errors: QuestionErrors;
  refFor: IncidentNoticeQuestionsProps['refFor'];
  onMeasures: (value: LeakedMeasure, checked: boolean) => void;
  onOther: (value: string) => void;
  onRemedy: (value: string) => void;
}) {
  const t = useKaslAdminT();
  const errorId = useId();
  const error = errors['answers.measures'];
  return (
    <fieldset
      ref={refFor('answers.measures')}
      tabIndex={-1}
      aria-describedby={error === undefined ? undefined : errorId}
      className={box}
      data-kasl-draft-measures=""
    >
      <legend className="px-1 font-bold">{t('kasl.privacyIncidents.draft.q3')}</legend>
      <p>
        {t('kasl.privacyIncidents.draft.q3.help')} {t('kasl.privacyIncidents.draft.q3.reason')}
      </p>
      <div className="flex flex-col gap-2">
        {LEAKED_MEASURES.map((measure) => (
          <CheckboxField
            key={measure}
            label={t(`kasl.privacyIncidents.draft.measure.${measure}`)}
            {...(measure === 'PASSWORD_RESET'
              ? { help: t('kasl.privacyIncidents.draft.measure.PASSWORD_RESET.help') }
              : {})}
            value={values.measures.includes(measure)}
            onChange={(checked) => {
              onMeasures(measure, checked);
            }}
          />
        ))}
      </div>
      {error !== undefined && <ErrorText id={errorId}>{error}</ErrorText>}
      <TextAreaField
        label={t('kasl.privacyIncidents.draft.q3.other')}
        help={t('kasl.privacyIncidents.draft.q3.other.help')}
        rows={2}
        maxLength={500}
        autoComplete="off"
        value={values.measuresOther}
        error={errors['answers.measuresOther']}
        inputRef={refFor('answers.measuresOther')}
        onChange={onOther}
      />
      <TextAreaField
        label={t('kasl.privacyIncidents.draft.q3.remedy')}
        help={t('kasl.privacyIncidents.draft.q3.remedy.help')}
        rows={2}
        maxLength={500}
        autoComplete="off"
        value={values.remedy}
        error={errors['answers.remedy']}
        inputRef={refFor('answers.remedy')}
        onChange={onRemedy}
      />
    </fieldset>
  );
}
