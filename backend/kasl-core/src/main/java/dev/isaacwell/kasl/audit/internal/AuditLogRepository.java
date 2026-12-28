package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditActorType;
import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.audit.AuditCheckVerdict;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.db.SqlFragment;
import com.google.errorprone.annotations.CompileTimeConstant;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;

/**
 * 감사 로그 저장소 ({@code kasl_audit.audit_log}). {@code app} 계정은 열을 지정한 INSERT와 SELECT만 할 수 있다. 기록할 값을 정하는 일과 트랜잭션은
 * {@code AuditLog}가 한다.
 */
public class AuditLogRepository {

    private static final String INSERT_SQL = """
            INSERT INTO kasl_audit.audit_log (actor_type, actor_id, actor_name, channel, action, target_type,
                                              target_id, target_label, subject_ref, detail, ip, user_agent)
            VALUES (:actorType, :actorId, :actorName, :channel, :action, :targetType,
                    :targetId, :targetLabel, :subjectRef, CAST(:detail AS jsonb), CAST(:ip AS inet), :userAgent)
            RETURNING id
            """;

    /**
     * 정보주체 조건과 늘 함께 넣는다. 정보주체 인덱스는 {@code subject_ref IS NOT NULL}인 행만 담는데, {@code string_to_array}는 NULL을 받아도 되는 함수라
     * PostgreSQL이 배열 조건만으로는 이 조건을 끌어내지 못해 인덱스를 쓰지 않는다.
     */
    private static final SqlFragment HAS_SUBJECT = SqlFragment.of("l.subject_ref IS NOT NULL");

    private static final String SELECT_COLUMNS = """
            SELECT l.id, l.occurred_at, l.actor_type, l.actor_id, l.actor_name, l.channel, l.action, l.target_type,
                   l.target_id, l.target_label, l.subject_ref, l.detail::text AS detail, host(l.ip) AS ip,
                   l.user_agent
              FROM kasl_audit.audit_log l
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public AuditLogRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 기록 한 행을 넣는다. 호출한 쪽의 트랜잭션에 들어간다.
     *
     * @param detail
     *            JSON 객체 글. 없으면 {@code null}
     * @return 기록의 id
     */
    public long insert(AuditEntry entry, AuditActor actor, AuditChannel channel, @Nullable String detail,
            @Nullable String ip, @Nullable String userAgent) {
        return jdbcClient.sql(INSERT_SQL)
                .param("actorType", actor.type()
                        .name())
                .param("actorId", actor.id(), Types.BIGINT)
                .param("actorName", actor.name(), Types.VARCHAR)
                .param("channel", channel.name())
                .param("action", entry.action()
                        .code())
                .param("targetType", entry.targetType(), Types.VARCHAR)
                .param("targetId", entry.targetId(), Types.VARCHAR)
                .param("targetLabel", entry.targetLabel(), Types.VARCHAR)
                .param("subjectRef", entry.subjectRef(), Types.VARCHAR)
                .param("detail", detail, Types.VARCHAR)
                .param("ip", ip, Types.VARCHAR)
                .param("userAgent", userAgent, Types.VARCHAR)
                .query(Long.class)
                .single();
    }

    /**
     * 조건에 맞는 기록을 최신 순(id 내림차순)으로 한 쪽 읽는다. {@code pageable}의 정렬은 무시한다.
     */
    public Page<AuditRecord> find(AuditLogQuery query, Pageable pageable) {
        Map<String, Object> params = new LinkedHashMap<>();
        SqlFragment where = where(query, params);
        long total = bind(jdbcClient.sql("SELECT count(*) FROM kasl_audit.audit_log l" + where.sql()), params)
                .query(Long.class)
                .single();
        if (total == 0 || pageable.isUnpaged()) {
            List<AuditRecord> all = total == 0
                    ? List.of()
                    : bind(jdbcClient.sql(SELECT_COLUMNS + where.sql() + " ORDER BY l.id DESC"), params)
                            .query(AuditLogRepository::mapRecord)
                            .list();
            return new PageImpl<>(all, pageable, total);
        }
        SqlFragment order = pageOrder(query);
        List<AuditRecord> content = bind(
                jdbcClient.sql(SELECT_COLUMNS + where.sql() + order.sql() + " LIMIT :limit OFFSET :offset"),
                params)
                .param("limit", pageable.getPageSize())
                .param("offset", pageable.getOffset())
                .query(AuditLogRepository::mapRecord)
                .list();
        return new PageImpl<>(content, pageable, total);
    }

    /**
     * 한 쪽을 읽을 때의 정렬. 정보주체로 찾으면 {@code id + 0}으로 정렬한다: PostgreSQL이 참조 하나의 기록 수를 실제보다 많게 어림해, id 인덱스로 최근 기록부터 거슬러 읽으며 거르는
     * 쪽을 고른다. 기록이 드문 사람이면 로그 전체를 읽게 된다. id 인덱스를 쓸 수 없는 식으로 정렬하면 정보주체 인덱스로 찾은 기록만 정렬한다.
     */
    private static SqlFragment pageOrder(AuditLogQuery query) {
        return query.subjectRef() != null || query.subjectRefs() != null
                ? SqlFragment.of(" ORDER BY l.id + 0 DESC")
                : SqlFragment.of(" ORDER BY l.id DESC");
    }

    /** id로 기록 하나를 읽는다. 파기됐거나 없으면 비어 있다. */
    public Optional<AuditRecord> findById(long id) {
        return jdbcClient.sql(SELECT_COLUMNS + " WHERE l.id = :id")
                .param("id", id)
                .query(AuditLogRepository::mapRecord)
                .optional();
    }

    /** 조건에 맞는 기록의 수. */
    public long count(AuditLogQuery query) {
        Map<String, Object> params = new LinkedHashMap<>();
        SqlFragment where = where(query, params);
        return bind(jdbcClient.sql("SELECT count(*) FROM kasl_audit.audit_log l" + where.sql()), params)
                .query(Long.class)
                .single();
    }

    /** 한 번이라도 나온 작업 종류 코드(이름순). {@code (action, occurred_at)} 인덱스를 값마다 한 번씩 건너뛰며 읽는다. */
    public List<String> distinctActions() {
        return distinct("action");
    }

    /** 한 번이라도 나온 대상 종류(이름순). {@code (target_type, target_id)} 인덱스를 값마다 한 번씩 건너뛰며 읽는다. */
    public List<String> distinctTargetTypes() {
        return distinct("target_type");
    }

    /** 나온 자동 처리의 이름들(이름순). */
    public List<String> distinctSystemActorNames() {
        return jdbcClient.sql("""
                SELECT DISTINCT l.actor_name FROM kasl_audit.audit_log l
                 WHERE l.actor_type = 'SYSTEM' AND l.actor_name IS NOT NULL ORDER BY l.actor_name
                """)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 열 이름은 상수만 받는다(Error Prone이 검사한다). */
    private List<String> distinct(@CompileTimeConstant String column) {
        return jdbcClient.sql("""
                WITH RECURSIVE found AS (
                    (SELECT l.%1$s AS value FROM kasl_audit.audit_log l
                      WHERE l.%1$s IS NOT NULL ORDER BY l.%1$s LIMIT 1)
                    UNION ALL
                    SELECT (SELECT l.%1$s FROM kasl_audit.audit_log l
                             WHERE l.%1$s > found.value ORDER BY l.%1$s LIMIT 1)
                      FROM found WHERE found.value IS NOT NULL
                )
                SELECT value FROM found WHERE value IS NOT NULL ORDER BY value
                """.formatted(column))
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    private static SqlFragment where(AuditLogQuery query, Map<String, Object> params) {
        List<SqlFragment> conditions = new ArrayList<>();
        if (query.from() != null) {
            conditions.add(SqlFragment.of("l.occurred_at >= :from"));
            params.put("from", Timestamp.from(query.from()));
        }
        if (query.to() != null) {
            conditions.add(SqlFragment.of("l.occurred_at < :to"));
            params.put("to", Timestamp.from(query.to()));
        }
        if (query.actorType() != null) {
            conditions.add(SqlFragment.of("l.actor_type = :actorType"));
            params.put("actorType", query.actorType()
                    .name());
        }
        if (query.actorId() != null) {
            conditions.add(SqlFragment.of("l.actor_id = :actorId"));
            params.put("actorId", query.actorId());
        }
        if (query.channel() != null) {
            conditions.add(SqlFragment.of("l.channel = :channel"));
            params.put("channel", query.channel()
                    .name());
        }
        if (!query.actions()
                .isEmpty()) {
            conditions.add(SqlFragment.of("l.action IN (:actions)"));
            params.put("actions", query.actions());
        }
        if (query.targetType() != null) {
            conditions.add(SqlFragment.of("l.target_type = :targetType"));
            params.put("targetType", query.targetType());
        }
        if (query.targetId() != null) {
            conditions.add(SqlFragment.of("l.target_id = :targetId"));
            params.put("targetId", query.targetId());
        }
        if (query.subjectRef() != null) {
            // 목록 열람은 화면에 나온 참조를 쉼표로 이어 저장한다. 그중 하나와 같으면 찾는다.
            conditions.add(HAS_SUBJECT);
            conditions.add(SqlFragment.of("string_to_array(l.subject_ref, ',') @> ARRAY[CAST(:subjectRef AS text)]"));
            params.put("subjectRef", query.subjectRef());
        }
        if (query.ip() != null) {
            conditions.add(SqlFragment.of("l.ip = CAST(:ip AS inet)"));
            params.put("ip", query.ip());
        }
        if (query.text() != null) {
            conditions.add(
                    SqlFragment.of("(l.actor_name ILIKE :text ESCAPE '\\' OR l.target_label ILIKE :text ESCAPE '\\')"));
            params.put("text", query.text());
        }
        AuditLogQuery.ActorName actorName = query.actorName();
        if (actorName != null) {
            List<SqlFragment> any = new ArrayList<>();
            any.add(SqlFragment.of("l.actor_name ILIKE :actorText ESCAPE '\\'"));
            params.put("actorText", actorName.pattern());
            if (!actorName.systemNames()
                    .isEmpty()) {
                any.add(SqlFragment.of("(l.actor_type = 'SYSTEM' AND l.actor_name IN (:actorSystemNames))"));
                params.put("actorSystemNames", actorName.systemNames());
            }
            if (!actorName.memberIds()
                    .isEmpty()) {
                any.add(SqlFragment.of("(l.actor_type = 'MEMBER' AND l.actor_id IN (:actorMemberIds))"));
                params.put("actorMemberIds", actorName.memberIds());
            }
            conditions.add(SqlFragment.of("(")
                    .append(SqlFragment.join(" OR ", any))
                    .append(")"));
        }
        AuditLogQuery.TargetName targetName = query.targetName();
        if (targetName != null) {
            List<SqlFragment> any = new ArrayList<>();
            any.add(SqlFragment.of("l.target_label ILIKE :targetText ESCAPE '\\'"));
            params.put("targetText", targetName.pattern());
            if (targetName.exactId() != null) {
                any.add(SqlFragment.of("l.target_id = :targetExactId"));
                params.put("targetExactId", targetName.exactId());
            }
            int index = 0;
            for (Map.Entry<String, List<String>> entry : targetName.idsByType()
                    .entrySet()) {
                if (entry.getValue()
                        .isEmpty()) {
                    continue;
                }
                any.add(SqlFragment.of("(l.target_type = ")
                        .append(SqlFragment.parameter("targetNameType" + index))
                        .append(" AND l.target_id IN (")
                        .append(SqlFragment.parameter("targetNameIds" + index))
                        .append("))"));
                params.put("targetNameType" + index, entry.getKey());
                params.put("targetNameIds" + index, entry.getValue());
                index++;
            }
            conditions.add(SqlFragment.of("(")
                    .append(SqlFragment.join(" OR ", any))
                    .append(")"));
        }
        List<String> subjectRefs = query.subjectRefs();
        if (subjectRefs != null) {
            if (subjectRefs.isEmpty()) {
                conditions.add(SqlFragment.of("FALSE"));
            } else {
                // 참조 가운데 하나라도 겹치면 찾는다(목록 열람은 참조를 쉼표로 이어 저장한다).
                conditions.add(HAS_SUBJECT);
                conditions.add(SqlFragment.of("string_to_array(l.subject_ref, ',') && CAST(:subjectRefs AS text[])"));
                params.put("subjectRefs", subjectRefs.toArray(String[]::new));
            }
        }
        AuditLogQuery.OffHours offHours = query.offHours();
        if (offHours != null) {
            conditions.add(offHours.sql("offHours"));
            params.putAll(offHours.params("offHours"));
        }
        // 확인 결과는 따로 쌓는 표에 있다. 판단이 바뀌면 덧붙이므로 가장 최근 것으로 거른다.
        Boolean checked = query.checked();
        if (checked != null) {
            conditions.add(checked
                    ? SqlFragment
                            .of("""
                                    EXISTS (SELECT 1 FROM kasl_audit.audit_check c WHERE c.audit_log_id = l.id AND c.kind = 'RESULT')
                                    """)
                    : SqlFragment
                            .of("""
                                    NOT EXISTS (SELECT 1 FROM kasl_audit.audit_check c WHERE c.audit_log_id = l.id AND c.kind = 'RESULT')
                                    """));
        }
        AuditCheckVerdict verdict = query.verdict();
        if (verdict != null) {
            conditions.add(SqlFragment.of("""
                    (SELECT c.verdict FROM kasl_audit.audit_check c
                      WHERE c.audit_log_id = l.id AND c.kind = 'RESULT'
                      ORDER BY c.id DESC LIMIT 1) = :verdict
                    """));
            params.put("verdict", verdict.name());
        }
        if (conditions.isEmpty()) {
            return SqlFragment.empty();
        }
        return SqlFragment.of(" WHERE ")
                .append(SqlFragment.join(" AND ", conditions));
    }

    private static StatementSpec bind(StatementSpec spec, Map<String, Object> params) {
        return spec.params(params);
    }

    private static AuditRecord mapRecord(ResultSet result, int rowNumber) throws SQLException {
        String detail = result.getString("detail");
        long actorId = result.getLong("actor_id");
        boolean actorIdNull = result.wasNull();
        return new AuditRecord(result.getLong("id"), result.getObject("occurred_at", OffsetDateTime.class)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .toInstant(), AuditActorType.valueOf(result.getString("actor_type")), actorIdNull ? null : actorId,
                result.getString("actor_name"), AuditChannel.valueOf(result.getString("channel")),
                result.getString("action"), result.getString("target_type"), result.getString("target_id"),
                result.getString("target_label"), result.getString("subject_ref"), readDetail(detail),
                result.getString("ip"), result.getString("user_agent"));
    }

    private static Map<String, @Nullable Object> readDetail(@Nullable String detail) {
        if (detail == null) {
            return Map.of();
        }
        return new LinkedHashMap<>(Json.readObject(detail));
    }
}
