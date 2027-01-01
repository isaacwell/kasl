package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * 경로 규칙의 예외 목록. 코어와 선택 모듈의 {@link PublicEndpointProvider} 빈을 모은 것과, 사이트가 {@link PublicWrite}로 연 주소, 외부 서버가 호출하는
 * 주소({@code @InboundCall})다.
 *
 * <p>
 * 경로 규칙 필터, CSRF 검사, 횟수 제한 필터, 관리자 API 권한 선언 검사가 모두 이 목록 하나를 본다.
 */
@ModuleApi
public final class PublicEndpointRegistry {

    /** 예외를 등록할 수 있는 패키지. 코어와 선택 모듈이 이 아래에 있다. */
    public static final String ALLOWED_PACKAGE = "dev.isaacwell.kasl";

    /** 사이트의 비회원 쓰기 API가 있는 자리. 코어와 모듈은 이 아래에 주소를 두지 않으므로 서로 겹치지 않는다. */
    static final String SITE_WRITES = "/api/public/site";

    /** 외부 서버가 호출하는 주소의 형식. 경로 변수와 패턴이 없다. */
    static final Pattern INBOUND_PATH = Pattern.compile(RequestPaths.INBOUND_API + "(/[a-z0-9-]+)+");

    private volatile List<Entry> entries;

    private boolean siteWritesOpened;

    private boolean inboundCallsOpened;

    /**
     * @param providers
     *            등록된 제공자
     * @throws IllegalStateException
     *             코어·선택 모듈이 아닌 코드가 등록했거나 같은 예외가 두 번 있을 때. 앱이 시작하지 않는다
     */
    public PublicEndpointRegistry(List<PublicEndpointProvider> providers) {
        List<Entry> collected = new ArrayList<>();
        for (PublicEndpointProvider provider : providers) {
            requireCorePackage(provider);
            for (PublicEndpoint endpoint : provider.publicEndpoints()) {
                for (Entry existing : collected) {
                    if (existing.endpoint()
                            .method()
                            .equals(endpoint.method())
                            && existing.endpoint()
                                    .pattern()
                                    .equals(endpoint.pattern())) {
                        throw new IllegalStateException(
                                "같은 예외가 두 번 등록됐습니다: " + endpoint.method() + " " + endpoint.pattern());
                    }
                }
                collected.add(entry(endpoint));
            }
        }
        this.entries = List.copyOf(collected);
    }

    /**
     * 사이트가 {@link PublicWrite}로 연 주소를 더한다. 코어의 시작 검사가 규칙을 확인한 뒤 한 번 부르고, 두 번째부터는 거부하므로 앱이 뜬 뒤에는 목록이 바뀌지 않는다. 사이트와 모듈은
     * 부르지 않는다.
     *
     * @param endpoints
     *            더할 주소. 모두 {@code /api/public/site/} 아래의 POST이고 횟수 제한과 CSRF 검사가 있어야 한다
     * @throws IllegalStateException
     *             이미 불렀을 때
     */
    public synchronized void openSiteWrites(List<PublicEndpoint> endpoints) {
        if (siteWritesOpened) {
            throw new IllegalStateException("사이트의 비회원 쓰기 API는 앱이 시작할 때 코어가 한 번만 엽니다");
        }
        List<Entry> opened = new ArrayList<>(entries);
        // 패턴이 겹치면(/a/{id}와 /a/b) Spring처럼 더 자세한 것을 먼저 본다: 요청을 받을 처리기와 한도가 어긋나지 않는다
        PathPatternParser parser = PathPatternParser.defaultInstance;
        endpoints.stream()
                .sorted(Comparator.comparing(endpoint -> parser.parse(endpoint.pattern())))
                .forEach(endpoint -> {
                    if (!endpoint.pattern()
                            .startsWith(SITE_WRITES + "/") || !HttpMethod.POST.equals(endpoint.method())
                            || !endpoint.csrf()
                            || endpoint.rateLimit() == null) {
                        throw new IllegalStateException("사이트의 비회원 쓰기 API로 열 수 없습니다: " + endpoint.method() + " "
                                + endpoint.pattern());
                    }
                    opened.add(entry(endpoint));
                });
        siteWritesOpened = true;
        this.entries = List.copyOf(opened);
    }

    /**
     * 외부 서버가 호출하는 주소({@code @InboundCall})를 더한다. 코어의 시작 검사가 규칙을 확인한 뒤 한 번 호출하고, 두 번째부터는 거부한다. 사이트와 모듈은 호출하지 않는다.
     *
     * <p>
     * CSRF를 검사하지 않는다: CSRF는 브라우저가 쿠키를 자동으로 보내는 것을 이용하는 공격이고, 이 주소는 쿠키를 읽지 않고 서명으로 확인한다. 방문자 IP별 횟수 제한도 두지 않는다: 업체는 적은
     * 수의 IP에서 많이 보내므로 받는 필터가 호출자의 이름과 실패한 횟수로 집계한다. 그래서 {@link PublicEndpoint}가 아니라 경로만 받는다.
     *
     * @param paths
     *            더할 경로. 모두 {@code /api/inbound/} 아래이고 변하는 부분이 없어야 한다
     * @throws IllegalStateException
     *             이미 호출했거나 경로가 맞지 않을 때
     */
    public synchronized void openInboundCalls(List<String> paths) {
        if (inboundCallsOpened) {
            throw new IllegalStateException("외부 서버가 호출하는 주소는 앱이 시작할 때 코어가 한 번만 엽니다");
        }
        List<Entry> opened = new ArrayList<>(entries);
        for (String path : paths) {
            if (!INBOUND_PATH.matcher(path)
                    .matches()) {
                throw new IllegalStateException("외부 서버가 호출하는 주소로 열 수 없습니다: " + path);
            }
            opened.add(entry(new PublicEndpoint(HttpMethod.POST, path, false, null)));
        }
        inboundCallsOpened = true;
        this.entries = List.copyOf(opened);
    }

    private static Entry entry(PublicEndpoint endpoint) {
        return new Entry(endpoint, PathPatternRequestMatcher.withDefaults()
                .matcher(endpoint.method(), endpoint.pattern()));
    }

    /**
     * 등록된 예외 전체.
     */
    public List<PublicEndpoint> endpoints() {
        return entries.stream()
                .map(Entry::endpoint)
                .toList();
    }

    /**
     * 요청에 맞는 예외. 없으면 빈 값.
     */
    public Optional<PublicEndpoint> find(HttpServletRequest request) {
        for (Entry entry : entries) {
            if (entry.matcher()
                    .matches(request)) {
                return Optional.of(entry.endpoint());
            }
        }
        return Optional.empty();
    }

    private static void requireCorePackage(PublicEndpointProvider provider) {
        String packageName = provider.getClass()
                .getPackageName();
        if (!packageName.equals(ALLOWED_PACKAGE) && !packageName.startsWith(ALLOWED_PACKAGE + ".")) {
            throw new IllegalStateException("경로 규칙의 예외는 코어와 선택 모듈만 등록할 수 있습니다. 사이트 코드가 등록했습니다: " + provider.getClass()
                    .getName()
                    + " (비회원이 개인정보를 보내는 쓰기는 공개 폼으로, 외부 서버가 호출하는 주소는 @InboundCall로, 그 밖의 쓰기는 @PublicWrite로 만듭니다)");
        }
    }

    private record Entry(PublicEndpoint endpoint, RequestMatcher matcher) {
    }
}
