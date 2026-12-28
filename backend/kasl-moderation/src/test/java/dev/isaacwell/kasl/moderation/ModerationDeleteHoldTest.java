package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.ReportJobs;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.internal.Reports.StaleHolds;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 신고 처리 중에 잠가 둔 내용의 보존과 알림: 신고 처리가 끝나기 전에는 저절로 비우지 않고, 삭제 요청 뒤 7일이 지나도록 처리하지 않으면 점검 알림과 주 1회 운영 알림 메일로 알린다. 코어가 글을 영구
 * 삭제하기 전에 묻는 확인 장치로서 처리 중인 신고가 있는 글을 남겨 두게 하고, 처리가 끝나면 마무리하게 한다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = {"kasl.ops-alert.recipients="
                + ModerationDeleteHoldTest.OPS_EMAIL, "kasl.legal.telecom-business=yes",
                "kasl.legal.preventive-measure-operator=no"})
class ModerationDeleteHoldTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

    private static final String REPORT = ReportLookup.PUBLIC_PATH;

    private static final String ADMIN = "/api/admin/reports";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReportLookup lookup;

    @Autowired
    private Reports reports;

    @Autowired
    private ReportJobs jobs;

    @Autowired
    private ContentPurges purges;

    @Autowired
    private GuestPosts posts;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.reset();
    }

    private static JdbcClient superuser() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static long lastReportId() {
        return superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    /** 새 글 하나를 그 주소의 방문자가 신고한다. 글의 id를 돌려준다. */
    private long reportedPost(String reason, String ip) {
        long id = posts.create();
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(REPORT, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id + ",\"reason\":\""
                        + reason + "\",\"illegalKinds\":" + kinds + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return id;
    }

    /** 신고된 글 하나를 작성자가 지워 내용을 잠가 둔 상태로 만든다. 글의 id를 돌려준다. */
    private long heldPost(String ip) {
        long id = reportedPost("SPAM", ip);
        lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR);
        return id;
    }

    private JsonNode view(AdminBrowser admin, long reportId) {
        return admin.json(admin.get(ADMIN + "/" + reportId));
    }

    private int handle(AdminBrowser admin, long reportId, String body) {
        long version = view(admin, reportId).get("version")
                .asLong();
        return admin.postJson(ADMIN + "/" + reportId + "/handle", "{" + body + ",\"note\":\"시험 처리\",\"version\":"
                + version + "}")
                .getStatus();
    }

    private List<String> alertKinds() {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        List<String> kinds = new ArrayList<>();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            kinds.add(alert.get("kind")
                    .asString());
        }
        return kinds;
    }

    private static String statusOf(long reportId) {
        return superuser().sql("SELECT status FROM kasl.report WHERE id = :id")
                .param("id", reportId)
                .query(String.class)
                .single();
    }

    @Nested
    @DisplayName("runPurge 테스트")
    class RunPurgeTest {

        @Test
        @DisplayName("삭제 요청 뒤 30일이 지나도 매시 작업은 잠가 둔 내용을 비우지 않고 신고도 처리 대기로 남는다")
        void runPurge_holdOlderThanThirtyDays_keepsContent() {
            // Given
            long id = heldPost("203.0.113.61");
            long reportId = lastReportId();
            clock.advance(Duration.ofDays(31));

            // When
            jobs.runPurge();

            // Then
            assertThat(posts.finished(id) + " " + statusOf(reportId) + " " + reportAdmin().get(ADMIN + "/" + reportId
                    + "/held-content")
                    .getStatus()).isEqualTo("0 OPEN 200");
        }

        @Test
        @DisplayName("심의 회신을 기다리는 신고는 삭제 요청 뒤 90일이 지나도 잠가 둔 내용을 비우지 않는다")
        void runPurge_underReviewOlderThanNinetyDays_keepsContent() {
            // Given
            long id = reportedPost("ILLEGAL_FILMING", "203.0.113.62");
            long reportId = lastReportId();
            handle(reportAdmin(), reportId, "\"action\":\"REVIEW_REQUEST\"");
            lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR);
            clock.advance(Duration.ofDays(91));

            // When
            jobs.runPurge();

            // Then
            assertThat(posts.finished(id) + " " + statusOf(reportId)).isEqualTo("0 BLOCKED");
        }
    }

    @Nested
    @DisplayName("staleHolds 테스트")
    class StaleHoldsTest {

        @Test
        @DisplayName("삭제 요청 뒤 7일이 되기 전에는 오래 보존 중인 신고로 세지 않고 점검 알림도 뜨지 않는다")
        void staleHolds_beforeSevenDays_isEmpty() {
            // Given
            heldPost("203.0.113.63");

            // When
            clock.advance(Duration.ofDays(6));

            // Then
            assertThat(reports.staleHolds() + " " + alertKinds().contains("report-delete-hold-stale")).isEqualTo(
                    new StaleHolds(0, 0, 0) + " false");
        }

        @Test
        @DisplayName("삭제 요청 뒤 7일이 지나면 건수, 가장 오래된 요청의 경과 일수, 심의 회신 대기 건수를 센다")
        void staleHolds_afterSevenDays_countsOldestAndUnderReview() {
            // Given
            heldPost("203.0.113.64");
            clock.advance(Duration.ofDays(3));
            long reviewed = reportedPost("ILLEGAL_FILMING", "203.0.113.65");
            handle(reportAdmin(), lastReportId(), "\"action\":\"REVIEW_REQUEST\"");
            lookup.holdDeletion(GuestPosts.TYPE, reviewed, ReportLookup.DeletionCause.AUTHOR);

            // When
            clock.advance(Duration.ofDays(8));

            // Then
            assertThat(reports.staleHolds()).isEqualTo(new StaleHolds(2, 11, 1));
        }

        @Test
        @DisplayName("삭제 요청 뒤 7일이 지난 미처리 신고가 있으면 건수와 날수를 담은 점검 알림이 신고 목록을 가리키며 뜬다")
        void staleHolds_afterSevenDays_showsReviewAlert() {
            // Given
            heldPost("203.0.113.66");
            clock.advance(Duration.ofDays(8));
            AdminBrowser admin = admins.loginAsSuperAdmin();

            // When
            JsonNode alerts = admin.json(admin.get("/api/admin/dashboard/review-alerts"));

            // Then
            String found = "";
            for (JsonNode alert : alerts) {
                if ("report-delete-hold-stale".equals(alert.get("kind")
                        .asString())) {
                    found = alert.get("count")
                            .asInt() + " "
                            + alert.get("link")
                                    .asString()
                            + " " + alert.get("message")
                                    .asString();
                }
            }
            assertThat(found).startsWith("1 reports ")
                    .contains("1건", "8일 전", "심의 회신 대기 0건");
        }

        @Test
        @DisplayName("신고 처리가 끝나면 오래 보존 중인 신고에서 빠진다")
        void staleHolds_reportHandled_isEmpty() {
            // Given
            heldPost("203.0.113.67");
            clock.advance(Duration.ofDays(8));

            // When
            handle(reportAdmin(), lastReportId(), "\"action\":\"DISMISS\"");

            // Then
            assertThat(reports.staleHolds()).isEqualTo(new StaleHolds(0, 0, 0));
        }
    }

    @Nested
    @DisplayName("alertStaleHolds 테스트")
    class AlertStaleHoldsTest {

        @Test
        @DisplayName("오래 보존 중인 신고가 있으면 운영 알림 메일로 건수와 경과 일수를 알린다(대상과 내용은 넣지 않는다)")
        void alertStaleHolds_staleHold_sendsOpsMail() {
            // Given
            heldPost("203.0.113.68");
            clock.advance(Duration.ofDays(8));

            // When
            reports.alertStaleHolds();
            outbox.deliverPending();

            // Then
            assertThat(mails.lastTo(OPS_EMAIL)
                    .subject() + "\n"
                    + mails.lastTo(OPS_EMAIL)
                            .text())
                    .contains("삭제 요청 뒤 처리하지 않은 신고", "보존 중인 신고(건)", "가장 오래된 삭제 요청이 지난 날수(일)", "8")
                    .doesNotContain(GuestPosts.TYPE, "잠가 둔 시험 글");
        }

        @Test
        @DisplayName("같은 주에는 다시 보내지 않고 일주일이 지나도 남아 있으면 다시 보낸다")
        void alertStaleHolds_repeated_sendsOncePerWeek() {
            // Given
            heldPost("203.0.113.69");
            clock.advance(Duration.ofDays(8));
            boolean first = reports.alertStaleHolds();
            clock.advance(Duration.ofDays(3));
            boolean sameWeek = reports.alertStaleHolds();
            clock.advance(Duration.ofDays(4));

            // When
            boolean nextWeek = reports.alertStaleHolds();

            // Then
            outbox.deliverPending();
            assertThat(first + " " + sameWeek + " " + nextWeek + " " + mails.to(OPS_EMAIL)
                    .size()).isEqualTo("true false true 2");
        }

        @Test
        @DisplayName("오래 보존 중인 신고가 없으면 보내지 않고 발송 기록도 남기지 않는다")
        void alertStaleHolds_nothingStale_sendsNothing() {
            // Given
            heldPost("203.0.113.70");
            clock.advance(Duration.ofDays(6));

            // When
            boolean sent = reports.alertStaleHolds();

            // Then
            Integer recorded = superuser().sql(
                    "SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'report.delete-hold-alert'")
                    .query(Integer.class)
                    .single();
            assertThat(sent + " " + recorded).isEqualTo("false 0");
        }
    }

    @Nested
    @DisplayName("list 테스트")
    class ListTest {

        @Test
        @DisplayName("held=true로 조회하면 삭제 요청을 받아 보존 중이고 아직 처리하지 않은 신고만 나온다")
        void list_heldFilter_returnsOnlyHeldPendingReports() {
            // Given
            reportedPost("SPAM", "203.0.113.71");
            heldPost("203.0.113.72");
            long held = lastReportId();
            heldPost("203.0.113.73");
            AdminBrowser admin = reportAdmin();
            handle(admin, lastReportId(), "\"action\":\"DISMISS\"");

            // When
            JsonNode page = admin.json(admin.get(ADMIN + "?held=true"));

            // Then
            assertThat(page.get("items")
                    .size() + " "
                    + page.get("items")
                            .get(0)
                            .get("id")
                            .asLong())
                    .isEqualTo("1 " + held);
        }
    }

    @Nested
    @DisplayName("holdsPurge 테스트")
    class HoldsPurgeTest {

        @Test
        @DisplayName("처리 중인 신고가 있는 글은 코어가 영구 삭제하지 않고 남겨 두며 신고에 삭제 요청이 적힌다")
        void holdsPurge_pendingReport_holdsAndMarksReport() {
            // Given
            long id = reportedPost("SPAM", "203.0.113.74");

            // When
            boolean held = purges.hold(Owner.of(GuestPosts.TYPE, id), ContentPurgeCause.SYSTEM);

            // Then
            assertThat(held + " " + purges.isHeld(Owner.of(GuestPosts.TYPE, id)) + " " + view(reportAdmin(),
                    lastReportId()).get("deletion")
                    .get("cause")
                    .asString()).isEqualTo("true true CONTENT_PURGE");
        }

        @Test
        @DisplayName("신고가 없는 글은 남겨 두지 않는다(바로 지운다)")
        void holdsPurge_noReport_doesNotHold() {
            // Given
            long id = posts.create();

            // When
            boolean held = purges.hold(Owner.of(GuestPosts.TYPE, id), ContentPurgeCause.SYSTEM);

            // Then
            assertThat(held + " " + purges.isHeld(Owner.of(GuestPosts.TYPE, id))).isEqualTo("false false");
        }

        @Test
        @DisplayName("그 글의 마지막 신고가 끝나는 처리에서 코어가 남겨 둔 글의 영구 삭제를 마무리한다")
        void handle_lastReportClosed_finishesHeldPurge() {
            // Given
            long id = reportedPost("SPAM", "203.0.113.75");
            purges.hold(Owner.of(GuestPosts.TYPE, id), ContentPurgeCause.SYSTEM);
            int before = posts.purgeFinished(id);

            // When
            handle(reportAdmin(), lastReportId(), "\"action\":\"DISMISS\"");

            // Then
            assertThat(before + " " + posts.purgeFinished(id) + " " + purges.isHeld(Owner.of(GuestPosts.TYPE, id)))
                    .isEqualTo("0 1 false");
        }

        @Test
        @DisplayName("신고가 여러 건이면 모두 끝나야 영구 삭제를 마무리한다")
        void handle_oneOfTwoReportsClosed_keepsHolding() {
            // Given
            long id = reportedPost("SPAM", "203.0.113.76");
            long first = lastReportId();
            admins.newBrowser()
                    .remoteAddress("203.0.113.77")
                    .postJson(REPORT, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id
                            + ",\"reason\":\"ABUSE\",\"illegalKinds\":null}");
            purges.hold(Owner.of(GuestPosts.TYPE, id), ContentPurgeCause.SYSTEM);

            // When
            handle(reportAdmin(), first, "\"action\":\"DISMISS\"");

            // Then
            assertThat(posts.purgeFinished(id) + " " + purges.isHeld(Owner.of(GuestPosts.TYPE, id))).isEqualTo(
                    "0 true");
        }

        @Test
        @DisplayName("끝났다는 알림을 놓쳐도 매시 작업이 다시 물어 남겨 둔 글의 영구 삭제를 마무리한다")
        void releaseSettled_missedNotification_finishesHeldPurge() {
            // Given
            long id = reportedPost("SPAM", "203.0.113.78");
            purges.hold(Owner.of(GuestPosts.TYPE, id), ContentPurgeCause.SYSTEM);
            int pending = purges.releaseSettled();
            superuser().sql("UPDATE kasl.report SET status = 'DISMISSED', handled_at = now()")
                    .update();

            // When
            int released = purges.releaseSettled();

            // Then
            assertThat(pending + " " + released + " " + posts.purgeFinished(id)).isEqualTo("0 1 1");
        }
    }
}
