package dev.isaacwell.kasl.privacy;

import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.INCIDENTS;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.OTHER_TEXT;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.answers;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.confirmed;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.createDraft;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.draftPath;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.leaked;
import static dev.isaacwell.kasl.privacy.NoticeDraftFixture.ok;
import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.settings.SettingChange;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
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
 * 유출 통지가 엉뚱한 사람에게 가거나, 사실과 다른 글로 나가거나, 닿지 않았는데 알린 것으로 남지 않는지를 실제 DB와 발송 대기로 본다(개인정보 보호법 제34조, 시행령 제39조~제39조의3).
 */
// 다른 통지문 테스트와 같은 설정이라 앱을 하나 더 띄우지 않는다.
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json", "kasl.i18n.locales=ko,en",
        "kasl.admin.path=/mgr-test01", "kasl.seo.indexing=true"})
class IncidentNoticeSafetyTest {

    private static final String FIRST = "first-0199@example.com";

    private static final String SECOND = "second-0199@example.com";

    private static final String POSSIBILITY = "\"kind\":\"POSSIBILITY\"";

    private static final String BREACH = "\"kind\":\"BREACH\"";

    private static final String NOT_LEAKED = "\"kind\":\"NOT_LEAKED\"";

    private static final String UPDATE = "\"kind\":\"FOLLOW_UP\",\"purpose\":\"UPDATE\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Settings settings;

    @Autowired
    private PrivacyIncidents incidents;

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

    private static String incident(String kind, String groups, String more) {
        return "{\"title\":\"시험 사고\",\"kind\":\"" + kind + "\",\"knownAt\":\"2026-01-01T00:00:00Z\","
                + "\"knownHow\":\"시험용 경위\",\"affectedGroups\":[\"" + groups + "\"],\"subjectEstimate\":2,"
                + "\"sensitiveOrUnique\":\"NO\",\"externalIntrusion\":\"NO\",\"reportStatus\":\"REPORTED\","
                + "\"reportedAt\":\"2026-01-01T00:00:00Z\"" + more;
    }

    private static long openIncident(AdminBrowser admin, String kind, String groups) {
        return admin.json(admin.postJson(INCIDENTS, incident(kind, groups, ",\"version\":0}")))
                .get("id")
                .asLong();
    }

    private static JsonNode read(AdminBrowser admin, long id) {
        return ok(admin, admin.get(INCIDENTS + "/" + id));
    }

    private static long version(AdminBrowser admin, long id) {
        return read(admin, id).get("version")
                .asLong();
    }

    /** 유출 가능성으로 적은 사고의 종류를 유출로 바꾼다. */
    private static MockHttpServletResponse confirmBreach(AdminBrowser admin, long id, String confirmedAt) {
        return admin.putJson(INCIDENTS + "/" + id, incident("BREACH", "FORM_SUBMITTERS", confirmedAt + ",\"version\":"
                + version(admin, id) + "}"));
    }

    private static String confirmedAt(Instant at) {
        return ",\"breachConfirmedAt\":\"" + at + "\"";
    }

    /** 문의 폼의 제출 하나. 접수 안내 메일은 비운다. */
    private void createSubmission(String email) {
        admins.enforceRequiredDocuments();
        assertThat(admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                        "{\"values\":{\"name\":\"김가상\",\"email\":\"" + email + "\",\"message\":\"문의합니다.\"},"
                                + "\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}")
                .getStatus()).as("제출 응답")
                .isEqualTo(201);
        outbox.deliverPending();
        mails.clear();
    }

    private static String target(String more) {
        return "{\"forms\":[{\"formKey\":\"" + TestForms.INQUIRY + "\"}],\"from\":\"2025-12-01T00:00:00Z\","
                + "\"until\":\"2026-02-01T00:00:00Z\"" + more + "}";
    }

    private static MockHttpServletResponse send(AdminBrowser admin, long id, String target) {
        return send(admin, id, target, confirmed(admin, id, target));
    }

    private static MockHttpServletResponse send(AdminBrowser admin, long id, String target, String confirmed) {
        return admin.postJson(INCIDENTS + "/" + id + "/form-notices", "{\"target\":" + target + "," + confirmed
                + ",\"version\":" + version(admin, id) + "}");
    }

    /** 통지문을 만들어 모든 폼 제출자에게 보내고 메일까지 전송한다. */
    private void createSentNotice(AdminBrowser admin, long id, String kind) {
        createDraft(admin, id, kind);
        ok(admin, send(admin, id, target("")));
        outbox.deliverPending();
    }

    private static JsonNode formPreview(AdminBrowser admin, long id, String target) {
        return ok(admin, admin.postJson(INCIDENTS + "/" + id + "/form-notices/preview", target)).get("notice");
    }

    private static String intro(AdminBrowser admin, long id) {
        return ok(admin, admin.get(draftPath(id))).at("/draft/texts/ALL/ko/blocks/intro")
                .asString();
    }

    private static MockHttpServletResponse close(AdminBrowser admin, long id, String more) {
        return admin.postJson(INCIDENTS + "/" + id + "/close", "{\"mitigation\":\"비밀번호 초기화\"" + more + ",\"version\":"
                + version(admin, id) + "}");
    }

    private static String code(AdminBrowser admin, MockHttpServletResponse response) {
        return response.getStatus() + " " + admin.json(response)
                .path("code")
                .asString("");
    }

    private List<String> recipients() {
        return mails.all()
                .stream()
                .map(mail -> mail.to())
                .sorted()
                .toList();
    }

    private static String delivery(AdminBrowser admin, long id) {
        return read(admin, id).at("/notices/0/mail")
                .toString();
    }

    @Nested
    @DisplayName("사고의 종류 테스트")
    class IncidentKindTest {

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"POSSIBILITY, BREACH", "BREACH, POSSIBILITY"})
        @DisplayName("통지문을 작성한 뒤 사고의 종류를 바꾸면 옛 종류의 통지문은 400이고 메일이 한 통도 가지 않는다 (시행령 제39조의3 ②)")
        void send_kindChangedAfterDraft_sendsNothing(String before, String after) {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, before, "FORM_SUBMITTERS");
            createDraft(admin, id, "\"kind\":\"" + before + "\"");
            ok(admin, admin.putJson(INCIDENTS + "/" + id, incident(after, "FORM_SUBMITTERS", confirmedAt(clock
                    .instant()) + ",\"version\":0}")));
            JsonNode preview = formPreview(admin, id, target(""));

            // When
            MockHttpServletResponse response = send(admin, id, target(""));
            outbox.deliverPending();

            // Then
            assertThat(List.of(preview.get("problems")
                    .toString(), PrivacyRequestsTest.errorField(admin, response), recipients().toString()))
                    .containsExactly("[\"kind\"]", "400 draft", "[]");
        }

        @Test
        @DisplayName("유출 가능성을 알린 뒤 유출을 확인하면 확인한 때가 꼭 있고, 그때부터 72시간을 유출 통지의 기한으로 보인다 (시행령 제39조의3)")
        void update_possibilityToBreach_requiresConfirmedAt() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            clock.advance(Duration.ofDays(2));
            admin = createSuperAdmin();

            // When
            String without = PrivacyRequestsTest.errorField(admin, confirmBreach(admin, id, ""));
            String beforeKnown = PrivacyRequestsTest.errorField(admin, confirmBreach(admin, id, confirmedAt(Instant
                    .parse("2025-12-31T23:59:59Z"))));
            JsonNode saved = ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));

            // Then
            assertThat(List.of(without, beforeKnown, saved.get("noticeDeadline")
                    .asString(),
                    saved.get("breachNoticeDeadline")
                            .asString()))
                    .containsExactly("400 breachConfirmedAt", "400 breachConfirmedAt", "2026-01-04T00:00:00Z",
                            "2026-01-06T00:00:00Z");
        }

        @Test
        @DisplayName("유출 가능성만 알린 사고에서 유출을 확인했으면 유출 통지를 해야 종결되고, 72시간을 넘겨 알렸으면 그 까닭이 있어야 한다")
        void close_breachAfterPossibility_requiresBreachNotice() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            clock.advance(Duration.ofHours(73));
            admin = createSuperAdmin();
            PrivacyIncidents.Due due = incidents.due();
            int before = close(admin, id, "").getStatus();
            createSentNotice(admin, id, BREACH);

            // When
            String without = PrivacyRequestsTest.errorField(admin, close(admin, id, ""));
            int closed = close(admin, id, ",\"lateReason\":\"확인할 수 없었습니다\"").getStatus();

            // Then
            assertThat(List.of(String.valueOf(due.noticeOverdue()), String.valueOf(before), without, String.valueOf(
                    closed))).containsExactly("1", "409", "400 lateReason", "200");
        }

        @Test
        @DisplayName("추가 통지는 앞서 알린 것이 유출 가능성이면 가능성으로, 유출이면 유출로 적는다")
        void start_followUp_followsPreviousNotice() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);

            // When
            createSentNotice(admin, id, UPDATE);
            String possible = mails.lastTo(FIRST)
                    .text();
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            createSentNotice(admin, id, BREACH);
            createSentNotice(admin, id, UPDATE);
            String confirmed = mails.lastTo(FIRST)
                    .text();

            // Then
            assertThat(possible).contains("개인정보 유출 가능성이 있는 건에 대해", "실제로 유출되었는지는 아직 확인되지 않았습니다")
                    .doesNotContain("개인정보 유출 건");
            assertThat(confirmed).contains("개인정보 유출 건에 대해")
                    .doesNotContain("가능성");
        }
    }

    @Nested
    @DisplayName("보호위원회 신고 테스트")
    class ReportTest {

        /** 외부 불법 접근이 의심되고 아직 신고하지 않은 사고. 유출이면 신고 대상이다. 침해사고는 안 때에 신고했다. */
        private static String unreported(String kind, String more) {
            return incident(kind, "FORM_SUBMITTERS", more).replace("\"externalIntrusion\":\"NO\"",
                    "\"externalIntrusion\":\"UNKNOWN\",\"intrusionReportStatus\":\"REPORTED\","
                            + "\"intrusionReportedAt\":\"2026-01-01T00:00:00Z\"")
                    .replace("\"reportStatus\":\"REPORTED\",\"reportedAt\":\"2026-01-01T00:00:00Z\"",
                            "\"reportStatus\":\"PENDING\"");
        }

        private static long openPossibility(AdminBrowser admin) {
            MockHttpServletResponse response = admin.postJson(INCIDENTS, unreported("POSSIBILITY",
                    ",\"version\":0}"));
            assertThat(response.getStatus()).isEqualTo(201);
            return admin.json(response)
                    .get("id")
                    .asLong();
        }

        private static JsonNode save(AdminBrowser admin, long id, String body) {
            return ok(admin, admin.putJson(INCIDENTS + "/" + id, body + ",\"version\":" + version(admin, id) + "}"));
        }

        @Test
        @DisplayName("신고 기한은 유출을 확인한 때부터 72시간이라, 가능성을 안 지 72시간이 지난 뒤 확인하고 바로 신고하면 늦은 사유를 묻지 않는다 (시행령 제40조 ①)")
        void update_reportedSoonAfterConfirmation_isNotLate() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPossibility(admin);
            clock.advance(Duration.ofDays(10));
            admin = createSuperAdmin();
            String confirmed = confirmedAt(clock.instant());

            // When
            JsonNode breach = save(admin, id, unreported("BREACH", confirmed));
            PrivacyIncidents.Due due = incidents.due();
            clock.advance(Duration.ofHours(1));
            admin = createSuperAdmin();
            JsonNode reported = save(admin, id, unreported("BREACH", confirmed).replace(
                    "\"reportStatus\":\"PENDING\"", "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"" + clock.instant()
                            + "\""));

            // Then
            assertThat(List.of(breach.get("reportDeadline")
                    .asString(),
                    breach.get("reportRequired")
                            .asString(),
                    due.reportPending() + " " + due.reportOverdue(), reported.get("reportStatus")
                            .asString()))
                    .containsExactly("2026-01-14T00:00:00Z", "true", "1 0", "REPORTED");
        }

        @Test
        @DisplayName("유출을 확인한 뒤 72시간을 넘겨 신고하면 늦은 사유를 받는다")
        void update_reportedLateAfterConfirmation_requiresReason() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPossibility(admin);
            String confirmed = confirmedAt(clock.instant());
            save(admin, id, unreported("BREACH", confirmed));
            clock.advance(Duration.ofHours(73));
            admin = createSuperAdmin();

            // When
            MockHttpServletResponse response = admin.putJson(INCIDENTS + "/" + id, unreported("BREACH", confirmed)
                    .replace("\"reportStatus\":\"PENDING\"", "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"" + clock
                            .instant() + "\"")
                    + ",\"version\":" + version(admin, id) + "}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 lateReason");
        }

        @Test
        @DisplayName("유출 가능성만 있는 동안에는 신고를 재촉하지 않고, 유출되지 않은 것으로 확인해 알렸으면 신고하지 않은 채로 종결한다 (시행령 제39조의3 ③)")
        void close_possibilityEndedAsNotLeaked_needsNoReport() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openPossibility(admin);
            createSentNotice(admin, id, POSSIBILITY);
            clock.advance(Duration.ofDays(10));
            admin = createSuperAdmin();
            createSentNotice(admin, id, NOT_LEAKED);
            PrivacyIncidents.Due due = incidents.due();

            // When
            JsonNode closed = ok(admin, close(admin, id, ""));

            // Then
            assertThat(List.of(due.reportPending() + " " + due.reportOverdue(), closed.get("status")
                    .asString(),
                    closed.get("reportStatus")
                            .asString(),
                    closed.get("reportRequired")
                            .asString(),
                    closed.get("reportDeadline")
                            .toString()))
                    .containsExactly("0 0", "CLOSED", "PENDING", "false", "null");
        }

        @Test
        @DisplayName("유출 가능성만 있는 동안 스스로 신고한 사실은 기록되고, 늦은 사유를 묻지 않는다")
        void update_possibilityReportedVoluntarily_isRecorded() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPossibility(admin);
            clock.advance(Duration.ofDays(10));
            admin = createSuperAdmin();

            // When
            JsonNode saved = save(admin, id, unreported("POSSIBILITY", "").replace("\"reportStatus\":\"PENDING\"",
                    "\"reportStatus\":\"REPORTED\",\"reportedAt\":\"" + clock.instant() + "\""));

            // Then
            assertThat(saved.get("reportedAt")
                    .asString()).isEqualTo("2026-01-11T00:00:00Z");
        }

        @Test
        @DisplayName("유출을 확인한 사고는 신고하지 않으면 종결할 수 없다")
        void close_confirmedBreachUnreported_isConflict() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openPossibility(admin);
            createSentNotice(admin, id, POSSIBILITY);
            save(admin, id, unreported("BREACH", confirmedAt(clock.instant())));
            createSentNotice(admin, id, BREACH);

            // When
            MockHttpServletResponse response = close(admin, id, "");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }

        @Test
        @DisplayName("통지문을 작성한 뒤 사고의 종류가 바뀌었으면 그 통지문으로 알렸다고 기록하지 못한다")
        void recordManual_kindChangedAfterDraft_isRejected() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openPossibility(admin);
            long draft = createDraft(admin, id, POSSIBILITY);
            save(admin, id, unreported("BREACH", confirmedAt(clock.instant())));

            // When
            MockHttpServletResponse response = admin.postJson(INCIDENTS + "/" + id + "/notices",
                    "{\"channel\":\"MANUAL\",\"source\":\"DRAFT\",\"variant\":\"ALL\",\"draftVersion\":" + draft
                            + ",\"noticedAt\":\"2026-01-01T00:00:00Z\",\"manualMethod\":\"전화\",\"version\":"
                            + version(admin, id) + "}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)).isEqualTo("400 source");
        }
    }

    @Nested
    @DisplayName("buildPosting 테스트")
    class BuildPostingTest {

        @Test
        @DisplayName("유출된 사람이 있는 사고에서는 유출되지 않았다는 홈페이지 게시문을 만들지 않는다: 유출된 사람도 그 글을 읽는다")
        void buildPosting_notLeakedAfterBreach_isConflict() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            long draft = createDraft(admin, id, NOT_LEAKED);

            // When
            MockHttpServletResponse response = admin.postJson(NoticeDraftFixture.draftPath(id) + "/posting",
                    "{\"version\":" + draft + "}");

            // Then
            assertThat(response.getStatus()).isEqualTo(409);
        }
    }

    @Nested
    @DisplayName("앞선 통지의 날짜 테스트")
    class PreviousDateTest {

        private static String manual(String kind, Instant at, long version) {
            return "{\"channel\":\"MANUAL\"," + kind + ",\"noticedAt\":\"" + at + "\",\"manualMethod\":\"전화\","
                    + OTHER_TEXT
                    + ",\"version\":" + version + "}";
        }

        @Test
        @DisplayName("유출이 아니라는 통지는 그 뒤의 추가 통지가 아니라 유출 가능성을 알린 날을 적는다")
        void start_notLeakedAfterUpdate_usesPossibilityDate() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            clock.advance(Duration.ofDays(1));
            admin = createSuperAdmin();
            createSentNotice(admin, id, UPDATE);

            // When
            createDraft(admin, id, NOT_LEAKED);

            // Then
            assertThat(intro(admin, id)).contains("2026년 1월 1일에 유출 가능성 안내를 받으셨다면");
        }

        @Test
        @DisplayName("앞서 알린 날이 받는 사람마다 다르면 날짜를 빼고 \"앞서\"라고만 적는다")
        void start_differentNoticeDates_hasNoDate() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createSentNotice(admin, id, BREACH);
            clock.advance(Duration.ofDays(1));
            admin = createSuperAdmin();
            ok(admin, admin.postJson(INCIDENTS + "/" + id + "/notices", manual(BREACH, clock.instant(), version(admin,
                    id))));

            // When
            createDraft(admin, id, UPDATE);

            // Then
            assertThat(intro(admin, id)).contains("앞서 이 건의 통지를 받으셨다면")
                    .doesNotContain("2026년");
        }
    }

    @Nested
    @DisplayName("인터넷 주소 테스트")
    class LinkTest {

        @ParameterizedTest(name = "{0} → {1}")
        @CsvSource({"example.com/login 에서 확인, 400 blocks.closing", "bit.ly/abc, 400 blocks.closing",
                "evil.kr에서 확인, 400 blocks.closing", "example.museum/a, 400 blocks.closing",
                "help-0199@example.org로 보내 주세요, 200", "2026.3.14.에 확인했습니다, 200", "v1.2를 사용합니다, 200",
                "안내드립니다.확인해 주세요, 200", "www2.example.org에서 보냈습니다, 200"})
        @DisplayName("메일 프로그램이 링크로 바꾸는 글은 막고, 이메일 주소와 날짜와 사이트의 이름은 막지 않는다")
        void saveTexts_linkLikeText_isRejected(String text, String expected) {
            // Given
            settings.set(SiteSettings.SITE_NAME, "ko", "www2.example.org", SettingChange.withoutReason());
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            long version = createDraft(admin, id);

            // When
            MockHttpServletResponse response = admin.putJson(draftPath(id) + "/texts",
                    "{\"variant\":\"ALL\",\"locale\":\"ko\",\"blocks\":{\"closing\":\"" + text + "\"},\"version\":"
                            + version + "}");

            // Then
            assertThat(PrivacyRequestsTest.errorField(admin, response)
                    .strip()).isEqualTo(expected);
        }
    }

    @Nested
    @DisplayName("받는 사람 테스트")
    class RecipientsTest {

        @Test
        @DisplayName("확인 창을 띄운 사이에 받는 사람이 늘면 409이고 메일이 한 통도 가지 않으며, 새 수로 다시 확인하면 간다")
        void send_recipientsChanged_isConflict() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            String old = confirmed(admin, id, target(""));
            createSubmission(SECOND);

            // When
            String changed = code(admin, send(admin, id, target(""), old));
            outbox.deliverPending();
            String none = recipients().toString();
            JsonNode incident = ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(List.of(changed, none, incident.at("/notices/0/recipientCount")
                    .toString(), recipients().toString())).containsExactly("409 recipients-changed", "[]", "2",
                            List.of(FIRST, SECOND)
                                    .toString());
        }

        @Test
        @DisplayName("사고 기록의 유출 대상이 아닌 폼 제출자에게는 통지문이 한 벌이어도 보내지 않는다")
        void send_groupNotAffected_sendsNothing() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "MEMBERS");
            createDraft(admin, id);
            JsonNode preview = formPreview(admin, id, target(""));

            // When
            MockHttpServletResponse response = send(admin, id, target(""));
            outbox.deliverPending();

            // Then
            assertThat(List.of(preview.get("problems")
                    .toString(), PrivacyRequestsTest.errorField(admin, response), recipients().toString()))
                    .containsExactly("[\"group\"]", "400 draft", "[]");
        }

        @Test
        @DisplayName("앞선 통지를 받은 사람에게만 보내기로 하면 그 뒤에 제출한 사람에게는 가지 않는다")
        void send_previousNoticeOnly_skipsNewSubmitters() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createSubmission(SECOND);
            createDraft(admin, id, NOT_LEAKED);
            JsonNode view = ok(admin, admin.get(draftPath(id)));

            // When
            ok(admin, send(admin, id, target(",\"previousNoticeOnly\":true")));
            outbox.deliverPending();

            // Then
            assertThat(view.get("previousGroups")
                    .toString()).isEqualTo("[\"FORM_SUBMITTERS\"]");
            assertThat(recipients()).containsExactly(FIRST);
        }

        @Test
        @DisplayName("앞선 통지를 받은 사람에게만 보내기로 해서 빠진 사람 수를 보이고, 그 사람에게 보낸 유출 통지는 앞선 통지를 받았다고 단정하지 않는다")
        void preview_previousNoticeOnly_countsPeopleWithoutPrevious() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            // 앞선 통지를 받은 사람이 낸 다른 제출은 빠진 사람으로 세지 않는다
            createSubmission(FIRST);
            createSubmission(SECOND);
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            createDraft(admin, id, BREACH);
            JsonNode narrowed = formPreview(admin, id, target(",\"previousNoticeOnly\":true"));
            JsonNode all = formPreview(admin, id, target(""));

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(narrowed.get("byLocale") + " " + narrowed.get("withoutPreviousCount") + " " + narrowed.get(
                    "excludedCount") + " " + all.get("byLocale") + " " + all.get("withoutPreviousCount")).isEqualTo(
                            "[{\"locale\":\"ko\",\"count\":1}] 1 0 [{\"locale\":\"ko\",\"count\":2}] 0");
            assertThat(mails.lastTo(SECOND)
                    .text()).contains("귀하의 개인정보가 유출된 사실을 확인하여",
                            "2026년 1월 1일에 유출 가능성 안내를 받으셨다면, 이 통지는 그 건을 확인한 결과입니다.")
                    .doesNotContain("알려 드린");
        }

        @Test
        @DisplayName("앞선 통지를 이번에 고르지 않은 제출로 받은 사람도 앞선 통지를 받은 사람이라 빠지지 않는다")
        void preview_previousNoticeByOtherSubmission_isKept() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            clock.advance(Duration.ofMinutes(10));
            createSubmission(FIRST);
            admin = createSuperAdmin();
            createDraft(admin, id, NOT_LEAKED);

            // When
            JsonNode preview = formPreview(admin, id, target(",\"previousNoticeOnly\":true").replace(
                    "2025-12-01T00:00:00Z", "2026-01-01T00:05:00Z"));

            // Then
            assertThat(preview.get("byLocale") + " " + preview.get("withoutPreviousCount")).isEqualTo(
                    "[{\"locale\":\"ko\",\"count\":1}] 0");
        }

        @Test
        @DisplayName("유출이 확인됐다고 알린 사람에게는 유출이 아니라는 통지가 가지 않고, 제외한 수를 미리보기에 보인다 (시행령 제39조의3 ③)")
        void send_notLeaked_excludesBreachRecipients() {
            // Given
            createSubmission(FIRST);
            clock.advance(Duration.ofHours(1));
            createSubmission(SECOND);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            createDraft(admin, id, BREACH);
            ok(admin, send(admin, id, target("").replace("2026-02-01T00:00:00Z", "2026-01-01T00:30:00Z")));
            outbox.deliverPending();
            mails.clear();
            createDraft(admin, id, NOT_LEAKED);
            int excluded = formPreview(admin, id, target("")).get("excludedCount")
                    .asInt();

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(excluded + " " + recipients()).isEqualTo("1 [" + SECOND + "]");
        }

        @Test
        @DisplayName("유출되지 않음 통지를 다시 보내면 이미 받은 사람은 빼고, 뺀 수를 미리보기에 보인다")
        void send_notLeakedAgain_skipsAlreadyNoticed() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createSentNotice(admin, id, NOT_LEAKED);
            // 이미 받은 사람이 낸 다른 제출로도 다시 가지 않는다
            createSubmission(FIRST);
            createSubmission(SECOND);
            JsonNode preview = formPreview(admin, id, target(""));

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            JsonNode narrowed = formPreview(admin, id, target(",\"previousNoticeOnly\":true"));
            assertThat(recipients()).containsExactly(SECOND);
            assertThat(preview.get("alreadyNoticedCount") + " " + preview.get("excludedCount") + " " + narrowed.get(
                    "alreadyNoticedCount") + " " + narrowed.get("withoutPreviousCount")).isEqualTo("1 0 2 0");
        }

        @Test
        @DisplayName("유출되지 않음 통지를 정정하면 이미 받은 사람도 정정을 받고, 정정한 뒤의 결과도 다시 받는다")
        void send_correctionThenNotLeaked_reachesSamePerson() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createSentNotice(admin, id, NOT_LEAKED);
            mails.clear();

            // When
            createSentNotice(admin, id, "\"kind\":\"FOLLOW_UP\",\"purpose\":\"CORRECTION\"");
            createSentNotice(admin, id, NOT_LEAKED);

            // Then
            JsonNode again = formPreview(admin, id, target(""));
            assertThat(recipients()).containsExactly(FIRST, FIRST);
            assertThat(again.get("alreadyNoticedCount") + " " + again.get("byLocale")).isEqualTo(
                    "1 [{\"locale\":\"ko\",\"count\":0}]");
        }

        @Test
        @DisplayName("안 때를 고쳐 통지문과 사고 기록이 달라졌으면 막지 않고 달라진 칸을 미리보기에 보인다")
        void preview_incidentChanged_listsOutdatedBlocks() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            ok(admin, admin.putJson(INCIDENTS + "/" + id, incident("BREACH", "FORM_SUBMITTERS", ",\"version\":0}")
                    .replace("\"knownAt\":\"2026-01-01", "\"knownAt\":\"2025-12-30")));

            // When
            JsonNode preview = formPreview(admin, id, target(""));

            // Then
            assertThat(preview.get("problems") + " " + preview.get("outdated")).isEqualTo(
                    "[] [{\"variant\":\"ALL\",\"locale\":\"ko\",\"blocks\":[\"whenAndHow\"]}]");
        }
    }

    @Nested
    @DisplayName("통지한 사람 수 테스트")
    class PeopleCountTest {

        /** 한 시간 간격으로 낸 제출. 앞에서부터 몇 명만 고를 수 있다. */
        private void createSubmissions(int count) {
            for (int index = 0; index < count; index++) {
                createSubmission("person-" + index + "@example.com");
                clock.advance(Duration.ofHours(1));
            }
        }

        /** 앞에서부터 이 수만큼의 제출. */
        private static String firstOf(int count) {
            return target("").replace("2026-02-01T00:00:00Z", Instant.parse("2025-12-31T23:30:00Z")
                    .plus(Duration.ofHours(count))
                    .toString());
        }

        private void createSentTo(AdminBrowser admin, long id, String kind, String target) {
            createDraft(admin, id, kind);
            ok(admin, send(admin, id, target));
            outbox.deliverPending();
        }

        /** 다섯 명에게 유출 가능성을 알리고 추가로 알린 뒤, 두 명에게만 유출을 알린 사고. */
        private long createHalfAnswered(AdminBrowser admin) {
            return createHalfAnsweredBy(admin, 2);
        }

        /** 모두에게 유출 가능성을 알리고 추가로 알린 뒤, 앞의 몇 명에게만 유출을 알린 사고. */
        private long createHalfAnsweredBy(AdminBrowser admin, int breached) {
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createSentNotice(admin, id, UPDATE);
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            createSentTo(admin, id, BREACH, firstOf(breached));
            return id;
        }

        @Test
        @DisplayName("다섯 명에게 유출 가능성·추가 통지를, 그중 두 명에게 유출을, 세 명에게 유출되지 않음을 알리면 통지한 사람은 다섯 명이다")
        void send_severalNotices_countsPeopleOnce() {
            // Given
            createSubmissions(5);
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfAnswered(admin);

            // When
            createSentNotice(admin, id, NOT_LEAKED);

            // Then
            JsonNode incident = read(admin, id);
            List<Integer> sent = new ArrayList<>();
            incident.get("notices")
                    .forEach(notice -> sent.add(notice.get("recipientCount")
                            .asInt()));
            assertThat(sent + " " + incident.get("tally")).isEqualTo("[5, 5, 2, 3] {\"leastPeople\":5,\"mostPeople\":5,"
                    + "\"subjects\":2,\"leastSubjects\":2,\"mostSubjects\":2,\"awaitingResult\":0,\"possibilityOutsideMail\":false,"
                    + "\"resultOutsideMail\":false}");
        }

        @Test
        @DisplayName("통지를 보내도 관리자가 적은 정보주체 수는 바뀌지 않는다")
        void send_morePeopleThanEstimate_keepsEstimate() {
            // Given
            createSubmissions(3);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");

            // When
            createSentNotice(admin, id, BREACH);

            // Then
            JsonNode incident = read(admin, id);
            assertThat(incident.get("subjectEstimate") + " " + incident.at("/tally/subjects")).isEqualTo("2 3");
        }

        @Test
        @DisplayName("유출 가능성을 알린 사람 가운데 결과를 받지 못한 사람이 남으면 기한 알림에 남고, 확인해야 종결된다 (시행령 제39조의3)")
        void close_awaitingResult_requiresConfirmation() {
            // Given
            createSubmissions(5);
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfAnswered(admin);
            int awaiting = read(admin, id).at("/tally/awaitingResult")
                    .asInt();
            int due = incidents.due()
                    .noticeSoon();

            // When
            String without = PrivacyRequestsTest.errorField(admin, close(admin, id, ""));
            int confirmed = close(admin, id, ",\"possibilityResultConfirmed\":true").getStatus();

            // Then
            String audited = TestArticles.db()
                    .sql("SELECT (detail ->> 'awaiting_result') || ' ' || (detail ->> 'result_confirmed')"
                            + " FROM kasl_audit.audit_log WHERE action = 'privacy.incident.close'")
                    .query(String.class)
                    .single();
            assertThat(List.of(String.valueOf(awaiting), String.valueOf(due), without, String.valueOf(confirmed),
                    audited)).containsExactly("3", "1", "400 possibilityResultConfirmed", "200", "3 true");
        }

        @Test
        @DisplayName("결과를 받지 못한 사람의 제출이 파기되면 더 알릴 수 없으므로 남은 사람 수에서 뺀다")
        void read_awaitingSubmissionDeleted_isNotCounted() {
            // Given
            createSubmissions(5);
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfAnswered(admin);

            // When
            TestArticles.db()
                    .sql("DELETE FROM kasl.form_submission WHERE field_values ->> 'email' <> 'person-4@example.com'")
                    .update();
            int one = read(admin, id).at("/tally/awaitingResult")
                    .asInt();
            TestArticles.db()
                    .sql("DELETE FROM kasl.form_submission")
                    .update();

            // Then
            assertThat(one + " " + close(admin, id, "").getStatus()).isEqualTo("1 200");
        }

        @Test
        @DisplayName("결과를 받지 못한 사람 수는 종결한 사고에서 세지 않고, 종결을 취소하면 다시 센다")
        void read_closedIncident_doesNotCountAwaiting() {
            // Given
            createSubmissions(5);
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfAnswered(admin);
            ok(admin, close(admin, id, ",\"possibilityResultConfirmed\":true"));
            int closed = read(admin, id).at("/tally/awaitingResult")
                    .asInt();

            // When
            JsonNode reopened = ok(admin, admin.postJson(INCIDENTS + "/" + id + "/reopen", "{\"version\":" + version(
                    admin, id) + "}"));

            // Then
            assertThat(closed + " " + reopened.at("/tally/awaitingResult")).isEqualTo("0 3");
        }

        @Test
        @DisplayName("앞선 통지에 다른 이메일 항목을 사용했어도 그 항목의 주소로 받은 사람을 찾아, 유출된 사람에게 유출이 아니라고 알리지 않는다")
        void send_earlierNoticeUsedOtherEmailField_excludesItsRecipient() {
            // Given
            createSubmissions(2);
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfAnsweredBy(admin, 1);
            String field = TestArticles.db()
                    .sql("SELECT DISTINCT email_field FROM kasl.privacy_incident_form_recipient")
                    .query(String.class)
                    .single();
            // 첫 제출에 보호자의 이메일 항목이 있고, 유출 통지는 그 주소로 보냈던 것으로 바꾼다. 보호자는 두 번째 제출을 낸 사람이다.
            TestArticles.db()
                    .sql("UPDATE kasl.form_submission SET field_values = field_values"
                            + " || '{\"guardian\":\"person-1@example.com\"}' WHERE field_values ->> 'email'"
                            + " = 'person-0@example.com'")
                    .update();
            TestArticles.db()
                    .sql("UPDATE kasl.privacy_incident_form_recipient r SET email_field = 'guardian'"
                            + " FROM kasl.privacy_incident_notice n WHERE n.id = r.notice_id AND n.kind = 'BREACH'")
                    .update();
            mails.clear();

            // When
            createSentNotice(admin, id, NOT_LEAKED);

            // Then
            assertThat(field + " " + recipients()).isEqualTo("email [person-0@example.com]");
        }

        @Test
        @DisplayName("유출 가능성을 직접 알렸으면 결과를 받은 사람을 셀 수 없으므로 종결할 때 확인받는다")
        void close_possibilityNoticedByPhone_requiresConfirmation() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "OTHER");
            ok(admin, admin.postJson(INCIDENTS + "/" + id + "/notices", "{\"channel\":\"MANUAL\"," + POSSIBILITY
                    + ",\"noticedAt\":\"2026-01-01T00:00:00Z\",\"manualMethod\":\"전화\"," + OTHER_TEXT
                    + ",\"version\":0}"));

            // When
            String without = PrivacyRequestsTest.errorField(admin, close(admin, id,
                    ",\"noticeCoverageConfirmed\":true"));

            // Then
            assertThat(without).isEqualTo("400 possibilityResultConfirmed");
        }

        @Test
        @DisplayName("유출 건의 추가 통지는 유출 통지를 받은 사람에게만 가고, 유출 가능성만 알린 사람은 제외한 수로 보인다 (시행령 제39조 ②)")
        void send_followUpAfterMixedNotices_skipsPossibilityOnly() {
            // Given
            createSubmissions(5);
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfAnswered(admin);
            createDraft(admin, id, UPDATE);
            mails.clear();
            JsonNode preview = formPreview(admin, id, target(""));

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(preview.get("excludedCount") + " " + preview.get("excludedReason") + " " + recipients())
                    .isEqualTo("3 \"BREACH_NOT_NOTICED\" [person-0@example.com, person-1@example.com]");
        }

        @Test
        @DisplayName("유출됐다고 적은 추가 통지로 처음 알린 사람은 유출된 사람으로 한 번만 세고, 유출되지 않았다고 알리지 않는다")
        void send_followUpReachesNewPeople_countsAsBreached() {
            // Given
            createSubmissions(5);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createSentTo(admin, id, BREACH, firstOf(2));
            createSentTo(admin, id, UPDATE, firstOf(4));
            createSentNotice(admin, id, UPDATE);

            // When
            JsonNode notices = read(admin, id).get("notices");

            // Then
            List<String> people = new ArrayList<>();
            notices.forEach(notice -> people.add(notice.at("/people/firstNoticed") + "/" + notice.at(
                    "/people/firstBreachNoticed")));
            assertThat(people + " " + read(admin, id).at("/tally/leastSubjects")).isEqualTo("[2/2, 2/2, 1/1] 5");
        }

        @Test
        @DisplayName("유출 가능성을 말하는 추가 통지로 처음 알린 사람은 유출된 사람으로 세지 않고, 유출을 알리기 전에는 유출 건의 추가 통지를 보내지 않으며 결과를 기다리는 사람으로 센다")
        void send_possibilityFollowUpReachesNewPeople_countsAtBreach() {
            // Given
            createSubmissions(4);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentTo(admin, id, POSSIBILITY, firstOf(1));
            createSentTo(admin, id, UPDATE, firstOf(3));
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            int before = read(admin, id).at("/tally/leastSubjects")
                    .asInt();
            createSentTo(admin, id, BREACH, firstOf(2));

            // When
            createSentNotice(admin, id, UPDATE);

            // Then
            JsonNode incident = read(admin, id);
            List<Integer> breached = new ArrayList<>();
            incident.get("notices")
                    .forEach(notice -> breached.add(notice.at("/people/firstBreachNoticed")
                            .asInt()));
            assertThat(before + " " + breached + " " + incident.at("/tally/leastSubjects") + " "
                    + incident.at("/tally/awaitingResult")).isEqualTo(
                            "0 [0, 0, 2, 1] 3 1");
        }

        @Test
        @DisplayName("추가 통지로 유출을 처음 알린 사람에게는 유출되지 않음을 보내지 않고, 앞선 통지를 받은 사람만 고른 다음 추가 통지는 보낸다")
        void send_afterFollowUpToNewPeople_treatsThemAsBreachNoticed() {
            // Given
            createSubmissions(3);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentTo(admin, id, POSSIBILITY, firstOf(1));
            ok(admin, confirmBreach(admin, id, confirmedAt(clock.instant())));
            createSentTo(admin, id, BREACH, firstOf(1));
            createSentTo(admin, id, UPDATE, firstOf(2));

            // When
            createDraft(admin, id, NOT_LEAKED);
            JsonNode notLeaked = formPreview(admin, id, target(""));
            createDraft(admin, id, UPDATE);
            JsonNode update = formPreview(admin, id, target(",\"previousNoticeOnly\":true"));

            // Then
            assertThat(notLeaked.get("excludedCount") + " " + notLeaked.get("byLocale") + " " + update.get("byLocale"))
                    .isEqualTo("2 [{\"locale\":\"ko\",\"count\":1}] [{\"locale\":\"ko\",\"count\":2}]");
        }

        @Test
        @DisplayName("유출 가능성 건의 추가 통지는 유출되지 않았다고 알린 사람에게 가지 않는다")
        void send_possibilityFollowUp_skipsNotLeaked() {
            // Given
            createSubmissions(2);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createSentTo(admin, id, NOT_LEAKED, firstOf(1));
            createDraft(admin, id, UPDATE);

            // When
            JsonNode preview = formPreview(admin, id, target(""));

            // Then
            assertThat(preview.get("excludedCount") + " " + preview.get("excludedReason") + " " + preview.get(
                    "byLocale")).isEqualTo("1 \"RESULT_NOTICED\" [{\"locale\":\"ko\",\"count\":1}]");
        }
    }

    @Nested
    @DisplayName("전송 결과 테스트")
    class DeliveryTest {

        /** 메일 서버가 여러 사람에게 보내는 메일의 기한(5일)이 넘도록 받지 않는다. */
        private void failUntilGivenUp() {
            mails.failing(true);
            for (int hour = 0; hour <= 121; hour++) {
                outbox.deliverPending();
                clock.advance(Duration.ofHours(1));
            }
        }

        @Test
        @DisplayName("메일 서버가 멈춘 동안에는 발송 대기로 보이고, 돌아오면 전송됨으로 바뀐다")
        void deliver_serverDownThenBack_showsActualState() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            mails.failing(true);
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();
            String down = delivery(admin, id);
            mails.failing(false);
            clock.advance(Duration.ofMinutes(5));
            admin = createSuperAdmin();

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(down, delivery(admin, id))).containsExactly(
                    "{\"pending\":1,\"sent\":0,\"failed\":0}", "{\"pending\":0,\"sent\":1,\"failed\":0}");
        }

        @Test
        @DisplayName("통지 이메일이 전송 중인 채 기한이 하루 안으로 다가오면 전송이 늦어진다고 알리고, 모두 전송되면 거둔다")
        void due_mailStillPendingNearDeadline_isDelayed() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            ok(admin, send(admin, id, target("")));
            mails.failing(true);
            outbox.deliverPending();
            int early = incidents.due()
                    .mailDelayed();
            clock.advance(Duration.ofHours(71));
            PrivacyIncidents.Due near = incidents.due();

            // When
            mails.failing(false);
            outbox.deliverPending();

            // Then
            assertThat(List.of(early, near.mailDelayed(), near.noticeSoon() + near.noticeOverdue(), incidents.due()
                    .mailDelayed())).containsExactly(0, 1, 0, 0);
        }

        @Test
        @DisplayName("한 통도 전송되지 못한 통지는 알린 것으로 세지 않아 종결할 수 없고 통지 기한 알림에도 남는다 (제34조 ①)")
        void deliver_allFailed_isNotNoticed() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            ok(admin, send(admin, id, target("")));

            // When
            failUntilGivenUp();
            admin = createSuperAdmin();

            // Then
            PrivacyIncidents.Due due = incidents.due();
            assertThat(List.of(delivery(admin, id), String.valueOf(due.noticeSoon() + due.noticeOverdue()), String
                    .valueOf(close(admin, id, ",\"noticeCoverageConfirmed\":true").getStatus())))
                    .containsExactly("{\"pending\":0,\"sent\":0,\"failed\":1}", "1", "409");
        }

        @Test
        @DisplayName("한 통도 전송되지 못한 결과 통지는 유출 가능성을 알린 사람에게 결과를 알린 것으로 세지 않는다")
        void deliver_resultAllFailed_keepsAwaiting() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createDraft(admin, id, NOT_LEAKED);
            ok(admin, send(admin, id, target("")));
            int sending = read(admin, id).at("/tally/awaitingResult")
                    .asInt();

            // When
            failUntilGivenUp();
            admin = createSuperAdmin();

            // Then
            assertThat(sending + " " + read(admin, id).at("/tally/awaitingResult")).isEqualTo("0 1");
        }

        @Test
        @DisplayName("유출되지 않음 통지가 일부에게만 전송되지 못했으면 다시 보낼 때 전송되지 못한 사람만 받는다")
        void send_notLeakedAfterPartFailure_reachesOnlyFailed() {
            // Given
            createSubmission(FIRST);
            createSubmission(SECOND);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createDraft(admin, id, NOT_LEAKED);
            ok(admin, send(admin, id, target("")));
            TestArticles.db()
                    .sql("UPDATE kasl.mail_outbox SET next_attempt_at = next_attempt_at + interval '10 minutes'"
                            + " WHERE status = 'PENDING' AND recipient = :address")
                    .param("address", SECOND)
                    .update();
            outbox.deliverPending();
            String pending = formPreview(admin, id, target("")).get("alreadyNoticedCount")
                    .toString();
            failUntilGivenUp();
            mails.failing(false);
            mails.clear();
            admin = createSuperAdmin();

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(pending + " " + recipients()).isEqualTo("2 [" + SECOND + "]");
        }

        @Test
        @DisplayName("일부가 전송되지 못한 유출되지 않음 통지의 행을 지운 뒤에는 누가 받지 못했는지 알 수 없는 통수를 미리보기에 보인다")
        void preview_notLeakedRowsDeleted_countsForgottenFailures() {
            // Given
            createSubmission(FIRST);
            createSubmission(SECOND);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "POSSIBILITY", "FORM_SUBMITTERS");
            createSentNotice(admin, id, POSSIBILITY);
            createDraft(admin, id, NOT_LEAKED);
            ok(admin, send(admin, id, target("")));
            TestArticles.db()
                    .sql("UPDATE kasl.mail_outbox SET next_attempt_at = next_attempt_at + interval '10 minutes'"
                            + " WHERE status = 'PENDING' AND recipient = :address")
                    .param("address", SECOND)
                    .update();
            outbox.deliverPending();
            failUntilGivenUp();
            admin = createSuperAdmin();
            JsonNode known = formPreview(admin, id, target(""));
            TestArticles.db()
                    .sql("DELETE FROM kasl.mail_outbox")
                    .update();

            // When
            JsonNode forgotten = formPreview(admin, id, target(""));

            // Then
            assertThat(known.get("alreadyNoticedCount") + " " + known.get("forgottenFailureCount")).isEqualTo("1 0");
            assertThat(forgotten.get("alreadyNoticedCount") + " " + forgotten.get("forgottenFailureCount")).isEqualTo(
                    "2 1");
        }

        @Test
        @DisplayName("일부만 전송에 실패했으면 그 사람에게 다시 알렸다고 확인해야 종결되고, 발송 대기의 행을 지운 뒤에도 실패한 수가 남는다")
        void deliver_partlyFailed_requiresConfirmation() {
            // Given
            createSubmission(FIRST);
            createSubmission(SECOND);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            ok(admin, send(admin, id, target("")));
            TestArticles.db()
                    .sql("UPDATE kasl.mail_outbox SET next_attempt_at = next_attempt_at + interval '10 minutes'"
                            + " WHERE status = 'PENDING' AND recipient = :address")
                    .param("address", SECOND)
                    .update();
            outbox.deliverPending();
            failUntilGivenUp();
            admin = createSuperAdmin();
            TestArticles.db()
                    .sql("DELETE FROM kasl.mail_outbox")
                    .update();

            // When
            String without = PrivacyRequestsTest.errorField(admin, close(admin, id, ""));
            int confirmed = close(admin, id, ",\"noticeCoverageConfirmed\":true").getStatus();

            // Then
            String audited = TestArticles.db()
                    .sql("SELECT detail ->> 'failed_mails' FROM kasl_audit.audit_log"
                            + " WHERE action = 'privacy.incident.close'")
                    .query(String.class)
                    .single();
            assertThat(List.of(delivery(admin, id), without, String.valueOf(confirmed), audited)).containsExactly(
                    "{\"pending\":0,\"sent\":1,\"failed\":1}", "400 noticeCoverageConfirmed", "200", "1");
        }

        /** 두 사람에게 보낸 유출 통지 가운데 한 통만 전송되고 한 통은 전송 중인 사고. */
        private long createHalfDelivered(AdminBrowser admin) {
            createSubmission(FIRST);
            createSubmission(SECOND);
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createDraft(admin, id);
            ok(admin, send(admin, id, target("")));
            TestArticles.db()
                    .sql("UPDATE kasl.mail_outbox SET next_attempt_at = next_attempt_at + interval '10 minutes'"
                            + " WHERE status = 'PENDING' AND recipient = :address")
                    .param("address", SECOND)
                    .update();
            outbox.deliverPending();
            return id;
        }

        private MockHttpServletResponse recordCall(AdminBrowser admin, long id, String count) {
            return admin.postJson(INCIDENTS + "/" + id + "/notices",
                    "{\"channel\":\"MANUAL\",\"source\":\"OTHER\",\"kind\":\"BREACH\",\"text\":\"개인정보가 유출되었습니다.\","
                            + "\"noticedAt\":\"" + clock.instant() + "\",\"manualMethod\":\"전화\"" + count
                            + ",\"version\":" + read(admin, id).get("version") + "}");
        }

        @Test
        @DisplayName("통지 이메일의 일부가 전송에 실패하면 받지 못한 사람에게 직접 알린 기록을 적을 때까지 알린다 (제34조 ①)")
        void due_partlyFailed_isMailFailedUntilRecorded() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);
            int pending = incidents.due()
                    .mailFailed();
            failUntilGivenUp();
            admin = createSuperAdmin();
            PrivacyIncidents.Due failed = incidents.due();

            // When
            ok(admin, recordCall(admin, id, ",\"recipientCount\":1"));

            // Then
            assertThat(List.of(pending, failed.mailFailed(), failed.noticeSoon() + failed.noticeOverdue(), incidents
                    .due()
                    .mailFailed())).containsExactly(0, 1, 0, 0);
        }

        /** 두 사람 가운데 {@link #SECOND}에게만 끝내 전송하지 못한 사고. */
        private long createHalfFailed() {
            long id = createHalfDelivered(createSuperAdmin());
            failUntilGivenUp();
            return id;
        }

        private static String failedPath(AdminBrowser admin, long id) {
            return INCIDENTS + "/" + id + "/notices/" + read(admin, id).at("/notices/0/id") + "/failed-recipients";
        }

        /** 찾은 사람: 알 수 없게 됐는지, 찾지 못한 수, 이메일과 이메일이 바뀌었는지. */
        private static String failedPeople(AdminBrowser admin, long id) {
            JsonNode found = ok(admin, admin.get(failedPath(admin, id)));
            List<String> people = new ArrayList<>();
            for (JsonNode person : found.at("/people/items")) {
                people.add(person.get("email")
                        .asString()
                        + (person.get("addressChanged")
                                .asBoolean() ? " 바뀜" : ""));
            }
            return found.get("forgotten") + " " + found.get("unmatched") + " " + people;
        }

        @Test
        @DisplayName("끝내 전송하지 못한 사람만 이메일과 제출 기록으로 보이고, 같은 이메일로 낸 제출은 한 사람으로 묶는다")
        void failedRecipients_partlyFailed_listsOnlyFailedPerson() {
            // Given
            createSubmission(SECOND);
            long id = createHalfFailed();
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode found = ok(admin, admin.get(failedPath(admin, id)));

            // Then
            JsonNode person = found.at("/people/items/0");
            assertThat(List.of(failedPeople(admin, id), person.get("recordCount")
                    .toString(),
                    person.at("/records/0/type")
                            .asString(),
                    person.at("/records/0/parent")
                            .asString()))
                    .containsExactly("false 0 [" + SECOND + "]", "2", "form-submission", TestForms.INQUIRY);
        }

        @Test
        @DisplayName("전송 중인 동안에는 전송하지 못한 사람으로 보이지 않는다")
        void failedRecipients_stillPending_isEmpty() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);

            // When
            String found = failedPeople(admin, id);

            // Then
            assertThat(found).isEqualTo("false 0 []");
        }

        @Test
        @DisplayName("보인 사람은 개인정보 접속기록에 제출의 참조로 남는다")
        void failedRecipients_shown_isRecordedAsAccess() {
            // Given
            long id = createHalfFailed();
            AdminBrowser admin = createSuperAdmin();

            // When
            JsonNode found = ok(admin, admin.get(failedPath(admin, id)));

            // Then
            String recorded = TestArticles.db()
                    .sql("SELECT string_agg(target_type || ' ' || subject_ref || ' ' || (detail ->> 'path'), '\n')"
                            + " FROM kasl_audit.audit_log WHERE action = 'personal-data.list'")
                    .query(String.class)
                    .single();
            assertThat(recorded).isEqualTo("privacy-incidents " + found.at("/people/items/0/records/0/ref")
                    .asString() + " " + failedPath(admin, id));
        }

        @Test
        @DisplayName("최고관리자가 아니거나 재인증하지 않았으면 전송하지 못한 사람을 볼 수 없고, 접속기록도 남지 않는다")
        void failedRecipients_withoutAuthority_isRejected() {
            // Given
            long id = createHalfFailed();
            AdminBrowser superAdmin = createSuperAdmin();
            String path = failedPath(superAdmin, id);
            AdminBrowser other = admins.loginWith("privacy-requests:VIEW", "privacy-requests:UPDATE")
                    .reauthenticate();
            AdminBrowser stale = admins.loginAsSuperAdmin();

            // When
            int forbidden = other.get(path)
                    .getStatus();
            String reauth = code(stale, stale.get(path));

            // Then
            long recorded = TestArticles.db()
                    .sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'personal-data.list'")
                    .query(Long.class)
                    .single();
            assertThat(forbidden + " / " + reauth + " / " + recorded).isEqualTo("403 / 403 reauth-required / 0");
        }

        @Test
        @DisplayName("제출이 파기된 사람은 찾을 수 없는 수로만 알리고, 발송 대기의 행을 지운 뒤에는 누구인지 알 수 없다고 알린다")
        void failedRecipients_erased_countsUnmatched() {
            // Given
            long id = createHalfFailed();
            AdminBrowser admin = createSuperAdmin();
            TestArticles.db()
                    .sql("DELETE FROM kasl.form_submission WHERE field_values ->> 'email' = :address")
                    .param("address", SECOND)
                    .update();

            // When
            String erased = failedPeople(admin, id);
            TestArticles.db()
                    .sql("DELETE FROM kasl.mail_outbox")
                    .update();
            String forgotten = failedPeople(admin, id);

            // Then
            assertThat(erased + " / " + forgotten).isEqualTo("false 1 [] / true 0 []");
        }

        @Test
        @DisplayName("다른 사고의 통지이거나 이메일 통지가 아니면 404다")
        void failedRecipients_otherNotice_isNotFound() {
            // Given
            long id = createHalfFailed();
            AdminBrowser admin = createSuperAdmin();
            long other = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            ok(admin, recordCall(admin, id, ",\"recipientCount\":1"));
            String mail = failedPath(admin, id);
            String manual = INCIDENTS + "/" + id + "/notices/" + read(admin, id).at("/notices/1/id")
                    + "/failed-recipients";

            // When
            int otherIncident = admin.get(mail.replace("/" + id + "/", "/" + other + "/"))
                    .getStatus();
            int manualNotice = admin.get(manual)
                    .getStatus();

            // Then
            assertThat(List.of(otherIncident, manualNotice)).containsExactly(404, 404);
        }

        @Test
        @DisplayName("직접 알린 사람 수가 전송에 실패한 수보다 적으면 계속 알린다")
        void due_toldFewerThanFailed_staysMailFailed() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);
            failUntilGivenUp();
            admin = createSuperAdmin();

            // When
            ok(admin, recordCall(admin, id, ",\"recipientCount\":0"));

            // Then
            assertThat(incidents.due()
                    .mailFailed()).isEqualTo(1);
        }

        @Test
        @DisplayName("같은 대상 모두에게 이메일을 다시 보내 전송되면 더 알리지 않는다")
        void due_resentToAll_isNotMailFailed() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);
            failUntilGivenUp();
            admin = createSuperAdmin();
            mails.failing(false);

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(incidents.due()
                    .mailFailed()).isZero();
        }

        @Test
        @DisplayName("전송 중인 이메일이 남아도 종결할 수 있고, 종결한 뒤 실패하면 알리며, 다시 열어 확인하고 종결하면 거둔다")
        void close_mailPending_alertsWhenItFailsLater() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);
            int closed = close(admin, id, "").getStatus();
            int before = incidents.due()
                    .mailFailed();
            failUntilGivenUp();
            admin = createSuperAdmin();
            int failed = incidents.due()
                    .mailFailed();
            int untold = read(admin, id).get("untoldFailedMails")
                    .asInt();

            // When
            ok(admin, admin.postJson(INCIDENTS + "/" + id + "/reopen", "{\"version\":" + read(admin, id).get("version")
                    + "}"));
            String unconfirmed = PrivacyRequestsTest.errorField(admin, close(admin, id, ""));
            ok(admin, close(admin, id, ",\"noticeCoverageConfirmed\":true,\"failedMailCount\":1"));

            // Then
            assertThat(List.of(closed, before, failed, untold, unconfirmed, incidents.due()
                    .mailFailed())).containsExactly(200, 0, 1, 1, "400 noticeCoverageConfirmed", 0);
        }

        @Test
        @DisplayName("종결한 사고도 전송 중인 통지 이메일이 남은 채 통지 기한이 다가오면 전송이 늦어진다고 알린다")
        void due_closedWithMailPending_isDelayed() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);
            ok(admin, close(admin, id, ""));

            // When
            clock.advance(Duration.ofHours(71));

            // Then
            assertThat(incidents.due()
                    .mailDelayed()).isEqualTo(1);
        }

        @Test
        @DisplayName("확인하는 사이에 전송에 실패한 이메일이 늘었으면 종결하지 않는다(409)")
        void close_failedCountChanged_conflicts() {
            // Given
            AdminBrowser admin = createSuperAdmin();
            long id = createHalfDelivered(admin);
            failUntilGivenUp();
            admin = createSuperAdmin();

            // When
            int status = close(admin, id, ",\"noticeCoverageConfirmed\":true,\"failedMailCount\":0").getStatus();

            // Then
            assertThat(status).isEqualTo(409);
        }

        @Test
        @DisplayName("보관 기간이 지난 사고를 지우면 전송 결과도 함께 지운다")
        void purgeExpired_closedIncident_deletesBatch() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            createSentNotice(admin, id, BREACH);
            ok(admin, close(admin, id, ""));
            clock.advance(Duration.ofDays(3660));

            // When
            incidents.purgeExpired();

            // Then
            assertThat(TestArticles.db()
                    .sql("SELECT (SELECT count(*) FROM kasl.privacy_incident) || ' ' || (SELECT count(*) FROM kasl.mail_batch)")
                    .query(String.class)
                    .single()).isEqualTo("0 0");
        }
    }

    @Nested
    @DisplayName("동시 실행 테스트")
    class ConcurrencyTest {

        @Test
        @DisplayName("메일 발송과 이 통지문으로 한 직접 알림의 기록을 동시에 해도 서로를 막다가 실패(500)하지 않는다")
        void sendAndRecord_atOnce_neverDeadlock() throws Exception {
            // Given
            createSubmission(FIRST);
            AdminBrowser sender = createSuperAdmin();
            AdminBrowser recorder = createSuperAdmin();
            List<Integer> statuses = new ArrayList<>();
            for (int round = 0; round < 10; round++) {
                long id = openIncident(sender, "BREACH", "FORM_SUBMITTERS");
                long version = createDraft(sender, id);
                String mail = "{\"target\":" + target("") + "," + confirmed(sender, id, target("")) + ",\"version\":0}";
                String manual = "{\"channel\":\"MANUAL\",\"source\":\"DRAFT\",\"variant\":\"ALL\",\"draftVersion\":"
                        + version
                        + ",\"noticedAt\":\"2026-01-01T00:00:00Z\",\"manualMethod\":\"전화\",\"version\":0}";
                CyclicBarrier barrier = new CyclicBarrier(2);

                // When
                try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
                    List<Future<Integer>> results = new ArrayList<>();
                    for (Callable<MockHttpServletResponse> request : List.<Callable<MockHttpServletResponse>>of(
                            () -> sender.postJson(INCIDENTS + "/" + id + "/form-notices", mail), () -> recorder
                                    .postJson(INCIDENTS + "/" + id + "/notices", manual))) {
                        results.add(executor.submit(() -> {
                            barrier.await();
                            return request.call()
                                    .getStatus();
                        }));
                    }
                    for (Future<Integer> result : results) {
                        statuses.add(result.get());
                    }
                }
            }

            // Then
            assertThat(statuses).hasSize(20)
                    .containsOnly(200, 409);
        }
    }

    @Nested
    @DisplayName("사고의 유형 테스트")
    class IncidentTypeTest {

        private static String loss(long version) {
            return answers(leaked("FORM_SUBMITTERS", "NAME"),
                    ",\"whenAndHow\":\"노트북을 잃어버렸습니다\",\"measures\":[\"BLOCKED\"]", "{\"en\":\"DEFAULT\"}", version)
                    .replace("\"LEAK\"", "\"LOSS\"");
        }

        @Test
        @DisplayName("분실 사고의 이메일은 제목부터 끝까지 유출이라고 적지 않는다 (제23조 ②의 분실·도난·유출·위조·변조·훼손)")
        void send_loss_neverSaysLeaked() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{" + BREACH + "}"));
            ok(admin, admin.putJson(draftPath(id) + "/answers", loss(1)));

            // When
            ok(admin, send(admin, id, target("")));
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(FIRST)
                    .subject() + "\n"
                    + mails.lastTo(FIRST)
                            .text())
                    .contains("개인정보 분실 사실을 알려 드립니다", "■ 분실된 개인정보 항목", "■ 분실된 시점과 경위")
                    .doesNotContain("유출");
        }

        @Test
        @DisplayName("어떤 사고인지 답하지 않으면 저장되지 않고 메일도 보낼 수 없다")
        void saveAnswers_withoutType_isRejected() {
            // Given
            createSubmission(FIRST);
            AdminBrowser admin = createSuperAdmin();
            long id = openIncident(admin, "BREACH", "FORM_SUBMITTERS");
            ok(admin, admin.postJson(draftPath(id) + "/start", "{" + BREACH + "}"));

            // When
            String saved = PrivacyRequestsTest.errorField(admin, admin.putJson(draftPath(id) + "/answers", loss(1)
                    .replace("\"incidentType\":\"LOSS\",", "")));
            String sent = PrivacyRequestsTest.errorField(admin, send(admin, id, target("")));

            // Then
            assertThat(List.of(saved, sent)).containsExactly("400 answers.incidentType", "400 draft");
        }
    }
}
