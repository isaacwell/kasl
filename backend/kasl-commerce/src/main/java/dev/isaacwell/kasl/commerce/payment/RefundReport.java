package dev.isaacwell.kasl.commerce.payment;

import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 업체가 환급을 처리한 결과. 처리하지 못했으면 이 값이 아니라 {@link PaymentProviderException}을 던진다.
 */
public final class RefundReport {

    private final @Nullable String providerRefundId;

    private final @Nullable Instant refundedAt;

    private RefundReport(@Nullable String providerRefundId, @Nullable Instant refundedAt) {
        this.providerRefundId = providerRefundId;
        this.refundedAt = refundedAt;
    }

    /**
     * 환급했다.
     *
     * @param providerRefundId
     *            업체의 환급 번호. 뜻을 해석하지 않는 문자열이고 200자까지다. 없으면 {@code null}
     * @param refundedAt
     *            환급한 때. 업체가 제공하지 않으면 {@code null}
     */
    public static RefundReport refunded(@Nullable String providerRefundId, @Nullable Instant refundedAt) {
        return new RefundReport(providerRefundId == null ? null : PaymentReport.providerId(providerRefundId),
                refundedAt);
    }

    /** 업체의 환급 번호. */
    public Optional<String> providerRefundId() {
        return Optional.ofNullable(providerRefundId);
    }

    /** 환급한 때. */
    public Optional<Instant> refundedAt() {
        return Optional.ofNullable(refundedAt);
    }
}
