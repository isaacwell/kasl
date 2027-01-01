package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.RequestPaths;
import dev.isaacwell.kasl.security.SameOriginOnly;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * 다른 출처의 브라우저 스크립트에 공개 조회 API를 읽게 하는 설정({@code kasl.security.cors}).
 *
 * <ul>
 * <li>허용 출처와 함께 <b>주소도 적는다</b>. 공개 API 전체를 열지 않으므로, 나중에 추가된 API가 모르는 사이에 허용되지 않는다.
 * <li>GET만 허용한다. 사전 요청(OPTIONS)에는 답하지 않으므로 쓰기와 사용자 지정 헤더({@code X-Kasl-Api-Key} 포함)를 쓰는 요청은 브라우저가 차단한다.
 * <li>{@code Access-Control-Allow-Credentials}를 붙이지 않는다: 쿠키를 담은 요청의 응답은 브라우저가 스크립트에 주지 않는다.
 * <li>{@link SameOriginOnly}를 붙인 API는 상위 주소를 허용해도 제외한다.
 * </ul>
 *
 * <p>
 * 틀린 설정(별표, 경로가 붙은 출처, 공개 API가 아닌 주소, 받는 GET이 없는 주소)이면 앱이 시작하지 않는다.
 */
public final class PublicApiCors implements SmartInitializingSingleton {

    /** 허용 출처의 설정 이름. */
    public static final String ORIGINS_PROPERTY = "kasl.security.cors.allowed-origins";

    /** 허용 주소의 설정 이름. */
    public static final String PATHS_PROPERTY = "kasl.security.cors.paths";

    private static final Pattern PATH = Pattern.compile(RequestPaths.PUBLIC_API + "(/[A-Za-z0-9_-]+)+");

    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]");

    private final Set<String> origins;

    private final List<String> paths;

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    /** {@link SameOriginOnly}를 붙인 주소. 시작할 때 처리기 목록에서 모은다. 모으기 전에는 아무 주소도 허용하지 않는다. */
    private volatile @Nullable List<RequestMatcher> excluded;

    /**
     * @param origins
     *            허용 출처
     * @param paths
     *            허용할 공개 API의 주소. 그 아래 주소를 포함한다
     * @param production
     *            운영 환경인지. 운영에서는 {@code http} 출처를 받지 않는다
     * @param handlerMappings
     *            앱의 처리기 목록
     * @throws IllegalStateException
     *             설정이 틀렸을 때
     */
    public PublicApiCors(List<String> origins, List<String> paths, boolean production,
            ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
        if (origins.isEmpty() != paths.isEmpty()) {
            throw new IllegalStateException(ORIGINS_PROPERTY + "와 " + PATHS_PROPERTY + "는 함께 설정해야 합니다");
        }
        origins.forEach(origin -> requireOrigin(origin, production));
        for (String path : paths) {
            if (!PATH.matcher(path)
                    .matches()) {
                throw new IllegalStateException(PATHS_PROPERTY + "에는 " + RequestPaths.PUBLIC_API
                        + "/ 아래의 주소를 작성하세요(별표, 경로 변수, 끝의 /는 사용할 수 없습니다): " + path);
            }
        }
        this.origins = Set.copyOf(origins);
        this.paths = List.copyOf(paths);
        this.handlerMappings = handlerMappings;
    }

    /** 브라우저가 {@code Origin} 헤더에 담는 모양과 글자까지 같아야 한다. 다르면 설정해도 조용히 허용되지 않으므로 시작할 때 알린다. */
    private static void requireOrigin(String origin, boolean production) {
        URI uri;
        try {
            uri = new URI(origin);
        } catch (URISyntaxException e) {
            throw invalidOrigin(origin);
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null) {
            throw invalidOrigin(origin);
        }
        int defaultPort = switch (scheme) {
            case "https" -> 443;
            case "http" -> 80;
            default -> throw invalidOrigin(origin);
        };
        int port = uri.getPort();
        String expected = scheme + "://" + host.toLowerCase(Locale.ROOT) + (port == -1 ? "" : ":" + port);
        if (!expected.equals(origin) || port == defaultPort) {
            throw invalidOrigin(origin);
        }
        if ("http".equals(scheme) && (production || !LOCAL_HOSTS.contains(host))) {
            throw new IllegalStateException(ORIGINS_PROPERTY + "의 출처는 https여야 합니다(개발 환경의 localhost만 http를 사용할 수 있습니다): "
                    + origin);
        }
    }

    private static IllegalStateException invalidOrigin(String origin) {
        return new IllegalStateException(ORIGINS_PROPERTY
                + "에는 출처를 https://www.example.org 형식으로 작성하세요(별표, 경로, 끝의 /, 기본 포트, 대문자는 사용할 수 없습니다): " + origin);
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (paths.isEmpty()) {
            return;
        }
        List<String> allowed = new ArrayList<>();
        List<String> sameOriginOnly = new ArrayList<>();
        handlerMappings.forEach(mapping -> {
            for (Map.Entry<RequestMappingInfo, HandlerMethod> handler : mapping.getHandlerMethods()
                    .entrySet()) {
                RequestMappingInfo info = handler.getKey();
                Set<RequestMethod> methods = info.getMethodsCondition()
                        .getMethods();
                if (!methods.isEmpty() && !methods.contains(RequestMethod.GET)) {
                    continue;
                }
                boolean excludes = AnnotatedElementUtils.hasAnnotation(handler.getValue()
                        .getMethod(), SameOriginOnly.class);
                (excludes ? sameOriginOnly : allowed).addAll(info.getPatternValues());
            }
        });
        for (String path : paths) {
            if (allowed.stream()
                    .noneMatch(pattern -> covers(path, pattern))) {
                throw new IllegalStateException(PATHS_PROPERTY + "의 주소에 다른 출처에 허용할 수 있는 GET API가 없습니다: " + path);
            }
        }
        PathPatternRequestMatcher.Builder matchers = PathPatternRequestMatcher.withDefaults();
        excluded = sameOriginOnly.stream()
                .<RequestMatcher>map(pattern -> matchers.matcher(HttpMethod.GET, pattern))
                .toList();
    }

    private static boolean covers(String path, String pattern) {
        return pattern.equals(path) || pattern.startsWith(path + "/");
    }

    /** 허용한 주소의 GET인지. 출처는 보지 않는다. */
    public boolean covers(HttpServletRequest request) {
        List<RequestMatcher> exclusions = excluded;
        return exclusions != null && HttpMethod.GET.matches(request.getMethod()) && paths.stream()
                .anyMatch(path -> RequestPaths.isUnder(request, path)) && exclusions.stream()
                        .noneMatch(exclusion -> exclusion.matches(request));
    }

    /** 허용한 출처인지. */
    public boolean allows(@Nullable String origin) {
        return origin != null && origins.contains(origin);
    }
}
