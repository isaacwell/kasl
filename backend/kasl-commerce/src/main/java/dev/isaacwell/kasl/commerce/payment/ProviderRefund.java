package dev.isaacwell.kasl.commerce.payment;

import java.time.Instant;
import org.jspecify.annotations.Nullable;

/**
 * 업체가 알고 있는 환급 하나.
 *
 * @see PaymentReport.Builder#refund
 */
public final class ProviderRefund {

    private final @Nullable String providerRefundId;

    private final long amountWon;

    private final @Nullable Instant refundedAt;

    ProviderRefund(@Nullable String providerRefundId, long amountWon, @Nullable Instant refundedAt) {
        this.providerRefundId = providerRefundId;
        this.amountWon = amountWon;
        this.refundedAt = refundedAt;
    }

    /** 업체의 환급 번호. */
    public @Nullable String providerRefundId() {
        return providerRefundId;
    }

    /** 금액(원). */
    public long amountWon() {
        return amountWon;
    }

    /** 환급한 때. */
    public @Nullable Instant refundedAt() {
        return refundedAt;
    }
}
