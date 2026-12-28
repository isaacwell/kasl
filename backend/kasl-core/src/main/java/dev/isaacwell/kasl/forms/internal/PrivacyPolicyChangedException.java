package dev.isaacwell.kasl.forms.internal;

import dev.isaacwell.kasl.core.ConflictException;

/**
 * 방문자가 폼을 연 사이에 처리방침의 새 버전이 시행되어 동의를 받을 수 없을 때(409). 방문자가 읽은 안내와 지금의 안내가 다를 수 있으므로, 화면은 폼 정의를 다시 읽어 새 안내를 보이고 다시 동의받는다.
 */
public class PrivacyPolicyChangedException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "privacy-policy-changed";

    /** 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.forms.error.privacy-policy-changed";

    /** 정해진 문구로 만든다. */
    public PrivacyPolicyChangedException() {
        super(CODE, MESSAGE_KEY, new Object[0]);
    }
}
