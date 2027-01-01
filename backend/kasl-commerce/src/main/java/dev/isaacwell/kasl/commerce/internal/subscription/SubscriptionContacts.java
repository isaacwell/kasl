package dev.isaacwell.kasl.commerce.internal.subscription;

import java.util.Optional;

/**
 * 회원의 현재 전자우편주소와 언어. 회원 모듈이 있을 때만 빈이 있다. 정기 결제는 오래 계속되므로 주문할 때의 주소가 아니라 지금의 주소로 알린다.
 */
public interface SubscriptionContacts {

    /** 활성 회원의 주소. 정지된 회원 등은 비어 있다. */
    Optional<Contact> find(long memberId);

    /**
     * 주소와 언어.
     *
     * @param email
     *            전자우편주소
     * @param locale
     *            언어
     */
    record Contact(String email, java.util.Locale locale) {

        /** 로그에 전자우편주소가 남지 않게 한다. */
        @Override
        public String toString() {
            return "Contact[]";
        }
    }
}
