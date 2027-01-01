package dev.isaacwell.kasl.commerce;

import java.time.LocalDate;
import org.jspecify.annotations.Nullable;

/**
 * 업체를 거치지 않고 환급한 사실(계좌이체 등). 업체가 처리하지 못하는 환급에 사용한다.
 */
public final class ManualRefund {

    private static final int MAX_METHOD = 200;

    private final long orderId;

    private final long amountWon;

    private final LocalDate refundedOn;

    private final String method;

    private final RefundReason reason;

    private final @Nullable String reasonText;

    private final @Nullable Long delayInterestWon;

    private ManualRefund(Builder builder, LocalDate refundedOn, String method, RefundReason reason) {
        this.orderId = builder.orderId;
        this.amountWon = RefundRequest.amount(builder.amountWon);
        this.refundedOn = refundedOn;
        this.method = method;
        this.reason = reason;
        this.reasonText = builder.reasonText;
        this.delayInterestWon = builder.delayInterestWon;
    }

    /**
     * 그 주문의 환급 기록을 만든다.
     *
     * @param orderId
     *            주문
     */
    public static Builder forOrder(long orderId) {
        return new Builder(orderId);
    }

    /** 주문. */
    public long orderId() {
        return orderId;
    }

    /** 환급한 금액(원). */
    public long amountWon() {
        return amountWon;
    }

    /** 환급한 날(대한민국 시간). */
    public LocalDate refundedOn() {
        return refundedOn;
    }

    /** 환급한 방법. */
    public String method() {
        return method;
    }

    /** 이유의 종류. */
    public RefundReason reason() {
        return reason;
    }

    /** 이유의 설명. */
    public @Nullable String reasonText() {
        return reasonText;
    }

    /** 환급이 늦어 함께 지급한 지연배상금(원). 지급하지 않았으면 {@code null}이다. */
    public @Nullable Long delayInterestWon() {
        return delayInterestWon;
    }

    /**
     * {@link ManualRefund}를 만든다. 지연배상금을 제외한 모든 값이 필수다.
     */
    public static final class Builder {

        private final long orderId;

        private long amountWon;

        private @Nullable LocalDate refundedOn;

        private @Nullable String method;

        private @Nullable RefundReason reason;

        private @Nullable String reasonText;

        private @Nullable Long delayInterestWon;

        private Builder(long orderId) {
            this.orderId = orderId;
        }

        /** 환급한 금액(원). 지연배상금은 포함하지 않는다. */
        public Builder amountWon(long amount) {
            this.amountWon = RefundRequest.amount(amount);
            return this;
        }

        /** 환급한 날(대한민국 시간). */
        public Builder refundedOn(LocalDate date) {
            this.refundedOn = date;
            return this;
        }

        /** 환급한 방법. 계좌번호는 입력하지 않는다. */
        public Builder method(String text) {
            this.method = InputTexts.required("환급한 방법", text, MAX_METHOD);
            return this;
        }

        /**
         * 이유.
         *
         * @param kind
         *            종류
         * @param text
         *            설명. {@link RefundReason#OTHER}이면 필수다
         */
        public Builder reason(RefundReason kind, @Nullable String text) {
            this.reason = RefundRequest.selectable(kind);
            this.reasonText = RefundRequest.reasonText(kind, text);
            return this;
        }

        /** 환급이 늦어 함께 지급한 지연배상금(원, 전자상거래법 제18조 제2항). 결제 금액의 환급이 아니므로 누적 환급액에 포함하지 않는다. */
        public Builder delayInterestWon(@Nullable Long amount) {
            if (amount != null && amount < 0) {
                throw new IllegalArgumentException("지연배상금은 0원 이상이어야 합니다");
            }
            this.delayInterestWon = amount;
            return this;
        }

        /** 값을 만든다. */
        public ManualRefund build() {
            return new ManualRefund(this, RefundRequest.required("환급한 날", refundedOn), RefundRequest.required(
                    "환급한 방법", method), RefundRequest.required("환급하는 이유", reason));
        }
    }
}
