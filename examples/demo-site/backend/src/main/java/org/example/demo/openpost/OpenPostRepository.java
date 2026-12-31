package org.example.demo.openpost;

import dev.isaacwell.kasl.files.SavedBody;
import dev.isaacwell.kasl.member.MemberPrincipal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.example.demo.openpost.OpenPostDtos.OpenPostMeasure;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 회원 이야기 견본의 저장소({@code site.open_post}). SQL은 여기에만 두고 업무 규칙과 트랜잭션은 {@link OpenPostService}가 맡는다.
 */
@Repository
class OpenPostRepository {

    private static final String COLUMNS = "id, member_id, title, body, measure, measure_unread, author_hidden, exposure_hidden, created_at, edited_at, version";

    /**
     * 자동 삭제 보류 등록 화면의 대상 찾기: 제목(숫자만 입력하면 번호로도)으로 검색해 최근 글부터 표시한다. 작성자의 이름은 {@link OpenPostHoldTargetSearch}가 현재 닉네임으로
     * 채운다.
     */
    static final String HOLD_SEARCH_SQL = """
            SELECT id, title AS label, created_at AS date,
                   'site.open-post.status.' || CASE
                       WHEN measure IS NOT NULL THEN measure
                       WHEN delete_requested_at IS NOT NULL OR purge_pending THEN 'DELETING'
                       WHEN hidden THEN 'DELETED'
                       WHEN author_hidden OR exposure_hidden THEN 'HIDDEN'
                       ELSE 'PUBLISHED' END AS status
              FROM site.open_post
             WHERE title ILIKE :pattern ESCAPE '\\' OR id = :id
            """;

    private final JdbcClient jdbcClient;

    OpenPostRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 공개 목록의 글(최근 글부터). 신고로 조치한 글과 개인정보 노출로 숨긴 글도 자리를 남긴다: 내용은 서비스가 제외한다. */
    List<Row> listPlaces(int limit, long offset) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.open_post
                         WHERE NOT hidden AND NOT author_hidden
                         ORDER BY id DESC
                         LIMIT :limit OFFSET :offset
                        """.formatted(COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query((result, rowNumber) -> map(result))
                .list();
    }

    /** 공개 목록의 글 수({@link #listPlaces}와 같은 조건). */
    long countPlaces() {
        return jdbcClient.sql("SELECT count(*) FROM site.open_post WHERE NOT hidden AND NOT author_hidden")
                .query(Long.class)
                .single();
    }

    /** 내용까지 공개된 글(최근 글부터): RSS, sitemap에 넣을 글. {@link Row#open()}과 같은 조건이다. */
    List<Row> listOpen(int limit) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.open_post
                         WHERE NOT hidden AND NOT author_hidden AND NOT exposure_hidden AND measure IS NULL
                         ORDER BY id DESC
                         LIMIT :limit
                        """.formatted(COLUMNS))
                .param("limit", limit)
                .query((result, rowNumber) -> map(result))
                .list();
    }

    /** 그 회원이 작성한 글(최근 글부터). 삭제한 글과 보호자 동의를 기다리는 글은 제외한다. */
    List<Row> listByMember(long memberId, int limit, long offset) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.open_post
                         WHERE member_id = :memberId AND NOT hidden AND NOT author_hidden
                         ORDER BY id DESC
                         LIMIT :limit OFFSET :offset
                        """.formatted(COLUMNS))
                .param("memberId", memberId)
                .param("limit", limit)
                .param("offset", offset)
                .query((result, rowNumber) -> map(result))
                .list();
    }

    /** 그 회원이 작성한 글의 수({@link #listByMember}와 같은 조건). */
    long countByMember(long memberId) {
        return jdbcClient.sql(
                "SELECT count(*) FROM site.open_post WHERE member_id = :memberId AND NOT hidden AND NOT author_hidden")
                .param("memberId", memberId)
                .query(Long.class)
                .single();
    }

    /** 글마다 작성한 회원의 번호. 탈퇴한 회원의 글은 없다. */
    Map<Long, Long> authorsOf(Collection<Long> ids) {
        Map<Long, Long> authors = new HashMap<>();
        if (ids.isEmpty()) {
            return authors;
        }
        jdbcClient.sql("SELECT id, member_id FROM site.open_post WHERE id IN (:ids) AND member_id IS NOT NULL")
                .param("ids", List.copyOf(ids))
                .query((RowCallbackHandler) result -> authors.put(result.getLong(1), result.getLong(2)));
        return authors;
    }

    /** 삭제하지 않은 글({@code hidden}만 확인한다. 다른 이유로 숨긴 글인지는 {@link Row}가 판단한다). */
    Optional<Row> findRow(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM site.open_post WHERE id = :id AND NOT hidden")
                .param("id", id)
                .query((result, rowNumber) -> map(result))
                .optional();
    }

    /** 삭제하지 않은 글을 행 잠금과 함께 읽는다. */
    Optional<Row> lockRow(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM site.open_post WHERE id = :id AND NOT hidden FOR UPDATE")
                .param("id", id)
                .query((result, rowNumber) -> map(result))
                .optional();
    }

    /** 작성자가 수정할 수 있는 글인지. 개인정보 노출로 숨긴 글은 수정할 수 있다. */
    boolean isEditable(long id) {
        return findRow(id).filter(row -> row.measure() == null && !row.authorHidden())
                .isPresent();
    }

    /** 본문이 빈 글을 추가하고 id를 돌려준다. 이미지는 글의 id가 있어야 연결하므로 본문은 같은 트랜잭션에서 {@link #fillBody}로 채운다. */
    long insert(long memberId, String title, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO site.open_post (member_id, title, body, html_sanitizer_version, created_at)
                VALUES (:memberId, :title, '', 0, :now)
                RETURNING id
                """)
                .param("memberId", memberId)
                .param("title", title)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /** 방금 추가한 글의 본문을 채운다. */
    void fillBody(long id, SavedBody body) {
        jdbcClient.sql("UPDATE site.open_post SET body = :body, html_sanitizer_version = :sanitizer WHERE id = :id")
                .param("body", body.html())
                .param("sanitizer", body.sanitizerVersion())
                .param("id", id)
                .update();
    }

    /** 제목과 본문을 수정한다. 이미지만 변경한 저장도 버전이 증가한다. */
    void updateContent(long id, String title, SavedBody body, Instant now) {
        jdbcClient.sql("""
                UPDATE site.open_post SET title = :title, body = :body,
                       html_sanitizer_version = :sanitizer, edited_at = :now, version = version + 1
                 WHERE id = :id
                """)
                .param("title", title)
                .param("body", body.html())
                .param("sanitizer", body.sanitizerVersion())
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 개인정보 노출 점검의 대상: 내용이 공개된 글을 id 순서로. */
    List<Row> exposureScan(long afterId, int limit) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.open_post
                         WHERE id > :after AND NOT hidden AND NOT author_hidden AND NOT exposure_hidden
                           AND measure IS NULL
                         ORDER BY id
                         LIMIT :limit
                        """.formatted(COLUMNS))
                .param("after", afterId)
                .param("limit", limit)
                .query((result, rowNumber) -> map(result))
                .list();
    }

    /** 개인정보 노출로 숨기거나 해제한다. 변경했으면 참. */
    boolean setExposureHidden(long id, boolean hidden) {
        return jdbcClient.sql("""
                UPDATE site.open_post SET exposure_hidden = :hidden
                 WHERE id = :id AND NOT hidden AND exposure_hidden <> :hidden
                """)
                .param("hidden", hidden)
                .param("id", id)
                .update() > 0;
    }

    /** 행을 삭제한다. 삭제했으면 참. */
    boolean delete(long id) {
        return jdbcClient.sql("DELETE FROM site.open_post WHERE id = :id")
                .param("id", id)
                .update() > 0;
    }

    /** 그 회원이 작성한 글의 id(id 순서). 삭제한 글도 있다. */
    List<Long> idsByMember(long memberId) {
        return jdbcClient.sql("SELECT id FROM site.open_post WHERE member_id = :memberId ORDER BY id")
                .param("memberId", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 그 회원과 글의 연결을 해제한다. {@code delete}이면 숨기고 야간 정리에 맡긴다. */
    void detach(long memberId, boolean delete) {
        jdbcClient.sql("""
                UPDATE site.open_post
                   SET member_id = NULL, measure_unread = false,
                       hidden = hidden OR :delete, purge_pending = purge_pending OR :delete
                 WHERE member_id = :memberId
                """)
                .param("memberId", memberId)
                .param("delete", delete)
                .update();
    }

    /** "보호자 동의 필요" 회원의 글을 숨기거나 다시 공개한다. */
    void setAuthorHidden(long memberId, boolean hidden) {
        jdbcClient.sql("UPDATE site.open_post SET author_hidden = :hidden WHERE member_id = :memberId")
                .param("hidden", hidden)
                .param("memberId", memberId)
                .update();
    }

    /** 야간 정리가 비울 글(신고 처리 때문에 남겨 둔 글은 제외한다). */
    List<Long> purgePendingIds() {
        return jdbcClient.sql("""
                SELECT id FROM site.open_post WHERE purge_pending AND delete_requested_at IS NULL ORDER BY id
                """)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 삭제하지 않고 숨겨 남겨 둔다. 변경했으면 참. */
    boolean hideForDeletion(long id, Instant now) {
        return jdbcClient.sql("""
                UPDATE site.open_post SET hidden = true, delete_requested_at = COALESCE(delete_requested_at, :now)
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update() > 0;
    }

    /** 남겨 둔 시각을 기록한다(이미 있으면 그대로). */
    void markDeleteRequested(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE site.open_post SET delete_requested_at = COALESCE(delete_requested_at, :now)
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 관리자 삭제: 숨기고 정리 대상으로 표시한다. */
    void hideForPurge(long id) {
        jdbcClient.sql("UPDATE site.open_post SET hidden = true, purge_pending = true WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 내용을 비우고 정리 표시를 제거한다. */
    void clearContent(long id) {
        jdbcClient.sql("""
                UPDATE site.open_post
                   SET title = '', body = '', purge_pending = false, delete_requested_at = NULL
                 WHERE id = :id
                """)
                .param("id", id)
                .update();
    }

    /** 탈퇴한 회원의 글. */
    Optional<Withdrawn> findWithdrawn(long id) {
        return jdbcClient.sql("""
                SELECT id, title, created_at, hidden OR COALESCE(measure = 'REMOVED', false) AS erased
                  FROM site.open_post
                 WHERE id = :id AND member_id IS NULL
                """)
                .param("id", id)
                .query((result, rowNumber) -> {
                    boolean erased = result.getBoolean("erased");
                    return new Withdrawn(result.getLong("id"), erased ? "" : String.valueOf(result.getString("title")),
                            result.getTimestamp("created_at")
                                    .toInstant(),
                            erased);
                })
                .optional();
    }

    /** 작성한 회원. 삭제한 글이면 신고 처리 때문에 남겨 둔 것만 읽는다. */
    Optional<Long> authorMemberId(long id) {
        return jdbcClient.sql("""
                SELECT member_id FROM site.open_post
                 WHERE id = :id AND (NOT hidden OR delete_requested_at IS NOT NULL) AND member_id IS NOT NULL
                """)
                .param("id", id)
                .query((result, rowNumber) -> result.getLong(1))
                .optional();
    }

    /** 남겨 둔 글의 {@code purge_pending}을 행 잠금과 함께 읽는다. 남겨 둔 글이 아니면 비어 있다. */
    Optional<Boolean> lockHeldPurgePending(long id) {
        return jdbcClient.sql("""
                SELECT purge_pending FROM site.open_post WHERE id = :id AND delete_requested_at IS NOT NULL
                   FOR UPDATE
                """)
                .param("id", id)
                .query((result, rowNumber) -> result.getBoolean(1))
                .optional();
    }

    /** 남겨 둔 글의 작성자와 내용. */
    Optional<Held> findHeld(long id) {
        return jdbcClient.sql("""
                SELECT member_id, title, body FROM site.open_post
                 WHERE id = :id AND delete_requested_at IS NOT NULL
                """)
                .param("id", id)
                .query((result, rowNumber) -> new Held(result.getObject(1, Long.class),
                        String.valueOf(result.getString(2)),
                        String.valueOf(result.getString(3))))
                .optional();
    }

    /** 조치하지 않은 글만 숨긴다. 변경했으면 참. */
    boolean block(long id) {
        return jdbcClient.sql("UPDATE site.open_post SET measure = 'BLOCKED' WHERE id = :id AND measure IS NULL")
                .param("id", id)
                .update() > 0;
    }

    /** 숨긴 글을 해제한다. 변경했으면 참. */
    boolean unblock(long id) {
        return jdbcClient.sql("UPDATE site.open_post SET measure = NULL WHERE id = :id AND measure = 'BLOCKED'")
                .param("id", id)
                .update() > 0;
    }

    /** 내용을 비우고 삭제한 사실만 남긴다. 변경했으면 참. */
    boolean markRemoved(long id) {
        return jdbcClient.sql("""
                UPDATE site.open_post SET title = '', body = '', measure = 'REMOVED'
                 WHERE id = :id AND measure IS DISTINCT FROM 'REMOVED'
                """)
                .param("id", id)
                .update() > 0;
    }

    /** 작성자가 확인하지 않은 조치가 있는지를 기록한다. */
    void setMeasureUnread(long id, boolean unread) {
        jdbcClient.sql("UPDATE site.open_post SET measure_unread = :unread WHERE id = :id AND member_id IS NOT NULL")
                .param("unread", unread)
                .param("id", id)
                .update();
    }

    private static Row map(ResultSet result) throws SQLException {
        long memberId = result.getLong("member_id");
        Long memberIdOrNull = result.wasNull() ? null : memberId;
        String measure = result.getString("measure");
        Timestamp editedAt = result.getTimestamp("edited_at");
        return new Row(result.getLong("id"), memberIdOrNull,
                String.valueOf(result.getString("title")), String.valueOf(result.getString("body")),
                measure == null ? null : OpenPostMeasure.valueOf(measure), result.getBoolean("measure_unread"),
                result.getBoolean("author_hidden"),
                result.getBoolean("exposure_hidden"), result.getTimestamp("created_at")
                        .toInstant(),
                editedAt == null ? null : editedAt.toInstant(), result.getLong("version"));
    }

    /** 삭제하지 않은 글 한 행. */
    record Row(long id, @Nullable Long memberId, String title, String body,
            @Nullable OpenPostMeasure measure, boolean measureUnread, boolean authorHidden, boolean exposureHidden,
            Instant createdAt, @Nullable Instant editedAt, long version) {

        /** 내용까지 누구에게나 공개된 글인지. 본문·이미지·작성자를 공개 응답에 넣는 조건과 파일을 공개하는 조건이 모두 이것이다. */
        boolean open() {
            return measure == null && !authorHidden && !exposureHidden;
        }

        boolean writtenBy(MemberPrincipal member) {
            return memberId != null && memberId == member.id();
        }
    }

    /** 탈퇴한 회원이 남긴 글. 삭제한 글이면 제목이 비어 있다. */
    record Withdrawn(long id, String title, Instant createdAt, boolean erased) {
    }

    /** 신고 처리 때문에 남겨 둔 글의 내용. */
    record Held(@Nullable Long memberId, String title, String body) {
    }
}
