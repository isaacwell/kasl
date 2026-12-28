package dev.isaacwell.kasl.accessibility.internal;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 인증마크 정보의 저장소 ({@code kasl.accessibility_mark}). 행은 많아야 하나다(유일 색인).
 */
public class AccessibilityMarkRepository {

    private static final String COLUMNS = "certifier, certified_on, expires_on, scope, updated_by_name, updated_at, version";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public AccessibilityMarkRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 적은 마크 정보. */
    public Optional<Row> find() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.accessibility_mark")
                .query(AccessibilityMarkRepository::map)
                .optional();
    }

    /** 적은 마크 정보를 잠그고 읽는다. */
    public Optional<Row> lock() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.accessibility_mark FOR UPDATE")
                .query(AccessibilityMarkRepository::map)
                .optional();
    }

    /** 새로 적는다. 이미 있으면 유일 색인이 거부한다. */
    public void insert(Values values, @Nullable Long updatedBy, String updatedByName, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.accessibility_mark
                       (certifier, certified_on, expires_on, scope, updated_by, updated_by_name, updated_at)
                VALUES (:certifier, :certifiedOn, :expiresOn, :scope, :updatedBy, :updatedByName, :now)
                """)
                .param("certifier", values.certifier())
                .param("certifiedOn", Date.valueOf(values.certifiedOn()))
                .param("expiresOn", Date.valueOf(values.expiresOn()))
                .param("scope", values.scope())
                .param("updatedBy", updatedBy, Types.BIGINT)
                .param("updatedByName", updatedByName)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 고친다. 버전이 맞지 않으면 0을 돌려준다. */
    public int update(Values values, @Nullable Long updatedBy, String updatedByName, Instant now, long version) {
        return jdbcClient.sql("""
                UPDATE kasl.accessibility_mark
                   SET certifier = :certifier, certified_on = :certifiedOn, expires_on = :expiresOn, scope = :scope,
                       updated_by = :updatedBy, updated_by_name = :updatedByName, updated_at = :now,
                       version = version + 1
                 WHERE version = :version
                """)
                .param("certifier", values.certifier())
                .param("certifiedOn", Date.valueOf(values.certifiedOn()))
                .param("expiresOn", Date.valueOf(values.expiresOn()))
                .param("scope", values.scope())
                .param("updatedBy", updatedBy, Types.BIGINT)
                .param("updatedByName", updatedByName)
                .param("now", Timestamp.from(now))
                .param("version", version)
                .update();
    }

    /** 지운다. 지운 행의 수를 돌려준다. */
    public int delete() {
        return jdbcClient.sql("DELETE FROM kasl.accessibility_mark")
                .update();
    }

    private static Row map(ResultSet result, int rowNumber) throws SQLException {
        Values values = new Values(result.getString("certifier"), result.getDate("certified_on")
                .toLocalDate(),
                result.getDate("expires_on")
                        .toLocalDate(),
                result.getString("scope"));
        return new Row(values, result.getString("updated_by_name"), result.getTimestamp("updated_at")
                .toInstant(), result.getLong("version"));
    }

    /**
     * 적는 값.
     *
     * @param certifier
     *            인증기관
     * @param certifiedOn
     *            인증일
     * @param expiresOn
     *            만료일
     * @param scope
     *            인증 범위
     */
    public record Values(String certifier, LocalDate certifiedOn, LocalDate expiresOn, String scope) {
    }

    /**
     * 저장한 행.
     *
     * @param values
     *            적은 값
     * @param updatedByName
     *            적은 관리자
     * @param updatedAt
     *            적은 시각
     * @param version
     *            버전
     */
    public record Row(Values values, String updatedByName, Instant updatedAt, long version) {
    }
}
