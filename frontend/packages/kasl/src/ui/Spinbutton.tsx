import { useField } from '../headless/form.ts';
import {
  type SpinbuttonProps as HeadlessSpinbuttonProps,
  Spinbutton as HeadlessSpinbutton,
} from '../headless/Spinbutton.tsx';
import { type FieldCommon, type FieldHelpProps, FieldShell } from './form.tsx';
import { MinusIcon, PlusIcon } from './icons.tsx';

export interface SpinbuttonProps
  extends
    FieldCommon,
    FieldHelpProps,
    Omit<
      HeadlessSpinbuttonProps,
      | 'label'
      | 'classNames'
      | 'aria-label'
      | 'aria-labelledby'
      | 'aria-describedby'
      | 'aria-invalid'
      | 'required'
      | 'decreaseContent'
      | 'increaseContent'
    > {
  className?: string;
}

/*
 * 모양 (토큰만 쓴다): [− 값 +]가 한 덩어리다. 감싼 상자가 다른 입력란과 같은 채움 + 아래 선이고(`kasl-spin`),
 * −·+ 칸은 양 끝의 40×40px(2.5.8), 칸 사이에 높이 60%의 옅은 구분선. 초점·오류는 상자 전체의 네 변 선과 바탕으로 보인다.
 * 최솟값·최댓값에서는 그 칸의 아이콘이 옅어진다(누를 수 없다). 숫자는 가운데에 둔다.
 */
const ROOT = 'kasl-spin';
const INPUT = 'kasl-spin-input text-base';
const BUTTON = 'kasl-spin-button';

/**
 * 스핀 버튼 (APG Spinbutton). 동작은 headless `Spinbutton`, 레이블·도움말·오류 연결은 `FieldShell`, 모양은 토큰이다.
 * 인원, 수량처럼 범위가 정해진 작은 정수를 받을 때 쓴다. 전화번호·우편번호처럼 셈하지 않는 숫자는 `TextField`다.
 */
export function Spinbutton({
  label,
  help,
  moreHelp,
  basis,
  error,
  required,
  id,
  className = '',
  ...rest
}: SpinbuttonProps) {
  const field = useField({ id, error, hasHelp: help !== undefined, required });
  return (
    <FieldShell
      label={label}
      help={help}
      moreHelp={moreHelp}
      basis={basis}
      error={error}
      required={required ?? false}
      field={field}
    >
      <HeadlessSpinbutton
        {...rest}
        label={label}
        id={field.controlProps.id}
        aria-describedby={field.controlProps['aria-describedby']}
        aria-invalid={field.controlProps['aria-invalid']}
        required={field.controlProps.required}
        decreaseContent={<MinusIcon />}
        increaseContent={<PlusIcon />}
        classNames={{ root: `${ROOT} ${className}`.trim(), input: INPUT, button: BUTTON }}
      />
    </FieldShell>
  );
}
