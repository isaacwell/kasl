import { useId } from 'react';

export interface MeterProps {
  /** 보이는 이름 (예: "저장 공간") */
  label: string;
  value: number;
  /** 기본 0 */
  min?: number;
  /** 기본 100 */
  max?: number;
  /** 이 값 아래는 "낮음" 구간 */
  low?: number;
  /** 이 값 위는 "높음" 구간 */
  high?: number;
  /** 좋은 값이 있는 쪽 */
  optimum?: number;
  /** 값을 보이고 읽을 글 (예: "10GB 중 7.5GB"). 없으면 백분율 */
  valueText?: (value: number) => string;
  className?: string;
}

/*
 * 모양 (토큰만 쓴다, `kasl-meter`, `controls.css`). 기본 `<meter>`의 막대는 브라우저마다 속 구조가 달라 다시 칠해지지 않으므로
 * (Firefox는 광택 그라데이션이 남고 Chromium은 안쪽 막대를 따로 그린다) 막대를 일반 요소로 직접 그린다:
 * - 슬라이더 막대와 같다: 틀은 4px `line-strong`(바탕과 3:1, 1.4.11), 채운 부분은 6px `primary`, 둥근 끝.
 * - 구간(낮음·높음)을 색으로만 나누지 않는다: 값은 언제나 글자로 보인다 (KWCAG 5.4.1). 그래서 채운 색은 하나다.
 * - Windows 대비 테마에서는 틀 CanvasText, 채운 부분 Highlight다.
 */
const TRACK = 'kasl-meter relative h-1.5 w-full';
const FILL = 'kasl-meter-fill absolute inset-y-0 start-0 rounded-full';

/**
 * 게이지 (APG Meter). 범위 안의 값(저장 공간, 신청 마감률)을 보인다. 진행 중인 작업의 진행률은 `<progress>`다.
 *
 * - 의미는 기본 요소 `<meter>`가 준다(국내 화면 낭독기의 지원이 `role="meter"`보다 넓다). 화면에서만 숨기고(`sr-only`),
 *   보이는 막대는 직접 그려 화면 낭독기에는 숨긴다.
 * - 이름은 `<label>`이 준다. 값은 막대 위에 글자로 보이고, 같은 글을 `aria-valuetext`로 읽는다.
 * - 바꿀 수 있는 값이 아니라 초점을 받지 않는다.
 *
 * 사람 확인(국내 화면 낭독기): 가상 커서로 "저장 공간 미터 75%"처럼 이름·값이 읽히는지(값 글이 두 번 읽히지 않는지).
 */
export function Meter({
  label,
  value,
  min = 0,
  max = 100,
  low,
  high,
  optimum,
  valueText,
  className = '',
}: MeterProps) {
  const id = useId();
  const ratio = max > min ? Math.min(1, Math.max(0, (value - min) / (max - min))) : 0;
  const percent = Math.round(ratio * 100);
  const text = valueText?.(value) ?? `${String(percent)}%`;
  return (
    <div className={`flex flex-col gap-1.5 ${className}`.trim()}>
      <div className="flex flex-wrap items-baseline justify-between gap-x-3">
        <label htmlFor={id} className="text-text font-medium">
          {label}
        </label>
        {/* 보이는 값. 숨긴 meter가 같은 글을 읽으므로 화면 낭독기에는 숨긴다 */}
        <span aria-hidden="true" className="text-text font-medium tabular-nums">
          {text}
        </span>
      </div>
      <meter
        id={id}
        value={value}
        min={min}
        max={max}
        low={low}
        high={high}
        optimum={optimum}
        aria-valuetext={text}
        className="sr-only"
      >
        {text}
      </meter>
      {/* 보이는 막대. 값은 위의 meter가 읽는다 */}
      <div aria-hidden="true" className={TRACK}>
        <div className={FILL} style={{ width: `${String(ratio * 100)}%` }} />
      </div>
    </div>
  );
}
