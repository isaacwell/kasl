import { useMemo } from 'react';
import { useAuth } from '../../admin/auth/AuthProvider.tsx';
import type { TargetCandidate } from '../../admin/TargetPicker.tsx';
import type { ApiClient, RequestOptions } from '../../api/client.ts';
import type { PageResponse } from '../../api/types.ts';
import type { components } from '../generated/schema.ts';

/*
 * 주문·결제 모듈(`kasl-commerce`)의 관리자 API. 메뉴 `commerce-orders`(주문)와 `commerce-refunds`(청약철회·환급).
 * 타입은 이 모듈의 OpenAPI 명세에서 만든 것(`../generated/schema.ts`, `./kasl-repo build`)에 이름을 붙인 것이다.
 */
type Schemas = components['schemas'];

/** 서버의 메뉴 키 (`CommerceFeature.ORDERS_MENU`, `REFUNDS_MENU`) */
export const COMMERCE_ORDERS_MENU = 'commerce-orders';
export const COMMERCE_REFUNDS_MENU = 'commerce-refunds';

/** 관리자 화면의 주소(관리자 주소 아래). 점검 알림의 링크(`commerce-orders`)가 이 주소로 온다 */
export const COMMERCE_ORDERS_PATH = '/commerce-orders';
export const COMMERCE_WITHDRAWALS_PATH = '/commerce-refunds';
export const COMMERCE_REFUNDS_PATH = `${COMMERCE_WITHDRAWALS_PATH}/refunds`;
export const COMMERCE_WITHDRAWAL_NEW_PATH = `${COMMERCE_WITHDRAWALS_PATH}/withdrawals/new`;
export const commerceOrderPath = (id: number) => `${COMMERCE_ORDERS_PATH}/${id}`;
export const commerceWithdrawalPath = (id: number) =>
  `${COMMERCE_WITHDRAWALS_PATH}/withdrawals/${id}`;
export const commerceWithdrawalProcessPath = (id: number) =>
  `${commerceWithdrawalPath(id)}/process`;
/** 주문 상세의 환급 내역. 이 주소로 열면 그 구역의 제목으로 초점이 간다 */
export const ORDER_REFUNDS_ID = 'kasl-order-refunds';
export const commerceOrderRefundsPath = (id: number) =>
  `${commerceOrderPath(id)}#${ORDER_REFUNDS_ID}`;
/** 주문 상세의 환급 내역에 있는 환급 하나. 이 주소로 열면 그 행으로 초점이 간다 */
export const orderRefundAnchor = (refundId: number | '') => `kasl-refund-${refundId}`;
export const commerceOrderRefundPath = (orderId: number, refundId: number) =>
  `${commerceOrderPath(orderId)}#${orderRefundAnchor(refundId)}`;
/** 실패한 환급의 금액을 정정하는 화면 */
export const commerceRefundCorrectionPath = (id: number) =>
  `${COMMERCE_REFUNDS_PATH}/${id}/correction`;
/** 한 주문의 환급만 조회한 환급 목록 */
export const commerceRefundsPathFor = (orderNumber: string) =>
  `${COMMERCE_REFUNDS_PATH}?q=${encodeURIComponent(orderNumber)}`;
/** 주문을 미리 선택한 청약철회 신청 등록 화면 */
export const commerceWithdrawalNewPathFor = (orderId: number) =>
  `${COMMERCE_WITHDRAWAL_NEW_PATH}?order=${orderId}`;

export const ADMIN_COMMERCE_URL = '/api/admin/commerce';
export const ADMIN_ORDERS_URL = `${ADMIN_COMMERCE_URL}/orders`;
export const ADMIN_WITHDRAWALS_URL = `${ADMIN_COMMERCE_URL}/withdrawals`;
export const ADMIN_REFUNDS_URL = `${ADMIN_COMMERCE_URL}/refunds`;
/** 백업에서 복원한 뒤의 환급 안내 */
export const REFUND_RESTORE_URL = `${ADMIN_REFUNDS_URL}/restore`;
export const adminOrderUrl = (id: number) => `${ADMIN_ORDERS_URL}/${id}`;
export const adminRefundCorrectionUrl = (id: number) => `${ADMIN_REFUNDS_URL}/${id}/correction`;
export const adminWithdrawalUrl = (id: number) => `${ADMIN_WITHDRAWALS_URL}/${id}`;

export type AdminOrderSummary = Schemas['AdminOrderSummary'];
export type AdminOrderDetail = Schemas['AdminOrderDetail'];
export type AdminPayment = Schemas['AdminPayment'];
export type AdminRefund = Schemas['AdminRefund'];
/** 복원한 뒤의 환급 안내. 복원한 적이 없으면 `source`가 null이다 */
export type RestoreNotice = Schemas['RestoreNotice'];
/** 백업한 뒤에 직접 환급한 기록 가운데 복원한 사이트에 반영하지 못한 것 */
export type UnappliedRefund = Schemas['UnappliedRefund'];
export type RefundReason = AdminRefund['reason'];
export type AdminWithdrawalSummary = Schemas['AdminWithdrawalSummary'];
/** 거절하는 근거. `AS_AGREED`는 판매자가 확인한 결과 표시·광고나 계약의 내용과 다르지 않은 경우다 */
export type RejectionBasis = Schemas['RejectionOption']['basis'];
export type RejectionOption = Schemas['RejectionOption'];
/** 처리하는 상품. 거절의 근거는 상품마다 다르다 */
export type AdminWithdrawalItem = Schemas['AdminWithdrawalItem'];
export type WithdrawalItemRejection = Schemas['WithdrawalItemRejection'];
export type ShortfallOption = Schemas['ShortfallOption'];
/** `acceptedGround`는 판매자가 수락한 근거(신청한 근거와 다를 수 있다), `acceptedGroundReason`은 다르게 수락한 이유다 */
export type AdminWithdrawalDetail = Schemas['AdminWithdrawalDetail'];
export type ShortfallBasis = ShortfallOption['basis'];
/** `asChangeOfMind`는 표시·계약과 다르다는 신청을 일반 청약철회로 수락하는지다. 그때는 구매자에게 알릴 이유가 필수다 */
export type WithdrawalAcceptRequest = Schemas['WithdrawalAcceptRequest'];
export type WithdrawalRejectRequest = Schemas['WithdrawalRejectRequest'];
export type WithdrawalRegisterRequest = Schemas['WithdrawalRegisterRequest'];
export type OrderSupplyRequest = Schemas['OrderSupplyRequest'];
export type RefundCreateRequest = Schemas['RefundCreateRequest'];
export type ManualRefundCreateRequest = Schemas['ManualRefundCreateRequest'];
export type ManualReplacementRequest = Schemas['ManualReplacementRequest'];
export type DelayInterestPaymentRequest = Schemas['DelayInterestPaymentRequest'];
export type RefundDismissalRequest = Schemas['RefundDismissalRequest'];
/** 금액을 정정하기 전에 확인할 값. `label`, `guide`, `refusal`은 서버의 문구다 */
export type CorrectionOptions = Schemas['CorrectionOptions'];
export type CorrectionBasis = Schemas['CorrectionBasisOption']['basis'];
export type CorrectionRequest = Schemas['CorrectionRequest'];
export type CorrectionSettlement = NonNullable<CorrectionRequest['settlement']>;
export type CorrectionResult = Schemas['CorrectionResult'];

/** 목록의 조건 (`OrderFilter`, `WithdrawalFilter`, `RefundFilter`). 첫 값이 기본이다 */
export const ORDER_FILTERS = [
  'ALL',
  'PENDING',
  'TO_SUPPLY',
  'FOLLOWUP',
  'CANCEL_FAILED',
  'NO_DEADLINE',
] as const;
export const WITHDRAWAL_FILTERS = ['ALL', 'REQUESTED', 'REFUNDING', 'DELIVERY_FAILED'] as const;
export const REFUND_FILTERS = ['ALL', 'IN_PROGRESS', 'FAILED', 'FOLLOWUP'] as const;

/** 관리자가 선택할 수 있는 환급의 이유. 나머지는 모듈의 처리만 사용한다(서버가 같은 값을 거부한다) */
export const REFUND_REASONS = [
  'MISMATCH',
  'SUPPLY_IMPOSSIBLE',
  'MINOR_CANCEL',
  'AGREEMENT',
  'OTHER',
] as const satisfies readonly RefundReason[];

/** 화면 밖에서 받은 신청의 방법. 화면에서 한 신청은 자동으로 등록된다 */
export const REGISTER_CHANNELS = [
  'EMAIL',
  'POST',
  'PHONE',
  'OTHER',
] as const satisfies readonly AdminWithdrawalSummary['channel'][];

export interface CommerceListQuery {
  filter: string;
  q: string;
  page: number;
  /** 한 쪽의 행 수. 없으면 서버 기본(20) */
  size?: number | undefined;
}

export function commerceListUrl(base: string, { filter, q, page, size }: CommerceListQuery) {
  const params = new URLSearchParams({ page: String(page) });
  if (size !== undefined) params.set('size', String(size));
  if (filter !== 'ALL') params.set('filter', filter);
  if (q !== '') params.set('q', q);
  return `${base}?${params.toString()}`;
}

/** 관리자의 주문·청약철회·환급 API */
export function createCommerceAdminApi(client: ApiClient) {
  const list = <Row>(base: string, query: CommerceListQuery, options?: RequestOptions) =>
    client.get<PageResponse<Row>>(commerceListUrl(base, query), options);
  const order = (id: number, options?: RequestOptions) =>
    client.get<AdminOrderDetail>(adminOrderUrl(id), options);
  return {
    list,
    order,
    /** 상품의 공급을 시작했거나 마친 것을 기록한다 */
    supply: (id: number, request: OrderSupplyRequest) =>
      client.post<AdminOrderDetail>(`${adminOrderUrl(id)}/supply`, request),
    /** 결제대행 업체에 결제의 상태를 다시 확인한다 */
    checkPayment: (id: number) =>
      client.post<AdminOrderDetail>(`${adminOrderUrl(id)}/payment-check`),
    /** 결제되었지만 처리하지 못한 주문을 다시 처리한다 */
    retryOrder: (id: number) => client.post<AdminOrderDetail>(`${adminOrderUrl(id)}/retry`),
    /** 결제되었지만 처리하지 못한 주문의 결제를 취소한다. 구매자에게 전액을 환급한다(재인증) */
    cancelPayment: (id: number, reason: string) =>
      client.post<AdminOrderDetail>(`${adminOrderUrl(id)}/cancel-payment`, { reason }),
    resendContract: (id: number) =>
      client.post<AdminOrderDetail>(`${adminOrderUrl(id)}/contract/resend`),

    withdrawal: (id: number, options?: RequestOptions) =>
      client.get<AdminWithdrawalDetail>(adminWithdrawalUrl(id), options),
    registerWithdrawal: (request: WithdrawalRegisterRequest) =>
      client.post<AdminWithdrawalDetail>(ADMIN_WITHDRAWALS_URL, request),
    /** 수락하고 환급을 시작한다(재인증) */
    acceptWithdrawal: (id: number, request: WithdrawalAcceptRequest) =>
      client.post<AdminWithdrawalDetail>(`${adminWithdrawalUrl(id)}/accept`, request),
    rejectWithdrawal: (id: number, request: WithdrawalRejectRequest) =>
      client.post<AdminWithdrawalDetail>(`${adminWithdrawalUrl(id)}/reject`, request),
    recordReturned: (id: number, returnedOn: string) =>
      client.post<AdminWithdrawalDetail>(`${adminWithdrawalUrl(id)}/returned`, { returnedOn }),
    /** 사이트의 처리에 청약철회를 다시 전달한다 */
    redeliver: (id: number) =>
      client.post<AdminWithdrawalDetail>(`${adminWithdrawalUrl(id)}/redeliver`),

    /** 결제대행 업체에 환급을 요청한다(재인증) */
    refund: (request: RefundCreateRequest) => client.post<AdminRefund>(ADMIN_REFUNDS_URL, request),
    /** 결제대행 업체를 거치지 않고 환급한 사실을 기록한다(재인증) */
    recordManualRefund: (request: ManualRefundCreateRequest) =>
      client.post<AdminRefund>(`${ADMIN_REFUNDS_URL}/manual`, request),
    /** 실패한 환급을 결제대행 업체를 거치지 않고 환급한 사실을 기록한다(재인증). 금액은 `AdminRefund.manualAmountWon`이다 */
    replaceByManual: (id: number, request: ManualReplacementRequest) =>
      client.post<AdminRefund>(`${ADMIN_REFUNDS_URL}/${id}/manual-replacement`, request),
    /** 환급과 별도로 지연배상금을 지급한 사실을 기록한다(재인증). 기록한 뒤에는 변경할 수 없다 */
    recordDelayInterest: (id: number, request: DelayInterestPaymentRequest) =>
      client.post<AdminRefund>(`${ADMIN_REFUNDS_URL}/${id}/delay-interest-payment`, request),
    /** 실패한 환급을 환급하지 않기로 하고 끝낸다(재인증). 되돌릴 수 없고, 법에 따라 돌려주어야 하는 환급은 서버가 거부한다 */
    dismissRefund: (id: number, request: RefundDismissalRequest) =>
      client.post<AdminRefund>(`${ADMIN_REFUNDS_URL}/${id}/dismissal`, request),
    /** 결제대행 업체의 관리 화면에서 한 환급이 이 실패한 환급과 같은 것임을 확인한다(재인증). 업체에는 요청하지 않고, 되돌릴 수 없다 */
    confirmProviderRefund: (id: number) =>
      client.post<AdminRefund>(`${ADMIN_REFUNDS_URL}/${id}/provider-refund-confirmation`),
    correctionOptions: (id: number, options?: RequestOptions) =>
      client.get<CorrectionOptions>(adminRefundCorrectionUrl(id), options),
    /** 법에 따라 돌려주어야 하는 환급의 금액을 정정한다(재인증). 되돌릴 수 없고, 구매자에게 이메일로 알린다 */
    correctRefund: (id: number, request: CorrectionRequest) =>
      client.post<CorrectionResult>(adminRefundCorrectionUrl(id), request),
    /** 실패한 환급을 다시 요청한다(재인증) */
    retryRefund: (id: number) => client.post<AdminRefund>(`${ADMIN_REFUNDS_URL}/${id}/retry`),

    restoreNotice: (options?: RequestOptions) =>
      client.get<RestoreNotice>(REFUND_RESTORE_URL, options),
    /** 복원한 뒤의 확인을 끝낸다. 화면에 표시한 시각을 함께 보내고, 그 사이에 달라졌으면 서버가 거부한다(`restore-hold-changed`) */
    releaseRestoreNotice: (detectedAt: string) =>
      client.post<RestoreNotice>(`${REFUND_RESTORE_URL}/release`, {
        confirmed: true,
        detectedAt,
      } satisfies Schemas['RestoreReleaseRequest']),
    /** 반영하지 못한 환급을 확인해 목록에서 제외한다. 되돌릴 수 없다 */
    confirmUnappliedRefund: (id: number) =>
      client.post<RestoreNotice>(`${REFUND_RESTORE_URL}/unapplied/${id}/confirm`),
  };
}

export type CommerceAdminApi = ReturnType<typeof createCommerceAdminApi>;

export function useCommerceAdminApi(): CommerceAdminApi {
  const { client } = useAuth();
  return useMemo(() => createCommerceAdminApi(client), [client]);
}

/** 주문 선택 대화상자의 한 줄 */
export type OrderCandidate = TargetCandidate;
