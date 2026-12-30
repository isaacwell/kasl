package dev.isaacwell.kasl.privacy;

import dev.isaacwell.kasl.legal.RetentionChoices;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.OTHER_TEXT;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.createFormNotice;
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
import dev.isaacwell.kasl.testapp.TestForms;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 유출 사고·통지 기록 (개인정보 보호법 제34조, 시행령 제39조·제40조): 최고관리자가 재인증 뒤 사고를 열고, 신고와 통지를 경로마다 적는다. 폼 메일 경로는 고른 폼의 제출자에게 주소마다 한 통을
 * 보낸다. 메일은 테스트용 발송기가 받는다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.ops-alert.recipients="
        + PrivacyIncidentsTest.OPS_EMAIL)
class PrivacyIncidentsTest {

    static final String OPS_EMAIL = "ops-0199@example.com";

    private static final String BASE = "/api/admin/privacy-incidents";

    private static final String INCIDENT = "{\"title\":\"시험 사고\",\"kind\":\"BREACH\","
            + "\"knownAt\":\"2026-01-01T00:00:00Z\",\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"FORM_SUBMITTERS\"],"
            + "\"subjectEstimate\":2,\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"NO\","
            + "\"reportStatus\":\"PENDING\",\"version\":0}";

    /** 지난 사고를 알게 된 때. 통지 기한은 72시간 뒤인 2025-12-23T00:00:00Z다. */
    private static final String KNOWN_AT = "2025-12-20T00:00:00Z";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private PrivacyIncidents incidents;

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

    private static long openIncident(AdminBrowser admin) {
        return admin.json(admin.postJson(BASE, INCIDENT))
                .get("id")
                .asLong();
    }

    /** 알게 된 지 12일이 지난 사고. 신고는 안 때에 했다. */
    private static long openPastIncident(AdminBrowser admin) {
        return admin.json(admin.postJson(BASE, INCIDENT.replace("2026-01-01T00:00:00Z", KNOWN_AT)
                .replace("\"reportStatus\":\"PENDING\"", "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"" + KNOWN_AT
                        + "\"")))
                .get("id")
                .asLong();
    }

    private static String noticedField(@Nullable String noticedAt) {
        return noticedAt == null ? "" : "\"noticedAt\":\"" + noticedAt + "\",";
    }

    private static String manual(@Nullable String noticedAt) {
        return "{\"kind\":\"BREACH\",\"channel\":\"MANUAL\"," + noticedField(noticedAt)
                + "\"manualMethod\":\"전화\",\"version\":0," + OTHER_TEXT + "}";
    }

    private static String posting(@Nullable String noticedAt, String until) {
        return posting(noticedAt, until, 0);
    }

    private static String posting(@Nullable String noticedAt, String until, long version) {
        return "{\"kind\":\"BREACH\",\"channel\":\"POSTING\"," + noticedField(noticedAt)
                + "\"postingLocation\":\"홈페이지 공지사항\",\"postingUntil\":\"" + until + "\",\"version\":" + version + ","
                + OTHER_TEXT
                + "}";
    }

    private void createSubmission(String email) {
        // 처리방침을 시행하기 전에는 받지 않는다
        admins.enforceRequiredDocuments();
        String body = "{\"values\":{\"name\":\"김가상\",\"email\":\"" + email + "\",\"message\":\"문의합니다.\"},"
                + "\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}";
        assertThat(admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY
                        + "/submissions", body)
                .getStatus()).as("제출 응답")
                .isEqualTo(201);
    }

    private static String formTarget() {
        return "{\"forms\":[{\"formKey\":\"" + TestForms.INQUIRY + "\"}],\"from\":\"2025-12-01T00:00:00Z\","
                + "\"until\":\"2026-01-02T00:00:00Z\"}";
    }

    @Nested
    @DisplayName("open 테스트")
    class OpenTest {

        @Test
        @DisplayName("사고를 열면 안 때부터 72시간을 통지·신고 기한으로 보이고 감사 로그에 남는다")
        void open_breach_recordsAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, INCIDENT);

            // Then
            JsonNode body = admin.json(response);
            assertThat(List.of(String.valueOf(response.getStatus()), body.get("status")
                    .asString(),
                    body.get("noticeDeadline")
                            .asString(),
                    body.get("reportDeadline")
                            .asString(),
                    body.get("intrusionReportDeadline")
                            .asString(),
                    body.get("reportRequired")
                            .asString(),
                    String.valueOf(PrivacyRequestsTest.auditCount(
                            "privacy.incident.open"))))
                    .containsExactly("201", "OPEN", "2026-01-04T00:00:00Z", "2026-01-04T00:00:00Z",
                            "2026-01-02T00:00:00Z", "true", "1");
        }

        @Test
        @DisplayName("입력 확인에 쓰는 법정 값(기한 72·72·24시간, 신고 대상 1천 명, 게시 30일)을 ComplianceDefaults에서, 기록의 보관 해 수를 사이트가 고른 값에서 내준다")
        void profile_superAdmin_returnsComplianceDefaults() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode profile = admin.json(admin.get(BASE + "/profile"));

            // Then
            assertThat(profile.toString()).isEqualTo("{\"noticeDeadlineHours\":72,\"reportDeadlineHours\":72,"
                    + "\"intrusionReportDeadlineHours\":24,\"reportMinSubjects\":1000,\"postingMinDays\":30,"
                    + "\"retentionYears\":" + RetentionChoices.RECOMMENDED_RECORD_YEARS + "}");
        }

        @Test
        @DisplayName("민감정보·고유식별정보가 유출됐으면 신고 대상 아님을 고를 수 없다 (시행령 제40조 ①)")
        void open_sensitiveNotRequired_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE, INCIDENT.replace(
                    "\"sensitiveOrUnique\":\"NO\"", "\"sensitiveOrUnique\":\"YES\"")
                    .replace("\"reportStatus\":\"PENDING\"", "\"reportStatus\":\"NOT_REQUIRED\","
                            + "\"reportNote\":\"신고 대상 아님\""));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 reportStatus");
        }

        @Test
        @DisplayName("최고관리자가 아니면 사고 기록을 볼 수 없다")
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
        @DisplayName("신고를 아직 안 함으로 둔 사고는 점검 알림에 사고 기록 화면으로 가는 알림으로 뜬다")
        void reviewAlerts_reportPending_showsAlert() {
            // Given
            openIncident(createSuperAdmin());
            AdminBrowser superAdmin = admins.loginAsSuperAdmin();

            // When
            JsonNode alerts = superAdmin.json(superAdmin.get("/api/admin/dashboard/review-alerts"));

            // Then
            List<String> found = new ArrayList<>();
            for (JsonNode alert : alerts) {
                found.add(alert.get("kind")
                        .asString() + " "
                        + alert.get("link")
                                .asString());
            }
            assertThat(found).contains("privacy-incident-report-pending privacy-incidents");
        }

        @Test
        @DisplayName("신고를 아직 안 함으로 둔 사고의 운영 알림 메일은 신고할 사이트의 주소를 적는다")
        void alert_reportPending_mailsReportSites() {
            // Given
            openIncident(createSuperAdmin());

            // When
            boolean sent = incidents.alert();

            // Then
            outbox.deliverPending();
            assertThat(sent).isTrue();
            assertThat(mails.lastTo(OPS_EMAIL)
                    .text()).contains("신고 대상 아님\"으로 표시한 뒤에 신고 대상이 된 사고도 포함됩니다", "https://www.privacy.go.kr",
                            "개인정보 유출신고",
                            "https://www.boho.or.kr", "침해사고 신고");
        }
    }

    @Nested
    @DisplayName("recordNotice 테스트")
    class RecordNoticeTest {

        @Test
        @DisplayName("홈페이지 게시는 30일 이상이어야 한다 (시행령 제39조 ③)")
        void recordNotice_shortPosting_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/notices", "{\"kind\":\"BREACH\","
                    + "\"channel\":\"POSTING\",\"noticedAt\":\"2026-01-01T00:00:00Z\","
                    + "\"postingLocation\":\"홈페이지 공지사항\",\"postingUntil\":\"2026-01-30\",\"version\":0," + OTHER_TEXT
                    + "}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 postingUntil");
        }

        @Test
        @DisplayName("30일 게시를 적으면 통지가 사고에 더해진다")
        void recordNotice_posting_isAdded() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin);

            // When
            JsonNode incident = admin.json(admin.postJson(BASE + "/" + id + "/notices", "{\"kind\":\"BREACH\","
                    + "\"channel\":\"POSTING\",\"noticedAt\":\"2026-01-01T00:00:00Z\","
                    + "\"postingLocation\":\"홈페이지 공지사항\",\"postingUntil\":\"2026-01-31\",\"version\":0," + OTHER_TEXT
                    + "}"));

            // Then
            assertThat(incident.get("notices")
                    .get(0)
                    .get("channel")
                    .asString()).isEqualTo("POSTING");
        }

        @Test
        @DisplayName("직접 알린 때는 기록한 시각이 아니라 적은 때로 남고, 그때가 감사 로그에도 남는다")
        void recordNotice_manual_keepsActualTime() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);

            // When
            JsonNode incident = admin.json(admin.postJson(BASE + "/" + id + "/notices", manual(
                    "2025-12-20T01:30:00Z")));

            // Then
            String audited = TestArticles.db()
                    .sql("SELECT detail ->> 'noticed_at' FROM kasl_audit.audit_log"
                            + " WHERE action = 'privacy.incident.notice'")
                    .query((result, row) -> String.valueOf(result.getString(1)))
                    .single();
            assertThat(List.of(incident.at("/notices/0/sentAt")
                    .asString(), audited)).containsExactly("2025-12-20T01:30:00Z", "2025-12-20T01:30:00Z");
        }

        @Test
        @DisplayName("게시를 시작한 때를 한 번 적으면 게시 시작 날짜는 그때의 한국 날짜로 남는다")
        void recordNotice_posting_startsOnKoreanDate() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);

            // When: 한국 시간으로 12월 21일 0시 30분
            JsonNode incident = admin.json(admin.postJson(BASE + "/" + id + "/notices", posting(
                    "2025-12-20T15:30:00Z", "2026-01-20")));

            // Then
            assertThat(List.of(incident.at("/notices/0/sentAt")
                    .asString(),
                    incident.at("/notices/0/postingFrom")
                            .asString(),
                    incident.at("/notices/0/postingUntil")
                            .asString()))
                    .containsExactly("2025-12-20T15:30:00Z", "2025-12-21", "2026-01-20");
        }

        @Test
        @DisplayName("게시 기간 30일은 시작한 한국 날짜부터 센다")
        void recordNotice_postingShorterByKoreanDate_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/notices", posting(
                    "2025-12-20T15:30:00Z", "2026-01-19"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 postingUntil");
        }

        @ParameterizedTest(name = "{0} {1} → {2}")
        @CsvSource({"MANUAL, 2025-12-19T23:59:59Z, 400 noticedAt", "MANUAL, 2025-12-20T00:00:00Z, 200 ",
                "MANUAL, 2026-01-01T00:00:00Z, 200 ", "MANUAL, 2026-01-01T00:00:01Z, 400 noticedAt",
                "POSTING, 2025-12-19T23:59:59Z, 400 noticedAt", "POSTING, 2026-01-01T00:00:01Z, 400 noticedAt",
                "MANUAL, , 400 noticedAt", "POSTING, , 400 noticedAt"})
        @DisplayName("알린 때는 안 때부터 지금까지의 시각만 받고, 비우면 받지 않는다")
        void recordNotice_noticedAtBoundaries(String channel, @Nullable String noticedAt, String expected) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/notices", "MANUAL".equals(channel)
                    ? manual(noticedAt)
                    : posting(noticedAt, "2026-03-01"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)
                    .strip()).isEqualTo(expected.strip());
        }

        @Test
        @DisplayName("같은 화면에서 기록을 두 번 보내면 두 번째는 409이고 통지는 한 번만 남는다")
        void recordNotice_sameVersionTwice_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);
            int first = admin.postJson(BASE + "/" + id + "/notices", manual("2025-12-20T01:30:00Z"))
                    .getStatus();

            // When
            int second = admin.postJson(BASE + "/" + id + "/notices", manual("2025-12-20T01:30:00Z"))
                    .getStatus();

            // Then
            int notices = admin.json(admin.get(BASE + "/" + id))
                    .get("notices")
                    .size();
            assertThat(first + " " + second + " " + notices).isEqualTo("200 409 1");
        }

        @Test
        @DisplayName("통지를 적어도 사고의 마지막 수정자와 수정 시각은 그대로다: 사고의 내용을 고친 것이 아니다")
        void recordNotice_manual_doesNotTouchUpdatedAt() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);
            String sql = "SELECT coalesce(updated_at::text, '') || '|' || coalesce(updated_by_name, '')"
                    + " FROM kasl.privacy_incident";
            String before = TestArticles.db()
                    .sql(sql)
                    .query(String.class)
                    .single();

            // When
            long version = admin.json(admin.postJson(BASE + "/" + id + "/notices", manual("2025-12-20T01:30:00Z")))
                    .get("version")
                    .asLong();

            // Then
            assertThat(TestArticles.db()
                    .sql(sql)
                    .query(String.class)
                    .single() + " " + version).isEqualTo(before + " 1");
        }
    }

    @Nested
    @DisplayName("formNotice 테스트")
    class FormNoticeTest {

        @Test
        @DisplayName("미리 보기는 제출 수와 보낼 주소 수를 알려 주고, 같은 주소의 제출은 한 통으로 센다")
        void preview_sameAddress_countsOneMail() {
            // Given
            createSubmission("visitor-0199@example.com");
            createSubmission("Visitor-0199@example.com");
            outbox.deliverPending();
            mails.clear();
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin);

            // When
            JsonNode preview = admin.json(admin.postJson(BASE + "/" + id + "/form-notices/preview", formTarget()));
            outbox.deliverPending();

            // Then
            assertThat(preview.get("submissionCount")
                    .asInt() + "/"
                    + preview.get("mailCount")
                            .asInt()
                    + "/" + mails.all()
                            .size())
                    .isEqualTo("2/1/0");
        }

        @Test
        @DisplayName("보내면 주소마다 통지 메일이 가고, 받은 제출과 감사 로그의 정보주체 참조가 남는다")
        void send_formSubmitters_deliversAndRecords() {
            // Given
            createSubmission("visitor-0199@example.com");
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin);

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/form-notices",
                    createFormNotice(admin, id, formTarget()));
            outbox.deliverPending();

            // Then
            long recipients = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl.privacy_incident_form_recipient")
                    .query((result, row) -> result.getLong(1))
                    .single();
            assertThat(admin.json(response)
                    .at("/notices/0/audience")
                    .asString()).as("통지 표의 대상은 폼 키가 아니라 폼 이름")
                    .isEqualTo("시험 문의");
            assertThat(List.of(String.valueOf(response.getStatus()), mails.lastTo("visitor-0199@example.com")
                    .text()
                    .contains("이름, 이메일 주소") ? "mail" : "none", String.valueOf(recipients), String.valueOf(
                            PrivacyRequestsTest.auditCount("privacy.incident.form-notice.send"))))
                    .containsExactly("200", "mail", "1", "1");
        }

        @Test
        @DisplayName("같은 화면에서 통지를 두 번 보내면 두 번째는 409이고 메일은 한 통만 간다")
        void send_sameVersionTwice_sendsOnce() {
            // Given
            createSubmission("visitor-0199@example.com");
            outbox.deliverPending();
            mails.clear();
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin);
            String body = createFormNotice(admin, id, formTarget());
            int first = admin.postJson(BASE + "/" + id + "/form-notices", body)
                    .getStatus();

            // When
            int second = admin.postJson(BASE + "/" + id + "/form-notices", body)
                    .getStatus();
            outbox.deliverPending();

            // Then
            int notices = admin.json(admin.get(BASE + "/" + id))
                    .get("notices")
                    .size();
            assertThat(first + " " + second + " " + notices + " " + mails.all()
                    .size()).isEqualTo("200 409 1 1");
        }
    }

    @Nested
    @DisplayName("close 테스트")
    class CloseTest {

        @Test
        @DisplayName("종결한 사고에는 통지를 더 적을 수 없다")
        void recordNotice_closedIncident_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(BASE, INCIDENT.replace("\"reportStatus\":\"PENDING\"",
                    "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"2026-01-01T00:00:00Z\"")))
                    .get("id")
                    .asLong();
            admin.postJson(BASE + "/" + id + "/notices", "{\"kind\":\"BREACH\",\"channel\":\"MANUAL\","
                    + "\"noticedAt\":\"2026-01-01T00:00:00Z\",\"manualMethod\":\"전화\",\"version\":0," + OTHER_TEXT
                    + "}");
            long version = admin.json(admin.get(BASE + "/" + id))
                    .get("version")
                    .asLong();
            int closed = admin.postJson(BASE + "/" + id + "/close", "{\"mitigation\":\"비밀번호 초기화\","
                    + "\"noticeCoverageConfirmed\":true,\"version\":" + version + "}")
                    .getStatus();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + "/" + id + "/notices", "{\"kind\":\"BREACH\","
                    + "\"channel\":\"MANUAL\",\"manualMethod\":\"전화\",\"version\":" + (version + 1) + "," + OTHER_TEXT
                    + "}");

            // Then
            assertThat(closed + " " + response.getStatus()).isEqualTo("200 409");
        }

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"2025-12-23T00:00:00Z, 200", "2025-12-23T00:00:01Z, 400 lateReason"})
        @DisplayName("늦은 사유는 기록한 때가 아니라 실제로 알린 때가 안 때부터 72시간을 넘었을 때만 받는다 (시행령 제39조 ①)")
        void close_lateReason_followsActualNoticeTime(String noticedAt, String expected) {
            // Given: 기록하는 지금은 안 때부터 72시간이 훨씬 지났다
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);
            admin.postJson(BASE + "/" + id + "/notices", manual(noticedAt));

            // When
            MockHttpServletResponse response = close(admin, id, CONFIRMED);

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)
                    .strip()).isEqualTo(expected);
        }

        @Test
        @DisplayName("통지를 여럿 적었으면 적은 순서와 상관없이 가장 이른 때가 첫 통지다")
        void close_laterRecordOfEarlierNotice_isNotLate() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);
            admin.postJson(BASE + "/" + id + "/notices", manual("2025-12-28T00:00:00Z"));
            int before = close(admin, id, CONFIRMED).getStatus();
            admin.postJson(BASE + "/" + id + "/notices", posting("2025-12-22T00:00:00Z", "2026-02-01", 1));

            // When
            MockHttpServletResponse response = close(admin, id, CONFIRMED);

            // Then
            assertThat(before + " " + response.getStatus()).isEqualTo("400 200");
        }

        @Test
        @DisplayName("폼 제출자에게만 메일로 알리고 회원에게 알린 기록이 없으면 종결할 수 없고, 확인란으로도 넘어갈 수 없다 (제34조 ①)")
        void close_groupWithoutAnyNotice_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createMailedIncident(admin, "\"MEMBERS\",\"FORM_SUBMITTERS\"");

            // When
            MockHttpServletResponse response = close(admin, id, CONFIRMED);

            // Then
            assertThat(response.getStatus() + " " + admin.json(response)
                    .get("detail")
                    .asString()).isEqualTo("409 통지 기록이 없는 유출 대상이 있어 종결할 수 없습니다. 통지하거나 통지한 사실을 기록해 주세요.");
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"MANUAL", "POSTING"})
        @DisplayName("메일 통지가 없는 유출 대상이 있고 직접 알림이나 게시 기록이 있으면, 그 대상에게도 알렸다고 확인해야 종결된다")
        void close_groupWithoutMailNotice_requiresConfirmation(String channel) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createMailedIncident(admin, "\"MEMBERS\",\"FORM_SUBMITTERS\"");
            admin.postJson(BASE + "/" + id + "/notices", "MANUAL".equals(channel)
                    ? manual("2026-01-01T00:00:00Z").replace("\"version\":0", "\"version\":1")
                    : posting("2026-01-01T00:00:00Z", "2026-02-01", 1));

            // When
            MockHttpServletResponse without = close(admin, id, "");
            MockHttpServletResponse confirmed = close(admin, id, CONFIRMED);

            // Then
            String audited = TestArticles.db()
                    .sql("SELECT (detail ->> 'groups_without_mail_notice') || ' ' || (detail ->> 'coverage_confirmed')"
                            + " FROM kasl_audit.audit_log WHERE action = 'privacy.incident.close'")
                    .query(String.class)
                    .single();
            assertThat(List.of(PrivacyRequestsTest.errorField(admin, without), String.valueOf(confirmed.getStatus()),
                    audited)).containsExactly("400 noticeCoverageConfirmed", "200", "[\"MEMBERS\"] true");
        }

        @Test
        @DisplayName("모든 유출 대상에게 메일로 통지했으면 확인 없이 종결된다")
        void close_everyGroupMailed_needsNoConfirmation() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createMailedIncident(admin, "\"FORM_SUBMITTERS\"");

            // When
            MockHttpServletResponse response = close(admin, id, "");

            // Then
            assertThat(response.getStatus()).isEqualTo(200);
        }

        @Test
        @DisplayName("잘못 선택한 유출 대상을 사고 정보에서 빼면 확인 없이 종결된다")
        void close_wrongGroupRemoved_isClosed() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createMailedIncident(admin, "\"MEMBERS\",\"FORM_SUBMITTERS\"");
            int before = close(admin, id, CONFIRMED).getStatus();
            admin.putJson(BASE + "/" + id, reportedIncident("\"FORM_SUBMITTERS\"").replace("\"version\":0",
                    "\"version\":1"));

            // When
            MockHttpServletResponse response = close(admin, id, "");

            // Then
            assertThat(before + " " + response.getStatus()).isEqualTo("409 200");
        }

        @Test
        @DisplayName("이메일 주소가 없어 통지하지 못한 사람이 있으면 직접 알림이나 게시를 기록해야 종결된다 (시행령 제39조 ③)")
        void close_unknownContacts_requiresPosting() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createMailedIncident(admin, "\"FORM_SUBMITTERS\"");
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_incident_notice SET unknown_contact_count = 2")
                    .update();
            int before = close(admin, id, CONFIRMED).getStatus();
            admin.postJson(BASE + "/" + id + "/notices", posting("2026-01-01T00:00:00Z", "2026-02-01", 1));

            // When
            MockHttpServletResponse response = close(admin, id, "");

            // Then
            assertThat(before + " " + response.getStatus()).isEqualTo("409 200");
        }

        @Test
        @DisplayName("메일 경로가 없는 그 밖의 사람만 유출 대상이면 직접 알림을 기록하고 확인해 종결한다")
        void close_groupWithoutChannel_isClosedByManualNotice() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = admin.json(admin.postJson(BASE, reportedIncident("\"OTHER\"")))
                    .get("id")
                    .asLong();
            admin.postJson(BASE + "/" + id + "/notices", manual("2026-01-01T00:00:00Z"));

            // When
            List<Integer> statuses = List.of(close(admin, id, "").getStatus(), close(admin, id, CONFIRMED)
                    .getStatus());

            // Then
            assertThat(statuses).containsExactly(400, 200);
        }

        private static final String CONFIRMED = ",\"noticeCoverageConfirmed\":true";

        private static String reportedIncident(String groups) {
            return INCIDENT.replace("\"FORM_SUBMITTERS\"", groups)
                    .replace("\"reportStatus\":\"PENDING\"",
                            "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"2026-01-01T00:00:00Z\"");
        }

        /** 그 무리의 사고를 열고 폼 제출자에게 메일로 통지한다. */
        private long createMailedIncident(AdminBrowser admin, String groups) {
            createSubmission("visitor-0199@example.com");
            long id = admin.json(admin.postJson(BASE, reportedIncident(groups)))
                    .get("id")
                    .asLong();
            assertThat(admin.postJson(BASE + "/" + id + "/form-notices", createFormNotice(admin, id, formTarget()))
                    .getStatus()).as("통지 응답")
                    .isEqualTo(200);
            return id;
        }

        private static MockHttpServletResponse close(AdminBrowser admin, long id, String extra) {
            long version = admin.json(admin.get(BASE + "/" + id))
                    .get("version")
                    .asLong();
            return admin.postJson(BASE + "/" + id + "/close", "{\"mitigation\":\"비밀번호 초기화\"" + extra
                    + ",\"version\":" + version + "}");
        }
    }

    @Nested
    @DisplayName("reopen 테스트")
    class ReopenTest {

        /** 직접 알림을 기록하고 종결한 사고. 버전은 2다. */
        private static long createClosedIncident(AdminBrowser admin) {
            long id = openPastIncident(admin);
            admin.postJson(BASE + "/" + id + "/notices", manual("2025-12-20T01:30:00Z"));
            assertThat(close(admin, id, 1).getStatus()).as("종결 응답")
                    .isEqualTo(200);
            return id;
        }

        private static MockHttpServletResponse close(AdminBrowser admin, long id, long version) {
            return admin.postJson(BASE + "/" + id + "/close", "{\"mitigation\":\"비밀번호 초기화\","
                    + "\"noticeCoverageConfirmed\":true,\"version\":" + version + "}");
        }

        private static MockHttpServletResponse reopen(AdminBrowser admin, long id, long version) {
            return admin.postJson(BASE + "/" + id + "/reopen", "{\"version\":" + version + "}");
        }

        @Test
        @DisplayName("종결한 사고를 다시 열면 조치 내역은 남고 종결 시각은 비며 감사 로그에 남는다")
        void reopen_closedIncident_opensAndAudits() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createClosedIncident(admin);

            // When
            JsonNode incident = admin.json(reopen(admin, id, 2));

            // Then
            assertThat(List.of(incident.path("status")
                    .asString(),
                    String.valueOf(incident.path("closedAt")
                            .isNull()),
                    incident.path("mitigation")
                            .asString(),
                    String.valueOf(PrivacyRequestsTest.auditCount("privacy.incident.reopen"))))
                    .containsExactly("OPEN", "true", "비밀번호 초기화", "1");
        }

        @Test
        @DisplayName("다시 연 사고에는 추가 통지를 적고 다시 종결할 수 있다 (시행령 제39조 ②)")
        void reopen_thenFollowUpNotice_canCloseAgain() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createClosedIncident(admin);
            reopen(admin, id, 2);

            // When
            int noticed = admin.postJson(BASE + "/" + id + "/notices", manual("2026-01-01T00:00:00Z").replace(
                    "\"version\":0", "\"version\":3"))
                    .getStatus();
            int closed = close(admin, id, 4).getStatus();

            // Then
            assertThat(noticed + " " + closed).isEqualTo("200 200");
        }

        @Test
        @DisplayName("버전이 다르거나 종결하지 않은 사고는 다시 열지 않는다")
        void reopen_staleOrOpenIncident_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long closed = createClosedIncident(admin);
            long open = openIncident(admin);

            // When
            List<Integer> statuses = List.of(reopen(admin, closed, 1).getStatus(), reopen(admin, open, 0)
                    .getStatus());

            // Then
            assertThat(statuses).containsExactly(409, 409);
        }

        @Test
        @DisplayName("재인증하지 않으면 다시 열 수 없다")
        void reopen_withoutReauth_isForbidden() {
            // Given
            long id = createClosedIncident(createSuperAdmin());

            // When
            MockHttpServletResponse response = reopen(admins.loginAsSuperAdmin(), id, 2);

            // Then
            assertThat(response.getStatus()).isEqualTo(403);
        }
    }

    @Nested
    @DisplayName("due 테스트")
    class DueTest {

        @Test
        @DisplayName("일부 유출 대상에게만 통지한 사고도 통지 기한 알림에 세고, 모두에게 통지한 사고는 세지 않는다")
        void due_partiallyNotifiedIncident_isCounted() {
            // Given
            createSubmission("visitor-0199@example.com");
            AdminBrowser admin = createSuperAdmin();
            for (String groups : List.of("\"MEMBERS\",\"FORM_SUBMITTERS\"", "\"FORM_SUBMITTERS\"")) {
                long id = admin.json(admin.postJson(BASE, INCIDENT.replace("\"FORM_SUBMITTERS\"", groups)))
                        .get("id")
                        .asLong();
                admin.postJson(BASE + "/" + id + "/form-notices", createFormNotice(admin, id, formTarget()));
            }

            // When
            PrivacyIncidents.Due due = incidents.due();

            // Then
            assertThat(due.noticeSoon() + " " + due.noticeOverdue()).isEqualTo("1 0");
        }
    }

    @Nested
    @DisplayName("update 테스트")
    class UpdateTest {

        @Test
        @DisplayName("열린 사고의 정보와 신고 기록을 고치면 저장되고 고친 일과 신고가 감사 로그에 남는다")
        void update_openIncident_savesInfoAndReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin);

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/" + id, INCIDENT.replace("시험 사고", "고친 사고")
                    .replace("\"reportStatus\":\"PENDING\"", "\"reportStatus\":\"REPORTED\","
                            + "\"reportedAt\":\"2026-01-01T00:00:00Z\",\"reportNote\":\"접수번호 1\""));

            // Then
            JsonNode saved = admin.json(admin.get(BASE + "/" + id));
            assertThat(List.of(String.valueOf(response.getStatus()), saved.get("title")
                    .asString(),
                    saved.get("reportStatus")
                            .asString(),
                    saved.get("reportNote")
                            .asString(),
                    String.valueOf(PrivacyRequestsTest.auditCount(
                            "privacy.incident.update")),
                    String.valueOf(PrivacyRequestsTest.auditCount(
                            "privacy.incident.report"))))
                    .containsExactly("200", "고친 사고", "REPORTED", "접수번호 1", "1", "1");
        }

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"2025-12-20T01:30:00Z, 200", "2025-12-20T01:30:01Z, 400 knownAt"})
        @DisplayName("통지를 적은 뒤에는 안 때를 첫 통지보다 늦게 고칠 수 없다: 알기 전에 알린 기록이 되지 않는다")
        void update_knownAtAfterFirstNotice_isRejected(String knownAt, String expected) {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPastIncident(admin);
            admin.postJson(BASE + "/" + id + "/notices", manual("2025-12-20T01:30:00Z"));

            // When
            MockHttpServletResponse response = admin.putJson(BASE + "/" + id, INCIDENT.replace("2026-01-01T00:00:00Z",
                    knownAt)
                    .replace("\"version\":0", "\"version\":1"));

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)
                    .strip()).isEqualTo(expected);
        }
    }
}
