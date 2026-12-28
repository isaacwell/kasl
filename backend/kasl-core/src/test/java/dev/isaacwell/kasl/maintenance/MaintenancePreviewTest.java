package dev.isaacwell.kasl.maintenance;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.IpRuleDraft;
import dev.isaacwell.kasl.access.internal.IpRuleKind;
import dev.isaacwell.kasl.access.internal.IpRuleScope;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.maintenance.internal.PreviewLinks;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.http.Cookie;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.util.FileSystemUtils;

/**
 * 점검 중 확인 링크: 서버 명령으로 발급 → 링크의 토큰을 쿠키로 바꿈 → 점검 중에도 평소 주소로 쓰기. 기한, 점검 끄기·회차 바뀜, 거두기, IP 접근 제어 유지, 감사 기록을 본다. 점검 표시 파일은
 * 테스트의 임시 폴더에 두고 테스트가 직접 만들고 지운다(서버의 {@code maint on}·{@code off}가 하는 일이다).
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MaintenancePreviewTest {

    /** 앱을 직접 띄우는 서버 명령의 업로드 폴더와 내장 Tomcat 작업 폴더(KaslTestDatabase.commandLineArgs, 임시 폴더 검사). */
    @TempDir
    static Path opsTempDir;

    private static final Path MARKER = createMarkerPath();

    private static final Pattern LINK = Pattern.compile("https://www\\.example\\.org/maintenance-preview#(\\S+)");

    private static final String API = "/api/public/maintenance-preview";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private PreviewLinks previewLinks;

    private static Path createMarkerPath() {
        try {
            return Files.createTempDirectory("kasl-maint-test")
                    .resolve("on");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void maintenanceMarker(DynamicPropertyRegistry registry) {
        registry.add("kasl.maintenance.marker", MARKER::toString);
    }

    /** 클래스가 만든 임시 폴더를 지운다(클래스 단위 설정 값이라 @TempDir로 둘 수 없다). */
    @AfterAll
    static void deleteTempDir() throws IOException {
        FileSystemUtils.deleteRecursively(MARKER.getParent());
    }

    @BeforeEach
    void cleanUp() throws IOException {
        Files.deleteIfExists(MARKER);
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        ipAccess.refresh();
    }

    private static void maintenanceOn(String round) {
        try {
            Files.writeString(MARKER, round + "\n", StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void maintenanceOff() {
        try {
            Files.deleteIfExists(MARKER);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private record Issued(int exitCode, String output) {
    }

    /** 서버 명령 모드로 {@code issue-preview-link}를 실행한다. 표준 출력을 잡아 돌려준다. */
    private static Issued runIssue(String... commandArgs) {
        List<String> args = new ArrayList<>();
        args.add("--kasl.ops=issue-preview-link");
        args.addAll(KaslPostgres.shared()
                .database().commandLineArgs(opsTempDir));
        args.add("--kasl.maintenance.marker=" + MARKER);
        args.addAll(List.of(commandArgs));
        PrintStream original = System.out;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        int exitCode;
        try (PrintStream out = new PrintStream(captured, true, StandardCharsets.UTF_8)) {
            System.setOut(out);
            exitCode = KaslApplication.ops(TestApplication.class, args.toArray(String[]::new));
        } finally {
            System.setOut(original);
        }
        return new Issued(exitCode, captured.toString(StandardCharsets.UTF_8));
    }

    private static String createTokenByCommand(String... commandArgs) {
        Issued issued = runIssue(commandArgs);
        Matcher matcher = LINK.matcher(issued.output());
        if (issued.exitCode() != OpsExitCode.OK || !matcher.find()) {
            throw new IllegalStateException("링크를 발급하지 못했습니다: " + issued.exitCode());
        }
        String token = matcher.group(1);
        LogLeakMarkers.register(token);
        return token;
    }

    /** 앱 안의 서비스로 발급한다(서버 명령과 같은 메소드). 테스트의 시계를 쓴다. */
    private String createToken(Duration validFor) {
        String url = previewLinks.issue("업데이트 확인", null, validFor)
                .url();
        String token = url.substring(url.indexOf('#') + 1);
        LogLeakMarkers.register(token);
        return token;
    }

    private String createToken() {
        return createToken(PreviewLinks.DEFAULT_VALIDITY);
    }

    private static String tokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    /** 확인 링크로 쿠키를 받은 브라우저. */
    private AdminBrowser createPreviewBrowser(String token) {
        AdminBrowser browser = admins.newBrowser();
        MockHttpServletResponse response = browser.performWithoutCsrf(
                MockMvcRequestBuilders.post(API)
                        .contentType("application/json")
                        .content(tokenBody(token)));
        if (response.getStatus() != 204) {
            throw new IllegalStateException("쿠키를 받지 못했습니다: " + response.getStatus());
        }
        return browser;
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static List<@Nullable String> auditActions() {
        return db().sql("SELECT action FROM kasl_audit.audit_log WHERE action LIKE 'maintenance.%' ORDER BY id")
                .query(String.class)
                .list();
    }

    @Nested
    @DisplayName("issue-preview-link 테스트")
    class IssueTest {

        @Test
        @DisplayName("점검 중이 아니면 발급하지 않고 실패(1)로 끝난다")
        void issue_notInMaintenance_fails() {
            // When
            Issued issued = runIssue("--reason=업데이트 확인");

            // Then
            assertThat(issued.exitCode()).isEqualTo(OpsExitCode.FAILED);
        }

        @Test
        @DisplayName("사유가 없으면 사용법 오류(2)로 끝난다")
        void issue_withoutReason_returnsUsage() {
            // Given
            maintenanceOn("2026-11-29T01:00:00Z a1");

            // When
            Issued issued = runIssue();

            // Then
            assertThat(issued.exitCode()).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("기한이 24시간을 넘으면 사용법 오류(2)로 끝난다")
        void issue_validForOverMax_returnsUsage() {
            // Given
            maintenanceOn("2026-11-29T01:00:00Z a1");

            // When
            Issued issued = runIssue("--reason=업데이트 확인", "--valid-for=25h");

            // Then
            assertThat(issued.exitCode()).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("점검 중이면 토큰이 # 뒤에 든 링크를 표준 출력에 쓰고 감사 로그에 발급을 남긴다(토큰은 남기지 않는다)")
        void issue_inMaintenance_printsLinkAndAudits() {
            // Given
            maintenanceOn("2026-11-29T01:00:00Z a1");

            // When
            String token = createTokenByCommand("--reason=업데이트 확인", "--label=고객 담당 확인");

            // Then
            assertThat(List.of(auditActions().contains("maintenance.preview.issue"), db().sql(
                    "SELECT count(*) FROM kasl_audit.audit_log WHERE detail::text LIKE '%' || :token || '%'")
                    .param("token", token)
                    .query(Integer.class)
                    .single())).containsExactly(true, 0);
        }
    }

    @Nested
    @DisplayName("exchange 테스트")
    class ExchangeTest {

        @Test
        @DisplayName("쓸 수 있는 링크면 204와 HttpOnly·SameSite=Lax 확인 쿠키를 준다")
        void exchange_validToken_setsCookie() {
            // Given
            maintenanceOn("round-1");
            String token = createToken();
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(
                    MockMvcRequestBuilders.post(API)
                            .contentType("application/json")
                            .content(tokenBody(token)));

            // Then
            assertThat(response.getHeader("Set-Cookie")).startsWith("KASL-PREVIEW=")
                    .contains("HttpOnly", "SameSite=Lax", "Path=/");
        }

        @Test
        @DisplayName("없는 토큰은 404다")
        void exchange_unknownToken_returnsNotFound() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(
                    MockMvcRequestBuilders.post(API)
                            .contentType("application/json")
                            .content(tokenBody("not-a-real-token")));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("다른 사이트의 출처(Origin)에서 보낸 요청은 쓸 수 있는 토큰이어도 404다")
        void exchange_crossOrigin_returnsNotFound() {
            // Given
            maintenanceOn("round-1");
            String token = createToken();
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(
                    MockMvcRequestBuilders.post(API)
                            .header("Origin", "https://attacker.example.net")
                            .contentType("application/json")
                            .content(tokenBody(token)));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("기한이 지난 링크는 404다")
        void exchange_expiredLink_returnsNotFound() {
            // Given
            maintenanceOn("round-1");
            String token = createToken(Duration.ofMinutes(30));
            clock.advance(Duration.ofMinutes(31));
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(
                    MockMvcRequestBuilders.post(API)
                            .contentType("application/json")
                            .content(tokenBody(token)));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("같은 링크를 두 브라우저에서 써도 감사 로그의 사용은 처음 한 번만 남는다")
        void exchange_twice_auditsFirstUseOnly() {
            // Given
            maintenanceOn("round-1");
            String token = createToken();

            // When
            createPreviewBrowser(token);
            createPreviewBrowser(token);

            // Then
            assertThat(auditActions()).containsExactly("maintenance.preview.issue", "maintenance.preview.use");
        }
    }

    @Nested
    @DisplayName("점검 중 요청 테스트")
    class DuringMaintenanceTest {

        @Test
        @DisplayName("쿠키가 없는 방문자는 점검 안내(503, X-Kasl-State: maintenance)를 받는다")
        void request_withoutCookie_returnsMaintenance() {
            // Given
            maintenanceOn("round-1");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get("/api/public/csrf-token");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader(
                    "X-Kasl-State")))).containsExactly("503", "maintenance");
        }

        @Test
        @DisplayName("확인 링크의 화면은 쿠키 없이도 열리고 자기 스크립트 해시만 허락하는 CSP를 받는다")
        void request_previewPage_opensWithOwnCsp() {
            // Given
            maintenanceOn("round-1");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get("/maintenance-preview");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()),
                    String.valueOf(String.valueOf(response.getHeader("Content-Security-Policy"))
                            .startsWith("default-src 'none'; script-src 'sha256-"))))
                    .containsExactly("200", "true");
        }

        @Test
        @DisplayName("컨테이너 안의 상태 확인은 점검 중에도 통과한다")
        void request_health_passes() {
            // Given
            maintenanceOn("round-1");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .get("/health");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("확인 쿠키가 있으면 평소대로 답하고 응답을 private, no-store로 묶는다")
        void request_withCookie_passesWithPrivateNoStore() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());

            // When
            MockHttpServletResponse response = browser.get("/api/public/csrf-token");

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getHeader(
                    "Cache-Control")))).containsExactly("204", "private, no-store");
        }

        @Test
        @DisplayName("확인 쿠키로 점검 중에 관리자 로그인과 관리자 API까지 쓸 수 있다")
        void request_withCookie_adminLoginWorks() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());
            browser.login(admin);

            // When
            MockHttpServletResponse response = browser.get("/api/admin/auth/me");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("값을 고친 쿠키는 점검 안내를 받는다")
        void request_tamperedCookie_returnsMaintenance() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = admins.newBrowser();
            createToken();

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(
                    MockMvcRequestBuilders.get("/api/public/csrf-token")
                            .cookie(new Cookie("KASL-PREVIEW", "1.4102444800.forged")));

            // Then
            assertThat(response.getStatus()).isEqualTo(503);
        }

        @Test
        @DisplayName("링크의 기한이 지나면 받은 쿠키도 점검 안내를 받는다")
        void request_cookieAfterExpiry_returnsMaintenance() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken(Duration.ofHours(1)));
            clock.advance(Duration.ofMinutes(61));

            // When
            MockHttpServletResponse response = browser.get("/api/public/csrf-token");

            // Then
            assertThat(response.getStatus()).isEqualTo(503);
        }

        @Test
        @DisplayName("확인 쿠키가 있어도 IP 접근 제어는 그대로 적용된다(사이트 전체 차단은 403)")
        void request_withCookieFromBlockedIp_forbidden() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());
            ipAccess.addRule(new IpRuleDraft(IpRuleKind.BLOCK, "127.0.0.1", IpRuleScope.SITE, null), "시험", null);

            // When
            MockHttpServletResponse response = browser.get("/api/public/csrf-token");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("무효화 테스트")
    class InvalidateTest {

        @Test
        @DisplayName("점검을 끄면 다음 점검에서 앞 회차의 쿠키는 점검 안내를 받는다")
        void request_cookieFromPreviousRound_returnsMaintenance() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());
            maintenanceOff();
            browser.get("/api/public/csrf-token");
            maintenanceOn("round-2");

            // When
            MockHttpServletResponse response = browser.get("/api/public/csrf-token");

            // Then
            assertThat(response.getStatus()).isEqualTo(503);
        }

        @Test
        @DisplayName("점검을 끈 것을 앱이 보면 그 회차의 무효화를 감사 로그에 남긴다")
        void request_afterMaintenanceOff_auditsInvalidation() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());
            maintenanceOff();

            // When
            browser.get("/api/public/csrf-token");

            // Then
            assertThat(auditActions()).endsWith("maintenance.preview.invalidate");
        }

        @Test
        @DisplayName("점검이 끝난 뒤에는 쿠키와 관계없이 평소대로 답한다")
        void request_afterMaintenanceOff_passes() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());
            maintenanceOff();

            // When
            MockHttpServletResponse response = browser.get("/api/public/csrf-token");

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("지금 회차를 거두면(revoke-preview-links) 같은 점검 중에도 받은 쿠키가 점검 안내를 받는다")
        void revoke_currentRound_invalidatesCookies() {
            // Given
            maintenanceOn("round-1");
            AdminBrowser browser = createPreviewBrowser(createToken());
            previewLinks.revokeCurrentRound("잘못 보냄");
            clock.advance(Duration.ofSeconds(31));

            // When
            MockHttpServletResponse response = browser.get("/api/public/csrf-token");

            // Then
            assertThat(response.getStatus()).isEqualTo(503);
        }
    }
}
