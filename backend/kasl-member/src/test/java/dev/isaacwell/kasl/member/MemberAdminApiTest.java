package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import tools.jackson.databind.JsonNode;

/**
 * 회원 관리 API: 가린 목록, 원문 열람의 기록, 정지, 강제 탈퇴, 초대, 메일 한도 초기화.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberAdminApiTest {

    private static final String BASE = "/api/admin/members";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static List<String> personalDataRecords() {
        return MemberFixtures.superuser()
                .sql("""
                        SELECT action || '|' || subject_ref FROM kasl_audit.audit_log
                         WHERE action LIKE 'personal-data.%' ORDER BY id
                        """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("목록은 이메일을 가려서 내고 재인증 없이 볼 수 있다")
        void list_withViewPermission_returnsMaskedEmails() {
            // Given
            String email = MemberFixtures.email("list");
            MemberFixtures.activeMember(admins, mails, email, "목록 회원");
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            MockHttpServletResponse response = admin.get(BASE);

            // Then
            JsonNode item = admin.json(response)
                    .get("items")
                    .get(0);
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(item.get("maskedEmail")
                    .asString()).isEqualTo("me***@example.org");
            assertThat(item.has("email")).isFalse();
        }

        @Test
        @DisplayName("목록을 보면 화면에 나온 회원의 참조가 열람 기록으로 남는다")
        void list_whenCalled_recordsPersonalDataAccess() {
            // Given
            String email = MemberFixtures.email("seen");
            MemberFixtures.activeMember(admins, mails, email, "열람 대상");
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            admin.get(BASE);

            // Then
            assertThat(personalDataRecords()).containsExactly("personal-data.list|member:" + MemberFixtures.memberId(
                    email));
        }

        @Test
        @DisplayName("이메일 전체로 찾을 수 있지만 이메일의 일부로는 찾을 수 없다")
        void list_searchByPartialEmail_findsNothing() {
            // Given
            String email = MemberFixtures.email("search");
            MemberFixtures.activeMember(admins, mails, email, "검색 대상");
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            long whole = admin.json(admin.get(BASE + "?q=" + email))
                    .get("totalItems")
                    .asLong();
            long partial = admin.json(admin.get(BASE + "?q=member-search"))
                    .get("totalItems")
                    .asLong();

            // Then
            assertThat(List.of(whole, partial)).containsExactly(1L, 0L);
        }

        @Test
        @DisplayName("회원 수 집계는 상태별 수를 낸다")
        void stats_returnsCountsByStatus() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("count"), "집계 대상");
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            JsonNode stats = admin.json(admin.get(BASE + "/stats"));

            // Then
            assertThat(stats.get("total")
                    .asLong() + "/"
                    + stats.get("byStatus")
                            .get("ACTIVE")
                            .asLong())
                    .isEqualTo("1/1");
        }
    }

    @Nested
    @DisplayName("get 테스트")
    class GetTest {

        @Test
        @DisplayName("이메일 원문이 든 상세는 재인증 없이는 볼 수 없다")
        void get_withoutReauth_isRejected() {
            // Given
            String email = MemberFixtures.email("detail");
            MemberFixtures.activeMember(admins, mails, email, "상세 대상");
            AdminBrowser admin = admins.loginWith("members:VIEW");

            // When
            MockHttpServletResponse response = admin.get(BASE + "/" + MemberFixtures.memberId(email));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(admin.json(response)
                    .get("code")
                    .asString()).isEqualTo("reauth-required");
        }

        @Test
        @DisplayName("재인증한 뒤의 상세에는 이메일 원문이 있고 열람이 기록된다")
        void get_afterReauth_returnsEmailAndRecordsView() {
            // Given
            String email = MemberFixtures.email("open");
            MemberFixtures.activeMember(admins, mails, email, "원문 열람");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            JsonNode detail = admin.json(admin.get(BASE + "/" + id));

            // Then
            assertThat(detail.get("email")
                    .asString()).isEqualTo(email);
            assertThat(personalDataRecords()).containsExactly("personal-data.view|member:" + id);
        }
    }

    @Nested
    @DisplayName("suspend 테스트")
    class SuspendTest {

        @Test
        @DisplayName("정지하면 그 회원의 세션이 끝나고 로그인할 수 없다")
        void suspend_activeMember_endsSessionsAndBlocksLogin() {
            // Given
            String email = MemberFixtures.email("stop");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "정지 대상");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long version = admin.json(admin.get(BASE + "/" + id))
                    .get("version")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/suspend", "{\"version\":" + version
                    + ",\"reason\":\"도배\",\"memberNotice\":\"이용약관 제10조를 어겼습니다.\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
            assertThat(List.of(member.get("/api/member/me")
                    .getStatus(),
                    member.postJson("/api/member/auth/login", MemberFixtures.loginBody(email, MemberFixtures.PASSWORD))
                            .getStatus()))
                    .containsExactly(401, 403);
        }

        @Test
        @DisplayName("사유 없이 정지할 수 없다")
        void suspend_withoutReason_isRejected() {
            // Given
            String email = MemberFixtures.email("why");
            MemberFixtures.activeMember(admins, mails, email, "사유 없음");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + MemberFixtures.memberId(email) + "/suspend",
                    "{\"version\":0,\"memberNotice\":\"안내\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("조회 권한만 있는 관리자는 정지할 수 없다")
        void suspend_withViewPermissionOnly_isForbidden() {
            // Given
            String email = MemberFixtures.email("perm");
            MemberFixtures.activeMember(admins, mails, email, "권한 없음");
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + MemberFixtures.memberId(email) + "/suspend",
                    "{\"version\":0,\"reason\":\"시험\",\"memberNotice\":\"안내\"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("정지를 풀면 다시 로그인할 수 있다")
        void resume_suspendedMember_allowsLoginAgain() {
            // Given
            String email = MemberFixtures.email("back");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "해제 대상");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            long version = admin.json(admin.postJson(BASE + "/" + id + "/suspend", "{\"version\":" + admin.json(admin
                    .get(BASE + "/" + id))
                    .get("version")
                    .asLong() + ",\"reason\":\"잠시 정지\",\"memberNotice\":\"안내\"}"))
                    .get("version")
                    .asLong();

            // When
            admin.postJson(BASE + "/" + id + "/resume", "{\"version\":" + version + "}");

            // Then
            assertThat(member.postJson("/api/member/auth/login", MemberFixtures.loginBody(email,
                    MemberFixtures.PASSWORD))
                    .getStatus()).isEqualTo(200);
        }
    }

    @Nested
    @DisplayName("forceWithdraw 테스트")
    class ForceWithdrawTest {

        @Test
        @DisplayName("강제 탈퇴하면 회원을 참조하는 행이 남지 않고 사유가 감사 로그에 남는다")
        void forceWithdraw_member_destroysRowsAndRecordsReason() {
            // Given
            String email = MemberFixtures.email("force");
            MemberFixtures.activeMember(admins, mails, email, "강제 탈퇴");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:DELETE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.perform(MockMvcRequestBuilders.delete(BASE + "/" + id)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reason\":\"약관 위반\",\"contentChoice\":\"KEEP\",\"memberNotice\":\"안내\","
                            + "\"earlyReason\":\"회원이 요청함\"}"));

            // Then
            assertThat(response.getStatus()).isEqualTo(204);
            assertThat(new MemberPurgeInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource()).remainingRows(id)).isEmpty();
            assertThat(MemberFixtures.superuser()
                    .sql("""
                            SELECT actor_type || '|' || (detail ->> 'reason') FROM kasl_audit.audit_log
                             WHERE action = 'member.force-withdraw'
                            """)
                    .query(String.class)
                    .single()).isEqualTo("ADMIN|약관 위반");
        }
    }

    @Nested
    @DisplayName("invite 테스트")
    class InviteTest {

        @Test
        @DisplayName("가입 방식이 초대가 아닌 사이트에서는 초대를 보낼 수 없다")
        void invite_whenSignupModeIsOpen_isConflict() {
            // Given
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/invites", "{\"email\":" + MemberFixtures.json(
                    MemberFixtures.email("invited")) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("resetMailLimit 테스트")
    class ResetMailLimitTest {

        private static final String RESET = "/api/admin/members/mail-limits/reset";

        private String createThrottledAddress(String name) {
            String email = MemberFixtures.email(name);
            for (int request = 0; request < 5; request++) {
                MemberFixtures.requestSignupCode(admins.newBrowser(), mails, email);
            }
            return email;
        }

        private static String resetBody(String email) {
            return "{\"email\":" + MemberFixtures.json(email) + ",\"reason\":\"본인 확인 뒤 코드 재발송 요청\"}";
        }

        @Test
        @DisplayName("한도에 걸린 주소(회원이 아닌 가입 시도)를 초기화하면 다시 코드를 보낼 수 있다")
        void resetMailLimit_throttledSignupAddress_allowsAgain() {
            // Given
            String email = createThrottledAddress("limit-reset");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse reset = admin.postJson(RESET, resetBody(email));

            // Then
            MockHttpServletResponse again = admins.newBrowser()
                    .postJson("/api/member/auth/signup/code", "{\"email\":" + MemberFixtures.json(email) + "}");
            assertThat(List.of(reset.getStatus(), again.getStatus())).containsExactly(204, 204);
        }

        @Test
        @DisplayName("초기화는 감사 로그에 사유와 주소 해시의 앞부분만 남기고 주소는 남기지 않는다")
        void resetMailLimit_audit_hasKeyButNoAddress() {
            // Given
            String email = createThrottledAddress("limit-audit");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            admin.postJson(RESET, resetBody(email));

            // Then
            String detail = MemberFixtures.superuser()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'member.mail-limit.reset'")
                    .query(String.class)
                    .single();
            assertThat(detail).contains("addressKey", "본인 확인 뒤")
                    .doesNotContain(email, "member-limit-audit");
        }

        @Test
        @DisplayName("감사 기록의 주소 키는 키 없는 SHA-256이 아니라 서버 키로 만든 HMAC이다(후보 주소로 대조되지 않게)")
        void resetMailLimit_audit_keyIsNotUnkeyedHash() throws Exception {
            // Given
            String email = createThrottledAddress("limit-hmac");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();
            String unkeyed = HexFormat.of()
                    .formatHex(MessageDigest.getInstance("SHA-256")
                            .digest(email.getBytes(StandardCharsets.UTF_8)));

            // When
            admin.postJson(RESET, resetBody(email));

            // Then
            String key = MemberFixtures.superuser()
                    .sql("SELECT detail->>'addressKey' FROM kasl_audit.audit_log "
                            + "WHERE action = 'member.mail-limit.reset'")
                    .query(String.class)
                    .single();
            assertThat(key).matches("[0-9a-f]{64}")
                    .isNotEqualTo(unkeyed)
                    .doesNotStartWith(unkeyed.substring(0, 32));
        }

        @Test
        @DisplayName("회원의 주소를 초기화하면 감사 기록에 그 회원의 정보주체 참조가 붙는다")
        void resetMailLimit_memberAddress_recordsSubjectRef() {
            // Given
            String email = MemberFixtures.email("limit-member");
            MemberFixtures.activeMember(admins, mails, email, "한도 회원");
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            admin.postJson(RESET, resetBody(email));

            // Then
            String subject = MemberFixtures.superuser()
                    .sql("SELECT subject_ref FROM kasl_audit.audit_log WHERE action = 'member.mail-limit.reset'")
                    .query(String.class)
                    .single();
            assertThat(subject).isEqualTo("member:" + MemberFixtures.memberId(email));
        }

        @Test
        @DisplayName("재인증 없이 부르면 403 reauth-required다")
        void resetMailLimit_withoutReauth_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(RESET, resetBody(MemberFixtures.email("limit-noreauth")));

            // Then
            assertThat(admin.json(response)
                    .get("code")
                    .asString()).isEqualTo("reauth-required");
        }

        @Test
        @DisplayName("회원 메뉴의 UPDATE가 없으면 403이다")
        void resetMailLimit_withViewOnly_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("members:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(RESET, resetBody(MemberFixtures.email("limit-view")));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("사유가 없으면 400이다")
        void resetMailLimit_withoutReason_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.postJson(RESET, "{\"email\":" + MemberFixtures.json(
                    MemberFixtures.email("limit-noreason")) + ",\"reason\":\" \"}");

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }
}
