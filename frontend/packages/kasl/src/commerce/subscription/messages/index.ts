import { createI18n } from '../../../i18n/dictionary.ts';
import { en } from '../../../i18n/messages/en.ts';
import { ko } from '../../../i18n/messages/ko.ts';
import { useT } from '../../../i18n/react.tsx';
import { enCommerce } from '../../messages/en.ts';
import { koCommerce } from '../../messages/ko.ts';
import { enSubscription } from './en.ts';
import { koSubscription } from './ko.ts';

const koAll = { ...ko, ...koCommerce, ...koSubscription };

/** 정기 결제의 구매자 화면이 사용하는 문구: 코어와 주문 화면의 사전에 정기 결제의 문구를 추가한다 */
export const subscriptionI18n = createI18n('ko', koAll, {
  en: { ...en, ...enCommerce, ...enSubscription },
});

export function useSubscriptionT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(subscriptionI18n);
}
