package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 보안 알림 메일이 사건마다 정해진 사람에게 가는지 확인한다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminSecurityMailTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AdminAccounts accounts;

    @Autowired
    private MailOutbox outbox;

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

    private static void clearOutbox() {
        AuthTestSupport.db()
                .sql("DELETE FROM kasl.mail_outbox")
                .update();
    }

    @Nested
    @DisplayName("패스키 알림 테스트")
    class PasskeyNoticeTest {

        @Test
        @DisplayName("패스키를 지우면 본인에게만 알린다")
        void delete_passkey_notifiesSelf() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();
            MockHttpServletResponse options = browser.post("/api/admin/me/passkeys/options");
            TestAuthenticator second = new TestAuthenticator();
            long added = browser.json(browser.postJson("/api/admin/me/passkeys/register",
                    "{\"name\":\"두 번째\",\"credential\":" + second.create(browser.publicKey(options)) + "}"))
                    .get("id")
                    .asLong();
            clearOutbox();

            // When
            browser.delete("/api/admin/me/passkeys/" + added);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.passkey-deleted"))
                    .containsExactly(AuthTestSupport.emailOf(browser.admin()));
        }

        @Test
        @DisplayName("서명 횟수가 되감긴 패스키(복제 의심)의 로그인을 막으면 본인에게 알린다")
        void login_signCountRegressed_notifiesSelf() {
            // Given
            TestAdmin admin = admins.createAdmin();
            admins.newBrowser()
                    .login(admin);
            admins.newBrowser()
                    .login(admin);
            admin.authenticator()
                    .latest()
                    .signCount(0);

            // When
            admins.newBrowser()
                    .login(admin);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.passkey-anomaly"))
                    .containsExactly(AuthTestSupport.emailOf(admin));
        }

        @Test
        @DisplayName("복구 코드를 다시 발급하면 본인에게 알린다")
        void regenerate_recoveryCodes_notifiesSelf() {
            // Given
            AdminBrowser browser = admins.loginWith();

            // When
            AuthTestSupport.regenerateRecoveryCodes(browser);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.recovery-codes-regenerated"))
                    .containsExactly(AuthTestSupport.emailOf(browser.admin()));
        }
    }

    @Nested
    @DisplayName("로그인 알림 테스트")
    class LoginNoticeTest {

        @Test
        @DisplayName("실패가 쌓여 계정이 잠기면 본인에게 알린다")
        void login_lockedAfterFailures_notifiesSelf() {
            // Given
            TestAdmin admin = admins.createAdmin();
            admin.authenticator()
                    .userVerified(false);

            // When
            for (int attempt = 0; attempt < 5; attempt++) {
                admins.newBrowser()
                        .login(admin.authenticator());
            }

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.account-locked"))
                    .containsExactly(AuthTestSupport.emailOf(admin));
        }

        @Test
        @DisplayName("전에 쓰지 않던 IP에서 로그인하면 본인에게 알린다")
        void login_fromNewIp_notifiesSelf() {
            // Given
            TestAdmin admin = admins.createAdmin();
            admins.newBrowser()
                    .remoteAddress("203.0.113.10")
                    .login(admin);

            // When
            admins.newBrowser()
                    .remoteAddress("198.51.100.20")
                    .login(admin);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.new-ip-login"))
                    .containsExactly(AuthTestSupport.emailOf(admin));
        }

        @Test
        @DisplayName("같은 IP에서 다시 로그인하면 알리지 않는다")
        void login_fromKnownIp_doesNotNotify() {
            // Given
            TestAdmin admin = admins.createAdmin();
            admins.newBrowser()
                    .remoteAddress("203.0.113.10")
                    .login(admin);

            // When
            admins.newBrowser()
                    .remoteAddress("203.0.113.10")
                    .login(admin);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.new-ip-login")).isEmpty();
        }

        @Test
        @DisplayName("계정의 첫 로그인은 비교할 IP가 없으므로 알리지 않는다")
        void login_firstEver_doesNotNotify() {
            // Given
            TestAdmin admin = admins.createAdmin();

            // When
            admins.newBrowser()
                    .remoteAddress("203.0.113.10")
                    .login(admin);

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.new-ip-login")).isEmpty();
        }
    }

    @Nested
    @DisplayName("계정 관리 알림 테스트")
    class AccountNoticeTest {

        @Test
        @DisplayName("재설정 링크를 발급하면 본인에게 알린다")
        void issueResetLink_notifiesSelf() {
            // Given
            TestAdmin target = admins.createAdmin();

            // When
            accounts.issueResetLink(target.id(), "기기 분실");

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.reset-link-issued"))
                    .containsExactly(AuthTestSupport.emailOf(target));
        }

        @Test
        @DisplayName("재설정 링크를 발급하면(서버 명령 포함) 최고관리자 전체에도 알린다")
        void issueResetLink_notifiesAllSuperAdmins() {
            // Given
            TestAdmin first = admins.createSuperAdmin();
            TestAdmin second = admins.createSuperAdmin();
            TestAdmin target = admins.createAdmin();

            // When
            accounts.issueResetLink(target.id(), "기기 분실");

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.reset-link-issued-admins"))
                    .containsExactlyInAnyOrder(AuthTestSupport.emailOf(first), AuthTestSupport.emailOf(second));
        }

        @Test
        @DisplayName("최고관리자 자신의 계정이 재설정되면 최고관리자 전체 알림에서 본인은 빠진다(본인 알림을 따로 받는다)")
        void issueResetLink_forSuperAdmin_excludesSelfFromAdminNotice() {
            // Given
            TestAdmin other = admins.createSuperAdmin();
            TestAdmin target = admins.createSuperAdmin();

            // When
            accounts.issueResetLink(target.id(), "기기 분실");

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.reset-link-issued-admins"))
                    .containsExactly(AuthTestSupport.emailOf(other));
        }

        @Test
        @DisplayName("역할이 바뀌면 본인에게만 알린다")
        void changeRole_notifiesSelfOnly() {
            // Given
            admins.createSuperAdmin();
            TestAdmin target = admins.createAdmin();
            TestAdmin another = admins.createAdmin();
            clearOutbox();

            // When
            accounts.changeRole(target.id(), another.roleId(), "업무 변경");

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT kind || ' ' || recipient FROM kasl.mail_outbox ORDER BY id")
                    .query(String.class)
                    .list()).containsExactly("admin.role-changed " + AuthTestSupport.emailOf(target));
        }

        @Test
        @DisplayName("계정을 중지하면 본인과 최고관리자 전체에 알린다")
        void suspend_notifiesSelfAndAllSuperAdmins() {
            // Given
            TestAdmin superAdmin = admins.createSuperAdmin();
            TestAdmin target = admins.createAdmin();
            clearOutbox();

            // When
            accounts.suspend(target.id(), "퇴사");

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT kind || ' ' || recipient FROM kasl.mail_outbox ORDER BY id")
                    .query(String.class)
                    .list()).containsExactly("admin.account-suspended " + AuthTestSupport.emailOf(target),
                            "admin.account-suspended-admins " + AuthTestSupport.emailOf(superAdmin));
        }

        @Test
        @DisplayName("이메일을 확인하지 않은 주소로는 알림을 보내지 않는다")
        void suspend_unverifiedEmail_isNotNotified() {
            // Given
            TestAdmin target = admins.createAdmin();
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET email_verified_at = NULL WHERE id = :id")
                    .param("id", target.id())
                    .update();
            clearOutbox();

            // When
            accounts.suspend(target.id(), "퇴사");

            // Then
            assertThat(AuthTestSupport.outboxRecipients("admin.account-suspended")).isEmpty();
        }
    }

    @Nested
    @DisplayName("알림 메일 내용 테스트")
    class NoticeContentTest {

        @Test
        @DisplayName("알림 메일에는 링크가 없고 본인이 아니면 알리라는 안내가 있다")
        void notice_hasNoLinkAndTellsToReport() {
            // Given
            TestAdmin target = admins.createAdmin();
            clearOutbox();
            accounts.suspend(target.id(), "퇴사");

            // When
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(AuthTestSupport.emailOf(target))
                    .text()).contains("본인이 했거나 부탁한 일이 아니면 다른 관리자나 운영 담당자에게 바로 알리세요.")
                    .doesNotContain("http");
        }
    }
}
