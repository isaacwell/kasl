package dev.isaacwell.kasl.commerce.internal.withdrawal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RefundReason;
import dev.isaacwell.kasl.commerce.WithdrawalAcceptance;
import dev.isaacwell.kasl.commerce.WithdrawalChannel;
import dev.isaacwell.kasl.commerce.WithdrawalEligibility;
import dev.isaacwell.kasl.commerce.WithdrawalGround;
import dev.isaacwell.kasl.commerce.WithdrawalRejection;
import dev.isaacwell.kasl.commerce.WithdrawalRejectionBasis;
import dev.isaacwell.kasl.commerce.WithdrawalRequest;
import dev.isaacwell.kasl.commerce.WithdrawalStatus;
import dev.isaacwell.kasl.commerce.WithdrawalTerms;
import dev.isaacwell.kasl.commerce.WithdrawalView;
import dev.isaacwell.kasl.commerce.Withdrawals;
import dev.isaacwell.kasl.commerce.internal.CommerceAuditAction;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.OrderActors;
import dev.isaacwell.kasl.commerce.internal.OrderHandlers;
import dev.isaacwell.kasl.commerce.internal.OrderStore;
import dev.isaacwell.kasl.commerce.internal.RefundDue;
import dev.isaacwell.kasl.commerce.internal.RefundOperations;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalPeriods.State;
import dev.isaacwell.kasl.commerce.internal.withdrawal.WithdrawalStore.Outcome;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/** 청약철회의 접수와 처리. */
public class WithdrawalService implements Withdrawals {

    private final WithdrawalStore store;

    private final OrderStore orders;

    private final WithdrawalPeriods periods;

    private final RefundDeadlines deadlines;

    private final WithdrawalRules rules;

    private final WithdrawalDelivery delivery;

    private final WithdrawalMails mails;

    private final OrderHandlers handlers;

    private final OrderActors actors;

    private final Supplier<@Nullable RefundOperations> refunds;

    private final Supplier<@Nullable SubscriptionLink> subscriptions;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            청약철회
     * @param orders
     *            주문
     * @param periods
     *            청약철회 기간
     * @param deadlines
     *            환급 기한
     * @param rules
     *            거절의 근거
     * @param delivery
     *            접수와 신청 취소의 전달
     * @param mails
     *            구매자에게 보내는 메일
     * @param handlers
     *            사이트의 처리
     * @param actors
     *            처리한 사람
     * @param refunds
     *            환급의 실행
     * @param subscriptions
     *            정기 결제의 종료. 정기 결제를 제공하지 않는 사이트에는 없다
     * @param auditLog
     *            감사 기록
     * @param transactionManager
     *            호출한 쪽의 트랜잭션에 참여하거나 새로 시작한다
     * @param clock
     *            시각
     */
    public WithdrawalService(WithdrawalStore store, OrderStore orders, WithdrawalPeriods periods,
            RefundDeadlines deadlines, WithdrawalRules rules, WithdrawalDelivery delivery, WithdrawalMails mails,
            OrderHandlers handlers, OrderActors actors, Supplier<@Nullable RefundOperations> refunds,
            Supplier<@Nullable SubscriptionLink> subscriptions, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.orders = orders;
        this.periods = periods;
        this.deadlines = deadlines;
        this.rules = rules;
        this.delivery = delivery;
        this.mails = mails;
        this.handlers = handlers;
        this.actors = actors;
        this.refunds = refunds;
        this.subscriptions = subscriptions;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public WithdrawalEligibility eligibility(long orderId) {
        return eligibility(orders.require(orderId));
    }

    StoredEligibility eligibility(StoredOrder order) {
        LocalDate today = KstTime.today(clock);
        WithdrawalPeriods.Document document = store.document(order.id());
        List<StoredWithdrawal> pending = open(order);
        SortedMap<Integer, Integer> available = available(order, pending);
        boolean open = !available.isEmpty() && withdrawable(order)
                && (periods.state(order, document, today) != State.PASSED || periods.stateNotAsAgreed(order, null,
                        today) != State.PASSED);
        return new StoredEligibility(open, periods.until(order, document)
                .orElse(null),
                periods.untilNotAsAgreed(order)
                        .orElse(null),
                available, pending, order.lines()
                        .stream()
                        .filter(line -> line.withdrawalTerms()
                                .rule() != WithdrawalTerms.Rule.UNRESTRICTED)
                        .toList());
    }

    @Override
    public List<? extends WithdrawalView> findOpen(long orderId) {
        return orders.find(orderId)
                .map(this::open)
                .orElse(List.of());
    }

    /** 처리하는 중인 신청. 접수한 순서다. */
    private List<StoredWithdrawal> open(StoredOrder order) {
        return store.load(order)
                .stream()
                .filter(withdrawal -> withdrawal.status() == WithdrawalStatus.REQUESTED)
                .sorted(Comparator.comparingLong(StoredWithdrawal::id))
                .toList();
    }

    /** 상품마다 신청할 수 있는 수량: 주문한 수량에서 수락한 수량과 처리하는 중인 수량을 뺀다. 남은 수량이 없는 상품은 없다. */
    private static SortedMap<Integer, Integer> available(StoredOrder order, List<StoredWithdrawal> pending) {
        SortedMap<Integer, Integer> available = new TreeMap<>();
        for (StoredOrder.Line line : order.lines()) {
            int left = line.remainingQuantity() - pendingQuantity(line, pending);
            if (left > 0) {
                available.put(line.seq(), left);
            }
        }
        return available;
    }

    private static int pendingQuantity(StoredOrder.Line line, List<StoredWithdrawal> pending) {
        return pending.stream()
                .flatMap(withdrawal -> withdrawal.items()
                        .stream())
                .filter(item -> item.line()
                        .lineId() == line.lineId())
                .mapToInt(StoredWithdrawal.Item::quantity)
                .sum();
    }

    /** 신청할 상품과 수량. 주문을 잠근 뒤에 확인하므로 동시에 신청해도 주문한 수량을 넘지 않는다. */
    private static Map<StoredOrder.Line, Integer> requestedItems(StoredOrder order, List<StoredWithdrawal> pending,
            WithdrawalRequest request) {
        SortedMap<Integer, Integer> available = available(order, pending);
        if (available.isEmpty()) {
            throw pending.isEmpty() ? CommerceErrors.conflict("withdrawal-nothing-left") : alreadyRequested(pending);
        }
        SortedMap<Integer, Integer> asked = request.items()
                .isEmpty() ? available : request.items();
        Map<StoredOrder.Line, Integer> items = new LinkedHashMap<>();
        asked.forEach((seq, quantity) -> {
            StoredOrder.Line line = order.lines()
                    .stream()
                    .filter(candidate -> candidate.seq() == seq)
                    .findFirst()
                    .orElseThrow(() -> InvalidInputException.of("items", "kasl.commerce.error.withdrawal-items"));
            int left = available.getOrDefault(seq, 0);
            if (quantity > left) {
                List<StoredWithdrawal> same = pending.stream()
                        .filter(withdrawal -> pendingQuantity(line, List.of(withdrawal)) > 0)
                        .toList();
                throw left == 0 && !same.isEmpty()
                        ? alreadyRequested(same)
                        : CommerceErrors.conflict("withdrawal-quantity", line.name(), left);
            }
            items.put(line, quantity);
        });
        return items;
    }

    private static ConflictException alreadyRequested(List<StoredWithdrawal> pending) {
        StoredWithdrawal first = pending.getFirst();
        LocalDate dueOn = first.refundDueOnOrNull();
        return dueOn == null
                ? CommerceErrors.conflict("withdrawal-already-requested", first.declaredOn())
                : CommerceErrors.conflict("withdrawal-already-requested-due", first.declaredOn(), dueOn);
    }

    @Override
    public WithdrawalView request(WithdrawalRequest request) {
        return request(request, actors.current());
    }

    /** 접수를 커밋하고 사이트의 처리에 전달한다. */
    StoredWithdrawal request(WithdrawalRequest request, String registeredBy) {
        requireNoTransaction();
        long id = Objects.requireNonNull(transaction.execute(status -> receive(request, registeredBy)));
        delivery.deliver(id);
        return store.require(id);
    }

    /** 사이트의 처리가 실패해도 접수가 남아야 하므로, 호출한 쪽이 되돌릴 수 있는 트랜잭션 안에서는 접수하지 않는다. */
    private static void requireNoTransaction() {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("청약철회의 접수와 신청 취소는 바로 커밋해야 하므로 트랜잭션 밖에서 호출합니다");
        }
    }

    private long receive(WithdrawalRequest request, String registeredBy) {
        StoredOrder order = orders.lock(request.orderId());
        if (!withdrawable(order)) {
            throw CommerceErrors.conflict("withdrawal-order-status");
        }
        Map<StoredOrder.Line, Integer> items = requestedItems(order, open(order), request);
        Instant now = clock.instant();
        LocalDate today = KstTime.toDate(now);
        LocalDate declaredOn = request.declaredOn() == null ? today : request.declaredOn();
        LocalDate confirmedOn = order.confirmedAt()
                .map(KstTime::toDate)
                .orElse(today);
        if (declaredOn.isAfter(today) || declaredOn.isBefore(confirmedOn)) {
            throw InvalidInputException.of("declaredOn", "kasl.commerce.error.withdrawal-declared-on");
        }
        LocalDate knownOn = request.ground() == WithdrawalGround.NOT_AS_AGREED ? request.knownOn() : null;
        if (knownOn != null && knownOn.isAfter(declaredOn)) {
            throw InvalidInputException.of("knownOn", "kasl.commerce.error.withdrawal-known-on");
        }
        if (request.channel() == WithdrawalChannel.SCREEN) {
            requireWithinPeriod(order, request.ground(), knownOn, declaredOn);
        }
        LocalDate dueOn = deadlines.ofWithdrawal(List.copyOf(items.keySet()), declaredOn, null)
                .dueOn();
        long id = store.insert(request, items, declaredOn, dueOn, registeredBy, now);
        StoredWithdrawal received = store.require(id);
        mails.received(received);
        audit(WithdrawalAuditAction.REQUEST, received, entry -> entry.detail("ground", received.ground()
                .name())
                .detail("channel", received.channel()
                        .name())
                .detail("declaredOn", declaredOn.toString())
                .detail("items", quantities(received, StoredWithdrawal.Item::quantity)));
        return id;
    }

    /**
     * 구매자가 화면에서 하는 신청에만 기간을 확인한다. 기간의 시작을 늦추는 사정(판매자의 주소 변경, 방해 행위)은 모듈이 알 수 없으므로 기록으로 지난 것이 분명할 때만 거부하고, 관리자와 사이트가
     * 등록하는 신청은 거부하지 않는다.
     */
    private void requireWithinPeriod(StoredOrder order, WithdrawalGround ground, @Nullable LocalDate knownOn,
            LocalDate on) {
        boolean ordinary = periods.state(order, store.document(order.id()), on) != State.PASSED;
        boolean different = ground == WithdrawalGround.NOT_AS_AGREED && periods.stateNotAsAgreed(order, knownOn,
                on) != State.PASSED;
        if (!ordinary && !different) {
            throw CommerceErrors.conflict("withdrawal-period-passed");
        }
    }

    private static boolean withdrawable(StoredOrder order) {
        return order.status() == OrderStatus.CONFIRMED || order.status() == OrderStatus.COMPLETED;
    }

    /** 구매자의 신청 취소. 취소를 커밋하고 사이트의 처리에 전달한다. */
    StoredWithdrawal cancel(long memberId, long id) {
        requireNoTransaction();
        transaction.executeWithoutResult(status -> {
            StoredWithdrawal withdrawal = store.lock(id);
            if (!Objects.equals(withdrawal.order()
                    .memberIdOrNull(), memberId)) {
                throw new NotFoundException();
            }
            requireOpen(withdrawal);
            store.cancel(id, OrderActors.member(memberId), clock.instant());
            StoredWithdrawal cancelled = store.require(id);
            mails.cancelled(cancelled);
            audit(WithdrawalAuditAction.CANCEL, cancelled, entry -> {
            });
        });
        delivery.deliver(id);
        return store.require(id);
    }

    @Override
    public WithdrawalView accept(long withdrawalId, WithdrawalAcceptance acceptance) {
        return Objects.requireNonNull(transaction.execute(status -> acceptLocked(withdrawalId, acceptance)));
    }

    private StoredWithdrawal acceptLocked(long id, WithdrawalAcceptance acceptance) {
        StoredOrder found = store.require(id)
                .order();
        SubscriptionLink subscription = found.subscriptionIdOrNull() == null ? null : subscriptions.get();
        if (subscription != null) {
            subscription.lockForOrder(found.id());
        }
        StoredWithdrawal withdrawal = store.lock(id);
        requireOpen(withdrawal);
        WithdrawalRules.Facts facts = facts(withdrawal);
        List<Outcome> outcomes = outcomes(withdrawal, facts, acceptance.rejections());
        List<StoredOrder.Line> lines = outcomes.stream()
                .filter(outcome -> outcome.accepted() > 0)
                .map(outcome -> outcome.item()
                        .line())
                .toList();
        if (lines.isEmpty()) {
            throw CommerceErrors.conflict("withdrawal-nothing-accepted");
        }
        WithdrawalGround ground = acceptedGround(facts, lines, acceptance);
        boolean shortfall = shortfall(withdrawal, outcomes, acceptance, ground);
        delivery.deliverPending(withdrawal);
        Instant now = clock.instant();
        String actor = actors.current();
        // 거절한 상품을 제외하면 기한의 기준이 달라질 수 있다
        LocalDate dueOn = deadlines.ofWithdrawal(lines, withdrawal.declaredOn(), withdrawal.returnedOnOrNull())
                .dueOn();
        store.accept(id, outcomes, acceptance, ground, shortfall, dueOn, actor, now);
        if (acceptance.refundWon() > 0) {
            refund(store.require(id), acceptance.refundWon(), ground, actor, now);
        } else {
            store.close(id, now);
        }
        long orderId = withdrawal.order()
                .id();
        store.settleOrder(orderId, now);
        StoredOrder order = orders.require(orderId);
        if (subscription != null && order.fullyWithdrawn()) {
            subscription.withdrawn(order, actor);
        }
        StoredWithdrawal accepted = store.require(id);
        handlers.site(handler -> handler.withdrawalAccepted(accepted));
        mails.accepted(accepted);
        audit(WithdrawalAuditAction.ACCEPT, accepted, entry -> {
            entry.detail("ground", accepted.ground()
                    .name())
                    .detail("acceptedGround", ground.name())
                    .detail("scope", accepted.partlyRejected() ? "part" : "whole")
                    .detail("items", quantities(accepted, StoredWithdrawal.Item::acceptedQuantity));
            if (accepted.partlyRejected()) {
                entry.detail("rejectedItems", quantities(accepted, StoredWithdrawal.Item::rejectedQuantity));
            }
            entry.detail("refundWon", acceptance.refundWon());
        });
        return store.require(id);
    }

    /** 감사 기록에 남기는 상품과 수량. 상품은 주문 안의 순서로 표시한다. */
    private static String quantities(StoredWithdrawal withdrawal, ToIntFunction<StoredWithdrawal.Item> quantity) {
        return withdrawal.items()
                .stream()
                .filter(item -> quantity.applyAsInt(item) > 0)
                .map(item -> item.line()
                        .seq() + ":" + quantity.applyAsInt(item))
                .collect(Collectors.joining(", "));
    }

    /** 상품마다의 결과. 거절하는 상품은 근거를 그 상품에 대해 확인하고, 지정하지 않은 상품은 모두 수락한다. */
    private List<Outcome> outcomes(StoredWithdrawal withdrawal, WithdrawalRules.Facts facts,
            Map<Integer, WithdrawalAcceptance.Rejected> rejections) {
        List<Integer> seqs = withdrawal.items()
                .stream()
                .map(item -> item.line()
                        .seq())
                .toList();
        if (!seqs.containsAll(rejections.keySet())) {
            throw InvalidInputException.of("rejections", "kasl.commerce.error.withdrawal-items");
        }
        return withdrawal.items()
                .stream()
                .map(item -> outcome(item, facts, rejections.get(item.line()
                        .seq())))
                .toList();
    }

    private Outcome outcome(StoredWithdrawal.Item item, WithdrawalRules.Facts facts,
            WithdrawalAcceptance.@Nullable Rejected rejected) {
        if (rejected == null) {
            return new Outcome(item, item.quantity(), null, null);
        }
        Integer asked = rejected.quantity();
        int quantity = asked == null ? item.quantity() : asked;
        if (quantity > item.quantity()) {
            throw CommerceErrors.conflict("withdrawal-reject-quantity", item.line()
                    .name(), item.quantity());
        }
        WithdrawalRejection rejection = rejected.rejection();
        String refusal = rules.refusal(facts, item.line(), rejection.basis());
        if (refusal != null) {
            throw CommerceErrors.conflict("withdrawal-refused." + refusal);
        }
        return new Outcome(item, item.quantity() - quantity, rejection,
                rejection.basis() == WithdrawalRejectionBasis.AS_AGREED
                        ? ordinary(facts, item.line(), rejection)
                        : null);
    }

    private WithdrawalGround acceptedGround(WithdrawalRules.Facts facts, List<StoredOrder.Line> lines,
            WithdrawalAcceptance acceptance) {
        if (acceptance.asChangeOfMindReason() == null) {
            return facts.ground();
        }
        String refusal = rules.changeOfMindRefusal(facts, lines);
        if (refusal != null) {
            throw CommerceErrors.conflict("withdrawal-refused." + refusal);
        }
        return WithdrawalGround.CHANGE_OF_MIND;
    }

    /**
     * 금액을 확인한다.
     *
     * @return 근거를 기록할 만큼 적게 환급하는지
     */
    private boolean shortfall(StoredWithdrawal withdrawal, List<Outcome> outcomes, WithdrawalAcceptance acceptance,
            WithdrawalGround ground) {
        StoredOrder order = withdrawal.order();
        WithdrawalStore.Paid paid = store.paid(order.id());
        if (paid.pendingWon() > 0 || store.load(order)
                .stream()
                .anyMatch(StoredWithdrawal::refunding)) {
            // 앞서 수락한 환급이 실패했으면 그 금액이 아직 남은 결제 금액에 있다
            throw CommerceErrors.conflict("withdrawal-refund-pending");
        }
        long remaining = paid.remainingWon();
        long refund = acceptance.refundWon();
        if (refund > remaining) {
            throw CommerceErrors.conflict("withdrawal-refund-over", remaining);
        }
        long itemsWon = outcomes.stream()
                .mapToLong(outcome -> outcome.item()
                        .line()
                        .unitPriceWon() * outcome.accepted())
                .sum();
        return RefundFloor.of(order, remaining, itemsWon, completes(order, outcomes))
                .shortfall(refund, acceptance.shortfallBasis(), ground);
    }

    /** 이 수락으로 주문의 모든 상품이 철회되는지. */
    private static boolean completes(StoredOrder order, List<Outcome> outcomes) {
        return order.lines()
                .stream()
                .allMatch(line -> line.remainingQuantity() == outcomes.stream()
                        .filter(outcome -> outcome.item()
                                .line()
                                .lineId() == line.lineId())
                        .mapToInt(Outcome::accepted)
                        .sum());
    }

    private void refund(StoredWithdrawal withdrawal, long amountWon, WithdrawalGround ground, String actor,
            Instant now) {
        RefundOperations operations = refunds.get();
        if (operations == null) {
            throw new IllegalStateException("환급의 실행이 연결되지 않아 청약철회를 수락할 수 없습니다");
        }
        RefundDue due = deadlines.ofRefund(withdrawal, amountWon);
        operations.request(new RefundOperations.Command(withdrawal.order()
                .id(), amountWon,
                ground == WithdrawalGround.NOT_AS_AGREED
                        ? RefundReason.MISMATCH
                        : RefundReason.WITHDRAWAL,
                null, withdrawal.id(), due, due.interest(amountWon, KstTime.toDate(now)), null, actor));
    }

    @Override
    public WithdrawalView reject(long withdrawalId, WithdrawalRejection rejection) {
        return rejectEach(withdrawalId, seq -> rejection);
    }

    @Override
    public WithdrawalView reject(long withdrawalId, Map<Integer, WithdrawalRejection> rejections) {
        List<Integer> seqs = store.require(withdrawalId)
                .items()
                .stream()
                .map(item -> item.line()
                        .seq())
                .toList();
        if (seqs.size() != rejections.size() || !rejections.keySet()
                .containsAll(seqs)) {
            throw InvalidInputException.of("rejections", "kasl.commerce.error.withdrawal-reject-all");
        }
        return rejectEach(withdrawalId, seq -> Objects.requireNonNull(rejections.get(seq)));
    }

    private WithdrawalView rejectEach(long withdrawalId, IntFunction<WithdrawalRejection> rejections) {
        return Objects.requireNonNull(transaction.execute(status -> {
            StoredWithdrawal withdrawal = store.lock(withdrawalId);
            requireOpen(withdrawal);
            WithdrawalRules.Facts facts = facts(withdrawal);
            List<Outcome> outcomes = withdrawal.items()
                    .stream()
                    .map(item -> outcome(item, facts, new WithdrawalAcceptance.Rejected(null, rejections.apply(item
                            .line()
                            .seq()))))
                    .toList();
            delivery.deliverPending(withdrawal);
            store.reject(withdrawalId, outcomes, actors.current(), clock.instant());
            StoredWithdrawal rejected = store.require(withdrawalId);
            handlers.site(handler -> handler.withdrawalRejected(rejected));
            mails.rejected(rejected);
            audit(WithdrawalAuditAction.REJECT, rejected, entry -> {
                entry.detail("ground", rejected.ground()
                        .name())
                        .detail("rejectedItems", quantities(rejected, StoredWithdrawal.Item::rejectedQuantity));
                // 근거가 상품마다 다르면 청약철회의 기록에서 확인한다
                single(rejected, StoredWithdrawal.Item::rejectBasis).ifPresent(basis -> entry.detail("basis", basis
                        .name()));
                single(rejected, StoredWithdrawal.Item::ordinaryBasis).ifPresent(basis -> entry.detail(
                        "ordinaryBasis", basis.name()));
            });
            return store.require(withdrawalId);
        }));
    }

    private static Optional<WithdrawalRejectionBasis> single(StoredWithdrawal withdrawal,
            Function<StoredWithdrawal.Item, @Nullable WithdrawalRejectionBasis> basis) {
        List<WithdrawalRejectionBasis> found = withdrawal.items()
                .stream()
                .flatMap(item -> Stream.ofNullable(basis.apply(item)))
                .distinct()
                .toList();
        return found.size() == 1 ? Optional.of(found.getFirst()) : Optional.empty();
    }

    /** 다르지 않다고 판단한 신청을 일반 청약철회로도 받아들일 수 없는 근거. 기간이 지났으면 판매자가 선택하지 않아도 정해진다. */
    private WithdrawalRules.Ordinary ordinary(WithdrawalRules.Facts facts, StoredOrder.Line line,
            WithdrawalRejection rejection) {
        boolean passed = rules.ordinaryPassed(facts);
        WithdrawalRejectionBasis basis = rejection.ordinaryBasis()
                .orElse(null);
        if (basis == null) {
            if (!passed) {
                throw CommerceErrors.conflict("withdrawal-ordinary-basis");
            }
            return new WithdrawalRules.Ordinary(WithdrawalRejectionBasis.PERIOD_PASSED, null);
        }
        if (passed && basis != WithdrawalRejectionBasis.PERIOD_PASSED) {
            throw CommerceErrors.conflict("withdrawal-ordinary-passed");
        }
        rules.ordinaryOptions(facts, line)
                .stream()
                .filter(option -> option.basis() == basis && !option.selectable())
                .findFirst()
                .ifPresent(option -> {
                    throw CommerceErrors.conflict("withdrawal-refused." + option.refusal());
                });
        return new WithdrawalRules.Ordinary(basis, rejection.ordinaryReason()
                .orElse(null));
    }

    /** 돌려받은 날을 기록하고 환급 기한을 계산한다. 이미 수락해 환급하는 중이면 끝나지 않은 환급의 기한과 지연배상금도 다시 계산한다. */
    void recordReturned(long id, LocalDate returnedOn) {
        transaction.executeWithoutResult(status -> {
            StoredWithdrawal withdrawal = store.lock(id);
            if (withdrawal.status() != WithdrawalStatus.REQUESTED && !withdrawal.refunding()) {
                throw CommerceErrors.conflict("withdrawal-decided");
            }
            Optional<LocalDate> shippedOn = withdrawal.refundLines()
                    .stream()
                    .filter(RefundDeadlines::shipped)
                    .flatMap(line -> line.supplyStartedAt()
                            .stream())
                    .min(Instant::compareTo)
                    .map(KstTime::toDate);
            if (shippedOn.isEmpty()) {
                throw CommerceErrors.conflict("withdrawal-no-goods");
            }
            if (returnedOn.isAfter(KstTime.today(clock)) || returnedOn.isBefore(shippedOn.get())) {
                throw InvalidInputException.of("returnedOn", "kasl.commerce.error.withdrawal-returned-on");
            }
            RefundDeadlines.Due due = deadlines.ofWithdrawal(withdrawal.refundLines(), withdrawal.declaredOn(),
                    returnedOn);
            store.returned(id, returnedOn, due.dueOn());
            store.rescheduleRefunds(id, due, KstTime.today(clock));
            audit(WithdrawalAuditAction.RETURNED, withdrawal, entry -> entry.detail("returnedOn", returnedOn
                    .toString()));
        });
    }

    /** 관리자가 지금 다시 전달한다. */
    void redeliver(long id) {
        requireNoTransaction();
        StoredWithdrawal withdrawal = store.require(id);
        if (!withdrawal.undelivered()) {
            throw CommerceErrors.conflict("withdrawal-delivered");
        }
        transaction.executeWithoutResult(status -> audit(WithdrawalAuditAction.REDELIVER, withdrawal, entry -> {
        }));
        if (!delivery.deliver(id)) {
            throw CommerceErrors.conflict("withdrawal-redeliver-failed");
        }
    }

    /** 거절의 근거와 선택할 수 있는지를 판단하는 기록. */
    WithdrawalRules.Facts facts(StoredWithdrawal withdrawal) {
        long orderId = withdrawal.order()
                .id();
        return new WithdrawalRules.Facts(withdrawal.order(), store.document(orderId), store.agreedLines(orderId),
                withdrawal.ground(), withdrawal.declaredOn(), withdrawal.knownOn());
    }

    private static void requireOpen(StoredWithdrawal withdrawal) {
        if (withdrawal.status() != WithdrawalStatus.REQUESTED) {
            throw CommerceErrors.conflict("withdrawal-decided");
        }
    }

    private void audit(WithdrawalAuditAction action, StoredWithdrawal withdrawal,
            Consumer<AuditEntry.Builder> details) {
        AuditEntry.Builder entry = AuditEntry.builder(action)
                .target(CommerceAuditAction.ORDER, withdrawal.order()
                        .id(),
                        withdrawal.order()
                                .orderNumber())
                .detail("withdrawalId", withdrawal.id());
        details.accept(entry);
        auditLog.record(entry.build());
    }
}
