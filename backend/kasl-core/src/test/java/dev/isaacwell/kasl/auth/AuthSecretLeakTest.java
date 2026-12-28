package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 링크의 토큰과 패스키 요청의 challenge가 로그, 감사 로그, 다른 응답으로 새지 않는지 확인한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
@ExtendWith(OutputCaptureExtension.class)
class AuthSecretLeakTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    private static String findAllAuditDetails() {
        return String.join("\n", AuthTestSupport.db()
                .sql("SELECT COALESCE(detail::text, '') FROM kasl_audit.audit_log ORDER BY id")
                .query((result, rowNumber) -> result.getString(1))
                .list());
    }

    @Nested
    @DisplayName("토큰 누출 테스트")
    class TokenLeakTest {

        @Test
        @DisplayName("초대부터 설정 완료까지(거부된 시도 포함) 토큰 원문이 로그에 찍히지 않는다")
        void setup_fullFlow_doesNotLogToken(CapturedOutput output) {
            // Given
            AdminLink link = admins.invite(roles.superAdminRole()
                    .id());

            // When
            admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator().userVerified(false), "거부될 키");
            admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator(), "키");

            // Then
            assertThat(output.getAll()).doesNotContain(link.token());
        }

        @Test
        @DisplayName("초대부터 설정 완료까지 토큰 원문이 감사 로그에 남지 않는다")
        void setup_fullFlow_doesNotAuditToken() {
            // Given
            AdminLink link = admins.invite(roles.superAdminRole()
                    .id());

            // When
            admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator(), "키");

            // Then
            assertThat(findAllAuditDetails()).contains("INVITE")
                    .doesNotContain(link.token());
        }

        @Test
        @DisplayName("없는 토큰으로 설정을 시도한 응답은 보낸 토큰을 되돌려 주지 않는다")
        void setupOptions_unknownToken_doesNotEchoToken() throws Exception {
            // Given
            String token = "leak-marker-token-0123456789";

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/admin/setup/options", "{\"token\":\"" + token + "\"}");

            // Then
            assertThat(response.getContentAsString()).doesNotContain(token);
        }
    }

    @Nested
    @DisplayName("challenge 누출 테스트")
    class ChallengeLeakTest {

        @Test
        @DisplayName("로그인이 성공하든 실패하든 challenge가 로그와 감사 로그에 남지 않는다")
        void login_successAndFailure_doesNotLogOrAuditChallenge(CapturedOutput output) {
            // Given
            TestAuthenticator authenticator = admins.createSuperAdmin()
                    .authenticator();
            AdminBrowser failing = admins.newBrowser();
            AdminBrowser succeeding = admins.newBrowser();
            MockHttpServletResponse failingOptions = failing.post("/api/admin/auth/login/options");
            MockHttpServletResponse succeedingOptions = succeeding.post("/api/admin/auth/login/options");
            String firstChallenge = failing.json(failingOptions)
                    .get("publicKey")
                    .get("challenge")
                    .asString();
            String secondChallenge = succeeding.json(succeedingOptions)
                    .get("publicKey")
                    .get("challenge")
                    .asString();

            // When
            authenticator.userVerified(false);
            failing.postJson("/api/admin/auth/login/verify",
                    "{\"credential\":" + authenticator.get(failing.publicKey(failingOptions)) + "}");
            authenticator.userVerified(true);
            succeeding.postJson("/api/admin/auth/login/verify",
                    "{\"credential\":" + authenticator.get(succeeding.publicKey(succeedingOptions)) + "}");

            // Then
            assertThat(output.getAll() + findAllAuditDetails()).doesNotContain(firstChallenge, secondChallenge);
        }
    }
}
