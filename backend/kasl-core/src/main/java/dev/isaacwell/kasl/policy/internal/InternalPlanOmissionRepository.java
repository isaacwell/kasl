package dev.isaacwell.kasl.policy.internal;

import java.sql.Timestamp;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 내부 관리계획의 생략 기록 ({@code kasl.internal_plan_omission}, 한 행).
 */
public class InternalPlanOmissionRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public InternalPlanOmissionRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 지금의 기록. */
    public Optional<InternalPlanOmission> find() {
        return jdbcClient.sql("SELECT entity, recorded_at, recorded_by_name FROM kasl.internal_plan_omission")
                .query((result, rowNumber) -> new InternalPlanOmission(InternalPlanOmissionGround.valueOf(result
                        .getString("entity")),
                        result.getTimestamp("recorded_at")
                                .toInstant(),
                        result.getString("recorded_by_name")))
                .optional();
    }

    /** 기록한다(있으면 바꾼다). */
    public void save(InternalPlanOmission omission, long adminId) {
        jdbcClient.sql("""
                INSERT INTO kasl.internal_plan_omission (id, entity, under_ten_thousand, recorded_by, recorded_by_name,
                       recorded_at)
                VALUES (1, :entity, true, :by, :name, :at)
                ON CONFLICT (id) DO UPDATE
                   SET entity = EXCLUDED.entity,
                       recorded_by = EXCLUDED.recorded_by,
                       recorded_by_name = EXCLUDED.recorded_by_name,
                       recorded_at = EXCLUDED.recorded_at
                """)
                .param("entity", omission.entity()
                        .name())
                .param("by", adminId)
                .param("name", omission.recordedByName())
                .param("at", Timestamp.from(omission.recordedAt()))
                .update();
    }

    /** 기록을 지운다. */
    public void delete() {
        jdbcClient.sql("DELETE FROM kasl.internal_plan_omission")
                .update();
    }
}
