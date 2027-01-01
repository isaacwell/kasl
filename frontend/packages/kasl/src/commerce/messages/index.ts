import { createI18n } from '../../i18n/dictionary.ts';
import { en } from '../../i18n/messages/en.ts';
import { ko } from '../../i18n/messages/ko.ts';
import { useT } from '../../i18n/react.tsx';
import { enCommerce } from './en.ts';
import { koCommerce } from './ko.ts';

/** 주문·결제(`kasl-commerce`) 공개 화면의 기준 사전: 코어 공개 사전에 이 모듈의 문구를 더한다 */
const koAll = { ...ko, ...koCommerce };

/** 주문·결제(`kasl-commerce`) 공개 화면의 문구. 이 모듈을 사용하는 사이트의 번들에만 들어간다 */
export const commerceI18n = createI18n('ko', koAll, { en: { ...en, ...enCommerce } });

/** 주문 화면이 읽을 수 있는 문구의 키 */
export type CommerceMessageKey = keyof typeof koAll;

/** 주문 화면의 `t()` */
export function useCommerceT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(commerceI18n);
}
