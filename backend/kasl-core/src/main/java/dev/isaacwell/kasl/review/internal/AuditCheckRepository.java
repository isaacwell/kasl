package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditCheckFollowUp;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import dev.isaacwell.kasl.audit.internal.AuditCheckSummary;
import dev.isaacwell.kasl.review.AuditCheckKind;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckEntry;
import dev.isaacwell.kasl.review.AuditCheckViews.AuditCheckExportRow;
import dev.isaacwell.kasl.review.AuditCheckViews.ExplanationRequestRow;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 감사 기록의 확인 결과와 사유 확인(소명)의 저장소 ({@code kasl_audit.audit_check}).
 *
 * <p>
 * {@code app}은 이 표에 열을 지정한 INSERT와 SELECT만 할 수 있다. 고치거나 지우지 않고, 판단이 바뀌면 새 행을 덧붙인다. 지우는 것은 보관 기간이 지난 점검 기록을 지우는
 * {@code SECURITY DEFINER} 함수뿐이다.
 */
public class AuditCheckRepository {

    private static final String COLUMNS = """
            c.id, c.recorded_at, c.audit_log_id, c.kind, c.verdict, c.note,
            c.follow_ups, c.follow_up_other, c.request_id, c.subject_admin_id, c.subject_admin_name,
            c.recorded_by_id, c.recorded_by_name, c.recorded_by_role,
            (SELECT e.recorded_at FROM kasl_audit.audit_check e WHERE e.kind = 'EXPLANATION'
            AND e.request_id = c.id) AS answered_at
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public AuditCheckRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 확인 결과 한 건을 넣는다. */
    public long insertResult(long auditLogId, AuditCheckVerdict verdict, String note,
            List<AuditCheckFollowUp> followUps,
            @Nullable String followUpOther, Reviewer recorder) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.audit_check (audit_log_id, kind, verdict, note, follow_ups, follow_up_other,
                        recorded_by_id, recorded_by_name, recorded_by_role)
                VALUES (:auditLogId, 'RESULT', :verdict, :note, CAST(:followUps AS text[]), :followUpOther,
                        :recorderId, :recorderName, :recorderRole)
                RETURNING id
                """)
                .param("auditLogId", auditLogId)
                .param("verdict", verdict.name())
                .param("note", note)
                .param("followUps", followUps.stream()
                        .map(Enum::name)
                        .toArray(String[]::new))
                .param("followUpOther", followUpOther, Types.VARCHAR)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
    }

    /** 사유 확인(소명) 요청 한 건을 넣는다. */
    public long insertRequest(long auditLogId, String note, long subjectAdminId, String subjectAdminName,
            Reviewer recorder) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.audit_check (audit_log_id, kind, note, subject_admin_id, subject_admin_name,
                        recorded_by_id, recorded_by_name, recorded_by_role)
                VALUES (:auditLogId, 'REQUEST', :note, :subjectId, :subjectName,
                        :recorderId, :recorderName, :recorderRole)
                RETURNING id
                """)
                .param("auditLogId", auditLogId)
                .param("note", note)
                .param("subjectId", subjectAdminId)
                .param("subjectName", subjectAdminName)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
    }

    /**
     * 요청에 답한 소명 한 건을 넣는다. 요청 하나에 소명은 하나다(고유 색인).
     *
     * @return 넣은 행의 id. 이미 소명이 있어 넣지 않았으면 비어 있다
     */
    public Optional<Long> insertExplanation(long auditLogId, long requestId, String note, Reviewer recorder) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.audit_check (audit_log_id, kind, note, request_id,
                        recorded_by_id, recorded_by_name, recorded_by_role)
                VALUES (:auditLogId, 'EXPLANATION', :note, :requestId, :recorderId, :recorderName, :recorderRole)
                ON CONFLICT (request_id) WHERE kind = 'EXPLANATION' DO NOTHING
                RETURNING id
                """)
                .param("auditLogId", auditLogId)
                .param("note", note)
                .param("requestId", requestId)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .optional();
    }

    /** 한 감사 기록의 확인 이력(적은 순서). */
    public List<AuditCheckEntry> history(long auditLogId) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.audit_check c
                 WHERE c.audit_log_id = :auditLogId
                 ORDER BY c.id
                """.formatted(COLUMNS))
                .param("auditLogId", auditLogId)
                .query(AuditCheckRepository::mapEntry)
                .list();
    }

    /** 이력의 행 하나. */
    public Optional<AuditCheckEntry> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl_audit.audit_check c WHERE c.id = :id")
                .param("id", id)
                .query(AuditCheckRepository::mapEntry)
                .optional();
    }

    /** 기록마다의 확인 상태(가장 최근 판단, 확인 결과 수, 답을 받지 못한 요청 수). 아무것도 없는 기록은 결과에 없다. */
    public Map<Long, AuditCheckSummary> summaries(Collection<Long> auditLogIds) {
        Map<Long, AuditCheckSummary> summaries = new HashMap<>();
        if (auditLogIds.isEmpty()) {
            return summaries;
        }
        List<Map.Entry<Long, AuditCheckSummary>> rows = jdbcClient.sql("""
                SELECT c.audit_log_id,
                       (SELECT r.verdict FROM kasl_audit.audit_check r
                         WHERE r.audit_log_id = c.audit_log_id AND r.kind = 'RESULT' ORDER BY r.id DESC LIMIT 1)
                           AS verdict,
                       count(*) FILTER (WHERE c.kind = 'RESULT') AS results,
                       count(*) FILTER (WHERE c.kind = 'REQUEST' AND NOT EXISTS (
                           SELECT 1 FROM kasl_audit.audit_check e WHERE e.kind = 'EXPLANATION'
                              AND e.request_id = c.id)) AS open_requests
                  FROM kasl_audit.audit_check c
                 WHERE c.audit_log_id = ANY(CAST(:ids AS bigint[]))
                 GROUP BY c.audit_log_id
                """)
                .param("ids", auditLogIds.toArray(Long[]::new))
                .query((result, rowNumber) -> {
                    String verdict = result.getString("verdict");
                    return Map.entry(result.getLong("audit_log_id"), new AuditCheckSummary(
                            verdict == null ? null : AuditCheckVerdict.valueOf(verdict), result.getInt("results"),
                            result.getInt("open_requests")));
                })
                .list();
        for (Map.Entry<Long, AuditCheckSummary> row : rows) {
            summaries.put(row.getKey(), row.getValue());
        }
        return summaries;
    }

    /** 그 관리자가 받은 요청 가운데 아직 답하지 않은 것의 수. */
    public int countOpenRequests(long adminId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl_audit.audit_check c
                 WHERE c.kind = 'REQUEST' AND c.subject_admin_id = :adminId
                   AND NOT EXISTS (SELECT 1 FROM kasl_audit.audit_check e
                                    WHERE e.kind = 'EXPLANATION' AND e.request_id = c.id)
                """)
                .param("adminId", adminId)
                .query(Integer.class)
                .single();
    }

    /**
     * 그 관리자가 받은 요청(답하지 않은 것 먼저, 그다음 최근 것부터)과 요청한 감사 기록의 시각·작업·대상, 적은 소명. 감사 기록이 파기됐으면 기록의 값은 비어 있다.
     */
    public List<ExplanationRequestRow> requestsFor(long adminId, int limit) {
        return jdbcClient.sql("""
                SELECT c.id, c.recorded_at, c.recorded_by_name, c.note, c.audit_log_id,
                       l.occurred_at, l.action, l.target_type, l.target_id, l.target_label,
                       e.recorded_at AS answered_at, e.note AS explanation
                  FROM kasl_audit.audit_check c
                  LEFT JOIN kasl_audit.audit_log l ON l.id = c.audit_log_id
                  LEFT JOIN kasl_audit.audit_check e ON e.kind = 'EXPLANATION' AND e.request_id = c.id
                 WHERE c.kind = 'REQUEST' AND c.subject_admin_id = :adminId
                 ORDER BY (e.id IS NULL) DESC, c.id DESC
                 LIMIT :limit
                """)
                .param("adminId", adminId)
                .param("limit", limit)
                .query((result, rowNumber) -> new ExplanationRequestRow(result.getLong("id"),
                        time(result, "recorded_at"), result.getString("recorded_by_name"), result.getString("note"),
                        result.getLong("audit_log_id"), nullableTime(result, "occurred_at"), result.getString("action"),
                        result.getString("target_type"), result.getString("target_id"),
                        result.getString("target_label"), nullableTime(result, "answered_at"),
                        result.getString("explanation")))
                .list();
    }

    /**
     * 점검 기록 내보내기의 행: 기간 안에 적은 확인 결과·요청·소명과 그 감사 기록의 시각·작업·행위자. 행위자가 관리자면 지금 표시 이름이다(로그인 아이디는 담지 않는다).
     */
    public List<AuditCheckExportRow> between(Instant from, Instant to) {
        return jdbcClient.sql("""
                SELECT c.id, c.recorded_at, c.audit_log_id, c.kind, c.verdict, c.note, c.follow_ups,
                       c.follow_up_other, c.subject_admin_name, c.recorded_by_name, c.recorded_by_role,
                       l.occurred_at, l.action, l.actor_type, l.actor_id, u.display_name AS actor_display_name
                  FROM kasl_audit.audit_check c
                  LEFT JOIN kasl_audit.audit_log l ON l.id = c.audit_log_id
                  LEFT JOIN kasl.admin_user u ON l.actor_type = 'ADMIN' AND u.id = l.actor_id
                 WHERE c.recorded_at >= :from AND c.recorded_at < :to
                 ORDER BY c.id
                """)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query((result, rowNumber) -> {
                    long actorId = result.getLong("actor_id");
                    boolean actorIdNull = result.wasNull();
                    String verdict = result.getString("verdict");
                    return new AuditCheckExportRow(time(result, "recorded_at"), result.getLong("audit_log_id"),
                            AuditCheckKind.valueOf(result.getString("kind")),
                            verdict == null ? null : AuditCheckVerdict.valueOf(verdict), result.getString("note"),
                            followUps(result.getArray("follow_ups")), result.getString("follow_up_other"),
                            result.getString("subject_admin_name"), result.getString("recorded_by_name"),
                            result.getString("recorded_by_role"), nullableTime(result, "occurred_at"),
                            result.getString("action"), result.getString("actor_type"),
                            actorIdNull ? null : actorId, result.getString("actor_display_name"));
                })
                .list();
    }

    private static AuditCheckEntry mapEntry(ResultSet result, int rowNumber) throws SQLException {
        String verdict = result.getString("verdict");
        long requestId = result.getLong("request_id");
        boolean requestNull = result.wasNull();
        long subjectId = result.getLong("subject_admin_id");
        boolean subjectNull = result.wasNull();
        return new AuditCheckEntry(result.getLong("id"), time(result, "recorded_at"), result.getLong("audit_log_id"),
                AuditCheckKind.valueOf(result.getString("kind")),
                verdict == null ? null : AuditCheckVerdict.valueOf(verdict), result.getString("note"),
                followUps(result.getArray("follow_ups")), result.getString("follow_up_other"),
                requestNull ? null : requestId, subjectNull ? null : subjectId, result.getString("subject_admin_name"),
                result.getLong("recorded_by_id"), result.getString("recorded_by_name"),
                result.getString("recorded_by_role"), nullableTime(result, "answered_at"));
    }

    private static List<AuditCheckFollowUp> followUps(@Nullable Array array) throws SQLException {
        List<AuditCheckFollowUp> values = new ArrayList<>();
        if (array == null) {
            return values;
        }
        for (Object value : (Object[]) array.getArray()) {
            values.add(AuditCheckFollowUp.valueOf(String.valueOf(value)));
        }
        return values;
    }

    private static Instant time(ResultSet result, String column) throws SQLException {
        return result.getTimestamp(column)
                .toInstant();
    }

    private static @Nullable Instant nullableTime(ResultSet result, String column) throws SQLException {
        Timestamp value = result.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }
}
