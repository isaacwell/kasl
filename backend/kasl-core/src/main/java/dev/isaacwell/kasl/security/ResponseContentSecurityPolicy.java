package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.security.internal.SecurityHeaderWriter;
import jakarta.servlet.http.HttpServletRequest;

/**
 * 응답 하나에만 적용하는 {@code Content-Security-Policy}의 지정. 서버가 직접 내주는 작은 화면이 자기 스크립트나 외부 업체의 출처만 허용할 때 사용한다: 사이트 전체의 정책을 넓히지
 * 않는다.
 *
 * <p>
 * 사이트에는 공개하지 않는다. 사이트의 화면에 필요한 외부 출처는 설정({@code kasl.security.csp})에 선언한다.
 */
@ModuleApi
public final class ResponseContentSecurityPolicy {

    /** 모든 정책이 시작하는 지시문. 허용할 것만 그 뒤에 추가한다. */
    private static final String DENY_ALL = "default-src 'none';";

    private ResponseContentSecurityPolicy() {
    }

    /**
     * 이 요청의 응답에 사이트의 정책 대신 적용할 정책을 지정한다. 응답을 쓰기 전에 호출한다. 다른 보안 헤더({@code X-Frame-Options} 등)는 그대로다.
     *
     * @param request
     *            지금 처리하는 요청
     * @param policy
     *            정책 전체. {@code default-src 'none';}으로 시작한다: 지정하지 않은 종류의 자원이 허용되지 않게 한다
     * @throws IllegalArgumentException
     *             정책이 {@code default-src 'none';}으로 시작하지 않거나 줄바꿈이 있을 때
     */
    public static void apply(HttpServletRequest request, String policy) {
        if (!policy.startsWith(DENY_ALL)) {
            throw new IllegalArgumentException("응답 하나에 적용하는 CSP는 \"" + DENY_ALL + "\"으로 시작해야 합니다: " + policy);
        }
        if (policy.indexOf('\n') >= 0 || policy.indexOf('\r') >= 0) {
            throw new IllegalArgumentException("CSP에는 줄바꿈을 넣을 수 없습니다");
        }
        request.setAttribute(SecurityHeaderWriter.CSP_OVERRIDE_ATTRIBUTE, policy);
    }
}
