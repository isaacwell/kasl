package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.moderation.ObjectionStatus;
import java.security.SecureRandom;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 조치에 대한 게시자의 의견: 제출할 수 있는 조치인지의 판정, 메일에 넣는 일회용 링크의 값, 의견의 저장과 회신. 잠금과 트랜잭션, 메일은 {@link Reports}가 맡는다.
 *
 * <p>
 * 의견은 조치(신고 행) 하나에 하나만 받는다. 법이 횟수와 기간을 정하지 않아 운영 기준으로 둔 값이라 법에서 온 값과 함께 두지 않는다. 임시조치의 기간을 연장하는 것은 새 조치가 아니다.
 *
 * <p>
 * 받지 않는 조치: 기관 등의 요청과 저작권 게시중단(각각의 이의신청·재개 요청 절차가 있다), 게시자에게 알리지 않은 조치(받는다고 표시하면 조치가 드러난다), 게시자가 스스로 삭제한 글.
 */
public class ReportObjections {

    /** 의견과 회신의 최대 글자 수. */
    public static final int MAX_LENGTH = 2000;

    /** 삭제한 글에 대한 의견을 받는 날수의 상한. */
    public static final int MAX_REMOVAL_DAYS = 180;

    /** 의견을 접수한 뒤 이 시간이 지나도록 회신하지 않으면 처리가 늦어지는 것으로 알린다. */
    static final Duration OVERDUE_AFTER = Duration.ofDays(3);

    /** 회원 게시자에게 보낸 값의 앞 글자. 화면과 서버가 로그인이 필요한 링크인지를 이것으로 안다. */
    static final String MEMBER_TOKEN = "m.";

    private static final String OBJECTION = """
            SELECT report_id, author_member_id, body, status, result, answer, submitted_at, answered_at, answered_by_name
              FROM kasl.report_objection
            """;

    private final JdbcClient jdbcClient;

    private final Supplier<Rules> rules;

    private final SecureRandom random = new SecureRandom();

    /**
     * @param jdbcClient
     *            DB 연결
     * @param rules
     *            의견을 받는 방법. 관리자가 사이트 설정에서 변경하므로 사용할 때마다 다시 읽는다
     */
    public ReportObjections(JdbcClient jdbcClient, Supplier<Rules> rules) {
        this.jdbcClient = jdbcClient;
        this.rules = rules;
    }

    /** 의견 제출 화면으로 의견을 받는지. */
    public boolean enabled() {
        return rules.get()
                .enabled();
    }

    /** 의견 제출 화면의 경로. 받지 않으면 {@code null}. */
    @Nullable
    String pagePath() {
        Rules now = rules.get();
        return now.enabled() ? now.pagePath() : null;
    }

    /**
     * 조치를 알리는 메일에 넣을 일회용 값을 만들고 해시만 저장한다. 앞에 만든 값은 무효가 된다(임시조치를 연장한 메일의 링크가 앞 메일의 링크를 대신한다).
     *
     * @param removed
     *            삭제한 조치인지. 삭제한 조치의 의견은 알린 날부터 사이트가 정한 날수까지 받는다
     * @param memberId
     *            게시자인 회원. 회원이 아니면 {@code null}
     * @return 받지 않는 사이트이거나 이미 의견을 제출한 조치이면 {@code null}
     */
    @Nullable
    Invitation invite(long reportId, boolean removed, @Nullable Long memberId, Instant now) {
        Rules current = rules.get();
        if (!current.enabled()) {
            return null;
        }
        byte[] raw = new byte[32];
        random.nextBytes(raw);
        String token = (memberId == null ? "" : MEMBER_TOKEN) + Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(raw);
        // 마지막 날의 자정까지 받는다: 메일에 날짜로 안내한다
        Instant until = removed
                ? KstTime.toDate(now)
                        .plusDays(current.removalDays() + 1L)
                        .atStartOfDay(KstTime.ZONE)
                        .toInstant()
                : null;
        int updated = jdbcClient.sql("""
                UPDATE kasl.report SET objection_token_hash = :hash, objection_token_expires_at = :until
                 WHERE id = :id AND legal_request_id IS NULL AND delete_requested_at IS NULL
                   AND NOT EXISTS (SELECT 1 FROM kasl.report_objection o WHERE o.report_id = :id)
                """)
                .param("hash", hash(token, memberId))
                .param("until", until == null ? null : Timestamp.from(until), Types.TIMESTAMP)
                .param("id", reportId)
                .update();
        return updated == 1 ? new Invitation(token, until, memberId != null) : null;
    }

    /**
     * 일회용 값의 해시. 회원 게시자의 값은 그 회원의 번호와 함께 해시한다: 다른 사람이 링크를 받아도 그 회원으로 로그인하지 않으면 맞지 않고, 누구의 링크인지를 따로 저장하지 않는다.
     */
    static String hash(String token, @Nullable Long memberId) {
        return Reports.sha256(token.startsWith(MEMBER_TOKEN) ? token + ":" + memberId : token);
    }

    /** 일회용 값으로 지금 의견을 제출할 수 있는 조치. 잘못된 값, 기한이 지난 값, 이미 사용한 값을 구분하지 않고 빈 값이다. */
    Optional<Long> findByToken(String hash, Instant now) {
        return jdbcClient.sql("""
                SELECT r.id FROM kasl.report r
                 WHERE r.objection_token_hash = :hash AND r.legal_request_id IS NULL AND r.delete_requested_at IS NULL
                   AND (r.status = 'BLOCKED' OR (r.status = 'REMOVED' AND r.objection_token_expires_at > :now))
                   AND NOT EXISTS (SELECT 1 FROM kasl.report_objection o WHERE o.report_id = r.id)
                """)
                .param("hash", hash)
                .param("now", Timestamp.from(now))
                .query(Long.class)
                .optional();
    }

    /**
     * 게시자가 그 글에 대한 의견을 지금 제출할 수 있는 조치.
     */
    Optional<Long> submittable(String targetType, long targetId, Instant now) {
        return enabled() ? submittable(rows(targetType, targetId), now) : Optional.empty();
    }

    private static Optional<Long> submittable(List<Row> rows, Instant now) {
        Optional<Row> removed = rows.stream()
                .filter(row -> "REMOVED".equals(row.status()))
                .findFirst();
        if (removed.isPresent()) {
            // 삭제한 글은 앞의 숨김 처리에 대한 의견을 더 받지 않는다. 메일로 알리면서 값을 만든 조치만 기한을 안다
            return removed.filter(row -> row.token() && row.objection() == null && row.tokenUntil() != null && row
                    .tokenUntil()
                    .isAfter(now))
                    .map(Row::reportId);
        }
        Optional<Row> invited = rows.stream()
                .filter(row -> row.token() && row.objection() == null)
                .findFirst();
        if (invited.isPresent()) {
            return invited.map(Row::reportId);
        }
        if (rows.stream()
                .anyMatch(row -> row.objection() != null)) {
            // 이미 숨김 처리된 글에 신고가 더 들어온 것은 게시자가 모른다: 새 의견을 받으면 신고가 더 있다는 것이 드러난다
            return Optional.empty();
        }
        return rows.stream()
                .filter(Row::told)
                .findFirst()
                .map(Row::reportId);
    }

    /**
     * 그 글의 조치마다의 의견 제출 상태. 의견을 받지 않는 조치는 없다.
     */
    Map<Long, ObjectionStatus> statuses(String targetType, long targetId, Instant now) {
        List<Row> rows = rows(targetType, targetId);
        Map<Long, ObjectionStatus> statuses = new HashMap<>();
        jdbcClient.sql(
                "SELECT report_id, status FROM kasl.report_objection WHERE target_type = :type AND target_id = :id")
                .param("type", targetType)
                .param("id", targetId)
                .query((result, rowNumber) -> Map.entry(result.getLong(1), ObjectionStatus.valueOf(String.valueOf(result
                        .getString(2)))))
                .list()
                .forEach(entry -> statuses.put(entry.getKey(), entry.getValue()));
        if (enabled()) {
            submittable(rows, now).ifPresent(id -> statuses.put(id, ObjectionStatus.AVAILABLE));
        }
        return statuses;
    }

    /** 그 글을 숨김 처리하고 있거나 삭제한 신고(최근 것부터). 의견을 받지 않는 조치는 뺀다. */
    private List<Row> rows(String targetType, long targetId) {
        return jdbcClient
                .sql("""
                        SELECT r.id, r.status, r.author_hide_notice = 'SENT' AS told, r.objection_token_hash IS NOT NULL AS token,
                               r.objection_token_expires_at, o.status AS objection
                          FROM kasl.report r
                          LEFT JOIN kasl.report_objection o ON o.report_id = r.id
                         WHERE r.target_type = :type AND r.target_id = :targetId AND r.status IN ('BLOCKED', 'REMOVED')
                           AND r.legal_request_id IS NULL AND r.delete_requested_at IS NULL
                         ORDER BY r.id DESC
                        """)
                .param("type", targetType)
                .param("targetId", targetId)
                .query((result, rowNumber) -> {
                    Timestamp until = result.getTimestamp(5);
                    return new Row(result.getLong(1), String.valueOf(result.getString(2)), result.getBoolean(3), result
                            .getBoolean(4), until == null ? null : until.toInstant(), result.getString(6));
                })
                .list();
    }

    /** 의견을 저장하고 일회용 값을 비운다. */
    void save(long reportId, @Nullable Long memberId, String body, String localeTag, Instant now) {
        jdbcClient.sql("""
                INSERT INTO kasl.report_objection (report_id, target_type, target_id, author_member_id, body, locale,
                                                   submitted_at)
                SELECT id, target_type, target_id, :memberId, :body, :locale, :now FROM kasl.report WHERE id = :id
                """)
                .param("memberId", memberId, Types.BIGINT)
                .param("body", body)
                .param("locale", localeTag)
                .param("now", Timestamp.from(now))
                .param("id", reportId)
                .update();
        clearToken(reportId);
    }

    /** 일회용 값을 비운다: 제출했거나 조치가 끝났다. */
    void clearToken(long reportId) {
        jdbcClient.sql("""
                UPDATE kasl.report SET objection_token_hash = NULL, objection_token_expires_at = NULL WHERE id = :id
                """)
                .param("id", reportId)
                .update();
    }

    /** 기한이 지난 일회용 값을 비운다. */
    void purgeTokens(Instant now) {
        jdbcClient.sql("""
                UPDATE kasl.report SET objection_token_hash = NULL, objection_token_expires_at = NULL
                 WHERE objection_token_expires_at <= :now
                """)
                .param("now", Timestamp.from(now))
                .update();
    }

    /** 그 조치에 대한 의견. */
    Optional<Objection> find(long reportId) {
        return jdbcClient.sql(OBJECTION + " WHERE report_id = :id")
                .param("id", reportId)
                .query(ReportObjections::objection)
                .optional();
    }

    /** 신고 상세에 표시할 의견: 그 신고의 의견, 없으면 같은 글의 다른 신고에 연결된 가장 최근 의견. */
    Optional<Objection> shownFor(long reportId, String targetType, long targetId) {
        return jdbcClient.sql(OBJECTION + """
                 WHERE target_type = :type AND target_id = :targetId
                 ORDER BY (report_id = :id) DESC, report_id DESC
                 LIMIT 1
                """)
                .param("type", targetType)
                .param("targetId", targetId)
                .param("id", reportId)
                .query(ReportObjections::objection)
                .optional();
    }

    /**
     * 회신을 저장한다.
     *
     * @return 회신을 기다리는 의견이 있었는지
     */
    boolean answer(long reportId, ReportObjectionResult result, String answer, long adminId, String adminName,
            Instant now) {
        return jdbcClient.sql("""
                UPDATE kasl.report_objection
                   SET status = 'ANSWERED', result = :result, answer = :answer, answered_at = :now,
                       answered_by = :adminId, answered_by_name = :adminName, version = version + 1
                 WHERE report_id = :id AND status = 'RECEIVED'
                """)
                .param("result", result.name())
                .param("answer", answer)
                .param("now", Timestamp.from(now))
                .param("adminId", adminId)
                .param("adminName", adminName)
                .param("id", reportId)
                .update() == 1;
    }

    /** 회신을 기다리는 의견의 수. */
    public int openCount() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.report_objection WHERE status = 'RECEIVED'")
                .query(Integer.class)
                .single();
    }

    private static Objection objection(ResultSet result, int rowNumber) throws SQLException {
        String outcome = result.getString("result");
        Timestamp answeredAt = result.getTimestamp("answered_at");
        return new Objection(result.getLong("report_id"), result.getObject("author_member_id", Long.class), String
                .valueOf(result.getString("body")), ObjectionStatus.valueOf(String.valueOf(result.getString("status"))),
                outcome == null ? null : ReportObjectionResult.valueOf(outcome), result.getString("answer"), result
                        .getTimestamp("submitted_at")
                        .toInstant(),
                answeredAt == null ? null : answeredAt.toInstant(), result.getString("answered_by_name"));
    }

    /**
     * 의견을 받는 방법.
     *
     * @param channel
     *            사이트가 정한 방법
     * @param removalDays
     *            삭제를 알린 날부터 의견을 받는 날수. 정하지 않았으면 0
     * @param pagePath
     *            의견 제출 화면의 경로. 설정하지 않았으면 {@code null}
     */
    public record Rules(ReportObjectionChannel channel, int removalDays, @Nullable String pagePath) {

        /** 의견 제출 화면으로 받는지. 화면의 경로를 설정에서 지웠거나 날수가 없으면 문의처로 안내한다. */
        boolean enabled() {
            return channel == ReportObjectionChannel.FORM && pagePath != null && removalDays > 0;
        }
    }

    /**
     * 메일에 넣을 링크의 값.
     *
     * @param token
     *            일회용 값. 저장하지 않는다
     * @param until
     *            의견을 받는 기한. 숨김 처리되어 있는 동안 받으면 {@code null}
     * @param member
     *            회원 게시자라 로그인이 필요한지
     */
    record Invitation(String token, @Nullable Instant until, boolean member) {

        @Override
        public String toString() {
            return "Invitation[member=" + member + "]";
        }
    }

    /** 의견 하나. */
    record Objection(long reportId, @Nullable Long memberId, String body, ObjectionStatus status,
            @Nullable ReportObjectionResult result, @Nullable String answer, Instant submittedAt,
            @Nullable Instant answeredAt, @Nullable String answeredByName) {
    }

    private record Row(long reportId, String status, boolean told, boolean token, @Nullable Instant tokenUntil,
            @Nullable String objection) {
    }
}
