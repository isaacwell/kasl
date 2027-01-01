package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.CancellationChoice;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderCompletion;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.OrderVoids;
import dev.isaacwell.kasl.commerce.internal.RecurringRefundSettings;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RefundCheckDecision;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.withdrawal.SubscriptionLink;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.replay.ReplayContext;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.sales.SalesBusinessDays;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 정기 결제의 해지와 종료. 종료한 뒤에 결제하지 않게, 상태를 변경하는 트랜잭션에서 진행 중인 회차 주문을 함께 무효로 한다. 업체가 이미 결제했으면 무효인 주문의 결제로 발견되어 전액 취소된다.
 */
class SubscriptionEnding implements SubscriptionLink {

    private static final int LAST_ORDERS = 2;

    private final SubscriptionStore store;

    private final PriceConsentStore consents;

    private final CredentialStore credentials;

    private final SubscriptionNotices notices;

    private final OrderStore orders;

    private final OrderVoids voids;

    private final OrderHandlers handlers;

    private final OrderCompletion completion;

    private final Supplier<RefundOperations> refunds;

    private final RecurringRefundSettings settings;

    private final Supplier<@Nullable SalesBusinessDays> businessDays;

    private final SalesLookup sales;

    private final PaymentTasks tasks;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    SubscriptionEnding(SubscriptionStore store, PriceConsentStore consents, CredentialStore credentials,
            SubscriptionNotices notices, OrderStore orders, OrderVoids voids, OrderHandlers handlers,
            OrderCompletion completion, Supplier<RefundOperations> refunds, RecurringRefundSettings settings,
            Supplier<@Nullable SalesBusinessDays> businessDays, SalesLookup sales, PaymentTasks tasks,
            CommerceReplay replay, AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        this.store = store;
        this.consents = consents;
        this.credentials = credentials;
        this.notices = notices;
        this.orders = orders;
        this.voids = voids;
        this.handlers = handlers;
        this.completion = completion;
        this.refunds = refunds;
        this.settings = settings;
        this.businessDays = businessDays;
        this.sales = sales;
        this.tasks = tasks;
        this.replay = replay;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 종료의 내용.
     *
     * @param reason
     *            이유
     * @param choice
     *            지금 해지한 방법. 해지가 아니면 {@code null}
     * @param by
     *            처리한 사람
     * @param text
     *            설명
     * @param refund
     *            이용하지 않은 기간의 금액을 환급하는지
     */
    record Ending(EndReason reason, @Nullable CancellationChoice choice, String by, @Nullable String text,
            boolean refund) {

        static Ending automatic(EndReason reason) {
            return new Ending(reason, null, SYSTEM, null, false);
        }
    }

    /** 사람이 아니라 작업이 처리했음을 나타내는 값. */
    static final String SYSTEM = "system";

    /** 사이트가 허용하는 해지의 방법. */
    List<CancellationChoice> choices() {
        return sales.recurring() == RecurringPayment.PERIOD_END_OR_REFUND
                ? List.of(CancellationChoice.PERIOD_END, CancellationChoice.IMMEDIATE_REFUND)
                : List.of(CancellationChoice.IMMEDIATE_REFUND);
    }

    /**
     * 해지한다.
     *
     * @param memberId
     *            구매자인 회원. 다른 회원의 정기 결제이면 404다. 확인하지 않으면 {@code null}
     * @param shownWon
     *            해지하는 사람이 화면에서 확인한 환급액. 화면에서 해지하는 것이 아니면 {@code null}
     */
    void cancel(long subscriptionId, @Nullable Long memberId, CancellationChoice choice, boolean bySeller,
            @Nullable String text, String by, @Nullable Long shownWon) {
        if (memberId != null) {
            store.requireOwn(subscriptionId, memberId);
        }
        settlePaid(subscriptionId);
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = lock(subscriptionId);
            if (memberId != null && !memberId.equals(subscription.memberIdOrNull())) {
                throw new NotFoundException();
            }
            if (subscription.ended()) {
                throw CommerceErrors.conflict("subscription-ended");
            }
            if (!choices().contains(choice)) {
                throw CommerceErrors.conflict("cancel-choice");
            }
            if (choice == CancellationChoice.IMMEDIATE_REFUND) {
                LocalDate today = KstTime.today(clock);
                requireShown(refund(subscription, today).refundWon(), shownWon);
                end(subscription, new Ending(bySeller ? EndReason.SELLER : EndReason.BUYER_REFUND, choice, by, text,
                        true), today);
            } else {
                requireShown(0, shownWon);
                schedule(subscription, by);
            }
        });
    }

    /** 확인한 환급액과 지금의 환급액이 다르면 다시 확인하게 한다: 화면을 표시한 뒤 자정이 지났거나 다른 환급이 있었다. */
    private static void requireShown(long refundWon, @Nullable Long shownWon) {
        if (shownWon != null && shownWon != refundWon) {
            throw CommerceErrors.refundChanged(refundWon);
        }
    }

    private void schedule(StoredSubscription subscription, String by) {
        if (subscription.cancelChoiceOrNull() == CancellationChoice.PERIOD_END) {
            throw CommerceErrors.conflict("cancel-already-scheduled");
        }
        if (subscription.currentPeriodEnd()
                .isBefore(KstTime.today(clock))) {
            // 결제한 기간이 이미 끝났고 다음 회차를 결제하지 못하고 있다. 예약할 기간이 남아 있지 않다
            end(subscription, new Ending(EndReason.BUYER_PERIOD_END, CancellationChoice.PERIOD_END, by, null, false));
            return;
        }
        Instant now = clock.instant();
        store.markCancelScheduled(subscription, by, now);
        replay.subscription(CommerceReplay.CANCEL_SCHEDULE, subscription.id(), Map.of("orderNumber", subscription
                .firstOrderNumber(), "requestedAt", now.toString()));
        closeNextOrder(subscription, VoidCause.PAYMENT_FAILED, "구매자가 정기 결제를 해지함", by);
        notices.cancelScheduled(store.require(subscription.id()));
        auditLog.record(AuditEntry.builder(SubscriptionAuditAction.CANCEL_SCHEDULE)
                .target(SubscriptionAuditAction.SUBSCRIPTION, subscription.id())
                .detail("endsOn", subscription.currentPeriodEnd()
                        .toString())
                .build());
    }

    /** 해지 예약을 취소한다. 결제한 기간이 지났으면 이미 종료된 것과 같아 취소하지 못한다. */
    void undo(long subscriptionId, long memberId) {
        transaction.executeWithoutResult(status -> {
            store.requireOwn(subscriptionId, memberId);
            StoredSubscription subscription = lock(subscriptionId);
            if (subscription.status() != SubscriptionStatus.CANCEL_SCHEDULED) {
                throw CommerceErrors.conflict(subscription.ended() ? "subscription-ended" : "cancel-not-scheduled");
            }
            if (subscription.currentPeriodEnd()
                    .isBefore(KstTime.today(clock))
                    || store.orderOfCycle(subscriptionId, subscription.currentCycleNo()
                            + 1)
                            .isPresent()) {
                throw CommerceErrors.conflict("cancel-undo-late");
            }
            store.undoCancel(subscription);
            StoredSubscription active = store.require(subscriptionId);
            notices.cancelUndone(active);
            auditLog.record(AuditEntry.builder(SubscriptionAuditAction.CANCEL_UNDO)
                    .target(SubscriptionAuditAction.SUBSCRIPTION, subscriptionId)
                    .build());
        });
    }

    /**
     * 회원이 탈퇴했다. 탈퇴를 처리하는 트랜잭션에서 모두 바로 종료하고 이용하지 않은 기간의 금액을 환급한다. 해지를 예약한 것도 같다. 복원 뒤에 탈퇴를 다시 적용하는 것이면 그때 이미 환급했을 수 있으므로
     * 환급하지 않고 관리자가 확인하게 한다.
     */
    void memberLeft(long memberId) {
        Instant leftAt = ReplayContext.current()
                .map(ReplayRecord::at)
                .orElse(null);
        for (StoredSubscription found : store.ofMember(memberId)) {
            if (leftAt != null) {
                replayEnd(found.id(), EndReason.MEMBER_LEFT, leftAt);
            } else if (!found.ended()) {
                StoredSubscription subscription = lock(found.id());
                if (!subscription.ended()) {
                    end(subscription,
                            new Ending(EndReason.MEMBER_LEFT, null, OrderActors.member(memberId), null, true));
                }
            }
        }
    }

    /** 해지를 예약했고 결제한 기간이 끝난 것을 종료한다. */
    void endPeriod(long subscriptionId) {
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = lock(subscriptionId);
            if (subscription.status() == SubscriptionStatus.CANCEL_SCHEDULED && subscription
                    .currentPeriodEnd()
                    .isBefore(KstTime.today(clock))) {
                end(subscription, Ending.automatic(EndReason.BUYER_PERIOD_END));
            }
        });
    }

    @Override
    public void lockForOrder(long orderId) {
        orders.require(orderId)
                .subscriptionId()
                .ifPresent(store::lock);
    }

    @Override
    public void withdrawn(StoredOrder order, String actor) {
        Long subscriptionId = order.subscriptionIdOrNull();
        if (subscriptionId == null) {
            return;
        }
        StoredSubscription subscription = lock(subscriptionId);
        // 앞선 회차의 청약철회는 지금 이용하는 기간의 계약과 관계가 없다
        if (!subscription.ended() && Integer.valueOf(subscription.currentCycleNo())
                .equals(order.cycleNoOrNull())) {
            end(subscription, new Ending(EndReason.WITHDRAWAL, null, actor, null, false));
        }
    }

    /** 처리의 순서대로 잠근다: 정기 결제의 처리, 마지막 두 회차의 주문, 정기 결제의 행. */
    StoredSubscription lock(long subscriptionId) {
        store.lock(subscriptionId);
        return lockRows(subscriptionId);
    }

    /** 이미 정기 결제의 처리를 잠근 트랜잭션에서 주문과 행을 잠근다. */
    StoredSubscription lockRows(long subscriptionId) {
        List<Long> cycles = store.ordersOf(subscriptionId);
        cycles.subList(Math.max(0, cycles.size() - LAST_ORDERS), cycles.size())
                .forEach(orders::lock);
        return store.lockRow(subscriptionId);
    }

    /** 결제되었지만 아직 확인하지 않은 회차가 있으면 먼저 확인한다. 그대로 해지하면 이용하지 않은 회차의 결제가 취소되고 앞 회차의 환급액이 달라진다. */
    private void settlePaid(long subscriptionId) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            return;
        }
        StoredSubscription subscription = store.require(subscriptionId);
        store.orderOfCycle(subscriptionId, subscription.currentCycleNo() + 1)
                .filter(orderId -> orders.require(orderId)
                        .status() == OrderStatus.PENDING && orders.attempts(orderId)
                                .contains(AttemptStatus.PAID))
                .ifPresent(completion::completePaid);
    }

    /** 종료한다. 잠근 트랜잭션에서 호출한다. */
    void end(StoredSubscription subscription, Ending ending) {
        end(subscription, ending, KstTime.today(clock));
    }

    /** 환급액을 계산한 날을 지정해 종료한다. 처리하는 동안 자정이 지나도 확인한 금액을 환급한다. */
    private void end(StoredSubscription subscription, Ending ending, LocalDate refundDay) {
        Instant now = clock.instant();
        // 상태를 먼저 변경한다: 회차 주문을 무효로 할 때 호출되는 처리가 다시 종료하지 않는다
        store.markEnded(subscription, ending.reason(), ending.choice(), ending.by(), ending.text(), now);
        replay.subscription(CommerceReplay.SUBSCRIPTION_END, subscription.id(), Map.of("orderNumber", subscription
                .firstOrderNumber(), "reason",
                ending.reason()
                        .name(),
                "endedAt", now.toString()));
        consents.lapseAll(subscription.id());
        credentials.closePending(subscription.firstOrderId());
        closeNextOrder(subscription, endCause(ending.reason()), "정기 결제가 종료됨", ending.by());
        UsageRefund refund = ending.refund() ? refund(subscription, refundDay) : null;
        LocalDate dueOn = refund == null || refund.refundWon() == 0 ? null : refundDueOn(KstTime.toDate(now));
        if (refund != null && refund.refundWon() > 0) {
            requestRefund(subscription, refund, dueOn, ending);
        }
        notices.ended(subscription, ending.reason(), ending.text(), refund, dueOn);
        AuditEntry.Builder entry = AuditEntry.builder(SubscriptionAuditAction.END)
                .target(SubscriptionAuditAction.SUBSCRIPTION, subscription.id())
                .detail("reason", ending.reason()
                        .name());
        if (SYSTEM.equals(ending.by())) {
            entry.actor(AuditActor.system());
        }
        if (ending.text() != null) {
            entry.detail("text", ending.text());
        }
        if (refund != null) {
            entry.detail("refundWon", refund.refundWon());
        }
        auditLog.record(entry.build());
        StoredSubscription ended = store.require(subscription.id());
        handlers.site(handler -> handler.subscriptionEnded(ended));
    }

    /** 지금 종료하면 환급할 금액. */
    UsageRefund refund(StoredSubscription subscription, LocalDate today) {
        long[] amounts = store.orderOfCycle(subscription.id(), subscription.currentCycleNo())
                .map(store::paidAndRefunded)
                .orElse(new long[]{0, 0});
        return UsageRefund.of(amounts[0], amounts[1], subscription.periods()
                .of(subscription.currentCycleNo()), today, settings.cancelDayUsed(), settings.roundedUp());
    }

    /** 종료할 때 같은 결제의 다른 환급이 진행 중이라 요청하지 못한 환급을 요청한다. 종료한 날을 기준으로 다시 계산한다. */
    void requestDeferredRefund(long subscriptionId) {
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = lock(subscriptionId);
            Instant endedAt = subscription.endedAtOrNull();
            long orderId = store.orderOfCycle(subscriptionId, subscription.currentCycleNo())
                    .orElseThrow();
            if (endedAt == null || store.hasOpenRefund(orderId)) {
                return;
            }
            UsageRefund refund = refund(subscription, KstTime.toDate(endedAt));
            if (refund.refundWon() > 0) {
                requestRefund(subscription, refund, refundDueOn(KstTime.toDate(endedAt)), Ending.automatic(Objects
                        .requireNonNull(subscription.endReasonOrNull())));
            }
        });
    }

    /**
     * 다시 적용으로 종료한 정기 결제의 환급을 확인한다.
     *
     * @param shownWon
     *            환급을 요청할 때 화면에서 확인한 금액. 환급할 것이 없음을 확인했으면 {@code null}
     */
    void checkRefund(long subscriptionId, @Nullable Long shownWon, String by) {
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = lock(subscriptionId);
            StoredSubscription.Restoration restoration = subscription.restoration();
            Instant endedAt = subscription.endedAtOrNull();
            EndReason reason = subscription.endReasonOrNull();
            if (restoration.refundCheckSince() == null || endedAt == null || reason == null) {
                throw CommerceErrors.conflict("refund-check-none");
            }
            if (restoration.refundCheckedAt() != null) {
                throw CommerceErrors.conflict("refund-check-done");
            }
            if (shownWon != null) {
                LocalDate endedOn = KstTime.toDate(endedAt);
                long orderId = store.orderOfCycle(subscriptionId, subscription.currentCycleNo())
                        .orElseThrow();
                if (store.hasOpenRefund(orderId)) {
                    throw CommerceErrors.conflict("refund-in-progress");
                }
                UsageRefund refund = refund(subscription, endedOn);
                requireShown(refund.refundWon(), shownWon);
                requestRefund(subscription, refund, refundDueOn(endedOn), new Ending(reason, null, by, null, true));
            }
            RefundCheckDecision decision = shownWon == null
                    ? RefundCheckDecision.CONFIRMED
                    : RefundCheckDecision.REQUESTED;
            store.markRefundChecked(subscriptionId, decision, by, clock.instant());
            auditLog.record(AuditEntry.builder(SubscriptionAuditAction.REFUND_CHECK)
                    .target(SubscriptionAuditAction.SUBSCRIPTION, subscriptionId)
                    .detail("decision", decision.name())
                    .detail("refundWon", shownWon)
                    .build());
        });
    }

    /** 다시 적용에서 처리한 사람을 나타내는 값. */
    private static final String REPLAY = "replay";

    /**
     * 백업 뒤의 종료를 복원한 DB에 다시 적용한다. 구매자는 이미 통지를 받았고 환급도 처리했을 수 있으므로 통지를 발송하지 않고 환급을 요청하지 않는다. 환급하는 종료였으면 관리자가 확인하게 한다. 백업할
     * 때 결제 중이던 다음 회차는 그 뒤에 결제되어 이용했을 수 있으므로 무효로 하지 않는다: 결제가 확정되면 주문을 확인하고, 환급할지는 관리자가 정한다.
     *
     * @return 종료했는지. 이미 종료했으면 거짓이다
     */
    boolean replayEnd(long subscriptionId, EndReason reason, Instant endedAt) {
        StoredSubscription subscription = lock(subscriptionId);
        if (subscription.ended()) {
            return false;
        }
        store.markEnded(subscription, reason, null, REPLAY, null, endedAt);
        boolean paying = paying(subscription);
        if (refunding(reason) || paying) {
            store.requireRefundCheck(subscriptionId, clock.instant());
        }
        consents.lapseAll(subscriptionId);
        credentials.closePending(subscription.firstOrderId());
        if (!paying) {
            voidNextOrder(subscription, endCause(reason), "정기 결제가 종료됨", REPLAY);
        }
        auditReplay(SubscriptionAuditAction.END, subscriptionId, reason.name());
        StoredSubscription ended = store.require(subscriptionId);
        handlers.site(handler -> handler.subscriptionEnded(ended));
        return true;
    }

    /**
     * 백업 뒤의 해지 예약을 복원한 DB에 다시 적용한다. 통지를 발송하지 않는다. 결제에 실패해 기다리던 다음 회차의 주문이 있으면 그대로 둔다: 백업 뒤에 다시 시도해 결제하고 예약했을 수 있으므로,
     * 결제한 기간이 끝날 때 업체에 조회해 결제가 있으면 그 주문에 반영하고 없으면 종료하면서 무효로 한다.
     *
     * @return 예약했는지. 이미 예약했거나 종료했으면 거짓이다
     */
    boolean replaySchedule(long subscriptionId, Instant requestedAt) {
        StoredSubscription subscription = lock(subscriptionId);
        if (!subscription.renewing()) {
            return false;
        }
        store.markCancelScheduled(subscription, REPLAY, requestedAt);
        auditReplay(SubscriptionAuditAction.CANCEL_SCHEDULE, subscriptionId, null);
        return true;
    }

    /** 종료하면서 환급하는 이유인지. */
    private static boolean refunding(EndReason reason) {
        return reason == EndReason.BUYER_REFUND || reason == EndReason.SELLER || reason == EndReason.MEMBER_LEFT;
    }

    private static VoidCause endCause(EndReason reason) {
        return reason == EndReason.MEMBER_LEFT ? VoidCause.BUYER_LEFT : VoidCause.PAYMENT_FAILED;
    }

    /** 다음 회차의 주문이 결제되었거나 결제의 결과를 기다리는 중인지. */
    private boolean paying(StoredSubscription subscription) {
        return store.orderOfCycle(subscription.id(), subscription.currentCycleNo() + 1)
                .map(orders::lock)
                .filter(next -> next.status() == OrderStatus.PENDING)
                .map(next -> orders.lockAttempts(next.id()))
                .orElse(List.of())
                .stream()
                .anyMatch(attempt -> attempt.checking() || attempt == AttemptStatus.PAID);
    }

    /** 다시 적용할 때 결과를 기다리게 한 다음 회차가 결제되지 않았으면 그 주문을 무효로 한다. 환급하지 않는 종료였으면 확인할 환급도 없다. */
    void closeUnpaidCycle(long subscriptionId) {
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = lock(subscriptionId);
            EndReason reason = subscription.endReasonOrNull();
            if (reason == null || paying(subscription)) {
                return;
            }
            voidNextOrder(subscription, endCause(reason), "정기 결제가 종료됨", REPLAY);
            if (!refunding(reason)) {
                store.withdrawRefundCheck(subscriptionId);
            }
        });
    }

    private void auditReplay(SubscriptionAuditAction action, long subscriptionId, @Nullable String reason) {
        AuditEntry.Builder entry = AuditEntry.builder(action)
                .actor(AuditActor.system())
                .target(SubscriptionAuditAction.SUBSCRIPTION, subscriptionId)
                .detail("replayed", true);
        if (reason != null) {
            entry.detail("reason", reason);
        }
        auditLog.record(entry.build());
    }

    private void requestRefund(StoredSubscription subscription, UsageRefund refund, @Nullable LocalDate dueOn,
            Ending ending) {
        long orderId = store.orderOfCycle(subscription.id(), subscription.currentCycleNo())
                .orElseThrow();
        if (store.hasOpenRefund(orderId)) {
            // 결제마다 환급을 하나씩 처리한다. 해지를 거부하지 않고, 그 환급이 끝나면 주기 작업이 요청한다
            return;
        }
        refunds.get()
                .request(new RefundOperations.Command(orderId, refund.refundWon(), RefundReason.SUBSCRIPTION_CANCEL,
                        ending.text(), null, RefundDue.single(dueOn), null, refund.toJson(), ending.by()));
    }

    private @Nullable LocalDate refundDueOn(LocalDate from) {
        SalesBusinessDays days = businessDays.get();
        return days == null
                ? null
                : days.add(from, ComplianceDefaults.REFUND_BUSINESS_DAYS)
                        .orElse(null);
    }

    /** 진행 중인 다음 회차의 주문을 끝낸다. 이미 결제되었으면 커밋한 뒤 결제를 취소하고, 결과를 모르면 나중에 결제로 확인될 때 취소된다. */
    private void closeNextOrder(StoredSubscription subscription, VoidCause cause, String reason, String by) {
        Long paid = voidNextOrder(subscription, cause, reason, by);
        if (paid != null) {
            tasks.afterCommit(() -> refunds.get()
                    .cancelPayment(paid, reason));
        }
    }

    /** 진행 중인 다음 회차의 주문을 무효로 한다. 이미 결제되었으면 그대로 두고 그 주문을 돌려준다. */
    private @Nullable Long voidNextOrder(StoredSubscription subscription, VoidCause cause, String reason, String by) {
        StoredOrder order = store.orderOfCycle(subscription.id(), subscription.currentCycleNo() + 1)
                .map(orders::lock)
                .filter(next -> next.status() == OrderStatus.PENDING)
                .orElse(null);
        if (order == null) {
            return null;
        }
        if (orders.lockAttempts(order.id())
                .contains(AttemptStatus.PAID)) {
            return order.id();
        }
        voids.voidSettled(order.id(), cause, reason, by);
        return null;
    }
}
