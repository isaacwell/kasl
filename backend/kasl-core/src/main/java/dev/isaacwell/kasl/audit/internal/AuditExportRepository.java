package dev.isaacwell.kasl.audit.internal;

import dev.isaacwell.kasl.core.internal.Json;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 감사 로그 내보내기의 행 읽기 ({@code kasl_audit.audit_log}). 파일 쓰기는 {@code AuditExporter}가 한다.
 */
public class AuditExportRepository {

    private static final String ROWS_SQL = """
            SELECT l.id, l.occurred_at, l.actor_type, l.actor_id, l.actor_name, l.channel, l.action, l.target_type,
                   l.target_id, l.target_label, l.subject_ref, l.detail::text AS detail, host(l.ip) AS ip,
                   l.user_agent
              FROM kasl_audit.audit_log l
             WHERE l.id BETWEEN :fromId AND :toId
             ORDER BY l.id
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public AuditExportRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * id 범위의 기록을 id 순서로 한 행씩 넘긴다. 행은 내보내기 파일의 한 줄(열 이름이 키, {@code detail}은 읽은 JSON)이다.
     *
     * @param line
     *            행마다 부른다. 던진 실행 시간 예외는 그대로 전해진다
     */
    public void forEachRow(long fromId, long toId, Consumer<Map<String, @Nullable Object>> line) {
        jdbcClient.sql(ROWS_SQL)
                .param("fromId", fromId)
                .param("toId", toId)
                .query(result -> {
                    Map<String, @Nullable Object> row = new LinkedHashMap<>();
                    row.put("id", result.getLong("id"));
                    row.put("occurred_at", result.getObject("occurred_at", OffsetDateTime.class)
                            .toInstant()
                            .toString());
                    row.put("actor_type", result.getString("actor_type"));
                    long actorId = result.getLong("actor_id");
                    row.put("actor_id", result.wasNull() ? null : actorId);
                    row.put("actor_name", result.getString("actor_name"));
                    row.put("channel", result.getString("channel"));
                    row.put("action", result.getString("action"));
                    row.put("target_type", result.getString("target_type"));
                    row.put("target_id", result.getString("target_id"));
                    row.put("target_label", result.getString("target_label"));
                    row.put("subject_ref", result.getString("subject_ref"));
                    String detail = result.getString("detail");
                    row.put("detail", detail == null ? null : Json.read(detail));
                    row.put("ip", result.getString("ip"));
                    row.put("user_agent", result.getString("user_agent"));
                    line.accept(row);
                });
    }
}
