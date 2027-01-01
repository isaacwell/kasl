package dev.isaacwell.kasl.commerce.internal.refund;

/** 환급이 실패한 이유의 종류({@code commerce_refund.failure_category}). */
public enum RefundFailure {

    /** 업체가 거절했다. 처리되지 않은 것이 확실하므로 같은 요청 키로 다시 요청할 수 있다. 아직 요청하지 않은 실패도 같다. */
    REJECTED(true),

    /** 업체에 조회한 누적 환급액이 기록과 맞지 않는다. 이 환급이 처리되었을 수 있어 다시 요청하지 않는다. */
    AMOUNT_CHANGED(false),

    /** 거절된 뒤에 업체의 관리 화면에서 환급한 금액이 확인되었다. 이 환급을 대신한 것일 수 있어 다시 요청하지 않는다. */
    REFUNDED_AT_PROVIDER(false),

    /** 관리자가 업체를 거치지 않고 환급한 사실을 기록했다. 이 환급을 다시 요청하면 두 번 환급된다. */
    REPLACED_BY_MANUAL(false),

    /** 관리자가 환급하지 않기로 했다. 환급할 의무가 확인되지 않은 환급만 끝낼 수 있다. */
    DISMISSED(false),

    /** 관리자가 금액을 정정했다. 더 환급할 금액이 있으면 새 환급이 이어받는다. */
    CORRECTED(false),

    /** 남은 결제 금액보다 많다. 업체의 관리 화면에서 먼저 환급했다. */
    EXCEEDED(false),

    /** 백업에서 복원하기 전에 처리한 것으로 보이는 환급이 업체에서 확인되었다. 이 환급과 같은 것일 수 있어 요청하지 않는다. */
    FOUND_AFTER_RESTORE(true),

    /** 업체의 관리 화면에서 한 환급이 확인되었다. 이 환급과 같은 것일 수 있어 관리자가 확인하기 전에는 요청하지 않는다. */
    PROVIDER_REFUND_FOUND(true),

    /** 업체가 이 결제의 일부 환급을 지원하지 않는다. */
    PARTIAL_UNSUPPORTED(false),

    /** 업체에 조회한 결제가 기록과 다르다. */
    PAYMENT_MISMATCH(false);

    private final boolean retryable;

    RefundFailure(boolean retryable) {
        this.retryable = retryable;
    }

    boolean retryable() {
        return retryable;
    }

    /** 관리자에게 표시하는 이유. */
    String text() {
        return switch (this) {
            case REJECTED -> "결제대행 업체가 환급을 거절했습니다";
            case AMOUNT_CHANGED -> "결제대행 업체의 누적 환급액이 기록과 다릅니다. 업체의 관리 화면에서 환급 내역을 확인해 주세요";
            case REFUNDED_AT_PROVIDER -> "결제대행 업체에서 환급한 금액이 확인되어 다시 시도할 수 없습니다. 더 환급해야 하면 남은 결제 금액을 확인하고 새로 환급해 주세요";
            case REPLACED_BY_MANUAL -> "결제대행 업체를 거치지 않고 직접 환급한 것으로 기록했습니다. 다시 시도할 수 없습니다";
            case DISMISSED -> "환급하지 않기로 하고 끝냈습니다. 다시 시도할 수 없습니다. 환급해야 하면 새로 환급해 주세요";
            case CORRECTED -> "금액을 정정하고 끝냈습니다. 다시 시도할 수 없습니다";
            case EXCEEDED -> "남은 결제 금액보다 많습니다. 결제대행 업체의 관리 화면에서 이미 환급했습니다";
            case FOUND_AFTER_RESTORE ->
                "복원 전에 처리한 것으로 보이는 환급이 결제대행 업체에서 확인되었습니다. 이 환급과 같은 것이면 같은 환급으로 확인하고, 다른 환급이면 다시 시도해 주세요";
            case PROVIDER_REFUND_FOUND ->
                "결제대행 업체의 관리 화면에서 한 환급이 확인되어 요청하지 않았습니다. 이 환급과 같은 것이면 같은 환급으로 확인하고, 다른 환급이면 다시 시도해 주세요";
            case PARTIAL_UNSUPPORTED -> "결제대행 업체가 이 결제의 일부 환급을 지원하지 않습니다. 업체를 거치지 않고 환급한 뒤 기록해 주세요";
            case PAYMENT_MISMATCH -> "결제대행 업체에서 조회한 결제가 기록과 다릅니다. 업체의 관리 화면에서 결제를 확인해 주세요";
        };
    }
}
