package dev.isaacwell.kasl.auth;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.test.TestAuthenticator;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import org.jspecify.annotations.Nullable;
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
 * 계정 관리 API: 최고관리자 전용, 재인증, 사유 필수, 동시 수정 409, 초대·재설정 링크 메일.
 */
@KaslIntegrationTest(classes = TestApplication.class)
@ExtendWith(OutputCaptureExtension.class)
class AdminAccountApiTest {

    private static final String ACCOUNTS = "/api/admin/accounts";

    @Autowired
    private AdminTestClient admins;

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

    private AdminBrowser createSuperAdminBrowser() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private String createAccountBody(String username, String reason) {
        return "{\"username\":\"" + username + "\",\"displayName\":\"홍길동\",\"email\":\"" + username
                + "@example.org\",\"roleId\":" + roles.superAdminRole()
                        .id()
                + ",\"reason\":\"" + reason + "\"}";
    }

    private static long versionOf(AdminBrowser browser, long id) {
        return browser.json(browser.get(ACCOUNTS + "/" + id))
                .get("version")
                .asLong();
    }

    @Nested
    @DisplayName("권한 테스트")
    class AccessTest {

        @Test
        @DisplayName("최고관리자가 아니면 재인증을 해도 계정 목록을 볼 수 없다")
        void list_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith()
                    .reauthenticate();

            // When
            MockHttpServletResponse response = browser.get(ACCOUNTS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("최고관리자도 재인증하지 않으면 reauth-required로 거부한다")
        void list_superAdminWithoutReauth_requiresReauth() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            MockHttpServletResponse response = browser.get(ACCOUNTS);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("code")
                    .asString())).containsExactly("403", "reauth-required");
        }

        @Test
        @DisplayName("사유 없이 계정을 만들려고 하면 400이다")
        void create_withoutReason_isBadRequest() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS, createAccountBody("gildong", " "));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("사유 없이 계정을 중지하려고 하면 400이다")
        void suspend_withoutReason_isBadRequest() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS + "/" + target.id() + "/suspend", "{}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("검색어가 아이디에 든 계정만 쪽 모양으로 돌려준다")
        void list_withQuery_returnsMatchingPage() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            browser.postJson(ACCOUNTS, createAccountBody("findme-one", "테스트"));

            // When
            JsonNode page = browser.json(browser.get(ACCOUNTS + "?q=findme&page=1&size=10"));

            // Then
            assertThat(List.of(page.get("totalItems")
                    .asString(),
                    page.get("items")
                            .get(0)
                            .get("username")
                            .asString()))
                    .containsExactly("1", "findme-one");
        }
    }

    @Nested
    @DisplayName("activeSuperAdminCount 테스트")
    class ActiveSuperAdminCountTest {

        @Test
        @DisplayName("사용 중인 최고관리자만 센다: 초대만 받은 계정과 중지한 계정은 세지 않는다")
        void count_pendingAndDisabled_areNotCounted() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            browser.postJson(ACCOUNTS, createAccountBody("pending-super", "테스트"));
            TestAdmin other = admins.createSuperAdmin();
            browser.postJson(ACCOUNTS + "/" + other.id() + "/suspend", "{\"reason\":\"퇴직\"}");
            long before = browser.json(browser.get(ACCOUNTS + "/super-admins/active-count"))
                    .get("count")
                    .asLong();
            admins.createSuperAdmin();

            // When
            long after = browser.json(browser.get(ACCOUNTS + "/super-admins/active-count"))
                    .get("count")
                    .asLong();

            // Then
            assertThat(List.of(before, after)).containsExactly(1L, 2L);
        }
    }

    @Nested
    @DisplayName("create 테스트")
    class CreateTest {

        @Test
        @DisplayName("계정을 만들면 그 이메일로 초대 링크를 보내고 발송 결과를 SENT로 남긴다")
        void create_validRequest_sendsInviteToThatEmail() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("linkMailStatus")
                    .asString(),
                    mails.lastTo("gildong@example.org")
                            .text()
                            .contains("/kasl-admin/setup#")
                                    ? "link"
                                    : "no-link"))
                    .containsExactly("201", "SENT", "link");
        }

        @Test
        @DisplayName("초대 메일의 링크로 패스키를 등록하면 복구 코드 10개를 한 번 돌려준다")
        void create_invitedUserSetsUp_receivesTenRecoveryCodes() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));
            String token = mails.tokenOf(mails.lastTo("gildong@example.org"));

            // When
            AdminBrowser invited = admins.newBrowser();
            MockHttpServletResponse response = invited.setUpResponse(token, new TestAuthenticator(), "내 휴대폰");

            // Then
            assertThat(invited.json(response)
                    .get("recoveryCodes")).hasSize(10)
                    .allSatisfy(code -> assertThat(code.asString())
                            .matches("[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}"));
        }

        @Test
        @DisplayName("초대 링크 메일의 본문, 토큰, 받는 사람 주소는 발송 대기 테이블에 남지 않는다")
        void create_validRequest_doesNotStoreLinkMail() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));

            // Then
            String token = mails.tokenOf(mails.lastTo("gildong@example.org"));
            assertThat(AuthTestSupport.outboxDump()).contains("admin.invite|")
                    .doesNotContain(token, "/setup#", "gildong@example.org");
        }

        @Test
        @DisplayName("초대 메일은 보낸 관리자와 초대받을 일이 없을 때 할 일을 적고, 요청한 적 없는 사람에게 \"방금 요청하지 않았다면\"이라고 하지 않는다")
        void create_validRequest_mailTellsWhoSentIt() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));

            // Then
            assertThat(mails.lastTo("gildong@example.org")
                    .text()).contains("보낸 관리자: " + displayNameOf(browser), "보낸 시각: ", "관리자로 초대받을 일이 없다면")
                    .doesNotContain("방금 요청하지 않았다면", "요청한 시각");
        }

        @Test
        @DisplayName("재설정 메일은 보낸 관리자와 부탁한 적이 없을 때 할 일을 적는다")
        void issueResetLink_validRequest_mailTellsWhoSentIt() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();

            // When
            browser.postJson(ACCOUNTS + "/" + target.id() + "/reset-link", "{\"reason\":\"기기 분실\"}");

            // Then
            assertThat(mails.lastTo(AuthTestSupport.emailOf(target))
                    .text()).contains("보낸 관리자: " + displayNameOf(browser), "보낸 시각: ", "재설정을 부탁한 적이 없다면")
                    .doesNotContain("방금 요청하지 않았다면", "요청한 시각");
        }

        private static String displayNameOf(AdminBrowser browser) {
            return AuthTestSupport.db()
                    .sql("SELECT display_name FROM kasl.admin_user WHERE id = :id")
                    .param("id", browser.admin()
                            .id())
                    .query(String.class)
                    .single();
        }

        @Test
        @DisplayName("초대 링크의 토큰은 로그와 응답에 나오지 않는다")
        void create_validRequest_doesNotLogOrReturnToken(CapturedOutput output) throws Exception {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));

            // Then
            String token = mails.tokenOf(mails.lastTo("gildong@example.org"));
            assertThat(output.getAll() + response.getContentAsString()).doesNotContain(token);
        }

        @Test
        @DisplayName("초대 메일을 보내지 못하면 발송 실패로 남기고 링크의 토큰을 버린다")
        void create_mailFails_marksFailedAndRevokesToken() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            mails.failing(true);

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));

            // Then
            long id = browser.json(response)
                    .get("id")
                    .asLong();
            assertThat(List.of(browser.json(response)
                    .get("linkMailStatus")
                    .asString(),
                    String.valueOf(AuthTestSupport.db()
                            .sql("SELECT count(*) FROM kasl.admin_token WHERE admin_user_id = :id AND revoked_at IS NULL")
                            .param("id", id)
                            .query(Integer.class)
                            .single())))
                    .containsExactly("FAILED", "0");
        }

        @Test
        @DisplayName("초대 메일 발송 실패는 감사 로그에 남는다")
        void create_mailFails_recordsAudit() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            mails.failing(true);

            // When
            browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사"));

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT detail->>'kind' FROM kasl_audit.audit_log WHERE action = 'mail.send.failure'")
                    .query(String.class)
                    .list()).containsExactly("admin.invite");
        }
    }

    @Nested
    @DisplayName("resendInvite 테스트")
    class ResendInviteTest {

        @Test
        @DisplayName("발송에 실패한 초대는 다시 보내기로 새 링크를 보낼 수 있다")
        void resendInvite_afterFailure_sendsNewLink() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            mails.failing(true);
            long id = browser.json(browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사")))
                    .get("id")
                    .asLong();
            mails.failing(false);

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS + "/" + id + "/invite/resend",
                    "{\"reason\":\"메일 장애 복구\"}");

            // Then
            String token = mails.tokenOf(mails.lastTo("gildong@example.org"));
            assertThat(List.of(browser.json(response)
                    .get("linkMailStatus")
                    .asString(),
                    String.valueOf(admins.newBrowser()
                            .setUp(token, new TestAuthenticator(), "내 휴대폰"))))
                    .containsExactly("SENT", "200");
        }
    }

    @Nested
    @DisplayName("issueResetLink 테스트")
    class IssueResetLinkTest {

        @Test
        @DisplayName("재설정 링크는 응답에 싣지 않고 그 계정의 이메일로 보낸다")
        void issueResetLink_validRequest_mailsLinkToAccount() throws Exception {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS + "/" + target.id() + "/reset-link",
                    "{\"reason\":\"기기 분실\"}");

            // Then
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(target)));
            assertThat(response.getContentAsString()).contains("\"status\":\"PENDING\"")
                    .doesNotContain(token);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("화면이 읽은 버전이 지금과 다르면 409로 거부한다")
        void update_staleVersion_isConflict() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();
            long stale = versionOf(browser, target.id()) - 1;

            // When
            MockHttpServletResponse response = browser.patchJson(ACCOUNTS + "/" + target.id(),
                    "{\"displayName\":\"새 이름\",\"email\":\"" + AuthTestSupport.emailOf(target) + "\",\"version\":"
                            + stale + ",\"reason\":\"개명\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("지금 버전을 보내면 표시 이름을 고친다")
        void update_currentVersion_changesDisplayName() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();
            long version = versionOf(browser, target.id());

            // When
            MockHttpServletResponse response = browser.patchJson(ACCOUNTS + "/" + target.id(),
                    "{\"displayName\":\"새 이름\",\"email\":\"" + AuthTestSupport.emailOf(target) + "\",\"version\":"
                            + version + ",\"reason\":\"개명\"}");

            // Then
            assertThat(browser.json(response)
                    .get("displayName")
                    .asString()).isEqualTo("새 이름");
        }

        @Test
        @DisplayName("이메일을 고치면 새 주소로 확인 메일을 보낸다")
        void update_emailChanged_sendsVerificationToNewAddress() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();
            long version = versionOf(browser, target.id());

            // When
            browser.patchJson(ACCOUNTS + "/" + target.id(),
                    "{\"displayName\":\"홍길동\",\"email\":\"moved@example.net\",\"version\":" + version
                            + ",\"reason\":\"주소 변경\"}");

            // Then
            assertThat(mails.lastTo("moved@example.net")
                    .text()).contains("/kasl-admin/verify-email#");
        }

        private MockHttpServletResponse changeEmail(AdminBrowser browser, long id, String email) {
            return browser.patchJson(ACCOUNTS + "/" + id, "{\"displayName\":\"홍길동\",\"email\":\"" + email
                    + "\",\"version\":" + versionOf(browser, id) + ",\"reason\":\"주소를 잘못 적음\"}");
        }

        private long invite(AdminBrowser browser) {
            return browser.json(browser.postJson(ACCOUNTS, createAccountBody("gildong", "홍보팀 입사")))
                    .get("id")
                    .asLong();
        }

        private int setUpStatus(String token) {
            return admins.newBrowser()
                    .setUp(token, new TestAuthenticator(), "내 휴대폰");
        }

        @Test
        @DisplayName("초대를 기다리는 계정의 이메일을 고치면 옛 주소로 보낸 초대 링크는 쓸 수 없고 새 주소로 초대가 다시 간다")
        void update_pendingAccountEmailChanged_revokesOldInviteAndSendsNew() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = invite(browser);
            String oldToken = mails.tokenOf(mails.lastTo("gildong@example.org"));

            // When
            MockHttpServletResponse response = changeEmail(browser, id, "moved@example.net");

            // Then
            String newMail = mails.lastTo("moved@example.net")
                    .text();
            String newToken = mails.tokenOf(mails.lastTo("moved@example.net"));
            assertThat(newMail).contains("/kasl-admin/setup#")
                    .doesNotContain("/verify-email#");
            assertThat(List.of(String.valueOf(response.getStatus()), browser.json(response)
                    .get("linkMailStatus")
                    .asString(), String.valueOf(setUpStatus(oldToken)), String.valueOf(setUpStatus(newToken))))
                    .containsExactly("200", "SENT", "404", "200");
        }

        @Test
        @DisplayName("재설정 링크가 나가 있는 계정의 이메일을 고치면 그 링크는 쓸 수 없고 링크를 다시 보내지 않는다")
        void update_resetLinkSentAndEmailChanged_revokesLinkOnly() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();
            admins.login(target);
            browser.postJson(ACCOUNTS + "/" + target.id() + "/reset-link", "{\"reason\":\"기기 분실\"}");
            String token = mails.tokenOf(mails.lastTo(AuthTestSupport.emailOf(target)));

            // When
            changeEmail(browser, target.id(), "moved@example.net");

            // Then
            assertThat(setUpStatus(token)).isEqualTo(404);
            assertThat(mails.lastTo("moved@example.net")
                    .text()).contains("/kasl-admin/verify-email#")
                    .doesNotContain("/setup#");
        }

        @Test
        @DisplayName("이메일을 고치지 않은 저장은 나가 있는 초대 링크를 건드리지 않는다")
        void update_emailUnchanged_keepsInvite() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = invite(browser);
            String token = mails.tokenOf(mails.lastTo("gildong@example.org"));

            // When
            changeEmail(browser, id, "gildong@example.org");

            // Then
            assertThat(setUpStatus(token)).isEqualTo(200);
        }

        @Test
        @DisplayName("사용 기한이 지난 초대 계정의 이메일을 고치면 링크만 취소하고 초대를 다시 보내지 않는다")
        void update_expiredPendingAccountEmailChanged_doesNotReinvite() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = invite(browser);
            AuthTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET admin_role_id = :role, expires_on = DATE '2025-01-01' WHERE id = :id")
                    .param("role", admins.createAdmin()
                            .roleId())
                    .param("id", id)
                    .update();

            // When
            MockHttpServletResponse response = browser.patchJson(ACCOUNTS + "/" + id,
                    "{\"displayName\":\"홍길동\",\"email\":\"moved@example.net\",\"expiresOn\":\"2025-01-01\",\"version\":"
                            + versionOf(browser, id) + ",\"reason\":\"주소를 잘못 적음\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(mails.lastTo("moved@example.net")
                    .text()).doesNotContain("/setup#");
        }

        @Test
        @DisplayName("이메일을 고쳐 취소한 링크의 수가 감사 로그에 남는다")
        void update_emailChanged_recordsRevokedLinks() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = invite(browser);

            // When
            changeEmail(browser, id, "moved@example.net");

            // Then
            assertThat(AuthTestSupport.db()
                    .sql("SELECT detail->>'links_revoked' FROM kasl_audit.audit_log WHERE action = 'auth.account.update'")
                    .query(String.class)
                    .list()).containsExactly("1");
        }
    }

    @Nested
    @DisplayName("suspend 테스트")
    class SuspendTest {

        @Test
        @DisplayName("계정을 중지하면 그 계정의 세션이 끝난다")
        void suspend_validRequest_endsSessions() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();
            admins.login(target);
            long version = versionOf(browser, target.id());

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS + "/" + target.id() + "/suspend",
                    "{\"reason\":\"퇴사\",\"version\":" + version + "}");

            // Then
            assertThat(List.of(browser.json(response)
                    .get("status")
                    .asString(), String.valueOf(AuthTestSupport.sessionCount(target.id()))))
                    .containsExactly("DISABLED", "0");
        }

        @Test
        @DisplayName("자기 계정은 중지할 수 없다")
        void suspend_self_isForbidden() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS + "/" + browser.admin()
                    .id() + "/suspend", "{\"reason\":\"실수\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("terminateSessions 테스트")
    class TerminateSessionsTest {

        @Test
        @DisplayName("그 계정의 세션을 모두 끝내고 끝낸 수를 돌려준다")
        void terminateSessions_validRequest_returnsCount() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            TestAdmin target = admins.createAdmin();
            admins.login(target);

            // When
            MockHttpServletResponse response = browser.postJson(ACCOUNTS + "/" + target.id() + "/sessions/terminate",
                    "{\"reason\":\"기기 분실 신고\"}");

            // Then
            assertThat(browser.json(response)
                    .get("count")
                    .asInt()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("열람 기록 테스트")
    class PersonalDataRecordTest {

        private List<@Nullable String> records() {
            return AuthTestSupport.db()
                    .sql("SELECT action || '|' || target_type || '|' || coalesce(subject_ref, '') FROM kasl_audit.audit_log"
                            + " WHERE action LIKE 'personal-data.%' ORDER BY id")
                    .query(String.class)
                    .list();
        }

        @Test
        @DisplayName("계정 목록을 보면 화면에 나온 관리자의 참조와 함께 열람 기록이 남는다")
        void list_recordsPersonalDataList() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = browser.admin()
                    .id();

            // When
            MockHttpServletResponse response = browser.get(ACCOUNTS);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.join(";", records())))
                    .containsExactly("200", "personal-data.list|accounts|admin:" + id);
        }

        @Test
        @DisplayName("계정 하나를 열면 그 관리자의 참조와 함께 열람 기록이 남는다")
        void get_recordsPersonalDataView() {
            // Given
            AdminBrowser browser = createSuperAdminBrowser();
            long id = browser.admin()
                    .id();

            // When
            browser.get(ACCOUNTS + "/" + id);

            // Then
            assertThat(records()).containsExactly("personal-data.view|accounts|admin:" + id);
        }

        @Test
        @DisplayName("재인증이 없어 거부된 목록 조회는 열람 기록이 남지 않는다")
        void list_withoutReauth_recordsNothing() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();

            // When
            browser.get(ACCOUNTS);

            // Then
            assertThat(records()).isEmpty();
        }
    }

    @Nested
    @DisplayName("changeRole 테스트")
    class ChangeRoleTest {

        @Test
        @DisplayName("역할을 바꾸면 계정에 새 역할이 저장되고 그 계정의 로그인이 끝난다")
        void changeRole_otherAccount_savesRoleAndEndsSessions() {
            // Given
            AdminBrowser target = admins.loginWith("exposure:VIEW");
            AdminBrowser browser = createSuperAdminBrowser();
            long id = target.admin()
                    .id();
            long roleId = roles.superAdminRole()
                    .id();

            // When
            MockHttpServletResponse response = browser.putJson(ACCOUNTS + "/" + id + "/role", "{\"roleId\":" + roleId
                    + ",\"version\":" + versionOf(browser, id) + ",\"reason\":\"업무 변경\"}");

            // Then
            assertThat(response.getStatus() + " " + browser.json(browser.get(ACCOUNTS + "/" + id))
                    .get("roleId")
                    .asLong() + " "
                    + target.get("/api/admin/auth/me")
                            .getStatus())
                    .isEqualTo("200 " + roleId + " 401");
        }
    }
}
