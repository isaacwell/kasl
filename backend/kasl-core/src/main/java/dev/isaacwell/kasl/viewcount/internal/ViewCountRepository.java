package dev.isaacwell.kasl.viewcount.internal;

import dev.isaacwell.kasl.files.Owner;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 글별 조회수 저장소 ({@code kasl.view_count}). 중복 판단과 모으기는 {@code ViewCounts}가 한다.
 */
public class ViewCountRepository {

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 접근
     */
    public ViewCountRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 그 글의 저장된 조회수. 없으면 0. */
    public long count(Owner owner) {
        return jdbcClient.sql("SELECT count FROM kasl.view_count WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .query(Long.class)
                .optional()
                .orElse(0L);
    }

    /**
     * 여러 글의 저장된 조회수를 {@code counts}에 넣는다. 저장된 행이 없는 글은 건드리지 않는다.
     *
     * @param ids
     *            비어 있지 않은 글의 id들
     */
    public void putCounts(String ownerType, Collection<Long> ids, Map<Long, Long> counts) {
        jdbcClient.sql("SELECT owner_id, count FROM kasl.view_count WHERE owner_type = :type AND owner_id IN (:ids)")
                .param("type", ownerType)
                .param("ids", List.copyOf(ids))
                .query((result, rowNumber) -> counts.put(result.getLong(1), result.getLong(2)))
                .list();
    }

    /** 그 글의 조회수에 더한다. 행이 없으면 만든다. */
    public void add(Owner owner, long count) {
        jdbcClient.sql("""
                INSERT INTO kasl.view_count (owner_type, owner_id, count)
                VALUES (:type, :id, :count)
                ON CONFLICT (owner_type, owner_id)
                DO UPDATE SET count = kasl.view_count.count + EXCLUDED.count
                """)
                .param("type", owner.type())
                .param("id", owner.id())
                .param("count", count)
                .update();
    }

    /** 그 글의 조회수 행을 지운다. */
    public void delete(Owner owner) {
        jdbcClient.sql("DELETE FROM kasl.view_count WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .update();
    }
}
