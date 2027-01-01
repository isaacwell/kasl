import {
  type RefCallback,
  type SyntheticEvent,
  useCallback,
  useEffect,
  useId,
  useLayoutEffect,
  useRef,
  useState,
} from 'react';
import { kaslI18n } from '../i18n/messages/index.ts';
import { useLocale } from '../i18n/react.tsx';
import { focusByCode } from './a11y/focus.tsx';
import { announce } from './a11y/live-region.tsx';
import { isDevelopment } from './development.ts';
import { useHydrated } from './hydrated.ts';

/** 칸 이름 → 오류 문구. 문구는 원인과 고칠 방법을 담는다 (KWCAG 7.3.1) */
export type FormErrors<Values> = { readonly [Name in keyof Values & string]?: string };

/**
 * 서버가 돌려준 칸 오류 가운데 화면에 그 칸이 없는 것.
 * 칸 옆에 보일 자리가 없으므로 `submitError`로 돌려주고, 화면은 폼 끝의 알림에 `messages`를 보인다.
 */
export class UnplacedFieldErrors extends Error {
  readonly messages: readonly string[];

  constructor(messages: readonly string[]) {
    super(messages.join(' '));
    this.name = 'UnplacedFieldErrors';
    this.messages = messages;
  }
}

/** 화면에 칸이 없는 서버 칸 오류면 그 문구들을 한 줄로, 아니면 null. 폼 끝의 실패 알림이 쓴다 */
export function unplacedFieldErrorText(error: unknown): string | null {
  return error instanceof UnplacedFieldErrors ? error.messages.join(' ') : null;
}

export interface UseFormOptions<Values extends object> {
  initialValues: Values;
  /** 보내기 전의 검사. 오류가 없으면 빈 객체 */
  validate?: (values: Values) => FormErrors<Values>;
  /**
   * 이 폼의 값에 없는 칸(본문 편집기)의 검사: `() => body.current?.check() ?? true`. `validate`에 막힌 칸이 있을 때만 불러 그 칸의 이유도
   * 함께 보이게 하고, 거짓이면 알리는 오류 수에 하나를 더한다. 이유는 그 칸이 스스로 보이고, 초점은 `validate`가 막은 첫 칸으로 간다
   */
  checkBody?: () => boolean;
  /**
   * 검사를 통과한 값을 보낸다. 서버가 돌려준 칸 오류가 있으면 그 오류를 돌려준다
   * (KASL API는 `@isaacwell/kasl/api`의 `fieldErrorsFromApi`로 만든다). 그 밖의 실패는 던진다.
   * 보내지 못했는데 보일 칸 오류가 없으면(경고를 보이고 기다릴 때) `{}`를 돌려준다. 떠나기 전의 확인은
   * 폼이 하지 않는다: 화면이 `changed`를 나가기 확인(공개 화면은 `@isaacwell/kasl/site`의 `useLeaveConfirm`)에 넘긴다.
   */
  onSubmit: (
    values: Values,
  ) => Promise<FormErrors<Values> | undefined> | FormErrors<Values> | undefined;
  /**
   * 다시 입력하면 되는 확인용 칸(현재 비밀번호). 잃을 내용이 아니라서 `changed`에 세지 않는다. 브라우저가 저절로 채운 비밀번호를 입력으로
   * 보지 않게도 한다
   */
  confirmOnly?: readonly (keyof Values & string)[];
}

/** 칸 하나를 입력 부품에 연결하는 값 */
export interface FormFieldBinding<Value> {
  name: string;
  value: Value;
  onChange: (value: Value) => void;
  error: string | undefined;
  /** 입력 요소에 준다. 오류가 났을 때 초점을 옮길 자리다 */
  inputRef: RefCallback<HTMLElement>;
}

export interface FormState<Values extends object> {
  values: Values;
  errors: FormErrors<Values>;
  submitting: boolean;
  /** 지금 값이 처음 값(마지막 `reset`의 값)과 다른지. 고쳤다가 되돌리면 거짓이다. `confirmOnly`의 칸은 세지 않는다 */
  changed: boolean;
  /** 보내기가 칸 오류가 아닌 이유로 실패했을 때 던져진 값. 화면이 종류에 맞는 안내를 보인다. 없으면 null */
  submitError: unknown;
  setValue: <Name extends keyof Values & string>(name: Name, value: Values[Name]) => void;
  /**
   * 오류를 보이고 첫 오류 칸으로 초점을 옮긴다. 화면에 그 칸이 없는 오류는 `submitError`(`UnplacedFieldErrors`)로 돌린다:
   * 폼 끝에 `submitError`를 그리는 화면이면 사라지지 않는다
   */
  showErrors: (errors: FormErrors<Values>) => void;
  field: <Name extends keyof Values & string>(name: Name) => FormFieldBinding<Values[Name]>;
  /** `<form onSubmit>`에 준다. `<form noValidate>`와 함께 쓴다(브라우저 말풍선 대신 칸 옆 글자로 알린다) */
  handleSubmit: (event: SyntheticEvent) => void;
  reset: (values?: Values) => void;
}

/**
 * 화면이 준비되기 전에 방문자나 브라우저의 자동 채움이 칸에 넣은 값. 미리 만든 HTML 그대로이거나 폼의 값으로 옮길 수 없는 칸이면 undefined.
 * 글자 칸·선택 칸은 글자 값, 체크박스는 참·거짓 값, 라디오는 같은 이름의 묶음에서 선택한 값만 읽는다(숫자·날짜 객체는 화면마다 바꾸는 법이 다르다)
 */
function valueBeforeReady(element: HTMLElement, value: unknown): string | boolean | undefined {
  if (element instanceof HTMLInputElement && element.type === 'checkbox') {
    return typeof value === 'boolean' && element.checked !== value ? element.checked : undefined;
  }
  if (typeof value !== 'string') return undefined;
  if (element instanceof HTMLInputElement && element.type === 'radio') {
    const chosen = Array.from(
      (element.form ?? document).querySelectorAll<HTMLInputElement>('input[type="radio"]:checked'),
    ).find((radio) => radio.name === element.name);
    return chosen === undefined || chosen.value === value ? undefined : chosen.value;
  }
  if (element instanceof HTMLInputElement && element.type === 'file') return undefined;
  if (element instanceof HTMLInputElement || element instanceof HTMLTextAreaElement) {
    return element.value === element.defaultValue ? undefined : element.value;
  }
  if (element instanceof HTMLSelectElement && !element.multiple) {
    return element.value === value ? undefined : element.value;
  }
  return undefined;
}

/**
 * 폼 상태 (KWCAG 7.3.1 오류 정정).
 *
 * - 오류는 칸마다 글자로 돌려준다(칸 옆에 그리는 것은 `useField`).
 * - 오류가 나면 **화면에서 가장 앞에 있는 오류 칸**으로 초점을 옮기고, 오류 수를 `aria-live`로 알린다.
 * - 오류가 나도 입력한 값은 그대로 둔다.
 * - 칸의 값을 고치면 그 칸의 오류만 지운다(나머지 오류는 남는다).
 * - 미리 만든 HTML의 폼이면, 스크립트가 준비되기 전에 입력한 값을 `field`의 `inputRef`가 가리키는 칸에서 읽어 이어받는다.
 */
export function useForm<Values extends object>(options: UseFormOptions<Values>): FormState<Values> {
  const locale = useLocale();
  const [values, setValues] = useState(options.initialValues);
  // `changed`가 비교하는 값: 처음 값이거나 마지막으로 `reset`한 값
  const [baseline, setBaseline] = useState(options.initialValues);
  const [errors, setErrors] = useState<FormErrors<Values>>({});
  const [submitting, setSubmitting] = useState(false);
  // 보내는 중의 제출은 무시한다(두 번 눌러 같은 요청이 두 번 가지 않게). 상태는 다음 렌더에야 바뀌므로 ref로 막는다
  const inFlight = useRef(false);
  // 이 폼이 그리는 칸의 이름(`field`·`refFor`로 받은 것). 서버 오류의 칸이 여기에 없으면 폼 끝의 알림으로 돌린다
  const known = useRef(new Set<string>());
  const [submitError, setSubmitError] = useState<unknown>(null);
  // 오류를 보일 때마다 올린다. 화면에 오류가 그려진 뒤에 초점을 옮기기 위해서다
  const [focusRequest, setFocusRequest] = useState(0);
  const inputs = useRef(new Map<string, HTMLElement>());
  const refs = useRef(new Map<string, RefCallback<HTMLElement>>());
  const latest = useRef({ options, values, errors });
  // 미리 만든 HTML에 이어 붙는 폼: 이어 붙인 바로 그때, 다시 그리기 전에 칸의 값을 읽는다. 읽지 않으면 다음 그리기가 처음 값으로 덮어 지운다
  const joining = useRef(!useHydrated());
  useLayoutEffect(() => {
    if (!joining.current) return;
    joining.current = false;
    const current = latest.current.values as Record<string, unknown>;
    const typed: Record<string, unknown> = {};
    for (const [name, element] of inputs.current) {
      const value = valueBeforeReady(element, current[name]);
      if (value !== undefined) typed[name] = value;
    }
    // eslint-disable-next-line react-hooks/set-state-in-effect -- 밖(이어 붙이기 전의 DOM)에 있던 값을 처음 한 번 읽어 온다
    if (Object.keys(typed).length > 0) setValues((before) => ({ ...before, ...typed }));
  }, []);
  // 아래의 초점 이동(useLayoutEffect)이 이 커밋의 오류를 보도록 같은 단계에서 먼저 갱신한다
  useLayoutEffect(() => {
    latest.current = { options, values, errors };
  });

  useLayoutEffect(() => {
    if (focusRequest === 0) return;
    const invalid = Object.keys(latest.current.errors)
      .map((name) => inputs.current.get(name))
      .filter((element): element is HTMLElement => element?.isConnected === true)
      .sort((a, b) => (a.compareDocumentPosition(b) & Node.DOCUMENT_POSITION_FOLLOWING ? -1 : 1));
    const first = invalid[0];
    if (first !== undefined) focusByCode(first);
  }, [focusRequest]);

  const show = useCallback(
    (next: FormErrors<Values>, bodyErrors: number) => {
      setErrors(next);
      const found = Object.entries(next as Record<string, string | undefined>).filter(
        (entry): entry is [string, string] => entry[1] !== undefined,
      );
      const unplaced = found.filter(([name]) => !known.current.has(name));
      if (unplaced.length > 0) {
        setSubmitError(new UnplacedFieldErrors(unplaced.map(([, message]) => message)));
        // 칸 이름이 서버와 어긋난 것은 개발할 때 드러나야 한다
        if (isDevelopment()) {
          console.error(`폼에 없는 칸의 오류: ${unplaced.map(([name]) => name).join(', ')}`);
        }
      } else {
        // 앞서 자리가 없던 오류는 이번 검사로 바뀌었다. 연결 실패 같은 다른 실패는 다시 보낼 때까지 둔다
        setSubmitError((current: unknown) =>
          current instanceof UnplacedFieldErrors ? null : current,
        );
      }
      // 칸에 보인 오류만 센다: 폼 끝의 알림은 스스로 읽히고, 옮겨 갈 칸이 없다
      const count = found.length - unplaced.length + bodyErrors;
      if (count === 0) return;
      setFocusRequest((value) => value + 1);
      announce(kaslI18n.t(locale, 'kasl.form.errorSummary', { count }), 'assertive');
    },
    [locale],
  );
  const showErrors = useCallback(
    (next: FormErrors<Values>) => {
      show(next, 0);
    },
    [show],
  );

  const setValue = useCallback(
    <Name extends keyof Values & string>(name: Name, value: Values[Name]) => {
      setValues((current) => ({ ...current, [name]: value }));
      setErrors((current) => {
        if (!(name in current)) return current;
        return Object.fromEntries(
          Object.entries(current).filter(([key]) => key !== name),
        ) as FormErrors<Values>;
      });
    },
    [],
  );

  const handleSubmit = useCallback(
    (event: SyntheticEvent) => {
      event.preventDefault();
      // 이 폼 안의 부품이 띄운 대화상자(포털)의 폼이 낸 제출은 React 트리를 따라 여기까지 올라온다. 이 폼의 제출이 아니다
      if (event.target !== event.currentTarget) return;
      if (inFlight.current) return;
      const { options: current, values: currentValues } = latest.current;
      const found = current.validate?.(currentValues) ?? {};
      if (Object.keys(found).length > 0) {
        show(found, current.checkBody?.() === false ? 1 : 0);
        return;
      }
      setErrors({});
      setSubmitError(null);
      inFlight.current = true;
      setSubmitting(true);
      void Promise.resolve()
        .then(() => current.onSubmit(currentValues))
        .then((serverErrors) => {
          if (serverErrors !== undefined) showErrors(serverErrors);
        })
        .catch((error: unknown) => {
          setSubmitError(error);
        })
        .finally(() => {
          inFlight.current = false;
          setSubmitting(false);
        });
    },
    [show, showErrors],
  );

  const refFor = useCallback((name: string): RefCallback<HTMLElement> => {
    known.current.add(name);
    let ref = refs.current.get(name);
    if (ref === undefined) {
      ref = (element) => {
        if (element === null) inputs.current.delete(name);
        else inputs.current.set(name, element);
      };
      refs.current.set(name, ref);
    }
    return ref;
  }, []);

  const field = <Name extends keyof Values & string>(
    name: Name,
  ): FormFieldBinding<Values[Name]> => ({
    name,
    value: values[name],
    onChange: (value) => {
      setValue(name, value);
    },
    error: errors[name],
    inputRef: refFor(name),
  });

  const reset = useCallback((next?: Values) => {
    const start = next ?? latest.current.options.initialValues;
    setValues(start);
    setBaseline(start);
    setErrors({});
    setSubmitError(null);
  }, []);

  return {
    values,
    errors,
    submitting,
    changed: Object.entries(values).some(
      ([name, value]) =>
        !(options.confirmOnly as readonly string[] | undefined)?.includes(name) &&
        !Object.is(value, (baseline as Record<string, unknown>)[name]),
    ),
    submitError,
    setValue,
    showErrors,
    field,
    handleSubmit,
    reset,
  };
}

export interface UseFieldOptions {
  /** 입력 요소의 id. 없으면 만든다. 한 페이지에서 겹치지 않아야 한다 (KWCAG 8.1.1) */
  id?: string | undefined;
  /** 오류 문구. 있으면 `aria-invalid`와 연결이 붙는다 */
  error?: string | undefined;
  /** 도움말을 그리는지 */
  hasHelp?: boolean;
  required?: boolean | undefined;
}

export interface FieldProps {
  /** `<label>`에 준다. 입력 하나에 레이블 하나다 (7.3.2) */
  labelProps: { htmlFor: string };
  /** 입력 요소에 준다 */
  controlProps: {
    id: string;
    required: boolean | undefined;
    'aria-invalid': true | undefined;
    'aria-describedby': string | undefined;
  };
  /** 도움말 요소에 준다 */
  helpProps: { id: string };
  /** 오류 문구 요소에 준다. 칸 바로 옆(아래)에 그린다 */
  errorProps: { id: string };
}

/**
 * 입력 칸 하나의 연결 (KWCAG 7.3.1, 7.3.2).
 * 레이블은 `htmlFor`로 1:1 연결하고, 도움말과 오류 문구는 `aria-describedby`로 연결해 칸에 닿을 때 함께 읽히게 한다.
 * 오류를 테두리 색만으로 알리지 않도록 오류 문구 요소를 반드시 그린다.
 */
export function useField({ id, error, hasHelp = false, required }: UseFieldOptions): FieldProps {
  const generated = useId();
  const controlId = id ?? generated;
  const helpId = `${controlId}-help`;
  const errorId = `${controlId}-error`;
  const hasError = error !== undefined && error !== '';
  const describedBy = [hasError ? errorId : null, hasHelp ? helpId : null]
    .filter((value) => value !== null)
    .join(' ');
  return {
    labelProps: { htmlFor: controlId },
    controlProps: {
      id: controlId,
      required: required === true ? true : undefined,
      'aria-invalid': hasError ? true : undefined,
      'aria-describedby': describedBy === '' ? undefined : describedBy,
    },
    helpProps: { id: helpId },
    errorProps: { id: errorId },
  };
}

/**
 * 체크박스 묶음의 항목 하나가 받는 오류 속성. 오류는 묶음에서 한 번만 읽힌다: 오류가 났을 때 초점을 받는 항목(`announced`)만
 * `aria-invalid`와 오류 문구의 연결을 갖고, 나머지는 모양만 바꾸는 `data-invalid`다(`styles/controls.css`). `group` 역할은
 * `aria-invalid`를 받지 않아 묶음 자체에는 표시하지 못한다. 묶음의 `aria-describedby`에도 오류를 넣지 않는다: 초점이 묶음에
 * 들어올 때 항목의 설명과 함께 두 번 읽힌다.
 */
export function groupedErrorProps(
  errorId: string | undefined,
  announced: boolean,
): {
  'aria-invalid'?: true;
  'aria-describedby'?: string;
  'data-invalid'?: '';
} {
  if (errorId === undefined) return {};
  return announced ? { 'aria-invalid': true, 'aria-describedby': errorId } : { 'data-invalid': '' };
}

/**
 * 글자 수의 셈: UTF-16 단위(`String.length`). 서버의 셈(Java `String.length()`, Bean Validation `@Size`)과
 * 브라우저 `maxLength`가 같은 단위로 센다. 이모지처럼 두 단위인 글자는 2로 세어, 코드 포인트로 세는 서버 칸보다는
 * 엄격할 뿐 서버가 거부할 글을 통과시키지 않는다.
 */
export function countCharacters(value: string): number {
  return value.length;
}

/** 한도에 가까워졌다고 알리는 남은 글자 수: 한도의 10%(적어도 1자) */
const nearLimit = (max: number) => Math.max(1, Math.ceil(max / 10));

type CountZone = 'under' | 'near' | 'over';

const zoneOf = (length: number, max: number): CountZone =>
  length > max ? 'over' : max - length <= nearLimit(max) ? 'near' : 'under';

export interface UseCharacterCountOptions {
  value: string;
  /** 한도. 없으면 세지 않는다(`null`을 돌려준다) */
  max: number | undefined;
  /** 입력 요소의 id. 안내·오류 요소의 id를 여기서 만든다 */
  controlId: string;
}

export interface CharacterCount {
  /** 지금 글자 수 (`countCharacters`) */
  length: number;
  max: number;
  /** 넘친 글자 수(넘치지 않았으면 0) */
  overBy: number;
  /** 입력 요소에 준다. 넘치면 그 폼의 제출을 막는다 */
  ref: RefCallback<HTMLInputElement | HTMLTextAreaElement>;
  /** 화면 낭독기용 한도 안내 요소에 준다(칸의 `aria-describedby`가 가리킨다) */
  limitProps: { id: string };
  /** 넘침 오류 요소에 준다(넘쳤을 때만 그리고 `aria-describedby`가 가리킨다) */
  overProps: { id: string };
  /** 칸의 `aria-describedby`에 더할 id (넘침 오류, 한도 안내 순) */
  describedBy: readonly string[];
}

/**
 * 글자 수 세기 (GOV.UK Design System "Character count"를 따름. APG에는 이 패턴이 없다).
 *
 * - 넘친 글을 잘라 내지 않는다. 브라우저 `maxLength`는 붙여 넣은 글의 뒤를 말없이 버리므로 쓰지 않고,
 *   넘치면 칸을 오류(`aria-invalid`, 글로 된 오류 문구)로 두고 그 폼의 제출을 막는다.
 * - 화면 낭독기에는 칸에 닿을 때 "최대 N자"를 설명(`aria-describedby`)으로 한 번 읽힌다. 보이는 "37/200"은
 *   `aria-hidden`이다: 매 글자 바뀌는 수를 읽으면 입력한 글자의 낭독을 가로막는다.
 * - 입력 중에는 단계를 넘을 때만 `aria-live`(polite)로 알린다: 한도에 가까워짐(남은 10%), 넘침, 다시 한도 안.
 *   GOV.UK처럼 매 글자를 늦춰 읽는 방식보다 알림이 적고, 알림이 필요한 순간(넘기 전·넘은 때)은 놓치지 않는다.
 *   초점이 이 칸에 있을 때만 알린다(값을 코드로 채울 때는 알리지 않는다).
 * - 제출을 막을 때는 폼의 첫 넘친 칸으로 초점을 옮긴다. 칸의 설명에 넘침 오류가 들어 있어 초점과 함께 읽힌다.
 *   막는 일은 폼 요소에 직접 단 `submit` 듣개가 한다: React의 `onSubmit`(루트에서 받는다)보다 먼저 돌아
 *   전파를 멈추므로, 폼마다 글자 수 검사를 따로 쓰지 않아도 저장 요청이 나가지 않는다.
 */
export function useCharacterCount({
  value,
  max,
  controlId,
}: UseCharacterCountOptions): CharacterCount | null {
  const locale = useLocale();
  const element = useRef<HTMLInputElement | HTMLTextAreaElement | null>(null);
  const length = countCharacters(value);
  const zone = max === undefined ? 'under' : zoneOf(length, max);
  const previous = useRef(zone);
  const overBy = max === undefined ? 0 : Math.max(0, length - max);

  useEffect(() => {
    if (max === undefined || previous.current === zone) return;
    const before = previous.current;
    previous.current = zone;
    if (element.current === null || element.current !== document.activeElement) return;
    if (zone === 'over') {
      announce(kaslI18n.t(locale, 'kasl.form.count.over', { max, over: length - max }));
    } else if (zone === 'near' && before === 'under') {
      announce(kaslI18n.t(locale, 'kasl.form.count.near', { remaining: max - length }));
    } else if (before === 'over') {
      announce(kaslI18n.t(locale, 'kasl.form.count.within', { max }));
    }
  }, [zone, max, length, locale]);

  const tooLong = overBy > 0;
  useEffect(() => {
    const form = element.current?.form ?? null;
    if (!tooLong || form === null) return;
    const block = (event: Event) => {
      // 같은 폼의 다른 넘친 칸이 이미 막았다
      if (event.defaultPrevented) return;
      event.preventDefault();
      event.stopPropagation();
      const first = Array.from(form.elements).find(
        (each): each is HTMLElement =>
          each instanceof HTMLElement && each.hasAttribute('data-kasl-too-long'),
      );
      const target = first ?? element.current;
      // eslint-disable-next-line no-restricted-syntax -- effect가 아니라 제출 처리기 안에서 옮긴다
      if (target !== null) focusByCode(target);
    };
    form.addEventListener('submit', block);
    return () => {
      form.removeEventListener('submit', block);
    };
  }, [tooLong]);

  const ref = useCallback((node: HTMLInputElement | HTMLTextAreaElement | null) => {
    element.current = node;
  }, []);

  if (max === undefined) return null;
  const limitId = `${controlId}-limit`;
  const overId = `${controlId}-over`;
  return {
    length,
    max,
    overBy,
    ref,
    limitProps: { id: limitId },
    overProps: { id: overId },
    describedBy: tooLong ? [overId, limitId] : [limitId],
  };
}
