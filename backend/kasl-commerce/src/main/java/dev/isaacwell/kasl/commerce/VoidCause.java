package dev.isaacwell.kasl.commerce;

/**
 * 주문이 확인되기 전에 끝난 이유의 종류. 값이 추가될 수 있다.
 */
public enum VoidCause {

    /** 사이트의 코드나 관리자가 무효로 했다({@link Orders#voidPending}). */
    BY_SITE,

    /** 새 주문으로 대체했다({@link Orders#replace}). */
    REPLACED,

    /** 구매자의 확인·결제를 기다리는 기한이 지났다. */
    EXPIRED,

    /** 결제는 되었지만 주문을 처리하지 못해 관리자가 결제를 취소했다. 결제한 금액과 환급한 금액이 같다. */
    PAYMENT_CANCELLED,

    /** 정기 결제의 회차를 결제하지 못했다. */
    PAYMENT_FAILED,

    /** 구매자가 확인하기 전에 탈퇴했다. */
    BUYER_LEFT
}
