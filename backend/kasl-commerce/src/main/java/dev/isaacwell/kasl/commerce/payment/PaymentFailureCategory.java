package dev.isaacwell.kasl.commerce.payment;

/**
 * 결제되지 않은 이유의 종류. 구매자에게 표시할 안내를 정할 때 사용한다. 값이 추가될 수 있다.
 */
public enum PaymentFailureCategory {

    /** 카드사나 업체가 거절했다. 다른 결제 수단으로 다시 결제할 수 있다. */
    REJECTED,

    /** 구매자가 취소했다. */
    BUYER_CANCELLED,

    /** 결제창이나 인증의 유효 시간이 지났다. */
    WINDOW_EXPIRED,

    /** 업체의 장애. 잠시 뒤에 다시 결제할 수 있다. */
    PROVIDER_ERROR,

    /** 그 밖의 이유. */
    OTHER
}
