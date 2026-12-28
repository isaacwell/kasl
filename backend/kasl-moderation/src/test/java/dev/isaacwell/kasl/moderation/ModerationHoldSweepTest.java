package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.internal.ReportAuditAction;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockHttpServletResponse;

/**
 * 잠가 둔 삭제의 매일 점검: 신고 처리가 끝났는데 마무리되지 않고 남은 잠가 둔 삭제를 찾아 마무리하고 운영 알림 메일로 알린다. 처리 중인 신고가 있는 글과 정상으로 마무리된 글은 건드리지 않는다. 메일은
 * 테스트용 발송기가 받는다(실제로 보내지 않는다).
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class,
        ModerationGuestReportTest.Targets.class}, properties = "kasl.ops-alert.recipients="
                + ModerationHoldSweepTest.OPS_EMAIL)
class ModerationHoldSweepTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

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

    /** 신고된 글 하나를 작성자가 지워 기능이 내용을 잠가 둔 상태로 만든다. 글의 id를 돌려준다. */
    private long createHeldPost(String ip) {
        long id = posts.create();
        MockHttpServletResponse response = admins.newBrowser()
                .remoteAddress(ip)
                .postJson(ReportLookup.PUBLIC_PATH, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id
                        + ",\"reason\":\"SPAM\",\"illegalKinds\":null}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        assertThat(lookup.holdDeletion(GuestPosts.TYPE, id, ReportLookup.DeletionCause.AUTHOR)).as("잠가 두기")
                .isTrue();
        posts.hold(id);
        return id;
    }

    /** 신고 처리의 마무리를 놓친 상황: 신고 행만 끝난 상태로 바뀌고 기능의 마무리는 불리지 않았다. */
    private static void closeReportsWithoutFinishing(long targetId) {
        superuser().sql("""
                UPDATE kasl.report SET status = 'DISMISSED', handled_at = now()
                 WHERE target_type = :type AND target_id = :id
                """)
                .param("type", GuestPosts.TYPE)
                .param("id", targetId)
                .update();
    }

    private long sweepMails() {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .filter(mail -> mail.subject()
                        .contains("마무리되지 않은 삭제 요청을 정리했습니다"))
                .count();
    }

    @Nested
    @DisplayName("finishMissedDeletions 테스트")
    class FinishMissedDeletionsTest {

        @Test
        @DisplayName("신고가 끝났는데 마무리되지 않고 남은 잠가 둔 삭제를 찾아 마무리한다")
        void finishMissedDeletions_missedFinish_finishesDeletion() {
            // Given
            long id = createHeldPost("203.0.113.90");
            closeReportsWithoutFinishing(id);

            // When
            int finished = reports.finishMissedDeletions();

            // Then
            assertThat(finished + " " + posts.finished(id) + " " + posts.heldDeletionIds()).isEqualTo("1 1 []");
        }

        @Test
        @DisplayName("놓친 마무리를 찾으면 건수와 종류만 담은 운영 알림 메일을 보내고 감사 기록을 남긴다")
        void finishMissedDeletions_missedFinish_sendsOpsMailAndAudits() {
            // Given
            long id = createHeldPost("203.0.113.91");
            closeReportsWithoutFinishing(id);

            // When
            reports.finishMissedDeletions();

            // Then
            Long audits = superuser().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = :action")
                    .param("action", ReportAuditAction.DELETE_HOLD_SWEEP.code())
                    .query(Long.class)
                    .single();
            assertThat(sweepMails() + " " + audits + " " + mails.lastTo(OPS_EMAIL)
                    .text()
                    .contains("잠가 둔 시험 글")).isEqualTo("1 1 false");
        }

        @Test
        @DisplayName("처리 중인 신고가 있는 잠가 둔 삭제는 마무리하지 않고 알리지도 않는다")
        void finishMissedDeletions_pendingReport_keepsHold() {
            // Given
            long id = createHeldPost("203.0.113.92");

            // When
            int finished = reports.finishMissedDeletions();

            // Then
            assertThat(finished + " " + posts.finished(id) + " " + posts.heldDeletionIds() + " " + sweepMails())
                    .isEqualTo("0 0 [" + id + "] 0");
        }

        @Test
        @DisplayName("신고 처리가 끝나며 정상으로 마무리된 삭제는 다시 건드리지 않고 알리지도 않는다")
        void finishMissedDeletions_finishedByHandling_doesNothing() {
            // Given
            long id = createHeldPost("203.0.113.93");
            AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
            long reportId = superuser().sql("SELECT max(id) FROM kasl.report")
                    .query(Long.class)
                    .single();
            long version = admin.json(admin.get(ADMIN + "/" + reportId))
                    .get("version")
                    .asLong();
            int handled = admin.postJson(ADMIN + "/" + reportId + "/handle",
                    "{\"action\":\"DISMISS\",\"note\":\"시험 처리\",\"version\":" + version + "}")
                    .getStatus();

            // When
            int finished = reports.finishMissedDeletions();

            // Then
            assertThat(handled + " " + finished + " " + posts.finished(id) + " " + sweepMails()).isEqualTo("200 0 1 0");
        }
    }
}
