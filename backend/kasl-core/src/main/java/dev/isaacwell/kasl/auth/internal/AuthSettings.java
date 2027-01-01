package dev.isaacwell.kasl.auth.internal;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import java.net.URI;
import java.time.Duration;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

/**
 * 인증 영역이 쓰는 설정을 {@code kasl.*} 속성에서 풀어 검증한 값.
 *
 * @param baseUrl
 *            사이트 주소(끝의 빗금 없음)
 * @param adminPath
 *            관리자 화면 주소
 * @param rpId
 *            패스키의 RP ID
 * @param origins
 *            패스키 서명의 origin으로 허용하는 주소. 정확히 같아야 한다
 * @param sessionIdleTimeout
 *            비활동 만료 시간
 * @param sessionMaxLifetime
 *            세션 최대 유지 시간
 * @param loginFailureLimit
 *            계정을 잠그는 실패 횟수
 * @param loginLockDuration
 *            잠금 시간
 */
public record AuthSettings(String baseUrl, String adminPath, String rpId, Set<String> origins,
        Duration sessionIdleTimeout, Duration sessionMaxLifetime, int loginFailureLimit, Duration loginLockDuration) {

    /** 재인증이 유효한 시간. */
    public static final Duration REAUTH_VALIDITY = Duration.ofMinutes(5);

    /** 초대 링크와 재설정 링크의 유효 시간. */
    public static final Duration SETUP_LINK_VALIDITY = Duration.ofDays(2);

    /** 기기 추가 링크의 유효 시간. */
    public static final Duration DEVICE_LINK_VALIDITY = Duration.ofMinutes(10);

    /** 이메일 확인 링크의 유효 시간. */
    public static final Duration EMAIL_VERIFY_VALIDITY = Duration.ofHours(24);

    /** 복구 확인 링크의 유효 시간. */
    public static final Duration RECOVERY_CONFIRM_VALIDITY = Duration.ofMinutes(10);

    /** 복구 확인 링크를 연 뒤 패스키를 등록할 수 있는 제한 세션의 길이. */
    public static final Duration RECOVERY_SESSION_VALIDITY = Duration.ofMinutes(15);

    /**
     * 제한 세션을 연장할 수 있는 횟수 (KWCAG 6.2.1·WCAG 2.2.1: 10회 이상 연장). 연장할 때마다 끝나는 시각이 지금부터 {@link #RECOVERY_SESSION_VALIDITY}가
     * 된다.
     */
    public static final int RECOVERY_SESSION_MAX_EXTENSIONS = 10;

    /** 제한 세션이 시작한 때부터 연장으로 늘릴 수 있는 가장 긴 수명: 처음 15분과 15분씩 10번. */
    public static final Duration RECOVERY_SESSION_MAX_LIFETIME = RECOVERY_SESSION_VALIDITY.multipliedBy(
            1 + RECOVERY_SESSION_MAX_EXTENSIONS);

    /** 계정당 패스키 수의 한도. */
    public static final int MAX_PASSKEYS = 10;

    /** 개발 환경에서 사이트 주소를 적지 않았을 때 쓰는 값. */
    static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    /** 개발 환경에서 관리자 주소를 적지 않았을 때 쓰는 값. */
    static final String DEVELOPMENT_ADMIN_PATH = "/kasl-admin";

    /**
     * 설정에서 값을 푼다.
     *
     * @throws IllegalStateException
     *             운영 환경에 꼭 있어야 하는 값이 없거나, 주소와 RP ID가 서로 맞지 않을 때. 앱이 시작하지 않는다
     */
    public static AuthSettings from(KaslProperties properties) {
        boolean production = properties.environment() == KaslEnvironment.PRODUCTION;
        URI configuredBaseUrl = properties.site()
                .baseUrl();
        if (configuredBaseUrl == null && production) {
            throw new IllegalStateException("kasl.site.base-url이 없습니다. 패스키 서명의 origin 검사와 초대·재설정 링크에 꼭 필요합니다");
        }
        URI baseUrl = configuredBaseUrl == null ? URI.create(DEVELOPMENT_BASE_URL) : configuredBaseUrl;
        String origin = originOf(baseUrl, "kasl.site.base-url", production);
        String host = hostOf(baseUrl);
        String configuredRpId = properties.auth()
                .rpId();
        String rpId = configuredRpId == null ? host : configuredRpId;
        requireUnderRpId(host, rpId, "kasl.site.base-url");

        Set<String> origins = new LinkedHashSet<>();
        origins.add(origin);
        URI additional = properties.auth()
                .additionalOrigin();
        if (additional != null) {
            requireUnderRpId(hostOf(additional), rpId, "kasl.auth.additional-origin");
            origins.add(originOf(additional, "kasl.auth.additional-origin", production));
        }

        String configuredAdminPath = properties.admin()
                .path();
        if (configuredAdminPath == null && production) {
            throw new IllegalStateException("kasl.admin.path가 없습니다. 초대·재설정 링크를 이 주소로 만듭니다");
        }
        String adminPath = configuredAdminPath == null ? DEVELOPMENT_ADMIN_PATH : configuredAdminPath;
        KaslProperties.Auth auth = properties.auth();
        return new AuthSettings(origin, adminPath, rpId, Set.copyOf(origins), auth.sessionIdleTimeout(),
                auth.sessionMaxLifetime(), auth.loginFailureLimit(), auth.loginLockDuration());
    }

    /**
     * 링크로 설정하는 화면의 주소 ({@code <사이트 주소><관리자 주소>/setup#<토큰>}). 토큰을 fragment에 두어 서버 로그와 Referer에 남지 않게 한다.
     */
    public String setupUrl(String token) {
        return baseUrl + adminPath + "/setup#" + token;
    }

    /**
     * 기기 추가 화면의 주소 ({@code <사이트 주소><관리자 주소>/device#<토큰>}). QR 코드에 넣는다.
     */
    public String deviceUrl(String token) {
        return baseUrl + adminPath + "/device#" + token;
    }

    /**
     * 이메일 확인 화면의 주소 ({@code <사이트 주소><관리자 주소>/verify-email#<토큰>}).
     */
    public String verifyEmailUrl(String token) {
        return baseUrl + adminPath + "/verify-email#" + token;
    }

    /**
     * 복구 확인 화면의 주소 ({@code <사이트 주소><관리자 주소>/recovery#<토큰>}).
     */
    public String recoveryUrl(String token) {
        return baseUrl + adminPath + "/recovery#" + token;
    }

    private static String hostOf(URI uri) {
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new IllegalStateException("주소에 호스트가 없습니다: " + uri);
        }
        return host.toLowerCase(Locale.ROOT);
    }

    /** 주소의 origin(스킴, 호스트, 기본이 아닌 포트). 운영 환경에서는 https만 받는다. localhost는 개발용 예외다. */
    private static String originOf(URI uri, String property, boolean production) {
        String scheme = uri.getScheme() == null
                ? ""
                : uri.getScheme()
                        .toLowerCase(Locale.ROOT);
        String host = hostOf(uri);
        boolean https = scheme.equals("https");
        boolean localhost = scheme.equals("http") && host.equals("localhost");
        if (!https && (production || !localhost)) {
            throw new IllegalStateException(property + "는 https 주소여야 합니다(개발 환경의 http://localhost만 예외): " + uri);
        }
        String path = uri.getPath();
        if ((path != null && !path.isEmpty() && !path.equals("/")) || uri.getQuery() != null
                || uri.getFragment() != null) {
            throw new IllegalStateException(property + "에는 경로를 지정하지 않습니다: " + uri);
        }
        int port = uri.getPort();
        boolean defaultPort = port == -1 || (https && port == 443) || (!https && port == 80);
        return scheme + "://" + host + (defaultPort ? "" : ":" + port);
    }

    private static void requireUnderRpId(String host, String rpId, String property) {
        if (!host.equals(rpId) && !host.endsWith("." + rpId)) {
            throw new IllegalStateException(
                    property + "의 호스트(" + host + ")가 RP ID(" + rpId + ")와 같거나 그 하위 도메인이어야 합니다");
        }
    }
}
