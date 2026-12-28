package dev.isaacwell.kasl.sales.internal;

/** 구매안전서비스(전자상거래법 제13조 ② 10호, 제24조 ②)의 가입 상태. 배송하는 물건을 파는 사이트만 선택한다. */
public enum PurchaseSafety {

    /** 결제대금예치에 가입했다. 제공 사업자의 전자금융업 등록번호를 함께 표시한다. */
    DEPOSIT,

    /** 소비자피해보상보험이나 공제조합에 가입했다. */
    INSURANCE,

    /** 가입 대상이 아니다(같은 조 ③: 신용카드로만 대금을 받는 거래 등). */
    NOT_APPLICABLE
}
