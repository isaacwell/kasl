package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.ReportDeadlineAlerts;
import dev.isaacwell.kasl.moderation.internal.ReportDeadlineAlerts.NoticeDue;
import dev.isaacwell.kasl.moderation.internal.ReportDeadlineAlerts.Overdue;
import dev.isaacwell.kasl.moderation.internal.ReportJobs;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.LogLeakMarkers;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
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
 * 처리가 늦어지는 신고의 알림: 판단을 기다린 지 오래된 신고(불법촬영물 등 24시간, 그 밖의 사유 3일)는 점검 알림과 하루 한 번의 운영 알림 메일로, 결과 통지 기한이 2일 안으로 닥친 정식 신고는 운영
 * 알림 메일로 알린다. 신고인 연락처는 처리 중에는 지우지 않는다. 메일은 테스트용 발송기가 받는다(실제로 보내지 않는다).
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = "kasl.ops-alert.recipients="
                + ModerationDeleteHoldTest.OPS_EMAIL)
class ModerationDeadlineAlertsTest {

    private static final String OPS_EMAIL = ModerationDeleteHoldTest.OPS_EMAIL;

    private static final String REPORT = ReportLookup.PUBLIC_PATH;

    private static final String FORMAL = "/api/public/reports/formal";

    private static final String ADMIN = "/api/admin/reports";

    /** 정식 신고서에 넣는 지어낸 이름과 번호(실제 사람의 것이 아니다). */
    private static final String FORMAL_NAME = "시험신고인카타파하";

    private static final String FORMAL_PHONE = "010-0000-7613";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReportDeadlineAlerts alerts;

    @Autowired
    private ReportJobs jobs;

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

    /** 새 글 하나를 그 주소의 방문자가 신고한다. 신고 응답을 돌려준다. */
    private JsonNode report(String reason, String ip) {
        return reportPost(posts.create(), reason, ip);
    }

    private JsonNode reportPost(long id, String reason, String ip) {
        String kinds = "ILLEGAL_FILMING".equals(reason) ? "[\"NONCONSENSUAL_FILMING\"]" : "null";
        AdminBrowser visitor = admins.newBrowser()
                .remoteAddress(ip);
        MockHttpServletResponse response = visitor.postJson(REPORT, "{\"targetType\":\"" + GuestPosts.TYPE
                + "\",\"targetId\":" + id + ",\"reason\":\"" + reason + "\",\"illegalKinds\":" + kinds + "}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return visitor.json(response);
    }

    /** 불법촬영물 신고에 정식 신고서를 이어서 낸다. 신고의 id를 돌려준다. */
    private long formalReport(String ip) {
        String token = report("ILLEGAL_FILMING", ip).get("formalToken")
                .asString();
        LogLeakMarkers.register(FORMAL_NAME, "01000007613");
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(FORMAL, "{\"token\":\"" + token + "\",\"name\":\"" + FORMAL_NAME + "\",\"phone\":\""
                        + FORMAL_PHONE + "\",\"email\":\"reporter-0199@example.com\",\"consent\":true}");
        assertThat(response.getStatus()).as("정식 신고 응답")
                .isEqualTo(201);
        return lastReportId();
    }

    private int handle(AdminBrowser admin, long reportId, String body) {
        long version = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        return admin.postJson(ADMIN + "/" + reportId + "/handle", "{" + body + ",\"note\":\"시험 처리\",\"version\":"
                + version + "}")
                .getStatus();
    }

    /** 점검 알림의 "건수 기한". */
    private String alertDue(String kind) {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        return admin.json(admin.get("/api/admin/dashboard/review-alerts"))
                .valueStream()
                .filter(alert -> kind.equals(alert.get("kind")
                        .asString()))
                .map(alert -> alert.get("count")
                        .asInt() + " "
                        + alert.get("dueOn")
                                .asString())
                .findFirst()
                .orElse("");
    }

    private String alertMessage(String kind) {
        AdminBrowser admin = admins.loginAsSuperAdmin();
        for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
            if (kind.equals(alert.get("kind")
                    .asString())) {
                return alert.get("message")
                        .asString();
            }
        }
        return "";
    }

    private List<String> opsSubjects() {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .map(MailMessage::subject)
                .toList();
    }

    private static long count(List<String> subjects, String part) {
        return subjects.stream()
                .filter(subject -> subject.contains(part))
                .count();
    }

    private static int contactCount() {
        return superuser().sql("SELECT count(*) FROM kasl.report_contact")
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("overdue 테스트")
    class OverdueTest {

        @Test
        @DisplayName("불법촬영물 등 신고는 24시간, 그 밖의 신고는 3일이 지나기 전에는 늦어진 신고로 세지 않는다")
        void overdue_beforeThresholds_isEmpty() {
            // Given
            report("ILLEGAL_FILMING", "203.0.113.11");
            report("SPAM", "203.0.113.12");

            // When
            clock.advance(Duration.ofHours(23));

            // Then
            assertThat(alerts.overdue() + " " + alertMessage("report-overdue"))
                    .isEqualTo(new Overdue(0, 0, 0, 0) + " ");
        }

        @Test
        @DisplayName("바로 차단한 불법촬영물 신고가 24시간 넘게 판단을 기다리면 늦어진 신고로 세고 그 밖의 신고는 3일 뒤부터 센다")
        void overdue_afterThresholds_countsByReason() {
            // Given
            report("ILLEGAL_FILMING", "203.0.113.13");
            report("SPAM", "203.0.113.14");
            clock.advance(Duration.ofHours(25));
            Overdue afterOneDay = alerts.overdue();

            // When
            clock.advance(Duration.ofDays(3));

            // Then
            assertThat(afterOneDay + " " + alerts.overdue())
                    .isEqualTo(new Overdue(1, 0, 0, 1) + " " + new Overdue(1, 1, 0, 4));
        }

        @Test
        @DisplayName("늦어진 신고가 있으면 건수와 날수를 담은 점검 알림이 뜬다")
        void overdue_afterThresholds_showsReviewAlert() {
            // Given
            report("RIGHTS_INFRINGEMENT", "203.0.113.15");

            // When
            clock.advance(Duration.ofDays(4));

            // Then
            assertThat(alertMessage("report-overdue")).contains("1건", "그 밖의 신고 3일 초과 1건", "4일 전");
        }

        @Test
        @DisplayName("관리자가 처리한 신고는 늦어진 신고에서 빠진다(임시조치로 막아 둔 신고도 판단한 것이다)")
        void overdue_handled_isEmpty() {
            // Given
            report("RIGHTS_INFRINGEMENT", "203.0.113.16");
            clock.advance(Duration.ofDays(4));

            // When
            handle(reportAdmin(), lastReportId(), "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // Then
            assertThat(alerts.overdue()).isEqualTo(new Overdue(0, 0, 0, 0));
        }
    }

    @Nested
    @DisplayName("점검 알림의 기한 테스트")
    class AlertDueOnTest {

        @Test
        @DisplayName("결과 통지 기한 알림은 가장 이른 통지 기한을 싣는다")
        void alerts_noticeDue_carriesEarliestDueDate() {
            // Given
            LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Seoul"));
            formalReport("203.0.113.17");
            clock.advance(Duration.ofDays(1));
            formalReport("203.0.113.18");

            // When
            clock.advance(Duration.ofDays(11));

            // Then
            assertThat(alertDue("report-notice-due")).isEqualTo("2 " + today.plusDays(14));
        }

        @Test
        @DisplayName("임시조치 만료 예정과 만료 알림은 임시조치가 끝나는 날을 싣는다")
        void alerts_measure_carriesMeasureEnd() {
            // Given
            LocalDate end = LocalDate.ofInstant(clock.instant()
                    .plus(Duration.ofDays(7)), ZoneId.of("Asia/Seoul"));
            report("RIGHTS_INFRINGEMENT", "203.0.113.19");
            handle(reportAdmin(), lastReportId(), "\"action\":\"TEMPORARY_BLOCK\",\"days\":7");

            // When
            clock.advance(Duration.ofDays(5));
            String expiring = alertDue("report-measure-expiring");
            clock.advance(Duration.ofDays(3));

            // Then
            assertThat(expiring + " / " + alertDue("report-measure-expired")).isEqualTo("1 " + end + " / 1 " + end);
        }
    }

    @Nested
    @DisplayName("alert 테스트")
    class AlertTest {

        @Test
        @DisplayName("늦어진 신고가 있으면 운영 알림 메일로 건수만 알리고 남아 있는 동안 하루에 한 번 다시 보낸다")
        void alert_overdue_sendsOncePerDay() {
            // Given
            report("SPAM", "203.0.113.21");
            clock.advance(Duration.ofDays(4));
            jobs.runPurge();
            clock.advance(Duration.ofHours(5));
            jobs.runPurge();
            long firstDay = count(opsSubjects(), "처리가 늦어지는 신고");
            clock.advance(Duration.ofHours(19));

            // When
            jobs.runPurge();

            // Then
            assertThat(firstDay + " " + count(opsSubjects(), "처리가 늦어지는 신고") + " " + mails.lastTo(OPS_EMAIL)
                    .text()
                    .contains(GuestPosts.TYPE)).isEqualTo("1 2 false");
        }

        @Test
        @DisplayName("접수하며 바로 차단한 불법촬영물 신고는 점검 알림만 바로 뜨고, 운영 알림 메일은 24시간 동안 판단하지 않았을 때 나간다")
        void alert_blockedAtOnce_mailsOnlyAfterADay() {
            // Given
            report("ILLEGAL_FILMING", "203.0.113.24");
            jobs.runPurge();
            String atOnce = !alertMessage("report-urgent").isEmpty() + " " + opsSubjects().size();
            clock.advance(Duration.ofHours(23));
            jobs.runPurge();
            int beforeADay = opsSubjects().size();

            // When
            clock.advance(Duration.ofHours(2));
            jobs.runPurge();

            // Then
            assertThat(atOnce + " " + beforeADay + " " + count(opsSubjects(), "처리가 늦어지는 신고")).isEqualTo("true 0 0 1");
        }

        /** 상한을 넘겨 막지 않은 신고 하나를 만든다(앞의 세 건은 바로 막힌다). */
        private void reportNotBlocked(String ip) {
            for (int count = 0; count < 4; count++) {
                report("ILLEGAL_FILMING", ip);
            }
        }

        @Test
        @DisplayName("상한을 넘어 막지 않은 신고는 다음 실행에서 바로 알리고, 새로 생기지 않으면 하루 뒤에야 다시 알린다")
        void alert_notBlocked_sendsAtOnceThenDaily() {
            // Given
            reportNotBlocked("203.0.113.25");
            jobs.runPurge();
            long first = count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고");
            clock.advance(Duration.ofHours(1));
            jobs.runPurge();
            long hourLater = count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고");

            // When
            clock.advance(Duration.ofHours(23));
            jobs.runPurge();

            // Then
            assertThat(first + " " + hourLater + " " + count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고"))
                    .isEqualTo("1 1 2");
        }

        @Test
        @DisplayName("알린 뒤에 막지 않은 신고가 새로 들어오면 하루를 기다리지 않고 다음 실행에서 다시 한 통 알린다")
        void alert_newNotBlockedAfterMail_sendsAgain() {
            // Given
            reportNotBlocked("203.0.113.26");
            jobs.runPurge();
            clock.advance(Duration.ofMinutes(30));
            report("ILLEGAL_FILMING", "203.0.113.26");
            clock.advance(Duration.ofMinutes(30));

            // When
            jobs.runPurge();

            // Then
            assertThat(count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고")).isEqualTo(2);
        }

        @Test
        @DisplayName("같은 날 처리가 늦어지는 신고의 메일이 먼저 나갔어도 막지 않은 신고는 따로 알린다")
        void alert_notBlockedAfterOverdueMail_sendsOwnMail() {
            // Given
            report("SPAM", "203.0.113.27");
            clock.advance(Duration.ofDays(4));
            jobs.runPurge();
            long before = count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고");
            reportNotBlocked("203.0.113.28");
            clock.advance(Duration.ofHours(1));

            // When
            jobs.runPurge();

            // Then
            List<String> subjects = opsSubjects();
            assertThat(before + " " + count(subjects, "처리가 늦어지는 신고") + " " + count(subjects, "숨김 처리되지 않은 불법촬영물 등 신고"))
                    .isEqualTo("0 1 1");
        }

        @Test
        @DisplayName("막지 않은 신고의 글을 다른 신고가 막았으면 알리지 않는다")
        void alert_notBlockedCoveredByOther_sendsNothing() {
            // Given
            reportNotBlocked("203.0.113.29");
            superuser().sql("""
                    INSERT INTO kasl.report (target_type, target_id, reason, status, auto_blocked, created_at)
                    SELECT target_type, target_id, reason, 'BLOCKED', true, created_at
                      FROM kasl.report WHERE status = 'OPEN'
                    """)
                    .update();

            // When
            jobs.runPurge();

            // Then
            assertThat(count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고")).isZero();
        }

        @Test
        @DisplayName("관리자가 조치하지 않기로 한 글이 불법촬영물로 다시 신고되면 막지 않되 전용 점검 알림이 뜨고, 다음 실행에서 바로 운영 알림 메일이 나간다")
        void alert_reviewedBefore_alertsAtOnce() {
            // Given
            report("ILLEGAL_FILMING", "203.0.113.30");
            long first = lastReportId();
            long postId = superuser().sql("SELECT target_id FROM kasl.report WHERE id = :id")
                    .param("id", first)
                    .query(Long.class)
                    .single();
            assertThat(handle(reportAdmin(), first, "\"action\":\"RESTORE\",\"confirmedNotIllegal\":true")).as("해제 응답")
                    .isEqualTo(200);
            jobs.runPurge();
            String before = alertMessage("report-auto-block-skipped") + count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고");

            // When
            reportPost(postId, "ILLEGAL_FILMING", "203.0.113.31");
            jobs.runPurge();

            // Then
            String status = superuser().sql("SELECT status FROM kasl.report WHERE id = :id")
                    .param("id", lastReportId())
                    .query(String.class)
                    .single();
            assertThat(before + " " + status + " " + count(opsSubjects(), "숨김 처리되지 않은 불법촬영물 등 신고"))
                    .isEqualTo("0 OPEN 1");
            assertThat(alertMessage("report-auto-block-skipped")).contains("다시 신고되었습니다", "내용이 변경되었는지")
                    .doesNotContain("상한");
        }

        @Test
        @DisplayName("늦어진 신고가 없으면 보내지 않고 발송 기록도 남기지 않는다")
        void alert_nothingOverdue_sendsNothing() {
            // Given
            report("SPAM", "203.0.113.22");
            clock.advance(Duration.ofDays(2));

            // When
            int sent = alerts.alert();

            // Then
            Integer recorded = superuser().sql(
                    "SELECT count(*) FROM kasl_audit.audit_log WHERE action LIKE 'report.%-alert'")
                    .query(Integer.class)
                    .single();
            assertThat(sent + " " + recorded).isEqualTo("0 0");
        }

        @Test
        @DisplayName("정식 신고의 결과 통지 기한이 2일 안으로 다가오면 운영 알림 메일로 알린다")
        void alert_noticeDueWithinTwoDays_sendsMail() {
            // Given
            formalReport("203.0.113.23");
            clock.advance(Duration.ofDays(11));
            alerts.alert();
            long before = count(opsSubjects(), "결과 통지 기한");

            // When
            clock.advance(Duration.ofDays(1));
            alerts.alert();

            // Then
            assertThat(before + " " + count(opsSubjects(), "결과 통지 기한") + " " + alerts.noticeDue()
                    .count()).isEqualTo("0 1 1");
        }

        @Test
        @DisplayName("기한을 연장하면 연장한 날의 2일 전까지는 결과 통지 기한을 알리지 않는다")
        void alert_noticeExtended_usesExtendedDate() {
            // Given
            long reportId = formalReport("203.0.113.24");
            clock.advance(Duration.ofDays(13));
            NoticeDue before = alerts.noticeDue();
            AdminBrowser admin = reportAdmin();
            LocalDate until = LocalDate.ofInstant(clock.instant(), ZoneId.of("Asia/Seoul"))
                    .plusDays(10);
            long version = admin.json(admin.get(ADMIN + "/" + reportId))
                    .get("version")
                    .asLong();

            // When
            int status = admin.postJson(ADMIN + "/" + reportId + "/notice-extension", "{\"until\":\"" + until
                    + "\",\"reason\":\"시험 연장\",\"version\":" + version + "}")
                    .getStatus();

            // Then
            assertThat(status + " " + before.count() + " " + alerts.noticeDue()
                    .count()).isEqualTo("200 1 0");
        }
    }

    @Nested
    @DisplayName("runPurge 테스트")
    class RunPurgeTest {

        @Test
        @DisplayName("처리 중인 신고의 신고인 연락처는 오래 지나도 지우지 않고 처리가 끝난 뒤 보유 기간이 지나면 지운다")
        void runPurge_openReport_keepsContactUntilClosed() {
            // Given
            long reportId = formalReport("203.0.113.31");
            clock.advance(Duration.ofDays(365 * 4));
            jobs.runPurge();
            int whileOpen = contactCount();
            handle(reportAdmin(), reportId, "\"action\":\"REMOVE\"");
            jobs.runPurge();
            int afterClose = contactCount();
            clock.advance(Duration.ofDays(365 * 3 + 2));

            // When
            jobs.runPurge();

            // Then
            assertThat(whileOpen + " " + afterClose + " " + contactCount()).isEqualTo("1 1 0");
        }

        @Test
        @DisplayName("파기 시각이 잘못 들어가 있어도 처리 중인 신고의 연락처는 지우지 않는다")
        void runPurge_openReportWithRetainUntil_keepsContact() {
            // Given
            long reportId = formalReport("203.0.113.32");
            superuser()
                    .sql("UPDATE kasl.report_contact SET retain_until = now() - interval '1 day' WHERE report_id = :id")
                    .param("id", reportId)
                    .update();

            // When
            jobs.runPurge();

            // Then
            assertThat(contactCount()).isEqualTo(1);
        }
    }
}
