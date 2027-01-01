package dev.isaacwell.kasl.commerce.payment;

import org.jspecify.annotations.Nullable;

/**
 * 결제되지 않은 이유.
 */
public final class PaymentFailure {

    private static final int MAX_TEXT = 500;

    private final PaymentFailureCategory category;

    private final @Nullable String buyerText;

    private PaymentFailure(PaymentFailureCategory category, @Nullable String buyerText) {
        this.category = category;
        this.buyerText = buyerText;
    }

    /**
     * 이유를 만든다.
     *
     * @param category
     *            종류
     * @param buyerText
     *            업체가 구매자에게 표시하라고 준 설명. 일반 텍스트로 표시한다. 500자를 넘으면 뒤를 생략한다
     */
    public static PaymentFailure of(PaymentFailureCategory category, @Nullable String buyerText) {
        return new PaymentFailure(category, shortened(buyerText));
    }

    static @Nullable String shortened(@Nullable String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String cleaned = text.strip()
                .replaceAll("\\p{Cntrl}+", " ");
        return cleaned.length() <= MAX_TEXT ? cleaned : cleaned.substring(0, MAX_TEXT);
    }

    /** 종류. */
    public PaymentFailureCategory category() {
        return category;
    }

    /** 구매자에게 표시할 수 있는 설명. */
    public @Nullable String buyerText() {
        return buyerText;
    }
}
