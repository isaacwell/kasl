package dev.isaacwell.kasl.commerce;

/**
 * 주문의 상태를 변경하는 트랜잭션 안에서 실행하는 사이트의 처리. 빈으로 등록한다(여러 개이면 순서대로 모두 호출한다).
 *
 * <p>
 * 사이트의 DB 작업만 한다(이용 권한의 부여, 사이트 테이블의 상태 변경, 후속 작업의 등록). 예외를 던지면 그 상태 변경이 함께 취소되고 모듈이 다시 시도한다. 결제하거나 환급한 사실은 먼저 커밋되어 있어
 * 취소되지 않는다. 다시 시도하면 다시 호출되지만 커밋되는 호출은 한 번이다. 메일이나 다른 서버의 호출은 되돌릴 수 없으므로 여기서 하지 않고, 사이트의 작업 테이블에 등록해 커밋된 뒤에 실행한다.
 *
 * <p>
 * 메소드가 추가될 수 있고 모두 기본 구현이 있다.
 */
public interface OrderTransactionHandler {

    /**
     * 구매자가 확인했고 대금이 있으면 결제도 확인되었다. 정기 결제는 회차마다 호출한다({@link OrderView#cycleNo()}).
     *
     * <p>
     * 진행할 수 있는지를 여기서 다시 확인한다: {@link OrderGuard}를 통과한 뒤에 사이트의 상태가 변경될 수 있고, 통지나 조회로 결제가 확인되는 경로에서는 {@code OrderGuard}를
     * 호출하지 않는다. 진행할 수 없으면 예외를 던진다. 주문은 확인되지 않고 관리자가 다시 처리하거나 결제를 취소한다.
     */
    default void confirmed(OrderView order) {
    }

    /** 확인되지 않고 끝났다. 이유의 종류는 {@link OrderView#voidCause()}다. 대체한 주문이면 {@link OrderView#replacedBy()}가 있다. */
    default void voided(OrderView order) {
    }

    /**
     * 청약철회의 신청을 접수했다. 통지일 뿐 거부할 수 없다: 신청은 이미 커밋되었고 예외를 던지면 전달만 다시 시도한다.
     *
     * <p>
     * 접수와 이 호출 사이에는 간격이 있다. 되돌리기 어려운 작업(배포, 발송)은 실행하기 직전에 {@link Withdrawals#findOpen}으로 확인한다.
     */
    default void withdrawalRequested(WithdrawalView withdrawal) {
    }

    /** 관리자가 청약철회를 수락했다. 예외를 던지면 수락이 취소되고 관리자에게 오류를 표시한다. */
    default void withdrawalAccepted(WithdrawalView withdrawal) {
    }

    /** 관리자가 청약철회를 거절했다. 예외를 던지면 거절이 취소되고 관리자에게 오류를 표시한다. */
    default void withdrawalRejected(WithdrawalView withdrawal) {
    }

    /** 구매자가 청약철회의 신청을 취소했다. 취소는 이미 커밋되었고 예외를 던지면 전달만 다시 시도한다. */
    default void withdrawalCancelled(WithdrawalView withdrawal) {
    }

    /**
     * 확인된 주문의 환급이 끝났다. 확인되지 않은 주문의 결제를 취소한 경우에는 호출하지 않고 {@link #voided}를 호출한다.
     *
     * <p>
     * 환급이 실패한 뒤 관리자가 더 환급하지 않는 것(0원)으로 금액을 정정하면 끝난 환급이 없으므로 호출하지 않는다. 이때 모든 상품이 철회된 주문은 이 호출 없이
     * {@link OrderStatus#CANCELLED}가 될 수 있다. 청약철회에 따른 처리는 {@link #withdrawalAccepted}에서 한다.
     *
     * <p>
     * 업체의 관리 화면에서 한 환급({@link RefundOrigin#PROVIDER_SIDE}) 한 건을 여러 환급에 나누어 기록하면 나눈 환급마다 호출한다. 번호와 금액이 서로 다르고 합계가 업체에서
     * 환급한 금액이므로 중복 호출이 아니다. 환급의 중복은 시각이나 이유가 아니라 {@link RefundView#id()}로 판단한다.
     */
    default void refunded(RefundView refund) {
    }

    /** 정기 결제가 종료되었다. */
    default void subscriptionEnded(SubscriptionView subscription) {
    }
}
