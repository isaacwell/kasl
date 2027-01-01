package dev.isaacwell.kasl.test.sharedfixture.shared;

/** 여러 기능이 함께 사용하는 코드. */
public final class PhoneNumbers {

    private PhoneNumbers() {
    }

    /** 표시할 전화번호. */
    public static String display() {
        return "02-000-0000";
    }
}
