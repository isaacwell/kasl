package dev.isaacwell.kasl.commerce;

/**
 * 정기 결제의 상태. 값이 추가될 수 있다.
 */
public enum SubscriptionStatus {

    /** 이용 중이다. */
    ACTIVE,

    /** 이번 회차를 결제하지 못해 다시 시도하고 있다. */
    PAYMENT_FAILED,

    /** 결제한 기간이 끝날 때 종료하기로 했다. 더 결제하지 않는다. */
    CANCEL_SCHEDULED,

    /** 종료되었다. */
    ENDED
}
