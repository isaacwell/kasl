import { chooseJosa, JOSA_MARKER_SOURCE } from './josa.ts';

/** 수에 따라 달라지는 문구. `Intl.PluralRules`의 범주별로 적고 `other`는 필수다. */
export type PluralForms = { readonly other: string } & {
  readonly [Category in 'zero' | 'one' | 'two' | 'few' | 'many']?: string;
};

/** 문구 하나: 고정 문구 또는 복수형 묶음. 자리 표시는 `{name}`으로 적는다. */
export type Message = string | PluralForms;

/** 사전: 메시지 키(`kasl.<영역>.<이름>`, 사이트는 `<기능>.<이름>`) → 문구 */
export type Messages = Readonly<Record<string, Message>>;

/**
 * 기준 사전과 키가 똑같은 다른 언어의 사전.
 * 키가 하나라도 빠지거나 남으면 타입 오류가 나서 빌드가 멈춘다.
 */
export type Dictionary<Base extends Messages> = { readonly [Key in keyof Base]: Message };

/** 언어가 정해지면 문구가 되는 값. 라우트 제목처럼 선언할 때는 언어를 모르는 곳에 쓴다. */
export type LocalizedText = string | ((locale: string) => string);

type ParamNames<Text extends string> = Text extends `${string}{${infer Name}}${infer Rest}`
  ? Name | ParamNames<Rest>
  : never;
type TextOf<M extends Message> = M extends string ? M : M[keyof M] & string;
type ParamsOf<M extends Message> = ParamNames<TextOf<M>>;

type IsUnion<T, Whole = T> = T extends unknown ? ([Whole] extends [T] ? false : true) : never;

/**
 * 문구의 자리 표시에 넣을 값. 자리 표시가 없는 문구는 인자를 받지 않는다.
 *
 * 키를 잘못 적으면 TypeScript는 사전의 모든 키를 묶은 유니언으로 이 타입을 계산하고, 키의 타입보다 인자의 개수를 먼저 본다. 자리 표시가
 * 있는 문구가 하나도 없는 사전에서 이때도 `[]`이면 "Expected 1 arguments, but got 2"만 나와 틀린 것이 키라는 것을 알 수 없다. 그래서
 * 문구가 여럿이면 개수만 맞춰 준다. 넣은 값은 여전히 타입 오류다(`never`).
 */
export type MessageArgs<M extends Message> = [ParamsOf<M>] extends [never]
  ? true extends IsUnion<M>
    ? [params?: Readonly<Record<string, never>>]
    : []
  : [params: Readonly<Record<ParamsOf<M>, string | number>>];

export interface I18n<Base extends Messages> {
  /** 사전이 있는 언어 (기준 언어가 맨 앞) */
  readonly locales: readonly string[];
  /** 지정한 언어의 문구를 읽는다. 그 언어의 사전이 없으면 기준 언어로 읽는다. */
  t<Key extends keyof Base & string>(
    locale: string,
    key: Key,
    ...args: MessageArgs<Base[Key]>
  ): string;
  /** 언어가 나중에 정해지는 문구를 만든다 (라우트 제목, 메뉴 이름). */
  text<Key extends keyof Base & string>(
    key: Key,
    ...args: MessageArgs<Base[Key]>
  ): (locale: string) => string;
}

/**
 * 기준 사전을 선언한다. 문구의 글자 그대로를 타입에 남겨 자리 표시(`{name}`)까지 검사하게 한다.
 */
export function defineMessages<const Base extends Messages>(messages: Base): Base {
  return messages;
}

/** 앞 사전에도 있는 키의 자리에 기대하는 타입. 문구가 이 글자와 맞지 않아 그 인자에서 타입 오류가 난다. */
type DuplicateKey<Key extends PropertyKey> = `mergeMessages: 앞 사전에도 있는 키 ${Key & string}`;

/** 합칠 사전들의 타입. 앞 사전에 나온 키를 뒤 사전이 다시 가지면 그 키를 `DuplicateKey`로 바꾼다. */
type DisjointMessages<
  Parts extends readonly Messages[],
  Seen extends PropertyKey = never,
> = Parts extends readonly [infer Head extends Messages, ...infer Rest extends readonly Messages[]]
  ? readonly [
      // 키를 모르는 사전(`Messages`)은 타입으로 비교할 수 없어 실행할 때만 본다
      string extends keyof Head
        ? Head
        : { readonly [Key in keyof Head]: Key extends Seen ? DuplicateKey<Key> : Head[Key] },
      ...DisjointMessages<Rest, Seen | keyof Head>,
    ]
  : readonly [];

type Intersection<Parts extends readonly Messages[]> = Parts extends readonly [
  infer Head extends Messages,
  ...infer Rest extends readonly Messages[],
]
  ? Head & Intersection<Rest>
  : unknown;

/** 사전들을 합친 타입. 문구의 글자 그대로(자리 표시 검사)를 남긴다. */
type MergedMessages<Parts extends readonly Messages[]> = {
  readonly [Key in keyof Intersection<Parts>]: Intersection<Parts>[Key];
};

/**
 * 사전 여럿을 하나로 합친다. 사이트가 기능마다 둔 사전(`src/features/<기능>/messages.ts`)을 `src/i18n.ts`에서 모을 때 쓴다.
 * 객체 펼치기(`{ ...a, ...b }`)는 같은 키를 말없이 덮어쓰므로 이것으로 합친다:
 * 같은 키가 두 사전에 있으면 뒤 사전의 인자에서 타입 오류가 나고(키를 아는 사전끼리), 실행할 때도 오류를 던진다.
 * 언어마다 따로 합치고, 다른 언어의 합친 사전은 `createI18n`이 기준 사전과 키가 같은지 본다.
 */
export function mergeMessages<const Parts extends readonly Messages[]>(
  ...parts: Parts & DisjointMessages<Parts>
): MergedMessages<Parts> {
  const merged: Record<string, Message> = {};
  for (const part of parts as readonly Messages[]) {
    for (const [key, message] of Object.entries(part)) {
      if (Object.hasOwn(merged, key)) {
        throw new Error(`문구 키 "${key}"가 두 사전에 있습니다. 한 키는 한 사전에만 두세요`);
      }
      merged[key] = message;
    }
  }
  return merged as MergedMessages<Parts>;
}

/** `LocalizedText`를 문구로 푼다. */
export function localize(text: LocalizedText, locale: string): string {
  return typeof text === 'string' ? text : text(locale);
}

/** 자리 표시와 바로 뒤의 한국어 조사 표기(`{name}을(를)`). 문구 하나에 정규식 하나로 끝낸다 */
const PLACEHOLDER = new RegExp(`\\{(\\w+)\\}(${JOSA_MARKER_SOURCE})?`, 'g');
const pluralRules = new Map<string, Intl.PluralRules>();

function pluralCategory(locale: string, count: number): Intl.LDMLPluralRule {
  let rules = pluralRules.get(locale);
  if (rules === undefined) {
    rules = new Intl.PluralRules(locale);
    pluralRules.set(locale, rules);
  }
  return rules.select(count);
}

function format(
  message: Message,
  locale: string,
  params: Readonly<Record<string, string | number>> | undefined,
): string {
  let template: string;
  if (typeof message === 'string') {
    template = message;
  } else {
    const count = Number(params?.['count']);
    template =
      (Number.isNaN(count) ? undefined : message[pluralCategory(locale, count)]) ?? message.other;
  }
  if (params === undefined) return template;
  return template.replace(PLACEHOLDER, (placeholder, name: string, marker?: string) => {
    const value = params[name];
    if (value === undefined) return placeholder;
    const text = String(value);
    // 조사 표기는 한국어 문구에만 쓰므로 언어로 가리지 않는다(다른 언어의 사전에 키가 없어 기준 사전으로 대신할 때도 고른다)
    return marker === undefined ? text : text + chooseJosa(text, marker);
  });
}

/**
 * 타입이 붙은 사전에서 문구를 읽는 `t()`를 만든다.
 * 외부 라이브러리 없이 필요한 것만 둔다: 키 검사, 자리 표시, `Intl.PluralRules` 복수형.
 * 코어와 사이트가 각자 자기 사전으로 하나씩 만든다.
 *
 * @param baseLocale 기준 언어 (예: `ko`). 사전이 없는 언어는 이 언어로 보여 준다
 * @param base 기준 언어의 사전 (`defineMessages`로 선언)
 * @param others 다른 언어의 사전. 키가 기준 사전과 다르면 타입 오류
 */
export function createI18n<const Base extends Messages>(
  baseLocale: string,
  base: Base,
  others: Readonly<Record<string, Dictionary<Base>>> = {},
): I18n<Base> {
  const dictionaries = new Map<string, Messages>([[baseLocale.toLowerCase(), base]]);
  for (const [locale, dictionary] of Object.entries(others)) {
    dictionaries.set(locale.toLowerCase(), dictionary);
  }

  /** `zh-Hans-CN` → `zh-hans-cn`, `zh-hans`, `zh` 순서로 찾고 없으면 기준 언어 */
  function dictionaryFor(locale: string): Messages {
    const parts = locale.toLowerCase().split('-');
    while (parts.length > 0) {
      const found = dictionaries.get(parts.join('-'));
      if (found !== undefined) return found;
      parts.pop();
    }
    return base;
  }

  function t(locale: string, key: string, params?: Readonly<Record<string, string | number>>) {
    // 사전 타입이 키를 보장하지만, 타입을 거치지 않은 호출에 대비해 기준 사전과 키 자체로 물러난다
    const message = dictionaryFor(locale)[key] ?? base[key];
    return message === undefined ? key : format(message, locale, params);
  }

  return {
    locales: [baseLocale, ...Object.keys(others)],
    t: (locale, key, ...args) => t(locale, key, args[0]),
    text:
      (key, ...args) =>
      (locale) =>
        t(locale, key, args[0]),
  };
}
