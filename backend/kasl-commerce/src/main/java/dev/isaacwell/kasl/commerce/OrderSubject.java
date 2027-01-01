package dev.isaacwell.kasl.commerce;

import java.util.regex.Pattern;

/**
 * 사이트가 정한 주문의 대상(작업, 신청 등). 종류와 참조값으로 구분한다. 지정하면 그 대상의 유효한 주문은 하나만 있을 수 있다.
 *
 * <p>
 * 거래 기록과 함께 보존되고 관리자 화면에 표시되므로 개인정보를 넣지 않는다.
 */
public final class OrderSubject {

    private static final Pattern TYPE = Pattern.compile("[a-z0-9-]{1,30}");

    private static final Pattern REFERENCE = Pattern.compile("[\\x21-\\x7E]{1,100}");

    private final String type;

    private final String reference;

    private OrderSubject(String type, String reference) {
        this.type = type;
        this.reference = reference;
    }

    /**
     * 대상을 만든다.
     *
     * @param type
     *            종류. 소문자, 숫자, 하이픈 30자 이하
     * @param reference
     *            참조값. 공백이 없는 ASCII 100자 이하
     */
    public static OrderSubject of(String type, String reference) {
        if (!TYPE.matcher(type)
                .matches()) {
            throw new IllegalArgumentException("대상의 종류는 소문자, 숫자, 하이픈만 30자까지 사용할 수 있습니다: " + type);
        }
        if (!REFERENCE.matcher(reference)
                .matches()) {
            throw new IllegalArgumentException("대상의 참조값은 공백이 없는 ASCII 문자만 100자까지 사용할 수 있습니다");
        }
        return new OrderSubject(type, reference);
    }

    /** 종류. */
    public String type() {
        return type;
    }

    /** 참조값. */
    public String reference() {
        return reference;
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof OrderSubject subject && type.equals(subject.type)
                && reference.equals(subject.reference);
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + reference.hashCode();
    }

    @Override
    public String toString() {
        return type + ":" + reference;
    }
}
