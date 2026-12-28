package dev.isaacwell.kasl.mail.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 메일 장애 상태의 한 행 ({@code kasl.mail_health}). 판정과 트랜잭션은 {@code MailHealth}가 한다.
 */
public class MailHealthRepository {

    /**
     * 저장된 상태.
     *
     * @param consecutiveFailures
     *            연속 실패 수
     * @param lastSuccessAt
     *            마지막 성공. 없으면 {@code null}
     * @param lastFailureAt
     *            마지막 실패. 없으면 {@code null}
     */
    public record Row(int consecutiveFailures, @Nullable Instant lastSuccessAt, @Nullable Instant lastFailureAt) {
    }

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public MailHealthRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 저장된 상태. 아직 한 번도 보내지 않았으면 비어 있다. */
    public Optional<Row> read() {
        return jdbcClient
                .sql("SELECT consecutive_failures, last_success_at, last_failure_at FROM kasl.mail_health WHERE id = 1")
                .query((result, rowNumber) -> {
                    Timestamp success = result.getTimestamp(2);
                    Timestamp failure = result.getTimestamp(3);
                    return new Row(result.getInt(1), success == null ? null : success.toInstant(),
                            failure == null ? null : failure.toInstant());
                })
                .optional();
    }

    /** 성공을 적고 연속 실패를 지운다. */
    public void recordSuccess(Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.mail_health AS h (id, consecutive_failures, last_success_at)
                VALUES (1, 0, :now)
                ON CONFLICT (id) DO UPDATE SET consecutive_failures = 0, last_success_at = :now
                """)
                .param("now", Timestamp.from(now))
                .update();
    }

    /**
     * 실패를 적는다.
     *
     * @return 이번 실패까지의 연속 실패 수
     */
    public int recordFailure(Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.mail_health AS h (id, consecutive_failures, last_failure_at)
                VALUES (1, 1, :now)
                ON CONFLICT (id) DO UPDATE
                   SET consecutive_failures = h.consecutive_failures + 1, last_failure_at = :now
                RETURNING consecutive_failures
                """)
                .param("now", Timestamp.from(now))
                .query(Integer.class)
                .optional()
                .orElse(0);
    }
}
