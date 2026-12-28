package dev.isaacwell.kasl.core;

import org.springframework.http.HttpStatus;

/**
 * 지금 상태와 맞지 않는 요청일 때 던진다(409). 기본 문구는 동시 수정("다른 곳에서 먼저 수정했습니다")이다. 문구는 이유만 말하고 할 일은 화면이 덧붙인다.
 *
 * <p>
 * {@link BaseEntity}의 버전이 달라 저장이 실패한 경우(낙관적 잠금)는 던지지 않아도 코어가 같은 409로 바꾼다. 이 예외는 화면이 보낸 버전을 직접 비교하거나, 같은 slug가 이미 있는 것처럼
 * 업무 규칙으로 충돌을 알릴 때 쓴다.
 */
public class ConflictException extends ApiException {

    /** 동시 수정 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.error.conflict";

    /** 응답의 {@code code}. */
    public static final String CODE = "conflict";

    /**
     * 동시 수정 문구로 만든다.
     */
    public ConflictException() {
        this(MESSAGE_KEY);
    }

    /**
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param messageArguments
     *            메시지에 끼워 넣을 값
     */
    public ConflictException(String messageKey, Object... messageArguments) {
        super(HttpStatus.CONFLICT, CODE, messageKey, messageArguments);
    }

    /**
     * 화면이 가려야 하는 충돌에 따로 {@code code}를 준다.
     *
     * @param code
     *            응답의 {@code code}
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param messageArguments
     *            메시지에 끼워 넣을 값
     */
    protected ConflictException(String code, String messageKey, Object[] messageArguments) {
        super(HttpStatus.CONFLICT, code, messageKey, messageArguments);
    }
}
