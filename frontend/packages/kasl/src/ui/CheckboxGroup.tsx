import { type Ref, useEffect, useId, useRef } from 'react';
import { useField } from '../headless/form.ts';
import { useControllableState } from '../headless/state.ts';
import {
  type FieldCommon,
  FieldError,
  FieldMark,
  checkClass,
  helpClass,
  labelClass,
} from './form.tsx';

export interface CheckboxOption {
  value: string;
  label: string;
  disabled?: boolean;
}

export interface CheckboxGroupProps extends FieldCommon {
  /** 모두 고르는 부모 체크박스의 레이블 (예: "모든 양념") */
  allLabel: string;
  options: readonly CheckboxOption[];
  /** 고른 값들. 주면 밖에서 상태를 쥔다 */
  value?: readonly string[];
  defaultValue?: readonly string[];
  onChange?: (value: readonly string[]) => void;
  /** 부모 체크박스에 준다. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef?: Ref<HTMLInputElement>;
  className?: string;
}

/** 부모 체크박스의 상태: 모두, 일부(mixed), 하나도 없음 */
type ParentState = 'all' | 'some' | 'none';

/**
 * 일부 선택 체크박스 묶음 (APG Checkbox, Mixed-State). 기본 요소로 만든다: 부모와 자식이 모두 `<input type="checkbox">`이고,
 * 자식이 일부만 골라졌을 때 부모의 `indeterminate` 속성을 켠다(화면 낭독기가 "일부 선택"·"mixed"로 읽는다).
 *
 * - 부모를 누르면(Space) 일부 → 모두 → 없음 → (전에 고른) 일부 순서로 돈다. 전에 고른 일부가 없으면 모두 ↔ 없음이다 (APG).
 * - 부모는 `aria-controls`로 자식들을 가리킨다. 자식은 부모 아래에 들여 쓴다.
 * - 일부 선택은 색이 아니라 체크박스 안의 가로줄(브라우저가 그린다)로 보인다 (KWCAG 5.4.1).
 * - 묶음의 이름·필수·오류는 `group` 역할로 묶어 함께 읽힌다(레이블·오류 연결은 `useField`).
 *
 * 사람 확인(국내 화면 낭독기): 부모가 "일부 선택됨"(혼합)으로 읽히는지, 자식을 바꾼 뒤 부모로 돌아오면 바뀐 상태가 읽히는지.
 */
export function CheckboxGroup({
  label,
  allLabel,
  help,
  error,
  required,
  optional,
  options,
  value,
  defaultValue = [],
  onChange,
  inputRef,
  className = '',
}: CheckboxGroupProps) {
  const [selected, setSelected] = useControllableState(value, defaultValue, onChange);
  const field = useField({ error, hasHelp: help !== undefined, required });
  const baseId = useId();
  const legendId = `${baseId}-legend`;
  // 부모를 눌러 모두·없음으로 바꾸기 전의 일부 선택. 부모를 다시 누르면 돌아온다 (APG)
  const remembered = useRef<readonly string[]>([]);

  const usable = options.filter((option) => option.disabled !== true).map((option) => option.value);
  const fixed = selected.filter((item) => !usable.includes(item));
  const chosen = usable.filter((item) => selected.includes(item));
  const state: ParentState =
    chosen.length === 0 ? 'none' : chosen.length === usable.length ? 'all' : 'some';

  const parentId = `${baseId}-all`;
  // `indeterminate`는 HTML 속성이 아니라 DOM 속성이라 그린 뒤에 켠다
  useEffect(() => {
    const parent = document.getElementById(parentId);
    if (parent instanceof HTMLInputElement) parent.indeterminate = state === 'some';
  });

  const onParent = () => {
    if (state === 'some') {
      remembered.current = chosen;
      setSelected([...fixed, ...usable]);
    } else if (state === 'all') {
      setSelected(fixed);
    } else {
      const restore = remembered.current.length > 0 ? remembered.current : usable;
      setSelected([...fixed, ...restore]);
    }
  };

  const onChild = (item: string, checked: boolean) => {
    // 자식을 직접 바꾸면 기억해 둔 일부 선택은 버린다
    remembered.current = [];
    setSelected(checked ? [...selected, item] : selected.filter((other) => other !== item));
  };

  const childId = (index: number) => `${baseId}-${String(index)}`;

  return (
    <div
      role="group"
      aria-labelledby={legendId}
      aria-describedby={field.controlProps['aria-describedby']}
      className={`flex flex-col gap-1.5 ${className}`.trim()}
    >
      <div id={legendId} className={labelClass}>
        {label}
        <FieldMark required={required} optional={optional} />
      </div>
      <div className="flex min-h-6 items-start gap-2">
        <input
          ref={inputRef}
          type="checkbox"
          id={parentId}
          checked={state === 'all'}
          aria-controls={options.map((_, index) => childId(index)).join(' ')}
          aria-invalid={field.controlProps['aria-invalid']}
          aria-describedby={field.controlProps['aria-invalid'] && field.errorProps.id}
          disabled={usable.length === 0}
          className={checkClass}
          onChange={onParent}
        />
        <label htmlFor={parentId} className="text-text font-medium">
          {allLabel}
        </label>
      </div>
      <ul className="m-0 ml-8 flex list-none flex-col gap-1.5 p-0">
        {options.map((option, index) => (
          <li key={option.value} className="flex min-h-6 items-start gap-2">
            <input
              type="checkbox"
              id={childId(index)}
              checked={selected.includes(option.value)}
              disabled={option.disabled}
              aria-invalid={field.controlProps['aria-invalid']}
              aria-describedby={field.controlProps['aria-invalid'] && field.errorProps.id}
              className={checkClass}
              onChange={(event) => {
                onChild(option.value, event.target.checked);
              }}
            />
            <label htmlFor={childId(index)} className="text-text">
              {option.label}
            </label>
          </li>
        ))}
      </ul>
      {help !== undefined && (
        <p {...field.helpProps} className={helpClass}>
          {help}
        </p>
      )}
      {error !== undefined && error !== '' && (
        <FieldError id={field.errorProps.id}>{error}</FieldError>
      )}
    </div>
  );
}
