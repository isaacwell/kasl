package dev.isaacwell.kasl.publishing.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.html.BodyText;
import dev.isaacwell.kasl.publishing.BlockedSchedule;
import dev.isaacwell.kasl.publishing.ContentType;
import dev.isaacwell.kasl.publishing.PublishStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 기능의 테이블을 SQL로 직접 다루는 곳. 휴지통 글은 엔티티의 {@code @SQLRestriction}에 가려 JPA로는 보이지 않고, 코어는 기능의 리포지토리를 모른다.
 *
 * <p>
 * 테이블과 열의 이름은 {@link ContentType}이 등록할 때 형식을 검사한 값이라 SQL에 그대로 잇는다. 값은 모두 매개변수로 넘긴다. 행을 고칠 때는 {@code version}을 올려, 그 글을
 * 열어 둔 화면의 저장이 동시 수정(409)으로 걸리게 한다.
 */
public class ContentTables {

    private static final int LIST_LIMIT = 1000;

    private final JdbcClient jdbcClient;

    public ContentTables(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /**
     * 휴지통의 보관 기간을 새로 재기 시작한 시각({@code kasl.trash_retention_restart}). 복원한 적이 없으면 {@code null}.
     */
    public @Nullable Instant trashRetentionRestartedAt() {
        return jdbcClient.sql("SELECT restarted_at FROM kasl.trash_retention_restart")
                .query((result, rowNumber) -> result.getTimestamp(1)
                        .toInstant())
                .optional()
                .orElse(null);
    }

    /**
     * 휴지통의 보관 기간을 이때부터 새로 잰다고 적는다. 종류마다 테이블을 고치지 않고 한 행만 적는다: 사이트가 등록한 종류도 함께 적용되고, 화면의 삭제 시각은 그대로다.
     */
    public void restartTrashRetention(Instant restartedAt) {
        jdbcClient.sql("""
                INSERT INTO kasl.trash_retention_restart (id, restarted_at) VALUES (true, :restartedAt)
                ON CONFLICT (id) DO UPDATE SET restarted_at = EXCLUDED.restarted_at
                """)
                .param("restartedAt", Timestamp.from(restartedAt))
                .update();
    }

    /**
     * 휴지통에 든 행 하나.
     *
     * @param deletedByName
     *            옮긴 관리자의 지금 이름. 계정이 없으면 {@code null}
     * @param slug
     *            slug 열이 있는 종류의 slug
     * @param locale
     *            글의 언어(BCP 47). 글마다 언어를 갖지 않는 종류({@link ContentType#hasLocale()}가 거짓)는 {@code null}
     */
    public record TrashedRow(long id, String title, Instant deletedAt, @Nullable Long deletedBy,
            @Nullable String deletedByName, @Nullable String slug, @Nullable String locale) {
    }

    /**
     * 언어 하나의 글 수.
     *
     * @param locale
     *            글의 {@code locale} 열 값(BCP 47)
     * @param count
     *            글 수
     */
    public record LocaleCount(String locale, long count) {
    }

    // ---- 언어 ----

    /**
     * 글마다 언어를 갖는 종류의 언어별 글 수(언어 표기 순). 공개 상태가 없어도 언어가 있으면(팝업존) 센다. 언어가 없는 종류는 빈 목록이다.
     *
     * @param includeTrashed
     *            휴지통의 글도 셀지
     */
    public List<LocaleCount> localeCounts(ContentType<?> type, boolean includeTrashed) {
        if (!type.hasLocale()) {
            return List.of();
        }
        String where = !includeTrashed && type.trashable() ? " WHERE deleted_at IS NULL" : "";
        return jdbcClient.sql("SELECT locale, count(*) FROM " + type.table() + where
                + " GROUP BY locale ORDER BY locale")
                .query((result, rowNumber) -> new LocaleCount(String.valueOf(result.getString(1)), result.getLong(2)))
                .list();
    }

    // ---- 시작할 때의 검사 ----

    /**
     * 그 종류의 테이블에 코어가 SQL로 다루는 열이 모두 있는지 본다. 코어는 등록({@link ContentType})만 믿고 기능의 테이블을 직접 읽고 고치므로, 열이 빠져 있으면 휴지통 화면이나 예약
     * 공개가 그 기능을 처음 다룰 때에야 SQL 오류로 드러난다. 앱이 시작할 때 미리 본다.
     *
     * @return 빠진 것의 설명. 없으면 빈 목록
     */
    public List<String> missingColumns(ContentType<?> type) {
        List<String> existing = jdbcClient.sql("""
                SELECT a.attname FROM pg_catalog.pg_attribute a
                 WHERE a.attrelid = to_regclass(:table) AND a.attnum > 0 AND NOT a.attisdropped
                """)
                .param("table", type.table())
                .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                .list();
        if (existing.isEmpty()) {
            return List.of(type.table() + " 테이블이 없습니다");
        }
        List<String> required = new ArrayList<>(List.of("id", "updated_at", "version", type.titleColumn()));
        if (type.publishable()) {
            required.addAll(List.of("status", "published_at", "scheduled_at", "locale", "translation_group_id"));
        }
        if (type.trashable()) {
            required.addAll(List.of("deleted_at", "deleted_by"));
        }
        String slugColumn = type.slugColumn();
        if (slugColumn != null) {
            required.add(slugColumn);
        }
        if (!type.htmlColumns()
                .isEmpty()) {
            required.addAll(type.htmlColumns());
            required.add("html_sanitizer_version");
        }
        return required.stream()
                .filter(column -> !existing.contains(column))
                .map(column -> type.table() + "." + column + " 열이 없습니다")
                .toList();
    }

    // ---- 휴지통 ----

    public List<TrashedRow> trashed(ContentType<?> type) {
        SqlFragment select = selectTrashed(type);
        return jdbcClient
                .sql("""
                        %s
                         WHERE t.deleted_at IS NOT NULL
                         ORDER BY t.deleted_at DESC, t.id DESC
                         LIMIT %s
                        """.formatted(select.sql(), LIST_LIMIT))
                .query(ContentTables::mapTrashed)
                .list();
    }

    public Optional<TrashedRow> findTrashed(ContentType<?> type, long id) {
        SqlFragment select = selectTrashed(type);
        return jdbcClient.sql(select.sql() + " WHERE t.id = :id AND t.deleted_at IS NOT NULL")
                .param("id", id)
                .query(ContentTables::mapTrashed)
                .optional();
    }

    /** 휴지통에 든 글의 수. */
    public long countTrashed(ContentType<?> type) {
        return jdbcClient.sql("SELECT count(*) FROM " + type.table() + " WHERE deleted_at IS NOT NULL")
                .query(Long.class)
                .single();
    }

    /**
     * 휴지통의 글을 되돌린다.
     *
     * @param newSlug
     *            함께 바꿀 slug. {@code null}이면 그대로 둔다. slug 열이 있는 종류에만 넘긴다
     */
    public int restore(ContentType<?> type, long id, Instant now, @Nullable String newSlug) {
        String slugColumn = type.slugColumn();
        if (newSlug == null || slugColumn == null) {
            return jdbcClient
                    .sql("""
                            UPDATE %s
                               SET deleted_at = NULL, deleted_by = NULL, updated_at = :now, version = version + 1
                             WHERE id = :id AND deleted_at IS NOT NULL
                            """.formatted(type.table()))
                    .param("now", Timestamp.from(now))
                    .param("id", id)
                    .update();
        }
        return jdbcClient
                .sql("""
                        UPDATE %s
                           SET deleted_at = NULL, deleted_by = NULL, updated_at = :now, %s = :slug,
                               version = version + 1
                         WHERE id = :id AND deleted_at IS NOT NULL
                        """.formatted(type.table(), slugColumn))
                .param("now", Timestamp.from(now))
                .param("slug", newSlug)
                .param("id", id)
                .update();
    }

    /**
     * 되돌린 글의 언어에 해당하는 글이 그사이 같은 번역 묶음에 새로 생겼으면, 되돌린 글을 묶음에서 뗀다. 한 묶음에 같은 언어의 글이 둘이면 번역 현황이 하나만 보이고 언어판 주소(hreflang)가
     * 겹친다. 공개 상태가 있는 종류에만 부른다.
     *
     * @return 뗐는지
     */
    public boolean leaveTakenTranslationGroup(ContentType<?> type, long id) {
        return jdbcClient.sql("""
                UPDATE %1$s t
                   SET translation_group_id = NULL
                 WHERE t.id = :id AND t.deleted_at IS NULL
                   AND EXISTS (SELECT 1 FROM %1$s other
                                WHERE other.translation_group_id = t.translation_group_id
                                  AND other.locale = t.locale AND other.id <> t.id AND other.deleted_at IS NULL)
                """.formatted(type.table()))
                .param("id", id)
                .update() > 0;
    }

    /** 번역 묶음의 글 가운데 휴지통에 있는 것(id 순). 휴지통을 쓰지 않는 종류는 빈 목록이다. */
    public List<TrashedTranslation> trashedTranslations(ContentType<?> type, UUID group) {
        if (!type.trashable()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT id, locale FROM " + type.table()
                + " WHERE translation_group_id = :group AND deleted_at IS NOT NULL ORDER BY id")
                .param("group", group)
                .query((result, rowNumber) -> new TrashedTranslation(result.getLong("id"), String.valueOf(result
                        .getString("locale"))))
                .list();
    }

    /** 휴지통에 있는 언어판 하나. */
    public record TrashedTranslation(long id, String locale) {
    }

    // 옮긴 사람의 이름은 그때의 이름이 아니라 지금의 이름이다(계정 표의 값). 계정은 지우지 않으므로 보통 있다.
    private static SqlFragment selectTrashed(ContentType<?> type) {
        String slugColumn = type.slugColumn();
        return SqlFragment.format("""
                SELECT t.id, t.%s AS title, t.deleted_at, t.deleted_by, u.display_name AS deleted_by_name, %s AS slug,
                       %s AS locale
                  FROM %s t
                  LEFT JOIN kasl.admin_user u ON u.id = t.deleted_by
                """, SqlFragment.identifier(type.titleColumn()),
                slugColumn == null
                        ? SqlFragment.of("NULL")
                        : SqlFragment.of("t.")
                                .append(SqlFragment.identifier(slugColumn)),
                type.hasLocale() ? SqlFragment.of("t.locale") : SqlFragment.of("NULL"),
                SqlFragment.identifier(type.table()));
    }

    /** 복원 뒤 다시 적용에서만 쓴다. 평소의 휴지통 이동은 엔티티로 한다. */
    public int markTrashed(ContentType<?> type, long id, Instant now) {
        return jdbcClient
                .sql("""
                        UPDATE %s
                           SET deleted_at = :now, updated_at = :now, version = version + 1
                         WHERE id = :id AND deleted_at IS NULL
                        """.formatted(type.table()))
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    public int delete(ContentType<?> type, long id) {
        return jdbcClient.sql("DELETE FROM " + type.table() + " WHERE id = :id")
                .param("id", id)
                .update();
    }

    /**
     * 휴지통에 든 글만 지운다. 그사이 복구된 글은 지우지 않는다: 조건을 지우는 문장에서 다시 본다.
     *
     * @param cutoff
     *            주면 그 시각보다 먼저 휴지통에 들어간 글만 지운다(보관 기간이 지난 글). 없으면 휴지통에 있기만 하면 된다
     * @return 지운 행 수(0 또는 1)
     */
    public int deleteTrashed(ContentType<?> type, long id, @Nullable Instant cutoff) {
        if (cutoff == null) {
            return jdbcClient.sql("DELETE FROM " + type.table() + " WHERE id = :id AND deleted_at IS NOT NULL")
                    .param("id", id)
                    .update();
        }
        return jdbcClient.sql("DELETE FROM " + type.table() + " WHERE id = :id AND deleted_at < :cutoff")
                .param("id", id)
                .param("cutoff", Timestamp.from(cutoff))
                .update();
    }

    /**
     * 휴지통에 든 글의 행을 잠근다(영구 삭제를 미루고 남겨 둘 때). 그사이 복구된 글은 잠기지 않는다.
     *
     * @param cutoff
     *            주면 그 시각보다 먼저 휴지통에 들어간 글만 본다
     * @return 잠근 행 수(0 또는 1)
     */
    public int lockTrashed(ContentType<?> type, long id, @Nullable Instant cutoff) {
        if (cutoff == null) {
            return jdbcClient.sql("""
                    SELECT id
                      FROM %s
                     WHERE id = :id AND deleted_at IS NOT NULL FOR UPDATE
                    """.formatted(type.table()))
                    .param("id", id)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list()
                    .size();
        }
        return jdbcClient.sql("SELECT id FROM " + type.table() + " WHERE id = :id AND deleted_at < :cutoff FOR UPDATE")
                .param("id", id)
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, rowNumber) -> result.getLong(1))
                .list()
                .size();
    }

    /** 글이 있는지(휴지통의 글도 센다). */
    public boolean exists(ContentType<?> type, long id) {
        return !jdbcClient.sql("SELECT id FROM " + type.table() + " WHERE id = :id")
                .param("id", id)
                .query((result, rowNumber) -> result.getLong(1))
                .list()
                .isEmpty();
    }

    /** 글의 HTML 열의 값(등록한 순서, 빈 열은 뺀다). 휴지통의 글도 읽는다(남겨 둔 글의 내용). */
    public List<String> htmlValues(ContentType<?> type, long id) {
        if (type.htmlColumns()
                .isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("""
                SELECT %s
                  FROM %s
                 WHERE id = :id
                """.formatted(String.join(", ", type.htmlColumns()), type.table()))
                .param("id", id)
                .query((result, rowNumber) -> {
                    List<String> values = new ArrayList<>();
                    for (int column = 1; column <= type.htmlColumns()
                            .size(); column++) {
                        String value = result.getString(column);
                        if (value != null && !value.isBlank()) {
                            values.add(value);
                        }
                    }
                    return List.copyOf(values);
                })
                .optional()
                .orElse(List.of());
    }

    public List<Long> trashedBefore(ContentType<?> type, Instant cutoff) {
        return jdbcClient.sql("SELECT id FROM " + type.table() + " WHERE deleted_at < :cutoff ORDER BY id")
                .param("cutoff", Timestamp.from(cutoff))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    // ---- 공개 상태 ----

    public List<Long> dueScheduled(ContentType<?> type, Instant now) {
        return jdbcClient
                .sql("""
                        SELECT id
                          FROM %s
                         WHERE status = 'SCHEDULED' AND scheduled_at <= :now %s
                         ORDER BY scheduled_at, id
                        """.formatted(type.table(), type.trashable() ? "AND deleted_at IS NULL" : ""))
                .param("now", Timestamp.from(now))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 복원 뒤 다시 적용에서만 쓴다: 공개·예약 중인 글을 그 상태로 내린다. */
    public int unpublish(ContentType<?> type, long id, PublishStatus status, Instant now) {
        return jdbcClient
                .sql("""
                        UPDATE %s
                           SET status = :status, scheduled_at = NULL, updated_at = :now, version = version + 1
                         WHERE id = :id AND status IN ('PUBLISHED', 'SCHEDULED')
                        """.formatted(type.table()))
                .param("status", status.name())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /**
     * 파일 쪽에는 공개로 적혀 있는데 글은 공개가 아닌(없거나, 내렸거나, 휴지통에 있는) 소유자의 id. 복원 뒤 마무리가 이들을 비공개로 맞춘다.
     */
    public List<Long> staleKnownPublic(ContentType<?> type) {
        return jdbcClient.sql("""
                SELECT o.owner_id
                  FROM kasl.file_owner o
                 WHERE o.owner_type = :type AND o.visibility <> 'PRIVATE'
                   AND NOT EXISTS (SELECT 1 FROM %s t
                                    WHERE t.id = o.owner_id AND t.status = 'PUBLISHED' %s)
                 ORDER BY o.owner_id
                """.formatted(type.table(), type.trashable() ? "AND t.deleted_at IS NULL" : ""))
                .param("type", type.type())
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    // ---- 예약 공개 실패 ----

    public boolean recordBlocked(String type, long id, Instant now, int imageCount) {
        return jdbcClient.sql("""
                INSERT INTO kasl.scheduled_publish_failure (owner_type, owner_id, failed_at, image_count)
                VALUES (:type, :id, :now, :count)
                ON CONFLICT (owner_type, owner_id) DO NOTHING
                """)
                .param("type", type)
                .param("id", id)
                .param("now", Timestamp.from(now))
                .param("count", imageCount)
                .update() > 0;
    }

    public void clearBlocked(String type, long id) {
        jdbcClient.sql("DELETE FROM kasl.scheduled_publish_failure WHERE owner_type = :type AND owner_id = :id")
                .param("type", type)
                .param("id", id)
                .update();
    }

    public List<BlockedSchedule> blocked() {
        return jdbcClient.sql("""
                SELECT owner_type, owner_id, failed_at, image_count FROM kasl.scheduled_publish_failure
                ORDER BY failed_at, owner_type, owner_id
                """)
                .query((result, rowNumber) -> new BlockedSchedule(String.valueOf(result.getString("owner_type")),
                        result.getLong("owner_id"), result.getTimestamp("failed_at")
                                .toInstant(),
                        result.getInt("image_count")))
                .list();
    }

    /** 글 하나의 제목. 글이 없거나 제목이 비었으면 빈 값. 휴지통의 글도 읽는다(예약 실패 목록이 가리키는 글이 그사이 지워졌을 수 있다). */
    public Optional<String> title(ContentType<?> type, long id) {
        return jdbcClient.sql("SELECT t." + type.titleColumn() + " FROM " + type.table() + " t WHERE t.id = :id")
                .param("id", id)
                .query((result, rowNumber) -> Optional.ofNullable(result.getString(1)))
                .optional()
                .flatMap(title -> title);
    }

    /** 글들의 제목(id 순). 없는 글과 휴지통의 글은 빠지고, 제목이 비었으면 빈 글이다. */
    public Map<Long, String> visibleTitles(ContentType<?> type, Collection<Long> ids) {
        Map<Long, String> titles = new LinkedHashMap<>();
        if (ids.isEmpty()) {
            return titles;
        }
        jdbcClient.sql("SELECT t.id, t." + type.titleColumn() + " FROM " + type.table() + " t WHERE t.id IN (:ids)"
                + (type.trashable() ? " AND t.deleted_at IS NULL" : "") + " ORDER BY t.id")
                .param("ids", ids)
                .query((result, rowNumber) -> {
                    String title = result.getString(2);
                    return Map.entry(result.getLong(1), title == null ? "" : title);
                })
                .list()
                .forEach(entry -> titles.put(entry.getKey(), entry.getValue()));
        return titles;
    }

    private static TrashedRow mapTrashed(ResultSet result, int rowNumber) throws SQLException {
        long deletedBy = result.getLong("deleted_by");
        Long deletedByOrNull = result.wasNull() ? null : deletedBy;
        String title = result.getString("title");
        return new TrashedRow(result.getLong("id"), title == null ? "" : title, result.getTimestamp("deleted_at")
                .toInstant(), deletedByOrNull, result.getString("deleted_by_name"), result.getString("slug"),
                result
                        .getString("locale"));
    }

    /**
     * 공개된 글에서 제목이나 본문에 검색어가 든 것을 찾는다(방문자 AI의 검색 도구). 공개 상태(PUBLISHED)이고 그 언어이며 휴지통에 없는 글만이다. 본문은 첫 HTML 열의 글자를
     * 본다({@link BodyText}).
     *
     * @param pattern
     *            {@code SearchPattern.contains}가 만든 LIKE 패턴(이스케이프 문자는 {@code \})
     * @return 글 하나당 {@code [id, 제목, 본문 HTML]}. 최근 공개순
     */
    public List<PublishedRow> searchPublished(ContentType<?> type, String locale, String pattern, int limit) {
        String body = type.htmlColumns()
                .isEmpty()
                        ? "''"
                        : "t." + type.htmlColumns()
                                .getFirst();
        String bodyMatch = type.htmlColumns()
                .isEmpty() ? "" : "OR %s ILIKE :pattern ESCAPE '\\'".formatted(BodyText.sql(body));
        return jdbcClient
                .sql("""
                        SELECT t.id, t.%1$s AS title, %2$s AS body
                          FROM %3$s t
                         WHERE t.status = 'PUBLISHED' AND t.locale = :locale %4$s
                           AND (t.%1$s ILIKE :pattern ESCAPE '\\' %5$s)
                         ORDER BY t.published_at DESC NULLS LAST, t.id DESC
                         LIMIT :limit
                        """.formatted(type.titleColumn(), body, type.table(),
                        type.trashable() ? "AND t.deleted_at IS NULL" : "",
                        bodyMatch))
                .param("locale", locale)
                .param("pattern", pattern)
                .param("limit", limit)
                .query((result, rowNumber) -> new PublishedRow(result.getLong("id"), String.valueOf(result
                        .getString("title")), String.valueOf(result.getString("body"))))
                .list();
    }

    /** 공개된 글 한 줄(검색 결과). */
    public record PublishedRow(long id, String title, String bodyHtml) {
    }
}
