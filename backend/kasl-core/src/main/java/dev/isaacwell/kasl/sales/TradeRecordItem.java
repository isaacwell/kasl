package dev.isaacwell.kasl.sales;

/**
 * 거래 기록에 든 개인정보 항목 하나. 개인정보 처리방침의 표에 적는 사실이 된다. {@link #required(String)}나 {@link #optional(String)}으로 만든다: 사이트가 만드는
 * 값이라 생성자를 공개하지 않는다.
 */
public final class TradeRecordItem {

    private final String labelKey;

    private final boolean required;

    private TradeRecordItem(String labelKey, boolean required) {
        this.labelKey = labelKey;
        this.required = required;
    }

    /**
     * 주문할 때 반드시 받는 항목.
     *
     * @param labelKey
     *            항목 이름의 메시지 키(예: {@code site.order.item.recipient-address}). 받는 사람처럼 구매자가 아닌 사람의 정보이면 이름에서 드러나게 적는다
     */
    public static TradeRecordItem required(String labelKey) {
        return new TradeRecordItem(labelKey, true);
    }

    /**
     * 구매자가 입력하지 않아도 되는 항목.
     *
     * @param labelKey
     *            항목 이름의 메시지 키. {@link #required(String)}와 같다
     */
    public static TradeRecordItem optional(String labelKey) {
        return new TradeRecordItem(labelKey, false);
    }

    /** 항목 이름의 메시지 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 주문할 때 반드시 받는 항목인지. */
    public boolean required() {
        return required;
    }
}
