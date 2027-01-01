package dev.isaacwell.kasl.commerce;

/**
 * 정기 결제의 금액 인상에 구매자가 동의하지 않을 때의 처리(전자상거래법 제13조 제6항). 어느 쪽이든 인상된 금액으로 결제하지 않는다. 값이 추가될 수 있다.
 */
public enum NoConsentAction {

    /** 결제한 기간이 끝날 때 정기 결제를 종료한다. */
    END,

    /** 종전 금액으로 계속 결제한다. */
    KEEP_PRICE
}
