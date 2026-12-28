package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimitResult;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.RateLimitFilter;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Optional;

/**
 * 데이터를 읽어 만드는 공개 응답(첫 HTML, RSS)의 횟수 제한. 공개 API의 한도는 {@link RateLimitFilter}가 걸지만, 같은 데이터를 첫 HTML로 읽는 요청은 그 필터를 거치지
 * 않으므로 {@link PublicPageHandler}가 데이터를 읽기 직전에 여기서 센다.
 *
 * <ul>
 * <li>검색어가 있는 요청은 공개 API의 검색과 <b>같은 몫</b>으로 센다: 둘을 번갈아 불러 두 배로 쓰지 못한다.
 * <li>페이지의 몫은 공개 API와 <b>따로</b> 센다: 한 번의 방문이 첫 HTML 하나와 API 여러 번이라, 함께 세면 정상 방문자의 API 몫이 줄어든다.
 * </ul>
 */
public final class PublicPageLimits {

    private final RateLimiter rateLimiter;

    private final ClientIpResolver clientIpResolver;

    private final RateLimitPolicy pagePolicy;

    private final RateLimitPolicy searchPolicy;

    /**
     * @param rateLimiter
     *            횟수 제한기
     * @param clientIpResolver
     *            방문자 IP 판정
     * @param pagePolicy
     *            페이지와 RSS의 정책
     * @param searchPolicy
     *            검색의 정책. 공개 API의 검색과 같은 것
     */
    public PublicPageLimits(RateLimiter rateLimiter, ClientIpResolver clientIpResolver, RateLimitPolicy pagePolicy,
            RateLimitPolicy searchPolicy) {
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
        this.pagePolicy = pagePolicy;
        this.searchPolicy = searchPolicy;
    }

    /** 페이지 요청 하나를 센다. 한도를 넘었으면 그 결과를 돌려준다. */
    Optional<RateLimitResult> exceededByPage(HttpServletRequest request) {
        if (RateLimitFilter.hasSearch(request)) {
            Optional<RateLimitResult> search = exceeded(searchPolicy, request);
            if (search.isPresent()) {
                return search;
            }
        }
        return exceeded(pagePolicy, request);
    }

    /** RSS 요청 하나를 센다. 한도를 넘었으면 그 결과를 돌려준다. */
    Optional<RateLimitResult> exceededByFeed(HttpServletRequest request) {
        return exceeded(pagePolicy, request);
    }

    private Optional<RateLimitResult> exceeded(RateLimitPolicy policy, HttpServletRequest request) {
        RateLimitResult result = rateLimiter.hit(policy, clientIpResolver.resolve(request)
                .rateLimitKey());
        return result.allowed() ? Optional.empty() : Optional.of(result);
    }
}
