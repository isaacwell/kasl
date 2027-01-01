package dev.isaacwell.kasl.commerce;

/**
 * 청약철회를 제한할 수 있는 상품의 상태(전자상거래법 제17조 제2항 제2호부터 제4호까지). 값이 추가될 수 있다.
 */
public enum WithdrawalLimit {

    /** 구매자가 사용하거나 일부를 소비해 가치가 현저히 감소한 경우(제2호). */
    USED,

    /** 시간이 지나 다시 판매하기 곤란할 정도로 가치가 현저히 감소한 경우(제3호). */
    TIME_PASSED,

    /** 복제할 수 있는 상품의 포장을 훼손한 경우(제4호). */
    PACKAGE_OPENED
}
