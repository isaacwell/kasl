package dev.isaacwell.kasl.commerce.payment;

/**
 * 업체가 발급한 결제 수단의 식별값. 모듈이 암호화해 저장한다. 카드 번호를 넣지 않는다.
 *
 * <p>
 * 결제에 필요한 값이 여러 개이면(식별값과 구매자의 식별 값 등) 구현이 하나로 묶어 넣는다. 1,024자까지다.
 */
public final class StoredCredential {

    private static final int MAX_VALUE = 1_024;

    private final String value;

    private StoredCredential(String value) {
        this.value = value;
    }

    /** 값으로 만든다. */
    public static StoredCredential of(String value) {
        if (value.isBlank() || value.length() > MAX_VALUE) {
            throw new IllegalArgumentException("결제 수단의 식별값은 1자부터 " + MAX_VALUE + "자까지여야 합니다");
        }
        return new StoredCredential(value);
    }

    /** 값. 로그에 남기지 않는다. */
    public String value() {
        return value;
    }

    /** 값을 표시하지 않는다. */
    @Override
    public String toString() {
        return "StoredCredential[]";
    }
}
