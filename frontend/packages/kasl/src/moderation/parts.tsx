import { ToneIcon } from '../ui/Alert.tsx';
import { FieldErrorIcon, useMoreHelp } from '../ui/form.tsx';
import { usePublicCount } from '../ui/public-count.tsx';
import { type ReactNode, useLayoutEffect, useRef } from 'react';
import { isApiError, isRateLimited } from '../api/errors.ts';
import { focusByCode } from '../headless/a11y/focus.tsx';
import { type FormFieldBinding, unplacedFieldErrorText, useField } from '../headless/form.ts';
import { useReportT } from './messages/index.ts';

/**
 * 신고 부품의 모양. 코어는 동작만 정하고 클래스는 사이트가 넘긴다.
 * 회원 화면의 모양(`MemberClassNames`)과 같은 이름이라 회원 화면의 클래스를 그대로 넘길 수 있다.
 */
export interface ReportClassNames {
  form?: string | undefined;
  field?: string | undefined;
  label?: string | undefined;
  /** "(필수)" 글자 */
  required?: string | undefined;
  /** "(선택)" 글자 */
  optional?: string | undefined;
  input?: string | undefined;
  /**
   * 선택 칸(신고 사유, 고르기만 하는 콤보 상자): 칸. 없으면 `input`. 꺾쇠를 칸 안쪽 끝에 놓으므로 `relative`를 준다.
   * 값이 없어 안내 글자를 보이는 동안 칸에 `data-empty`가 붙는다
   */
  select?: string | undefined;
  /** 선택 칸 안쪽 끝의 꺾쇠(장식, 기본 그림은 글자 크기 1em) */
  selectChevron?: string | undefined;
  /** 선택 칸이 여는 떠 있는 목록 (`position: fixed`로 칸 아래에 놓인다) */
  selectListbox?: string | undefined;
  /** 목록의 선택지. 활성 항목에 `data-active`, 고른 항목에 `data-selected`, 쓸 수 없는 항목에 `aria-disabled`가 붙는다 */
  selectOption?: string | undefined;
  /** 고른 선택지의 체크 표시(✓)를 감싸는 요소 */
  selectIndicator?: string | undefined;
  help?: string | undefined;
  /** 레이블과 (?) 버튼(보조 도움말이 있는 칸)을 한 줄로 묶는 줄 */
  labelRow?: string | undefined;
  error?: string | undefined;
  fieldset?: string | undefined;
  legend?: string | undefined;
  checkRow?: string | undefined;
  checkbox?: string | undefined;
  checkLabel?: string | undefined;
  button?: string | undefined;
  secondaryButton?: string | undefined;
  actions?: string | undefined;
  link?: string | undefined;
  lead?: string | undefined;
  /** 결과·상태 안내 */
  notice?: string | undefined;
  /** 실패 안내(`role="alert"`) */
  alert?: string | undefined;
  section?: string | undefined;
  sectionTitle?: string | undefined;
  list?: string | undefined;
  /** 대화상자의 상자. 낮은 화면에서 안이 스크롤되게 한다 */
  dialog?: string | undefined;
  dialogBackdrop?: string | undefined;
  dialogTitle?: string | undefined;
  /** 대화상자의 버튼 줄: 닫는 버튼([취소])이 앞, 보내기가 뒤이고 둘을 양 끝으로 떨어뜨린다(없으면 `actions`) */
  dialogActions?: string | undefined;
}

type Translate = ReturnType<typeof useReportT>;

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

/** 이메일 칸의 검사. 비었거나 모양이 틀리면 고칠 방법을 담은 문구를 돌려준다 (KWCAG 7.3.1) */
export function emailProblem(value: string, t: Translate): string | undefined {
  const text = value.trim();
  if (text === '') return t('kasl.report.error.emailRequired');
  return EMAIL.test(text) ? undefined : t('kasl.report.error.emailFormat');
}

/** 보내기가 칸 오류가 아닌 이유로 실패했을 때의 안내 문구 */
function describeFailure(error: unknown, t: Translate): string {
  // 서버가 이 폼에 없는 칸으로 알린 까닭("신고할 수 없는 게시물입니다", 정식 신고의 기한)은 그 문구를 그대로 보인다
  const unplaced = unplacedFieldErrorText(error);
  if (unplaced !== null) return unplaced;
  if (isRateLimited(error)) {
    return error.retryAfter === undefined
      ? t('kasl.report.error.rateLimited')
      : t('kasl.report.error.rateLimitedFor', {
          minutes: Math.max(1, Math.ceil(error.retryAfter / 60)),
        });
  }
  if (isApiError(error, 'network')) return t('kasl.report.error.network');
  if (isApiError(error) && error.detail !== undefined && error.kind !== 'server') {
    return error.detail;
  }
  return t('kasl.report.error.unknown');
}

interface RowProps extends FormFieldBinding<string> {
  label: string;
  classNames: ReportClassNames;
  /** 칸 아래에 늘 보이는 도움말 */
  help?: string | undefined;
  /**
   * 접어 두는 보조 도움말(배경·예시). 레이블 옆 (?) 버튼(이름 "〈레이블〉 도움말")으로 레이블 줄 바로 아래(칸 앞)에 펼친다.
   * 공개 화면에는 관련 법령 버튼(`basis`)을 두지 않는다
   */
  moreHelp?: ReactNode;
  required?: boolean;
}

interface TextRowProps extends RowProps {
  type?: 'text' | 'email' | 'tel';
  autoComplete: string;
  maxLength?: number;
}

function RequiredMark({ classNames }: { classNames: ReportClassNames }) {
  const t = useReportT();
  // 필수는 색이나 기호만이 아니라 글자로 알린다 (KWCAG 5.4.1)
  return <span className={classNames.required}>{` (${t('kasl.a11y.required')})`}</span>;
}

/** 선택 표시: 필수 표시와 같은 자리·같은 띄어쓰기 */
export function OptionalMark({ classNames }: { classNames: ReportClassNames }) {
  const t = useReportT();
  return <span className={classNames.optional}>{` (${t('kasl.a11y.optional')})`}</span>;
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
  const labelElement = (
    <label {...labelProps} className={classNames.label}>
      {label}
      {required ? (
        <RequiredMark classNames={classNames} />
      ) : (
        <OptionalMark classNames={classNames} />
      )}
    </label>
  );
  return (
    <div className={classNames.field}>
      {more.button === null ? (
        labelElement
      ) : (
        <div className={classNames.labelRow}>
          {labelElement}
          {more.button}
        </div>
      )}
      {more.panel}
      <input
        {...count.inputProps}
        type={type}
        name={name}
        value={value}
        autoComplete={autoComplete}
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

interface CheckRowProps extends FormFieldBinding<boolean> {
  label: ReactNode;
  classNames: ReportClassNames;
  help?: string | undefined;
  /** 반드시 체크해야 하는 칸(동의, 확인). 레이블 끝에 "(필수)"를 붙인다 */
  required?: boolean;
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

/** 보내기 실패 안내. 내용이 없어도 자리는 늘 있어야 나타날 때 읽힌다 */
export function FailureAlert({
  error,
  classNames,
}: {
  error: unknown;
  classNames: ReportClassNames;
}) {
  const t = useReportT();
  return (
    <p role="alert" className={error === null ? undefined : classNames.alert}>
      {error !== null ? <ToneIcon tone="danger" /> : null}
      {error === null ? '' : describeFailure(error, t)}
    </p>
  );
}

/**
 * 폼을 대신해 나타나는 결과 안내. 폼이 사라지면 초점이 갈 곳이 없어지므로 이 글로 초점을 옮긴다 (KWCAG 6.1.2·8.2.1).
 */
export function Result({
  classNames,
  children,
}: {
  classNames: ReportClassNames;
  children: ReactNode;
}) {
  const ref = useRef<HTMLParagraphElement>(null);
  useLayoutEffect(() => {
    if (ref.current !== null) focusByCode(ref.current);
  }, []);
  return (
    <p ref={ref} tabIndex={-1} className={classNames.notice} data-kasl-report-result="">
      <ToneIcon tone="info" />
      {children}
    </p>
  );
}
