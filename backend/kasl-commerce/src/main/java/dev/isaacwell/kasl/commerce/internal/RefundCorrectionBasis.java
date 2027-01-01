package dev.isaacwell.kasl.commerce.internal;

/** 법에 따라 돌려주어야 하는 환급이 실패했을 때 금액을 줄이는 근거. 환급의 이유마다 선택할 수 있는 값이 다르다. */
public enum RefundCorrectionBasis {

    /** 금액을 잘못 입력했거나 환급을 잘못 등록했다. */
    ENTRY_MISTAKE,

    /** 구매자가 상품의 일부를 사용하거나 소비했다(전자상거래법 제18조 제8항). 청약철회의 환급에만 사용한다. */
    PARTIAL_USE,

    /** 구매자가 부담하는 반환 비용을 환급액에서 제외하기로 구매자와 합의했다. 청약철회의 환급에만 사용한다. */
    RETURN_COST_AGREED,

    /** 약관에 따른 처음 배송비. 청약철회의 환급에만 사용한다. */
    INITIAL_SHIPPING,

    /** 그 밖의 이유. 청약철회의 환급에만 사용한다. */
    OTHER,

    /** 공급할 수 없다고 등록했지만 상품을 공급했다. 공급 불가의 환급에만 사용한다. */
    SUPPLIED,

    /** 구매자와 금액을 다시 합의했다. 청약철회 없이 등록한 "계약 내용과 다름"에만 사용한다. */
    AGREED_WITH_BUYER,

    /** 백업에서 복원하기 전에 이미 환급했다. 복원 뒤 업체에서 다른 금액의 환급이 발견되어 끝난 환급에만 사용한다. */
    REFUNDED_BEFORE_RESTORE
}
