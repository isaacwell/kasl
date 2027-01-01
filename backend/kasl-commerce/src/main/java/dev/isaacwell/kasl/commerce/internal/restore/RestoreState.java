package dev.isaacwell.kasl.commerce.internal.restore;

import dev.isaacwell.kasl.commerce.internal.Rows;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.RestoreSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 복원의 감지와 자동 결제의 보류({@code commerce_restore_state}의 한 행)의 조회와 변경. 이 행은 트랜잭션에서 가장 마지막에 잠근다: 정기 결제, 주문, 결제를 잠근 뒤에만 잠그고,
 * 잠근 뒤에는 그것들을 잠그지 않는다. 순서가 바뀌면 두 트랜잭션이 서로 기다린다. 행은 처음 잠그거나 기록할 때 만든다: 테이블을 비워도(사이트의 테스트) 동작한다.
 */
class RestoreState {

    private final JdbcClient jdbcClient;

    RestoreState(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 상태.
     *
     * @param mark
     *            마지막으로 기록 파일에 남긴 표시
     * @param markedAt
     *            그 시각. 남긴 적이 없으면 {@code null}
     * @param lostSince
     *            감지하기 직전에 있던 표시의 시각. 사라진 기록은 이 시각 뒤의 것이다. 알 수 없으면 {@code null}
     */
    record Row(long mark, @Nullable Instant markedAt, @Nullable Instant detectedAt, @Nullable RestoreSource source,
            @Nullable Instant lostSince, @Nullable Instant logUntil, int adopted, @Nullable Instant releasedAt,
            @Nullable String releasedBy) {

        boolean held() {
            return detectedAt != null && releasedAt == null;
        }

        private static Row of(ResultSet result, int rowNumber) throws SQLException {
            return new Row(result.getLong("mark"), Rows.optionalInstant(result, "marked_at"),
                    Rows.optionalInstant(result,
                            "detected_at"),
                    Rows.optionalEnum(result, "source", RestoreSource.class),
                    Rows.optionalInstant(result, "lost_since"), Rows.optionalInstant(
                            result, "log_until"),
                    result.getInt("adopted_count"), Rows.optionalInstant(result,
                            "released_at"),
                    result.getString("released_by"));
        }
    }

    private static final Row EMPTY = new Row(0, null, null, null, null, null, 0, null, null);

    Row read() {
        return jdbcClient.sql("SELECT * FROM kasl.commerce_restore_state")
                .query(Row::of)
                .optional()
                .orElse(EMPTY);
    }

    /** 행을 잠근다. 표시를 변경하는 다른 메소드는 {@link #advance}를 제외하고 먼저 잠근 뒤에 호출한다. */
    Row lock() {
        jdbcClient.sql("INSERT INTO kasl.commerce_restore_state (id) VALUES (true) ON CONFLICT (id) DO NOTHING")
                .update();
        return jdbcClient.sql("SELECT * FROM kasl.commerce_restore_state FOR UPDATE")
                .query(Row::of)
                .single();
    }

    /** 표시를 1 올리고 그 값을 돌려준다. */
    long advance(Instant now) {
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.commerce_restore_state AS state (id, mark, marked_at) VALUES (true, 1, :now)
                        ON CONFLICT (id) DO UPDATE SET mark = state.mark + 1, marked_at = excluded.marked_at
                        RETURNING mark
                        """)
                .param("now", Rows.timestamp(now))
                .query(Long.class)
                .single();
    }

    void raise(long mark) {
        jdbcClient.sql("UPDATE kasl.commerce_restore_state SET mark = greatest(mark, :mark)")
                .param("mark", mark)
                .update();
    }

    /**
     * 보류를 시작한다. 보류하는 중에 다시 복원했으면 이어서 보류하되, 그때까지 있던 결제를 모두 복원 전의 결제로 다루게 시각을 변경한다.
     */
    void detect(RestoreSource source, @Nullable Instant lostSince, @Nullable Instant logUntil, Instant now) {
        jdbcClient
                .sql("""
                        UPDATE kasl.commerce_restore_state
                           SET adopted_count = CASE WHEN detected_at IS NOT NULL AND released_at IS NULL THEN adopted_count ELSE 0 END,
                               detected_at = :now, source = :source, lost_since = :lostSince, log_until = :logUntil, released_at = NULL, released_by = NULL
                        """)
                .param("now", Rows.timestamp(now))
                .param("source", source.name())
                .param("lostSince", Rows.timestamp(lostSince))
                .param("logUntil", Rows.timestamp(logUntil))
                .update();
    }

    /** 보류하는 중에 같은 복원의 다시 적용을 다시 실행했다. 감지한 시각은 변경하지 않는다. */
    void extendLog(@Nullable Instant logUntil) {
        jdbcClient.sql("UPDATE kasl.commerce_restore_state SET log_until = greatest(log_until, :logUntil)")
                .param("logUntil", Rows.timestamp(logUntil))
                .update();
    }

    void countAdopted() {
        jdbcClient.sql("UPDATE kasl.commerce_restore_state SET adopted_count = adopted_count + 1")
                .update();
    }

    void release(String by, Instant now) {
        jdbcClient.sql("UPDATE kasl.commerce_restore_state SET released_at = :now, released_by = :by")
                .param("now", Rows.timestamp(now))
                .param("by", by)
                .update();
    }
}
