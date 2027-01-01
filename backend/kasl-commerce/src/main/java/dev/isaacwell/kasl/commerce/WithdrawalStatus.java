package dev.isaacwell.kasl.commerce;

/**
 * 청약철회의 처리 상태. 값이 추가될 수 있다.
 */
public enum WithdrawalStatus {

    /** 접수했다. 수락하지 않아도 환급 기한은 진행된다. */
    REQUESTED,

    /** 관리자가 수락했다. */
    ACCEPTED,

    /** 관리자가 거절했다. */
    REJECTED,

    /** 구매자가 신청을 취소했다. */
    CANCELLED_BY_BUYER
}
