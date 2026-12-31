package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 처리가 늦어지는 신고를 되풀이해 알린다.
 *
 * <p>
 * 불법촬영물 등의 신고는 "인식하면 지체 없이" 조치해야 하고(전기통신사업법 제22조의5 ①), 권리침해 삭제 요청도 "지체 없이" 조치해야 하며(정보통신망법 제44조의2 ②), 정식 신고의 처리 결과는
 * 신고일부터 14일 안에 알려야 한다(유통방지 고시 제5조 ③). 대시보드의 점검 알림은 관리자 화면을 열어야 보이므로, 판단을 기다린 지 오래된 신고와 통지 기한이 닥친 신고는 운영 알림 메일로도 날마다
 * 알린다.
 *
 * <ul>
 * <li><b>판단을 기다리는 신고</b>: 아직 아무도 처리하지 않은 신고({@code OPEN})와 신고로 바로 차단했지만 관리자가 판단하지 않은 신고({@code BLOCKED}, 자동 차단, 처리 기록
 * 없음). 불법촬영물 등 사유는 접수 뒤 {@link #ILLEGAL_FILMING_OVERDUE_AFTER}, 그 밖의 사유는 {@link #OVERDUE_AFTER}가 지나면 늦어진 것으로 본다.
 * <li><b>결과 통지 기한</b>: 처리 결과를 아직 알리지 않은 정식 신고 가운데 기한(연장했으면 연장한 날)이 {@link #NOTICE_MAIL_DAYS_BEFORE}일 안이거나 지난 것. 대시보드의
 * 점검 알림 {@code report-notice-due}는 그보다 이른 3일 전부터 뜬다.
 * <li><b>백업에서 복원한 저작권 게시중단</b>: 권리주장자의 소송 제기 통보가 복원으로 사라졌을 수 있는 것. 재개예정일에 글이 저절로 다시 공개되므로 그 전에 날마다
 * 알린다({@link LegalRequests#markResumesAfterRestore}).
 * </ul>
 *
 * <p>
 * "지체 없이"에는 법이 정한 시간이 없다. 여기의 기간은 처리 기한이 아니라 <b>알리는 기준</b>이고 KASL이 고른 값이라 {@code ComplianceDefaults}가 아니라 여기에
 * 둔다({@code DELETE_HOLD_ALERT_AFTER}와 같다). 메일에는 건수와 날짜만 넣는다(대상, 신고 내용, 사람의 정보는 넣지 않는다).
 */
public class ReportDeadlineAlerts {

    /** 불법촬영물 등 신고가 접수 뒤 이 시간이 지나도록 판단을 기다리면 알린다. */
    public static final Duration ILLEGAL_FILMING_OVERDUE_AFTER = Duration.ofHours(24);

    /** 그 밖의 사유의 신고가 접수 뒤 이 기간이 지나도록 처리를 기다리면 알린다. */
    public static final Duration OVERDUE_AFTER = Duration.ofDays(3);

    /** 정식 신고의 결과 통지 기한이 이 날수 안으로 다가오면 운영 알림 메일로 알린다(연장했으면 연장한 날 기준). */
    public static final int NOTICE_MAIL_DAYS_BEFORE = 2;

    /** 남아 있는 동안 운영 알림 메일을 다시 보내는 간격. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(1);

    /**
     * 접수하면서 차단하지 않고 알리기로 한 종류의 불법촬영물 등 신고가 남아 있는 동안 다시 알리는 간격. 자동 차단 상한을 넘은 신고({@link #MAIL_INTERVAL})보다 짧은 이유: 상한 안의
     * 신고는 이미 차단되어 있지만, 이 종류의 신고는 관리자가 판단하기 전에는 하나도 차단되지 않는다.
     */
    public static final Duration TARGET_POLICY_MAIL_INTERVAL = Duration.ofHours(1);

    /** 운영 알림 메일의 종류: 판단을 기다린 지 오래된 신고. 메일 종류는 {@code ops.report-overdue}다. */
    public static final String OVERDUE_KIND = "report-overdue";

    /** 운영 알림 메일의 종류: 결과 통지 기한이 닥친 정식 신고. 메일 종류는 {@code ops.report-notice-due}다. */
    public static final String NOTICE_DUE_KIND = "report-notice-due";

    /**
     * 운영 알림 메일의 종류: 자동 차단 상한을 넘었거나, 관리자가 이미 판단한 글이거나, 차단하지 않고 알리기로 한 종류라 막지 않은 불법촬영물 등 신고. 메일 종류는
     * {@code ops.report-not-blocked}다.
     */
    public static final String NOT_BLOCKED_KIND = "report-not-blocked";

    /** 운영 알림 메일의 종류: 백업에서 복원해 소송 제기 통보를 확인해야 하는 저작권 게시중단. 메일 종류는 {@code ops.copyright-resume-restored}다. */
    public static final String RESUME_RESTORED_KIND = "copyright-resume-restored";

    private static final String RESUME_RESTORED_MAIL = "kasl.mail.ops.copyright-resume-restored.";

    private static final String NOT_BLOCKED_MAIL = "kasl.mail.ops.report-not-blocked.";

    private static final String OVERDUE_MAIL = "kasl.mail.ops.report-overdue.";

    private static final String NOTICE_MAIL = "kasl.mail.ops.report-notice-due.";

    /** 관리자의 첫 판단을 기다리는 신고: 접수 상태이거나, 신고로 바로 차단했지만 아직 처리 기록이 없거나, 관리자가 판단할 때까지 막아 두었다. */
    private static final String UNDECIDED = """
            (status = 'OPEN' OR (status = 'BLOCKED' AND ((auto_blocked AND handled_at IS NULL)
                OR (illegal AND review_requested_on IS NULL AND legal_request_id IS NULL))))
            """;

    private final JdbcClient jdbcClient;

    private final LegalRequests legalRequests;

    private final @Nullable RepeatedOpsAlerts opsAlerts;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param legalRequests
     *            기관 등의 요청과 저작권 게시중단
     * @param opsAlerts
     *            되풀이해 알리는 운영 알림 메일. 없으면 메일로 알리지 않는다(점검 알림은 뜬다)
     * @param clock
     *            현재 시각의 출처
     */
    public ReportDeadlineAlerts(JdbcClient jdbcClient, LegalRequests legalRequests,
            @Nullable RepeatedOpsAlerts opsAlerts, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.legalRequests = legalRequests;
        this.opsAlerts = opsAlerts;
        this.clock = clock;
    }

    /**
     * 판단을 기다린 지 오래된 신고. 점검 알림과 운영 알림 메일이 쓴다.
     */
    public Overdue overdue() {
        Instant now = clock.instant();
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE illegal AND created_at <= :illegalBefore),
                       count(*) FILTER (WHERE NOT illegal AND created_at <= :otherBefore),
                       least(min(created_at) FILTER (WHERE (illegal AND created_at <= :illegalBefore)
                                                        OR (NOT illegal AND created_at <= :otherBefore)),
                             (SELECT min(submitted_at) FROM kasl.report_objection
                               WHERE status = 'RECEIVED' AND submitted_at <= :objectionBefore)),
                       (SELECT count(*) FROM kasl.report_objection
                         WHERE status = 'RECEIVED' AND submitted_at <= :objectionBefore)
                  FROM kasl.report
                 WHERE %s
                """.formatted(UNDECIDED))
                .param("objectionBefore", Timestamp.from(now.minus(ReportObjections.OVERDUE_AFTER)))
                .param("illegalBefore", Timestamp.from(now.minus(ILLEGAL_FILMING_OVERDUE_AFTER)))
                .param("otherBefore", Timestamp.from(now.minus(OVERDUE_AFTER)))
                .query((result, rowNumber) -> {
                    Timestamp oldest = result.getTimestamp(3);
                    return new Overdue(result.getInt(1), result.getInt(2), result.getInt(4), oldest == null
                            ? 0
                            : (int) Duration.between(oldest.toInstant(), now)
                                    .toDays());
                })
                .single();
    }

    /**
     * 바로 막지 않은 채 판단을 기다리는 불법촬영물 등 신고: 자동 차단 상한을 넘었거나, 관리자가 이미 판단한 글이다(판단한 뒤에 글이 고쳐졌을 수 있다). 그 글을 다른 신고(회원의 신고 등)가 이미
     * 막았으면 세지 않는다. 점검 알림과 운영 알림 메일이 쓴다.
     */
    public NotBlocked notBlocked() {
        return jdbcClient.sql("""
                SELECT count(*) FILTER (WHERE r.auto_block_skipped IN (:overLimit)),
                       count(*) FILTER (WHERE r.auto_block_skipped = :reviewed),
                       count(*) FILTER (WHERE r.auto_block_skipped = :targetPolicy), max(r.created_at)
                  FROM kasl.report r
                 WHERE r.status = 'OPEN' AND (r.auto_block_skipped IN (:overLimit)
                        OR r.auto_block_skipped IN (:reviewed, :targetPolicy))
                   AND NOT EXISTS (SELECT 1 FROM kasl.report b
                                    WHERE b.target_type = r.target_type AND b.target_id = r.target_id
                                      AND b.status = 'BLOCKED')
                """)
                .param("overLimit", Reports.SKIPPED_OVER_LIMIT)
                .param("reviewed", Reports.SKIPPED_REVIEWED)
                .param("targetPolicy", Reports.SKIPPED_TARGET_POLICY)
                .query((result, rowNumber) -> {
                    Timestamp latest = result.getTimestamp(4);
                    return new NotBlocked(result.getInt(1), result.getInt(2), result.getInt(3),
                            latest == null ? null : latest.toInstant());
                })
                .single();
    }

    /**
     * 처리 결과를 아직 알리지 않은 정식 신고 가운데 기한(연장했으면 연장한 날)이 {@link #NOTICE_MAIL_DAYS_BEFORE}일 안이거나 지난 것.
     */
    public NoticeDue noticeDue() {
        LocalDate today = KstTime.today(clock);
        return jdbcClient.sql("""
                SELECT count(*), count(*) FILTER (WHERE coalesce(notice_extended_until, notice_due_on) < :today),
                       min(coalesce(notice_extended_until, notice_due_on))
                  FROM kasl.report_contact
                 WHERE kind = 'ILLEGAL_FILMING_FORMAL' AND result_notified_at IS NULL
                   AND coalesce(notice_extended_until, notice_due_on) <= :soon
                """)
                .param("today", Date.valueOf(today))
                .param("soon", Date.valueOf(today.plusDays(NOTICE_MAIL_DAYS_BEFORE)))
                .query((result, rowNumber) -> {
                    Date earliest = result.getDate(3);
                    return new NoticeDue(result.getInt(1), result.getInt(2), earliest == null
                            ? null
                            : earliest.toLocalDate());
                })
                .single();
    }

    /**
     * 늦어지는 신고가 있으면 운영 알림 메일로 알린다. 처음 생겼을 때 한 번, 그 뒤로는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 한 번이다(감사 기록
     * {@code report.not-blocked-alert}·{@code report.overdue-alert}·{@code report.notice-due-alert}·{@code report.resume-restored-alert}의
     * 발송 시각으로 판단한다). 막지 않은 불법촬영물 등 신고는 글이 지금 보이는 상태라, 알린 뒤에 새로 들어온 것이 있으면 간격을 기다리지 않고 다음 실행에서 다시 알린다. 매시 작업이 부른다.
     *
     * @return 이번에 보낸 알림의 수(0~4)
     */
    public int alert() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return 0;
        }
        int sent = 0;
        String at = KstTime.format(clock.instant(), Locale.KOREAN);
        NotBlocked notBlocked = notBlocked();
        Instant latest = notBlocked.latest();
        if (notBlocked.count() > 0 && latest != null && sendNotBlocked(alerts, notBlocked, latest, at)) {
            sent++;
        }
        Overdue overdue = overdue();
        if (overdue.total() > 0) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("illegalFilming", overdue.illegalFilming());
            details.put("other", overdue.other());
            details.put("oldestDays", overdue.oldestDays());
            MailTemplate.Builder mail = MailTemplate.builder(OVERDUE_MAIL + "subject")
                    .paragraph(OVERDUE_MAIL + "body")
                    .fact("kasl.mail.ops.common.at", at)
                    .fact(OVERDUE_MAIL + "illegal-filming", String.valueOf(overdue.illegalFilming()))
                    .fact(OVERDUE_MAIL + "other", String.valueOf(overdue.other()));
            if (overdue.objections() > 0) {
                details.put("objections", overdue.objections());
                mail.fact(OVERDUE_MAIL + "objections", String.valueOf(overdue.objections()));
            }
            if (alerts.sendIfDue(ReportAuditAction.OVERDUE_ALERT, "report-overdue-alert", OVERDUE_KIND, MAIL_INTERVAL,
                    ReportContacts.PURGE_INTERVAL,
                    mail.fact(OVERDUE_MAIL + "oldest-days", String.valueOf(overdue.oldestDays()))
                            .paragraph(OVERDUE_MAIL + "action")
                            .build(),
                    details)) {
                sent++;
            }
        }
        NoticeDue due = noticeDue();
        if (due.count() > 0 && due.earliest() != null) {
            Map<String, Object> details = new LinkedHashMap<>();
            details.put("count", due.count());
            details.put("passed", due.passed());
            details.put("earliest", due.earliest()
                    .toString());
            if (alerts.sendIfDue(ReportAuditAction.NOTICE_DUE_ALERT, "report-notice-due-alert", NOTICE_DUE_KIND,
                    MAIL_INTERVAL, ReportContacts.PURGE_INTERVAL, MailTemplate.builder(NOTICE_MAIL + "subject")
                            .paragraph(NOTICE_MAIL + "body")
                            .fact("kasl.mail.ops.common.at", at)
                            .fact(NOTICE_MAIL + "count", String.valueOf(due.count()))
                            .fact(NOTICE_MAIL + "passed", String.valueOf(due.passed()))
                            .fact(NOTICE_MAIL + "earliest", KstTime.formatDate(due.earliest(), Locale.KOREAN))
                            .paragraph(NOTICE_MAIL + "action")
                            .build(),
                    details)) {
                sent++;
            }
        }
        DueCount restored = legalRequests.resumeRestored();
        if (restored.count() > 0 && restored.earliest() != null) {
            if (alerts.sendIfDue(ReportAuditAction.RESUME_RESTORED_ALERT, "report-resume-restored-alert",
                    RESUME_RESTORED_KIND, MAIL_INTERVAL, ReportContacts.PURGE_INTERVAL,
                    MailTemplate.builder(RESUME_RESTORED_MAIL + "subject")
                            .paragraph(RESUME_RESTORED_MAIL + "body")
                            .fact("kasl.mail.ops.common.at", at)
                            .fact(RESUME_RESTORED_MAIL + "count", String.valueOf(restored.count()))
                            .fact(RESUME_RESTORED_MAIL + "earliest", KstTime.formatDate(restored.earliest(),
                                    Locale.KOREAN))
                            .paragraph(RESUME_RESTORED_MAIL + "action")
                            .build(),
                    Map.of("count", restored.count(), "earliest", restored.earliest()
                            .toString()))) {
                sent++;
            }
        }
        return sent;
    }

    /**
     * 차단하지 않고 알리기로 한 종류의 불법촬영물 등 신고나 그 정식 신고서를 접수한 직후에 부른다. 매시 작업과 앞서 보낸 시각을 기다리지 않고 바로 알린다. 그 글을 다른 신고가 이미 차단했으면 보내지
     * 않는다.
     *
     * @return 알렸으면 참
     */
    public boolean alertNotBlockedNow() {
        RepeatedOpsAlerts alerts = opsAlerts;
        if (alerts == null || !alerts.enabled()) {
            return false;
        }
        Instant now = clock.instant();
        NotBlocked notBlocked = notBlocked();
        return notBlocked.targetPolicy() > 0 && sendNotBlocked(alerts, notBlocked, now, KstTime.format(now,
                Locale.KOREAN));
    }

    private static boolean sendNotBlocked(RepeatedOpsAlerts alerts, NotBlocked notBlocked, Instant latest,
            String at) {
        MailTemplate.Builder mail = MailTemplate.builder(NOT_BLOCKED_MAIL + "subject")
                .paragraph(NOT_BLOCKED_MAIL + "body")
                .fact("kasl.mail.ops.common.at", at)
                .fact(NOT_BLOCKED_MAIL + "count", String.valueOf(notBlocked.count()))
                .fact(NOT_BLOCKED_MAIL + "reviewed", String.valueOf(notBlocked.reviewed()));
        if (notBlocked.targetPolicy() > 0) {
            mail.fact(NOT_BLOCKED_MAIL + "target-policy", String.valueOf(notBlocked.targetPolicy()));
        }
        mail.paragraph(NOT_BLOCKED_MAIL + (notBlocked.targetPolicy() > 0 ? "action-hourly" : "action"));
        return alerts.sendIfDueOrNew(ReportAuditAction.NOT_BLOCKED_ALERT, "report-not-blocked-alert", NOT_BLOCKED_KIND,
                notBlocked.targetPolicy() > 0 ? TARGET_POLICY_MAIL_INTERVAL : MAIL_INTERVAL,
                ReportContacts.PURGE_INTERVAL, latest, mail.build(), Map.of("count", notBlocked.count(), "reviewed",
                        notBlocked.reviewed(), "targetPolicy", notBlocked.targetPolicy()));
    }

    /**
     * 바로 막지 않은 불법촬영물 등 신고의 요약.
     *
     * @param overLimit
     *            비회원 신고의 자동 차단 상한을 넘은 신고의 수
     * @param reviewed
     *            관리자가 이미 판단한 글의 신고의 수
     * @param targetPolicy
     *            차단하지 않고 알리기로 한 종류의 신고의 수
     * @param latest
     *            그 가운데 가장 늦게 접수한 시각. 없으면 {@code null}
     */
    public record NotBlocked(int overLimit, int reviewed, int targetPolicy, @Nullable Instant latest) {

        /** 막지 않은 신고의 수. */
        public int count() {
            return overLimit + reviewed + targetPolicy;
        }
    }

    /**
     * 판단을 기다린 지 오래된 신고의 요약.
     *
     * @param illegalFilming
     *            불법촬영물 등 신고 가운데 {@link #ILLEGAL_FILMING_OVERDUE_AFTER}가 지난 것의 수
     * @param other
     *            그 밖의 신고 가운데 {@link #OVERDUE_AFTER}가 지난 것의 수
     * @param objections
     *            접수하고 {@link ReportObjections#OVERDUE_AFTER}가 지나도록 회신하지 않은 게시자의 의견의 수
     * @param oldestDays
     *            그 가운데 가장 오래된 것이 접수된 뒤 지난 날수
     */
    public record Overdue(int illegalFilming, int other, int objections, int oldestDays) {

        /** 늦어진 신고와 의견의 수. */
        public int total() {
            return illegalFilming + other + objections;
        }
    }

    /**
     * 결과 통지 기한이 닥친 정식 신고의 요약.
     *
     * @param count
     *            기한이 {@link #NOTICE_MAIL_DAYS_BEFORE}일 안이거나 지난 신고의 수
     * @param passed
     *            그 가운데 기한이 이미 지난 신고의 수
     * @param earliest
     *            가장 이른 기한. 없으면 {@code null}
     */
    public record NoticeDue(int count, int passed, @Nullable LocalDate earliest) {
    }
}
