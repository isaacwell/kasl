package dev.isaacwell.kasl.commerce;

/**
 * 주문의 배송비, 그 밖의 비용, 할인. 모듈이 만든다. 접근자가 추가될 수 있다.
 */
public interface OrderChargeView {

    /** 종류. */
    OrderChargeKind kind();

    /** 이름의 문구 키. */
    String labelKey();

    /** 금액(원). 할인도 양수다. */
    long amountWon();
}
