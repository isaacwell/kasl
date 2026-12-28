package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.legal.RetentionChoices;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 정보주체 요구 기록 (개인정보 보호법 제35조~제38조): 메뉴 권한으로 접수·결정·통지하고, 기한은 받은 날부터 10일이다. 종결 뒤 연락처 비우기와 자동 파기는
 * {@link PrivacyPrivateTest}에 있다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyRequestsTest {

    static final String BASE = "/api/admin/privacy-requests";

    /** 테스트 시계의 한국 날짜(2026-01-01). */
    static final String TODAY = "2026-01-01";

    static final String ACCESS = "{\"receivedOn\":\"" + TODAY + "\",\"channel\":\"EMAIL\",\"kinds\":[\"ACCESS\"],"
            + "\"relation\":\"SELF\",\"requestDetail\":\"가입 정보 열람\",\"requesterName\":\"홍길동\","
            + "\"requesterContact\":\"hong-0199@example.com\",\"version\":0}";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query((result, row) -> result.getLong(1))
                .single();
    }

    static String errorField(AdminBrowser admin, MockHttpServletResponse response) {
        return response.getStatus() + " " + admin.json(response)
                .path("errors")
                .path(0)
                .path("field")
                .asString();
    }

    @Nested
    @DisplayName("register 테스트")
    class RegisterTest {

        @Test
        @DisplayName("요구를 접수하면 받은 날부터 10일 뒤가 기한이고 감사 로그에 남는다")
        void register_access_setsTenDayDeadlineAndAudits() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, ACCESS);

            // Then
            JsonNode created = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), created.get("dueOn")
                    .asString(),
                    created.get("state")
                            .asString(),
                    String.valueOf(auditCount("privacy.request.register"))))
                    .containsExactly("201", "2026-01-11", "OPEN", "1");
        }

        @Test
        @DisplayName("접수한 사람은 로그인 아이디가 아니라 그때의 관리자 표시 이름으로 남는다")
        void register_admin_recordsDisplayName() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");
            String displayName = TestArticles.db()
                    .sql("SELECT display_name FROM kasl.admin_user WHERE id = :id")
                    .param("id", admin.admin()
                            .id())
                    .query(String.class)
                    .single();

            // When
            JsonNode created = admin.json(admin.postJson(BASE, ACCESS));

            // Then
            assertThat(List.of(created.get("createdByName")
                    .asString(),
                    String.valueOf(displayName.equals(admin.admin()
                            .username()))))
                    .containsExactly(displayName, "false");
        }

        @Test
        @DisplayName("요구 기록 메뉴의 권한이 없으면 목록도 볼 수 없다")
        void list_withoutPermission_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("popup-zone:VIEW");

            // When
            MockHttpServletResponse response = admin.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("보기 권한만 있으면 접수할 수 없다")
        void register_withViewOnly_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, ACCESS);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("받은 경로를 \"기록하지 않음\"으로 접수하지 않는다(보류 화면에서 경로 없이 적은 열람 요구에만 쓴다)")
        void register_unrecordedChannel_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, ACCESS.replace("EMAIL", "UNRECORDED"));

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 channel");
        }

        @Test
        @DisplayName("회원 글을 지울 기능이 없는 사이트는 탈퇴 회원 글의 삭제 요구로 접수하지 않는다")
        void register_withdrawnContentWithoutHandlers_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, ACCESS.replace("\"ACCESS\"", "\"DELETION\"")
                    .replace("\"version\":0", "\"version\":0,\"withdrawnContent\":true"));

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 withdrawnContent");
        }
    }

    @Nested
    @DisplayName("profile 테스트")
    class ProfileTest {

        @Test
        @DisplayName("회원 글 기능이 없으면 탈퇴 회원 글의 종류가 비어 있고 거절 근거 목록에 그 전용 근거가 없다")
        void profile_withoutHandlers_hasNoWithdrawnTypes() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW");

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(List.of(String.valueOf(profile.get("withdrawnContentTypes")
                    .size()), String.valueOf(
                            profile.get("refusalBases")
                                    .toString()
                                    .contains("WITHDRAWN_KEPT"))))
                    .containsExactly("0", "false");
        }

        @Test
        @DisplayName("처리를 마친 요구의 보관 해 수를 사이트가 고른 값으로 내준다: 목록 화면이 자동 파기까지의 기간을 보인다")
        void profile_returnsChosenRetentionYears() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW");

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(profile.get("retentionYears")
                    .asInt()).isEqualTo(RetentionChoices.RECOMMENDED_RECORD_YEARS);
        }
    }

    @Nested
    @DisplayName("decide 테스트")
    class DecideTest {

        private long createRequest(AdminBrowser admin) {
            return admin.json(admin.postJson(BASE, ACCESS))
                    .get("id")
                    .asLong();
        }

        @Test
        @DisplayName("본인 확인 방법을 적지 않았으면 결과를 정할 수 없다")
        void decide_withoutIdentityCheck_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = createRequest(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"outcome\":\"DONE\",\"version\":0}");

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 identityCheck");
        }

        @Test
        @DisplayName("거절에는 근거와 이의제기 방법이 꼭 있다")
        void decide_refusedWithoutObjection_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = createRequest(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"identityCheck\":\"가입 이메일로 확인\",\"outcome\":\"REFUSED\",\"refusalBasis\":\"A35_4_2\","
                            + "\"version\":0}");

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 objectionMethod");
        }

        @Test
        @DisplayName("열람 거절의 근거로 삭제 요구의 근거를 고르면 받지 않는다")
        void decide_basisOfOtherKind_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = createRequest(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"identityCheck\":\"가입 이메일로 확인\",\"outcome\":\"REFUSED\",\"refusalBasis\":\"A36_1\","
                            + "\"objectionMethod\":\"담당 부서에 서면으로\",\"version\":0}");

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 refusalBasis");
        }

        @Test
        @DisplayName("탈퇴 회원 글 전용 근거는 보통의 거절 근거로 고를 수 없다")
        void decide_withdrawnOnlyBasis_isRejected() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = admin.json(admin.postJson(BASE, ACCESS.replace("\"ACCESS\"", "\"DELETION\"")))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/decision",
                    "{\"identityCheck\":\"가입 이메일로 확인\",\"outcome\":\"REFUSED\",\"refusalBasis\":\"WITHDRAWN_KEPT\","
                            + "\"refusalNote\":\"까닭\",\"objectionMethod\":\"담당 부서에 서면으로\",\"version\":0}");

            // Then
            assertThat(errorField(admin, response)).isEqualTo("400 refusalBasis");
        }
    }

    @Nested
    @DisplayName("notify 테스트")
    class NotifyTest {

        @Test
        @DisplayName("결과를 정하기 전에는 종결하지 않는다")
        void notify_undecided_isConflict() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = admin.json(admin.postJson(BASE, ACCESS))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/notice", "{\"notifiedOn\":\""
                    + TODAY + "\",\"method\":\"이메일\",\"version\":0}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("기한이 지난 요구는 점검 알림에 요구 기록 화면으로 가는 알림으로 뜬다")
        void reviewAlerts_overdueRequest_showsAlert() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE");
            admin.postJson(BASE, ACCESS);
            clock.advance(Duration.ofDays(12));
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();

            // When
            JsonNode alerts = superAdmin.json(superAdmin.get("/api/admin/dashboard/review-alerts"));

            // Then
            String found = "";
            for (JsonNode alert : alerts) {
                if ("privacy-request-due".equals(alert.get("kind")
                        .asString())) {
                    found = alert.get("link")
                            .asString();
                }
            }
            assertThat(found).isEqualTo("privacy-requests");
        }
    }

    @Nested
    @DisplayName("defer 테스트")
    class DeferTest {

        @Test
        @DisplayName("열람을 연기하면 사유, 알린 날, 이의제기 방법이 저장되고 감사 로그에 남는다")
        void defer_accessRequest_savesReasonAndNotice() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = admin.json(admin.postJson(BASE, ACCESS))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/defer",
                    "{\"reason\":\"자료를 모으는 중\",\"notifiedOn\":\"" + TODAY
                            + "\",\"objectionMethod\":\"이메일로 이의제기\",\"version\":0}");

            // Then
            JsonNode saved = admin.json(admin.get(BASE + "/" + id));
            assertThat(List.of(String.valueOf(response.getStatus()), saved.get("deferredReason")
                    .asString(),
                    saved.get("deferredNotifiedOn")
                            .asString(),
                    saved.get("objectionMethod")
                            .asString(),
                    String.valueOf(auditCount("privacy.request.defer"))))
                    .containsExactly("200", "자료를 모으는 중", TODAY, "이메일로 이의제기", "1");
        }
    }
}
