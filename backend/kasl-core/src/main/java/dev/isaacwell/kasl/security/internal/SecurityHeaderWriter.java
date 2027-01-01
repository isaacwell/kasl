package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.security.web.header.HeaderWriter;

/**
 * 모든 응답에 보안 헤더를 붙인다.
 *
 * <ul>
 * <li>{@code Content-Security-Policy}: 코어가 만든 정책 하나. 관리자 화면 주소 아래에서는 관리자 화면의 인라인 스크립트 해시가 든 정책을 쓴다.
 * <li>{@code X-Content-Type-Options: nosniff}: 브라우저가 내용 형식을 추측하지 않게 한다.
 * <li>{@code Referrer-Policy: strict-origin-when-cross-origin}: 다른 사이트로 나갈 때 주소의 경로(관리자 주소, 토큰)를 넘기지 않는다.
 * <li>{@code Permissions-Policy}: 쓰지 않는 브라우저 기능(카메라, 마이크, 위치 등)을 끈다. 패스키는 자기 출처에만 연다.
 * <li>{@code X-Frame-Options: DENY}: CSP의 {@code frame-ancestors 'none'}과 같은 뜻이다(옛 브라우저용).
 * <li>{@code Strict-Transport-Security}: 운영에서만. 앱은 Caddy 뒤에서 HTTP로 받으므로 요청이 HTTPS인지 보지 않고 붙인다. 고객 도메인의 다른 하위 도메인까지 묶지
 * 않도록 {@code includeSubDomains}는 넣지 않는다.
 * <li>{@code X-Robots-Tag: noindex}: API와 관리자 화면 주소.
 * <li>{@code Cache-Control: no-store}: 관리자·회원 API. 핸들러가 직접 정했으면 그대로 둔다. 사이트의 비회원 쓰기 API는 방문자가 보낸 값으로 만든 응답이라 핸들러가 정했어도
 * 바꾼다.
 * </ul>
 */
public final class SecurityHeaderWriter implements HeaderWriter {

    /** 쓰지 않는 기능은 끄고, 패스키(WebAuthn)는 자기 출처에만 연다. 브라우저가 알지 못하는 이름은 콘솔에 경고를 남기므로 넣지 않는다. */
    public static final String PERMISSIONS_POLICY = "accelerometer=(), camera=(), display-capture=(), "
            + "geolocation=(), gyroscope=(), magnetometer=(), microphone=(), midi=(), payment=(), serial=(), usb=(), "
            + "publickey-credentials-create=(self), publickey-credentials-get=(self)";

    /**
     * 요청 속성: 값(글자)이 있으면 그 응답의 CSP로 쓴다. 값은 {@link dev.isaacwell.kasl.security.ResponseContentSecurityPolicy}가 정한다. 사이트
     * 코드는 쓰지 않는다.
     */
    public static final String CSP_OVERRIDE_ATTRIBUTE = SecurityHeaderWriter.class.getName() + ".csp";

    /** HSTS 값: 1년. */
    public static final String HSTS = "max-age=31536000";

    /** 리퍼러 정책. */
    public static final String REFERRER_POLICY = "strict-origin-when-cross-origin";

    private final String publicPolicy;

    private final String adminPolicy;

    private final boolean hsts;

    private final @Nullable String adminPath;

    /**
     * @param publicPolicy
     *            공개 화면과 API의 CSP
     * @param adminPolicy
     *            관리자 화면의 CSP
     * @param hsts
     *            HSTS를 붙일지(운영)
     * @param adminPath
     *            관리자 화면의 주소. 없으면 {@code null}
     */
    public SecurityHeaderWriter(String publicPolicy, String adminPolicy, boolean hsts, @Nullable String adminPath) {
        this.publicPolicy = publicPolicy;
        this.adminPolicy = adminPolicy;
        this.hsts = hsts;
        this.adminPath = adminPath;
    }

    @Override
    public void writeHeaders(HttpServletRequest request, HttpServletResponse response) {
        String path = RequestPaths.of(request);
        // IP 접근 제어에 막힌 요청에는 관리자 주소의 헤더(관리자 화면의 CSP, no-store)를 붙이지 않는다. 없는 주소와 같아야 한다.
        boolean adminArea = adminPath != null && RequestPaths.isUnder(path, adminPath)
                && !HiddenAdminArea.isHidden(request);
        boolean api = RequestPaths.isUnder(path, RequestPaths.API);
        Object override = request.getAttribute(CSP_OVERRIDE_ATTRIBUTE);
        String policy = adminArea ? adminPolicy : publicPolicy;
        if (override instanceof String overridePolicy) {
            policy = overridePolicy;
        }
        response.setHeader("Content-Security-Policy", policy);
        response.setHeader("X-Content-Type-Options", "nosniff");
        // 더 엄격한 값을 먼저 정한 화면(일회용 링크로 여는 화면 등)은 그 값을 둔다
        if (!response.containsHeader("Referrer-Policy")) {
            response.setHeader("Referrer-Policy", REFERRER_POLICY);
        }
        response.setHeader("Permissions-Policy", PERMISSIONS_POLICY);
        response.setHeader("X-Frame-Options", "DENY");
        if (hsts) {
            response.setHeader("Strict-Transport-Security", HSTS);
        }
        if (adminArea || api) {
            response.setHeader("X-Robots-Tag", "noindex");
        }
        boolean privateApi = RequestPaths.isUnder(path, RequestPaths.ADMIN_API)
                || RequestPaths.isUnder(path, RequestPaths.MEMBER_API);
        if ((privateApi || adminArea) && !response.containsHeader(HttpHeaders.CACHE_CONTROL)) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        }
        if ("POST".equals(request.getMethod()) && RequestPaths.isUnder(path, PublicWriteEndpoints.PREFIX)) {
            response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        }
    }
}
