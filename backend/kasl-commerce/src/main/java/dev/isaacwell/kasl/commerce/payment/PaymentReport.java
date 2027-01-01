package dev.isaacwell.kasl.commerce.payment;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * 업체가 알고 있는 결제의 현재 상태. 모듈은 참조 번호와 금액이 자기 기록과 같을 때만 결제로 인정한다.
 *
 * <p>
 * 업체의 번호는 뜻을 해석하지 않는 문자열이고 200자까지 올 수 있다. 대소문자를 구분해 그대로 저장한다.
 */
public final class PaymentReport {

    /** 결제의 상태. 값이 추가될 수 있다. */
    public enum State {

        /** 결제가 끝나지 않았다(인증만 했거나 확정을 기다린다). */
        PENDING,

        /** 결제되었다. 그 뒤에 환급했어도 이 상태이고, 환급한 금액은 {@link PaymentReport#refundedWon()}에 있다. */
        PAID,

        /** 결제되지 않고 끝났다. */
        FAILED,

        /** 업체에 그 결제가 없다. */
        NOT_FOUND
    }

    private static final int MAX_PROVIDER_ID = 200;

    private final String attemptRef;

    private final State state;

    private final long paidWon;

    private final long refundedWon;

    private final List<ProviderRefund> refunds;

    private final @Nullable String providerPaymentId;

    private final @Nullable PaymentMethodKind methodKind;

    private final @Nullable Integer installmentMonths;

    private final @Nullable Instant approvedAt;

    private final @Nullable String approvalNumber;

    private final @Nullable Boolean partiallyRefundable;

    private final @Nullable PaymentFailure failure;

    private PaymentReport(Builder builder) {
        this.attemptRef = builder.attemptRef;
        this.state = builder.state;
        this.paidWon = builder.paidWon;
        this.refundedWon = builder.refundedWon;
        this.refunds = List.copyOf(builder.refunds);
        this.providerPaymentId = builder.providerPaymentId;
        this.methodKind = builder.methodKind;
        this.installmentMonths = builder.installmentMonths;
        this.approvedAt = builder.approvedAt;
        this.approvalNumber = builder.approvalNumber;
        this.partiallyRefundable = builder.partiallyRefundable;
        this.failure = builder.failure;
    }

    /**
     * 결제되었다.
     *
     * @param attemptRef
     *            업체가 응답에 돌려준 참조 번호. 요청한 값을 그대로 넣지 않는다: 다른 결제의 결과인지 대조하는 값이다
     * @param paidWon
     *            업체가 승인한 금액(원). 환급한 금액을 빼지 않은 값이다
     * @param refundedWon
     *            지금까지 환급한 금액의 합(원). 업체의 관리 화면에서 취소한 금액도 포함한다
     */
    public static Builder paid(String attemptRef, long paidWon, long refundedWon) {
        if (paidWon < 1 || refundedWon < 0 || refundedWon > paidWon) {
            throw new IllegalArgumentException("결제한 금액은 1원 이상이고, 환급한 금액은 0원부터 결제한 금액까지여야 합니다");
        }
        return new Builder(attemptRef, State.PAID, paidWon, refundedWon);
    }

    /** 결제가 끝나지 않았다. */
    public static Builder pending(String attemptRef) {
        return new Builder(attemptRef, State.PENDING, 0, 0);
    }

    /** 결제되지 않고 끝났다. 업체가 결제를 거절한 결과도 예외가 아니라 이 값으로 돌려준다. */
    public static Builder failed(String attemptRef, PaymentFailure failure) {
        Builder builder = new Builder(attemptRef, State.FAILED, 0, 0);
        builder.failure = failure;
        return builder;
    }

    /** 업체에 그 결제가 없다. 참조 번호는 조회한 값이다. */
    public static PaymentReport notFound(String attemptRef) {
        return new Builder(attemptRef, State.NOT_FOUND, 0, 0).build();
    }

    /** 참조 번호. */
    public String attemptRef() {
        return attemptRef;
    }

    /** 상태. */
    public State state() {
        return state;
    }

    /** 승인한 금액(원). 결제되지 않았으면 0이다. */
    public long paidWon() {
        return paidWon;
    }

    /** 지금까지 환급한 금액의 합(원). */
    public long refundedWon() {
        return refundedWon;
    }

    /** 환급의 내역. 업체가 제공하지 않으면 비어 있다. */
    public List<ProviderRefund> refunds() {
        return refunds;
    }

    /** 업체의 결제 번호. */
    public Optional<String> providerPaymentId() {
        return Optional.ofNullable(providerPaymentId);
    }

    /** 결제 수단의 종류. */
    public Optional<PaymentMethodKind> methodKind() {
        return Optional.ofNullable(methodKind);
    }

    /** 할부 개월 수. 일시불이면 0이다. 업체가 제공하지 않으면 비어 있다. */
    public Optional<Integer> installmentMonths() {
        return Optional.ofNullable(installmentMonths);
    }

    /** 승인한 때. */
    public Optional<Instant> approvedAt() {
        return Optional.ofNullable(approvedAt);
    }

    /** 승인 번호. */
    public Optional<String> approvalNumber() {
        return Optional.ofNullable(approvalNumber);
    }

    /** 이 결제를 일부만 환급할 수 있는지. 업체가 결제마다 알려 줄 때만 있다. 거짓이면 관리자의 환급 화면이 전액 환급만 된다고 안내한다. */
    public Optional<Boolean> partiallyRefundable() {
        return Optional.ofNullable(partiallyRefundable);
    }

    /** 결제되지 않은 이유. */
    public Optional<PaymentFailure> failure() {
        return Optional.ofNullable(failure);
    }

    static String providerId(String value) {
        if (value.isEmpty() || value.length() > MAX_PROVIDER_ID) {
            throw new IllegalArgumentException("업체의 번호는 1자부터 " + MAX_PROVIDER_ID + "자까지여야 합니다");
        }
        return value;
    }

    /**
     * {@link PaymentReport}를 만든다.
     */
    public static final class Builder {

        private final String attemptRef;

        private final State state;

        private final long paidWon;

        private final long refundedWon;

        private final List<ProviderRefund> refunds = new ArrayList<>();

        private @Nullable String providerPaymentId;

        private @Nullable PaymentMethodKind methodKind;

        private @Nullable Integer installmentMonths;

        private @Nullable Instant approvedAt;

        private @Nullable String approvalNumber;

        private @Nullable Boolean partiallyRefundable;

        private @Nullable PaymentFailure failure;

        private Builder(String attemptRef, State state, long paidWon, long refundedWon) {
            this.attemptRef = attemptRef;
            this.state = state;
            this.paidWon = paidWon;
            this.refundedWon = refundedWon;
        }

        /** 업체의 결제 번호. */
        public Builder providerPaymentId(@Nullable String id) {
            this.providerPaymentId = id == null ? null : providerId(id);
            return this;
        }

        /** 결제 수단의 종류. */
        public Builder methodKind(@Nullable PaymentMethodKind kind) {
            this.methodKind = kind;
            return this;
        }

        /** 할부 개월 수. 일시불이면 0이다. */
        public Builder installmentMonths(@Nullable Integer months) {
            this.installmentMonths = months;
            return this;
        }

        /** 승인한 때. */
        public Builder approvedAt(@Nullable Instant at) {
            this.approvedAt = at;
            return this;
        }

        /** 승인 번호. */
        public Builder approvalNumber(@Nullable String number) {
            this.approvalNumber = number;
            return this;
        }

        /** 이 결제를 일부만 환급할 수 있는지. */
        public Builder partiallyRefundable(@Nullable Boolean refundable) {
            this.partiallyRefundable = refundable;
            return this;
        }

        /** 환급의 내역을 하나 추가한다. 금액은 1원 이상이다. */
        public Builder refund(@Nullable String providerRefundId, long amountWon, @Nullable Instant refundedAt) {
            if (amountWon < 1) {
                throw new IllegalArgumentException("환급의 내역은 1원 이상이어야 합니다");
            }
            refunds.add(new ProviderRefund(providerRefundId == null ? null : providerId(providerRefundId), amountWon,
                    refundedAt));
            return this;
        }

        /** 값을 만든다. */
        public PaymentReport build() {
            return new PaymentReport(this);
        }
    }
}
