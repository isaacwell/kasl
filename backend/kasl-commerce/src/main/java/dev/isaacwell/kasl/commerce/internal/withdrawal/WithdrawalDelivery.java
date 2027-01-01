package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 접수와 신청 취소를 사이트의 처리에 전달한다. 청약철회는 구매자의 의사표시로 효력이 생기므로(전자상거래법 제17조) 접수를 먼저 커밋하고 전달한다: 사이트의 처리가 실패해도 접수와 환급 기한은 유지되고, 전달만
 * 다시 시도한다. 커밋되는 호출은 한 번이다.
 */
public class WithdrawalDelivery {

    private static final int BATCH = 50;

    private static final Logger log = LoggerFactory.getLogger(WithdrawalDelivery.class);

    private final WithdrawalStore store;

    private final OrderHandlers handlers;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            청약철회
     * @param handlers
     *            사이트의 처리
     * @param auditLog
     *            감사 기록
     * @param transactionManager
     *            전달과 실패의 기록에 각각 사용하는 트랜잭션
     * @param clock
     *            시각
     */
    public WithdrawalDelivery(WithdrawalStore store, OrderHandlers handlers, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.handlers = handlers;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    /**
     * 아직 전달하지 않은 것을 전달한다. 접수를 커밋한 뒤에 호출한다.
     *
     * @return 전달하지 못했으면 {@code false}. 실패는 기록하고 주기 작업이 다시 전달한다
     */
    boolean deliver(long id) {
        try {
            transaction.executeWithoutResult(status -> deliverPending(store.lock(id)));
            return true;
        } catch (RuntimeException e) {
            recordFailure(id, e);
            return false;
        }
    }

    /** 접수와 신청 취소를 이 순서로 전달한다. 호출한 쪽의 트랜잭션에 참여하고, 청약철회는 잠겨 있어야 한다. */
    void deliverPending(StoredWithdrawal withdrawal) {
        Instant now = clock.instant();
        if (withdrawal.delivery()
                .requestNotifiedAt() == null) {
            handlers.site(handler -> handler.withdrawalRequested(withdrawal));
            store.markRequestNotified(withdrawal.id(), now);
        }
        if (withdrawal.status() == WithdrawalStatus.CANCELLED_BY_BUYER && withdrawal.delivery()
                .cancelNotifiedAt() == null) {
            handlers.site(handler -> handler.withdrawalCancelled(withdrawal));
            store.markCancelNotified(withdrawal.id(), now);
        }
    }

    /** 전달하지 못한 것을 간격을 늘려 가며 다시 전달한다. */
    public void retry() {
        store.findUndelivered(clock.instant(), BATCH)
                .forEach(this::deliver);
    }

    private void recordFailure(long id, RuntimeException failure) {
        String error = FailureTexts.of(failure);
        log.error("청약철회를 사이트의 처리에 전달하지 못했습니다. 접수는 유지되고 다시 전달합니다: 청약철회 {}", id, FailureTexts.loggable(failure));
        transaction.executeWithoutResult(status -> {
            store.recordDeliveryFailure(id, error, clock.instant());
            store.find(id)
                    .ifPresent(withdrawal -> auditLog.record(AuditEntry.builder(WithdrawalAuditAction.DELIVERY_FAILED)
                            .actor(AuditActor.system())
                            .target(CommerceAuditAction.ORDER, withdrawal.order()
                                    .id(),
                                    withdrawal.order()
                                            .orderNumber())
                            .detail("withdrawalId", id)
                            .detail("error", error)
                            .build()));
        });
    }
}
