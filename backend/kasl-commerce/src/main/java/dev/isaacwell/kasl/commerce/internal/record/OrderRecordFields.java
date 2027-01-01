package dev.isaacwell.kasl.commerce.internal.record;

import dev.isaacwell.kasl.commerce.OrderChargeKind;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.withdrawal.StoredWithdrawal;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.retention.RetainedField;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 분리 보관하거나 법적 보류로 보존하는 주문의 내용. 계약과 청약철회, 대금 결제와 공급의 기록(전자상거래법 시행령 제6조 제1항 제2호·제3호)을 관리자가 읽을 수 있는 글로 만든다.
 */
class OrderRecordFields {

    private static final String LABEL = "kasl.commerce.record.field.";

    private static final String TEXT = "kasl.commerce.record.text.";

    private static final Locale LOCALE = KaslLocales.ADMIN_LOCALE;

    private final JdbcClient jdbcClient;

    private final MessageSource messages;

    OrderRecordFields(JdbcClient jdbcClient, MessageSource messages) {
        this.jdbcClient = jdbcClient;
        this.messages = messages;
    }

    /** 주문의 모든 기록. */
    List<RetainedField> of(StoredOrder order, List<StoredWithdrawal> withdrawals) {
        List<RetainedField> fields = new ArrayList<>();
        StoredOrder.Person person = order.person();
        add(fields, "status", text("status." + order.status()
                .name()));
        add(fields, "placed-at", time(order.placedAt()));
        add(fields, "confirmed-at", time(order.confirmedAtOrNull()));
        add(fields, "completed-at", time(order.completedAtOrNull()));
        if (order.cycleNoOrNull() != null && order.subscriptionIdOrNull() != null) {
            add(fields, "subscription", text("subscription", String.valueOf(order.subscriptionIdOrNull()), order
                    .cycleNoOrNull()));
        }
        add(fields, "lines", order.lines()
                .stream()
                .map(this::line)
                .collect(Collectors.joining("\n")));
        add(fields, "charges", order.charges()
                .stream()
                .map(charge -> text(charge.kind() == OrderChargeKind.DISCOUNT ? "discount" : "charge",
                        messages.getMessage(charge.labelKey(), null, LOCALE), charge
                                .amountWon()))
                .collect(Collectors.joining("\n")));
        add(fields, "total", text("won", order.totalWon()));
        add(fields, "recipient", joined(person.recipientName(), person.recipientPhone()));
        add(fields, "site-reference", order.siteReferenceOrNull());
        add(fields, "confirmations", lines(SqlFragment.of("""
                SELECT item, text_hash, confirmed_at FROM kasl.commerce_order_confirmation
                 WHERE order_id = :order ORDER BY id
                """), order.id(), row -> text("confirmation", row.getString("item"), timeOf(Rows.instant(row,
                "confirmed_at")), row.getString("text_hash"))));
        add(fields, "payments", lines(SqlFragment.of("""
                SELECT amount, method_kind, approved_at, approval_number, created_at FROM kasl.commerce_payment
                 WHERE order_id = :order AND (status = 'PAID' OR captured_amount IS NOT NULL) ORDER BY id
                """), order.id(), row -> text("payment", row.getLong("amount"), orDash(row.getString("method_kind")),
                timeOf(orElse(Rows.optionalInstant(row, "approved_at"), Rows.instant(row, "created_at"))), orDash(row
                        .getString("approval_number")))));
        add(fields, "refunds", refunds(order.id(), null));
        addWithdrawals(fields, withdrawals);
        // 판매자의 정보를 추가해 다시 작성했으면 이전 문서도 포함한다
        jdbcClient.sql("""
                SELECT body_text, body_hash, created_at, sent_at FROM kasl.commerce_contract_document
                 WHERE order_id = :order AND body_text IS NOT NULL ORDER BY id DESC
                """)
                .param("order", order.id())
                .query((result, rowNumber) -> {
                    String label = LABEL + (rowNumber == 0 ? "contract" : "contract-earlier");
                    return List.of(new RetainedField(label, result.getString("body_text")), new RetainedField(label
                            + "-delivery",
                            text("contract-delivery", timeOf(Rows.instant(result, "created_at")), orDash(time(Rows
                                    .optionalInstant(result, "sent_at"))), result.getString("body_hash"))));
                })
                .list()
                .forEach(fields::addAll);
        return List.copyOf(fields);
    }

    /** 거래 기록을 분리 보관한 뒤에 받은 청약철회와 추가한 환급의 기록. */
    List<RetainedField> after(StoredOrder order, List<StoredWithdrawal> withdrawals, Instant separatedAt) {
        List<RetainedField> fields = new ArrayList<>();
        add(fields, "status", text("status." + order.status()
                .name()));
        addWithdrawals(fields, withdrawals);
        add(fields, "refunds", refunds(order.id(), separatedAt));
        return List.copyOf(fields);
    }

    private String line(StoredOrder.Line line) {
        String name = line.optionOrNull() == null ? line.name() : line.name() + " (" + line.optionOrNull() + ")";
        return text("line", name, line.unitPriceWon(), line.quantity(), line.amountWon(), orDash(time(line
                .supplyStartedAtOrNull())), orDash(time(line.suppliedAtOrNull())));
    }

    private void addWithdrawals(List<RetainedField> fields, List<StoredWithdrawal> withdrawals) {
        for (StoredWithdrawal withdrawal : withdrawals) {
            StoredWithdrawal.Decision decision = withdrawal.decision();
            List<@Nullable String> parts = new ArrayList<>();
            parts.add(text("withdrawal", withdrawal.declaredOn()
                    .toString(),
                    message("kasl.commerce.withdrawal.ground." + withdrawal.ground()
                            .name()),
                    text("withdrawal-status." + withdrawal.status()
                            .name()),
                    orDash(time(decision.decidedAt()))));
            parts.add(withdrawal.detail());
            if (decision.acceptedWon() != null) {
                parts.add(text("withdrawal-accepted", decision.acceptedWon()));
            }
            withdrawal.items()
                    .forEach(item -> addItem(parts, item));
            parts.add(decision.acceptedGroundReason());
            if (decision.shortfallBasis() != null) {
                parts.add(message("kasl.commerce.withdrawal.shortfall-basis." + decision.shortfallBasis()
                        .name()));
            }
            parts.add(decision.shortfallReason());
            parts.add(joined(withdrawal.contact()
                    .name(),
                    withdrawal.contact()
                            .email()));
            add(fields, "withdrawal", joined("\n", parts));
        }
    }

    /** 철회한 상품과 결과. 처리하기 전이면 신청한 수량만 있다. */
    private void addItem(List<@Nullable String> parts, StoredWithdrawal.Item item) {
        parts.add(item.acceptedOrNull() == null
                ? text("withdrawal-item", item.line()
                        .name(), item.quantity())
                : text("withdrawal-item-decided", item.line()
                        .name(), item.quantity(), item.acceptedQuantity(), item.rejectedQuantity()));
        if (item.rejectBasis() != null) {
            parts.add(message("kasl.commerce.withdrawal.reject-basis." + item.rejectBasis()
                    .name()));
        }
        parts.add(item.rejectReason());
        if (item.ordinaryBasis() != null) {
            parts.add(text("withdrawal-ordinary-basis", message("kasl.commerce.withdrawal.reject-basis." + item
                    .ordinaryBasis()
                    .name())));
        }
        parts.add(item.ordinaryReason());
    }

    private String refunds(long orderId, @Nullable Instant after) {
        return jdbcClient
                .sql("""
                        SELECT amount, completed_at, reason_text, manual_method, delay_interest, delay_interest_paid_on,
                               delay_interest_method, dismissed_at, dismissed_reason, corrected_at,
                               corrected_by, corrected_amount, corrected_basis, corrected_reason
                          FROM kasl.commerce_refund
                         WHERE order_id = :order AND (status = 'SUCCEEDED' OR dismissed_at IS NOT NULL OR corrected_at IS NOT NULL)
                           AND (CAST(:after AS timestamptz) IS NULL OR requested_at > :after)
                         ORDER BY id
                        """)
                .param("order", orderId)
                .param("after", Rows.timestamp(after))
                .query((row, rowNumber) -> refund(row))
                .list()
                .stream()
                .collect(Collectors.joining("\n"));
    }

    /** 끝난 환급과, 환급하지 않기로 하거나 금액을 정정하고 끝낸 실패한 환급. */
    private String refund(ResultSet row) throws SQLException {
        long amount = row.getLong("amount");
        String reason = row.getString("reason_text");
        if (row.getObject("dismissed_at") != null) {
            return joined(", ", Arrays.asList(text("refund-dismissed", amount, timeOf(Rows.instant(row,
                    "dismissed_at"))), reason, row.getString("dismissed_reason")));
        }
        if (row.getObject("corrected_at") != null) {
            return joined(", ", Arrays.asList(text("refund-corrected", amount, row.getLong("corrected_amount"), timeOf(
                    Rows.instant(row, "corrected_at")), row.getString("corrected_by")), message(
                            "kasl.commerce.refund.correction.basis." + row.getString("corrected_basis")),
                    reason, row
                            .getString("corrected_reason")));
        }
        return joined(", ", Arrays.asList(text("refund", amount, timeOf(Rows.instant(row, "completed_at")), row.getLong(
                "delay_interest")), row.getString("manual_method"), reason,
                row.getString(
                        "delay_interest_method") == null
                                ? null
                                : text("refund-delay-interest", row.getString("delay_interest_paid_on"), row.getString(
                                        "delay_interest_method"))));
    }

    /** 한 행을 글로 만든다. */
    private interface RowText {
        String of(ResultSet row) throws SQLException;
    }

    private String lines(SqlFragment sql, long orderId, RowText text) {
        return jdbcClient.sql(sql.sql())
                .param("order", orderId)
                .query((row, rowNumber) -> text.of(row))
                .list()
                .stream()
                .collect(Collectors.joining("\n"));
    }

    private static void add(List<RetainedField> fields, String name, @Nullable String value) {
        if (value != null && !value.isEmpty()) {
            fields.add(new RetainedField(LABEL + name, value));
        }
    }

    private String text(String name, Object... arguments) {
        return messages.getMessage(TEXT + name, arguments, LOCALE);
    }

    private String message(String key) {
        return messages.getMessage(key, null, LOCALE);
    }

    private static @Nullable String time(@Nullable Instant at) {
        return at == null ? null : timeOf(at);
    }

    private static String timeOf(Instant at) {
        return KstTime.format(at, LOCALE);
    }

    private static Instant orElse(@Nullable Instant at, Instant other) {
        return at == null ? other : at;
    }

    private static String orDash(@Nullable String value) {
        return value == null ? "-" : value;
    }

    private static String joined(@Nullable String one, @Nullable String other) {
        return joined(" ", Arrays.asList(one, other));
    }

    private static String joined(String separator, List<@Nullable String> parts) {
        return parts.stream()
                .flatMap(Stream::ofNullable)
                .collect(Collectors.joining(separator));
    }
}
