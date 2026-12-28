package dev.isaacwell.kasl.core;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * 오류 응답으로 바뀌는 예외의 공통 상위 클래스.
 *
 * <p>
 * 코어의 예외 처리기가 RFC 9457 {@code application/problem+json}으로 바꾼다. 사용자에게 보일 글은 문구가 아니라 <b>메시지 키</b>로 갖고, 응답을 만들 때 요청의 언어로
 * 푼다. 예외의 {@code getMessage()}는 개발자용이라 응답에 나가지 않는다.
 *
 * <p>
 * 기능 코드는 이 클래스를 직접 쓰지 않고 {@link NotFoundException}, {@link ConflictException}, {@link ForbiddenException},
 * {@link InvalidInputException}을 던진다.
 */
public abstract class ApiException extends RuntimeException {

    private final HttpStatus status;

    private final String code;

    private final String messageKey;

    private final transient Object[] messageArguments;

    /**
     * @param status
     *            응답 상태 코드
     * @param code
     *            오류의 종류를 나타내는 고정된 이름(응답의 {@code code}). 화면이 문구가 아니라 이 값으로 가른다
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param messageArguments
     *            메시지에 끼워 넣을 값
     */
    protected ApiException(HttpStatus status, String code, String messageKey, Object... messageArguments) {
        super(code + " (" + messageKey + ")");
        this.status = status;
        this.code = code;
        this.messageKey = messageKey;
        this.messageArguments = messageArguments.clone();
    }

    /**
     * 응답 상태 코드.
     */
    public HttpStatus status() {
        return status;
    }

    /**
     * 오류의 종류를 나타내는 고정된 이름.
     */
    public String code() {
        return code;
    }

    /**
     * 사용자에게 보일 글의 메시지 키.
     */
    public String messageKey() {
        return messageKey;
    }

    /**
     * 메시지에 끼워 넣을 값.
     */
    public Object[] messageArguments() {
        return messageArguments.clone();
    }

    /**
     * 필드별 오류. 입력 검증 오류가 아니면 빈 목록.
     */
    public List<FieldMessage> fieldMessages() {
        return List.of();
    }

    /**
     * 응답에 더 싣는 값(RFC 9457의 확장 멤버). 화면이 문구를 읽지 않고 쓸 수 있는 건수 같은 값만 넣는다. 응답의 기본 항목({@code type}, {@code title},
     * {@code status}, {@code detail}, {@code instance}, {@code code}, {@code errors}, {@code traceId})과 같은 이름은 쓰지 않는다.
     */
    public Map<String, Object> properties() {
        return Map.of();
    }
}
