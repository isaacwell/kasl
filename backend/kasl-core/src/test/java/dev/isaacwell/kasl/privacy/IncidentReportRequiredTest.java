package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.INCIDENTS;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.OTHER_TEXT;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.ok;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/** 통지한 뒤에 바뀌는 보호위원회 신고 대상의 판단(시행령 제40조 ① 1호). 이용자라는 사실이 민감정보가 아닌 사이트이라 사람 수로 판단한다. */
@KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.legal.sensitive-membership=no")
class IncidentReportRequiredTest {

    private static final String POSSIBILITY = "\"kind\":\"POSSIBILITY\"";

    private static final String BREACH = "\"kind\":\"BREACH\"";

    private static final String UPDATE = "\"kind\":\"FOLLOW_UP\",\"purpose\":\"UPDATE\"";

    private static final String NOT_LEAKED = "\"kind\":\"NOT_LEAKED\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private PrivacyIncidents incidents;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
    }

    private AdminBrowser createSuperAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static String incident(String kind, String more) {
        return "{\"title\":\"시험 사고\",\"kind\":\"" + kind + "\",\"knownAt\":\"2026-01-01T00:00:00Z\","
                + "\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"OTHER\"],\"subjectEstimate\":2,"
                + "\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"NO\"," + more;
    }

    private static JsonNode read(AdminBrowser admin, long id) {
        return ok(admin, admin.get(INCIDENTS + "/" + id));
    }

    private static long version(AdminBrowser admin, long id) {
        return read(admin, id).get("version")
                .asLong();
    }

    private static JsonNode save(AdminBrowser admin, long id, String body) {
        return ok(admin, admin.putJson(INCIDENTS + "/" + id, body + ",\"version\":" + version(admin, id) + "}"));
    }

    private static MockHttpServletResponse close(AdminBrowser admin, long id, String more) {
        return admin.postJson(INCIDENTS + "/" + id + "/close", "{\"mitigation\":\"비밀번호 초기화\"" + more + ",\"version\":"
                + version(admin, id) + "}");
    }

    /** 직접 알림의 기록. */
    private static void createManualNotice(AdminBrowser admin, long id, String kind, int count) {
        ok(admin, admin.postJson(INCIDENTS + "/" + id + "/notices", "{\"channel\":\"MANUAL\"," + kind
                + ",\"noticedAt\":\"2026-01-01T00:00:00Z\",\"manualMethod\":\"전화\",\"recipientCount\":" + count
                + "," + OTHER_TEXT + ",\"version\":" + version(admin, id) + "}"));
    }

    /** "신고 대상 아님"으로 적은 사고. */
    private static String notRequired(String kind, String more) {
        return incident(kind, "\"reportStatus\":\"NOT_REQUIRED\",\"reportNote\":\"두 명이라 대상이 아님\"" + more);
    }

    private static long openNotRequired(AdminBrowser admin, String kind) {
        return admin.json(admin.postJson(INCIDENTS, notRequired(kind, ",\"version\":0}")))
                .get("id")
                .asLong();
    }

    @Nested
    @DisplayName("recordManual 테스트")
    class RecordManualTest {

        @Test
        @DisplayName("유출되지 않았다고 알린 사람은 1천 명이 넘어도 신고 대상의 수에 넣지 않는다 (시행령 제40조 ① 1호)")
        void recordManual_manyNotLeaked_doesNotRequireReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openNotRequired(admin, "POSSIBILITY");
            createManualNotice(admin, id, POSSIBILITY, 1500);
            save(admin, id, notRequired("BREACH", ",\"breachConfirmedAt\":\"" + clock.instant() + "\""));

            // When
            createManualNotice(admin, id, BREACH, 400);
            createManualNotice(admin, id, NOT_LEAKED, 1100);

            // Then
            JsonNode incident = read(admin, id);
            assertThat(incident.at("/tally/leastPeople") + " " + incident.at("/tally/subjects") + " " + incident.get(
                    "reportRequired")).isEqualTo("1500 400 false");
        }

        @Test
        @DisplayName("유출됐다고 적은 추가 통지로 새로 알린 사람까지 1천 명이 넘으면 신고 대상이 되고 다시 알린다 (시행령 제40조 ① 1호)")
        void recordManual_followUpOverThreshold_requiresReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openNotRequired(admin, "BREACH");
            createManualNotice(admin, id, BREACH, 600);
            int before = incidents.due()
                    .reportPending();

            // When
            createManualNotice(admin, id, UPDATE, 1500);

            // Then
            JsonNode incident = read(admin, id);
            assertThat(before + " " + incident.at("/tally/leastSubjects") + " " + incident.get("reportRequired") + " "
                    + incidents.due()
                            .reportPending())
                    .isEqualTo("0 1500 true 1");
        }

        @Test
        @DisplayName("유출 가능성을 말하는 추가 통지는 1천 명이 넘어도, 유출로 바뀐 뒤에도 신고 대상의 수에 넣지 않는다")
        void recordManual_possibilityFollowUpOverThreshold_doesNotRequireReport() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openNotRequired(admin, "POSSIBILITY");
            createManualNotice(admin, id, POSSIBILITY, 600);

            // When
            createManualNotice(admin, id, UPDATE, 1500);
            save(admin, id, notRequired("BREACH", ",\"breachConfirmedAt\":\"" + clock.instant() + "\""));

            // Then
            JsonNode incident = read(admin, id);
            assertThat(incident.at("/tally/leastSubjects") + " " + incident.get("reportRequired")).isEqualTo("0 false");
        }
    }

    @Nested
    @DisplayName("close 테스트")
    class CloseTest {

        @Test
        @DisplayName("\"신고 대상 아님\"으로 적은 뒤 1천 명 이상에게 유출을 알리면 아직 신고하지 않은 사고로 다뤄 기한 알림에 넣고, 신고해야 종결된다")
        void close_notRequiredBecameRequired_isConflict() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openNotRequired(admin, "BREACH");
            int before = incidents.due()
                    .reportPending();
            createManualNotice(admin, id, BREACH, 1500);
            PrivacyIncidents.Due due = incidents.due();
            String confirmed = ",\"noticeCoverageConfirmed\":true";

            // When
            MockHttpServletResponse refused = close(admin, id, confirmed);
            save(admin, id,
                    incident("BREACH", "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"2026-01-01T00:00:00Z\""));
            int closed = close(admin, id, confirmed).getStatus();

            // Then
            assertThat(List.of(before + " " + due.reportPending(), String.valueOf(refused.getStatus()), String.valueOf(
                    closed))).containsExactly("0 1", "409", "200");
            assertThat(admin.json(refused)
                    .toString()).contains("신고한 뒤 신고 기록을 수정해 주세요");
        }
    }
}
