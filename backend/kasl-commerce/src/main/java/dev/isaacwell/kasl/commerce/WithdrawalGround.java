package dev.isaacwell.kasl.commerce;

/**
 * 청약철회의 이유. 반환 비용을 누가 부담하는지와 기간이 이 구분에 따라 다르다. 값이 추가될 수 있다.
 */
public enum WithdrawalGround {

    /** 단순 변심(전자상거래법 제17조 제1항). 반환 비용은 구매자가 부담한다(제18조 제9항). */
    CHANGE_OF_MIND,

    /** 표시·광고나 계약의 내용과 다름(제17조 제3항). 반환 비용은 판매자가 부담한다(제18조 제10항). */
    NOT_AS_AGREED
}
