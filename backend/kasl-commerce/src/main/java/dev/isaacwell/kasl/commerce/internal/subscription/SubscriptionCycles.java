package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.PaymentOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 회차의 결제. 회차 주문과 결제 시도를 한 트랜잭션에서 만들고 커밋한 뒤 업체를 호출하므로, 어디에서 종료되어도 회차마다 주문이 하나이고 결제의 참조 번호가 남는다. 결과를 모르는 결제는 다시 요청하지 않고
 * 조회만 한다.
 */
class SubscriptionCycles {

    /** 첫 실패 뒤에 다시 시도하는 횟수. 하루에 한 번이고, 마지막 시도까지 실패하면 종료한다. */
    static final int RETRIES = 3;

    /** 구매자가 결제 수단을 변경해 바로 시도하는 것은 이 수보다 적게 시도했을 때만 한다. 예정된 재시도에 사용할 참조 번호를 남겨 둔다. */
    private static final int IMMEDIATE_LIMIT = 6;

    private final SubscriptionStore store;

    private final CycleOrders cycles;

    private final CycleCharging charging;

    private final CycleProbe probe;

    private final RestoreGuard guard;

    private final ConsentTiming timing;

    private final SubscriptionNotices notices;

    private final SubscriptionEnding ending;

    private final OrderStore orders;

    private final OrderCompletion completion;

    private final Supplier<PaymentOperations> payments;

    private final TransactionTemplate transaction;

    private final Clock clock;

    SubscriptionCycles(SubscriptionStore store, CycleOrders cycles, CycleCharging charging, CycleProbe probe,
            RestoreGuard guard, ConsentTiming timing, SubscriptionNotices notices, SubscriptionEnding ending,
            OrderStore orders, OrderCompletion completion, Supplier<PaymentOperations> payments,
            TransactionTemplate transaction, Clock clock) {
        this.store = store;
        this.cycles = cycles;
        this.charging = charging;
        this.probe = probe;
        this.guard = guard;
        this.timing = timing;
        this.notices = notices;
        this.ending = ending;
        this.orders = orders;
        this.completion = completion;
        this.payments = payments;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 만든 회차. 결제할 금액이 없으면 결제 시도가 없다. */
    private record Opened(long orderId, @Nullable Long paymentId) {
    }

    /**
     * 결제일이 된 다음 회차를 결제한다. 이미 결제한 회차가 아닌지 업체에 먼저 조회한다. 트랜잭션 밖에서 호출한다.
     *
     * @param force
     *            결제일과 결제 전 알림을 기다리지 않는지. 개발 환경에서만 사용한다
     */
    void charge(long subscriptionId, boolean force) {
        CycleProbe.Clear clear = null;
        if (probeNeeded(store.require(subscriptionId), force)) {
            clear = probe.check(subscriptionId, subscription -> chargeable(subscription, force));
            if (clear == null) {
                return;
            }
        }
        CycleProbe.Clear checked = clear;
        Opened opened = transaction.execute(status -> open(subscriptionId, force, checked));
        if (opened == null) {
            return;
        }
        if (opened.paymentId() == null) {
            completion.completeFree(opened.orderId(), List.of());
        } else {
            run(subscriptionId, opened.paymentId());
        }
    }

    private boolean chargeable(StoredSubscription subscription, boolean force) {
        LocalDate chargeOn = subscription.nextChargeOnOrNull();
        return subscription.status() == SubscriptionStatus.ACTIVE && subscription.restoration()
                .review() == null && chargeOn != null && (force || !chargeOn.isAfter(KstTime.today(clock)));
    }

    /**
     * 지금 결제할 금액이 있을 때만 조회한다. 결제할 금액이 없어도 복원 전에 결제했을 수 있는 회차이면 조회한다: 금액을 변경하는 동의의 기록이 사라져 무료로 계산되었을 수 있다. 구매자의 응답을 기다리는
     * 동안은 결제하지 않으므로, 복원 전에 결제했을 수 있는 회차가 아니면 매시간 조회하지 않는다.
     */
    private boolean probeNeeded(StoredSubscription subscription, boolean force) {
        if (!chargeable(subscription, force)) {
            return false;
        }
        CycleCharging.Terms terms = charging.terms(subscription, subscription.currentCycleNo() + 1, !force);
        PriceConsent change = terms.change();
        if (change == null) {
            return terms.price()
                    .amountWon() > 0 || mayHaveRenewed(subscription);
        }
        return force || !waiting(change) || mayHaveRenewed(subscription);
    }

    /** 무료·할인 회차가 끝나는 변경이고 구매자가 응답할 시간이 남았는지. */
    private boolean waiting(PriceConsent change) {
        return change.status() == PriceConsentStatus.PENDING && change.introEnded() && !timing.over(change);
    }

    /** 다음 회차를 복원하기 전에 결제했을 수 있는지: 복원을 감지한 날까지 그 회차가 시작했다. */
    private boolean mayHaveRenewed(StoredSubscription subscription) {
        Instant detectedAt = guard.detectedAt();
        return detectedAt != null && !subscription.periods()
                .startOf(subscription.currentCycleNo() + 1)
                .isAfter(KstTime.toDate(detectedAt));
    }

    /**
     * 해지를 예약했고 결제한 기간이 끝난 것을 종료한다. 백업 뒤에 다음 회차를 결제하고 해지를 예약했을 수 있으면 먼저 조회한다: 결제한 회차가 있으면 그 회차가 끝날 때 종료한다. 트랜잭션 밖에서
     * 호출한다.
     */
    void endPeriod(long subscriptionId) {
        StoredSubscription found = store.require(subscriptionId);
        boolean probed = found.restoration()
                .review() == null && mayHaveRenewed(found);
        if (probed && probe.check(subscriptionId, subscription -> subscription
                .status() == SubscriptionStatus.CANCEL_SCHEDULED) == null) {
            return;
        }
        ending.endPeriod(subscriptionId);
    }

    private void run(long subscriptionId, long paymentId) {
        if (payments.get()
                .charge(paymentId) == AttemptStatus.FAILED) {
            settleFailure(subscriptionId);
        }
    }

    private @Nullable Opened open(long subscriptionId, boolean force, CycleProbe.@Nullable Clear clear) {
        Long memberId = store.require(subscriptionId)
                .memberIdOrNull();
        if ((memberId != null && !store.tryLockMember(memberId)) || !store.tryLock(subscriptionId)) {
            return null;
        }
        StoredSubscription subscription = ending.lockRows(subscriptionId);
        if (!chargeable(subscription, force)) {
            return null;
        }
        int cycleNo = subscription.currentCycleNo() + 1;
        CycleCharging.Terms found = charging.terms(subscription, cycleNo, !force);
        PriceConsent change = found.change();
        if (!force && change != null && waiting(change)) {
            // 무료·할인 회차를 더 제공하지 않으면서 응답할 시간을 보장한다: 결제와 종료를 모두 미룬다
            notices.requestConsent(subscription);
            return null;
        }
        CycleCharging.Terms terms = charging.postponed(subscription, found);
        CyclePrice price = terms.price();
        if (!force && !told(subscription, cycleNo, terms.change(), price, KstTime.today(clock))) {
            return null;
        }
        if ((price.end() || price.amountWon() > 0) && !allowed(subscriptionId, cycleNo, clear)) {
            return null;
        }
        if (price.end()) {
            ending.end(subscription, SubscriptionEnding.Ending.automatic(EndReason.NO_CONSENT));
            return null;
        }
        StoredOrder order = charging.open(subscription, cycleNo, terms);
        store.markCharging(subscriptionId);
        return new Opened(order.id(), price.amountWon() == 0 || clear == null
                ? null
                : openCharge(order, subscription, clear));
    }

    /** 새로 결제해도 되는지: 복원 뒤의 보류가 없고, 업체에 조회한 뒤에 같은 회차를 다른 곳에서 결제하지 않았다. */
    private boolean allowed(long subscriptionId, int cycleNo, CycleProbe.@Nullable Clear clear) {
        return clear != null && clear.cycleNo() == cycleNo && store.lastAttemptNo(subscriptionId, cycleNo) < clear
                .number() && !guard.held();
    }

    /**
     * 결제하기 전에 구매자에게 알렸는지. 알리지 않았으면 지금 알리고 결제는 다음 날로 미룬다: 작업이 멈췄다가 다시 실행되어도 알리지 않은 결제가 없다. 결제 예정일이 지난 뒤 구매자가 금액과 날짜를
     * 확인하고 동의했으면 다시 알리지 않는다.
     */
    private boolean told(StoredSubscription subscription, int cycleNo, @Nullable PriceConsent change,
            CyclePrice price, LocalDate today) {
        if (price.end() || price.amountWon() == 0 || agreedLate(change) || notices.toldBefore(subscription, cycleNo,
                today)) {
            return true;
        }
        notices.preCharge(subscription);
        return false;
    }

    private static boolean agreedLate(@Nullable PriceConsent change) {
        Instant at = change == null || change.status() != PriceConsentStatus.CONSENTED ? null : change.respondedAt();
        return change != null && at != null && !KstTime.toDate(at)
                .isBefore(change.appliesOn());
    }

    private long openCharge(StoredOrder order, StoredSubscription subscription, CycleProbe.Clear clear) {
        Long credentialId = subscription.credentialId();
        if (credentialId == null) {
            throw CommerceErrors.conflict("payment-method-missing");
        }
        return payments.get()
                .openServerCharge(order, credentialId,
                        new PaymentOperations.CycleAttempt(CycleReferences.of(subscription
                                .chargeSeed(), clear.cycleNo(), clear.number()), clear.number()));
    }

    /**
     * 결제하지 못한 회차를 다시 결제한다. 트랜잭션 밖에서 호출한다.
     *
     * @param scheduled
     *            예정된 재시도인지. 거짓이면 구매자가 결제 수단을 변경해 바로 한 번 시도하는 것이고, 재시도의 횟수에 포함하지 않는다
     */
    void retry(long subscriptionId, boolean scheduled) {
        CycleProbe.Clear clear = probe.check(subscriptionId, subscription -> retryable(subscription, scheduled));
        if (clear == null) {
            return;
        }
        Long paymentId = transaction.execute(status -> openRetry(subscriptionId, scheduled, clear));
        if (paymentId != null) {
            run(subscriptionId, paymentId);
        }
    }

    private boolean retryable(StoredSubscription subscription, boolean scheduled) {
        LocalDate retryOn = subscription.nextRetryOn();
        if (subscription.status() != SubscriptionStatus.PAYMENT_FAILED || subscription.restoration()
                .review() != null || retryOn == null) {
            return false;
        }
        return scheduled
                ? !retryOn.isAfter(KstTime.today(clock))
                : store.lastAttemptNo(subscription.id(), subscription.currentCycleNo() + 1) < IMMEDIATE_LIMIT;
    }

    private @Nullable Long openRetry(long subscriptionId, boolean scheduled, CycleProbe.Clear clear) {
        if (!store.tryLock(subscriptionId)) {
            return null;
        }
        StoredSubscription subscription = ending.lockRows(subscriptionId);
        if (!retryable(subscription, scheduled) || !allowed(subscriptionId, subscription.currentCycleNo() + 1,
                clear)) {
            return null;
        }
        StoredOrder order = store.orderOfCycle(subscriptionId, subscription.currentCycleNo() + 1)
                .map(orders::lock)
                .orElseThrow();
        List<AttemptStatus> attempts = orders.lockAttempts(order.id());
        if (order.status() != OrderStatus.PENDING || live(attempts)) {
            return null;
        }
        if (scheduled) {
            store.markRetrying(subscriptionId);
        }
        return openCharge(order, subscription, clear);
    }

    private static boolean live(List<AttemptStatus> attempts) {
        return attempts.stream()
                .anyMatch(attempt -> attempt.checking() || attempt == AttemptStatus.PAID);
    }

    /** 실패로 끝난 결제를 처리한다: 다음 날 다시 시도하거나, 마지막 시도였으면 종료한다. 같은 실패를 두 번 처리하지 않는다. */
    void settleFailure(long subscriptionId) {
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = ending.lock(subscriptionId);
            int cycleNo = subscription.currentCycleNo() + 1;
            StoredOrder order = store.orderOfCycle(subscriptionId, cycleNo)
                    .map(orders::lock)
                    .orElse(null);
            if (!subscription.renewing() || order == null || order.status() != OrderStatus.PENDING || live(orders
                    .lockAttempts(order.id()))) {
                return;
            }
            int attempts = store.failedAttempts(order.id());
            if (attempts > 0 && subscription.restoration()
                    .review() == null && !probe.reviewRefunded(subscription, order, cycleNo)) {
                settle(subscription, order, cycleNo, attempts);
            }
        });
    }

    private void settle(StoredSubscription subscription, StoredOrder order, int cycleNo, int attempts) {
        LocalDate today = KstTime.today(clock);
        LocalDate planned = subscription.nextRetryOn();
        int failures = subscription.chargeFailures() + (planned == null ? 1 : 0);
        LocalDate next = failures > RETRIES
                ? null
                : planned != null && planned.isAfter(today) ? planned : today.plusDays(1);
        if (next == null && guard.held()) {
            // 복원 뒤의 보류를 해제할 때까지 종료하지 않는다. 그 뒤의 작업이 다시 처리한다
            return;
        }
        if (!notices.chargeFailed(subscription, cycleNo, attempts, order.totalWon(), next)) {
            return;
        }
        if (next == null) {
            ending.end(subscription, SubscriptionEnding.Ending.automatic(EndReason.PAYMENT_FAILED));
        } else {
            store.markFailed(subscription, failures, next);
        }
    }

    /** 결제할 금액이 없는데 확인하지 못한 회차를 다시 확인한다. */
    void completeFree(long orderId) {
        completion.completeFree(orderId, List.of());
    }

    /** 공급의 시작과 끝을 기록한다. */
    void recordSupply(long orderId) {
        transaction.executeWithoutResult(status -> {
            StoredOrder order = orders.lock(orderId);
            Long subscriptionId = order.subscriptionIdOrNull();
            if (order.status() == OrderStatus.CONFIRMED && subscriptionId != null) {
                cycles.recordSupply(store.require(subscriptionId), order, clock.instant());
            }
        });
    }
}
