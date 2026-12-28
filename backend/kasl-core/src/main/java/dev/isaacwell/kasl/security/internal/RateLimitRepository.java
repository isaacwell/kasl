package dev.isaacwell.kasl.security.internal;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 횟수 제한 저장소 ({@code kasl.rate_limit}). 정책 판정과 트랜잭션은 {@code RateLimiter}가 한다.
 */
public class RateLimitRepository {

    /**
     * 센 횟수와 창이 끝나는 때.
     *
     * @param count
     *            창 안에서 센 횟수
     * @param expiresAt
     *            창이 끝나는 때
     */
    public record Counted(int count, Instant expiresAt) {
    }

    private static final String HIT_SQL = """
            INSERT INTO kasl.rate_limit AS r (kind, client_key, window_start, count, expires_at)
            VALUES (:kind, :key, :now, 1, :expiresAt)
            ON CONFLICT (kind, client_key) DO UPDATE
               SET count = CASE WHEN r.expires_at <= :now THEN 1 ELSE r.count + 1 END,
                   window_start = CASE WHEN r.expires_at <= :now THEN :now ELSE r.window_start END,
                   expires_at = CASE WHEN r.expires_at <= :now THEN :expiresAt ELSE r.expires_at END
            RETURNING count, expires_at
            """;

    private static final String PEEK_SQL = """
            SELECT count, expires_at
              FROM kasl.rate_limit
             WHERE kind = :kind
               AND client_key = :key
               AND expires_at > :now
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public RateLimitRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 한 번을 센다. 창이 끝났으면 새 창을 연다.
     *
     * @param expiresAt
     *            새 창을 열 때 그 창이 끝나는 때
     */
    public Counted hit(String kind, String key, Instant now, Instant expiresAt) {
        return jdbcClient.sql(HIT_SQL)
                .param("kind", kind)
                .param("key", key)
                .param("now", Timestamp.from(now))
                .param("expiresAt", Timestamp.from(expiresAt))
                .query((result, rowNumber) -> new Counted(result.getInt(1), result.getTimestamp(2)
                        .toInstant()))
                .single();
    }

    /** 끝나지 않은 창의 센 횟수. 없으면 비어 있다. */
    public Optional<Counted> peek(String kind, String key, Instant now) {
        return jdbcClient.sql(PEEK_SQL)
                .param("kind", kind)
                .param("key", key)
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> new Counted(result.getInt(1), result.getTimestamp(2)
                        .toInstant()))
                .optional();
    }

    /** 센 것을 지운다. */
    public void delete(String kind, String key) {
        jdbcClient.sql("DELETE FROM kasl.rate_limit WHERE kind = :kind AND client_key = :key")
                .param("kind", kind)
                .param("key", key)
                .update();
    }

    /**
     * 창이 끝난 행을 지운다.
     *
     * @return 지운 행 수
     */
    public int deleteExpired(Instant now) {
        return jdbcClient.sql("DELETE FROM kasl.rate_limit WHERE expires_at <= :now")
                .param("now", Timestamp.from(now))
                .update();
    }
}
