package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.ManualRefund;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RefundOrigin;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundRequest;
import dev.isaacwell.kasl.commerce.RefundStatus;
import dev.isaacwell.kasl.commerce.RefundView;
import dev.isaacwell.kasl.commerce.Refunds;
import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundDtos;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.WithdrawalDtos;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.withdrawal.RefundDeadlines;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.internal.Attempt;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAuditAction;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentGateway;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 환급의 접수. 사이트에 공개하는 {@link Refunds}와 모듈이 사용하는 {@link RefundOperations}가 같은 검사를 거친다.
 */
public class RefundService implements Refunds, RefundOperations {

    /** 계좌번호나 전화번호로 보이는 숫자. */
    private static final Pattern LONG_NUMBER = Pattern.compile("\\d(?:[ -]?\\d){7,}");

    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@]+\\.[^\\s@]+");

    private final RefundStore store;

    private final RefundRunner runner;

    private final AttemptStore attempts;

    private final PaymentGateway gateway;

    private final OrderStore orders;

    private final OrderActors actors;

    private final RefundDeadlines deadlines;

    private final PaymentTasks tasks;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            환급
     * @param runner
     *            업체에 대한 요청
     * @param attempts
     *            결제 시도
     * @param gateway
     *            업체 구현
     * @param orders
     *            주문
     * @param actors
     *            지금 처리하는 사람
     * @param deadlines
     *            법정 환급 기한
     * @param tasks
     *            커밋한 뒤의 실행
     * @param replay
     *            다시 적용 기록
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public RefundService(RefundStore store, RefundRunner runner, AttemptStore attempts, PaymentGateway gateway,
            OrderStore orders, OrderActors actors, RefundDeadlines deadlines, PaymentTasks tasks, CommerceReplay replay,
            AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.runner = runner;
        this.attempts = attempts;
        this.gateway = gateway;
        this.orders = orders;
        this.actors = actors;
        this.deadlines = deadlines;
        this.tasks = tasks;
        this.replay = replay;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public RefundView refund(RefundRequest request) {
        long id = request(new Command(request.orderId(), request.amountWon(), request.reason(), request.reasonText(),
                null, RefundDue.NONE, null, null, actors.current()));
        return view(id);
    }

    @Override
    public long request(Command command) {
        Long id = transaction.execute(status -> {
            StoredOrder order = orders.lock(command.orderId());
            requireConfirmed(order);
            Attempt attempt = paid(order.id());
            requireRefundable(attempt, command.amountWon());
            boolean supported = providerSupports(attempt, command.amountWon());
            if (!supported && command.reason() != RefundReason.SUBSCRIPTION_CANCEL) {
                throw CommerceErrors.conflict("refund-partial-unsupported");
            }
            long inserted = insert(attempt, withDeadline(attempt, continuing(attempt, command)),
                    PaymentAuditAction.REFUND_REQUEST);
            if (!supported) {
                // 구매자의 해지는 환급의 방법과 관계없이 이루어진다. 실패한 환급으로 남겨 관리자가 처리하게 한다
                runner.failUnsupported(inserted);
            }
            return inserted;
        });
        long refundId = Objects.requireNonNull(id, "refundId");
        tasks.afterCommit(() -> runner.run(refundId));
        return refundId;
    }

    /**
     * 법정 기한이 걸린 실패한 환급을 새 환급으로 이어서 하면 청약철회와 환급 기한을 이어받는다. 남은 금액보다 많으면 거부한다: 기한을 이어받을 금액과 추가로 환급하는 금액을 구분할 수 없다. 정기 결제의
     * 해지에 따른 환급은 별도로 계산한 금액이므로 그대로 둔다.
     */
    private Command continuing(Attempt attempt, Command command) {
        if (command.withdrawalId() != null || command.reason() == RefundReason.SUBSCRIPTION_CANCEL) {
            return command;
        }
        List<RefundRow> due = store.ofPayment(attempt.id())
                .reversed()
                .stream()
                .filter(RefundRow::dueRemains)
                .toList();
        if (due.isEmpty()) {
            return command;
        }
        RefundRow failed = due.stream()
                .filter(row -> command.amountWon() <= row.owedWon())
                .findFirst()
                .orElseThrow(() -> CommerceErrors.conflict("refund-failed-remains", due.getFirst()
                        .owedWon()));
        return new Command(command.orderId(), command.amountWon(), command.reason(), command.reasonText(), failed
                .withdrawalId(),
                failed.due()
                        .part(command.amountWon(), failed.owedWon()),
                null, command.calculationJson(), command.actor());
    }

    /**
     * 공급할 수 없게 된 주문의 환급에는 대금을 받은 날을 기준으로 한 기한을 기록한다(전자상거래법 제15조 제2항). 지연배상금은 환급이 끝난 날로 계산해 기록한다(제15조 제4항). 청약철회의 기한은
     * 요청한 쪽이 정한다.
     */
    private Command withDeadline(Attempt attempt, Command command) {
        if (command.reason() != RefundReason.SUPPLY_IMPOSSIBLE || command.due()
                .dueOn() != null) {
            return command;
        }
        RefundDue due = unavailableDue(attempt);
        return new Command(command.orderId(), command.amountWon(), command.reason(), command.reasonText(), command
                .withdrawalId(), due, null, command.calculationJson(), command.actor());
    }

    /** 공휴일을 알 수 없는 먼 뒤의 해이면 기한을 정할 수 없다. */
    private RefundDue unavailableDue(Attempt attempt) {
        return RefundDue.single(deadlines.ofUnavailable(KstTime.toDate(attempts.paidAt(attempt.id())))
                .orElse(null));
    }

    /** 업체에 요청할 환급을 만든다. 커밋한 뒤 {@link RefundRunner#run}을 호출한다. */
    long insert(Attempt attempt, Command command, PaymentAuditAction action) {
        long id = store.insertRequested(attempt.id(), command, RefundOrigin.MODULE, clock.instant());
        audit(action, attempt.orderId(), id, command.amountWon());
        return id;
    }

    @Override
    public RefundView recordManual(ManualRefund refund) {
        Long id = transaction.execute(status -> {
            StoredOrder order = orders.lock(refund.orderId());
            Attempt attempt = manualTarget(order);
            return insertReplacing(order, attempt, refund, replacedBy(attempt, refund.amountWon()));
        });
        long refundId = Objects.requireNonNull(id, "refundId");
        tasks.afterCommit(() -> runner.apply(refundId));
        return view(refundId);
    }

    @Override
    public long recordManualReplacement(long failedId, long amountWon, LocalDate refundedOn, String method,
            @Nullable Long delayInterestWon) {
        RefundRow found = store.require(failedId);
        Long id = transaction.execute(status -> {
            StoredOrder order = orders.lock(found.orderId());
            Attempt attempt = attempts.lock(found.orderId(), found.paymentId());
            RefundRow failed = store.require(failedId);
            if (failed.open()) {
                throw CommerceErrors.conflict("refund-in-progress");
            }
            if (!failed.replaceable()) {
                throw CommerceErrors.conflict("manual-not-failed");
            }
            if (amountWon != failed.owedWon()) {
                throw CommerceErrors.conflict("manual-amount-differs", failed.owedWon());
            }
            return insertReplacing(order, attempt, ManualRefund.forOrder(failed.orderId())
                    .amountWon(amountWon)
                    .refundedOn(refundedOn)
                    .method(method)
                    .reason(failed.reason(), failed.reasonText())
                    .delayInterestWon(delayInterestWon)
                    .build(), failed);
        });
        long refundId = Objects.requireNonNull(id, "refundId");
        tasks.afterCommit(() -> runner.apply(refundId));
        return refundId;
    }

    /**
     * 환급 번호를 지정하지 않은 직접 환급이 대신한 실패한 환급. 대신한 환급을 다시 시도하면 두 번 환급되므로 함께 닫는다. 법정 기한이 걸린 환급이 남아 있는데 금액이 다르면 거부한다: 일부만 기록하면
     * 나머지의 기한과 지연배상금을 잃는다.
     */
    private @Nullable RefundRow replacedBy(Attempt attempt, long amountWon) {
        List<RefundRow> latestFirst = store.ofPayment(attempt.id())
                .reversed();
        List<RefundRow> due = latestFirst.stream()
                .filter(RefundRow::dueRemains)
                .toList();
        if (!due.isEmpty()) {
            return due.stream()
                    .filter(row -> row.owedWon() == amountWon)
                    .findFirst()
                    .orElseThrow(() -> CommerceErrors.conflict("manual-failed-remains", due.getFirst()
                            .owedWon()));
        }
        return latestFirst.stream()
                .filter(row -> row.status() == RefundStatus.FAILED || row.status() == RefundStatus.SUCCEEDED)
                .findFirst()
                .filter(row -> row.replaceable() && row.owedWon() == amountWon)
                .orElse(null);
    }

    /** 직접 환급을 기록하고 대신한 실패한 환급을 닫는다. 공급 불가의 환급이고 대신한 환급에 기한이 없으면 대금을 받은 날부터 계산한 기한을 적용한다. */
    private long insertReplacing(StoredOrder order, Attempt attempt, ManualRefund refund,
            @Nullable RefundRow replaced) {
        RefundDue due = replaced == null
                ? RefundDue.NONE
                : replaced.due()
                        .part(refund.amountWon(), replaced.owedWon());
        Long withdrawalId = replaced == null ? null : replaced.withdrawalId();
        if (due.dueOn() == null && withdrawalId == null && refund.reason() == RefundReason.SUPPLY_IMPOSSIBLE) {
            due = unavailableDue(attempt);
        }
        long id = insertManual(order, attempt, refund, withdrawalId, due);
        if (replaced != null) {
            store.replaceByManual(replaced.id());
        }
        return id;
    }

    /** 업체를 거치지 않고 직접 환급한 사실을 기록한다. 주문과 결제를 잠근 트랜잭션에서 호출한다. */
    long insertManual(StoredOrder order, Attempt attempt, ManualRefund refund, @Nullable Long withdrawalId,
            RefundDue due) {
        requireRefundable(attempt, refund.amountWon());
        if (order.status() == OrderStatus.PENDING && attempt.status() == AttemptStatus.PAID && refund
                .amountWon() != attempt.refundableWon()) {
            throw CommerceErrors.conflict("manual-whole", attempt.refundableWon());
        }
        Instant now = clock.instant();
        LocalDate approved = KstTime.toDate(attempt.createdAt());
        LocalDate today = KstTime.today(clock);
        if (refund.refundedOn()
                .isAfter(today)
                || refund.refundedOn()
                        .isBefore(approved)) {
            throw InvalidInputException.of("refundedOn", "kasl.commerce.error.refunded-on");
        }
        Instant completedAt = refund.refundedOn()
                .equals(today) ? now : KstTime.startOfDay(refund.refundedOn());
        // 실제로 지급한 금액을 입력했으면 그 금액이고, 입력하지 않았으면 환급한 날까지 계산한 금액이다
        Long entered = refund.delayInterestWon();
        Long delayInterest = entered == null
                ? due.interest(refund.amountWon(), refund.refundedOn())
                : entered;
        boolean paidTogether = entered != null && entered > 0;
        if (paidTogether) {
            requireNoAccountNumber(refund.method());
        }
        long id = store.insertCompleted(attempt.id(), new Command(order.id(), refund.amountWon(), refund.reason(),
                refund.reasonText(), withdrawalId, due, delayInterest, null,
                actors.current()), refund.method(), completedAt,
                paidTogether
                        ? refund.refundedOn()
                        : null,
                now);
        audit(PaymentAuditAction.REFUND_MANUAL, order.id(), id, refund.amountWon());
        replay.manualRefund(attempt.id(), Map.of("requestKey", store.require(id)
                .requestKey(), "attemptRef", attempt.reference(), "orderNumber", order.orderNumber(), "amount",
                refund.amountWon(), "reasonKind",
                refund
                        .reason()
                        .name(),
                "completedAt", completedAt.toString()));
        return id;
    }

    @Override
    public void recordDelayInterestPayment(long refundId, LocalDate paidOn, String method) {
        RefundRow found = store.require(refundId);
        transaction.executeWithoutResult(status -> {
            orders.lock(found.orderId());
            RefundRow row = store.require(refundId);
            Long interest = row.delayInterestWon();
            if (row.status() != RefundStatus.SUCCEEDED || interest == null || interest == 0) {
                throw CommerceErrors.conflict("delay-interest-none");
            }
            if (row.delayInterestPaidOn() != null) {
                throw CommerceErrors.coded("delay-interest-recorded", "delay-interest-recorded");
            }
            LocalDate approved = KstTime.toDate(attempts.paidAt(row.paymentId()));
            if (paidOn.isAfter(KstTime.today(clock)) || paidOn.isBefore(approved)) {
                throw InvalidInputException.of("paidOn", "kasl.commerce.error.delay-interest-paid-on");
            }
            requireNoAccountNumber(method);
            store.recordDelayInterestPayment(refundId, paidOn, method.strip());
            audit(PaymentAuditAction.DELAY_INTEREST_PAID, row.orderId(), refundId, interest);
        });
    }

    @Override
    public void dismiss(long refundId, String reason) {
        if (hasContact(reason)) {
            throw InvalidInputException.of("reason", "kasl.commerce.error.refund-dismiss-reason");
        }
        RefundRow found = store.require(refundId);
        transaction.executeWithoutResult(status -> {
            orders.lock(found.orderId());
            attempts.lock(found.orderId(), found.paymentId());
            RefundRow row = store.require(refundId);
            if (row.open()) {
                throw CommerceErrors.conflict("refund-in-progress");
            }
            if (!row.replaceable()) {
                throw CommerceErrors.conflict("refund-dismiss-nothing");
            }
            if (row.mandatory()) {
                throw CommerceErrors.conflict("refund-dismiss-mandatory");
            }
            store.dismiss(refundId, reason.strip(), actors.current(), clock.instant());
            auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_DISMISS)
                    .target(CommerceAuditAction.ORDER, row.orderId())
                    .detail("refund", refundId)
                    .detail("amount", row.owedWon())
                    .detail("reason", reason.strip())
                    .build());
        });
    }

    /** 이메일 주소나 계좌번호·전화번호로 보이는 숫자가 있는지. */
    static boolean hasContact(String text) {
        return LONG_NUMBER.matcher(text)
                .find()
                || EMAIL.matcher(text)
                        .find();
    }

    /** 지연배상금을 지급한 방법에는 계좌번호나 전화번호를 저장하지 않는다. */
    private static void requireNoAccountNumber(String method) {
        if (LONG_NUMBER.matcher(method)
                .find()) {
            throw InvalidInputException.of("method", "kasl.commerce.error.delay-interest-method");
        }
    }

    /** 업체를 거치지 않고 환급한 결제: 취소하지 못한 결제가 남아 있으면 그 결제이고, 없으면 주문의 결제다. */
    private Attempt manualTarget(StoredOrder order) {
        return attempts.lockOfOrder(order.id())
                .stream()
                .filter(attempt -> attempt.rejected() && attempt.refundableWon() > 0)
                .findFirst()
                .orElseGet(() -> paid(order.id()));
    }

    @Override
    public void cancelPayment(long orderId, String reason) {
        PaymentGateway.requireOutsideTransaction();
        String actor = actors.current();
        Long id = transaction.execute(status -> {
            StoredOrder order = orders.lock(orderId);
            if (order.status() != OrderStatus.PENDING) {
                throw CommerceErrors.conflict("cancel-payment-status");
            }
            Attempt attempt = paid(orderId);
            requireRefundable(attempt, 1);
            RefundRow failed = store.ofPayment(attempt.id())
                    .stream()
                    .filter(row -> row.reason() == RefundReason.PAYMENT_CANCEL && row.retryable() && row
                            .amountWon() == attempt.refundableWon())
                    .findFirst()
                    .orElse(null);
            if (failed != null) {
                store.reopen(failed.id(), clock.instant());
                audit(PaymentAuditAction.CANCEL, orderId, failed.id(), failed.amountWon());
                return failed.id();
            }
            return insert(attempt, new Command(orderId, attempt.refundableWon(), RefundReason.PAYMENT_CANCEL, reason,
                    null, RefundDue.NONE, null, null, actor), PaymentAuditAction.CANCEL);
        });
        runner.run(Objects.requireNonNull(id, "refundId"));
    }

    @Override
    public void retry(long refundId) {
        PaymentGateway.requireOutsideTransaction();
        RefundRow found = store.require(refundId);
        Long id = transaction.execute(status -> {
            orders.lock(found.orderId());
            Attempt attempt = attempts.lock(found.orderId(), found.paymentId());
            RefundRow row = store.require(refundId);
            if (row.status() != RefundStatus.FAILED) {
                throw CommerceErrors.conflict("refund-retry-status");
            }
            requireRefundable(attempt, 1);
            if (row.retryable()) {
                requireRefundable(attempt, row.amountWon());
                if (row.owedWon() < row.amountWon()) {
                    throw CommerceErrors.conflict("refund-not-retryable");
                }
                store.reopen(refundId, clock.instant());
                audit(PaymentAuditAction.REFUND_RETRY, row.orderId(), refundId, row.amountWon());
                return refundId;
            }
            if (row.reason() != RefundReason.AUTO_CANCEL) {
                throw CommerceErrors.conflict("refund-not-retryable");
            }
            // 업체의 환급액이 달라져 남은 금액이 변경되었다. 관리자가 확인하고 다시 취소하면 남은 금액으로 새로 요청한다
            long next = store.insertRequested(attempt.id(), new Command(row.orderId(), attempt.refundableWon(),
                    RefundReason.AUTO_CANCEL, null, null, RefundDue.NONE, null, null, actors.current()),
                    RefundOrigin.AUTO_CANCEL, clock.instant());
            audit(PaymentAuditAction.REFUND_RETRY, row.orderId(), next, attempt.refundableWon());
            return next;
        });
        runner.run(Objects.requireNonNull(id, "refundId"));
    }

    @Override
    public PageResponse<RefundDtos.AdminRefund> list(RefundDtos.RefundFilter filter, @Nullable String query,
            PageRequestParams page) {
        return store.list(filter, query, page, KstTime.today(clock));
    }

    @Override
    public List<RefundDtos.AdminRefund> ofOrder(long orderId) {
        return store.ofOrder(orderId)
                .stream()
                .map(row -> row.toAdmin(KstTime.today(clock)))
                .toList();
    }

    @Override
    public List<WithdrawalDtos.MyRefundCorrection> corrections(long orderId) {
        return store.corrections(orderId);
    }

    @Override
    public RefundDtos.AdminRefund get(long refundId) {
        return store.require(refundId)
                .toAdmin(KstTime.today(clock));
    }

    private RefundView view(long refundId) {
        RefundRow row = store.require(refundId);
        return row.toView(orders.require(row.orderId()));
    }

    private static void requireConfirmed(StoredOrder order) {
        if (order.status() == OrderStatus.PENDING || order.status() == OrderStatus.VOID) {
            throw CommerceErrors.conflict("refund-order-status");
        }
    }

    private Attempt paid(long orderId) {
        return attempts.lockOfOrder(orderId)
                .stream()
                .filter(attempt -> attempt.status() == AttemptStatus.PAID)
                .findFirst()
                .orElseThrow(() -> CommerceErrors.conflict("refund-no-payment"));
    }

    private static void requireRefundable(Attempt attempt, long amountWon) {
        if (attempt.refundPendingWon() > 0) {
            throw CommerceErrors.conflict("refund-in-progress");
        }
        if (amountWon > attempt.refundableWon()) {
            throw CommerceErrors.conflict("refund-exceeds", attempt.refundableWon());
        }
    }

    /** 업체가 이 금액의 환급을 지원하는지. 구현이 없으면 접수한 뒤 점검 알림으로 알린다. */
    boolean providerSupports(Attempt attempt, long amountWon) {
        PaymentProvider provider = gateway.find(attempt.provider())
                .orElse(null);
        boolean whole = amountWon == attempt.paidWon();
        return provider == null || whole || RefundRunner.partiallyRefundable(attempt, provider);
    }

    private void audit(PaymentAuditAction action, long orderId, long refundId, long amountWon) {
        auditLog.record(AuditEntry.builder(action)
                .target(CommerceAuditAction.ORDER, orderId)
                .detail("refund", refundId)
                .detail("amount", amountWon)
                .build());
    }
}
