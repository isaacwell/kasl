package dev.isaacwell.kasl.moderation;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.moderation.ModerationGuestReportTest.GuestPosts;
import dev.isaacwell.kasl.moderation.testapp.ModerationTestApplication;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 같은 글을 막는 일과 푸는 일이 겹칠 때: 두 트랜잭션이 글마다 하나인 잠금으로 줄을 선다. 앞의 트랜잭션을 글을 막거나 푼 직후에 멈춰 두고, 뒤의 요청이 잠금을 기다리는 것을
 * {@code pg_blocking_pids}로 확인한 뒤(잠금이 없으면 뒤의 요청이 먼저 끝난다) 이어 간다. 기다린 시간에 결과가 달라지지 않는다.
 */
@KaslIntegrationTest(classes = {ModerationTestApplication.class, ModerationGuestReportTest.Targets.class})
class ModerationTargetLockTest {

    private static final String REPORT = ReportLookup.PUBLIC_PATH;

    private static final String ADMIN = "/api/admin/reports";

    private static final String LEGAL = "/api/admin/legal-requests";

    @Autowired
    private AdminTestClient admins;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @Autowired
    private GuestPosts posts;

    private ExecutorService pool;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        mails.clear();
        posts.reset();
        clock.reset();
        pool = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void stopPool() {
        pool.shutdownNow();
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

    private static String reportsInOrder() {
        return superuser().sql("""
                SELECT string_agg(status || '/' || coalesce(auto_block_skipped, '-'), ' ' ORDER BY id) FROM kasl.report
                """)
                .query(String.class)
                .single();
    }

    private AdminBrowser reportAdmin() {
        return admins.loginWith("reports:VIEW", "reports:UPDATE");
    }

    private int reportIllegal(long id, String ip) {
        return admins.newBrowser()
                .remoteAddress(ip)
                .postJson(REPORT, "{\"targetType\":\"" + GuestPosts.TYPE + "\",\"targetId\":" + id
                        + ",\"reason\":\"ILLEGAL_FILMING\",\"illegalKinds\":[\"NONCONSENSUAL_FILMING\"]}")
                .getStatus();
    }

    private static int restore(AdminBrowser admin, long reportId) {
        return admin.postJson(ADMIN + "/" + reportId + "/handle",
                "{\"action\":\"RESTORE\",\"note\":\"시험 처리\",\"confirmedNotIllegal\":true,\"version\":0}")
                .getStatus();
    }

    /** 뒤의 요청이 앞의 트랜잭션을 기다리거나 끝날 때까지 기다린다. */
    private static void awaitWaitingOrDone(Future<Integer> request) throws InterruptedException {
        for (int count = 0; count < 3000 && !request.isDone(); count++) {
            Integer waiting = superuser().sql("""
                    SELECT count(*) FROM pg_stat_activity
                     WHERE datname = current_database() AND cardinality(pg_blocking_pids(pid)) > 0
                    """)
                    .query(Integer.class)
                    .single();
            if (waiting > 0) {
                return;
            }
            Thread.sleep(10);
        }
        assertThat(request.isDone()).as("뒤의 요청이 앞의 트랜잭션을 기다리거나 끝났습니다")
                .isTrue();
    }

    /** 처음 불릴 때만 멈추는 지점: 멈춘 것을 알리고, 이어 가라고 할 때까지 기다린다. */
    private static final class Pause implements Runnable {

        private final CountDownLatch reached = new CountDownLatch(1);

        private final CountDownLatch resume = new CountDownLatch(1);

        private final AtomicBoolean used = new AtomicBoolean();

        @Override
        public void run() {
            if (!used.compareAndSet(false, true)) {
                return;
            }
            reached.countDown();
            try {
                if (!resume.await(60, TimeUnit.SECONDS)) {
                    throw new IllegalStateException("이어 가라는 신호가 오지 않았습니다");
                }
            } catch (InterruptedException e) {
                Thread.currentThread()
                        .interrupt();
                throw new IllegalStateException(e);
            }
        }

        void awaitReached() throws InterruptedException {
            assertThat(reached.await(60, TimeUnit.SECONDS)).as("앞의 트랜잭션이 멈출 곳에 왔습니다")
                    .isTrue();
        }
    }

    @Nested
    @DisplayName("handle 테스트(접수와 겹침)")
    class HandleTest {

        @Test
        @DisplayName("새 불법촬영물 신고가 글을 막는 중에 앞 신고의 차단을 풀면, 새 신고를 보고 글을 막힌 채 둔다")
        void handle_restoreWhileNewReportBlocks_keepsBlocked() throws Exception {
            // Given
            long post = posts.create();
            reportIllegal(post, "203.0.113.81");
            long first = lastReportId();
            AdminBrowser admin = reportAdmin();
            Pause pause = new Pause();
            posts.afterBlock(pause);
            Future<Integer> report = pool.submit(() -> reportIllegal(post, "203.0.113.82"));
            pause.awaitReached();

            // When
            Future<Integer> restore = pool.submit(() -> restore(admin, first));
            awaitWaitingOrDone(restore);
            pause.resume.countDown();

            // Then
            assertThat(report.get(60, TimeUnit.SECONDS) + " " + restore.get(60, TimeUnit.SECONDS) + " "
                    + reportsInOrder() + " " + posts.blocked(post)).isEqualTo("201 200 RESTORED/- BLOCKED/- true");
        }

        @Test
        @DisplayName("관리자가 차단을 푸는 중에 들어온 새 불법촬영물 신고는 방금 판단한 글을 다시 막지 않는다")
        void report_whileRestoring_doesNotBlockAgain() throws Exception {
            // Given
            long post = posts.create();
            reportIllegal(post, "203.0.113.83");
            long first = lastReportId();
            AdminBrowser admin = reportAdmin();
            Pause pause = new Pause();
            posts.afterUnblock(pause);
            Future<Integer> restore = pool.submit(() -> restore(admin, first));
            pause.awaitReached();

            // When
            Future<Integer> report = pool.submit(() -> reportIllegal(post, "203.0.113.84"));
            awaitWaitingOrDone(report);
            pause.resume.countDown();

            // Then
            assertThat(restore.get(60, TimeUnit.SECONDS) + " " + report.get(60, TimeUnit.SECONDS) + " "
                    + reportsInOrder() + " " + posts.blocked(post)).isEqualTo(
                            "200 201 RESTORED/- OPEN/reviewed-before false");
        }

        @Test
        @DisplayName("관리자가 처리하는 중에 같은 사람이 같은 글을 다시 신고해도 서로 기다리다 멈추지 않는다")
        void report_sameReporterWhileRestoring_doesNotDeadlock() throws Exception {
            // Given
            long post = posts.create();
            reportIllegal(post, "203.0.113.85");
            long first = lastReportId();
            AdminBrowser admin = reportAdmin();
            Pause pause = new Pause();
            posts.afterUnblock(pause);
            Future<Integer> restore = pool.submit(() -> restore(admin, first));
            pause.awaitReached();

            // When
            Future<Integer> report = pool.submit(() -> reportIllegal(post, "203.0.113.85"));
            awaitWaitingOrDone(report);
            pause.resume.countDown();

            // Then
            assertThat(restore.get(60, TimeUnit.SECONDS) + " " + report.get(60, TimeUnit.SECONDS) + " "
                    + reportsInOrder() + " " + posts.blocked(post)).isEqualTo(
                            "200 201 RESTORED/- OPEN/reviewed-before false");
        }
    }

    @Nested
    @DisplayName("create 테스트(기관 등의 요청)")
    class LegalRequestTest {

        private int create(AdminBrowser admin, long... ids) {
            StringBuilder targets = new StringBuilder();
            for (long id : ids) {
                targets.append(targets.isEmpty() ? "" : ",")
                        .append("{\"targetType\":\"")
                        .append(GuestPosts.TYPE)
                        .append("\",\"targetId\":")
                        .append(id)
                        .append("}");
            }
            return admin.postJson(LEGAL, "{\"basis\":\"KCSC_CORRECTION\",\"measure\":\"DELETE_OR_BLOCK\","
                    + "\"requester\":\"시험심의위원회\",\"opinion\":\"GIVEN\",\"notifyAuthor\":false,"
                    + "\"notifyReason\":\"시험\",\"receivedOn\":\"" + clock.instant()
                            .toString()
                            .substring(0, 10)
                    + "\",\"targets\":[" + targets + "]}")
                    .getStatus();
        }

        @Test
        @DisplayName("같은 글들을 서로 다른 순서로 적은 두 요청을 함께 등록해도 서로 기다리다 멈추지 않는다")
        void create_sameTargetsInOtherOrder_doesNotDeadlock() throws Exception {
            // Given
            long one = posts.create();
            long two = posts.create();
            AdminBrowser admin = reportAdmin();
            AdminBrowser other = reportAdmin();
            Pause pause = new Pause();
            posts.afterBlock(pause);
            Future<Integer> first = pool.submit(() -> create(admin, one, two));
            pause.awaitReached();

            // When
            Future<Integer> second = pool.submit(() -> create(other, two, one));
            awaitWaitingOrDone(second);
            pause.resume.countDown();

            // Then
            assertThat(first.get(60, TimeUnit.SECONDS) + " " + second.get(60, TimeUnit.SECONDS) + " "
                    + reportsInOrder()).isEqualTo("201 201 BLOCKED/- BLOCKED/- BLOCKED/- BLOCKED/-");
        }

        @Test
        @DisplayName("새 불법촬영물 신고가 글을 막는 중에 기관 요청이 철회되면, 새 신고를 보고 글을 막힌 채 둔다")
        void act_withdrawnWhileNewReportBlocks_keepsBlocked() throws Exception {
            // Given
            long post = posts.create();
            AdminBrowser admin = reportAdmin();
            assertThat(create(admin, post)).isEqualTo(201);
            long request = superuser().sql("SELECT max(id) FROM kasl.legal_request")
                    .query(Long.class)
                    .single();
            long version = admin.json(admin.get(LEGAL + "/" + request))
                    .get("version")
                    .asLong();
            Pause pause = new Pause();
            posts.afterBlock(pause);
            Future<Integer> report = pool.submit(() -> reportIllegal(post, "203.0.113.86"));
            pause.awaitReached();

            // When
            Future<Integer> withdraw = pool.submit(() -> admin.postJson(LEGAL + "/" + request + "/actions",
                    "{\"action\":\"WITHDRAWN\",\"version\":" + version + "}")
                    .getStatus());
            awaitWaitingOrDone(withdraw);
            pause.resume.countDown();

            // Then
            assertThat(report.get(60, TimeUnit.SECONDS) + " " + withdraw.get(60, TimeUnit.SECONDS) + " "
                    + reportsInOrder() + " " + posts.blocked(post)).isEqualTo("201 200 RESTORED/- BLOCKED/- true");
        }
    }
}
