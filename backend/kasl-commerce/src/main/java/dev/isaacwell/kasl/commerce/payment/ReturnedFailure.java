package dev.isaacwell.kasl.commerce.payment;

import org.jspecify.annotations.Nullable;

/**
 * 복귀 요청의 값에서 읽은 실패나 취소({@link PaymentProvider#returnedFailure}).
 */
public final class ReturnedFailure {

    /** 실패의 종류. 값이 추가될 수 있다. */
    public enum Kind {

        /** 구매자가 결제창에서 취소했다. 구매자는 주문 확인 화면에서 다시 결제할 수 있다. */
        BUYER_CANCELLED,

        /** 카드사나 업체가 거절했다. */
        REJECTED,

        /** 그 밖의 실패. */
        FAILED
    }

    private final Kind kind;

    private final @Nullable String buyerText;

    private ReturnedFailure(Kind kind, @Nullable String buyerText) {
        this.kind = kind;
        this.buyerText = buyerText;
    }

    /**
     * 실패를 만든다.
     *
     * @param kind
     *            종류
     * @param buyerText
     *            구매자에게 표시할 수 있는 설명. 일반 텍스트로 표시한다. 500자를 넘으면 뒤를 생략한다
     */
    public static ReturnedFailure of(Kind kind, @Nullable String buyerText) {
        return new ReturnedFailure(kind, PaymentFailure.shortened(buyerText));
    }

    /** 종류. */
    public Kind kind() {
        return kind;
    }

    /** 구매자에게 표시할 수 있는 설명. */
    public @Nullable String buyerText() {
        return buyerText;
    }
}
