package dev.isaacwell.kasl.settings.internal;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 설정 저장소의 행 ({@code kasl.setting}). 키 등록, 검증, 캐시, 감사는 {@code Settings}가 한다.
 */
public class SettingRepository {

    /**
     * 저장된 값 한 칸.
     *
     * @param key
     *            키 이름
     * @param locale
     *            언어 코드. 언어별 값이 아니면 빈 글
     * @param json
     *            값(JSON 글)
     * @param version
     *            버전(바꿀 때마다 1씩 는다)
     * @param updatedAt
     *            바꾼 때
     * @param updatedBy
     *            바꾼 관리자 id. 관리자가 아니었으면 {@code null}
     */
    public record Row(String key, String locale, String json, long version, Instant updatedAt,
            @Nullable Long updatedBy) {
    }

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public SettingRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 저장된 값 전부. */
    public List<Row> findAll() {
        List<Row> rows = new ArrayList<>();
        jdbcClient.sql("SELECT key, locale, value::text AS value, version, updated_at, updated_by FROM kasl.setting")
                .query(result -> {
                    rows.add(mapRow(result));
                });
        return rows;
    }

    /** 한 칸을 행 잠금과 함께 읽는다. 트랜잭션 안에서 부른다. */
    public Optional<Row> lock(String key, String locale) {
        return jdbcClient.sql("""
                SELECT key, locale, value::text AS value, version, updated_at, updated_by
                  FROM kasl.setting
                 WHERE key = :key AND locale = :locale
                   FOR UPDATE
                """)
                .param("key", key)
                .param("locale", locale)
                .query((result, rowNumber) -> mapRow(result))
                .optional();
    }

    /** 한 칸을 넣거나 바꾸고 버전을 올린다. */
    public void upsert(String key, String locale, String json, @Nullable Long updatedBy, Instant updatedAt) {
        jdbcClient.sql("""
                INSERT INTO kasl.setting (key, locale, value, updated_by, updated_at, version)
                VALUES (:key, :locale, CAST(:value AS jsonb), :updatedBy, :updatedAt, 1)
                ON CONFLICT (key, locale) DO UPDATE
                   SET value = EXCLUDED.value, updated_by = EXCLUDED.updated_by,
                       updated_at = EXCLUDED.updated_at, version = kasl.setting.version + 1
                """)
                .param("key", key)
                .param("locale", locale)
                .param("value", json)
                .param("updatedBy", updatedBy, Types.BIGINT)
                .param("updatedAt", Timestamp.from(updatedAt))
                .update();
    }

    /** 한 칸을 지운다. */
    public void delete(String key, String locale) {
        jdbcClient.sql("DELETE FROM kasl.setting WHERE key = :key AND locale = :locale")
                .param("key", key)
                .param("locale", locale)
                .update();
    }

    private static Row mapRow(ResultSet result) throws SQLException {
        long updatedBy = result.getLong("updated_by");
        boolean updatedByNull = result.wasNull();
        return new Row(result.getString("key"), result.getString("locale"), result.getString("value"),
                result.getLong("version"), result.getTimestamp("updated_at")
                        .toInstant(),
                updatedByNull ? null : updatedBy);
    }
}
