package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.VoidCause;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 주문의 확인을 끝내는 유일한 경로. 결제의 사실(결제 행의 {@code PAID})은 앞서 커밋되어 있고, 여기서는 주문 행을 잠근 한 트랜잭션에서 주문을 확인한 상태로 변경하고 모듈과 사이트의 처리를
 * 호출한다.
 *
 * <p>
 * 여러 곳에서 동시에 호출해도 주문의 상태를 잠금 안에서 검사하므로 사이트의 처리가 커밋되는 것은 한 번이다. 처리가 실패하면 주문은 {@code PENDING}으로 남고 실패를 기록한다. 결제는 취소하지
 * 않는다.
 */
public class OrderCompletion {

    private static final int BATCH = 50;

    private static final Logger log = LoggerFactory.getLogger(OrderCompletion.class);

    private final OrderStore store;

    private final OrderHandlers handlers;

    private final OrderVoids voids;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            주문
     * @param handlers
     *            모듈과 사이트의 처리
     * @param voids
     *            확인 전 주문의 종료
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public OrderCompletion(OrderStore store, OrderHandlers handlers, OrderVoids voids, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.handlers = handlers;
        this.voids = voids;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        // 처리의 실패를 이 안에서 되돌리고 기록하므로 호출한 쪽의 트랜잭션에 참여하지 않는다
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /** 처리의 결과. */
    public enum Result {

        /** 이번 호출이 주문을 확인했다. */
        CONFIRMED,

        /** 이미 확인된 주문이다. */
        ALREADY_CONFIRMED,

        /** 확인할 수 없는 주문이다: 무효이거나, 환급하지 않은 결제가 없다. */
        NOT_CONFIRMABLE,

        /** 모듈이나 사이트의 처리가 실패해 주문이 확인 전으로 남았다. 주기 작업이 다시 처리한다. */
        FAILED
    }

    /**
     * 결제된 주문을 확인한다. 결제의 사실을 커밋한 뒤, 트랜잭션 밖에서 호출한다. 처리가 실패하면 예외 대신 {@link Result#FAILED}를 돌려준다.
     *
     * <p>
     * 호출한 스레드가 아닌 스레드에서 처리한다: 결제창에서 돌아온 요청과 업체의 통지는 누구에게나 나가는 응답을 만드는 범위에서 실행되어 회원만 보는 글의 테이블을 읽지 못하는데, 사이트의 처리는 그 응답과
     * 관계가 없고 주기 작업에서도 똑같이 실행되어야 한다. 호출한 쪽에는 결과의 종류만 돌려준다.
     *
     * @param orderId
     *            주문
     * @throws IllegalStateException
     *             트랜잭션 안에서 호출했을 때. 결제의 사실이 아직 커밋되지 않았다
     */
    public Result completePaid(long orderId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("결제된 주문의 확인은 결제를 커밋한 뒤 트랜잭션 밖에서 호출합니다: 주문 " + orderId);
        }
        return CompletableFuture.supplyAsync(() -> attempt(orderId, List.of(), false),
                task -> Thread.ofVirtual()
                        .start(task))
                .join();
    }

    /**
     * 결제할 금액이 없는 주문을 확인한다. 구매자가 확인한 항목을 같은 트랜잭션에서 기록하므로 처리가 실패하면 확인 기록도 남지 않는다.
     *
     * @param orderId
     *            주문
     * @param confirmed
     *            구매자가 확인한 항목. 구매자의 확인이 이미 기록되어 있으면 비어 있다
     */
    public Result completeFree(long orderId, List<OrderNotices.Notice> confirmed) {
        return attempt(orderId, confirmed, true);
    }

    private Result attempt(long orderId, List<OrderNotices.Notice> confirmed, boolean free) {
        try {
            Result result = transaction.execute(status -> complete(orderId, confirmed, free));
            return result == null ? Result.FAILED : result;
        } catch (RuntimeException e) {
            recordFailure(orderId, e);
            return Result.FAILED;
        }
    }

    private Result complete(long orderId, List<OrderNotices.Notice> confirmed, boolean free) {
        StoredOrder order = store.lock(orderId);
        if (order.status() == OrderStatus.VOID) {
            return Result.NOT_CONFIRMABLE;
        }
        if (order.status() != OrderStatus.PENDING) {
            return Result.ALREADY_CONFIRMED;
        }
        if (free ? order.totalWon() != 0 : !store.hasSettledPayment(orderId)) {
            return Result.NOT_CONFIRMABLE;
        }
        Instant now = clock.instant();
        store.recordConfirmations(orderId, confirmed, now);
        store.markConfirmed(orderId, now);
        handlers.confirmed(orderId);
        return Result.CONFIRMED;
    }

    /** 결제되었지만 확인하지 않은 주문을 처리한다: 결제를 기록한 직후 서버가 종료되었거나 사이트의 처리가 실패한 주문이다. */
    public void retryPaidOrders() {
        store.findPaidPending(clock.instant(), BATCH)
                .forEach(this::completePaid);
    }

    /** 결제 기한이 지난 주문을 무효로 한다. 한 주문의 처리가 실패해도 나머지를 계속 처리한다. */
    public void expireOverdueOrders() {
        for (long orderId : store.findPayableExpired(clock.instant(), BATCH)) {
            try {
                transaction.executeWithoutResult(status -> expire(orderId));
            } catch (RuntimeException e) {
                recordFailure(orderId, e);
            }
        }
    }

    private void expire(long orderId) {
        StoredOrder order = store.lock(orderId);
        Instant until = order.payableUntilOrNull();
        boolean paying = store.lockAttempts(orderId)
                .stream()
                .anyMatch(attempt -> attempt.checking() || attempt == AttemptStatus.PAID);
        if (order.status() != OrderStatus.PENDING || until == null || paying) {
            return;
        }
        voids.voidUnpaid(orderId, VoidCause.EXPIRED, "결제 기한이 지남", "system");
    }

    private void recordFailure(long orderId, RuntimeException failure) {
        String error = FailureTexts.of(failure);
        log.error("주문의 처리가 실패했습니다. 주문은 확인 전으로 남고 다시 처리합니다: 주문 {}", orderId, FailureTexts.loggable(failure));
        transaction.executeWithoutResult(status -> {
            store.recordFollowupFailure(orderId, error, clock.instant());
            auditLog.record(AuditEntry.builder(CommerceAuditAction.FOLLOWUP_FAILED)
                    .actor(AuditActor.system())
                    .target(CommerceAuditAction.ORDER, orderId)
                    .detail("error", error)
                    .build());
        });
    }
}
