package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.replay.ReplayOptions;
import dev.isaacwell.kasl.replay.ReplayRunner;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.MutableClock;
import java.io.IOException;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.FileSystemUtils;

/**
 * 복원하면 백업 뒤의 로그인과 가입 승인이 사라진다. 그래도 백업에 든 옛 예고와 옛 신청 날짜로 회원을 파기하지 않고, 사이트가 다시 열린 뒤부터 기간을 새로 재는지 본다.
 */
@KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.replay.dir=build/tmp/member-replay-deadline/${random.uuid}")
class MemberReplayDeadlineTest {

    private static final AtomicInteger RUN = new AtomicInteger();

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private ReplayRunner replayRunner;

    @Autowired
    private MemberJobs jobs;

    @Autowired
    private MailOutbox outbox;

    @AfterAll
    static void deleteReplayDirs() throws IOException {
        FileSystemUtils.deleteRecursively(Path.of("build/tmp/member-replay-deadline"));
    }

    @BeforeEach
    void resetSharedTestState() {
        MemberFixtures.cleanUp(mails, admins);
        // 기록 폴더를 테스트끼리 함께 쓴다. 앞 테스트의 파기 기록이 다시 적용되지 않게 테스트마다 더 뒤의 시각에서 시작한다
        clock.set(MutableClock.INITIAL.plus(Duration.ofDays(1000L * RUN.incrementAndGet())));
    }

    private void replay() {
        replayRunner.run(new ReplayOptions(clock.instant(), false, Set.of()));
    }

    private static int memberCount() {
        return MemberFixtures.superuser()
                .sql("SELECT count(*) FROM kasl.member")
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("장기 미이용 파기 테스트")
    class DormantTest {

        @Test
        @DisplayName("백업 전에 파기를 예고한 회원은 복원한 뒤 바로 파기하지 않고, 새로 예고한 뒤 예고 기간이 지나야 파기한다")
        void replay_noticedBeforeBackup_isNoticedAgainBeforePurge() {
            // Given: 예고를 받고 로그인했지만 그 로그인이 복원으로 사라진 회원. DB에는 예고만 남아 있다
            String email = MemberFixtures.email("replay-dormant");
            MemberFixtures.activeMember(admins, mails, email, "돌아온회원");
            clock.advance(Duration.ofDays(336));
            jobs.processDormant();
            clock.advance(Duration.ofDays(31));
            outbox.deliverPending();
            mails.clear();

            // When
            replay();
            int afterRestore = jobs.processDormant();
            outbox.deliverPending();
            clock.advance(Duration.ofDays(29));
            int beforeNoticeEnds = jobs.processDormant();

            // Then
            assertThat(List.of(afterRestore, beforeNoticeEnds, memberCount())).containsExactly(0, 0, 1);
            assertThat(mails.to(email)).hasSize(1);
            assertThat(mails.lastTo(email)
                    .text()).contains("최근에 로그인했는데도");

            clock.advance(Duration.ofDays(2));
            assertThat(jobs.processDormant()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("처리하지 않은 가입 신청의 파기 테스트")
    class ApprovalTest {

        @Test
        @DisplayName("백업 뒤에 승인한 회원은 복원으로 승인 대기가 되어도 옛 신청 날짜로 파기하지 않고, 보관 기간을 새로 잰다")
        void replay_approvedAfterBackup_isNotPurgedByOldDate() {
            // Given: 백업에는 승인을 기다리는 상태로 들어 있다
            String email = MemberFixtures.email("replay-approval");
            MemberFixtures.activeMember(admins, mails, email, "승인했던회원");
            MemberFixtures.superuser()
                    .sql("UPDATE kasl.member SET status = 'APPROVAL_PENDING', status_changed_at = :at WHERE id = :id")
                    .param("at", Timestamp.from(clock.instant()))
                    .param("id", MemberFixtures.memberId(email))
                    .update();
            clock.advance(Duration.ofDays(31));

            // When
            replay();
            int afterRestore = jobs.purgeUnprocessedApprovals();
            clock.advance(Duration.ofDays(29));
            int beforeEnd = jobs.purgeUnprocessedApprovals();

            // Then
            assertThat(List.of(afterRestore, beforeEnd, memberCount())).containsExactly(0, 0, 1);

            clock.advance(Duration.ofDays(2));
            assertThat(jobs.purgeUnprocessedApprovals()).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("오래된 로그인 IP 기록의 정리 테스트")
    class LoginIpTest {

        private static int loginIps() {
            return MemberFixtures.superuser()
                    .sql("SELECT count(*) FROM kasl.member_login_ip")
                    .query(Integer.class)
                    .single();
        }

        @Test
        @DisplayName("복원한 뒤 사흘 동안은 법적 보류가 사라졌을 수 있으므로 회원의 오래된 로그인 IP 기록을 지우지 않는다")
        void replay_oldLoginIp_waitsThreeDays() {
            // Given
            String email = MemberFixtures.email("replay-login-ip");
            MemberFixtures.activeMember(admins, mails, email, "보류했던회원");
            MemberFixtures.superuser()
                    .sql("DELETE FROM kasl.member_login_ip")
                    .update();
            MemberFixtures.superuser()
                    .sql("INSERT INTO kasl.member_login_ip (member_id, ip_hash, first_seen_at, last_seen_at) "
                            + "VALUES (:id, 'test-hash', :at, :at)")
                    .param("id", MemberFixtures.memberId(email))
                    .param("at", Timestamp.from(clock.instant()))
                    .update();
            clock.advance(Duration.ofDays(800));

            // When
            replay();
            jobs.purgeExpired();
            int reopened = loginIps();
            clock.advance(Duration.ofDays(4));
            jobs.purgeExpired();

            // Then
            assertThat(List.of(reopened, loginIps())).containsExactly(1, 0);
        }
    }
}
