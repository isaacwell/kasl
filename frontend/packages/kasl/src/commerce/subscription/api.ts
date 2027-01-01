import { type ApiClient, api } from '../../api/client.ts';
import { MEMBER_COMMERCE_URL, ORDERS_PATH } from '../api.ts';
import type { components } from '../generated/schema.ts';

/* 정기 결제의 구매자 API. 타입은 백엔드 OpenAPI 명세에서 만든 것에 화면이 사용하는 이름을 붙인 것이다 */
type Schemas = components['schemas'];

export type MySubscriptionSummary = Schemas['MySubscriptionSummary'];
export type MySubscriptionDetail = Schemas['MySubscriptionDetail'];
export type SubscriptionStatus = MySubscriptionSummary['status'];
export type SubscriptionCycle = Schemas['SubscriptionCycle'];
export type CancellationPage = Schemas['CancellationPage'];
export type CancellationOption = Schemas['CancellationOption'];
export type RefundCalculation = Schemas['RefundCalculation'];
export type MyPriceChange = Schemas['MyPriceChange'];
export type PriceConsentResult = Schemas['PriceConsentResult'];

export const MEMBER_SUBSCRIPTIONS_URL = `${MEMBER_COMMERCE_URL}/subscriptions`;

/** 구매자 화면의 주소. 백엔드가 이메일의 링크와 화면의 접근 제한에 같은 주소를 사용한다 */
export const SUBSCRIPTIONS_PATH = `${ORDERS_PATH}/subscriptions`;

export const subscriptionPath = (id: number, page?: 'cancel' | 'price-change'): string =>
  `${SUBSCRIPTIONS_PATH}/${id}${page === undefined ? '' : `/${page}`}`;

export const memberSubscriptionUrl = (id: number | string, part?: 'cancellation'): string =>
  `${MEMBER_SUBSCRIPTIONS_URL}/${encodeURIComponent(id)}${part === undefined ? '' : `/${part}`}`;

/**
 * 정기 결제의 처리. 응답과 동의하는 문구의 해시가 화면의 언어에 따라 다르므로 주소에 언어를 붙이는 함수(`useApiUrl`)를 받는다.
 */
export function createSubscriptionApi(
  client: ApiClient = api,
  url: (path: string) => string = (path) => path,
) {
  const post = <T>(id: number, action: string, body?: unknown) =>
    client.post<T>(url(`${memberSubscriptionUrl(id)}/${action}`), body);
  return {
    /** 해지한다. 화면에 표시한 환급액을 함께 보내고, 지금 계산한 금액과 다르면 서버가 해지하지 않는다(`refund-changed`) */
    cancel: (id: number, { choice, refundWon }: CancellationOption) =>
      post<MySubscriptionDetail>(id, 'cancel', {
        choice,
        refundWon,
      } satisfies Schemas['SubscriptionCancelRequest']),
    undoCancel: (id: number) => post<MySubscriptionDetail>(id, 'cancel/undo'),
    /** 결제 수단을 등록하는 창의 주소를 받는다 */
    changePaymentMethod: (id: number) => post<Schemas['LaunchPath']>(id, 'payment-method'),
    /** 금액 변경에 응답한다. `launchPath`가 있으면 결제 수단을 다시 등록해야 동의가 끝난다 */
    answerPriceChange: (id: number, answer: 'consent' | 'decline', textHash: string) =>
      post<PriceConsentResult>(id, `price-change/${answer}`, { textHash }),
  };
}
