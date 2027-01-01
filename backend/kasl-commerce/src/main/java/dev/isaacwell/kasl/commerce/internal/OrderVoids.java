package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.VoidCause;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

/**
 * 확인하기 전의 주문을 끝낸다. 사이트의 요청, 대체, 기한 경과, 결제 취소, 회원 탈퇴가 모두 이 클래스를 사용한다. 호출한 쪽의 트랜잭션에서 실행한다.
 */
public class OrderVoids {

    private final OrderStore store;

    private final OrderHandlers handlers;

    private final Clock clock;

    /**
     * @param store
     *            주문
     * @param handlers
     *            모듈과 사이트의 처리
     * @param clock
     *            시계
     */
    public OrderVoids(OrderStore store, OrderHandlers handlers, Clock clock) {
        this.store = store;
        this.handlers = handlers;
        this.clock = clock;
    }

    /**
     * 주문과 결제 시도를 잠그고, 무효로 하거나 대체할 수 있는지 검사한다. 결과를 확인하는 중이거나 결제된 주문은 거부한다.
     */
    public StoredOrder lockVoidable(long orderId) {
        StoredOrder order = store.lock(orderId);
        if (order.status() == OrderStatus.VOID) {
            throw CommerceErrors.conflict("order-already-void");
        }
        if (order.status() != OrderStatus.PENDING) {
            throw CommerceErrors.conflict("order-already-confirmed");
        }
        List<AttemptStatus> attempts = store.lockAttempts(orderId);
        if (attempts.stream()
                .anyMatch(AttemptStatus::checking)) {
            throw CommerceErrors.conflict("payment-checking-change");
        }
        if (attempts.contains(AttemptStatus.PAID)) {
            throw CommerceErrors.conflict("paid-change");
        }
        return order;
    }

    /**
     * 결제하기 전의 주문을 무효로 한다.
     *
     * @param orderId
     *            주문
     * @param cause
     *            종류
     * @param reason
     *            이유
     * @param voidedBy
     *            처리한 사람
     */
    public void voidUnpaid(long orderId, VoidCause cause, String reason, String voidedBy) {
        lockVoidable(orderId);
        close(orderId, cause, reason, voidedBy);
        handlers.voided(orderId);
    }

    /**
     * 결제를 취소해 전액을 환급한 주문이나, 결제하지 못한 정기 결제의 회차 주문을 무효로 한다. 호출하는 쪽이 주문 행을 잠그고 결제의 상태를 확인한 뒤에 호출한다.
     *
     * @param orderId
     *            주문
     * @param cause
     *            종류
     * @param reason
     *            이유
     * @param voidedBy
     *            처리한 사람
     */
    public void voidSettled(long orderId, VoidCause cause, String reason, String voidedBy) {
        if (store.lock(orderId)
                .status() != OrderStatus.PENDING) {
            throw CommerceErrors.conflict("order-already-confirmed");
        }
        close(orderId, cause, reason, voidedBy);
        handlers.voided(orderId);
    }

    /** 열려 있는 결제 시도를 만료시키고 상태를 변경한다. 사이트의 처리는 호출하지 않는다. */
    void close(long orderId, VoidCause cause, String reason, String voidedBy) {
        Instant now = clock.instant();
        store.expireReadyAttempts(orderId, now);
        store.markVoid(orderId, cause, reason, voidedBy, now);
    }
}
