package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.internal.ReportJobs;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import java.io.IOException;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.LongStream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.util.FileSystemUtils;
import tools.jackson.databind.JsonNode;

/**
 * 복원하면 백업 뒤에 적은 게시자의 이의신청과 권리주장자의 소송 제기 통보가 사라진다. 선거관리위원회 삭제 요청의 글을 옛 이의신청 기한으로 지우지 않는지, 저작권 게시중단의 글을 다시 공개하기 전에 관리자에게
 * 알리고 확인할 시간을 두는지 본다. 백업 뒤에 등록한 보류도 사라지므로, 보관 기간이 지난 기관 요청 기록과 신고 기록을 관리자가 보류를 다시 등록할 시간을 준 뒤에만 지우는지도 본다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = {
                "kasl.replay.dir=build/tmp/moderation-replay-deadline/${random.uuid}",
                "kasl.ops-alert.recipients=" + ModerationDeleteHoldTest.OPS_EMAIL})
class ModerationReplayDeadlineTest {

    private static final String ADMIN = "/api/admin/legal-requests";

    private static final String REPORTS = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private LegalRequests requests;

    @Autowired
    private GuestPosts posts;

    @Autowired
    private ReportJobs jobs;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/moderation-replay-deadline"));
    }

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        posts.reset();
        mails.clear();
        // 월요일 9시(한국 시간)
        clock.set(Instant.parse("2026-04-06T00:00:00Z"));
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private long election(long post) {
        AdminBrowser admin = reportAdmin();
        return admin.json(admin.postJson(ADMIN, "{\"basis\":\"ELECTION\",\"measure\":\"DELETE\","
                + "\"requester\":\"시험시선거관리위원회\",\"dueOn\":\"2026-04-07\",\"receivedOn\":\"2026-04-06\","
                + "\"targets\":[{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":"
                + post + "}]}"))
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
    }

    private void at(String instant) {
        clock.set(Instant.parse(instant));
    }

    private JsonNode view(long id) {
        AdminBrowser admin = reportAdmin();
        return admin.json(admin.get(ADMIN + "/" + id));
    }

    /** 재개 요청을 인정해 재개예정일(2026-04-14)을 정한 저작권 게시중단. */
    private long resumeScheduled(long... postIds) {
        String targets = LongStream.of(postIds)
                .mapToObj(post -> "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post + "}")
                .collect(Collectors.joining(","));
        AdminBrowser admin = reportAdmin();
        long id = admin.json(admin.postJson(ADMIN, "{\"basis\":\"COPYRIGHT_TAKEDOWN\",\"measure\":\"STOP\","
                + "\"receivedOn\":\"2026-04-06\",\"work\":\"시험 저작물\","
                + "\"claimant\":{\"name\":\"시험권리자\",\"email\":\"claimant-0137@example.com\"},"
                + "\"targets\":[" + targets + "]}"))
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
        act(id, "\"action\":\"NOTICE_DONE\"");
        List<Long> rows = view(id).get("targets")
                .valueStream()
                .map(target -> target.get("id")
                        .asLong())
                .toList();
        act(id, "\"action\":\"RESUME_REQUESTED\",\"party\":{\"name\":\"시험게시자\"},\"targetIds\":" + rows);
        act(id, "\"action\":\"RESUME_DECISION\",\"accept\":true,\"resumeOn\":\"2026-04-14\"");
        return id;
    }

    private void act(long id, String body) {
        AdminBrowser admin = reportAdmin();
        assertThat(admin.postJson(ADMIN + "/" + id + "/actions", "{" + body + ",\"version\":" + view(id).get("version")
                .asLong() + "}")
                .getStatus()).as(body)
                .isEqualTo(200);
    }

    private void restoreBackup() {
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
    }

    /** 매시 작업 둘을 정한 순서(40분, 45분)대로 돌린다. */
    private void hourly() {
        jobs.runPurge();
        jobs.runLegalRequests();
    }

    private long suitMails() {
        return opsMails("소송 제기 통보");
    }

    private long opsMails(String subject) {
        outbox.deliverPending();
        return mails.to(ModerationDeleteHoldTest.OPS_EMAIL)
                .stream()
                .filter(mail -> mail.subject()
                        .contains(subject))
                .count();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 처리가 끝난 기관 요청(시정요구에 따라 글을 지움). 서류는 없고 처리 기록만 남는다. */
    private long closedRequest() {
        AdminBrowser admin = reportAdmin();
        long id = admin.json(admin.postJson(ADMIN, "{\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                + "\"requester\":\"방송미디어통신심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                + "\"notifyReason\":\"시험\",\"receivedOn\":\"2026-04-06\",\"targets\":[{\"targetType\":\""
                + GuestPosts.TYPE
                + "\",\"targetId\":" + posts.create() + "}]}"))
                .get("requests")
                .get(0)
                .get("id")
                .asLong();
        act(id, "\"action\":\"REMOVE\"");
        return id;
    }

    private static boolean exists(long id) {
        return db().sql("SELECT EXISTS (SELECT 1 FROM kasl.legal_request WHERE id = :id)")
                .param("id", id)
                .query(Boolean.class)
                .single();
    }

    /** 비회원이 이메일을 남기고 낸 권리침해 신고. 신고의 id를 돌려준다. */
    private long guestReport(long post) {
        assertThat(admins.newBrowser()
                .remoteAddress("203.0.113.41")
                .postJson("/api/public/reports", "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + post
                        + ",\"reason\":\"RIGHTS_INFRINGEMENT\",\"email\":\"reporter-0141@example.com\","
                        + "\"emailConsent\":true}")
                .getStatus()).as("신고 응답")
                .isEqualTo(201);
        return db().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private void handle(long report, String action) {
        AdminBrowser admin = reportAdmin();
        long version = admin.json(admin.get(REPORTS + "/" + report))
                .get("version")
                .asLong();
        assertThat(admin.postJson(REPORTS + "/" + report + "/handle", "{\"action\":\"" + action
                + "\",\"note\":\"시험 처리\",\"version\":" + version + "}")
                .getStatus()).as(action)
                .isEqualTo(200);
    }

    /** 신고 행, IP 해시가 남은 신고, 신고인 연락처의 수. */
    private static String reportData() {
        return db().sql("""
                SELECT (SELECT count(*) FROM kasl.report) || ' '
                    || (SELECT count(*) FROM kasl.report WHERE reporter_ip_hash IS NOT NULL) || ' '
                    || (SELECT count(*) FROM kasl.report_contact)
                """)
                .query(String.class)
                .single();
    }

    private List<String> superAdminAlertDates(String kind) {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        return dates(admin.json(admin.get("/api/admin/dashboard/review-alerts")), kind);
    }

    private List<String> restoredAlerts() {
        return alertDates("legal-request-election-restored");
    }

    private List<String> alertDates(String kind) {
        AdminBrowser admin = reportAdmin();
        return dates(admin.json(admin.get("/api/admin/dashboard/menu-alerts")), kind);
    }

    private static List<String> dates(JsonNode alerts, String kind) {
        return alerts.valueStream()
                .filter(alert -> kind.equals(alert.get("kind")
                        .asString()))
                .map(alert -> alert.get("dueOn")
                        .asString())
                .toList();
    }

    @Test
    @DisplayName("이의신청 기간이 지난 뒤 복원하면 글을 바로 지우지 않고, 사이트가 다시 열린 날부터 기간을 새로 재며 관리자에게 알린다")
    void replay_objectionLost_restartsWaitingAfterReopening() {
        // Given: 게시자의 이의신청을 적었지만 복원으로 사라져 기다리는 상태로 돌아간 요청
        long post = posts.create();
        long id = election(post);
        at("2026-04-13T00:00:00Z");

        // When: 다시 적용한 뒤 사이트를 여는 데 하루가 더 걸렸다
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
        at("2026-04-14T00:00:00Z");
        requests.runScheduled();

        // Then
        assertThat(posts.removed(post)).isFalse();
        assertThat(view(id).get("stageOn")
                .asString()).isEqualTo("2026-04-17");
        assertThat(view(id).get("events")
                .valueStream()
                .map(event -> event.get("kind")
                        .asString())
                .toList()).contains("WAIT_RESTARTED");
        assertThat(restoredAlerts()).containsExactly("2026-04-17");

        at("2026-04-17T00:00:00Z");
        requests.runScheduled();
        assertThat(posts.removed(post)).as("새 기간의 마지막 날에는 지우지 않습니다")
                .isFalse();

        at("2026-04-18T00:00:00Z");
        requests.runScheduled();
        assertThat(posts.removed(post)).isTrue();
        assertThat(restoredAlerts()).isEmpty();
    }

    @Test
    @DisplayName("복원한 뒤 이의신청을 다시 적으면 새 기간이 지나도 글을 지우지 않는다")
    void replay_objectionRecordedAgain_keepsPost() {
        // Given
        long post = posts.create();
        long id = election(post);
        at("2026-04-13T00:00:00Z");
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
        requests.runScheduled();

        // When
        AdminBrowser admin = reportAdmin();
        int status = admin.postJson(ADMIN + "/" + id + "/actions",
                "{\"action\":\"AUTHOR_OBJECTION\",\"channel\":\"PHONE\",\"on\":\"2026-04-08\",\"version\":"
                        + view(id).get("version")
                                .asLong()
                        + "}")
                .getStatus();
        at("2026-04-20T00:00:00Z");
        requests.runScheduled();

        // Then
        assertThat(status).isEqualTo(200);
        assertThat(posts.removed(post)).isFalse();
    }

    @Test
    @DisplayName("재개예정일에 복원하면 바로 다시 공개하지 않고 이메일과 할 일로 알린 뒤 그날 밤 10시에 공개한다")
    void replay_onResumeDate_resumesThatNight() {
        // Given
        long post = posts.create();
        resumeScheduled(post);
        at("2026-04-14T00:00:00Z");

        // When: 재개예정일 오전 9시에 복원했다
        restoreBackup();
        hourly();

        // Then
        assertThat(posts.blocked(post)).isTrue();
        assertThat(alertDates("copyright-resume-restored")).containsExactly("2026-04-14");
        assertThat(suitMails()).isEqualTo(1);

        at("2026-04-14T12:59:00Z");
        hourly();
        assertThat(posts.blocked(post)).as("밤 10시 전에는 확인을 기다립니다")
                .isTrue();
        assertThat(suitMails()).as("이메일은 하루에 한 번입니다")
                .isEqualTo(1);

        at("2026-04-14T13:45:00Z");
        hourly();
        assertThat(posts.blocked(post)).as("재개예정일을 넘기지 않습니다")
                .isFalse();
        assertThat(alertDates("copyright-resume-restored")).isEmpty();
    }

    @Test
    @DisplayName("복원한 뒤 소송 제기 통보를 다시 적으면 재개예정일이 지나도 다시 공개하지 않는다")
    void replay_suitRecordedAgain_keepsBlocked() {
        // Given
        long post = posts.create();
        long id = resumeScheduled(post);
        at("2026-04-14T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        act(id, "\"action\":\"SUIT_FILED\",\"channel\":\"시험지방법원\",\"result\":\"2026가합1\",\"on\":\"2026-04-10\"");
        at("2026-04-20T00:00:00Z");
        hourly();

        // Then
        assertThat(posts.blocked(post)).isTrue();
        assertThat(alertDates("copyright-resume-restored")).isEmpty();
    }

    @Test
    @DisplayName("재개예정일이 지난 뒤 사이트가 다시 열리면 연 날 밤 10시에 공개하고 다음 날로 넘기지 않는다")
    void replay_afterResumeDate_resumesOnReopeningNight() {
        // Given: 복원한 다음 날 사이트를 열었다
        long post = posts.create();
        resumeScheduled(post);
        at("2026-04-15T00:00:00Z");
        restoreBackup();
        at("2026-04-16T00:00:00Z");

        // When
        hourly();

        // Then
        assertThat(posts.blocked(post)).isTrue();
        assertThat(alertDates("copyright-resume-restored")).containsExactly("2026-04-16");

        at("2026-04-16T13:45:00Z");
        hourly();
        assertThat(posts.blocked(post)).isFalse();
    }

    @Test
    @DisplayName("사이트를 다시 연 날의 밤 10시부터 자정까지 작업이 돌지 못했으면 다음 날 바로 공개한다")
    void replay_nightRunMissed_resumesAtNextRun() {
        // Given
        long post = posts.create();
        resumeScheduled(post);
        at("2026-04-14T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        at("2026-04-15T00:00:00Z");
        hourly();

        // Then
        assertThat(posts.blocked(post)).isFalse();
    }

    @Test
    @DisplayName("재개예정일 전에 복원하면 그날까지 날마다 이메일로 알리고, 예정일을 늦추지 않는다")
    void replay_beforeResumeDate_alertsDailyAndResumesOnDate() {
        // Given
        long post = posts.create();
        long id = resumeScheduled(post);
        at("2026-04-12T00:00:00Z");

        // When
        restoreBackup();
        hourly();
        at("2026-04-13T00:00:00Z");
        hourly();

        // Then
        assertThat(suitMails()).isEqualTo(2);
        assertThat(view(id).get("stageOn")
                .asString()).isEqualTo("2026-04-14");

        at("2026-04-14T13:45:00Z");
        hourly();
        assertThat(posts.blocked(post)).isFalse();
    }

    @Test
    @DisplayName("복원하지 않은 게시중단은 재개예정일이 되면 전처럼 바로 다시 공개하고 따로 알리지 않는다")
    void runScheduled_notRestored_resumesAtOnce() {
        // Given
        long post = posts.create();
        resumeScheduled(post);
        at("2026-04-14T00:00:00Z");

        // When
        hourly();

        // Then
        assertThat(posts.blocked(post)).isFalse();
        assertThat(suitMails()).isZero();
    }

    @Test
    @DisplayName("복원한 게시중단의 글을 나누면 새 요청도 소송 제기 통보를 확인할 때까지 기다린다")
    void split_restoredTakedown_keepsWaitingOnBoth() {
        // Given: 같은 게시자의 글 둘을 중단한 요청을 재개예정일에 복원했다
        long first = posts.create();
        long second = posts.create();
        posts.writtenBy(first, 41);
        posts.writtenBy(second, 41);
        long id = resumeScheduled(first, second);
        at("2026-04-14T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        JsonNode before = view(id);
        int status = reportAdmin().postJson(ADMIN + "/" + id + "/split", "{\"targetIds\":[" + before.get("targets")
                .get(1)
                .get("id")
                .asLong() + "],\"version\":"
                + before.get("version")
                        .asLong()
                + "}")
                .getStatus();
        hourly();

        // Then
        assertThat(status).isEqualTo(200);
        assertThat(posts.blocked(first) + " " + posts.blocked(second)).as("나눈 요청도 밤 10시까지 기다립니다")
                .isEqualTo("true true");
        assertThat(db().sql("SELECT count(*) FROM kasl.legal_request WHERE resume_restored AND resume_check_on = DATE "
                + "'2026-04-14'")
                .query(Integer.class)
                .single()).isEqualTo(2);

        at("2026-04-14T13:45:00Z");
        hourly();
        assertThat(posts.blocked(first) + " " + posts.blocked(second)).isEqualTo("false false");
    }

    @Test
    @DisplayName("보관 기간이 지난 기관 요청 기록은 복원하고 사이트가 다시 열린 날부터 사흘 뒤까지 지우지 않고 담당자에게 기한을 알린다")
    void replay_requestRecordExpired_waitsThreeDaysAfterReopening() {
        // Given: 보관 기간(3년)이 지났고, 복원으로 보류가 사라졌을 수 있는 기록. 복원한 사흘 뒤에 사이트를 열었다
        long id = closedRequest();
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        at("2029-06-04T00:00:00Z");

        // When
        hourly();

        // Then
        assertThat(exists(id)).as("다시 연 날에는 지우지 않습니다")
                .isTrue();
        assertThat(alertDates("legal-request-hold-restored")).containsExactly("2029-06-07");

        at("2029-06-07T14:45:00Z");
        hourly();
        assertThat(exists(id)).as("마지막 날의 밤까지 기다립니다")
                .isTrue();

        at("2029-06-07T15:45:00Z");
        hourly();
        assertThat(exists(id)).as("기한이 지나면 더 보관하지 않습니다")
                .isFalse();
        assertThat(alertDates("legal-request-hold-restored")).isEmpty();
    }

    @Test
    @DisplayName("복원한 뒤 기관 요청 기록의 보류를 다시 설정하면 알림이 없어지고 기한이 지나도 지우지 않는다")
    void replay_requestHoldSetAgain_keepsRecord() {
        // Given
        long id = closedRequest();
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        int status = reportAdmin().postJson(ADMIN + "/" + id + "/retention-hold",
                "{\"reason\":\"행정소송 진행 중\",\"reviewOn\":\"2030-01-04\",\"version\":" + view(id).get("version")
                        .asLong() + "}")
                .getStatus();

        // Then
        assertThat(status).isEqualTo(200);
        assertThat(alertDates("legal-request-hold-restored")).isEmpty();
        at("2029-06-20T00:00:00Z");
        hourly();
        assertThat(exists(id)).isTrue();
    }

    @Test
    @DisplayName("복원해도 기한 안에 지울 기관 요청 기록이 없으면 담당자에게 보류를 확인하라고 알리지 않는다")
    void replay_nothingExpires_noHoldAlert() {
        // Given
        closedRequest();
        handle(guestReport(posts.create()), "DISMISS");

        // When
        restoreBackup();
        hourly();

        // Then
        assertThat(alertDates("legal-request-hold-restored")).isEmpty();
    }

    @Test
    @DisplayName("복원하지 않았으면 보관 기간이 지난 기관 요청 기록과 신고 기록을 바로 지우고 알리지 않는다")
    void hourly_notRestored_purgesAtOnce() {
        // Given
        long id = closedRequest();
        handle(guestReport(posts.create()), "DISMISS");
        at("2029-06-01T00:00:00Z");

        // When
        hourly();

        // Then
        assertThat(exists(id) + " " + reportData()).isEqualTo("false 0 0 0");
    }

    @Test
    @DisplayName("보관 기간이 지난 신고의 기록, 신고인 연락처, IP 해시도 복원한 뒤 사흘 동안 지우지 않고 최고관리자에게 알린다")
    void replay_reportExpired_waitsThreeDays() {
        // Given
        handle(guestReport(posts.create()), "DISMISS");
        at("2029-06-01T00:00:00Z");
        restoreBackup();

        // When
        hourly();

        // Then
        assertThat(reportData()).isEqualTo("1 1 1");
        assertThat(superAdminAlertDates("retention-hold-restored")).containsExactly("2029-06-04");
        assertThat(alertDates("retention-hold-restored")).as("보류를 등록할 수 없는 신고 담당자에게는 알리지 않습니다")
                .isEmpty();

        at("2029-06-04T15:45:00Z");
        hourly();
        assertThat(reportData()).isEqualTo("0 0 0");
        assertThat(superAdminAlertDates("retention-hold-restored")).isEmpty();
    }

    @Test
    @DisplayName("복원한 뒤 최고관리자가 신고의 보류를 다시 등록하면 기한이 지나도 지우지 않는다")
    void replay_reportHoldRegisteredAgain_keepsReport() {
        // Given
        long report = guestReport(posts.create());
        handle(report, "DISMISS");
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        int status = admins.loginAsSuperAdmin()
                .reauthenticate()
                .postJson("/api/admin/retention-holds", "{\"targetType\":\"report\",\"targetId\":" + report
                        + ",\"basis\":\"OTHER\",\"reason\":\"손해배상 소송 진행 중\",\"reference\":\"시험-2029-0601\","
                        + "\"expiresOn\":\"2029-07-01\"" + RetentionHoldRequests.requiredFields("OTHER") + "}")
                .getStatus();

        // Then
        assertThat(status).isEqualTo(201);
        at("2029-06-10T00:00:00Z");
        hourly();
        assertThat(reportData()).isEqualTo("1 1 1");
    }

    @Test
    @DisplayName("보류를 확인하는 동안에도 신고를 삭제로 처리한 글은 바로 지운다")
    void replay_duringHoldCheck_removalNotDelayed() {
        // Given
        closedRequest();
        long post = posts.create();
        long report = guestReport(post);
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        handle(report, "REMOVE");

        // Then
        assertThat(posts.removed(post)).isTrue();
    }

    @Test
    @DisplayName("확인하는 동안 한 번 더 복원하면 다시 열린 날부터 사흘을 새로 센다")
    void replay_restoredTwice_restartsWaiting() {
        // Given
        long id = closedRequest();
        at("2029-06-01T00:00:00Z");
        restoreBackup();
        hourly();

        // When
        at("2029-06-03T00:00:00Z");
        restoreBackup();
        hourly();

        // Then
        assertThat(alertDates("legal-request-hold-restored")).containsExactly("2029-06-06");
        at("2029-06-05T00:00:00Z");
        hourly();
        assertThat(exists(id)).isTrue();
    }
}
