package dev.isaacwell.kasl.commerce;

/**
 * 배송하는 물건을 받는 사람. 물건이 있는 주문에 필수다.
 */
public final class Recipient {

    private static final int MAX_ADDRESS = 500;

    private final String name;

    private final String phone;

    private final String address;

    private Recipient(String name, String phone, String address) {
        this.name = name;
        this.phone = phone;
        this.address = address;
    }

    /**
     * 받는 사람을 만든다.
     *
     * @param name
     *            이름
     * @param phone
     *            배송하는 사람이 연락할 전화번호
     * @param address
     *            우편번호를 포함한 주소
     */
    public static Recipient of(String name, String phone, String address) {
        return new Recipient(InputTexts.required("받는 사람의 이름", name, Buyer.MAX_NAME), InputTexts.required(
                "받는 사람의 전화번호", phone, Buyer.MAX_PHONE), InputTexts.required("받는 사람의 주소", address, MAX_ADDRESS));
    }

    /** 이름. */
    public String name() {
        return name;
    }

    /** 전화번호. */
    public String phone() {
        return phone;
    }

    /** 주소. */
    public String address() {
        return address;
    }

    /** 개인정보를 표시하지 않는다. */
    @Override
    public String toString() {
        return "Recipient[]";
    }
}
