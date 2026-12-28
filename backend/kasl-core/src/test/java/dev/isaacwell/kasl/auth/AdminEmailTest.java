package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 이메일 확인과 변경, 첫 관리자의 이메일 등록, 내 로그인 기록.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminEmailTest {

    private static final String VERIFY = "/api/admin/auth/email/verify";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
        mails.clear();
    }

    private static String createTokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    private static JsonNode me(AdminBrowser browser) {
        return browser.json(browser.get("/api/admin/auth/me"));
    }

    @Nested
    @DisplayName("changeEmail 테스트")
    class ChangeEmailTest {

        @Test
        @DisplayName("이메일 변경을 요청해도 확인 링크를 누르기 전에는 주소가 바뀌지 않는다")
        void changeEmail_beforeVerification_keepsCurrentAddress() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/me/email",
                    "{\"email\":\"new-address@example.net\"}");

            // Then
            JsonNode me = me(browser);
            assertThat(List.of(String.valueOf(response.getStatus()), me.get("email")
                    .asString(),
                    me.get("pendingEmail")
                            .asString()))
                    .containsExactly("202", AuthTestSupport.emailOf(browser.admin()), "new-address@example.net");
        }

        @Test
        @DisplayName("새 주소로 간 확인 링크를 누르면 주소가 바뀌고 확인된 것으로 남는다")
        void changeEmail_verified_changesAddress() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            browser.postJson("/api/admin/me/email", "{\"email\":\"new-address@example.net\"}");
            String token = mails.tokenOf(mails.lastTo("new-address@example.net"));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(token));

            // Then
            JsonNode me = me(browser);
            assertThat(List.of(String.valueOf(response.getStatus()), me.get("email")
                    .asString(),
                    me.get("emailVerified")
                            .asString()))
                    .containsExactly("204", "new-address@example.net", "true");
        }

        @Test
        @DisplayName("주소가 바뀌면 옛 주소와 새 주소에 알린다")
        void changeEmail_verified_notifiesOldAndNewAddress() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            browser.postJson("/api/admin/me/email", "{\"email\":\"new-address@example.net\"}");
            String token = mails.tokenOf(mails.lastTo("new-address@example.net"));

            // When
            admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(token));

            // Then
            assertThat(List.of(AuthTestSupport.outboxRecipients("admin.email-changed-old"),
                    AuthTestSupport.outboxRecipients("admin.email-changed-new")))
                    .containsExactly(List.of(AuthTestSupport.emailOf(browser.admin())),
                            List.of("new-address@example.net"));
        }

        @Test
        @DisplayName("이메일 확인 링크는 한 번만 쓸 수 있다")
        void verifyEmail_usedLink_returnsNotFound() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            browser.postJson("/api/admin/me/email", "{\"email\":\"new-address@example.net\"}");
            String token = mails.tokenOf(mails.lastTo("new-address@example.net"));
            admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(token));

            // When
            MockHttpServletResponse again = admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(token));

            // Then
            assertThat(again.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("이메일 확인 링크는 24시간이 지나면 쓸 수 없다")
        void verifyEmail_expiredLink_returnsNotFound() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            browser.postJson("/api/admin/me/email", "{\"email\":\"new-address@example.net\"}");
            String token = mails.tokenOf(mails.lastTo("new-address@example.net"));
            clock.advance(Duration.ofHours(24)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(token));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("확인 메일을 보내지 못하면 그 토큰을 버린다")
        void changeEmail_mailFails_revokesToken() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            mails.failing(true);

            // When
            browser.postJson("/api/admin/me/email", "{\"email\":\"new-address@example.net\"}");

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.admin_token WHERE kind = 'EMAIL_VERIFY' AND revoked_at IS NULL")
                    .query(Integer.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("형식이 맞지 않는 주소는 400이다")
        void changeEmail_malformedAddress_isBadRequest() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/me/email", "{\"email\":\"not-an-email\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("확인 이메일 다시 보내기 테스트")
    class ResendTest {

        private static final String BODY = "{\"email\":\"new-address@example.net\"}";

        private static int request(AdminBrowser browser) {
            return browser.postJson("/api/admin/me/email", BODY)
                    .getStatus();
        }

        @Test
        @DisplayName("확인을 기다리는 주소로 다시 요청하면 새 링크를 보내고 앞서 보낸 링크는 쓸 수 없다")
        void changeEmail_sameAddressAgain_replacesLink() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            request(browser);
            String first = mails.tokenOf(mails.lastTo("new-address@example.net"));

            // When
            int status = request(browser);

            // Then
            String second = mails.tokenOf(mails.lastTo("new-address@example.net"));
            assertThat(List.of(status, admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(first))
                    .getStatus(),
                    admins.newBrowser()
                            .postJson(VERIFY, createTokenBody(second))
                            .getStatus()))
                    .containsExactly(202, 404, 204);
        }

        @Test
        @DisplayName("한 계정은 확인 이메일을 1시간에 5번까지 보낸다: 여섯 번째는 429이고 메일이 나가지 않는다")
        void changeEmail_sixthInHour_isRateLimited() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            List<Integer> statuses = new ArrayList<>();
            for (int i = 0; i < 5; i++) {
                statuses.add(request(browser));
            }
            String last = mails.tokenOf(mails.lastTo("new-address@example.net"));

            // When
            statuses.add(request(browser));

            // Then
            assertThat(statuses).containsExactly(202, 202, 202, 202, 202, 429);
            assertThat(mails.tokenOf(mails.lastTo("new-address@example.net"))).isEqualTo(last);
        }

        @Test
        @DisplayName("한도를 넘은 계정도 이미 받은 링크로 확인할 수 있고, 다른 계정은 영향을 받지 않는다")
        void changeEmail_limited_keepsLastLinkAndOtherAccounts() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            for (int i = 0; i < 6; i++) {
                request(browser);
            }
            String last = mails.tokenOf(mails.lastTo("new-address@example.net"));
            AdminBrowser other = admins.loginWith()
                    .reauthenticate();

            // When
            int verified = admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(last))
                    .getStatus();
            int otherStatus = other.postJson("/api/admin/me/email", "{\"email\":\"other@example.net\"}")
                    .getStatus();

            // Then
            assertThat(List.of(verified, otherStatus)).containsExactly(204, 202);
        }

        @Test
        @DisplayName("형식이 틀린 주소는 보낸 횟수로 세지 않는다")
        void changeEmail_malformedAddress_isNotCounted() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            for (int i = 0; i < 5; i++) {
                browser.postJson("/api/admin/me/email", "{\"email\":\"not-an-email\"}");
            }

            // When
            int status = request(browser);

            // Then
            assertThat(status).isEqualTo(202);
        }
    }

    @Nested
    @DisplayName("첫 관리자 이메일 테스트")
    class FirstAdminEmailTest {

        /** 첫 관리자처럼 이메일 없이 만든 계정의 재설정 링크 토큰. */
        private String createTokenForAccountWithoutEmail() {
            AdminLink invited = accounts.invite(new AdminAccountDraft("site-owner", "사이트 주인", null,
                    roles.superAdminRole()
                            .id(),
                    null), "첫 관리자");
            return invited.token();
        }

        private static String createRegisterBody(String token, String credential) {
            return "{\"token\":\"" + token + "\",\"name\":\"내 키\",\"email\":\"owner@example.org\",\"credential\":"
                    + credential + "}";
        }

        @Test
        @DisplayName("이메일이 없는 계정의 설정 화면에는 이메일을 받아야 한다고 알려 준다")
        void setupOptions_accountWithoutEmail_requiresEmail() {
            // Given
            String token = createTokenForAccountWithoutEmail();
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode options = browser.json(browser.postJson("/api/admin/setup/options", createTokenBody(token)));

            // Then
            assertThat(List.of(options.get("emailRequired")
                    .asString(),
                    options.get("kind")
                            .asString()))
                    .containsExactly("true", "INVITE");
        }

        @Test
        @DisplayName("설정할 때 입력한 이메일은 확인 메일의 링크를 누르기 전에는 확인되지 않은 상태다")
        void setupRegister_withEmail_staysUnverifiedUntilLinkOpened() {
            // Given
            String token = createTokenForAccountWithoutEmail();
            AdminBrowser browser = admins.newBrowser();
            TestAuthenticator authenticator = new TestAuthenticator();
            MockHttpServletResponse options = browser.postJson("/api/admin/setup/options", createTokenBody(token));

            // When
            browser.postJson("/api/admin/setup/register",
                    createRegisterBody(token, authenticator.create(browser.publicKey(options))));

            // Then
            browser.login(authenticator);
            JsonNode me = me(browser);
            assertThat(List.of(me.get("emailVerified")
                    .asString(),
                    me.get("pendingEmail")
                            .asString()))
                    .containsExactly("false", "owner@example.org");
        }

        @Test
        @DisplayName("확인 메일의 링크를 누르면 그 이메일이 등록되고 확인된다")
        void setupRegister_emailLinkOpened_verifiesEmail() {
            // Given
            String token = createTokenForAccountWithoutEmail();
            AdminBrowser browser = admins.newBrowser();
            TestAuthenticator authenticator = new TestAuthenticator();
            MockHttpServletResponse options = browser.postJson("/api/admin/setup/options", createTokenBody(token));
            browser.postJson("/api/admin/setup/register",
                    createRegisterBody(token, authenticator.create(browser.publicKey(options))));

            // When
            admins.newBrowser()
                    .postJson(VERIFY, createTokenBody(mails.tokenOf(mails.lastTo("owner@example.org"))));

            // Then
            browser.login(authenticator);
            JsonNode me = me(browser);
            assertThat(List.of(me.get("emailVerified")
                    .asString(),
                    me.get("email")
                            .asString()))
                    .containsExactly("true", "owner@example.org");
        }
    }

    @Nested
    @DisplayName("loginHistory 테스트")
    class LoginHistoryTest {

        @Test
        @DisplayName("내 로그인 성공과 실패를 최신 순으로 돌려준다")
        void loginHistory_returnsOwnSuccessesAndFailures() {
            // Given
            AdminBrowser browser = admins.loginWith();
            browser.admin()
                    .authenticator()
                    .userVerified(false);
            admins.newBrowser()
                    .login(browser.admin()
                            .authenticator());
            browser.admin()
                    .authenticator()
                    .userVerified(true);
            browser.reauthenticate();

            // When
            JsonNode page = browser.json(browser.get("/api/admin/me/login-history"));

            // Then
            assertThat(List.of(page.get("items")
                    .get(0)
                    .get("success")
                    .asString(),
                    page.get("items")
                            .get(1)
                            .get("success")
                            .asString(),
                    page.get("totalItems")
                            .asString()))
                    .containsExactly("false", "true", "2");
        }

        @Test
        @DisplayName("실패한 로그인의 사유는 고정된 값 이름으로 나오고 성공한 로그인에는 사유가 없다")
        void loginHistory_failure_hasReasonValue() {
            // Given
            AdminBrowser browser = admins.loginWith();
            browser.admin()
                    .authenticator()
                    .userVerified(false);
            admins.newBrowser()
                    .login(browser.admin()
                            .authenticator());
            browser.admin()
                    .authenticator()
                    .userVerified(true);
            browser.reauthenticate();

            // When
            JsonNode items = browser.json(browser.get("/api/admin/me/login-history"))
                    .get("items");

            // Then
            assertThat(List.of(items.get(0)
                    .get("reason")
                    .asString(),
                    String.valueOf(items.get(1)
                            .get("reason")
                            .isNull())))
                    .containsExactly("USER_VERIFICATION", "true");
        }

        @Test
        @DisplayName("다른 계정의 로그인 기록은 들어 있지 않다")
        void loginHistory_excludesOtherAccounts() {
            // Given
            admins.loginWith();
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();

            // When
            JsonNode page = browser.json(browser.get("/api/admin/me/login-history"));

            // Then
            assertThat(page.get("totalItems")
                    .asInt()).isEqualTo(1);
        }
    }
}
