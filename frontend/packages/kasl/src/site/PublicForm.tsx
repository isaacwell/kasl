import { NOTICE_BODY_CLASS, ToneIcon } from '../ui/Alert.tsx';
import { NewWindowLink } from '../headless/NewWindowLink.tsx';
import { FieldErrorIcon, useMergedRef } from '../ui/form.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import {
  createElement,
  type ReactNode,
  type RefCallback,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { type ApiClient, api } from '../api/client.ts';
import { ProblemCode, hasProblemCode, isApiError, isRateLimited } from '../api/errors.ts';
import type {
  FormReceipt,
  FormSubmissionRequest,
  PublicFormField,
  PublicFormView,
} from '../api/types.ts';
import { formatDateTime } from '../i18n/format.ts';
import { useKaslT, useLocale } from '../i18n/react.tsx';
import { useApiUrl, useLocalePath } from '../routing/RouterShell.tsx';
import { FORM_REPLY_PATH } from './form-reply-routes.tsx';
import { TransferNotice } from './TransferNotice.tsx';
import { useLeaveConfirm } from './leave-confirm.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { announce } from '../headless/a11y/live-region.tsx';
import { type FormErrors, unplacedFieldErrorText, useField, useForm } from '../headless/form.ts';
import { dateErrorText, dateRangeText, useDateInput } from '../headless/date.ts';
import { numberErrorText, numberRangeText, useNumberInput } from '../headless/number.ts';
import { SelectCombobox } from '../headless/SelectCombobox.tsx';

/** 폼 정의의 주소 (`GET`). 화면의 언어는 `useApiUrl()`로 붙인다 */
export const publicFormUrl = (key: string) => `/api/public/forms/${encodeURIComponent(key)}`;

/** 제출의 주소 (`POST`, CSRF 필요) */
export const publicFormSubmitUrl = (key: string) => `${publicFormUrl(key)}/submissions`;

/** 서버가 오류를 돌려주는 칸 이름: 항목은 `values.<이름>`, 동의는 `consent.fourteenOrOlder`·`consent.collection`·`consent.transfer` */
const VALUE_PREFIX = 'values.';
const FOURTEEN_OR_OLDER = 'consent.fourteenOrOlder';
const COLLECTION = 'consent.collection';
const TRANSFER = 'consent.transfer';
/** 정의에 없는 항목을 보냈을 때 서버가 쓰는 칸 이름. 화면의 폼 정의가 낡았다는 뜻이다 */
const VALUES = 'values';
/** 처리방침이 바뀌었는데 바뀐 안내를 읽지 못했다는 알림. 칸이 아니라 보내기 버튼 옆에 보인다 */
const POLICY_CHANGED = 'policy-changed';

const EMAIL = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

type Values = Record<string, string | boolean>;

export interface PublicFormClassNames {
  form?: string;
  /** 항목 하나(레이블 + 입력 + 오류 문구) */
  field?: string;
  label?: string;
  /** 레이블 옆의 "필수" 글자 */
  required?: string;
  /** 레이블 아래, 입력란 위의 항목 도움말(폼 정의의 `withHelp`). 입력란의 `aria-describedby`가 가리킨다 */
  help?: string;
  /** 레이블 옆의 "선택" 글자 */
  optional?: string;
  input?: string;
  textarea?: string;
  /**
   * 선택 칸(고르기만 하는 콤보 상자): 칸. 없으면 `input`. 꺾쇠를 칸 안쪽 끝에 놓으므로 `relative`를 준다.
   * 값이 없어 안내 글자("선택해 주세요")를 보이는 동안 칸에 `data-empty`가 붙는다
   */
  select?: string;
  /** 선택 칸 안쪽 끝의 꺾쇠(장식, 기본 그림은 글자 크기 1em) */
  selectChevron?: string;
  /** 선택 칸이 여는 떠 있는 목록 (`position: fixed`로 칸 아래에 놓인다) */
  selectListbox?: string;
  /** 목록의 선택지. 활성 항목에 `data-active`, 고른 항목에 `data-selected`, 쓸 수 없는 항목에 `aria-disabled`가 붙는다 */
  selectOption?: string;
  /** 고른 선택지의 체크 표시(✓)를 감싸는 요소 */
  selectIndicator?: string;
  /** 체크박스 항목과 동의 체크박스의 한 줄(체크박스 + 레이블) */
  checkRow?: string;
  checkbox?: string;
  checkLabel?: string;
  /** 칸 옆의 오류 문구 */
  error?: string;
  /** 개인정보 수집·이용 안내 영역 */
  privacy?: string;
  privacyTitle?: string;
  privacyList?: string;
  privacyTerm?: string;
  privacyValue?: string;
  /** 동의하지 않을 때의 다른 연락 방법, 처리방침이 바뀌었다는 안내 */
  notice?: string;
  policyLink?: string;
  submit?: string;
  /** 보내지 못했을 때의 안내(칸 오류가 아닌 것) */
  submitError?: string;
  /** 접수 완료 안내 */
  done?: string;
  doneTitle?: string;
  doneBody?: string;
  doneAgain?: string;
}

export interface PublicFormProps {
  /** 서버가 준 폼 정의 (`GET /api/public/forms/{key}`의 응답) */
  form: PublicFormView;
  /** 안내 영역과 완료 안내의 제목 단계. 기본 2 */
  headingLevel?: 2 | 3 | 4;
  /** 접수된 뒤에 부른다 */
  onSubmitted?: (receipt: FormReceipt) => void;
  /** 기본은 코어의 API 클라이언트(CSRF를 처리한다) */
  client?: ApiClient;
  classNames?: PublicFormClassNames;
}

/**
 * 답변하는 양식(1:1 문의)에서 답변 보기 화면(`/form-reply`)으로 가는 길. 알림 이메일을 지웠거나 링크가 만료된 사람이
 * 주소를 직접 치지 않고도 링크를 다시 받게 한다
 */
function ReplyLink({
  href,
  className,
  lead,
  t,
}: {
  href: string;
  className: string | undefined;
  /** 링크 앞의 말. 양식 위에서는 "이미 문의하셨나요?", 접수 완료 안내에서는 "답변 알림 이메일을 잃어버렸다면" */
  lead: string;
  t: ReturnType<typeof useKaslT>;
}) {
  return (
    <p data-kasl-form-reply-link="">
      {lead}{' '}
      <a href={href} className={className}>
        {t('kasl.publicForm.replyLink')}
      </a>
    </p>
  );
}

/** 지금의 문구 함수. 오류 문구를 만드는 데 쓴다 */
type Translate = ReturnType<typeof useKaslT>;

function initialValues(form: PublicFormView): Values {
  const values: Values = { [FOURTEEN_OR_OLDER]: false, [COLLECTION]: false, [TRANSFER]: false };
  for (const field of form.fields) {
    values[`${VALUE_PREFIX}${field.name}`] = field.type === 'CHECKBOX' ? false : '';
  }
  return values;
}

/** 날짜 항목이 받는 범위. 정의에 없는 쪽은 비운다 */
const dateRangeOf = (field: PublicFormField) => ({
  min: field.min ?? undefined,
  max: field.max ?? undefined,
});

/** 수 항목이 받는 범위와 형식. 정수만 받고, 범위가 음수에서 시작할 때만 빼기 기호를 받는다 (`FormField.number`) */
const numberRangeOf = (field: PublicFormField) => ({
  min: field.min === null ? undefined : Number(field.min),
  max: field.max === null ? undefined : Number(field.max),
  negative: field.min?.startsWith('-') === true,
});

/** 보내기 전의 검사. 서버가 다시 검사하지만, 오고 가기 전에 칸 옆에서 바로 알린다 (KWCAG 7.3.1) */
function validate(
  form: PublicFormView,
  values: Values,
  t: Translate,
  locale: string,
): FormErrors<Values> {
  const errors: Record<string, string> = {};
  for (const field of form.fields) {
    const name = `${VALUE_PREFIX}${field.name}`;
    const value = values[name];
    if (field.type === 'CHECKBOX') {
      if (field.required && value !== true) {
        errors[name] = t('kasl.publicForm.error.check', { label: field.label });
      }
      continue;
    }
    const text = typeof value === 'string' ? value.trim() : '';
    if (text === '') {
      if (field.required) {
        errors[name] =
          field.type === 'SELECT'
            ? t('kasl.publicForm.error.choose', { label: field.label })
            : t('kasl.publicForm.error.required', { label: field.label });
      }
    } else if (field.type === 'DATE' || field.type === 'NUMBER') {
      const problem =
        field.type === 'DATE'
          ? dateErrorText(text, dateRangeOf(field), locale)
          : numberErrorText(text, numberRangeOf(field), locale);
      if (problem !== undefined) errors[name] = problem;
    } else if (text.length > field.maxLength) {
      errors[name] = t('kasl.publicForm.error.tooLong', {
        label: field.label,
        max: field.maxLength,
        length: text.length,
      });
    } else if (field.type === 'EMAIL' && !EMAIL.test(text)) {
      errors[name] = t('kasl.publicForm.error.email');
    }
  }
  const contact = form.alternativeContact ?? '';
  if (form.collectionConsentRequired && values[FOURTEEN_OR_OLDER] !== true) {
    errors[FOURTEEN_OR_OLDER] = t('kasl.publicForm.error.fourteenOrOlder', { contact });
  }
  if (form.collectionConsentRequired && values[COLLECTION] !== true) {
    errors[COLLECTION] = t('kasl.publicForm.error.collection', { contact });
  }
  if (form.transfer?.consentRequired === true && values[TRANSFER] !== true) {
    errors[TRANSFER] = t('kasl.publicForm.error.transfer', { contact });
  }
  return errors;
}

/**
 * 답변을 알릴 주소: 답변하는 양식의 하나뿐인 필수 이메일 항목(서버의 `PublicForm.replyEmailField`)에 적은 값.
 * 답변하지 않는 양식이거나 비었으면 `null`
 */
function replyEmailOf(form: PublicFormView, values: Values): string | null {
  if (!form.replyable) return null;
  const field = form.fields.find((each) => each.type === 'EMAIL' && each.required);
  const value = field === undefined ? undefined : values[`${VALUE_PREFIX}${field.name}`];
  return typeof value === 'string' && value.trim() !== '' ? value.trim() : null;
}

/**
 * 중복 제출 막기 값: 양식을 열 때마다 새로 만드는 UUID. 응답을 받지 못해 다시 보내도 같은 값이 가므로 서버가 한 번만 받는다.
 * `crypto.randomUUID`는 보안 연결(HTTPS·localhost)에서만 있으므로 없으면 같은 모양(v4)을 직접 만든다
 */
export function newIdempotencyKey(): string {
  if (typeof crypto.randomUUID === 'function') return crypto.randomUUID();
  const bytes = crypto.getRandomValues(new Uint8Array(16));
  bytes[6] = ((bytes[6] ?? 0) & 0x0f) | 0x40;
  bytes[8] = ((bytes[8] ?? 0) & 0x3f) | 0x80;
  const hex = Array.from(bytes, (byte) => byte.toString(16).padStart(2, '0')).join('');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

function toRequest(
  form: PublicFormView,
  values: Values,
  website: string,
  idempotencyKey: string,
): FormSubmissionRequest {
  const submitted: Record<string, unknown> = {};
  for (const field of form.fields) {
    const value = values[`${VALUE_PREFIX}${field.name}`];
    if (field.type === 'CHECKBOX') submitted[field.name] = value === true;
    else if (typeof value === 'string' && value.trim() !== '') submitted[field.name] = value.trim();
  }
  return {
    values: submitted,
    // 읽고 동의한 안내가 어느 처리방침의 것인지 함께 보낸다. 그사이 새 버전이 시행됐으면 서버가 다시 동의받게 한다
    consent: form.collectionConsentRequired
      ? {
          fourteenOrOlder: values[FOURTEEN_OR_OLDER] === true,
          collection: values[COLLECTION] === true,
          transfer: form.transfer?.consentRequired === true && values[TRANSFER] === true,
          policyVersion: form.policyVersion,
        }
      : null,
    website,
    idempotencyKey,
  };
}

/** 브라우저가 채워 줄 수 있게 하는 값 (KWCAG 7.3.4). 항목의 종류와 이름으로 정한다 */
function autoCompleteOf(field: PublicFormField): string | undefined {
  if (field.type === 'EMAIL') return 'email';
  if (field.type === 'PHONE') return 'tel';
  if (field.type === 'TEXT' && field.name === 'name') return 'name';
  if (field.type === 'DATE' && field.name === 'birthDate') return 'bday';
  return undefined;
}

interface RowProps {
  value: string | boolean;
  error: string | undefined;
  onChange: (value: string | boolean) => void;
  /** 입력 요소에 준다. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef: RefCallback<HTMLElement>;
  classNames: PublicFormClassNames;
}

interface FieldRowProps extends RowProps {
  field: PublicFormField;
}

/**
 * 레이블 끝의 표시. 필수는 색이나 기호만이 아니라 글자로 알린다 (5.4.1). 필수가 아닌 칸은 같은 자리에 "(선택)"을 붙인다.
 * 예/아니요 칸(체크박스)은 체크하지 않은 것도 답이라 붙이지 않는다
 */
function markOf(field: PublicFormField, classNames: PublicFormClassNames, t: Translate): ReactNode {
  if (field.required) {
    return <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>;
  }
  return field.type === 'CHECKBOX' ? null : (
    <span className={classNames.optional}>{` (${t('kasl.a11y.optional')})`}</span>
  );
}

interface RangedRowProps extends FieldRowProps {
  /** 받는 범위를 알리는 글. 항목의 도움말 뒤에 잇는다 */
  range: string | undefined;
  /** 칸이 스스로 찾은 형식 오류. 화면이나 서버의 오류가 먼저다 */
  invalid: string | null;
  /** 칸이 받지 않은 글자를 알리는 글 */
  notice?: string | null;
  control: (props: ReturnType<typeof useField>['controlProps']) => ReactNode;
}

/** 날짜·수 항목의 틀: 형식과 범위의 안내, 오류를 모두 칸의 설명으로 읽힌다 */
function RangedRow({
  field,
  error,
  classNames,
  range,
  invalid,
  notice = null,
  control,
}: RangedRowProps) {
  const t = useKaslT();
  const noticeId = useId();
  const help = [field.help, range].filter((each) => each !== null && each !== undefined).join(' ');
  const shownError = error ?? invalid ?? undefined;
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error: shownError,
    hasHelp: help !== '',
    required: field.required,
  });
  return (
    <div className={classNames.field}>
      <label {...labelProps} className={classNames.label}>
        {field.label}
        {markOf(field, classNames, t)}
      </label>
      {help !== '' && (
        <p {...helpProps} className={classNames.help}>
          {help}
        </p>
      )}
      {control({
        ...controlProps,
        'aria-describedby':
          [notice === null ? undefined : noticeId, controlProps['aria-describedby']]
            .filter((each) => each !== undefined)
            .join(' ') || undefined,
      })}
      {notice !== null && (
        <p id={noticeId} className={classNames.help}>
          {notice}
        </p>
      )}
      {shownError !== undefined && (
        <p {...errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {shownError}
        </p>
      )}
    </div>
  );
}

/** 날짜 항목 */
function DateRow(props: FieldRowProps) {
  const { field, value, onChange, inputRef, classNames } = props;
  const locale = useLocale();
  const range = dateRangeOf(field);
  const date = useDateInput({ value: typeof value === 'string' ? value : '', onChange, ...range });
  const ref = useMergedRef<HTMLInputElement>(inputRef, date.ref);
  return (
    <RangedRow
      {...props}
      range={dateRangeText(range, locale)}
      invalid={date.invalid}
      control={(controlProps) => (
        <input
          {...controlProps}
          {...date.inputProps}
          ref={ref}
          name={field.name}
          autoComplete={autoCompleteOf(field)}
          className={classNames.input}
        />
      )}
    />
  );
}

/** 수 항목 */
function NumberRow(props: FieldRowProps) {
  const { field, value, onChange, inputRef, classNames } = props;
  const locale = useLocale();
  const { negative, ...range } = numberRangeOf(field);
  const number = useNumberInput({
    value: typeof value === 'string' ? value : '',
    onChange,
    negative,
  });
  const ref = useMergedRef<HTMLInputElement>(inputRef, number.ref);
  return (
    <RangedRow
      {...props}
      range={numberRangeText(range, locale)}
      invalid={number.invalid}
      notice={number.notice}
      control={(controlProps) => (
        <input
          {...controlProps}
          {...number.inputProps}
          ref={ref}
          type="text"
          name={field.name}
          // iOS의 숫자 자판에는 빼기 기호가 없다
          // eslint-disable-next-line no-restricted-syntax -- NumberField와 같은 useNumberInput을 쓰되 모양은 사이트의 classNames로 입힌다
          inputMode={negative ? 'text' : 'numeric'}
          autoComplete="off"
          className={classNames.input}
        />
      )}
    />
  );
}

/** 항목 하나 */
function FieldRow(props: FieldRowProps) {
  if (props.field.type === 'DATE') return <DateRow {...props} />;
  if (props.field.type === 'NUMBER') return <NumberRow {...props} />;
  return <TextRow {...props} />;
}

/** 글, 선택, 예/아니요 항목: 레이블(보이는 글자) + 도움말 + 입력 + 칸 옆의 오류 문구 */
function TextRow({ field, value, error, onChange, inputRef, classNames }: FieldRowProps) {
  const t = useKaslT();
  const help = field.help ?? null;
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== null,
    required: field.required,
  });
  const text = typeof value === 'string' ? value : '';
  const multiline = field.type === 'MULTILINE';
  // 고르거나 체크하는 항목의 값은 세지 않는다
  const typed = field.type !== 'CHECKBOX' && field.type !== 'SELECT';
  const count = usePublicCount({
    value: text,
    max: typed ? field.maxLength : undefined,
    controlProps,
    inputRef,
    multiline,
    errorClassName: classNames.error,
  });
  // 도움말은 입력 전에 읽도록 레이블 아래, 입력란 위에 둔다. 글자로 보이고 화면 낭독기는 칸에서 오류와 함께 읽는다
  const helpText =
    help === null ? null : (
      <p {...helpProps} className={classNames.help}>
        {help}
      </p>
    );
  const errorText =
    error === undefined ? null : (
      <p {...errorProps} className={classNames.error}>
        <FieldErrorIcon />
        {error}
      </p>
    );
  const required = markOf(field, classNames, t);

  if (field.type === 'CHECKBOX') {
    return (
      <div className={classNames.field}>
        <div className={classNames.checkRow}>
          <input
            {...controlProps}
            ref={inputRef}
            type="checkbox"
            name={field.name}
            checked={value === true}
            className={classNames.checkbox}
            onChange={(event) => {
              onChange(event.target.checked);
            }}
          />
          <label {...labelProps} className={classNames.checkLabel}>
            {field.label}
            {required}
          </label>
        </div>
        {helpText}
        {errorText}
      </div>
    );
  }

  if (field.type === 'SELECT') {
    // 고르기만 하는 콤보 상자. 레이블이 따로 보이므로 "선택해 주세요"는 값이 없을 때의 안내 글자일 뿐이다 (7.3.2).
    // 필수가 아닌 칸은 고른 것을 비울 수 있게 "선택 안 함"을 첫 선택지로 둔다
    const options = field.required
      ? field.options
      : [{ value: '', label: t('kasl.publicForm.chooseNone') }, ...field.options];
    return (
      <SelectCombobox
        label={
          <>
            {field.label}
            {required}
          </>
        }
        beforeControl={helpText}
        options={options}
        value={text === '' ? null : text}
        onChange={onChange}
        emptyText={t('kasl.publicForm.choose')}
        id={controlProps.id}
        name={field.name}
        fieldProps={{
          'aria-required': controlProps.required,
          'aria-invalid': controlProps['aria-invalid'],
          'aria-describedby': controlProps['aria-describedby'],
        }}
        comboboxRef={inputRef}
        classNames={{
          root: classNames.field,
          label: classNames.label,
          combobox: classNames.select ?? classNames.input,
          chevron: classNames.selectChevron,
          listbox: classNames.selectListbox,
          option: classNames.selectOption,
          indicator: classNames.selectIndicator,
        }}
      >
        {errorText}
      </SelectCombobox>
    );
  }
  const common = {
    ...count.inputProps,
    name: field.name,
    value: text,
    autoComplete: autoCompleteOf(field),
  };
  let control: ReactNode;
  if (multiline) {
    control = (
      <textarea
        {...common}
        rows={6}
        className={classNames.textarea ?? classNames.input}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
    );
  } else {
    const type = field.type === 'EMAIL' ? 'email' : field.type === 'PHONE' ? 'tel' : 'text';
    control = (
      <input
        {...common}
        type={type}
        className={classNames.input}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
    );
  }
  return (
    <div className={classNames.field}>
      <label {...labelProps} className={classNames.label}>
        {field.label}
        {required}
      </label>
      {helpText}
      {control}
      {count.notes}
      {errorText}
    </div>
  );
}

interface ConsentRowProps extends RowProps {
  name: string;
  label: string;
  /** 무엇에 동의하는지 적은 안내의 id. 체크박스에 닿을 때 함께 읽는다 */
  noticeId?: string;
  /** 왜 확인하는지와 체크할 수 없을 때 할 일. 체크박스 바로 아래에 보이고 함께 읽는다 */
  help?: string;
}

/** 동의 체크박스 하나. 처음에는 꺼져 있다(미리 체크해 두지 않는다) */
function ConsentRow({
  name,
  label,
  noticeId,
  help,
  value,
  error,
  onChange,
  inputRef,
  classNames,
}: ConsentRowProps) {
  const t = useKaslT();
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
    required: true,
  });
  return (
    <div className={classNames.field}>
      <div className={classNames.checkRow}>
        <input
          {...controlProps}
          aria-describedby={
            [controlProps['aria-describedby'], noticeId]
              .filter((id) => id !== undefined)
              .join(' ') || undefined
          }
          ref={inputRef}
          type="checkbox"
          name={name}
          checked={value === true}
          className={classNames.checkbox}
          onChange={(event) => {
            onChange(event.target.checked);
          }}
        />
        <label {...labelProps} className={classNames.checkLabel}>
          {label}
          <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>
        </label>
      </div>
      {help !== undefined && (
        <p {...helpProps} className={classNames.help}>
          {help}
        </p>
      )}
      {error !== undefined && (
        <p {...errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}

/**
 * 공개 폼 (문의, 신청 등 방문자가 내는 양식). 사이트는 폼의 항목을 백엔드에 정의하고(`PublicForm` 빈),
 * 화면에는 서버가 준 정의를 이 부품에 넘기기만 한다. 모양은 `classNames`로 입힌다.
 *
 * 부품이 하는 일:
 * - 항목 여덟 종류(한 줄 글, 여러 줄 글, 이메일, 전화번호, 선택, 예/아니요, 날짜, 수)를 정의의 순서대로 그린다.
 *   입력마다 보이는 레이블이 하나씩 있고, 필수는 글자로 알린다 (KWCAG 7.3.2).
 * - **개인정보 안내를 자동으로 넣는다**: 수집 항목·목적·보유 기간, 처리방침 링크. 시행 중인 처리방침에 이 양식의 정보가 해외로
 *   간다고 적혀 있으면 국외 이전 안내도 넣는다. 동의를 받는 폼이면 안내마다 동의 체크박스(처음에는 꺼져 있다)와, 동의하지 않을 때의
 *   다른 연락 방법을 보인다. 사이트 코드는 국외 이전을 적지 않는다: 관리자가 처리방침에 적은 답이 정한다.
 * - 동의를 받는 폼이면 만 14세 이상인지 확인하는 필수 체크박스를 동의 앞에 둔다. 만 14세 미만의 동의는 법정대리인이 해야 하는데(개인정보 보호법
 *   제22조의2 ①) 이 폼에는 그 절차가 없다. 왜 묻는지와 만 14세 미만이면 할 일을 체크박스 아래에 보인다. 끄는 방법은 두지 않는다.
 * - 양식을 연 사이 처리방침의 새 버전이 시행되면 바뀐 안내를 다시 읽어 와 다시 동의받는다. 입력한 값은 그대로 둔다.
 * - 오류는 칸 옆에 원인과 고칠 방법을 글자로 보이고, 첫 오류 칸으로 초점을 옮기며, 입력한 값은 그대로 둔다 (7.3.1).
 *   서버의 검증 오류(400, `values.<항목>`·`consent.*`)도 같은 자리에 보인다.
 * - 횟수 제한(429)과 그 밖의 실패는 보내기 버튼 옆에 알린다. 접수되면 폼 대신 완료 안내를 보이고 초점을 그 제목으로 옮긴다.
 *   답변하는 폼(`replyable`, 1:1 문의)이면 "답변이 등록되면 메일로 알려 드립니다"를 덧붙인다.
 * - 사람에게 보이지 않는 칸(`website`)을 비워 보낸다(스팸 방지. CAPTCHA는 쓰지 않는다, 7.3.3).
 * - 양식을 열 때마다(그리고 [새로 작성하기]마다) 중복 제출 막기 값을 만들어 함께 보낸다. 응답이 끊겨 다시 보내도
 *   서버가 같은 제출을 두 번 받지 않으므로, 실패 안내는 "접수됐는지 확인하지 못했다, 다시 보내도 된다"로 쓴다.
 * - 제출의 CSRF 토큰은 API 클라이언트가 처리한다.
 */
export function PublicForm({
  form: loaded,
  headingLevel = 2,
  onSubmitted,
  client = api,
  classNames = {},
}: PublicFormProps) {
  const t = useKaslT();
  const locale = useLocale();
  const apiUrl = useApiUrl();
  const to = useLocalePath();
  const honeypotId = useId();
  const [website, setWebsite] = useState('');
  const [idempotencyKey, setIdempotencyKey] = useState(newIdempotencyKey);
  const [receipt, setReceipt] = useState<FormReceipt | null>(null);
  /** 답변을 알릴 주소(답변하는 양식의 필수 이메일 항목에 적은 값). 접수 완료 안내에 그대로 보여 오타를 알아보게 한다 */
  const [replyTo, setReplyTo] = useState<string | null>(null);
  /** 정의에 없는 항목을 보냈다는 서버의 안내(화면의 폼 정의가 낡았다) */
  const [stale, setStale] = useState<string | null>(null);
  const doneRef = useRef<HTMLElement>(null);
  /** 처리방침이 바뀌어 다시 읽어 온 정의. 부모가 새 정의를 주면 그것을 쓴다 */
  const [reloaded, setReloaded] = useState<{ from: PublicFormView; form: PublicFormView } | null>(
    null,
  );
  const changedOnSubmit = reloaded !== null && reloaded.from === loaded;
  const definition = changedOnSubmit ? reloaded.form : loaded;
  /** 방문자에게 보인 안내의 처리방침 버전. 달라지면 앞의 안내에 한 동의를 푼다 */
  const [seenPolicy, setSeenPolicy] = useState(definition.policyVersion);
  const [policyChanged, setPolicyChanged] = useState(false);
  const policyChangedRef = useRef<HTMLParagraphElement>(null);
  const transferNoticeId = useId();

  const state = useForm<Values>({
    initialValues: initialValues(definition),
    // 동의는 다시 누르면 된다: 동의만 하고 떠날 때는 묻지 않는다
    confirmOnly: [FOURTEEN_OR_OLDER, COLLECTION, TRANSFER],
    validate: (values) => validate(definition, values, t, locale),
    onSubmit: async (values) => {
      setStale(null);
      try {
        const received = await client.post<FormReceipt>(
          apiUrl(publicFormSubmitUrl(definition.key)),
          toRequest(definition, values, website, idempotencyKey),
        );
        setReplyTo(replyEmailOf(definition, values));
        setReceipt(received);
        // 접수한 뒤 사이트가 다른 화면으로 옮길 때 묻지 않게 한다
        allowNext();
        onSubmitted?.(received);
        return undefined;
      } catch (error) {
        if (hasProblemCode(error, ProblemCode.privacyPolicyChanged)) {
          // 읽은 안내가 바뀌었다: 양식의 정의를 다시 읽으면 아래에서 동의를 풀고 바뀌었다고 알린다. 읽지 못하면 다시 보낼 때 다시 읽는다
          let form: PublicFormView;
          try {
            form = await client.get<PublicFormView>(apiUrl(publicFormUrl(definition.key)));
          } catch {
            return { [POLICY_CHANGED]: t('kasl.publicForm.failed.policyChanged') };
          }
          setReloaded({ from: loaded, form });
          return {};
        }
        if (!isApiError(error, 'validation')) throw error;
        const errors: Record<string, string> = {};
        for (const fieldError of error.fieldErrors) {
          // 양식이 그사이 바뀌었다: 서버가 말한 이유에 화면이 할 일을 붙인다
          if (fieldError.field === VALUES)
            setStale(`${fieldError.message} ${t('kasl.publicForm.failed.stale')}`);
          // 한 칸에 오류가 여럿이면 첫 번째만 보인다
          else errors[fieldError.field] ??= fieldError.message;
        }
        return errors;
      }
    },
  });

  // 처리방침이 바뀌었다: 앞의 안내를 읽고 한 동의는 새 안내에 대한 동의가 아니므로 풀고, 바뀌었다는 안내로 초점을 옮긴다
  if (seenPolicy !== definition.policyVersion) {
    setSeenPolicy(definition.policyVersion);
    if (definition.collectionConsentRequired) {
      setPolicyChanged(true);
      state.setValue(COLLECTION, false);
      state.setValue(TRANSFER, false);
    }
  }
  useLayoutEffect(() => {
    if (!policyChanged) return;
    // 보내기를 누른 뒤일 때만 초점을 옮긴다. 화면이 뒤에서 정의를 다시 읽은 것이면 입력하던 칸에 그대로 두고 알리기만 한다
    if (changedOnSubmit && policyChangedRef.current !== null) focusByCode(policyChangedRef.current);
    announce(t('kasl.publicForm.policyChanged'), 'assertive');
  }, [policyChanged, changedOnSubmit, seenPolicy, t]);

  // 처리방침을 시행하기 전이라 서버가 거부했다(409): 양식 대신 안내를 보이고 초점을 그리로 옮긴다
  const pendingRef = useRef<HTMLParagraphElement>(null);
  const rejectedPending = hasProblemCode(state.submitError, ProblemCode.privacyPolicyRequired);
  // 쓰던 문의를 메뉴, 뒤로 가기, 새로 고침, 창 닫기로 잃지 않게 묻는다. 접수했거나 양식 대신 안내를 보일 때는 잃을 것이 없다
  const { allowNext } = useLeaveConfirm(
    state.changed && receipt === null && !definition.privacyPolicyPending && !rejectedPending,
    t('kasl.publicForm.leave'),
  );
  useLayoutEffect(() => {
    if (!rejectedPending || pendingRef.current === null) return;
    focusByCode(pendingRef.current);
    announce(t('kasl.publicForm.privacyPending'));
  }, [rejectedPending, t]);

  // 접수되면 완료 안내의 제목으로 초점을 옮긴다(폼이 사라져 초점이 문서 처음으로 떨어지지 않게)
  useLayoutEffect(() => {
    if (receipt === null || doneRef.current === null) return;
    focusByCode(doneRef.current);
    announce(t('kasl.publicForm.done.title'));
  }, [receipt, t]);

  if (receipt !== null) {
    return (
      <div className={classNames.done}>
        <ToneIcon tone="success" />
        <div className={NOTICE_BODY_CLASS}>
          {createElement(
            `h${headingLevel}`,
            { ref: doneRef, tabIndex: -1, className: classNames.doneTitle },
            t('kasl.publicForm.done.title'),
          )}
          <p className={classNames.doneBody}>
            {t('kasl.publicForm.done.body', { at: formatDateTime(receipt.receivedAt, locale) })}
          </p>
          {definition.replyable && (
            <>
              {replyTo !== null && (
                // 방문자가 방금 적은 값이라 가리지 않는다: 주소를 잘못 적었으면 답을 받지 못하므로 여기서 알아보게 한다
                <p className={classNames.doneBody} data-kasl-form-reply-to="">
                  {t('kasl.publicForm.done.replyTo')} <strong>{replyTo}</strong>
                </p>
              )}
              <p className={classNames.doneBody}>{t('kasl.publicForm.done.reply')}</p>
            </>
          )}
          <button
            type="button"
            className={classNames.doneAgain}
            onClick={() => {
              state.reset(initialValues(definition));
              setReceipt(null);
              setReplyTo(null);
              // 새로 쓰는 양식은 새 제출이다
              setIdempotencyKey(newIdempotencyKey());
              setPolicyChanged(false);
            }}
          >
            {t('kasl.publicForm.done.again')}
          </button>
          {definition.replyable && (
            // 답이 오기 전에는 쓸 일이 없으므로 맨 아래에, 언제 쓰는지와 함께 둔다
            <ReplyLink
              href={to(FORM_REPLY_PATH)}
              className={classNames.policyLink}
              lead={t('kasl.publicForm.done.replyLinkLead')}
              t={t}
            />
          )}
        </div>
      </div>
    );
  }

  // 개인정보를 받는 양식은 처리방침을 시행하기 전에 받지 않는다: 양식 대신 안내만 보인다(서버도 거부한다).
  // 정의를 받은 뒤에 시행 전으로 돌아갈 수는 없지만, 서버가 같은 이유로 거부하면(409 `privacy-policy-required`) 같은 안내를 보인다
  if (definition.privacyPolicyPending || rejectedPending) {
    return (
      <p ref={pendingRef} tabIndex={-1} className={classNames.notice} data-kasl-privacy-pending="">
        <ToneIcon tone="info" />
        {t('kasl.publicForm.privacyPending')}
      </p>
    );
  }

  /** 칸 하나를 줄 부품에 잇는 값 */
  const rowProps = (name: string) => {
    const { value, error, onChange, inputRef } = state.field(name);
    return { value, error, onChange, inputRef };
  };

  const personal = definition.personalItems.length > 0;
  const contact = definition.alternativeContact;
  const submitError = state.submitError;
  let failure: string | null = stale;
  if (failure === null && submitError !== null) {
    if (isRateLimited(submitError)) {
      failure =
        submitError.retryAfter === undefined
          ? t('kasl.publicForm.failed.rateLimited')
          : t('kasl.publicForm.failed.rateLimitedFor', {
              minutes: Math.max(1, Math.ceil(submitError.retryAfter / 60)),
            });
    } else {
      failure = unplacedFieldErrorText(submitError) ?? t('kasl.publicForm.failed.generic');
    }
  }

  return (
    <form noValidate className={classNames.form} onSubmit={state.handleSubmit}>
      {definition.replyable && (
        <ReplyLink
          href={to(FORM_REPLY_PATH)}
          className={classNames.policyLink}
          lead={t('kasl.publicForm.replyLink.lead')}
          t={t}
        />
      )}
      {definition.fields.some((field) => field.required) && (
        // 폼 안에 둔다: 접수를 마치면 칸과 함께 사라진다
        <p className={classNames.help}>{t('kasl.publicForm.requiredNote')}</p>
      )}
      {definition.fields.map((field) => (
        <FieldRow
          key={field.name}
          field={field}
          {...rowProps(`${VALUE_PREFIX}${field.name}`)}
          classNames={classNames}
        />
      ))}

      {policyChanged && (
        <p
          ref={policyChangedRef}
          tabIndex={-1}
          className={classNames.notice}
          data-kasl-policy-changed=""
        >
          <ToneIcon tone="warning" />
          {t('kasl.publicForm.policyChanged')}
        </p>
      )}
      {personal && (
        <div className={classNames.privacy}>
          {createElement(
            `h${headingLevel}`,
            { className: classNames.privacyTitle },
            t('kasl.publicForm.privacy.title'),
          )}
          <dl className={classNames.privacyList}>
            <dt className={classNames.privacyTerm}>{t('kasl.publicForm.privacy.items')}</dt>
            <dd className={classNames.privacyValue}>{definition.personalItems.join(', ')}</dd>
            <dt className={classNames.privacyTerm}>{t('kasl.publicForm.privacy.purpose')}</dt>
            <dd className={classNames.privacyValue}>{definition.purpose}</dd>
            <dt className={classNames.privacyTerm}>{t('kasl.publicForm.privacy.retention')}</dt>
            <dd className={classNames.privacyValue}>{definition.retention}</dd>
          </dl>
          {definition.collectionConsentRequired && contact !== null && (
            <p className={classNames.notice}>
              <ToneIcon tone="info" />
              {t('kasl.publicForm.privacy.refusal', { contact })}
            </p>
          )}
          <p>
            {/* 입력하던 내용이 사라지지 않게 새 창으로 연다 */}
            <NewWindowLink href={definition.policyUrl} className={classNames.policyLink}>
              {t('kasl.publicForm.privacy.policy')}
            </NewWindowLink>
            {/* 처리방침은 한국어로만 공개한다. 다른 언어의 양식에서는 열기 전에 알린다 */}
            {locale !== 'ko' && ` ${t('kasl.publicForm.privacy.policyLanguage')}`}
          </p>
        </div>
      )}
      {definition.collectionConsentRequired && (
        // 만 14세 미만은 동의하기 전에 알아야 하므로 동의 체크박스보다 앞에 둔다
        <ConsentRow
          name={FOURTEEN_OR_OLDER}
          label={t('kasl.publicForm.consent.fourteenOrOlder')}
          help={t('kasl.publicForm.consent.fourteenOrOlder.help', { contact: contact ?? '' })}
          {...rowProps(FOURTEEN_OR_OLDER)}
          classNames={classNames}
        />
      )}
      {definition.collectionConsentRequired && (
        <ConsentRow
          name={COLLECTION}
          label={t('kasl.publicForm.consent.collection')}
          {...rowProps(COLLECTION)}
          classNames={classNames}
        />
      )}
      {definition.transfer !== null && (
        <TransferNotice
          id={transferNoticeId}
          transfer={definition.transfer}
          lead={t('kasl.publicForm.transfer.lead')}
          headingLevel={headingLevel}
          classNames={classNames}
        />
      )}
      {definition.transfer?.consentRequired === true && (
        <ConsentRow
          name={TRANSFER}
          label={t('kasl.publicForm.consent.transfer')}
          noticeId={transferNoticeId}
          {...rowProps(TRANSFER)}
          classNames={classNames}
        />
      )}

      {/*
        사람에게 보이지 않는 칸. 화면 밖에 두고 화면 낭독기와 Tab 순서에서도 뺀다. 자동으로 채우는 프로그램만 값을 넣는다.
        값이 있으면 서버는 받은 것처럼 답하고 저장하지 않는다.
      */}
      <div
        aria-hidden="true"
        style={{ position: 'absolute', left: -9999, width: 1, height: 1, overflow: 'hidden' }}
      >
        <label htmlFor={honeypotId}>{t('kasl.publicForm.honeypot')}</label>
        <input
          id={honeypotId}
          type="text"
          name="website"
          tabIndex={-1}
          autoComplete="off"
          value={website}
          onChange={(event) => {
            setWebsite(event.target.value);
          }}
        />
      </div>

      {failure !== null && (
        <p role="alert" className={classNames.submitError}>
          <ToneIcon tone="danger" />
          {failure}
        </p>
      )}
      <button
        type="submit"
        className={classNames.submit}
        // 보내는 동안 다시 누르지 못하게 하되, 버튼이 초점을 잃지 않게 disabled 대신 aria-disabled를 쓴다
        aria-disabled={state.submitting ? true : undefined}
        onClick={(event) => {
          if (state.submitting) event.preventDefault();
        }}
      >
        {state.submitting ? t('kasl.publicForm.submitting') : t('kasl.publicForm.submit')}
      </button>
    </form>
  );
}
