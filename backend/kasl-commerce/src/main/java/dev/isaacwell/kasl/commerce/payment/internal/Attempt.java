package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.AttemptStatus;
import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 결제 시도({@code commerce_payment}의 한 행).
 *
 * @param reference
 *            업체에 주문 번호로 보내는 참조 번호
 * @param capturedWon
 *            업체가 승인한 금액. 인정하지 않은 결제에도 있다
 * @param settlesBy
 *            이 시각이 지나면 이 시도로 대금이 새로 확정될 수 없다
 * @param closedAt
 *            업체에 결제가 없음을 확인하고 닫은 때
 */
public record Attempt(long id, long orderId, PaymentOrigin origin, String provider, String reference,
        AttemptStatus status, long amountWon, @Nullable Long capturedWon, long refundedWon, long refundPendingWon,
        @Nullable Boolean partiallyRefundable, @Nullable String providerPaymentId, @Nullable Long credentialId,
        Instant createdAt, @Nullable Instant confirmStartedAt, Instant settlesBy, @Nullable Instant closedAt,
        int checkCount) {

    /** 업체가 승인한 금액. 승인되지 않았으면 0이다. */
    public long paidWon() {
        if (capturedWon != null) {
            return capturedWon;
        }
        return status == AttemptStatus.PAID ? amountWon : 0;
    }

    /** 승인되었지만 이 주문의 결제로 인정하지 않은 시도인지. 전액을 취소해야 한다. */
    public boolean rejected() {
        return capturedWon != null && status != AttemptStatus.PAID;
    }

    /** 더 환급할 수 있는 금액. 진행 중인 환급도 제외한다. */
    public long refundableWon() {
        return paidWon() - refundedWon - refundPendingWon;
    }

    static Attempt of(ResultSet result, int rowNumber) throws SQLException {
        boolean partial = result.getBoolean("partially_refundable");
        Boolean partiallyRefundable = result.wasNull() ? null : partial;
        return new Attempt(result.getLong("id"), result.getLong("order_id"), PaymentOrigin.valueOf(result.getString(
                "origin")), result.getString("provider"), result.getString("attempt_ref"), AttemptStatus.valueOf(
                        result
                                .getString("status")),
                result.getLong("amount"), Rows.optionalLong(result, "captured_amount"),
                result.getLong("refunded_amount"), result.getLong("refund_pending_amount"), partiallyRefundable, result
                        .getString("provider_payment_id"),
                Rows.optionalLong(result, "credential_id"), Rows.instant(
                        result, "created_at"),
                Rows.optionalInstant(result, "confirm_started_at"), Rows
                        .instant(result, "settles_by"),
                Rows.optionalInstant(result, "closed_at"),
                result.getInt("check_count"));
    }
}
