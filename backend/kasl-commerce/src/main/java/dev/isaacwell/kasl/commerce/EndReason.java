package dev.isaacwell.kasl.commerce;

/**
 * 정기 결제가 종료된 이유. 값이 추가될 수 있다.
 */
public enum EndReason {

    /** 구매자가 결제한 기간이 끝날 때 종료하기로 했다. */
    BUYER_PERIOD_END,

    /** 구매자가 바로 종료하고 환급받았다. */
    BUYER_REFUND,

    /** 판매자가 해지했다. */
    SELLER,

    /** 결제하지 못했다. */
    PAYMENT_FAILED,

    /** 금액 인상에 구매자가 동의하지 않았다. */
    NO_CONSENT,

    /** 회원이 탈퇴했다. */
    MEMBER_LEFT,

    /** 지금 회차의 청약철회를 수락했다. */
    WITHDRAWAL
}
