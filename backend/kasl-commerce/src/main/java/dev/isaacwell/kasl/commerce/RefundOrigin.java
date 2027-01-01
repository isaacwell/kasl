package dev.isaacwell.kasl.commerce;

/**
 * 환급의 출처. 값이 추가될 수 있다.
 */
public enum RefundOrigin {

    /** 이 모듈이 업체에 요청했다. */
    MODULE("module"),

    /** 업체의 관리 화면에서 직접 취소한 것을 조회로 확인했다. */
    PROVIDER_SIDE("provider-side"),

    /** 업체를 거치지 않고 환급한 사실을 기록했다. */
    MANUAL("manual"),

    /** 인정하지 않는 결제를 자동으로 취소했다. */
    AUTO_CANCEL("auto-cancel");

    private final String code;

    RefundOrigin(String code) {
        this.code = code;
    }

    /** 저장하는 값. */
    public String code() {
        return code;
    }

    /** 저장된 값으로 찾는다. */
    public static RefundOrigin of(String code) {
        for (RefundOrigin origin : values()) {
            if (origin.code.equals(code)) {
                return origin;
            }
        }
        throw new IllegalArgumentException("알 수 없는 환급의 출처입니다: " + code);
    }
}
