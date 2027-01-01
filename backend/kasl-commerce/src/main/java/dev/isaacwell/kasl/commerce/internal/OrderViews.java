package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.RecurringTerms;
import dev.isaacwell.kasl.commerce.ReturnCost;
import dev.isaacwell.kasl.commerce.RefundStatus;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminOrderDetail;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminPayment;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.BuyerPaymentState;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ConfirmationNotice;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.ContractDelivery;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.MyOrderDetail;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.MyOrderSummary;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.MyPayment;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.MyRefund;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderActions;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderChargeItem;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderConfirmationPage;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderContact;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderFailure;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderLineItem;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderLineLabel;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderRecurring;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.OrderReturnCost;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.PaymentStatusView;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.RelatedOrder;
import dev.isaacwell.kasl.commerce.internal.subscription.EnrollmentResults;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.i18n.KaslLocales;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/** 주문을 화면의 응답으로 만든다. 환급, 청약철회, 계약 문서는 해당 처리의 구현이 있을 때만 포함한다. */
public class OrderViews {

    private final OrderStore store;

    private final OrderPayments payments;

    private final OrderListQueries queries;

    private final Supplier<@Nullable RefundOperations> refunds;

    private final Supplier<@Nullable WithdrawalOperations> withdrawals;

    private final Supplier<@Nullable EnrollmentResults> enrollments;

    private final Supplier<@Nullable SubscriptionOperations> subscriptions;

    private final MessageSource messages;

    /**
     * @param store
     *            주문
     * @param payments
     *            결제 시도
     * @param queries
     *            목록
     * @param refunds
     *            환급
     * @param withdrawals
     *            청약철회
     * @param enrollments
     *            결제 수단의 등록 결과. 정기 결제를 제공하는 사이트에만 있다
     * @param subscriptions
     *            정기 결제
     * @param messages
     *            문구
     */
    public OrderViews(OrderStore store, OrderPayments payments, OrderListQueries queries,
            Supplier<@Nullable RefundOperations> refunds, Supplier<@Nullable WithdrawalOperations> withdrawals,
            Supplier<@Nullable EnrollmentResults> enrollments,
            Supplier<@Nullable SubscriptionOperations> subscriptions, MessageSource messages) {
        this.store = store;
        this.payments = payments;
        this.queries = queries;
        this.refunds = refunds;
        this.withdrawals = withdrawals;
        this.enrollments = enrollments;
        this.subscriptions = subscriptions;
        this.messages = messages;
    }

    /** 구매자의 목록. */
    public PageResponse<MyOrderSummary> mine(long memberId, PageRequestParams page) {
        PageResponse<Long> ids = queries.mine(memberId, page);
        Map<Long, List<AdminPayment>> attempts = payments.ofOrders(ids.items());
        List<MyOrderSummary> items = store.findAll(ids.items())
                .stream()
                .map(order -> new MyOrderSummary(order.orderNumber(), order.status(), OrderPayments.stateOf(order,
                        attempts.getOrDefault(order.id(), List.of())),
                        order.lines()
                                .getFirst()
                                .name(),
                        order.lines()
                                .size(),
                        order.totalWon(), order.refundedWon(), order.placedAt(), order
                                .payableUntilOrNull(),
                        order.subscriptionIdOrNull(), order
                                .cycleNoOrNull()))
                .toList();
        return new PageResponse<>(items, ids.page(), ids.size(), ids.totalItems(), ids.totalPages());
    }

    /** 구매자의 상세. */
    public MyOrderDetail myDetail(String orderNumber, long memberId, Locale locale) {
        StoredOrder order = store.requireOwn(orderNumber, memberId);
        List<AdminPayment> attempts = paymentsOf(order.id());
        AdminPayment paid = OrderPayments.paid(attempts);
        WithdrawalOperations withdrawal = withdrawals.get();
        return new MyOrderDetail(order.orderNumber(), order.status(), OrderPayments.stateOf(order, attempts,
                enrollmentFailure(order)), lines(order, locale), charges(order, locale), order.totalWon(),
                order.refundedWon(), buyer(order),
                recipient(
                        order),
                order.placedAt(), order.payableUntilOrNull(), order.confirmedAtOrNull(), order
                        .completedAtOrNull(),
                order.voidCauseOrNull(), store.replacementNumber(order),
                paid == null
                        ? null
                        : new MyPayment(paid.amountWon(), paid.method(), paid.installmentMonths(), paid.approvedAt(),
                                paid.approvalNumber()),
                refundsOf(order.id()).stream()
                        .filter(refund -> refund.status() != RefundStatus.FAILED || refund.manuallyReplaceable())
                        .map(refund -> new MyRefund(refund.amountWon(), refund
                                .status() == RefundStatus.SUCCEEDED, refund.requestedAt(), refund
                                        .completedAt()))
                        .toList(),
                correctionsOf(order.id()), recurring(order), order.subscriptionIdOrNull(), order.cycleNoOrNull(),
                !queries.contracts(order.id())
                        .isEmpty(),
                withdrawal == null || order.confirmedAtOrNull() == null
                        ? null
                        : withdrawal.infoOf(order),
                returnCost(order));
    }

    /** 구매자의 주문 확인 화면. */
    public OrderConfirmationPage confirmation(OrderCheckout.Page page, Locale locale) {
        StoredOrder order = page.order();
        return new OrderConfirmationPage(order.orderNumber(), lines(order, locale), charges(order, locale), order
                .totalWon(), order.payableUntilOrNull(), buyer(order), recipient(order), recurring(order),
                page
                        .notices()
                        .stream()
                        .map(notice -> new ConfirmationNotice(notice.item(), notice.lineSeq(), notice.checkbox(), notice
                                .text(), notice.textHash()))
                        .toList(),
                page.termsVersion(), page.action());
    }

    /** 구매자의 결제 결과. */
    public PaymentStatusView paymentStatus(String orderNumber, long memberId) {
        StoredOrder order = store.requireOwn(orderNumber, memberId);
        List<AdminPayment> attempts = paymentsOf(order.id());
        EnrollmentResults.Failure enrollment = enrollmentFailure(order);
        BuyerPaymentState state = OrderPayments.stateOf(order, attempts, enrollment);
        boolean failed = state == BuyerPaymentState.FAILED || state == BuyerPaymentState.REFUSED_BY_SITE;
        if (failed && enrollment != null) {
            return new PaymentStatusView(state, enrollment.category(), enrollment.text(),
                    store.replacementNumber(order),
                    state == BuyerPaymentState.FAILED);
        }
        AdminPayment last = failed ? attempts.getLast() : null;
        return new PaymentStatusView(state, last == null ? null : last.failure(), last == null
                ? null
                : last.failureText(), store.replacementNumber(order), false);
    }

    /** 확인 전인 정기 결제 주문의 마지막 등록이 실패했으면 그 이유. */
    private EnrollmentResults.@Nullable Failure enrollmentFailure(StoredOrder order) {
        EnrollmentResults results = enrollments.get();
        return results == null || order.status() != OrderStatus.PENDING || order.recurringOrNull() == null
                ? null
                : results.lastFailure(order.id())
                        .orElse(null);
    }

    /** 관리자의 상세. */
    public AdminOrderDetail detail(long orderId) {
        StoredOrder order = store.require(orderId);
        Locale locale = KaslLocales.ADMIN_LOCALE;
        List<AdminPayment> attempts = paymentsOf(orderId);
        WithdrawalOperations withdrawal = withdrawals.get();
        StoredOrder.Followup followup = order.followup();
        List<ContractDelivery> contracts = queries.contracts(orderId);
        ContractDelivery contract = contracts.isEmpty() ? null : contracts.getFirst();
        return new AdminOrderDetail(order.id(), order.orderNumber(), order.status(), lines(order, locale), charges(
                order, locale), order.totalWon(), order.paidWon(), order.refundedWon(), buyer(order),
                order
                        .memberIdOrNull(),
                order.withdrawn(), recipient(order), order.locale()
                        .toLanguageTag(),
                order.subject()
                        .map(subject -> subject.type())
                        .orElse(null),
                order.subject()
                        .map(subject -> subject.reference())
                        .orElse(null),
                order.siteReferenceOrNull(), order.placedAt(), order
                        .placedBy(),
                order.payableUntilOrNull(), order
                        .confirmedAtOrNull(),
                order.completedAtOrNull(), order
                        .voidCauseOrNull(),
                order.voidReasonOrNull(),
                order.voidedBy(), order.voidedAt(), related(order.replacesOrNull()), related(order.replacedByOrNull()),
                recurring(order), order.subscriptionIdOrNull(), order.cycleNoOrNull(), attempts, refundsOf(orderId),
                withdrawal == null ? List.of() : withdrawal.ofOrder(orderId), queries.confirmations(orderId), contract,
                contracts.stream()
                        .skip(1)
                        .toList(),
                followup.failedAt() == null
                        ? null
                        : new OrderFailure(followup.failures(), followup.failedAt(), followup.error()),
                followup
                        .guardFailedAt() == null
                                ? null
                                : new OrderFailure(1, followup.guardFailedAt(), followup.guardError()),
                actions(order, attempts, contract), returnCost(order));
    }

    private static OrderActions actions(StoredOrder order, List<AdminPayment> attempts,
            @Nullable ContractDelivery contract) {
        AdminPayment paid = OrderPayments.paid(attempts);
        boolean confirmed = order.status() == OrderStatus.CONFIRMED || order.status() == OrderStatus.COMPLETED;
        boolean waiting = order.status() == OrderStatus.PENDING && paid != null && paid.refundPendingWon() == 0 && paid
                .refundedWon() == 0;
        boolean unsupplied = order.lines()
                .stream()
                .anyMatch(line -> line.remainingQuantity() > 0 && line.suppliedAtOrNull() == null);
        boolean refundable = paid != null && confirmed && paid.refundPendingWon() == 0 && paid.refundedWon() < paid
                .amountWon();
        boolean checkable = attempts.stream()
                .anyMatch(attempt -> attempt.closedAt() == null);
        return new OrderActions(order.status() == OrderStatus.CONFIRMED && unsupplied, checkable, waiting, waiting,
                refundable, contract != null && order.person()
                        .buyerEmail() != null);
    }

    private List<AdminPayment> paymentsOf(long orderId) {
        return payments.ofOrders(List.of(orderId))
                .getOrDefault(orderId, List.of());
    }

    private List<RefundDtos.AdminRefund> refundsOf(long orderId) {
        RefundOperations operations = refunds.get();
        return operations == null ? List.of() : operations.ofOrder(orderId);
    }

    private List<WithdrawalDtos.MyRefundCorrection> correctionsOf(long orderId) {
        RefundOperations operations = refunds.get();
        return operations == null ? List.of() : operations.corrections(orderId);
    }

    private @Nullable RelatedOrder related(@Nullable Long orderId) {
        return orderId == null
                ? null
                : store.find(orderId)
                        .map(order -> new RelatedOrder(order.id(), order.orderNumber(), order.status(), order
                                .totalWon(), order.placedAt()))
                        .orElse(null);
    }

    /** 상품의 내용. 상품 정보의 이름은 사이트의 문구다. */
    public List<OrderLineItem> lines(StoredOrder order, Locale locale) {
        return order.lines()
                .stream()
                .map(line -> new OrderLineItem(line.seq(), line.kind(), line.name(), line.optionOrNull(), line
                        .unitPriceWon(), line.quantity(), line.amountWon(), line.supplyTermsOrNull(),
                        line.info()
                                .stream()
                                .map(info -> new OrderLineLabel(messages.getMessage(info.labelKey(), null, locale), info
                                        .value()))
                                .toList(),
                        line.withdrawalTerms()
                                .rule(),
                        line.withdrawalTerms()
                                .limit(),
                        line.withdrawalDays(), line.supplyStartedAtOrNull(), line
                                .suppliedAtOrNull(),
                        line.withdrawnQuantity()))
                .toList();
    }

    /** 배송비, 그 밖의 비용, 할인. */
    public List<OrderChargeItem> charges(StoredOrder order, Locale locale) {
        return order.charges()
                .stream()
                .map(charge -> new OrderChargeItem(charge.kind(), messages.getMessage(charge.labelKey(), null, locale),
                        charge.amountWon()))
                .toList();
    }

    /** 단순 변심으로 물건을 반환할 때의 비용. 물건이 없는 주문이면 {@code null}. */
    public static @Nullable OrderReturnCost returnCost(StoredOrder order) {
        ReturnCost cost = order.returnCostOrNull();
        return cost == null ? null : new OrderReturnCost(cost.kind(), cost.amountWon(), cost.method());
    }

    private static OrderContact buyer(StoredOrder order) {
        StoredOrder.Person person = order.person();
        return new OrderContact(person.buyerName(), person.buyerEmail(), person.buyerPhone(), null);
    }

    private static @Nullable OrderContact recipient(StoredOrder order) {
        StoredOrder.Person person = order.person();
        return person.recipientName() == null && person.recipientAddress() == null
                ? null
                : new OrderContact(person.recipientName(), null, person.recipientPhone(), person.recipientAddress());
    }

    private @Nullable OrderRecurring recurring(StoredOrder order) {
        RecurringTerms terms = order.recurringOrNull();
        if (terms == null) {
            return null;
        }
        SubscriptionOperations operations = subscriptions.get();
        return new OrderRecurring(terms.cycleUnit(), terms.cycleCount(), terms.regularPriceWon(), terms.introCycles(),
                terms.introEndAction(), operations == null || order.status() != OrderStatus.PENDING
                        ? null
                        : operations.nextChargeIfStartedToday(terms),
                operations == null || order.status() != OrderStatus.PENDING
                        ? null
                        : operations.regularChargeIfStartedToday(terms),
                operations == null ? List.of() : operations.cancellationChoices());
    }
}
