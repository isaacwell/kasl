package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.review.LaunchStepDeferral;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 사이트 공개 준비에서 [나중에 하기]로 미룬 단계 ({@code kasl.launch_step_deferral}). 사이트 단위라 모든 최고관리자가 같은 목록을 본다.
 */
public class LaunchStepDeferralRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public LaunchStepDeferralRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 미룬 단계 전부(단계 이름 → 기록). */
    public Map<String, LaunchStepDeferral> all() {
        Map<String, LaunchStepDeferral> found = new LinkedHashMap<>();
        jdbcClient.sql("SELECT step, deferred_at, deferred_by_name FROM kasl.launch_step_deferral ORDER BY step")
                .query((result, rowNumber) -> {
                    found.put(result.getString("step"), new LaunchStepDeferral(result.getTimestamp("deferred_at")
                            .toInstant(), result.getString("deferred_by_name")));
                    return null;
                })
                .list();
        return found;
    }

    /**
     * 미룬다. 이미 미룬 단계면 바꾸지 않는다.
     *
     * @return 새로 미뤘으면 참
     */
    public boolean insert(String step, long adminId, String adminName, Instant at) {
        return jdbcClient.sql("""
                INSERT INTO kasl.launch_step_deferral (step, deferred_by, deferred_by_name, deferred_at)
                VALUES (:step, :by, :name, :at)
                ON CONFLICT (step) DO NOTHING
                """)
                .param("step", step)
                .param("by", adminId)
                .param("name", adminName)
                .param("at", Timestamp.from(at))
                .update() == 1;
    }

    /**
     * 미룬 기록을 지운다.
     *
     * @return 지운 것이 있으면 참
     */
    public boolean delete(String step) {
        return jdbcClient.sql("DELETE FROM kasl.launch_step_deferral WHERE step = :step")
                .param("step", step)
                .update() == 1;
    }
}
