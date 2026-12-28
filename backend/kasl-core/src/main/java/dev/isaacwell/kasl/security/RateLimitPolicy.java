package dev.isaacwell.kasl.security;

import java.time.Duration;
import java.util.regex.Pattern;

/**
 * 횟수 제한 정책 하나: 창 안에서 허용하는 횟수.
 *
 * @param kind
 *            종류의 이름(예: {@code public-api}, {@code search}, {@code admin-login}). 같은 종류끼리 함께 센다. 소문자, 숫자, {@code -},
 *            {@code .}만 쓴다
 * @param limit
 *            창 안에서 허용하는 횟수
 * @param window
 *            창의 길이. 창은 첫 요청에서 시작하고 이만큼 지나면 끝난다. 세는 동안 IP 주소를 두므로 {@link #MAX_WINDOW}를 넘을 수 없다
 */
public record RateLimitPolicy(String kind, int limit, Duration window) {

    /** 창의 최대 길이. 처리방침의 초안이 "길어도 하루"라고 적는다. */
    public static final Duration MAX_WINDOW = Duration.ofDays(1);

    private static final Pattern KIND = Pattern.compile("[a-z0-9][a-z0-9.-]{0,63}");

    /**
     * 값을 검증한다.
     */
    public RateLimitPolicy {
        if (!KIND.matcher(kind)
                .matches()) {
            throw new IllegalArgumentException("횟수 제한 종류의 이름이 맞지 않습니다: " + kind);
        }
        if (limit < 1) {
            throw new IllegalArgumentException("허용 횟수는 1 이상이어야 합니다: " + kind);
        }
        if (window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("제한을 세는 시간의 길이는 0보다 커야 합니다: " + kind);
        }
        if (window.compareTo(MAX_WINDOW) > 0) {
            throw new IllegalArgumentException("제한을 세는 시간의 길이는 하루를 넘을 수 없습니다: " + kind);
        }
    }

    /**
     * 정책을 만든다.
     */
    public static RateLimitPolicy of(String kind, int limit, Duration window) {
        return new RateLimitPolicy(kind, limit, window);
    }
}
