package dev.isaacwell.kasl.commerce;

import org.jspecify.annotations.Nullable;

/**
 * 구매자. 회원의 주문만 지원한다.
 *
 * <p>
 * 전자우편주소는 필수다: 계약 내용을 적은 문서를 보내는 곳이고, 문서를 받지 못한 구매자의 청약철회 기간은 시작하지 않는다(전자상거래법 제13조 제2항, 제17조 제1항 제2호). 이름과 전화번호는 법령이
 * 요구하지 않는다. 배송이나 연락에 필요하지 않으면 전화번호를 넘기지 않는다.
 */
public final class Buyer {

    static final int MAX_NAME = 100;

    static final int MAX_EMAIL = 254;

    static final int MAX_PHONE = 30;

    private final long memberId;

    private final String email;

    private final @Nullable String name;

    private final @Nullable String phone;

    private Buyer(long memberId, String email, @Nullable String name, @Nullable String phone) {
        this.memberId = memberId;
        this.email = email;
        this.name = name;
        this.phone = phone;
    }

    /**
     * 회원인 구매자.
     *
     * @param memberId
     *            회원 번호
     * @param email
     *            계약 내용을 적은 문서와 안내를 받을 전자우편주소
     */
    public static Buyer member(long memberId, String email) {
        String checked = InputTexts.required("구매자의 전자우편주소", email, MAX_EMAIL);
        if (checked.indexOf('@') < 1 || checked.indexOf(' ') >= 0) {
            throw new IllegalArgumentException("구매자의 전자우편주소 형식이 아닙니다");
        }
        return new Buyer(memberId, checked, null, null);
    }

    /** 이름을 추가한 값. */
    public Buyer withName(String name) {
        return new Buyer(memberId, email, InputTexts.required("구매자의 이름", name, MAX_NAME), phone);
    }

    /** 전화번호를 추가한 값. */
    public Buyer withPhone(String phone) {
        return new Buyer(memberId, email, name, InputTexts.required("구매자의 전화번호", phone, MAX_PHONE));
    }

    /** 회원 번호. */
    public long memberId() {
        return memberId;
    }

    /** 전자우편주소. */
    public String email() {
        return email;
    }

    /** 이름. 넘기지 않았으면 {@code null}. */
    public @Nullable String name() {
        return name;
    }

    /** 전화번호. 넘기지 않았으면 {@code null}. */
    public @Nullable String phone() {
        return phone;
    }

    /** 개인정보를 표시하지 않는다. */
    @Override
    public String toString() {
        return "Buyer[memberId=" + memberId + "]";
    }
}
