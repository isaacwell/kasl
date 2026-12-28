package dev.isaacwell.kasl.core;

import org.springframework.http.HttpStatus;

/**
 * 대상이 없을 때 던진다(404). 비공개·휴지통 글처럼 "있지만 보여 주면 안 되는" 것도 없는 것과 똑같이 404로 답한다.
 *
 * <pre>
 * Notice notice = repository.findById(id)
 *         .orElseThrow(NotFoundException::new);
 * </pre>
 */
public class NotFoundException extends ApiException {

    /** 기본 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.error.not-found";

    /** 응답의 {@code code}. */
    public static final String CODE = "not-found";

    /**
     * 기본 문구("찾을 수 없습니다")로 만든다.
     */
    public NotFoundException() {
        this(MESSAGE_KEY);
    }

    /**
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param messageArguments
     *            메시지에 끼워 넣을 값
     */
    public NotFoundException(String messageKey, Object... messageArguments) {
        super(HttpStatus.NOT_FOUND, CODE, messageKey, messageArguments);
    }
}
