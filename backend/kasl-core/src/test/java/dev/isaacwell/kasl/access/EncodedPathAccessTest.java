package dev.isaacwell.kasl.access;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.security.ClientAddress;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.EncodedPathRejections;
import dev.isaacwell.kasl.security.internal.SecurityAuditAction;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 퍼센트 인코딩한 경로로 경로 기준의 검사(IP 접근 제어, API 경로 규칙, 보안 헤더)를 건너뛸 수 없는지.
 *
 * <p>
 * 서블릿 컨테이너의 경로 처리까지 그대로 거치도록 <b>실제 포트에 소켓으로</b> 요청 줄을 글자 그대로 보낸다(HTTP 클라이언트가 경로를 다듬지 않게). 요청은 모두 {@code 127.0.0.1}에서
 * 오므로, 그 주소를 막는 규칙을 넣어 "막힌 IP"를 만든다.
 */
@KaslIntegrationTest(classes = TestApplication.class, webEnvironment = WebEnvironment.RANDOM_PORT, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class EncodedPathAccessTest {

    private static final String LOCAL = "127.0.0.1";

    @LocalServerPort
    private int port;

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private KrIpRanges krIpRanges;

    @Autowired
    private Settings settings;

    @Autowired
    private MutableClock clock;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private RateLimiter rateLimiter;

    @BeforeEach
    void cleanUp() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
        // 인코딩한 경로 거부의 기록은 같은 IP를 시간당 한 건으로 센다: 앞선 테스트의 창을 비운다
        rateLimiter.reset(EncodedPathRejections.RECORD_POLICY,
                new ClientAddress(InetAddress.ofLiteral(LOCAL)).rateLimitKey());
    }

    @AfterEach
    void cleanUpAfter() {
        AccessTestSupport.cleanUp(ipAccess, krIpRanges, settings);
        clock.reset();
    }

    private void createRule(IpRuleKind kind, String range) {
        ipAccess.addRule(new IpRuleDraft(kind, range, IpRuleScope.ADMIN, null), "시험", null);
    }

    /** 요청 줄을 글자 그대로 보내고 응답을 읽는다. */
    private Reply send(String method, String path, @Nullable String cookie) {
        StringBuilder request = new StringBuilder().append(method)
                .append(' ')
                .append(path)
                .append(" HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\nContent-Length: 0\r\n");
        if (cookie != null) {
            request.append("Cookie: ")
                    .append(cookie)
                    .append("\r\n");
        }
        request.append("\r\n");
        try (Socket socket = new Socket(InetAddress.ofLiteral(LOCAL), port)) {
            socket.setSoTimeout(30_000);
            OutputStream out = socket.getOutputStream();
            out.write(request.toString()
                    .getBytes(StandardCharsets.UTF_8));
            out.flush();
            String text = new String(socket.getInputStream()
                    .readAllBytes(), StandardCharsets.UTF_8);
            int end = text.indexOf("\r\n\r\n");
            List<String> head = (end < 0 ? text : text.substring(0, end)).lines()
                    .toList();
            String statusLine = head.isEmpty() ? "" : head.get(0);
            int status = statusLine.length() >= 12 ? Integer.parseInt(statusLine.substring(9, 12)) : 0;
            return new Reply(status, head, end < 0 ? "" : text.substring(end + 4));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private Reply get(String path) {
        return send("GET", path, null);
    }

    private record Reply(int status, List<String> head, String body) {

        @Nullable
        String header(String name) {
            String prefix = name.toLowerCase(Locale.ROOT) + ":";
            for (String line : head) {
                if (line.toLowerCase(Locale.ROOT)
                        .startsWith(prefix)) {
                    return line.substring(prefix.length())
                            .strip();
                }
            }
            return null;
        }

        /** 방문자가 볼 수 있는 것 가운데 주소에 따라 달라질 수 있는 것. */
        List<@Nullable Object> visibleParts() {
            return java.util.Arrays.asList(status, body, header("Content-Type"), header("Content-Security-Policy"),
                    header("Cache-Control"), header("X-Robots-Tag"), header("Set-Cookie"));
        }
    }

    @Nested
    @DisplayName("막힌 IP의 관리자 영역 테스트")
    class BlockedAdminAreaTest {

        @ParameterizedTest
        @ValueSource(strings = {"/%61pi/admin/test/me", "/api/%61dmin/test/me", "/%61%70%69/%61%64%6d%69%6e/test/me",
                "/%61pi/%61dmin/%74est/me", "/api/admin/%74est/me", "/api/admin/test/me/", "/%61pi/admin"})
        @DisplayName("관리자 영역 차단에 걸린 IP는 퍼센트 인코딩한 경로로도 관리자 API에 닿지 못한다(404)")
        void adminApi_encodedPathFromBlockedAddress_notFound(String path) {
            // Given
            createRule(IpRuleKind.BLOCK, LOCAL);

            // When
            Reply reply = get(path);

            // Then
            assertThat(reply.status()).isEqualTo(404);
        }

        @Test
        @DisplayName("로그인한 관리자라도 막힌 IP에서는 인코딩한 경로로 관리자 API의 응답을 받지 못한다")
        void adminApi_encodedPathWithSessionFromBlockedAddress_notFound() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");
            String cookie = "KASL-SESSION=" + browser.sessionCookie();
            createRule(IpRuleKind.BLOCK, LOCAL);

            // When
            Reply reply = send("GET", "/%61pi/admin/test/me", cookie);

            // Then
            assertThat(reply.status() + " " + reply.body()
                    .contains("\"name\"")).isEqualTo("404 false");
        }

        @Test
        @DisplayName("같은 세션이 막히지 않은 IP에서 정상 경로로 부르면 응답을 받는다(위 테스트의 세션이 유효하다는 대조)")
        void adminApi_plainPathWithSession_ok() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");
            String cookie = "KASL-SESSION=" + browser.sessionCookie();

            // When
            Reply reply = send("GET", "/api/admin/test/me", cookie);

            // Then
            assertThat(reply.status()).isEqualTo(200);
        }

        @Test
        @DisplayName("전용 허용 목록 밖의 IP는 인코딩한 경로로도 관리자 API가 404다")
        void adminApi_encodedPathOutsideAllowOnly_notFound() {
            // Given
            createRule(IpRuleKind.ALLOW_ONLY, "198.51.100.0/24");

            // When
            Reply reply = get("/%61pi/admin/test/me");

            // Then
            assertThat(reply.status()).isEqualTo(404);
        }

        @Test
        @DisplayName("국내만 규칙에 걸린 IP는 인코딩한 경로로도 관리자 API가 404다")
        void adminApi_encodedPathNotDomestic_notFound() {
            // Given
            AccessTestSupport.createKrList(krIpRanges, AccessTestSupport.KR_LIST);

            // When
            Reply reply = get("/%61pi/admin/test/me");

            // Then
            assertThat(reply.status()).isEqualTo(404);
        }

        @Test
        @DisplayName("막힌 IP가 인코딩한 경로로 부른 관리자 API의 응답은 없는 API의 404와 같은 모양이다")
        void adminApi_encodedPathFromBlockedAddress_sameAsMissingApi() {
            // Given
            createRule(IpRuleKind.BLOCK, LOCAL);
            Reply missing = get("/api/no-such-area/x");

            // When
            Reply reply = get("/%61pi/admin/test/me");

            // Then
            assertThat(List.of(reply.status(), String.valueOf(reply.header("Content-Type")),
                    String.valueOf(reply.header("Cache-Control")), reply.body()
                            .contains("\"code\":\"not-found\"")))
                    .isEqualTo(List.of(missing.status(), String.valueOf(missing.header("Content-Type")),
                            String.valueOf(missing.header("Cache-Control")), true));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/%6dgr-test01", "/%6dgr-test01/accounts", "/mgr-test01/%61ccounts"})
        @DisplayName("막힌 IP가 인코딩한 경로로 부른 관리자 화면 주소는 없는 주소와 상태 코드·본문·헤더가 모두 같다")
        void adminPage_encodedPathFromBlockedAddress_sameAsMissingPage(String path) {
            // Given
            createRule(IpRuleKind.BLOCK, LOCAL);
            Reply missing = get("/no-such-page");

            // When
            Reply reply = get(path);

            // Then
            assertThat(reply.visibleParts()).isEqualTo(missing.visibleParts());
        }
    }

    private Page<AuditRecord> findEncodedPathRecords() {
        return auditLog.find(AuditLogQuery.builder()
                .action(SecurityAuditAction.ENCODED_PATH_REJECTED)
                .build(), Pageable.unpaged());
    }

    @Nested
    @DisplayName("인코딩한 경로 거부의 기록 테스트")
    class EncodedPathRecordTest {

        @Test
        @DisplayName("영문을 인코딩해 400으로 거부한 요청은 풀기 전의 경로와 메소드를 감사 로그에 남기고 쿼리 문자열은 남기지 않는다")
        void api_encodedPlainCharacter_recordsRawPathWithoutQuery() {
            // Given
            clock.set(Instant.parse("2031-03-01T00:00:00Z"));
            long before = findEncodedPathRecords().getTotalElements();

            // When
            Reply reply = send("POST", "/%61pi/public/test/%70ing?token=query-secret", null);

            // Then
            AuditRecord record = findEncodedPathRecords().getContent()
                    .get(0);
            assertThat(List.of(reply.status(), findEncodedPathRecords().getTotalElements() - before,
                    String.valueOf(record.detail()
                            .get("raw_path")),
                    String.valueOf(record.detail()
                            .get("method")),
                    record.detail()
                            .toString()
                            .contains("query-secret")))
                    .isEqualTo(List.of(400, 1L, "/%61pi/public/test/%70ing", "POST", false));
        }

        @Test
        @DisplayName("같은 IP의 거부는 한 시간에 한 건만 남기고, 한 시간이 지나면 다시 남긴다")
        void api_encodedPlainCharacterRepeated_recordsOncePerHour() {
            // Given
            clock.set(Instant.parse("2031-04-01T00:00:00Z"));
            long before = findEncodedPathRecords().getTotalElements();
            get("/%61pi/admin/test/me");
            get("/api/%61dmin/test/me");
            long withinHour = findEncodedPathRecords().getTotalElements() - before;

            // When
            clock.advance(Duration.ofMinutes(61));
            get("/api/admin/%74est/me");

            // Then
            assertThat(List.of(withinHour, findEncodedPathRecords().getTotalElements() - before))
                    .isEqualTo(List.of(1L, 2L));
        }

        @Test
        @DisplayName("인코딩하지 않은 경로나 한글처럼 인코딩해야 하는 경로는 기록하지 않는다")
        void api_plainOrKoreanPath_notRecorded() {
            // Given
            clock.set(Instant.parse("2031-05-01T00:00:00Z"));
            long before = findEncodedPathRecords().getTotalElements();

            // When
            get("/api/public/test/%ED%95%9C%EA%B8%80");
            get("/api/no-such-area/x");

            // Then
            assertThat(findEncodedPathRecords().getTotalElements()).isEqualTo(before);
        }
    }

    @Nested
    @DisplayName("API 영역의 인코딩한 경로 테스트")
    class EncodedApiPathTest {

        @ParameterizedTest
        @ValueSource(strings = {"/%61pi/admin/test/me", "/api/%61dmin/test/me", "/api/admin/%74est/me",
                "/%61pi/public/test/ping", "/api/public/test/%70ing", "/%61pi/member/me", "/%61pi/no-such-area/x",
                "/%61pi", "/api/public/test/a%2Db", "/api/public/test/a%7Eb"})
        @DisplayName("API 영역으로 풀리는 경로에 영문·숫자 같은 글자가 인코딩돼 있으면 400으로 거부한다")
        void api_encodedPlainCharacter_badRequest(String path) {
            // Given
            String method = "GET";

            // When
            Reply reply = send(method, path, null);

            // Then
            assertThat(reply.status()).isEqualTo(400);
        }

        @Test
        @DisplayName("거부 응답은 API의 오류 모양(problem+json)이고 색인 제외 헤더가 붙는다: 보안 헤더도 풀린 경로로 영역을 본다")
        void api_encodedPlainCharacter_problemWithApiHeaders() {
            // Given
            String path = "/%61pi/admin/test/me";

            // When
            Reply reply = get(path);

            // Then
            assertThat(List.of(String.valueOf(reply.header("Content-Type")),
                    String.valueOf(reply.header("X-Robots-Tag")), String.valueOf(reply.header("Cache-Control"))))
                    .isEqualTo(List.of("application/problem+json;charset=UTF-8", "noindex", "no-store"));
        }

        @Test
        @DisplayName("공개 API에 쓰기 메소드를 인코딩한 경로로 보내도 컨트롤러에 닿지 않는다(400)")
        void publicApi_postWithEncodedPath_badRequest() {
            // Given
            String path = "/%61pi/public/test/forms";

            // When
            Reply reply = send("POST", path, null);

            // Then
            assertThat(reply.status()).isEqualTo(400);
        }

        @Test
        @DisplayName("한글처럼 인코딩해야 하는 글자가 든 API 경로는 거부하지 않는다(없는 API라 404)")
        void api_encodedKoreanSegment_notRejected() {
            // Given
            String path = "/api/public/test/%ED%95%9C%EA%B8%80";

            // When
            Reply reply = get(path);

            // Then
            assertThat(reply.status()).isEqualTo(404);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/%2561pi/admin/test/me", "/api;x=y/admin/test/me", "/api/admin;x=y/test/me",
                "//api/admin/test/me", "/api//admin/test/me", "/./api/admin/test/me", "/api/./admin/test/me",
                "/x/../api/admin/test/me", "/%2e/api/admin/test/me", "/api/%2e%2e/api/admin/test/me",
                "/api%2fadmin/test/me", "/api%5cadmin/test/me"})
        @DisplayName("이중 인코딩, 경로 매개변수, 이중 빗금, 점 세그먼트, 인코딩한 빗금·마침표는 방화벽이 400으로 거부한다")
        void api_abnormalPath_badRequest(String path) {
            // Given
            String method = "GET";

            // When
            Reply reply = send(method, path, null);

            // Then
            assertThat(reply.status()).isEqualTo(400);
        }

        @ParameterizedTest
        @ValueSource(strings = {"/API/admin/test/me", "/%41pi/admin/test/me", "/Api/Admin/test/me"})
        @DisplayName("대소문자가 다른 경로는 API 영역이 아니다: 없는 화면 주소의 404이고 관리자 API에 닿지 않는다")
        void api_differentCase_notFound(String path) {
            // Given
            String method = "GET";

            // When
            Reply reply = send(method, path, null);

            // Then
            assertThat(reply.status()).isEqualTo(404);
        }

        @Test
        @DisplayName("끝에 빗금을 붙인 관리자 API 경로도 관리자 영역이다(로그인이 없으면 401)")
        void adminApi_trailingSlash_unauthenticated() {
            // Given
            String path = "/api/admin/test/me/";

            // When
            Reply reply = get(path);

            // Then
            assertThat(reply.status()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("관리자 화면 주소 테스트")
    class AdminPageTest {

        @Test
        @DisplayName("막히지 않은 IP가 인코딩한 경로로 부른 관리자 화면에도 관리자 영역의 헤더(no-store, noindex)가 붙는다")
        void adminPage_encodedPath_adminHeaders() {
            // Given
            String path = "/%6dgr-test01";

            // When
            Reply reply = get(path);

            // Then
            assertThat(List.of(reply.status(), String.valueOf(reply.header("Cache-Control")),
                    String.valueOf(reply.header("X-Robots-Tag")))).isEqualTo(List.of(200, "no-store", "noindex"));
        }
    }

    @Nested
    @DisplayName("U+0000이 든 주소 테스트")
    class NulTest {

        @ParameterizedTest
        @ValueSource(strings = {"/api/public/test/ping?q=%00", "/api/public/test/ping?a%00=1",
                "/api/public/test/notes?page=1&lang=%00"})
        @DisplayName("쿼리 문자열에 U+0000이 있는 API 요청은 실제 서버에서도 problem+json 400(bad-request)이다")
        void api_nulInQuery_badRequestProblem(String path) {
            // Given & When
            Reply reply = get(path);

            // Then
            assertThat(List.of(reply.status(), String.valueOf(reply.header("Content-Type")), reply.body()
                    .contains("\"code\":\"bad-request\""))).isEqualTo(
                            List.of(400, "application/problem+json;charset=UTF-8", true));
        }

        @ParameterizedTest
        @ValueSource(strings = {"/?q=%00", "/static/app.js?v=%00", "/api/public/test/ping%00", "/a%00b"})
        @DisplayName("화면·정적 파일 주소의 쿼리와 경로의 U+0000도 400이다")
        void page_nul_badRequest(String path) {
            // Given & When
            Reply reply = get(path);

            // Then
            assertThat(reply.status()).isEqualTo(400);
        }

        @Test
        @DisplayName("글자 그대로의 %00(%2500)은 받는다")
        void api_literalPercentZeroZero_ok() {
            // Given & When
            Reply reply = get("/api/public/test/ping?q=%2500");

            // Then
            assertThat(reply.status()).isEqualTo(200);
        }
    }
}
