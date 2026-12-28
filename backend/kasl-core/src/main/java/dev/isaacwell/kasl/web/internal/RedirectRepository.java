package dev.isaacwell.kasl.web.internal;

import dev.isaacwell.kasl.web.RedirectRule;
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
 * 옛 주소 리다이렉트 테이블({@code kasl.redirect})의 접근.
 */
public class RedirectRepository {

    private static final String COLUMNS = "id, old_path, new_path, prefix, source, note, created_by, created_at";

    private static final String SEARCH = """
             WHERE (:pattern = '' OR old_path ILIKE :pattern ESCAPE '\\' OR new_path ILIKE :pattern ESCAPE '\\'
                    OR note ILIKE :pattern ESCAPE '\\')
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public RedirectRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 규칙을 넣는다. 같은 옛 경로의 규칙이 있으면 그 규칙을 새 값으로 바꾼다. */
    public long upsert(String oldPath, String newPath, boolean prefix, String source, @Nullable String note,
            @Nullable Long createdBy, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO kasl.redirect (old_path, new_path, prefix, source, note, created_by, created_at)
                VALUES (:oldPath, :newPath, :prefix, :source, :note, :createdBy, :now)
                ON CONFLICT (old_path) DO UPDATE
                   SET new_path = EXCLUDED.new_path, prefix = EXCLUDED.prefix, source = EXCLUDED.source,
                       note = EXCLUDED.note, created_by = EXCLUDED.created_by, created_at = EXCLUDED.created_at
                RETURNING id
                """)
                .param("oldPath", oldPath)
                .param("newPath", newPath)
                .param("prefix", prefix)
                .param("source", source)
                .param("note", note, Types.VARCHAR)
                .param("createdBy", createdBy, Types.BIGINT)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    public Optional<RedirectRule> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.redirect WHERE id = :id")
                .param("id", id)
                .query(RedirectRepository::map)
                .optional();
    }

    public Optional<RedirectRule> findByOldPath(String oldPath) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.redirect WHERE old_path = :oldPath")
                .param("oldPath", oldPath)
                .query(RedirectRepository::map)
                .optional();
    }

    /** 모든 규칙. */
    public List<RedirectRule> findAll() {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM kasl.redirect ORDER BY id")
                .query(RedirectRepository::map)
                .list();
    }

    /**
     * 목록 화면의 한 쪽. 최근에 넣은 것부터.
     *
     * @param pattern
     *            옛 경로·새 경로·메모에서 찾을 {@code LIKE} 패턴. 빈 글자면 전부
     */
    public List<RedirectRule> list(String pattern, long offset, int limit) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM kasl.redirect
                        %s
                         ORDER BY id DESC
                         LIMIT :limit OFFSET :offset
                        """.formatted(COLUMNS, SEARCH))
                .param("pattern", pattern)
                .param("limit", limit)
                .param("offset", offset)
                .query(RedirectRepository::map)
                .list();
    }

    public long count(String pattern) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.redirect" + SEARCH)
                .param("pattern", pattern)
                .query(Long.class)
                .single();
    }

    public int delete(long id) {
        return jdbcClient.sql("DELETE FROM kasl.redirect WHERE id = :id")
                .param("id", id)
                .update();
    }

    public int deleteByOldPath(String oldPath) {
        return jdbcClient.sql("DELETE FROM kasl.redirect WHERE old_path = :oldPath")
                .param("oldPath", oldPath)
                .update();
    }

    /** 똑같은 주소만 보내는 규칙 가운데 {@code from}을 가리키던 것을 {@code to}로 고친다. */
    public int retargetExact(String from, String to) {
        return jdbcClient.sql("""
                UPDATE kasl.redirect SET new_path = :to
                 WHERE new_path = :from AND NOT prefix AND old_path <> :to
                """)
                .param("from", from)
                .param("to", to)
                .update();
    }

    /**
     * {@code from}이나 그 아래를 가리키던 규칙을 {@code to} 아래의 같은 뒷부분으로 고친다. {@code to}가 첫 화면({@code /})이어도 빗금이 겹치지 않게 잇는다.
     *
     * @param self
     *            거짓이면 {@code from} 그 자체를 가리키던 규칙은 두고 그 아래만 고친다
     */
    public int retargetUnder(String from, String to, boolean self) {
        return jdbcClient.sql("""
                UPDATE kasl.redirect SET new_path = '/' || ltrim(:to || substr(new_path, :length + 1), '/')
                 WHERE ((:self AND new_path = :from) OR left(new_path, :length + 1) = :from || '/')
                   AND old_path <> '/' || ltrim(:to || substr(new_path, :length + 1), '/')
                """)
                .param("from", from)
                .param("to", to)
                .param("self", self)
                .param("length", from.length())
                .update();
    }

    /**
     * 자기 자신으로 보내게 될 규칙(고치면 옛 경로와 새 경로가 같아지는 것)을 지운다.
     *
     * @param self
     *            {@link #retargetUnder}와 같다({@code under}일 때만 뜻이 있다)
     */
    public int deleteWouldLoop(String from, String to, boolean under, boolean self) {
        if (!under) {
            return jdbcClient.sql("DELETE FROM kasl.redirect WHERE new_path = :from AND NOT prefix AND old_path = :to")
                    .param("from", from)
                    .param("to", to)
                    .update();
        }
        return jdbcClient.sql("""
                DELETE FROM kasl.redirect
                 WHERE ((:self AND new_path = :from) OR left(new_path, :length + 1) = :from || '/')
                   AND old_path = '/' || ltrim(:to || substr(new_path, :length + 1), '/')
                """)
                .param("from", from)
                .param("to", to)
                .param("self", self)
                .param("length", from.length())
                .update();
    }

    private static RedirectRule map(ResultSet result, int rowNumber) throws SQLException {
        long createdBy = result.getLong("created_by");
        Long createdByOrNull = result.wasNull() ? null : createdBy;
        return new RedirectRule(result.getLong("id"), String.valueOf(result.getString("old_path")),
                String.valueOf(result.getString("new_path")), result.getBoolean("prefix"),
                String.valueOf(result.getString("source")), result.getString("note"), createdByOrNull,
                result.getTimestamp("created_at")
                        .toInstant());
    }
}
