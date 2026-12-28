package dev.isaacwell.kasl.policy;

import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.ModuleApi;

/**
 * 이용약관을 시행하기 전에 회원으로 가입하거나 비회원으로 댓글을 쓰려 할 때(409, {@code code} {@value #CODE}). 가입은 이용약관에 동의하는 계약이라 동의할 약관이 있어야 하고, 방문자가
 * 올린 게시물은 조치의 내용과 절차를 미리 약관에 밝힌 뒤에 받아야 한다(정보통신망법 제44조의2 ⑤). 화면은 이 {@code code}로 양식 대신 "준비 중" 안내를 그린다.
 */
@ModuleApi
public class TermsRequiredException extends ConflictException {

    /** 응답의 {@code code}. */
    public static final String CODE = "terms-required";

    /** 회원 가입의 서버 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.terms.error.terms-required";

    /** 회원 가입을 받지 않는다는 문구로 만든다. */
    public TermsRequiredException() {
        this(MESSAGE_KEY);
    }

    /**
     * 가입이 아닌 곳에서 쓴다.
     *
     * @param messageKey
     *            지금 무엇을 받지 않는지 알리는 글의 메시지 키
     */
    public TermsRequiredException(String messageKey) {
        super(CODE, messageKey, new Object[0]);
    }
}
