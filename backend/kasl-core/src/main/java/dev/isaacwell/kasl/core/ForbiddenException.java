package dev.isaacwell.kasl.core;

import org.springframework.http.HttpStatus;

/**
 * 로그인은 했지만 이 작업을 할 수 없을 때 던진다(403). 메뉴 권한은 {@code @RequiresPermission}이 검사하므로, 이 예외는 "자기 글만 고칠 수 있다" 같은 데이터에 따른 규칙에 쓴다.
 */
public class ForbiddenException extends ApiException {

    /** 기본 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.error.forbidden";

    /** 응답의 {@code code}. */
    public static final String CODE = "forbidden";

    /**
     * 기본 문구("이 작업을 할 권한이 없습니다")로 만든다.
     */
    public ForbiddenException() {
        this(MESSAGE_KEY);
    }

    /**
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param messageArguments
     *            메시지에 끼워 넣을 값
     */
    public ForbiddenException(String messageKey, Object... messageArguments) {
        super(HttpStatus.FORBIDDEN, CODE, messageKey, messageArguments);
    }
}
