package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundStatus;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.ProviderFailure;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentProviderException;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.ProviderRefund;
import dev.isaacwell.kasl.commerce.payment.RefundOrder;
import dev.isaacwell.kasl.commerce.payment.RefundReport;
import dev.isaacwell.kasl.commerce.payment.internal.Attempt;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAuditAction;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentGateway;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 접수한 환급을 업체에 요청하고, 끝난 환급을 주문에 반영한다.
 *
 * <p>
 * 요청하기 전에 항상 업체에 먼저 조회한다. 결제마다 진행 중인 환급이 하나이므로, 요청했지만 응답을 받지 못한 환급이 처리되었는지는 업체의 누적 환급액으로 판별한다: 끝난 환급의 합과 이번 금액을 더한 값이면
 * 처리되었고, 끝난 환급의 합과 같으면 처리되지 않았다. 처리되지 않았을 때만 같은 요청 키로 다시 요청한다.
 */
public class RefundRunner {

    /**
     * 업체를 한 번 호출하는 동안 이 환급을 맡는 시간. 업체 호출의 제한 시간({@link PaymentProvider#MAX_CALL_TIMEOUT})보다 길어야 한다. 요청하기 직전에 다시 늘린다.
     */
    private static final Duration LEASE = Duration.ofMinutes(3);

    private static final int BATCH = 50;

    private static final Logger log = LoggerFactory.getLogger(RefundRunner.class);

    private final RefundStore store;

    private final RefundLedger ledger;

    private final AttemptStore attempts;

    private final PaymentGateway gateway;

    private final OrderStore orders;

    private final OrderVoids voids;

    private final OrderHandlers handlers;

    private final BuyerCancelMails mails;

    private final UnappliedRefunds unapplied;

    private final RestoreGuard guard;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            환급
     * @param ledger
     *            환급 기록의 작성
     * @param attempts
     *            결제 시도
     * @param gateway
     *            업체 구현
     * @param orders
     *            주문
     * @param voids
     *            확인 전 주문의 종료
     * @param handlers
     *            사이트의 처리
     * @param mails
     *            구매자에게 보내는 메일
     * @param unapplied
     *            백업 뒤에 기록했지만 적용하지 못한 직접 환급
     * @param guard
     *            백업에서 복원한 것의 감지
     * @param replay
     *            다시 적용 기록
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public RefundRunner(RefundStore store, RefundLedger ledger, AttemptStore attempts, PaymentGateway gateway,
            OrderStore orders, OrderVoids voids, OrderHandlers handlers, BuyerCancelMails mails,
            UnappliedRefunds unapplied, RestoreGuard guard, CommerceReplay replay, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.ledger = ledger;
        this.attempts = attempts;
        this.gateway = gateway;
        this.orders = orders;
        this.voids = voids;
        this.handlers = handlers;
        this.mails = mails;
        this.unapplied = unapplied;
        this.guard = guard;
        this.replay = replay;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /** 확인할 때가 된 환급과, 끝났지만 반영하지 않은 환급을 처리한다. 하나가 실패해도 나머지를 계속 처리한다. */
    public void runDue() {
        for (RefundRow refund : store.due(clock.instant(), BATCH)) {
            try {
                if (refund.status() != RefundStatus.FAILED || reopenAutomatically(refund)) {
                    run(refund.id());
                }
            } catch (RuntimeException e) {
                log.error("환급을 처리하지 못했습니다. 다시 처리합니다: 환급 {}, {}", refund.id(), FailureTexts.of(e));
            }
        }
        for (long paymentId : unapplied.due(BATCH)) {
            try {
                transaction.executeWithoutResult(status -> {
                    long orderId = attempts.require(paymentId)
                            .orderId();
                    orders.lock(orderId);
                    unapplied.apply(attempts.lock(orderId, paymentId));
                });
            } catch (RuntimeException e) {
                log.error("복원 전에 기록한 직접 환급을 추가하지 못했습니다. 다시 처리합니다: 결제 {}, {}", paymentId, FailureTexts.of(e));
            }
        }
        store.unapplied(clock.instant(), BATCH)
                .forEach(this::apply);
    }

    /**
     * 자동 취소와 종료된 정기 결제의 결제 취소는 환급해야 하는 것이 분명하므로 거절되어도 간격을 늘려 가며 다시 요청한다. 그 밖의 환급은 관리자가 다시 요청한다.
     */
    private boolean reopenAutomatically(RefundRow refund) {
        return Boolean.TRUE.equals(transaction.execute(status -> {
            orders.lock(refund.orderId());
            Attempt attempt = attempts.lock(refund.orderId(), refund.paymentId());
            RefundRow row = store.require(refund.id());
            if (row.status() != RefundStatus.FAILED) {
                return Boolean.FALSE;
            }
            boolean requesting = attempt.refundPendingWon() > 0;
            if (!row.retryable() || !mustReturn(row) || requesting || row.amountWon() > attempt.refundableWon()) {
                store.stopRetry(row.id());
                return Boolean.FALSE;
            }
            store.reopen(row.id(), clock.instant());
            return Boolean.TRUE;
        }));
    }

    /** 관리자가 결정하지 않아도 구매자에게 돌려줘야 하는 환급인지. */
    private boolean mustReturn(RefundRow refund) {
        return refund.reason() == RefundReason.AUTO_CANCEL || (refund.reason() == RefundReason.PAYMENT_CANCEL && store
                .pendingAfterEnd(refund.orderId()));
    }

    /**
     * 환급 하나를 진행한다. 트랜잭션 밖에서 호출한다. 다른 곳에서 처리하는 중이거나 확인할 때가 아니면 아무것도 하지 않는다.
     *
     * @param refundId
     *            환급
     */
    public void run(long refundId) {
        PaymentGateway.requireOutsideTransaction();
        Instant now = clock.instant();
        Instant lease = now.plus(LEASE);
        boolean claimed = Boolean.TRUE.equals(transaction.execute(status -> store.claim(refundId, now, lease)));
        if (!claimed) {
            return;
        }
        RefundRow refund = store.require(refundId);
        Attempt attempt = attempts.require(refund.paymentId());
        PaymentReport report;
        PaymentProvider provider;
        try {
            provider = gateway.require(attempt.provider());
            report = gateway.inquire(attempt);
        } catch (RuntimeException e) {
            postpone(refund, e);
            return;
        }
        Decision decision = transaction.execute(status -> decide(refund, report, provider, lease));
        if (decision == null) {
            return;
        }
        if (decision.order() != null && send(refund, provider, decision.order())) {
            apply(refundId);
        } else if (decision.succeeded()) {
            apply(refundId);
        }
        decision.found()
                .forEach(this::apply);
    }

    /**
     * 조회한 뒤의 판단.
     *
     * @param order
     *            업체에 요청할 환급. 요청하지 않으면 {@code null}이다
     * @param succeeded
     *            이미 처리된 것을 확인했는지
     * @param found
     *            업체의 관리 화면에서 환급한 것으로 새로 기록한 환급
     */
    private record Decision(@Nullable RefundOrder order, boolean succeeded, List<Long> found) {
    }

    private @Nullable Decision decide(RefundRow found, PaymentReport report, PaymentProvider provider, Instant lease) {
        long refundId = found.id();
        long orderId = found.orderId();
        long paymentId = found.paymentId();
        orders.lock(orderId);
        Attempt attempt = attempts.lock(orderId, paymentId);
        RefundRow refund = store.require(refundId);
        if (!refund.open() || !store.extend(refundId, lease, clock.instant()
                .plus(LEASE))) {
            return null;
        }
        if (report.state() != PaymentReport.State.PAID || !report.attemptRef()
                .equals(attempt.reference()) || report.paidWon() != attempt.paidWon()) {
            fail(refund, RefundFailure.PAYMENT_MISMATCH, null);
            return new Decision(null, false, List.of());
        }
        long known = store.knownToProvider(paymentId);
        long extra = report.refundedWon() - known;
        boolean sent = refund.status() == RefundStatus.UNKNOWN;
        boolean suspect = !sent && extra > 0 && guard.suspect(attempt.createdAt());
        Unrecorded unrecorded = suspect ? unrecorded(paymentId, report) : Unrecorded.NONE;
        boolean beforeRestore = suspect && unrecorded.lost()
                .equals(List.of(refund.amountWon()));
        if ((sent || beforeRestore) && extra == refund.amountWon()) {
            ProviderRefund source = providerRefund(paymentId, refund, report);
            succeed(refund, source == null ? null : source.providerRefundId(), source == null
                    ? null
                    : source.refundedAt());
            if (beforeRestore) {
                log.warn("복원 전에 처리한 환급으로 확인해 결제대행 업체에 다시 요청하지 않습니다: 환급 {}", refundId);
                store.markRestoreMatched(refundId, clock.instant());
            }
            return new Decision(null, true, List.of());
        }
        if (suspect && unrecorded.otherWon() < extra) {
            // 복원 전의 환급이 이 환급과 같은 것인지 알 수 없다. 두 번 환급한 것은 되돌릴 수 없으므로 요청하지 않는다
            fail(refund, RefundFailure.FOUND_AFTER_RESTORE, null);
            return new Decision(null, false, ledger.reconcile(attempts.lock(orderId, paymentId), report, separately(
                    refund, attempt, extra) ? refund : null));
        }
        if (extra != 0) {
            return reconcileFirst(refund, attempt, report, extra, sent, provider);
        }
        if (!sent && refund.failure() == null && !refund.cancelsPayment() && store.unmatched(paymentId) > 0) {
            // 업체의 관리 화면에서 먼저 환급하고 사이트에서 같은 환급을 요청했을 수 있다
            fail(refund, providerRefundFound(paymentId), null);
            return new Decision(null, false, List.of());
        }
        return request(refund, attempt, known, provider, List.of());
    }

    /**
     * 아직 기록하지 않은 업체의 환급.
     *
     * @param lost
     *            복원으로 기록이 사라진 기간에 환급한 금액
     * @param otherWon
     *            그 기간이 아닌 때에 환급한 금액의 합. 복원으로 사라진 기록이 아니므로 업체의 관리 화면에서 환급한 것이다
     */
    private record Unrecorded(List<Long> lost, long otherWon) {

        private static final Unrecorded NONE = new Unrecorded(List.of(), 0);
    }

    private Unrecorded unrecorded(long paymentId, PaymentReport report) {
        List<Long> lost = new ArrayList<>();
        long other = 0;
        for (ProviderRefund item : report.refunds()) {
            if (item.providerRefundId() == null || store.recorded(paymentId, item.providerRefundId())) {
                continue;
            }
            switch (guard.lost(item.refundedAt())) {
                case YES -> lost.add(item.amountWon());
                case NO -> other += item.amountWon();
                // 환급한 시각을 알 수 없는 금액은 어느 쪽에도 포함하지 않아 관리자가 확인하게 한다
                case UNKNOWN -> {
                }
            }
        }
        return new Unrecorded(lost, other);
    }

    /**
     * 기록하지 않은 업체의 환급을 이 환급에서 제외하지 않고 따로 기록할지. 같은 환급인지는 관리자가 확인한다. 업체에서 결제한 금액을 모두 환급했거나 결제의 취소이면 이 환급도 끝난 것이므로 제외한다.
     */
    private static boolean separately(RefundRow refund, Attempt attempt, long extra) {
        return !refund.cancelsPayment() && extra < attempt.refundableWon() + refund.amountWon();
    }

    /**
     * 업체의 누적 환급액이 기록과 다르다. 아직 요청한 적이 없는 환급이면 업체의 관리 화면에서 환급한 금액을 먼저 기록한다. 실패한 다른 환급을 대신한 것이면 남은 금액 안에서 요청하고, 그렇지 않은 금액이
     * 남으면 이 환급과 같은 것일 수 있으므로 관리자가 확인하기 전에는 요청하지 않는다: 덜 환급한 금액은 나중에 환급할 수 있지만 두 번 환급한 금액은 되돌리기 어렵다. 이미 요청했거나 실패한 뒤 다시
     * 요청하는 환급이면 늘어난 금액이 이 환급의 결과일 수 있으므로 기록만 하고 다시 요청하지 않는다.
     */
    private Decision reconcileFirst(RefundRow refund, Attempt attempt, PaymentReport report, long extra, boolean sent,
            PaymentProvider provider) {
        boolean firstRequest = !sent && refund.failure() == null && extra > 0;
        if (!firstRequest || !separately(refund, attempt, extra)) {
            RefundFailure rejectedBefore = !sent && extra > 0
                    ? RefundFailure.REFUNDED_AT_PROVIDER
                    : RefundFailure.AMOUNT_CHANGED;
            fail(refund, firstRequest ? RefundFailure.EXCEEDED : rejectedBefore, null);
            return new Decision(null, false, ledger.reconcile(attempts.lock(attempt.orderId(), attempt.id()), report));
        }
        // 같은 트랜잭션에서 요청을 잠시 닫아 차액을 기록한 뒤 다시 연다: 진행 중인 환급이 있으면 차액을 기록하지 않는다
        store.markFailed(refund.id(), RefundFailure.AMOUNT_CHANGED, RefundFailure.AMOUNT_CHANGED.text(), null);
        List<Long> found = ledger.reconcile(attempts.lock(attempt.orderId(), attempt.id()), report, refund);
        RefundFailure blocked = blocked(store.require(refund.id()), store.unmatched(attempt.id()));
        if (blocked != null) {
            fail(refund, blocked, null);
            return new Decision(null, false, found);
        }
        store.reopen(refund.id(), clock.instant()
                .plus(LEASE));
        return request(refund, attempts.lock(attempt.orderId(), attempt.id()), store.knownToProvider(attempt.id()),
                provider, found);
    }

    /** 업체의 환급을 기록한 뒤 이 환급을 요청하지 않는 이유. 요청할 수 있으면 {@code null}이다. */
    private @Nullable RefundFailure blocked(RefundRow refund, long unmatchedWon) {
        if (unmatchedWon > 0) {
            return providerRefundFound(refund.paymentId());
        }
        if (refund.amountWon() > refund.remainingWon()) {
            return RefundFailure.EXCEEDED;
        }
        return refund.owedWon() < refund.amountWon() ? RefundFailure.REFUNDED_AT_PROVIDER : null;
    }

    /** 제외할 환급이 없었던 업체의 환급이 복원 전에 이 사이트에서 처리한 것일 수 있으면 그 사실을 관리자에게 알린다. */
    private RefundFailure providerRefundFound(long paymentId) {
        return store.unmatchedBeforeRestore(paymentId)
                ? RefundFailure.FOUND_AFTER_RESTORE
                : RefundFailure.PROVIDER_REFUND_FOUND;
    }

    private Decision request(RefundRow refund, Attempt attempt, long known, PaymentProvider provider,
            List<Long> found) {
        boolean whole = known == 0 && refund.amountWon() == attempt.paidWon();
        if (!whole && !partiallyRefundable(attempt, provider)) {
            fail(refund, RefundFailure.PARTIAL_UNSUPPORTED, null);
            return new Decision(null, false, found);
        }
        store.markSent(refund.id());
        return new Decision(new Order(attempt.reference(), Optional.ofNullable(attempt.providerPaymentId()), attempt
                .origin(), refund.amountWon(), whole, attempt.paidWon() - known, sentReason(refund.reason()),
                refund
                        .requestKey()),
                false, found);
    }

    /** 이 결제를 일부만 환급할 수 있는지. */
    static boolean partiallyRefundable(Attempt attempt, PaymentProvider provider) {
        return PaymentGateway.supports(provider, PaymentCapability.PARTIAL_REFUND) && !Boolean.FALSE.equals(attempt
                .partiallyRefundable());
    }

    /** 업체에 보내는 이유. 관리자가 입력한 설명에는 개인정보가 있을 수 있어 종류만 보낸다. */
    private static String sentReason(RefundReason reason) {
        return switch (reason) {
            case WITHDRAWAL -> "청약철회";
            case MISMATCH -> "계약 내용과 다름";
            case SUPPLY_IMPOSSIBLE -> "공급 불가";
            case MINOR_CANCEL, PAYMENT_CANCEL, AUTO_CANCEL -> "결제 취소";
            case SUBSCRIPTION_CANCEL -> "정기 결제 해지";
            case AGREEMENT, OTHER -> "판매자 환급";
        };
    }

    private boolean send(RefundRow refund, PaymentProvider provider, RefundOrder order) {
        RefundReport report;
        try {
            report = ProviderFailure.guard(() -> provider.refund(order));
        } catch (PaymentProviderException e) {
            if (e.kind() == PaymentProviderException.Kind.REJECTED || e
                    .kind() == PaymentProviderException.Kind.INVALID_REQUEST) {
                transaction.executeWithoutResult(status -> {
                    lockAll(refund);
                    RefundRow row = store.require(refund.id());
                    if (row.open()) {
                        fail(row, RefundFailure.REJECTED, e);
                    }
                });
            } else {
                postpone(refund, e);
            }
            return false;
        } catch (RuntimeException e) {
            postpone(refund, e);
            return false;
        }
        return Boolean.TRUE.equals(transaction.execute(status -> {
            lockAll(refund);
            RefundRow row = store.require(refund.id());
            if (!row.open()) {
                return row.status() == RefundStatus.SUCCEEDED;
            }
            succeed(row, report.providerRefundId()
                    .orElse(null),
                    report.refundedAt()
                            .orElse(null));
            return Boolean.TRUE;
        }));
    }

    private void lockAll(RefundRow refund) {
        orders.lock(refund.orderId());
        attempts.lockOfOrder(refund.orderId());
    }

    private @Nullable ProviderRefund providerRefund(long paymentId, RefundRow refund, PaymentReport report) {
        return report.refunds()
                .stream()
                .filter(item -> item.amountWon() == refund.amountWon())
                .filter(item -> item.providerRefundId() != null && !store.recorded(paymentId, item.providerRefundId()))
                .findFirst()
                .orElse(null);
    }

    private void succeed(RefundRow refund, @Nullable String providerRefundId, @Nullable Instant refundedAt) {
        Instant completedAt = refundedAt == null ? clock.instant() : refundedAt;
        // 지연배상금은 업체에 요청하는 금액과 누적 환급액에 포함하지 않는다. 결제한 금액을 넘으므로 운영 주체가 따로 지급한다
        store.markSucceeded(refund.id(), providerRefundId, completedAt, refund.due()
                .interest(refund.amountWon(), KstTime.toDate(completedAt)));
        auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_COMPLETE)
                .actor(AuditActor.system())
                .target(CommerceAuditAction.ORDER, refund.orderId())
                .detail("refund", refund.id())
                .detail("amount", refund.amountWon())
                .build());
        // 백업한 뒤에 환급한 것이 있으면 복원했을 때 표시가 달라 감지할 수 있다
        replay.mark();
    }

    private void fail(RefundRow refund, RefundFailure failure, @Nullable PaymentProviderException cause) {
        String text = cause == null ? failure.text() : failure.text() + ": " + FailureTexts.of(cause);
        // 업체가 구매자에게 표시하라고 한 설명은 관리자의 화면에만 표시하고 로그와 감사 로그에는 남기지 않는다
        String shown = cause == null || cause.buyerText() == null ? text : text + " - " + cause.buyerText();
        store.markFailed(refund.id(), failure, shown, failure == RefundFailure.REJECTED && mustReturn(refund)
                ? clock.instant()
                : null);
        log.error("환급이 실패했습니다. 관리자의 환급 화면에서 확인하세요: 환급 {}, 주문 {}, {}", refund.id(), refund.orderId(), text);
        auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_FAILED)
                .actor(AuditActor.system())
                .target(CommerceAuditAction.ORDER, refund.orderId())
                .detail("refund", refund.id())
                .detail("amount", refund.amountWon())
                .detail("error", text)
                .build());
    }

    /** 업체가 일부 환급을 지원하지 않아 요청하지 않고 실패로 기록한다. 호출한 쪽의 트랜잭션에 참여한다. */
    void failUnsupported(long refundId) {
        fail(store.require(refundId), RefundFailure.PARTIAL_UNSUPPORTED, null);
    }

    private void postpone(RefundRow refund, RuntimeException failure) {
        String error = FailureTexts.of(failure);
        log.warn("환급의 결과를 확인하지 못해 다시 확인합니다: 환급 {}, {}", refund.id(), error);
        transaction.executeWithoutResult(status -> store.postpone(refund.id(), error, clock.instant()));
    }

    /**
     * 끝난 환급을 주문에 반영하고 사이트의 처리를 호출한다. 실패해도 환급한 사실은 남고, 주기 작업이 다시 반영한다.
     *
     * @param refundId
     *            환급
     */
    public void apply(long refundId) {
        PaymentGateway.requireOutsideTransaction();
        RefundRow refund = store.require(refundId);
        if (refund.status() != RefundStatus.SUCCEEDED || refund.appliedAt() != null) {
            return;
        }
        try {
            transaction.executeWithoutResult(status -> applyLocked(refund));
        } catch (RuntimeException e) {
            String error = FailureTexts.of(e);
            log.error("환급을 주문에 반영하는 처리가 실패했습니다. 환급한 사실은 남고 다시 반영합니다: 환급 {}", refundId, FailureTexts.loggable(e));
            transaction.executeWithoutResult(status -> {
                store.recordFollowupFailure(refundId, error, clock.instant());
                auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_FOLLOWUP_FAILED)
                        .actor(AuditActor.system())
                        .target(CommerceAuditAction.ORDER, refund.orderId())
                        .detail("refund", refundId)
                        .detail("error", error)
                        .build());
            });
        }
    }

    private void applyLocked(RefundRow found) {
        StoredOrder order = orders.lock(found.orderId());
        Attempt attempt = attempts.lock(found.orderId(), found.paymentId());
        RefundRow refund = store.require(found.id());
        if (refund.appliedAt() != null) {
            return;
        }
        boolean whole = attempt.paidWon() == attempt.refundedWon();
        boolean notified = refund.notifiedBeforeRestore();
        Instant now = clock.instant();
        if (attempt.status() != AttemptStatus.PAID) {
            // 주문의 결제로 인정하지 않은 돈이다. 주문의 상태와 관계가 없다
            if (whole && !notified) {
                mails.cancelled(order, refund, attempt.paidWon());
            }
        } else if (order.status() == OrderStatus.PENDING) {
            if (whole) {
                if (!notified) {
                    mails.cancelled(order, refund, attempt.paidWon());
                }
                voids.voidSettled(order.id(), VoidCause.PAYMENT_CANCELLED, refund.reasonText() == null
                        ? "결제를 취소함"
                        : refund.reasonText(), refund.actor());
            }
        } else if (order.status() != OrderStatus.VOID) {
            if (whole && order.status() != OrderStatus.CANCELLED) {
                orders.markCancelled(order.id(), now);
            }
            StoredOrder changed = orders.require(order.id());
            handlers.site(handler -> handler.refunded(refund.toView(changed)));
        }
        store.markApplied(refund.id(), now);
    }

    /** 업체에 요청하는 값. */
    private record Order(String attemptRef, Optional<String> providerPaymentId, PaymentOrigin origin, long amountWon,
            boolean whole, long refundableBeforeWon, String reason, String requestKey) implements RefundOrder {
    }
}
