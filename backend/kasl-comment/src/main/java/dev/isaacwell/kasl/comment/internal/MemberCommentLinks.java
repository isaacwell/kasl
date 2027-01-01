package dev.isaacwell.kasl.comment.internal;

import dev.isaacwell.kasl.comment.CommentFeature;
import dev.isaacwell.kasl.member.MemberContentChoice;
import dev.isaacwell.kasl.member.MemberContentHandler;
import dev.isaacwell.kasl.moderation.ReportLookup;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 댓글과 회원 모듈의 연결. 회원 모듈이 있을 때만 쓴다({@code kasl.comment_member_author}).
 *
 * <ul>
 * <li>탈퇴 "남기기"·본인이 고르지 않은 파기: 연결만 지워 작성자가 "탈퇴한 회원"이 된다. 본문은 남는다.
 * <li>탈퇴 "삭제": 그 트랜잭션에서 바로 공개에서 빼고({@code detached}) 야간 {@link #purgeDetached()}가 내용을 비운다. 처리 중인 신고가 있는 댓글은 지운 것으로 하되
 * 내용을 잠가 두고 신고 처리가 끝나면 비운다. 회원과의 연결은 이때도 끊는다(회원 파기가 앞선다): 잠가 둔 댓글의 작성자는 "탈퇴한 회원"이다.
 * <li>보호자 동의 필요: {@code author_hidden}을 켜고 끈다.
 * </ul>
 */
public class MemberCommentLinks implements CommentMemberLinks, MemberContentHandler {

    private final JdbcClient jdbcClient;

    private final CommentRepository repository;

    private final ReportLookup reports;

    private final Clock clock;

    private final Supplier<Comments> comments;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param repository
     *            댓글 테이블
     * @param reports
     *            처리 중인 신고 조회
     * @param clock
     *            현재 시각의 출처
     * @param comments
     *            댓글(본인 삭제). 서로 필요로 해서 쓸 때 꺼낸다
     */
    public MemberCommentLinks(JdbcClient jdbcClient, CommentRepository repository, ReportLookup reports,
            Clock clock, Supplier<Comments> comments) {
        this.jdbcClient = jdbcClient;
        this.repository = repository;
        this.reports = reports;
        this.clock = clock;
        this.comments = comments;
    }

    @Override
    public boolean available() {
        return true;
    }

    @Override
    public void link(long commentId, long memberId) {
        jdbcClient.sql("INSERT INTO kasl.comment_member_author (comment_id, member_id) VALUES (:comment, :member)")
                .param("comment", commentId)
                .param("member", memberId)
                .update();
    }

    @Override
    public Map<Long, MemberAuthor> authors(Collection<Long> commentIds) {
        Map<Long, MemberAuthor> authors = new LinkedHashMap<>();
        if (commentIds.isEmpty()) {
            return authors;
        }
        jdbcClient.sql("""
                SELECT a.comment_id, m.id, m.nickname FROM kasl.comment_member_author a
                  JOIN kasl.member m ON m.id = a.member_id
                 WHERE a.comment_id IN (:ids)
                """)
                .param("ids", List.copyOf(commentIds))
                .query((result, rowNumber) -> authors.put(result.getLong(1), new MemberAuthor(result.getLong(2), String
                        .valueOf(result.getString(3)))))
                .list();
        return authors;
    }

    @Override
    public Optional<Long> memberOf(long commentId) {
        return jdbcClient.sql("SELECT member_id FROM kasl.comment_member_author WHERE comment_id = :id")
                .param("id", commentId)
                .query(Long.class)
                .optional();
    }

    @Override
    public List<Long> pendingOf(long threadId, long memberId) {
        return jdbcClient.sql("""
                SELECT c.id FROM kasl.comment c JOIN kasl.comment_member_author a ON a.comment_id = c.id
                 WHERE c.thread_id = :thread AND a.member_id = :member AND c.status = 'PENDING'
                 ORDER BY c.id
                """)
                .param("thread", threadId)
                .param("member", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    @Override
    public int ownCount(long memberId) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl.comment c JOIN kasl.comment_member_author a ON a.comment_id = c.id
                 WHERE a.member_id = :member AND c.status <> 'DELETED'
                """)
                .param("member", memberId)
                .query(Integer.class)
                .single();
    }

    @Override
    public List<Long> ownIds(long memberId, long offset, int limit) {
        return jdbcClient.sql("""
                SELECT c.id FROM kasl.comment c JOIN kasl.comment_member_author a ON a.comment_id = c.id
                 WHERE a.member_id = :member AND c.status <> 'DELETED'
                 ORDER BY c.id DESC LIMIT :limit OFFSET :offset
                """)
                .param("member", memberId)
                .param("limit", limit)
                .param("offset", offset)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    @Override
    public List<Long> writtenBy(long memberId, @Nullable Instant from, @Nullable Instant until) {
        return jdbcClient.sql("""
                SELECT c.id FROM kasl.comment c JOIN kasl.comment_member_author a ON a.comment_id = c.id
                 WHERE a.member_id = :member
                   AND (CAST(:from AS timestamptz) IS NULL OR c.created_at >= CAST(:from AS timestamptz))
                   AND (CAST(:until AS timestamptz) IS NULL OR c.created_at < CAST(:until AS timestamptz))
                """)
                .param("member", memberId)
                .param("from", from == null ? null : Timestamp.from(from), Types.TIMESTAMP)
                .param("until", until == null ? null : Timestamp.from(until), Types.TIMESTAMP)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    @Override
    public Optional<NoticeRecipient> noticeRecipient(long memberId) {
        return jdbcClient.sql("""
                SELECT m.email, m.locale, m.status = 'ACTIVE', coalesce(s.notice, true)
                  FROM kasl.member m
                  LEFT JOIN kasl.comment_member_setting s ON s.member_id = m.id
                 WHERE m.id = :id
                """)
                .param("id", memberId)
                .query((result, rowNumber) -> new NoticeRecipient(String.valueOf(result.getString(1)), String.valueOf(
                        result.getString(2)), result.getBoolean(3), result.getBoolean(4)))
                .optional();
    }

    @Override
    public boolean noticeWanted(long memberId) {
        return jdbcClient.sql("SELECT notice FROM kasl.comment_member_setting WHERE member_id = :id")
                .param("id", memberId)
                .query(Boolean.class)
                .optional()
                .orElse(Boolean.TRUE);
    }

    @Override
    public void setNoticeWanted(long memberId, boolean wanted) {
        jdbcClient.sql("""
                INSERT INTO kasl.comment_member_setting (member_id, notice, updated_at)
                VALUES (:id, :wanted, :now)
                ON CONFLICT (member_id) DO UPDATE SET notice = EXCLUDED.notice, updated_at = EXCLUDED.updated_at
                """)
                .param("id", memberId)
                .param("wanted", wanted)
                .param("now", Timestamp.from(clock.instant()))
                .update();
    }

    // ---- 회원 콘텐츠 처리 (MemberContentHandler) ----

    @Override
    public String key() {
        return "comments";
    }

    @Override
    public void detach(long memberId, MemberContentChoice choice) {
        List<Long> threads = threadsOf(memberId);
        if (choice == MemberContentChoice.DELETE) {
            // 처리 중인 신고가 있는 댓글은 지금 지운 것으로 하고 내용을 잠가 둔다. 나머지는 야간 정리가 비운다.
            // 자동 삭제 보류는 보지 않는다: 영장·법령 근거의 보류는 걸 때 사본을 떠 두었다
            List<Long> own = jdbcClient.sql("""
                    SELECT c.id FROM kasl.comment c
                      JOIN kasl.comment_member_author a ON a.comment_id = c.id
                     WHERE a.member_id = :member AND c.status <> 'DELETED' ORDER BY c.id
                    """)
                    .param("member", memberId)
                    .query((result, rowNumber) -> result.getLong(1))
                    .list();
            holdOrDelete(own, false);
            jdbcClient.sql("""
                    UPDATE kasl.comment SET detached = true, version = version + 1
                     WHERE id IN (SELECT comment_id FROM kasl.comment_member_author WHERE member_id = :member)
                    """)
                    .param("member", memberId)
                    .update();
        }
        jdbcClient.sql("DELETE FROM kasl.comment_member_author WHERE member_id = :member")
                .param("member", memberId)
                .update();
        jdbcClient.sql("DELETE FROM kasl.comment_member_setting WHERE member_id = :member")
                .param("member", memberId)
                .update();
        recount(threads);
    }

    @Override
    public void hideAuthorContent(long memberId) {
        setAuthorHidden(memberId, true);
    }

    @Override
    public void showAuthorContent(long memberId) {
        setAuthorHidden(memberId, false);
    }

    /** 탈퇴하며 삭제를 고른 회원의 댓글 내용을 비운다(답글이 있으면 자리만 남는다). */
    @Override
    public int purgeDetached() {
        List<Long> ids = jdbcClient.sql("SELECT id FROM kasl.comment WHERE detached AND status <> 'DELETED'")
                .query((result, rowNumber) -> result.getLong(1))
                .list();
        holdOrDelete(ids, true);
        recount(repository.threadIdsOf(ids));
        return ids.size();
    }

    @Override
    public String ownContentNameKey() {
        return "kasl.comment.own-content";
    }

    /** "내가 작성한 댓글"({@link Comments#mine})과 같은 댓글을 같은 차례로 돌려준다. */
    @Override
    public List<OwnContent> ownContent(long memberId, int offset, int limit) {
        List<OwnContent> own = new ArrayList<>();
        for (Long id : ownIds(memberId, offset, limit)) {
            repository.find(id)
                    .ifPresent(row -> own.add(new OwnContent(row.id(), OwnContent.summarize(Objects
                            .requireNonNullElse(row.body(), "")), row.createdAt())));
        }
        return own;
    }

    @Override
    public void deleteOwn(long memberId, long id) {
        comments.get()
                .deleteMember(memberId, id);
    }

    /**
     * 처리 중인 신고가 있는 댓글은 내용을 잠가 두고, 없는 댓글은 {@code clear}일 때 내용을 비운다. 신고 기능의 행을 댓글보다 먼저 잠근다.
     */
    private void holdOrDelete(List<Long> ids, boolean clear) {
        Instant now = clock.instant();
        for (Long id : ids) {
            if (reports.holdDeletion(CommentFeature.TYPE, id, ReportLookup.DeletionCause.AUTHOR)) {
                repository.holdDelete(id, true, now);
            } else if (clear) {
                repository.softDelete(id, false, now);
            }
        }
    }

    private void setAuthorHidden(long memberId, boolean hidden) {
        jdbcClient.sql("""
                UPDATE kasl.comment SET author_hidden = :hidden
                 WHERE author_hidden <> :hidden
                   AND id IN (SELECT comment_id FROM kasl.comment_member_author WHERE member_id = :member)
                """)
                .param("hidden", hidden)
                .param("member", memberId)
                .update();
        recount(threadsOf(memberId));
    }

    private List<Long> threadsOf(long memberId) {
        return jdbcClient.sql("""
                SELECT DISTINCT c.thread_id FROM kasl.comment c
                  JOIN kasl.comment_member_author a ON a.comment_id = c.id WHERE a.member_id = :member
                """)
                .param("member", memberId)
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    private void recount(List<Long> threads) {
        for (Long thread : threads) {
            repository.recount(thread);
        }
    }
}
