package dev.isaacwell.kasl.commerce;

/**
 * 배송비, 그 밖의 비용, 할인. 총금액에 반영하고 주문 확인 화면과 계약 내용을 적은 문서에 따로 표시한다.
 */
public final class OrderCharge {

    /** 배송비의 이름으로 표시하는 문구 키. */
    static final String SHIPPING_LABEL = "kasl.commerce.charge.shipping";

    private final OrderChargeKind kind;

    private final String labelKey;

    private final long amountWon;

    private OrderCharge(OrderChargeKind kind, String labelKey, long amountWon) {
        if (amountWon < 0) {
            throw new IllegalArgumentException("비용과 할인의 금액은 0원 이상이어야 합니다. 할인도 양수로 넘깁니다");
        }
        this.kind = kind;
        this.labelKey = InputTexts.messageKey("비용이나 할인의 이름", labelKey);
        this.amountWon = amountWon;
    }

    /** 배송비. */
    public static OrderCharge shipping(long amountWon) {
        return new OrderCharge(OrderChargeKind.SHIPPING, SHIPPING_LABEL, amountWon);
    }

    /** 그 밖의 비용. 이름은 사이트의 문구 키로 넘긴다. */
    public static OrderCharge extra(String labelKey, long amountWon) {
        return new OrderCharge(OrderChargeKind.EXTRA, labelKey, amountWon);
    }

    /** 할인. 금액은 양수로 넘긴다. */
    public static OrderCharge discount(String labelKey, long amountWon) {
        return new OrderCharge(OrderChargeKind.DISCOUNT, labelKey, amountWon);
    }

    /** 종류. */
    public OrderChargeKind kind() {
        return kind;
    }

    /** 이름의 문구 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 금액(원). 할인도 양수다. */
    public long amountWon() {
        return amountWon;
    }
}
