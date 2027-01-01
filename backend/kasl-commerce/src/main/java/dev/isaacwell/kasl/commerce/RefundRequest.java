package dev.isaacwell.kasl.commerce;

import org.jspecify.annotations.Nullable;

/**
 * 요청할 환급. 금액은 사람이 정한다.
 *
 * <pre>
 * refunds.refund(RefundRequest.forOrder(orderId)
 *         .amountWon(10_000)
 *         .reason(RefundReason.AGREEMENT, null)
 *         .build());
 * </pre>
 */
public final class RefundRequest {

    static final int MAX_REASON = 1_000;

    private final long orderId;

    private final long amountWon;

    private final RefundReason reason;

    private final @Nullable String reasonText;

    private RefundRequest(long orderId, long amountWon, RefundReason reason, @Nullable String reasonText) {
        this.orderId = orderId;
        this.amountWon = amountWon;
        this.reason = reason;
        this.reasonText = reasonText;
    }

    /**
     * 그 주문의 환급을 만든다.
     *
     * @param orderId
     *            주문
     */
    public static Builder forOrder(long orderId) {
        return new Builder(orderId);
    }

    static long amount(long amountWon) {
        if (amountWon < 1) {
            throw new IllegalArgumentException("환급 금액은 1원 이상으로 지정해야 합니다");
        }
        return amountWon;
    }

    static RefundReason selectable(RefundReason reason) {
        if (reason == RefundReason.AUTO_CANCEL || reason == RefundReason.PAYMENT_CANCEL
                || reason == RefundReason.SUBSCRIPTION_CANCEL) {
            throw new IllegalArgumentException("모듈이 사용하는 환급의 이유는 지정할 수 없습니다: " + reason);
        }
        return reason;
    }

    static @Nullable String reasonText(RefundReason reason, @Nullable String text) {
        String checked = InputTexts.optional("환급하는 이유", text, MAX_REASON);
        if (reason == RefundReason.OTHER && checked == null) {
            throw new IllegalArgumentException("환급하는 이유가 그 밖의 이유이면 설명을 입력해야 합니다");
        }
        return checked;
    }

    static <T> T required(String name, @Nullable T value) {
        if (value == null) {
            throw new IllegalArgumentException(name + "을(를) 지정해야 합니다");
        }
        return value;
    }

    /** 주문. */
    public long orderId() {
        return orderId;
    }

    /** 환급할 금액(원). */
    public long amountWon() {
        return amountWon;
    }

    /** 이유의 종류. */
    public RefundReason reason() {
        return reason;
    }

    /** 이유의 설명. */
    public @Nullable String reasonText() {
        return reasonText;
    }

    /**
     * {@link RefundRequest}를 만든다. 금액과 이유는 필수다.
     */
    public static final class Builder {

        private final long orderId;

        private long amountWon;

        private @Nullable RefundReason reason;

        private @Nullable String reasonText;

        private Builder(long orderId) {
            this.orderId = orderId;
        }

        /** 환급할 금액(원). 1 이상이고 결제 금액에서 이미 환급했거나 요청한 금액을 뺀 값 이하다. */
        public Builder amountWon(long amount) {
            this.amountWon = amount(amount);
            return this;
        }

        /**
         * 이유.
         *
         * @param kind
         *            종류
         * @param text
         *            설명. {@link RefundReason#OTHER}이면 필수다. 구매자에게 표시할 수 있는 내용만 입력한다
         */
        public Builder reason(RefundReason kind, @Nullable String text) {
            this.reason = selectable(kind);
            this.reasonText = reasonText(kind, text);
            return this;
        }

        /** 값을 만든다. */
        public RefundRequest build() {
            return new RefundRequest(orderId, amount(amountWon), required("환급하는 이유", reason), reasonText);
        }
    }
}
