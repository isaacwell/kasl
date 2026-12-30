package dev.isaacwell.kasl.intrusion.internal;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 침해사고 기록 (정보통신망법 제48조의3·제48조의10): 최고관리자가 재인증 뒤 사고를 등록하고 신고·이용자 통지·피해구제 사항 제출을 기록한다. 시계는 2026-01-01 09:00(한국 시간)에서
 * 시작한다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients="
        + IntrusionIncidentsTest.OPS_EMAIL)
class IntrusionIncidentsTest {

    static final String OPS_EMAIL = "ops-0198@example.com";

    private static final String BASE = "/api/admin/intrusion-incidents";

    private static final String PRIVACY = "/api/admin/privacy-incidents";

    private static final String KNOWN_AT = "2025-12-10T00:00:00Z";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private IntrusionIncidents incidents;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    /** 영향과 장애가 없고 아무것도 하지 않은 사고. 값을 {@code 이름, JSON 값}의 짝으로 변경하거나 더한다. */
    private static String values(String... changes) {
        Map<String, String> fields = new TreeMap<>(Map.of("title", "\"화면 변조\"", "knownAt", "\"" + KNOWN_AT + "\"",
                "knownHow", "\"첫 화면이 변경된 것을 확인\"", "outage", "\"NO\"", "userInfoImpact", "\"NONE\"", "reportStatus",
                "\"PENDING\"", "userNoticeStatus", "\"PENDING\""));
        for (int i = 0; i < changes.length; i += 2) {
            fields.put(changes[i], changes[i + 1]);
        }
        List<String> pairs = new ArrayList<>();
        fields.forEach((name, value) -> pairs.add("\"" + name + "\":" + value));
        return "{" + String.join(",", pairs) + "}";
    }

    /** 종결할 수 있게 다 채운 사고. */
    private static String completeValues(String... changes) {
        List<String> all = new ArrayList<>(List.of("occurredNote", "\"12월 9일 밤\"", "cause", "\"취약한 플러그인\"", "damage",
                "\"첫 화면 변조\"", "response", "\"복구\"", "prevention", "\"플러그인 제거\"", "reportStatus", "\"REPORTED\"",
                "reportedAt", "\"2025-12-10T05:00:00Z\"", "userNoticeStatus", "\"NOT_REQUIRED\"", "userNoticeNote",
                "\"이용자 영향 없음\"", "reliefStatus", "\"SUBMITTED\"", "reliefSubmittedOn", "\"2025-12-20\""));
        all.addAll(List.of(changes));
        return values(all.toArray(String[]::new));
    }

    private static JsonNode open(AdminBrowser admin, String values) {
        MockHttpServletResponse response = admin.postJson(BASE, "{\"values\":" + values + "}");
        assertThat(response.getStatus()).as("등록 응답")
                .isEqualTo(201);
        return admin.json(response);
    }

    private static String openError(AdminBrowser admin, String values) {
        MockHttpServletResponse response = admin.postJson(BASE, "{\"values\":" + values + "}");
        return response.getStatus() + " " + admin.json(response)
                .path("errors")
                .path(0)
                .path("field")
                .asString();
    }

    private static MockHttpServletResponse post(AdminBrowser admin, long id, String action, long version) {
        return admin.postJson(BASE + "/" + id + "/" + action, "{\"version\":" + version + "}");
    }

    private static List<String> texts(JsonNode array) {
        List<String> found = new ArrayList<>();
        for (JsonNode item : array) {
            found.add(item.asString());
        }
        return found;
    }

    /** 외부의 불법 접근으로 생긴 유출 사고. 값을 더한다. */
    private static JsonNode openPrivacy(AdminBrowser admin, String intrusionReport) {
        MockHttpServletResponse response = admin.postJson(PRIVACY, "{\"title\":\"회원 정보 유출\",\"kind\":\"BREACH\","
                + "\"knownAt\":\"" + KNOWN_AT + "\",\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"OTHER\"],"
                + "\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"YES\",\"reportStatus\":\"PENDING\","
                + intrusionReport + "\"version\":0}");
        assertThat(response.getStatus()).as("유출 사고 등록 응답")
                .isEqualTo(201);
        return admin.json(response);
    }

    private static long id(JsonNode incident) {
        return incident.get("id")
                .asLong();
    }

    private static long version(JsonNode incident) {
        return incident.get("version")
                .asLong();
    }

    private static String ref(JsonNode privacy) {
        return "\"privacyIncident\":{\"id\":" + id(privacy) + ",\"version\":" + version(privacy) + "}";
    }

    private static long auditCount(String action) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private static String auditDetail(String action) {
        return TestArticles.db()
                .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = :action ORDER BY id DESC LIMIT 1")
                .param("action", action)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("open 테스트")
    class OpenTest {

        @Test
        @DisplayName("등록하면 알게 된 때부터 24시간을 신고 기한으로 보이고 감사 로그에 글 없이 남는다")
        void open_pending_showsDeadlineAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode incident = open(admin, values());

            // Then
            assertThat(incident.get("reportDeadline")
                    .asString()).isEqualTo("2025-12-11T00:00:00Z");
            assertThat(incident.get("values")
                    .get("reliefStatus")
                    .isNull()).isTrue();
            assertThat(auditDetail("intrusion.incident.open")).contains("PENDING")
                    .doesNotContain("첫 화면");
        }

        @ParameterizedTest(name = "{0} = {1} → {2}")
        @CsvSource(quoteCharacter = '\'', value = {
                "title, '\" \"', title",
                "knownAt, '\"2026-01-02T00:00:00Z\"', knownAt",
                "outage, null, outage",
                "outage, '\"YES\"', outageFrom",
                "userInfoImpact, null, userInfoImpact",
                "userInfoImpact, '\"OTHER\"', userInfoNote",
                "reportStatus, null, reportStatus",
                "reportStatus, '\"REPORTED\"', reportedAt",
                "reportStatus, '\"COVERED\"', reportNote",
                "reportStatus, '\"NOT_APPLICABLE\"', reportNote",
                "userNoticeStatus, null, userNoticeStatus",
                "userNoticeStatus, '\"NOTIFIED\"', userNoticedAt",
                "userNoticeStatus, '\"COVERED\"', userNoticeNote",
                "userNoticeStatus, '\"NOT_REQUIRED\"', userNoticeNote"})
        @DisplayName("빠졌거나 짝이 맞지 않는 값은 그 입력란의 오류로 받지 않는다")
        void open_missingValue_isRejected(String field, String value, String error) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String result = openError(admin, values(field, value));

            // Then
            assertThat(result).isEqualTo("400 " + error);
        }

        @Test
        @DisplayName("신고가 24시간을 넘겼으면 늦은 사유가 있어야 하고, 꼭 24시간이면 묻지 않는다")
        void open_reportedLate_asksReason() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String late = openError(admin, values("reportStatus", "\"REPORTED\"", "reportedAt",
                    "\"2025-12-11T00:00:01Z\""));
            JsonNode onTime = open(admin, values("reportStatus", "\"REPORTED\"", "reportedAt",
                    "\"2025-12-11T00:00:00Z\""));

            // Then
            assertThat(late).isEqualTo("400 lateReason");
            assertThat(onTime.get("values")
                    .get("reliefStatus")
                    .asString()).isEqualTo("PENDING");
        }

        @Test
        @DisplayName("최고관리자가 아니면 볼 수 없다")
        void list_byAdmin_isForbidden() {
            // Given
            AdminBrowser admin = admins.loginWith("privacy-requests:VIEW")
                    .reauthenticate();

            // When
            MockHttpServletResponse response = admin.get(BASE);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }

        @Test
        @DisplayName("화면이 사용하는 법정 값(신고 24시간, 장애 2시간, 제출 14일, 연장 14일)과 보관 햇수를 내준다")
        void profile_superAdmin_returnsLegalValues() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(profile.toString()).isEqualTo("{\"reportDeadlineHours\":24,\"noticeMinOutageHours\":2,"
                    + "\"reliefDeadlineDays\":14,\"reliefMaxExtensionDays\":14,\"retentionYears\":3}");
        }
    }

    @Nested
    @DisplayName("피해구제 사항 제출 테스트")
    class ReliefTest {

        @ParameterizedTest(name = "{0}에 신고 → {1}")
        @CsvSource({"2025-12-10T14:59:59Z, 2025-12-24", "2025-12-10T15:00:00Z, 2025-12-25"})
        @DisplayName("제출 기한은 신고한 한국 날짜부터 14일째 날이다")
        void reliefDeadline_reported_countsFromKoreanDate(String reportedAt, String deadline) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode incident = open(admin, values("reportStatus", "\"REPORTED\"", "reportedAt", "\"" + reportedAt
                    + "\""));

            // Then
            assertThat(incident.get("reliefDeadline")
                    .asString()).isEqualTo(deadline);
        }

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"2025-12-24, 400 reliefExtendedUntil", "2025-12-25, 201 ", "2026-01-07, 201 ",
                "2026-01-08, 400 reliefExtendedUntil"})
        @DisplayName("연장받은 기한은 14일이 지난 뒤부터 신고한 날 뒤 28일까지만 받는다")
        void open_extended_isLimited(String until, String expected) {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String result = openError(admin, values("reportStatus", "\"REPORTED\"", "reportedAt",
                    "\"2025-12-10T05:00:00Z\"", "reliefExtendedUntil", "\"" + until + "\""));

            // Then
            assertThat(result.strip()).isEqualTo(expected.strip());
        }

        @Test
        @DisplayName("다른 신고로 갈음했으면 제출은 묻되 기한은 계산하지 않는다")
        void reliefDeadline_covered_isAbsent() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode incident = open(admin, values("reportStatus", "\"COVERED\"", "reportNote", "\"다른 법률의 신고\""));

            // Then
            assertThat(incident.get("reliefDeadline")
                    .isNull()).isTrue();
            assertThat(incident.get("values")
                    .get("reliefStatus")
                    .asString()).isEqualTo("PENDING");
        }

        @Test
        @DisplayName("제출하지 않는 것으로 적으려면 사유가 있어야 한다")
        void open_notSubmitted_asksReason() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            String result = openError(admin, completeValues("reliefStatus", "\"NOT_SUBMITTED\""));

            // Then
            assertThat(result).isEqualTo("400 reliefNote");
        }
    }

    @Nested
    @DisplayName("noticeTargets 테스트")
    class NoticeTargetsTest {

        @ParameterizedTest(name = "{0} ~ {1}, 영향 {2} → {3}")
        @CsvSource(nullValues = "-", value = {
                "2025-12-10T00:00:00Z, 2025-12-10T01:59:59Z, NONE, ''",
                "2025-12-10T00:00:00Z, 2025-12-10T02:00:00Z, NONE, OUTAGE",
                "2025-12-31T22:00:00Z, -, NONE, OUTAGE",
                "2025-12-31T22:00:01Z, -, NONE, ''",
                "-, -, PERSONAL, USER_INFO",
                "-, -, UNKNOWN, USER_INFO",
                "2025-12-31T22:00:00Z, -, PERSONAL, 'OUTAGE,USER_INFO'"})
        @DisplayName("장애가 2시간 이상(이어지는 것 포함)이거나 이용자 정보에 영향이 있을 수 있으면 통지 대상이다")
        void noticeTargets_outageAndImpact_followDecree(String from, String until, String impact, String expected) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            String outageFrom = from == null ? "null" : "\"" + from + "\"";
            String outageUntil = until == null ? "null" : "\"" + until + "\"";

            // When
            JsonNode incident = open(admin, values("outage", from == null ? "\"NO\"" : "\"YES\"", "outageFrom",
                    outageFrom, "outageUntil", outageUntil, "userInfoImpact", "\"" + impact + "\""));

            // Then
            assertThat(String.join(",", texts(incident.get("noticeTargets")))).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("신고·통지·제출이 변경되면 감사 기록을 따로 남기고, 다른 화면이 읽은 옛 버전은 409다")
        void update_statuses_auditsAndLocks() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = id(open(admin, values()));
            String body = "{\"values\":" + completeValues() + ",\"version\":0}";

            // When
            MockHttpServletResponse saved = admin.putJson(BASE + "/" + id, body);
            MockHttpServletResponse stale = admin.putJson(BASE + "/" + id, body);

            // Then
            assertThat(List.of(saved.getStatus(), stale.getStatus())).containsExactly(200, 409);
            assertThat(List.of(auditCount("intrusion.incident.update"), auditCount("intrusion.incident.report"),
                    auditCount("intrusion.incident.notice"), auditCount("intrusion.incident.relief")))
                    .containsExactly(1L, 1L, 1L, 1L);
        }
    }

    @Nested
    @DisplayName("close 테스트")
    class CloseTest {

        @ParameterizedTest(name = "{0} = {1} → {2}")
        @CsvSource(quoteCharacter = '\'', value = {
                "occurredNote, null, OCCURRED_NOTE", "cause, null, CAUSE", "damage, null, DAMAGE",
                "response, null, RESPONSE", "prevention, null, PREVENTION",
                "userInfoImpact, '\"UNKNOWN\"', USER_INFO_IMPACT",
                "userInfoImpact, '\"PERSONAL\"', PRIVACY_INCIDENT_MISSING",
                "userNoticeStatus, '\"PENDING\"', USER_NOTICE", "reliefStatus, '\"PENDING\"', RELIEF",
                "reportStatus, '\"PENDING\"', REPORT"})
        @DisplayName("남은 것이 있으면 그 이름을 알리고 종결하지 않는다")
        void close_incomplete_isBlocked(String field, String value, String blocker) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode incident = open(admin, completeValues(field, value));

            // When
            MockHttpServletResponse response = post(admin, id(incident), "close", 0);

            // Then
            assertThat(texts(incident.get("closeBlockers"))).containsExactly(blocker);
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("이어지는 장애가 있으면 끝난 일시를 입력할 때까지 종결하지 않는다")
        void close_outageOngoing_isBlocked() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode incident = open(admin, completeValues("outage", "\"YES\"", "outageFrom",
                    "\"2025-12-10T00:00:00Z\""));

            // Then
            assertThat(texts(incident.get("closeBlockers"))).containsExactly("OUTAGE_UNTIL");
        }

        @Test
        @DisplayName("다 채웠으면 종결하고, 종결한 기록은 고칠 수 없고, 다시 열면 고칠 수 있다")
        void close_complete_closesAndReopens() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = id(open(admin, completeValues()));
            String body = "{\"values\":" + completeValues() + ",\"version\":";

            // When
            int closed = post(admin, id, "close", 0).getStatus();
            int edited = admin.putJson(BASE + "/" + id, body + "1}")
                    .getStatus();
            int reopened = post(admin, id, "reopen", 1).getStatus();
            int editedAgain = admin.putJson(BASE + "/" + id, body + "2}")
                    .getStatus();

            // Then
            assertThat(List.of(closed, edited, reopened, editedAgain)).containsExactly(200, 409, 200, 200);
            assertThat(List.of(auditCount("intrusion.incident.close"), auditCount("intrusion.incident.reopen")))
                    .containsExactly(1L, 1L);
        }
    }

    @Nested
    @DisplayName("유출 사고와의 연결 테스트")
    class LinkTest {

        @Test
        @DisplayName("침해사고 기록에 이어서 유출 사고를 열면 침해사고 신고를 받지 않고, 그 기한 알림도 뜨지 않으며, 보호위원회 신고 대상인 것은 그대로다")
        void openPrivacy_fromIntrusion_linksWithoutReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = id(open(admin, values("userInfoImpact", "\"PERSONAL\"")));

            // When
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"PENDING\",\"intrusionIncidentId\":" + id
                    + ",");

            // Then
            assertThat(privacy.get("intrusionIncidentId")
                    .asLong()).isEqualTo(id);
            assertThat(List.of(privacy.get("intrusionReportStatus")
                    .isNull(),
                    privacy.get("intrusionReportDeadline")
                            .isNull(),
                    privacy.get("reportRequired")
                            .asBoolean()))
                    .containsExactly(true, true, true);
            assertThat(alertKinds(admin)).contains("intrusion-incident-report-pending overdue",
                    "privacy-incident-report-pending overdue")
                    .noneMatch(kind -> kind.startsWith("privacy-incident-intrusion"));
            assertThat(auditCount("privacy.incident.intrusion-link")).isEqualTo(1);
        }

        @Test
        @DisplayName("종결한 침해사고 기록에는 이어서 열 수 없다")
        void openPrivacy_closedIntrusion_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = id(open(admin, completeValues()));
            post(admin, id, "close", 0);

            // When
            MockHttpServletResponse response = admin.postJson(PRIVACY, "{\"title\":\"유출\",\"kind\":\"BREACH\","
                    + "\"knownAt\":\"" + KNOWN_AT + "\",\"knownHow\":\"경위\",\"affectedGroups\":[\"OTHER\"],"
                    + "\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"YES\",\"reportStatus\":\"PENDING\","
                    + "\"intrusionIncidentId\":" + id + ",\"version\":0}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("유출 사고에서 침해사고 기록을 만들면 신고 기록을 옮겨 적고 유출 사고의 값은 비운다")
        void open_fromPrivacy_movesReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"REPORTED\","
                    + "\"intrusionReportedAt\":\"2025-12-10T05:00:00Z\",\"intrusionReportNote\":\"접수 1\",");
            String values = values("userInfoImpact", "\"PERSONAL\"", "reportStatus", "\"REPORTED\"", "reportedAt",
                    "\"2025-12-10T05:00:00Z\"", "reportNote", "\"접수 1\"");

            // When
            MockHttpServletResponse response = admin.postJson(BASE, "{\"values\":" + values + "," + ref(privacy) + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(201);
            assertThat(admin.json(response)
                    .get("privacyIncidents")
                    .get(0)
                    .get("title")
                    .asString()).isEqualTo("회원 정보 유출");
            JsonNode after = admin.json(admin.get(PRIVACY + "/" + id(privacy)));
            assertThat(List.of(after.get("intrusionReportStatus")
                    .isNull(),
                    after.get("intrusionReportNote")
                            .isNull()))
                    .containsExactly(true, true);
            assertThat(auditDetail("intrusion.incident.link")).doesNotContain("discarded");
        }

        @Test
        @DisplayName("이미 있는 기록과 연결할 때 이 기록의 신고가 \"아직 안 함\"이면 유출 사고의 신고를 옮긴다")
        void link_pendingReport_takesPrivacyReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode intrusion = open(admin, values());
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"REPORTED\","
                    + "\"intrusionReportedAt\":\"2025-12-10T05:00:00Z\",\"intrusionReportNote\":\"접수 2\",");

            // When
            JsonNode linked = admin.json(admin.postJson(BASE + "/" + id(intrusion) + "/privacy-incidents", "{" + ref(
                    privacy) + ",\"version\":0}"));

            // Then
            JsonNode values = linked.get("values");
            assertThat(List.of(values.get("reportStatus")
                    .asString(),
                    values.get("reportNote")
                            .asString(),
                    values.get("reliefStatus")
                            .asString(),
                    linked.get("reliefDeadline")
                            .asString()))
                    .containsExactly("REPORTED", "접수 2", "PENDING", "2025-12-24");
            assertThat(auditDetail("intrusion.incident.link")).contains("\"report_moved\": true");
        }

        @Test
        @DisplayName("둘 다 신고 기록이 있으면 이 기록의 값을 두고 유출 사고의 값은 감사 로그에 남긴다")
        void link_bothReported_keepsOwnAndAuditsOther() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode intrusion = open(admin, completeValues());
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"NOT_APPLICABLE\","
                    + "\"intrusionReportNote\":\"따로 신고함\",");

            // When
            JsonNode linked = admin.json(admin.postJson(BASE + "/" + id(intrusion) + "/privacy-incidents", "{" + ref(
                    privacy) + ",\"version\":0}"));

            // Then
            assertThat(linked.get("values")
                    .get("reportStatus")
                    .asString()).isEqualTo("REPORTED");
            assertThat(auditDetail("intrusion.incident.link")).contains("NOT_APPLICABLE", "따로 신고함");
        }

        @Test
        @DisplayName("이미 연결한 유출 사고나 외부의 불법 접근이 아닌 유출 사고, 옛 버전은 연결하지 않는다")
        void link_notLinkable_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode intrusion = open(admin, values());
            String url = BASE + "/" + id(intrusion) + "/privacy-incidents";
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"PENDING\",");
            JsonNode internal = admin.json(admin.postJson(PRIVACY,
                    "{\"title\":\"분실\",\"kind\":\"BREACH\",\"knownAt\":\""
                            + KNOWN_AT
                            + "\",\"knownHow\":\"경위\",\"affectedGroups\":[\"OTHER\"],\"sensitiveOrUnique\":\"NO\","
                            + "\"externalIntrusion\":\"NO\",\"reportStatus\":\"PENDING\",\"version\":0}"));
            String stale = "{\"privacyIncident\":{\"id\":" + id(privacy) + ",\"version\":7},\"version\":";

            // When
            List<Integer> statuses = List.of(admin.postJson(url, stale + "0}")
                    .getStatus(),
                    admin.postJson(url, "{" + ref(internal) + ",\"version\":0}")
                            .getStatus(),
                    admin.postJson(url, "{" + ref(privacy) + ",\"version\":0}")
                            .getStatus(),
                    admin.postJson(url,
                            "{\"privacyIncident\":{\"id\":" + id(privacy) + ",\"version\":1},\"version\":1}")
                            .getStatus());

            // Then
            assertThat(statuses).containsExactly(409, 409, 200, 409);
        }

        @Test
        @DisplayName("연결한 유출 사고가 열려 있으면 침해사고를 종결하지 않고, 유출 사고의 종결은 침해사고 신고를 묻지 않는다")
        void close_linkedPrivacyOpen_isBlocked() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"PENDING\",");
            JsonNode intrusion = admin.json(admin.postJson(BASE, "{\"values\":" + completeValues("userInfoImpact",
                    "\"PERSONAL\"") + "," + ref(privacy) + "}"));
            List<String> blockedWhileOpen = texts(intrusion.get("closeBlockers"));

            // When
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_incident SET status = 'CLOSED', closed_at = now(), mitigation = '조치'")
                    .update();
            int closed = post(admin, id(intrusion), "close", version(intrusion)).getStatus();

            // Then
            assertThat(blockedWhileOpen).containsExactly("PRIVACY_INCIDENT_OPEN");
            assertThat(closed).isEqualTo(200);
        }
    }

    private static List<String> alertKinds(AdminBrowser admin) {
        List<String> found = new ArrayList<>();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            String kind = alert.get("kind")
                    .asString();
            if (kind.contains("incident")) {
                found.add(kind + " " + alert.get("reason")
                        .asString());
            }
        }
        return found;
    }

    @Nested
    @DisplayName("알림 테스트")
    class AlertTest {

        @Test
        @DisplayName("신고, 이용자 통지, 피해구제 사항 제출이 남으면 점검 알림이 뜨고 기록하면 사라진다")
        void reviewAlerts_pendingDuties_showAndClear() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            JsonNode pending = open(admin, values("userInfoImpact", "\"UNKNOWN\""));
            JsonNode reported = open(admin, values("reportStatus", "\"REPORTED\"", "reportedAt",
                    "\"2025-12-10T05:00:00Z\"", "userNoticeStatus", "\"NOT_REQUIRED\"", "userNoticeNote", "\"없음\""));
            JsonNode covered = open(admin, values("reportStatus", "\"COVERED\"", "reportNote", "\"다른 신고\""));
            List<String> before = alertKinds(admin);

            // When
            for (JsonNode incident : List.of(pending, reported, covered)) {
                admin.putJson(BASE + "/" + id(incident), "{\"values\":" + completeValues() + ",\"version\":0}");
            }

            // Then
            assertThat(before).containsExactlyInAnyOrder("intrusion-incident-report-pending overdue",
                    "intrusion-incident-follow-up notice", "intrusion-incident-follow-up relief-overdue",
                    "intrusion-incident-follow-up relief-undated");
            assertThat(alertKinds(admin)).isEmpty();
        }

        @Test
        @DisplayName("신고하지 않은 사고가 있으면 신고할 사이트와 함께 운영 알림 메일을 6시간마다 보낸다")
        void alert_reportPending_mailsEverySixHours() {
            // Given
            open(createSuperAdmin(), values());

            // When
            boolean first = incidents.alert();
            boolean again = incidents.alert();
            clock.set(Instant.parse("2026-01-01T06:00:00Z"));
            boolean later = incidents.alert();
            outbox.deliverPending();

            // Then
            assertThat(List.of(first, again, later)).containsExactly(true, false, true);
            assertThat(mails.lastTo(OPS_EMAIL)
                    .text()).contains("https://www.boho.or.kr", "침해사고 기록");
        }
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeTest {

        private long createClosed(AdminBrowser admin) {
            long id = id(open(admin, completeValues()));
            post(admin, id, "close", 0);
            return id;
        }

        @Test
        @DisplayName("종결한 뒤 선택한 기간이 지난 기록을 지우고 건수를 감사 로그에 남긴다")
        void purgeExpired_afterRetention_deletesAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            createClosed(admin);
            open(admin, values());
            clock.set(Instant.parse("2028-12-31T23:59:59Z"));
            long early = incidents.purgeExpired();
            clock.set(Instant.parse("2029-01-01T00:00:01Z"));

            // When
            long purged = incidents.purgeExpired();

            // Then
            assertThat(List.of(early, purged, incidents.count(null))).containsExactly(0L, 1L, 1L);
            assertThat(auditDetail("intrusion.incident.purge")).contains("\"count\": 1");
        }

        @Test
        @DisplayName("연결한 유출 사고가 남아 있으면 지우지 않고, 유출 사고를 지운 뒤 지운다")
        void purgeExpired_linkedPrivacyRemains_keeps() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createClosed(admin);
            JsonNode privacy = openPrivacy(admin, "\"intrusionReportStatus\":\"PENDING\",");
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_incident SET intrusion_report_status = NULL, intrusion_incident_id = :id")
                    .param("id", id)
                    .update();
            clock.set(Instant.parse("2029-06-01T00:00:00Z"));

            // When
            long kept = incidents.purgeExpired();
            TestArticles.db()
                    .sql("DELETE FROM kasl.privacy_incident WHERE id = :id")
                    .param("id", id(privacy))
                    .update();
            long purged = incidents.purgeExpired();

            // Then
            assertThat(List.of(kept, purged)).containsExactly(0L, 1L);
        }
    }
}
