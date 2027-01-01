package dev.isaacwell.kasl.commerce;

/**
 * 정기 결제를 해지하는 방법. {@code kasl.legal.sales.recurring}이 {@code prorated-refund}이면 {@link #IMMEDIATE_REFUND}만 받는다. 값이 추가될
 * 수 있다.
 */
public enum CancellationChoice {

    /** 결제한 기간이 끝날 때 종료한다. 환급하지 않는다. */
    PERIOD_END,

    /** 바로 종료하고 이용하지 않은 기간의 금액을 환급한다. */
    IMMEDIATE_REFUND
}
