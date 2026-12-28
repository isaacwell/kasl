package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpMethod;

/**
 * 경로 규칙의 예외 하나: 로그인 없이 부를 수 있는 API.
 *
 * <p>
 * 기본 규칙은 "{@code /api/public/**}는 GET만, {@code /api/admin/**}는 로그인 필수, 그 밖의 {@code /api/**}는 404"다. 관리자 로그인·초대 설정·복구처럼
 * 로그인 전에 불러야 하는 API와 공개 폼 제출처럼 {@code /api/public}에 쓰는 API만 여기에 적는다. 항목마다 CSRF를 적용할지와 횟수 제한을 함께 적게 해서, 예외를 열 때 보호 수단을
 * 빠뜨리지 않게 한다.
 *
 * @param method
 *            HTTP 메소드
 * @param pattern
 *            경로 패턴(Spring MVC와 같은 문법, 예: {@code /api/public/forms/{key}/submissions})
 * @param csrf
 *            CSRF 토큰을 검사할지. 상태를 바꾸는 요청(POST 등)은 켠다. 끄려면 이유가 있어야 한다(브라우저가 아닌 곳에서 부르는 API 등)
 * @param rateLimit
 *            방문자 IP별 횟수 제한. 없으면 {@code null}
 */
@ModuleApi
public record PublicEndpoint(HttpMethod method, String pattern, boolean csrf, @Nullable RateLimitPolicy rateLimit) {

    /**
     * 값을 검증한다.
     */
    public PublicEndpoint {
        if (!pattern.startsWith("/") || pattern.contains("..")) {
            throw new IllegalArgumentException("경로 패턴은 /로 시작해야 합니다: " + pattern);
        }
        if (pattern.equals("/**") || pattern.equals("/api/**") || pattern.equals("/api/admin/**")
                || pattern.equals("/api/member/**")) {
            throw new IllegalArgumentException("영역 전체를 예외로 열 수 없습니다: " + pattern);
        }
    }

    /**
     * CSRF를 검사하고 횟수 제한을 거는 예외. 상태를 바꾸는 API의 기본 모양이다.
     */
    public static PublicEndpoint of(HttpMethod method, String pattern, RateLimitPolicy rateLimit) {
        return new PublicEndpoint(method, pattern, true, rateLimit);
    }

    /**
     * 조회(GET) 예외. CSRF 검사 대상이 아니다.
     */
    public static PublicEndpoint get(String pattern, @Nullable RateLimitPolicy rateLimit) {
        return new PublicEndpoint(HttpMethod.GET, pattern, false, rateLimit);
    }
}
