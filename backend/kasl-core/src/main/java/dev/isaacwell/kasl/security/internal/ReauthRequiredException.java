package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 재인증이 필요한 API를 재인증 없이 불렀을 때 던진다(403, {@code code}는 {@value #CODE}). 화면은 이 {@code code}를 보고 패스키 확인을 띄운 뒤 다시 부른다.
 */
public class ReauthRequiredException extends ApiException {

    /** 기본 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.error.reauth-required";

    /** 응답의 {@code code}. */
    public static final String CODE = "reauth-required";

    /**
     * 기본 문구로 만든다.
     */
    public ReauthRequiredException() {
        super(HttpStatus.FORBIDDEN, CODE, MESSAGE_KEY);
    }
}
