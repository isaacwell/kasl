package dev.isaacwell.kasl.commerce.payment;

import org.jspecify.annotations.Nullable;

/**
 * 다시 확인할 결제를 찾는 값. 업체의 통지에서 읽은 번호 하나다. 상태와 금액은 넘기지 않는다.
 */
public final class PaymentHint {

    private final @Nullable String attemptRef;

    private final @Nullable String providerPaymentId;

    private PaymentHint(@Nullable String attemptRef, @Nullable String providerPaymentId) {
        this.attemptRef = attemptRef;
        this.providerPaymentId = providerPaymentId;
    }

    /** 결제 시도의 참조 번호로 찾는다. */
    public static PaymentHint attemptRef(String attemptRef) {
        return new PaymentHint(PaymentReport.providerId(attemptRef), null);
    }

    /** 업체의 결제 번호로 찾는다. */
    public static PaymentHint providerPaymentId(String providerPaymentId) {
        return new PaymentHint(null, PaymentReport.providerId(providerPaymentId));
    }

    /** 결제 시도의 참조 번호. */
    public @Nullable String attemptRef() {
        return attemptRef;
    }

    /** 업체의 결제 번호. */
    public @Nullable String providerPaymentId() {
        return providerPaymentId;
    }
}
