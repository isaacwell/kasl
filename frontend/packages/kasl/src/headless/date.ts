import {
  type ChangeEvent,
  type KeyboardEvent,
  type RefCallback,
  useCallback,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { formatDate } from '../i18n/format.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useLocale } from '../i18n/react.tsx';
import { announce } from './a11y/live-region.tsx';

/** 받는 날짜의 범위(양 끝을 포함한다). `YYYY-MM-DD` */
export interface DateRange {
  min?: string | undefined;
  max?: string | undefined;
}

/**
 * 연도·월·일 가운데 일부만 입력했거나 없는 날짜(2월 30일)를 입력한 칸이 넘기는 값. 브라우저는 이런 칸의 값을 빈 글로 주므로,
 * 그대로 넘기면 선택 항목에서 말없이 비워진 채 저장된다. 날짜가 아닌 글을 넘겨 화면의 검사(`dateErrorText`)가 막게 한다
 */
export const INCOMPLETE_DATE = 'incomplete';

/** 브라우저가 연도를 여섯 자리까지 받지 않게 하는 상한 */
const LAST_DATE = '9999-12-31';

/** `YYYY-MM-DD` 모양이고 달력에 있는 날짜인지. 빈 글은 거짓이다 */
export function isDateText(text: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(text)) return false;
  const time = Date.parse(`${text}T00:00:00Z`);
  return !Number.isNaN(time) && new Date(time).toISOString().slice(0, 10) === text;
}

/**
 * 날짜 칸의 값을 보내기 전에 검사한다. 고칠 방법을 담은 오류 문구를, 문제가 없으면 undefined를 돌려준다.
 * 빈 글은 문제로 보지 않는다(필수인지는 화면이 정한다)
 */
export function dateErrorText(value: string, range: DateRange, locale: string): string | undefined {
  if (value === '') return undefined;
  if (!isDateText(value)) return kaslI18n.t(locale, 'kasl.date.invalid');
  const { min, max } = range;
  if ((min === undefined || value >= min) && (max === undefined || value <= max)) return undefined;
  return rangeText('kasl.date.outOfRange', range, locale);
}

/** 받는 날짜의 범위를 알리는 도움말. 범위가 없으면 undefined */
export function dateRangeText(range: DateRange, locale: string): string | undefined {
  return range.min === undefined && range.max === undefined
    ? undefined
    : rangeText('kasl.date.range', range, locale);
}

function rangeText(
  key: 'kasl.date.range' | 'kasl.date.outOfRange',
  { min, max }: DateRange,
  locale: string,
): string {
  const params = {
    min: min === undefined ? '' : formatDate(min, locale),
    max: max === undefined ? '' : formatDate(max, locale),
  };
  if (max === undefined) return kaslI18n.t(locale, `${key}.min`, params);
  if (min === undefined) return kaslI18n.t(locale, `${key}.max`, params);
  return kaslI18n.t(locale, key, params);
}

export interface UseDateInputOptions extends DateRange {
  /** `YYYY-MM-DD`. 비었으면 빈 글. 이 부품이 넘긴 `INCOMPLETE_DATE`도 그대로 다시 준다 */
  value: string;
  /** 날짜, 빈 글, 또는 다 입력하지 않은 칸이면 `INCOMPLETE_DATE`를 받는다 */
  onChange: (value: string) => void;
}

export interface DateInputControl {
  /** 입력 요소에 준다 */
  ref: RefCallback<HTMLInputElement>;
  inputProps: {
    type: 'date';
    value: string;
    min: string | undefined;
    max: string;
    onChange: (event: ChangeEvent<HTMLInputElement>) => void;
    onBlur: () => void;
    onKeyDown: (event: KeyboardEvent<HTMLInputElement>) => void;
  };
  /** 다 입력하지 않은 채 칸을 떠났거나 Enter로 보내려 했을 때 칸의 오류로 보일 글. 화면 낭독기에는 이미 알렸다. 고치면 null */
  invalid: string | null;
}

/**
 * 날짜를 받는 칸의 동작. 브라우저의 날짜 입력(`type="date"`)을 쓴다: 연도·월·일을 숫자와 화살표 키로 입력할 수 있고 화면 낭독기가
 * 부분마다 이름과 값을 읽으며, 휴대전화에서는 익숙한 날짜 선택 창이 열린다. 보이는 순서와 달력은 방문자의 브라우저 언어를 따르고,
 * 값은 늘 `YYYY-MM-DD`이다.
 *
 * 브라우저가 알려 주지 않는 것만 더한다: 일부만 입력한 칸을 빈칸과 구분해 `INCOMPLETE_DATE`로 넘기고 오류로 알린다. 입력하는 도중에는
 * 알리지 않고 칸을 떠나거나 Enter를 누를 때 알린다. 범위를 벗어난 날짜는 고치지 않고 넘기므로 화면이 `dateErrorText`로 검사한다.
 */
export function useDateInput({ value, onChange, min, max }: UseDateInputOptions): DateInputControl {
  const locale = useLocale();
  const element = useRef<HTMLInputElement | null>(null);
  const [reported, setReported] = useState(false);
  const incomplete = value === INCOMPLETE_DATE;
  const invalidText = kaslI18n.t(locale, 'kasl.date.invalid');

  const valueOf = (input: HTMLInputElement) =>
    input.value === '' && input.validity.badInput ? INCOMPLETE_DATE : input.value;

  // 일부만 입력한 칸은 값이 빈 글 그대로라 change 이벤트가 없다. 칸을 떠나거나 보내기 직전에 직접 읽는다
  const settle = () => {
    const input = element.current;
    if (input === null) return;
    const next = valueOf(input);
    if (next !== value) onChange(next);
    if (next === INCOMPLETE_DATE && !reported) {
      announce(invalidText, 'assertive');
      setReported(true);
    }
  };

  // 화면이 값을 비우면(다시 작성하기) 브라우저가 보기에는 값이 빈 글 그대로라 입력하다 만 숫자가 남는다. 한 번 채웠다 비워 지운다
  const wasIncomplete = useRef(incomplete);
  useLayoutEffect(() => {
    const input = element.current;
    if (wasIncomplete.current && value === '' && input?.validity.badInput === true) {
      input.value = '2000-01-01';
      input.value = '';
    }
    wasIncomplete.current = incomplete;
  }, [incomplete, value]);

  const ref = useCallback((node: HTMLInputElement | null) => {
    element.current = node;
  }, []);

  return {
    ref,
    invalid: incomplete && reported ? invalidText : null,
    inputProps: {
      type: 'date',
      value: incomplete ? '' : value,
      min,
      max: max ?? LAST_DATE,
      onChange: (event) => {
        setReported(false);
        onChange(valueOf(event.currentTarget));
      },
      onBlur: settle,
      onKeyDown: (event) => {
        if (event.key === 'Enter') settle();
      },
    },
  };
}
