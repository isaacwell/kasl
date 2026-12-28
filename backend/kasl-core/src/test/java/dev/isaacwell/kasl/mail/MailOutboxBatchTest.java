package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 한 번에 여러 사람에게 보내는 메일(묶음): 한 사람에게 가는 메일을 밀지 않고, 메일 서비스의 한도에 걸려도 받는 사람 탓으로 끝내지 않는다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MailOutboxBatchTest {

    private static final String SINGLE = "single@example.org";

    /** 예약 작업의 간격. */
    private static final Duration RUN_INTERVAL = Duration.ofSeconds(20);

    @Autowired
    private JdbcClient jdbcClient;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private MailHealth health;

    @Autowired
    private AuditLog auditLog;

    @Autowired
    private ServerKeys serverKeys;

    @Autowired
    private MutableClock clock;

    private LimitedSender sender;

    private MailOutbox outbox;

    @BeforeEach
    void setUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        sender = new LimitedSender();
        outbox = new MailOutbox(jdbcClient, transactionManager, sender, health, auditLog, new KeyedHasher(serverKeys,
                MailOutbox.RECIPIENT_KEY_PURPOSE), clock, false);
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static MailMessage createMessage(String to) {
        return new MailMessage(to, Locale.KOREAN, "제목", "본문", "<p>본문</p>");
    }

    /** 묶음 하나를 열고 그 수만큼 넣는다. 한 통만 실제 경로로 넣고 나머지는 그 행을 베낀다(1만 통을 하나씩 넣는 시간을 줄인다). */
    private long createBatch(String name, int count) {
        long batch = outbox.openBatch(count);
        long first = outbox.enqueueInBatch(batch, "test.bulk", createMessage(name + "-1@example.org"));
        db().sql("""
                INSERT INTO kasl.mail_outbox (kind, recipient, recipient_key, locale, subject, body, body_html, status,
                                              attempts, next_attempt_at, created_at, batch_id)
                SELECT kind, :name || '-' || n || '@example.org', md5(:name || n), locale, subject, body, body_html,
                       status, attempts, next_attempt_at, created_at, batch_id
                  FROM kasl.mail_outbox, generate_series(2, :count) n
                 WHERE id = :first
                """)
                .param("name", name)
                .param("count", count)
                .param("first", first)
                .update();
        return batch;
    }

    private static String counts(long batch) {
        return db().sql("SELECT sent || ' ' || failed FROM kasl.mail_batch WHERE id = :id")
                .param("id", batch)
                .query(String.class)
                .single();
    }

    /** 앱이 발송 중에 멈춘 것을 흉내 낸다. 예외 처리가 삼키지 않게 {@link Error}로 둔다. */
    private static final class AppStopped extends Error {

        private static final long serialVersionUID = 1L;
    }

    /** 하루에 받는 수가 정해진 메일 서비스. 거절할 주소와 한 통에 걸리는 시간도 정한다. */
    private final class LimitedSender implements MailSender {

        private final List<String> sent = new ArrayList<>();

        private final List<Instant> sentAt = new ArrayList<>();

        private int perDay = Integer.MAX_VALUE;

        private int attempts;

        private Duration takes = Duration.ZERO;

        private String refusedPrefix = "없음";

        /** 이만큼 보낸 뒤 다음 메일에서 앱이 멈춘다. */
        private int crashAfter = Integer.MAX_VALUE;

        @Override
        public void send(MailMessage message) {
            if (sent.size() >= crashAfter) {
                throw new AppStopped();
            }
            attempts++;
            clock.advance(takes);
            Instant dayAgo = clock.instant()
                    .minus(Duration.ofDays(1));
            long recent = sentAt.stream()
                    .filter(at -> at.isAfter(dayAgo))
                    .count();
            if (recent >= perDay || message.to()
                    .startsWith(refusedPrefix)) {
                throw new MailSendException("454 Throttling failure: Daily message quota exceeded", null);
            }
            sent.add(message.to());
            sentAt.add(clock.instant());
        }
    }

    @Nested
    @DisplayName("deliverPending의 순서 테스트")
    class OrderTest {

        @Test
        @DisplayName("1만 통의 묶음 뒤에 들어온 한 사람의 메일이 다음 차례에 먼저 나간다")
        void deliverPending_singleAfterBulk_goesFirst() {
            // Given
            createBatch("bulk", 10_000);
            outbox.deliverPending();
            clock.advance(RUN_INTERVAL);
            outbox.enqueue("test.notice", createMessage(SINGLE));
            sender.sent.clear();

            // When
            outbox.deliverPending();

            // Then
            assertThat(sender.sent.getFirst()).isEqualTo(SINGLE);
        }

        @Test
        @DisplayName("메일이 하나씩 오래 걸려도 한 차례에 묶음에 쓰는 시간이 짧아, 그사이 들어온 한 사람의 메일이 다음 차례에 나간다")
        void deliverPending_slowService_limitsTimeForBatch() {
            // Given
            createBatch("bulk", 100);
            sender.takes = Duration.ofSeconds(3);
            Instant startedAt = clock.instant();

            // When
            outbox.deliverPending();

            // Then
            assertThat(Duration.between(startedAt, clock.instant())).isLessThan(RUN_INTERVAL);
        }

        @Test
        @DisplayName("한 사람에게 가는 메일이 한 차례의 몫보다 많이 밀려 있어도 묶음이 함께 나간다")
        void deliverPending_manySingles_stillSendsBatch() {
            // Given
            createBatch("bulk", 10);
            for (int count = 0; count < 60; count++) {
                outbox.enqueue("test.notice", createMessage(SINGLE));
            }

            // When
            outbox.deliverPending();

            // Then
            assertThat(sender.sent.stream()
                    .filter(address -> address.startsWith("bulk-"))
                    .count()).isEqualTo(10);
        }

        @Test
        @DisplayName("다시 시도할 때가 된 한 사람의 메일도 묶음보다 먼저 나간다")
        void deliverPending_singleRetry_goesBeforeBatch() {
            // Given
            sender.perDay = 0;
            outbox.enqueue("test.notice", createMessage(SINGLE));
            outbox.deliverPending();
            sender.perDay = Integer.MAX_VALUE;
            createBatch("bulk", 100);
            clock.advance(Duration.ofMinutes(1));

            // When
            outbox.deliverPending();

            // Then
            assertThat(sender.sent.getFirst()).isEqualTo(SINGLE);
        }

        @Test
        @DisplayName("묶음이 여럿이면 번갈아 보내, 먼저 넣은 큰 묶음이 나중에 넣은 묶음을 막지 않는다")
        void deliverPending_twoBatches_sharesRun() {
            // Given
            long first = createBatch("first", 1_000);
            long second = createBatch("second", 1_000);

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(counts(first), counts(second))).containsExactly("25 0", "25 0");
        }
    }

    @Nested
    @DisplayName("deliverPending의 발송 한도 테스트")
    class LimitTest {

        @Test
        @DisplayName("하루 한도가 받는 사람 수보다 작으면 며칠에 나눠 모두 보낸다")
        void deliverPending_dailyLimitBelowTotal_sendsAllOverDays() {
            // Given
            sender.perDay = 300;
            long batch = createBatch("bulk", 1_000);

            // When
            for (int step = 0; step < 4 * 48; step++) {
                while (outbox.deliverPending() > 0) {
                    clock.advance(RUN_INTERVAL);
                }
                clock.advance(Duration.ofMinutes(30));
            }

            // Then
            assertThat(counts(batch)).isEqualTo("1000 0");
        }

        @Test
        @DisplayName("메일 서비스가 받지 않으면 그 묶음을 쉬게 해 계속 두드리지 않고, 메일 장애로도 세지 않는다")
        void deliverPending_batchRefused_pausesWithoutOutage() {
            // Given
            sender.perDay = 0;
            createBatch("bulk", 1_000);

            // When
            for (int run = 0; run < 180; run++) {
                outbox.deliverPending();
                clock.advance(RUN_INTERVAL);
            }

            // Then: 한 시간 동안 0분, 1분, 6분, 21분, 51분
            assertThat(List.of(sender.attempts, health.status()
                    .consecutiveFailures())).containsExactly(5, 0);
        }

        @Test
        @DisplayName("한 묶음을 메일 서비스가 받지 않아도 다른 묶음은 계속 나간다")
        void deliverPending_oneBatchRefused_sendsOther() {
            // Given
            sender.refusedPrefix = "refused-";
            long refused = createBatch("refused", 100);
            long other = createBatch("other", 100);

            // When
            for (int run = 0; run < 6; run++) {
                outbox.deliverPending();
                clock.advance(RUN_INTERVAL);
            }

            // Then
            assertThat(List.of(counts(refused), counts(other))).containsExactly("0 0", "100 0");
        }

        @Test
        @DisplayName("기한 5일이 지나면 묶음의 남은 메일을 한 번에 실패로 끝내 주소와 본문을 지우고, 감사 로그에는 묶음마다 하나 남긴다")
        void deliverPending_afterBatchLimit_failsRemaining() {
            // Given
            sender.perDay = 0;
            long batch = createBatch("bulk", 1_000);
            clock.advance(MailOutbox.BATCH_RETRY_LIMIT.minusSeconds(1));
            outbox.deliverPending();
            String before = counts(batch);
            clock.advance(Duration.ofSeconds(1));

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(before, counts(batch), db().sql("""
                    SELECT (SELECT count(*) FROM kasl.mail_outbox WHERE recipient IS NOT NULL OR body IS NOT NULL)
                           || ' ' || (SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'mail.send.failure')
                    """)
                    .query(String.class)
                    .single())).containsExactly("0 0", "0 1000", "0 1");
        }
    }

    @Nested
    @DisplayName("다시 시작 테스트")
    class RestartTest {

        @Test
        @DisplayName("묶음을 보내다가 앱이 멈춰도 이미 보낸 메일은 다시 보내지 않고 이어서 보낸다")
        void deliverPending_afterCrashInRun_doesNotRepeat() {
            // Given
            createBatch("bulk", 60);
            sender.crashAfter = 20;
            try {
                outbox.deliverPending();
            } catch (AppStopped e) {
                sender.crashAfter = Integer.MAX_VALUE;
            }

            // When
            outbox.deliverPending();

            // Then
            assertThat(sender.sent).hasSize(60)
                    .doesNotHaveDuplicates();
        }
    }

    @Nested
    @DisplayName("batchResult와 deleteBatch 테스트")
    class ResultTest {

        @Test
        @DisplayName("전송 중, 전송됨의 수를 알려 주고, 지운 묶음은 비어 있다")
        void batchResult_partlySent_countsEach() {
            // Given
            long batch = createBatch("bulk", 60);
            outbox.deliverPending();
            Optional<MailBatchResult> partly = outbox.batchResult(batch);

            // When
            outbox.deleteBatch(batch);

            // Then
            assertThat(List.of(partly, outbox.batchResult(batch))).containsExactly(Optional.of(new MailBatchResult(10,
                    50, 0)), Optional.empty());
        }
    }
}
