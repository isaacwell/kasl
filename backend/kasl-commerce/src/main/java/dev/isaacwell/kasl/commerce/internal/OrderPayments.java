package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.commerce.OrderStatus;
import dev.isaacwell.kasl.commerce.VoidCause;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.AdminPayment;
import dev.isaacwell.kasl.commerce.internal.OrderDtos.BuyerPaymentState;
import dev.isaacwell.kasl.commerce.internal.subscription.EnrollmentResults;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 화면에 표시하는 결제 시도의 조회와, 구매자에게 표시하는 진행 상황의 판단. */
public class OrderPayments {

    /** 사이트의 확인에서 거부되어 결제를 진행하지 않은 시도의 {@code failure_code}. */
    public static final String SITE_REFUSED = CommerceErrors.SITE_REFUSED;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB
     */
    public OrderPayments(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 주문마다의 결제 시도. 만든 순서다. */
    public Map<Long, List<AdminPayment>> ofOrders(Collection<Long> orderIds) {
        if (orderIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql("SELECT * FROM kasl.commerce_payment WHERE order_id IN (:orders) ORDER BY id")
                .param("orders", orderIds)
                .query((result, rowNumber) -> Map.entry(result.getLong("order_id"), payment(result)))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors
                        .toList())));
    }

    /** 결제된 시도. 없으면 {@code null}이다. */
    public static @Nullable AdminPayment paid(List<AdminPayment> payments) {
        return payments.stream()
                .filter(payment -> payment.status() == AttemptStatus.PAID)
                .findFirst()
                .orElse(null);
    }

    /** 구매자에게 표시하는 진행 상황. */
    public static BuyerPaymentState stateOf(StoredOrder order, List<AdminPayment> payments) {
        if (order.status() == OrderStatus.VOID) {
            return order.voidCauseOrNull() == VoidCause.REPLACED
                    ? BuyerPaymentState.ORDER_CHANGED
                    : BuyerPaymentState.ORDER_ENDED;
        }
        if (order.status() != OrderStatus.PENDING) {
            return order.totalWon() == 0 ? BuyerPaymentState.NOT_REQUIRED : BuyerPaymentState.DONE;
        }
        AdminPayment paid = paid(payments);
        if (paid != null) {
            return paid.refundPendingWon() > 0 || paid.refundedWon() > 0
                    ? BuyerPaymentState.CANCELLING
                    : BuyerPaymentState.PROCESSING;
        }
        if (payments.stream()
                .anyMatch(payment -> payment.status()
                        .checking())) {
            return BuyerPaymentState.CHECKING;
        }
        if (payments.isEmpty()) {
            return order.totalWon() == 0 ? BuyerPaymentState.NOT_REQUIRED : BuyerPaymentState.NOT_STARTED;
        }
        AdminPayment last = payments.getLast();
        if (last.status() == AttemptStatus.READY) {
            return BuyerPaymentState.WAITING;
        }
        return SITE_REFUSED.equals(last.failureCode()) ? BuyerPaymentState.REFUSED_BY_SITE : BuyerPaymentState.FAILED;
    }

    /**
     * 구매자에게 표시하는 진행 상황. 정기 결제는 결제 수단을 먼저 등록하고, 등록하지 못하면 결제 시도를 만들지 않는다. 마지막 등록의 실패는 언제나 마지막 결제 시도보다 뒤의 일이다: 결제 시도가 끝나기
     * 전에는 다시 등록할 수 없다.
     */
    static BuyerPaymentState stateOf(StoredOrder order, List<AdminPayment> payments,
            EnrollmentResults.@Nullable Failure enrollment) {
        BuyerPaymentState state = stateOf(order, payments);
        if (enrollment == null || order.status() != OrderStatus.PENDING) {
            return state;
        }
        return switch (state) {
            case CHECKING, PROCESSING, CANCELLING -> state;
            default -> SITE_REFUSED.equals(enrollment.code())
                    ? BuyerPaymentState.REFUSED_BY_SITE
                    : BuyerPaymentState.FAILED;
        };
    }

    private static AdminPayment payment(ResultSet result) throws SQLException {
        boolean refundable = result.getBoolean("partially_refundable");
        Boolean partiallyRefundable = result.wasNull() ? null : refundable;
        return new AdminPayment(result.getLong("id"), PaymentOrigin.valueOf(result.getString("origin")), AttemptStatus
                .valueOf(result.getString("status")), result.getString("provider"), result.getString("attempt_ref"),
                result.getLong("amount"), Rows.optionalLong(result, "captured_amount"), result.getLong(
                        "refunded_amount"),
                result.getLong("refund_pending_amount"), partiallyRefundable, Rows
                        .optionalEnum(result, "method_kind", PaymentMethodKind.class),
                Rows.optionalInt(result,
                        "installment_months"),
                result.getString("provider_payment_id"), result
                        .getString("approval_number"),
                Rows.instant(result, "created_at"), Rows
                        .optionalInstant(result, "approved_at"),
                Rows.optionalInstant(
                        result, "closed_at"),
                Rows.optionalInstant(result,
                        "last_checked_at"),
                Rows.optionalEnum(result,
                        "failure_category",
                        PaymentFailureCategory.class),
                result
                        .getString("failure_code"),
                result.getString("failure_text"));
    }
}
