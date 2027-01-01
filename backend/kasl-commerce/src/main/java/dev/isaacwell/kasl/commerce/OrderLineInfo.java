package dev.isaacwell.kasl.commerce;

/**
 * 계약 내용을 적은 문서에 기재하는 상품 정보 하나.
 */
public final class OrderLineInfo {

    private final String labelKey;

    private final String value;

    OrderLineInfo(String labelKey, String value) {
        this.labelKey = labelKey;
        this.value = value;
    }

    /** 항목 이름의 문구 키. */
    public String labelKey() {
        return labelKey;
    }

    /** 값. */
    public String value() {
        return value;
    }
}
