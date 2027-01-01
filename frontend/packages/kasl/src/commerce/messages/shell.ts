import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enCommerceShell } from './en.shell.ts';
import { koCommerceShell } from './ko.shell.ts';

const koAll = { ...ko, ...koCommerceShell };

/** 주문 모듈을 활성화한 사이트의 모든 화면이 처음에 받는 문구(코어 공개 사전 포함). 모듈의 화면은 `index.ts`의 사전을 사용한다 */
export const commerceShellI18n = createI18n('ko', koAll, { en: { ...en, ...enCommerceShell } });

export type CommerceShellKey = keyof typeof koAll;

export function useCommerceShellT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(commerceShellI18n);
}
