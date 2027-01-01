import { type ApiClient, api } from '../api/client.ts';
import type { components } from './generated/schema.ts';

/*
 * 주문·결제 모듈(`kasl-commerce`)의 구매자 API. 타입은 백엔드 OpenAPI 명세에서 만든 것(`generated/schema.ts`,
 * `./kasl-repo build`)에 화면이 사용하는 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

export type OrderLineItem = Schemas['OrderLineItem'];
export type OrderChargeItem = Schemas['OrderChargeItem'];
export type OrderContact = Schemas['OrderContact'];
export type OrderRecurring = Schemas['OrderRecurring'];
export type OrderConfirmationPage = Schemas['OrderConfirmationPage'];
export type ConfirmationNotice = Schemas['ConfirmationNotice'];
export type OrderConfirmResult = Schemas['OrderConfirmResult'];
export type PaymentStatus = Schemas['PaymentStatusView'];
/** 구매자에게 표시하는 결제의 상태 */
export type BuyerPaymentState = PaymentStatus['state'];
export type MyOrderPage = Schemas['PageResponseMyOrderSummary'];
export type MyOrderSummary = Schemas['MyOrderSummary'];
export type MyOrderDetail = Schemas['MyOrderDetail'];
export type ContractDocument = Schemas['ContractDocumentView'];
/** 청약철회의 근거: 마음이 바뀜, 표시·광고나 계약의 내용과 다름 */
export type WithdrawalGround = Schemas['MyWithdrawal']['ground'];
/**
 * 청약철회 신청 하나. `acceptedGround`는 판매자가 수락한 근거이고(신청한 근거와 다를 수 있다), `acceptedGroundReason`은 다른 근거로 수락한
 * 이유다
 */
export type MyWithdrawal = Schemas['MyWithdrawal'];
export type MyWithdrawalInfo = Schemas['MyWithdrawalInfo'];
/** 청약철회한 상품 하나와 처리한 결과 */
export type WithdrawalItem = Schemas['WithdrawalItem'];
export type WithdrawalQuantity = Schemas['WithdrawalQuantity'];
export type OrderReturnCost = Schemas['OrderReturnCost'];
export type WithdrawalCreateRequest = Schemas['WithdrawalCreateRequest'];

export const MEMBER_COMMERCE_URL = '/api/member/commerce';
export const MEMBER_ORDERS_URL = `${MEMBER_COMMERCE_URL}/orders`;

/**
 * 구매자 화면의 주소(언어 접두어 제외). 백엔드가 이메일의 링크와 화면의 접근 제한에 같은 주소를 사용한다
 * (`CommerceFeature.PAGES`, `MemberOnlyPages`)
 */
export const ORDERS_PATH = '/orders';

/** 주문 하나의 화면 */
export type OrderPageName = 'confirm' | 'result' | 'contract' | 'withdrawal';

/** 주문 하나의 화면 주소. 화면의 이름이 없으면 주문 상세다 */
export const orderPath = (orderNumber: string, page?: OrderPageName): string =>
  `${ORDERS_PATH}/${encodeURIComponent(orderNumber)}${page === undefined ? '' : `/${page}`}`;

/** 주문 하나의 API 주소 */
export const memberOrderUrl = (
  orderNumber: string,
  part?: 'confirmation' | 'confirm' | 'payment' | 'contract' | 'withdrawals',
): string =>
  `${MEMBER_ORDERS_URL}/${encodeURIComponent(orderNumber)}${part === undefined ? '' : `/${part}`}`;

/** 내 주문 목록의 주소(쪽은 1부터) */
export const myOrdersUrl = (page = 1): string =>
  page > 1 ? `${MEMBER_ORDERS_URL}?page=${page}` : MEMBER_ORDERS_URL;

/** 주문 API. 클라이언트를 전달하지 않으면 코어의 기본 클라이언트(CSRF 포함)를 사용한다 */
export function createCommerceApi(client: ApiClient = api) {
  return {
    /**
     * 주문을 확인한다. 표시한 문구를 모두 보낸다(확인란이 없는 문구 포함). 문구의 해시가 화면의 언어에 따라 다르므로 주소에 언어를 붙이는
     * 함수(`useApiUrl`)를 받는다
     */
    confirm: (
      orderNumber: string,
      notices: readonly ConfirmationNotice[],
      url: (path: string) => string,
    ) =>
      client.post<OrderConfirmResult>(url(memberOrderUrl(orderNumber, 'confirm')), {
        confirmed: notices.map(({ item, lineSeq, textHash }) => ({ item, lineSeq, textHash })),
      }),
    requestWithdrawal: (orderNumber: string, request: WithdrawalCreateRequest) =>
      client.post<MyWithdrawal>(memberOrderUrl(orderNumber, 'withdrawals'), request),
    /** 운영자가 처리하기 전의 신청을 취소한다 */
    cancelWithdrawal: (id: number) =>
      client.post<MyWithdrawal>(`${MEMBER_COMMERCE_URL}/withdrawals/${id}/cancel`),
  };
}

export type CommerceApi = ReturnType<typeof createCommerceApi>;
