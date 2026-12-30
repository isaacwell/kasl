package dev.isaacwell.kasl.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import dev.isaacwell.kasl.core.TestNote;
import dev.isaacwell.kasl.core.TestNoteRepository;
import dev.isaacwell.kasl.security.internal.SessionCsrfTokenRepository;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.http.Cookie;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import org.example.site.SitePublicWrites;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 사이트가 {@link PublicWrite}로 연 주소: 코어가 거는 한도와 그것을 건너뛰려는 시도.
 */
@KaslIntegrationTest(classes = TestApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(SitePublicWrites.class)
@ExtendWith(OutputCaptureExtension.class)
class PublicWriteApiTest {

    /** 테스트마다 다른 방문자 IP: 횟수 제한의 몫이 섞이지 않는다. */
    private static final AtomicInteger NEXT_ADDRESS = new AtomicInteger(1);

    @LocalServerPort
    private int port;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private SitePublicWrites.Echo echo;

    @Autowired
    private TestNoteRepository notes;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private PlatformTransactionManager transactions;

    @Autowired
    private MutableClock clock;

    private String address = "";

    @BeforeEach
    void cleanUp() {
        address = "198.51.100." + NEXT_ADDRESS.getAndIncrement();
        echo.reset();
        notes.deleteAll();
        clock.reset();
    }

    @AfterEach
    void cleanUpAfter() {
        notes.deleteAll();
        clock.reset();
    }

    private MockHttpServletResponse perform(AbstractMockHttpServletRequestBuilder<?> request) {
        try {
            return mockMvc.perform(request.with(built -> {
                built.setRemoteAddr(address);
                return built;
            }))
                    .andReturn()
                    .getResponse();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private MockHttpServletResponse performWithToken(AbstractMockHttpServletRequestBuilder<?> request) {
        List<Cookie> cookies = issueCookies();
        return perform(request.cookie(cookies.toArray(Cookie[]::new))
                .header(SessionCsrfTokenRepository.HEADER_NAME, cookies.get(1)
                        .getValue()));
    }

    private List<Cookie> issueCookies() {
        MockHttpServletResponse issued = perform(get("/api/public/csrf-token"));
        return List.of(Objects.requireNonNull(issued.getCookie("KASL-SESSION")),
                Objects.requireNonNull(issued.getCookie(SessionCsrfTokenRepository.PLAIN_COOKIE_NAME)));
    }

    private static AbstractMockHttpServletRequestBuilder<?> json(String path, String body) {
        return post(path).contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private MockHttpServletResponse sendEcho() {
        return performWithToken(json(SitePublicWrites.ECHO, "{\"text\":\"안녕\"}"));
    }

    @Nested
    @DisplayName("호출 테스트")
    class CallTest {

        @Test
        @DisplayName("토큰을 붙인 JSON은 처리하고, 처리기가 정한 캐시 정책은 no-store로 바꾼다")
        void echo_json_isHandledWithoutCaching() throws Exception {
            // Given & When
            MockHttpServletResponse response = sendEcho();

            // Then
            assertThat(List.of(response.getStatus(), response.getContentAsString(),
                    response.getHeaders("Cache-Control"))).containsExactly(200, "2", List.of("no-store"));
        }

        @Test
        @DisplayName("CSRF 토큰이 없으면 403이고 하루치를 쓰지 않는다")
        void echo_withoutToken_isForbiddenAndNotCounted() {
            // Given & When
            List<Integer> refused = new ArrayList<>();
            for (int i = 0; i < 8; i++) {
                refused.add(perform(json(SitePublicWrites.ECHO, "{}")).getStatus());
                clock.advance(Duration.ofMinutes(1));
            }

            // Then
            assertThat(refused).containsOnly(403);
            assertThat(sendEcho().getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("같은 주소의 읽기는 공개 API의 읽기다")
        void echo_get_isRead() throws Exception {
            // Given & When
            MockHttpServletResponse response = perform(get(SitePublicWrites.ECHO));

            // Then
            assertThat(response.getContentAsString()).isEqualTo("읽기");
        }

        @Test
        @DisplayName("값이 규칙에 어긋나면 422이고 보낸 값을 되돌려 주지 않는다")
        void echo_tooLongText_isInvalid() throws Exception {
            // Given
            String text = "비밀".repeat(150);

            // When
            MockHttpServletResponse response = performWithToken(
                    json(SitePublicWrites.NOT_STORED, "{\"how\":\"" + text.substring(0, 20) + "\"}"));

            // Then
            assertThat(response.getStatus()).isBetween(400, 422);
            assertThat(response.getContentAsString()).doesNotContain("비밀");
        }
    }

    @Nested
    @DisplayName("한도 테스트")
    class LimitTest {

        @Test
        @DisplayName("짧은 구간의 횟수를 넘으면 429와 Retry-After이고, 구간이 지나면 다시 받는다")
        void echo_overShortLimit_isTooManyRequests() {
            // Given
            for (int i = 0; i < 3; i++) {
                assertThat(sendEcho().getStatus()).isEqualTo(200);
            }

            // When
            MockHttpServletResponse refused = sendEcho();
            clock.advance(Duration.ofMinutes(1));

            // Then
            assertThat(refused.getStatus()).isEqualTo(429);
            assertThat(Long.parseLong(Objects.requireNonNull(refused.getHeader("Retry-After")))).isBetween(1L, 60L);
            assertThat(sendEcho().getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("구간을 바꿔 가며 보내도 하루의 횟수를 넘으면 429다")
        void echo_overDailyLimit_isTooManyRequests() {
            // Given
            for (int i = 0; i < 5; i++) {
                assertThat(sendEcho().getStatus()).isEqualTo(200);
                clock.advance(Duration.ofMinutes(1));
            }

            // When
            MockHttpServletResponse refused = sendEcho();

            // Then
            assertThat(refused.getStatus()).isEqualTo(429);
            assertThat(Long.parseLong(Objects.requireNonNull(refused.getHeader("Retry-After")))).isGreaterThan(3600);
            assertThat(echo.count()).isEqualTo(5);
        }

        @Test
        @DisplayName("본문이 한도를 넘으면 413이다")
        void echo_tooLargeBody_isRefused() {
            // Given & When
            MockHttpServletResponse response = performWithToken(
                    json(SitePublicWrites.ECHO, "{\"text\":\"" + "a".repeat(1024) + "\"}"));

            // Then
            assertThat(List.of(response.getStatus(), echo.count())).containsExactly(413, 0);
        }
    }

    @Nested
    @DisplayName("우회 테스트")
    class BypassTest {

        @Test
        @DisplayName("PUT, PATCH, DELETE와 메소드를 바꾸라는 머리글로는 열리지 않는다")
        void echo_otherMethods_areRefused() {
            // Given & When
            List<Integer> statuses = List.of(
                    performWithToken(put(SitePublicWrites.ECHO).contentType(MediaType.APPLICATION_JSON)
                            .content("{}")).getStatus(),
                    performWithToken(patch(SitePublicWrites.ECHO).contentType(MediaType.APPLICATION_JSON)
                            .content("{}")).getStatus(),
                    performWithToken(delete(SitePublicWrites.ECHO)).getStatus());
            MockHttpServletResponse overridden = perform(
                    get(SitePublicWrites.ECHO).header("X-HTTP-Method-Override", "POST"));

            // Then
            assertThat(statuses).containsOnly(405);
            assertThat(List.of(overridden.getStatus(), echo.count())).containsExactly(200, 0);
        }

        @ParameterizedTest
        @ValueSource(strings = {"text/plain", "application/x-www-form-urlencoded", "application/problem+json",
                "application/xml", "application/jsonx", "text/json", "잘못된 형식"})
        @DisplayName("application/json이 아닌 형식은 415다")
        void echo_otherContentTypes_areUnsupported(String contentType) {
            // Given & When
            MockHttpServletResponse response = performWithToken(post(SitePublicWrites.ECHO)
                    .header("Content-Type", contentType)
                    .content("{}"));

            // Then
            assertThat(List.of(response.getStatus(), echo.count())).containsExactly(415, 0);
        }

        @Test
        @DisplayName("파일을 붙인 요청과 형식을 적지 않은 요청도 415다")
        void echo_multipartOrMissingType_isUnsupported() {
            // Given & When
            List<Integer> statuses = List.of(
                    performWithToken(multipart(SitePublicWrites.ECHO).file("file", new byte[]{1})).getStatus(),
                    performWithToken(post(SitePublicWrites.ECHO).content("{}")).getStatus());

            // Then
            assertThat(statuses).containsOnly(415);
            assertThat(echo.count()).isZero();
        }

        @ParameterizedTest
        @ValueSource(strings = {"/api/public/site/echo/", "/api/public/site/ECHO", "/api/public/Site/echo",
                "/api/public/site//echo", "/api/public/site/echo.json", "/api/public/site/echo;a=b",
                "/api/public/site/%65cho", "/api/public/site/echo%2F", "/api/public/site/x/../echo",
                "/API/public/site/echo",
                "/api/public/site", "/api/public/site/unknown"})
        @DisplayName("모양을 바꾼 주소로는 한도를 건너뛰어 처리기에 닿지 못한다")
        void echo_pathVariants_areRefused(String path) {
            // Given
            List<Cookie> cookies = issueCookies();
            String body = "{\"text\":\"a\"}";

            // When
            String status = sendRaw(path, cookies, "Content-Type: application/json\r\nContent-Length: " + body.length()
                    + "\r\n", body);

            // Then
            assertThat(List.of(status.charAt(0), echo.count())).containsExactly('4', 0);
        }

        @ParameterizedTest
        @ValueSource(strings = {"Transfer-Encoding: chunked\r\n",
                "Transfer-Encoding: chunked\r\nContent-Length: 5\r\n", ""})
        @DisplayName("길이를 밝히지 않은 본문(청크 전송)은 받지 않는다")
        void echo_withoutLength_isRefused(String headers) {
            // Given
            List<Cookie> cookies = issueCookies();
            String body = headers.isEmpty() ? "" : "2\r\n{}\r\n0\r\n\r\n";

            // When
            String status = sendRaw(SitePublicWrites.ECHO, cookies, "Content-Type: application/json\r\n" + headers,
                    body);

            // Then
            assertThat(status).isIn("411", "400");
            assertThat(echo.count()).isZero();
        }

        @Test
        @DisplayName("다른 처리기가 서버 안에서 넘긴 요청은 받지 않는다(횟수를 세지 않았다)")
        void echo_forwarded_isRefused() {
            // Given
            List<Cookie> cookies = issueCookies();

            // When
            String status = sendRaw(SitePublicWrites.RELAY, cookies,
                    "Content-Type: application/json\r\nContent-Length: 2\r\n", "{}");

            // Then
            assertThat(status).isEqualTo("403");
            assertThat(echo.count()).isZero();
        }

        /** 요청 줄과 머리글을 글자 그대로 보내고 상태 코드를 읽는다. */
        private String sendRaw(String path, List<Cookie> cookies, String headers, String body) {
            String request = "POST " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nCookie: "
                    + cookies.get(0)
                            .getName()
                    + "=" + cookies.get(0)
                            .getValue()
                    + "; " + cookies.get(1)
                            .getName()
                    + "=" + cookies.get(1)
                            .getValue()
                    + "\r\n" + SessionCsrfTokenRepository.HEADER_NAME + ": " + cookies.get(1)
                            .getValue()
                    + "\r\n" + headers + "\r\n" + body;
            try (Socket socket = new Socket(InetAddress.ofLiteral("127.0.0.1"), port)) {
                socket.setSoTimeout(30_000);
                OutputStream out = socket.getOutputStream();
                out.write(request.getBytes(StandardCharsets.UTF_8));
                out.flush();
                String response = new String(socket.getInputStream()
                        .readAllBytes(), StandardCharsets.UTF_8);
                return response.substring(9, 12);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }
    }

    @Nested
    @DisplayName("NOT_STORED 테스트")
    class NotStoredTest {

        private MockHttpServletResponse send(SitePublicWrites.How how) {
            return performWithToken(json(SitePublicWrites.NOT_STORED, "{\"how\":\"" + how + "\"}"));
        }

        @ParameterizedTest
        @EnumSource(value = SitePublicWrites.How.class, names = {"JDBC", "JPA_SAVE", "JPA_CHANGE", "NEW_TRANSACTION",
                "ASYNC"})
        @DisplayName("DB에 쓰면 어떤 길이든 저장되지 않고 500이며, 고치는 법은 로그에만 남는다")
        void notStored_write_isRefused(SitePublicWrites.How how, CapturedOutput output) throws Exception {
            // Given
            notes.save(new TestNote("그대로"));

            // When
            MockHttpServletResponse response = send(how);

            // Then
            assertThat(response.getStatus()).isEqualTo(500);
            assertThat(response.getContentAsString()).doesNotContain("NOT_STORED", "read-only", "test_note", "INSERT");
            assertThat(notes.findAll()).extracting(TestNote::getTitle)
                    .containsExactly("그대로");
            assertThat(output.getAll()).contains("NotStored#write은(는) 받은 값을 저장하지 않는다고 선언했는데");
        }

        @Test
        @DisplayName("읽기는 되고, 돌려준 연결로는 다음 처리가 다시 쓸 수 있다")
        void notStored_read_restoresConnection() {
            // Given
            for (SitePublicWrites.How how : SitePublicWrites.How.values()) {
                send(how);
            }

            // When
            MockHttpServletResponse response = send(SitePublicWrites.How.READ);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(readOnlySettings()).containsOnly("off");
        }

        /** 풀에 있는 연결 여럿을 함께 꺼내 설정을 읽는다. */
        private List<String> readOnlySettings() {
            List<String> settings = new ArrayList<>();
            collect(settings, 3);
            return settings;
        }

        private void collect(List<String> settings, int remaining) {
            if (remaining == 0) {
                return;
            }
            TransactionTemplate transaction = new TransactionTemplate(transactions);
            transaction.setPropagationBehavior(TransactionTemplate.PROPAGATION_REQUIRES_NEW);
            transaction.executeWithoutResult(status -> {
                settings.add(jdbc.sql("SHOW default_transaction_read_only")
                        .query(String.class)
                        .single());
                collect(settings, remaining - 1);
            });
        }

        @Test
        @DisplayName("회원만 보는 글의 테이블은 읽지 못한다")
        void notStored_membersOnlyTable_isNotFound() {
            // Given & When
            MockHttpServletResponse response = send(SitePublicWrites.How.MEMBERS_ONLY);

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }
}
