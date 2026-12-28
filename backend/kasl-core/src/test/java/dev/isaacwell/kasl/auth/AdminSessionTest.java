package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 관리자 세션: 비활동 15분과 최대 8시간의 자동 접속 차단, 로그아웃, 강제 종료. 세션은 실제 PostgreSQL의 Spring Session JDBC 저장소에 있다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminSessionTest {

    private static final String ME = "/api/admin/auth/me";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        clock.reset();
    }

    @Nested
    @DisplayName("비활동 만료 테스트")
    class IdleTimeoutTest {

        @Test
        @DisplayName("조회 요청만 이어지면 15분 뒤 세션이 끝난다(조회는 활동으로 세지 않는다)")
        void request_onlyReadsForFifteenMinutes_endsSession() {
            // Given
            AdminBrowser browser = admins.loginWith();
            List<Integer> statuses = new ArrayList<>();

            // When
            for (int i = 0; i < 3; i++) {
                clock.advance(Duration.ofMinutes(5));
                statuses.add(browser.get(ME)
                        .getStatus());
            }

            // Then
            assertThat(statuses).containsExactly(200, 200, 401);
        }

        @Test
        @DisplayName("활동 신호(keepalive)는 비활동 시간을 다시 센다")
        void request_keepaliveWithinFifteenMinutes_extendsSession() {
            // Given
            AdminBrowser browser = admins.loginWith();
            clock.advance(Duration.ofMinutes(10));
            browser.post("/api/admin/auth/keepalive");
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("상태를 바꾸는 요청(PUT)도 비활동 시간을 다시 센다")
        void request_changingRequestWithinFifteenMinutes_extendsSession() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW", "test:UPDATE");
            clock.advance(Duration.ofMinutes(10));
            browser.putJson("/api/admin/test/items/1", "{}");
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("만료된 세션은 활동 신호로 되살릴 수 없다")
        void request_keepaliveAfterExpiry_returnsUnauthorized() {
            // Given
            AdminBrowser browser = admins.loginWith();
            clock.advance(Duration.ofMinutes(15));

            // When
            MockHttpServletResponse response = browser.post("/api/admin/auth/keepalive");

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("비활동으로 끝난 세션의 쿠키가 남아 있어도 첫 시도에 다시 로그인한다: 낡은 CSRF 토큰만 한 번 다시 받는다")
        void relogin_afterExpiryWithOldCookie_succeedsOnFirstAttempt() {
            // Given
            AdminBrowser browser = admins.loginWith();
            clock.advance(Duration.ofMinutes(15));
            List<Integer> statuses = new ArrayList<>();

            // When
            MockHttpServletResponse options = browser.post("/api/admin/auth/login/options");
            statuses.add(options.getStatus());
            String verify = "{\"credential\":" + browser.admin()
                    .authenticator()
                    .get(browser.publicKey(options)) + "}";
            // 앞 세션의 토큰은 새 세션에서 통하지 않는다. 화면은 토큰을 다시 받아 같은 요청을 한 번 더 보낸다
            MockHttpServletResponse stale = browser.postJson("/api/admin/auth/login/verify", verify);
            statuses.add(stale.getStatus());
            browser.get("/api/public/csrf-token");
            statuses.add(browser.postJson("/api/admin/auth/login/verify", verify)
                    .getStatus());

            // Then
            assertThat(statuses).containsExactly(200, 403, 200);
            assertThat(browser.json(stale)
                    .get("code")
                    .asString()).isEqualTo("csrf");
        }

        @Test
        @DisplayName("비활동으로 끝난 세션으로 로그인 화면의 주소를 부르면 앞 세션은 저장소에서 지워진다")
        void request_publicEndpointAfterExpiry_removesSessionFromStore() {
            // Given
            AdminBrowser browser = admins.loginWith();
            clock.advance(Duration.ofMinutes(15));

            // When
            browser.post("/api/admin/auth/login/options");

            // Then
            assertThat(AuthTestSupport.sessionCount(browser.admin()
                    .id())).isZero();
        }

        @Test
        @DisplayName("비활동으로 끝난 세션은 저장소에서도 지워진다")
        void request_afterExpiry_removesSessionFromStore() {
            // Given
            AdminBrowser browser = admins.loginWith();
            clock.advance(Duration.ofMinutes(15));

            // When
            browser.get(ME);

            // Then
            assertThat(AuthTestSupport.sessionCount(browser.admin()
                    .id())).isZero();
        }
    }

    @Nested
    @DisplayName("최대 유지 시간 테스트")
    class MaxLifetimeTest {

        @Test
        @DisplayName("활동이 이어져도 로그인한 지 8시간이 되면 세션이 끝난다")
        void request_activeForEightHours_endsSession() {
            // Given
            AdminBrowser browser = admins.loginWith();
            int lastKeepalive = 0;
            for (int i = 0; i < 47; i++) {
                clock.advance(Duration.ofMinutes(10));
                lastKeepalive = browser.post("/api/admin/auth/keepalive")
                        .getStatus();
            }
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = browser.post("/api/admin/auth/keepalive");

            // Then
            assertThat(List.of(lastKeepalive, response.getStatus())).containsExactly(200, 401);
        }
    }

    @Nested
    @DisplayName("다시 로그인(이어 가기) 테스트")
    class ReloginTest {

        @Test
        @DisplayName("로그인한 상태에서 다시 로그인하면 세션 ID가 바뀐다")
        void relogin_sameAccount_changesSessionId() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String before = browser.sessionCookie();

            // When
            browser.login(browser.admin());

            // Then
            assertThat(browser.sessionCookie()).isNotNull()
                    .isNotEqualTo(before);
        }

        @Test
        @DisplayName("다시 로그인하면 CSRF 토큰도 바뀐다")
        void relogin_sameAccount_rotatesCsrfToken() {
            // Given
            AdminBrowser browser = admins.loginWith();
            String before = browser.csrfToken();

            // When
            browser.login(browser.admin());

            // Then
            assertThat(browser.csrfToken()).isNotNull()
                    .isNotEqualTo(before);
        }

        @Test
        @DisplayName("다시 로그인하면 앞 세션은 저장소에서 지워져 그 계정의 세션은 하나만 남는다")
        void relogin_sameAccount_removesPreviousSession() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            browser.login(browser.admin());

            // Then
            assertThat(AuthTestSupport.sessionCount(browser.admin()
                    .id())).isEqualTo(1);
        }

        @Test
        @DisplayName("다시 로그인하면 최대 8시간을 처음부터 다시 센다")
        void relogin_beforeMaxLifetime_extendsSession() {
            // Given
            AdminBrowser browser = admins.loginWith();
            for (int i = 0; i < 47; i++) {
                clock.advance(Duration.ofMinutes(10));
                browser.post("/api/admin/auth/keepalive");
            }
            browser.login(browser.admin());
            clock.advance(Duration.ofMinutes(10));
            browser.post("/api/admin/auth/keepalive");
            clock.advance(Duration.ofMinutes(10));

            // When
            MockHttpServletResponse response = browser.post("/api/admin/auth/keepalive");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("다시 로그인한 응답의 세션 시각은 지금부터 8시간 뒤에 끝난다고 알린다")
        void relogin_sameAccount_returnsRenewedLoginTime() {
            // Given
            AdminBrowser browser = admins.loginWith();
            for (int i = 0; i < 42; i++) {
                clock.advance(Duration.ofMinutes(10));
                browser.post("/api/admin/auth/keepalive");
            }

            // When
            MockHttpServletResponse response = browser.login(browser.admin());

            // Then
            assertThat(browser.json(response)
                    .get("session")
                    .get("maxExpiresAt")
                    .asString()).isEqualTo(clock.instant()
                            .plus(Duration.ofHours(8))
                            .toString());
        }

        @Test
        @DisplayName("다시 로그인하면 앞 세션의 재인증은 이어지지 않는다")
        void relogin_afterReauth_clearsReauth() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.login(browser.admin());

            // Then
            assertThat(browser.json(response)
                    .get("session")
                    .get("reauthValidUntil")
                    .isNull()).isTrue();
        }

        @Test
        @DisplayName("로그인한 브라우저에서 다른 계정으로 로그인하면 그 계정이 현재 사용자가 된다")
        void relogin_otherAccount_switchesCurrentAdmin() {
            // Given
            AdminBrowser browser = admins.loginWith();
            TestAdmin other = admins.createSuperAdmin();

            // When
            browser.login(other);

            // Then
            assertThat(browser.json(browser.get(ME))
                    .get("username")
                    .asString()).isEqualTo(other.username());
        }

        @Test
        @DisplayName("다른 계정으로 로그인하면 앞 계정의 세션은 저장소에 남지 않는다")
        void relogin_otherAccount_removesPreviousAccountSession() {
            // Given
            AdminBrowser browser = admins.loginWith();
            long previous = browser.admin()
                    .id();
            TestAdmin other = admins.createSuperAdmin();

            // When
            browser.login(other);

            // Then
            assertThat(AuthTestSupport.sessionCount(previous)).isZero();
        }

        @Test
        @DisplayName("다른 계정으로 로그인해도 앞 계정의 재인증은 이어지지 않는다")
        void relogin_otherAccountAfterReauth_requiresReauthAgain() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            TestAdmin other = admins.createSuperAdmin();

            // When
            browser.login(other);

            // Then
            assertThat(browser.json(browser.get(ME))
                    .get("session")
                    .get("reauthValidUntil")
                    .isNull()).isTrue();
        }
    }

    @Nested
    @DisplayName("로그아웃 테스트")
    class LogoutTest {

        @Test
        @DisplayName("로그아웃하면 그 세션으로는 더 부를 수 없다")
        void logout_loggedIn_endsSession() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            int status = browser.post("/api/admin/auth/logout")
                    .getStatus();

            // Then
            assertThat(List.of(status, AuthTestSupport.sessionCount(browser.admin()
                    .id()))).containsExactly(204, 0);
        }

        @Test
        @DisplayName("로그아웃은 감사 로그에 남는다")
        void logout_loggedIn_recordsAudit() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            browser.post("/api/admin/auth/logout");

            // Then
            assertThat(AuthTestSupport.auditCount(AuthAuditAction.LOGOUT)).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("세션 강제 종료 테스트")
    class TerminationTest {

        @Test
        @DisplayName("세션 행이 남아 있어도 그 세션을 만든 패스키가 지워졌으면 로그인하지 않은 것으로 본다")
        void me_sessionWhoseCredentialWasDeleted_isUnauthorized() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin);
            // 패스키를 지우는 순간 진행 중이던 로그인이 뒤늦게 만든 세션을 흉내 낸다: 세션 행은 그대로 두고 패스키만 지운다.
            AuthTestSupport.db()
                    .sql("DELETE FROM kasl.admin_credential WHERE admin_user_id = :id")
                    .param("id", admin.id())
                    .update();
            int sessionsBefore = AuthTestSupport.sessionCount(admin.id());

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(List.of(sessionsBefore, response.getStatus())).containsExactly(1, 401);
        }

        @Test
        @DisplayName("세션 행이 남아 있어도 그 세션을 만든 패스키가 일시 중지됐으면 로그인하지 않은 것으로 본다")
        void me_sessionWhoseCredentialWasSuspended_isUnauthorized() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin);
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_credential SET suspended_at = now() WHERE admin_user_id = :id")
                    .param("id", admin.id())
                    .update();
            int sessionsBefore = AuthTestSupport.sessionCount(admin.id());

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(List.of(sessionsBefore, response.getStatus())).containsExactly(1, 401);
        }

        @Test
        @DisplayName("계정의 역할을 바꾸면 그 계정의 세션이 모두 끝난다")
        void changeRole_loggedInAccount_endsItsSessions() {
            // Given
            TestAdmin admin = admins.createAdmin("test:VIEW");
            AdminBrowser first = admins.login(admin);
            AdminBrowser second = admins.login(admin);
            long otherRoleId = roles.create("다른 역할", null, Set.of(), "테스트")
                    .id();

            // When
            accounts.changeRole(admin.id(), otherRoleId, "담당 업무 변경");

            // Then
            assertThat(List.of(first.get(ME)
                    .getStatus(),
                    second.get(ME)
                            .getStatus()))
                    .containsExactly(401, 401);
        }

        @Test
        @DisplayName("역할의 권한을 바꾸면 그 역할을 가진 계정의 세션이 끝나고 다른 역할의 세션은 유지된다")
        void updateRole_permissionsChanged_endsSessionsOfThatRoleOnly() {
            // Given
            AdminBrowser affected = admins.loginWith("test:VIEW", "test:UPDATE");
            AdminBrowser unaffected = admins.loginWith("test:VIEW");
            AdminRole role = roles.get(affected.admin()
                    .roleId());

            // When
            roles.update(role.id(), role.name(), null, Set.of(AdminPermission.parse("test:VIEW")), "권한 축소");

            // Then
            assertThat(List.of(affected.get(ME)
                    .getStatus(),
                    unaffected.get(ME)
                            .getStatus()))
                    .containsExactly(401, 200);
        }

        @Test
        @DisplayName("계정을 중지하면 그 계정의 세션이 모두 끝난다")
        void suspend_loggedInAccount_endsItsSessions() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            accounts.suspend(browser.admin()
                    .id(), "퇴직");

            // Then
            assertThat(browser.get(ME)
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("전체 로그아웃은 지금 세션만 남기고 내 다른 세션을 끝낸다")
        void terminateOthers_multipleSessions_keepsOnlyCurrent() {
            // Given
            TestAdmin admin = admins.createAdmin();
            AdminBrowser other = admins.login(admin);
            AdminBrowser current = admins.login(admin)
                    .reauthenticate();

            // When
            current.post("/api/admin/me/sessions/terminate-others");

            // Then
            assertThat(List.of(current.get(ME)
                    .getStatus(),
                    other.get(ME)
                            .getStatus()))
                    .containsExactly(200, 401);
        }

        @Test
        @DisplayName("다른 계정의 세션은 내 전체 로그아웃에 영향을 받지 않는다")
        void terminateOthers_otherAccountsSession_isKept() {
            // Given
            AdminBrowser someoneElse = admins.loginWith();
            AdminBrowser current = admins.loginWith()
                    .reauthenticate();

            // When
            current.post("/api/admin/me/sessions/terminate-others");

            // Then
            assertThat(someoneElse.get(ME)
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("사용 기간이 지난 계정의 세션은 다음 요청에서 끝난다")
        void request_accountExpiredWhileLoggedIn_endsSession() {
            // Given
            AdminBrowser browser = admins.loginWith();
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET expires_on = DATE '2025-12-31' WHERE id = :id")
                    .param("id", browser.admin()
                            .id())
                    .update();

            // When
            MockHttpServletResponse response = browser.get(ME);

            // Then
            assertThat(response.getStatus()).isEqualTo(401);
        }
    }
}
