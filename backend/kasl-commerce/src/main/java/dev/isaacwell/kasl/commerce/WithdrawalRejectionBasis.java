package dev.isaacwell.kasl.commerce;

/**
 * 청약철회를 거절하는 근거(전자상거래법 제17조). 주문할 때 선언하고 표시하지 않은 제한({@link WithdrawalTerms})은 근거로 사용할 수 없다. 값이 추가될 수 있다.
 */
public enum WithdrawalRejectionBasis {

    /** 청약철회를 할 수 있는 기간이 지났다(제1항, 제3항). */
    PERIOD_PASSED,

    /** 구매자에게 책임이 있는 사유로 멸실되거나 훼손되었다(제2항 제1호). */
    DAMAGED_BY_BUYER,

    /** 구매자의 사용이나 일부 소비로 가치가 현저히 감소했다(제2항 제2호). */
    USED,

    /** 시간이 지나 다시 판매하기 곤란할 정도로 가치가 현저히 감소했다(제2항 제3호). */
    TIME_PASSED,

    /** 복제할 수 있는 상품의 포장을 훼손했다(제2항 제4호). */
    PACKAGE_OPENED,

    /** 용역이나 디지털 콘텐츠의 제공을 시작했다(제2항 제5호). */
    SUPPLY_STARTED,

    /** 주문에 따라 따로 생산하는 상품이고 회복할 수 없는 중대한 피해가 예상되며, 구매자가 전자문서로 동의했다(제2항 제6호, 시행령 제21조). */
    MADE_TO_ORDER,

    /**
     * 표시·광고나 계약의 내용과 다르다는 신청({@link WithdrawalGround#NOT_AS_AGREED})인데 실제로는 다르지 않다(제3항의 요건에 해당하지 않음). 같은 신청을 제1항의
     * 청약철회로도 받아들일 수 없어야 하므로 그 근거를 함께 지정한다({@link WithdrawalRejection#withOrdinaryBasis}). 제1항의 기간이 지났으면 모듈이 기록한다. 제1항의
     * 청약철회를 할 수 있으면 거절하지 않고 {@link WithdrawalAcceptance#asChangeOfMind}로 수락한다.
     */
    AS_AGREED
}
