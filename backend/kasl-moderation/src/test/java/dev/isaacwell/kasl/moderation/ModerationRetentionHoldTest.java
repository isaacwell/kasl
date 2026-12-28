package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.retention.RetentionHold;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.test.RetentionHoldRequests;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 신고 기록의 자동 삭제 보류 (코어 {@code RetentionHolds}): 보류가 걸린 신고는 처리 뒤 5일의 신고인 IP 해시 비우기와 3년 뒤의 신고 행 삭제가 건너뛰고, 해제하면 다음 실행이 지운다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationRetentionHoldTest {

    private static final String ADMIN = "/api/admin/reports";

    private static final String HOLDS = "/api/admin/retention-holds";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private Reports reports;

    @Autowired
    private RetentionHoldOperations holds;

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

    /** 방문자가 글 하나를 신고하고 관리자가 기각한다. 신고의 id를 돌려준다. */
    private long createHandledReport(String ip) {
        long postId = posts.create();
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + postId
                        + ",\"reason\":\"SPAM\",\"illegalKinds\":null}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        long reportId = superuser().sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = admin.json(admin.get(ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        int status = admin.postJson(ADMIN + "/" + reportId + "/handle", "{\"action\":\"DISMISS\",\"note\":\"시험 처리\","
                + "\"version\":" + version + "}")
                .getStatus();
        assertThat(status).as("신고 처리 응답")
                .isEqualTo(200);
        return reportId;
    }

    /** 최고관리자가 재인증 뒤 API로 신고 기록에 보류를 건다. 보류의 id를 돌려준다. */
    private long createHold(long reportId, int days) {
        AdminBrowser admin = admins.loginAsSuperAdmin()
                .reauthenticate();
        MockHttpServletResponse response = admin.postJson(HOLDS, "{\"targetType\":\"report\",\"targetId\":" + reportId
                + ",\"basis\":\"OTHER\",\"reason\":\"보전 요청 공문에 따른 보류\",\"reference\":\"시험-2026-0199\",\"expiresOn\":\""
                + KstTime.today(
                        clock)
                        .plusDays(days)
                + "\"" + RetentionHoldRequests.requiredFields("OTHER") + "}");
        assertThat(response.getStatus()).as("보류 등록 응답")
                .isEqualTo(201);
        return admin.json(response)
                .get("id")
                .asLong();
    }

    private void release(long holdId) {
        RetentionHold hold = holds.list(false, 0, 10)
                .stream()
                .filter(each -> each.id() == holdId)
                .findFirst()
                .orElseThrow();
        holds.release(holdId, "요청 기관의 종결 통보", hold.version());
    }

    private static boolean hasIpHash(long reportId) {
        return superuser().sql("SELECT reporter_ip_hash IS NOT NULL FROM kasl.report WHERE id = :id")
                .param("id", reportId)
                .query(Boolean.class)
                .single();
    }

    private static long reportCount() {
        return superuser().sql("SELECT count(*) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("purgeIpHashes 테스트")
    class PurgeIpHashesTest {

        @Test
        @DisplayName("보류가 걸린 신고의 신고인 IP 해시는 처리 뒤 5일이 지나도 비우지 않고 다른 신고의 것만 비운다")
        void purgeIpHashes_reportUnderHold_keepsIpHash() {
            // Given
            long held = createHandledReport("203.0.113.171");
            long plain = createHandledReport("203.0.113.172");
            createHold(held, 90);
            clock.advance(Duration.ofDays(6));

            // When
            int cleared = reports.purgeIpHashes();

            // Then
            assertThat(cleared + " " + hasIpHash(held) + " " + hasIpHash(plain)).isEqualTo("1 true false");
        }

        @Test
        @DisplayName("보류를 해제하면 다음 실행이 비운다")
        void purgeIpHashes_holdReleased_clearsOnNextRun() {
            // Given
            long reportId = createHandledReport("203.0.113.173");
            long holdId = createHold(reportId, 90);
            clock.advance(Duration.ofDays(6));
            int whileHeld = reports.purgeIpHashes();
            release(holdId);

            // When
            int cleared = reports.purgeIpHashes();

            // Then
            assertThat(whileHeld + " " + cleared + " " + hasIpHash(reportId)).isEqualTo("0 1 false");
        }
    }

    @Nested
    @DisplayName("purgeRecords 테스트")
    class PurgeRecordsTest {

        @Test
        @DisplayName("보류가 걸린 신고 행은 3년이 지나도 지우지 않고 보류가 만료되면 다음 실행이 지운다")
        void purgeRecords_reportUnderHold_survivesUntilHoldExpires() {
            // Given
            long held = createHandledReport("203.0.113.174");
            createHandledReport("203.0.113.175");
            clock.advance(Duration.ofDays(3 * 366));
            createHold(held, 30);

            // When
            int first = reports.purgeRecords();
            long afterFirst = reportCount();
            clock.advance(Duration.ofDays(31));
            int second = reports.purgeRecords();

            // Then
            assertThat(first + " " + afterFirst + " " + second + " " + reportCount()).isEqualTo("1 1 1 0");
        }
    }
}
