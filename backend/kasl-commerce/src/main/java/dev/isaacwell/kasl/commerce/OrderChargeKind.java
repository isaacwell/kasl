package dev.isaacwell.kasl.commerce;

/**
 * 상품 말고 총금액에 반영하는 금액의 종류. 값이 추가될 수 있다.
 */
public enum OrderChargeKind {

    /** 배송비. */
    SHIPPING,

    /** 그 밖의 비용. */
    EXTRA,

    /** 할인. 총금액에서 뺀다. */
    DISCOUNT
}
