package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.mail.internal.FakeSmtpServer;
import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.mail.internal.SmtpMailSender;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 메일 서버가 거절한 메일의 처리를 실제 SMTP 응답으로 본다: 받는 주소만의 거절은 그 메일에서 끝나고, 서비스의 문제는 발송을 멈추고 메일 장애로 센다.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MailOutboxRejectionTest {

    private static final String REJECTED = "RCPT TO:<gone@example.org>";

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

    private FakeSmtpServer server;

    @BeforeEach
    void setUp() throws IOException {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        server = new FakeSmtpServer();
    }

    @AfterEach
    void closeServer() throws IOException {
        server.close();
    }

    private MailOutbox createOutbox() {
        return new MailOutbox(jdbcClient, transactionManager, new SmtpMailSender(server.createSender(),
                "noreply@example.org"), health, auditLog,
                new KeyedHasher(serverKeys,
                        MailOutbox.RECIPIENT_KEY_PURPOSE),
                clock, false);
    }

    private static MailMessage createMessage(String to) {
        return new MailMessage(to, Locale.KOREAN, "제목", "본문", "<p>본문</p>");
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    /** 발송 대기 행의 상태와 시도 횟수(넣은 순서). */
    private static List<String> describeRows() {
        return db().sql("SELECT status || ' ' || attempts FROM kasl.mail_outbox ORDER BY id")
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static int countFailureAudits() {
        return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'mail.send.failure'")
                .query(Integer.class)
                .single();
    }

    @Nested
    @DisplayName("deliverPending 테스트")
    class DeliverPendingTest {

        @Test
        @DisplayName("없는 주소의 메일이 앞에 여럿 있어도 바로 실패로 끝내고 다음 메일을 보내며, 메일 장애로 세지 않는다")
        void deliverPending_permanentRejectionsFirst_failsThemAndSendsNext() {
            // Given
            server.reply(REJECTED, "550 5.1.1 User unknown");
            MailOutbox outbox = createOutbox();
            for (int count = 0; count < 3; count++) {
                outbox.enqueue("test.notice", createMessage("gone@example.org"));
            }
            outbox.enqueue("test.notice", createMessage("reader@example.org"));

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(describeRows(), server.accepted(), health.status()
                    .consecutiveFailures(), countFailureAudits())).containsExactly(List.of("FAILED 1", "FAILED 1",
                            "FAILED 1", "SENT 1"), List.of("reader@example.org"), 0, 3);
        }

        @Test
        @DisplayName("그레이리스팅된 메일만 다음 시도로 미루고 다음 메일을 보내며, 메일 장애로 세지 않는다")
        void deliverPending_temporaryRejectionFirst_defersItAndSendsNext() {
            // Given
            server.reply(REJECTED, "450 4.2.0 Greylisted");
            MailOutbox outbox = createOutbox();
            outbox.enqueue("test.notice", createMessage("gone@example.org"));
            outbox.enqueue("test.notice", createMessage("reader@example.org"));

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(describeRows(), String.valueOf(health.status()
                    .lastFailureAt()))).containsExactly(List.of("PENDING 1", "SENT 1"), "null");
        }

        @Test
        @DisplayName("미룬 메일은 서버가 받아들이면 다음 시도에 나간다")
        void deliverPending_afterTemporaryRejection_sendsLater() {
            // Given
            server.reply(REJECTED, "450 4.2.0 Greylisted");
            MailOutbox outbox = createOutbox();
            outbox.enqueue("test.notice", createMessage("gone@example.org"));
            outbox.deliverPending();
            server.reply(REJECTED, "250 2.1.5 ok");
            clock.advance(Duration.ofMinutes(1));

            // When
            outbox.deliverPending();

            // Then
            assertThat(describeRows()).containsExactly("SENT 2");
        }

        @Test
        @DisplayName("보내는 주소가 거절되면 그 차례를 멈추고 메일 장애로 세며 메일은 다시 시도하게 남긴다")
        void deliverPending_senderRejected_stopsAndCountsFailure() {
            // Given
            server.reply("MAIL FROM", "550 5.7.1 Sender not allowed");
            MailOutbox outbox = createOutbox();
            outbox.enqueue("test.notice", createMessage("reader@example.org"));
            outbox.enqueue("test.notice", createMessage("reader@example.org"));

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(describeRows(), health.status()
                    .consecutiveFailures())).containsExactly(List.of("PENDING 1", "PENDING 0"), 1);
        }
    }

    @Nested
    @DisplayName("sendLink 테스트")
    class SendLinkTest {

        @Test
        @DisplayName("없는 주소의 링크 메일은 한 번만 보내 보고 실패를 알리며, 메일 장애로 세지 않는다")
        void sendLink_permanentRejection_failsAtOnceWithoutOutage() {
            // Given
            server.reply(REJECTED, "550 5.1.1 User unknown");
            List<Boolean> results = new ArrayList<>();

            // When
            createOutbox().sendLink("test.link", createMessage("gone@example.org"), results::add);

            // Then
            assertThat(List.of(results, describeRows(), server.recipientAttempts(), health.status()
                    .consecutiveFailures())).containsExactly(List.of(false), List.of("FAILED 1"), 1, 0);
        }

        @Test
        @DisplayName("잠시 거절된 링크 메일은 세 번까지 보내 보고 실패를 알리며, 메일 장애로 세지 않는다")
        void sendLink_temporaryRejection_retriesWithoutOutage() {
            // Given
            server.reply(REJECTED, "450 4.2.0 Greylisted");
            List<Boolean> results = new ArrayList<>();

            // When
            createOutbox().sendLink("test.link", createMessage("gone@example.org"), results::add);

            // Then
            assertThat(List.of(results, describeRows(), server.recipientAttempts(), health.status()
                    .consecutiveFailures())).containsExactly(List.of(false), List.of("FAILED 3"), 3, 0);
        }

        @Test
        @DisplayName("로그인이 거절되면 링크 메일 한 통을 메일 장애 한 번으로 센다")
        void sendLink_authenticationFails_countsFailure() {
            // Given
            server.reply("AUTH", "535 5.7.8 Authentication failed");

            // When
            createOutbox().sendLink("test.link", createMessage("reader@example.org"), sent -> {
            });

            // Then
            assertThat(health.status()
                    .consecutiveFailures()).isEqualTo(1);
        }
    }
}
