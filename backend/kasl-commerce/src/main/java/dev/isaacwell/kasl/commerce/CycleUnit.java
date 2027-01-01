package dev.isaacwell.kasl.commerce;

/**
 * 정기 결제 주기의 단위. 1개월보다 짧은 주기는 지원하지 않는다. 값이 추가될 수 있다.
 */
public enum CycleUnit {

    /** 월. */
    MONTH,

    /** 연. */
    YEAR
}
