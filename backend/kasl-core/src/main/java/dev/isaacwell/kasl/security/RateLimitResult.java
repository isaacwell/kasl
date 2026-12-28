package dev.isaacwell.kasl.security;

import java.time.Duration;

/**
 * 횟수 제한 판정 결과.
 *
 * @param allowed
 *            한도 안인지
 * @param count
 *            지금 창에서 센 횟수(이번 것 포함)
 * @param limit
 *            허용 횟수
 * @param retryAfter
 *            창이 끝날 때까지 남은 시간. 한도를 넘었을 때 {@code Retry-After}로 알린다. 센 것이 없으면 0
 */
public record RateLimitResult(boolean allowed, int count, int limit, Duration retryAfter) {

    /**
     * {@code Retry-After} 헤더 값(초). 1초보다 짧게 남아도 1로 올린다.
     */
    public long retryAfterSeconds() {
        return Math.max(1, (retryAfter.toMillis() + 999) / 1000);
    }
}
