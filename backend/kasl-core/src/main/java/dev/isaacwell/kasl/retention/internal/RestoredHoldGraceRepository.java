package dev.isaacwell.kasl.retention.internal;

import java.sql.Date;
import java.time.LocalDate;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 복원한 뒤 자동 삭제를 멈추는 표시({@code kasl.retention_hold_grace})의 저장소. 행은 많아야 하나다.
 */
public class RestoredHoldGraceRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public RestoredHoldGraceRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 표시를 새로 둔다. 다시 열린 날은 비워 둔다. */
    public void restart() {
        jdbcClient.sql("""
                INSERT INTO kasl.retention_hold_grace (id, reopened_on) VALUES (true, NULL)
                ON CONFLICT (id) DO UPDATE SET reopened_on = NULL
                """)
                .update();
    }

    /** 다시 열린 날이 아직 비어 있으면 적는다. */
    public void markReopened(LocalDate day) {
        jdbcClient.sql("UPDATE kasl.retention_hold_grace SET reopened_on = :day WHERE reopened_on IS NULL")
                .param("day", Date.valueOf(day))
                .update();
    }

    /** 다시 열린 날이 {@code oldest}보다 앞인 표시를 지운다. */
    public void deleteBefore(LocalDate oldest) {
        jdbcClient.sql("DELETE FROM kasl.retention_hold_grace WHERE reopened_on < :oldest")
                .param("oldest", Date.valueOf(oldest))
                .update();
    }

    /**
     * 다시 열린 날. 표시가 없으면 {@code null}.
     *
     * @param notYet
     *            표시는 있지만 날을 아직 적지 않았을 때의 답
     */
    public @Nullable LocalDate reopenedOn(LocalDate notYet) {
        return jdbcClient.sql("SELECT coalesce(reopened_on, :notYet) FROM kasl.retention_hold_grace")
                .param("notYet", Date.valueOf(notYet))
                .query((result, rowNumber) -> result.getDate(1)
                        .toLocalDate())
                .optional()
                .orElse(null);
    }
}
