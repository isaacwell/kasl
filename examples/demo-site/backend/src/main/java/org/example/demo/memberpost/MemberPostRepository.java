package org.example.demo.memberpost;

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
import org.example.demo.memberpost.MemberPostDtos.MemberPostMeasure;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * 회원 글 견본의 저장소({@code site.member_post}). 직접 SQL은 여기에만 두고 업무 규칙은 {@link MemberPostService}가 한다. 트랜잭션은 서비스가 연다.
 */
@Repository
class MemberPostRepository {

    private static final String COLUMNS = "id, member_id, title, body, measure, author_hidden, exposure_hidden, created_at, edited_at, version";

    /**
     * 자동 삭제 보류 등록 화면의 대상 찾기: 제목으로(숫자만이면 번호로도) 찾아 최근 글부터. 작성자의 이름은 {@link MemberPostHoldTargetSearch}가 지금 닉네임으로 채운다.
     */
    static final String HOLD_SEARCH_SQL = """
            SELECT id, title AS label, created_at AS date,
                   'site.member-post.status.' || CASE
                       WHEN measure IS NOT NULL THEN measure
                       WHEN delete_requested_at IS NOT NULL OR purge_pending THEN 'DELETING'
                       WHEN hidden THEN 'DELETED'
                       WHEN author_hidden OR exposure_hidden THEN 'HIDDEN'
                       ELSE 'PUBLISHED' END AS status
              FROM site.member_post
             WHERE title ILIKE :pattern ESCAPE '\\' OR id = :id
            """;

    private final JdbcClient jdbcClient;

    MemberPostRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 목록에 보이는 글(최근 글부터). 신고로 조치한 글과 개인정보 노출로 가린 글도 자리를 남긴다: 내용을 비우는 것은 서비스가 한다. */
    List<Row> listVisible(int limit, long offset) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.member_post
                         WHERE NOT hidden AND NOT author_hidden
                         ORDER BY id DESC
                         LIMIT :limit OFFSET :offset
                        """.formatted(COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query((result, rowNumber) -> map(result))
                .list();
    }

    /** 목록에 보이는 글의 수. */
    long countVisible() {
        return jdbcClient.sql("SELECT count(*) FROM site.member_post WHERE NOT hidden AND NOT author_hidden")
                .query(Long.class)
                .single();
    }

    /** 그 회원이 쓴 글(최근 글부터). 지운 글과 보호자 동의를 기다리는 글은 뺀다. */
    List<Row> listByMember(long memberId, int limit, long offset) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.member_post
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

    /** 그 회원이 쓴 글의 수({@link #listByMember}와 같은 조건). */
    long countByMember(long memberId) {
        return jdbcClient.sql(
                "SELECT count(*) FROM site.member_post WHERE member_id = :memberId AND NOT hidden AND NOT author_hidden")
                .param("memberId", memberId)
                .query(Long.class)
                .single();
    }

    /** 글마다 글쓴이의 회원 번호. 탈퇴한 회원의 글은 빠진다. */
    Map<Long, Long> authorsOf(Collection<Long> ids) {
        Map<Long, Long> authors = new HashMap<>();
        if (ids.isEmpty()) {
            return authors;
        }
        jdbcClient.sql("SELECT id, member_id FROM site.member_post WHERE id IN (:ids) AND member_id IS NOT NULL")
                .param("ids", List.copyOf(ids))
                .query((RowCallbackHandler) result -> authors.put(result.getLong(1), result.getLong(2)));
        return authors;
    }

    /** 숨기지 않은 글 하나({@code hidden}만 본다. 보호자 동의 대기나 개인정보 노출로 가린 글은 {@link Row#veiled()}로 가려낸다). */
    Optional<Row> findRow(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM site.member_post WHERE id = :id AND NOT hidden")
                .param("id", id)
                .query((result, rowNumber) -> map(result))
                .optional();
    }

    /** 숨기지 않은 글 하나를 행 잠금과 함께 읽는다(고치거나 지우기 전). */
    Optional<Row> lockRow(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + " FROM site.member_post WHERE id = :id AND NOT hidden FOR UPDATE")
                .param("id", id)
                .query((result, rowNumber) -> map(result))
                .optional();
    }

    /** 글쓴이가 고칠 수 있는 글인지: 지웠거나 신고로 조치했거나 보호자 동의를 기다리는 글이면 거짓. 개인정보 노출로 가린 글은 고칠 수 있다. */
    boolean isEditable(long id) {
        return findRow(id).filter(row -> row.measure() == null && !row.authorHidden())
                .isPresent();
    }

    /** 막 넣은 글의 본문을 채운다. 이미지는 글의 id가 있어야 연결하므로 글을 넣은 뒤에 적는다. 고친 것이 아니라 버전과 고친 시각은 그대로다. */
    void fillBody(long id, SavedBody body) {
        jdbcClient.sql("UPDATE site.member_post SET body = :body, html_sanitizer_version = :sanitizer WHERE id = :id")
                .param("body", body.html())
                .param("sanitizer", body.sanitizerVersion())
                .param("id", id)
                .update();
    }

    /** 제목과 본문을 고치고 고친 시각을 적는다. 이미지 설명만 바꾼 저장도 버전이 오른다. */
    void updateContent(long id, String title, SavedBody body, Instant now) {
        jdbcClient.sql("""
                UPDATE site.member_post SET title = :title, body = :body,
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

    /**
     * 개인정보 노출 점검에 내줄 글: 회원에게 보이는 글을 id 순서로. 신고로 조치한 글, 지운 글, 가린 글은 빠진다.
     */
    List<Row> exposureScan(long afterId, int limit) {
        return jdbcClient
                .sql("""
                        SELECT %s
                          FROM site.member_post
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

    /** 개인정보 노출로 가리거나 가림을 해제한다. 바뀐 행이 있으면 참. */
    boolean setExposureHidden(long id, boolean hidden) {
        return jdbcClient.sql("""
                UPDATE site.member_post SET exposure_hidden = :hidden
                 WHERE id = :id AND NOT hidden AND exposure_hidden <> :hidden
                """)
                .param("hidden", hidden)
                .param("id", id)
                .update() > 0;
    }

    /** 본문이 빈 글을 넣고 id를 돌려준다. 같은 트랜잭션에서 {@link #fillBody}로 본문을 채운다. */
    long insert(long memberId, String title, Instant now) {
        return jdbcClient.sql("""
                INSERT INTO site.member_post (member_id, title, body, html_sanitizer_version, created_at)
                VALUES (:memberId, :title, '', 0, :now)
                RETURNING id
                """)
                .param("memberId", memberId)
                .param("title", title)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .single();
    }

    /** 글을 지우지 않고 잠가 둔다. 바꿨으면 참. */
    boolean hideForDeletion(long id, Instant now) {
        return jdbcClient.sql("""
                UPDATE site.member_post SET hidden = true, delete_requested_at = COALESCE(delete_requested_at, :now)
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update() > 0;
    }

    /** 행을 지운다. 지웠으면 참. */
    boolean delete(long id) {
        return jdbcClient.sql("DELETE FROM site.member_post WHERE id = :id")
                .param("id", id)
                .update() > 0;
    }

    /** 그 회원이 쓴 글의 id(id 순서). */
    List<Long> idsByMember(long memberId) {
        return jdbcClient.sql("SELECT id FROM site.member_post WHERE member_id = :memberId ORDER BY id")
                .param("memberId", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 그 회원과 글의 연결을 끊는다. {@code delete}면 숨기고 야간 정리에 맡긴다. */
    void detach(long memberId, boolean delete) {
        jdbcClient.sql("""
                UPDATE site.member_post
                   SET member_id = NULL,
                       hidden = hidden OR :delete, purge_pending = purge_pending OR :delete
                 WHERE member_id = :memberId
                """)
                .param("memberId", memberId)
                .param("delete", delete)
                .update();
    }

    /** 그 회원의 글을 가리거나 다시 보인다. */
    void setAuthorHidden(long memberId, boolean hidden) {
        jdbcClient.sql("UPDATE site.member_post SET author_hidden = :hidden WHERE member_id = :memberId")
                .param("hidden", hidden)
                .param("memberId", memberId)
                .update();
    }

    /** 야간 정리가 비울 글(잠가 둔 글 제외). */
    List<Long> purgePendingIds() {
        return jdbcClient.sql("""
                SELECT id FROM site.member_post WHERE purge_pending AND delete_requested_at IS NULL ORDER BY id
                """)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /** 삭제 요청으로 잠가 둔 때를 적는다(이미 있으면 그대로). */
    void markDeleteRequested(long id, Instant now) {
        jdbcClient.sql("""
                UPDATE site.member_post SET delete_requested_at = COALESCE(delete_requested_at, :now)
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 내용을 비우고 정리 표시를 지운다(행은 댓글 구조를 위해 남는다). */
    void clearContent(long id) {
        jdbcClient.sql("""
                UPDATE site.member_post
                   SET title = '', body = '', purge_pending = false, delete_requested_at = NULL
                 WHERE id = :id
                """)
                .param("id", id)
                .update();
    }

    /** 작성자가 비어 있는 글(탈퇴한 회원의 글). */
    Optional<Withdrawn> findWithdrawn(long id) {
        return jdbcClient.sql("""
                SELECT id, title, created_at, hidden OR measure = 'REMOVED' AS erased FROM site.member_post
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

    /** 관리자 삭제: 숨기고 정리 표시를 한다. */
    void hideForPurge(long id) {
        jdbcClient.sql("UPDATE site.member_post SET hidden = true, purge_pending = true WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 쓴 회원. 숨긴 글이면 삭제 요청으로 잠가 둔 것만 읽는다. */
    Optional<Long> authorMemberId(long id) {
        return jdbcClient.sql("""
                SELECT member_id FROM site.member_post
                 WHERE id = :id AND (NOT hidden OR delete_requested_at IS NOT NULL) AND member_id IS NOT NULL
                """)
                .param("id", id)
                .query((result, rowNumber) -> result.getLong(1))
                .optional();
    }

    /** 잠가 둔 글의 {@code purge_pending}을 행 잠금과 함께 읽는다. 잠가 둔 글이 아니면 비어 있다. */
    Optional<Boolean> lockHeldPurgePending(long id) {
        return jdbcClient.sql("""
                SELECT purge_pending FROM site.member_post WHERE id = :id AND delete_requested_at IS NOT NULL
                   FOR UPDATE
                """)
                .param("id", id)
                .query((result, rowNumber) -> result.getBoolean(1))
                .optional();
    }

    /** 잠가 둔 글의 글쓴이, 제목, 본문. */
    Optional<Held> findHeld(long id) {
        return jdbcClient.sql("""
                SELECT member_id, title, body FROM site.member_post
                 WHERE id = :id AND delete_requested_at IS NOT NULL
                """)
                .param("id", id)
                .query((result, rowNumber) -> new Held(result.getObject(1, Long.class),
                        String.valueOf(result.getString(2)),
                        String.valueOf(result.getString(3))))
                .optional();
    }

    /** 막은 글을 푼다. */
    void unblock(long id) {
        jdbcClient.sql("UPDATE site.member_post SET measure = NULL WHERE id = :id AND measure = 'BLOCKED'")
                .param("id", id)
                .update();
    }

    /** 내용을 지우고 삭제한 사실만 남긴다. */
    void markRemoved(long id) {
        jdbcClient.sql("UPDATE site.member_post SET title = '', body = '', measure = 'REMOVED' WHERE id = :id")
                .param("id", id)
                .update();
    }

    /** 아직 막히지 않은 글만 막는다. 바꿨으면 참. */
    boolean blockIfOpen(long id) {
        return jdbcClient.sql("UPDATE site.member_post SET measure = 'BLOCKED' WHERE id = :id AND measure IS NULL")
                .param("id", id)
                .update() > 0;
    }

    /** 조치를 바꾼다. 지금 조치가 {@code unless}면 그대로 둔다. */
    void setMeasure(long id, MemberPostMeasure measure, MemberPostMeasure unless) {
        jdbcClient
                .sql("""
                        UPDATE site.member_post SET measure = :measure WHERE id = :id
                           AND (measure IS NULL OR measure <> :unless)
                        """)
                .param("measure", measure.name())
                .param("unless", unless.name())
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
                measure == null ? null : MemberPostMeasure.valueOf(measure), result.getBoolean("author_hidden"),
                result.getBoolean("exposure_hidden"), result.getTimestamp("created_at")
                        .toInstant(),
                editedAt == null ? null : editedAt.toInstant(), result.getLong("version"));
    }

    /** 글 한 행. */
    record Row(long id, @Nullable Long memberId, String title, String body,
            @Nullable MemberPostMeasure measure, boolean authorHidden, boolean exposureHidden, Instant createdAt,
            @Nullable Instant editedAt, long version) {

        /** 다른 회원에게 내용이 보이지 않게 가린 글: 보호자 동의 대기이거나 개인정보 노출로 가린 것. */
        boolean veiled() {
            return authorHidden || exposureHidden;
        }

        boolean writtenBy(MemberPrincipal member) {
            return memberId != null && memberId == member.id();
        }
    }

    /** 탈퇴한 회원이 남긴 글. 지운 글이면 제목이 비어 있다. */
    record Withdrawn(long id, String title, Instant createdAt, boolean erased) {
    }

    /** 잠가 둔 글의 내용. */
    record Held(@Nullable Long memberId, String title, String body) {
    }
}
