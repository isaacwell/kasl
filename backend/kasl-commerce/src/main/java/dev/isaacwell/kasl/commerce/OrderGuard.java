package dev.isaacwell.kasl.commerce;

/**
 * 구매자가 확인·결제를 시작할 때와, 결제 승인을 요청하기 직전에 사이트가 주문을 다시 확인한다. 빈으로 등록한다(여러 개이면 순서대로 호출하고 첫 거부에서 멈춘다).
 *
 * <p>
 * 조회만 한다: 제한 시간이 있는 읽기 전용 트랜잭션에서 호출되고, 같은 주문에 여러 번 호출될 수 있다. 예외를 던지거나 제한 시간을 넘기면 거부로 처리하고 관리자에게 알린다. 세션이 없는 요청(결제창에서
 * 돌아온 요청)에서도 호출되므로 로그인한 사용자가 아니라 {@code context.order().memberId()}로 판단한다. 여기서 그 주문의 {@link Orders#replace}와
 * {@link Orders#voidPending}을 호출할 수 없다.
 *
 * <p>
 * 확인한 직후에 사이트의 상태가 변경될 수 있고, 결제창에서 바로 대금이 확정되는 업체나 통지·조회로 결제가 확인되는 경로, 정기 결제의 두 번째 회차부터는
 * {@link OrderGuardStage#PAYMENT_APPROVAL}을 호출하지 않는다. 그래서 이 확인에 의존하지 않고 {@link OrderTransactionHandler#confirmed}에서 다시
 * 확인한다.
 */
@FunctionalInterface
public interface OrderGuard {

    /** 주문을 진행할 수 있는지 확인한다. */
    OrderGuardResult check(OrderGuardContext context);
}
