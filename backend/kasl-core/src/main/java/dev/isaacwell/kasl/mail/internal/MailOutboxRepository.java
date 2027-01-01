package dev.isaacwell.kasl.mail.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.mail.MailBatchResult;
import dev.isaacwell.kasl.mail.MailDelivery;
import dev.isaacwell.kasl.mail.MailMessage;
import java.sql.Array;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 발송 대기 저장소 ({@code kasl.mail_outbox}). 보내기, 다시 시도 간격, 트랜잭션은 {@code MailOutbox}가 한다.
 */
public class MailOutboxRepository {

    /**
     * 보낼 때가 된 알림 메일 한 행.
     *
     * @param id
     *            행 id
     * @param kind
     *            메일 종류
     * @param recipient
     *            받는 사람 주소. 지웠으면 {@code null}
     * @param locale
     *            언어 태그
     * @param subject
     *            제목. 지웠으면 {@code null}
     * @param body
     *            본문(글). 지웠으면 {@code null}
     * @param bodyHtml
     *            본문(HTML). 지웠으면 {@code null}
     * @param attempts
     *            지금까지 시도한 수
     * @param createdAt
     *            넣은 때
     * @param attachmentVaultIds
     *            붙일 파일의 암호화 보관 번호
     */
    public record Pending(long id, String kind, @Nullable String recipient, String locale, @Nullable String subject,
            @Nullable String body, @Nullable String bodyHtml, int attempts, Instant createdAt,
            List<Long> attachmentVaultIds) {

        /** 목록을 바뀌지 않게 복사한다. */
        public Pending {
            attachmentVaultIds = List.copyOf(attachmentVaultIds);
        }
    }

    /**
     * 보낼 메일이 있고 쉬는 중이 아닌 묶음.
     *
     * @param id
     *            묶음의 id
     * @param openedAt
     *            묶음을 연 때. 다시 시도하는 기한을 여기서 잰다
     * @param serviceFailures
     *            메일 서비스가 받지 않아 이 묶음이 이어서 쉰 횟수
     */
    public record DueBatch(long id, Instant openedAt, int serviceFailures) {
    }

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public MailOutboxRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 한 번에 여러 사람에게 보낼 메일의 묶음을 연다.
     *
     * @param total
     *            묶음에 넣을 메일 수
     * @param now
     *            묶음을 연 때
     * @return 묶음의 id
     */
    public long insertBatch(int total, Instant now) {
        return jdbcClient.sql("INSERT INTO kasl.mail_batch (total, opened_at) VALUES (:total, :now) RETURNING id")
                .param("total", total)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /**
     * 알림 메일을 발송 대기(PENDING)로 넣는다.
     *
     * @param batchId
     *            메일의 묶음. 묶음이 아니면 {@code null}
     * @return 행 id
     */
    public long insertPending(String kind, MailMessage message, String recipientKey, Instant now,
            List<Long> attachmentVaultIds, @Nullable Long batchId) {
        Timestamp at = Timestamp.from(now);
        return jdbcClient.sql("""
                INSERT INTO kasl.mail_outbox (kind, recipient, recipient_key, locale, subject, body, body_html, status,
                                              attempts, next_attempt_at, created_at, attachment_vault_ids, batch_id)
                VALUES (:kind, :recipient, :recipientKey, :locale, :subject, :body, :bodyHtml, 'PENDING', 0, :now, :now,
                        :attachments, :batch)
                RETURNING id
                """)
                .param("attachments", attachmentVaultIds.isEmpty() ? null : attachmentVaultIds.toArray(Long[]::new),
                        Types.ARRAY)
                .param("batch", batchId, Types.BIGINT)
                .param("kind", kind)
                .param("recipient", message.to())
                .param("recipientKey", recipientKey)
                .param("locale", message.locale()
                        .toLanguageTag())
                .param("subject", message.subject())
                .param("body", message.text())
                .param("bodyHtml", message.html())
                .param("now", at)
                .query(Long.class)
                .single();
    }

    /**
     * 링크가 든 메일의 결과만 넣는다(본문과 받는 사람 주소 없음).
     *
     * @param error
     *            보내지 못했으면 그 이유, 보냈으면 {@code null}
     * @return 행 id
     */
    public long insertLinkResult(String kind, String recipientKey, MailMessage message, int attempts,
            @Nullable String error, Instant now) {
        boolean sent = error == null;
        Timestamp at = Timestamp.from(now);
        return jdbcClient.sql("""
                INSERT INTO kasl.mail_outbox (kind, recipient_key, locale, subject, status, attempts, last_error,
                                              created_at, sent_at)
                VALUES (:kind, :recipientKey, :locale, :subject, :status, :attempts, :error, :now, :sentAt)
                RETURNING id
                """)
                .param("kind", kind)
                .param("recipientKey", recipientKey)
                .param("locale", message.locale()
                        .toLanguageTag())
                .param("subject", message.subject())
                .param("status", sent ? "SENT" : "FAILED")
                .param("attempts", attempts)
                .param("error", error, Types.VARCHAR)
                .param("now", at)
                .param("sentAt", sent ? at : null, Types.TIMESTAMP)
                .query(Long.class)
                .single();
    }

    /** 보낼 때가 된, 한 사람에게 가는 알림 메일(묶음이 아닌 것)을 다음 시도 시각 순으로 읽는다. */
    public List<Pending> findDueSingles(Instant now, int limit) {
        return findDue("batch_id IS NULL", null, now, limit);
    }

    /** 그 묶음에서 보낼 때가 된 메일을 다음 시도 시각 순으로 읽는다. */
    public List<Pending> findDueInBatch(long batchId, Instant now, int limit) {
        return findDue("batch_id = :batch", batchId, now, limit);
    }

    /** 보낼 때가 된 메일이 있고 쉬는 중이 아닌 묶음(먼저 연 것부터). */
    public List<DueBatch> findDueBatches(Instant now, int limit) {
        return jdbcClient.sql("""
                SELECT b.id, b.opened_at, b.service_failures
                  FROM kasl.mail_batch b
                 WHERE (b.paused_until IS NULL OR b.paused_until <= :now)
                   AND EXISTS (SELECT 1 FROM kasl.mail_outbox o
                                WHERE o.batch_id = b.id AND o.status = 'PENDING' AND o.next_attempt_at <= :now)
                 ORDER BY b.id
                 LIMIT :limit
                """)
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .query((result, rowNumber) -> new DueBatch(result.getLong(1), result.getTimestamp(2)
                        .toInstant(), result.getInt(3)))
                .list();
    }

    private List<Pending> findDue(@CompileTimeConstant String scope, @Nullable Long batchId, Instant now, int limit) {
        return jdbcClient.sql("""
                SELECT id, kind, recipient, locale, subject, body, body_html, attempts, created_at,
                       attachment_vault_ids
                  FROM kasl.mail_outbox
                 WHERE status = 'PENDING' AND next_attempt_at <= :now AND\s""" + scope + """

                 ORDER BY next_attempt_at, id
                 LIMIT :limit
                """)
                .param("batch", batchId, Types.BIGINT)
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .query((result, rowNumber) -> new Pending(result.getLong("id"), result.getString("kind"),
                        result.getString("recipient"), result.getString("locale"), result.getString("subject"),
                        result.getString("body"), result.getString("body_html"), result.getInt("attempts"),
                        result.getTimestamp("created_at")
                                .toInstant(),
                        vaultIds(result.getArray("attachment_vault_ids"))))
                .list();
    }

    /** 보냈다고 적고 본문과 받는 사람 주소를 지운다. 묶음의 메일이면 묶음에도 세고, 메일 서비스가 받았으므로 쉰 횟수를 지운다. */
    public void markSent(long id, int attempts, Instant now) {
        jdbcClient.sql("""
                WITH done AS (
                    UPDATE kasl.mail_outbox
                       SET status = 'SENT', attempts = :attempts, sent_at = :now, next_attempt_at = NULL,
                           last_error = NULL, body = NULL, body_html = NULL, recipient = NULL,
                           attachment_vault_ids = NULL
                     WHERE id = :id AND status = 'PENDING'
                    RETURNING batch_id)
                UPDATE kasl.mail_batch b
                   SET sent = b.sent + 1, total = greatest(b.total, b.sent + b.failed + 1), service_failures = 0,
                       paused_until = NULL
                  FROM done WHERE b.id = done.batch_id
                """)
                .param("attempts", attempts)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 실패로 끝내고 본문과 받는 사람 주소를 지운다. 묶음의 메일이면 묶음에도 센다. */
    public void markFailed(long id, int attempts, String error) {
        jdbcClient.sql("""
                WITH done AS (
                    UPDATE kasl.mail_outbox
                       SET status = 'FAILED', attempts = :attempts, next_attempt_at = NULL, last_error = :error,
                           body = NULL, body_html = NULL, recipient = NULL, attachment_vault_ids = NULL
                     WHERE id = :id AND status = 'PENDING'
                    RETURNING batch_id)
                UPDATE kasl.mail_batch b
                   SET failed = b.failed + 1, total = greatest(b.total, b.sent + b.failed + 1)
                  FROM done WHERE b.id = done.batch_id
                """)
                .param("attempts", attempts)
                .param("error", error)
                .param("id", id)
                .update();
    }

    /** 다음 시도 시각을 미룬다. */
    public void scheduleRetry(long id, int attempts, Instant nextAttemptAt, String error) {
        jdbcClient.sql("""
                UPDATE kasl.mail_outbox
                   SET attempts = :attempts, next_attempt_at = :next, last_error = :error
                 WHERE id = :id AND status = 'PENDING'
                """)
                .param("attempts", attempts)
                .param("next", Timestamp.from(nextAttemptAt))
                .param("error", error)
                .param("id", id)
                .update();
    }

    /** 메일 서비스가 받지 않아 묶음을 그때까지 쉬게 한다. */
    public void pauseBatch(long batchId, Instant until) {
        jdbcClient.sql("""
                UPDATE kasl.mail_batch
                   SET service_failures = service_failures + 1, paused_until = :until
                 WHERE id = :id
                """)
                .param("until", Timestamp.from(until))
                .param("id", batchId)
                .update();
    }

    /** 그때나 그 전에 열었는데 아직 결과가 없는 메일이 남은 묶음. */
    public List<Long> findUnfinishedBatches(Instant openedUntil) {
        return jdbcClient.sql("""
                SELECT b.id FROM kasl.mail_batch b
                 WHERE b.opened_at <= :until
                   AND (b.sent + b.failed < b.total
                        OR EXISTS (SELECT 1 FROM kasl.mail_outbox o WHERE o.batch_id = b.id AND o.status = 'PENDING'))
                 ORDER BY b.id
                """)
                .param("until", Timestamp.from(openedUntil))
                .query((result, rowNumber) -> result.getLong("id"))
                .list();
    }

    /** 묶음에 남은 메일의 종류. 남은 메일이 없으면 비어 있다. */
    public Optional<String> findPendingKind(long batchId) {
        return jdbcClient.sql("SELECT kind FROM kasl.mail_outbox WHERE batch_id = :id AND status = 'PENDING' LIMIT 1")
                .param("id", batchId)
                .query(String.class)
                .optional();
    }

    /**
     * 묶음에 남은 메일을 모두 실패로 끝내고 본문과 받는 사람 주소를 지운다. 묶음에 알린 수보다 적게 넣은 메일도 실패로 세어, 결과를 기다리는 수가 남지 않게 한다.
     *
     * @return 실패로 끝낸 메일 수
     */
    public int failRemaining(long batchId, String error) {
        int failed = jdbcClient.sql("""
                UPDATE kasl.mail_outbox
                   SET status = 'FAILED', next_attempt_at = NULL, last_error = coalesce(last_error, :error),
                       body = NULL, body_html = NULL, recipient = NULL, attachment_vault_ids = NULL
                 WHERE batch_id = :id AND status = 'PENDING'
                """)
                .param("error", error)
                .param("id", batchId)
                .update();
        jdbcClient.sql("""
                UPDATE kasl.mail_batch
                   SET failed = greatest(total, sent + failed + :failed) - sent,
                       total = greatest(total, sent + failed + :failed), service_failures = 0, paused_until = NULL
                 WHERE id = :id
                """)
                .param("failed", failed)
                .param("id", batchId)
                .update();
        return failed;
    }

    /** 메일 한 통의 결과. 없거나 지운 행이면 비어 있다. */
    public Optional<MailDelivery> findDelivery(long id) {
        return jdbcClient.sql("SELECT status, sent_at FROM kasl.mail_outbox WHERE id = :id")
                .param("id", id)
                .query((result, rowNumber) -> {
                    Timestamp sentAt = result.getTimestamp(2);
                    return new MailDelivery(MailDelivery.Status.valueOf(result.getString(1)), sentAt == null
                            ? null
                            : sentAt.toInstant());
                })
                .optional();
    }

    /** 묶음의 결과. 없는 묶음이면 비어 있다. */
    public Optional<MailBatchResult> findBatchResult(long batchId) {
        return jdbcClient.sql("SELECT total - sent - failed, sent, failed FROM kasl.mail_batch WHERE id = :id")
                .param("id", batchId)
                .query((result, rowNumber) -> new MailBatchResult(result.getInt(1), result.getInt(2), result.getInt(
                        3)))
                .optional();
    }

    /** 묶음의 결과를 지운다. */
    public void deleteBatch(long batchId) {
        jdbcClient.sql("DELETE FROM kasl.mail_batch WHERE id = :id")
                .param("id", batchId)
                .update();
    }

    /** 묶음의 메일마다 받는 사람 키 → 끝내 실패했는지. 행을 지운 뒤에는 비어 있다. */
    public Map<String, Boolean> findBatchFailures(long batchId) {
        Map<String, Boolean> failures = new HashMap<>();
        jdbcClient.sql("""
                SELECT recipient_key, status = 'FAILED' FROM kasl.mail_outbox
                 WHERE batch_id = :batch AND recipient_key IS NOT NULL
                """)
                .param("batch", batchId)
                .query((RowCallbackHandler) result -> failures.merge(result.getString(1), result.getBoolean(2),
                        Boolean::logicalAnd));
        return failures;
    }

    private static List<Long> vaultIds(@Nullable Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        Long[] values = (Long[]) array.getArray();
        return List.of(values);
    }

    /**
     * 그 시각보다 먼저 넣은 행을 지운다.
     *
     * @return 지운 수
     */
    public int deleteCreatedBefore(Instant before) {
        return jdbcClient.sql("DELETE FROM kasl.mail_outbox WHERE created_at < :before")
                .param("before", Timestamp.from(before))
                .update();
    }
}
