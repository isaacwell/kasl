package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;

import dev.isaacwell.kasl.auth.internal.AdminAuthentication;
import dev.isaacwell.kasl.auth.internal.AuthAuditAction;
import dev.isaacwell.kasl.core.ConflictException;
import dev.isaacwell.kasl.core.FieldMessage;
import dev.isaacwell.kasl.core.ForbiddenException;
import dev.isaacwell.kasl.core.InvalidInputException;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 계정 관리의 서비스 계층: 초대, 보호 규칙, 사유 필수, 중지·재개, 역할 변경, 재설정 링크.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AdminAccountsTest {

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

    @AfterEach
    void clearActor() {
        SecurityContextHolder.clearContext();
    }

    /** 이 스레드의 작업을 그 관리자가 한 것으로 만든다(화면에서 요청한 것과 같은 상태). */
    private static void actAs(TestAdmin admin) {
        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new AdminAuthentication(admin.id(), admin.username()));
        SecurityContextHolder.setContext(context);
    }

    private AdminAccountDraft createDraft(String username) {
        return new AdminAccountDraft(username, "홍길동", username + "@example.org", roles.superAdminRole()
                .id(), null);
    }

    @Nested
    @DisplayName("invite 테스트")
    class InviteTest {

        @Test
        @DisplayName("계정을 설정 대기 상태로 만들고 관리자 주소의 설정 화면으로 가는 링크를 돌려준다")
        void invite_validDraft_createsPendingAccountWithSetupLink() {
            // Given
            AdminAccountDraft draft = createDraft("gildong");

            // When
            AdminLink link = accounts.invite(draft, "홍보팀 입사");

            // Then
            assertThat(List.of(AuthTestSupport.accountStatus(link.adminUserId()), link.url(), link.expiresAt()
                    .toString())).containsExactly("PENDING", "https://www.example.org/kasl-admin/setup#" + link.token(),
                            "2026-01-03T00:00:00Z");
        }

        @Test
        @DisplayName("DB에는 토큰 원문이 아니라 SHA-256 해시만 저장한다")
        void invite_validDraft_storesOnlyTokenHash() throws Exception {
            // Given
            AdminAccountDraft draft = createDraft("gildong");

            // When
            AdminLink link = accounts.invite(draft, "홍보팀 입사");

            // Then
            byte[] stored = AuthTestSupport.db()
                    .sql("SELECT token_hash FROM kasl.admin_token WHERE admin_user_id = :id")
                    .param("id", link.adminUserId())
                    .query(byte[].class)
                    .single();
            assertThat(stored).isEqualTo(MessageDigest.getInstance("SHA-256")
                    .digest(link.token()
                            .getBytes(StandardCharsets.UTF_8)));
        }

        @Test
        @DisplayName("사유가 없으면 계정을 만들지 않는다")
        void invite_blankReason_rejects() {
            // Given
            AdminAccountDraft draft = createDraft("gildong");

            // When & Then
            assertThatThrownBy(() -> accounts.invite(draft, "  ")).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("표시 이름이나 주석이 붙어 실제 받는 사람이 입력과 달라지는 이메일로는 만들 수 없다")
        void invite_emailWithDisplayName_rejects() {
            // Given
            AdminAccountDraft draft = new AdminAccountDraft("gildong", "홍길동", "1<victim@example.org>",
                    roles.superAdminRole()
                            .id(),
                    null);

            // When & Then
            assertThatThrownBy(() -> accounts.invite(draft, "입사")).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("이메일의 도메인은 소문자로 바꿔 저장한다")
        void invite_mixedCaseDomain_storesLowerCaseDomain() {
            // Given
            AdminAccountDraft draft = new AdminAccountDraft("gildong", "홍길동", "Gildong@Example.ORG",
                    roles.superAdminRole()
                            .id(),
                    null);

            // When
            AdminLink link = accounts.invite(draft, "입사");

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT email FROM kasl.admin_user WHERE id = :id")
                    .param("id", link.adminUserId())
                    .query(String.class)
                    .single()).isEqualTo("Gildong@example.org");
        }

        @Test
        @DisplayName("이미 있는 아이디로는 만들 수 없다")
        void invite_duplicateUsername_rejects() {
            // Given
            accounts.invite(createDraft("gildong"), "입사");

            // When & Then
            assertThatThrownBy(() -> accounts.invite(createDraft("Gildong"), "입사"))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("부여한 역할과 사유가 감사 로그에 남고 토큰과 링크는 남지 않는다")
        void invite_validDraft_recordsRoleAndReasonWithoutToken() {
            // Given
            AdminAccountDraft draft = createDraft("gildong");

            // When
            AdminLink link = accounts.invite(draft, "홍보팀 입사");

            // Then
            String detail = AuthTestSupport.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'auth.account.create'")
                    .query(String.class)
                    .single();
            assertThat(detail).contains("홍보팀 입사", AdminRoles.SUPER_ADMIN_NAME)
                    .doesNotContain(link.token());
        }

        @Test
        @DisplayName("초대 링크를 다시 발급하면 이전 링크는 쓸 수 없다")
        void reissueInvite_pendingAccount_revokesPreviousLink() {
            // Given
            AdminLink first = accounts.invite(createDraft("gildong"), "입사");
            accounts.reissueInvite(first.adminUserId(), "메일을 받지 못함");

            // When
            int status = admins.newBrowser()
                    .setUp(first.token(), new TestAuthenticator(), "키");

            // Then
            assertThat(status).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("suspend 테스트")
    class SuspendTest {

        @Test
        @DisplayName("자기 자신은 중지할 수 없다")
        void suspend_self_rejects() {
            // Given
            TestAdmin me = admins.createSuperAdmin();
            admins.createSuperAdmin();
            actAs(me);

            // When & Then
            assertThatThrownBy(() -> accounts.suspend(me.id(), "실수")).isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("마지막 최고관리자는 중지할 수 없다")
        void suspend_lastSuperAdmin_rejects() {
            // Given
            TestAdmin only = admins.createSuperAdmin();
            admins.createAdmin("test:VIEW");

            // When & Then
            assertThatThrownBy(() -> accounts.suspend(only.id(), "퇴직")).isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("다른 최고관리자가 중지 상태뿐이면 남은 한 명은 마지막 최고관리자다")
        void suspend_onlyOtherSuperAdminIsDisabled_rejects() {
            // Given
            TestAdmin first = admins.createSuperAdmin();
            TestAdmin second = admins.createSuperAdmin();
            accounts.suspend(second.id(), "퇴직");

            // When & Then
            assertThatThrownBy(() -> accounts.suspend(first.id(), "퇴직")).isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("사유가 없으면 중지하지 않는다")
        void suspend_blankReason_rejects() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When & Then
            assertThatThrownBy(() -> accounts.suspend(editor.id(), "")).isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("중지는 감사 로그에 변경 전후 상태, 사유와 함께 남는다")
        void suspend_activeAccount_recordsBeforeAfterAndReason() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When
            accounts.suspend(editor.id(), "퇴직");

            // Then
            assertThat(List.of(AuthTestSupport.auditDetails(AuthAuditAction.ACCOUNT_SUSPEND, "before"),
                    AuthTestSupport.auditDetails(AuthAuditAction.ACCOUNT_SUSPEND, "after"),
                    AuthTestSupport.auditDetails(AuthAuditAction.ACCOUNT_SUSPEND, "reason")))
                    .containsExactly(List.of("ACTIVE"), List.of("DISABLED"), List.of("퇴직"));
        }

        @Test
        @DisplayName("중지한 계정을 재개하면 등록한 패스키로 다시 로그인된다")
        void resume_disabledAccountWithPasskey_allowsLoginAgain() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            accounts.suspend(editor.id(), "휴직");

            // When
            accounts.resume(editor.id(), "복직");

            // Then
            assertThat(admins.newBrowser()
                    .login(editor)
                    .getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("changeRole 테스트")
    class ChangeRoleTest {

        @Test
        @DisplayName("자기 역할은 바꿀 수 없다")
        void changeRole_self_rejects() {
            // Given
            TestAdmin me = admins.createSuperAdmin();
            admins.createSuperAdmin();
            long otherRoleId = roles.create("편집자", null, Set.of(), "테스트")
                    .id();
            actAs(me);

            // When & Then
            assertThatThrownBy(() -> accounts.changeRole(me.id(), otherRoleId, "실수"))
                    .isInstanceOf(ForbiddenException.class);
        }

        @Test
        @DisplayName("마지막 최고관리자는 다른 역할로 바꿀 수 없다")
        void changeRole_lastSuperAdmin_rejects() {
            // Given
            TestAdmin only = admins.createSuperAdmin();
            long otherRoleId = roles.create("편집자", null, Set.of(), "테스트")
                    .id();

            // When & Then
            assertThatThrownBy(() -> accounts.changeRole(only.id(), otherRoleId, "강등"))
                    .isInstanceOf(ConflictException.class);
        }

        @Test
        @DisplayName("사유가 없으면 역할을 바꾸지 않는다")
        void changeRole_blankReason_rejects() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            long otherRoleId = roles.create("편집자", null, Set.of(), "테스트")
                    .id();

            // When & Then
            assertThatThrownBy(() -> accounts.changeRole(editor.id(), otherRoleId, " "))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("역할 변경은 감사 로그에 변경 전후 역할과 사유와 함께 남는다")
        void changeRole_otherAccount_recordsBeforeAfterAndReason() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            long otherRoleId = roles.create("편집자", null, Set.of(), "테스트")
                    .id();

            // When
            accounts.changeRole(editor.id(), otherRoleId, "담당 업무 변경");

            // Then
            String detail = AuthTestSupport.db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'auth.account.role-change'")
                    .query(String.class)
                    .single();
            assertThat(detail).contains("\"before\"", "\"after\"", "편집자", "담당 업무 변경");
        }
    }

    @Nested
    @DisplayName("issueResetLink 테스트")
    class IssueResetLinkTest {

        @Test
        @DisplayName("재설정 링크를 발급하는 즉시 기존 패스키가 지워지고 계정이 설정 대기 상태가 된다")
        void issueResetLink_activeAccount_removesPasskeysAndReturnsToPending() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When
            accounts.issueResetLink(editor.id(), "기기 분실");

            // Then
            assertThat(List.of(AuthTestSupport.accountStatus(editor.id()), String.valueOf(
                    AuthTestSupport.credentialIds(editor.id())
                            .size())))
                    .containsExactly("PENDING", "0");
        }

        @Test
        @DisplayName("재설정 링크를 발급하는 즉시 그 계정의 세션이 끝난다")
        void issueResetLink_loggedInAccount_endsItsSessions() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");

            // When
            accounts.issueResetLink(browser.admin()
                    .id(), "계정 탈취 의심");

            // Then
            assertThat(browser.get("/api/admin/auth/me")
                    .getStatus()).isEqualTo(401);
        }

        @Test
        @DisplayName("재설정 링크로 새 패스키를 등록하면 그 패스키로 로그인된다")
        void issueResetLink_thenSetUp_allowsLoginWithNewPasskey() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            AdminLink link = accounts.issueResetLink(editor.id(), "기기 분실");
            TestAuthenticator replacement = new TestAuthenticator();
            admins.newBrowser()
                    .setUp(link.token(), replacement, "새 휴대폰");

            // When
            int status = admins.newBrowser()
                    .login(replacement)
                    .getStatus();

            // Then
            assertThat(status).isEqualTo(200);
        }

        @Test
        @DisplayName("재설정 링크로 설정을 마쳐도 이메일 확인은 끝난 것으로 보지 않는다")
        void issueResetLink_thenSetUp_doesNotVerifyEmail() {
            // Given
            AdminLink invite = accounts.invite(createDraft("gildong"), "입사");
            AdminLink reset = accounts.issueResetLink(invite.adminUserId(), "초대 메일 분실");

            // When
            admins.newBrowser()
                    .setUp(reset.token(), new TestAuthenticator(), "키");

            // Then
            assertThat(accounts.get(invite.adminUserId())
                    .emailVerified()).isFalse();
        }

        @Test
        @DisplayName("사유가 없으면 발급을 거부한다")
        void issueResetLink_blankReason_rejects() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When & Then
            assertThatThrownBy(() -> accounts.issueResetLink(editor.id(), ""))
                    .isInstanceOf(InvalidInputException.class);
        }

        @Test
        @DisplayName("사유가 없어 거부된 발급은 기존 패스키를 건드리지 않는다")
        void issueResetLink_blankReason_keepsPasskeys() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When
            try {
                accounts.issueResetLink(editor.id(), "");
            } catch (InvalidInputException e) {
                // 거부되는 것은 위 테스트가 확인한다.
            }

            // Then
            assertThat(AuthTestSupport.credentialIds(editor.id())).hasSize(1);
        }
    }

    @Nested
    @DisplayName("terminateSessions 테스트")
    class TerminateSessionsTest {

        @Test
        @DisplayName("그 계정의 세션을 모두 끝내고 끝낸 수를 돌려준다")
        void terminateSessions_twoSessions_endsBoth() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");
            admins.login(editor);
            admins.login(editor);

            // When
            int ended = accounts.terminateSessions(editor.id(), "공용 PC에 로그인한 채 퇴근");

            // Then
            assertThat(List.of(ended, AuthTestSupport.sessionCount(editor.id()))).containsExactly(2, 0);
        }
    }

    @Nested
    @DisplayName("사용 기한 테스트")
    class ExpiryTest {

        /** 테스트 시계의 오늘(한국 시간). */
        private static final LocalDate TODAY = LocalDate.of(2026, 1, 1);

        private long createEditorRole() {
            return roles.create("편집자", null, Set.of(AdminPermission.parse("test:VIEW")), "테스트")
                    .id();
        }

        private AdminAccountDraft createDraftUntil(long roleId, LocalDate expiresOn) {
            return new AdminAccountDraft("gildong", "홍길동", "gildong@example.org", roleId, expiresOn);
        }

        /** 오늘까지 쓰는 계정을 초대하고 이틀을 보낸다. 사용 기한이 지난 계정이 된다. */
        private long createExpiredAccount() {
            long id = accounts.invite(createDraftUntil(createEditorRole(), TODAY), "단기 업무")
                    .adminUserId();
            clock.advance(Duration.ofDays(2));
            return id;
        }

        private static List<String> fieldAndKey(Throwable thrown) {
            FieldMessage message = ((InvalidInputException) thrown).fieldMessages()
                    .getFirst();
            return List.of(message.field(), message.messageKey());
        }

        @Test
        @DisplayName("지난 날짜를 사용 기한으로 계정을 만들 수 없다")
        void invite_pastExpiry_rejects() {
            // Given
            AdminAccountDraft draft = createDraftUntil(createEditorRole(), TODAY.minusDays(1));

            // When
            Throwable thrown = catchThrowable(() -> accounts.invite(draft, "단기 업무"));

            // Then
            assertThat(fieldAndKey(thrown)).containsExactly("expiresOn", "kasl.auth.error.expires-past");
        }

        @Test
        @DisplayName("오늘(한국 시간)까지 쓰는 계정은 만들 수 있다")
        void invite_expiryToday_isAccepted() {
            // Given
            AdminAccountDraft draft = createDraftUntil(createEditorRole(), TODAY);

            // When
            AdminLink link = accounts.invite(draft, "단기 업무");

            // Then
            assertThat(accounts.get(link.adminUserId())
                    .expiresOn()).isEqualTo(TODAY);
        }

        @Test
        @DisplayName("사용 기한을 지난 날짜로 변경할 수 없다")
        void update_pastExpiry_rejects() {
            // Given
            TestAdmin editor = admins.createAdmin("test:VIEW");

            // When
            Throwable thrown = catchThrowable(() -> accounts.update(editor.id(), "홍길동",
                    AuthTestSupport.emailOf(editor), TODAY.minusDays(1), "기한 변경"));

            // Then
            assertThat(fieldAndKey(thrown)).containsExactly("expiresOn", "kasl.auth.error.expires-past");
        }

        @Test
        @DisplayName("이미 기한이 지난 계정도 기한을 그대로 두면 이름을 고칠 수 있다")
        void update_expiredAccountKeepingExpiry_changesName() {
            // Given
            long id = createExpiredAccount();

            // When
            AdminAccount updated = accounts.update(id, "새 이름", "gildong@example.org", TODAY, "개명");

            // Then
            assertThat(updated.displayName()).isEqualTo("새 이름");
        }

        @Test
        @DisplayName("최고관리자 계정은 사용 기한을 정해 만들 수 없다")
        void invite_superAdminWithExpiry_rejects() {
            // Given
            AdminAccountDraft draft = createDraftUntil(roles.superAdminRole()
                    .id(), TODAY.plusDays(30));

            // When
            Throwable thrown = catchThrowable(() -> accounts.invite(draft, "외주"));

            // Then
            assertThat(fieldAndKey(thrown)).containsExactly("expiresOn", "kasl.auth.error.expires-super-admin");
        }

        @Test
        @DisplayName("최고관리자 계정에는 사용 기한을 정할 수 없어 마지막 최고관리자가 기한으로 잠기지 않는다")
        void update_superAdminWithExpiry_rejects() {
            // Given
            TestAdmin only = admins.createSuperAdmin();

            // When
            Throwable thrown = catchThrowable(() -> accounts.update(only.id(), "관리자",
                    AuthTestSupport.emailOf(only), TODAY.plusDays(1), "기한 변경"));

            // Then
            assertThat(fieldAndKey(thrown)).containsExactly("expiresOn", "kasl.auth.error.expires-super-admin");
        }

        @Test
        @DisplayName("사용 기한이 있는 계정은 최고관리자로 변경할 수 없다")
        void changeRole_toSuperAdminWithExpiry_rejects() {
            // Given
            long id = accounts.invite(createDraftUntil(createEditorRole(), TODAY.plusDays(30)), "단기 업무")
                    .adminUserId();
            long superAdminRoleId = roles.superAdminRole()
                    .id();

            // When & Then
            assertThatThrownBy(() -> accounts.changeRole(id, superAdminRoleId, "승격"))
                    .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.messageKey())
                            .isEqualTo("kasl.auth.error.expires-role"));
        }

        @Test
        @DisplayName("사용 기한을 없애면 최고관리자로 변경할 수 있다")
        void changeRole_toSuperAdminAfterClearingExpiry_isAccepted() {
            // Given
            long id = accounts.invite(createDraftUntil(createEditorRole(), TODAY.plusDays(30)), "단기 업무")
                    .adminUserId();
            accounts.update(id, "홍길동", "gildong@example.org", null, "기한 없앰");

            // When
            AdminAccount changed = accounts.changeRole(id, roles.superAdminRole()
                    .id(), "승격");

            // Then
            assertThat(changed.superAdmin()).isTrue();
        }

        @Test
        @DisplayName("기한이 지난 계정에는 쓸 수 없는 초대 링크를 다시 보내지 않는다")
        void reissueInvite_expiredAccount_rejects() {
            // Given
            long id = createExpiredAccount();

            // When & Then
            assertThatThrownBy(() -> accounts.reissueInvite(id, "메일을 받지 못함"))
                    .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.messageKey())
                            .isEqualTo("kasl.auth.error.account-expired"));
        }

        @Test
        @DisplayName("기한이 지난 계정에는 재설정 링크를 발급하지 않는다(쓸 수 없는 링크만 나가고 패스키가 지워진다)")
        void issueResetLink_expiredAccount_rejects() {
            // Given
            long id = createExpiredAccount();

            // When & Then
            assertThatThrownBy(() -> accounts.issueResetLink(id, "기기 분실"))
                    .isInstanceOfSatisfying(ConflictException.class, e -> assertThat(e.messageKey())
                            .isEqualTo("kasl.auth.error.account-expired"));
        }
    }

    @Nested
    @DisplayName("자기 계정의 재설정 링크 테스트")
    class SelfResetTest {

        @Test
        @DisplayName("자기 계정에는 재설정 링크를 발급할 수 없다")
        void issueResetLink_self_rejects() {
            // Given
            TestAdmin me = admins.createSuperAdmin();
            actAs(me);

            // When & Then
            assertThatThrownBy(() -> accounts.issueResetLink(me.id(), "실수"))
                    .isInstanceOfSatisfying(ForbiddenException.class, e -> assertThat(e.messageKey())
                            .isEqualTo("kasl.auth.error.self-reset"));
        }

        @Test
        @DisplayName("거부된 자기 재설정은 패스키를 지우지 않아 그대로 로그인할 수 있다")
        void issueResetLink_self_keepsPasskey() {
            // Given
            TestAdmin me = admins.createSuperAdmin();
            actAs(me);

            // When
            assertThatThrownBy(() -> accounts.issueResetLink(me.id(), "실수")).isInstanceOf(ForbiddenException.class);

            // Then
            assertThat(admins.newBrowser()
                    .login(me)
                    .getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("다른 최고관리자의 재설정 링크는 발급할 수 있다")
        void issueResetLink_otherSuperAdmin_isIssued() {
            // Given
            TestAdmin me = admins.createSuperAdmin();
            TestAdmin other = admins.createSuperAdmin();
            actAs(me);

            // When
            AdminLink link = accounts.issueResetLink(other.id(), "기기 분실");

            // Then
            assertThat(link.kind()).isEqualTo(AdminTokenKind.RESET);
        }
    }
}
