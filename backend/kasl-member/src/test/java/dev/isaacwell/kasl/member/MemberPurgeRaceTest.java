package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.test.RowLockRace;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * 자동 파기의 경합: 예약 작업이 대상의 목록을 읽은 <b>뒤에</b> 상태가 바뀐 회원은 지우지 않는다.
 *
 * <p>
 * 순서는 {@link RowLockRace}가 정한다: 다른 요청의 변경(로그인, 관리자 승인)을 커밋하지 않은 채 두고 작업을 시작해, 작업이 바뀌기 전의 값으로 대상을 고르고 그 행에서 기다리게 한 뒤 변경을
 * 커밋한다. 조건을 다시 보지 않고 지우는 작업은 이 순서에서 그 회원을 지운다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class)
@Timeout(value = 120, unit = TimeUnit.SECONDS)
class MemberPurgeRaceTest {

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

    @BeforeEach
    void resetSharedTestState() {
        clock.reset();
        MemberFixtures.cleanUp(mails, admins);
    }

    private static boolean exists(long id) {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member WHERE id = :id")
                .param("id", id)
                .query(Long.class)
                .single() == 1;
    }

    private static void update(String sql) {
        assertThat(MemberFixtures.superuser()
                .sql(sql)
                .update()).as("준비한 변경이 바꾼 행 수")
                .isEqualTo(1);
    }

    private static String literal(Instant instant) {
        return "TIMESTAMPTZ '" + instant + "'";
    }

    private static int race(String changeSql, Callable<Integer> job) {
        return RowLockRace.commitWhileBlocked(KaslPostgres.shared()
                .database()
                .superuserDataSource(), changeSql, job);
    }

    @Nested
    @DisplayName("processDormant 테스트")
    class ProcessDormantTest {

        @Test
        @DisplayName("파기 대상의 목록을 읽은 뒤에 로그인한 회원은 지우지 않는다")
        void processDormant_loginAfterListRead_keepsMember() {
            // Given
            String email = MemberFixtures.email("race-dormant");
            MemberFixtures.activeMember(admins, mails, email, "돌아온 회원");
            long id = MemberFixtures.memberId(email);
            Instant now = clock.instant();
            update("UPDATE kasl.member SET dormant_notice_at = " + literal(now.minus(Duration.ofDays(31)))
                    + ", last_login_at = " + literal(now.minus(Duration.ofDays(400))) + " WHERE id = " + id);
            // 로그인은 마지막 로그인 시각을 적고 안내 시각을 비운다.
            String login = "UPDATE kasl.member SET dormant_notice_at = NULL, last_login_at = " + literal(now)
                    + " WHERE id = " + id;

            // When
            race(login, jobs::processDormant);

            // Then
            assertThat(exists(id)).isTrue();
        }

        @Test
        @DisplayName("안내 대상의 목록을 읽은 뒤에 로그인한 회원에게는 파기 안내를 남기지 않는다")
        void processDormant_loginAfterCandidateListRead_doesNotMarkNotice() {
            // Given
            String email = MemberFixtures.email("race-notice");
            MemberFixtures.activeMember(admins, mails, email, "방금 온 회원");
            long id = MemberFixtures.memberId(email);
            Instant now = clock.instant();
            update("UPDATE kasl.member SET last_login_at = " + literal(now.minus(Duration.ofDays(400)))
                    + " WHERE id = " + id);
            mails.clear();
            String login = "UPDATE kasl.member SET last_login_at = " + literal(now) + " WHERE id = " + id;

            // When
            race(login, jobs::processDormant);
            outbox.deliverPending();

            // Then
            assertThat(mails.to(email)).isEmpty();
        }
    }

    @Nested
    @DisplayName("purgeUnprocessedApprovals 테스트")
    class PurgeUnprocessedApprovalsTest {

        private long createExpiredApproval(String email) {
            MemberFixtures.signUpAndVerify(admins.newBrowser(), mails, email, "막 승인된 회원");
            long id = MemberFixtures.memberId(email);
            update("UPDATE kasl.member SET status = 'APPROVAL_PENDING', status_changed_at = " + literal(clock.instant()
                    .minus(Duration.ofDays(31))) + " WHERE id = " + id);
            mails.clear();
            return id;
        }

        private String approveSql(long id) {
            return "UPDATE kasl.member SET status = 'ACTIVE', status_changed_at = " + literal(clock.instant())
                    + " WHERE id = " + id;
        }

        @Test
        @DisplayName("파기 대상의 목록을 읽은 뒤에 관리자가 승인한 신청은 지우지 않는다")
        void purgeUnprocessedApprovals_approvedAfterListRead_keepsMember() {
            // Given
            long id = createExpiredApproval(MemberFixtures.email("race-approve"));

            // When
            race(approveSql(id), jobs::purgeUnprocessedApprovals);

            // Then
            assertThat(exists(id)).isTrue();
        }

        @Test
        @DisplayName("파기 대상의 목록을 읽은 뒤에 관리자가 승인한 신청자에게는 만료 메일을 보내지 않는다")
        void purgeUnprocessedApprovals_approvedAfterListRead_sendsNoExpiryMail() {
            // Given
            String email = MemberFixtures.email("race-approve-mail");
            long id = createExpiredApproval(email);

            // When
            race(approveSql(id), jobs::purgeUnprocessedApprovals);
            outbox.deliverPending();

            // Then
            assertThat(mails.to(email)).isEmpty();
        }
    }
}
