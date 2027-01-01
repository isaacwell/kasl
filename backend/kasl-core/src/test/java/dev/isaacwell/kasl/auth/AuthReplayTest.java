package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.internal.AdminSessions;
import dev.isaacwell.kasl.auth.internal.AuthReplayHandlers;
import dev.isaacwell.kasl.auth.internal.AuthSupport;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRecord;
import dev.isaacwell.kasl.replay.ReplayReport;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.replay.ReplayStatus;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.FileSystemUtils;
import org.junit.jupiter.api.AfterAll;
import java.nio.file.Path;
import java.io.IOException;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 복원 뒤 다시 적용 ({@code docs/recipes/README.md} "다시 적용 기록"): 계정과 권한을 닫는 변경이 기록으로 남고, 그 변경이 없던 때로 되돌아간 DB에 처리기가 다시 적용하는지
 * 확인한다.
 *
 * <p>
 * 실제 기록 파일을 쓰고 읽는다. "복원된 DB"는 변경을 SQL로 되돌려 흉내 낸다. 기록 폴더는 테스트 실행마다 새로 만든다. 테스트마다 시계를 다른 날로 옮겨, 앞 테스트가 남긴 기록이 다시 적용 범위에
 * 들지 않게 한다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.replay.dir=build/tmp/auth-replay/${random.uuid}")
class AuthReplayTest {

    private static final AtomicInteger DAY = new AtomicInteger();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private AdminRoles roles;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private AuthReplayHandlers handlers;

    @Autowired
    private TransactionTemplate transaction;

    @Autowired
    private MutableClock clock;

    private Instant since = MutableClock.INITIAL;

    /** 이 클래스의 앱이 쓴 다시 적용 기록 폴더를 지운다(설정의 {@code random.uuid} 아래라 실행마다 쌓인다). */
    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/auth-replay"));
    }

    @BeforeEach
    void cleanUp() {
        AuthTestSupport.cleanUp();
        since = MutableClock.INITIAL.plus(Duration.ofDays(DAY.incrementAndGet()));
        clock.set(since);
    }

    private ReplayReport replay() {
        return replayRunner.run(new ReplayOptions(since, false, Set.of()));
    }

    private static void restore(String sql, long id) {
        AuthTestSupport.db()
                .sql(sql)
                .param("id", id)
                .update();
    }

    /** 백업을 흉내 낸다: 지금의 패스키 행을 따로 떠 둔다. */
    private static void saveCredentials() {
        AuthTestSupport.db()
                .sql("DROP TABLE IF EXISTS site.saved_credential")
                .update();
        AuthTestSupport.db()
                .sql("CREATE TABLE site.saved_credential AS SELECT * FROM kasl.admin_credential")
                .update();
    }

    /** 복원을 흉내 낸다: 떠 둔 패스키 행 가운데 지워진 것을 되살린다. */
    private static void restoreSavedCredentials() {
        AuthTestSupport.db()
                .sql("""
                        INSERT INTO kasl.admin_credential OVERRIDING SYSTEM VALUE
                        SELECT * FROM site.saved_credential s
                         WHERE NOT EXISTS (SELECT FROM kasl.admin_credential c WHERE c.id = s.id)
                        """)
                .update();
        AuthTestSupport.db()
                .sql("DROP TABLE site.saved_credential")
                .update();
    }

    /** 로그인하고 재인증까지 한 브라우저에서 패스키를 하나 더 등록한다. */
    private static long addPasskey(AdminBrowser browser, TestAuthenticator authenticator) {
        MockHttpServletResponse options = browser.post("/api/admin/me/passkeys/options");
        MockHttpServletResponse registered = browser.postJson("/api/admin/me/passkeys/register",
                "{\"name\":\"휴대폰\",\"credential\":" + authenticator.create(browser.publicKey(options)) + "}");
        return browser.json(registered)
                .get("id")
                .asLong();
    }

    @Nested
    @DisplayName("계정 다시 적용 테스트")
    class AccountReplayTest {

        @Test
        @DisplayName("백업 뒤에 중지한 계정이 복원으로 되살아나면 다시 중지한다")
        void replay_accountSuspendedAfterBackup_suspendsAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            accounts.suspend(editor.id(), "퇴직");
            restore("UPDATE kasl.admin_user SET status = 'ACTIVE' WHERE id = :id", editor.id());

            // When
            replay();

            // Then
            assertThat(AuthTestSupport.accountStatus(editor.id())).isEqualTo("DISABLED");
        }

        @Test
        @DisplayName("다시 중지할 때 복원 뒤에 생긴 그 계정의 세션도 끝낸다")
        void replay_accountSuspendedAfterBackup_endsItsSessions() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            accounts.suspend(editor.id(), "퇴직");
            restore("UPDATE kasl.admin_user SET status = 'ACTIVE' WHERE id = :id", editor.id());
            AdminBrowser browser = admins.login(editor);

            // When
            replay();

            // Then
            assertThat(browser.get("/api/admin/auth/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("이미 정지된 계정이어도 복원으로 되살아난 세션을 끝내고, 끝낸 것이 있으므로 적용으로 보고한다")
        void replay_alreadySuspendedWithSession_endsSessionAsApplied() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            accounts.suspend(editor.id(), "퇴직");
            AuthTestSupport.db()
                    .sql("""
                            INSERT INTO kasl.spring_session (primary_id, session_id, creation_time, last_access_time,
                                    max_inactive_interval, expiry_time, principal_name)
                            VALUES ('restored', 'restored', 0, 0, 1800, 0, :name)
                            """)
                    .param("name", AdminSessions.principalName(editor.id()))
                    .update();

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(AuthTestSupport.sessionCount(editor.id()), report.count(ReplayStatus.APPLIED)))
                    .containsExactly(0, 1L);
        }

        @Test
        @DisplayName("백업 뒤에 바꾼 역할이 복원으로 옛 역할로 돌아가면 다시 바꾼다")
        void replay_roleChangedAfterBackup_changesAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW", "test:UPDATE");
            long narrowRoleId = roles.create("조회만", null, Set.of(AdminPermission.parse("test:VIEW")), "신설")
                    .id();
            accounts.changeRole(editor.id(), narrowRoleId, "업무 축소");
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET admin_role_id = :roleId WHERE id = :id")
                    .param("roleId", editor.roleId())
                    .param("id", editor.id())
                    .update();

            // When
            replay();

            // Then
            assertThat(accounts.get(editor.id())
                    .roleId()).isEqualTo(narrowRoleId);
        }

        @Test
        @DisplayName("백업에 사용 기한이 남아 있던 계정을 최고관리자로 다시 바꾸면 기한을 없앤다(최고관리자가 기한으로 잠기지 않는다)")
        void replay_roleChangedToSuperAdmin_clearsRestoredExpiry() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            accounts.changeRole(editor.id(), roles.superAdminRole()
                    .id(), "승격");
            restore("UPDATE kasl.admin_user SET expires_on = DATE '2026-01-31', admin_role_id = " + editor.roleId()
                    + " WHERE id = :id", editor.id());

            // When
            replay();

            // Then
            AdminAccount account = accounts.get(editor.id());
            assertThat(account.superAdmin()).isTrue();
            assertThat(account.expiresOn()).isNull();
        }

        @Test
        @DisplayName("바꿀 역할이 복원된 DB에 없으면 옛 역할로 두지 않고 계정을 중지한다(더 닫힌 쪽)")
        void replay_roleChangeToMissingRole_suspendsAccount() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW", "test:UPDATE");
            long newRoleId = roles.create("백업 뒤에 만든 역할", null, Set.of(), "신설")
                    .id();
            accounts.changeRole(editor.id(), newRoleId, "업무 변경");
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET admin_role_id = :roleId WHERE id = :id")
                    .param("roleId", editor.roleId())
                    .param("id", editor.id())
                    .update();
            restore("DELETE FROM kasl.admin_role WHERE id = :id", newRoleId);

            // When
            ReplayReport report = replay();

            // Then
            assertThat(List.of(AuthTestSupport.accountStatus(editor.id()), String.valueOf(report.count(
                    ReplayStatus.APPLIED_CLOSED)))).containsExactly("DISABLED", "1");
        }

        @Test
        @DisplayName("백업 뒤에 재설정 링크를 발급해 무효로 한 패스키가 복원으로 되살아나면 다시 무효로 한다")
        void replay_resetLinkIssuedAfterBackup_removesPasskeysAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            saveCredentials();
            accounts.issueResetLink(editor.id(), "계정 탈취 의심");
            restoreSavedCredentials();

            // When
            replay();

            // Then
            assertThat(AuthTestSupport.credentialIds(editor.id())).isEmpty();
        }
    }

    @Nested
    @DisplayName("사용 기한 다시 적용 테스트")
    class ExpiryReplayTest {

        private AdminAccount changeExpiry(long id, @Nullable LocalDate expiresOn) {
            return accounts.update(id, "홍길동", "gildong-0199@example.org", expiresOn, "기한 변경");
        }

        private LocalDate day(int days) {
            return KstTime.today(clock)
                    .plusDays(days);
        }

        private void restoreExpiry(long id, @Nullable LocalDate expiresOn) {
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET expires_on = CAST(:day AS date) WHERE id = :id")
                    .param("day", expiresOn == null ? null : expiresOn.toString(), Types.VARCHAR)
                    .param("id", id)
                    .update();
        }

        @Test
        @DisplayName("백업 뒤에 당긴 사용 기한이 복원으로 늦춰지면 다시 당긴다")
        void replay_expiryShortenedAfterBackup_shortensAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            restoreExpiry(editor.id(), day(60));
            changeExpiry(editor.id(), day(3));
            restoreExpiry(editor.id(), day(60));

            // When
            replay();

            // Then
            assertThat(accounts.get(editor.id())
                    .expiresOn()).isEqualTo(day(3));
        }

        @Test
        @DisplayName("백업 뒤에 새로 정한 사용 기한이 복원으로 없어지면 다시 정한다")
        void replay_expirySetAfterBackup_setsAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            changeExpiry(editor.id(), day(3));
            restoreExpiry(editor.id(), null);

            // When
            replay();

            // Then
            assertThat(accounts.get(editor.id())
                    .expiresOn()).isEqualTo(day(3));
        }

        @Test
        @DisplayName("사용 기한을 늦추거나 없앤 변경은 기록하지 않는다(여는 쪽은 다시 적용하지 않는다)")
        void replay_expiryExtendedOrRemoved_isNotRecorded() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            restoreExpiry(editor.id(), day(3));
            changeExpiry(editor.id(), day(60));
            changeExpiry(editor.id(), null);

            // When
            ReplayReport report = replay();

            // Then
            assertThat(report.outcomes()).isEmpty();
        }

        @Test
        @DisplayName("복원된 기한이 기록보다 이르면 그대로 둔다")
        void replay_restoredExpiryIsEarlier_isKept() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            changeExpiry(editor.id(), day(30));
            restoreExpiry(editor.id(), day(3));

            // When
            replay();

            // Then
            assertThat(accounts.get(editor.id())
                    .expiresOn()).isEqualTo(day(3));
        }

        @Test
        @DisplayName("기한을 읽을 수 없는 기록이면 계정을 중지한다(더 닫힌 쪽)")
        void replay_unreadableExpiry_suspendsAccount() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            ReplayRecord record = new ReplayRecord(clock.instant(), "app-test", 1, AuthSupport.REPLAY_ACCOUNT_EXPIRY,
                    ReplayTarget.of(AuthSupport.TARGET_ADMIN, editor.id()), "tx-1", Map.of("expires_on", "날짜 아님"));

            // When
            transaction.executeWithoutResult(status -> handlers.accountExpiry()
                    .apply(record));

            // Then
            assertThat(AuthTestSupport.accountStatus(editor.id())).isEqualTo("DISABLED");
        }

        @Test
        @DisplayName("지금 최고관리자인 계정에는 기한을 다시 정하지 않는다(최고관리자는 기한을 갖지 않는다)")
        void replay_accountIsSuperAdmin_isSkipped() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            changeExpiry(editor.id(), day(3));
            restoreExpiry(editor.id(), null);
            restore("UPDATE kasl.admin_user SET admin_role_id = " + roles.superAdminRole()
                    .id() + " WHERE id = :id", editor.id());

            // When
            replay();

            // Then
            assertThat(accounts.get(editor.id())
                    .expiresOn()).isNull();
        }
    }

    @Nested
    @DisplayName("역할 다시 적용 테스트")
    class RoleReplayTest {

        @Test
        @DisplayName("백업 뒤에 뺀 권한이 복원으로 되살아나면 다시 뺀다")
        void replay_permissionRevokedAfterBackup_revokesAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW", "test:DELETE");
            AdminRole role = roles.get(editor.roleId());
            roles.update(role.id(), role.name(), null, Set.of(AdminPermission.parse("test:VIEW")), "삭제 권한 회수");
            AuthTestSupport.db()
                    .sql("""
                            INSERT INTO kasl.admin_role_permission (admin_role_id, menu_key, action)
                            VALUES (:roleId, 'test', 'DELETE')
                            """)
                    .param("roleId", role.id())
                    .update();

            // When
            replay();

            // Then
            assertThat(roles.get(role.id())
                    .permissions()).extracting(AdminPermission::toString)
                    .containsExactly("test:VIEW");
        }

        @Test
        @DisplayName("권한을 더한 변경은 기록하지 않으므로 다시 적용하지도 않는다")
        void replay_permissionGrantedAfterBackup_isNotReplayed() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            AdminRole role = roles.get(editor.roleId());
            roles.update(role.id(), role.name(), null,
                    Set.of(AdminPermission.parse("test:VIEW"), AdminPermission.parse("test:DELETE")), "삭제 권한 부여");

            // When
            ReplayReport report = replay();

            // Then
            assertThat(report.outcomes()).isEmpty();
        }
    }

    @Nested
    @DisplayName("패스키 다시 적용 테스트")
    class CredentialReplayTest {

        @Test
        @DisplayName("백업 뒤에 일시 중지한 패스키가 복원으로 풀려 있으면 다시 일시 중지한다")
        void replay_passkeySuspendedAfterBackup_suspendsAgain() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            TestAuthenticator phone = new TestAuthenticator();
            long phoneKeyId = addPasskey(browser, phone);
            browser.post("/api/admin/me/passkeys/" + phoneKeyId + "/suspend");
            restore("UPDATE kasl.admin_credential SET suspended_at = NULL WHERE id = :id", phoneKeyId);

            // When
            replay();

            // Then
            assertThat(admins.newBrowser()
                    .login(phone)
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("백업 뒤에 지운 패스키가 복원으로 되살아나면 다시 지운다")
        void replay_passkeyDeletedAfterBackup_deletesAgain() {
            // Given
            TestAdmin admin = admins.createSuperAdmin();
            AdminBrowser browser = admins.login(admin)
                    .reauthenticate();
            TestAuthenticator phone = new TestAuthenticator();
            long phoneKeyId = addPasskey(browser, phone);
            saveCredentials();
            browser.delete("/api/admin/me/passkeys/" + phoneKeyId);
            restoreSavedCredentials();

            // When
            replay();

            // Then
            assertThat(AuthTestSupport.credentialIds(admin.id())).doesNotContain(phoneKeyId);
        }
    }

    @Nested
    @DisplayName("토큰과 복구 코드 다시 적용 테스트")
    class TokenAndRecoveryCodeReplayTest {

        @Test
        @DisplayName("백업 뒤에 취소한 링크가 복원으로 되살아나면 다시 취소한다")
        void replay_linksRevokedAfterBackup_revokesAgain() {
            // Given
            AdminLink link = admins.invite(roles.superAdminRole()
                    .id());
            accounts.revokeLinks(link.adminUserId(), "잘못 보냄");
            restore("UPDATE kasl.admin_token SET revoked_at = NULL WHERE admin_user_id = :id", link.adminUserId());

            // When
            replay();

            // Then
            assertThat(admins.newBrowser()
                    .setUp(link.token(), new TestAuthenticator(), "키")).isEqualTo(404);
        }

        @Test
        @DisplayName("백업 뒤에 다시 발급해 무효가 된 복구 코드가 복원으로 되살아나면 다시 무효로 한다")
        void replay_recoveryCodesRegeneratedAfterBackup_invalidatesRestoredCodes() {
            // Given
            TestAdmin admin = admins.createAdmin();
            AuthTestSupport.db()
                    .sql("DROP TABLE IF EXISTS site.saved_code")
                    .update();
            AuthTestSupport.db()
                    .sql("CREATE TABLE site.saved_code AS SELECT * FROM kasl.admin_recovery_code")
                    .update();
            AuthTestSupport.regenerateRecoveryCodes(admins.login(admin));
            AuthTestSupport.db()
                    .sql("DELETE FROM kasl.admin_recovery_code")
                    .update();
            AuthTestSupport.db()
                    .sql("INSERT INTO kasl.admin_recovery_code OVERRIDING SYSTEM VALUE SELECT * FROM site.saved_code")
                    .update();
            AuthTestSupport.db()
                    .sql("DROP TABLE site.saved_code")
                    .update();

            // When
            replay();

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT count(*) FROM kasl.admin_recovery_code WHERE admin_user_id = :id")
                    .param("id", admin.id())
                    .query(Integer.class)
                    .single()).isZero();
        }
    }
}
