package dev.isaacwell.kasl.review.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.auth.AdminAccountStatus;
import dev.isaacwell.kasl.core.internal.Json;
import dev.isaacwell.kasl.mail.MailBatchResult;
import dev.isaacwell.kasl.review.AccessAnomalyKind;
import dev.isaacwell.kasl.review.AccountDecision;
import dev.isaacwell.kasl.review.MalwareScanKind;
import dev.isaacwell.kasl.review.PlanActionKind;
import dev.isaacwell.kasl.review.PlanItemStatus;
import dev.isaacwell.kasl.review.ReviewViews.AccessReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewItem;
import dev.isaacwell.kasl.review.ReviewViews.AccountReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.AnomalyCount;
import dev.isaacwell.kasl.review.ReviewViews.DormantKeepRecord;
import dev.isaacwell.kasl.review.ReviewViews.MalwareScanRecord;
import dev.isaacwell.kasl.review.ReviewViews.PlanActionView;
import dev.isaacwell.kasl.review.ReviewViews.PlanFollowUpCounts;
import dev.isaacwell.kasl.review.ReviewViews.PlanItemCounts;
import java.util.Collection;
import dev.isaacwell.kasl.review.ReviewViews.PlanReviewRecord;
import dev.isaacwell.kasl.review.ReviewViews.ReviewActionCounts;
import dev.isaacwell.kasl.review.ReviewViews.ReviewRetentionChange;
import dev.isaacwell.kasl.review.ReviewViews.ScaleDutyRecord;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeRecord;
import dev.isaacwell.kasl.review.ReviewViews.UsageNoticeTargetAnswer;
import dev.isaacwell.kasl.review.ScaleDuty;
import dev.isaacwell.kasl.review.ScaleDutyStatus;
import dev.isaacwell.kasl.review.UsageNoticeMethod;
import dev.isaacwell.kasl.review.UsageNoticeTarget;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingRecord;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 점검 기록 테이블({@code kasl_audit}의 {@code access_review}, {@code account_review}·{@code account_review_item},
 * {@code plan_review}·{@code plan_review_item}·{@code plan_review_action}, {@code usage_notice},
 * {@code privacy_training}·{@code privacy_training_attendee}, {@code dormant_account_keep}, {@code malware_scan_log})과
 * 점검 화면이 읽는 계정 모습의 접근.
 *
 * <p>
 * 기록 테이블은 {@code app}이 열을 지정한 INSERT와 SELECT만 할 수 있어 SQL로 다룬다. 지우는 것은 {@code SECURITY DEFINER} 함수 하나뿐이다.
 */
public class ReviewRecordRepository {

    /** 이행 점검 조치 기록의 줄을 세우는 잠금 번호("kaslplan"의 바이트). */
    private static final long PLAN_ACTION_LOCK = 0x6B61736C_706C616EL;

    /** 이용·제공 내역 통지 보내기의 줄을 세우는 잠금 번호("kaslunot"의 바이트). */
    private static final long USAGE_NOTICE_LOCK = 0x6B61736C_756E6F74L;

    private static final String ACCESS_COLUMNS = """
            id, reviewed_at, reviewer_id, reviewer_name, reviewer_role,
            period_from, period_to, opinion, server_access_checked, anomalies::text AS anomalies,
            actions::text AS actions
            """;

    private static final String ACCOUNT_COLUMNS = """
            id, reviewed_at, reviewer_id, reviewer_name, reviewer_role,
            opinion, kept_count, changed_count, suspended_count
            """;

    private static final String PLAN_COLUMNS = """
            id, reviewed_at, reviewed_on, reviewer_id, reviewer_name,
            reviewer_role, plan_version, checklist_revision, summary,
            (SELECT count(*) FROM kasl_audit.plan_review_item i
              WHERE i.plan_review_id = plan_review.id AND i.status = 'COMPLIANT') AS compliant_count,
            (SELECT count(*) FROM kasl_audit.plan_review_item i
              WHERE i.plan_review_id = plan_review.id AND i.status = 'INSUFFICIENT') AS insufficient_count,
            (SELECT count(*) FROM kasl_audit.plan_review_item i
              WHERE i.plan_review_id = plan_review.id AND i.status = 'NOT_APPLICABLE') AS not_applicable_count
            """;

    private static final String PLAN_ITEM_COLUMNS = """
            id, plan_review_id, item_key, item_no, item_title, basis, status, memo, action, action_due_on, group_key,
            check_key, check_text
            """;

    private static final String USAGE_NOTICE_COLUMNS = """
            u.id, u.recorded_at, u.noticed_on, u.method, u.channel, u.recipient_count, u.summary,
            u.recorded_by_id, u.recorded_by_name, u.recorded_by_role,
            b.total - b.sent - b.failed AS mail_pending, b.sent AS mail_sent, b.failed AS mail_failed
            """;

    private static final String USAGE_NOTICE_TARGET_COLUMNS = """
            id, recorded_at, for_year, target, counted_total, recorded_by_name, recorded_by_role
            """;

    private static final String SCALE_DUTY_COLUMNS = """
            id, recorded_at, duty, status, checked_on, recorded_by_name, recorded_by_role
            """;

    private static final String TRAINING_COLUMNS = """
            t.id, t.recorded_at, t.trained_on, t.other_audience, t.summary,
            t.recorded_by_id, t.recorded_by_name, t.recorded_by_role,
            ARRAY(SELECT a.display_name FROM kasl_audit.privacy_training_attendee a
                   WHERE a.privacy_training_id = t.id ORDER BY a.id) AS attendees
            """;

    private static final String KEEP_COLUMNS = """
            id, admin_user_id, display_name, role_name, reason, decided_at,
            next_notice_at, decided_by_name, decided_by_role
            """;

    private static final String ACCOUNTS_SQL = """
            SELECT u.id, u.username, u.display_name, u.admin_role_id, r.name AS role_name, r.system, u.status,
                   u.last_login_at, u.created_at, u.expires_on, u.version,
                   (SELECT count(*) FROM kasl.admin_credential c WHERE c.admin_user_id = u.id) AS passkey_count,
                   (SELECT min(c.created_at) FROM kasl.admin_credential c WHERE c.admin_user_id = u.id)
                       AS first_passkey_at,
                   (SELECT max(t.expires_at) FROM kasl.admin_token t
                     WHERE t.admin_user_id = u.id AND t.kind IN ('INVITE', 'RESET')
                       AND t.used_at IS NULL AND t.revoked_at IS NULL) AS link_expires_at,
                   (SELECT max(k.next_notice_at) FROM kasl_audit.dormant_account_keep k
                     WHERE k.admin_user_id = u.id) AS hidden_until
              FROM kasl.admin_user u
              JOIN kasl.admin_role r ON r.id = u.admin_role_id
             ORDER BY u.username
            """;

    private final JdbcClient jdbcClient;

    /**
     * @param jdbcClient
     *            {@code app} 계정의 연결
     */
    public ReviewRecordRepository(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    /** 점검 화면이 읽는 계정 한 행. */
    public record AccountRow(long id, String username, String displayName, long roleId, String roleName,
            boolean superAdmin, AdminAccountStatus status, @Nullable Instant lastLoginAt, Instant createdAt,
            @Nullable LocalDate expiresOn, long version, int passkeyCount, @Nullable Instant firstPasskeyAt,
            @Nullable Instant linkExpiresAt, @Nullable Instant hiddenUntil) {
    }

    // ---- 계정 ----

    /** 모든 계정(아이디 순). */
    public List<AccountRow> accounts() {
        return jdbcClient.sql(ACCOUNTS_SQL)
                .query(ReviewRecordRepository::mapAccount)
                .list();
    }

    /** 그 시각 뒤 관리자가 한 작업의 수(감사 로그의 작업 종류로 센다). */
    public long countAudit(List<String> actions, Instant since) {
        return jdbcClient.sql("""
                SELECT count(*) FROM kasl_audit.audit_log
                 WHERE action IN (:actions) AND occurred_at >= :since AND actor_type = 'ADMIN'
                """)
                .param("actions", actions)
                .param("since", Timestamp.from(since))
                .query(Long.class)
                .single();
    }

    /** 중지되지 않은 계정(사용 중 + 설정 대기)의 수. "계정이 1개일 때" 규칙에 쓴다. */
    public int usableAccountCount() {
        return jdbcClient.sql("SELECT count(*) FROM kasl.admin_user WHERE status <> 'DISABLED'")
                .query(Integer.class)
                .single();
    }

    /** 가장 먼저 만든 계정의 생성 시각. 계정이 없으면 빈 값. */
    public Optional<Instant> firstAccountCreatedAt() {
        return Optional.ofNullable(instant(jdbcClient.sql("SELECT min(created_at) FROM kasl.admin_user")
                .query(Timestamp.class)
                .optional()
                .orElse(null)));
    }

    // ---- 접속기록 점검 ----

    public long insertAccessReview(Instant reviewedAt, Reviewer reviewer, Instant from, Instant to, String opinion,
            boolean serverAccessChecked, Map<AccessAnomalyKind, Long> anomalies, ReviewActionCounts actions) {
        Map<String, Object> anomalyJson = new LinkedHashMap<>();
        anomalies.forEach((kind, count) -> anomalyJson.put(kind.name(), count));
        Map<String, Object> actionJson = new LinkedHashMap<>();
        actionJson.put("ipBlocks", actions.ipBlocks());
        actionJson.put("roleChanges", actions.roleChanges());
        actionJson.put("suspensions", actions.suspensions());
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.access_review (reviewed_at, reviewer_id, reviewer_name, reviewer_role,
                        period_from, period_to, opinion, server_access_checked, anomalies, actions)
                VALUES (:reviewedAt, :reviewerId, :reviewerName, :reviewerRole, :from, :to, :opinion,
                        :serverAccessChecked, CAST(:anomalies AS jsonb), CAST(:actions AS jsonb))
                RETURNING id
                """)
                .param("reviewedAt", Timestamp.from(reviewedAt))
                .param("reviewerId", reviewer.id())
                .param("reviewerName", reviewer.name())
                .param("reviewerRole", reviewer.role())
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .param("opinion", opinion)
                .param("serverAccessChecked", serverAccessChecked)
                .param("anomalies", Json.write(anomalyJson))
                .param("actions", Json.write(actionJson))
                .query(Long.class)
                .single();
    }

    public Optional<AccessReviewRecord> findAccessReview(long id) {
        return jdbcClient.sql("SELECT " + ACCESS_COLUMNS + " FROM kasl_audit.access_review WHERE id = :id")
                .param("id", id)
                .query(ReviewRecordRepository::mapAccessReview)
                .optional();
    }

    /** 가장 최근 접속기록 점검. */
    public Optional<AccessReviewRecord> lastAccessReview() {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.access_review
                 ORDER BY reviewed_at DESC, id DESC
                 LIMIT 1
                """.formatted(ACCESS_COLUMNS))
                .query(ReviewRecordRepository::mapAccessReview)
                .optional();
    }

    /**
     * 점검한 기간 하나.
     *
     * @param from
     *            시작(포함)
     * @param to
     *            끝(제외)
     */
    public record ReviewedPeriod(Instant from, Instant to) {
    }

    /** 접속기록을 점검한 기간 모두(시작이 이른 것부터). 겹치거나 떨어져 있을 수 있다. */
    public List<ReviewedPeriod> accessReviewPeriods() {
        return jdbcClient.sql("SELECT period_from, period_to FROM kasl_audit.access_review ORDER BY period_from")
                .query((result, row) -> new ReviewedPeriod(result.getTimestamp(1)
                        .toInstant(),
                        result.getTimestamp(2)
                                .toInstant()))
                .list();
    }

    public List<AccessReviewRecord> listAccessReviews(long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.access_review
                 ORDER BY reviewed_at DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(ACCESS_COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query(ReviewRecordRepository::mapAccessReview)
                .list();
    }

    public long countAccessReviews() {
        return count("kasl_audit.access_review");
    }

    /** 점검 일시가 기간 안인 접속기록 점검(오래된 것부터). */
    public List<AccessReviewRecord> accessReviewsBetween(Instant from, Instant to) {
        return jdbcClient.sql("SELECT " + ACCESS_COLUMNS + """
                 FROM kasl_audit.access_review
                WHERE reviewed_at >= :from AND reviewed_at < :to
                ORDER BY reviewed_at, id
                """)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(ReviewRecordRepository::mapAccessReview)
                .list();
    }

    // ---- 정기 권한 점검 ----

    public long insertAccountReview(Instant reviewedAt, Reviewer reviewer, @Nullable String opinion, int kept,
            int changed, int suspended) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.account_review (reviewed_at, reviewer_id, reviewer_name, reviewer_role,
                        opinion, kept_count, changed_count, suspended_count)
                VALUES (:reviewedAt, :reviewerId, :reviewerName, :reviewerRole, :opinion, :kept, :changed, :suspended)
                RETURNING id
                """)
                .param("reviewedAt", Timestamp.from(reviewedAt))
                .param("reviewerId", reviewer.id())
                .param("reviewerName", reviewer.name())
                .param("reviewerRole", reviewer.role())
                .param("opinion", opinion, Types.VARCHAR)
                .param("kept", kept)
                .param("changed", changed)
                .param("suspended", suspended)
                .query(Long.class)
                .single();
    }

    public void insertAccountReviewItem(long reviewId, AccountReviewItem item) {
        jdbcClient.sql("""
                INSERT INTO kasl_audit.account_review_item (account_review_id, admin_user_id, username,
                        display_name, role_name, decision, new_role_name, reason)
                VALUES (:reviewId, :accountId, :username, :displayName, :roleName, :decision, :newRoleName, :reason)
                """)
                .param("reviewId", reviewId)
                .param("accountId", item.accountId())
                .param("username", item.username())
                .param("displayName", item.displayName())
                .param("roleName", item.roleName())
                .param("decision", item.decision()
                        .name())
                .param("newRoleName", item.newRoleName(), Types.VARCHAR)
                .param("reason", item.reason())
                .update();
    }

    /** 가장 최근 권한 점검의 일시. */
    public Optional<Instant> lastAccountReviewAt() {
        return Optional.ofNullable(instant(jdbcClient.sql("SELECT max(reviewed_at) FROM kasl_audit.account_review")
                .query(Timestamp.class)
                .optional()
                .orElse(null)));
    }

    public Optional<AccountReviewRecord> findAccountReview(long id) {
        return withItems(jdbcClient.sql("SELECT " + ACCOUNT_COLUMNS + " FROM kasl_audit.account_review WHERE id = :id")
                .param("id", id)
                .query(ReviewRecordRepository::mapAccountReview)
                .list()).stream()
                .findFirst();
    }

    public List<AccountReviewRecord> listAccountReviews(long offset, int limit) {
        return withItems(jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.account_review
                 ORDER BY reviewed_at DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(ACCOUNT_COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query(ReviewRecordRepository::mapAccountReview)
                .list());
    }

    public long countAccountReviews() {
        return count("kasl_audit.account_review");
    }

    /** 점검 일시가 기간 안인 권한 점검(오래된 것부터, 계정별 결정 포함). */
    public List<AccountReviewRecord> accountReviewsBetween(Instant from, Instant to) {
        return withItems(jdbcClient.sql("SELECT " + ACCOUNT_COLUMNS + """
                 FROM kasl_audit.account_review
                WHERE reviewed_at >= :from AND reviewed_at < :to
                ORDER BY reviewed_at, id
                """)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(ReviewRecordRepository::mapAccountReview)
                .list());
    }

    // ---- 내부 관리계획 이행 점검 ----

    public long insertPlanReview(Instant reviewedAt, Reviewer reviewer, LocalDate reviewedOn,
            int planVersion, String checklistRevision, @Nullable String summary) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.plan_review (reviewed_at, reviewer_id, reviewer_name, reviewer_role,
                        reviewed_on, plan_version, checklist_revision, summary)
                VALUES (:reviewedAt, :reviewerId, :reviewerName, :reviewerRole, :reviewedOn, :planVersion,
                        :checklistRevision, :summary)
                RETURNING id
                """)
                .param("reviewedAt", Timestamp.from(reviewedAt))
                .param("reviewerId", reviewer.id())
                .param("reviewerName", reviewer.name())
                .param("reviewerRole", reviewer.role())
                .param("reviewedOn", Date.valueOf(reviewedOn))
                .param("planVersion", planVersion)
                .param("checklistRevision", checklistRevision)
                .param("summary", summary, Types.VARCHAR)
                .query(Long.class)
                .single();
    }

    /** 이행 점검의 항목 한 줄을 넣는다. */
    public void insertPlanReviewItem(long reviewId, PlanItemRow item) {
        jdbcClient.sql("""
                INSERT INTO kasl_audit.plan_review_item (plan_review_id, item_key, item_no, item_title, basis, status,
                        memo, action, action_due_on, group_key, check_key, check_text)
                VALUES (:reviewId, :key, :number, :title, :basis, :status, :memo, :action, :dueOn, :groupKey,
                        :checkKey, :checkText)
                """)
                .param("reviewId", reviewId)
                .param("key", item.key())
                .param("number", item.number())
                .param("title", item.title())
                .param("basis", item.basis())
                .param("status", item.status()
                        .name())
                .param("memo", item.memo(), Types.VARCHAR)
                .param("action", item.action(), Types.VARCHAR)
                .param("dueOn", item.actionDueOn() == null ? null : Date.valueOf(item.actionDueOn()), Types.DATE)
                .param("groupKey", item.groupKey())
                .param("checkKey", item.checkKey())
                .param("checkText", item.checkText())
                .update();
    }

    /** 이행 점검 항목 한 줄. {@code checkKey}가 같은 줄은 확인할 것 하나의 답을 호마다 펼친 것이라 답과 조치가 같다. */
    public record PlanItemRow(long id, long reviewId, String key, int number, String title, String basis,
            PlanItemStatus status, @Nullable String memo, @Nullable String action, @Nullable LocalDate actionDueOn,
            String groupKey, String checkKey, String checkText) {
    }

    /** 그 점검의 항목(호 순서). */
    public List<PlanItemRow> planReviewItems(long reviewId) {
        return jdbcClient.sql("SELECT " + PLAN_ITEM_COLUMNS + """
                 FROM kasl_audit.plan_review_item
                WHERE plan_review_id = :reviewId
                ORDER BY item_no, id
                """)
                .param("reviewId", reviewId)
                .query(ReviewRecordRepository::mapPlanItem)
                .list();
    }

    /** 점검일이 기간 안(양 끝 포함)인 이행 점검의 항목(점검 순서, 호 순서). */
    public List<PlanItemRow> planReviewItemsBetween(LocalDate from, LocalDate to) {
        return jdbcClient.sql("""
                SELECT i.id, i.plan_review_id, i.item_key, i.item_no, i.item_title, i.basis, i.status, i.memo,
                       i.action, i.action_due_on, i.group_key, i.check_key, i.check_text
                  FROM kasl_audit.plan_review_item i
                  JOIN kasl_audit.plan_review r ON r.id = i.plan_review_id
                 WHERE r.reviewed_on >= :from AND r.reviewed_on <= :to
                 ORDER BY r.reviewed_on, r.id, i.item_no, i.id
                """)
                .param("from", Date.valueOf(from))
                .param("to", Date.valueOf(to))
                .query(ReviewRecordRepository::mapPlanItem)
                .list();
    }

    /** 이행 점검 항목 한 줄. 없으면 비어 있다. */
    public Optional<PlanItemRow> findPlanReviewItem(long itemId) {
        return jdbcClient.sql("SELECT " + PLAN_ITEM_COLUMNS + """
                 FROM kasl_audit.plan_review_item
                WHERE id = :id
                """)
                .param("id", itemId)
                .query(ReviewRecordRepository::mapPlanItem)
                .optional();
    }

    /**
     * 이행 점검의 조치 기록을 줄 세운다(트랜잭션이 끝날 때 풀린다). {@code app}에 UPDATE 권한이 없어 행 잠금을 쓸 수 없으므로, 상태를 읽고 기록을 넣는 사이에 다른 관리자가 끼어들지 않게
     * 권고 잠금을 쓴다.
     */
    public void lockPlanActions() {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(:key)")
                .param("key", PLAN_ACTION_LOCK)
                .query((result, rowNumber) -> 0)
                .single();
    }

    /** 미흡 항목에 조치 기록 한 건을 덧붙인다. */
    public long insertPlanAction(long itemId, PlanActionKind kind, @Nullable LocalDate doneOn, @Nullable String doneBy,
            String note, @Nullable String evidence, @Nullable LocalDate newDueOn, Reviewer recorder) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.plan_review_action (plan_review_item_id, kind, done_on, done_by, note, evidence,
                        new_due_on, recorded_by_id, recorded_by_name, recorded_by_role)
                VALUES (:itemId, :kind, :doneOn, :doneBy, :note, :evidence, :newDueOn, :recorderId, :recorderName,
                        :recorderRole)
                RETURNING id
                """)
                .param("itemId", itemId)
                .param("kind", kind.name())
                .param("doneOn", doneOn == null ? null : Date.valueOf(doneOn), Types.DATE)
                .param("doneBy", doneBy, Types.VARCHAR)
                .param("note", note)
                .param("evidence", evidence, Types.VARCHAR)
                .param("newDueOn", newDueOn == null ? null : Date.valueOf(newDueOn), Types.DATE)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
    }

    /** 항목들의 조치 기록. 항목 id마다 적은 순서다. */
    public Map<Long, List<PlanActionView>> planActions(Collection<Long> itemIds) {
        Map<Long, List<PlanActionView>> byItem = new LinkedHashMap<>();
        if (itemIds.isEmpty()) {
            return byItem;
        }
        jdbcClient.sql("""
                SELECT id, plan_review_item_id, kind, recorded_at, recorded_by_name, recorded_by_role, done_on, done_by,
                       note, evidence, new_due_on
                  FROM kasl_audit.plan_review_action
                 WHERE plan_review_item_id IN (:itemIds)
                 ORDER BY id
                """)
                .param("itemIds", itemIds)
                .query((result, rowNumber) -> {
                    Date doneOn = result.getDate("done_on");
                    Date newDueOn = result.getDate("new_due_on");
                    byItem.computeIfAbsent(result.getLong("plan_review_item_id"), key -> new ArrayList<>())
                            .add(new PlanActionView(result.getLong("id"),
                                    PlanActionKind.valueOf(result.getString("kind")),
                                    required(result.getTimestamp("recorded_at")), result.getString("recorded_by_name"),
                                    result.getString("recorded_by_role"),
                                    doneOn == null ? null : doneOn.toLocalDate(), result.getString("done_by"),
                                    result.getString("note"), result.getString("evidence"),
                                    newDueOn == null ? null : newDueOn.toLocalDate()));
                    return 0;
                })
                .list();
        return byItem;
    }

    /** 가장 최근 이행 점검(점검일 순, 같은 날이면 나중에 적은 것). */
    public Optional<PlanReviewRecord> lastPlanReview() {
        return jdbcClient.sql("SELECT " + PLAN_COLUMNS + """
                 FROM kasl_audit.plan_review
                ORDER BY reviewed_on DESC, id DESC
                LIMIT 1
                """)
                .query(ReviewRecordRepository::mapPlanReview)
                .optional();
    }

    /** 그 점검의 바로 앞 이행 점검(점검일 순, 같은 날이면 먼저 적은 것). */
    public Optional<PlanReviewRecord> previousPlanReview(PlanReviewRecord review) {
        return jdbcClient.sql("SELECT " + PLAN_COLUMNS + """
                 FROM kasl_audit.plan_review
                WHERE (reviewed_on, id) < (:reviewedOn, :id)
                ORDER BY reviewed_on DESC, id DESC
                LIMIT 1
                """)
                .param("reviewedOn", Date.valueOf(review.reviewedOn()))
                .param("id", review.id())
                .query(ReviewRecordRepository::mapPlanReview)
                .optional();
    }

    /** 이 시각부터의 접속기록 점검 횟수와 마지막 점검 시각. 8호의 "이 사이트의 기록"에 쓴다. */
    public AccessReviewTally accessReviewsSince(@Nullable Instant since) {
        return jdbcClient.sql("""
                SELECT count(*) AS reviews, max(reviewed_at) AS last_at
                  FROM kasl_audit.access_review
                 WHERE reviewed_at >= :since
                """)
                .param("since", Timestamp.from(since == null ? Instant.EPOCH : since))
                .query((rs, row) -> new AccessReviewTally(rs.getLong("reviews"), instant(rs.getTimestamp("last_at"))))
                .single();
    }

    /** 접속기록 점검의 횟수와 마지막 시각. */
    public record AccessReviewTally(long count, @Nullable Instant lastAt) {
    }

    public Optional<PlanReviewRecord> findPlanReview(long id) {
        return jdbcClient.sql("SELECT " + PLAN_COLUMNS + " FROM kasl_audit.plan_review WHERE id = :id")
                .param("id", id)
                .query(ReviewRecordRepository::mapPlanReview)
                .optional();
    }

    /** 가장 최근 이행 점검의 점검일. */
    public Optional<LocalDate> lastPlanReviewedOn() {
        Date date = jdbcClient.sql("SELECT max(reviewed_on) FROM kasl_audit.plan_review")
                .query(Date.class)
                .optional()
                .orElse(null);
        return Optional.ofNullable(date == null ? null : date.toLocalDate());
    }

    /** 내부 관리계획을 처음 시행한 시각. 시행한 적이 없으면 빈 값. */
    public Optional<Instant> firstInternalPlanEffectiveFrom() {
        return Optional.ofNullable(instant(jdbcClient.sql("""
                SELECT min(effective_from) FROM kasl.policy_document
                 WHERE kind = 'INTERNAL_PLAN' AND status IN ('CURRENT', 'ARCHIVED')
                """)
                .query(Timestamp.class)
                .optional()
                .orElse(null)));
    }

    public List<PlanReviewRecord> listPlanReviews(long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.plan_review
                 ORDER BY reviewed_on DESC, id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(PLAN_COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query(ReviewRecordRepository::mapPlanReview)
                .list();
    }

    public long countPlanReviews() {
        return count("kasl_audit.plan_review");
    }

    /** 점검일이 기간 안(양 끝 포함)인 이행 점검(오래된 것부터). */
    public List<PlanReviewRecord> planReviewsBetween(LocalDate from, LocalDate to) {
        return jdbcClient.sql("SELECT " + PLAN_COLUMNS + """
                 FROM kasl_audit.plan_review
                WHERE reviewed_on >= :from AND reviewed_on <= :to
                ORDER BY reviewed_on, id
                """)
                .param("from", Date.valueOf(from))
                .param("to", Date.valueOf(to))
                .query(ReviewRecordRepository::mapPlanReview)
                .list();
    }

    // ---- 이용·제공 내역을 알릴 의무가 있는지의 답 ----

    public long insertUsageNoticeTarget(Reviewer recorder, int forYear, UsageNoticeTarget target, long countedTotal) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.usage_notice_target (for_year, target, counted_total, recorded_by_id,
                        recorded_by_name, recorded_by_role)
                VALUES (:forYear, :target, :countedTotal, :recorderId, :recorderName, :recorderRole)
                RETURNING id
                """)
                .param("forYear", forYear)
                .param("target", target.name())
                .param("countedTotal", countedTotal)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
    }

    /** 가장 최근 답(나중에 적은 것). */
    public Optional<UsageNoticeTargetAnswer> lastUsageNoticeTarget() {
        return usageNoticeTargets(1).stream()
                .findFirst();
    }

    /** 답(최근 것부터). */
    public List<UsageNoticeTargetAnswer> usageNoticeTargets(int limit) {
        return jdbcClient.sql("SELECT " + USAGE_NOTICE_TARGET_COLUMNS + """
                 FROM kasl_audit.usage_notice_target
                ORDER BY id DESC
                LIMIT :limit
                """)
                .param("limit", limit)
                .query(ReviewRecordRepository::mapUsageNoticeTarget)
                .list();
    }

    /** 적은 때가 기간 안인 답(오래된 것부터). */
    public List<UsageNoticeTargetAnswer> usageNoticeTargetsBetween(Instant from, Instant to) {
        return jdbcClient.sql("SELECT " + USAGE_NOTICE_TARGET_COLUMNS + """
                 FROM kasl_audit.usage_notice_target
                WHERE recorded_at >= :from AND recorded_at < :to
                ORDER BY id
                """)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(ReviewRecordRepository::mapUsageNoticeTarget)
                .list();
    }

    // ---- 규모에 따른 의무의 이행 ----

    public long insertScaleDuty(Reviewer recorder, ScaleDuty duty, ScaleDutyStatus status, LocalDate checkedOn) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.scale_duty_check (duty, status, checked_on, recorded_by_id, recorded_by_name,
                        recorded_by_role)
                VALUES (:duty, :status, :checkedOn, :recorderId, :recorderName, :recorderRole)
                RETURNING id
                """)
                .param("duty", duty.name())
                .param("status", status.name())
                .param("checkedOn", Date.valueOf(checkedOn))
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
    }

    /** 그 의무의 가장 최근 답. */
    public Optional<ScaleDutyRecord> lastScaleDuty(ScaleDuty duty) {
        return jdbcClient.sql("SELECT " + SCALE_DUTY_COLUMNS + """
                 FROM kasl_audit.scale_duty_check
                WHERE duty = :duty
                ORDER BY id DESC
                LIMIT 1
                """)
                .param("duty", duty.name())
                .query(ReviewRecordRepository::mapScaleDuty)
                .optional();
    }

    /** 답한 날이 기간 안(양 끝 포함)인 이행 기록(오래된 것부터). */
    public List<ScaleDutyRecord> scaleDutiesBetween(LocalDate from, LocalDate to) {
        return jdbcClient.sql("SELECT " + SCALE_DUTY_COLUMNS + """
                 FROM kasl_audit.scale_duty_check
                WHERE checked_on >= :from AND checked_on <= :to
                ORDER BY checked_on, id
                """)
                .param("from", Date.valueOf(from))
                .param("to", Date.valueOf(to))
                .query(ReviewRecordRepository::mapScaleDuty)
                .list();
    }

    // ---- 개인정보 이용·제공 내역 통지 기록 ----

    public long insertUsageNotice(Reviewer recorder, LocalDate noticedOn, UsageNoticeMethod method,
            @Nullable String channel, int recipientCount, String summary, @Nullable Long mailBatchId) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.usage_notice (noticed_on, method, channel, recipient_count, summary,
                        recorded_by_id, recorded_by_name, recorded_by_role, mail_batch_id)
                VALUES (:noticedOn, :method, :channel, :recipientCount, :summary, :recorderId, :recorderName,
                        :recorderRole, :batch)
                RETURNING id
                """)
                .param("noticedOn", Date.valueOf(noticedOn))
                .param("method", method.name())
                .param("channel", channel, Types.VARCHAR)
                .param("recipientCount", recipientCount)
                .param("summary", summary)
                .param("batch", mailBatchId, Types.BIGINT)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
    }

    public Optional<UsageNoticeRecord> findUsageNotice(long id) {
        return jdbcClient.sql("SELECT " + USAGE_NOTICE_COLUMNS + """
                 FROM kasl_audit.usage_notice u
                 LEFT JOIN kasl.mail_batch b ON b.id = u.mail_batch_id
                WHERE u.id = :id
                """)
                .param("id", id)
                .query(ReviewRecordRepository::mapUsageNotice)
                .optional();
    }

    /** 그 경로가 보낸 가장 최근 통지. */
    public Optional<UsageNoticeRecord> lastUsageNoticeSentBy(String channel) {
        return jdbcClient.sql("SELECT " + USAGE_NOTICE_COLUMNS + """
                 FROM kasl_audit.usage_notice u
                 LEFT JOIN kasl.mail_batch b ON b.id = u.mail_batch_id
                WHERE u.channel = :channel
                ORDER BY u.id DESC
                LIMIT 1
                """)
                .param("channel", channel)
                .query(ReviewRecordRepository::mapUsageNotice)
                .optional();
    }

    /**
     * 통지 보내기를 줄 세운다(트랜잭션이 끝날 때 풀린다). 처음 보내는 통지에는 잠글 행이 없고 {@code app}에 UPDATE 권한도 없어 권고 잠금을 쓴다.
     */
    public void lockUsageNoticeSending() {
        jdbcClient.sql("SELECT pg_advisory_xact_lock(:key)")
                .param("key", USAGE_NOTICE_LOCK)
                .query((result, rowNumber) -> 0)
                .single();
    }

    /** 가장 최근 통지일. 한 통도 전송되지 못한 이메일 통지는 알린 것이 아니므로 넣지 않는다. */
    public Optional<LocalDate> lastUsageNoticedOn() {
        Date date = jdbcClient.sql("""
                SELECT max(u.noticed_on)
                  FROM kasl_audit.usage_notice u
                  LEFT JOIN kasl.mail_batch b ON b.id = u.mail_batch_id
                 WHERE b.id IS NULL OR b.sent > 0 OR b.failed < b.total
                """)
                .query(Date.class)
                .optional()
                .orElse(null);
        return Optional.ofNullable(date == null ? null : date.toLocalDate());
    }

    public List<UsageNoticeRecord> listUsageNotices(long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.usage_notice u
                  LEFT JOIN kasl.mail_batch b ON b.id = u.mail_batch_id
                 ORDER BY u.noticed_on DESC, u.id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(USAGE_NOTICE_COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query(ReviewRecordRepository::mapUsageNotice)
                .list();
    }

    public long countUsageNotices() {
        return count("kasl_audit.usage_notice");
    }

    /** 통지일이 기간 안(양 끝 포함)인 통지 기록(오래된 것부터). */
    public List<UsageNoticeRecord> usageNoticesBetween(LocalDate from, LocalDate to) {
        return jdbcClient.sql("SELECT " + USAGE_NOTICE_COLUMNS + """
                 FROM kasl_audit.usage_notice u
                 LEFT JOIN kasl.mail_batch b ON b.id = u.mail_batch_id
                WHERE u.noticed_on >= :from AND u.noticed_on <= :to
                ORDER BY u.noticed_on, u.id
                """)
                .param("from", Date.valueOf(from))
                .param("to", Date.valueOf(to))
                .query(ReviewRecordRepository::mapUsageNotice)
                .list();
    }

    // ---- 개인정보취급자 교육 기록 ----

    /** 교육 한 번과 교육받은 관리자들을 넣는다. */
    public long insertPrivacyTraining(Reviewer recorder, LocalDate trainedOn, List<AccountRow> attendees,
            @Nullable String otherAudience, String summary) {
        long id = jdbcClient.sql("""
                INSERT INTO kasl_audit.privacy_training (trained_on, other_audience, summary, recorded_by_id,
                        recorded_by_name, recorded_by_role)
                VALUES (:trainedOn, :otherAudience, :summary, :recorderId, :recorderName, :recorderRole)
                RETURNING id
                """)
                .param("trainedOn", Date.valueOf(trainedOn))
                .param("otherAudience", otherAudience, Types.VARCHAR)
                .param("summary", summary)
                .param("recorderId", recorder.id())
                .param("recorderName", recorder.name())
                .param("recorderRole", recorder.role())
                .query(Long.class)
                .single();
        for (AccountRow attendee : attendees) {
            jdbcClient.sql("""
                    INSERT INTO kasl_audit.privacy_training_attendee (privacy_training_id, admin_user_id, display_name)
                    VALUES (:trainingId, :accountId, :displayName)
                    """)
                    .param("trainingId", id)
                    .param("accountId", attendee.id())
                    .param("displayName", attendee.displayName())
                    .update();
        }
        return id;
    }

    public Optional<PrivacyTrainingRecord> findPrivacyTraining(long id) {
        return jdbcClient.sql("SELECT " + TRAINING_COLUMNS + " FROM kasl_audit.privacy_training t WHERE t.id = :id")
                .param("id", id)
                .query(ReviewRecordRepository::mapTraining)
                .optional();
    }

    /** 교육받은 적이 있는 관리자 계정마다의 마지막 교육일(계정 id → 날짜). */
    public Map<Long, LocalDate> lastTrainedOnByAccount() {
        Map<Long, LocalDate> result = new LinkedHashMap<>();
        jdbcClient.sql("""
                SELECT a.admin_user_id, max(t.trained_on) AS trained_on
                  FROM kasl_audit.privacy_training_attendee a
                  JOIN kasl_audit.privacy_training t ON t.id = a.privacy_training_id
                 GROUP BY a.admin_user_id
                """)
                .query(row -> {
                    result.put(row.getLong("admin_user_id"), row.getDate("trained_on")
                            .toLocalDate());
                });
        return result;
    }

    /** 가장 최근 교육의 실시일. */
    public Optional<LocalDate> lastPrivacyTrainedOn() {
        Date date = jdbcClient.sql("SELECT max(trained_on) FROM kasl_audit.privacy_training")
                .query(Date.class)
                .optional()
                .orElse(null);
        return Optional.ofNullable(date == null ? null : date.toLocalDate());
    }

    public List<PrivacyTrainingRecord> listPrivacyTrainings(long offset, int limit) {
        return jdbcClient.sql("""
                SELECT %s
                  FROM kasl_audit.privacy_training t
                 ORDER BY t.trained_on DESC, t.id DESC
                 LIMIT :limit OFFSET :offset
                """.formatted(TRAINING_COLUMNS))
                .param("limit", limit)
                .param("offset", offset)
                .query(ReviewRecordRepository::mapTraining)
                .list();
    }

    public long countPrivacyTrainings() {
        return count("kasl_audit.privacy_training");
    }

    /** 실시일이 기간 안(양 끝 포함)인 교육 기록(오래된 것부터). */
    public List<PrivacyTrainingRecord> privacyTrainingsBetween(LocalDate from, LocalDate to) {
        return jdbcClient.sql("SELECT " + TRAINING_COLUMNS + """
                 FROM kasl_audit.privacy_training t
                WHERE t.trained_on >= :from AND t.trained_on <= :to
                ORDER BY t.trained_on, t.id
                """)
                .param("from", Date.valueOf(from))
                .param("to", Date.valueOf(to))
                .query(ReviewRecordRepository::mapTraining)
                .list();
    }

    // ---- 장기 미사용 계정의 유지 사유 ----

    public long insertDormantKeep(Instant decidedAt, AccountRow account, String reason, Instant nextNoticeAt,
            Reviewer decidedBy) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.dormant_account_keep (decided_at, admin_user_id, username, display_name,
                        role_name, reason, next_notice_at, decided_by_id, decided_by_name, decided_by_role)
                VALUES (:decidedAt, :accountId, :username, :displayName, :roleName, :reason, :nextNoticeAt,
                        :decidedById, :decidedByName, :decidedByRole)
                RETURNING id
                """)
                .param("decidedAt", Timestamp.from(decidedAt))
                .param("accountId", account.id())
                .param("username", account.username())
                .param("displayName", account.displayName())
                .param("roleName", account.roleName())
                .param("reason", reason)
                .param("nextNoticeAt", Timestamp.from(nextNoticeAt))
                .param("decidedById", decidedBy.id())
                .param("decidedByName", decidedBy.name())
                .param("decidedByRole", decidedBy.role())
                .query(Long.class)
                .single();
    }

    public Optional<DormantKeepRecord> findDormantKeep(long id) {
        return jdbcClient.sql("SELECT " + KEEP_COLUMNS + " FROM kasl_audit.dormant_account_keep WHERE id = :id")
                .param("id", id)
                .query(ReviewRecordRepository::mapKeep)
                .optional();
    }

    /** 결정 시각이 기간 안인 유지 사유(오래된 것부터). */
    public List<DormantKeepRecord> dormantKeepsBetween(Instant from, Instant to) {
        return jdbcClient.sql("SELECT " + KEEP_COLUMNS + """
                 FROM kasl_audit.dormant_account_keep
                WHERE decided_at >= :from AND decided_at < :to
                ORDER BY decided_at, id
                """)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(ReviewRecordRepository::mapKeep)
                .list();
    }

    // ---- 악성프로그램 검사 요약 ----

    /**
     * 검사 결과 한 줄을 넣는다. 같은 종류에 끝난 시각이 같은 줄이 이미 있으면 넣지 않는다.
     *
     * @return 넣었으면 참
     */
    public boolean insertMalwareScan(MalwareScanRecord record) {
        return jdbcClient.sql("""
                INSERT INTO kasl_audit.malware_scan_log (kind, started_at, finished_at, result, signature_version,
                        scanned_files, detections)
                VALUES (:kind, :startedAt, :finishedAt, :result, :signatureVersion, :scannedFiles, :detections)
                ON CONFLICT (kind, finished_at) DO NOTHING
                """)
                .param("kind", record.kind()
                        .name())
                .param("startedAt", timestamp(record.startedAt()), Types.TIMESTAMP)
                .param("finishedAt", Timestamp.from(record.finishedAt()))
                .param("result", record.result())
                .param("signatureVersion", record.signatureVersion(), Types.VARCHAR)
                .param("scannedFiles", record.scannedFiles(), Types.BIGINT)
                .param("detections", record.detections(), Types.INTEGER)
                .update() > 0;
    }

    /** 끝난 시각이 기간 안인 검사 요약(오래된 것부터). */
    public List<MalwareScanRecord> malwareScansBetween(Instant from, Instant to) {
        return jdbcClient.sql("""
                SELECT kind, started_at, finished_at, result, signature_version, scanned_files, detections
                  FROM kasl_audit.malware_scan_log
                 WHERE finished_at >= :from AND finished_at < :to
                 ORDER BY finished_at, id
                """)
                .param("from", Timestamp.from(from))
                .param("to", Timestamp.from(to))
                .query(ReviewRecordRepository::mapMalwareScan)
                .list();
    }

    /** 가장 오래된 검사 요약의 끝난 시각. 요약이 없으면 빈 값. */
    public Optional<Instant> firstMalwareScanAt() {
        return Optional.ofNullable(instant(jdbcClient.sql("SELECT min(finished_at) FROM kasl_audit.malware_scan_log")
                .query(Timestamp.class)
                .optional()
                .orElse(null)));
    }

    // ---- 파기 ----

    /**
     * 보관 기간이 지난 점검 기록을 종류 하나만 지운다. 종류별 하한은 DB 함수가 강제한다.
     *
     * @param kind
     *            종류({@code ReviewRecordKind}의 이름)
     * @param retention
     *            보관 기간(ISO-8601 기간)
     * @return 지운 행 수
     */
    public long purge(String kind, String retention) {
        return jdbcClient.sql("SELECT kasl_audit.purge_review_records(:kind, CAST(:retention AS interval))")
                .param("kind", kind)
                .param("retention", retention)
                .query(Long.class)
                .single();
    }

    /**
     * 이 설정들 가운데 가장 최근의 변경 기록({@code legal.retention.change}).
     *
     * @param settings
     *            설정 이름
     */
    public Optional<ReviewRetentionChange> lastRetentionChange(List<String> settings) {
        return jdbcClient.sql("""
                SELECT l.occurred_at, l.detail ->> 'setting' AS setting, l.detail ->> 'before' AS before_value,
                       l.detail ->> 'after' AS after_value
                  FROM kasl_audit.audit_log l
                 WHERE l.action = 'legal.retention.change' AND l.detail ->> 'setting' IN (:settings)
                 ORDER BY l.occurred_at DESC, l.id DESC
                 LIMIT 1
                """)
                .param("settings", settings)
                .query((rs, rowNumber) -> new ReviewRetentionChange(rs.getTimestamp("occurred_at")
                        .toInstant(), rs.getString("setting"), rs.getString("before_value"),
                        rs.getString("after_value")))
                .optional();
    }

    private long count(@CompileTimeConstant String table) {
        return jdbcClient.sql("SELECT count(*) FROM " + table)
                .query(Long.class)
                .single();
    }

    private List<AccountReviewRecord> withItems(List<AccountReviewRecord> reviews) {
        if (reviews.isEmpty()) {
            return reviews;
        }
        Map<Long, List<AccountReviewItem>> items = new LinkedHashMap<>();
        jdbcClient.sql("""
                SELECT account_review_id, admin_user_id, username, display_name, role_name, decision,
                       new_role_name, reason
                  FROM kasl_audit.account_review_item
                 WHERE account_review_id IN (:ids)
                 ORDER BY account_review_id, username, id
                """)
                .param("ids", reviews.stream()
                        .map(AccountReviewRecord::id)
                        .toList())
                .query((result, rowNumber) -> {
                    items.computeIfAbsent(result.getLong("account_review_id"), key -> new ArrayList<>())
                            .add(new AccountReviewItem(result.getLong("admin_user_id"), result.getString("username"),
                                    result.getString("display_name"), result.getString("role_name"),
                                    AccountDecision.valueOf(result.getString("decision")),
                                    result.getString("new_role_name"), result.getString("reason")));
                    return rowNumber;
                })
                .list();
        return reviews.stream()
                .map(review -> new AccountReviewRecord(review.id(), review.reviewedAt(), review.reviewerId(),
                        review.reviewerName(), review.reviewerRole(), review.opinion(), review.keptCount(),
                        review.changedCount(), review.suspendedCount(), items.getOrDefault(review.id(), List.of())))
                .toList();
    }

    private static AccountRow mapAccount(ResultSet result, int rowNumber) throws SQLException {
        Date expiresOn = result.getDate("expires_on");
        return new AccountRow(result.getLong("id"), result.getString("username"), result.getString("display_name"),
                result.getLong("admin_role_id"), result.getString("role_name"), result.getBoolean("system"),
                AdminAccountStatus.valueOf(result.getString("status")), instant(result.getTimestamp("last_login_at")),
                required(result.getTimestamp("created_at")), expiresOn == null ? null : expiresOn.toLocalDate(),
                result.getLong("version"), result.getInt("passkey_count"),
                instant(result.getTimestamp("first_passkey_at")), instant(result.getTimestamp("link_expires_at")),
                instant(result.getTimestamp("hidden_until")));
    }

    private static AccessReviewRecord mapAccessReview(ResultSet result, int rowNumber) throws SQLException {
        Map<String, Object> anomalies = Json.readObject(result.getString("anomalies"));
        List<AnomalyCount> counts = new ArrayList<>();
        for (AccessAnomalyKind kind : AccessAnomalyKind.values()) {
            counts.add(new AnomalyCount(kind, number(anomalies.get(kind.name()))));
        }
        Map<String, Object> actions = Json.readObject(result.getString("actions"));
        return new AccessReviewRecord(result.getLong("id"), required(result.getTimestamp("reviewed_at")),
                result.getLong("reviewer_id"), result.getString("reviewer_name"), result.getString("reviewer_role"),
                required(result.getTimestamp("period_from")), required(result.getTimestamp("period_to")),
                result.getString("opinion"), result.getBoolean("server_access_checked"), counts,
                new ReviewActionCounts(number(actions.get("ipBlocks")), number(actions.get("roleChanges")),
                        number(actions.get("suspensions"))));
    }

    private static AccountReviewRecord mapAccountReview(ResultSet result, int rowNumber) throws SQLException {
        return new AccountReviewRecord(result.getLong("id"), required(result.getTimestamp("reviewed_at")),
                result.getLong("reviewer_id"), result.getString("reviewer_name"), result.getString("reviewer_role"),
                result.getString("opinion"), result.getInt("kept_count"), result.getInt("changed_count"),
                result.getInt("suspended_count"), List.of());
    }

    private static PlanReviewRecord mapPlanReview(ResultSet result, int rowNumber) throws SQLException {
        return new PlanReviewRecord(result.getLong("id"), required(result.getTimestamp("reviewed_at")),
                result.getDate("reviewed_on")
                        .toLocalDate(),
                result.getLong("reviewer_id"), result.getString("reviewer_name"), result.getString("reviewer_role"),
                result.getInt("plan_version"), result.getString("checklist_revision"), result.getString("summary"),
                new PlanItemCounts(result.getInt("compliant_count"), result.getInt("insufficient_count"),
                        result.getInt("not_applicable_count")),
                PlanFollowUpCounts.NONE);
    }

    private static PlanItemRow mapPlanItem(ResultSet result, int rowNumber) throws SQLException {
        Date dueOn = result.getDate("action_due_on");
        return new PlanItemRow(result.getLong("id"), result.getLong("plan_review_id"), result.getString("item_key"),
                result.getInt("item_no"), result.getString("item_title"), result.getString("basis"),
                PlanItemStatus.valueOf(result.getString("status")), result.getString("memo"),
                result.getString("action"), dueOn == null ? null : dueOn.toLocalDate(), result.getString("group_key"),
                result.getString("check_key"), result.getString("check_text"));
    }

    private static UsageNoticeTargetAnswer mapUsageNoticeTarget(ResultSet result, int rowNumber)
            throws SQLException {
        return new UsageNoticeTargetAnswer(result.getLong("id"), required(result.getTimestamp("recorded_at")),
                result.getInt("for_year"), UsageNoticeTarget.valueOf(result.getString("target")),
                result.getLong("counted_total"), result.getString("recorded_by_name"),
                result.getString("recorded_by_role"));
    }

    private static ScaleDutyRecord mapScaleDuty(ResultSet result, int rowNumber) throws SQLException {
        return new ScaleDutyRecord(result.getLong("id"), required(result.getTimestamp("recorded_at")),
                ScaleDuty.valueOf(result.getString("duty")), ScaleDutyStatus.valueOf(result.getString("status")),
                result.getDate("checked_on")
                        .toLocalDate(),
                result.getString("recorded_by_name"), result.getString("recorded_by_role"));
    }

    private static UsageNoticeRecord mapUsageNotice(ResultSet result, int rowNumber) throws SQLException {
        return new UsageNoticeRecord(result.getLong("id"), required(result.getTimestamp("recorded_at")),
                result.getDate("noticed_on")
                        .toLocalDate(),
                UsageNoticeMethod.valueOf(result.getString("method")), result.getString("channel"),
                result.getInt("recipient_count"), result.getString("summary"), result.getLong("recorded_by_id"),
                result.getString("recorded_by_name"), result.getString("recorded_by_role"),
                result.getObject("mail_sent") == null
                        ? null
                        : new MailBatchResult(result.getInt("mail_pending"), result.getInt("mail_sent"), result
                                .getInt("mail_failed")));
    }

    private static PrivacyTrainingRecord mapTraining(ResultSet result, int rowNumber) throws SQLException {
        return new PrivacyTrainingRecord(result.getLong("id"), required(result.getTimestamp("recorded_at")),
                result.getDate("trained_on")
                        .toLocalDate(),
                List.of((String[]) result.getArray("attendees")
                        .getArray()),
                result.getString("other_audience"), result.getString("summary"), result.getLong("recorded_by_id"),
                result.getString("recorded_by_name"), result.getString("recorded_by_role"));
    }

    private static DormantKeepRecord mapKeep(ResultSet result, int rowNumber) throws SQLException {
        return new DormantKeepRecord(result.getLong("id"), result.getLong("admin_user_id"),
                result.getString("display_name"), result.getString("role_name"), result.getString("reason"),
                required(result.getTimestamp("decided_at")), required(result.getTimestamp("next_notice_at")),
                result.getString("decided_by_name"), result.getString("decided_by_role"));
    }

    private static MalwareScanRecord mapMalwareScan(ResultSet result, int rowNumber) throws SQLException {
        long files = result.getLong("scanned_files");
        boolean noFiles = result.wasNull();
        int detections = result.getInt("detections");
        boolean noDetections = result.wasNull();
        return new MalwareScanRecord(MalwareScanKind.valueOf(result.getString("kind")),
                instant(result.getTimestamp("started_at")), required(result.getTimestamp("finished_at")),
                result.getString("result"), result.getString("signature_version"), noFiles ? null : files,
                noDetections ? null : detections);
    }

    private static long number(@Nullable Object value) {
        return value instanceof Number number ? number.longValue() : 0L;
    }

    private static @Nullable Timestamp timestamp(@Nullable Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    private static @Nullable Instant instant(@Nullable Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Instant required(@Nullable Timestamp timestamp) {
        if (timestamp == null) {
            throw new IllegalStateException("시각이 비어 있습니다");
        }
        return timestamp.toInstant();
    }
}
