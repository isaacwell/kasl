package dev.isaacwell.kasl.commerce;

import org.jspecify.annotations.Nullable;

/**
 * 정기 결제의 해지.
 */
public final class CancellationRequest {

    /** 해지하는 쪽. 값이 추가될 수 있다. */
    public enum RequestedBy {

        /** 구매자. */
        BUYER,

        /** 판매자. */
        SELLER
    }

    private final CancellationChoice choice;

    private final RequestedBy requestedBy;

    private final @Nullable String reason;

    private CancellationRequest(CancellationChoice choice, RequestedBy requestedBy, @Nullable String reason) {
        this.choice = choice;
        this.requestedBy = requestedBy;
        this.reason = reason;
    }

    /** 구매자의 해지. 이유를 요구하지 않는다. */
    public static CancellationRequest byBuyer(CancellationChoice choice) {
        return new CancellationRequest(choice, RequestedBy.BUYER, null);
    }

    /**
     * 판매자의 해지. 바로 종료하고 이용하지 않은 기간의 금액을 환급한다.
     *
     * @param reason
     *            구매자에게 알릴 이유
     */
    public static CancellationRequest bySeller(String reason) {
        return new CancellationRequest(CancellationChoice.IMMEDIATE_REFUND, RequestedBy.SELLER, InputTexts.required(
                "정기 결제를 해지하는 이유", reason, RefundRequest.MAX_REASON));
    }

    /** 방법. */
    public CancellationChoice choice() {
        return choice;
    }

    /** 해지하는 쪽. */
    public RequestedBy requestedBy() {
        return requestedBy;
    }

    /** 이유. 구매자의 해지이면 {@code null}. */
    public @Nullable String reason() {
        return reason;
    }
}
