package dev.isaacwell.kasl.commerce;

/**
 * 환급의 상태. 값이 추가될 수 있다.
 */
public enum RefundStatus {

    /** 등록했고 업체에 요청하는 중이다. */
    REQUESTED,

    /** 환급했다. */
    SUCCEEDED,

    /** 환급하지 못했다. 다시 요청하거나 업체를 거치지 않고 환급한 뒤 기록한다. */
    FAILED,

    /** 업체의 결과를 알 수 없어 조회하고 있다. */
    UNKNOWN
}
