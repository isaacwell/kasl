import { enAdmin } from '../../../../admin/messages/en.ts';
import { koAdmin } from '../../../../admin/messages/ko.ts';
import { createI18n } from '../../../../i18n/dictionary.ts';
import { en } from '../../../../i18n/messages/en.ts';
import { ko } from '../../../../i18n/messages/ko.ts';
import { useT } from '../../../../i18n/react.tsx';
import { enCommerceAdmin } from '../../../admin/messages/en.ts';
import { koCommerceAdmin } from '../../../admin/messages/ko.ts';
import { enCommerce } from '../../../messages/en.ts';
import { koCommerce } from '../../../messages/ko.ts';
import { enSubscription } from '../../messages/en.ts';
import { koSubscription } from '../../messages/ko.ts';
import { enSubscriptionAdmin } from './en.ts';
import { koSubscriptionAdmin } from './ko.ts';

const koAll = {
  ...ko,
  ...koAdmin,
  ...koCommerce,
  ...koCommerceAdmin,
  ...koSubscription,
  ...koSubscriptionAdmin,
};

/** 정기 결제의 관리자 화면이 사용하는 문구: 주문 관리자 화면과 구매자 화면의 사전에 추가한다 */
export const subscriptionAdminI18n = createI18n('ko', koAll, {
  en: {
    ...en,
    ...enAdmin,
    ...enCommerce,
    ...enCommerceAdmin,
    ...enSubscription,
    ...enSubscriptionAdmin,
  },
});

export function useSubscriptionAdminT(): ReturnType<typeof useT<typeof koAll>> {
  return useT(subscriptionAdminI18n);
}
