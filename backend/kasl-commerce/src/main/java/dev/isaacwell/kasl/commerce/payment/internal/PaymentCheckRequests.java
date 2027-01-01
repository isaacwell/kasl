package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.commerce.payment.PaymentChecks;
import dev.isaacwell.kasl.commerce.payment.PaymentHint;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 업체의 통지로 결제를 다시 확인하게 한다. 통지의 트랜잭션에서는 조회할 시각만 변경하고 다른 행을 잠그지 않는다.
 */
public class PaymentCheckRequests implements PaymentChecks {

    private static final String NOTICE = "commerce-payment-notice";

    private static final Duration AUDIT_INTERVAL = Duration.ofDays(1);

    private static final Logger log = LoggerFactory.getLogger(PaymentCheckRequests.class);

    private final AttemptStore attempts;

    private final PaymentExecution execution;

    private final PaymentTasks tasks;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param attempts
     *            결제 시도
     * @param execution
     *            조회
     * @param tasks
     *            커밋한 뒤의 실행
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public PaymentCheckRequests(AttemptStore attempts, PaymentExecution execution, PaymentTasks tasks,
            AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        this.attempts = attempts;
        this.execution = execution;
        this.tasks = tasks;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public void request(String providerKey, PaymentHint hint) {
        transaction.executeWithoutResult(status -> {
            List<Long> found = attempts.requestCheck(providerKey, hint, clock.instant());
            if (found.isEmpty()) {
                recordUnmatched(providerKey, hint);
            }
            found.forEach(id -> tasks.afterCommit(() -> execution.reconcile(id)));
        });
    }

    /** 다른 시스템의 결제이거나 기록을 잃은 결제다. 어느 쪽인지 알 수 없으므로 취소하지 않고 사람에게 알린다. 같은 번호는 하루에 한 번만 남긴다. */
    private void recordUnmatched(String providerKey, PaymentHint hint) {
        String number = hint.attemptRef() == null ? hint.providerPaymentId() : hint.attemptRef();
        Instant now = clock.instant();
        boolean recorded = auditLog.count(AuditLogQuery.builder()
                .action(PaymentAuditAction.UNMATCHED_NOTICE)
                .target(NOTICE, number)
                .between(now.minus(AUDIT_INTERVAL), null)
                .build()) > 0;
        if (recorded) {
            return;
        }
        log.error("일치하는 결제가 없는 통지를 받았습니다. 결제대행 업체의 관리 화면에서 확인하세요: 구현 {}, 번호 {}", providerKey, number);
        auditLog.record(AuditEntry.builder(PaymentAuditAction.UNMATCHED_NOTICE)
                .actor(AuditActor.system())
                .target(NOTICE, number)
                .detail("provider", providerKey)
                .build());
    }
}
