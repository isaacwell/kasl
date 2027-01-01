package dev.isaacwell.kasl.intrusion.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.auth.RecorderNames;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.IntrusionValues;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.LinkedPrivacyIncident;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.Outage;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.ReliefStatus;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.UserInfoImpact;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncident.UserNoticeStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IncidentStatus;
import dev.isaacwell.kasl.privacy.PrivacyIncident.IntrusionReportStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 침해사고의 저장소 ({@code kasl.intrusion_incident}). 입력 검사와 감사 기록은 {@link IntrusionIncidents}가 한다.
 */
public class IntrusionIncidentRepository {

    private static final String COLUMNS = """
            id, title, known_at, known_how, occurred_note, cause, damage, response, prevention, outage, outage_from,
            outage_until, user_info_impact, user_info_note, report_status, reported_at, report_note,
            follow_up_report_note, late_reason, user_notice_status, user_noticed_at, user_notice_note, relief_status,
            relief_submitted_on, relief_extended_until, relief_note, status, closed_at, created_by_name, created_at,
            updated_by_name, updated_at, version
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public IntrusionIncidentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 처리자 항목에 남길 이름({@link RecorderNames}). */
    String recorderName(AuditActor actor) {
        return RecorderNames.recorderName(jdbcClient, actor);
    }

    // ---- 조회 ----

    /** 사고 하나. */
    Optional<IntrusionIncident> find(long id) {
        return find(id, SqlFragment.of(""));
    }

    /** 사고 하나를 수정하려고 잠근다. 트랜잭션 안에서 부른다. */
    Optional<IntrusionIncident> lock(long id) {
        return find(id, SqlFragment.of(" FOR UPDATE"));
    }

    private Optional<IntrusionIncident> find(long id, SqlFragment lock) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.intrusion_incident WHERE id = :id" + lock.sql())
                .param("id", id)
                .query((result, row) -> map(result))
                .optional();
    }

    /**
     * 사고 목록(알게 된 때 최근 것부터).
     *
     * @param status
     *            이 상태인 것만. {@code null}이면 모두
     */
    List<IntrusionIncident> list(@Nullable IncidentStatus status, long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.intrusion_incident
                 WHERE CAST(:status AS text) IS NULL OR status = :status
                 ORDER BY known_at DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS))
                .param("status", name(status), Types.VARCHAR)
                .param("limit", limit)
                .param("offset", offset)
                .query((result, row) -> map(result))
                .list();
    }

    /** 사고의 수. */
    long count(@Nullable IncidentStatus status) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.intrusion_incident
                 WHERE CAST(:status AS text) IS NULL OR status = :status
                """)
                .param("status", name(status), Types.VARCHAR)
                .query(Long.class)
                .single();
    }

    /** 열린 사고(id 순서). */
    List<IntrusionIncident> open() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.intrusion_incident WHERE status = 'OPEN' ORDER BY id")
                .query((result, row) -> map(result))
                .list();
    }

    // ---- 적기 ----

    /** 사고를 등록한다. */
    long insert(IntrusionValues values, String createdByName, Instant now) {
        return bind(jdbcClient.sql("""
                INSERT INTO kasl.intrusion_incident (title, known_at, known_how, occurred_note, cause, damage, response,
                        prevention, outage, outage_from, outage_until, user_info_impact, user_info_note, report_status,
                        reported_at, report_note, follow_up_report_note, late_reason, user_notice_status,
                        user_noticed_at, user_notice_note, relief_status, relief_submitted_on, relief_extended_until,
                        relief_note, status, created_by_name, created_at)
                VALUES (:title, :knownAt, :knownHow, :occurred, :cause, :damage, :response, :prevention, :outage,
                        :outageFrom, :outageUntil, :impact, :impactNote, :reportStatus, :reportedAt, :reportNote,
                        :followUp, :late, :noticeStatus, :noticedAt, :noticeNote, :relief, :reliefOn, :reliefUntil,
                        :reliefNote, 'OPEN', :byName, :now)
                RETURNING id
                """), values)
                .param("byName", createdByName)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /** 잠근 사고의 기록을 수정한다. */
    void update(long id, IntrusionValues values, String updatedByName, Instant now) {
        bind(jdbcClient.sql("""
                UPDATE kasl.intrusion_incident
                   SET title = :title, known_at = :knownAt, known_how = :knownHow, occurred_note = :occurred,
                       cause = :cause, damage = :damage, response = :response, prevention = :prevention,
                       outage = :outage, outage_from = :outageFrom, outage_until = :outageUntil,
                       user_info_impact = :impact, user_info_note = :impactNote, report_status = :reportStatus,
                       reported_at = :reportedAt, report_note = :reportNote, follow_up_report_note = :followUp,
                       late_reason = :late, user_notice_status = :noticeStatus, user_noticed_at = :noticedAt,
                       user_notice_note = :noticeNote, relief_status = :relief, relief_submitted_on = :reliefOn,
                       relief_extended_until = :reliefUntil, relief_note = :reliefNote, updated_by_name = :byName,
                       updated_at = :now, version = version + 1
                 WHERE id = :id
                """), values)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec sql, IntrusionValues values) {
        return sql.param("title", values.title())
                .param("knownAt", Timestamp.from(values.knownAt()))
                .param("knownHow", values.knownHow())
                .param("occurred", values.occurredNote(), Types.VARCHAR)
                .param("cause", values.cause(), Types.VARCHAR)
                .param("damage", values.damage(), Types.VARCHAR)
                .param("response", values.response(), Types.VARCHAR)
                .param("prevention", values.prevention(), Types.VARCHAR)
                .param("outage", values.outage()
                        .name())
                .param("outageFrom", timestamp(values.outageFrom()), Types.TIMESTAMP)
                .param("outageUntil", timestamp(values.outageUntil()), Types.TIMESTAMP)
                .param("impact", values.userInfoImpact()
                        .name())
                .param("impactNote", values.userInfoNote(), Types.VARCHAR)
                .param("reportStatus", values.reportStatus()
                        .name())
                .param("reportedAt", timestamp(values.reportedAt()), Types.TIMESTAMP)
                .param("reportNote", values.reportNote(), Types.VARCHAR)
                .param("followUp", values.followUpReportNote(), Types.VARCHAR)
                .param("late", values.lateReason(), Types.VARCHAR)
                .param("noticeStatus", values.userNoticeStatus()
                        .name())
                .param("noticedAt", timestamp(values.userNoticedAt()), Types.TIMESTAMP)
                .param("noticeNote", values.userNoticeNote(), Types.VARCHAR)
                .param("relief", name(values.reliefStatus()), Types.VARCHAR)
                .param("reliefOn", values.reliefSubmittedOn(), Types.DATE)
                .param("reliefUntil", values.reliefExtendedUntil(), Types.DATE)
                .param("reliefNote", values.reliefNote(), Types.VARCHAR);
    }

    /**
     * 잠근 사고의 상태를 변경한다.
     *
     * @param closedAt
     *            종결한 시각. 다시 열면 {@code null}
     */
    void changeStatus(long id, @Nullable Instant closedAt, String updatedByName, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.intrusion_incident
                   SET status = :status, closed_at = :closedAt, updated_by_name = :byName, updated_at = :now,
                       version = version + 1
                 WHERE id = :id
                """)
                .param("status", closedAt == null ? "OPEN" : "CLOSED")
                .param("closedAt", timestamp(closedAt), Types.TIMESTAMP)
                .param("byName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /**
     * 종결 시각이 그 시각보다 앞선 사고를 지운다. 연결한 유출 사고가 하나라도 남아 있으면 지우지 않는다: 유출 사고가 보존 보류에 걸렸거나 다시 열려 있어도 함께 남는다.
     *
     * @return 지운 사고 수
     */
    int deleteClosedBefore(Instant cutoff) {
        return jdbcClient.sql("""
                DELETE FROM kasl.intrusion_incident i
                 WHERE i.closed_at < :cutoff
                   AND NOT EXISTS (SELECT 1 FROM kasl.privacy_incident p WHERE p.intrusion_incident_id = i.id)
                """)
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }

    // ---- 도우미 ----

    private IntrusionIncident map(ResultSet result) throws SQLException {
        long id = result.getLong("id");
        String relief = result.getString("relief_status");
        IntrusionValues values = new IntrusionValues(result.getString("title"), result.getTimestamp("known_at")
                .toInstant(), result.getString("known_how"), result.getString("occurred_note"),
                result.getString(
                        "cause"),
                result.getString("damage"), result.getString("response"), result.getString("prevention"),
                Outage.valueOf(result.getString("outage")), instant(result, "outage_from"), instant(result,
                        "outage_until"),
                UserInfoImpact.valueOf(result.getString("user_info_impact")), result.getString("user_info_note"),
                IntrusionReportStatus.valueOf(result.getString("report_status")), instant(result, "reported_at"),
                result.getString("report_note"), result.getString("follow_up_report_note"), result.getString(
                        "late_reason"),
                UserNoticeStatus.valueOf(result.getString("user_notice_status")), instant(result, "user_noticed_at"),
                result.getString("user_notice_note"), relief == null ? null : ReliefStatus.valueOf(relief),
                result.getObject("relief_submitted_on", LocalDate.class), result.getObject("relief_extended_until",
                        LocalDate.class),
                result.getString("relief_note"));
        return new IntrusionIncident(id, values, IncidentStatus.valueOf(result.getString("status")), instant(result,
                "closed_at"), result.getString("created_by_name"),
                result.getTimestamp("created_at")
                        .toInstant(),
                result.getString("updated_by_name"), instant(result, "updated_at"), result.getLong("version"),
                linked(id));
    }

    private List<LinkedPrivacyIncident> linked(long id) {
        return jdbcClient.sql("""
                SELECT id, title, status FROM kasl.privacy_incident WHERE intrusion_incident_id = :id ORDER BY id
                """)
                .param("id", id)
                .query((result, row) -> new LinkedPrivacyIncident(result.getLong("id"), result.getString("title"),
                        IncidentStatus.valueOf(result.getString("status"))))
                .list();
    }

    private static @Nullable Instant instant(ResultSet result, String column) throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static @Nullable Timestamp timestamp(@Nullable Instant value) {
        return value == null ? null : Timestamp.from(value);
    }

    private static @Nullable String name(@Nullable Enum<?> value) {
        return value == null ? null : value.name();
    }
}
