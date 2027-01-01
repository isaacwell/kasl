import { ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon, useMoreHelp } from '../ui/form.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import { type ReactNode, useId, useState } from 'react';
import { ConfirmDialog } from '../headless/ConfirmDialog.tsx';
import { SelectCombobox } from '../headless/SelectCombobox.tsx';
import type { TabsClassNames } from '../headless/Tabs.tsx';
import { isApiError, isRateLimited } from '../api/errors.ts';
import { fieldErrorsFromApi } from '../api/form-errors.ts';
import {
  type FormErrors,
  type FormFieldBinding,
  unplacedFieldErrorText,
  useField,
} from '../headless/form.ts';
import { useMemberT } from './messages/index.ts';

/** 회원 화면의 모양. 코어는 동작만 정하고 클래스는 사이트가 넘긴다 */
export interface MemberClassNames {
  root?: string;
  title?: string;
  /** 제목 아래의 안내 문단 */
  lead?: string;
  form?: string;
  field?: string;
  label?: string;
  /** "(필수)" 글자 */
  required?: string;
  /** 레이블 끝의 " (선택)" 표시 */
  optional?: string;
  input?: string;
  /** 선택 칸(신고 부품의 신고 사유, 부가 정보의 선택 항목)의 칸·꺾쇠·목록·선택지·고른 표시. 뜻은 `ReportClassNames`에 적었다 */
  select?: string;
  selectChevron?: string;
  selectListbox?: string;
  selectOption?: string;
  selectIndicator?: string;
  help?: string;
  /** 레이블과 (?) 버튼(보조 도움말이 있는 칸)을 한 줄로 묶는 줄 */
  labelRow?: string;
  error?: string;
  /** 비밀번호 칸과 [비밀번호 보기] 버튼을 묶는 줄 */
  passwordRow?: string;
  passwordToggle?: string;
  fieldset?: string;
  legend?: string;
  checkRow?: string;
  /** 선택지 아래의 설명(탈퇴의 "남깁니다" 안내 등). 라디오 줄 밖, 레이블 글 아래에 들여 둔다 */
  choiceDescription?: string;
  checkbox?: string;
  checkLabel?: string;
  /** 보내기 버튼 */
  button?: string;
  /** 그 밖의 버튼 */
  secondaryButton?: string;
  /** 되돌릴 수 없는 일의 버튼(탈퇴) */
  dangerButton?: string;
  actions?: string;
  link?: string;
  /** 결과·상태 안내(`role="status"`) */
  notice?: string;
  /** 실패 안내(`role="alert"`) */
  alert?: string;
  section?: string;
  sectionTitle?: string;
  /** 구역 안의 단계 제목(`<h3>`) */
  subsectionTitle?: string;
  /** 내 정보의 값 목록(`<dl>`) */
  list?: string;
  /** 값 목록의 항목 이름(`<dt>`)과 값(`<dd>`) */
  term?: string;
  value?: string;
  dialog?: string;
  dialogBackdrop?: string;
  dialogTitle?: string;
  /** 확인 대화상자의 버튼 줄: [취소]가 앞, 확인이 뒤. 둘을 양 끝으로 떨어뜨린다(없으면 `actions`) */
  dialogActions?: string;
  /**
   * 내 정보의 탭: `list`(탭 줄), `tab`(탭 하나), `panel`(내용 칸), `root`(전체). 선택한 탭에는 `data-selected`가 붙는다.
   * 선택한 탭은 색만으로 구분하지 않는다: 굵기나 밑줄도 바꾼다 (KWCAG 5.4.1)
   */
  tabs?: TabsClassNames;
}

export type Translate = ReturnType<typeof useMemberT>;

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 이메일 칸의 검사. 비었거나 모양이 틀리면 고칠 방법을 담은 문구를 돌려준다 (KWCAG 7.3.1) */
export function emailProblem(value: string, t: Translate): string | undefined {
  const text = value.trim();
  if (text === '') return t('kasl.member.error.emailRequired');
  return EMAIL.test(text) ? undefined : t('kasl.member.error.emailFormat');
}

/**
 * 새 비밀번호의 검사 (길이, 출력 가능한 ASCII만, 2종류 이상).
 * 서버가 다시 검사한다(유출된 비밀번호 등은 서버만 안다). 오가기 전에 칸 옆에서 바로 알리려는 것이다.
 *
 * @returns 어긴 규칙의 이름. 규칙을 지켰으면 null
 */
export function passwordProblem(
  value: string,
  min: number,
  max: number,
): 'required' | 'tooShort' | 'tooLong' | 'characters' | 'kinds' | null {
  if (value === '') return 'required';
  if (!/^[\x20-\x7e]+$/.test(value)) return 'characters';
  if (value.length < min) return 'tooShort';
  if (value.length > max) return 'tooLong';
  const kinds = [/[a-z]/, /[A-Z]/, /[0-9]/, /[^a-zA-Z0-9]/].filter((kind) => kind.test(value));
  return kinds.length < 2 ? 'kinds' : null;
}

export function newPasswordError(
  value: string,
  rule: { min: number; max: number },
  t: Translate,
): string | undefined {
  switch (passwordProblem(value, rule.min, rule.max)) {
    case 'required':
      return t('kasl.member.error.password.required');
    case 'characters':
      return t('kasl.member.error.password.characters');
    case 'tooShort':
      return t('kasl.member.error.password.tooShort', { min: rule.min, length: value.length });
    case 'tooLong':
      return t('kasl.member.error.password.tooLong', { max: rule.max, length: value.length });
    case 'kinds':
      return t('kasl.member.error.password.kinds');
    case null:
      return undefined;
  }
}

/**
 * 새 비밀번호 확인 칸의 검사. 새 비밀번호를 정하는 곳(가입, 초대 가입, 재설정, 내 정보의 변경)은 확인 칸을 두고, 두 값이 다르면 보내지 않는다.
 * 서버로는 새 비밀번호 하나만 보낸다(확인은 화면의 일이다).
 */
export function confirmPasswordError(
  value: string,
  confirm: string,
  t: Translate,
): string | undefined {
  if (confirm === '') return t('kasl.member.error.passwordConfirm.required');
  return confirm === value ? undefined : t('kasl.member.error.passwordConfirm.mismatch');
}

/** 보내기가 칸 오류가 아닌 이유로 실패했을 때의 안내 문구 */
export function describeFailure(error: unknown, t: Translate): string {
  const unplaced = unplacedFieldErrorText(error);
  if (unplaced !== null) return unplaced;
  if (isRateLimited(error)) {
    return error.retryAfter === undefined
      ? t('kasl.member.error.rateLimited')
      : t('kasl.member.error.rateLimitedFor', {
          minutes: Math.max(1, Math.ceil(error.retryAfter / 60)),
        });
  }
  if (isApiError(error, 'network')) return t('kasl.member.error.network');
  if (isApiError(error) && error.detail !== undefined && error.kind !== 'server') {
    return error.detail;
  }
  // 계속되는 오류를 사이트에 문의할 때 단서가 되게 추적 번호를 보인다
  if (isApiError(error) && error.traceId !== undefined) {
    return t('kasl.member.error.unknownTrace', { traceId: error.traceId });
  }
  return t('kasl.member.error.unknown');
}

/** 서버의 칸 오류면 폼에 돌려줄 값으로 바꾸고, 그 밖의 실패는 다시 던진다. 폼의 `onSubmit`이 쓴다 */
export async function fieldErrors<Values>(
  run: () => Promise<void>,
): Promise<FormErrors<Values> | undefined> {
  try {
    await run();
  } catch (error) {
    const errors = fieldErrorsFromApi<Values>(error);
    if (errors === undefined) throw error;
    return errors;
  }
  return undefined;
}

/** 내 정보의 한 구역에서 한 일의 결과. 누른 자리 가까이에 보인다. 읽어 주는 것은 `announce`가 따로 한다 */
export function SectionStatus({
  message,
  classNames,
}: {
  message: string;
  classNames: MemberClassNames;
}) {
  return (
    <p className={classNames.notice} data-kasl-member-status="">
      <ToneIcon tone="info" />
      {message}
    </p>
  );
}

interface RowProps extends FormFieldBinding<string> {
  label: string;
  classNames: MemberClassNames;
  /** 칸 아래에 늘 보이는 도움말 */
  help?: string | undefined;
  /**
   * 접어 두는 보조 도움말(배경·이유·예시). 레이블 옆 (?) 버튼(이름 "〈레이블〉 도움말")으로 레이블 줄 바로 아래(칸 앞)에 펼친다.
   * 공개 화면에는 관련 법령 버튼(`basis`)을 두지 않는다
   */
  moreHelp?: ReactNode;
  required?: boolean;
}

interface TextRowProps extends RowProps {
  type?: 'text' | 'email';
  autoComplete: string;
  maxLength?: number;
}

function RequiredMark({ classNames }: { classNames: MemberClassNames }) {
  const t = useMemberT();
  // 필수는 색이나 기호만이 아니라 글자로 알린다 (KWCAG 5.4.1)
  return <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>;
}

/** 선택 표시: 필수 표시와 같은 자리·같은 띄어쓰기 */
function OptionalMark({ classNames }: { classNames: MemberClassNames }) {
  const t = useMemberT();
  return <span className={classNames.optional}>{` (${t('kasl.a11y.optional')})`}</span>;
}

/** 칸의 레이블 줄: 보조 도움말이 있으면 레이블과 (?) 버튼을 한 줄(`labelRow`)로 묶는다 */
function LabelLine({
  more,
  classNames,
  children,
}: {
  more: ReactNode;
  classNames: MemberClassNames;
  children: ReactNode;
}) {
  if (more === null) return children;
  return (
    <div className={classNames.labelRow}>
      {children}
      {more}
    </div>
  );
}

/** 글자 칸 하나: 보이는 레이블 + 입력 + 도움말 + 칸 옆의 오류 문구 */
export function TextRow({
  label,
  name,
  value,
  onChange,
  error,
  inputRef,
  classNames,
  help,
  moreHelp,
  required = true,
  type = 'text',
  autoComplete,
  maxLength,
}: TextRowProps) {
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
    required,
  });
  const more = useMoreHelp(label, moreHelp);
  const count = usePublicCount({
    value,
    max: maxLength,
    controlProps,
    inputRef,
    errorClassName: classNames.error,
  });
  return (
    <div className={classNames.field}>
      <LabelLine more={more.button} classNames={classNames}>
        <label {...labelProps} className={classNames.label}>
          {label}
          {required ? (
            <RequiredMark classNames={classNames} />
          ) : (
            <OptionalMark classNames={classNames} />
          )}
        </label>
      </LabelLine>
      {more.panel}
      <input
        {...count.inputProps}
        type={type}
        name={name}
        value={value}
        autoComplete={autoComplete}
        // 이메일·닉네임은 맞춤법 검사와 첫 글자 대문자 바꿈이 방해가 된다
        spellCheck={false}
        autoCapitalize="off"
        className={classNames.input}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      {help !== undefined && (
        <p {...helpProps} className={classNames.help}>
          {help}
        </p>
      )}
      {count.notes}
      {error !== undefined && (
        <p {...errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}

interface TextAreaRowProps extends RowProps {
  autoComplete: string;
  maxLength?: number;
}

/** 여러 줄 글 칸. `maxLength`를 주면 글자 수와 한도를 알린다 */
export function TextAreaRow({
  label,
  name,
  value,
  onChange,
  error,
  inputRef,
  classNames,
  help,
  required = true,
  autoComplete,
  maxLength,
}: TextAreaRowProps) {
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
    required,
  });
  const count = usePublicCount({
    value,
    max: maxLength,
    controlProps,
    inputRef,
    multiline: true,
    errorClassName: classNames.error,
  });
  return (
    <div className={classNames.field}>
      <label {...labelProps} className={classNames.label}>
        {label}
        {required ? (
          <RequiredMark classNames={classNames} />
        ) : (
          <OptionalMark classNames={classNames} />
        )}
      </label>
      <textarea
        {...count.inputProps}
        name={name}
        value={value}
        rows={4}
        autoComplete={autoComplete}
        className={classNames.input}
        onChange={(event) => {
          onChange(event.target.value);
        }}
      />
      {help !== undefined && (
        <p {...helpProps} className={classNames.help}>
          {help}
        </p>
      )}
      {count.notes}
      {error !== undefined && (
        <p {...errorProps} className={classNames.error}>
          <FieldErrorIcon />
          {error}
        </p>
      )}
    </div>
  );
}

interface SelectRowProps extends RowProps {
  options: readonly { value: string; label: string }[];
}

/** 선택 칸: 고르기만 하는 콤보 상자. 신고 부품의 신고 사유와 같은 모양이다 */
export function SelectRow({
  label,
  name,
  value,
  onChange,
  error,
  inputRef,
  classNames,
  help,
  required = true,
  options,
}: SelectRowProps) {
  const { controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
    required,
  });
  return (
    <SelectCombobox
      label={
        <>
          {label}
          {required ? (
            <RequiredMark classNames={classNames} />
          ) : (
            <OptionalMark classNames={classNames} />
          )}
        </>
      }
      options={options}
      value={value}
      onChange={onChange}
      id={controlProps.id}
      name={name}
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
    </SelectCombobox>
  );
}

interface PasswordRowProps extends RowProps {
  /** `current-password`(로그인, 본인 확인)나 `new-password`(가입, 변경): 비밀번호 관리자가 알맞게 채운다 (KWCAG 7.3.4) */
  autoComplete: 'current-password' | 'new-password';
}

/**
 * 비밀번호 칸.
 *
 * - **붙여넣기를 막지 않는다**(비밀번호 관리자와 붙여넣기를 쓸 수 있어야 한다, WCAG 3.3.8). `onPaste`를 가로채지 않는다.
 * - [비밀번호 보기]는 토글 버튼(`aria-pressed`)이다. 누르면 칸이 글자로 바뀌어 입력한 값을 확인할 수 있다.
 * - 작성 규칙은 칸 아래의 글로 늘 보이고 `aria-describedby`로 칸에 이어져, 칸에 닿을 때 오류 문구와 함께 읽힌다.
 */
export function PasswordRow({
  label,
  name,
  value,
  onChange,
  error,
  inputRef,
  classNames,
  help,
  moreHelp,
  required = true,
  autoComplete,
}: PasswordRowProps) {
  const t = useMemberT();
  const [shown, setShown] = useState(false);
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
    required,
  });
  const more = useMoreHelp(label, moreHelp);
  return (
    <div className={classNames.field}>
      <LabelLine more={more.button} classNames={classNames}>
        <label {...labelProps} className={classNames.label}>
          {label}
          {required ? (
            <RequiredMark classNames={classNames} />
          ) : (
            <OptionalMark classNames={classNames} />
          )}
        </label>
      </LabelLine>
      {more.panel}
      <div className={classNames.passwordRow}>
        <input
          {...controlProps}
          ref={inputRef}
          type={shown ? 'text' : 'password'}
          name={name}
          value={value}
          autoComplete={autoComplete}
          spellCheck={false}
          autoCapitalize="off"
          autoCorrect="off"
          className={classNames.input}
          onChange={(event) => {
            onChange(event.target.value);
          }}
        />
        <button
          type="button"
          aria-pressed={shown}
          aria-controls={controlProps.id}
          className={classNames.passwordToggle}
          onClick={() => {
            setShown((current) => !current);
          }}
        >
          {t('kasl.member.password.show', { label })}
        </button>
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

interface CheckRowProps extends FormFieldBinding<boolean> {
  label: ReactNode;
  classNames: MemberClassNames;
  help?: string | undefined;
  /** 반드시 체크해야 하는 칸(동의, 확인). 레이블 끝에 "(필수)"를 붙인다 */
  required?: boolean;
  /** 하지 않아도 되는 동의. 레이블 끝에 "(선택)"을 붙인다(법 제22조의 필수·선택 구분) */
  optional?: boolean;
}

/** 체크박스 하나. 레이블 전체가 누르는 영역이다 */
export function CheckRow({
  label,
  name,
  value,
  onChange,
  error,
  inputRef,
  classNames,
  help,
  required = false,
  optional = false,
}: CheckRowProps) {
  const { labelProps, controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
    required,
  });
  return (
    <div className={classNames.field}>
      <div className={classNames.checkRow}>
        <input
          {...controlProps}
          ref={inputRef}
          type="checkbox"
          name={name}
          checked={value}
          className={classNames.checkbox}
          onChange={(event) => {
            onChange(event.target.checked);
          }}
        />
        <label {...labelProps} className={classNames.checkLabel}>
          {label}
          {required && <RequiredMark classNames={classNames} />}
          {!required && optional && <OptionalMark classNames={classNames} />}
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

interface ChoiceRowProps<Value extends string> extends FormFieldBinding<Value | ''> {
  legend: string;
  /** `description`은 그 선택지 바로 아래에 보이고 라디오의 설명으로 읽힌다(고르면 무엇이 되는지). */
  choices: readonly { value: Value; label: string; description?: string | undefined }[];
  classNames: MemberClassNames;
  help?: string | undefined;
}

/**
 * 하나를 고르는 묶음(라디오). **처음에는 아무것도 고르지 않은 상태다**: 만 14세 확인과 탈퇴할 때 글의 처리처럼
 * 사용자가 직접 골라야 하는 것에 쓴다. 오류가 나면 첫 라디오로 초점이 간다.
 */
export function ChoiceRow<Value extends string>({
  legend,
  name,
  value,
  onChange,
  error,
  inputRef,
  choices,
  classNames,
  help,
}: ChoiceRowProps<Value>) {
  const { controlProps, helpProps, errorProps } = useField({
    error,
    hasHelp: help !== undefined,
  });
  const legendId = `${controlProps.id}-legend`;
  return (
    <div
      role="radiogroup"
      className={classNames.fieldset}
      aria-labelledby={legendId}
      aria-required="true"
      aria-describedby={controlProps['aria-describedby']}
      aria-invalid={controlProps['aria-invalid']}
    >
      <p id={legendId} className={classNames.legend}>
        {legend}
        <RequiredMark classNames={classNames} />
      </p>
      {choices.map((choice, index) => {
        const descriptionId = `${controlProps.id}-${choice.value}-description`;
        const row = (
          <div key={choice.value} className={classNames.checkRow}>
            <input
              ref={index === 0 ? inputRef : undefined}
              id={`${controlProps.id}-${choice.value}`}
              type="radio"
              name={name}
              value={choice.value}
              checked={value === choice.value}
              aria-describedby={choice.description === undefined ? undefined : descriptionId}
              className={classNames.checkbox}
              onChange={() => {
                onChange(choice.value);
              }}
            />
            <label htmlFor={`${controlProps.id}-${choice.value}`} className={classNames.checkLabel}>
              {choice.label}
            </label>
          </div>
        );
        if (choice.description === undefined) return row;
        // 긴 설명은 레이블 줄 밖에 둔다: 라디오가 레이블 첫 줄 옆에 남고, 설명이 레이블의 일부로 보이지 않는다
        return (
          <div key={choice.value}>
            {row}
            <p
              id={descriptionId}
              className={[classNames.help, classNames.choiceDescription]
                .filter((part) => part !== undefined)
                .join(' ')}
            >
              {choice.description}
            </p>
          </div>
        );
      })}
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

/** 보내기 실패 안내. 내용이 없어도 자리는 늘 있어야 나타날 때 읽힌다 */
export function FailureAlert({
  error,
  classNames,
}: {
  error: unknown;
  classNames: MemberClassNames;
}) {
  const t = useMemberT();
  return (
    <p role="alert" className={error === null ? undefined : classNames.alert}>
      {error !== null ? <ToneIcon tone="danger" /> : null}
      {error === null ? '' : describeFailure(error, t)}
    </p>
  );
}

export interface ConfirmStepProps {
  open: boolean;
  title: string;
  /** 무엇이 바뀌고 되돌릴 수 있는지 */
  body: ReactNode;
  /** 확인 버튼의 글. 하는 일을 그대로 적는다("탈퇴하기") */
  confirmLabel: string;
  /** 되돌릴 수 없는 일이면 위험 버튼 모양 */
  danger?: boolean;
  /** 처리 중이면 확인 버튼을 다시 누를 수 없고, [취소]·Esc로도 닫히지 않는다 */
  busy: boolean;
  /** 처리하다 실패했을 때의 오류(없으면 null). 대화상자 안에 보인다 */
  error: unknown;
  onConfirm: () => void;
  onCancel: () => void;
  classNames: MemberClassNames;
}

/**
 * 회원이 자기 데이터를 지우거나 되돌릴 수 없게 바꾸기 전의 확인 단계 (WCAG 3.3.4 오류 예방).
 * 동작은 공용 `ConfirmDialog`다: 처음 초점은 [취소]이고, 닫으면 연 버튼으로 초점이 돌아간다. 여기서는 회원 화면의 모양과 오류 문구만 정한다.
 */
export function ConfirmStep({
  open,
  title,
  body,
  confirmLabel,
  danger = false,
  busy,
  error,
  onConfirm,
  onCancel,
  classNames,
}: ConfirmStepProps) {
  const t = useMemberT();
  return (
    <ConfirmDialog
      open={open}
      title={title}
      description={body}
      confirmLabel={confirmLabel}
      cancelLabel={t('kasl.member.confirm.cancel')}
      danger={danger}
      busy={busy}
      error={
        error === null ? null : (
          <>
            <ToneIcon tone="danger" />
            {describeFailure(error, t)}
          </>
        )
      }
      onConfirm={onConfirm}
      onCancel={onCancel}
      classNames={{
        panel: classNames.dialog,
        backdrop: classNames.dialogBackdrop,
        title: classNames.dialogTitle,
        error: classNames.alert,
        actions: classNames.dialogActions ?? classNames.actions,
        cancel: classNames.secondaryButton,
        confirm: classNames.button,
        dangerConfirm: classNames.dangerButton,
      }}
    />
  );
}

/**
 * 버튼을 눌러야 펼치는 폼. 내 정보의 이메일 변경·비밀번호 변경·패스키 추가처럼 가끔 하는 일의 칸(특히 "현재 비밀번호")을
 * 늘 펼쳐 두지 않는다. 버튼은 `aria-expanded`·`aria-controls`를 갖고 초점은 버튼에 남는다(APG Disclosure, 다음 Tab이 폼으로 간다).
 * 접어도 폼은 그대로 남아(숨김) 입력과 단계(인증 코드 입력 등)를 잃지 않는다. `open`이 참이면 늘 펼친다(진행 중인 단계).
 */
export function FormDisclosure({
  label,
  classNames,
  open: forced = false,
  children,
}: {
  label: string;
  classNames: MemberClassNames;
  open?: boolean;
  children: ReactNode;
}) {
  const id = useId();
  const [opened, setOpened] = useState(false);
  const open = forced || opened;
  return (
    <>
      {!forced && (
        <p className={classNames.actions}>
          <button
            type="button"
            className={classNames.secondaryButton}
            aria-expanded={open}
            aria-controls={id}
            onClick={() => {
              setOpened((current) => !current);
            }}
          >
            {label}
          </button>
        </p>
      )}
      <div id={id} hidden={!open} className={open ? 'contents' : undefined}>
        {children}
      </div>
    </>
  );
}
