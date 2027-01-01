package dev.isaacwell.kasl.commerce;

/**
 * 주문 전체의 청약철회를 수락하면서 남은 결제 금액보다 적게 환급하는 근거. 위약금이나 손해배상은 근거가 될 수 없다(전자상거래법 제18조 제9항). 값이 추가될 수 있다.
 */
public enum RefundShortfallBasis {

    /** 일부를 사용하거나 소비했다(제18조 제8항). */
    PARTIAL_USE,

    /** 구매자가 부담하는 반환 비용을 환급액에서 제외하기로 구매자와 합의했다. */
    RETURN_COST_AGREED,

    /** 약관에 따른 처음 배송비. */
    INITIAL_SHIPPING,

    /** 그 밖의 이유. 직접 입력한다. */
    OTHER
}
