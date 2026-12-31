package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import dev.isaacwell.kasl.security.internal.ApiCallers;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.security.rate-limit.public-api-limit=2",
        "kasl.security.rate-limit.search-limit=1",
        "kasl.security.rate-limit.callers.partner.secret=" + ApiCallerLimitTest.SECRET,
        "kasl.security.rate-limit.callers.partner.limit=5",
        "kasl.security.rate-limit.callers.partner.search-limit=3",
        "kasl.security.rate-limit.callers.second.secret=" + ApiCallerLimitTest.SECOND,
        "kasl.security.rate-limit.callers.second.limit=5"})
class ApiCallerLimitTest {

    static final String SECRET = "caller-limit-secret-0123456789-abcdef";

    static final String SECOND = "caller-limit-second-0123456789-abcdef";

    private static final String PING = "/api/public/test/ping";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private MockHttpServletResponse send(MockHttpServletRequestBuilder builder, String ip, @Nullable String secret)
            throws Exception {
        builder.with(request -> {
            request.setRemoteAddr(ip);
            return request;
        });
        if (secret != null) {
            builder.header(ApiCallers.HEADER, secret);
        }
        return mockMvc.perform(builder)
                .andReturn()
                .getResponse();
    }

    private int lastStatus(int times, String path, String ip, @Nullable String secret) throws Exception {
        int status = 0;
        for (int count = 0; count < times; count++) {
            status = send(get(path), ip, secret).getStatus();
        }
        return status;
    }

    @Test
    @DisplayName("확인된 호출자는 IP가 달라져도 이름 하나로 집계하고, 호출자의 한도를 넘으면 429다")
    void caller_acrossAddresses_isCountedByNameUpToItsLimit() throws Exception {
        // Given
        lastStatus(3, PING, "198.51.100.1", SECRET);

        // When
        int fifth = lastStatus(2, PING, "198.51.100.2", SECRET);
        MockHttpServletResponse sixth = send(get(PING), "198.51.100.3", SECRET);

        // Then
        assertThat(fifth).isEqualTo(200);
        assertThat(sixth.getStatus()).isEqualTo(429);
        assertThat(sixth.getHeader("Retry-After")).isEqualTo("60");
        assertThat(sixth.getContentAsString()).doesNotContain(SECRET);
    }

    @Test
    @DisplayName("한 호출자가 한도를 넘어도 다른 호출자와 같은 IP의 방문자는 자기 한도를 사용한다")
    void caller_overLimit_doesNotAffectOthers() throws Exception {
        // Given
        lastStatus(6, PING, "198.51.100.1", SECRET);

        // When
        int visitor = lastStatus(2, PING, "198.51.100.1", null);
        int second = lastStatus(1, PING, "198.51.100.1", SECOND);

        // Then
        assertThat(List.of(visitor, second)).containsOnly(200);
    }

    @Test
    @DisplayName("헤더의 값이 다르면 방문자와 같이 IP별 한도로 집계한다")
    void caller_wrongSecret_isCountedByAddress() throws Exception {
        // Given
        lastStatus(2, PING, "198.51.100.1", "wrong-secret-0123456789-0123456789-abc");

        // When
        int third = lastStatus(1, PING, "198.51.100.1", null);

        // Then
        assertThat(third).isEqualTo(429);
    }

    @Test
    @DisplayName("검색 요청은 호출자의 검색 한도로 따로 집계한다")
    void caller_search_usesCallerSearchLimit() throws Exception {
        // When
        int third = lastStatus(3, PING + "?q=notice", "198.51.100.1", SECRET);
        int fourth = lastStatus(1, PING + "?q=notice", "198.51.100.1", SECRET);
        int withoutSearch = lastStatus(1, PING, "198.51.100.1", SECRET);

        // Then
        assertThat(List.of(third, fourth, withoutSearch)).containsExactly(200, 429, 200);
    }

    @Test
    @DisplayName("HEAD는 비밀 값이 맞아도 IP별 한도로 집계한다: 대상은 공개 API의 GET뿐이다")
    void caller_head_isCountedByAddress() throws Exception {
        // Given
        send(request(HttpMethod.HEAD, PING), "198.51.100.1", SECRET);
        send(request(HttpMethod.HEAD, PING), "198.51.100.1", SECRET);

        // When
        MockHttpServletResponse third = send(request(HttpMethod.HEAD, PING), "198.51.100.1", SECRET);

        // Then
        assertThat(third.getStatus()).isEqualTo(429);
    }

    @Test
    @DisplayName("비밀 값이 있어도 관리자 API의 접근 권한은 생기지 않는다")
    void caller_adminApi_staysUnauthorized() throws Exception {
        // When
        MockHttpServletResponse response = send(get("/api/admin/test/me"), "198.51.100.1", SECRET);

        // Then
        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    @DisplayName("집계 행에는 호출자의 이름만 남고 비밀 값과 IP는 남지 않는다")
    void caller_counted_storesOnlyName() throws Exception {
        // When
        lastStatus(1, PING + "?q=a", "198.51.100.1", SECRET);

        // Then
        assertThat(jdbcClient.sql("SELECT kind || ' ' || client_key FROM kasl.rate_limit ORDER BY kind")
                .query(String.class)
                .list()).containsExactly("public-api-caller partner", "search-caller partner");
    }
}
