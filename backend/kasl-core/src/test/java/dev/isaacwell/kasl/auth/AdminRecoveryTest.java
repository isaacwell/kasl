package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AdminSessions;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 복구 코드로 하는 복구: 요청 → 확인 메일 → 제한 세션 → 패스키 등록, 그리고 등록과 함께 기존 패스키·세션·복구 코드가 무효가 되는 것.
 */
@KaslIntegrationTest(classes = TestApplication.class)
@ExtendWith(OutputCaptureExtension.class)
class AdminRecoveryTest {

    private static final String REQUEST = "/api/admin/auth/recovery/request";

    private static final String CONFIRM = "/api/admin/auth/recovery/confirm";

    private static final String OPTIONS = "/api/admin/auth/recovery/options";

    private static final String REGISTER = "/api/admin/auth/recovery/register";

    private static final String EXTEND = "/api/admin/auth/recovery/extend";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailHealth mailHealth;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
        mails.clear();
    }

    /** 복구 코드를 발급받은 최고관리자. */
    private Recoverable createRecoverable() {
        TestAdmin admin = admins.createSuperAdmin();
        List<String> codes = AuthTestSupport.regenerateRecoveryCodes(admins.login(admin));
        mails.clear();
        return new Recoverable(admin, codes);
    }

    private static String createRequestBody(String username, String code) {
        return "{\"username\":\"" + username + "\",\"code\":\"" + code + "\"}";
    }

    private static String createTokenBody(String token) {
        return "{\"token\":\"" + token + "\"}";
    }

    /** 복구를 요청하고 메일의 링크를 열어 제한 세션을 시작한 브라우저. */
    private AdminBrowser createConfirmedBrowser(Recoverable recoverable) {
        AdminBrowser browser = admins.newBrowser();
        browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                .username(),
                recoverable.codes()
                        .getFirst()));
        String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));
        browser.postJson(CONFIRM, createTokenBody(token));
        return browser;
    }

    private static MockHttpServletResponse registerPasskey(AdminBrowser browser, TestAuthenticator authenticator) {
        MockHttpServletResponse options = browser.post(OPTIONS);
        return browser.postJson(REGISTER, "{\"name\":\"복구한 키\",\"credential\":"
                + authenticator.create(browser.publicKey(options)) + "}");
    }

    /** 복구로 등록한 새 패스키로 로그인하고 재인증까지 마친 브라우저. */
    private AdminBrowser createRecoveredBrowser(Recoverable recoverable) {
        TestAuthenticator authenticator = new TestAuthenticator();
        registerPasskey(createConfirmedBrowser(recoverable), authenticator);
        TestAdmin recovered = new TestAdmin(recoverable.admin()
                .id(),
                recoverable.admin()
                        .username(),
                recoverable.admin()
                        .roleId(),
                authenticator);
        return admins.login(recovered)
                .reauthenticate();
    }

    /** 그 계정을 복구하는 제한 세션의 수(표시 속성으로 센다). */
    private static int restrictedSessionCount(long adminUserId) {
        return AuthTestSupport.db()
                .sql("SELECT count(*) FROM kasl.spring_session_attributes WHERE attribute_name = :name")
                .param("name", AdminSessions.recoveryAttribute(adminUserId))
                .query(Integer.class)
                .single();
    }

    private record Recoverable(TestAdmin admin, List<String> codes) {
    }

    @Nested
    @DisplayName("request 테스트")
    class RequestTest {

        @Test
        @DisplayName("복구 코드가 맞으면 204로 답하고 등록된 이메일로 확인 링크를 보낸다")
        void request_correctCode_sendsConfirmLinkToRegisteredEmail() {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()),
                    mails.lastTo(AuthTestSupport.emailOf(recoverable.admin()))
                            .text()
                            .contains("https://www.example.org/kasl-admin/recovery#")
                                    ? "link"
                                    : "no-link"))
                    .containsExactly("204", "link");
        }

        @Test
        @DisplayName("붙임표 없이 소문자로 적은 복구 코드도 받아들인다")
        void request_codeWithoutHyphensInLowerCase_isAccepted() {
            // Given
            Recoverable recoverable = createRecoverable();
            String typed = recoverable.codes()
                    .getFirst()
                    .replace("-", "")
                    .toLowerCase(Locale.ROOT);

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(), typed));

            // Then
            assertThat(mails.to(AuthTestSupport.emailOf(recoverable.admin()))).hasSize(1);
        }

        @Test
        @DisplayName("복구 코드가 틀려도 맞을 때와 같은 204로 답한다")
        void request_wrongCode_returnsSameResponse() {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(), "AAAA-BBBB-CCCC"));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("복구 코드가 틀리면 메일을 보내지 않는다")
        void request_wrongCode_sendsNoMail() {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(), "AAAA-BBBB-CCCC"));

            // Then
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("없는 계정이어도 같은 204로 답한다")
        void request_unknownAccount_returnsSameResponse() {
            // Given
            String username = "nobody-here";

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(username, "AAAA-BBBB-CCCC"));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("이메일을 확인하지 않은 계정은 코드가 맞아도 확인 링크를 보내지 않는다")
        void request_unverifiedEmail_sendsNoMail() {
            // Given
            Recoverable recoverable = createRecoverable();
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET email_verified_at = NULL WHERE id = :id")
                    .param("id", recoverable.admin()
                            .id())
                    .update();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));

            // Then
            assertThat(List.of(response.getStatus(), mails.all()
                    .size())).containsExactly(204, 0);
        }

        @Test
        @DisplayName("메일 장애 상태이면 코드가 맞든 틀리든 같은 503과 같은 문구로 거부한다")
        void request_mailOutage_rejectsWithSameMessageRegardlessOfCode() throws Exception {
            // Given
            Recoverable recoverable = createRecoverable();
            for (int count = 0; count < 3; count++) {
                mailHealth.recordFailure();
            }

            // When
            MockHttpServletResponse correct = admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));
            MockHttpServletResponse wrong = admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(), "AAAA-BBBB-CCCC"));

            // Then
            assertThat(List.of(correct.getStatus() + " " + admins.newBrowser()
                    .json(correct)
                    .get("detail")
                    .asString(),
                    wrong.getStatus() + " " + admins.newBrowser()
                            .json(wrong)
                            .get("detail")
                            .asString()))
                    .containsOnly("503 복구 이메일을 보낼 수 없습니다. 다른 최고관리자나 운영 담당자에게 요청해 주세요.");
        }

        @Test
        @DisplayName("메일 장애 상태에서는 코드가 맞아도 확인 링크를 만들지 않는다")
        void request_mailOutage_issuesNoToken() {
            // Given
            Recoverable recoverable = createRecoverable();
            for (int count = 0; count < 3; count++) {
                mailHealth.recordFailure();
            }

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.admin_token WHERE kind = 'RECOVERY_CONFIRM'")
                    .query(Integer.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("확인 메일을 보내지 못하면 그 토큰을 버린다")
        void request_mailFails_revokesToken() {
            // Given
            Recoverable recoverable = createRecoverable();
            mails.failing(true);

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT revoked_at IS NOT NULL FROM kasl.admin_token WHERE kind = 'RECOVERY_CONFIRM'")
                    .query(Boolean.class)
                    .single()).isTrue();
        }

        @Test
        @DisplayName("같은 아이디와 IP로 5번 틀리면 그 뒤로는 맞는 코드도 429로 막는다")
        void request_fiveFailures_blocksFurtherAttempts() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.9");
            for (int attempt = 0; attempt < 5; attempt++) {
                browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                        .username(), "AAAA-BBBB-CCCC"));
            }

            // When
            MockHttpServletResponse response = browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .getFirst()));

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }

        @Test
        @DisplayName("복구 실패는 패스키 로그인의 실패 횟수와 잠금에 들어가지 않는다")
        void request_failures_doNotCountTowardPasskeyLock() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser();

            // When
            for (int attempt = 0; attempt < 6; attempt++) {
                browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                        .username(), "AAAA-BBBB-CCCC"));
            }

            // Then
            assertThat(List.of(AuthTestSupport.failedLoginCount(recoverable.admin()
                    .id()) == 0,
                    AuthTestSupport.isLocked(recoverable.admin()
                            .id())))
                    .containsExactly(true, false);
        }

        @Test
        @DisplayName("복구 실패가 쌓여도 그 계정은 패스키로 로그인할 수 있다")
        void request_failures_doNotBlockPasskeyLogin() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser();
            for (int attempt = 0; attempt < 6; attempt++) {
                browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                        .username(), "AAAA-BBBB-CCCC"));
            }

            // When
            MockHttpServletResponse login = admins.newBrowser()
                    .login(recoverable.admin());

            // Then
            assertThat(login.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("확인 링크 메일의 본문과 토큰은 발송 대기 테이블에 남지 않는다")
        void request_correctCode_doesNotStoreLinkMailBodyOrToken() {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));

            // Then
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));
            assertThat(AuthTestSupport.outboxDump()).contains("admin.recovery-confirm")
                    .doesNotContain(token, "/recovery#");
        }

        @Test
        @DisplayName("확인 링크의 토큰과 입력한 복구 코드는 로그에 찍히지 않는다")
        void request_correctCode_doesNotLogTokenOrCode(CapturedOutput output) {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));

            // Then
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));
            assertThat(output.getAll()).doesNotContain(token, recoverable.codes()
                    .getFirst());
        }

        @Test
        @DisplayName("복구 코드를 넣기만 하고 메일의 링크를 열지 않으면 패스키 등록으로 넘어갈 수 없다")
        void request_withoutConfirm_cannotReachRegistration() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .getFirst()));

            // When
            MockHttpServletResponse options = browser.post(OPTIONS);

            // Then
            assertThat(options.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("confirm 테스트")
    class ConfirmTest {

        @Test
        @DisplayName("확인 링크를 열면 그 복구 코드가 사용 처리된다")
        void confirm_validLink_usesRecoveryCode() {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            createConfirmedBrowser(recoverable);

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.admin_recovery_code WHERE admin_user_id = :id AND used_at IS NULL")
                    .param("id", recoverable.admin()
                            .id())
                    .query(Integer.class)
                    .single()).isEqualTo(9);
        }

        @Test
        @DisplayName("확인 링크는 한 번만 쓸 수 있다")
        void confirm_usedLink_returnsNotFound() {
            // Given
            Recoverable recoverable = createRecoverable();
            createConfirmedBrowser(recoverable);
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));

            // When
            MockHttpServletResponse second = admins.newBrowser()
                    .postJson(CONFIRM, createTokenBody(token));

            // Then
            assertThat(second.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("확인 링크는 10분이 지나면 쓸 수 없다")
        void confirm_expiredLink_returnsNotFound() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .getFirst()));
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));
            clock.advance(Duration.ofMinutes(10)
                    .plusSeconds(1));

            // When
            MockHttpServletResponse response = browser.postJson(CONFIRM, createTokenBody(token));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("복구 코드를 쓰는 즉시 본인에게 보낼 알림 메일이 발송 대기에 쌓인다")
        void confirm_validLink_enqueuesNotification() {
            // Given
            Recoverable recoverable = createRecoverable();

            // When
            createConfirmedBrowser(recoverable);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.recovery-code-used"))
                    .containsExactly(AuthTestSupport.emailOf(recoverable.admin()));
        }

        @Test
        @DisplayName("복구 코드 사용 알림 메일에는 남은 복구 코드 수가 들어 있고 링크는 없다")
        void confirm_validLink_notificationHasRemainingCountAndNoLink() {
            // Given
            Recoverable recoverable = createRecoverable();
            createConfirmedBrowser(recoverable);
            mails.clear();

            // When
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin()))
                    .text()).contains("남은 복구 코드: 9")
                    .doesNotContain("http");
        }

        @Test
        @DisplayName("제한 세션으로는 현재 사용자 조회 같은 다른 관리자 API를 부를 수 없다")
        void confirm_restrictedSession_cannotCallOtherAdminApis() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            List<Integer> statuses = List.of(browser.get("/api/admin/auth/me")
                    .getStatus(),
                    browser.get("/api/admin/me/passkeys")
                            .getStatus(),
                    browser.get("/api/admin/accounts")
                            .getStatus(),
                    browser.post("/api/admin/me/recovery-codes/regenerate")
                            .getStatus(),
                    browser.post("/api/admin/auth/reauth/options")
                            .getStatus());

            // Then
            assertThat(statuses).containsOnly(401);
        }

        @Test
        @DisplayName("다른 최고관리자가 그 계정의 세션을 모두 끝내면 아직 등록하지 않은 제한 세션도 끝난다")
        void confirm_restrictedSessionAfterTerminateAll_isEnded() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            AdminBrowser other = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            other.postJson("/api/admin/accounts/" + recoverable.admin()
                    .id() + "/sessions/terminate", "{\"reason\":\"복구 요청을 본인이 하지 않았다\"}");

            // Then
            assertThat(List.of(restrictedSessionCount(recoverable.admin()
                    .id()),
                    browser.post(OPTIONS)
                            .getStatus() == 200))
                    .containsExactly(0, false);
        }

        @Test
        @DisplayName("계정을 중지했다가 다시 쓰게 해도 중지 전에 시작한 제한 세션은 되살아나지 않는다")
        void confirm_restrictedSessionAfterSuspendAndResume_staysEnded() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            AdminBrowser other = admins.loginAsSuperAdmin()
                    .reauthenticate();
            String account = "/api/admin/accounts/" + recoverable.admin()
                    .id();
            other.postJson(account + "/suspend", "{\"reason\":\"복구 요청 확인\"}");

            // When
            other.postJson(account + "/resume", "{\"reason\":\"본인 확인 뒤\"}");

            // Then
            assertThat(List.of(restrictedSessionCount(recoverable.admin()
                    .id()),
                    browser.post(OPTIONS)
                            .getStatus() == 200))
                    .containsExactly(0, false);
        }

        @Test
        @DisplayName("다른 최고관리자가 그 계정의 링크를 모두 취소하면 아직 열지 않은 복구 확인 링크도 쓸 수 없다")
        void confirm_afterLinksRevoked_isNotFound() {
            // Given
            Recoverable recoverable = createRecoverable();
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .getFirst()));
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));
            admins.loginAsSuperAdmin()
                    .reauthenticate()
                    .postJson("/api/admin/accounts/" + recoverable.admin()
                            .id() + "/links/revoke", "{\"reason\":\"복구 요청을 본인이 하지 않았다\"}");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson(CONFIRM, createTokenBody(token));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("제한 세션은 15분이 지나면 패스키를 등록할 수 없다")
        void confirm_restrictedSessionAfterFifteenMinutes_expires() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            clock.advance(Duration.ofMinutes(15));

            // When
            MockHttpServletResponse options = browser.post(OPTIONS);

            // Then
            assertThat(List.of(String.valueOf(options.getStatus()), browser.json(options)
                    .get("code")
                    .asString())).containsExactly("401", "recovery-session-expired");
        }
    }

    @Nested
    @DisplayName("extend 테스트")
    class ExtendTest {

        /** 상태 코드와 문제 응답의 code. */
        private static String problem(AdminBrowser browser, MockHttpServletResponse response) {
            return response.getStatus() + " " + browser.json(response)
                    .get("code")
                    .asString();
        }

        @Test
        @DisplayName("확인 응답은 끝나는 시각과 함께 남은 초와 남은 연장 횟수 10을 알린다")
        void confirm_validLink_reportsSecondsAndTenExtensions() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser();
            browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .getFirst()));
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable.admin())));

            // When
            JsonNode body = browser.json(browser.postJson(CONFIRM, createTokenBody(token)));

            // Then
            assertThat(List.of(body.get("expiresInSeconds")
                    .asLong(),
                    body.get("extensionsLeft")
                            .asLong()))
                    .containsExactly(900L, 10L);
        }

        @Test
        @DisplayName("제한 세션에서 연장하면 끝나는 시각이 지금부터 15분이 되고 남은 연장 횟수가 하나 준다")
        void extend_inRestrictedSession_setsDeadlineFifteenMinutesFromNow() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = browser.post(EXTEND);

            // Then
            JsonNode body = browser.json(response);
            assertThat(List.of((long) response.getStatus(), body.get("expiresInSeconds")
                    .asLong(),
                    body.get("extensionsLeft")
                            .asLong()))
                    .containsExactly(200L, 900L, 9L);
        }

        @Test
        @DisplayName("연장한 제한 세션은 처음 15분이 지나도 패스키 등록을 이어 갈 수 있다")
        void extend_inRestrictedSession_keepsRegistrationOpenPastFirstFifteenMinutes() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            clock.advance(Duration.ofMinutes(14));
            browser.post(EXTEND);
            clock.advance(Duration.ofMinutes(14));

            // When
            MockHttpServletResponse options = browser.post(OPTIONS);

            // Then
            assertThat(options.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("끝나기 직전마다 10번 연장할 수 있다")
        void extend_tenTimesJustBeforeEachDeadline_allSucceed() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            List<Integer> statuses = new ArrayList<>();

            // When
            for (int i = 0; i < 10; i++) {
                clock.advance(Duration.ofMinutes(15)
                        .minusSeconds(1));
                statuses.add(browser.post(EXTEND)
                        .getStatus());
            }

            // Then
            assertThat(statuses).hasSize(10)
                    .containsOnly(200);
        }

        @Test
        @DisplayName("10번 연장한 뒤의 연장은 409 recovery-extension-limit으로 거부한다")
        void extend_afterTenExtensions_isRejected() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            for (int i = 0; i < 10; i++) {
                clock.advance(Duration.ofMinutes(10));
                browser.post(EXTEND);
            }
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = browser.post(EXTEND);

            // Then
            assertThat(problem(browser, response)).isEqualTo("409 recovery-extension-limit");
        }

        @Test
        @DisplayName("끝나기 직전마다 10번 연장해도 제한 세션은 시작한 때부터 165분 안에 끝난다")
        void extend_tenTimesJustBeforeEachDeadline_endsWithin165Minutes() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            long elapsedSeconds = 0;
            long lastExpiresIn = 0;
            for (int i = 0; i < 10; i++) {
                clock.advance(Duration.ofMinutes(15)
                        .minusSeconds(1));
                elapsedSeconds += Duration.ofMinutes(15)
                        .minusSeconds(1)
                        .toSeconds();
                lastExpiresIn = browser.json(browser.post(EXTEND))
                        .get("expiresInSeconds")
                        .asLong();
            }
            clock.advance(Duration.ofSeconds(lastExpiresIn));

            // When
            MockHttpServletResponse options = browser.post(OPTIONS);

            // Then
            assertThat(List.of(String.valueOf(elapsedSeconds + lastExpiresIn <= Duration.ofMinutes(165)
                    .toSeconds()), problem(browser, options))).containsExactly("true",
                            "401 recovery-session-expired");
        }

        @Test
        @DisplayName("제한 세션이 없는 브라우저는 연장할 수 없다(401 recovery-session-expired)")
        void extend_withoutRestrictedSession_isRejected() {
            // Given
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.post(EXTEND);

            // Then
            assertThat(problem(browser, response)).isEqualTo("401 recovery-session-expired");
        }

        @Test
        @DisplayName("로그인한 보통의 관리자 세션으로도 연장할 수 없다(제한 세션에서만 된다)")
        void extend_fromLoggedInSession_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.post(EXTEND);

            // Then
            assertThat(problem(browser, response)).isEqualTo("401 recovery-session-expired");
        }

        @Test
        @DisplayName("15분이 지나 끝난 제한 세션은 연장으로 되살릴 수 없다")
        void extend_afterDeadline_isRejected() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            clock.advance(Duration.ofMinutes(15));

            // When
            MockHttpServletResponse response = browser.post(EXTEND);

            // Then
            assertThat(problem(browser, response)).isEqualTo("401 recovery-session-expired");
        }

        @Test
        @DisplayName("연장할 때마다 감사 로그에 몇 번째 연장인지 남긴다")
        void extend_eachTime_recordsAuditEntry() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            for (int i = 0; i < 2; i++) {
                clock.advance(Duration.ofMinutes(5));
                browser.post(EXTEND);
            }

            // Then
            assertThat(AuthTestSupport.auditDetails(AuthAuditAction.RECOVERY_EXTEND, "extension"))
                    .containsExactlyInAnyOrder("1", "2");
        }

        @Test
        @DisplayName("늘어나는 것이 없는 연장(받자마자 누름)은 세지 않고 감사 로그도 남기지 않는다")
        void extend_withoutGain_isNotCounted() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            JsonNode body = browser.json(browser.post(EXTEND));

            // Then
            assertThat(List.of((long) AuthTestSupport.auditCount(AuthAuditAction.RECOVERY_EXTEND), body.get(
                    "extensionsLeft")
                    .asLong())).containsExactly(0L, 10L);
        }
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        private static List<String> codesOf(AdminBrowser browser, MockHttpServletResponse response) {
            List<String> codes = new ArrayList<>();
            for (JsonNode code : browser.json(response)
                    .get("recoveryCodes")) {
                codes.add(code.asString());
            }
            return codes;
        }

        @Test
        @DisplayName("제한 세션에서 등록한 새 패스키로 로그인할 수 있다")
        void register_inRestrictedSession_allowsLoginWithNewPasskey() {
            // Given
            Recoverable recoverable = createRecoverable();
            TestAuthenticator authenticator = new TestAuthenticator();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            MockHttpServletResponse registered = registerPasskey(browser, authenticator);

            // Then
            assertThat(List.of(registered.getStatus(), admins.newBrowser()
                    .login(authenticator)
                    .getStatus())).containsExactly(200, 200);
        }

        @Test
        @DisplayName("복구로 새 패스키를 등록하면 그 계정의 기존 패스키는 모두 지워지고 새 패스키만 남는다")
        void register_completed_deletesAllOldPasskeys() {
            // Given
            Recoverable recoverable = createRecoverable();
            List<Long> before = AuthTestSupport.credentialIds(recoverable.admin()
                    .id());
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            registerPasskey(browser, new TestAuthenticator());

            // Then
            List<Long> after = AuthTestSupport.credentialIds(recoverable.admin()
                    .id());
            assertThat(List.of(after.size(), (int) after.stream()
                    .filter(before::contains)
                    .count())).containsExactly(1, 0);
        }

        @Test
        @DisplayName("복구 뒤에는 옛 패스키로 로그인할 수 없다")
        void register_completed_rejectsLoginWithOldPasskey() {
            // Given
            Recoverable recoverable = createRecoverable();
            registerPasskey(createConfirmedBrowser(recoverable), new TestAuthenticator());

            // When
            MockHttpServletResponse login = admins.newBrowser()
                    .login(recoverable.admin());

            // Then
            assertThat(login.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("복구로 새 패스키를 등록하면 옛 패스키로 로그인해 있던 세션이 끝난다")
        void register_completed_endsExistingSessions() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser old = admins.login(recoverable.admin());
            mails.clear();

            // When
            registerPasskey(createConfirmedBrowser(recoverable), new TestAuthenticator());

            // Then
            assertThat(List.of(AuthTestSupport.sessionCount(recoverable.admin()
                    .id()),
                    old.get("/api/admin/auth/me")
                            .getStatus()))
                    .containsExactly(0, 401);
        }

        @Test
        @DisplayName("로그인해 있던 브라우저에서 복구를 마쳐도 그 브라우저의 옛 로그인은 이어지지 않는다")
        void register_inLoggedInBrowser_endsThatLoginToo() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.login(recoverable.admin());
            mails.clear();
            browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .getFirst()));
            browser.postJson(CONFIRM, createTokenBody(mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable
                    .admin())))));

            // When
            registerPasskey(browser, new TestAuthenticator());

            // Then
            assertThat(browser.get("/api/admin/auth/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("복구로 새 패스키를 등록하면 같은 계정의 다른 제한 세션도 끝난다")
        void register_completed_endsOtherRestrictedSessions() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser first = createConfirmedBrowser(recoverable);
            AdminBrowser second = admins.newBrowser();
            second.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .get(1)));
            second.postJson(CONFIRM, createTokenBody(mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable
                    .admin())))));

            // When
            registerPasskey(first, new TestAuthenticator());

            // Then
            assertThat(List.of(restrictedSessionCount(recoverable.admin()
                    .id()),
                    second.post(OPTIONS)
                            .getStatus() == 200))
                    .containsExactly(0, false);
        }

        @Test
        @DisplayName("복구로 새 패스키를 등록하면 새 복구 코드 10개를 응답으로 한 번 돌려준다")
        void register_completed_returnsTenNewRecoveryCodes() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            MockHttpServletResponse registered = registerPasskey(browser, new TestAuthenticator());

            // Then
            List<String> codes = codesOf(browser, registered);
            assertThat(List.of(codes.size(), (int) codes.stream()
                    .filter(recoverable.codes()::contains)
                    .count())).containsExactly(10, 0);
        }

        @Test
        @DisplayName("복구 뒤에는 쓰지 않고 남아 있던 옛 복구 코드로 복구를 요청해도 확인 링크가 가지 않는다")
        void register_completed_invalidatesOldRecoveryCodes() {
            // Given
            Recoverable recoverable = createRecoverable();
            registerPasskey(createConfirmedBrowser(recoverable), new TestAuthenticator());
            mails.clear();

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(),
                            recoverable.codes()
                                    .get(1)));

            // Then
            assertThat(mails.all()).isEmpty();
        }

        @Test
        @DisplayName("복구 뒤에 받은 새 복구 코드로는 다시 복구를 요청할 수 있다")
        void register_completed_newRecoveryCodeWorks() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            List<String> codes = codesOf(browser, registerPasskey(browser, new TestAuthenticator()));
            mails.clear();

            // When
            admins.newBrowser()
                    .postJson(REQUEST, createRequestBody(recoverable.admin()
                            .username(), codes.getFirst()));

            // Then
            assertThat(mails.to(AuthTestSupport.emailOf(recoverable.admin()))).hasSize(1);
        }

        @Test
        @DisplayName("복구 전에 발급해 둔 기기 추가 링크는 복구 뒤에 쓸 수 없다")
        void register_completed_revokesPendingDeviceLinks() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser old = admins.login(recoverable.admin())
                    .reauthenticate();
            String url = old.json(old.post("/api/admin/me/device-link"))
                    .get("url")
                    .asString();
            mails.clear();
            registerPasskey(createConfirmedBrowser(recoverable), new TestAuthenticator());

            // When
            MockHttpServletResponse options = admins.newBrowser()
                    .postJson("/api/admin/device/options", createTokenBody(url.substring(url.indexOf('#') + 1)));

            // Then
            assertThat(options.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("복구가 끝나면 기존 패스키가 모두 무효가 됐다는 알림을 본인과 다른 최고관리자 전원에게 보낸다")
        void register_completed_notifiesSelfAndAllOtherSuperAdmins() {
            // Given
            TestAdmin second = admins.createSuperAdmin();
            TestAdmin third = admins.createSuperAdmin();
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            registerPasskey(browser, new TestAuthenticator());

            // Then
            assertThat(List.of(AuthTestSupport.outboxRecipients("admin.recovery-completed"), AuthTestSupport
                    .outboxRecipients("admin.recovery-completed-admins")
                    .stream()
                    .sorted()
                    .toList()))
                    .containsExactly(List.of(AuthTestSupport.emailOf(recoverable.admin())), Stream.of(AuthTestSupport
                            .emailOf(second), AuthTestSupport.emailOf(third))
                            .sorted()
                            .toList());
        }

        @Test
        @DisplayName("최고관리자에게 가는 복구 완료 알림에는 복구한 IP가 들어 있고 링크는 없다")
        void register_completed_adminNotificationHasIpAndNoLink() {
            // Given
            TestAdmin other = admins.createSuperAdmin();
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = admins.newBrowser()
                    .remoteAddress("203.0.113.77");
            browser.postJson(REQUEST, createRequestBody(recoverable.admin()
                    .username(),
                    recoverable.codes()
                            .getFirst()));
            browser.postJson(CONFIRM, createTokenBody(mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(recoverable
                    .admin())))));
            registerPasskey(browser, new TestAuthenticator());
            mails.clear();

            // When
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(AuthTestSupport.emailOf(other))
                    .text()).contains("203.0.113.77", "기존 패스키")
                    .doesNotContain("http");
        }

        @Test
        @DisplayName("복구 완료는 지운 패스키 수와 함께 감사 로그에 남는다")
        void register_completed_recordsAuditWithRemovedPasskeyCount() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);

            // When
            registerPasskey(browser, new TestAuthenticator());

            // Then
            assertThat(AuthTestSupport.auditDetails(AuthAuditAction.RECOVERY_COMPLETE, "passkeys_removed"))
                    .containsExactly("1");
        }

        @Test
        @DisplayName("등록 응답이 검증을 통과하지 못하면 기존 패스키로 계속 로그인할 수 있다")
        void register_rejectedCredential_keepsOldPasskeys() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            browser.post(OPTIONS);

            // When
            MockHttpServletResponse rejected = browser.postJson(REGISTER,
                    "{\"name\":\"복구한 키\",\"credential\":{\"response\":{}}}");

            // Then
            assertThat(List.of(rejected.getStatus(), admins.newBrowser()
                    .login(recoverable.admin())
                    .getStatus())).containsExactly(400, 200);
        }

        @Test
        @DisplayName("등록을 마치면 제한 세션이 끝나 한 번 더 등록할 수 없다")
        void register_completed_endsRestrictedSession() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            registerPasskey(browser, new TestAuthenticator());

            // When
            MockHttpServletResponse again = browser.post(OPTIONS);

            // Then
            assertThat(again.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("등록을 마쳐도 로그인된 것은 아니다")
        void register_completed_doesNotLogIn() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createConfirmedBrowser(recoverable);
            registerPasskey(browser, new TestAuthenticator());

            // When
            MockHttpServletResponse me = browser.get("/api/admin/auth/me");

            // Then
            assertThat(me.getStatus()).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("복구 직후의 세션 테스트")
    class AfterRecoveryTest {

        private long addPasskey(AdminBrowser browser) {
            MockHttpServletResponse options = browser.post("/api/admin/me/passkeys/options");
            return browser.json(browser.postJson("/api/admin/me/passkeys/register", "{\"name\":\"두 번째\",\"credential\":"
                    + new TestAuthenticator().create(browser.publicKey(options)) + "}"))
                    .get("id")
                    .asLong();
        }

        @Test
        @DisplayName("복구로 등록한 패스키로 로그인한 세션은 바로 패스키를 더할 수 있다")
        void addPasskey_rightAfterRecovery_isAllowed() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createRecoveredBrowser(recoverable);

            // When
            addPasskey(browser);

            // Then
            assertThat(AuthTestSupport.credentialIds(recoverable.admin()
                    .id())).hasSize(2);
        }

        @Test
        @DisplayName("복구로 등록한 패스키로 로그인한 세션은 바로 다른 패스키를 지울 수 있다")
        void deletePasskey_rightAfterRecovery_isAllowed() {
            // Given
            AdminBrowser browser = createRecoveredBrowser(createRecoverable());
            long added = addPasskey(browser);

            // When
            MockHttpServletResponse response = browser.delete("/api/admin/me/passkeys/" + added);

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
        }

        @Test
        @DisplayName("복구 직후의 세션은 바로 기기 추가 링크를 발급할 수 있다")
        void deviceLink_rightAfterRecovery_isAllowed() {
            // Given
            AdminBrowser browser = createRecoveredBrowser(createRecoverable());

            // When
            MockHttpServletResponse response = browser.post("/api/admin/me/device-link");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("복구 직후의 세션은 바로 복구 코드를 다시 발급할 수 있다")
        void regenerate_rightAfterRecovery_isAllowed() {
            // Given
            AdminBrowser browser = createRecoveredBrowser(createRecoverable());

            // When
            MockHttpServletResponse response = browser.post("/api/admin/me/recovery-codes/regenerate");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("복구 직후의 세션은 바로 계정을 만들 수 있다")
        void createAccount_rightAfterRecovery_isAllowed() {
            // Given
            Recoverable recoverable = createRecoverable();
            AdminBrowser browser = createRecoveredBrowser(recoverable);

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/accounts",
                    "{\"username\":\"newcomer\",\"displayName\":\"새 사람\",\"email\":\"newcomer@example.org\",\"roleId\":"
                            + recoverable.admin()
                                    .roleId()
                            + ",\"reason\":\"테스트\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("복구 직후의 세션은 내 다른 세션을 모두 끝낼 수 있다")
        void terminateOthers_rightAfterRecovery_isAllowed() {
            // Given
            AdminBrowser browser = createRecoveredBrowser(createRecoverable());

            // When
            MockHttpServletResponse response = browser.post("/api/admin/me/sessions/terminate-others");

            // Then
            assertThat(response.getStatus()).isBetween(200, 204);
        }

        @Test
        @DisplayName("복구 직후 로그인한 세션의 현재 사용자 응답에는 복구에 따른 제한 값이 없다")
        void me_rightAfterRecovery_hasNoRecoveryRestrictionFields() {
            // Given
            AdminBrowser browser = createRecoveredBrowser(createRecoverable());

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(List.of(me.has("recoveryRestricted"), me.has("recoveryRestrictedUntil"))).containsOnly(false);
        }

        @Test
        @DisplayName("패스키를 일시 중지하면 본인에게만 알린다")
        void suspend_passkey_notifiesSelfOnly() {
            // Given
            admins.createSuperAdmin();
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long added = addPasskey(browser);

            // When
            browser.post("/api/admin/me/passkeys/" + added + "/suspend");

            // Then
            assertThat(List.of(AuthTestSupport.outboxRecipients("admin.passkey-suspended"), AuthTestSupport
                    .outboxRecipients("admin.passkey-suspended-admins")))
                    .containsExactly(List.of(AuthTestSupport.emailOf(browser.admin())), List.of());
        }
    }
}
