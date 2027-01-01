package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.refund.RefundLedger;
import dev.isaacwell.kasl.commerce.payment.PaymentFailure;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.core.NotFoundException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 업체가 알려 준 결제의 상태를 기록에 반영하는 유일한 경로. 확정의 응답, 복귀, 통지, 주기 작업이 모두 이 클래스를 사용하므로 순서가 바뀌거나 여러 번 반영해도 결과가 같다.
 *
 * <p>
 * 주문이 확인 전이고 시도가 진행 중이며 참조 번호와 금액이 모두 같을 때만 결제로 인정한다. 그 밖에 발견된 결제는 전액을 자동으로 취소한다.
 */
public class PaymentReconciler {

    /** 업체의 응답이 이 시도의 결제가 아니다. */
    private static final String DUPLICATE = "duplicate";

    static final String MISMATCH = "mismatch";

    private static final Logger log = LoggerFactory.getLogger(PaymentReconciler.class);

    private final AttemptStore attempts;

    private final OrderStore orders;

    private final RefundLedger refunds;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param attempts
     *            결제 시도
     * @param orders
     *            주문
     * @param refunds
     *            환급의 기록
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public PaymentReconciler(AttemptStore attempts, OrderStore orders, RefundLedger refunds, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.attempts = attempts;
        this.orders = orders;
        this.refunds = refunds;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 반영의 결과. 이어서 할 일은 커밋한 뒤에 처리한다.
     *
     * @param orderId
     *            주문
     * @param status
     *            반영한 뒤의 상태
     * @param settled
     *            이 주문의 결제로 인정되어 있는지. 주문의 확인을 이어서 진행한다
     * @param refunds
     *            요청하거나 반영할 환급
     */
    public record Result(long orderId, AttemptStatus status, boolean settled, RefundLedger.Followups refunds) {
    }

    /**
     * 업체의 응답을 반영한다.
     *
     * @param paymentId
     *            시도
     * @param report
     *            응답
     * @param askedAt
     *            업체에 요청하기 직전의 시각. 대금이 확정될 수 없게 된 뒤에 조회한 결과만 "결제 없음"의 근거가 된다
     */
    public Result apply(long paymentId, PaymentReport report, Instant askedAt) {
        long orderId = attempts.require(paymentId)
                .orderId();
        Result result = transaction.execute(status -> applyLocked(orderId, paymentId, report, askedAt));
        return Objects.requireNonNull(result, "result");
    }

    private Result applyLocked(long orderId, long paymentId, PaymentReport report, Instant askedAt) {
        StoredOrder order = orders.lock(orderId);
        List<Attempt> all = attempts.lockOfOrder(orderId);
        Attempt attempt = all.stream()
                .filter(candidate -> candidate.id() == paymentId)
                .findFirst()
                .orElseThrow(NotFoundException::new);
        if (!report.attemptRef()
                .equals(attempt.reference())) {
            return mismatched(attempt);
        }
        if (report.state() != PaymentReport.State.PAID) {
            return unpaid(attempt, report, askedAt);
        }
        if (attempt.status() == AttemptStatus.PAID || attempt.rejected()) {
            return alreadyKnown(attempt, report);
        }
        String providerId = report.providerPaymentId()
                .orElse(null);
        if (providerId != null && attempts.usedByOther(attempt, providerId)) {
            return mismatched(attempt);
        }
        String refusal = refusal(order, all, attempt, report);
        if (DUPLICATE.equals(refusal) && waitsForOther(all, attempt)) {
            attempts.scheduleNext(attempt, clock.instant());
            return new Result(orderId, attempt.status(), false, RefundLedger.Followups.NONE);
        }
        if (refusal == null) {
            attempts.markPaid(paymentId, report, clock.instant());
            List<Long> found = refunds.reconcile(attempts.lock(orderId, paymentId), report);
            return new Result(orderId, AttemptStatus.PAID, true, new RefundLedger.Followups(List.of(), found));
        }
        log.warn("이 주문의 결제로 인정하지 않는 결제를 발견해 자동으로 취소합니다: 주문 {}, 결제 {}, {}", orderId, paymentId, refusal);
        attempts.markRejected(attempt, refusal, report, clock.instant());
        RefundLedger.Followups followups = refunds.autoCancel(orderId, paymentId, refusal, report);
        return new Result(orderId, attempts.require(paymentId)
                .status(), false, followups);
    }

    /**
     * 복원 전에 만든 시도의 결제를 발견했지만 같은 주문의 다른 시도를 확인하는 중인지. 그 시도는 결제창을 닫아 결제되지 않은 것일 수 있으므로, 결과가 정해진 뒤에 중복인지 판단한다. 둘 다 결제된 것으로
     * 확인되었을 때만 하나를 취소한다.
     */
    private boolean waitsForOther(List<Attempt> all, Attempt attempt) {
        return refunds.beforeRestore(attempt) && all.stream()
                .noneMatch(other -> other.id() != attempt.id() && other.status() == AttemptStatus.PAID);
    }

    /** 결제로 인정하지 않는 이유. 인정하면 {@code null}이다. */
    private @Nullable String refusal(StoredOrder order, List<Attempt> all, Attempt attempt,
            PaymentReport report) {
        if (report.paidWon() != attempt.amountWon()) {
            return "amount-mismatch";
        }
        if (order.status() != OrderStatus.PENDING) {
            return "order-" + order.status()
                    .name()
                    .toLowerCase(Locale.ROOT);
        }
        boolean other = all.stream()
                .anyMatch(candidate -> candidate.id() != attempt.id() && (candidate.status()
                        .checking() || candidate.status() == AttemptStatus.PAID));
        if (other) {
            return DUPLICATE;
        }
        boolean live = attempt.closedAt() == null && (attempt.status() == AttemptStatus.READY || attempt.status()
                .checking());
        if (!live) {
            return "attempt-closed";
        }
        return report.refundedWon() == 0 || refundedBeforeRestore(order, attempt, report)
                ? null
                : RefundLedger.REFUNDED_BY_PROVIDER;
    }

    /**
     * 복원 전에 확인하고 환급한 결제여서 인정하는지. 일부를 환급했으면 주문을 확인하고 나머지를 취소하지 않는다. 전액을 환급했으면 주문을 확인하지 않고 무효로 하지만, 정기 결제의 회차이면 인정하지 않는다:
     * 회차의 주문을 무효로 하면 정기 결제가 종료되므로 관리자가 확인하게 한다.
     */
    private boolean refundedBeforeRestore(StoredOrder order, Attempt attempt, PaymentReport report) {
        return refunds.beforeRestore(attempt) && (report.refundedWon() < report.paidWon() || order
                .subscriptionIdOrNull() == null);
    }

    /** 이미 기록한 결제다. 업체의 관리 화면에서 환급한 것만 반영한다. */
    private Result alreadyKnown(Attempt attempt, PaymentReport report) {
        attempts.clearCheck(attempt.id());
        List<Long> found = report.paidWon() == attempt.paidWon() ? refunds.reconcile(attempt, report) : List.of();
        boolean settled = attempt.status() == AttemptStatus.PAID && attempt.refundedWon() == 0 && attempt
                .refundPendingWon() == 0 && found.isEmpty();
        return new Result(attempt.orderId(), attempt.status(), settled, new RefundLedger.Followups(List.of(), found));
    }

    /** 다른 결제의 응답이다. 번호를 지운다: 그 번호의 결제는 자기 시도의 조회로 확인된다. */
    private Result mismatched(Attempt attempt) {
        Instant now = clock.instant();
        log.error("결제대행 업체의 응답이 요청한 결제와 다릅니다. 결제로 인정하지 않습니다: 주문 {}, 결제 {}", attempt.orderId(), attempt.id());
        auditLog.record(AuditEntry.builder(PaymentAuditAction.MISMATCH)
                .actor(AuditActor.system())
                .target(CommerceAuditAction.ORDER, attempt.orderId())
                .detail("payment", attempt.id())
                .build());
        AttemptStatus status = attempt.status();
        if (status != AttemptStatus.PAID && !attempt.rejected()) {
            attempts.forgetProviderId(attempt.id());
            if (status.checking()) {
                attempts.markFailed(attempt.id(), PaymentFailureCategory.OTHER, MISMATCH, null);
                status = AttemptStatus.FAILED;
            }
            attempts.scheduleNext(attempt, now);
        }
        return new Result(attempt.orderId(), status, false, RefundLedger.Followups.NONE);
    }

    private Result unpaid(Attempt attempt, PaymentReport report, Instant askedAt) {
        AttemptStatus status = attempt.status();
        if (status == AttemptStatus.PAID || attempt.rejected()) {
            log.error("결제된 것으로 기록한 결제를 업체가 결제되지 않았다고 답했습니다. 기록을 변경하지 않습니다: 결제 {}", attempt.id());
            attempts.clearCheck(attempt.id());
            return new Result(attempt.orderId(), status, false, RefundLedger.Followups.NONE);
        }
        Instant now = clock.instant();
        boolean over = !askedAt.isBefore(attempt.settlesBy());
        boolean failed = report.state() == PaymentReport.State.FAILED;
        if (over ? status == AttemptStatus.READY || status.checking() : status.checking() && failed) {
            PaymentFailure failure = report.failure()
                    .orElse(null);
            attempts.markFailed(attempt.id(), failure == null
                    ? PaymentFailureCategory.WINDOW_EXPIRED
                    : failure.category(), null, failure == null ? null : failure.buyerText());
            status = AttemptStatus.FAILED;
        } else if (status == AttemptStatus.CONFIRMING) {
            attempts.markChecking(attempt.id(), AttemptStatus.UNKNOWN, now, now);
            status = AttemptStatus.UNKNOWN;
        }
        if (over) {
            attempts.close(attempt.id(), now);
        } else {
            attempts.scheduleNext(attempt, now);
        }
        return new Result(attempt.orderId(), status, false, RefundLedger.Followups.NONE);
    }

    /**
     * 확정이나 서버 결제의 요청이 응답 없이 끝났다. 처리되지 않은 것이 확실하면 바로 실패로 하고, 그 밖에는 조회로 확인한다. 실패로 한 시도도 대금이 확정될 수 없게 될 때까지 조회한다.
     */
    public Result failed(long paymentId, RuntimeException failure) {
        long orderId = attempts.require(paymentId)
                .orderId();
        Result result = transaction.execute(status -> {
            orders.lock(orderId);
            Attempt attempt = attempts.lock(orderId, paymentId);
            AttemptStatus next = attempt.status();
            Instant now = clock.instant();
            if (attempt.status()
                    .checking()) {
                PaymentProviderException known = failure instanceof PaymentProviderException exception && exception
                        .kind() != PaymentProviderException.Kind.UNKNOWN_RESULT ? exception : null;
                if (known == null) {
                    attempts.markChecking(paymentId, AttemptStatus.UNKNOWN, now, now);
                    next = AttemptStatus.UNKNOWN;
                } else {
                    attempts.markFailed(paymentId, categoryOf(known), null, known.buyerText());
                    next = AttemptStatus.FAILED;
                }
                attempts.scheduleNext(attempt, now);
            }
            return new Result(orderId, next, false, RefundLedger.Followups.NONE);
        });
        return Objects.requireNonNull(result, "result");
    }

    static PaymentFailureCategory categoryOf(PaymentProviderException failure) {
        return failure.kind() == PaymentProviderException.Kind.UNAVAILABLE
                ? PaymentFailureCategory.PROVIDER_ERROR
                : PaymentFailureCategory.REJECTED;
    }

    /** 조회할 방법이 없는 시도를 닫는다: 구매자가 돌아오지 않았고, 돌아온 뒤에만 대금이 확정되는 업체다. */
    public Result closeUnreturned(Attempt attempt) {
        return apply(attempt.id(), PaymentReport.notFound(attempt.reference()), clock.instant());
    }
}
