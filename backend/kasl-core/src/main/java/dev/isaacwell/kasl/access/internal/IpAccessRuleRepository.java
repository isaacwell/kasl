package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * IP 규칙 테이블({@code kasl.ip_access_rule})의 접근.
 */
public class IpAccessRuleRepository {

    private static final String COLUMNS = "id, kind, cidr, scope, expires_at, reason, created_by, created_at";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public IpAccessRuleRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    public long insert(IpRuleKind kind, String cidr, IpRuleScope scope, @Nullable Instant expiresAt, String reason,
            @Nullable Long createdBy, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.ip_access_rule (kind, cidr, scope, expires_at, reason, created_by, created_at)
                VALUES (:kind, :cidr, :scope, :expiresAt, :reason, :createdBy, :now)
                RETURNING id
                """)
                .param("kind", kind.name())
                .param("cidr", cidr)
                .param("scope", scope.name())
                .param("expiresAt", expiresAt == null ? null : Timestamp.from(expiresAt), Types.TIMESTAMP)
                .param("reason", reason)
                .param("createdBy", createdBy, Types.BIGINT)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    public Optional<IpAccessRule> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.ip_access_rule WHERE id = :id")
                .param("id", id)
                .query(IpAccessRuleRepository::map)
                .optional();
    }

    public Optional<IpAccessRule> find(IpRuleKind kind, String cidr) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.ip_access_rule WHERE kind = :kind AND cidr = :cidr")
                .param("kind", kind.name())
                .param("cidr", cidr)
                .query(IpAccessRuleRepository::map)
                .optional();
    }

    /** 모든 규칙(만료된 것 포함). 종류, id 순. */
    public List<IpAccessRule> findAll() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.ip_access_rule ORDER BY kind, id")
                .query(IpAccessRuleRepository::map)
                .list();
    }

    /** 그 시각에 적용 중인 규칙. */
    public List<IpAccessRule> findActive(Instant now) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM kasl.ip_access_rule
                         WHERE expires_at IS NULL OR expires_at > :now
                         ORDER BY id
                        """.formatted(COLUMNS))
                .param("now", Timestamp.from(now))
                .query(IpAccessRuleRepository::map)
                .list();
    }

    /** 목록 화면의 한 쪽. 최근에 넣은 것부터. */
    public List<IpAccessRule> list(@Nullable IpRuleKind kind, boolean includeExpired, Instant now, long offset,
            int limit) {
        SqlFragment where = where(includeExpired);
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM kasl.ip_access_rule
                        %s
                         ORDER BY id DESC
                         LIMIT :limit OFFSET :offset
                        """.formatted(COLUMNS, where.sql()))
                .param("kind", kind == null ? "" : kind.name())
                .param("now", Timestamp.from(now))
                .param("limit", limit)
                .param("offset", offset)
                .query(IpAccessRuleRepository::map)
                .list();
    }

    public long count(@Nullable IpRuleKind kind, boolean includeExpired, Instant now) {
        SqlFragment where = where(includeExpired);
        return jdbcClient.sql("SELECT count(*) FROM kasl.ip_access_rule" + where.sql())
                .param("kind", kind == null ? "" : kind.name())
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    public int delete(long id) {
        return jdbcClient.sql("DELETE FROM kasl.ip_access_rule WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 그 시각에 이미 만료된 규칙을 지운다. 만료일이 없는 규칙은 지우지 않는다. */
    public int deleteExpired(Instant now) {
        return jdbcClient.sql("DELETE FROM kasl.ip_access_rule WHERE expires_at <= :now")
                .param("now", Timestamp.from(now))
                .update();
    }

    private static SqlFragment where(boolean includeExpired) {
        // 쓰지 않는 자리 값이 남지 않게 두 조건을 항상 넣는다.
        return includeExpired
                ? SqlFragment.of(" WHERE (:kind = '' OR kind = :kind) AND (TRUE OR expires_at > :now)")
                : SqlFragment.of(" WHERE (:kind = '' OR kind = :kind) AND (expires_at IS NULL OR expires_at > :now)");
    }

    private static IpAccessRule map(ResultSet result, int rowNumber) throws SQLException {
        long createdBy = result.getLong("created_by");
        Long createdByOrNull = result.wasNull() ? null : createdBy;
        Timestamp expiresAt = result.getTimestamp("expires_at");
        return new IpAccessRule(result.getLong("id"), IpRuleKind.valueOf(result.getString("kind")),
                String.valueOf(result.getString("cidr")), IpRuleScope.valueOf(result.getString("scope")),
                expiresAt == null ? null : expiresAt.toInstant(), String.valueOf(result.getString("reason")),
                createdByOrNull, result.getTimestamp("created_at")
                        .toInstant());
    }
}
