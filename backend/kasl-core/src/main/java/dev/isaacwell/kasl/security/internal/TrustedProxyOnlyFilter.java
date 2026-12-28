package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.RequestPaths;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.InetAddress;
import java.util.Optional;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 운영 환경의 웹 포트는 신뢰 프록시(Caddy)에서 온 연결만 받는다 ({@code docs/environment/README.md} "앱이 듣는 포트").
 *
 * <p>
 * 앞단(cloudflared)은 Caddy에만 연결해야 하지만, 루트 없는 Podman에서는 인터넷 있는 네트워크의 컨테이너가 인터넷 없는 {@code proxy} 네트워크의 앱 주소에 직접 닿을 수
 * 있다(출발지는 그 네트워크의 게이트웨이로 보인다). 그 길로 온 요청은 Caddy의 점검 모드와 본문 크기 제한을 건너뛴다. 그래서 앱이 연결의 출발지를 보고, 신뢰 프록시
 * 주소({@code kasl.proxy.trusted-addresses})가 아니면 본문 없이 403으로 끝낸다.
 *
 * <p>
 * 예외는 컨테이너 안의 상태 확인 하나다: 루프백에서 온 {@code /health}. 판단은 서블릿 필터 체인의 맨 앞(세션·보안 필터보다 앞)에서 하므로 거절한 요청은 세션도 횟수 제한의 행도 만들지 않는다.
 * 경로는 {@link RequestPaths}로 읽는다. 개발 환경에는 Caddy가 없으므로 이 필터를 등록하지 않는다.
 */
public final class TrustedProxyOnlyFilter extends OncePerRequestFilter {

    private final ClientIpResolver clientIpResolver;

    private final String healthPath;

    /**
     * @param clientIpResolver
     *            신뢰 프록시 주소를 아는 판정기
     * @param healthPath
     *            컨테이너 안의 상태 확인이 부르는 경로
     */
    public TrustedProxyOnlyFilter(ClientIpResolver clientIpResolver, String healthPath) {
        this.clientIpResolver = clientIpResolver;
        this.healthPath = healthPath;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (clientIpResolver.fromTrustedProxy(request) || isLocalHealthCheck(request)) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setHeader("Cache-Control", "no-store");
        response.setContentLength(0);
    }

    private boolean isLocalHealthCheck(HttpServletRequest request) {
        Optional<InetAddress> remote = IpRange.parseAddress(request.getRemoteAddr());
        return remote.isPresent() && remote.get()
                .isLoopbackAddress()
                && RequestPaths.of(request)
                        .equals(healthPath);
    }

    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return true;
    }

    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return true;
    }
}
