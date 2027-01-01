import { enAdmin } from '../../../admin/messages/en.ts';
import { koAdmin } from '../../../admin/messages/ko.ts';
import { createI18n } from '../../../i18n/dictionary.ts';
import { en } from '../../../i18n/messages/en.ts';
import { ko } from '../../../i18n/messages/ko.ts';
import { useT } from '../../../i18n/react.tsx';
import { enCommerce } from '../../messages/en.ts';
import { koCommerce } from '../../messages/ko.ts';
import { enCommerceAdmin } from './en.ts';
import { koCommerceAdmin } from './ko.ts';

/** 주문·결제(`kasl-commerce`) 관리자 화면의 기준 사전: 코어의 공개·관리자 사전과 이 모듈의 공개 사전에 관리자 화면 문구를 더한다 */
const koAll = { ...ko, ...koAdmin, ...koCommerce, ...koCommerceAdmin };

/** 주문·결제(`kasl-commerce`) 관리자 화면의 문구. 이 모듈을 등록한 사이트의 관리자 번들에만 들어간다 */
export const commerceAdminI18n = createI18n('ko', koAll, {
  en: { ...en, ...enAdmin, ...enCommerce, ...enCommerceAdmin },
});

/** 주문 관리자 화면이 읽을 수 있는 문구의 키 */
export type CommerceAdminMessageKey = keyof typeof koAll;

/** 주문 관리자 화면의 `t()` */
export function useCommerceAdminT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(commerceAdminI18n);
}
