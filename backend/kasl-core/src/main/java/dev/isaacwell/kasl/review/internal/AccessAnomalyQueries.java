package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditLogQuery.OffHours;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.review.ReviewViews.BulkView;
import dev.isaacwell.kasl.review.ReviewViews.DestructionEntry;
import dev.isaacwell.kasl.review.ReviewViews.IpLoginStat;
import dev.isaacwell.kasl.review.ReviewViews.NewIpLogin;
import dev.isaacwell.kasl.review.ReviewViews.OffHoursLogin;
import dev.isaacwell.kasl.review.ReviewViews.OffHoursPersonalData;
import dev.isaacwell.kasl.review.ReviewViews.PasskeyAnomaly;
import dev.isaacwell.kasl.review.ReviewViews.PersonalDataExportRecord;
import dev.isaacwell.kasl.review.ReviewViews.RepeatedFailure;
import dev.isaacwell.kasl.review.ReviewViews.ReviewActionCounts;
import dev.isaacwell.kasl.review.WorkCalendar;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;

/**
 * 접속기록 점검의 이상 징후 집계. 감사 로그({@code kasl_audit.audit_log})와 로그인 IP 표({@code kasl.admin_login_ip})를 SQL로 센다.
 *
 * <p>
 * 날짜와 시각은 모두 한국 시간으로 가른다. 기간은 시작 포함, 끝 제외다. 모든 조회가 {@code (action, occurred_at)} 인덱스를 탄다.
 */
public class AccessAnomalyQueries {

    /** 로그인 성공의 작업 종류. */
    static final String LOGIN = "auth.login";

    /** 인증 실패의 작업 종류: 로그인, 재인증, 복구 코드. */
    static final List<String> FAILURES = List.of("auth.login.failure", "auth.reauth.failure",
            "auth.recovery.request.failure");

    /** 개인정보 열람의 작업 종류. */
    static final List<String> PERSONAL_DATA = List.of("personal-data.list", "personal-data.view",
            "personal-data.export");

    private static final String KST = "(l.occurred_at AT TIME ZONE 'Asia/Seoul')";

    private static final String PERIOD = "l.occurred_at >= :from AND l.occurred_at < :to";

    private static final String REPEATED_FAILURES = """
            SELECT %s::date AS day, host(l.ip) AS ip, count(*) AS failures
              FROM kasl_audit.audit_log l
             WHERE l.action IN (:failures) AND %s AND l.ip IS NOT NULL
             GROUP BY 1, l.ip
            HAVING count(*) >= :threshold
            """.formatted(KST, PERIOD);

    private static final String SUBJECTS = "coalesce(cardinality(string_to_array(l.subject_ref, ',')), 0)";

    private static final String BULK_VIEWS = """
            SELECT %s::date AS day, l.actor_id, max(l.actor_name) AS actor_name, sum(%s) AS subjects,
                   count(*) AS requests
              FROM kasl_audit.audit_log l
             WHERE l.action IN (:personalData) AND %s AND l.actor_type = 'ADMIN' AND l.actor_id IS NOT NULL
             GROUP BY 1, l.actor_id
            HAVING sum(%s) >= :threshold
            """.formatted(KST, SUBJECTS, PERIOD, SUBJECTS);

    private static final String NEW_IPS = """
             FROM kasl.admin_login_ip i
             JOIN kasl.admin_user u ON u.id = i.admin_user_id
            WHERE i.first_seen_at >= :from AND i.first_seen_at < :to
              AND EXISTS (SELECT 1 FROM kasl.admin_login_ip o
                           WHERE o.admin_user_id = i.admin_user_id AND o.first_seen_at < i.first_seen_at)
            """;

    private final JdbcClient jdbcClient;

    private final ReviewSettings settings;

    private final WorkCalendar calendar;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     * @param settings
     *            이상 징후 기준
     * @param calendar
     *            근무 시간 외 판정(근무 시간, 주말, 공휴일과 사이트의 휴무일)
     */
    public AccessAnomalyQueries(JdbcClient jdbcClient, ReviewSettings settings, WorkCalendar calendar) {
        this.jdbcClient = jdbcClient;
        this.settings = settings;
        this.calendar = calendar;
    }

    // ---- 근무 시간 외 로그인 ----

    public long countOffHoursLogins(Instant from, Instant to) {
        OffHours offHours = calendar.offHours();
        SqlFragment query = SqlFragment.of("SELECT count(*)")
                .append(offHoursLogins(offHours));
        return offHours(jdbcClient.sql(query.sql()), offHours, from, to)
                .query(Long.class)
                .single();
    }

    public List<OffHoursLogin> offHoursLogins(Instant from, Instant to, int limit) {
        OffHours offHours = calendar.offHours();
        SqlFragment query = SqlFragment.of("""
                SELECT l.occurred_at, l.actor_id, l.actor_name, host(l.ip) AS ip
                """)
                .append(offHoursLogins(offHours))
                .append("""
                         ORDER BY l.id DESC
                         LIMIT :limit
                        """);
        return offHours(jdbcClient.sql(query.sql()), offHours, from, to)
                .param("limit", limit)
                .query((result, rowNumber) -> new OffHoursLogin(time(result, "occurred_at"), actorId(result),
                        result.getString("actor_name"), result.getString("ip")))
                .list();
    }

    // ---- 근무 시간 외 개인정보 열람·내려받기 ----

    public long countOffHoursPersonalData(Instant from, Instant to) {
        OffHours offHours = calendar.offHours();
        SqlFragment query = SqlFragment.of("SELECT count(*)")
                .append(offHoursPersonalData(offHours));
        return offHours(jdbcClient.sql(query.sql()), offHours, from, to)
                .param("personalData", PERSONAL_DATA)
                .query(Long.class)
                .single();
    }

    public List<OffHoursPersonalData> offHoursPersonalData(Instant from, Instant to, int limit) {
        OffHours offHours = calendar.offHours();
        SqlFragment query = SqlFragment
                .of("SELECT l.id, l.occurred_at, l.actor_id, l.actor_name, l.action, l.target_type, "
                        + SUBJECTS + """
                                 AS subjects,
                                       host(l.ip) AS ip
                                """)
                .append(offHoursPersonalData(offHours))
                .append("""
                         ORDER BY l.id DESC
                         LIMIT :limit
                        """);
        return offHours(jdbcClient.sql(query.sql()), offHours, from, to)
                .param("personalData", PERSONAL_DATA)
                .param("limit", limit)
                .query((result, rowNumber) -> new OffHoursPersonalData(result.getLong("id"), time(result,
                        "occurred_at"), actorId(result), result.getString("actor_name"), result.getString("action"),
                        result.getString("target_type"), result.getInt("subjects"), result.getString("ip")))
                .list();
    }

    // ---- 반복 실패 ----

    public long countRepeatedFailures(Instant from, Instant to) {
        return repeatedFailures(jdbcClient.sql("SELECT count(*) FROM (" + REPEATED_FAILURES + ") g"), from, to)
                .query(Long.class)
                .single();
    }

    public List<RepeatedFailure> repeatedFailures(Instant from, Instant to, int limit) {
        return repeatedFailures(jdbcClient.sql(REPEATED_FAILURES + " ORDER BY 1 DESC, 3 DESC, 2 LIMIT :limit"), from,
                to)
                .param("limit", limit)
                .query((result, rowNumber) -> new RepeatedFailure(result.getDate("day")
                        .toLocalDate(), result.getString("ip"), result.getLong("failures")))
                .list();
    }

    // ---- 대량 조회 ----

    public long countBulkViews(Instant from, Instant to) {
        return bulkViews(jdbcClient.sql("SELECT count(*) FROM (" + BULK_VIEWS + ") g"), from, to).query(Long.class)
                .single();
    }

    public List<BulkView> bulkViews(Instant from, Instant to, int limit) {
        return bulkViews(jdbcClient.sql(BULK_VIEWS + " ORDER BY 1 DESC, 4 DESC, 2 LIMIT :limit"), from, to)
                .param("limit", limit)
                .query((result, rowNumber) -> new BulkView(result.getDate("day")
                        .toLocalDate(), result.getLong("actor_id"), result.getString("actor_name"),
                        result.getLong("subjects"), result.getLong("requests")))
                .list();
    }

    // ---- 새 IP ----

    public long countNewIps(Instant from, Instant to) {
        return period(jdbcClient.sql("SELECT count(*)" + NEW_IPS), from, to).query(Long.class)
                .single();
    }

    public List<NewIpLogin> newIps(Instant from, Instant to, int limit) {
        return period(jdbcClient.sql("""
                SELECT i.first_seen_at, u.id, u.display_name, i.ip_key
                %s
                 ORDER BY i.first_seen_at DESC, u.id
                 LIMIT :limit
                """.formatted(NEW_IPS)), from, to)
                .param("limit", limit)
                .query((result, rowNumber) -> new NewIpLogin(time(result, "first_seen_at"), result.getLong("id"),
                        result.getString("display_name"), result.getString("ip_key")))
                .list();
    }

    // ---- IP별 로그인 현황 ----

    /**
     * IP별 로그인 성공과 인증 실패(마지막 기록이 최근인 것부터). 국내 여부는 부르는 쪽이 채운다. 국내인지는 DB가 알 수 없어 해외 IP를 모두 세려면 IP를 모두 읽어야 한다: 한 달 치의 IP마다
     * 한 줄이고 주소와 수만 담는다.
     */
    public List<IpLoginStat> loginsByIp(Instant from, Instant to) {
        return period(jdbcClient.sql("""
                SELECT host(l.ip) AS ip,
                       count(*) FILTER (WHERE l.action = :login) AS logins,
                       count(*) FILTER (WHERE l.action <> :login) AS failures,
                       count(DISTINCT l.actor_id) AS accounts,
                       max(l.occurred_at) AS last_seen_at
                  FROM kasl_audit.audit_log l
                 WHERE (l.action = :login OR l.action IN (:failures))
                   AND l.occurred_at >= :from AND l.occurred_at < :to
                   AND l.ip IS NOT NULL
                 GROUP BY l.ip
                 ORDER BY 5 DESC, 1
                """), from, to)
                .param("login", LOGIN)
                .param("failures", FAILURES)
                .query((result, rowNumber) -> new IpLoginStat(result.getString("ip"), null, result.getLong("logins"),
                        result.getLong("failures"), result.getLong("accounts"), time(result, "last_seen_at")))
                .list();
    }

    // ---- 개인정보 내려받기, 패스키 이상 ----

    public long countByAction(String action, Instant from, Instant to) {
        return period(jdbcClient.sql("""
                SELECT count(*)
                  FROM kasl_audit.audit_log l
                 WHERE l.action = :action AND %s
                """.formatted(PERIOD)), from, to)
                .param("action", action)
                .query(Long.class)
                .single();
    }

    /**
     * 파기 기록: 시스템이 남긴 자동 삭제 기록({@code *purge}), 관리자가 직접 파기한 폼 제출, 보류·신고가 끝나 파기한 것을 한국 날짜·작업·근거별로 묶는다. 보류가 끝나 파기한 것은 누가
     * 해제했든(관리자의 해제 직후, 매시 작업) 담는다: 남겨 둔 글의 영구 삭제 마무리({@code content.purge}의 {@code hold-released}), 잠가 둔 댓글의 내용
     * 파기({@code comment.held-purge}), 보류를 걸 때 뜬 사본의 파기({@code retention.hold.snapshot-destroy}). 기관 요청 서류의 만료 파기
     * ({@code file.vault.destroy})는 그 모듈의 자동 삭제 기록이 세므로 담지 않는다. 건수는 기록의 {@code count}·{@code rows}·{@code deleted_rows}
     * 중 있는 값, 없으면 기록 하나에 1건이다. 근거는 기록의 {@code reason}이나 {@code retention}이다.
     */
    public List<DestructionEntry> destructions(Instant from, Instant to) {
        return period(jdbcClient.sql("""
                SELECT (l.occurred_at AT TIME ZONE 'Asia/Seoul')::date AS day,
                       l.action AS action,
                       coalesce(l.detail ->> 'reason', l.detail ->> 'retention') AS basis,
                       sum(CASE WHEN jsonb_typeof(l.detail -> 'count') = 'number' THEN (l.detail ->> 'count')::numeric
                                WHEN jsonb_typeof(l.detail -> 'rows') = 'number' THEN (l.detail ->> 'rows')::numeric
                                WHEN jsonb_typeof(l.detail -> 'deleted_rows') = 'number'
                                     THEN (l.detail ->> 'deleted_rows')::numeric
                                ELSE 1 END)::bigint AS count
                  FROM kasl_audit.audit_log l
                 WHERE (l.actor_type = 'SYSTEM' AND l.action LIKE '%%purge'
                        OR l.action = 'form.submission.purge'
                        OR l.action = 'content.purge' AND l.detail ->> 'reason' = 'hold-released'
                        OR l.action = 'comment.held-purge'
                        OR l.action = 'retention.hold.snapshot-destroy')
                   AND %s
                 GROUP BY 1, 2, 3
                 ORDER BY 1, 2, 3
                """.formatted(PERIOD)), from, to)
                .query((result, rowNumber) -> new DestructionEntry(result.getObject("day", LocalDate.class),
                        result.getString("action"), result.getLong("count"), result.getString("basis")))
                .list();
    }

    public List<PersonalDataExportRecord> exports(Instant from, Instant to, int limit) {
        return period(jdbcClient.sql("""
                SELECT l.occurred_at, l.actor_id, l.actor_name, l.target_type, l.detail ->> 'reason' AS reason,
                       %s AS subjects
                  FROM kasl_audit.audit_log l
                 WHERE l.action = 'personal-data.export' AND %s
                 ORDER BY l.id DESC
                 LIMIT :limit
                """.formatted(SUBJECTS, PERIOD)), from,
                to)
                .param("limit", limit)
                .query((result, rowNumber) -> new PersonalDataExportRecord(time(result, "occurred_at"),
                        actorId(result), result.getString("actor_name"), result.getString("target_type"),
                        result.getString("reason"), result.getInt("subjects")))
                .list();
    }

    public List<PasskeyAnomaly> passkeyAnomalies(Instant from, Instant to, int limit) {
        return period(jdbcClient.sql("""
                SELECT l.occurred_at, l.actor_id, l.actor_name
                  FROM kasl_audit.audit_log l
                 WHERE l.action = 'auth.passkey.anomaly' AND %s
                 ORDER BY l.id DESC
                 LIMIT :limit
                """.formatted(PERIOD)), from,
                to)
                .param("limit", limit)
                .query((result, rowNumber) -> new PasskeyAnomaly(time(result, "occurred_at"), actorId(result),
                        result.getString("actor_name")))
                .list();
    }

    // ---- 조치 건수 ----

    /**
     * 기간 안의 조치: IP 차단 규칙 추가, 계정의 역할 변경, 계정 중지.
     */
    public ReviewActionCounts actions(Instant from, Instant to) {
        return period(jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE l.action = 'access.rule.add' AND l.detail ->> 'kind' = 'BLOCK'),
                       count(*) FILTER (WHERE l.action = 'auth.account.role-change'),
                       count(*) FILTER (WHERE l.action = 'auth.account.suspend')
                  FROM kasl_audit.audit_log l
                 WHERE l.action IN ('access.rule.add', 'auth.account.role-change', 'auth.account.suspend')
                   AND l.occurred_at >= :from AND l.occurred_at < :to
                """), from, to)
                .query((result, rowNumber) -> new ReviewActionCounts(result.getLong(1), result.getLong(2),
                        result.getLong(3)))
                .single();
    }

    private static SqlFragment offHoursLogins(OffHours offHours) {
        return SqlFragment.of("""
                 FROM kasl_audit.audit_log l
                WHERE l.action = '""" + LOGIN + "' AND " + PERIOD + " AND ")
                .append(offHours.sql("offHours"))
                .append("\n");
    }

    private static SqlFragment offHoursPersonalData(OffHours offHours) {
        return SqlFragment.of("""
                 FROM kasl_audit.audit_log l
                WHERE l.action IN (:personalData) AND\s""" + PERIOD + " AND l.actor_type = 'ADMIN' AND ")
                .append(offHours.sql("offHours"))
                .append("\n");
    }

    private static StatementSpec offHours(StatementSpec spec, OffHours offHours, Instant from, Instant to) {
        StatementSpec bound = period(spec, from, to);
        for (Map.Entry<String, Object> param : offHours.params("offHours")
                .entrySet()) {
            bound = bound.param(param.getKey(), param.getValue());
        }
        return bound;
    }

    private StatementSpec repeatedFailures(StatementSpec spec, Instant from, Instant to) {
        return period(spec, from, to).param("failures", FAILURES)
                .param("threshold", settings.repeatedFailureCount());
    }

    private StatementSpec bulkViews(StatementSpec spec, Instant from, Instant to) {
        return period(spec, from, to).param("personalData", PERSONAL_DATA)
                .param("threshold", settings.bulkViewSubjects());
    }

    private static StatementSpec period(StatementSpec spec, Instant from, Instant to) {
        return spec.param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to));
    }

    private static Instant time(ResultSet result, String column) throws SQLException {
        return result.getTimestamp(column)
                .toInstant();
    }

    private static @Nullable Long actorId(ResultSet result) throws SQLException {
        long id = result.getLong("actor_id");
        return result.wasNull() ? null : id;
    }
}
