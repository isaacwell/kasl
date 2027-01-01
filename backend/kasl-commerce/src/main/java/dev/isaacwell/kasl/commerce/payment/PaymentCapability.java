package dev.isaacwell.kasl.commerce.payment;

/**
 * 구현이 선언하는 기능. 모듈의 동작을 변경하는 것만 있다. 선언하지 않은 구현은 그 기능이 없는 것으로 다룬다. 값이 추가될 수 있다.
 */
public enum PaymentCapability {

    /** 결제 금액의 일부만 환급할 수 있다. 없으면 일부 환급은 업체를 거치지 않고 환급한 뒤 기록한다. */
    PARTIAL_REFUND,

    /**
     * 구매자가 결제창에서 돌아오기 전에 대금이 확정된다. 없으면 돌아온 뒤 {@link PaymentProvider#complete}로 확정된다. 선언하면
     * {@link #INQUIRE_BY_ATTEMPT_REF}도 선언해야 한다.
     */
    CAPTURED_BEFORE_RETURN,

    /** 업체의 결제 번호를 몰라도 참조 번호로 조회할 수 있다. 정기 결제를 제공하는 구현에는 필수다. */
    INQUIRE_BY_ATTEMPT_REF,

    /**
     * 결제 수단의 등록 창이 상품 이름, 금액, 주기를 구매자에게 표시한다. 선언하면 정기 결제의 금액 인상에 동의한 구매자가 이 창에서 변경된 금액을 확인하고 결제 수단을 다시 등록한다. 선언하지 않으면
     * 모듈의 동의 화면으로 동의를 받고 다시 등록을 요구하지 않는다.
     */
    ENROLLMENT_SHOWS_TERMS
}
