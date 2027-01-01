package dev.isaacwell.kasl.commerce.payment;

/**
 * 결제를 시작한 방법. 방법마다 업체의 계정과 키가 다르면 구현이 이 값으로 계정을 선택한다. 값이 추가될 수 있다.
 */
public enum PaymentOrigin {

    /** 구매자가 결제창에서 결제했다. */
    CHECKOUT,

    /** 저장한 결제 수단으로 서버가 요청했다. */
    RECURRING
}
