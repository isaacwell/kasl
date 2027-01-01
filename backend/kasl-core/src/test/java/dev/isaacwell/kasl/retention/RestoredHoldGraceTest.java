package dev.isaacwell.kasl.retention;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.testapp.TestContentFeatures;
import dev.isaacwell.kasl.trash.TrashOperations;
import java.util.List;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestArticles;
import dev.isaacwell.kasl.testapp.TestForms;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FileSystemUtils;

/**
 * 백업에서 복원하면 백업 뒤에 등록하거나 연장한 법적 보류가 사라진다. 최고관리자가 다시 등록할 시간을 줄 때까지, 보류를 묻는 자동 삭제가 모두 쉬는지 본다.
 */
@KaslIntegrationTest(classes = TestApplication.class, properties = {
        "kasl.replay.dir=build/tmp/restored-hold-grace/${random.uuid}",
        "kasl.ops-alert.recipients=" + RetentionHoldsTest.OPS_EMAIL})
class RestoredHoldGraceTest {

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private FormSubmissionService submissions;

    @Autowired
    private PrivacyIncidents incidents;

    @Autowired
    private RetentionHoldOperations holds;

    @Autowired
    private RetentionHolds siteHolds;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private ContentPurges purges;

    @Autowired
    private TrashOperations trash;

    @Autowired
    private TestArticles articles;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/restored-hold-grace"));
    }

    @BeforeEach
    void cleanUp() {
        TestArticles.cleanUp();
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        clock.reset();
    }

    private void restoreBackup() {
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
    }

    private void at(String instant) {
        clock.set(Instant.parse(instant));
    }

    private static long count(String table) {
        return TestArticles.db()
                .sql("SELECT count(*) FROM " + table)
                .query(Long.class)
                .single();
    }

    /** 보유 기간이 1년인 문의 폼의 제출 하나. */
    private void createSubmission() {
        admins.enforceRequiredDocuments();
        assertThat(admins.newBrowser()
                .postJson("/api/public/forms/" + TestForms.INQUIRY + "/submissions",
                        "{\"values\":{\"name\":\"김가상\",\"email\":\"visitor@example.com\","
                                + "\"message\":\"견학 일정을 문의합니다.\"},\"consent\":{\"fourteenOrOlder\":true,\"collection\":true,\"transfer\":true,\"policyVersion\":\"1\"}}")
                .getStatus()).as("제출 응답")
                .isEqualTo(201);
    }

    /** 오래전에 끝난 유출 사고 기록 하나. */
    private static void createClosedIncident() {
        TestArticles.db()
                .sql("""
                        INSERT INTO kasl.privacy_incident (title, kind, known_at, known_how, affected_groups,
                                sensitive_or_unique, external_intrusion, report_status, report_note, mitigation, status,
                                created_by_name, created_at, closed_at)
                        VALUES ('시험 사고', 'BREACH', '2015-12-31T15:00:00Z', '시험용 경위', '{OTHER}', 'NO', 'NO',
                                'NOT_REQUIRED', '시험', '시험', 'CLOSED', '시험', '2016-01-01T00:00:00Z', '2016-01-02T00:00:00Z')
                        """)
                .update();
    }

    @Test
    @DisplayName("보유 기간이 지난 폼 제출은 복원하고 사이트가 다시 열린 날부터 사흘 뒤까지 지우지 않는다")
    void replay_formSubmissionExpired_waitsThreeDays() {
        // Given: 복원한 이틀 뒤에 사이트를 열었다
        createSubmission();
        clock.advance(Duration.ofDays(400));
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        at("2029-06-03T00:00:00Z");

        // When
        int reopened = submissions.purgeExpired();
        at("2029-06-06T14:55:00Z");
        int lastDay = submissions.purgeExpired();
        at("2029-06-06T15:05:00Z");
        int after = submissions.purgeExpired();

        // Then
        assertThat(reopened + " " + lastDay + " " + after).isEqualTo("0 0 1");
    }

    @Test
    @DisplayName("보관 기간이 지난 유출 사고 기록도 복원한 뒤 사흘 동안 지우지 않는다")
    void replay_privacyRecordExpired_waitsThreeDays() {
        // Given
        createClosedIncident();
        at("2029-06-01T00:00:00Z");
        restoreBackup();

        // When
        incidents.purgeExpired();
        long reopened = count("kasl.privacy_incident");
        at("2029-06-04T16:00:00Z");
        incidents.purgeExpired();

        // Then
        assertThat(reopened + " " + count("kasl.privacy_incident")).isEqualTo("1 0");
    }

    /** 사이트의 기능이 기한이 지난 것 하나를 지우는 작업. */
    private int siteJob() {
        return siteHolds.autoDelete(held -> 1 - held.heldIds(TestContentFeatures.ARTICLE)
                .size());
    }

    private long mailCount() {
        outbox.deliverPending();
        return mails.to(RetentionHoldsTest.OPS_EMAIL)
                .stream()
                .filter(mail -> mail.subject()
                        .contains("복구 뒤 법적 보류 확인"))
                .count();
    }

    private List<String> todoDates() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        return admin.json(admin.get("/api/admin/dashboard/review-alerts"))
                .valueStream()
                .filter(alert -> "retention-hold-restored".equals(alert.get("kind")
                        .asString()))
                .map(alert -> alert.get("dueOn")
                        .asString())
                .toList();
    }

    private long createHold(long target, String basis, String expiresOn) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson("/api/admin/retention-holds", "{\"targetType\":\""
                + TestContentFeatures.ARTICLE + "\",\"targetId\":" + target + ",\"basis\":\"" + basis
                + "\",\"reason\":\"시험 보류\",\"reference\":\"시험-0601\",\"expiresOn\":\"" + expiresOn + "\""
                + RetentionHoldRequests.requiredFields(basis) + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private JsonNode view(long hold) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        return admin.json(admin.get("/api/admin/retention-holds/" + hold));
    }

    private int extend(long hold, String expiresOn) {
        return admins.loginAsSuperAdmin()
                .reauthenticate()
                .postJson("/api/admin/retention-holds/" + hold + "/extend", "{\"expiresOn\":\"" + expiresOn
                        + "\",\"reason\":\"백업 뒤에 연장한 보류\",\"version\":" + view(hold).get("version")
                                .asLong()
                        + "}")
                .getStatus();
    }

    @Test
    @DisplayName("사이트의 자동 삭제 작업은 복원한 뒤 사흘 동안 불리지 않고, 다른 작업이 먼저 돌았어도 같은 날에 끝난다")
    void autoDelete_afterRestore_isSkippedForThreeDays() {
        // Given: 다른 작업이 사이트가 다시 열린 날에 먼저 돌았다
        int notRestored = siteJob();
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        submissions.purgeExpired();

        // When
        at("2029-06-04T14:00:00Z");
        int lastDay = siteJob();
        at("2029-06-04T15:00:00Z");
        int after = siteJob();

        // Then
        assertThat(notRestored + " " + lastDay + " " + after).isEqualTo("1 0 1");
    }

    @Test
    @DisplayName("쉬는 동안 최고관리자의 할 일에 마지막 날이 나오고 이메일을 하루에 한 번 보내며, 지금 걸린 보류의 목록은 그대로다")
    void alertRestored_whilePaused_showsDeadlineAndMailsDaily() {
        // Given
        at("2029-06-01T00:15:00Z");
        restoreBackup();

        // When
        holds.alertRestored();
        holds.alertRestored();
        long firstDay = mailCount();
        at("2029-06-02T00:15:00Z");
        holds.alertRestored();

        // Then
        assertThat(firstDay + " " + mailCount()).isEqualTo("1 2");
        assertThat(todoDates()).containsExactly("2029-06-04");
        assertThat(holds.heldIds(TestContentFeatures.ARTICLE)).as("쉬는 동안에도 걸린 보류만 돌려줍니다")
                .isEmpty();

        at("2029-06-05T00:15:00Z");
        holds.alertRestored();
        assertThat(todoDates()).isEmpty();
        assertThat(mailCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("복원하지 않았으면 할 일과 이메일이 없다")
    void alertRestored_notRestored_isSilent() {
        // When
        holds.alertRestored();

        // Then
        assertThat(mailCount() + " " + todoDates()).isEqualTo("0 []");
    }

    @Test
    @DisplayName("기간이 지나 지우는 글은 복원한 뒤 사흘 동안 남겨 두었다가 지우고, 본인·관리자의 삭제와 다시 적용은 기다리지 않는다")
    void hold_afterRestore_delaysOnlyAutomaticPurge() {
        // Given
        at("2030-01-01T00:00:00Z");
        long expired = articles.create("기간이 지난 글");
        long replayed = articles.create("다시 지울 글");
        articles.with(expired, trash::moveToTrash);
        at("2030-01-03T00:00:00Z");
        restoreBackup();

        // When
        boolean automatic = purges.hold(TestArticles.owner(expired), ContentPurgeCause.SYSTEM);
        boolean author = purges.hold(TestArticles.owner(replayed), ContentPurgeCause.AUTHOR);
        boolean admin = purges.hold(TestArticles.owner(replayed), ContentPurgeCause.ADMIN);
        boolean replay = purges.hold(TestArticles.owner(replayed), ContentPurgeCause.REPLAY);
        int reopened = purges.releaseSettled();
        holds.alertRestored();
        at("2030-01-07T00:00:00Z");
        int after = purges.releaseSettled();

        // Then
        assertThat(List.of(automatic, author, admin, replay)).containsExactly(true, false, false, false);
        assertThat(reopened + " " + after).isEqualTo("0 1");
    }

    @Test
    @DisplayName("백업 뒤에 연장한 영장 보류가 만료로 돌아와도 사흘 동안 사본을 지우지 않고, 그동안 만료일을 다시 연장할 수 있다")
    void extend_expiredCourtOrderAfterRestore_keepsSnapshot() {
        // Given
        at("2030-03-01T00:00:00Z");
        long extended = createHold(articles.create("연장했던 글"), "COURT_ORDER", "2030-03-05");
        long ended = createHold(articles.create("끝난 글"), "COURT_ORDER", "2030-03-05");
        at("2030-03-10T00:00:00Z");
        restoreBackup();

        // When
        holds.destroyEndedSnapshots();
        boolean extendable = view(extended).get("extendable")
                .asBoolean();
        int status = extend(extended, "2030-04-01");
        at("2030-03-14T00:40:00Z");
        holds.destroyEndedSnapshots();

        // Then
        assertThat(extendable + " " + status).isEqualTo("true 200");
        assertThat(holds.snapshots(extended)
                .size() + " "
                + holds.snapshots(ended)
                        .size())
                .isEqualTo("1 0");
        assertThat(view(ended).get("extendable")
                .asBoolean() + " " + extend(ended, "2030-04-01")).isEqualTo("false 409");
    }
}
