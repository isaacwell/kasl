package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditLogQuery.WorkTime;
import dev.isaacwell.kasl.review.WorkHoursSource;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.DayOfWeek;
import java.time.Instant;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 근무 시간 외 판정의 기관 근무 시간 이력과 계정별 제외 저장소 ({@code kasl.work_hours}, {@code kasl.work_hours_day},
 * {@code kasl.work_hours_exemption}).
 */
public class WorkHoursRepository {

    private static final String VERSION_COLUMNS = """
            id, effective_from, enabled, holidays_off, reason, source, created_at, created_by_name""";

    private static final String EXEMPTION_COLUMNS = """
            id, admin_user_id, admin_name, reason, started_at, started_by_name, ended_at, ended_by_name""";

    private final JdbcClient jdbcClient;

    /**
     * 기준 한 행.
     *
     * @param id
     *            id
     * @param effectiveFrom
     *            적용 시작
     * @param enabled
     *            판정을 하는지
     * @param holidaysOff
     *            휴일을 근무 시간 외로 보는지
     * @param reason
     *            끈 사유
     * @param days
     *            요일별 근무 시간. 없는 요일은 쉬는 요일
     * @param source
     *            넣은 곳
     * @param createdAt
     *            넣은 시각
     * @param createdByName
     *            넣은 관리자의 그때 표시 이름
     */
    public record Version(long id, Instant effectiveFrom, boolean enabled, boolean holidaysOff,
            @Nullable String reason, Map<DayOfWeek, WorkTime> days, WorkHoursSource source, Instant createdAt,
            @Nullable String createdByName) {
    }

    /**
     * 계정별 제외 한 행.
     *
     * @param id
     *            id
     * @param adminId
     *            관리자 계정 id
     * @param adminName
     *            뺄 때의 표시 이름
     * @param reason
     *            사유
     * @param startedAt
     *            뺀 때
     * @param startedByName
     *            뺀 관리자의 그때 표시 이름
     * @param endedAt
     *            끝낸 때
     * @param endedByName
     *            끝낸 관리자의 그때 표시 이름
     */
    public record Exemption(long id, long adminId, String adminName, String reason, Instant startedAt,
            String startedByName, @Nullable Instant endedAt, @Nullable String endedByName) {
    }

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public WorkHoursRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 모든 기준(적용 시작 순). */
    public List<Version> versions() {
        Map<Long, Map<DayOfWeek, WorkTime>> days = new HashMap<>();
        jdbcClient.sql("SELECT work_hours_id, day_of_week, start_minute, end_minute FROM kasl.work_hours_day")
                .query((ResultSet result) -> {
                    days.computeIfAbsent(result.getLong("work_hours_id"), id -> new EnumMap<>(DayOfWeek.class))
                            .put(DayOfWeek.of(result.getInt("day_of_week")), new WorkTime(result.getInt(
                                    "start_minute"), result.getInt("end_minute")));
                });
        return jdbcClient.sql("SELECT " + VERSION_COLUMNS + " FROM kasl.work_hours ORDER BY effective_from")
                .query((result, rowNumber) -> version(result, days.getOrDefault(result.getLong("id"), Map.of())))
                .list();
    }

    /**
     * 기준 하나를 넣는다.
     *
     * @param creator
     *            넣은 관리자. 처음 값(설정 파일)이면 {@code null}
     * @return 넣은 행의 id. 같은 적용 시작의 기준이 이미 있어 넣지 않았으면 비어 있다
     */
    public Optional<Long> insert(Instant effectiveFrom, boolean enabled, boolean holidaysOff, @Nullable String reason,
            Map<DayOfWeek, WorkTime> days, @Nullable Reviewer creator) {
        Optional<Long> id = jdbcClient.sql("""
                INSERT INTO kasl.work_hours (effective_from, enabled, holidays_off, reason, source, created_by_id,
                                             created_by_name)
                VALUES (:from, :enabled, :holidaysOff, :reason, :source, :creatorId, :creatorName)
                ON CONFLICT (effective_from) DO NOTHING
                RETURNING id
                """)
                .param("from", Timestamp.from(effectiveFrom))
                .param("enabled", enabled)
                .param("holidaysOff", holidaysOff)
                .param("reason", reason)
                .param("source", creator == null ? WorkHoursSource.CONFIG.name() : WorkHoursSource.ADMIN.name())
                .param("creatorId", creator == null ? null : creator.id())
                .param("creatorName", creator == null ? null : creator.name())
                .query(Long.class)
                .optional();
        id.ifPresent(versionId -> days.forEach((day, time) -> jdbcClient.sql("""
                INSERT INTO kasl.work_hours_day (work_hours_id, day_of_week, start_minute, end_minute)
                VALUES (:id, :day, :start, :end)
                """)
                .param("id", versionId)
                .param("day", day.getValue())
                .param("start", time.startMinute())
                .param("end", time.endMinute())
                .update()));
        return id;
    }

    /** 기준 하나를 지운다(요일별 근무 시간도 함께). */
    public boolean delete(long id) {
        return jdbcClient.sql("DELETE FROM kasl.work_hours WHERE id = :id")
                .param("id", id)
                .update() > 0;
    }

    /** 모든 계정별 제외(뺀 때 순). */
    public List<Exemption> exemptions() {
        return jdbcClient.sql("SELECT " + EXEMPTION_COLUMNS + " FROM kasl.work_hours_exemption ORDER BY started_at, id")
                .query((result, rowNumber) -> exemption(result))
                .list();
    }

    public Optional<Exemption> findExemption(long id) {
        return jdbcClient.sql("SELECT " + EXEMPTION_COLUMNS + " FROM kasl.work_hours_exemption WHERE id = :id")
                .param("id", id)
                .query((result, rowNumber) -> exemption(result))
                .optional();
    }

    /**
     * 계정 하나를 판정에서 뺀다.
     *
     * @return 넣은 행의 id. 그 계정에 끝나지 않은 제외가 이미 있으면 비어 있다
     */
    public Optional<Long> insertExemption(long adminId, String adminName, String reason, Instant startedAt,
            Reviewer starter) {
        return jdbcClient.sql("""
                INSERT INTO kasl.work_hours_exemption (admin_user_id, admin_name, reason, started_at, started_by_id,
                                                       started_by_name)
                VALUES (:adminId, :adminName, :reason, :startedAt, :starterId, :starterName)
                ON CONFLICT (admin_user_id) WHERE ended_at IS NULL DO NOTHING
                RETURNING id
                """)
                .param("adminId", adminId)
                .param("adminName", adminName)
                .param("reason", reason)
                .param("startedAt", Timestamp.from(startedAt))
                .param("starterId", starter.id())
                .param("starterName", starter.name())
                .query(Long.class)
                .optional();
    }

    /**
     * 끝나지 않은 제외를 끝낸다.
     *
     * @return 끝냈는지. 이미 끝났으면 {@code false}
     */
    public boolean endExemption(long id, Instant endedAt, Reviewer ender) {
        return jdbcClient.sql("""
                UPDATE kasl.work_hours_exemption
                   SET ended_at = :endedAt, ended_by_id = :enderId, ended_by_name = :enderName
                 WHERE id = :id AND ended_at IS NULL
                """)
                .param("endedAt", Timestamp.from(endedAt))
                .param("enderId", ender.id())
                .param("enderName", ender.name())
                .param("id", id)
                .update() > 0;
    }

    private static Version version(ResultSet result, Map<DayOfWeek, WorkTime> days) throws SQLException {
        return new Version(result.getLong("id"), result.getTimestamp("effective_from")
                .toInstant(), result.getBoolean("enabled"), result.getBoolean("holidays_off"),
                result.getString(
                        "reason"),
                days, WorkHoursSource.valueOf(result.getString("source")), result.getTimestamp(
                        "created_at")
                        .toInstant(),
                result.getString("created_by_name"));
    }

    private static Exemption exemption(ResultSet result) throws SQLException {
        Timestamp ended = result.getTimestamp("ended_at");
        return new Exemption(result.getLong("id"), result.getLong("admin_user_id"), result.getString("admin_name"),
                result.getString("reason"), result.getTimestamp("started_at")
                        .toInstant(),
                result.getString("started_by_name"), ended == null ? null : ended.toInstant(),
                result.getString("ended_by_name"));
    }
}
