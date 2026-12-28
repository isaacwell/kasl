package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

/**
 * 서버 명령 {@code issue-reset-link}를 실제 인자로 실행해 확인한다. 계정과 세션은 테스트 앱에서 만들고, 명령은 같은 DB에 별도의 서버 명령 모드로 띄워 실행한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
@ExtendWith(OutputCaptureExtension.class)
class IssueResetLinkOpsCommandTest {

    /** 서버 명령으로 띄우는 앱이 업로드 폴더와 내장 Tomcat 작업 폴더로 쓴다. 테스트가 끝나면 지워진다. */
    @TempDir
    static Path opsTempDir;

    private static final Pattern LINK = Pattern.compile("https://www\\.example\\.org/kasl-admin/setup#(\\S+)");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    private static int runCommand(String... commandArgs) {
        List<String> args = new ArrayList<>();
        args.add("--kasl.ops=issue-reset-link");
        args.addAll(KaslPostgres.shared()
                .database().commandLineArgs(opsTempDir));
        args.addAll(List.of(commandArgs));
        return KaslApplication.ops(TestApplication.class, args.toArray(String[]::new));
    }

    private static String findToken(CapturedOutput output) {
        Matcher matcher = LINK.matcher(output.getOut());
        if (!matcher.find()) {
            throw new IllegalStateException("출력에 링크가 없습니다");
        }
        return matcher.group(1);
    }

    @Nested
    @DisplayName("issue-reset-link 명령 테스트")
    class IssueResetLinkTest {

        @Test
        @DisplayName("사유 없이 실행하면 사용법 오류(2)로 끝난다")
        void run_withoutReason_returnsUsage() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            int exitCode = runCommand("--username=" + admin.username());

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("사유 없이 실행하면 기존 패스키를 건드리지 않는다")
        void run_withoutReason_keepsPasskeys() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            runCommand("--username=" + admin.username());

            // Then
            assertThat(AuthTestSupport.credentialIds(admin.id())).hasSize(1);
        }

        @Test
        @DisplayName("없는 아이디면 실패(1)로 끝난다")
        void run_unknownUsername_fails() {
            // Given
            admins.createSuperAdmin();

            // When
            int exitCode = runCommand("--username=nobody-here", "--reason=비상 복구");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
        }

        @Test
        @DisplayName("관리자 계정이 하나도 없으면 실패(1)로 끝나고 앱을 먼저 시작하라고 알린다")
        void run_noAccounts_tellsToStartAppFirst(CapturedOutput output) {
            // When
            int exitCode = runCommand("--username=site-owner-7", "--reason=사이트 개설",
                    "--kasl.admin.bootstrap-username=site-owner-7");

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
            assertThat(output.getOut()).contains("앱을 먼저 시작한 뒤");
        }

        @Test
        @DisplayName("관리자 주소의 설정 화면으로 가는 링크를 표준 출력에 한 번만 쓴다(로그에는 남기지 않는다)")
        void run_validAccount_printsLinkOnceToStdout(CapturedOutput output) {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            runCommand("--username=" + admin.username(), "--reason=비상 복구");

            // Then
            String token = findToken(output);
            assertThat(output.getAll()
                    .split(Pattern.quote(token), -1)).hasSize(2);
        }

        @Test
        @DisplayName("발급하는 즉시 그 계정의 기존 패스키가 지워지고 계정이 설정 대기 상태가 된다")
        void run_validAccount_removesPasskeysAndReturnsToPending() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            runCommand("--username=" + admin.username(), "--reason=비상 복구");

            // Then
            assertThat(List.of(AuthTestSupport.accountStatus(admin.id()), String.valueOf(
                    AuthTestSupport.credentialIds(admin.id())
                            .size())))
                    .containsExactly("PENDING", "0");
        }

        @Test
        @DisplayName("발급하는 즉시 그 계정의 세션이 끝난다")
        void run_loggedInAccount_endsItsSessions() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            runCommand("--username=" + browser.admin()
                    .username(), "--reason=계정 탈취 의심");

            // Then
            assertThat(browser.get("/api/admin/auth/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("DB에는 토큰 원문이 아니라 해시만 남는다")
        void run_validAccount_storesOnlyTokenHash(CapturedOutput output) throws Exception {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            runCommand("--username=" + admin.username(), "--reason=비상 복구");

            // Then
            byte[] stored = AuthTestSupport.db()
                    .sql("SELECT token_hash FROM kasl.admin_token WHERE admin_user_id = :id AND kind = 'RESET'")
                    .param("id", admin.id())
                    .query(byte[].class)
                    .single();
            assertThat(stored).isEqualTo(MessageDigest.getInstance("SHA-256")
                    .digest(findToken(output).getBytes(StandardCharsets.UTF_8)));
        }

        @Test
        @DisplayName("출력된 링크의 토큰으로 새 패스키를 등록할 수 있다(첫 관리자와 비상 복구의 흐름)")
        void run_validAccount_linkAllowsSetup(CapturedOutput output) {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            runCommand("--username=" + admin.username(), "--reason=비상 복구");
            String token = findToken(output);
            // 이 명령은 링크를 운영자에게 보이려고 표준 출력에 일부러 한 번 찍는다. 로그 전체 누출 검사에서 이 값만 뺀다.
            LogLeakMarkers.allowPrinted(token);

            // When
            int status = admins.newBrowser()
                    .setUp(token, new TestAuthenticator(), "새 키");

            // Then
            assertThat(status).isEqualTo(200);
        }

        @Test
        @DisplayName("발급은 감사 로그에 서버 명령 경로(SYSTEM)와 사유로 남고 토큰은 남지 않는다")
        void run_validAccount_recordsSystemAuditWithoutToken(CapturedOutput output) {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            runCommand("--username=" + admin.username(), "--reason=비상 복구");

            // Then
            String row = AuthTestSupport.db()
                    .sql("""
                            SELECT channel || ' ' || detail::text
                              FROM kasl_audit.audit_log
                             WHERE action = 'auth.account.link-issue'
                            """)
                    .query(String.class)
                    .single();
            assertThat(row).startsWith("SYSTEM ")
                    .contains("비상 복구")
                    .doesNotContain(findToken(output));
        }
    }
}
