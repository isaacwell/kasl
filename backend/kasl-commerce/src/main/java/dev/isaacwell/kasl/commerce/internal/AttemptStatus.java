package dev.isaacwell.kasl.commerce.internal;

/**
 * 결제 시도의 상태({@code commerce_payment.status}).
 */
public enum AttemptStatus {

    /** 결제창으로 이동했거나 이동하는 중. */
    READY,

    /** 업체에 확정을 요청함. */
    CONFIRMING,

    /** 결제됨. */
    PAID,

    /** 결제되지 않음. */
    FAILED,

    /** 결과를 알 수 없어 업체에 조회하는 중. */
    UNKNOWN,

    /** 주문이 대체되거나 무효가 되어 만료됨. */
    EXPIRED;

    /** 결제의 결과를 확인하는 중인지. 이 동안에는 주문을 대체하거나 무효로 할 수 없다. */
    public boolean checking() {
        return this == CONFIRMING || this == UNKNOWN;
    }
}
