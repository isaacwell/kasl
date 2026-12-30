package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.PublicWrite;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.springframework.http.HttpMethod;

/**
 * 사이트가 {@link PublicWrite}로 연 주소와 그 한도. 시작 검사({@link SecurityStartupValidator})가 처리기 목록에서 모아 한 번 넣는다.
 *
 * <p>
 * 요청에 맞는 주소는 경로 규칙의 예외 목록({@link PublicEndpointRegistry})으로 찾는다: 경로 규칙, CSRF, 횟수 제한이 본 것과 늘 같은 주소의 한도를 쓴다.
 */
public final class PublicWriteEndpoints {

    /**
     * 사이트의 비회원 쓰기 API가 있는 자리. 코어와 모듈은 이 아래에 주소를 두지 않으므로 서로 겹치지 않는다. {@link PublicEndpointRegistry#openSiteWrites}가 다시
     * 확인한다.
     */
    public static final String PREFIX = "/api/public/site";

    private final PublicEndpointRegistry registry;

    private volatile Map<PublicEndpoint, Limits> limits = Map.of();

    /**
     * @param registry
     *            경로 규칙의 예외 목록
     */
    public PublicWriteEndpoints(PublicEndpointRegistry registry) {
        this.registry = registry;
    }

    /**
     * 사이트가 연 주소를 예외 목록에 넣는다. 한 번만 부를 수 있다.
     *
     * @param declared
     *            규칙 검사를 통과한 주소들
     */
    void open(List<Declared> declared) {
        Map<PublicEndpoint, Limits> collected = declared.stream()
                .collect(Collectors.toMap(PublicWriteEndpoints::endpoint, item -> limits(item.write())));
        registry.openSiteWrites(List.copyOf(collected.keySet()));
        limits = Map.copyOf(collected);
    }

    /**
     * 요청이 사이트가 연 주소면 그 한도.
     */
    Optional<Limits> find(HttpServletRequest request) {
        Map<PublicEndpoint, Limits> current = limits;
        if (current.isEmpty()) {
            return Optional.empty();
        }
        return registry.find(request)
                .flatMap(endpoint -> Optional.ofNullable(current.get(endpoint)));
    }

    private static PublicEndpoint endpoint(Declared declared) {
        PublicWrite write = declared.write();
        return PublicEndpoint.of(HttpMethod.POST, declared.pattern(),
                RateLimitPolicy.of("site." + write.kind(), write.limit(), Duration.ofMinutes(write.windowMinutes())));
    }

    private static Limits limits(PublicWrite write) {
        return new Limits(write.kind(),
                RateLimitPolicy.of("site." + write.kind() + ".day", write.dailyLimit(), RateLimitPolicy.MAX_WINDOW),
                write.maxBodyKb() * 1024L);
    }

    /**
     * 처리기 하나가 연 주소.
     *
     * @param pattern
     *            경로 패턴
     * @param write
     *            선언
     */
    record Declared(String pattern, PublicWrite write) {
    }

    /**
     * 필터가 거는 한도. 짧은 구간의 횟수 제한은 예외 목록의 항목이 갖는다.
     *
     * @param kind
     *            종류의 이름
     * @param daily
     *            하루의 횟수 제한
     * @param maxBodyBytes
     *            본문의 최대 바이트
     */
    record Limits(String kind, RateLimitPolicy daily, long maxBodyBytes) {
    }
}
