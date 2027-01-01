package dev.isaacwell.kasl.commerce.internal;

import dev.isaacwell.kasl.core.ConflictException;
import java.io.Serial;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * 주문·결제의 상태 때문에 요청을 처리할 수 없을 때의 오류(409). 화면이 구분해야 하는 것은 {@code code}가 다르다.
 */
public final class CommerceErrors {

    /** 사이트가 결제를 거부했다. */
    public static final String SITE_REFUSED = "site-refused";

    /** 주문이 대체되었거나 무효가 되었다. */
    public static final String ORDER_CHANGED = "order-changed";

    /** 확인할 문구가 화면이 표시한 것과 다르다. 다시 표시해야 한다. */
    public static final String NOTICES_CHANGED = "notices-changed";

    /** 결제 결과를 확인하는 중이거나 결제한 주문을 처리하는 중이다. */
    public static final String PAYMENT_IN_PROGRESS = "payment-in-progress";

    /** 이미 확인한 주문이다. */
    public static final String ALREADY_CONFIRMED = "already-confirmed";

    /** 지금은 결제할 수 없다(업체를 연결하지 않음, 최소 금액보다 적음 등). */
    public static final String PAYMENT_UNAVAILABLE = "payment-unavailable";

    /** 해지할 때의 환급액이 화면에서 확인한 금액과 다르다. 새 금액은 오류의 {@code refundWon}에 있다. */
    public static final String REFUND_CHANGED = "refund-changed";

    /** 금액 변경의 대상이 관리자가 확인한 수와 다르다. 지금의 수는 오류의 {@code targets}에 있다. */
    public static final String PRICE_CHANGE_TARGETS_CHANGED = "price-change-targets-changed";

    /** 화면을 표시한 뒤에 자동 결제의 보류를 새로 시작했거나 이미 해제했다. */
    public static final String RESTORE_HOLD_CHANGED = "restore-hold-changed";

    /** 발견한 결제가 업체에서 모두 환급되지 않아 새로 결제할 수 없다. */
    public static final String RESTORE_REVIEW_NOT_REFUNDED = "restore-review-not-refunded";

    /** 결제대행 업체에 조회하지 못해 확인하지 못했다. 다시 시도한다. */
    public static final String RESTORE_REVIEW_UNAVAILABLE = "restore-review-unavailable";

    private static final String PREFIX = "kasl.commerce.error.";

    private CommerceErrors() {
    }

    /** 구분할 필요가 없는 상태 오류. */
    public static ConflictException conflict(String name, Object... arguments) {
        return new ConflictException(PREFIX + name, arguments);
    }

    /** 화면이 {@code code}로 구분하는 상태 오류. 문구의 키는 {@code kasl.commerce.error.<name>}이다. */
    public static ConflictException coded(String code, String name, Object... arguments) {
        return new CodedConflict(code, PREFIX + name, arguments, Map.of());
    }

    /** 사이트의 문구로 알리는 거부. */
    static ConflictException refusedBySite(String messageKey, Object... arguments) {
        return new CodedConflict(SITE_REFUSED, messageKey, arguments, Map.of());
    }

    /** 주문이 변경되었다. 같은 구매자의 새 주문이 있으면 그 번호를 함께 알린다. */
    static ConflictException orderChanged(@Nullable String replacedBy) {
        return new CodedConflict(ORDER_CHANGED, PREFIX + (replacedBy == null ? "order-void" : "order-replaced"),
                new Object[0], replacedBy == null ? Map.of() : Map.of("replacedBy", replacedBy));
    }

    /** 해지할 때의 환급액이 달라졌다. 새 금액을 다시 확인해야 한다. */
    public static ConflictException refundChanged(long refundWon) {
        return new CodedConflict(REFUND_CHANGED, PREFIX + "refund-changed", new Object[]{refundWon}, Map.of(
                "refundWon", refundWon));
    }

    /** 금액 변경의 대상이 달라졌다. 대상을 다시 확인해야 한다. */
    public static ConflictException priceChangeTargetsChanged(int targets) {
        return new CodedConflict(PRICE_CHANGE_TARGETS_CHANGED, PREFIX + "price-change-targets-changed", new Object[]{
                targets}, Map.of("targets", targets));
    }

    /** 코드가 있는 409. */
    private static final class CodedConflict extends ConflictException {

        @Serial
        private static final long serialVersionUID = 1L;

        private final transient Map<String, Object> properties;

        CodedConflict(String code, String messageKey, Object[] arguments, Map<String, Object> properties) {
            super(code, messageKey, arguments);
            this.properties = properties;
        }

        @Override
        public Map<String, Object> properties() {
            return properties;
        }
    }
}
