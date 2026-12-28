package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailMessage;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberAdminService;
import dev.isaacwell.kasl.member.internal.MemberScheduledSuspensions;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.JsonNode;

/**
 * 정지와 강제 탈퇴(이용계약의 해지): 회원에게 사유를 메일로 알리고, 정지한 날부터 30일이 지나기 전의 해지에는 기다리지 않는 사유를 받는다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
@DisplayName("정지·강제 탈퇴의 알림과 의견을 받는 기간 테스트")
class MemberTerminationTest {

    private static final String BASE = "/api/admin/members/";

    private static final String NOTICE = "이용약관 제10조에 따라 이용을 정지합니다.";

    private static final String TERMINATION = "\"reason\":\"되풀이함\",\"contentChoice\":\"KEEP\",\"memberNotice\":"
            + "\"이용약관 제13조에 따라 해지합니다.\"";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MutableClock clock;

    @Autowired
    private MemberAdminService adminService;

    @Autowired
    private MemberScheduledSuspensions scheduledSuspensions;

    @BeforeEach
    void setUp() {
        clock.reset();
        mails.clear();
        MemberFixtures.cleanUp(mails, admins);
    }

    private String createMember(String name) {
        String email = MemberFixtures.email(name);
        MemberFixtures.activeMember(admins, mails, email, "대상 " + name);
        outbox.deliverPending();
        mails.clear();
        return email;
    }

    private AdminBrowser superAdmin() {
        return admins.loginAsSuperAdmin()
                .reauthenticate();
    }

    private static JsonNode detail(AdminBrowser admin, long id) {
        return admin.json(admin.get(BASE + id));
    }

    private static MockHttpServletResponse suspend(AdminBrowser admin, long id) {
        return admin.postJson(BASE + id + "/suspend", "{\"version\":" + detail(admin, id).get("version")
                .asLong() + ",\"reason\":\"신고 3건 확인\",\"memberNotice\":" + MemberFixtures.json(NOTICE) + "}");
    }

    private static MockHttpServletResponse withdraw(AdminBrowser admin, long id, String more) {
        return admin.deleteJson(BASE + id, "{" + TERMINATION + more + "}");
    }

    private static String audit(String action, String key) {
        return MemberFixtures.superuser()
                .sql("SELECT coalesce(detail ->> :key, '없음') FROM kasl_audit.audit_log WHERE action = :action ORDER BY id DESC LIMIT 1")
                .param("key", key)
                .param("action", action)
                .query(String.class)
                .single();
    }

    private static long memberCount(long id) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("정지 테스트")
    class SuspendTest {

        @Test
        @DisplayName("회원에게 알릴 사유가 없으면 400이고 정지하지 않는다")
        void suspend_withoutMemberNotice_isRejected() {
            // Given
            long id = MemberFixtures.memberId(createMember("no-notice"));
            AdminBrowser admin = superAdmin();

            // When
            MockHttpServletResponse response = admin.postJson(BASE + id + "/suspend",
                    "{\"version\":" + detail(admin, id)
                            .get("version")
                            .asLong() + ",\"reason\":\"사유\"}");

            // Then
            assertThat(List.of(response.getStatus() + "", detail(admin, id).get("status")
                    .asString())).containsExactly("400", "ACTIVE");
        }

        @Test
        @DisplayName("정지하면 알릴 사유와 이용약관의 주소를 메일로 보내고, 감사 로그의 사유는 메일에 싣지 않는다")
        void suspend_member_mailsNoticeAndTermsAddress() {
            // Given
            String email = createMember("notice");
            long id = MemberFixtures.memberId(email);

            // When
            suspend(superAdmin(), id);

            // Then
            outbox.deliverPending();
            MailMessage mail = mails.lastTo(email);
            assertThat(mail.subject()).contains("회원 이용이 정지되었습니다");
            assertThat(mail.text()).contains(NOTICE, "이의가 있으면", "/terms")
                    .doesNotContain("신고 3건 확인");
            assertThat(audit("member.suspend", "memberNoticeSent")).isEqualTo("true");
        }

        @Test
        @DisplayName("복원 뒤 다시 적용한 정지와 기관 요청의 예약 정지는 이 메일을 보내지 않지만, 정지한 시각은 남긴다")
        void suspend_byReplayOrSchedule_sendsNoMail() {
            // Given
            String replayed = createMember("replayed");
            String scheduled = createMember("scheduled");
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            scheduledSuspensions.schedule(MemberFixtures.memberId(scheduled), start, start.plus(Duration.ofDays(5)),
                    "legal-request", 1);

            // When
            adminService.suspendForReplay(MemberFixtures.memberId(replayed));
            clock.set(start);
            scheduledSuspensions.apply();

            // Then
            outbox.deliverPending();
            assertThat(mails.all()).isEmpty();
            AdminBrowser admin = superAdmin();
            assertThat(List.of(detail(admin, MemberFixtures.memberId(replayed)).get("suspendedAt")
                    .isNull(),
                    detail(admin, MemberFixtures.memberId(scheduled)).get("suspendedAt")
                            .isNull()))
                    .containsExactly(false, false);
        }
    }

    @Nested
    @DisplayName("정지 해제 테스트")
    class ResumeTest {

        @Test
        @DisplayName("정지를 풀면 다시 로그인할 수 있다는 것과 문의처를 메일로 알리고, 감사 로그의 사유는 메일에 싣지 않는다")
        void resume_member_mailsNotice() {
            // Given
            String email = createMember("resumed");
            long id = MemberFixtures.memberId(email);
            AdminBrowser admin = superAdmin();
            suspend(admin, id);
            outbox.deliverPending();
            mails.clear();

            // When
            MockHttpServletResponse response = resume(admin, id);

            // Then
            outbox.deliverPending();
            assertThat(List.of(response.getStatus(), mails.all()
                    .size())).containsExactly(200, 1);
            MailMessage mail = mails.lastTo(email);
            assertThat(mail.subject()).contains("이용 정지를 해제했습니다");
            assertThat(mail.text()).contains("다시 로그인할 수 있습니다", "문의처", "/terms")
                    .doesNotContain("이의 인용");
            assertThat(audit("member.resume", "memberNoticeSent")).isEqualTo("true");
        }

        @Test
        @DisplayName("복원 뒤 본인 확인이 필요한 정지를 풀 때는 메일을 보내지 않는다: 적힌 주소가 본인의 것이 아닐 수 있다")
        void resume_identityCheck_sendsNoMail() {
            // Given
            long id = MemberFixtures.memberId(createMember("resumed-identity"));
            AdminBrowser admin = superAdmin();
            suspend(admin, id);
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET identity_check = true WHERE id = :id")
                    .param("id", id)
                    .update();
            outbox.deliverPending();
            mails.clear();

            // When
            MockHttpServletResponse response = resume(admin, id);

            // Then
            outbox.deliverPending();
            assertThat(List.of(response.getStatus() + "", mails.all()
                    .size() + "", audit("member.resume", "memberNoticeSent"))).containsExactly("200", "0", "false");
        }

        @Test
        @DisplayName("기관 요청의 예약 정지가 끝나 저절로 풀려도 같은 메일을 한 통 보낸다")
        void resume_scheduledEnd_mailsNotice() {
            // Given
            String email = createMember("resumed-scheduled");
            Instant start = clock.instant()
                    .plus(Duration.ofHours(1));
            Instant end = start.plus(Duration.ofDays(5));
            scheduledSuspensions.schedule(MemberFixtures.memberId(email), start, end, "legal-request", 2);
            clock.set(start);
            scheduledSuspensions.apply();

            // When
            clock.set(end);
            scheduledSuspensions.apply();
            scheduledSuspensions.apply();

            // Then
            outbox.deliverPending();
            assertThat(mails.all()).hasSize(1);
            assertThat(mails.lastTo(email)
                    .subject()).contains("이용 정지를 해제했습니다");
        }

        private static MockHttpServletResponse resume(AdminBrowser admin, long id) {
            return admin.postJson(BASE + id + "/resume", "{\"version\":" + detail(admin, id).get("version")
                    .asLong() + ",\"reason\":\"이의 인용\"}");
        }
    }

    @Nested
    @DisplayName("강제 탈퇴 테스트")
    class ForceWithdrawTest {

        @Test
        @DisplayName("정지한 지 30일이 지나면 사유 없이 해지하고, 파기한 뒤에도 알리는 메일이 간다")
        void forceWithdraw_afterOpinionPeriod_mailsAndDestroys() {
            // Given
            String email = createMember("after");
            long id = MemberFixtures.memberId(email);
            suspend(superAdmin(), id);
            clock.advance(Duration.ofDays(30));
            AdminBrowser admin = superAdmin();
            JsonNode termination = detail(admin, id).get("termination");

            // When
            MockHttpServletResponse response = withdraw(admin, id, "");

            // Then
            assertThat(List.of(termination.get("periodDays")
                    .asString(),
                    termination.get("suspendedDays")
                            .asString(),
                    termination.get("passed")
                            .asString(),
                    response.getStatus() + "", memberCount(id) + "", audit("member.force-withdraw", "suspendedDays"),
                    audit("member.force-withdraw", "earlyReason"), audit("member.force-withdraw", "memberNoticeSent")))
                    .containsExactly("30", "30", "true", "204", "0", "30", "없음", "true");
            outbox.deliverPending();
            MailMessage mail = mails.lastTo(email);
            assertThat(mail.subject()).contains("회원 이용계약이 해지되었습니다");
            assertThat(mail.text()).contains("이용약관 제13조에 따라 해지합니다.", "삭제한 계정은 복구할 수 없습니다", "/terms")
                    .doesNotContain("되풀이함", "이의가 있으면");
        }

        @Test
        @DisplayName("쓴 글을 남겼으면 남긴 사실과 삭제를 요구하는 화면을, 지웠으면 지운 사실을 메일로 알린다")
        void forceWithdraw_contentChoice_isToldInMail() {
            // Given
            String kept = createMember("content-kept");
            String deleted = createMember("content-deleted");
            AdminBrowser admin = superAdmin();
            String early = ",\"earlyReason\":\"회원이 탈퇴를 요청함\"}";

            // When
            admin.deleteJson(BASE + MemberFixtures.memberId(kept), "{" + TERMINATION + early);
            admin.deleteJson(BASE + MemberFixtures.memberId(deleted), "{" + TERMINATION.replace("KEEP", "DELETE")
                    + early);

            // Then
            outbox.deliverPending();
            assertThat(mails.lastTo(kept)
                    .text()).contains("쓰신 글과 댓글은 삭제하지 않았습니다", "/privacy-request")
                    .doesNotContain("글과 댓글도 삭제합니다");
            assertThat(mails.lastTo(deleted)
                    .text()).contains("쓰신 글과 댓글도 삭제합니다")
                    .doesNotContain("/privacy-request");
        }

        @Test
        @DisplayName("알릴 사유가 없으면 400이고 파기하지 않는다")
        void forceWithdraw_withoutMemberNotice_isRejected() {
            // Given
            long id = MemberFixtures.memberId(createMember("no-notice-out"));

            // When
            MockHttpServletResponse response = superAdmin().deleteJson(BASE + id,
                    "{\"reason\":\"사유\",\"contentChoice\":\"KEEP\",\"earlyReason\":\"요청\"}");

            // Then
            assertThat(List.of((long) response.getStatus(), memberCount(id))).containsExactly(400L, 1L);
        }

        @ParameterizedTest(name = "정지한 지 {0}일")
        @ValueSource(ints = {-1, 0, 29})
        @DisplayName("정지하지 않았거나(-1) 30일이 지나기 전이면 기다리지 않는 사유가 있어야 하고, 있으면 감사 로그에 남는다")
        void forceWithdraw_beforeOpinionPeriod_requiresEarlyReason(int days) {
            // Given
            long id = MemberFixtures.memberId(createMember("early" + days));
            if (days >= 0) {
                suspend(superAdmin(), id);
                clock.advance(Duration.ofDays(days));
            }
            AdminBrowser admin = superAdmin();

            // When
            MockHttpServletResponse refused = withdraw(admin, id, "");
            long kept = memberCount(id);
            MockHttpServletResponse accepted = withdraw(admin, id, ",\"earlyReason\":\"회원이 탈퇴를 요청함\"");

            // Then
            assertThat(admin.json(refused)
                    .get("errors")
                    .get(0)
                    .get("field")
                    .asString()).isEqualTo("earlyReason");
            assertThat(List.of(refused.getStatus() + "", kept + "", accepted.getStatus() + "", audit(
                    "member.force-withdraw", "suspendedDays"), audit("member.force-withdraw", "earlyReason")))
                    .containsExactly("400", "1", "204", days < 0 ? "없음" : days + "", "회원이 탈퇴를 요청함");
        }

        @Test
        @DisplayName("기간이 지났는데 기다리지 않는 사유가 오면 말없이 버리지 않고 400이다")
        void forceWithdraw_unneededEarlyReason_isRejected() {
            // Given
            long id = MemberFixtures.memberId(createMember("unneeded"));
            suspend(superAdmin(), id);
            clock.advance(Duration.ofDays(31));

            // When
            MockHttpServletResponse response = withdraw(superAdmin(), id, ",\"earlyReason\":\"요청\"");

            // Then
            assertThat(List.of((long) response.getStatus(), memberCount(id))).containsExactly(400L, 1L);
        }

        @Test
        @DisplayName("정지를 풀면 정지한 시각이 비고, 다시 정지하면 기간을 새로 센다")
        void resume_thenSuspendAgain_restartsPeriod() {
            // Given
            long id = MemberFixtures.memberId(createMember("again"));
            suspend(superAdmin(), id);
            clock.advance(Duration.ofDays(40));
            AdminBrowser admin = superAdmin();

            // When
            JsonNode resumed = admin.json(admin.postJson(BASE + id + "/resume", "{\"version\":" + detail(admin, id)
                    .get("version")
                    .asLong() + "}"));
            JsonNode again = admin.json(suspend(admin, id));

            // Then
            assertThat(List.of(resumed.get("suspendedAt")
                    .isNull(),
                    resumed.get("termination")
                            .get("suspendedDays")
                            .isNull(),
                    again.get("termination")
                            .get("passed")
                            .asBoolean()))
                    .containsExactly(true, true, false);
            assertThat(again.get("termination")
                    .get("suspendedDays")
                    .asLong()).isZero();
        }
    }
}
