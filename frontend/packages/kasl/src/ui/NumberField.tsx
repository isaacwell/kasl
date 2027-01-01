import { type InputHTMLAttributes, type Ref, useId } from 'react';
import { useField } from '../headless/form.ts';
import { type UseNumberInputOptions, useNumberInput } from '../headless/number.ts';
import {
  type FieldCommon,
  type FieldHelpProps,
  type FieldWidthProps,
  FieldShell,
  controlClass,
  useMergedRef,
} from './form.tsx';

export interface NumberFieldProps
  extends
    FieldCommon,
    FieldHelpProps,
    FieldWidthProps,
    UseNumberInputOptions,
    Omit<
      InputHTMLAttributes<HTMLInputElement>,
      | 'value'
      | 'defaultValue'
      | 'onChange'
      | 'onBlur'
      | 'onKeyDown'
      | 'onCompositionStart'
      | 'onCompositionEnd'
      | 'required'
      | 'placeholder'
      | 'width'
      | 'type'
      | 'inputMode'
      | 'autoComplete'
      | 'min'
      | 'max'
      | 'step'
      | 'maxLength'
    > {
  /** 칸 오른쪽에 보이고 칸의 설명으로 읽히는 단위(예: "명", "건", "일"). 레이블에 "(일)"처럼 되풀이하지 않는다 */
  unit?: string | undefined;
  inputRef?: Ref<HTMLInputElement>;
  /** 칸 밖에 있는 설명의 id (`TextField`와 같다) */
  describedBy?: string | undefined;
}

/**
 * 수 입력 칸: 사람 수, 건수, 금액, 기간처럼 세거나 셈하는 값을 받는다. 숫자만 들어가고 천 단위 쉼표가 저절로 붙는다(`useNumberInput`).
 * `value`와 `onChange`는 쉼표 없는 숫자 글이다. 범위는 화면이 검사해 `error`로 알린다(값을 말없이 고치지 않는다).
 * 받지 않는 소수점·빼기 기호가 든 글("1.5", "-3")은 이 부품이 오류로 보이고 그 글 그대로 넘긴다. 화면은 저장할 때 정수인지
 * (`/^\d+$/` 등) 검사해 막는다.
 *
 * - 저장할 때의 검사는 `numberErrorText(value, { min, max }, locale)`가 형식과 범위를 함께 본다. 범위의 도움말은 `numberRangeText`다.
 * - 연도는 `grouping={false}`. 전화번호·우편번호·인증 코드처럼 셈하지 않는 숫자는 `TextField`, 날짜는 `DateField`다.
 * - 1~10명처럼 범위가 좁고 버튼으로 하나씩 늘리고 줄이는 것이 편한 수는 `Spinbutton`이다.
 */
export function NumberField({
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
  decimals = 0,
  negative = false,
  grouping,
  maxDigits,
  unit,
  id,
  className = '',
  inputRef,
  describedBy,
  ...rest
}: NumberFieldProps) {
  const number = useNumberInput({
    value,
    onChange,
    decimals,
    negative,
    unit,
    ...(grouping === undefined ? {} : { grouping }),
    ...(maxDigits === undefined ? {} : { maxDigits }),
  });
  // 화면이 정한 오류가 먼저다. 저장을 누르기 전에도 받지 않는 기호가 있으면 바로 알린다
  const shownError = error ?? number.invalid ?? undefined;
  const field = useField({ id, error: shownError, hasHelp: help !== undefined, required });
  const ref = useMergedRef<HTMLInputElement>(inputRef, number.ref);
  const noteId = useId();
  const hasUnit = unit !== undefined && unit !== '';
  const describedByAll =
    [
      hasUnit ? `${noteId}-unit` : undefined,
      number.notice === null ? undefined : `${noteId}-notice`,
      field.controlProps['aria-describedby'],
      describedBy,
    ]
      .filter((each) => each !== undefined && each !== '')
      .join(' ') || undefined;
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
      {/* 칸만 줄어들고 단위는 줄지도 바뀌지도 않아, 좁거나 확대한 화면에서도 단위가 칸 옆에 남는다 */}
      <div className="flex items-center gap-2">
        <input
          {...rest}
          {...field.controlProps}
          {...number.inputProps}
          aria-describedby={describedByAll}
          ref={ref}
          type="text"
          // iOS의 숫자 자판에는 빼기 기호가 없다
          // eslint-disable-next-line no-restricted-syntax -- 수 입력란이 이 부품이다
          inputMode={negative ? 'text' : decimals > 0 ? 'decimal' : 'numeric'}
          autoComplete="off"
          className={`${controlClass} max-w-48 min-w-0 flex-1 tabular-nums ${className}`.trim()}
        />
        {hasUnit && (
          <span id={`${noteId}-unit`} className="shrink-0 whitespace-nowrap">
            {unit}
          </span>
        )}
      </div>
      {number.notice !== null && (
        <p id={`${noteId}-notice`} className="text-text text-help font-medium">
          {number.notice}
        </p>
      )}
    </FieldShell>
  );
}
