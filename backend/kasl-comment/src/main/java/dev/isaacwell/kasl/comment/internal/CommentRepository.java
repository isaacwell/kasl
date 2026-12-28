package dev.isaacwell.kasl.comment.internal;

import java.sql.Array;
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
import java.util.OptionalInt;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 댓글 테이블의 SQL ({@code kasl.comment}, {@code kasl.comment_thread}). 부른 쪽의 트랜잭션 안에서 돈다. 회원
 * 연결({@code comment_member_author})은 회원 모듈이 있을 때만 있는 테이블이라 여기서 읽지 않는다({@link CommentMemberLinks}).
 */
public class CommentRepository {

    /**
     * 공개 목록에 그대로 보이는 댓글(신고 조치의 자리 문구 포함). 신고 조치의 자리 문구는 답글이 없어도 남긴다(정보통신망법 제44조의2 ②의 공시). 개인정보 노출로 가린 댓글도 자리 문구로 남긴다:
     * 작성자(비회원은 비밀번호로)가 찾아 고칠 수 있게 한다. 남에게는 본문도 이유도 보이지 않는다. 노출로 가린 댓글은 코어 노출 점검의 가린 행이 있는 숨김 댓글이다(COLUMNS의
     * {@code exposure_hidden}과 같은 조건). 가린 행은 댓글이 숨김인 동안 남는다(지우면 행도 지운다).
     */
    static final String VISIBLE = """
            ((%1$s.status = 'PUBLISHED' AND NOT %1$s.author_hidden AND NOT %1$s.detached)
            OR %1$s.report_blocked OR %1$s.report_removed
            OR (%1$s.status = 'HIDDEN' AND EXISTS (SELECT 1 FROM kasl.exposure_finding f
              WHERE f.target_type = 'comment' AND f.target_id = %1$s.id AND f.status IN ('HIDDEN', 'AUTHOR_EDITED'))))
            """;

    /** 공개 댓글 수({@code public_count})에 넣는 댓글: 내용이 보이는 것만. */
    static final String COUNTED = """
            (%1$s.status = 'PUBLISHED' AND NOT %1$s.author_hidden AND NOT %1$s.detached
            AND NOT %1$s.report_blocked AND NOT %1$s.report_removed)
            """;

    private static final String COLUMNS = """
            c.id, c.thread_id, t.owner_type, t.owner_id, c.parent_id, c.depth, c.author_kind, c.nickname,
            c.password_hash, c.password_failed_count, c.password_locked_until, c.guest_email, c.ip_hash, c.body,
            c.status, c.report_blocked, c.report_removed, c.author_hidden, c.detached, c.delete_held_at, c.delete_held_by_author,
            c.flag_reasons,
            c.flag_word,
            c.created_at, c.edited_at, c.status_changed_at, c.version, c.body_version, t.closed_at,
            c.reply_notice, c.hide_notified,
            (c.status = 'HIDDEN' AND EXISTS (SELECT 1 FROM kasl.exposure_finding f
              WHERE f.target_type = 'comment' AND f.target_id = c.id AND f.status IN ('HIDDEN', 'AUTHOR_EDITED'))) AS exposure_hidden
            """;

    private static final String FROM = " FROM kasl.comment c JOIN kasl.comment_thread t ON t.id = c.thread_id";

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            DB 연결
     */
    public CommentRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    // ---- 묶음 ----

    /** 글의 묶음. */
    public Optional<ThreadRow> findThread(String ownerType, long ownerId) {
        return jdbcClient.sql("""
                SELECT id, owner_type, owner_id, public_count, closed_at, closed_mode, closed_reason, author_notice
                  FROM kasl.comment_thread
                 WHERE owner_type = :type AND owner_id = :ownerId
                """)
                .param("type", ownerType)
                .param("ownerId", ownerId)
                .query(this::thread)
                .optional();
    }

    /** 묶음 id로 찾는다. */
    public Optional<ThreadRow> findThread(long threadId) {
        return jdbcClient.sql("""
                SELECT id, owner_type, owner_id, public_count, closed_at, closed_mode, closed_reason, author_notice
                  FROM kasl.comment_thread
                 WHERE id = :id
                """)
                .param("id", threadId)
                .query(this::thread)
                .optional();
    }

    /**
     * 글의 묶음을 잠근다. 없으면 만든다. 쓰기를 한 글 안에서 줄 세운다(답글 상한, 공개 댓글 수).
     */
    public ThreadRow lockOrCreateThread(String ownerType, long ownerId, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.comment_thread (owner_type, owner_id, created_at) VALUES (:type, :ownerId, :now)
                ON CONFLICT (owner_type, owner_id) DO NOTHING
                """)
                .param("type", ownerType)
                .param("ownerId", ownerId)
                .param("now", Timestamp.from(now))
                .update();
        return jdbcClient.sql("""
                SELECT id, owner_type, owner_id, public_count, closed_at, closed_mode, closed_reason, author_notice
                  FROM kasl.comment_thread
                 WHERE owner_type = :type AND owner_id = :ownerId FOR UPDATE
                """)
                .param("type", ownerType)
                .param("ownerId", ownerId)
                .query(this::thread)
                .single();
    }

    /**
     * 개인정보 노출 점검이 볼 댓글: 공개·승인 대기이고 신고로 막히지 않은 것을 id 순서로. id → 본문.
     */
    public List<Map.Entry<Long, String>> exposureBodies(long afterId, int limit) {
        return jdbcClient.sql("""
                SELECT id, body FROM kasl.comment
                 WHERE id > :after AND status IN ('PUBLISHED', 'PENDING') AND NOT report_blocked
                 ORDER BY id
                 LIMIT :limit
                """)
                .param("after", afterId)
                .param("limit", limit)
                .query((result, rowNumber) -> Map.entry(result.getLong(1), String.valueOf(result.getString(2))))
                .list();
    }

    /** 묶음을 잠근다. */
    public void lockThread(long threadId) {
        jdbcClient.sql("SELECT id FROM kasl.comment_thread WHERE id = :id FOR UPDATE")
                .param("id", threadId)
                .query(Long.class)
                .optional();
    }

    /** 묶음을 닫거나 연다. 열면 방식·이유·시각을 모두 비운다. */
    public void setClosed(long threadId, CommentClosedMode mode, @Nullable String reason, Instant now,
            @Nullable Long closedBy) {
        boolean open = mode == CommentClosedMode.OPEN;
        jdbcClient.sql("""
                UPDATE kasl.comment_thread
                   SET closed_at = :closedAt, closed_by = :closedBy, closed_mode = :mode, closed_reason = :reason
                 WHERE id = :id
                """)
                .param("closedAt", open ? null : Timestamp.from(now))
                .param("closedBy", open ? null : closedBy)
                .param("mode", open ? null : mode.name())
                .param("reason", open ? null : reason)
                .param("id", threadId)
                .update();
    }

    /** 공개 댓글 수를 다시 센다. */
    public void recount(long threadId) {
        jdbcClient.sql("""
                UPDATE kasl.comment_thread t
                   SET public_count = (SELECT count(*) FROM kasl.comment c WHERE c.thread_id = t.id AND %s)
                 WHERE t.id = :id
                """.formatted(COUNTED.formatted("c")))
                .param("id", threadId)
                .update();
    }

    /** 모든 묶음의 공개 댓글 수를 다시 센다(매일 정리, 어긋남 바로잡기). */
    public int recountAll() {
        return jdbcClient
                .sql("""
                        UPDATE kasl.comment_thread t
                           SET public_count = s.n
                          FROM (SELECT t2.id,
                                       (SELECT count(*) FROM kasl.comment c WHERE c.thread_id = t2.id AND %s) AS n
                                  FROM kasl.comment_thread t2) s
                         WHERE s.id = t.id AND t.public_count <> s.n
                        """.formatted(COUNTED.formatted("c")))
                .update();
    }

    /** 묶음의 댓글 모두(id 순서). */
    public List<CommentRow> threadRows(long threadId) {
        return jdbcClient.sql("SELECT " + COLUMNS + FROM + " WHERE c.thread_id = :id ORDER BY c.id")
                .param("id", threadId)
                .query(this::row)
                .list();
    }

    /**
     * 묶음에서 남길 댓글만 빼고 지운다(글이 영구 삭제됐지만 신고나 보류 때문에 잠가 둔 댓글과 그 원 댓글). 남길 답글의 원 댓글은 남길 것에 들어 있어야 한다(원 댓글을 지우면 답글이 함께 지워진다).
     *
     * @return 지운 댓글의 수
     */
    public int deleteThreadExcept(long threadId, Collection<Long> keepIds) {
        return jdbcClient.sql("DELETE FROM kasl.comment WHERE thread_id = :id AND id NOT IN (:keep)")
                .param("id", threadId)
                .param("keep", keepIds.isEmpty() ? List.of(-1L) : List.copyOf(keepIds))
                .update();
    }

    /** 원글의 공개 주소를 적는다(바뀌었을 때만). */
    public void rememberOwnerPath(long threadId, String path) {
        jdbcClient.sql("""
                UPDATE kasl.comment_thread SET owner_path = :path
                 WHERE id = :id AND owner_path IS DISTINCT FROM :path
                """)
                .param("path", path)
                .param("id", threadId)
                .update();
    }

    /** 글이 영구 삭제됐지만 잠가 둔 댓글이 있어 남긴 묶음으로 표시한다. */
    public void markOwnerPurged(long threadId, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.comment_thread SET owner_purged_at = COALESCE(owner_purged_at, :now) WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("id", threadId)
                .update();
    }

    /** 글이 영구 삭제된 묶음 가운데 댓글이 모두 빠진 것을 지운다(매일 정리). */
    public int deleteEmptyPurgedThreads() {
        return jdbcClient.sql("""
                DELETE FROM kasl.comment_thread t
                 WHERE t.owner_purged_at IS NOT NULL
                   AND NOT EXISTS (SELECT 1 FROM kasl.comment c WHERE c.thread_id = t.id)
                """)
                .update();
    }

    /** 잠가 둔 댓글의 id. 내용을 비우면 표시도 지워지므로 지금 잠겨 있는 것만 나온다. */
    public List<Long> deleteHeldIds() {
        return jdbcClient
                .sql("SELECT id FROM kasl.comment WHERE delete_held_at IS NOT NULL AND status = 'DELETED' ORDER BY id")
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    /**
     * 글의 묶음을 지운다(댓글은 외래 키로 함께 지워진다).
     *
     * @return 함께 지운 댓글의 수. 한 문장의 SELECT는 지우기 전의 행을 보므로 지운 묶음의 댓글을 셀 수 있다
     */
    public int deleteThread(String ownerType, long ownerId) {
        return jdbcClient.sql("""
                WITH gone AS (DELETE FROM kasl.comment_thread WHERE owner_type = :type AND owner_id = :ownerId
                              RETURNING id)
                SELECT count(*) FROM kasl.comment WHERE thread_id IN (SELECT id FROM gone)
                """)
                .param("type", ownerType)
                .param("ownerId", ownerId)
                .query(Integer.class)
                .single();
    }

    /** 글마다의 공개 댓글 수. 기존 댓글도 숨긴 글({@code HIDE_ALL})과 공개 댓글이 없는 글은 결과에 없다. */
    public Map<Long, Integer> counts(String ownerType, Collection<Long> ownerIds) {
        Map<Long, Integer> counts = new LinkedHashMap<>();
        if (ownerIds.isEmpty()) {
            return counts;
        }
        jdbcClient.sql("""
                SELECT owner_id, public_count FROM kasl.comment_thread
                 WHERE owner_type = :type AND owner_id IN (:ids) AND public_count > 0
                   AND closed_mode IS DISTINCT FROM 'HIDE_ALL'
                """)
                .param("type", ownerType)
                .param("ids", List.copyOf(ownerIds))
                .query((result, rowNumber) -> counts.put(result.getLong(1), result.getInt(2)))
                .list();
        return counts;
    }

    // ---- 댓글 ----

    /** 댓글 하나. */
    public Optional<CommentRow> find(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + FROM + " WHERE c.id = :id")
                .param("id", id)
                .query(this::row)
                .optional();
    }

    /** 댓글 하나를 잠그고 읽는다. */
    public Optional<CommentRow> lock(long id) {
        return jdbcClient.sql("SELECT " + COLUMNS + FROM + " WHERE c.id = :id FOR UPDATE OF c")
                .param("id", id)
                .query(this::row)
                .optional();
    }

    /** 새 댓글. */
    public long insert(NewComment comment) {
        return jdbcClient
                .sql("""
                        INSERT INTO kasl.comment (thread_id, parent_id, depth, author_kind, nickname, password_hash, guest_email,
                                                  ip_hash, body, status, flag_reasons, flag_word, reply_notice,
                                                  created_at, status_changed_at)
                        VALUES (:threadId, :parentId, :depth, :authorKind, :nickname, :passwordHash, :guestEmail, :ipHash, :body,
                                :status, :flagReasons, :flagWord, :replyNotice, :now, :now)
                        RETURNING id
                        """)
                .param("threadId", comment.threadId())
                .param("parentId", comment.parentId())
                .param("depth", comment.parentId() == null ? 0 : 1)
                .param("authorKind", comment.authorKind())
                .param("nickname", comment.nickname())
                .param("passwordHash", comment.passwordHash())
                .param("guestEmail", comment.guestEmail())
                .param("ipHash", comment.ipHash())
                .param("body", comment.body())
                .param("status", comment.status())
                .param("flagReasons", comment.flagReasons()
                        .isEmpty()
                                ? null
                                : comment.flagReasons()
                                        .toArray(String[]::new))
                .param("flagWord", comment.flagWord())
                .param("replyNotice", comment.replyNotice())
                .param("now", Timestamp.from(comment.createdAt()))
                .query(Long.class)
                .single();
    }

    /** 원 댓글의 답글 수(지운 것 포함, 상한 검사). */
    public int replyCount(long parentId) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.comment WHERE parent_id = :id")
                .param("id", parentId)
                .query(Integer.class)
                .single();
    }

    /** 본문을 고친다. 상태와 대기 까닭을 함께 바꾼다. 본문의 버전이 오르는 곳은 여기뿐이다. */
    public void updateBody(long id, String body, String status, List<String> flagReasons, @Nullable String flagWord,
            Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.comment
                   SET body = :body, edited_at = :now,
                       status_changed_at = CASE WHEN status = :status THEN status_changed_at ELSE :now END,
                       status = :status, flag_reasons = :flagReasons, flag_word = :flagWord, version = version + 1,
                       body_version = body_version + 1
                 WHERE id = :id
                """)
                .param("body", body)
                .param("status", status)
                .param("flagReasons", flagReasons.isEmpty() ? null : flagReasons.toArray(String[]::new))
                .param("flagWord", flagWord)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 상태를 바꾼다(승인, 숨김, 되돌림). 공개가 되면 대기 까닭을 지운다. */
    public void setStatus(long id, String status, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.comment
                   SET status = :status, status_changed_at = :now, version = version + 1,
                       flag_reasons = CASE WHEN :status = 'PUBLISHED' THEN NULL ELSE flag_reasons END,
                       flag_word = CASE WHEN :status = 'PUBLISHED' THEN NULL ELSE flag_word END
                 WHERE id = :id
                """)
                .param("status", status)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
    }

    /** 관리자가 숨긴 사실을 작성자에게 알렸는지 적는다. 숨김을 풀 때 알릴지 정하는 데 쓴다. */
    public void setHideNotified(long id, boolean notified) {
        jdbcClient.sql("UPDATE kasl.comment SET hide_notified = :notified WHERE id = :id")
                .param("notified", notified)
                .param("id", id)
                .update();
    }

    /**
     * 지운다: 행은 남기고(답글 구조) 그 자리에서 내용·닉네임·비밀번호 해시·이메일·IP 해시를 비운다. 잠가 둔 댓글({@link #holdDelete})의 마무리도 이것이다.
     *
     * @param byReport
     *            신고로 지웠는지(자리 문구가 다르다)
     */
    public void softDelete(long id, boolean byReport, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.comment
                   SET status = 'DELETED', body = NULL, nickname = NULL, password_hash = NULL, guest_email = NULL,
                       reply_notice = false,
                       ip_hash = NULL, flag_reasons = NULL, flag_word = NULL, password_failed_count = 0,
                       password_locked_until = NULL, report_removed = report_removed OR :byReport,
                       delete_held_at = NULL, delete_held_by_author = false, status_changed_at = :now,
                       version = version + 1
                 WHERE id = :id
                """)
                .param("byReport", byReport)
                .param("now", Timestamp.from(now))
                .param("id", id)
                .update();
        jdbcClient.sql("DELETE FROM kasl.comment_delete_token WHERE comment_id = :id")
                .param("id", id)
                .update();
    }

    /**
     * 지운 것으로 하되 내용은 잠가 둔다(처리 중인 신고나 자동 삭제 보류가 걸린 댓글). 상태는 {@code DELETED}라 공개·작성자 쪽의 모든 경로가 지운 댓글로 다루고, 본문·닉네임·통지용
     * 이메일·IP 해시는 그 이유가 끝날 때까지 남는다({@link #softDelete}가 마무리한다). 더 쓸 일이 없는 비밀번호 해시와 삭제 확인 링크는 지금 지우고 답글 알림도 지금 끈다.
     *
     * @param byAuthor
     *            작성자의 삭제인지(본인 삭제, 삭제 확인 링크, 탈퇴의 "삭제"). 한 번 참이면 마무리할 때까지 참이다
     */
    public void holdDelete(long id, boolean byAuthor, Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.comment
                   SET status = 'DELETED', delete_held_at = COALESCE(delete_held_at, :now),
                       delete_held_by_author = delete_held_by_author OR :byAuthor, password_hash = NULL,
                       reply_notice = false,
                       flag_reasons = NULL, flag_word = NULL, password_failed_count = 0, password_locked_until = NULL,
                       status_changed_at = :now, version = version + 1
                 WHERE id = :id
                """)
                .param("now", Timestamp.from(now))
                .param("byAuthor", byAuthor)
                .param("id", id)
                .update();
        jdbcClient.sql("DELETE FROM kasl.comment_delete_token WHERE comment_id = :id")
                .param("id", id)
                .update();
    }

    // ---- 알림과 비회원의 이메일 ----

    /**
     * 이 댓글을 알림 묶음에 더했다고 적는다.
     *
     * @return 처음이면 참. 이미 적혀 있으면 거짓(고친 뒤 다시 승인된 댓글)
     */
    public boolean markNoticed(long id) {
        return jdbcClient.sql("UPDATE kasl.comment SET noticed = true WHERE id = :id AND NOT noticed")
                .param("id", id)
                .update() > 0;
    }

    /**
     * 댓글 하나의 답글 알림을 켜거나 끈다. 지우지 않은 원 댓글만.
     *
     * @return 그런 댓글이 있었으면 참
     */
    public boolean setReplyNotice(long id, boolean enabled) {
        return jdbcClient.sql("""
                UPDATE kasl.comment SET reply_notice = :enabled WHERE id = :id AND depth = 0 AND status <> 'DELETED'
                """)
                .param("enabled", enabled)
                .param("id", id)
                .update() > 0;
    }

    /** 글 하나의 댓글 알림(글쓴이가 받는 것)을 켜거나 끈다. */
    public void setAuthorNotice(long threadId, boolean enabled) {
        jdbcClient.sql("UPDATE kasl.comment_thread SET author_notice = :enabled WHERE id = :id")
                .param("enabled", enabled)
                .param("id", threadId)
                .update();
    }

    /**
     * 비회원이 남긴 이메일을 지운다(답글 알림도 함께). 그 주소로 보낸 삭제 확인 링크도 지운다. 댓글의 내용과 버전은 그대로다. 신고나 보류 때문에 내용을 남겨 둔 댓글에서도 주소는 지운다: 남기는 것은
     * 조치를 판단할 내용이고, 주소는 동의로만 가지고 있다.
     */
    public void removeGuestEmail(long id) {
        jdbcClient.sql("""
                UPDATE kasl.comment SET guest_email = NULL, reply_notice = false
                 WHERE id = :id AND author_kind = 'GUEST'
                """)
                .param("id", id)
                .update();
        jdbcClient.sql("DELETE FROM kasl.comment_delete_token WHERE comment_id = :id")
                .param("id", id)
                .update();
    }

    /** 신고 조치로 막거나 푼다. */
    public void setReportBlocked(long id, boolean blocked) {
        jdbcClient.sql("UPDATE kasl.comment SET report_blocked = :blocked, version = version + 1 WHERE id = :id")
                .param("blocked", blocked)
                .param("id", id)
                .update();
    }

    /**
     * 비밀번호를 비교하기 전에 시도 하나를 예약한다(한 문장의 조건부 UPDATE라 동시 요청이 행 잠금으로 줄을 선다). 잠겨 있으면 예약하지 않는다. 지난 잠금이 풀린 뒤 첫 시도는 1부터 다시 센다.
     * 한도 번째 시도를 예약하는 그 문장이 잠금도 건다: 진행 중인 시도가 맞든 틀리든 잠금 한 번에 비교하는 해시는 많아야 {@code limit}개다. 맞으면
     * {@link #clearPasswordFailures}로 되돌린다.
     *
     * @return 예약한 시도의 차례(1부터). 잠겨 있거나 비회원의 살아 있는 댓글이 아니면 비어 있다
     */
    public OptionalInt reservePasswordAttempt(long id, int limit, Instant now, Instant lockUntil) {
        return jdbcClient.sql("""
                UPDATE kasl.comment
                   SET password_failed_count = CASE WHEN password_locked_until IS NOT NULL THEN 1
                                                    ELSE password_failed_count + 1 END,
                       password_locked_until = CASE WHEN (CASE WHEN password_locked_until IS NOT NULL THEN 1
                                                               ELSE password_failed_count + 1 END) >= :limit
                                                    THEN CAST(:lockUntil AS timestamptz) ELSE NULL END
                 WHERE id = :id AND author_kind = 'GUEST' AND status <> 'DELETED'
                   AND (password_locked_until IS NULL OR password_locked_until <= :now)
                RETURNING password_failed_count
                """)
                .param("id", id)
                .param("limit", limit)
                .param("now", Timestamp.from(now))
                .param("lockUntil", Timestamp.from(lockUntil))
                .query(Integer.class)
                .optional()
                .map(OptionalInt::of)
                .orElse(OptionalInt.empty());
    }

    /** 비밀번호를 맞혔으니 센 것을 지운다. */
    public void clearPasswordFailures(long id) {
        jdbcClient.sql("""
                UPDATE kasl.comment SET password_failed_count = 0, password_locked_until = NULL
                 WHERE id = :id AND (password_failed_count > 0 OR password_locked_until IS NOT NULL)
                """)
                .param("id", id)
                .update();
    }

    // ---- 공개 목록 ----

    /** 공개 목록에 나오는 원 댓글의 수(보이거나, 보이는 답글이 있는 것). */
    public int countListedRoots(long threadId) {
        return jdbcClient.sql("""
                SELECT count(*)
                  FROM kasl.comment r
                 WHERE r.thread_id = :id AND r.depth = 0 AND %s
                """.formatted(listedRoot()))
                .param("id", threadId)
                .query(Integer.class)
                .single();
    }

    /** 공개 목록에 나오는 원 댓글 가운데 그 번호보다 앞에 있는 것의 수. 그 댓글이 든 쪽을 찾는 데 쓴다. */
    public int countListedRootsBefore(long threadId, long rootId) {
        return jdbcClient.sql("""
                SELECT count(*)
                  FROM kasl.comment r
                 WHERE r.thread_id = :id AND r.depth = 0 AND r.id < :rootId AND %s
                """.formatted(listedRoot()))
                .param("id", threadId)
                .param("rootId", rootId)
                .query(Integer.class)
                .single();
    }

    /** 공개 목록에 나오는 원 댓글 한 쪽(오래된 순). */
    public List<CommentRow> listedRoots(long threadId, long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl.comment r
                  JOIN kasl.comment_thread t ON t.id = r.thread_id
                 WHERE r.thread_id = :id AND r.depth = 0 AND %s
                 ORDER BY r.id
                 LIMIT :limit OFFSET :offset
                """.formatted(COLUMNS.replace("c.", "r."), listedRoot()))
                .param("id", threadId)
                .param("limit", limit)
                .param("offset", offset)
                .query(this::row)
                .list();
    }

    /** 원 댓글들의 답글(오래된 순). 보일지는 부른 쪽이 정한다. */
    public List<CommentRow> replies(Collection<Long> rootIds) {
        if (rootIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT " + COLUMNS + FROM + " WHERE c.parent_id IN (:ids) ORDER BY c.id")
                .param("ids", List.copyOf(rootIds))
                .query(this::row)
                .list();
    }

    private static String listedRoot() {
        return """
                (%s OR EXISTS (SELECT 1 FROM kasl.comment x WHERE x.parent_id = r.id AND %s))
                """.formatted(VISIBLE.formatted("r"), VISIBLE.formatted("x"));
    }

    // ---- 관리자 ----

    /**
     * 관리자 목록.
     *
     * @param filter
     *            조건
     * @param offset
     *            건너뛸 수
     * @param limit
     *            한 쪽 크기
     */
    public List<CommentRow> adminList(AdminFilter filter, long offset, int limit) {
        StringBuilder sql = new StringBuilder("SELECT " + COLUMNS + FROM + " WHERE ");
        Map<String, Object> params = new LinkedHashMap<>();
        appendFilter(sql, params, filter);
        sql.append(filter.status() != null && filter.status()
                .equals("PENDING") ? " ORDER BY c.created_at, c.id" : " ORDER BY c.id DESC");
        sql.append(" LIMIT :limit OFFSET :offset");
        params.put("limit", limit);
        params.put("offset", offset);
        return jdbcClient.sql(sql.toString())
                .params(params)
                .query(this::row)
                .list();
    }

    /** 관리자 목록의 전체 수. */
    public long adminCount(AdminFilter filter) {
        StringBuilder sql = new StringBuilder("SELECT count(*)" + FROM + " WHERE ");
        Map<String, Object> params = new LinkedHashMap<>();
        appendFilter(sql, params, filter);
        return jdbcClient.sql(sql.toString())
                .params(params)
                .query(Long.class)
                .single();
    }

    private static void appendFilter(StringBuilder sql, Map<String, Object> params, AdminFilter filter) {
        sql.append("t.owner_type IN (:types)");
        params.put("types", filter.types()
                .isEmpty() ? List.of("") : filter.types());
        if (filter.status() != null) {
            sql.append(" AND c.status = :status");
            params.put("status", filter.status());
        }
        if (filter.ownerId() != null && filter.ownerType() != null) {
            sql.append(" AND t.owner_type = :ownerType AND t.owner_id = :ownerId");
            params.put("ownerType", filter.ownerType());
            params.put("ownerId", filter.ownerId());
        }
        if (filter.ipHash() != null) {
            sql.append(" AND c.ip_hash = :ipHash");
            params.put("ipHash", filter.ipHash());
        }
        if (filter.pattern() != null) {
            // 작성자가 지웠지만 보류 때문에 남긴 댓글(잠근 댓글)은 목록에 내용과 작성자를 보이지 않으므로 그것으로 찾지 않는다
            sql.append("""
                     AND ((c.delete_held_at IS NULL AND (c.body ILIKE :pattern ESCAPE '\\'
                      OR c.nickname ILIKE :pattern ESCAPE '\\'
                    """);
            if (filter.members()) {
                sql.append("""
                         OR EXISTS (SELECT 1 FROM kasl.comment_member_author a
                          JOIN kasl.member m ON m.id = a.member_id
                         WHERE a.comment_id = c.id AND m.nickname ILIKE :pattern ESCAPE '\\')
                        """);
            }
            sql.append("))");
            params.put("pattern", filter.pattern());
            if (filter.number() != null) {
                sql.append(" OR c.id = :number");
                params.put("number", filter.number());
            }
            sql.append(")");
        }
    }

    /** IP 해시가 같은 댓글 수(관리자 큐의 "같은 방문자 n건"). */
    public Map<String, Integer> sameVisitorCounts(Collection<String> ipHashes) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        if (ipHashes.isEmpty()) {
            return counts;
        }
        jdbcClient.sql("SELECT ip_hash, count(*) FROM kasl.comment WHERE ip_hash IN (:hashes) GROUP BY ip_hash")
                .param("hashes", List.copyOf(ipHashes))
                .query((result, rowNumber) -> counts.put(result.getString(1), result.getInt(2)))
                .list();
        return counts;
    }

    /** 그때부터 쓰인 댓글의 수(대시보드의 "이번 주"). */
    public long countCreatedSince(Instant since) {
        return jdbcClient.sql("SELECT count(*) FROM kasl.comment WHERE created_at >= :since")
                .param("since", Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    /** 승인 대기의 수와 가장 오래된 시각(점검 알림). */
    public Optional<PendingSummary> pendingSummary() {
        return jdbcClient.sql("SELECT count(*), min(created_at) FROM kasl.comment WHERE status = 'PENDING'")
                .query((result, rowNumber) -> {
                    int count = result.getInt(1);
                    Timestamp oldest = result.getTimestamp(2);
                    return count == 0 || oldest == null ? null : new PendingSummary(count, oldest.toInstant());
                })
                .optional();
    }

    // ---- 정리 ----

    /**
     * 기한이 지난 작성자 IP 해시를 비운다. 처리 중인 신고나 자동 삭제 보류가 걸린 댓글의 것은 남긴다: 그것이 끝난 뒤의 실행이 비운다.
     *
     * @param pendingReportIds
     *            남길 댓글의 id(처리 중인 신고나 자동 삭제 보류가 걸린 것)
     */
    public int clearIpHashes(Instant before, Collection<Long> pendingReportIds) {
        return jdbcClient.sql("""
                UPDATE kasl.comment SET ip_hash = NULL
                 WHERE ip_hash IS NOT NULL AND created_at <= :before AND id NOT IN (:keep)
                """)
                .param("before", Timestamp.from(before))
                .param("keep", pendingReportIds.isEmpty() ? List.of(-1L) : List.copyOf(pendingReportIds))
                .update();
    }

    /**
     * 답글이 모두 빠진 자리 행을 지운다(지운 댓글, 신고로 지운 댓글). 처리 중인 신고나 자동 삭제 보류가 걸린 행은 남긴다.
     *
     * @param pendingReportIds
     *            남길 댓글의 id
     */
    public int deletePlaceholders(Collection<Long> pendingReportIds) {
        // 답글을 먼저 지워야 같은 정리에서 답글이 모두 빠진 원 댓글도 지울 수 있다(한 문장은 시작할 때의 행을 본다).
        int deleted = 0;
        for (int depth = 1; depth >= 0; depth--) {
            deleted += jdbcClient.sql("""
                    DELETE FROM kasl.comment c
                     WHERE c.status = 'DELETED' AND c.depth = :depth AND c.id NOT IN (:keep)
                       AND NOT EXISTS (SELECT 1 FROM kasl.comment x WHERE x.parent_id = c.id)
                    """)
                    .param("depth", depth)
                    .param("keep", pendingReportIds.isEmpty() ? List.of(-1L) : List.copyOf(pendingReportIds))
                    .update();
        }
        return deleted;
    }

    /** 댓글들이 속한 묶음의 id(탈퇴한 회원의 댓글을 비운 뒤 다시 셀 묶음). */
    public List<Long> threadIdsOf(Collection<Long> commentIds) {
        if (commentIds.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql("SELECT DISTINCT thread_id FROM kasl.comment WHERE id IN (:ids)")
                .param("ids", List.copyOf(commentIds))
                .query((result, rowNumber) -> result.getLong(1))
                .list();
    }

    // ---- 행 ----

    private ThreadRow thread(ResultSet result, int rowNumber) throws SQLException {
        Timestamp closed = result.getTimestamp("closed_at");
        String mode = result.getString("closed_mode");
        return new ThreadRow(result.getLong("id"), String.valueOf(result.getString("owner_type")), result.getLong(
                "owner_id"), result.getInt("public_count"), closed == null ? null : closed.toInstant(),
                mode == null ? CommentClosedMode.OPEN : CommentClosedMode.valueOf(mode),
                result.getString("closed_reason"), result.getBoolean("author_notice"));
    }

    private CommentRow row(ResultSet result, int rowNumber) throws SQLException {
        long parent = result.getLong("parent_id");
        Long parentId = result.wasNull() ? null : parent;
        Timestamp locked = result.getTimestamp("password_locked_until");
        Timestamp edited = result.getTimestamp("edited_at");
        Timestamp closed = result.getTimestamp("closed_at");
        Timestamp held = result.getTimestamp("delete_held_at");
        return new CommentRow(result.getLong("id"), result.getLong("thread_id"), String.valueOf(result.getString(
                "owner_type")), result.getLong("owner_id"), parentId, result.getInt("depth"), String.valueOf(
                        result
                                .getString("author_kind")),
                result.getString("nickname"), result.getString("password_hash"), result.getInt(
                        "password_failed_count"),
                locked == null ? null : locked.toInstant(), result.getString("guest_email"), result.getString(
                        "ip_hash"),
                result.getString("body"), String.valueOf(result.getString("status")), result.getBoolean(
                        "report_blocked"),
                result.getBoolean("report_removed"), result.getBoolean("author_hidden"), result.getBoolean("detached"),
                strings(result.getArray("flag_reasons")), result.getString("flag_word"), result.getTimestamp(
                        "created_at")
                        .toInstant(),
                edited == null ? null : edited.toInstant(), result.getTimestamp("status_changed_at")
                        .toInstant(),
                result.getLong("version"), result.getLong("body_version"), closed == null ? null : closed.toInstant(),
                held == null
                        ? null
                        : held.toInstant(),
                result.getBoolean("delete_held_by_author"), result.getBoolean("exposure_hidden"),
                result.getBoolean("reply_notice"), result.getBoolean("hide_notified"));
    }

    private static List<String> strings(@Nullable Array array) throws SQLException {
        if (array == null) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (Object value : (Object[]) array.getArray()) {
            values.add(String.valueOf(value));
        }
        return List.copyOf(values);
    }

    /** 묶음 행. 닫힘은 {@code closedAt}·{@code closedMode}·{@code closedReason}이 함께 있거나 함께 없다. */
    public record ThreadRow(long id, String ownerType, long ownerId, int publicCount, @Nullable Instant closedAt,
            CommentClosedMode closedMode, @Nullable String closedReason, boolean authorNotice) {

        /** 기존 댓글도 공개 목록에서 숨겼는지. */
        public boolean hidesAll() {
            return closedMode == CommentClosedMode.HIDE_ALL;
        }
    }

    /**
     * 댓글 행(묶음의 소유자와 닫힘을 함께 읽는다). {@code version}은 상태를 바꿀 때도 오르는 관리자 쪽의 버전이고, {@code bodyVersion}은 본문을 고칠 때만 올라 작성자와
     * 방문자의 화면에 준다.
     */
    public record CommentRow(long id, long threadId, String ownerType, long ownerId, @Nullable Long parentId,
            int depth, String authorKind, @Nullable String nickname, @Nullable String passwordHash,
            int passwordFailedCount, @Nullable Instant passwordLockedUntil, @Nullable String guestEmail,
            @Nullable String ipHash, @Nullable String body, String status, boolean reportBlocked,
            boolean reportRemoved, boolean authorHidden, boolean detached, List<String> flagReasons,
            @Nullable String flagWord, Instant createdAt, @Nullable Instant editedAt, Instant statusChangedAt,
            long version, long bodyVersion, @Nullable Instant threadClosedAt, @Nullable Instant deleteHeldAt,
            boolean deleteHeldByAuthor, boolean exposureHidden, boolean replyNotice, boolean hideNotified) {

        /** 지운 것으로 보이지만 신고나 자동 삭제 보류 때문에 내용을 잠가 둔 댓글인지. */
        public boolean deleteHeld() {
            return deleteHeldAt != null;
        }

        /** 공개 목록에 내용이 보이는 댓글인지. */
        public boolean shownInFull() {
            return status.equals("PUBLISHED") && !authorHidden && !detached && !reportBlocked && !reportRemoved;
        }

        /** 공개 목록에 보이는지(자리 문구 포함, 답글 여부는 따로). 개인정보 노출로 가린 댓글은 자리 문구로 보인다. */
        public boolean visible() {
            return (status.equals("PUBLISHED") && !authorHidden && !detached) || reportBlocked || reportRemoved
                    || exposureHidden;
        }
    }

    /** 새 댓글의 값. */
    public record NewComment(long threadId, @Nullable Long parentId, String authorKind, @Nullable String nickname,
            @Nullable String passwordHash, @Nullable String guestEmail, @Nullable String ipHash, String body,
            String status, List<String> flagReasons, @Nullable String flagWord, boolean replyNotice,
            Instant createdAt) {
    }

    /**
     * 관리자 목록의 조건. 볼 수 있는 소유자 종류만 넣는다.
     *
     * @param pattern
     *            내용과 작성자 닉네임에서 찾을 {@code LIKE} 패턴. 없으면 모두
     * @param number
     *            검색어가 숫자뿐일 때 함께 찾을 댓글 번호
     * @param members
     *            회원 모듈이 있어 회원 댓글의 닉네임도 찾는지
     */
    public record AdminFilter(List<String> types, @Nullable String status, @Nullable String ownerType,
            @Nullable Long ownerId, @Nullable String ipHash, @Nullable String pattern, @Nullable Long number,
            boolean members) {
    }

    /** 승인 대기의 수와 가장 오래된 시각. */
    public record PendingSummary(int count, Instant oldest) {
    }
}
