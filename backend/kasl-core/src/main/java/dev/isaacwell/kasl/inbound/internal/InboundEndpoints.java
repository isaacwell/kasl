package dev.isaacwell.kasl.inbound.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.inbound.InboundCall;
import dev.isaacwell.kasl.inbound.InboundScheme;
import dev.isaacwell.kasl.inbound.InboundSecrets;
import dev.isaacwell.kasl.inbound.InboundVerifier;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.http.HttpServletRequest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.web.method.HandlerMethod;

/**
 * 외부 서버가 호출하는 주소({@link InboundCall})와 그 호출자. 시작 검사가 처리기의 규칙을 확인한 뒤 한 번 연다. 검증 구현이나 비밀 값에 문제가 있으면 열지 않고 앱이 시작하지 않는다.
 */
public final class InboundEndpoints {

    /** 설정 이름. 뒤에 {@code .<이름>.secret}이 붙는다. */
    public static final String PROPERTY = "kasl.inbound.callers";

    private static final Logger log = LoggerFactory.getLogger(InboundEndpoints.class);

    private static final int MIN_SECRET_LENGTH = 32;

    /** 헤더로 보낼 수 있는 글자만 받는다. 짧은 값은 업체가 발급한 것으로 선언했을 때만 받는다. */
    private static final Pattern SECRET = Pattern.compile("[\\x21-\\x7E]{16,512}");

    private final PublicEndpointRegistry registry;

    private final Map<String, KaslProperties.InboundCaller> settings;

    private final boolean production;

    private final ListableBeanFactory beans;

    private volatile Map<String, Endpoint> endpoints = Map.of();

    /**
     * @param registry
     *            경로 규칙의 예외 목록
     * @param settings
     *            호출자마다의 비밀 값
     * @param production
     *            운영 환경인지. 비밀 값이 없으면 시작하지 않는다
     * @param beans
     *            검증 구현을 찾는 곳
     */
    public InboundEndpoints(PublicEndpointRegistry registry, Map<String, KaslProperties.InboundCaller> settings,
            boolean production, ListableBeanFactory beans) {
        this.registry = registry;
        this.settings = Map.copyOf(settings);
        this.production = production;
        this.beans = beans;
    }

    /**
     * 선언한 주소를 예외 목록에 추가한다. 한 번만 호출할 수 있다.
     *
     * @param handlers
     *            {@link InboundCallRules}를 통과한 처리기: 주소 → 처리기
     * @throws IllegalStateException
     *             검증 구현이나 비밀 값에 문제가 있을 때
     */
    public void open(Map<String, HandlerMethod> handlers) {
        Map<String, Endpoint> opened = new HashMap<>();
        List<String> problems = new ArrayList<>();
        Map<String, String> propertyBySecret = new HashMap<>();
        Set<String> unused = new HashSet<>(settings.keySet());
        for (Map.Entry<String, HandlerMethod> handler : handlers.entrySet()) {
            InboundCall call = InboundCallRules.declarationOf(handler.getValue());
            if (call == null) {
                throw new IllegalStateException("@InboundCall이 없습니다: " + handler.getValue());
            }
            unused.remove(call.caller());
            Endpoint endpoint = endpoint(call, propertyBySecret, problems);
            if (endpoint != null) {
                opened.put(handler.getKey(), endpoint);
            }
        }
        if (!problems.isEmpty()) {
            throw new IllegalStateException("외부 서버가 호출하는 주소(@InboundCall)를 열 수 없습니다:\n  " + String.join("\n  ",
                    problems));
        }
        for (String name : unused) {
            log.warn("{}.{} 설정이 있지만 이 이름의 @InboundCall이 없습니다. 이름이 틀렸거나 더 사용하지 않는 비밀 값인지 확인하세요", PROPERTY, name);
        }
        registry.openInboundCalls(List.copyOf(opened.keySet()));
        endpoints = Map.copyOf(opened);
    }

    private @Nullable Endpoint endpoint(InboundCall call, Map<String, String> propertyBySecret,
            List<String> problems) {
        String caller = call.caller();
        String[] names = beans.getBeanNamesForType(call.verifier());
        if (names.length != 1) {
            problems.add(caller + ": 검증 구현(" + call.verifier()
                    .getName() + ")의 빈이 하나 있어야 하는데 " + names.length + "개입니다");
            return null;
        }
        InboundVerifier verifier = beans.getBean(names[0], InboundVerifier.class);
        InboundScheme scheme = verifier.scheme();
        KaslProperties.InboundCaller setting = settings.get(caller);
        String current = setting == null ? null : setting.secret();
        String previous = setting == null ? null : setting.previousSecret();
        String property = PROPERTY + "." + caller;
        if (!scheme.hasSharedSecret()) {
            if (current != null || previous != null) {
                problems.add(property + ": 비밀 값이 없는 방식으로 선언했는데 설정에 비밀 값이 있습니다. 검증 구현의 선언이나 설정을 수정하세요");
            }
        } else {
            String development = scheme.developmentSecret();
            if (current == null && !production) {
                current = development;
            } else if (production && development != null && (development.equals(current) || development.equals(
                    previous))) {
                problems.add(property + ": 개발 환경에서만 사용하는 비밀 값입니다. 코드에 있는 값이므로 운영 환경에는 새 값을 지정하세요");
            }
            if (current == null || !current.equals(development)) {
                checkSecret(property + ".secret", current, scheme, propertyBySecret, problems);
            }
            checkSecret(property + ".previous-secret", previous, scheme, propertyBySecret, problems);
            if (current == null && production) {
                problems.add(property + ".secret: 운영 환경에 꼭 있어야 하는 비밀 값이 없습니다");
            } else if (current == null) {
                log.info("{}.secret이 없어 이 호출자의 주소는 503으로 답합니다", property);
            }
        }
        return new Endpoint(call, verifier, scheme, current, previous);
    }

    /** 값은 문제 문장에 적지 않는다. */
    private static void checkSecret(String property, @Nullable String value, InboundScheme scheme,
            Map<String, String> propertyBySecret, List<String> problems) {
        if (value == null) {
            return;
        }
        int minimum = scheme.hasIssuedSecret() ? 16 : MIN_SECRET_LENGTH;
        if (!SECRET.matcher(value)
                .matches() || value.length() < minimum) {
            problems.add(property + ": 공백 없는 영문, 숫자, 기호 " + minimum + "~512자여야 합니다"
                    + (scheme.hasIssuedSecret() ? "" : "(업체가 발급해 길이를 정할 수 없으면 InboundScheme.issuedSecret()을 선언하세요)"));
        }
        String same = propertyBySecret.putIfAbsent(value, property);
        if (same != null) {
            problems.add(property + ": " + same + "와 같은 값입니다. 호출자마다, 교체할 때마다 다른 값을 지정하세요");
        }
    }

    /** 요청이 외부 서버가 호출하는 주소면 그 주소의 선언. */
    @Nullable
    Endpoint find(HttpServletRequest request) {
        Map<String, Endpoint> current = endpoints;
        return current.isEmpty() || !"POST".equals(request.getMethod())
                ? null
                : current.get(RequestPaths.of(request));
    }

    /** 연 주소들의 선언. */
    public Collection<Endpoint> endpoints() {
        return endpoints.values();
    }

    /**
     * 주소 하나의 선언과 한도.
     */
    public static final class Endpoint {

        private final String caller;

        private final long maxBodyBytes;

        private final InboundVerifier verifier;

        private final InboundScheme scheme;

        private final @Nullable String current;

        private final @Nullable String previous;

        private final RateLimitPolicy limit;

        private final RateLimitPolicy failedByIp;

        private final RateLimitPolicy failedByDay;

        /** 업체에 동시에 조회하는 수. */
        private final Semaphore lookups = new Semaphore(SecurityBaseline.INBOUND_CONCURRENT_LOOKUPS);

        Endpoint(InboundCall call, InboundVerifier verifier, InboundScheme scheme, @Nullable String current,
                @Nullable String previous) {
            this.caller = call.caller();
            this.maxBodyBytes = call.maxBodyKb() * 1024L;
            this.verifier = verifier;
            this.scheme = scheme;
            this.current = current;
            this.previous = previous;
            String kind = "inbound." + caller;
            this.limit = RateLimitPolicy.of(kind, call.limit(), Duration.ofMinutes(call.windowMinutes()));
            this.failedByIp = RateLimitPolicy.of(kind + ".failed", SecurityBaseline.INBOUND_FAILURES_PER_MINUTE,
                    Duration.ofMinutes(1));
            this.failedByDay = RateLimitPolicy.of(kind + ".failed-day", InboundFailureAlerts.THRESHOLD,
                    RateLimitPolicy.MAX_WINDOW);
        }

        String caller() {
            return caller;
        }

        long maxBodyBytes() {
            return maxBodyBytes;
        }

        InboundVerifier verifier() {
            return verifier;
        }

        InboundScheme scheme() {
            return scheme;
        }

        boolean lookup() {
            return scheme.kind() == InboundScheme.Kind.LOOKUP;
        }

        boolean secretMissing() {
            return scheme.hasSharedSecret() && current == null;
        }

        InboundSecrets secrets() {
            return InboundSecrets.of(current, previous);
        }

        RateLimitPolicy limit() {
            return limit;
        }

        RateLimitPolicy failedByIp() {
            return failedByIp;
        }

        RateLimitPolicy failedByDay() {
            return failedByDay;
        }

        Semaphore lookups() {
            return lookups;
        }
    }
}
