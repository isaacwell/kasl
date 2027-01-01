package dev.isaacwell.kasl.commerce;

/**
 * 청약철회를 받은 방법. 화면 밖에서 받은 신청은 관리자가 등록한다. 값이 추가될 수 있다.
 */
public enum WithdrawalChannel {

    /** 사이트의 화면. */
    SCREEN,

    /** 전자우편. */
    EMAIL,

    /** 우편. */
    POST,

    /** 전화. */
    PHONE,

    /** 그 밖의 방법. */
    OTHER
}
