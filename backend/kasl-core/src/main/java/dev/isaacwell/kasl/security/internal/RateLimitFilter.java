package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.core.SearchPattern;
import dev.isaacwell.kasl.core.internal.ProblemResponseWriter;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointRegistry;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 방문자 IP별 횟수 제한. 등록한 서버 호출자는 IP 대신 이름으로 센다.
 *
 * <ul>
 * <li>예외 목록의 API: 항목에 적은 정책.
 * <li>공개 API({@code /api/public/**} 조회): 넉넉한 기본 정책. 검색어({@code q})가 있는 요청은 검색 정책도 함께 건다(검색은 DB에 더 무겁다). 등록한 서버
 * 호출자({@link ApiCallers})의 GET은 IP 대신 호출자의 이름과 한도로 센다.
 * </ul>
 *
 * <p>
 * API가 아닌 공개 페이지의 첫 HTML과 RSS는 여기서 세지 않는다. 어느 주소가 데이터를 읽는지 아는 웹 영역({@code PublicPageLimits})이 센다.
 *
 * <p>
 * 넘으면 429와 {@code Retry-After}로 답한다. 세는 단위는 {@link ClientIpResolver}가 판정한 방문자 IP이고 IPv6는 /64 대역으로 묶는다. 로그인 실패 잠금은 인증
 * 영역이 같은 {@link RateLimiter}로 따로 센다.
 */
public final class RateLimitFilter extends OncePerRequestFilter {

    private final PublicEndpointRegistry registry;

    private final RateLimiter rateLimiter;

    private final ClientIpResolver clientIpResolver;

    private final RateLimitPolicy publicApiPolicy;

    private final RateLimitPolicy searchPolicy;

    private final ApiCallers callers;

    private final ProblemResponseWriter problems;

    /**
     * @param registry
     *            예외 목록
     * @param rateLimiter
     *            횟수 제한기
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param publicApiPolicy
     *            공개 API의 기본 정책
     * @param searchPolicy
     *            검색 요청의 정책
     * @param callers
     *            따로 세는 서버 호출자
     * @param problems
     *            오류 응답을 쓰는 곳
     */
    public RateLimitFilter(PublicEndpointRegistry registry, RateLimiter rateLimiter, ClientIpResolver clientIpResolver,
            RateLimitPolicy publicApiPolicy, RateLimitPolicy searchPolicy, ApiCallers callers,
            ProblemResponseWriter problems) {
        this.registry = registry;
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
        this.publicApiPolicy = publicApiPolicy;
        this.searchPolicy = searchPolicy;
        this.callers = callers;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<PublicEndpoint> endpoint = registry.find(request);
        if (endpoint.isPresent()) {
            RateLimitPolicy policy = endpoint.get()
                    .rateLimit();
            if (policy != null && reject(policy, visitorKey(request), request, response)) {
                return;
            }
        } else if (RequestPaths.isUnder(request, RequestPaths.PUBLIC_API)) {
            // 호출자는 여기서만 본다: 예외 목록의 주소, 첫 HTML, 다른 API는 헤더를 읽지 않는다
            ApiCallers.Caller caller = callers.find(request);
            RateLimitPolicy search = caller == null ? searchPolicy : caller.search();
            RateLimitPolicy all = caller == null ? publicApiPolicy : caller.publicApi();
            String key = caller == null ? visitorKey(request) : caller.name();
            if (hasSearch(request) && reject(search, key, request, response)) {
                return;
            }
            if (reject(all, key, request, response)) {
                return;
            }
        }
        chain.doFilter(request, response);
    }

    /**
     * 검색어가 있는 요청인지. 같은 이름을 여러 번 보내면 하나라도 비어 있지 않을 때 검색이다: 빈 값을 앞에 덧붙여 검색 한도를 피하지 못하게 한다.
     */
    public static boolean hasSearch(HttpServletRequest request) {
        String[] values = request.getParameterValues(SearchPattern.PARAMETER);
        if (values == null) {
            return false;
        }
        for (String value : values) {
            if (!value.isBlank()) {
                return true;
            }
        }
        return false;
    }

    private String visitorKey(HttpServletRequest request) {
        return clientIpResolver.resolve(request)
                .rateLimitKey();
    }

    /** 한 번을 세고, 한도를 넘었으면 429를 쓰고 참을 돌려준다. */
    private boolean reject(RateLimitPolicy policy, String key, HttpServletRequest request,
            HttpServletResponse response) throws IOException {
        RateLimitResult result = rateLimiter.hit(policy, key);
        if (result.allowed()) {
            return false;
        }
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(result.retryAfterSeconds()));
        problems.write(request, response, HttpStatus.TOO_MANY_REQUESTS);
        return true;
    }
}
