package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ApiException;
import org.springframework.http.HttpStatus;

/**
 * 횟수 제한을 넘었을 때 던진다(429). 응답에 {@code Retry-After}가 붙는다.
 */
public class RateLimitExceededException extends ApiException {

    /** 기본 문구의 메시지 키. */
    public static final String MESSAGE_KEY = "kasl.error.rate-limited";

    /** 응답의 {@code code}. */
    public static final String CODE = "rate-limited";

    private final long retryAfterSeconds;

    /**
     * @param result
     *            한도를 넘은 판정 결과
     */
    public RateLimitExceededException(RateLimitResult result) {
        super(HttpStatus.TOO_MANY_REQUESTS, CODE, MESSAGE_KEY);
        this.retryAfterSeconds = result.retryAfterSeconds();
    }

    /**
     * 무엇을 언제 다시 할 수 있는지 알리는 문구를 정한다.
     *
     * @param result
     *            한도를 넘은 판정 결과
     * @param messageKey
     *            사용자에게 보일 글의 메시지 키
     * @param messageArguments
     *            메시지에 끼워 넣을 값
     */
    public RateLimitExceededException(RateLimitResult result, String messageKey, Object... messageArguments) {
        super(HttpStatus.TOO_MANY_REQUESTS, CODE, messageKey, messageArguments);
        this.retryAfterSeconds = result.retryAfterSeconds();
    }

    /**
     * 다시 시도할 수 있을 때까지 남은 시간(초).
     */
    public long retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
