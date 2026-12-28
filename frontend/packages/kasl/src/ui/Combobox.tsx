import type { ReactNode } from 'react';
import {
  type ComboboxInputProps,
  type ComboboxProps as HeadlessComboboxProps,
  Combobox as HeadlessCombobox,
} from '../headless/Combobox.tsx';
import { useField } from '../headless/form.ts';
import {
  type FieldCommon,
  FieldError,
  FieldMark,
  controlClass,
  helpClass,
  labelClass,
} from './form.tsx';
import { CheckIcon, ChevronDownIcon } from './icons.tsx';
import { LISTBOX_INDICATOR_CLASS, LISTBOX_OPTION_CLASS, POPUP_LISTBOX_CLASS } from './options.ts';

export type ComboboxProps = FieldCommon &
  Omit<
    HeadlessComboboxProps,
    'label' | 'inputProps' | 'buttonContent' | 'indicator' | 'classNames'
  > & {
    /** 입력란에 그대로 넘기는 속성(이름, 자리 표시 글 등). 레이블·필수·오류 연결은 이 부품이 맡는다 */
    inputProps?: Omit<ComboboxInputProps, 'required' | 'aria-invalid' | 'aria-describedby'>;
    /** 바깥 상자에 더할 클래스 (여백, 폭) */
    className?: string;
    /**
     * 입력란 바로 옆에 붙일 것(예: [태그 추가] 버튼). 입력란과 같은 줄·같은 높이에 서고, 도움말·오류가 늘어도
     * 자리가 움직이지 않는다. 초점 순서는 입력란 다음이다
     */
    aside?: ReactNode;
  };

/*
 * 모양 (토큰만 쓴다):
 * - 입력란은 다른 입력 칸과 같은 모양(`controlClass`)이고 폭도 같은 규칙(최대 36rem)이다. 열기 버튼(⌄ 20px)은
 *   입력란 안쪽 끝에 32px로 들어앉아 아래 선·초점 선을 덮지 않는다(Tab은 멈추지 않는다).
 * - 떠 있는 목록은 선택 칸(`SelectField`)의 목록과 같다(`options.ts`): 활성 항목은 시작 쪽 세로 막대,
 *   고른 항목은 체크 표시와 굵은 글자 (KWCAG 5.4.1, 6.1.2).
 * - 목록은 입력란 아래에 입력란 폭 이상으로 놓이고, 화면에 남은 높이까지만 늘어난 뒤 안에서 스크롤한다.
 */
const BUTTON =
  'text-text hover:kasl-overlay-fill rounded-control absolute inset-y-1 end-1 flex w-8 cursor-pointer items-center justify-center';

/**
 * 콤보 상자 (APG Combobox). 동작은 headless `Combobox`, 모양은 토큰이다(관리자·공개 화면 공용).
 * 레이블·도움말·오류는 다른 입력 칸(`TextField` 등)과 같이 연결한다.
 *
 * 고르기만 하는 칸은 `SelectField`(고르기만 하는 콤보 상자)를 쓴다. 고른 값으로 페이지를 옮겨야 하면 [이동] 버튼을 따로 둔다 (KWCAG 7.2.1).
 */
export function Combobox({
  label,
  help,
  error,
  required,
  optional,
  id,
  inputProps = {},
  className = '',
  aside,
  ...props
}: ComboboxProps) {
  const field = useField({ id, error, hasHelp: help !== undefined, required });
  const notes = (
    <>
      {help !== undefined && (
        <p {...field.helpProps} className={helpClass}>
          {help}
        </p>
      )}
      {error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </>
  );
  // 옆에 붙일 것이 있으면 바깥 상자를 두 칸 격자로 두고 레이블·입력란·도움말이 그 칸에 바로 놓인다(contents)
  const withAside = aside !== undefined;
  return (
    <div
      className={`${withAside ? 'field-aside-cols grid gap-x-2 gap-y-1.5' : 'flex max-w-xl flex-col gap-1.5'} ${className}`.trim()}
    >
      <HeadlessCombobox
        {...props}
        id={field.controlProps.id}
        label={
          <>
            {label}
            <FieldMark required={required} optional={optional} />
          </>
        }
        inputProps={{
          ...inputProps,
          required: field.controlProps.required,
          'aria-invalid': field.controlProps['aria-invalid'],
          'aria-describedby': field.controlProps['aria-describedby'],
        }}
        buttonContent={<ChevronDownIcon />}
        indicator={<CheckIcon />}
        classNames={{
          root: withAside ? 'contents' : 'flex flex-col gap-1.5',
          label: withAside ? `${labelClass} col-span-full` : labelClass,
          control: withAside ? 'relative col-start-1' : 'relative',
          input: `${controlClass} pe-11`,
          button: BUTTON,
          listbox: POPUP_LISTBOX_CLASS,
          option: LISTBOX_OPTION_CLASS,
          indicator: LISTBOX_INDICATOR_CLASS,
        }}
      />
      {withAside ? (
        <>
          <div className="col-start-2 flex">{aside}</div>
          <div className="col-start-1 flex flex-col gap-1.5">{notes}</div>
        </>
      ) : (
        notes
      )}
    </div>
  );
}
