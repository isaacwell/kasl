package dev.isaacwell.kasl.maintenance.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * 점검 일정의 저장소 ({@code kasl.maintenance_schedule}). 행은 많아야 하나다(유일 색인).
 */
public class MaintenanceScheduleRepository {

    private static final String COLUMNS = "starts_at, ends_at, reasons, updated_by_name, updated_at, version";

    private static final JsonMapper JSON = JsonMapper.builder()
            .build();

    private static final TypeReference<LinkedHashMap<String, String>> REASONS = new TypeReference<>() {
    };

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public MaintenanceScheduleRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 칸에 남길 이름. 관리자이면 그때의 표시 이름이다({@link RecorderNames}). */
    public String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    /** 적은 일정. */
    public Optional<Row> find() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.maintenance_schedule")
                .query(MaintenanceScheduleRepository::map)
                .optional();
    }

    /** 적은 일정을 잠그고 읽는다. */
    public Optional<Row> lock() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.maintenance_schedule FOR UPDATE")
                .query(MaintenanceScheduleRepository::map)
                .optional();
    }

    /** 새 일정을 적는다. 이미 있으면 유일 색인이 거부한다. */
    public void insert(Instant startsAt, Instant endsAt, Map<String, String> reasons, @Nullable Long updatedBy,
            String updatedByName, Instant now) {
        jdbcClient
                .sql("""
                        INSERT INTO kasl.maintenance_schedule (starts_at, ends_at, reasons, updated_by, updated_by_name, updated_at)
                        VALUES (:startsAt, :endsAt, CAST(:reasons AS jsonb), :updatedBy, :updatedByName, :now)
                        """)
                .param("startsAt", Timestamp.from(startsAt))
                .param("endsAt", Timestamp.from(endsAt))
                .param("reasons", JSON.writeValueAsString(reasons))
                .param("updatedBy", updatedBy, Types.BIGINT)
                .param("updatedByName", updatedByName)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 일정을 고친다. 버전이 맞지 않으면 0을 돌려준다. */
    public int update(Instant startsAt, Instant endsAt, Map<String, String> reasons, @Nullable Long updatedBy,
            String updatedByName, Instant now, long version) {
        return jdbcClient
                .sql("""
                        UPDATE kasl.maintenance_schedule
                           SET starts_at = :startsAt, ends_at = :endsAt, reasons = CAST(:reasons AS jsonb), updated_by = :updatedBy,
                               updated_by_name = :updatedByName, updated_at = :now, version = version + 1
                         WHERE version = :version
                        """)
                .param("startsAt", Timestamp.from(startsAt))
                .param("endsAt", Timestamp.from(endsAt))
                .param("reasons", JSON.writeValueAsString(reasons))
                .param("updatedBy", updatedBy, Types.BIGINT)
                .param("updatedByName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("version", version)
                .update();
    }

    /** 일정을 지운다. 지운 행의 수를 돌려준다. */
    public int delete() {
        return jdbcClient.sql("DELETE FROM kasl.maintenance_schedule")
                .update();
    }

    private static Row map(ResultSet result, int rowNumber) throws SQLException {
        return new Row(result.getTimestamp("starts_at")
                .toInstant(),
                result.getTimestamp("ends_at")
                        .toInstant(),
                JSON.readValue(result.getString("reasons"), REASONS), result.getString("updated_by_name"),
                result.getTimestamp("updated_at")
                        .toInstant(),
                result.getLong("version"));
    }

    /**
     * 저장한 행.
     *
     * @param startsAt
     *            시작 예정
     * @param endsAt
     *            끝 예정
     * @param reasons
     *            내용: 언어 → 글
     * @param updatedByName
     *            적은 관리자
     * @param updatedAt
     *            적은 시각
     * @param version
     *            버전
     */
    public record Row(Instant startsAt, Instant endsAt, Map<String, String> reasons, String updatedByName,
            Instant updatedAt, long version) {
    }
}
