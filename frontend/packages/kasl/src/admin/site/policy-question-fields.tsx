import { type ReactNode, useId } from 'react';
import type {
  PolicyAnswer,
  PolicyField,
  PolicyFieldColumn,
  PolicyKnownTrustee,
  PolicyQuestion,
  PolicyQuestionPreview,
  PolicyShowWhen,
  PolicyVendorExamples,
} from '../../api/types.ts';
import { CheckboxGroupError, type LegalBasisInfo } from '../../ui/form.tsx';
import {
  CheckboxField,
  NumberField,
  RadioGroupField,
  TextAreaField,
  TextField,
} from '../AdminForm.tsx';
import { type KaslAdminPlainKey, useKaslAdminT } from '../messages/index.ts';
import { koPolicyHelper } from '../messages/ko.policy-helper.ts';
import { plainRow, RowsInput, type RowText } from './PolicyRowsTable.tsx';

/*
 * 초안 작성 도우미의 칸: 질문 하나 = 입력 칸 여러 개(종류 다섯: 고르기, 여러 개 고르기, 글, 수, 되풀이 목록) + 미리보기.
 *
 * 칸의 정의(종류, 선택지, 필수, 보이는 조건)는 서버(`PolicyQuestions`)가 보내고, 화면은 그 정의대로 그린다. 문장은 서버만
 * 만든다(미리보기 API): 화면에 문장 템플릿을 두지 않아 미리보기와 초안이 어긋나지 않는다. 칸의 문구는 키 이름으로 찾는다
 * (`ko.policy-helper.ts`). 칸 문구가 따로 없는 질문(칸이 `choice`·`text`·`rows`뿐인 질문)은 질문의 문구를 그대로 쓴다.
 */

/** 화면에서 고치는 칸의 값: 글·고른 것은 글, 여러 개 고른 것은 글의 목록, 되풀이 목록은 행(칸 이름 → 글) */
export type FieldValue = string | readonly string[] | readonly Readonly<Record<string, string>>[];

/** 화면에서 고치는 답 */
export interface AnswerDraft {
  fields: Readonly<Record<string, FieldValue>>;
  reason: string;
  /** 질문이 바뀌어 확인이 필요한 답을 그대로 확인했는지 */
  confirmed: boolean;
  /** 화면에서 고쳤는지(확인 필요인 답은 고치거나 확인한 것만 보낸다) */
  touched: boolean;
}

/** 선택지 "그 밖에(직접 입력)". 고르면 `<칸>-other` 글 칸이 나타난다 */
export const OTHER = 'other';
const otherOf = (id: string) => `${id}-other`;

/** 질문의 칸·선택지 문구의 키. 사전에 있으면 그 키, 없으면 undefined (`ko.policy-helper.ts`) */
export function helperKey(key: string): KaslAdminPlainKey | undefined {
  // 키가 이 사전에 있음을 확인했으므로 관리자 사전의 키다
  return Object.hasOwn(koPolicyHelper, key) ? (key as KaslAdminPlainKey) : undefined;
}

const fieldKey = (question: string, field: string) =>
  `kasl.policy.questions.q.${question}.f.${field}`;

/** 국외 이전을 묻는 처리방침의 질문들. 묻는 칸이 같아 칸·선택지의 문구를 함께 쓴다 */
export const isOverseas = (question: string) => question.startsWith('overseas-');

/** 되풀이 목록의 칸·선택지의 키: 질문마다의 문구가 있으면 그것, 없으면 국외 이전 질문들이 함께 쓰는 문구 */
const sharedKey = (question: string, field: string, part: string) =>
  helperKey(`${fieldKey(question, field)}.${part}`) ??
  (isOverseas(question) ? helperKey(`kasl.policy.questions.overseas.${part}`) : undefined);

/**
 * 직접 입력하는 칸의 안내("무엇을 적는지 + 예")의 키. 칸 아래에 늘 보인다. 되풀이 목록의 칸은 `column`, "그 밖에(직접 입력)"의 글 칸은
 * `other`를 준다. 빠진 칸은
 * `policy-field-guides.test.ts`가 찾는다
 */
export function guideKey(
  question: string,
  field: { id: string },
  part?: { column: string } | 'other',
): KaslAdminPlainKey | undefined {
  if (part === undefined) return helperKey(`${fieldKey(question, field.id)}.help`);
  if (part !== 'other') return sharedKey(question, field.id, `c.${part.column}.help`);
  return helperKey(`${fieldKey(question, field.id)}.other.help`);
}

/** 법의 빈틈인 질문의 사유 칸 안내의 키(질문마다 예가 다르다) */
export const reasonGuideKey = (question: string) =>
  helperKey(`kasl.policy.questions.q.${question}.reason.help`);

/** 법의 빈틈인 질문의 선택지마다 사유 칸을 채우는 문장의 키. 없으면(직접 입력) 채우지 않는다 */
export const reasonTextKey = (question: PolicyQuestion, option: string) =>
  helperKey(
    isStructured(question)
      ? `${fieldKey(question.id, 'choice')}.o.${option}.reason`
      : `kasl.policy.questions.q.${question.id}.o.${option}.reason`,
  );

/** 칸으로 나눈 질문인지: 첫 칸의 문구가 사전에 있다. 없으면 질문의 문구를 그대로 쓴다 */
export function isStructured(question: PolicyQuestion): boolean {
  const first = question.fields[0];
  return first !== undefined && helperKey(fieldKey(question.id, first.id)) !== undefined;
}

function toValue(value: unknown): FieldValue | undefined {
  if (typeof value === 'string') return value;
  if (!Array.isArray(value)) return undefined;
  if (value.every((item) => typeof item === 'string')) return value;
  return value
    .filter((item): item is Record<string, unknown> => typeof item === 'object' && item !== null)
    .map((row) =>
      Object.fromEntries(
        Object.entries(row).map(([key, cell]) => [key, typeof cell === 'string' ? cell : '']),
      ),
    );
}

export const draftOf = (answer: PolicyAnswer | null): AnswerDraft => {
  const fields: Record<string, FieldValue> = {};
  for (const [id, value] of Object.entries(answer?.fields ?? {})) {
    const converted = toValue(value);
    if (converted !== undefined) fields[id] = converted;
  }
  return {
    fields,
    reason: answer?.reason ?? '',
    confirmed: false,
    touched: false,
  };
};

/**
 * 처음 보일 답: 저장한 답, 없으면 아동용 파생 질문은 처리방침의 답으로 미리 채우고
 */
export function initialDraft(question: PolicyQuestion): AnswerDraft {
  if (question.answer !== null) return draftOf(question.answer);
  if (question.derivedAnswer !== null) {
    // 사유는 가져오지 않는다(아동용 질문은 법의 빈틈이 아니다)
    return { ...draftOf(question.derivedAnswer), reason: '', touched: true };
  }
  return draftOf(null);
}

const isRows = (value: FieldValue | undefined): value is readonly Record<string, string>[] =>
  Array.isArray(value) && value.some((item) => typeof item === 'object');

/** 칸에 답이 있는지 */
function filled(value: FieldValue | undefined): boolean {
  if (value === undefined) return false;
  if (typeof value === 'string') return value.trim() !== '';
  if (isRows(value))
    return value.some((row) => Object.values(row).some((cell) => cell.trim() !== ''));
  return value.length > 0;
}

/** 고른 값이 이것인지(여러 개 고르는 칸은 그 가운데 하나라도) */
export const chose = (value: FieldValue | undefined, option: string) =>
  typeof value === 'string' ? value === option : (value?.some((item) => item === option) ?? false);

/** 다른 질문의 답(보이는 조건) */
export type DraftsOf = Readonly<Record<string, AnswerDraft | undefined>>;

/**
 * 보이는 칸들(서버 `PolicyQuestions.visible`과 같은 규칙): 조건이 없거나 조건의 칸 값이 맞을 때. 같은 질문은 앞에서 보인 칸의 값을,
 * 다른 질문은 그 질문의 답을 본다
 */
export function shownFields(
  question: PolicyQuestion,
  draft: AnswerDraft,
  drafts: DraftsOf,
): PolicyField[] {
  const own: Record<string, FieldValue> = {};
  const holds = (condition: PolicyShowWhen) => {
    const source = condition.question === null ? own : (drafts[condition.question]?.fields ?? {});
    const matches = condition.values.some((wanted) => chose(source[condition.field], wanted));
    return matches !== condition.negate;
  };
  const shown: PolicyField[] = [];
  for (const field of question.fields) {
    if (field.showWhen !== null && !holds(field.showWhen)) continue;
    shown.push(field);
    const value = draft.fields[field.id];
    if (value !== undefined) own[field.id] = value;
  }
  return shown;
}

export function isEmpty(question: PolicyQuestion, draft: AnswerDraft, drafts: DraftsOf): boolean {
  return !shownFields(question, draft, drafts).some((field) => filled(draft.fields[field.id]));
}

/** 보낼 칸의 값 */
function requestValue(field: PolicyField, value: FieldValue): unknown {
  // 되풀이 목록은 빈 행도 보낸다: 서버의 오류 칸 이름(`<칸>[<행>]`)이 화면의 행 차례와 같아야 한다
  return isRows(value) ? value.map((row) => plainRow(field, row)) : value;
}

/** 보낼 답. 빈 답은 칸이 없다(서버가 저장한 답을 지운다). 확인하지 않은 "확인 필요" 답은 보내지 않는다(서버가 그대로 둔다) */
export function requestOf(
  question: PolicyQuestion,
  draft: AnswerDraft,
  drafts: DraftsOf,
): PolicyAnswer | undefined {
  if (question.state === 'confirm' && !draft.confirmed && !draft.touched) return undefined;
  if (isEmpty(question, draft, drafts)) return { fields: {}, reason: null };
  const fields: Record<string, unknown> = {};
  for (const field of shownFields(question, draft, drafts)) {
    const value = draft.fields[field.id];
    if (value === undefined || !filled(value)) continue;
    fields[field.id] = requestValue(field, value);
    const other = draft.fields[otherOf(field.id)];
    if (chose(value, OTHER) && other !== undefined && filled(other)) {
      fields[otherOf(field.id)] = other;
    }
  }
  return {
    fields,
    reason: question.lawGap ? draft.reason : null,
  };
}

/** 칸 하나의 문구: 이름, 늘 보이는 도움말, 선택지·목록의 칸 이름 */
export interface FieldText {
  label: string;
  /** 고르는 칸의 이름과 선택지 사이에 늘 보이는 설명(칸으로 나누지 않은 질문은 질문의 설명을 여기에 둔다) */
  lead?: string | undefined;
  /** (?)·관련 법령 버튼의 이름에 쓸 짧은 이름. 없으면 `label` */
  subject?: string | undefined;
  help?: string | undefined;
  moreHelp?: ReactNode;
  basis?: LegalBasisInfo | undefined;
  option: (option: string) => string;
  /** 선택지의 안내(어떤 경우에 고르는지). 선택지 아래에 보이고 선택지의 설명으로 읽힌다 */
  optionHelp: (option: string) => string | undefined;
  /** "그 밖에(직접 입력)"의 글 칸 안내 */
  otherHelp?: string | undefined;
  column: (column: PolicyFieldColumn) => string;
  /** 목록의 칸 안내 */
  columnHelp: (column: PolicyFieldColumn) => string | undefined;
}

/** 칸의 입력 안내(직접 입력하는 칸, 직접 입력, 목록의 칸). 칸으로 나눈 질문과 나누지 않은 질문이 같은 키 규칙을 쓴다 */
export function useGuides(): (
  question: string,
  field: PolicyField,
) => Pick<FieldText, 'otherHelp' | 'columnHelp'> & { guide: string | undefined } {
  const t = useKaslAdminT();
  const read = (key: KaslAdminPlainKey | undefined) => (key === undefined ? undefined : t(key));
  return (question, field) => ({
    guide: read(guideKey(question, field)),
    otherHelp: read(guideKey(question, field, 'other')),
    columnHelp: (column) => read(guideKey(question, field, { column: column.id })),
  });
}

/** 칸으로 나눈 질문의 칸 문구(`kasl.policy.questions.q.<질문>.f.<칸>…`) */
export function useStructuredText(): (question: string, field: PolicyField) => FieldText {
  const t = useKaslAdminT();
  const guides = useGuides();
  return (question, field) => {
    const base = fieldKey(question, field.id);
    const label = helperKey(base);
    const { guide, otherHelp, columnHelp } = guides(question, field);
    // 근거 조문과 해석은 (?)로 접는다: 사전에 `….help.more`가 있으면 칸의 보조 설명이 된다
    const more = helperKey(`${base}.help.more`);
    return {
      label: label === undefined ? field.id : t(label),
      help: guide,
      moreHelp: more === undefined ? undefined : t(more),
      option: (option) => {
        const key = sharedKey(question, field.id, `o.${option}`);
        if (key !== undefined) return t(key);
        return option === OTHER ? t('kasl.policy.questions.option.other') : option;
      },
      optionHelp: (option) => {
        const key = sharedKey(question, field.id, `o.${option}.help`);
        return key === undefined ? undefined : t(key);
      },
      otherHelp,
      column: (column) => {
        const key = sharedKey(question, field.id, `c.${column.id}`);
        return key === undefined ? column.id : t(key);
      },
      columnHelp,
    };
  };
}

/** 재수탁자 질문. 수탁자가 없으면 묻지 않는다 */
const SUBCONTRACT = 'subcontract';

/** 결제대행 업체를 수탁자로 적는지의 질문(파는 사이트만). 업체의 이름은 그 답의 글이다 */
export const PAYMENT_AGENT = 'payment-agent-trustee';

/**
 * 지금 화면의 답대로의 수탁자 이름(서버 `PolicyTrustees.names`와 같은 규칙): 수탁자 질문에 적은 업체, 시스템이 아는 업체(AI, 본인확인),
 * 결제대행 업체 차례. 재수탁자 질문이 이 가운데서 고른다
 */
export function trusteeNames(
  drafts: DraftsOf,
  known: readonly PolicyKnownTrustee[],
): readonly string[] {
  const written = drafts['trustees']?.fields;
  const rows = written?.['rows'];
  const names =
    written?.['choice'] === 'rows' && isRows(rows)
      ? rows.map((row) => (row['name'] ?? '').trim()).filter((name) => name !== '')
      : [];
  const system = known
    .filter(
      ({ question, unless }) => question === null || drafts[question]?.fields['choice'] !== unless,
    )
    .map(({ question, name }) => {
      // 본인확인 업체는 관리자가 답에 적은 법인 이름으로 부른다. 아직 적지 않았으면 시스템이 아는 연동의 이름이다
      const own = question === null ? undefined : drafts[question]?.fields['text'];
      return typeof own === 'string' && own.trim() !== '' ? own.trim() : name;
    });
  const payment = drafts[PAYMENT_AGENT]?.fields;
  const agent = payment?.['choice'] === 'trustee' ? payment['text'] : undefined;
  const agents = typeof agent === 'string' && agent.trim() !== '' ? [agent.trim()] : [];
  return [...new Set([...names, ...system, ...agents])];
}

/** 그 질문을 지금 묻는지. 수탁자가 없다고 답했고 시스템이 아는 수탁자도 없으면 재수탁자를 묻지 않는다(서버와 같은 규칙) */
export const isAsked = (
  question: PolicyQuestion,
  drafts: DraftsOf,
  known: readonly PolicyKnownTrustee[],
) =>
  question.id !== SUBCONTRACT ||
  drafts['trustees']?.fields['choice'] !== 'none' ||
  trusteeNames(drafts, known).length > 0;

interface FieldInputProps {
  questionId: string;
  field: PolicyField;
  text: FieldText;
  draft: AnswerDraft;
  errors: Readonly<Record<string, string>>;
  register: (field: string) => (element: HTMLElement | null) => void;
  /** 값을 바꾼다. `immediate`이면 미리보기를 곧바로(라디오·체크박스), 아니면 입력을 멈춘 뒤 부른다 */
  onChange: (id: string, value: FieldValue, immediate: boolean) => void;
  /** 되풀이 목록에서 고친 칸과 없앤 행의 오류를 정리한다 */
  changeErrors: (
    change: (errors: Readonly<Record<string, string>>) => Readonly<Record<string, string>>,
  ) => void;
  /** 되풀이 목록(수탁자 칸)의 행 문구. 없으면 공용 문구 */
  rowText?: RowText;
  /** 되풀이 목록의 수탁자 칸에서 고를 업체(`trusteeNames`) */
  trustees: readonly string[];
  /** 되풀이 목록을 업체 예시로 채우는 목록. 없으면 버튼을 두지 않는다 */
  examples?: PolicyVendorExamples | undefined;
  /** 예시가 어떤 경우의 것인지(누가 계약했는지) */
  exampleNote?: string | undefined;
}

/** 선택지를 한 줄에 이을 만큼 짧은지(모든 선택지가 이 글자 수 이하). 길면 세로로 둔다 */
const SHORT_OPTION = 20;

/** 선택지가 모두 짧고 안내가 없는지. 짧은 선택지는 한 줄에 잇는다: 화면 길이를 줄인다. 안내가 있으면 선택지 바로 아래에 보이게 세로로 둔다 */
function shortOptions(field: PolicyField, text: FieldText): boolean {
  return field.options.every(
    (option) => text.option(option).length <= SHORT_OPTION && text.optionHelp(option) === undefined,
  );
}

/** 체크박스 묶음의 선택지. 짧으면 라디오의 `inline`처럼 한 줄에 잇는다(좁으면 다음 줄로). 읽는 차례는 세로 배치와 같다 */
function wrapChecks(inline: boolean, items: ReactNode[]): ReactNode {
  return inline ? <div className="flex flex-wrap gap-x-6 gap-y-2">{items}</div> : items;
}

/** 칸 하나를 종류대로 그린다. 선택지 "그 밖에"를 고르면 직접 입력 칸을 바로 뒤에 둔다 */
export function FieldInput({
  questionId,
  field,
  text,
  draft,
  errors,
  register,
  onChange,
  changeErrors,
  rowText,
  trustees,
  examples,
  exampleNote,
}: FieldInputProps) {
  const t = useKaslAdminT();
  const name = `answers.${questionId}.${field.id}`;
  const value = draft.fields[field.id];
  const stringValue = typeof value === 'string' ? value : '';
  const listValue: readonly string[] =
    Array.isArray(value) && !isRows(value) ? (value as readonly string[]) : [];
  const common = {
    label: text.label,
    help: text.help,
    moreHelp: text.moreHelp,
    basis: text.basis,
    required: field.required,
    error: errors[name],
  };
  const groupErrorId = useId();
  const groupHelpId = useId();
  const other =
    field.options.includes(OTHER) && chose(value, OTHER) ? (
      <TextField
        label={t('kasl.policy.questions.otherText', { label: text.label })}
        help={text.otherHelp}
        required
        autoComplete="off"
        maxLength={200}
        value={(() => {
          const written = draft.fields[otherOf(field.id)];
          return typeof written === 'string' ? written : '';
        })()}
        error={errors[`answers.${questionId}.${otherOf(field.id)}`]}
        inputRef={register(`answers.${questionId}.${otherOf(field.id)}`)}
        onChange={(next) => {
          onChange(otherOf(field.id), next, false);
        }}
      />
    ) : null;

  let input: ReactNode;
  switch (field.kind) {
    case 'number':
      input = (
        <NumberField
          {...common}
          maxDigits={9}
          unit={t('kasl.unit.days')}
          value={stringValue}
          inputRef={register(name)}
          onChange={(next) => {
            onChange(field.id, next, false);
          }}
        />
      );
      break;
    case 'choice':
      input = (
        <RadioGroupField
          {...common}
          name={`kasl-policy-${questionId}-${field.id}`}
          // 짧은 선택지는 한 줄에 잇는다: 화면 길이를 줄인다
          inline={shortOptions(field, text)}
          value={stringValue}
          inputRef={register(name)}
          lead={text.lead}
          subject={text.subject}
          options={field.options.map((option) => {
            const help = text.optionHelp(option);
            return {
              value: option,
              label: text.option(option),
              ...(help === undefined ? {} : { help }),
            };
          })}
          onChange={(next) => {
            onChange(field.id, next, true);
          }}
        />
      );
      break;
    case 'checks':
      input = (
        <fieldset
          className="flex flex-col gap-2"
          aria-describedby={text.help === undefined ? undefined : groupHelpId}
        >
          <legend className="mb-1 font-bold">{text.label}</legend>
          {text.help !== undefined && (
            <p id={groupHelpId} className="text-text-muted text-help">
              {text.help}
            </p>
          )}
          {wrapChecks(
            shortOptions(field, text),
            field.options.map((option, index) => (
              <CheckboxField
                key={option}
                label={text.option(option)}
                help={text.optionHelp(option)}
                value={listValue.includes(option)}
                {...(index === 0 ? { inputRef: register(name) } : {})}
                error={errors[name]}
                errorAt={groupErrorId}
                announceError={index === 0}
                onChange={(checked) => {
                  const next = field.options.filter((item) =>
                    item === option ? checked : listValue.includes(item),
                  );
                  onChange(field.id, next, true);
                }}
              />
            )),
          )}
          <CheckboxGroupError id={groupErrorId} error={errors[name]} />
        </fieldset>
      );
      break;
    case 'rows':
      input = (
        <RowsInput
          name={name}
          field={field}
          text={text}
          rows={isRows(value) ? value : []}
          errors={errors}
          changeErrors={changeErrors}
          register={register}
          rowText={rowText}
          trustees={trustees}
          examples={examples}
          exampleNote={exampleNote}
          onChange={(rows) => {
            onChange(field.id, rows, false);
          }}
        />
      );
      break;
    default:
      // 한 줄 글(200자). 칸으로 나누지 않은 질문의 글 상자(1,000자)는 여러 줄 칸이다
      input =
        field.max > 200 ? (
          <TextAreaField
            {...common}
            rows={2}
            maxLength={field.max}
            value={stringValue}
            inputRef={register(name)}
            onChange={(next) => {
              onChange(field.id, next, false);
            }}
          />
        ) : (
          <TextField
            {...common}
            autoComplete="off"
            maxLength={field.max}
            value={stringValue}
            inputRef={register(name)}
            onChange={(next) => {
              onChange(field.id, next, false);
            }}
          />
        );
  }
  return (
    <div className="flex flex-col gap-3" data-kasl-policy-field={field.id}>
      {input}
      {other}
    </div>
  );
}

interface PreviewBoxProps {
  label: string;
  preview: PolicyQuestionPreview | undefined;
  answered: boolean;
  /** 빈 칸의 이름(칸 id → 화면 이름) */
  fieldLabel: (id: string) => string;
  /** 빈 칸으로 초점을 옮긴다 */
  onGoTo: (id: string) => void;
  /** 제목 수준(앞 제목의 바로 아래 수준) */
  level: 3 | 4 | 5;
}

/**
 * 질문의 칸 바로 아래 미리보기(답이 다른 문장으로 바뀌는 질문에만 둔다). 알리지 않는다: `aria-live`를 두지 않고 초점도 옮기지 않는다(칸마다 읽으면 입력을
 * 방해한다). 제목("미리보기: …")이 있는 구역이라 제목 이동으로 찾아간다. 빈 칸은 `[작성 필요: 칸 이름]` 글과 대괄호로 보인다
 */
export function PreviewBox({
  label,
  preview,
  answered,
  fieldLabel,
  onGoTo,
  level,
}: PreviewBoxProps) {
  const t = useKaslAdminT();
  const Heading = level === 3 ? 'h3' : level === 4 ? 'h4' : 'h5';
  const headingId = useId();
  if (preview === undefined) return null;
  const { fixed, paragraphs } = preview;
  // 사유 칸은 답을 고른 뒤에 나타난다: 화면에 없는 칸을 정하라고 하지 않는다
  const missing = preview.missing.filter((id) => answered || id !== 'reason');
  return (
    <section
      aria-labelledby={headingId}
      className="border-line rounded-card bg-surface-subtle flex flex-col gap-2 border p-4"
      data-kasl-policy-preview=""
    >
      <Heading id={headingId} className="font-bold">
        {t('kasl.policy.questions.preview.title', { label })}
      </Heading>
      {/* 늘 들어가는 문장은 답으로 바뀌지 않아 접어 둔다(화면 높이 한도). 펼치면 그 호 전체를 읽는다 */}
      {fixed.length > 0 && (
        <details data-kasl-policy-preview-fixed="">
          <summary className="text-help min-h-10 cursor-pointer py-2 font-medium">
            {t('kasl.policy.questions.preview.fixedCount', { count: fixed.length })}
          </summary>
          <div className="flex flex-col gap-1">
            {fixed.map((paragraph, index) => (
              <p key={index}>{paragraph}</p>
            ))}
          </div>
        </details>
      )}
      <div className="flex flex-col gap-1" data-kasl-policy-preview-answer="">
        {fixed.length > 0 && (
          <p className="text-text-muted text-help">{t('kasl.policy.questions.preview.answer')}</p>
        )}
        {paragraphs.map((paragraph, index) => (
          <p key={index}>{paragraph}</p>
        ))}
        {paragraphs.length === 0 && (
          <p>{t('kasl.policy.questions.preview.unanswered', { label })}</p>
        )}
      </div>
      {missing.length > 0 && (
        <div className="flex flex-wrap items-center gap-x-3 gap-y-1" data-kasl-policy-missing="">
          <p>{t('kasl.policy.questions.preview.missing', { count: missing.length })}</p>
          <ul className="flex flex-wrap gap-x-3">
            {missing.map((id) => (
              <li key={id}>
                <button
                  type="button"
                  className="text-link cursor-pointer text-left underline"
                  onClick={() => {
                    onGoTo(id);
                  }}
                >
                  {fieldLabel(id)}
                </button>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  );
}
