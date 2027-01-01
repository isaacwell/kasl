import {
  type ChangeEvent,
  type CompositionEvent,
  type KeyboardEvent,
  type RefCallback,
  useCallback,
  useEffect,
  useRef,
  useState,
} from 'react';
import { formatNumber } from '../i18n/format.ts';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useLocale } from '../i18n/react.tsx';
import { announce } from './a11y/live-region.tsx';

export interface NumberFormatOptions {
  /** 소수 자리 수. 기본 0(정수만) */
  decimals?: number;
  /** 음수를 받는다. 기본 false */
  negative?: boolean;
  /** 천 단위 쉼표를 넣는다. 기본 true. 연도처럼 쉼표가 어색한 수에서만 끈다 */
  grouping?: boolean;
}

/** 전각 숫자·부호를 반각으로 바꾼다. "㎡"의 2, "①"의 1까지 숫자로 바꾸는 NFKC는 쓰지 않는다 */
function toHalfWidth(text: string): string {
  return text
    .replace(/[０-９．，－]/g, (each) => String.fromCharCode(each.charCodeAt(0) - 0xfee0))
    .replaceAll('−', '-');
}

/**
 * 글에서 숫자, 빼기 기호, 소수점만 남긴다. 쉼표는 없다. 앞부분만 넣으면 전체 결과의 앞부분이 나온다(커서 자리 계산이 기댄다).
 * 받지 않는 자리의 기호도 버리지 않는다: 버리면 "1.5"가 15로, "-3"이 3으로, "10-20"이 1020으로 말없이 다른 수가 된다.
 * 그렇게 남은 글이 수인지는 `isNumberText`로 확인한다.
 */
export function cleanNumberText(text: string, options: NumberFormatOptions = {}): string {
  const { decimals = 0 } = options;
  let result = '';
  let fraction: number | null = null;
  for (const each of toHalfWidth(text)) {
    if (/\d/.test(each)) {
      if (fraction !== null) {
        if (decimals > 0 && fraction >= decimals) continue;
        fraction += 1;
      }
      result += each;
    } else if (each === '.' || each === '-') {
      if (each === '.') fraction ??= 0;
      result += each;
    }
  }
  return result;
}

/** `cleanNumberText`가 남긴 글이 이 칸에서 받는 수(또는 "-", "1."처럼 입력하는 중인 수)인지. 비어 있으면 참 */
export function isNumberText(text: string, options: NumberFormatOptions = {}): boolean {
  const { decimals = 0, negative = false } = options;
  const sign = negative ? /^-?/ : /^/;
  return (decimals > 0 ? /^\d*(\.\d*)?$/ : /^\d*$/).test(text.replace(sign, ''));
}

/** 숫자 글에 천 단위 쉼표를 넣는다. 숫자 모양이 아니면 그대로 돌려준다 */
export function formatNumberText(text: string, grouping = true): string {
  const match = /^(-?)(\d*)(\.\d*)?$/.exec(text);
  if (match === null || !grouping) return text;
  const [, sign = '', integer = '', fraction = ''] = match;
  return `${sign}${integer.replace(/\B(?=(\d{3})+$)/g, ',')}${fraction}`;
}

/** 받는 수의 범위(양 끝을 포함한다) */
export interface NumberRange {
  min?: number | undefined;
  max?: number | undefined;
}

/**
 * 수 입력란의 값(쉼표 없는 숫자 글)을 보내기 전에 검사한다. 고칠 방법을 담은 오류 문구를, 문제가 없으면 undefined를 돌려준다.
 * 빈 글은 문제로 보지 않는다(필수인지는 화면이 정한다). 형식(`decimals`, `negative`)은 그 칸에 준 것과 같은 것을 준다
 */
export function numberErrorText(
  value: string,
  range: NumberRange & NumberFormatOptions,
  locale: string,
): string | undefined {
  if (value === '') return undefined;
  if (!isNumberText(value, range) || !/\d/.test(value)) {
    return kaslI18n.t(locale, invalidKey(range));
  }
  const { min, max } = range;
  const number = Number(value);
  if ((min === undefined || number >= min) && (max === undefined || number <= max)) {
    return undefined;
  }
  return numberRangeMessage('kasl.number.outOfRange', range, locale);
}

/** 받는 수의 범위를 알리는 도움말. 범위가 없으면 undefined */
export function numberRangeText(range: NumberRange, locale: string): string | undefined {
  return range.min === undefined && range.max === undefined
    ? undefined
    : numberRangeMessage('kasl.number.range', range, locale);
}

function numberRangeMessage(
  key: 'kasl.number.range' | 'kasl.number.outOfRange',
  { min, max }: NumberRange,
  locale: string,
): string {
  const params = {
    min: min === undefined ? '' : formatNumber(min, locale),
    max: max === undefined ? '' : formatNumber(max, locale),
  };
  if (max === undefined) return kaslI18n.t(locale, `${key}.min`, params);
  if (min === undefined) return kaslI18n.t(locale, `${key}.max`, params);
  return kaslI18n.t(locale, key, params);
}

/** 이 칸이 받지 않는 기호가 든 글의 오류 문구 */
function invalidKey({ decimals = 0, negative = false }: NumberFormatOptions) {
  if (decimals > 0) {
    return negative ? 'kasl.number.invalid.negativeDecimal' : 'kasl.number.invalid.decimal';
  }
  return negative ? 'kasl.number.invalid.negative' : 'kasl.number.invalid';
}

/**
 * 저장할 값: 앞의 0과 끝의 소수점을 없앤다. 숫자가 없으면 빈 글. 받지 않는 기호가 든 글은 그대로 넘긴다: 화면의 검사가 막게 한다
 * (빈 글로 넘기면 선택 항목에서 말없이 비워진 채 저장된다)
 */
function canonicalOf(text: string, format: NumberFormatOptions): string {
  if (!isNumberText(text, format)) return text;
  if (!/\d/.test(text)) return '';
  const sign = text.startsWith('-') ? '-' : '';
  const [integer = '', fraction = ''] = text.replace('-', '').split('.');
  const whole = integer.replace(/^0+(?=\d)/, '') || '0';
  const result = fraction === '' ? whole : `${whole}.${fraction}`;
  return /[1-9]/.test(result) ? sign + result : result;
}

const digitCount = (text: string) => text.replace(/\D/g, '').length;

/** 쉼표를 빼고 센 `count`번째 글자 바로 뒤의 자리 */
function caretAfter(text: string, count: number): number {
  let index = 0;
  for (let left = count; left > 0 && index < text.length; index += 1) {
    if (text[index] !== ',') left -= 1;
  }
  return index;
}

/** 칸의 글과 선택 자리 */
interface Snapshot {
  text: string;
  start: number;
  end: number;
}

interface HistoryEntry extends Snapshot {
  /** 이 상태에서 한 편집의 종류와, 편집한 뒤의 커서. 이어 친 글자는 한 번에 되돌린다 */
  type: string;
  caret: number;
}

const snapshotOf = (input: HTMLInputElement): Snapshot => ({
  text: input.value,
  start: input.selectionStart ?? input.value.length,
  end: input.selectionEnd ?? input.value.length,
});

function writeTo(input: HTMLInputElement, { text, start, end }: Snapshot): void {
  if (input.value !== text) input.value = text;
  // 초점이 없는 칸의 선택을 바꾸면 Safari가 초점을 가져온다
  if (input.ownerDocument.activeElement === input) input.setSelectionRange(start, end);
}

export interface UseNumberInputOptions extends NumberFormatOptions {
  /** 쉼표 없는 숫자 글("1000"). 비었으면 빈 글 */
  value: string;
  /** 쉼표 없는 숫자 글을 받는다 */
  onChange: (value: string) => void;
  /** 숫자의 최대 자리 수. 넘기는 입력은 자르지 않고 통째로 받지 않으며 이유를 알린다. 기본 15(JavaScript가 정확히 다루는 한도) */
  maxDigits?: number;
  /** 단위(예: "명"). "1,000명"을 붙여 넣었을 때 단위가 빠진 것을 알리지 않는다 */
  unit?: string | undefined;
}

export interface NumberInput {
  /** 입력 요소에 준다 */
  ref: RefCallback<HTMLInputElement>;
  inputProps: {
    value: string;
    onChange: (event: ChangeEvent<HTMLInputElement>) => void;
    onBlur: () => void;
    onKeyDown: (event: KeyboardEvent<HTMLInputElement>) => void;
    onCompositionStart: (event: CompositionEvent<HTMLInputElement>) => void;
    onCompositionEnd: (event: CompositionEvent<HTMLInputElement>) => void;
  };
  /** 칸의 글이 받지 않는 기호가 든 "1.5", "-3" 같은 글일 때 칸의 오류로 보일 글. 화면 낭독기에는 이미 알렸다. 고치면 null */
  invalid: string | null;
  /** 받지 않은 글자가 있었을 때 칸 아래에 보일 글. 화면 낭독기에는 이미 알렸다. 다음에 제대로 입력하면 null */
  notice: string | null;
}

/**
 * 수를 받는 글 입력 칸의 동작. `type="number"`는 쓰지 않는다(쉼표를 넣을 수 없고, 휠로 값이 바뀌고, 숫자가 아닌 글을 화면이 알 수 없다).
 *
 * - 문자는 들어가지 않는다. 고른 글 위에 문자를 쳐도 고른 글이 지워지지 않는다. 붙여 넣은 글에서는 문자를 뺀다.
 * - 이 칸이 받지 않는 소수점과 빼기 기호는 지우지 않고 오류(`invalid`)로 알린다: 지우면 "1.5"가 15가 된다. 값도 그대로 넘기므로
 *   화면이 정수인지 검사해 저장을 막는다.
 * - 입력하는 동안 쉼표를 넣고 커서는 숫자를 기준으로 제자리에 둔다. 쉼표를 지우면 그 옆의 숫자가 지워진다.
 * - 한글 입력기가 조합하는 동안에는 칸의 글을 건드리지 않고(건드리면 조합이 깨진다) 조합이 끝날 때 정리한다.
 * - 칸의 글을 코드가 바꾸면 브라우저의 실행 취소 기록이 사라지므로 되돌리기·다시 실행을 직접 한다.
 * - 앞의 0은 입력하는 동안 남겨 두고("1,000"의 1을 2로 바꾸는 중일 수 있다) 초점이 떠날 때 없앤다. 넘기는 값에는 늘 없다.
 */
export function useNumberInput({
  value,
  onChange,
  decimals = 0,
  negative = false,
  grouping = true,
  maxDigits = 15,
  unit,
}: UseNumberInputOptions): NumberInput {
  const locale = useLocale();
  const format = { decimals, negative };
  const element = useRef<HTMLInputElement | null>(null);
  // 입력 중인 글과 그때 넘긴 값. 밖에서 값을 바꾸면(저장한 뒤 비우기 등) 맞지 않게 되어 버려진다
  const [draft, setDraft] = useState<{ text: string; value: string } | null>(null);
  const shown = draft?.value === value ? draft.text : formatNumberText(value, grouping);
  const [notice, setNotice] = useState<string | null>(null);
  const composing = useRef(false);
  const before = useRef<Snapshot | null>(null);
  const restoring = useRef<Snapshot | null>(null);
  const history = useRef<{ undo: HistoryEntry[]; redo: Snapshot[]; value: string }>({
    undo: [],
    redo: [],
    value,
  });

  const invalidText = kaslI18n.t(locale, invalidKey(format));
  const isInvalid = (text: string) => !isNumberText(cleanNumberText(text, format), format);

  const refuse = (reason: 'characters' | 'length') => {
    const text =
      reason === 'length'
        ? kaslI18n.t(locale, 'kasl.number.maxDigits', { max: maxDigits })
        : kaslI18n.t(
            locale,
            negative
              ? decimals > 0
                ? 'kasl.number.only.negativeDecimal'
                : 'kasl.number.only.negative'
              : decimals > 0
                ? 'kasl.number.only.decimal'
                : 'kasl.number.only',
          );
    // 문자를 이어 치는 동안 같은 글을 되풀이해 읽지 않는다
    if (notice !== text) announce(text);
    setNotice(text);
  };

  /** 쉼표·공백·단위 말고 버린 글자가 있는지 */
  const droppedFrom = (text: string) => {
    const rest = toHalfWidth(unit === undefined || unit === '' ? text : text.replace(unit, ''));
    return rest.replace(/[,\s]/g, '').length > cleanNumberText(rest, format).length;
  };

  /** 칸의 글을 `next`로 두고, 값이 달라졌으면 넘긴다 */
  const show = (input: HTMLInputElement, next: Snapshot) => {
    writeTo(input, next);
    // 이어 입력하는 동안 같은 오류를 되풀이해 읽지 않는다
    if (isInvalid(next.text) && !isInvalid(shown)) announce(invalidText, 'assertive');
    const nextValue = canonicalOf(cleanNumberText(next.text, format), format);
    setDraft({ text: next.text, value: nextValue });
    history.current.value = nextValue;
    if (nextValue !== value) onChange(nextValue);
  };

  /** 브라우저가 바꾼 칸의 글을 정리한다 */
  const settle = (input: HTMLInputElement, type: string) => {
    const last = before.current ?? { text: shown, start: shown.length, end: shown.length };
    before.current = null;
    let text = cleanNumberText(input.value, format);
    let caret = cleanNumberText(
      input.value.slice(0, input.selectionStart ?? input.value.length),
      format,
    ).length;
    const dropped = droppedFrom(input.value);
    if (text === '' && dropped) {
      writeTo(input, last);
      setDraft({ text: last.text, value });
      refuse('characters');
      return;
    }
    // 쉼표만 지워졌으면 지우는 쪽의 숫자를 지운다
    if (
      type.startsWith('delete') &&
      last.start === last.end &&
      text === cleanNumberText(last.text, format)
    ) {
      if (type.endsWith('Forward')) text = text.slice(0, caret) + text.slice(caret + 1);
      else if (caret > 0) {
        text = text.slice(0, caret - 1) + text.slice(caret);
        caret -= 1;
      }
    }
    if (digitCount(text) > maxDigits && digitCount(text) > digitCount(last.text)) {
      writeTo(input, last);
      setDraft({ text: last.text, value });
      refuse('length');
      return;
    }
    const shownText = formatNumberText(text, grouping);
    const position = caretAfter(shownText, caret);
    if (history.current.value !== value) history.current = { undo: [], redo: [], value };
    if (shownText !== last.text) {
      const { undo } = history.current;
      const previous = undo.at(-1);
      const continues =
        previous !== undefined &&
        history.current.redo.length === 0 &&
        previous.type === type &&
        (type === 'insertText' || type.startsWith('deleteContent')) &&
        last.start === last.end &&
        last.start === previous.caret;
      if (continues) previous.caret = position;
      else undo.push({ ...last, type, caret: position });
      history.current.redo = [];
    }
    show(input, { text: shownText, start: position, end: position });
    if (dropped) refuse('characters');
    else setNotice(null);
  };

  const travel = (input: HTMLInputElement, direction: 'undo' | 'redo') => {
    if (history.current.value !== value) history.current = { undo: [], redo: [], value };
    const { undo, redo } = history.current;
    const target = direction === 'undo' ? undo.pop() : redo.pop();
    if (target === undefined) return;
    const now = snapshotOf(input);
    if (direction === 'undo') redo.push(now);
    else undo.push({ ...now, type: 'historyRedo', caret: target.end });
    restoring.current = target;
    // 폼이 입력으로 알게(나가기 확인 등) 실제 input 이벤트로 바꾼다. React가 바뀐 줄 알도록 요소의 원래 setter를 쓴다
    Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value')?.set?.call(
      input,
      target.text,
    );
    input.dispatchEvent(
      new InputEvent('input', {
        bubbles: true,
        inputType: direction === 'undo' ? 'historyUndo' : 'historyRedo',
      }),
    );
    restoring.current = null;
  };

  // React의 onBeforeInput은 inputType을 주지 않고 지우기에는 불리지 않아 브라우저 이벤트를 직접 듣는다
  useEffect(() => {
    const input = element.current;
    if (input === null) return undefined;
    const onBeforeInput = (event: InputEvent) => {
      if (composing.current || event.isComposing || event.inputType === 'insertCompositionText') {
        return;
      }
      if (event.inputType === 'historyUndo' || event.inputType === 'historyRedo') {
        event.preventDefault();
        travel(input, event.inputType === 'historyUndo' ? 'undo' : 'redo');
        return;
      }
      before.current = snapshotOf(input);
      if (!event.inputType.startsWith('insert')) return;
      const data = event.data ?? event.dataTransfer?.getData('text/plain') ?? '';
      if (data === '' || cleanNumberText(data, format) !== '') return;
      event.preventDefault();
      before.current = null;
      if (droppedFrom(data)) refuse('characters');
    };
    input.addEventListener('beforeinput', onBeforeInput);
    return () => {
      input.removeEventListener('beforeinput', onBeforeInput);
    };
  });

  const ref = useCallback((node: HTMLInputElement | null) => {
    element.current = node;
  }, []);

  return {
    ref,
    // 조합하는 동안의 글은 아직 정리하지 않은 글이다
    invalid: isInvalid(shown) ? invalidText : null,
    notice,
    inputProps: {
      value: shown,
      onChange: (event) => {
        const input = event.currentTarget;
        if (restoring.current !== null) {
          show(input, restoring.current);
          setNotice(null);
        } else if (composing.current) {
          setDraft({ text: input.value, value });
        } else {
          settle(input, (event.nativeEvent as Partial<InputEvent>).inputType ?? '');
        }
      },
      onBlur: () => {
        if (!composing.current) setDraft(null);
      },
      onKeyDown: (event) => {
        if (event.nativeEvent.isComposing || event.altKey || event.ctrlKey === event.metaKey) {
          return;
        }
        // 한글 자판이면 단축키의 key가 한글 낱자로 올 수 있다
        const key = event.key.toLowerCase();
        const isZ = key === 'z' || key === 'ㅋ';
        const isY = event.ctrlKey && (key === 'y' || key === 'ㅛ');
        if (!isZ && !isY) return;
        event.preventDefault();
        travel(event.currentTarget, isY || event.shiftKey ? 'redo' : 'undo');
      },
      onCompositionStart: (event) => {
        composing.current = true;
        before.current = snapshotOf(event.currentTarget);
      },
      onCompositionEnd: (event) => {
        composing.current = false;
        const input = event.currentTarget;
        const last = before.current;
        if (last !== null && event.data !== '' && cleanNumberText(event.data, format) === '') {
          before.current = null;
          writeTo(input, last);
          setDraft({ text: last.text, value });
          refuse('characters');
          return;
        }
        settle(input, 'insertCompositionText');
      },
    },
  };
}
