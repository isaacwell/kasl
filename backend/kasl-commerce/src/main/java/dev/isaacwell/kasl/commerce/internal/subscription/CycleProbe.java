package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewPayment;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreReviewReason;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentGateway;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회차를 결제하기 전에 그 회차에 사용할 수 있는 참조 번호를 모두 업체에 조회한다. 백업에서 복원한 DB에는 이미 결제한 회차가 결제하지 않은 것으로 남아 있을 수 있다. 복원한 것을 감지하지 못해도 두 번
 * 결제하지 않도록 항상 조회하고, 조회하지 못하면 결제하지 않는다.
 */
class CycleProbe {

    private static final Logger log = LoggerFactory.getLogger(CycleProbe.class);

    private final SubscriptionStore store;

    private final CredentialStore credentials;

    private final RecurringProviders providers;

    private final PaymentGateway gateway;

    private final CycleCharging charging;

    private final SubscriptionEnding ending;

    private final OrderStore orders;

    private final RestoreGuard guard;

    private final Supplier<PaymentOperations> payments;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    CycleProbe(SubscriptionStore store, CredentialStore credentials, RecurringProviders providers,
            PaymentGateway gateway, CycleCharging charging, SubscriptionEnding ending, OrderStore orders,
            RestoreGuard guard, Supplier<PaymentOperations> payments, AuditLog auditLog,
            TransactionTemplate transaction, Clock clock) {
        this.store = store;
        this.credentials = credentials;
        this.providers = providers;
        this.gateway = gateway;
        this.charging = charging;
        this.ending = ending;
        this.orders = orders;
        this.guard = guard;
        this.payments = payments;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 업체에 이 회차의 결제가 없음을 확인했다.
     *
     * @param cycleNo
     *            회차
     * @param number
     *            새 결제에 사용할 참조 번호의 순번. 업체에 기록이 남은 번호는 건너뛴다
     */
    record Clear(int cycleNo, int number) {
    }

    /**
     * 조회할 회차.
     *
     * @param used
     *            이 DB에서 사용한 가장 큰 순번
     */
    private record Target(StoredSubscription subscription, int cycleNo, String provider, int used) {
    }

    /** 참조 번호의 조회 결과. */
    private record Inquired(int number, PaymentReport report) {

        boolean paid() {
            return report.state() == PaymentReport.State.PAID;
        }

        boolean refundedWhole() {
            return report.refundedWon() == report.paidWon();
        }

        RestoreReviewPayment toDto() {
            return new RestoreReviewPayment(report.attemptRef(), report.providerPaymentId()
                    .orElse(null), report.paidWon(), report.refundedWon());
        }
    }

    /** 업체에 조회하지 못했거나 결제가 진행 중이어서 결제되었는지 알 수 없다. */
    private static final class UnavailableException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        UnavailableException(@Nullable Throwable cause) {
            super("결제대행 업체에 이 회차의 결제가 있는지 확인하지 못했습니다", cause);
        }
    }

    /**
     * 다음 회차의 결제를 업체에 조회하고, 이미 결제되었으면 반영하거나 관리자가 확인하게 한다. 트랜잭션 밖에서 호출한다.
     *
     * @param due
     *            지금 조회할 정기 결제인지
     * @return 결제가 없음을 확인했으면 그 내용. 결제하지 않아야 하면 {@code null}
     */
    @Nullable
    Clear check(long subscriptionId, Predicate<StoredSubscription> due) {
        PaymentGateway.requireOutsideTransaction();
        Target target = transaction.execute(status -> target(subscriptionId, due));
        if (target == null) {
            return null;
        }
        List<Inquired> inquired;
        try {
            inquired = inquire(target);
        } catch (UnavailableException e) {
            log.warn("결제대행 업체에 조회하지 못해 정기 결제의 회차를 결제하지 않습니다. 다음 작업에서 다시 조회합니다: 정기 결제 {}", subscriptionId, e);
            transaction.executeWithoutResult(status -> store.markInquiryFailed(subscriptionId, clock.instant()));
            return null;
        }
        StoredSubscription.Restoration restoration = target.subscription()
                .restoration();
        if (restoration.inquiryFailedAt() != null) {
            transaction.executeWithoutResult(status -> store.clearInquiryFailed(subscriptionId));
        }
        List<Inquired> paid = inquired.stream()
                .filter(Inquired::paid)
                .toList();
        boolean cleared = Objects.equals(restoration.clearedCycleNo(), target.cycleNo()) && paid.stream()
                .allMatch(Inquired::refundedWhole);
        if (!paid.isEmpty() && !cleared) {
            Long adopted = transaction.execute(status -> settle(target, paid));
            if (adopted != null) {
                payments.get()
                        .reconcile(adopted);
            }
            return null;
        }
        int next = 1 + inquired.stream()
                .filter(found -> found.report()
                        .state() != PaymentReport.State.NOT_FOUND)
                .mapToInt(Inquired::number)
                .max()
                .orElse(target.used());
        if (next > CycleReferences.MAX_ATTEMPTS) {
            transaction.executeWithoutResult(status -> exhausted(target));
            return null;
        }
        return new Clear(target.cycleNo(), next);
    }

    private @Nullable Target target(long subscriptionId, Predicate<StoredSubscription> due) {
        StoredSubscription subscription = store.require(subscriptionId);
        if (subscription.restoration()
                .review() != null || !due.test(subscription)) {
            return null;
        }
        int cycleNo = subscription.currentCycleNo() + 1;
        boolean live = store.orderOfCycle(subscriptionId, cycleNo)
                .stream()
                .flatMap(orderId -> orders.attempts(orderId)
                        .stream())
                .anyMatch(attempt -> attempt.checking() || attempt == AttemptStatus.PAID);
        return live ? null : target(subscription, cycleNo);
    }

    private Target target(StoredSubscription subscription, int cycleNo) {
        Long credentialId = subscription.credentialId();
        String provider = credentialId == null
                ? providers.requireCurrent()
                        .key()
                : credentials.find(credentialId)
                        .orElseThrow()
                        .provider();
        return new Target(subscription, cycleNo, provider, store.lastAttemptNo(subscription.id(), cycleNo));
    }

    private List<Inquired> inquire(Target target) {
        List<Inquired> results = new ArrayList<>();
        for (int number = target.used() + 1; number <= CycleReferences.MAX_ATTEMPTS; number++) {
            PaymentReport report;
            try {
                report = gateway.inquireCycle(target.provider(), CycleReferences.of(target.subscription()
                        .chargeSeed(), target.cycleNo(), number));
            } catch (RuntimeException e) {
                throw new UnavailableException(e);
            }
            if (report.state() == PaymentReport.State.PENDING) {
                throw new UnavailableException(null);
            }
            results.add(new Inquired(number, report));
        }
        return results;
    }

    /**
     * 업체에서 결제를 발견했다. 정기 결제를 잠그고, 다른 인스턴스가 지금 결제한 것이 아닌지 먼저 확인한다.
     *
     * @return 반영한 결제 시도. 반영하지 않았으면 {@code null}
     */
    private @Nullable Long settle(Target target, List<Inquired> paid) {
        StoredSubscription subscription = lock(target);
        if (subscription == null || paid.stream()
                .anyMatch(found -> store.attempted(found.report()
                        .attemptRef()))) {
            return null;
        }
        StoredOrder order = store.orderOfCycle(subscription.id(), target.cycleNo())
                .map(orders::lock)
                .orElse(null);
        if (order != null && order.status() != OrderStatus.PENDING) {
            // 회차의 주문이 이미 무효가 되어 결제를 반영할 수 없다
            review(subscription, target.cycleNo(), RestoreReviewReason.AMOUNT_MISMATCH, new FoundPayments(null, paid
                    .stream()
                    .map(Inquired::toDto)
                    .toList()));
            guard.foundPayment(subscription.periods()
                    .startOf(target.cycleNo()), false);
            return null;
        }
        CycleCharging.Terms terms = charging.terms(subscription, target.cycleNo(), true);
        Long expected = order == null ? terms.amountOrNull() : Long.valueOf(order.totalWon());
        LocalDate start = subscription.periods()
                .startOf(target.cycleNo());
        RestoreReviewReason reason = reason(paid, expected);
        if (reason != null) {
            review(subscription, target.cycleNo(), reason, new FoundPayments(expected, paid.stream()
                    .map(Inquired::toDto)
                    .toList()));
            guard.foundPayment(start, false);
            return null;
        }
        Inquired found = paid.getFirst();
        StoredOrder adopted = order == null
                ? charging.open(subscription, target.cycleNo(), charging.postponed(subscription, terms))
                : order;
        store.markCharging(subscription.id());
        long paymentId = payments.get()
                .openRestored(adopted, target.provider(), subscription.credentialId(),
                        new PaymentOperations.CycleAttempt(found.report()
                                .attemptRef(), found.number()));
        log.warn("결제대행 업체에서 이미 결제한 회차를 확인해 반영합니다: 정기 결제 {}, {}회차", subscription.id(), target.cycleNo());
        auditLog.record(AuditEntry.builder(SubscriptionAuditAction.RESTORE_ADOPT)
                .actor(AuditActor.system())
                .target(SubscriptionAuditAction.SUBSCRIPTION, subscription.id())
                .detail("cycle", target.cycleNo())
                .detail("attemptRef", found.report()
                        .attemptRef())
                .detail("amount", found.report()
                        .paidWon())
                .build());
        guard.foundPayment(start, true);
        return paymentId;
    }

    private static @Nullable RestoreReviewReason reason(List<Inquired> paid, @Nullable Long expected) {
        PaymentReport first = paid.getFirst()
                .report();
        if (paid.size() > 1) {
            return RestoreReviewReason.MULTIPLE;
        }
        if (first.refundedWon() > 0) {
            return RestoreReviewReason.REFUNDED;
        }
        return expected == null || expected != first.paidWon() ? RestoreReviewReason.AMOUNT_MISMATCH : null;
    }

    /**
     * 업체가 이미 전액 환급한 회차의 결제를 확인했다. 복원 전에 결제하고 환급한 회차일 수 있으므로 결제 실패로 처리해 다시 결제하지 않고 관리자가 확인하게 한다. 정기 결제와 주문을 잠근 트랜잭션에서
     * 호출한다.
     *
     * @return 확인하게 했는지. 그런 결제가 없거나 관리자가 이미 확인했으면 거짓이다
     */
    boolean reviewRefunded(StoredSubscription subscription, StoredOrder order, int cycleNo) {
        List<RestoreReviewPayment> refunded = store.refundedBeforeRestore(order.id());
        if (refunded.isEmpty() || Objects.equals(subscription.restoration()
                .clearedCycleNo(), cycleNo)) {
            return false;
        }
        review(subscription, cycleNo, RestoreReviewReason.REFUNDED, new FoundPayments(order.totalWon(), refunded));
        return true;
    }

    private void exhausted(Target target) {
        StoredSubscription subscription = lock(target);
        if (subscription != null) {
            review(subscription, target.cycleNo(), RestoreReviewReason.ATTEMPTS_EXHAUSTED, new FoundPayments(null, List
                    .of()));
        }
    }

    private void review(StoredSubscription subscription, int cycleNo, RestoreReviewReason reason,
            FoundPayments found) {
        store.markReview(subscription.id(), reason, cycleNo, found.toJson());
        log.warn("정기 결제의 회차를 결제하지 않습니다. 관리자가 정기 결제의 상세 화면에서 확인해야 합니다: 정기 결제 {}, {}회차, {}", subscription.id(),
                cycleNo, reason);
        auditLog.record(AuditEntry.builder(SubscriptionAuditAction.RESTORE_REVIEW)
                .actor(AuditActor.system())
                .target(SubscriptionAuditAction.SUBSCRIPTION, subscription.id())
                .detail("cycle", cycleNo)
                .detail("reason", reason.name())
                .build());
    }

    /** 조회한 뒤에도 같은 회차를 기다리고 있으면 잠근다. 다른 곳에서 처리하고 있으면 다음 작업에서 다시 조회한다. */
    private @Nullable StoredSubscription lock(Target target) {
        long id = target.subscription()
                .id();
        Long memberId = target.subscription()
                .memberIdOrNull();
        if ((memberId != null && !store.tryLockMember(memberId)) || !store.tryLock(id)) {
            return null;
        }
        StoredSubscription subscription = ending.lockRows(id);
        boolean changed = subscription.ended() || subscription.restoration()
                .review() != null || subscription.currentCycleNo() + 1 != target.cycleNo();
        return changed ? null : subscription;
    }

    /**
     * 관리자가 발견한 결제의 확인을 끝낸다. 이용 중이면 업체에 다시 조회해 모두 환급했을 때만 끝낸다: 결제가 남아 있는 회차를 관리자의 선택으로도 다시 결제하지 않는다. 종료했으면 더 결제하지 않으므로
     * 바로 끝내지만, 업체에 결제가 남아 있으면 환급 여부 확인으로 넘긴다. 트랜잭션 밖에서 호출한다.
     */
    void clear(long subscriptionId) {
        PaymentGateway.requireOutsideTransaction();
        StoredSubscription found = store.require(subscriptionId);
        RestoreReviewReason reason = requireReview(found);
        int cycleNo = Objects.requireNonNull(found.restoration()
                .reviewCycleNo());
        if (!found.ended() && reason == RestoreReviewReason.ATTEMPTS_EXHAUSTED) {
            throw CommerceErrors.conflict("restore-review-exhausted");
        }
        List<RestoreReviewPayment> remaining = remaining(target(found, cycleNo));
        if (!found.ended() && !remaining.isEmpty()) {
            throw CommerceErrors.coded(CommerceErrors.RESTORE_REVIEW_NOT_REFUNDED, "restore-review-not-refunded");
        }
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = ending.lock(subscriptionId);
            requireReview(subscription);
            if (subscription.ended() && !found.ended()) {
                throw CommerceErrors.conflict("subscription-ended");
            }
            store.clearReview(subscriptionId, found.ended() ? null : Integer.valueOf(cycleNo));
            if (!remaining.isEmpty()) {
                store.requireRefundCheck(subscriptionId, new FoundPayments(null, remaining), clock.instant());
            }
            auditLog.record(AuditEntry.builder(SubscriptionAuditAction.RESTORE_CLEAR)
                    .target(SubscriptionAuditAction.SUBSCRIPTION, subscriptionId)
                    .detail("cycle", cycleNo)
                    .detail("reason", reason.name())
                    .detail("remaining", remaining.size())
                    .build());
        });
    }

    private static RestoreReviewReason requireReview(StoredSubscription subscription) {
        RestoreReviewReason reason = subscription.restoration()
                .review();
        if (reason == null) {
            throw CommerceErrors.conflict("restore-review-none");
        }
        return reason;
    }

    /** 이 회차의 결제 가운데 업체에서 모두 환급하지 않은 것. 조회하지 못하면 확인을 끝내지 않는다. */
    private List<RestoreReviewPayment> remaining(Target target) {
        List<Inquired> inquired;
        try {
            inquired = inquire(target);
        } catch (UnavailableException e) {
            log.warn("결제대행 업체에 조회하지 못해 발견한 결제의 확인을 끝내지 못했습니다: 정기 결제 {}", target.subscription()
                    .id(), e);
            throw CommerceErrors.coded(CommerceErrors.RESTORE_REVIEW_UNAVAILABLE, "restore-review-unavailable");
        }
        return inquired.stream()
                .filter(found -> found.paid() && !found.refundedWhole())
                .map(Inquired::toDto)
                .toList();
    }
}
