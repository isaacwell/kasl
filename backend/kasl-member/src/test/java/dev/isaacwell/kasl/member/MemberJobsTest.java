package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberAdminService;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication.NoteHandler;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

/**
 * 회원 모듈의 예약 작업: 기한이 지난 가입 코드 정리, 장기 미이용 안내와 파기, 탈퇴 회원 콘텐츠 정리. 복원 뒤 회원 파기의 다시 적용도 본다. 스케줄러는 꺼져 있고 작업 메소드를 직접 부른다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
class MemberJobsTest {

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
    private NoteHandler noteHandler;

    @Autowired
    private MemberAdminService adminService;

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
        noteHandler.failing(false);
    }

    private static long memberCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member")
                .query(Long.class)
                .single();
    }

    @Nested
    @DisplayName("purgeExpired 테스트")
    class PurgeExpiredTest {

        @Test
        @DisplayName("기한이 지난 가입 코드는 매시 정리 작업이 지운다(계정은 처음부터 없다)")
        void purgeExpired_expiredSignupCode_isDeleted() {
            // Given
            MemberFixtures.requestSignupCode(admins.newBrowser(), mails, MemberFixtures.email("noverify"));
            clock.advance(Duration.ofMinutes(11));

            // When
            jobs.purgeExpired();

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_email_code")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("코드를 맞혀 가입을 마칠 수 있는 30분 동안은 코드의 기한이 지나도 지우지 않는다")
        void purgeExpired_verifiedWithinThirtyMinutes_isKept() {
            // Given
            MemberFixtures.verifyEmail(admins.newBrowser(), mails, MemberFixtures.email("verified-wait"));
            clock.advance(Duration.ofMinutes(20));

            // When
            jobs.purgeExpired();

            // Then
            assertThat(MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_email_code")
                    .query(Long.class)
                    .single()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("processDormant 테스트")
    class ProcessDormantTest {

        @Test
        @DisplayName("파기 30일 전에 메일로 알리고, 그때는 아직 파기하지 않는다")
        void processDormant_thirtyDaysBeforePurge_sendsNoticeOnly() {
            // Given
            String email = MemberFixtures.email("sleepy");
            MemberFixtures.activeMember(admins, mails, email, "오래 안 온 회원");
            mails.clear();
            clock.advance(Duration.ofDays(336));

            // When
            int purged = jobs.processDormant();
            outbox.deliverPending();

            // Then
            assertThat(purged).isZero();
            assertThat(mails.lastTo(email)
                    .subject()).contains("삭제 안내");
        }

        @Test
        @DisplayName("알린 뒤 30일이 지나도록 로그인하지 않으면 파기한다")
        void processDormant_thirtyDaysAfterNotice_destroysMember() {
            // Given
            MemberFixtures.activeMember(admins, mails, MemberFixtures.email("asleep"), "계속 안 온 회원");
            clock.advance(Duration.ofDays(336));
            jobs.processDormant();
            clock.advance(Duration.ofDays(31));

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(purged).isEqualTo(1);
            assertThat(memberCount()).isZero();
        }

        @Test
        @DisplayName("알림을 받은 뒤 로그인하면 파기하지 않는다")
        void processDormant_loginAfterNotice_keepsMember() {
            // Given
            String email = MemberFixtures.email("awake");
            AdminBrowser member = MemberFixtures.activeMember(admins, mails, email, "돌아온 회원");
            clock.advance(Duration.ofDays(336));
            jobs.processDormant();
            clock.advance(Duration.ofDays(10));
            member.postJson("/api/member/auth/login", MemberFixtures.loginBody(email, MemberFixtures.PASSWORD));
            clock.advance(Duration.ofDays(25));

            // When
            int purged = jobs.processDormant();

            // Then
            assertThat(purged).isZero();
            assertThat(memberCount()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("purgeWithdrawnContent 테스트")
    class PurgeWithdrawnContentTest {

        @Test
        @DisplayName("기능의 정리가 실패하면 점검 알림에 뜨고, 다음 실행이 성공하면 사라진다")
        void purgeWithdrawnContent_handlerFails_raisesAlertUntilNextSuccess() {
            // Given
            AdminBrowser admin = admins.loginAsSuperAdmin();
            noteHandler.failing(true);
            jobs.purgeWithdrawnContent();
            List<String> whileFailing = alertKinds(admin);
            noteHandler.failing(false);

            // When
            jobs.purgeWithdrawnContent();

            // Then
            assertThat(List.of(whileFailing.contains("member-content-purge-failed"), alertKinds(admin).contains(
                    "member-content-purge-failed"))).containsExactly(true, false);
        }

        private List<String> alertKinds(AdminBrowser admin) {
            List<String> kinds = new ArrayList<>();
            for (JsonNode alert : admin.json(admin.get("/api/admin/dashboard/review-alerts"))) {
                kinds.add(alert.get("kind")
                        .asString());
            }
            return kinds;
        }
    }

    @Nested
    @DisplayName("다시 적용 테스트")
    class ReplayTest {

        @Test
        @DisplayName("복원한 DB에 회원 파기를 다시 적용하면 그 회원이 지워지고, 한 번 더 해도 결과가 같다")
        void destroyForReplay_calledTwice_isIdempotent() {
            // Given
            String email = MemberFixtures.email("replay");
            MemberFixtures.activeMember(admins, mails, email, "다시 적용");
            long id = MemberFixtures.memberId(email);

            // When
            boolean first = adminService.destroyForReplay(id, MemberContentChoice.KEEP);
            boolean second = adminService.destroyForReplay(id, MemberContentChoice.KEEP);

            // Then
            assertThat(List.of(first, second)).containsExactly(true, false);
        }
    }
}
