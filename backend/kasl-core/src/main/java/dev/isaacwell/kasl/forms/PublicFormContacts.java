package dev.isaacwell.kasl.forms;

import dev.isaacwell.kasl.core.ModuleApi;
import org.jspecify.annotations.Nullable;

/**
 * 관리자가 사이트에 저장한 연락처를 공개 폼에 알려 주는 자리. {@link PublicForm.Builder#alternativeContactFromSettings()}로 정한 폼이 다른 연락 방법으로
 * 안내한다.
 *
 * <p>
 * 공개 폼이 사업자 정보({@code sales})와 처리방침({@code policy}) 기능에 직접 의존하지 않게 폼 쪽에 둔 작은 인터페이스다. 두 기능이 빈으로 등록하고,
 * 순서({@code @Order})가 앞선 것부터 저장한 연락처가 있는지 확인한다.
 */
@ModuleApi
@FunctionalInterface
public interface PublicFormContacts {

    /** 사업자 정보의 순서. 문의를 받는 대표 연락처이므로 개인정보 보호책임자보다 먼저 확인한다. */
    int BUSINESS_INFO_ORDER = 0;

    /** 개인정보 보호책임자의 순서. */
    int PRIVACY_OFFICER_ORDER = 100;

    /**
     * 지금 저장된 연락처. 전화번호와 이메일이 모두 없으면 {@code null}.
     */
    @Nullable
    Contact current();

    /**
     * 방문자에게 안내할 연락처. 전화번호와 이메일 가운데 하나 이상이 있다.
     *
     * @param owner
     *            누구의 연락처인지
     * @param phone
     *            전화번호. 없으면 {@code null}
     * @param email
     *            이메일 주소. 없으면 {@code null}
     */
    record Contact(Owner owner, @Nullable String phone, @Nullable String email) {

        /**
         * 저장한 값으로 만든다. 둘 다 비어 있으면 {@code null}.
         */
        public static @Nullable Contact of(Owner owner, String phone, String email) {
            if (phone.isBlank() && email.isBlank()) {
                return null;
            }
            return new Contact(owner, phone.isBlank() ? null : phone, email.isBlank() ? null : email);
        }
    }

    /** 연락처의 주인. 문구의 메시지 키({@code kasl.forms.alternative.<code>.…})를 정한다. */
    enum Owner {

        /** 사업자 정보의 대표 연락처. */
        BUSINESS("business"),

        /** 개인정보 보호책임자. */
        PRIVACY_OFFICER("privacy-officer");

        private final String code;

        Owner(String code) {
            this.code = code;
        }

        /** 메시지 키에 쓰는 이름. */
        public String code() {
            return code;
        }
    }
}
