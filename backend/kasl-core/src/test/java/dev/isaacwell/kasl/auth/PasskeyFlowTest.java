package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 패스키의 등록, 로그인, 재인증, 관리 흐름. 인증을 우회하지 않고 테스트용 인증기가 만든 실제 응답을 HTTP로 보낸다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PasskeyFlowTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    /** 설정 대기 상태의 계정과 초대 링크. */
    private AdminLink createInvite() {
        return admins.invite(roles.superAdminRole()
                .id());
    }

    private int loginStatus(TestAuthenticator authenticator) {
        return admins.newBrowser()
                .login(authenticator)
                .getStatus();
    }

    /** 로그인하고 재인증까지 한 브라우저에서 패스키를 하나 더 등록한다. */
    private long addPasskey(AdminBrowser browser, TestAuthenticator authenticator, String name) {
        MockHttpServletResponse options = browser.post("/api/admin/me/passkeys/options");
        MockHttpServletResponse registered = browser.postJson("/api/admin/me/passkeys/register",
                "{\"name\":\"" + name + "\",\"credential\":" + authenticator.create(browser.publicKey(options)) + "}");
        return browser.json(registered)
                .get("id")
                .asLong();
    }

    @Nested
    @DisplayName("링크로 설정 테스트")
    class SetupTest {

        @Test
        @DisplayName("등록 옵션은 사용자 확인 필수, discoverable credential 필수, 설정한 RP ID를 요구한다")
        void options_validToken_requiresUserVerificationAndResidentKey() {
            // Given
            AdminLink link = createInvite();
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode publicKey = browser.json(
                    browser.postJson("/api/admin/setup/options", "{\"token\":\"" + link.token() + "\"}"))
                    .get("publicKey");

            // Then
            assertThat(List.of(publicKey.get("authenticatorSelection")
                    .get("userVerification")
                    .asString(),
                    publicKey.get("authenticatorSelection")
                            .get("residentKey")
                            .asString(),
                    publicKey.get("rp")
                            .get("id")
                            .asString(),
                    publicKey.get("attestation")
                            .asString()))
                    .containsExactly("required", "required", "example.org", "none");
        }

        @Test
        @DisplayName("초대 토큰만으로(로그인 세션 없이) 패스키를 등록하면 계정이 사용 중이 되고 패스키가 저장된다")
        void register_withInviteToken_storesCredentialAndActivates() {
            // Given
            AdminLink link = createInvite();

            // When
            int status = admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator(), "내 휴대폰");

            // Then
            assertThat(List.of(String.valueOf(status), AuthTestSupport.accountStatus(link.adminUserId()),
                    String.valueOf(AuthTestSupport.credentialIds(link.adminUserId())
                            .size())))
                    .containsExactly("200", "ACTIVE", "1");
        }

        @Test
        @DisplayName("초대 링크로 설정을 마치면 이메일 확인도 끝난 것으로 본다")
        void register_withInviteToken_marksEmailVerified() {
            // Given
            AdminLink link = createInvite();

            // When
            admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator(), "키");

            // Then
            assertThat(accounts.get(link.adminUserId())
                    .emailVerified()).isTrue();
        }

        @Test
        @DisplayName("다른 하위 도메인 origin에서 만든 등록 응답은 거부하고 계정은 설정 대기 상태로 남는다")
        void register_fromOtherSubdomainOrigin_rejects() {
            // Given
            AdminLink link = createInvite();
            TestAuthenticator authenticator = new TestAuthenticator().origin("https://new.example.org");

            // When
            int status = admins.newBrowser()
                    .setUp(link.token(), authenticator, "키");

            // Then
            assertThat(List.of(String.valueOf(status), AuthTestSupport.accountStatus(link.adminUserId())))
                    .containsExactly("400", "PENDING");
        }

        @Test
        @DisplayName("사용자 확인(UV) 표시가 없는 등록 응답은 거부한다")
        void register_withoutUserVerification_rejects() {
            // Given
            AdminLink link = createInvite();
            TestAuthenticator authenticator = new TestAuthenticator().userVerified(false);

            // When
            int status = admins.newBrowser()
                    .setUp(link.token(), authenticator, "키");

            // Then
            assertThat(List.of(String.valueOf(status), String.valueOf(AuthTestSupport.credentialIds(
                    link.adminUserId())
                    .size()))).containsExactly("400", "0");
        }

        @Test
        @DisplayName("없는 토큰으로는 등록 옵션을 받을 수 없다(404)")
        void options_unknownToken_returnsNotFound() {
            // Given
            createInvite();

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/admin/setup/options", "{\"token\":\"no-such-token\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("이미 쓴 토큰으로는 등록 옵션을 받을 수 없다(404)")
        void options_usedToken_returnsNotFound() {
            // Given
            AdminLink link = createInvite();
            admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator(), "키");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/admin/setup/options", "{\"token\":\"" + link.token() + "\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("48시간이 지난 초대 토큰으로는 등록 옵션을 받을 수 없다(404)")
        void options_expiredToken_returnsNotFound() {
            // Given
            AdminLink link = createInvite();
            clock.advance(Duration.ofDays(2)
                    .plusMinutes(1));

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/admin/setup/options", "{\"token\":\"" + link.token() + "\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("한 계정의 토큰으로 받은 등록 옵션을 다른 계정의 토큰과 섞어 보내면 거부하고 어느 계정에도 패스키가 생기지 않는다")
        void register_withOptionsOfOtherAccount_rejects() {
            // Given
            AdminLink kim = createInvite();
            AdminLink lee = createInvite();
            AdminBrowser browser = admins.newBrowser();
            MockHttpServletResponse options = browser.postJson("/api/admin/setup/options",
                    "{\"token\":\"" + kim.token() + "\"}");
            String credential = new TestAuthenticator().create(browser.publicKey(options));

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/setup/register",
                    "{\"token\":\"" + lee.token() + "\",\"name\":\"키\",\"credential\":" + credential + "}");

            // Then
            assertThat(List.of(response.getStatus(), AuthTestSupport.credentialIds(kim.adminUserId())
                    .size(),
                    AuthTestSupport.credentialIds(lee.adminUserId())
                            .size()))
                    .containsExactly(400, 0, 0);
        }
    }

    @Nested
    @DisplayName("로그인 시작 테스트")
    class LoginOptionsTest {

        @Test
        @DisplayName("로그인 시작은 사용자 이름을 받지 않고 키 목록을 내주지 않으며 사용자 확인을 요구한다")
        void options_withoutUsername_returnsNoAllowCredentials() {
            // Given
            admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();

            // When
            JsonNode publicKey = browser.json(browser.post("/api/admin/auth/login/options"))
                    .get("publicKey");

            // Then
            assertThat(List.of(String.valueOf(publicKey.get("allowCredentials")
                    .size()),
                    publicKey.get("userVerification")
                            .asString(),
                    publicKey.get("rpId")
                            .asString()))
                    .containsExactly("0", "required", "example.org");
        }

        @Test
        @DisplayName("등록되지 않은 키의 시도가 IP 한도를 넘으면 로그인 시작부터 429다")
        void options_afterTooManyUnknownKeys_returnsTooManyRequests() {
            // Given
            TestAuthenticator stranger = new TestAuthenticator();
            stranger.createLocalOnly(TestAuthenticator.DEFAULT_RP_ID);
            for (int i = 0; i < 10; i++) {
                loginStatus(stranger);
            }

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .post("/api/admin/auth/login/options");

            // Then
            assertThat(response.getStatus()).isEqualTo(429);
        }
    }

    @Nested
    @DisplayName("로그인 완료 테스트")
    class LoginVerifyTest {

        @Test
        @DisplayName("등록한 패스키의 서명 하나로 로그인되고 현재 사용자 응답에 사용한 패스키가 담긴다")
        void verify_validAssertion_authenticatesWithCredential() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();

            // When
            browser.login(admin);
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(List.of(me.get("username")
                    .asString(),
                    String.valueOf(me.get("credentialId")
                            .asLong())))
                    .containsExactly(admin.username(), String.valueOf(AuthTestSupport.credentialIds(admin.id())
                            .get(0)));
        }

        @Test
        @DisplayName("로그인에 성공하면 패스키의 서명 횟수와 계정의 마지막 로그인 시각이 갱신된다")
        void verify_validAssertion_updatesSignCountAndLastLogin() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();

            // When
            loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(String.valueOf(AuthTestSupport.signCount(AuthTestSupport.credentialIds(admin.id())
                    .get(0))),
                    String.valueOf(accounts.get(admin.id())
                            .lastLoginAt())))
                    .containsExactly("1", MutableClock.INITIAL.toString());
        }

        @Test
        @DisplayName("로그인에 성공하면 세션 ID가 바뀐다")
        void verify_onSuccess_changesSessionId() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();
            MockHttpServletResponse options = browser.post("/api/admin/auth/login/options");
            String before = browser.sessionCookie();

            // When
            browser.postJson("/api/admin/auth/login/verify", "{\"credential\":" + admin.authenticator()
                    .get(browser.publicKey(options)) + "}");

            // Then
            assertThat(browser.sessionCookie()).isNotNull()
                    .isNotEqualTo(before);
        }

        @Test
        @DisplayName("로그인에 성공하면 CSRF 토큰이 바뀌고 새 토큰이 같은 응답의 쿠키로 온다")
        void verify_onSuccess_rotatesCsrfToken() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();
            MockHttpServletResponse options = browser.post("/api/admin/auth/login/options");
            String before = browser.csrfToken();

            // When
            browser.postJson("/api/admin/auth/login/verify", "{\"credential\":" + admin.authenticator()
                    .get(browser.publicKey(options)) + "}");

            // Then
            assertThat(browser.csrfToken()).isNotNull()
                    .isNotEqualTo(before);
        }

        @Test
        @DisplayName("로그인 전에 받은 CSRF 토큰은 로그인한 세션에서 쓸 수 없다")
        void verify_onSuccess_invalidatesOldCsrfToken() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();
            browser.post("/api/admin/auth/login/options");
            String oldToken = String.valueOf(browser.csrfToken());
            browser.login(admin);

            // When
            MockHttpServletResponse response = browser.performWithoutCsrf(
                    MockMvcRequestBuilders.post("/api/admin/auth/keepalive")
                            .header("X-XSRF-TOKEN", oldToken));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("등록된 키인데 서명이 틀리면 401이고 그 계정의 실패 횟수가 오른다(요청이 실패로 끝나도 남는다)")
        void verify_wrongSignature_rejectsAndCountsFailure() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(status, AuthTestSupport.failedLoginCount(admin.id()))).containsExactly(401, 1);
        }

        @Test
        @DisplayName("서명이 틀린 로그인 시도는 감사 로그에 사유와 함께 남는다")
        void verify_wrongSignature_recordsAudit() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());

            // When
            loginStatus(admin.authenticator());

            // Then
            assertThat(AuthTestSupport.auditDetails(AuthAuditAction.LOGIN_FAILURE, "reason"))
                    .containsExactly("signature");
        }

        @Test
        @DisplayName("로그인에 실패한 브라우저는 로그인되지 않은 상태다")
        void verify_wrongSignature_leavesBrowserUnauthenticated() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            AdminBrowser browser = admins.newBrowser();
            browser.login(admin.authenticator());

            // When
            MockHttpServletResponse response = browser.get("/api/admin/auth/me");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("서명 검증에 5번 실패하면 계정이 잠겨 올바른 서명도 거부된다")
        void verify_afterFiveFailures_locksAccount() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            for (int i = 0; i < 5; i++) {
                loginStatus(admin.authenticator());
            }
            admin.authenticator()
                    .signWith(null);

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(String.valueOf(status), String.valueOf(AuthTestSupport.isLocked(admin.id()))))
                    .containsExactly("401", "true");
        }

        @Test
        @DisplayName("잠금은 30분이 지나면 풀려 다시 로그인된다")
        void verify_thirtyMinutesAfterLock_authenticates() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            for (int i = 0; i < 5; i++) {
                loginStatus(admin.authenticator());
            }
            admin.authenticator()
                    .signWith(null);
            clock.advance(Duration.ofMinutes(31));

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(status).isEqualTo(200);
        }

        @Test
        @DisplayName("잠긴 계정으로의 시도는 실패 횟수에 넣지 않고 감사 기록만 남긴다")
        void verify_whileLocked_doesNotCountFailure() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            for (int i = 0; i < 5; i++) {
                loginStatus(admin.authenticator());
            }

            // When
            loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(String.valueOf(AuthTestSupport.failedLoginCount(admin.id())), String.valueOf(
                    AuthTestSupport.auditDetails(AuthAuditAction.LOGIN_FAILURE, "reason")
                            .getLast())))
                    .containsExactly("0", "locked");
        }

        @Test
        @DisplayName("계정이 잠기면 감사 로그에 잠금 기록이 남는다")
        void verify_onFifthFailure_recordsLockAudit() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());

            // When
            for (int i = 0; i < 5; i++) {
                loginStatus(admin.authenticator());
            }

            // Then
            assertThat(AuthTestSupport.auditCount(AuthAuditAction.ACCOUNT_LOCKED)).isEqualTo(1);
        }

        @Test
        @DisplayName("RP ID는 같아도 설정한 주소와 다른 origin(하위 도메인, 상위 도메인, http, 다른 포트)의 서명은 거부한다")
        void verify_fromOtherOrigin_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            List<Integer> statuses = new ArrayList<>();

            // When
            for (String origin : List.of("https://new.example.org", "https://example.org", "http://www.example.org",
                    "https://www.example.org:8443")) {
                admin.authenticator()
                        .origin(origin);
                statuses.add(loginStatus(admin.authenticator()));
            }

            // Then
            assertThat(statuses).containsExactly(401, 401, 401, 401);
        }

        @Test
        @DisplayName("사용자 확인(UV) 표시가 없는 서명은 거부한다")
        void verify_withoutUserVerification_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .userVerified(false);

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(status).isEqualTo(401);
        }

        @Test
        @DisplayName("서명 횟수가 저장된 값 이하로 되감긴 서명(복제된 키 의심)은 거부하고 저장된 횟수는 그대로 둔다")
        void verify_rewoundSignCount_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            loginStatus(admin.authenticator());
            loginStatus(admin.authenticator());
            admin.authenticator()
                    .latest()
                    .signCount(0);

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(List.of((long) status, AuthTestSupport.signCount(AuthTestSupport.credentialIds(admin.id())
                    .get(0)))).containsExactly(401L, 2L);
        }

        @Test
        @DisplayName("서명 횟수가 되감기면 접속기록 점검이 볼 이상 징후 기록이 남는다")
        void verify_rewoundSignCount_recordsAnomaly() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            loginStatus(admin.authenticator());
            loginStatus(admin.authenticator());
            admin.authenticator()
                    .latest()
                    .signCount(0);

            // When
            loginStatus(admin.authenticator());

            // Then
            assertThat(AuthTestSupport.auditDetails(AuthAuditAction.PASSKEY_ANOMALY, "reason"))
                    .containsExactly("sign-count-rewind");
        }

        @Test
        @DisplayName("서명 횟수를 늘 0으로 두는 동기화 패스키는 거듭 로그인할 수 있다")
        void verify_syncedPasskeyWithZeroSignCount_authenticates() {
            // Given
            AdminLink link = createInvite();
            TestAuthenticator authenticator = new TestAuthenticator();
            admins.newBrowser()
                    .setUp(link.token(), authenticator, "동기화 패스키");
            authenticator.latest()
                    .synced(true);
            loginStatus(authenticator);

            // When
            int status = loginStatus(authenticator);

            // Then
            assertThat(status).isEqualTo(200);
        }

        @Test
        @DisplayName("다른 RP ID로 만든 서명은 거부한다")
        void verify_otherRpIdHash_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .rpIdOverride("www.example.org");

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(status).isEqualTo(401);
        }

        @Test
        @DisplayName("응답의 user handle이 키 주인의 것과 다르면 거부한다")
        void verify_otherUserHandle_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admin.authenticator()
                    .userHandleOverride(new byte[32]);

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(String.valueOf(status), String.valueOf(AuthTestSupport.auditDetails(
                    AuthAuditAction.LOGIN_FAILURE, "reason")
                    .getLast()))).containsExactly("401", "user-handle");
        }

        @Test
        @DisplayName("한 번 쓴 서명을 로그인 시작 없이 다시 보내면 거부한다")
        void verify_replayedAssertionWithoutOptions_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();
            String assertion = admin.authenticator()
                    .get(browser.publicKey(browser.post("/api/admin/auth/login/options")));
            browser.postJson("/api/admin/auth/login/verify", "{\"credential\":" + assertion + "}");

            // When
            MockHttpServletResponse response = admins.newBrowser()
                    .postJson("/api/admin/auth/login/verify", "{\"credential\":" + assertion + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("한 번 쓴 서명을 새 challenge를 받은 세션에서 다시 보내도 거부한다")
        void verify_replayedAssertionWithNewChallenge_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();
            String assertion = admin.authenticator()
                    .get(browser.publicKey(browser.post("/api/admin/auth/login/options")));
            browser.postJson("/api/admin/auth/login/verify", "{\"credential\":" + assertion + "}");
            AdminBrowser attacker = admins.newBrowser();
            attacker.post("/api/admin/auth/login/options");

            // When
            MockHttpServletResponse response = attacker.postJson("/api/admin/auth/login/verify",
                    "{\"credential\":" + assertion + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("같은 challenge로는 한 번만 시도할 수 있다: 실패한 뒤 같은 세션에서 올바른 서명을 다시 보내도 거부한다")
        void verify_secondAttemptWithSameChallenge_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.newBrowser();
            String publicKey = browser.publicKey(browser.post("/api/admin/auth/login/options"));
            admin.authenticator()
                    .userVerified(false);
            browser.postJson("/api/admin/auth/login/verify", "{\"credential\":" + admin.authenticator()
                    .get(publicKey) + "}");
            admin.authenticator()
                    .userVerified(true);

            // When
            MockHttpServletResponse response = browser.postJson("/api/admin/auth/login/verify",
                    "{\"credential\":" + admin.authenticator()
                            .get(publicKey) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("등록되지 않은 키는 401이고 어느 계정의 실패 횟수도 올리지 않는다")
        void verify_unknownKey_doesNotCountAccountFailure() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            TestAuthenticator stranger = new TestAuthenticator();
            stranger.createLocalOnly(TestAuthenticator.DEFAULT_RP_ID);

            // When
            int status = loginStatus(stranger);

            // Then
            assertThat(List.of(status, AuthTestSupport.failedLoginCount(admin.id()))).containsExactly(401, 0);
        }

        @Test
        @DisplayName("등록되지 않은 키는 401 login-failed에 unknownCredential 표시가 붙는다")
        void verify_unknownKey_marksUnknownCredential() {
            // Given
            admins.createSuperAdmin();
            TestAuthenticator stranger = new TestAuthenticator();
            stranger.createLocalOnly(TestAuthenticator.DEFAULT_RP_ID);
            AdminBrowser browser = admins.newBrowser();

            // When
            MockHttpServletResponse response = browser.login(stranger);
            JsonNode body = browser.json(response);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), body.path("code")
                    .asString(),
                    String.valueOf(body.path("unknownCredential")
                            .asBoolean())))
                    .containsExactly("401", "login-failed", "true");
        }

        @Test
        @DisplayName("등록된 키의 실패(틀린 서명, 일시 중지, 중지된 계정)는 표시 없는 같은 응답이라 계정의 상태를 구별할 수 없다")
        void verify_knownKeyFailures_returnSameResponseWithoutMark() throws Exception {
            // Given
            admins.createSuperAdmin();
            TestAdmin wrongKey = admins.createSuperAdmin();
            wrongKey.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            TestAdmin suspendedKey = admins.createSuperAdmin();
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_credential SET suspended_at = now() WHERE admin_user_id = :id")
                    .param("id", suspendedKey.id())
                    .update();
            TestAdmin disabled = admins.createSuperAdmin();
            accounts.suspend(disabled.id(), "퇴직");

            // When
            String wrongSignature = admins.newBrowser()
                    .login(wrongKey.authenticator())
                    .getContentAsString();
            String suspended = admins.newBrowser()
                    .login(suspendedKey.authenticator())
                    .getContentAsString();
            String disabledAccount = admins.newBrowser()
                    .login(disabled.authenticator())
                    .getContentAsString();

            // Then
            assertThat(List.of(suspended, disabledAccount, String.valueOf(wrongSignature.contains("login-failed")),
                    String.valueOf(wrongSignature.contains("unknownCredential")))).containsExactly(wrongSignature,
                            wrongSignature, "true", "false");
        }

        @Test
        @DisplayName("로그인 실패 응답에는 잠금 정책(5회, 30분)이 계정 상태와 관계없이 늘 같은 값으로 붙는다: 잠겼는지 드러나지 않는다")
        void verify_failure_carriesLockPolicyRegardlessOfState() throws Exception {
            // Given
            admins.createSuperAdmin();
            TestAdmin wrongKey = admins.createSuperAdmin();
            wrongKey.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            TestAdmin locked = admins.createSuperAdmin();
            locked.authenticator()
                    .signWith(TestAuthenticator.newKeyPair());
            for (int i = 0; i < 5; i++) {
                loginStatus(locked.authenticator());
            }
            locked.authenticator()
                    .signWith(null);

            // When
            AdminBrowser browser = admins.newBrowser();
            MockHttpServletResponse wrongSignature = browser.login(wrongKey.authenticator());
            String lockedBody = admins.newBrowser()
                    .login(locked.authenticator())
                    .getContentAsString();

            // Then
            JsonNode body = browser.json(wrongSignature);
            assertThat(List.of(String.valueOf(body.path("failureLimit")
                    .asInt()), String.valueOf(
                            body.path("lockMinutes")
                                    .asInt()),
                    String.valueOf(lockedBody.equals(wrongSignature.getContentAsString()))))
                    .containsExactly("5", "30", "true");
        }

        @Test
        @DisplayName("등록되지 않은 키로 재인증하면 표시 없는 403이다: unknownCredential은 로그인에만 붙는다")
        void reauth_unknownKey_hasNoMark() throws Exception {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin);
            TestAuthenticator stranger = new TestAuthenticator();
            stranger.createLocalOnly(TestAuthenticator.DEFAULT_RP_ID);

            // When
            MockHttpServletResponse response = browser.reauthenticate(stranger);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(response.getContentAsString()
                    .contains("unknownCredential")))).containsExactly("403", "false");
        }

        @Test
        @DisplayName("일시 중지한 패스키는 올바른 서명이어도 거부하고 실패 횟수에 넣지 않는다")
        void verify_suspendedCredential_rejectsWithoutCounting() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_credential SET suspended_at = now() WHERE admin_user_id = :id")
                    .param("id", admin.id())
                    .update();

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(status, AuthTestSupport.failedLoginCount(admin.id()))).containsExactly(401, 0);
        }

        @Test
        @DisplayName("중지된 계정의 패스키는 거부하고 실패 횟수에 넣지 않는다")
        void verify_disabledAccount_rejectsWithoutCounting() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admins.createSuperAdmin();
            accounts.suspend(admin.id(), "퇴직");

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(List.of(status, AuthTestSupport.failedLoginCount(admin.id()))).containsExactly(401, 0);
        }

        @Test
        @DisplayName("사용 기간이 지난 계정의 패스키는 거부한다")
        void verify_expiredAccount_rejects() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET expires_on = DATE '2025-12-31' WHERE id = :id")
                    .param("id", admin.id())
                    .update();

            // When
            int status = loginStatus(admin.authenticator());

            // Then
            assertThat(status).isEqualTo(401);
        }
    }

    @Nested
    @DisplayName("재인증 테스트")
    class ReauthTest {

        @Test
        @DisplayName("재인증 옵션은 로그인한 계정의 패스키만 허용한다")
        void options_loggedIn_allowsOnlyOwnPasskeys() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin);

            // When
            JsonNode allowed = browser.json(browser.post("/api/admin/auth/reauth/options"))
                    .get("publicKey")
                    .get("allowCredentials");

            // Then
            assertThat(List.of(String.valueOf(allowed.size()), allowed.get(0)
                    .get("id")
                    .asString())).containsExactly("1",
                            admin.authenticator()
                                    .latest()
                                    .idBase64());
        }

        @Test
        @DisplayName("다른 계정의 패스키로는 재인증할 수 없다(403)")
        void verify_otherUsersPasskey_rejects() {
            // Given
            TestAdmin kim = admins.createSuperAdmin();
            TestAdmin lee = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(kim);

            // When
            MockHttpServletResponse response = browser.reauthenticate(lee.authenticator());

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("다른 계정의 패스키로 재인증을 시도해도 로그인한 사용자는 바뀌지 않는다")
        void verify_otherUsersPasskey_keepsLoggedInUser() {
            // Given
            TestAdmin kim = admins.createSuperAdmin();
            TestAdmin lee = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(kim);
            browser.reauthenticate(lee.authenticator());

            // When
            JsonNode me = browser.json(browser.get("/api/admin/auth/me"));

            // Then
            assertThat(me.get("username")
                    .asString()).isEqualTo(kim.username());
        }

        @Test
        @DisplayName("다른 계정의 패스키로 재인증을 거듭 시도해도 그 계정은 잠기지 않고 실패 횟수도 오르지 않는다")
        void verify_otherUsersPasskeyRepeatedly_doesNotLockThatAccount() {
            // Given
            TestAdmin kim = admins.createSuperAdmin();
            TestAdmin lee = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(kim);

            // When
            for (int i = 0; i < 6; i++) {
                browser.reauthenticate(lee.authenticator());
            }

            // Then
            assertThat(List.of(String.valueOf(AuthTestSupport.failedLoginCount(lee.id())), String.valueOf(
                    AuthTestSupport.isLocked(lee.id())))).containsExactly("0", "false");
        }

        @Test
        @DisplayName("재인증 실패는 로그인한 계정에 센다")
        void verify_otherUsersPasskey_countsOnLoggedInAccount() {
            // Given
            TestAdmin kim = admins.createSuperAdmin();
            TestAdmin lee = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(kim);

            // When
            browser.reauthenticate(lee.authenticator());

            // Then
            assertThat(AuthTestSupport.failedLoginCount(kim.id())).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("내 패스키 관리 테스트")
    class MyPasskeysTest {

        @Test
        @DisplayName("패스키를 지우면 그 패스키로 로그인한 세션은 끝난다")
        void delete_otherPasskey_endsSessionsOfThatPasskey() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser pc = admins.login(admin)
                    .reauthenticate();
            TestAuthenticator phone = new TestAuthenticator();
            long phoneKeyId = addPasskey(pc, phone, "휴대폰");
            AdminBrowser phoneBrowser = admins.newBrowser();
            phoneBrowser.login(phone);

            // When
            pc.delete("/api/admin/me/passkeys/" + phoneKeyId);

            // Then
            assertThat(phoneBrowser.get("/api/admin/auth/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("패스키를 지워도 다른 패스키로 로그인한 세션은 유지된다")
        void delete_otherPasskey_keepsOtherSessions() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser pc = admins.login(admin)
                    .reauthenticate();
            long phoneKeyId = addPasskey(pc, new TestAuthenticator(), "휴대폰");

            // When
            int deleted = pc.delete("/api/admin/me/passkeys/" + phoneKeyId)
                    .getStatus();

            // Then
            assertThat(List.of(deleted, pc.get("/api/admin/auth/me")
                    .getStatus())).containsExactly(204, 200);
        }

        @Test
        @DisplayName("마지막 패스키는 지울 수 없다(409)")
        void delete_lastPasskey_returnsConflict() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            long onlyKeyId = AuthTestSupport.credentialIds(admin.id())
                    .get(0);

            // When
            MockHttpServletResponse response = browser.delete("/api/admin/me/passkeys/" + onlyKeyId);

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("하나뿐인 패스키는 일시 중지할 수 없다(409): 쓸 수 있는 패스키가 0개가 되지 않게 한다")
        void suspend_onlyPasskey_returnsConflict() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            long onlyKeyId = AuthTestSupport.credentialIds(admin.id())
                    .get(0);

            // When
            MockHttpServletResponse response = browser.post("/api/admin/me/passkeys/" + onlyKeyId + "/suspend");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("다른 패스키가 이미 일시 중지돼 있으면 남은 하나는 일시 중지할 수 없다(409)")
        void suspend_lastUsablePasskey_returnsConflict() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser pc = admins.login(admin)
                    .reauthenticate();
            long pcKeyId = AuthTestSupport.credentialIds(admin.id())
                    .get(0);
            long phoneKeyId = addPasskey(pc, new TestAuthenticator(), "휴대폰");
            pc.post("/api/admin/me/passkeys/" + phoneKeyId + "/suspend");

            // When
            MockHttpServletResponse response = pc.post("/api/admin/me/passkeys/" + pcKeyId + "/suspend");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("거부된 일시 중지는 지금 세션을 끝내지 않는다")
        void suspend_onlyPasskey_keepsSession() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            long onlyKeyId = AuthTestSupport.credentialIds(admin.id())
                    .get(0);

            // When
            browser.post("/api/admin/me/passkeys/" + onlyKeyId + "/suspend");

            // Then
            assertThat(browser.get("/api/admin/auth/me")
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("다른 계정의 패스키는 없는 것으로 답한다(404)")
        void delete_passkeyOfOtherAccount_returnsNotFound() {
            // Given
            TestAdmin other = admins.createSuperAdmin();
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.delete("/api/admin/me/passkeys/"
                    + AuthTestSupport.credentialIds(other.id())
                            .get(0));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }

        @Test
        @DisplayName("패스키를 일시 중지하면 그 패스키로 로그인한 세션이 끝나고 그 패스키로는 로그인할 수 없다")
        void suspend_otherPasskey_endsItsSessionsAndBlocksLogin() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser pc = admins.login(admin)
                    .reauthenticate();
            TestAuthenticator phone = new TestAuthenticator();
            long phoneKeyId = addPasskey(pc, phone, "휴대폰");
            AdminBrowser phoneBrowser = admins.newBrowser();
            phoneBrowser.login(phone);

            // When
            pc.post("/api/admin/me/passkeys/" + phoneKeyId + "/suspend");

            // Then
            assertThat(List.of(phoneBrowser.get("/api/admin/auth/me")
                    .getStatus(), loginStatus(phone))).containsExactly(401, 401);
        }

        @Test
        @DisplayName("일시 중지를 풀면 그 패스키로 다시 로그인된다")
        void resume_suspendedPasskey_allowsLoginAgain() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser pc = admins.login(admin)
                    .reauthenticate();
            TestAuthenticator phone = new TestAuthenticator();
            long phoneKeyId = addPasskey(pc, phone, "휴대폰");
            pc.post("/api/admin/me/passkeys/" + phoneKeyId + "/suspend");

            // When
            pc.post("/api/admin/me/passkeys/" + phoneKeyId + "/resume");

            // Then
            assertThat(loginStatus(phone)).isEqualTo(200);
        }

        @Test
        @DisplayName("계정당 패스키는 10개까지만 등록되고 11번째는 옵션 단계에서 거부된다(409)")
        void addOptions_whenTenAlreadyRegistered_returnsConflict() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            for (int i = 2; i <= 10; i++) {
                addPasskey(browser, new TestAuthenticator(), "키 " + i);
            }

            // When
            MockHttpServletResponse response = browser.post("/api/admin/me/passkeys/options");

            // Then
            assertThat(List.of(response.getStatus(), AuthTestSupport.credentialIds(admin.id())
                    .size())).containsExactly(409, 10);
        }

        @Test
        @DisplayName("패스키의 이름을 바꿀 수 있다")
        void rename_ownPasskey_changesName() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            long keyId = AuthTestSupport.credentialIds(admin.id())
                    .get(0);

            // When
            browser.patchJson("/api/admin/me/passkeys/" + keyId, "{\"name\":\"사무실 PC\"}");

            // Then
            assertThat(browser.json(browser.get("/api/admin/me/passkeys"))
                    .get(0)
                    .get("name")
                    .asString()).isEqualTo("사무실 PC");
        }
    }
}
