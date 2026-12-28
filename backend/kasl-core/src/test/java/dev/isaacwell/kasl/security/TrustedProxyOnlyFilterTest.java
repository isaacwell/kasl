package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.security.internal.IpRange;
import dev.isaacwell.kasl.security.internal.TrustedProxyOnlyFilter;
import jakarta.servlet.ServletException;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TrustedProxyOnlyFilterTest {

    private static final String CADDY = "10.90.3.10";

    private record Outcome(int status, boolean passed) {
    }

    private static Outcome createOutcome(String remote, String path) {
        TrustedProxyOnlyFilter filter = new TrustedProxyOnlyFilter(
                new ClientIpResolver(List.of(IpRange.parse(CADDY))), "/health");
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setRemoteAddr(remote);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        try {
            filter.doFilter(request, response, chain);
        } catch (IOException | ServletException e) {
            throw new IllegalStateException(e);
        }
        return new Outcome(response.getStatus(), chain.getRequest() != null);
    }

    @Nested
    @DisplayName("doFilter 테스트")
    class DoFilterTest {

        @Test
        @DisplayName("신뢰 프록시(Caddy)에서 온 요청은 통과한다")
        void doFilter_fromTrustedProxy_passes() {
            // When
            Outcome outcome = createOutcome(CADDY, "/api/public/csrf-token");

            // Then
            assertThat(outcome).isEqualTo(new Outcome(200, true));
        }

        @ParameterizedTest
        @ValueSource(strings = {"10.90.3.1", "10.90.4.2", "203.0.113.7", "127.0.0.1"})
        @DisplayName("신뢰 프록시가 아닌 출발지는 본문 없이 403이다(cloudflared 자리가 게이트웨이 주소로 직접 닿는 경우 포함)")
        void doFilter_fromOtherSource_forbidden(String remote) {
            // When
            Outcome outcome = createOutcome(remote, "/");

            // Then
            assertThat(outcome).isEqualTo(new Outcome(403, false));
        }

        @ParameterizedTest
        @ValueSource(strings = {"127.0.0.1", "::1"})
        @DisplayName("컨테이너 안의 상태 확인(루프백의 /health)은 통과한다")
        void doFilter_loopbackHealth_passes(String remote) {
            // When
            Outcome outcome = createOutcome(remote, "/health");

            // Then
            assertThat(outcome).isEqualTo(new Outcome(200, true));
        }

        @Test
        @DisplayName("루프백이 아닌 곳에서 부른 /health는 403이다")
        void doFilter_remoteHealth_forbidden() {
            // When
            Outcome outcome = createOutcome("10.90.3.1", "/health");

            // Then
            assertThat(outcome).isEqualTo(new Outcome(403, false));
        }

        @Test
        @DisplayName("루프백이라도 인코딩으로 /health처럼 보이게 한 다른 경로는 통과하지 않는다")
        void doFilter_loopbackOtherPath_forbidden() {
            // When
            Outcome outcome = createOutcome("127.0.0.1", "/health/../api/admin/auth/me");

            // Then
            assertThat(outcome).isEqualTo(new Outcome(403, false));
        }
    }
}
