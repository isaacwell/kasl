package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.ContentPurgeCause;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 영구 삭제가 요청됐지만 남겨 둔 글의 표({@code kasl.content_purge_hold})를 다루는 곳.
 */
public class ContentPurgeHoldStore {

    private final JdbcClient jdbcClient;

    public ContentPurgeHoldStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 남겨 둔 글로 적는다. 이미 적혀 있으면 그대로 두되, 본인의 삭제이면 까닭을 본인의 삭제로 바꾼다.
     *
     * @return 새로 적었으면 참
     */
    public boolean insert(Owner owner, ContentPurgeCause cause, Instant now) {
        boolean inserted = jdbcClient.sql("""
                INSERT INTO kasl.content_purge_hold (owner_type, owner_id, held_at, cause)
                VALUES (:type, :id, :now, :cause)
                ON CONFLICT (owner_type, owner_id) DO NOTHING
                """)
                .param("type", owner.type())
                .param("id", owner.id())
                .param("now", Timestamp.from(now))
                .param("cause", cause.name())
                .update() == 1;
        if (!inserted && cause.byAuthor()) {
            jdbcClient.sql("""
                    UPDATE kasl.content_purge_hold SET cause = :cause
                     WHERE owner_type = :type AND owner_id = :id AND cause <> :cause
                    """)
                    .param("cause", cause.name())
                    .param("type", owner.type())
                    .param("id", owner.id())
                    .update();
        }
        return inserted;
    }

    /**
     * 그 글의 행을 잠근다.
     *
     * @return 남겨 둔 글이면 적어 둔 까닭, 아니면 비어 있다
     */
    public Optional<ContentPurgeCause> lock(Owner owner) {
        return jdbcClient.sql("""
                SELECT cause FROM kasl.content_purge_hold
                 WHERE owner_type = :type AND owner_id = :id FOR UPDATE
                """)
                .param("type", owner.type())
                .param("id", owner.id())
                .query((result, rowNumber) -> ContentPurgeCause.valueOf(String.valueOf(result.getString(1))))
                .optional();
    }

    public void delete(Owner owner) {
        jdbcClient.sql("DELETE FROM kasl.content_purge_hold WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .update();
    }

    /** 남겨 둔 글 전부. 오래 남은 것부터. */
    public List<Owner> all() {
        return jdbcClient.sql("""
                SELECT owner_type, owner_id FROM kasl.content_purge_hold ORDER BY held_at, owner_type, owner_id
                """)
                .query((result, rowNumber) -> Owner.of(String.valueOf(result.getString(1)), result.getLong(2)))
                .list();
    }

    /** 그 종류에서 남겨 둔 글의 id와 보존을 시작한 시각. */
    public Map<Long, Instant> heldOf(String type) {
        Map<Long, Instant> held = new LinkedHashMap<>();
        jdbcClient.sql("SELECT owner_id, held_at FROM kasl.content_purge_hold WHERE owner_type = :type")
                .param("type", type)
                .query((result, rowNumber) -> held.put(result.getLong(1), result.getTimestamp(2)
                        .toInstant()))
                .list();
        return held;
    }

    /** 보존을 시작한 시각. 남겨 둔 글이 아니면 비어 있다. */
    public Optional<Instant> heldSince(Owner owner) {
        return jdbcClient.sql("""
                SELECT held_at FROM kasl.content_purge_hold WHERE owner_type = :type AND owner_id = :id
                """)
                .param("type", owner.type())
                .param("id", owner.id())
                .query((result, rowNumber) -> result.getTimestamp(1)
                        .toInstant())
                .optional();
    }
}
