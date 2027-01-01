package dev.isaacwell.kasl.commerce.internal.refund;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.ManualRefund;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.RefundShortfallBasis;
import dev.isaacwell.kasl.commerce.RefundStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.CorrectionOperations;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundCorrectionBasis;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.AdminRefund;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionBasisOption;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionManual;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionOptions;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionRequest;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionResult;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.CorrectionSettlement;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.restore.CommerceReplay;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalCorrections;
import dev.isaacwell.kasl.commerce.payment.internal.Attempt;
import dev.isaacwell.kasl.commerce.payment.internal.AttemptStore;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentAuditAction;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentTasks;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 법에 따라 돌려주어야 하는 환급이 실패했을 때의 금액 정정. 실패한 환급을 닫고, 더 환급할 금액이 있으면 같은 이유와 기한을 이어받은 새 환급을 만든다. 환급의 금액과 요청 키를 변경하지 않으므로 업체가 앞의
 * 요청을 정정한 요청으로 잘못 처리하지 않는다.
 *
 * <p>
 * 돌려주어야 하는 금액을 줄이는 수단이 되지 않도록 환급의 이유마다 근거를 제한하고, 더 환급하지 않고 끝내려면 공제의 근거나 상품을 공급한 기록이 있어야 한다.
 */
public class RefundCorrections implements CorrectionOperations {

    private static final String TEXT = "kasl.commerce.refund.correction.";

    private final RefundStore store;

    private final RefundService refunds;

    private final RefundRunner runner;

    private final AttemptStore attempts;

    private final OrderStore orders;

    private final OrderActors actors;

    private final WithdrawalCorrections withdrawals;

    private final PaymentTasks tasks;

    private final CommerceReplay replay;

    private final AuditLog auditLog;

    private final MessageSource messages;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            환급
     * @param refunds
     *            새 환급의 기록
     * @param runner
     *            업체에 대한 요청
     * @param attempts
     *            결제 시도
     * @param orders
     *            주문
     * @param actors
     *            지금 처리하는 사람
     * @param withdrawals
     *            청약철회의 검사와 변경
     * @param tasks
     *            커밋한 뒤의 실행
     * @param replay
     *            다시 적용 기록
     * @param auditLog
     *            감사 로그
     * @param messages
     *            문구
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public RefundCorrections(RefundStore store, RefundService refunds, RefundRunner runner, AttemptStore attempts,
            OrderStore orders, OrderActors actors, WithdrawalCorrections withdrawals, PaymentTasks tasks,
            CommerceReplay replay, AuditLog auditLog, MessageSource messages,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.refunds = refunds;
        this.runner = runner;
        this.attempts = attempts;
        this.orders = orders;
        this.actors = actors;
        this.withdrawals = withdrawals;
        this.tasks = tasks;
        this.replay = replay;
        this.auditLog = auditLog;
        this.messages = messages;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 정정할 의무: 서로 대신하는 실패한 환급과 그 금액.
     *
     * @param closing
     *            함께 닫는 실패한 환급. 만든 순서이고 비어 있지 않다
     * @param owedWon
     *            정정하기 전의 남은 금액. 같은 결제의 다른 환급이 먼저 끝나 결제의 남은 금액이 부족하면 그 금액까지만이다
     * @param refundedWon
     *            이 의무로 이미 환급한 금액. 같은 결제의 다른 의무로 환급한 금액은 포함하지 않는다
     * @param beforeWon
     *            정정하기 전에 환급하기로 한 총액. 결제의 남은 금액이 부족하면 이미 환급한 금액과 남은 금액의 합계보다 많다
     * @param withdrawal
     *            청약철회의 환급이면 그 청약철회
     */
    private record Duty(StoredOrder order, Attempt attempt, List<RefundRow> closing, long owedWon, long refundedWon,
            long beforeWon, WithdrawalCorrections.@Nullable Target withdrawal) {

        RefundRow first() {
            return closing.getFirst();
        }

        /** 남은 금액의 기한. 정정해도 새로 시작하지 않는다. */
        RefundDue due() {
            return first().due()
                    .remaining(owedWon);
        }

        /** 공급할 수 없다고 등록한 환급이거나 그 법정 기한을 이어받은 환급인지. */
        boolean unavailable() {
            return withdrawal == null && (first().reason() == RefundReason.SUPPLY_IMPOSSIBLE || first().due()
                    .dueOn() != null);
        }

        @Nullable
        String notifyTo() {
            return withdrawal == null
                    ? order.person()
                            .buyerEmail()
                    : withdrawal.notifyTo();
        }

        /** 복원 전에 이미 환급했을 수 있는 의무인지. */
        boolean refundedBeforeRestore() {
            return withdrawal == null && closing.stream()
                    .anyMatch(RefundRow::refundedBeforeRestore);
        }

        List<Long> closingIds() {
            return closing.stream()
                    .map(RefundRow::id)
                    .toList();
        }
    }

    @Override
    public CorrectionOptions options(long refundId) {
        return Objects.requireNonNull(transaction.execute(status -> {
            RefundRow row = store.require(refundId);
            Duty duty = duty(row, lock(row));
            RefundDue due = duty.due();
            Attempt attempt = duty.attempt();
            return new CorrectionOptions(refundId, row.orderId(), duty.owedWon(), duty.refundedWon(), duty.beforeWon(),
                    attempt.paidWon(),
                    attempt.refundableWon(), due.dueOn(), due.goodsOrNull(), due.goodsDueOn(), due.interest(duty
                            .owedWon(), KstTime.today(clock)),
                    duty.withdrawal() == null
                            ? null
                            : duty.withdrawal()
                                    .view(),
                    bases(duty).stream()
                            .map(basis -> option(duty, basis))
                            .toList(),
                    refunds.providerSupports(attempt, Math.max(1, duty.owedWon() - 1)), attempts.paidByCard(attempt
                            .id()),
                    duty.notifyTo() != null, duty.closingIds());
        }));
    }

    @Override
    public CorrectionResult correct(long refundId, CorrectionRequest request) {
        String reason = request.reason()
                .strip();
        if (RefundService.hasContact(reason)) {
            throw InvalidInputException.of("reason", "kasl.commerce.error.refund-correct-reason");
        }
        CorrectionManual manual = requireSettlement(request);
        RefundRow found = store.require(refundId);
        Done done = Objects.requireNonNull(transaction.execute(status -> apply(found, request, reason, manual)));
        Long successor = done.successor();
        if (successor != null) {
            tasks.afterCommit(() -> {
                if (manual == null) {
                    runner.run(successor);
                } else {
                    runner.apply(successor);
                }
            });
        }
        return new CorrectionResult(refunds.get(refundId), successor == null ? null : refunds.get(successor), done
                .notified());
    }

    @Override
    public AdminRefund confirmProviderRefund(long refundId) {
        RefundRow found = store.require(refundId);
        transaction.executeWithoutResult(status -> {
            Attempt attempt = lock(found);
            RefundRow row = store.require(refundId);
            if (row.open() || attempt.refundPendingWon() > 0) {
                throw CommerceErrors.conflict("refund-in-progress");
            }
            long confirmed = row.confirmableWon();
            if (confirmed <= 0) {
                throw CommerceErrors.conflict("refund-confirm-nothing");
            }
            long left = confirmed;
            long owed = row.owedWon();
            for (RefundRow other : store.ofPayment(attempt.id())) {
                Instant completed = other.completedAt();
                if (left <= 0 || other.providerMatch() != ProviderMatch.UNMATCHED || completed == null) {
                    continue;
                }
                long part = Math.min(left, other.amountWon());
                RefundDue due = row.due()
                        .part(part, owed);
                store.confirm(other, part, row, due, due.interest(part, KstTime.toDate(completed)));
                left -= part;
                owed -= part;
            }
            // 구매자에게는 업체의 환급을 기록할 때 이미 알렸다
            withdrawals.closeRefunded(row.orderId(), clock.instant());
            auditLog.record(AuditEntry.builder(PaymentAuditAction.REFUND_CONFIRM_PROVIDER)
                    .target(CommerceAuditAction.ORDER, row.orderId())
                    .detail("refund", refundId)
                    .detail("amount", confirmed)
                    .build());
        });
        return refunds.get(refundId);
    }

    private record Done(@Nullable Long successor, boolean notified) {
    }

    private Done apply(RefundRow found, CorrectionRequest request, String reason, @Nullable CorrectionManual manual) {
        Duty duty = duty(found, lock(found));
        long amount = request.amountWon();
        if (request.owedWon() != duty.owedWon()) {
            throw CommerceErrors.coded("refund-correct-stale", "refund-correct-stale", duty.owedWon());
        }
        if (amount >= duty.owedWon()) {
            throw InvalidInputException.of("amountWon", "kasl.commerce.error.refund-correct-amount", duty.owedWon());
        }
        RefundShortfallBasis shortfall = require(duty, request.basis(), amount);
        if (request.settlement() == CorrectionSettlement.REQUEST && !refunds.providerSupports(duty.attempt(), amount)) {
            throw CommerceErrors.conflict("refund-partial-unsupported");
        }
        Instant now = clock.instant();
        String actor = actors.current();
        long total = duty.refundedWon() + amount;
        WithdrawalCorrections.Target withdrawal = duty.withdrawal();
        for (RefundRow row : duty.closing()) {
            store.correct(row.id(), duty.beforeWon(), duty.refundedWon(), amount, request.basis(),
                    reason, actor, now);
            replay.corrected(row.id(), Map.of("requestKey", row.requestKey(), "orderNumber", duty.order()
                    .orderNumber(), "amount", amount));
        }
        if (withdrawal != null) {
            withdrawals.correct(withdrawal, total, shortfall, reason, now);
        }
        Long successor = amount == 0 ? null : successor(duty, amount, manual, actor);
        if (successor != null) {
            store.succeededBy(duty.closingIds(), successor);
        }
        AuditEntry.Builder entry = AuditEntry.builder(PaymentAuditAction.REFUND_CORRECT)
                .target(CommerceAuditAction.ORDER, found.orderId())
                .detail("refund", found.id())
                .detail("closed", duty.closingIds()
                        .stream()
                        .map(String::valueOf)
                        .collect(Collectors.joining(",")))
                .detail("from", duty.owedWon())
                .detail("amount", amount)
                .detail("basis", request.basis()
                        .name())
                .detail("reason", reason)
                .detail("settlement", request.settlement() == null
                        ? null
                        : request.settlement()
                                .name())
                .detail("successor", successor);
        if (withdrawal != null) {
            entry.detail("withdrawal", withdrawal.withdrawal()
                    .id())
                    .detail("acceptedFrom", withdrawal.acceptedWon())
                    .detail("acceptedTo", total);
        }
        auditLog.record(entry.build());
        boolean notified = withdrawals.announce(found.orderId(), withdrawal, new WithdrawalCorrections.Notice(duty
                .beforeWon(), total, duty.refundedWon(), request.basis(), reason));
        return new Done(successor, notified);
    }

    /** 정정한 금액의 새 환급. 이유와 청약철회, 법정 기한을 이어받는다. */
    private long successor(Duty duty, long amount, @Nullable CorrectionManual manual, String actor) {
        RefundRow first = duty.first();
        // 환급을 닫으면서 달라진 것은 없지만, 누적 상한은 결제 행을 기준으로 다시 확인한다
        Attempt attempt = duty.attempt();
        RefundDue due = duty.due()
                .reduced(amount, duty.owedWon());
        if (manual == null) {
            return refunds.insert(attempt, new RefundOperations.Command(first.orderId(), amount, first.reason(), first
                    .reasonText(), first.withdrawalId(), due, null, null, actor), PaymentAuditAction.REFUND_REQUEST);
        }
        return refunds.insertManual(duty.order(), attempt, ManualRefund.forOrder(first.orderId())
                .amountWon(amount)
                .refundedOn(manual.refundedOn())
                .method(manual.method())
                .reason(first.reason(), first.reasonText())
                .delayInterestWon(manual.delayInterestWon())
                .build(), first.withdrawalId(), due);
    }

    /** 처리 방법이 금액과 맞는지 확인하고, 직접 환급한 기록이면 그 내용을 돌려준다. */
    private static @Nullable CorrectionManual requireSettlement(CorrectionRequest request) {
        CorrectionSettlement settlement = request.settlement();
        boolean fits = (request.amountWon() > 0) == (settlement != null)
                && (settlement == CorrectionSettlement.MANUAL) == (request.manual() != null);
        if (!fits) {
            throw InvalidInputException.of("settlement", "kasl.commerce.error.refund-correct-settlement");
        }
        return request.manual();
    }

    private Attempt lock(RefundRow row) {
        withdrawals.lockSubscription(orders.require(row.orderId()));
        orders.lock(row.orderId());
        return attempts.lock(row.orderId(), row.paymentId());
    }

    /** 정정할 수 있는 환급인지 확인하고 의무의 범위와 금액을 구한다. 주문과 결제를 잠근 뒤에 호출한다. */
    private Duty duty(RefundRow found, Attempt attempt) {
        RefundRow row = store.require(found.id());
        if (row.open() || attempt.refundPendingWon() > 0) {
            throw CommerceErrors.conflict("refund-in-progress");
        }
        if (!row.replaceable()) {
            throw CommerceErrors.conflict("refund-correct-nothing");
        }
        if (row.fixedAmount() && !row.refundedBeforeRestore()) {
            throw CommerceErrors.conflict("refund-correct-module-amount");
        }
        if (!row.mandatory()) {
            throw CommerceErrors.conflict("refund-correct-not-mandatory");
        }
        List<RefundRow> all = store.ofPayment(attempt.id());
        List<RefundRow> closing = all.stream()
                .filter(other -> other.replaceable() && row.sameDuty(other))
                .toList();
        StoredOrder order = orders.require(row.orderId());
        Long withdrawalId = row.withdrawalId();
        if (withdrawalId != null) {
            WithdrawalCorrections.Target target = withdrawals.find(withdrawalId, attempt.refundableWon());
            long owed = Math.min(target.acceptedWon() - target.refundedWon(), attempt.refundableWon());
            return checked(new Duty(order, attempt, closing, owed, target.refundedWon(), target.acceptedWon(),
                    target));
        }
        long owed = closing.stream()
                .mapToLong(RefundRow::owedWon)
                .max()
                .orElse(0);
        // 결제의 상한을 적용하지 않은 남은 금액. 상한 때문에 줄어든 금액은 다른 의무로 환급한 것이므로 이미 환급한 금액이 아니다
        long uncapped = closing.stream()
                .mapToLong(other -> other.amountWon() - settledWon(List.of(other), all))
                .max()
                .orElse(0);
        long refunded = settledWon(withCorrected(closing, all), all);
        return checked(new Duty(order, attempt, closing, owed, refunded, refunded + Math.max(owed, uncapped), null));
    }

    /** 정정해서 이 환급들로 이어진 앞의 환급을 포함한 목록. 처음 정정하기 전에 환급한 금액도 이미 환급한 금액이다. */
    private static List<RefundRow> withCorrected(List<RefundRow> closing, List<RefundRow> all) {
        List<RefundRow> duty = new ArrayList<>(closing);
        Set<Long> ids = closing.stream()
                .map(RefundRow::id)
                .collect(Collectors.toSet());
        // 이어받은 환급은 항상 나중에 만든 것이므로 뒤에서부터 확인하면 한 번에 모두 찾는다
        for (RefundRow row : all.reversed()) {
            Long successor = row.correctedSuccessorId();
            if (successor != null && ids.contains(successor) && ids.add(row.id())) {
                duty.add(row);
            }
        }
        return duty;
    }

    /** 청약철회가 아닌 이 환급들을 대신해 끝난 환급의 합계. */
    private static long settledWon(List<RefundRow> failed, List<RefundRow> all) {
        return all.stream()
                .filter(other -> failed.stream()
                        .anyMatch(row -> settles(row, other)))
                .mapToLong(RefundRow::amountWon)
                .sum();
    }

    /** 청약철회가 아닌 실패한 환급을 대신해 끝난 환급인지. {@link FailedRefunds#OWED}와 같은 기준이다. */
    private static boolean settles(RefundRow row, RefundRow other) {
        Instant completed = other.completedAt();
        Long confirmedFor = other.providerConfirmedFor();
        boolean later = other.id() > row.id() || (completed != null && completed.isAfter(row.requestedAt()))
                || (confirmedFor != null && confirmedFor >= row.id());
        return other.status() == RefundStatus.SUCCEEDED && later && other.withdrawalId() == null && other
                .providerMatch() != ProviderMatch.UNMATCHED && Objects.equals(row.due()
                        .dueOn(),
                        other.due()
                                .dueOn())
                && !(row.reason() != other.reason() && RefundRow.separate(row.reason()) && RefundRow.separate(other
                        .reason()));
    }

    private static Duty checked(Duty duty) {
        if (duty.owedWon() <= 0) {
            throw CommerceErrors.conflict("refund-correct-nothing");
        }
        return duty;
    }

    /** 이 환급의 이유에 사용하는 근거. */
    private static List<RefundCorrectionBasis> bases(Duty duty) {
        List<RefundCorrectionBasis> ordinary = duty.first()
                .fixedAmount() ? List.of() : ordinaryBases(duty);
        // 청약철회의 환급은 법이 정한 금액보다 줄일 수 없으므로, 복원 전에 환급한 금액이 모자라면 나머지를 환급하거나 기존의 공제 근거를 사용한다
        return duty.refundedBeforeRestore()
                ? Stream.concat(Stream.of(RefundCorrectionBasis.REFUNDED_BEFORE_RESTORE), ordinary.stream())
                        .toList()
                : ordinary;
    }

    private static List<RefundCorrectionBasis> ordinaryBases(Duty duty) {
        if (duty.withdrawal() != null) {
            return List.of(RefundCorrectionBasis.ENTRY_MISTAKE, RefundCorrectionBasis.PARTIAL_USE,
                    RefundCorrectionBasis.RETURN_COST_AGREED, RefundCorrectionBasis.INITIAL_SHIPPING,
                    RefundCorrectionBasis.OTHER);
        }
        if (duty.unavailable()) {
            return List.of(RefundCorrectionBasis.ENTRY_MISTAKE, RefundCorrectionBasis.SUPPLIED);
        }
        return duty.first()
                .reason() == RefundReason.MISMATCH
                        ? List.of(RefundCorrectionBasis.ENTRY_MISTAKE, RefundCorrectionBasis.AGREED_WITH_BUYER)
                        : List.of(RefundCorrectionBasis.ENTRY_MISTAKE);
    }

    private CorrectionBasisOption option(Duty duty, RefundCorrectionBasis basis) {
        // 줄이는 금액이 가장 적을 때도 사용할 수 없으면 선택할 수 없는 근거다
        String refusal = refusal(duty, basis, duty.owedWon() - 1);
        String zeroRefusal = refusal(duty, basis, 0);
        return new CorrectionBasisOption(basis, text(TEXT + "basis." + basis.name()), text(TEXT + "guide." + basis
                .name()), refusal == null, refusal, zeroRefusal == null, zeroRefusal);
    }

    private @Nullable String refusal(Duty duty, RefundCorrectionBasis basis, long amount) {
        try {
            require(duty, basis, amount);
            return null;
        } catch (ConflictException e) {
            return text(e.messageKey(), e.messageArguments());
        }
    }

    /**
     * 이 금액에 근거를 사용할 수 있는지 확인한다.
     *
     * @return 청약철회에 새로 기록할 공제의 근거. 기록하지 않으면 {@code null}
     */
    private static @Nullable RefundShortfallBasis require(Duty duty, RefundCorrectionBasis basis, long amount) {
        if (!bases(duty).contains(basis)) {
            throw CommerceErrors.conflict("refund-correct-basis");
        }
        long total = duty.refundedWon() + amount;
        if (duty.withdrawal() != null) {
            return duty.withdrawal()
                    .require(basis, total);
        }
        if (basis == RefundCorrectionBasis.SUPPLIED && duty.order()
                .lines()
                .stream()
                .noneMatch(line -> line.suppliedAtOrNull() != null)) {
            throw CommerceErrors.conflict("refund-correct-supply-missing");
        }
        if (total > 0) {
            return null;
        }
        // 환급하지 않고 끝내면 계약이 유지되므로, 구매자가 상품을 받은 기록이 있어야 한다
        boolean zeroBasis = duty.unavailable()
                ? basis == RefundCorrectionBasis.SUPPLIED
                : basis == RefundCorrectionBasis.ENTRY_MISTAKE;
        if (!zeroBasis || duty.order()
                .supplyFinishedAt()
                .isEmpty()) {
            throw CommerceErrors.conflict("refund-correct-zero-supply");
        }
        return null;
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments, KaslLocales.ADMIN_LOCALE);
    }
}
