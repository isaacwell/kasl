package dev.isaacwell.kasl.security;

import dev.isaacwell.kasl.core.ModuleApi;
import jakarta.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * 경로 규칙의 예외 목록. 코어와 선택 모듈의 {@link PublicEndpointProvider} 빈을 모은 결과다.
 *
 * <p>
 * 경로 규칙 필터, CSRF 검사, 횟수 제한 필터, 관리자 API 권한 선언 검사가 모두 이 목록 하나를 본다.
 */
@ModuleApi
public final class PublicEndpointRegistry {

    /** 예외를 등록할 수 있는 패키지. 코어와 선택 모듈이 이 아래에 있다. */
    public static final String ALLOWED_PACKAGE = "dev.isaacwell.kasl";

    private final List<Entry> entries;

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
                collected.add(new Entry(endpoint, PathPatternRequestMatcher.withDefaults()
                        .matcher(endpoint.method(), endpoint.pattern())));
            }
        }
        this.entries = List.copyOf(collected);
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
                    .getName() + " (사이트의 공개 쓰기는 코어의 공개 폼 기능을 씁니다)");
        }
    }

    private record Entry(PublicEndpoint endpoint, RequestMatcher matcher) {
    }
}
