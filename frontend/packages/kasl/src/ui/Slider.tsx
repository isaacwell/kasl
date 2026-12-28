import type { CSSProperties, InputHTMLAttributes, Ref } from 'react';
import { useField } from '../headless/form.ts';
import { useControllableState } from '../headless/state.ts';
import { type FieldCommon, type FieldHelpProps, FieldShell } from './form.tsx';

export interface SliderProps
  extends
    Omit<FieldCommon, 'required'>,
    FieldHelpProps,
    Omit<
      InputHTMLAttributes<HTMLInputElement>,
      'value' | 'defaultValue' | 'onChange' | 'type' | 'min' | 'max' | 'step' | 'required'
    > {
  /** 값. 주면 밖에서 상태를 쥔다 */
  value?: number;
  defaultValue?: number;
  onChange?: (value: number) => void;
  min: number;
  max: number;
  step?: number;
  /** 값을 보이고 읽을 글 (예: 70 → "70%"). 주면 `aria-valuetext`도 된다. 없으면 숫자 그대로 */
  valueText?: (value: number) => string;
  inputRef?: Ref<HTMLInputElement>;
}

/*
 * 모양 (토큰만 쓴다). 브라우저의 막대를 지우고 다시 그린다(`kasl-range`, `controls.css`):
 * - 막대는 4px `line-strong`(바탕과 3:1, 1.4.11), 고른 구간은 6px 대표 색이라 색 없이도 굵기로 구별한다.
 * - 손잡이는 세로로 선 알약(14×28px, 대표 색 + 바탕색 2px 테두리). 누를 자리는 입력 전체(높이 40px, 2.5.8)다.
 * - 초점 표시는 손잡이를 따른 2px 초점 선이다(바탕색 테두리가 틈). Windows 대비 테마에서는 입력 전체의 초점 선이다.
 */
const RANGE = 'kasl-range w-full';

/**
 * 슬라이더 (APG Slider). 기본 요소 `<input type="range">`라 키보드(화살표, PageUp·PageDown, Home·End)와 역할·값은 브라우저가 준다.
 * 음량, 글자 크기처럼 정확한 값보다 정도를 고를 때 쓴다. 정확한 숫자를 받아야 하면 `Spinbutton`이다.
 *
 * - 지금 값을 레이블 옆에 글자로 보인다(손잡이 위치만으로 값을 알게 하지 않는다). 단위가 있으면 `valueText`로 읽는 글도 같게 한다.
 * - 끌지 않고 막대를 눌러도 값이 바뀌고, 키보드로도 바꾼다 (WCAG 2.5.7의 끌기 대안).
 *
 * 사람 확인(국내 화면 낭독기): "음량 슬라이더 70%"처럼 이름·역할·값 글이 읽히는지, 화살표로 바꾼 값이 읽히는지.
 */
export function Slider({
  label,
  help,
  moreHelp,
  basis,
  error,
  value,
  defaultValue,
  onChange,
  min,
  max,
  step = 1,
  valueText,
  inputRef,
  id,
  className = '',
  ...rest
}: SliderProps) {
  const field = useField({ id, error, hasHelp: help !== undefined });
  const [current, setCurrent] = useControllableState(value, defaultValue ?? min, onChange);
  const text = valueText?.(current) ?? String(current);
  const percent = max > min ? ((current - min) / (max - min)) * 100 : 0;
  return (
    <FieldShell
      label={label}
      help={help}
      moreHelp={moreHelp}
      basis={basis}
      error={error}
      field={field}
    >
      <div className="flex items-center gap-3">
        <input
          {...rest}
          {...field.controlProps}
          ref={inputRef}
          type="range"
          min={min}
          max={max}
          step={step}
          value={current}
          aria-valuetext={valueText === undefined ? undefined : text}
          className={`${RANGE} ${className}`.trim()}
          // 고른 구간의 끝(Chromium의 막대는 진행 부분을 따로 그리지 않는다)
          style={{ '--kasl-range-pct': `${String(percent)}%` } as CSSProperties}
          onChange={(event) => {
            setCurrent(Number(event.target.value));
          }}
        />
        {/* 보이는 값. 칸이 값을 스스로 읽으므로 화면 낭독기에는 두 번 읽히지 않게 숨긴다 */}
        <output
          htmlFor={field.controlProps.id}
          aria-hidden="true"
          className="text-text min-w-12 shrink-0 text-end font-medium tabular-nums"
        >
          {text}
        </output>
      </div>
    </FieldShell>
  );
}
