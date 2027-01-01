package dev.isaacwell.kasl.mail;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.mail.internal.MailHealth;
import dev.isaacwell.kasl.test.CapturedMails;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.MutableClock;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 발송 대기와 메일 장애 상태: 알림 메일의 재시도와 본문 삭제, 링크 메일의 비저장.
 */
@KaslIntegrationTest(classes = TestApplication.class)
class MailOutboxTest {

    private static final String BODY_MARKER = "본문-표식-7f3k2q";

    @Autowired
    private MailOutbox outbox;

    @Autowired
    private MailHealth health;

    @Autowired
    private CapturedMails mails;

    @Autowired
    private MutableClock clock;

    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
        clock.reset();
        mails.clear();
    }

    private static JdbcClient db() {
        return JdbcClient.create(KaslPostgres.shared()
                .database()
                .superuserDataSource());
    }

    private static MailMessage createMessage() {
        return new MailMessage("reader@example.org", Locale.KOREAN, "알림", BODY_MARKER, "<p>" + BODY_MARKER + "</p>");
    }

    /** 발송 대기 행 하나의 상태, 시도 횟수, 본문이 남았는지. */
    private static String describeRow(long id) {
        return db().sql("""
                SELECT status || ' ' || attempts || ' ' || (body IS NOT NULL OR body_html IS NOT NULL)
                  FROM kasl.mail_outbox WHERE id = :id
                """)
                .param("id", id)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    /** 발송 대기 행 하나의 받는 사람(없으면 {@code -})과 받는 사람 키가 16진수 64자인지. */
    private static String describeRecipient(long id) {
        return db().sql("""
                SELECT coalesce(recipient, '-') || ' ' || (recipient_key ~ '^[0-9a-f]{64}$')
                  FROM kasl.mail_outbox WHERE id = :id
                """)
                .param("id", id)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .single();
    }

    @Nested
    @DisplayName("enqueue 테스트")
    class EnqueueTest {

        @Test
        @DisplayName("넣기만 해서는 메일이 나가지 않고 발송 대기에 남는다")
        void enqueue_message_staysPendingUntilDelivered() {
            // Given
            MailMessage message = createMessage();

            // When
            long id = outbox.enqueue("test.notice", message);

            // Then
            assertThat(List.of(describeRow(id), String.valueOf(mails.all()
                    .size()))).containsExactly("PENDING 0 true", "0");
        }
    }

    @Nested
    @DisplayName("delivery 테스트")
    class DeliveryTest {

        @Test
        @DisplayName("번호로 읽은 결과가 대기에서 보냄으로 변경되고 메일 서버가 받은 때를 알려 준다")
        void delivery_sentMail_reportsSentTime() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            Optional<MailDelivery> before = outbox.delivery(id);

            // When
            outbox.deliverPending();

            // Then
            assertThat(before).contains(new MailDelivery(MailDelivery.Status.PENDING, null));
            assertThat(outbox.delivery(id)).contains(new MailDelivery(MailDelivery.Status.SENT, clock.instant()));
        }

        @Test
        @DisplayName("끝내 보내지 못한 메일은 실패이고, 보관 기간이 지나 지운 메일은 비어 있다")
        void delivery_failedThenPurged_reportsFailureThenEmpty() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);
            for (int hour = 0; hour <= 25; hour++) {
                outbox.deliverPending();
                clock.advance(Duration.ofHours(1));
            }
            Optional<MailDelivery> failed = outbox.delivery(id);

            // When
            clock.advance(MailOutbox.RETENTION);
            outbox.purgeOld();

            // Then
            assertThat(failed).contains(new MailDelivery(MailDelivery.Status.FAILED, null));
            assertThat(outbox.delivery(id)).isEmpty();
        }
    }

    @Nested
    @DisplayName("deliverPending 테스트")
    class DeliverPendingTest {

        @Test
        @DisplayName("발송 대기의 메일을 보낸다")
        void deliverPending_pendingMail_sendsIt() {
            // Given
            outbox.enqueue("test.notice", createMessage());

            // When
            int sent = outbox.deliverPending();

            // Then
            assertThat(List.of(String.valueOf(sent), mails.lastTo("reader@example.org")
                    .text())).containsExactly("1", BODY_MARKER);
        }

        @Test
        @DisplayName("보낸 알림 메일의 본문은 지운다")
        void deliverPending_sentMail_deletesBody() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());

            // When
            outbox.deliverPending();

            // Then
            assertThat(describeRow(id)).isEqualTo("SENT 1 false");
        }

        @Test
        @DisplayName("보낸 알림 메일의 받는 사람 주소는 지우고 키 있는 해시만 남긴다")
        void deliverPending_sentMail_clearsRecipientAndKeepsKey() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());

            // When
            outbox.deliverPending();

            // Then
            assertThat(describeRecipient(id)).isEqualTo("- true");
        }

        @Test
        @DisplayName("다시 시도할 메일은 받는 사람 주소를 그대로 두어 다음 시도에 쓴다")
        void deliverPending_sendFails_keepsRecipientForRetry() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);

            // When
            outbox.deliverPending();

            // Then
            assertThat(describeRecipient(id)).isEqualTo("reader@example.org true");
        }

        @Test
        @DisplayName("24시간 동안 보내지 못해 실패로 끝낸 메일도 받는 사람 주소를 지운다")
        void deliverPending_finalFailure_clearsRecipient() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);

            // When
            for (int hour = 0; hour <= 25; hour++) {
                outbox.deliverPending();
                clock.advance(Duration.ofHours(1));
            }

            // Then
            assertThat(describeRecipient(id)).isEqualTo("- true");
        }

        @Test
        @DisplayName("보내지 못한 메일은 발송 대기에 남기고 다음 시도를 뒤로 미룬다")
        void deliverPending_sendFails_keepsPendingWithLaterAttempt() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);
            outbox.deliverPending();

            // When
            int sentRightAway = outbox.deliverPending();

            // Then
            assertThat(List.of(describeRow(id), String.valueOf(sentRightAway))).containsExactly("PENDING 1 true", "0");
        }

        @Test
        @DisplayName("미룬 시각이 지나고 메일 서비스가 돌아오면 다시 보내 성공한다")
        void deliverPending_afterBackoffAndRecovery_sends() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);
            outbox.deliverPending();
            mails.failing(false);
            clock.advance(Duration.ofMinutes(1));

            // When
            outbox.deliverPending();

            // Then
            assertThat(describeRow(id)).isEqualTo("SENT 2 false");
        }

        @Test
        @DisplayName("24시간 동안 다시 시도해도 못 보낸 메일은 실패로 끝내고 본문을 지운다")
        void deliverPending_failingForTwentyFourHours_marksFailedAndDeletesBody() {
            // Given
            long id = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);

            // When
            for (int hour = 0; hour <= 24; hour++) {
                outbox.deliverPending();
                clock.advance(Duration.ofHours(1));
            }
            outbox.deliverPending();

            // Then
            assertThat(describeRow(id)).startsWith("FAILED")
                    .endsWith("false");
        }

        @Test
        @DisplayName("끝내 보내지 못한 메일은 본문 없이 감사 로그에 남는다")
        void deliverPending_finalFailure_recordsAuditWithoutBody() {
            // Given
            outbox.enqueue("test.notice", createMessage());
            mails.failing(true);
            for (int hour = 0; hour <= 25; hour++) {
                outbox.deliverPending();
                clock.advance(Duration.ofHours(1));
            }

            // When
            List<String> details = new ArrayList<>(db()
                    .sql("SELECT detail::text FROM kasl_audit.audit_log WHERE action = 'mail.send.failure'")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list());

            // Then
            assertThat(details).singleElement()
                    .asString()
                    .contains("test.notice")
                    .doesNotContain(BODY_MARKER, "reader@example.org");
        }
    }

    @Nested
    @DisplayName("deliverPending의 보낼 수 없는 메일 테스트")
    class DeliverPendingUndeliverableTest {

        @ParameterizedTest(name = "{0} 없음")
        @ValueSource(strings = {"body", "recipient"})
        @DisplayName("본문이나 받는 사람이 없는 메일은 바로 실패로 끝내고 다음 메일을 보내며, 메일 장애로 세지 않는다")
        void deliverPending_missingContentFirst_failsItAndSendsNext(String column) {
            // Given
            long broken = outbox.enqueue("test.notice", createMessage());
            db().sql("UPDATE kasl.mail_outbox SET " + column + " = NULL WHERE id = :id")
                    .param("id", broken)
                    .update();
            long next = outbox.enqueue("test.notice", createMessage());

            // When
            int sent = outbox.deliverPending();

            // Then
            assertThat(List.of(String.valueOf(sent), describeRow(broken), describeRow(next), String.valueOf(health
                    .status()
                    .lastFailureAt()), String.valueOf(countFailureAudits()))).containsExactly("1", "FAILED 1 false",
                            "SENT 1 false", "null", "1");
        }

        @Test
        @DisplayName("메일 서비스가 받지 않으면 그 차례를 멈추고 메일 장애로 센다")
        void deliverPending_serviceFails_stopsAndCountsFailure() {
            // Given
            outbox.enqueue("test.notice", createMessage());
            long next = outbox.enqueue("test.notice", createMessage());
            mails.failing(true);

            // When
            outbox.deliverPending();

            // Then
            assertThat(List.of(describeRow(next), String.valueOf(health.status()
                    .consecutiveFailures()))).containsExactly("PENDING 0 true", "1");
        }

        private static int countFailureAudits() {
            return db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'mail.send.failure'")
                    .query(Integer.class)
                    .single();
        }
    }

    @Nested
    @DisplayName("sendLink 테스트")
    class SendLinkTest {

        @Test
        @DisplayName("링크가 든 메일은 바로 보내고 발송 대기에는 본문 없이 결과만 남긴다")
        void sendLink_success_storesResultWithoutBody() {
            // Given
            MailMessage message = createMessage();

            // When
            outbox.sendLink("test.link", message, sent -> {
            });

            // Then
            assertThat(List.of(String.valueOf(mails.all()
                    .size()),
                    db().sql(
                            """
                                    SELECT kind || ' ' || status || ' ' || (body IS NULL AND body_html IS NULL)
                                      FROM kasl.mail_outbox
                                    """)
                            .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                            .single()))
                    .containsExactly("1", "test.link SENT true");
        }

        @Test
        @DisplayName("링크 메일의 결과 행에는 받는 사람 주소 없이 알림 메일과 같은 받는 사람 키만 남는다")
        void sendLink_result_storesOnlyRecipientKey() {
            // Given
            long notice = outbox.enqueue("test.notice", createMessage());

            // When
            outbox.sendLink("test.link", createMessage(), sent -> {
            });

            // Then
            assertThat(db().sql("""
                    SELECT coalesce(l.recipient, '-') || ' ' || (l.recipient_key = n.recipient_key)
                      FROM kasl.mail_outbox l, kasl.mail_outbox n
                     WHERE l.kind = 'test.link' AND n.id = :notice
                    """)
                    .param("notice", notice)
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .single()).isEqualTo("- true");
        }

        @Test
        @DisplayName("다시 시도하고도 보내지 못하면 부른 쪽에 실패를 알린다(토큰을 버리게)")
        void sendLink_failure_reportsFailureToCaller() {
            // Given
            mails.failing(true);
            List<Boolean> results = new ArrayList<>();

            // When
            outbox.sendLink("test.link", createMessage(), results::add);

            // Then
            assertThat(results).containsExactly(false);
        }

        @Test
        @DisplayName("보내지 못한 링크 메일도 본문 없이 실패 결과만 남긴다")
        void sendLink_failure_storesFailedRowWithoutBody() {
            // Given
            mails.failing(true);

            // When
            outbox.sendLink("test.link", createMessage(), sent -> {
            });

            // Then
            assertThat(db().sql("""
                    SELECT status || ' ' || attempts || ' ' || (body IS NULL AND body_html IS NULL)
                      FROM kasl.mail_outbox
                    """)
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .single()).isEqualTo("FAILED 3 true");
        }
    }

    @Nested
    @DisplayName("purgeOld 테스트")
    class PurgeOldTest {

        @Test
        @DisplayName("30일이 지난 발송 대기 행을 지운다")
        void purgeOld_rowsOlderThanThirtyDays_areDeleted() {
            // Given
            outbox.enqueue("test.notice", createMessage());
            clock.advance(Duration.ofDays(30)
                    .plusSeconds(1));
            outbox.enqueue("test.notice", createMessage());

            // When
            int purged = outbox.purgeOld();

            // Then
            assertThat(purged).isEqualTo(1);
        }
    }

    @Nested
    @DisplayName("MailHealth isAvailable 테스트")
    class IsAvailableTest {

        @Test
        @DisplayName("연속으로 세 번 실패하면 메일 장애 상태가 된다")
        void isAvailable_afterThreeConsecutiveFailures_isFalse() {
            // Given
            mails.failing(true);

            // When
            for (int count = 0; count < 3; count++) {
                outbox.sendLink("test.link", createMessage(), sent -> {
                });
            }

            // Then
            assertThat(health.isAvailable()).isFalse();
        }

        @Test
        @DisplayName("두 번 실패한 것으로는 장애 상태가 아니다")
        void isAvailable_afterTwoFailures_isTrue() {
            // Given
            health.recordFailure();

            // When
            health.recordFailure();

            // Then
            assertThat(health.isAvailable()).isTrue();
        }

        @Test
        @DisplayName("한 번 성공하면 장애 상태가 풀린다")
        void isAvailable_afterSuccess_isTrue() {
            // Given
            for (int count = 0; count < 3; count++) {
                health.recordFailure();
            }

            // When
            outbox.sendLink("test.link", createMessage(), sent -> {
            });

            // Then
            assertThat(health.isAvailable()).isTrue();
        }

        @Test
        @DisplayName("장애 상태에서 마지막 실패 뒤 10분이 지나면 다시 보내 보게 허용한다")
        void isAvailable_afterProbeInterval_isTrue() {
            // Given
            for (int count = 0; count < 3; count++) {
                health.recordFailure();
            }

            // When
            clock.advance(Duration.ofMinutes(10));

            // Then
            assertThat(health.isAvailable()).isTrue();
        }

        @Test
        @DisplayName("장애 상태가 된 순간을 감사 로그에 한 번 남긴다")
        void recordFailure_reachingThreshold_recordsOutageOnce() {
            // Given
            for (int count = 0; count < 3; count++) {
                health.recordFailure();
            }

            // When
            health.recordFailure();

            // Then
            assertThat(db().sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'mail.outage'")
                    .query(Integer.class)
                    .single()).isEqualTo(1);
        }
    }
}
