import { type KeyboardEvent, type ReactNode, type Ref, useId, useState } from 'react';
import { useKaslT } from '../i18n/react.tsx';
import { valueStepOf } from './a11y/keys.ts';
import { useControllableState } from './state.ts';

export interface SpinbuttonClassNames {
  root?: string;
  input?: string;
  /** 늘리기·줄이기 버튼 */
  button?: string;
}

export interface SpinbuttonProps {
  /** 값. 주면 밖에서 상태를 쥔다 */
  value?: number;
  defaultValue?: number;
  onChange?: (value: number) => void;
  min: number;
  max: number;
  /** 화살표·버튼 한 번의 크기. 기본 1 */
  step?: number;
  /** PageUp·PageDown 한 번의 크기. 기본 `step`의 10배 */
  pageStep?: number;
  /** 칸의 이름. 늘리기·줄이기 버튼의 이름("수량 늘리기")에 쓴다. 칸 자체의 이름은 `<label htmlFor>`나 `aria-label`로 준다 */
  label: string;
  /** 숫자만으로 뜻이 모자랄 때 읽을 글 (예: 3 → "3명"). `aria-valuetext`가 된다 */
  valueText?: (value: number) => string;
  id?: string;
  'aria-label'?: string;
  'aria-labelledby'?: string;
  'aria-describedby'?: string | undefined;
  'aria-invalid'?: true | undefined;
  required?: boolean | undefined;
  disabled?: boolean;
  inputRef?: Ref<HTMLInputElement>;
  /** 줄이기·늘리기 버튼의 내용 (기본은 "−"·"+" 글자. 장식이라 읽히지 않는다) */
  decreaseContent?: ReactNode;
  increaseContent?: ReactNode;
  classNames?: SpinbuttonClassNames;
}

/** 칸 글을 숫자로 읽는다. 쉼표와 앞뒤 공백은 무시한다. 숫자가 아니면 null */
function parseNumber(text: string): number | null {
  const cleaned = text.replaceAll(',', '').trim();
  if (cleaned === '' || !/^[-+]?(\d+\.?\d*|\.\d+)$/.test(cleaned)) return null;
  return Number(cleaned);
}

/**
 * 스핀 버튼 (APG Spinbutton). 직접 만든다: `<input type="text" role="spinbutton">`이고 `type="number"`는 쓰지 않는다
 * (브라우저마다 휠·글자 입력·화면 낭독기 동작이 달라 값이 뜻하지 않게 바뀐다).
 *
 * - 키보드: 위·아래 화살표는 한 칸, PageUp·PageDown은 큰 칸, Home·End는 최솟값·최댓값(`valueStepOf`). 좌·우 화살표는 글 안의 커서를 옮긴다.
 * - 숫자를 직접 쳐서 넣을 수 있다. Enter나 초점이 떠날 때 범위 안으로 맞춰 정하고, 숫자가 아니면 앞의 값으로 돌린다.
 * - `aria-valuenow`·`aria-valuemin`·`aria-valuemax`가 값과 범위를 알린다. 단위가 있으면 `valueText`로 `aria-valuetext`를 준다.
 * - 늘리기·줄이기 버튼은 포인터용이라 Tab 순서에 넣지 않는다(키보드는 화살표가 같은 일을 한다, APG). 버튼은 이름을 갖는다.
 * - 한글 입력기가 조합 중일 때는 키를 가로채지 않는다.
 *
 * 사람 확인(국내 화면 낭독기): "수량 회전 버튼 1"처럼 이름·역할·값이 읽히는지, 화살표로 바꾼 값이 바로 읽히는지,
 * 직접 친 값이 정해진 뒤 읽히는지.
 */
export function Spinbutton({
  value,
  defaultValue,
  onChange,
  min,
  max,
  step = 1,
  pageStep,
  label,
  valueText,
  id,
  disabled = false,
  required,
  inputRef,
  decreaseContent = '−',
  increaseContent = '+',
  classNames = {},
  ...aria
}: SpinbuttonProps) {
  const t = useKaslT();
  const generated = useId();
  const inputId = id ?? generated;
  const [current, setCurrent] = useControllableState(value, defaultValue ?? min, onChange);
  // 치는 중인 글. 정하기 전까지는 값을 바꾸지 않는다. null이면 값을 그대로 보인다
  const [draft, setDraft] = useState<string | null>(null);
  const decimal = !Number.isInteger(step);
  const options = {
    min,
    max,
    step,
    horizontal: false,
    ...(pageStep === undefined ? {} : { pageStep }),
  };

  const set = (next: number) => {
    const decimals = (String(step).split('.')[1] ?? '').length;
    const clamped = Math.min(Math.max(Number(next.toFixed(decimals)), min), max);
    setDraft(null);
    if (clamped !== current) setCurrent(clamped);
  };

  const commit = () => {
    if (draft === null) return;
    const parsed = parseNumber(draft);
    if (parsed === null) setDraft(null);
    else set(parsed);
  };

  const onKeyDown = (event: KeyboardEvent<HTMLInputElement>) => {
    if (event.nativeEvent.isComposing || disabled) return;
    if (event.key === 'Enter') {
      commit();
      return;
    }
    const base = draft === null ? current : (parseNumber(draft) ?? current);
    const next = valueStepOf(event.key, base, options);
    if (next === null) return;
    event.preventDefault();
    set(next);
  };

  const shown = draft ?? String(current);
  return (
    <div className={classNames.root}>
      <button
        type="button"
        tabIndex={-1}
        aria-label={t('kasl.spinbutton.decrease', { label })}
        aria-controls={inputId}
        disabled={disabled || current <= min}
        className={classNames.button}
        // 누를 때 초점을 칸에 그대로 둔다(끝값에서 버튼이 쓸 수 없게 되어도 초점을 잃지 않게)
        onMouseDown={(event) => {
          event.preventDefault();
        }}
        onClick={() => {
          set(current - step);
        }}
      >
        <span aria-hidden="true">{decreaseContent}</span>
      </button>
      <input
        {...aria}
        ref={inputRef}
        id={inputId}
        type="text"
        role="spinbutton"
        // eslint-disable-next-line no-restricted-syntax -- 스핀 버튼은 버튼과 화살표로 값을 바꾸는 따로 있는 부품이다
        inputMode={decimal || min < 0 ? 'decimal' : 'numeric'}
        autoComplete="off"
        aria-valuenow={current}
        aria-valuemin={min}
        aria-valuemax={max}
        aria-valuetext={valueText?.(current)}
        aria-required={required === true ? true : undefined}
        disabled={disabled}
        value={shown}
        className={classNames.input}
        onChange={(event) => {
          setDraft(event.target.value);
        }}
        onBlur={commit}
        onKeyDown={onKeyDown}
      />
      <button
        type="button"
        tabIndex={-1}
        aria-label={t('kasl.spinbutton.increase', { label })}
        aria-controls={inputId}
        disabled={disabled || current >= max}
        className={classNames.button}
        // 누를 때 초점을 칸에 그대로 둔다(끝값에서 버튼이 쓸 수 없게 되어도 초점을 잃지 않게)
        onMouseDown={(event) => {
          event.preventDefault();
        }}
        onClick={() => {
          set(current + step);
        }}
      >
        <span aria-hidden="true">{increaseContent}</span>
      </button>
    </div>
  );
}
