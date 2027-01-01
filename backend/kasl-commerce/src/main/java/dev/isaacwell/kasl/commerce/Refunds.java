package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 확인된 주문의 환급. 호출하는 사람의 권한은 확인하지 않으므로 사이트의 컨트롤러가 먼저 확인한다.
 */
public interface Refunds {

    /**
     * 전액이나 일부를 환급한다. 호출한 쪽의 트랜잭션에 참여해 환급을 등록하고, 커밋된 뒤에 업체에 요청한다. 그래서 돌려준 값의 상태는 {@link RefundStatus#REQUESTED}이고 결과는
     * {@link OrderTransactionHandler#refunded}로 전달된다.
     *
     * @throws ConflictException
     *             누적 환급액이 결제 금액을 넘거나 처리하는 중인 환급이 있을 때
     */
    RefundView refund(RefundRequest request);

    /**
     * 업체를 거치지 않고 환급한 사실을 기록한다. 결제마다의 누적 환급액에 포함된다.
     *
     * @throws ConflictException
     *             누적 환급액이 결제 금액을 넘거나 처리하는 중인 환급이 있을 때
     */
    RefundView recordManual(ManualRefund refund);
}
