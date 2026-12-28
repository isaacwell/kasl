package dev.isaacwell.kasl.tags.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.files.Owner;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.tags.TagCount;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 태그 테이블({@code kasl.content_tag})의 SQL. 공개 쪽 조회는 기능의 테이블({@link ContentType#table()})과 이어 <b>공개 글</b>(상태
 * {@code PUBLISHED}, 같은 언어, 휴지통 밖)의 태그만 본다. 테이블과 열의 이름은 {@link ContentType}이 등록할 때 형식을 검사했다.
 */
public class TagStore {

    private final JdbcClient jdbcClient;

    public TagStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 저장된 태그 한 줄. */
    public record Row(String key, String name) {
    }

    /** 글의 태그(붙인 순서). */
    public List<Row> find(Owner owner) {
        return jdbcClient.sql("""
                SELECT tag_key, name FROM kasl.content_tag
                 WHERE owner_type = :type AND owner_id = :id
                 ORDER BY position
                """)
                .param("type", owner.type())
                .param("id", owner.id())
                .query((result, rowNumber) -> new Row(result.getString(1), result.getString(2)))
                .list();
    }

    /** 여러 글의 태그. 태그가 없는 글은 빈 목록이다. */
    public Map<Long, List<String>> find(String ownerType, Collection<Long> ids) {
        Map<Long, List<String>> tags = new LinkedHashMap<>();
        for (Long id : ids) {
            tags.put(id, new ArrayList<>());
        }
        if (ids.isEmpty()) {
            return tags;
        }
        jdbcClient.sql("""
                SELECT owner_id, name FROM kasl.content_tag
                 WHERE owner_type = :type AND owner_id IN (:ids)
                 ORDER BY owner_id, position
                """)
                .param("type", ownerType)
                .param("ids", List.copyOf(ids))
                .query((result, rowNumber) -> tags.computeIfAbsent(result.getLong(1), id -> new ArrayList<>())
                        .add(result.getString(2)))
                .list();
        return tags;
    }

    /**
     * 같은 기능·언어의 다른 글에 이미 쓰인 보이는 이름(비교하는 값 → 이름). 모양이 여럿이면 글자 순으로 앞선 것이다.
     */
    public Map<String, String> existingNames(Owner owner, String locale, Collection<String> keys) {
        Map<String, String> names = new LinkedHashMap<>();
        if (keys.isEmpty()) {
            return names;
        }
        jdbcClient.sql("""
                SELECT tag_key, min(name) FROM kasl.content_tag
                 WHERE owner_type = :type AND locale = :locale AND tag_key IN (:keys) AND owner_id <> :id
                 GROUP BY tag_key
                """)
                .param("type", owner.type())
                .param("locale", locale)
                .param("keys", List.copyOf(keys))
                .param("id", owner.id())
                .query((result, rowNumber) -> names.put(result.getString(1), result.getString(2)))
                .list();
        return names;
    }

    /** 글의 태그를 통째로 바꾼다. */
    public void replace(Owner owner, String locale, List<Row> rows) {
        delete(owner);
        int position = 0;
        for (Row row : rows) {
            jdbcClient.sql("""
                    INSERT INTO kasl.content_tag (owner_type, owner_id, locale, tag_key, name, position)
                    VALUES (:type, :id, :locale, :key, :name, :position)
                    """)
                    .param("type", owner.type())
                    .param("id", owner.id())
                    .param("locale", locale)
                    .param("key", row.key())
                    .param("name", row.name())
                    .param("position", position++)
                    .update();
        }
    }

    /** 글의 태그를 모두 지운다. */
    public int delete(Owner owner) {
        return jdbcClient.sql("DELETE FROM kasl.content_tag WHERE owner_type = :type AND owner_id = :id")
                .param("type", owner.type())
                .param("id", owner.id())
                .update();
    }

    /**
     * 관리자 입력의 제안: 그 기능·언어에 쓰인 태그 중 비교하는 값에 검색어가 든 것, 많이 쓰인 것부터.
     *
     * @param pattern
     *            {@code SearchPattern.contains}가 만든 LIKE 패턴(소문자). 없으면 전부
     */
    public List<String> suggest(String ownerType, String locale, Optional<String> pattern, int limit) {
        return jdbcClient.sql("""
                SELECT min(name) AS name
                  FROM kasl.content_tag
                 WHERE owner_type = :type AND locale = :locale %s
                 GROUP BY tag_key
                 ORDER BY count(*) DESC, min(name)
                 LIMIT :limit
                """.formatted(pattern.isPresent() ? "AND tag_key LIKE :pattern ESCAPE '\\'" : ""))
                .param("type", ownerType)
                .param("locale", locale)
                .param("pattern", pattern.orElse(""))
                .param("limit", limit)
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
    }

    /** 그 언어의 공개 글에 붙은 태그와 글 수. 많이 쓰인 것부터, 같으면 이름 순. */
    public List<TagCount> publicTags(ContentType<?> type, String locale, int limit) {
        SqlFragment filter = publicFilter(type);
        return jdbcClient.sql("""
                SELECT min(t.name) AS name, count(*) AS count
                  FROM kasl.content_tag t
                  JOIN %s p ON p.id = t.owner_id
                 WHERE %s
                 GROUP BY t.tag_key
                 ORDER BY count(*) DESC, min(t.name)
                 LIMIT :limit
                """.formatted(type.table(), filter.sql()))
                .param("type", type.type())
                .param("locale", locale)
                .param("limit", limit)
                .query((result, rowNumber) -> new TagCount(result.getString(1), result.getLong(2)))
                .list();
    }

    /** 공개 글에 붙은 그 태그의 보이는 이름. 공개 글에 붙은 적이 없으면 빈 값이다. */
    public Optional<String> publicName(ContentType<?> type, String locale, String key) {
        SqlFragment filter = publicFilter(type);
        return jdbcClient.sql("""
                SELECT min(t.name)
                  FROM kasl.content_tag t
                  JOIN %s p ON p.id = t.owner_id
                 WHERE %s AND t.tag_key = :key
                """.formatted(type.table(), filter.sql()))
                .param("type", type.type())
                .param("locale", locale)
                .param("key", key)
                .query(String.class)
                .optional();
    }

    /** 그 태그가 붙은 공개 글의 수. */
    public long countPublished(ContentType<?> type, String locale, String key) {
        SqlFragment filter = publicFilter(type);
        return jdbcClient.sql("""
                SELECT count(*)
                  FROM kasl.content_tag t
                  JOIN %s p ON p.id = t.owner_id
                 WHERE %s AND t.tag_key = :key
                """.formatted(type.table(), filter.sql()))
                .param("type", type.type())
                .param("locale", locale)
                .param("key", key)
                .query(Long.class)
                .single();
    }

    /** 그 태그가 붙은 공개 글의 id. 최근 공개순(공개 목록과 같은 순서). */
    public List<Long> publishedIds(ContentType<?> type, String locale, String key, long offset, int limit) {
        SqlFragment filter = publicFilter(type);
        return jdbcClient.sql("""
                SELECT p.id
                  FROM kasl.content_tag t
                  JOIN %s p ON p.id = t.owner_id
                 WHERE %s AND t.tag_key = :key
                 ORDER BY p.published_at DESC NULLS LAST, p.id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(type.table(), filter.sql()))
                .param("type", type.type())
                .param("locale", locale)
                .param("key", key)
                .param("limit", limit)
                .param("offset", offset)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private static SqlFragment publicFilter(ContentType<?> type) {
        return type.trashable()
                ? SqlFragment.of(
                        "t.owner_type = :type AND t.locale = :locale AND p.status = 'PUBLISHED' AND p.locale = :locale AND p.deleted_at IS NULL")
                : SqlFragment.of(
                        "t.owner_type = :type AND t.locale = :locale AND p.status = 'PUBLISHED' AND p.locale = :locale ");
    }
}
