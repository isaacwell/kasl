import { createContext, useCallback, useContext } from 'react';
import type { I18n, MessageArgs, Messages } from './dictionary.ts';
import { kaslI18n } from './messages/index.ts';
import type { ko } from './messages/ko.ts';

const LocaleContext = createContext('ko');

/** 아래 화면의 언어를 정한다. 라우터 감싸개가 라우트의 언어로 감싼다. */
export const LocaleProvider = LocaleContext.Provider;

/** 지금 화면의 언어(BCP 47, 예: `ko`, `zh-Hans`). */
export function useLocale(): string {
  return useContext(LocaleContext);
}

/**
 * 지금 화면의 언어로 문구를 읽는 `t()`를 돌려준다.
 * `const t = useT(siteI18n); t('notice.title')`처럼 쓴다.
 */
export function useT<Base extends Messages>(
  i18n: I18n<Base>,
): <Key extends keyof Base & string>(key: Key, ...args: MessageArgs<Base[Key]>) => string {
  const locale = useLocale();
  return useCallback((key, ...args) => i18n.t(locale, key, ...args), [i18n, locale]);
}

/** 코어 부품이 자기 문구(코어 사전)를 지금 화면의 언어로 읽는 `t()`. */
export function useKaslT(): ReturnType<typeof useT<typeof ko>> {
  return useT(kaslI18n);
}
