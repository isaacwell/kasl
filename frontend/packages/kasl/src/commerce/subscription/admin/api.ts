import { useMemo } from 'react';
import { useAuth } from '../../../admin/auth/AuthProvider.tsx';
import type { ApiClient, RequestOptions } from '../../../api/client.ts';
import type { PageResponse } from '../../../api/types.ts';
import { ADMIN_COMMERCE_URL } from '../../admin/api.ts';
import type { components } from '../../generated/schema.ts';

/* 정기 결제의 관리자 API. 정기 결제를 제공하지 않는 사이트에는 메뉴와 API가 없다 */
type Schemas = components['schemas'];

export type AdminSubscriptionSummary = Schemas['AdminSubscriptionSummary'];
export type AdminSubscriptionDetail = Schemas['AdminSubscriptionDetail'];
export type AdminPriceConsent = Schemas['AdminPriceConsent'];
export type AdminPriceChange = Schemas['AdminPriceChange'];
export type PriceChangeCreateRequest = Schemas['PriceChangeCreateRequest'];
/** 예고할 내용. 확인하기 전에는 대상의 수를 모른다 */
export type PriceChangeDraft = Schemas['PriceChangePreviewRequest'];
/** 예고하기 전에 확인하는 결과. 서버가 예고할 때와 같은 방법으로 계산하며 저장하거나 이메일을 보내지 않는다 */
export type PriceChangePreview = Schemas['PriceChangePreview'];
/** 확인한 뒤 대상의 수가 달라져 서버가 예고하지 않았을 때의 `code` */
export const TARGETS_CHANGED = 'price-change-targets-changed';
/** 복원 뒤의 자동 결제 보류와 확인할 정기 결제의 수 */
export type RestoreHold = Schemas['RestoreHold'];
export type RestoreReview = Schemas['RestoreReview'];
/** 구매자가 금액 변경에 동의하지 않을 때: 지금 금액으로 계속 결제, 더 결제하지 않고 종료 */
export type NoConsentAction = PriceChangeCreateRequest['withoutConsent'];

/**
 * 동의를 요청한 뒤 구매자가 응답할 시간(서버의 `ConsentTiming.RESPONSE_DAYS`). 결제일까지 이만큼 남지 않으면 서버가 예고한 인상을 다음 회차로
 * 옮긴다. 안내에만 사용한다
 */
export const RESPONSE_DAYS = 7;

/** 구매자가 응답할 수 있는 기간(서버의 `ComplianceDefaults.RECURRING_CHANGE_CONSENT_DAYS`). 안내에만 사용하고 날짜는 서버가 정한다 */
export const CONSENT_DAYS = 30;

/** 서버의 메뉴 키(`CommerceFeature.SUBSCRIPTIONS_MENU`) */
export const COMMERCE_SUBSCRIPTIONS_MENU = 'commerce-subscriptions';

/** 관리자 화면의 주소. 점검 알림의 링크가 이 주소로 온다 */
export const COMMERCE_SUBSCRIPTIONS_PATH = '/commerce-subscriptions';
export const COMMERCE_PRICE_CHANGES_PATH = `${COMMERCE_SUBSCRIPTIONS_PATH}/price-changes`;
export const COMMERCE_PRICE_CHANGE_NEW_PATH = `${COMMERCE_PRICE_CHANGES_PATH}/new`;
export const commerceSubscriptionPath = (id: number) => `${COMMERCE_SUBSCRIPTIONS_PATH}/${id}`;

export const ADMIN_SUBSCRIPTIONS_URL = `${ADMIN_COMMERCE_URL}/subscriptions`;
export const ADMIN_PRICE_CHANGES_URL = `${ADMIN_SUBSCRIPTIONS_URL}/price-changes`;
export const RESTORE_HOLD_URL = `${ADMIN_SUBSCRIPTIONS_URL}/restore-hold`;
export const adminSubscriptionUrl = (id: number) => `${ADMIN_SUBSCRIPTIONS_URL}/${id}`;
export const adminPriceChangesUrl = (page: number, size?: number) =>
  `${ADMIN_PRICE_CHANGES_URL}?page=${page}${size === undefined ? '' : `&size=${size}`}`;

/** 목록의 조건(`SubscriptionFilter`). 첫 값이 기본이다 */
export const SUBSCRIPTION_FILTERS = [
  'ALL',
  'ACTIVE',
  'PAYMENT_FAILED',
  'CANCEL_SCHEDULED',
  'ENDED',
  'CONSENT_REQUEST_FAILED',
  'RESTORE_REVIEW',
  'REFUND_CHECK',
] as const;

export function createSubscriptionAdminApi(client: ApiClient) {
  return {
    get: (id: number, options?: RequestOptions) =>
      client.get<AdminSubscriptionDetail>(adminSubscriptionUrl(id), options),
    /**
     * 판매자가 해지한다. 바로 종료하고 이용하지 않은 기간의 금액을 환급한다(재인증). 화면에 표시한 환급액을 함께 보내고, 지금 계산한 금액과 다르면
     * 서버가 해지하지 않는다(`refund-changed`)
     */
    cancel: (id: number, request: Schemas['SellerCancelRequest']) =>
      client.post<AdminSubscriptionDetail>(`${adminSubscriptionUrl(id)}/cancel`, request),
    restoreHold: (options?: RequestOptions) => client.get<RestoreHold>(RESTORE_HOLD_URL, options),
    /** 보류를 해제한다. 화면에 표시한 보류의 시작을 함께 보내고, 그 사이에 달라졌으면 서버가 해제하지 않는다(`restore-hold-changed`) */
    releaseRestoreHold: (detectedAt: string) =>
      client.post<RestoreHold>(`${RESTORE_HOLD_URL}/release`, {
        confirmed: true,
        detectedAt,
      } satisfies Schemas['RestoreReleaseRequest']),
    /** 발견한 결제의 확인을 끝낸다(재인증). 서버가 업체에 조회해 결제가 남아 있으면, 종료하지 않은 정기 결제는 거부하고 종료한 것은 환급 여부의 확인으로 넘긴다 */
    clearRestoreReview: (id: number) =>
      client.post<AdminSubscriptionDetail>(`${adminSubscriptionUrl(id)}/restore-review/clear`),
    /** 환급을 요청하거나(화면에 표시한 금액) 환급할 것이 없음을 확인한다(null). 재인증이 필요하다 */
    checkRefund: (id: number, refundWon: number | null) =>
      client.post<AdminSubscriptionDetail>(
        `${adminSubscriptionUrl(id)}/refund-check`,
        (refundWon === null
          ? { decision: 'CONFIRMED' }
          : { decision: 'REQUESTED', refundWon }) satisfies Schemas['RefundCheckRequest'],
      ),
    /** 개발 환경에서만: 다음 회차를 지금 결제한다 */
    chargeNow: (id: number) =>
      client.post<AdminSubscriptionDetail>(`${adminSubscriptionUrl(id)}/charge-now`),
    /** 개발 환경에서만: 구매자에게 보내는 통지를 지금 발송한다 */
    noticesNow: (id: number) =>
      client.post<AdminSubscriptionDetail>(`${adminSubscriptionUrl(id)}/notices-now`),
    /** 개발 환경에서만: 정기 결제의 날짜를 앞당겨 그만큼 일찍 시작한 것과 같은 상태로 만든다 */
    advanceDates: (id: number, days: number) =>
      client.post<AdminSubscriptionDetail>(`${adminSubscriptionUrl(id)}/advance-dates`, {
        days,
      } satisfies Schemas['DateAdvanceRequest']),
    priceChanges: (page: number, size?: number, options?: RequestOptions) =>
      client.get<PageResponse<AdminPriceChange>>(adminPriceChangesUrl(page, size), options),
    previewPriceChange: (draft: PriceChangeDraft) =>
      client.post<PriceChangePreview>(`${ADMIN_PRICE_CHANGES_URL}/preview`, draft),
    /** 예고한다. 확인한 대상의 수를 함께 보내고, 그 사이에 달라졌으면 서버가 예고하지 않는다 */
    createPriceChange: (draft: PriceChangeDraft, expectedTargets: number) =>
      client.post<AdminPriceChange>(ADMIN_PRICE_CHANGES_URL, {
        ...draft,
        expectedTargets,
      } satisfies PriceChangeCreateRequest),
  };
}

export type SubscriptionAdminApi = ReturnType<typeof createSubscriptionAdminApi>;

export function useSubscriptionAdminApi(): SubscriptionAdminApi {
  const { client } = useAuth();
  return useMemo(() => createSubscriptionAdminApi(client), [client]);
}
