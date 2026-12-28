import { type KeyboardEvent, type PointerEvent, useId, useRef } from 'react';
import { valueStepOf } from './a11y/keys.ts';
import { useControllableState } from './state.ts';

export type ThumbValues = readonly [number, number];

export interface MultiThumbSliderClassNames {
  root?: string;
  /** 막대 (누르면 가까운 손잡이가 그 자리로 온다) */
  rail?: string;
  /** 두 손잡이 사이의 고른 구간 */
  range?: string;
  thumb?: string;
}

export interface MultiThumbSliderProps {
  /** 낮은 값과 높은 값. 주면 밖에서 상태를 쥔다 */
  value?: ThumbValues;
  defaultValue?: ThumbValues;
  onChange?: (value: ThumbValues) => void;
  min: number;
  max: number;
  /** 화살표 한 번의 크기. 기본 1 */
  step?: number;
  /** PageUp·PageDown 한 번의 크기. 기본 `step`의 10배 */
  pageStep?: number;
  /** 두 손잡이의 이름 (예: ["최저 가격", "최고 가격"]). 손잡이마다 이름이 있어야 어느 쪽인지 안다 */
  thumbLabels: readonly [string, string];
  /** 묶음의 이름이 있는 요소의 id (보이는 제목·레이블) */
  labelledBy: string;
  'aria-describedby'?: string | undefined;
  /** 값을 읽을 글 (예: 30000 → "3만 원"). `aria-valuetext`가 된다 */
  valueText?: (value: number) => string;
  disabled?: boolean;
  classNames?: MultiThumbSliderClassNames;
}

/**
 * 범위 슬라이더 (APG Slider (Multi-Thumb)). 기본 요소로는 손잡이 둘을 한 막대에 둘 수 없어 직접 만든다.
 *
 * - 손잡이마다 `role="slider"`이고 Tab으로 차례로 닿는다. 각자 이름(`thumbLabels`)과 `aria-valuenow`를 갖는다.
 * - 두 손잡이는 서로를 넘지 않는다: 낮은 손잡이의 `aria-valuemax`는 높은 손잡이의 값, 높은 손잡이의 `aria-valuemin`은
 *   낮은 손잡이의 값이다(APG). 그래서 범위가 바뀌면 화면 낭독기도 바뀐 범위를 읽는다.
 * - 키보드: 오른쪽·위 화살표는 한 칸 올리고, 왼쪽·아래는 내린다. PageUp·PageDown은 큰 칸, Home·End는 그 손잡이가 갈 수 있는 끝(`valueStepOf`).
 * - 포인터: 손잡이를 끌거나, 막대를 누르면 가까운 손잡이가 그 자리로 온다. 끌지 않고 키보드와 누르기로도 바꾼다 (WCAG 2.5.7).
 */
export function MultiThumbSlider({
  value,
  defaultValue,
  onChange,
  min,
  max,
  step = 1,
  pageStep,
  thumbLabels,
  labelledBy,
  valueText,
  disabled = false,
  classNames = {},
  ...aria
}: MultiThumbSliderProps) {
  const [values, setValues] = useControllableState(value, defaultValue ?? [min, max], onChange);
  const railRef = useRef<HTMLDivElement>(null);
  const dragging = useRef<0 | 1 | null>(null);
  const baseId = useId();
  const [low, high] = values;

  const decimals = (String(step).split('.')[1] ?? '').length;
  const snap = (raw: number) =>
    Number((Math.round((raw - min) / step) * step + min).toFixed(decimals));

  const setThumb = (thumb: 0 | 1, next: number) => {
    const bounded =
      thumb === 0 ? Math.min(Math.max(next, min), high) : Math.max(Math.min(next, max), low);
    if (bounded === values[thumb]) return;
    setValues(thumb === 0 ? [bounded, high] : [low, bounded]);
  };

  const valueAt = (clientX: number) => {
    const rect = railRef.current?.getBoundingClientRect();
    if (rect === undefined || rect.width === 0) return null;
    const ratio = Math.min(Math.max((clientX - rect.left) / rect.width, 0), 1);
    return snap(min + ratio * (max - min));
  };

  const onKeyDown = (thumb: 0 | 1) => (event: KeyboardEvent<HTMLDivElement>) => {
    if (event.nativeEvent.isComposing || disabled) return;
    const next = valueStepOf(event.key, values[thumb], {
      min: thumb === 0 ? min : low,
      max: thumb === 0 ? high : max,
      step,
      ...(pageStep === undefined ? {} : { pageStep }),
    });
    if (next === null) return;
    event.preventDefault();
    setThumb(thumb, next);
  };

  const onThumbPointerDown = (thumb: 0 | 1) => (event: PointerEvent<HTMLDivElement>) => {
    if (disabled) return;
    event.stopPropagation();
    event.preventDefault();
    event.currentTarget.focus();
    event.currentTarget.setPointerCapture(event.pointerId);
    dragging.current = thumb;
  };

  const onThumbPointerMove = (event: PointerEvent<HTMLDivElement>) => {
    const thumb = dragging.current;
    if (thumb === null) return;
    const next = valueAt(event.clientX);
    if (next !== null) setThumb(thumb, next);
  };

  const onThumbPointerUp = () => {
    dragging.current = null;
  };

  const onRailPointerDown = (event: PointerEvent<HTMLDivElement>) => {
    if (disabled) return;
    const next = valueAt(event.clientX);
    if (next === null) return;
    // 누른 자리(초점을 받지 않는 막대)로 초점이 옮겨 가지 않게 한다. 초점은 옮긴 손잡이로 준다
    event.preventDefault();
    // 가까운 손잡이를 옮긴다. 두 손잡이가 겹쳐 있으면 누른 쪽 방향의 손잡이다
    const thumb: 0 | 1 =
      Math.abs(next - low) < Math.abs(next - high) || (low === high && next < low) ? 0 : 1;
    setThumb(thumb, next);
    document.getElementById(`${baseId}-${String(thumb)}`)?.focus();
  };

  const percent = (number: number) => (max === min ? 0 : ((number - min) / (max - min)) * 100);

  return (
    <div role="group" aria-labelledby={labelledBy} className={classNames.root}>
      <div
        ref={railRef}
        className={classNames.rail}
        data-disabled={disabled ? '' : undefined}
        onPointerDown={onRailPointerDown}
      >
        <div
          className={classNames.range}
          style={{ left: `${String(percent(low))}%`, right: `${String(100 - percent(high))}%` }}
        />
        {([0, 1] as const).map((thumb) => {
          const current = values[thumb];
          return (
            <div
              key={thumb}
              id={`${baseId}-${String(thumb)}`}
              role="slider"
              tabIndex={disabled ? -1 : 0}
              aria-label={thumbLabels[thumb]}
              aria-describedby={aria['aria-describedby']}
              aria-orientation="horizontal"
              aria-valuenow={current}
              aria-valuemin={thumb === 0 ? min : low}
              aria-valuemax={thumb === 0 ? high : max}
              aria-valuetext={valueText?.(current)}
              aria-disabled={disabled ? true : undefined}
              className={classNames.thumb}
              style={{ left: `${String(percent(current))}%` }}
              onKeyDown={onKeyDown(thumb)}
              onPointerDown={onThumbPointerDown(thumb)}
              onPointerMove={onThumbPointerMove}
              onPointerUp={onThumbPointerUp}
              onPointerCancel={onThumbPointerUp}
            />
          );
        })}
      </div>
    </div>
  );
}
