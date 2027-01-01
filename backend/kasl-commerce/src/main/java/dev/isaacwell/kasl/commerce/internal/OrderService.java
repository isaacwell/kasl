package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.OrderCharge;
import dev.isaacwell.kasl.commerce.OrderLine;
import dev.isaacwell.kasl.commerce.OrderLineInfo;
import dev.isaacwell.kasl.commerce.OrderRequest;
import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.OrderSubject;
import dev.isaacwell.kasl.commerce.OrderView;
import dev.isaacwell.kasl.commerce.Orders;
import dev.isaacwell.kasl.commerce.SupplyReport;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.core.NotFoundException;
import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesLookup;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * {@link Orders}의 구현.
 */
public class OrderService implements Orders {

    private static final int NUMBER_ATTEMPTS = 5;

    private static final int MAX_REASON = 1_000;

    private final OrderStore store;

    private final OrderVoids voids;

    private final OrderHandlers handlers;

    private final OrderReadiness readiness;

    private final OrderNumbers numbers;

    private final OrderActors actors;

    private final Supplier<@Nullable OrderMembers> members;

    private final Supplier<@Nullable RecurringOrders> recurringOrders;

    private final SalesLookup sales;

    private final MessageSource messages;

    private final Locale defaultLocale;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param store
     *            주문
     * @param voids
     *            확인 전 주문의 종료
     * @param handlers
     *            모듈과 사이트의 처리
     * @param readiness
     *            주문을 받을 준비
     * @param numbers
     *            주문 번호
     * @param actors
     *            지금 처리하는 사람
     * @param members
     *            회원 연결
     * @param recurringOrders
     *            정기 결제의 실행. 연결되지 않았으면 {@code null}을 돌려준다
     * @param sales
     *            판매의 선언
     * @param messages
     *            문구
     * @param defaultLocale
     *            언어를 지정하지 않은 주문의 언어
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            시계
     */
    public OrderService(OrderStore store, OrderVoids voids, OrderHandlers handlers, OrderReadiness readiness,
            OrderNumbers numbers, OrderActors actors, Supplier<@Nullable OrderMembers> members,
            Supplier<@Nullable RecurringOrders> recurringOrders, SalesLookup sales, MessageSource messages,
            Locale defaultLocale, AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        this.store = store;
        this.voids = voids;
        this.handlers = handlers;
        this.readiness = readiness;
        this.numbers = numbers;
        this.actors = actors;
        this.members = members;
        this.recurringOrders = recurringOrders;
        this.sales = sales;
        this.messages = messages;
        this.defaultLocale = defaultLocale;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    @Override
    public OrderView place(OrderRequest request) {
        OrderGuards.requireNotChecking();
        requireAcceptable(request);
        return inTransaction(() -> {
            StoredOrder order = insert(request, request.subject(), null);
            auditLog.record(AuditEntry.builder(CommerceAuditAction.ORDER_PLACE)
                    .target(CommerceAuditAction.ORDER, order.id(), order.orderNumber())
                    .detail("totalWon", order.totalWon())
                    .build());
            return order;
        });
    }

    @Override
    public OrderView replace(long orderId, OrderRequest request, String reason) {
        OrderGuards.requireNotChecking();
        String checkedReason = requireReason(reason);
        requireAcceptable(request);
        return inTransaction(() -> {
            StoredOrder previous = voids.lockVoidable(orderId);
            if (previous.subscriptionIdOrNull() != null) {
                throw CommerceErrors.conflict("recurring-cycle-change");
            }
            OrderSubject subject = request.subject() == null ? previous.subjectOrNull() : request.subject();
            OrderSubject previousSubject = previous.subjectOrNull();
            if (previousSubject != null && !Objects.equals(previousSubject, subject)) {
                throw new IllegalArgumentException("주문을 대체할 때 대상을 변경할 수 없습니다. 대상을 지정하지 않으면 이전 주문의 대상을 이어받습니다");
            }
            // 이전 주문을 먼저 끝내야 같은 대상에 새 주문을 만들 수 있다
            voids.close(orderId, VoidCause.REPLACED, checkedReason, actors.current());
            StoredOrder order = insert(request, subject, orderId);
            handlers.voided(orderId);
            auditLog.record(AuditEntry.builder(CommerceAuditAction.ORDER_REPLACE)
                    .target(CommerceAuditAction.ORDER, orderId, previous.orderNumber())
                    .detail("replacedBy", order.orderNumber())
                    .detail("totalWon", previous.totalWon())
                    .detail("newTotalWon", order.totalWon())
                    .detail("reason", checkedReason)
                    .build());
            return store.require(order.id());
        });
    }

    @Override
    public Optional<OrderView> find(long orderId) {
        return store.find(orderId)
                .map(order -> order);
    }

    @Override
    public Optional<OrderView> findByNumber(String orderNumber) {
        return store.findByNumber(orderNumber)
                .map(order -> order);
    }

    @Override
    public Optional<OrderView> findActive(OrderSubject subject) {
        return store.findActive(subject)
                .map(order -> order);
    }

    @Override
    public List<? extends OrderView> history(OrderSubject subject) {
        return store.history(subject);
    }

    @Override
    public void voidPending(long orderId, String reason) {
        OrderGuards.requireNotChecking();
        String checkedReason = requireReason(reason);
        inTransaction(() -> {
            voids.voidUnpaid(orderId, VoidCause.BY_SITE, checkedReason, actors.current());
            auditLog.record(AuditEntry.builder(CommerceAuditAction.ORDER_VOID)
                    .target(CommerceAuditAction.ORDER, orderId)
                    .detail("reason", checkedReason)
                    .build());
            return orderId;
        });
    }

    @Override
    public void reportSupply(SupplyReport report) {
        OrderGuards.requireNotChecking();
        if (report.at()
                .isAfter(clock.instant())) {
            throw new IllegalArgumentException("공급한 시각은 지금보다 뒤일 수 없습니다");
        }
        inTransaction(() -> {
            StoredOrder order = store.lock(report.orderId());
            if (order.status() != OrderStatus.CONFIRMED && order.status() != OrderStatus.COMPLETED) {
                throw CommerceErrors.conflict("supply-status");
            }
            List<StoredOrder.Line> targets = order.lines()
                    .stream()
                    .filter(line -> report.line() == null
                            ? line.remainingQuantity() > 0
                            : line.seq() == report.line())
                    .toList();
            if (targets.isEmpty()) {
                throw new NotFoundException();
            }
            long changed = targets.stream()
                    .filter(line -> recordSupply(line, report))
                    .count();
            if (changed == 0) {
                return order.id();
            }
            auditLog.record(AuditEntry.builder(CommerceAuditAction.ORDER_SUPPLY)
                    .target(CommerceAuditAction.ORDER, order.id(), order.orderNumber())
                    .detail("phase", report.completed() ? "completed" : "started")
                    .detail("at", report.at()
                            .toString())
                    .detail("line", report.line())
                    .build());
            completeWhenSupplied(order.id());
            return order.id();
        });
    }

    /** 처음 기록한 때를 유지한다: 청약철회 기간과 보존 기간의 기준이다. */
    private boolean recordSupply(StoredOrder.Line line, SupplyReport report) {
        Instant at = report.at();
        Instant started = line.supplyStartedAtOrNull();
        if (report.completed() ? line.suppliedAtOrNull() != null : started != null) {
            return false;
        }
        if (!report.completed()) {
            store.markSupply(line.lineId(), at, null);
            return true;
        }
        if (started != null && started.isAfter(at)) {
            throw CommerceErrors.conflict("supply-order");
        }
        store.markSupply(line.lineId(), started == null ? at : started, at);
        return true;
    }

    /** 청약철회하지 않은 상품의 공급이 모두 끝났으면 주문을 끝낸다. 끝난 때부터 거래 기록의 보존 기간을 계산한다. */
    private void completeWhenSupplied(long orderId) {
        store.require(orderId)
                .supplyFinishedAt()
                .ifPresent(last -> store.markCompleted(orderId, last));
    }

    private StoredOrder insert(OrderRequest request, @Nullable OrderSubject subject, @Nullable Long replacesId) {
        OrderMembers links = members.get();
        if (links == null || !links.lockMember(request.buyer()
                .memberId())) {
            throw new IllegalArgumentException("주문의 구매자로 지정한 회원이 없습니다: " + request.buyer());
        }
        Instant now = clock.instant();
        Locale locale = request.locale() == null ? defaultLocale : request.locale();
        try {
            for (int attempt = 0; attempt < NUMBER_ATTEMPTS; attempt++) {
                OptionalLong id = store.insert(request, numbers.order(now), subject, replacesId, locale, actors
                        .current(), now);
                if (id.isPresent()) {
                    return store.require(id.getAsLong());
                }
            }
        } catch (DuplicateKeyException e) {
            // 같은 대상에 동시에 만든 주문은 고유 인덱스가 하나만 허용한다
            throw CommerceErrors.conflict("subject-active");
        }
        throw new IllegalStateException("주문 번호를 만들지 못했습니다. 다시 시도하세요");
    }

    private void requireAcceptable(OrderRequest request) {
        for (OrderLine line : request.lines()) {
            if (!sales.sells(line.kind())) {
                // 약관과 개인정보 처리방침이 이 선언으로 작성된다
                throw CommerceErrors.conflict("sales-kind", line.kind()
                        .code());
            }
        }
        requireMessages(request);
        boolean recurring = request.recurring() != null;
        if (recurring) {
            if (sales.recurring() == RecurringPayment.NONE) {
                // 약관에 정기 결제의 해지와 환급이 없다
                throw CommerceErrors.conflict("recurring-not-declared");
            }
            RecurringOrders orders = recurringOrders.get();
            if (orders == null) {
                throw CommerceErrors.conflict("recurring-unavailable");
            }
            orders.requireOrderable();
        }
        Instant payableUntil = request.payableUntil();
        if (payableUntil != null && !payableUntil.isAfter(clock.instant())) {
            throw new IllegalArgumentException("결제 기한은 지금보다 뒤여야 합니다. 기한을 두지 않으려면 지정하지 마세요");
        }
        readiness.require(recurring);
    }

    /** 구매자에게 표시할 문구의 키가 사전에 있는지 주문을 만들 때 확인한다. 없으면 구매자가 청약철회의 제한 같은 안내를 확인하지 못한다. */
    private void requireMessages(OrderRequest request) {
        Locale locale = request.locale() == null ? defaultLocale : request.locale();
        for (OrderCharge charge : request.charges()) {
            requireMessage(charge.labelKey(), locale);
        }
        for (OrderLine line : request.lines()) {
            requireMessage(line.withdrawal()
                    .noticeKey(), locale);
            requireMessage(line.withdrawal()
                    .harmReasonKey(), locale);
            for (OrderLineInfo info : line.info()) {
                requireMessage(info.labelKey(), locale);
            }
        }
    }

    private void requireMessage(@Nullable String key, Locale locale) {
        if (key == null) {
            return;
        }
        try {
            messages.getMessage(key, null, locale);
        } catch (NoSuchMessageException e) {
            throw new IllegalArgumentException("사이트의 문구 사전에 키가 없습니다: " + key, e);
        }
    }

    private static String requireReason(String reason) {
        String stripped = reason.strip();
        if (stripped.isEmpty() || stripped.length() > MAX_REASON) {
            throw new IllegalArgumentException("이유는 1자부터 " + MAX_REASON + "자까지 입력해야 합니다");
        }
        return stripped;
    }

    private <T> T inTransaction(Supplier<T> work) {
        T result = transaction.execute(status -> work.get());
        if (result == null) {
            throw new IllegalStateException("트랜잭션의 결과가 없습니다");
        }
        return result;
    }
}
