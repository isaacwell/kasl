import type { InputHTMLAttributes, Ref } from 'react';
import { type UseDateInputOptions, useDateInput } from '../headless/date.ts';
import { useField } from '../headless/form.ts';
import {
  type FieldCommon,
  type FieldHelpProps,
  type FieldWidthProps,
  FieldShell,
  controlClass,
  useMergedRef,
} from './form.tsx';

export interface DateFieldProps
  extends
    FieldCommon,
    FieldHelpProps,
    FieldWidthProps,
    UseDateInputOptions,
    Omit<
      InputHTMLAttributes<HTMLInputElement>,
      | 'value'
      | 'defaultValue'
      | 'onChange'
      | 'onBlur'
      | 'onKeyDown'
      | 'required'
      | 'placeholder'
      | 'width'
      | 'type'
      | 'inputMode'
      | 'min'
      | 'max'
      | 'step'
      | 'maxLength'
    > {
  inputRef?: Ref<HTMLInputElement>;
  /** 칸 밖에 있는 설명의 id (`TextField`와 같다) */
  describedBy?: string | undefined;
}

/**
 * 날짜 입력 칸: 공개 화면과 회원 화면의 희망일, 참가일, 생년월일. `value`와 `onChange`는 `YYYY-MM-DD` 글이고 비었으면 빈 글이다.
 *
 * - 일부만 입력한 칸은 빈 글이 아니라 `INCOMPLETE_DATE`를 넘기고 스스로 오류를 보인다(`useDateInput`). 화면은 저장할 때
 *   `dateErrorText(value, { min, max }, locale)`로 검사해 막는다. 형식과 범위를 함께 본다.
 * - `min`·`max`는 달력에서 고를 수 있는 날짜만 정한다. 직접 입력한 범위 밖의 날짜는 화면이 검사해 `error`로 알린다.
 *   범위가 있으면 도움말에도 적는다(`help={dateRangeText({ min, max }, locale)}`).
 * - 시각은 받지 않는다. 생년월일처럼 브라우저가 채워 줄 수 있는 값이면 `autoComplete="bday"`를 준다.
 */
export function DateField({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  optional,
  width,
  value,
  onChange,
  min,
  max,
  id,
  className = '',
  autoComplete = 'off',
  inputRef,
  describedBy,
  ...rest
}: DateFieldProps) {
  const date = useDateInput({ value, onChange, min, max });
  // 화면이 정한 오류가 먼저다. 저장을 누르기 전에도 다 입력하지 않은 칸은 바로 알린다
  const shownError = error ?? date.invalid ?? undefined;
  const field = useField({ id, error: shownError, hasHelp: help !== undefined, required });
  const ref = useMergedRef<HTMLInputElement>(inputRef, date.ref);
  return (
    <FieldShell
      label={label}
      help={help}
      moreHelp={moreHelp}
      basis={basis}
      error={shownError}
      required={required ?? false}
      optional={optional ?? false}
      field={field}
      width={width}
    >
      <input
        {...rest}
        {...field.controlProps}
        {...date.inputProps}
        aria-describedby={
          [field.controlProps['aria-describedby'], describedBy]
            .filter((each) => each !== undefined && each !== '')
            .join(' ') || undefined
        }
        ref={ref}
        autoComplete={autoComplete}
        className={`${controlClass} max-w-48 ${className}`.trim()}
      />
    </FieldShell>
  );
}
