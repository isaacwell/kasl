import { useField } from '../headless/form.ts';
import {
  type MultiThumbSliderProps as HeadlessMultiThumbSliderProps,
  type ThumbValues,
  MultiThumbSlider as HeadlessMultiThumbSlider,
} from '../headless/MultiThumbSlider.tsx';
import { useControllableState } from '../headless/state.ts';
import { type FieldCommon, FieldError, helpClass, labelClass } from './form.tsx';

export interface MultiThumbSliderProps
  extends
    Omit<FieldCommon, 'required'>,
    Omit<HeadlessMultiThumbSliderProps, 'labelledBy' | 'classNames' | 'aria-describedby'> {
  className?: string;
}

/*
 * 모양 (토큰만 쓴다):
 * - 막대는 높이 40px의 누르는 자리 안에 4px `line-strong` 선으로 그리고(1.4.11), 고른 구간은 6px `primary`로 채운다.
 * - 손잡이는 24×24px의 누를 자리(2.5.8) 안에 그린 세로 알약(14×28px, `primary` + `surface` 2px 테두리, `kasl-thumb`)이다.
 *   초점 선은 알약 모양을 따르고, Windows 대비 테마에서는 손잡이 상자의 초점 선이다.
 * - 손잡이가 막대 끝에서 반쯤 밖으로 나가므로 막대 양옆에 손잡이 반만큼 여백을 둔다(좁은 화면의 가로 스크롤 방지, 1.4.10).
 * - 지금 범위는 막대 위에 글자로 보인다(손잡이 위치만으로 값을 알게 하지 않는다).
 */
const CLASSES = {
  rail: 'before:bg-line-strong relative mx-3 h-10 cursor-pointer touch-none before:absolute before:inset-x-0 before:top-1/2 before:h-1 before:-translate-y-1/2 before:rounded-full data-disabled:cursor-not-allowed',
  range: 'bg-primary absolute top-1/2 h-1.5 -translate-y-1/2 rounded-full',
  thumb:
    'kasl-thumb absolute top-1/2 box-border size-6 -translate-x-1/2 -translate-y-1/2 cursor-grab aria-disabled:cursor-not-allowed',
};

/**
 * 범위 슬라이더 (APG Slider (Multi-Thumb)). 동작은 headless `MultiThumbSlider`, 모양은 토큰이다.
 * 가격·날짜처럼 범위(최저~최고)를 고를 때 쓴다. 묶음의 이름은 `label`, 손잡이의 이름은 `thumbLabels`다.
 *
 * 사람 확인(국내 화면 낭독기): 손잡이마다 "최저 가격 슬라이더 3만 원"처럼 이름·값이 읽히는지, 묶음 이름("가격 범위")이
 * 함께 읽히는지, 한 손잡이를 옮긴 뒤 다른 손잡이의 범위가 바뀐 것이 읽히는지.
 */
export function MultiThumbSlider({
  label,
  help,
  error,
  value,
  defaultValue,
  onChange,
  min,
  max,
  valueText,
  className = '',
  ...rest
}: MultiThumbSliderProps) {
  const field = useField({ error, hasHelp: help !== undefined });
  const labelId = `${field.controlProps.id}-label`;
  const [values, setValues] = useControllableState<ThumbValues>(
    value,
    defaultValue ?? [min, max],
    onChange,
  );
  const text = (number: number) => valueText?.(number) ?? String(number);
  return (
    <div className={`flex flex-col gap-1.5 ${className}`.trim()}>
      <div className="flex flex-wrap items-baseline justify-between gap-x-3">
        <div id={labelId} className={labelClass}>
          {label}
        </div>
        {/* 보이는 범위. 손잡이마다 값을 읽으므로 화면 낭독기에는 숨긴다 */}
        <span aria-hidden="true" className="text-text font-medium tabular-nums">
          {`${text(values[0])} ~ ${text(values[1])}`}
        </span>
      </div>
      <HeadlessMultiThumbSlider
        {...rest}
        min={min}
        max={max}
        value={values}
        onChange={setValues}
        {...(valueText === undefined ? {} : { valueText })}
        labelledBy={labelId}
        aria-describedby={field.controlProps['aria-describedby']}
        classNames={CLASSES}
      />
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
