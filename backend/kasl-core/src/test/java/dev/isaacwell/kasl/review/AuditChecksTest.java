package dev.isaacwell.kasl.review;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.PersonalDataAuditAction;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.TestAdmin;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 감사 기록의 확인 결과, 사유 확인(소명), 근무 시간 외 조회 조건과 휴무일.
 *
 * <p>
 * 테스트 시계의 처음은 2026-01-01 09:00(한국 시간)이다. 감사 기록과 확인 이력의 시각은 DB가 정하므로 필요하면 superuser 연결로 옮긴다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class AuditChecksTest {

    private static final String AUDIT_LOGS = "/api/admin/audit-logs";

    private static final String EXPLANATIONS = "/api/admin/audit-explanations";

    private static final String HOLIDAYS = "/api/admin/reviews/holidays";

    /** 2025-12-29 월요일 11:00(한국 시간): 근무 시간. */
    private static final Instant MONDAY_MORNING = Instant.parse("2025-12-29T02:00:00Z");

    /** 2025-12-29 월요일 18:00(한국 시간): 근무 시간이 끝난 시각. */
    private static final Instant MONDAY_EVENING = Instant.parse("2025-12-29T09:00:00Z");

    /** 2026-03-02 월요일 10:00(한국 시간): 삼일절의 대체공휴일. */
    private static final Instant SUBSTITUTE_HOLIDAY = Instant.parse("2026-03-02T01:00:00Z");

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private Settings settings;

    @Autowired
    private IpAccess ipAccess;

    @Autowired
    private MutableClock clock;

    @Autowired
    private WorkCalendar calendar;

    @BeforeEach
    void cleanUp() {
        ReviewTestSupport.cleanUp(settings, ipAccess, clock);
    }

    /** 그 관리자가 개인정보를 상세 열람한 감사 기록을 남기고 번호를 돌려준다. */
    private long createView(long adminId) {
        ReviewTestSupport.createAudit(auditLog, PersonalDataAuditAction.VIEW, adminId, "member:1", Map.of());
        return ReviewTestSupport.db()
                .sql("SELECT max(id) FROM kasl_audit.audit_log WHERE action = 'personal-data.view'")
                .query(Long.class)
                .single();
    }

    private static void moveRecord(long id, Instant at) {
        ReviewTestSupport.db()
                .sql("UPDATE kasl_audit.audit_log SET occurred_at = :at WHERE id = :id")
                .param("at", Timestamp.from(at))
                .param("id", id)
                .update();
    }

    private static MockHttpServletResponse recordResult(AdminBrowser browser, long id, String verdict,
            List<String> followUps) {
        return browser.postJson(AUDIT_LOGS + "/" + id + "/checks", ReviewTestSupport.json(ReviewTestSupport.body(
                "verdict", verdict, "note", "담당 팀장에게 전화로 확인함", "followUps", followUps)));
    }

    private static List<Long> listedIds(AdminBrowser browser, String query) {
        MockHttpServletResponse response = browser.get(AUDIT_LOGS + "?action=personal-data.view&" + query);
        assertThat(response.getStatus()).as("감사 로그 목록 응답")
                .isEqualTo(200);
        List<Long> ids = new ArrayList<>();
        for (JsonNode item : browser.json(response)
                .path("items")) {
            ids.add(item.path("id")
                    .asLong());
        }
        return ids;
    }

    private static JsonNode history(AdminBrowser browser, long id) {
        MockHttpServletResponse response = browser.get(AUDIT_LOGS + "/" + id + "/checks");
        assertThat(response.getStatus()).as("확인 이력 응답")
                .isEqualTo(200);
        return browser.json(response);
    }

    @Nested
    @DisplayName("record 테스트")
    class RecordTest {

        @Test
        @DisplayName("최고관리자가 확인 결과를 적으면 이력에 붙고 같은 내용이 감사 로그에 남는다")
        void record_superAdmin_appendsResultAndAuditEntry() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());

            // When
            MockHttpServletResponse response = recordResult(browser, id, "LEGITIMATE", List.of("NONE"));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(history(browser, id).path("entries")
                    .get(0)
                    .path("verdict")
                    .asString()).isEqualTo("LEGITIMATE");
            assertThat(ReviewTestSupport.auditDetail("audit.check.record", "note")).isEqualTo("담당 팀장에게 전화로 확인함");
        }

        @Test
        @DisplayName("판단이 바뀌면 새 결과를 덧붙이고 앞의 결과는 그대로 남는다")
        void record_secondResult_keepsFirstResult() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());
            recordResult(browser, id, "INVESTIGATING", List.of());

            // When
            recordResult(browser, id, "IMPROPER", List.of("TRAINING", "REVOKE_PERMISSION"));

            // Then
            List<String> verdicts = new ArrayList<>();
            for (JsonNode entry : history(browser, id).path("entries")) {
                verdicts.add(entry.path("verdict")
                        .asString());
            }
            assertThat(verdicts).containsExactly("INVESTIGATING", "IMPROPER");
        }

        @Test
        @DisplayName("최고관리자가 아니면 확인 결과를 적을 수 없다")
        void record_nonSuperAdmin_isForbidden() {
            // Given
            AdminBrowser browser = admins.loginWith("test:VIEW");
            long id = createView(browser.admin()
                    .id());

            // When
            MockHttpServletResponse response = recordResult(browser, id, "LEGITIMATE", List.of("NONE"));

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("확인 중이 아닌데 후속 조치를 고르지 않으면 거부한다")
        void record_withoutFollowUp_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());

            // When
            MockHttpServletResponse response = recordResult(browser, id, "IMPROPER", List.of());

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("\"없음\"을 다른 후속 조치와 함께 고르면 거부한다")
        void record_noneWithOtherFollowUp_isRejected() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());

            // When
            MockHttpServletResponse response = recordResult(browser, id, "MISTAKE", List.of("NONE", "TRAINING"));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }
    }

    @Nested
    @DisplayName("저장소 권한 테스트")
    class StorageTest {

        @ParameterizedTest
        @ValueSource(strings = {"UPDATE kasl_audit.audit_check SET note = 'changed'",
                "DELETE FROM kasl_audit.audit_check"})
        @DisplayName("앱 계정은 확인 이력을 고치거나 지울 수 없다")
        void appAccount_updateOrDelete_isDenied(String sql) {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());
            recordResult(browser, id, "LEGITIMATE", List.of("NONE"));
            JdbcClient app = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .appDataSource());

            // When, Then
            assertThatThrownBy(() -> app.sql(sql)
                    .update()).rootCause()
                    .hasMessageContaining("permission denied");
        }
    }

    @Nested
    @DisplayName("list 조건 테스트")
    class ListTest {

        @Test
        @DisplayName("확인 결과 있음·없음으로 감사 기록을 거른다")
        void list_checkedFilter_splitsRecords() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long other = admins.createAdmin("test:VIEW")
                    .id();
            long checked = createView(other);
            long unchecked = createView(other);
            recordResult(browser, checked, "LEGITIMATE", List.of("NONE"));

            // When
            List<Long> withResult = listedIds(browser, "checked=true");
            List<Long> withoutResult = listedIds(browser, "checked=false");

            // Then
            assertThat(withResult).containsExactly(checked);
            assertThat(withoutResult).containsExactly(unchecked);
        }

        @Test
        @DisplayName("판단 조건은 가장 최근 확인 결과의 판단으로 거른다")
        void list_verdictFilter_usesLatestResult() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());
            recordResult(browser, id, "INVESTIGATING", List.of());
            recordResult(browser, id, "IMPROPER", List.of("SUSPEND_ACCOUNT"));

            // When
            List<Long> investigating = listedIds(browser, "verdict=INVESTIGATING");
            List<Long> improper = listedIds(browser, "verdict=IMPROPER");

            // Then
            assertThat(investigating).isEmpty();
            assertThat(improper).containsExactly(id);
        }

        @Test
        @DisplayName("근무 시간 외만 고르면 근무 시간 밖과 휴일 표에 넣은 법정 공휴일의 기록만 나온다")
        void list_offHoursFilter_returnsOffHoursAndHolidayRecords() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin();
            long other = admins.createAdmin("test:VIEW")
                    .id();
            long morning = createView(other);
            long evening = createView(other);
            long holiday = createView(other);
            moveRecord(morning, MONDAY_MORNING);
            moveRecord(evening, MONDAY_EVENING);
            moveRecord(holiday, SUBSTITUTE_HOLIDAY);
            calendar.syncPublicHolidays();

            // When
            List<Long> ids = listedIds(browser, "offHours=true");

            // Then
            assertThat(ids).containsExactlyInAnyOrder(evening, holiday);
        }

        @Test
        @DisplayName("사이트가 더한 휴무일의 근무 시간 기록도 근무 시간 외로 나온다")
        void list_offHoursFilter_includesSiteHoliday() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long morning = createView(admins.createAdmin("test:VIEW")
                    .id());
            moveRecord(morning, MONDAY_MORNING);
            browser.postJson(HOLIDAYS, ReviewTestSupport.json(ReviewTestSupport.body("date", "2025-12-29", "kind",
                    "ORGANIZATION", "name", "창립기념일")));

            // When
            List<Long> ids = listedIds(browser, "offHours=true");

            // Then
            assertThat(ids).containsExactly(morning);
        }
    }

    @Nested
    @DisplayName("requestExplanation 테스트")
    class RequestExplanationTest {

        @Test
        @DisplayName("소명을 요청하면 그 일을 한 관리자의 할 일에 소명 입력이 뜬다")
        void requestExplanation_activeAdmin_showsAlertToThatAdmin() {
            // Given
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            TestAdmin subject = admins.createAdmin("test:VIEW");
            long id = createView(subject.id());

            // When
            MockHttpServletResponse response = reviewer.postJson(AUDIT_LOGS + "/" + id + "/explanation-requests",
                    ReviewTestSupport.json(ReviewTestSupport.body("note", "늦은 시각에 상세를 연 까닭을 기재해 주세요.")));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            AdminBrowser subjectBrowser = admins.login(subject);
            List<String> kinds = new ArrayList<>();
            for (JsonNode alert : subjectBrowser.json(subjectBrowser.get("/api/admin/dashboard/menu-alerts"))) {
                kinds.add(alert.path("kind")
                        .asString());
            }
            assertThat(kinds).contains("audit-explanation-requested");
        }

        @Test
        @DisplayName("내가 한 일에는 소명을 요청할 수 없다")
        void requestExplanation_ownAction_isRejected() {
            // Given
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            long id = createView(reviewer.admin()
                    .id());

            // When
            MockHttpServletResponse response = reviewer.postJson(AUDIT_LOGS + "/" + id + "/explanation-requests",
                    ReviewTestSupport.json(ReviewTestSupport.body("note", "확인 요청")));

            // Then
            assertThat(response.getStatus()).isEqualTo(400);
        }

        @Test
        @DisplayName("내가 한 일이고 다른 최고관리자가 있으면 그 사람이 확인하라고 알린다")
        void history_ownActionWithOtherSuperAdmin_isSelf() {
            // Given
            admins.createSuperAdmin();
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            long id = createView(reviewer.admin()
                    .id());

            // When
            JsonNode history = history(reviewer, id);

            // Then
            assertThat(history.path("explanationUnavailable")
                    .asString()).isEqualTo("self");
        }

        @Test
        @DisplayName("내가 한 일이고 다른 최고관리자가 없으면 직접 확인하라고 알리고, 확인 결과를 적을 수 있다")
        void history_ownActionWithoutOtherSuperAdmin_isSelfAloneAndRecordable() {
            // Given
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            long reviewerId = reviewer.admin()
                    .id();
            long id = createView(reviewerId);
            List<Long> others = suspendOtherAdmins(reviewerId);
            try {
                // When
                JsonNode history = history(reviewer, id);
                MockHttpServletResponse recorded = recordResult(reviewer, id, "LEGITIMATE", List.of("NONE"));

                // Then
                assertThat(history.path("explanationUnavailable")
                        .asString()).isEqualTo("self-alone");
                assertThat(recorded.getStatus()).isEqualTo(201);
            } finally {
                activate(others);
            }
        }

        /** 나를 뺀 사용 중인 계정을 정지하고 그 번호를 돌려준다. 다른 테스트가 만든 최고관리자가 남아 있기 때문이다. */
        private List<Long> suspendOtherAdmins(long me) {
            return ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET status = 'DISABLED' WHERE status = 'ACTIVE' AND id <> :me RETURNING id")
                    .param("me", me)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
        }

        private void activate(List<Long> ids) {
            if (ids.isEmpty()) {
                return;
            }
            ReviewTestSupport.db()
                    .sql("UPDATE kasl.admin_user SET status = 'ACTIVE' WHERE id IN (:ids)")
                    .param("ids", ids)
                    .update();
        }
    }

    @Nested
    @DisplayName("explain 테스트")
    class ExplainTest {

        private long createRequest(AdminBrowser reviewer, long auditLogId) {
            JsonNode request = reviewer.json(reviewer.postJson(AUDIT_LOGS + "/" + auditLogId
                    + "/explanation-requests", ReviewTestSupport.json(ReviewTestSupport.body("note", "사유를 적어 주세요."))));
            return request.path("id")
                    .asLong();
        }

        @Test
        @DisplayName("요청받은 관리자가 적은 소명은 그 기록의 확인 이력에 붙는다")
        void explain_requestedAdmin_attachesToHistory() {
            // Given
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            TestAdmin subject = admins.createAdmin("test:VIEW");
            long id = createView(subject.id());
            long requestId = createRequest(reviewer, id);
            AdminBrowser subjectBrowser = admins.login(subject);

            // When
            MockHttpServletResponse response = subjectBrowser.postJson(EXPLANATIONS + "/" + requestId, ReviewTestSupport
                    .json(ReviewTestSupport.body("note", "민원 처리 중 연락처를 확인했습니다.")));

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            JsonNode entries = history(reviewer, id).path("entries");
            assertThat(entries.get(1)
                    .path("kind")
                    .asString()).isEqualTo("EXPLANATION");
        }

        @Test
        @DisplayName("소명은 요청 하나에 한 번만 적는다")
        void explain_twice_isConflict() {
            // Given
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            TestAdmin subject = admins.createAdmin("test:VIEW");
            long requestId = createRequest(reviewer, createView(subject.id()));
            AdminBrowser subjectBrowser = admins.login(subject);
            subjectBrowser.postJson(EXPLANATIONS + "/" + requestId,
                    ReviewTestSupport.json(ReviewTestSupport.body("note",
                            "처음 적은 소명")));

            // When
            MockHttpServletResponse response = subjectBrowser.postJson(EXPLANATIONS + "/" + requestId,
                    ReviewTestSupport.json(ReviewTestSupport.body("note", "다시 적은 소명")));

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("다른 관리자가 받은 요청에는 소명을 적을 수 없다")
        void explain_otherAdminsRequest_isNotFound() {
            // Given
            AdminBrowser reviewer = admins.loginAsSuperAdmin();
            TestAdmin subject = admins.createAdmin("test:VIEW");
            long requestId = createRequest(reviewer, createView(subject.id()));
            AdminBrowser stranger = admins.loginWith("test:VIEW");

            // When
            MockHttpServletResponse response = stranger.postJson(EXPLANATIONS + "/" + requestId, ReviewTestSupport
                    .json(ReviewTestSupport.body("note", "대신 적음")));

            // Then
            assertThat(response.getStatus()).isEqualTo(404);
        }
    }

    @Nested
    @DisplayName("export 테스트")
    class ExportTest {

        @Test
        @DisplayName("점검 기록 내려받기에 확인 결과가 판단과 후속 조치의 이름으로 담긴다")
        void export_auditCheck_containsResult() {
            // Given
            AdminBrowser browser = admins.loginAsSuperAdmin()
                    .reauthenticate();
            long id = createView(admins.createAdmin("test:VIEW")
                    .id());
            recordResult(browser, id, "MISTAKE", List.of("TRAINING"));
            ReviewTestSupport.db()
                    .sql("UPDATE kasl_audit.audit_check SET recorded_at = :at")
                    .param("at", Timestamp.from(MONDAY_MORNING))
                    .update();

            // When
            String csv = unzipOne(browser.get(ReviewTestSupport.EXPORT
                    + "?reason=annual-report&kinds=AUDIT_CHECK&from=2025-12-01&to=2025-12-31"), "audit-check.csv");

            // Then
            assertThat(csv).contains("실수로 열람", "교육", "담당 팀장에게 전화로 확인함");
        }

        private static String unzipOne(MockHttpServletResponse response, String name) {
            assertThat(response.getStatus()).as("내려받기 응답")
                    .isEqualTo(200);
            try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(response.getContentAsByteArray()))) {
                for (ZipEntry entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (entry.getName()
                            .equals(name)) {
                        return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            throw new IllegalStateException("zip에 없는 파일: " + name);
        }
    }
}
