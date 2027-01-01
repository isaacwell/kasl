package dev.isaacwell.kasl.commerce;

/**
 * {@link OrderGuard}를 호출하는 단계. 값이 추가될 수 있다.
 */
public enum OrderGuardStage {

    /** 구매자가 주문 확인 화면에서 "결제"나 "주문 확정"을 누른 때(0원 주문 포함). */
    CONFIRM,

    /** 결제창에서 돌아온 뒤 업체에 결제 승인을 요청하기 직전(정기 결제의 첫 결제 포함). */
    PAYMENT_APPROVAL
}
