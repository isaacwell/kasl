package dev.isaacwell.kasl.commerce.mock.internal;

/** 다음 환급 한 번의 결과. */
public enum NextRefund {

    /** 정상 처리. */
    NORMAL,

    /** 거절. */
    REJECTED,

    /** 처리하고 응답을 보내지 않는다. */
    LOST
}
