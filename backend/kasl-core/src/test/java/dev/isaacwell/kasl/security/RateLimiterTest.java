package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import dev.isaacwell.kasl.security.internal.RateLimitScheduledJobs;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestWebControllers;
import java.net.InetAddress;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;

@KaslIntegrationTest(classes = TestApplication.class)
class RateLimiterTest {

    private static final RateLimitPolicy POLICY = RateLimitPolicy.of("test-kind", 3, Duration.ofMinutes(10));

    @Autowired
    private RateLimiter rateLimiter;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MockMvc mockMvc;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private void hit(int times, String key) {
        for (int count = 0; count < times; count++) {
            rateLimiter.hit(POLICY, key);
        }
    }

    private static MockHttpServletRequestBuilder createLoginRequestFrom(String remoteAddress) {
        return post("/api/admin/test/login").with(request -> {
            request.setRemoteAddr(remoteAddress);
            return request;
        });
    }

    @Nested
    @DisplayName("hit 테스트")
    class HitTest {

        @Test
        @DisplayName("창 안에서 허용 횟수까지는 통과한다")
        void hit_withinLimit_isAllowed() {
            // Given
            hit(2, "203.0.113.7");

            // When
            RateLimitResult third = rateLimiter.hit(POLICY, "203.0.113.7");

            // Then
            assertThat(third.allowed()).isTrue();
        }

        @Test
        @DisplayName("허용 횟수를 넘으면 거부한다")
        void hit_overLimit_isRejected() {
            // Given
            hit(3, "203.0.113.7");

            // When
            RateLimitResult fourth = rateLimiter.hit(POLICY, "203.0.113.7");

            // Then
            assertThat(fourth.allowed()).isFalse();
        }

        @Test
        @DisplayName("거부할 때 창이 끝날 때까지 남은 시간을 알려 준다(Retry-After)")
        void hit_overLimit_reportsRetryAfter() {
            // Given
            hit(3, "203.0.113.7");
            clock.advance(Duration.ofMinutes(4));

            // When
            RateLimitResult fourth = rateLimiter.hit(POLICY, "203.0.113.7");

            // Then
            assertThat(fourth.retryAfterSeconds()).isEqualTo(360);
        }

        @Test
        @DisplayName("창이 끝나면 다시 처음부터 센다")
        void hit_afterWindow_startsNewWindow() {
            // Given
            hit(4, "203.0.113.7");
            clock.advance(Duration.ofMinutes(10));

            // When
            RateLimitResult next = rateLimiter.hit(POLICY, "203.0.113.7");

            // Then
            assertThat(next).extracting(RateLimitResult::allowed, RateLimitResult::count)
                    .containsExactly(true, 1);
        }

        @Test
        @DisplayName("한도를 넘은 뒤에 계속 요청해도 창이 늘어나지 않는다")
        void hit_repeatedOverLimit_doesNotExtendWindow() {
            // Given
            hit(3, "203.0.113.7");
            clock.advance(Duration.ofMinutes(9));
            hit(5, "203.0.113.7");
            clock.advance(Duration.ofMinutes(1));

            // When
            RateLimitResult next = rateLimiter.hit(POLICY, "203.0.113.7");

            // Then
            assertThat(next.allowed()).isTrue();
        }

        @Test
        @DisplayName("다른 방문자는 따로 센다")
        void hit_differentKey_countsSeparately() {
            // Given
            hit(4, "203.0.113.7");

            // When
            RateLimitResult other = rateLimiter.hit(POLICY, "203.0.113.8");

            // Then
            assertThat(other.allowed()).isTrue();
        }

        @Test
        @DisplayName("다른 종류는 같은 방문자라도 따로 센다")
        void hit_differentKind_countsSeparately() {
            // Given
            hit(4, "203.0.113.7");
            RateLimitPolicy other = RateLimitPolicy.of("other-kind", 3, Duration.ofMinutes(10));

            // When
            RateLimitResult result = rateLimiter.hit(other, "203.0.113.7");

            // Then
            assertThat(result.allowed()).isTrue();
        }

        @Test
        @DisplayName("센 횟수는 DB에 있어서 새로 만든 제한기(재시작, 다른 서버)도 이어서 센다")
        void hit_newInstance_continuesCounting() {
            // Given
            hit(3, "203.0.113.7");
            RateLimiter restarted = new RateLimiter(jdbcClient, transactionManager, clock);

            // When
            RateLimitResult fourth = restarted.hit(POLICY, "203.0.113.7");

            // Then
            assertThat(fourth.allowed()).isFalse();
        }

        @Test
        @DisplayName("IPv6는 /64 대역으로 묶어 센다: 같은 대역의 다른 주소도 같은 방문자다")
        void hit_ipv6SameSubnet_sharesCounter() throws Exception {
            // Given
            ClientAddress first = new ClientAddress(InetAddress.getByName("2001:db8:1:2::1"));
            ClientAddress second = new ClientAddress(InetAddress.getByName("2001:db8:1:2:aaaa:bbbb:cccc:dddd"));
            hit(3, first.rateLimitKey());

            // When
            RateLimitResult result = rateLimiter.hit(POLICY, second.rateLimitKey());

            // Then
            assertThat(result.allowed()).isFalse();
        }

        @Test
        @DisplayName("IPv6의 다른 /64 대역은 따로 센다")
        void hit_ipv6DifferentSubnet_countsSeparately() throws Exception {
            // Given
            ClientAddress first = new ClientAddress(InetAddress.getByName("2001:db8:1:2::1"));
            ClientAddress second = new ClientAddress(InetAddress.getByName("2001:db8:1:3::1"));
            hit(4, first.rateLimitKey());

            // When
            RateLimitResult result = rateLimiter.hit(POLICY, second.rateLimitKey());

            // Then
            assertThat(result.allowed()).isTrue();
        }
    }

    @Nested
    @DisplayName("peek 테스트")
    class PeekTest {

        @Test
        @DisplayName("보기만 해서는 횟수가 늘지 않는다")
        void peek_called_doesNotCount() {
            // Given
            hit(2, "203.0.113.7");
            rateLimiter.peek(POLICY, "203.0.113.7");

            // When
            RateLimitResult result = rateLimiter.peek(POLICY, "203.0.113.7");

            // Then
            assertThat(result.count()).isEqualTo(2);
        }

        @Test
        @DisplayName("허용 횟수만큼 센 뒤에는 다음 시도가 막힌 것으로 본다(실패 5회 뒤 잠금)")
        void peek_limitReached_isNotAllowed() {
            // Given
            hit(3, "admin:7");

            // When
            RateLimitResult result = rateLimiter.peek(POLICY, "admin:7");

            // Then
            assertThat(result.allowed()).isFalse();
        }
    }

    @Nested
    @DisplayName("reset 테스트")
    class ResetTest {

        @Test
        @DisplayName("지우면 처음부터 다시 센다(로그인 성공 뒤 실패 횟수 초기화)")
        void reset_afterHits_clearsCounter() {
            // Given
            hit(3, "admin:7");

            // When
            rateLimiter.reset(POLICY, "admin:7");

            // Then
            assertThat(rateLimiter.peek(POLICY, "admin:7")
                    .count()).isZero();
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("예약 작업은 창이 끝난 행만 지운다")
        void purgeExpired_mixedRows_deletesOnlyExpired() {
            // Given
            hit(1, "203.0.113.7");
            clock.advance(Duration.ofMinutes(11));
            hit(1, "203.0.113.8");

            // When
            new RateLimitScheduledJobs(rateLimiter).purgeExpired();

            // Then
            assertThat(jdbcClient.sql("SELECT client_key FROM kasl.rate_limit")
                    .query(String.class)
                    .list()).containsExactly("203.0.113.8");
        }
    }

    @Nested
    @DisplayName("횟수 제한 필터 테스트")
    class FilterTest {

        @Test
        @DisplayName("예외 목록의 API는 항목에 적은 한도를 넘으면 429다")
        void filter_registeredEndpointOverLimit_returns429() throws Exception {
            // Given
            for (int count = 0; count < TestWebControllers.LOGIN_LIMIT.limit(); count++) {
                mockMvc.perform(createLoginRequestFrom("198.51.100.9"));
            }

            // When
            MockHttpServletResponse response = mockMvc.perform(createLoginRequestFrom("198.51.100.9"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("429 응답에는 다시 시도할 수 있는 시간이 Retry-After로 붙는다")
        void filter_overLimit_setsRetryAfter() throws Exception {
            // Given
            for (int count = 0; count < TestWebControllers.LOGIN_LIMIT.limit(); count++) {
                mockMvc.perform(createLoginRequestFrom("198.51.100.9"));
            }

            // When
            MockHttpServletResponse response = mockMvc.perform(createLoginRequestFrom("198.51.100.9"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getHeader("Retry-After")).isEqualTo("60");
        }

        @Test
        @DisplayName("한 방문자가 한도를 넘어도 다른 IP의 방문자는 막히지 않는다")
        void filter_otherVisitor_isNotLimited() throws Exception {
            // Given
            for (int count = 0; count <= TestWebControllers.LOGIN_LIMIT.limit(); count++) {
                mockMvc.perform(createLoginRequestFrom("198.51.100.9"));
            }

            // When
            MockHttpServletResponse response = mockMvc.perform(createLoginRequestFrom("198.51.100.10"))
                    .andReturn()
                    .getResponse();

            // Then: 횟수 제한은 통과하고 CSRF 검사에서 걸린다
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("검색어가 있는 공개 API 요청은 검색 한도(1분에 30번)를 넘으면 429다")
        void filter_searchOverLimit_returns429() throws Exception {
            // Given
            for (int count = 0; count < 30; count++) {
                mockMvc.perform(get("/api/public/test/notes").param("q", "안내"));
            }

            // When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/test/notes").param("q", "안내"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("검색 한도를 넘어도 검색어 없는 공개 API는 계속 된다")
        void filter_searchOverLimit_doesNotBlockPlainRequests() throws Exception {
            // Given
            for (int count = 0; count <= 30; count++) {
                mockMvc.perform(get("/api/public/test/notes").param("q", "안내"));
            }

            // When
            MockHttpServletResponse response = mockMvc.perform(get("/api/public/test/notes"))
                    .andReturn()
                    .getResponse();

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }
}
