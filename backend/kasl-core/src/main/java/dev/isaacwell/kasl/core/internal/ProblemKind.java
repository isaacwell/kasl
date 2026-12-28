package dev.isaacwell.kasl.core.internal;

import org.springframework.http.HttpStatusCode;

/**
 * 상태 코드별 기본 오류 종류: 응답의 {@code code}와 기본 문구의 메시지 키.
 */
public enum ProblemKind {

    /** 400: 읽을 수 없는 요청. */
    BAD_REQUEST("bad-request", "kasl.error.bad-request"),

    /** 400: 입력 검증 오류. {@code errors}가 함께 나간다. */
    VALIDATION("validation", "kasl.error.validation"),

    /** 401: 로그인이 없거나 끝났다. */
    UNAUTHENTICATED("unauthenticated", "kasl.error.unauthenticated"),

    /** 403: 권한이 없다. */
    FORBIDDEN("forbidden", "kasl.error.forbidden"),

    /** 403: CSRF 토큰이 없거나 세션의 값과 다르다. */
    CSRF("csrf", "kasl.error.csrf"),

    /** 404. */
    NOT_FOUND("not-found", "kasl.error.not-found"),

    /** 405. */
    METHOD_NOT_ALLOWED("method-not-allowed", "kasl.error.method-not-allowed"),

    /** 409: 동시 수정. */
    CONFLICT("conflict", "kasl.error.conflict"),

    /** 413. */
    PAYLOAD_TOO_LARGE("payload-too-large", "kasl.error.payload-too-large"),

    /** 429. */
    RATE_LIMITED("rate-limited", "kasl.error.rate-limited"),

    /** 그 밖의 4xx. */
    CLIENT_ERROR("client-error", "kasl.error.bad-request"),

    /** 503. */
    UNAVAILABLE("unavailable", "kasl.error.unavailable"),

    /** 5xx: 내용을 숨긴다. */
    INTERNAL("internal", "kasl.error.internal");

    private final String code;

    private final String messageKey;

    ProblemKind(String code, String messageKey) {
        this.code = code;
        this.messageKey = messageKey;
    }

    /**
     * 응답의 {@code code}.
     */
    public String code() {
        return code;
    }

    /**
     * 기본 문구의 메시지 키.
     */
    public String messageKey() {
        return messageKey;
    }

    /**
     * 상태 코드에 맞는 기본 종류.
     */
    public static ProblemKind of(HttpStatusCode status) {
        return switch (status.value()) {
            case 400 -> BAD_REQUEST;
            case 401 -> UNAUTHENTICATED;
            case 403 -> FORBIDDEN;
            case 404 -> NOT_FOUND;
            case 405 -> METHOD_NOT_ALLOWED;
            case 409 -> CONFLICT;
            case 413 -> PAYLOAD_TOO_LARGE;
            case 429 -> RATE_LIMITED;
            case 503 -> UNAVAILABLE;
            default -> status.is5xxServerError() ? INTERNAL : CLIENT_ERROR;
        };
    }
}
