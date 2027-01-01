package dev.isaacwell.kasl.commerce;

/**
 * 환급하는 이유의 종류. 값이 추가될 수 있다.
 */
public enum RefundReason {

    /** 청약철회를 수락했다. */
    WITHDRAWAL,

    /** 표시·광고나 계약의 내용과 달랐다. */
    MISMATCH,

    /** 공급할 수 없게 되었다. 대금을 받은 날부터 3영업일 안에 환급한다(전자상거래법 제15조 제2항). */
    SUPPLY_IMPOSSIBLE,

    /** 미성년자가 법정대리인의 동의 없이 한 계약을 취소했다(민법 제5조). */
    MINOR_CANCEL,

    /** 구매자와 합의했다. */
    AGREEMENT,

    /** 인정하지 않는 결제(무효가 된 주문, 금액 불일치, 중복)를 자동으로 취소했다. */
    AUTO_CANCEL,

    /** 결제는 되었지만 주문을 처리하지 못해 관리자가 취소했다. */
    PAYMENT_CANCEL,

    /** 정기 결제를 바로 종료하고 이용하지 않은 기간의 금액을 환급했다. */
    SUBSCRIPTION_CANCEL,

    /** 그 밖의 이유. */
    OTHER
}
