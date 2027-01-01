package dev.isaacwell.kasl.commerce.payment;

/**
 * 결제에 필요해 업체에 넘기는 구매자의 항목. 구현이 선언하면 개인정보 처리방침의 제공 항목에 기재된다. 값이 추가될 수 있다.
 */
public enum BuyerField {

    /** 이름. */
    NAME,

    /** 전자우편주소. */
    EMAIL,

    /** 전화번호. */
    PHONE
}
