package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderGuard;
import dev.isaacwell.kasl.commerce.OrderGuardContext;
import dev.isaacwell.kasl.commerce.OrderGuardResult;
import dev.isaacwell.kasl.commerce.OrderGuardStage;
import dev.isaacwell.kasl.commerce.OrderView;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 결제 전 사이트의 확인({@link OrderGuard})을 호출한다.
 *
 * <p>
 * 모듈의 행을 잠그지 않은 별도의 읽기 전용 트랜잭션에서 제한 시간을 두고 호출한다: 사이트의 코드가 느려도 주문의 잠금이 유지되지 않는다. 예외, 제한 시간 초과, 쓰기 시도는 모두 거부로 처리한다. 결제를
 * 승인하기 전이라 진행하지 않는 쪽이 안전하다.
 */
public class OrderGuards {

    /** 사이트의 확인을 기다리는 시간(초). */
    static final int TIMEOUT_SECONDS = 5;

    /** 같은 주문의 실패를 관리자에게 다시 알리는 간격. */
    private static final Duration ALERT_INTERVAL = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(OrderGuards.class);

    /** 지금 스레드가 사이트의 확인을 실행하는 중인지. */
    private static final ThreadLocal<Boolean> CHECKING = ThreadLocal.withInitial(() -> false);

    private final Supplier<List<OrderGuard>> guards;

    private final OrderStore store;

    private final AuditLog auditLog;

    private final TransactionTemplate readOnly;

    private final TransactionTemplate record;

    private final Clock clock;

    /**
     * @param guards
     *            사이트의 확인. 순서대로 호출하고 첫 거부에서 멈춘다
     * @param store
     *            주문
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public OrderGuards(Supplier<List<OrderGuard>> guards, OrderStore store, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.guards = guards;
        this.store = store;
        this.auditLog = auditLog;
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.readOnly.setReadOnly(true);
        this.readOnly.setTimeout(TIMEOUT_SECONDS);
        this.record = new TransactionTemplate(transactionManager);
        this.record.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * 확인의 결과.
     *
     * @param refused
     *            거부했는지
     * @param messageKey
     *            거부한 이유의 문구 키. 진행하면 빈 글이다
     * @param arguments
     *            문구의 인자
     * @param failed
     *            사이트가 거부한 것이 아니라 확인이 끝나지 못한 것인지
     */
    public record Outcome(boolean refused, String messageKey, List<Object> arguments, boolean failed) {

        private static final Outcome PROCEED = new Outcome(false, "", List.of(), false);

        private static final Outcome FAILED = new Outcome(true, "kasl.commerce.error.guard-failed", List.of(), true);
    }

    /**
     * 사이트의 확인을 호출한다. 결제를 진행하지 않는 이유는 결과로 돌려준다.
     *
     * @param orderId
     *            주문
     * @param stage
     *            단계
     */
    public Outcome check(long orderId, OrderGuardStage stage) {
        List<OrderGuard> all = guards.get();
        if (all.isEmpty()) {
            return Outcome.PROCEED;
        }
        long startedAt = System.nanoTime();
        try {
            Outcome outcome = readOnly.execute(status -> call(all, orderId, stage));
            if (System.nanoTime() - startedAt > Duration.ofSeconds(TIMEOUT_SECONDS)
                    .toNanos()) {
                throw new IllegalStateException("결제 전 사이트의 확인(OrderGuard)이 " + TIMEOUT_SECONDS + "초 안에 끝나지 않았습니다");
            }
            record.executeWithoutResult(status -> store.clearGuardFailure(orderId));
            return outcome == null ? Outcome.PROCEED : outcome;
        } catch (RuntimeException | StackOverflowError e) {
            recordFailure(orderId, e);
            return Outcome.FAILED;
        }
    }

    /** 확인하는 중에 주문을 변경하는 메소드를 호출했으면 거부한다. 확인은 읽기만 한다. */
    static void requireNotChecking() {
        if (Boolean.TRUE.equals(CHECKING.get())) {
            throw new IllegalStateException(
                    "OrderGuard 안에서는 주문을 만들거나 변경할 수 없습니다. 거부하려면 OrderGuardResult.refuse를 반환하세요");
        }
    }

    private Outcome call(List<OrderGuard> all, long orderId, OrderGuardStage stage) {
        Context context = new Context(store.require(orderId), stage);
        CHECKING.set(true);
        try {
            for (OrderGuard guard : all) {
                OrderGuardResult result = guard.check(context);
                String messageKey = result.messageKey();
                if (messageKey != null) {
                    return new Outcome(true, messageKey, result.arguments(), false);
                }
            }
            return Outcome.PROCEED;
        } finally {
            CHECKING.remove();
        }
    }

    private void recordFailure(long orderId, Throwable failure) {
        String error = FailureTexts.of(failure);
        log.warn("결제 전 사이트의 확인(OrderGuard)이 끝나지 못해 결제를 진행하지 않았습니다: 주문 {}, {}", orderId, error);
        Instant now = clock.instant();
        record.executeWithoutResult(status -> {
            if (store.recordGuardFailure(orderId, error, now, now.minus(ALERT_INTERVAL))) {
                auditLog.record(AuditEntry.builder(CommerceAuditAction.GUARD_FAILED)
                        .actor(AuditActor.system())
                        .target(CommerceAuditAction.ORDER, orderId)
                        .detail("error", error)
                        .build());
            }
        });
    }

    /** 사이트에 넘기는 값. */
    private record Context(OrderView order, OrderGuardStage stage) implements OrderGuardContext {
    }
}
