package dev.isaacwell.kasl.privacy;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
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
import tools.jackson.databind.json.JsonMapper;

/**
 * 방문자의 홈페이지 요구 (시행령 제41조 ② 2호·3호, 제43조 ①, 제44조 ①): 제출이 바로 정보주체 요구 기록이 되고, 관리자는 요구가 아닌 제출을 "요구가 아님"으로 지운다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class PrivacyRequestOnlineTest {

    static final String SUBMIT = "/api/public/privacy-requests";

    static final String ADMIN = "/api/admin/privacy-requests";

    static final String BODY = "{\"kinds\":[\"ACCESS\",\"DELETION\"],\"relation\":\"SELF\","
            + "\"requestDetail\":\"제가 낸 문의 기록을 보여 주시고 지워 주세요\",\"requesterName\":\"김방문\","
            + "\"requesterContact\":\"visitor-0119@example.com\",\"website\":\"\"}";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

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

    private MockHttpServletResponse submit(String body) {
        return admins.newBrowser()
                .postJson(SUBMIT, body);
    }

    private long submitted() {
        MockHttpServletResponse response = submit(BODY);
        assertThat(response.getStatus()).as("제출 응답")
                .isEqualTo(201);
        return admins.newBrowser()
                .json(response)
                .get("id")
                .asLong();
    }

    private static long requestCount() {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl.privacy_request")
                .query(Long.class)
                .single();
    }

    private static String auditDetail(String action) {
        return TestArticles.db()
                .sql("SELECT coalesce(string_agg(detail::text, '|'), '') FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(String.class)
                .single();
    }

    private static List<String> errorFields(MockHttpServletResponse response) {
        List<String> fields = new ArrayList<>();
        JsonNode body = JSON.readTree(response.getContentAsByteArray());
        for (JsonNode error : body.path("errors")) {
            fields.add(error.get("field")
                    .asString());
        }
        return fields;
    }

    @Nested
    @DisplayName("receiveOnline 테스트")
    class ReceiveOnlineTest {

        @Test
        @DisplayName("제출하면 받은 날 오늘, 경로 홈페이지, 기한 10일 뒤의 요구 기록이 되고 응답에 접수 번호·받은 날·기한이 있다")
        void submit_valid_recordsOnlineRequest() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.postJson(SUBMIT, BODY);

            // Then
            JsonNode receipt = visitor.json(response);
            String row = TestArticles.db()
                    .sql("""
                            SELECT received_on || ' ' || channel || ' ' || array_to_string(kinds, ',') || ' '
                                   || due_on || ' ' || requester_name || ' ' || coalesce(identity_check, '-') || ' '
                                   || coalesce(created_by::text, '-') || ' ' || created_by_name
                              FROM kasl.privacy_request WHERE id = :id
                            """)
                    .param("id", receipt.get("id")
                            .asLong())
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(response.getStatus()), receipt.get("receivedOn")
                    .asString(),
                    receipt.get("dueOn")
                            .asString(),
                    row)).containsExactly("201", "2026-01-01", "2026-01-11",
                            "2026-01-01 ONLINE ACCESS,DELETION 2026-01-11 김방문 - - 홈페이지 접수");
        }

        @Test
        @DisplayName("감사 로그에는 종류·요구한 사람·받은 날만 남고 이름·연락처·내용은 남지 않는다")
        void submit_valid_auditsWithoutPersonalData() {
            // Given
            submitted();

            // When
            String detail = auditDetail("privacy.request.receive-online");

            // Then
            assertThat(detail).contains("ACCESS", "SELF", "2026-01-01")
                    .doesNotContain("김방문", "visitor-0119", "문의 기록");
        }

        @Test
        @DisplayName("빠진 값은 칸마다 400으로 알린다")
        void submit_empty_reportsEachField() {
            // Given
            String body = "{\"kinds\":[],\"requestDetail\":\" \",\"requesterContact\":\"\"}";

            // When
            MockHttpServletResponse response = submit(body);

            // Then
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(errorFields(response)),
                    String.valueOf(requestCount())))
                    .containsExactly("400", "[kinds, relation, requestDetail, requesterName, requesterContact]", "0");
        }

        @Test
        @DisplayName("연락처가 이메일 주소나 전화번호가 아니면 400이다")
        void submit_contactNotEmailOrPhone_isRejected() {
            // Given
            String body = BODY.replace("visitor-0119@example.com", "카톡으로 연락 주세요");

            // When
            MockHttpServletResponse response = submit(body);

            // Then
            assertThat(response.getStatus() + " " + errorFields(response)).isEqualTo("400 [requesterContact]");
        }

        @Test
        @DisplayName("전화번호도 연락처로 받는다")
        void submit_phoneContact_isAccepted() {
            // Given
            String body = BODY.replace("visitor-0119@example.com", "010-1234-5678");

            // When
            MockHttpServletResponse response = submit(body);

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
        }

        @Test
        @DisplayName("사람에게 보이지 않는 칸이 채워진 제출은 받은 척만 하고 저장하지 않는다")
        void submit_honeypotFilled_isAcceptedButNotStored() {
            // Given
            String body = BODY.replace("\"website\":\"\"", "\"website\":\"https://spam.example.net\"");

            // When
            MockHttpServletResponse response = submit(body);

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("201 0");
        }

        @Test
        @DisplayName("CSRF 토큰 없이 보낸 제출은 403이다")
        void submit_withoutCsrfToken_isForbidden() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.performWithoutCsrf(MockMvcRequestBuilders.post(SUBMIT)
                    .contentType("application/json")
                    .content(BODY));

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("403 0");
        }

        @Test
        @DisplayName("같은 IP에서 10분에 세 번을 넘으면 429다")
        void submit_overRateLimit_isTooManyRequests() {
            // Given
            for (int count = 0; count < PrivacyFeature.ONLINE_REQUEST_LIMIT; count++) {
                submit(BODY);
            }

            // When
            MockHttpServletResponse response = submit(BODY);

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("429 3");
        }

        @Test
        @DisplayName("화면이 기대는 값은 로그인 없이 받는다: 기한 10일과 사이트가 고른 보관 해 수")
        void profile_anonymous_returnsDeadlineAndRetention() {
            // Given
            AdminBrowser visitor = admins.newBrowser();

            // When
            MockHttpServletResponse response = visitor.get(SUBMIT + "/profile");

            // Then
            JsonNode profile = visitor.json(response);
            assertThat(List.of(response.getStatus(), profile.get("deadlineDays")
                    .asInt(),
                    profile.get("retentionYears")
                            .asInt()))
                    .containsExactly(200, 10, 3);
        }

        @Test
        @DisplayName("관리자 목록과 상세에 홈페이지 접수, 본인 확인 전으로 보인다")
        void list_onlineRequest_showsUnverified() {
            // Given
            long id = submitted();
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE");

            // When
            JsonNode item = admin.json(admin.get(ADMIN))
                    .path("items")
                    .path(0);
            JsonNode detail = admin.json(admin.get(ADMIN + "/" + id));

            // Then
            assertThat(List.of(item.get("channel")
                    .asString(),
                    item.get("onlineUnverified")
                            .asString(),
                    detail.get("onlineUnverified")
                            .asString(),
                    detail.get("dismissible")
                            .asString()))
                    .containsExactly("ONLINE", "true", "true", "true");
        }
    }

    @Nested
    @DisplayName("dismiss 테스트")
    class DismissTest {

        @Test
        @DisplayName("요구가 아닌 제출은 사유와 함께 지우고 감사 로그에 사유·종류·받은 날을 남긴다")
        void dismiss_onlineUnverified_deletesAndAudits() {
            // Given
            long id = submitted();
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/dismiss",
                    "{\"reason\":\"광고 글\",\"version\":0}");

            // Then
            String audit = auditDetail("privacy.request.dismiss");
            assertThat(List.of(String.valueOf(response.getStatus()), String.valueOf(requestCount()), String.valueOf(
                    audit.contains("광고 글") && audit.contains("ACCESS") && audit.contains("2026-01-01")),
                    String
                            .valueOf(audit.contains("김방문") || audit.contains("visitor-0119"))))
                    .containsExactly("204", "0", "true", "false");
        }

        @Test
        @DisplayName("사유가 없으면 400이다")
        void dismiss_withoutReason_isRejected() {
            // Given
            long id = submitted();
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/dismiss",
                    "{\"reason\":\" \",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + errorFields(response) + " " + requestCount())
                    .isEqualTo("400 [dismissReason] 1");
        }

        @Test
        @DisplayName("본인 확인을 적은 요구는 지울 수 없다(409)")
        void dismiss_identityRecorded_isConflict() {
            // Given
            long id = submitted();
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_request SET identity_check = '전화로 확인' WHERE id = :id")
                    .param("id", id)
                    .update();
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/dismiss",
                    "{\"reason\":\"광고 글\",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("409 1");
        }

        @Test
        @DisplayName("홈페이지로 받지 않은 요구는 지울 수 없다(409)")
        void dismiss_emailChannel_isConflict() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:CREATE",
                    "privacy-requests:UPDATE");
            long id = admin.json(admin.postJson(ADMIN, PrivacyRequestsTest.ACCESS))
                    .get("id")
                    .asLong();

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/dismiss",
                    "{\"reason\":\"광고 글\",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("409 1");
        }

        @Test
        @DisplayName("버전이 맞지 않으면 409다")
        void dismiss_staleVersion_isConflict() {
            // Given
            long id = submitted();
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/dismiss",
                    "{\"reason\":\"광고 글\",\"version\":7}");

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("409 1");
        }

        @Test
        @DisplayName("보기 권한만 있으면 지울 수 없다(403)")
        void dismiss_viewOnly_isForbidden() {
            // Given
            long id = submitted();
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW");

            // When
            MockHttpServletResponse response = admin.postJson(ADMIN + "/" + id + "/dismiss",
                    "{\"reason\":\"광고 글\",\"version\":0}");

            // Then
            assertThat(response.getStatus() + " " + requestCount()).isEqualTo("403 1");
        }
    }

    @Nested
    @DisplayName("reviewAlerts 테스트")
    class ReviewAlertsTest {

        @Test
        @DisplayName("홈페이지로 받고 본인 확인 전인 요구는 받은 날부터 점검 알림에 건수로 뜬다")
        void reviewAlerts_onlineUnverified_showsCount() {
            // Given
            submitted();
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();

            // When
            JsonNode alerts = superAdmin.json(superAdmin.get("/api/admin/dashboard/review-alerts"));

            // Then
            String found = "";
            for (JsonNode alert : alerts) {
                if ("privacy-request-online-new".equals(alert.get("kind")
                        .asString())) {
                    found = alert.get("link")
                            .asString() + " "
                            + alert.get("message")
                                    .asString();
                }
            }
            // 날짜는 화면의 "기한:"과 같은 표기다. ISO 날짜를 섞지 않는다
            assertThat(found).startsWith("privacy-requests ")
                    .contains("1건")
                    .containsPattern("가장 이른 기한 \\d{4}\\. \\d{1,2}\\. \\d{1,2}\\.\\)")
                    .doesNotContainPattern("\\d{4}-\\d{2}-\\d{2}");
        }
    }
}
