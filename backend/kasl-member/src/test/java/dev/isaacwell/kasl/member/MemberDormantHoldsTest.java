package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberDormantHolds;
import dev.isaacwell.kasl.member.internal.MemberDormantHolds.SuspendedDormant;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteReportTarget;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 장기 미이용 자동 파기에서 건너뛰는 회원: 처리 중인 신고의 당사자(신고한 회원, 신고된 글을 쓴 회원)는 신고가 끝날 때까지 파기하지 않고, 정지된 회원은 안내도 파기도 하지 않는다. 둘 다 점검 알림과 주
 * 1회 운영 알림 메일로 알린다. 메일은 테스트용 발송기가 받는다(실제로 보내지 않는다).
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.ops-alert.recipients="
        + MemberDormantHoldsTest.OPS_EMAIL)
class MemberDormantHoldsTest {

    /** 운영 알림 메일을 받는 지어낸 주소. */
    static final String OPS_EMAIL = "ops-0199@example.com";

    private static final String REPORT = "/api/public/reports";

    private static final String REPORT_ADMIN = "/api/admin/reports";

    private static final String MEMBER_ADMIN = "/api/admin/members";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MemberJobs jobs;

    @Autowired
    private MemberDormantHolds holds;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static long memberCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member")
                .query(Long.class)
                .single();
    }

    /** 글 하나를 만든다. 글쓴 회원이 없으면 작성자 없는 글이다. */
    private static long createNote(@Nullable Long authorId) {
        return MemberFixtures.superuser()
                .sql("INSERT INTO site.member_note (member_id, body) VALUES (:memberId, '시험 글') RETURNING id")
                .param("memberId", authorId)
                .query(Long.class)
                .single();
    }

    /** 그 브라우저(회원이거나 비회원)가 글을 신고한다. 신고의 id를 돌려준다. */
    private static long report(AdminBrowser browser, long noteId) {
        MockHttpServletResponse response = browser.postJson(REPORT, "{\"targetType\":\"" + NoteReportTarget.TYPE
                + "\",\"targetId\":" + noteId + ",\"reason\":\"SPAM\",\"illegalKinds\":null,\"detail\":\"시험 신고\"}");
        assertThat(response.getStatus()).as("신고 응답")
                .isEqualTo(201);
        return MemberFixtures.superuser()
                .sql("SELECT max(id) FROM kasl.report")
                .query(Long.class)
                .single();
    }

    private void dismiss(long reportId) {
        AdminBrowser admin = admins.loginWith("reports:VIEW", "reports:UPDATE");
        long version = admin.json(admin.get(REPORT_ADMIN + "/" + reportId))
                .get("version")
                .asLong();
        int status = admin.postJson(REPORT_ADMIN + "/" + reportId + "/handle", "{\"action\":\"DISMISS\",\"days\":null"
                + ",\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":" + version + "}")
                .getStatus();
        assertThat(status).as("신고 처리 응답")
                .isEqualTo(200);
    }

    private void changeSuspension(long memberId, String action) {
        AdminBrowser admin = admins.loginWith("members:VIEW", "members:UPDATE")
                .reauthenticate();
        long version = admin.json(admin.get(MEMBER_ADMIN + "/" + memberId))
                .get("version")
                .asLong();
        int status = admin.postJson(MEMBER_ADMIN + "/" + memberId + "/" + action, "{\"version\":" + version
                + ",\"reason\":\"시험 사유\"" + ("suspend".equals(action) ? ",\"memberNotice\":\"안내\"}" : "}"))
                .getStatus();
        assertThat(status).as("정지·해제 응답")
                .isEqualTo(200);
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

    private long opsMails(String subjectPart) {
        outbox.deliverPending();
        return mails.to(OPS_EMAIL)
                .stream()
                .map(MailMessage::subject)
                .filter(subject -> subject.contains(subjectPart))
                .count();
    }

    /** 안내를 받고 파기의 때가 된 상태로 만든다(가입 뒤 336일에 안내, 31일 뒤). */
    private void passDormantPeriod() {
        clock.advance(Duration.ofDays(336));
        jobs.processDormant();
        clock.advance(Duration.ofDays(31));
    }

    @Nested
    @DisplayName("processDormant 테스트(처리 중인 신고의 당사자)")
    class ProcessDormantReportPartyTest {

        @Test
        @DisplayName("신고된 글을 쓴 회원은 파기의 때가 돼도 신고가 처리 중이면 파기하지 않는다")
        void processDormant_authorOfReportedContent_isKept() {
            // Given
            String email = MemberFixtures.email("held-author");
            MemberFixtures.activeMember(admins, mails, email, "신고된 글쓴이");
            report(admins.newBrowser()
                    .remoteAddress("203.0.113.51"), createNote(MemberFixtures.memberId(email)));
            passDormantPeriod();

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(purged + " " + memberCount() + " " + holds.reportHeldCount()).isEqualTo("0 1 1");
        }

        @Test
        @DisplayName("신고한 회원도 그 신고가 처리 중이면 파기하지 않는다")
        void processDormant_reporterOfOpenReport_isKept() {
            // Given
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, MemberFixtures.email("held-reporter"),
                    "신고한 회원");
            report(member, createNote(null));
            passDormantPeriod();

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(purged + " " + memberCount()).isEqualTo("0 1");
        }

        @Test
        @DisplayName("신고의 당사자가 아닌 회원은 같은 실행에서 그대로 파기한다")
        void processDormant_otherMember_isPurged() {
            // Given
            String author = MemberFixtures.email("held-one");
            MemberFixtures.activeMember(admins, mails, author, "남는 회원");
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("gone-one"), "지워질 회원");
            report(admins.newBrowser()
                    .remoteAddress("203.0.113.52"), createNote(MemberFixtures.memberId(author)));
            passDormantPeriod();

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(purged + " " + memberCount()).isEqualTo("1 1");
        }

        @Test
        @DisplayName("신고 처리가 끝나면 다음 실행이 파기한다")
        void processDormant_reportClosed_purgesOnNextRun() {
            // Given
            String email = MemberFixtures.email("released-author");
            MemberFixtures.activeMember(admins, mails, email, "풀려날 글쓴이");
            long reportId = report(admins.newBrowser()
                    .remoteAddress("203.0.113.53"), createNote(MemberFixtures.memberId(email)));
            passDormantPeriod();
            int held = jobs.processDormant();
            dismiss(reportId);

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(held + " " + purged + " " + memberCount()).isEqualTo("0 1 0");
        }

        @Test
        @DisplayName("파기를 연기한 회원이 있으면 점검 알림이 뜨고 운영 알림 메일을 일주일에 한 번 보낸다(회원의 정보는 넣지 않는다)")
        void processDormant_heldMember_alertsWeekly() {
            // Given
            String email = MemberFixtures.email("alert-author");
            MemberFixtures.activeMember(admins, mails, email, "알림 대상 글쓴이");
            report(admins.newBrowser()
                    .remoteAddress("203.0.113.54"), createNote(MemberFixtures.memberId(email)));
            passDormantPeriod();
            jobs.processDormant();
            clock.advance(Duration.ofDays(1));
            jobs.processDormant();
            long firstWeek = opsMails("파기를 연기한 회원");
            clock.advance(Duration.ofDays(6));

            // When
            jobs.processDormant();

            // Then
            assertThat(firstWeek + " " + opsMails("파기를 연기한 회원") + " " + alertMessage("member-purge-held-report")
                    .contains("1명") + " "
                    + mails.lastTo(OPS_EMAIL)
                            .text()
                            .contains(email))
                    .isEqualTo("1 2 true false");
        }
    }

    @Nested
    @DisplayName("processDormant 테스트(정지된 회원)")
    class ProcessDormantSuspendedTest {

        @Test
        @DisplayName("정지된 회원에게는 장기 미이용 안내를 보내지 않고 기간이 지나도 파기하지 않는다")
        void processDormant_suspendedMember_isNeitherNoticedNorPurged() {
            // Given
            String email = MemberFixtures.email("stopped");
            MemberFixtures.activeMember(admins, mails, email, "정지된 회원");
            changeSuspension(MemberFixtures.memberId(email), "suspend");
            // 정지를 알리는 메일은 먼저 보내, 아래에서 장기 미이용 안내만 센다.
            outbox.deliverPending();
            mails.clear();
            clock.advance(Duration.ofDays(336));
            jobs.processDormant();
            clock.advance(Duration.ofDays(31));

            // When
            int purged = jobs.processDormant();
            outbox.deliverPending();

            // Then
            assertThat(purged + " " + memberCount() + " " + mails.to(email)
                    .size()).isEqualTo("0 1 0");
        }

        @Test
        @DisplayName("안내를 받은 뒤에 정지된 회원도 파기하지 않고, 정지가 풀리면 새 안내를 받은 뒤에야 파기 대상이 된다")
        void processDormant_suspendedAfterNotice_needsNewNoticeAfterResume() {
            // Given
            String email = MemberFixtures.email("noticed-stopped");
            MemberFixtures.activeMember(admins, mails, email, "안내 뒤 정지된 회원");
            long id = MemberFixtures.memberId(email);
            clock.advance(Duration.ofDays(336));
            jobs.processDormant();
            changeSuspension(id, "suspend");
            clock.advance(Duration.ofDays(31));
            int whileSuspended = jobs.processDormant();
            changeSuspension(id, "resume");
            int rightAfterResume = jobs.processDormant();
            clock.advance(Duration.ofDays(31));

            // When
            int afterNewNotice = jobs.processDormant();

            // Then
            assertThat(whileSuspended + " " + rightAfterResume + " " + afterNewNotice + " " + memberCount()).isEqualTo(
                    "0 0 1 0");
        }

        @Test
        @DisplayName("장기 미이용 기간이 지난 정지 회원이 있으면 점검 알림이 뜨고 운영 알림 메일을 일주일에 한 번 보낸다")
        void processDormant_suspendedPastPeriod_alertsWeekly() {
            // Given
            String email = MemberFixtures.email("stopped-long");
            MemberFixtures.activeMember(admins, mails, email, "오래 정지된 회원");
            changeSuspension(MemberFixtures.memberId(email), "suspend");
            clock.advance(Duration.ofDays(360));
            jobs.processDormant();
            long beforePeriod = opsMails("정지 회원");
            clock.advance(Duration.ofDays(7));
            jobs.processDormant();
            clock.advance(Duration.ofDays(3));
            jobs.processDormant();
            long firstWeek = opsMails("정지 회원");
            clock.advance(Duration.ofDays(4));

            // When
            jobs.processDormant();

            // Then
            assertThat(beforePeriod + " " + firstWeek + " " + opsMails("정지 회원") + " " + holds.suspendedDormant()
                    + " " + alertMessage("member-suspended-dormant").contains("1명")).isEqualTo("0 1 2 "
                            + new SuspendedDormant(1, 374) + " true");
        }
    }
}
