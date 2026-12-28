import { type ReactNode, useId } from 'react';
import {
  type ListOption,
  type ListboxSelectionProps,
  Listbox as HeadlessListbox,
} from '../headless/Listbox.tsx';
import { helpClass, labelClass } from './form.tsx';
import { CheckIcon } from './icons.tsx';
import { LISTBOX_INDICATOR_CLASS, STANDING_OPTION_CLASS } from './options.ts';

export type ListboxProps = ListboxSelectionProps & {
  options: readonly ListOption[];
  /** 보이는 제목. 목록 상자의 이름이 된다 */
  label: string;
  /** 목록 아래의 도움말 (다중 선택의 키 안내 등) */
  help?: ReactNode;
  id?: string;
  /** 바깥 상자에 더할 클래스 (여백, 폭) */
  className?: string;
};

/*
 * 모양 (토큰만 쓴다). 선택지 모양은 떠 있는 목록(콤보 상자, 선택 칸)과 같다(`options.ts`).
 * 목록 상자의 테두리는 바탕과 3:1인 `line-input`이다 (1.4.11).
 */
const ROOT =
  'rounded-card border-line-input bg-surface m-0 flex max-h-72 list-none flex-col gap-0.5 overflow-auto border p-1';

/**
 * 목록 상자 (APG Listbox). 동작은 headless `Listbox`, 모양은 토큰이다(관리자·공개 화면 공용).
 * 펼쳐 둔 목록에서 하나나 여러 개를 고를 때 쓴다. 접어 두는 선택 칸은 `SelectField`, 글자를 쳐서 고르는 칸은 `Combobox`다.
 */
export function Listbox({ label, help, id, className = '', ...props }: ListboxProps) {
  const baseId = useId();
  const labelId = `${baseId}-label`;
  const helpId = `${baseId}-help`;
  return (
    <div className={`flex flex-col gap-1.5 ${className}`.trim()}>
      <div id={labelId} className={labelClass}>
        {label}
      </div>
      <HeadlessListbox
        {...props}
        {...(id === undefined ? {} : { id })}
        labelledBy={labelId}
        {...(help === undefined ? {} : { describedBy: helpId })}
        indicator={<CheckIcon />}
        classNames={{
          root: ROOT,
          option: STANDING_OPTION_CLASS,
          indicator: LISTBOX_INDICATOR_CLASS,
        }}
      />
      {help !== undefined && (
        <p id={helpId} className={helpClass}>
          {help}
        </p>
      )}
    </div>
  );
}
