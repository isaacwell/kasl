package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.RefundOrigin;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.ProviderRefund;
import dev.isaacwell.kasl.commerce.payment.internal.Attempt;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAuditAction;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 환급 기록의 작성. 모든 메소드는 주문 행과 그 주문의 결제 행을 차례로 잠근 트랜잭션에서 호출하고, 업체를 호출하지 않는다.
 */
public class RefundLedger {

    private static final String SYSTEM = "system";

    private static final Logger log = LoggerFactory.getLogger(RefundLedger.class);

    private final RefundStore store;

    private final AttemptStore attempts;

    private final UnappliedRefunds unapplied;

    private final RestoreGuard guard;

    private final AuditLog auditLog;

    private final Clock clock;

    /**
     * @param store
     *            환급
     * @param attempts
     *            결제 시도
     * @param unapplied
     *            백업 뒤에 기록했지만 적용하지 못한 직접 환급
     * @param guard
     *            백업에서 복원한 것의 감지
     * @param auditLog
     *            감사 로그
     * @param clock
     *            시계
     */
    public RefundLedger(RefundStore store, AttemptStore attempts, UnappliedRefunds unapplied, RestoreGuard guard,
            AuditLog auditLog, Clock clock) {
        this.store = store;
        this.attempts = attempts;
        this.unapplied = unapplied;
        this.guard = guard;
        this.auditLog = auditLog;
        this.clock = clock;
    }

    /** 업체에서 이미 환급한 금액이 있어 결제로 인정하지 않은 이유. */
    public static final String REFUNDED_BY_PROVIDER = "refunded-by-provider";

    /** 복원을 감지하기 전에 만든 결제인지. 백업 뒤에 처리한 환급의 기록이 없을 수 있다. */
    public boolean beforeRestore(Attempt attempt) {
        return guard.suspect(attempt.createdAt());
    }

    /**
     * 인정하지 않는 결제를 전액 취소하는 환급을 만든다. 업체의 관리 화면에서 이미 환급한 금액은 먼저 반영한다. 취소가 이미 있으면 새로 만들지 않는다.
     *
     * @param paymentId
     *            승인된 금액을 기록한 시도
     * @param report
     *            업체의 상태
     * @return 업체에 요청할 환급과 주문에 반영할 환급
     */
    public Followups autoCancel(long orderId, long paymentId, String code, PaymentReport report) {
        List<Long> found = new ArrayList<>(reconcile(attempts.lock(orderId, paymentId), report));
        Attempt attempt = attempts.lock(orderId, paymentId);
        boolean exists = store.ofPayment(paymentId)
                .stream()
                .anyMatch(refund -> refund.reason() == RefundReason.AUTO_CANCEL);
        if (exists || attempt.refundableWon() <= 0) {
            return new Followups(List.of(), found);
        }
        long id = store.insertRequested(paymentId, new RefundOperations.Command(orderId, attempt.refundableWon(),
                RefundReason.AUTO_CANCEL, null, null, RefundDue.NONE, null, null, SYSTEM), RefundOrigin.AUTO_CANCEL,
                clock
                        .instant());
        auditLog.record(AuditEntry.builder(PaymentAuditAction.AUTO_CANCEL)
                .actor(AuditActor.system())
                .target(CommerceAuditAction.ORDER, orderId)
                .detail("payment", paymentId)
                .detail("amount", attempt.refundableWon())
                .detail("cause", code)
                .build());
        return new Followups(List.of(id), found);
    }

    /**
     * 이어서 실행할 일. 커밋한 뒤에 처리한다.
     *
     * @param toRun
     *            업체에 요청할 환급
     * @param toApply
     *            주문에 반영할 환급
     */
    public record Followups(List<Long> toRun, List<Long> toApply) {

        /** 이어서 실행할 일이 없다. */
        public static final Followups NONE = new Followups(List.of(), List.of());
    }

    /** 새로 요청하는 환급 없이 {@link #reconcile(Attempt, PaymentReport, RefundRow)}을 호출한다. */
    public List<Long> reconcile(Attempt attempt, PaymentReport report) {
        return reconcile(attempt, report, null);
    }

    /**
     * 결제를 업체의 응답에 맞춘다. 백업 뒤에 기록한 직접 환급을 먼저 추가하고, 업체의 관리 화면에서 환급한 것을 기록한다.
     *
     * @param requesting
     *            지금 처음 요청하려는 환급. 업체의 환급과 같은 것인지는 관리자가 확인해야 하므로 이 환급에서는 제외하지 않는다
     * @return 새로 기록한 환급. 여러 행이어도 업체의 환급은 한 건이다
     */
    List<Long> reconcile(Attempt found, PaymentReport report, @Nullable RefundRow requesting) {
        List<Long> manual = unapplied.apply(found);
        if (manual.isEmpty()) {
            return reconcileProvider(found, report, requesting);
        }
        List<Long> all = new ArrayList<>(manual);
        all.addAll(reconcileProvider(attempts.lock(found.orderId(), found.id()), report, requesting));
        return all;
    }

    /**
     * 업체가 알고 있는 누적 환급액이 기록보다 많으면 차이를 업체의 관리 화면에서 환급한 것으로 기록한다. 업체에 요청하는 중인 환급이 있으면 그 환급의 결과일 수 있으므로 기록하지 않는다.
     *
     * <p>
     * 실패한 환급이 남아 있으면 그 환급을 대신한 것으로 보고 청약철회와 환급 기한을 이어받게 한다. 업체는 어느 환급이었는지 알려 주지 않으므로, 여럿이면 기한이 빠른 것부터 남은 금액만큼 차례로 나누어
     * 기록한다. 여러 환급에서 모두 제외하면 구매자가 받지 못한 금액이 알림에서 사라진다.
     *
     * @return 새로 기록한 환급
     */
    private List<Long> reconcileProvider(Attempt attempt, PaymentReport report, @Nullable RefundRow requesting) {
        boolean inProgress = store.ofPayment(attempt.id())
                .stream()
                .anyMatch(RefundRow::open);
        long missing = report.refundedWon() - store.knownToProvider(attempt.id());
        if (inProgress || missing <= 0) {
            return List.of();
        }
        long recordable = Math.min(missing, attempt.refundableWon());
        if (recordable < missing) {
            // 업체를 거치지 않고 환급한 금액까지 더하면 결제 금액보다 많다. 기록의 상한은 결제 금액이므로 사람에게 알린다
            log.error("결제한 금액보다 많이 환급되었습니다. 결제대행 업체의 환급 내역과 기록을 대조하세요: 결제 {}, 차액 {}원", attempt.id(), missing
                    - recordable);
            auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_EXCESS)
                    .actor(AuditActor.system())
                    .target(CommerceAuditAction.ORDER, attempt.orderId())
                    .detail("payment", attempt.id())
                    .detail("amount", missing - recordable)
                    .build());
        }
        if (recordable <= 0) {
            return List.of();
        }
        store.stopRejected(attempt.id());
        Instant now = clock.instant();
        ProviderRefund source = report.refunds()
                .stream()
                .filter(refund -> refund.amountWon() == recordable && refund.providerRefundId() != null && !store
                        .recorded(attempt.id(), refund.providerRefundId()))
                .findFirst()
                .orElse(null);
        Instant refundedAt = source == null || source.refundedAt() == null ? now : source.refundedAt();
        // 복원 전에 이 사이트에서 처리했지만 DB에서 사라진 환급일 수 있다. 관리자가 같은 환급을 다시 하지 않게 알린다
        boolean restored = guard.suspect(attempt.createdAt()) && guard.lost(source == null
                ? null
                : source.refundedAt()) != RestoreGuard.Lost.NO;
        String text = restored
                ? "결제대행 업체에서 환급한 것을 확인함. 복원 전에 이 사이트에서 처리한 환급일 수 있습니다"
                : "결제대행 업체의 관리 화면에서 환급함";
        List<RefundRow> owing = owing(attempt.id(), requesting);
        ProviderMatch match = owing.stream()
                .allMatch(row -> row.sameDuty(owing.getFirst())) ? ProviderMatch.SINGLE : ProviderMatch.ORDERED;
        List<Long> found = new ArrayList<>();
        long left = recordable;
        for (RefundRow failed = first(owing); left > 0; failed = first(owing(attempt.id(), requesting))) {
            long part = failed == null ? left : Math.min(left, failed.owedWon());
            RefundDue due = failed == null
                    ? RefundDue.NONE
                    : failed.due()
                            .part(part, failed.owedWon());
            long id = store.insertProviderSide(attempt.id(), new RefundOperations.Command(attempt.orderId(), part,
                    failed == null ? RefundReason.OTHER : failed.providerReason(), text, failed == null
                            ? null
                            : failed.withdrawalId(),
                    due, due.interest(part, KstTime.toDate(refundedAt)), null, SYSTEM),
                    failed == null
                            ? ProviderMatch.UNMATCHED
                            : match,
                    found.isEmpty() ? null : found.getFirst(), source == null ? null : source.providerRefundId(),
                    refundedAt, now);
            auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_FOUND)
                    .actor(AuditActor.system())
                    .target(CommerceAuditAction.ORDER, attempt.orderId())
                    .detail("refund", id)
                    .detail("amount", part)
                    .build());
            if (restored) {
                // 구매자는 복원 전에 환급 완료 이메일을 받았으므로 주문에 반영할 때 다시 보내지 않는다
                store.markRestoreMatched(id, now);
            }
            found.add(id);
            left -= part;
        }
        return List.copyOf(found);
    }

    private static @Nullable RefundRow first(List<RefundRow> owing) {
        return owing.isEmpty() ? null : owing.getFirst();
    }

    /** 남은 금액이 있는 실패한 환급을 제외할 순서대로: 기한이 빠른 것, 기한이 없는 것 가운데 법에 따라 돌려주어야 하는 것, 먼저 발생한 것이 먼저다. */
    private List<RefundRow> owing(long paymentId, @Nullable RefundRow requesting) {
        return store.ofPayment(paymentId)
                .stream()
                .filter(RefundRow::replaceable)
                .filter(row -> requesting == null || !row.sameDuty(requesting))
                .sorted(Comparator.comparing(RefundLedger::firstDue, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(row -> !row.mandatory())
                        .thenComparingLong(RefundRow::id))
                .toList();
    }

    /** 기한이 둘이면 이른 기한. 둘 다 시작하지 않았으면 {@code null}이다. */
    private static @Nullable LocalDate firstDue(RefundRow row) {
        LocalDate due = row.due()
                .dueOn();
        LocalDate goods = row.due()
                .goodsDueOn();
        return due == null || (goods != null && goods.isBefore(due)) ? goods : due;
    }
}
