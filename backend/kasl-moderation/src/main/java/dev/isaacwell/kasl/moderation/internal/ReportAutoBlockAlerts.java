package dev.isaacwell.kasl.moderation.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 불법촬영물 등 신고를 접수하면서 바로 차단한 것을 운영 알림 메일로 묶어 알린다.
 *
 * <p>
 * 차단한 트랜잭션에서 {@code kasl.report_auto_block_alert}에 한 행을 넣고({@link #record}), 예약 작업이 5분마다 {@link #sendPending()}으로 쌓인 행을
 * 지우면서 읽어 받는 사람마다 메일 한 통({@code ops.report-auto-blocked})으로 알린다. 신고가 몰려도 받는 사람마다 5분에 한 통을 넘지 않는다. 관리자가 등록하거나 처리하면서 차단한
 * 것은 알리지 않는다.
 *
 * <p>
 * 행과 메일에는 시각과 건수만 둔다: 대상, 신고 내용, 사람의 정보는 넣지 않는다. 받는 사람이 없는 사이트에는 행을 넣지 않는다. 보내다 실패하면 트랜잭션이 되돌려져 행이 남고 다음 실행에서 다시 보낸다.
 */
public class ReportAutoBlockAlerts {

    /** 운영 알림의 종류. 메일 종류는 {@code ops.report-auto-blocked}다. */
    public static final String ALERT_KIND = "report-auto-blocked";

    private static final String SYSTEM_ACTOR = "report-auto-blocked-alert";

    private static final String MAIL = "kasl.mail.ops.report-auto-blocked.";

    private final JdbcClient jdbcClient;

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param jdbcClient
     *            DB 연결
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            감사 로그(묶어 보낸 기록)
     * @param transaction
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public ReportAutoBlockAlerts(JdbcClient jdbcClient, OpsAlerts opsAlerts, AuditLog auditLog,
            TransactionTemplate transaction, Clock clock) {
        this.jdbcClient = jdbcClient;
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    /**
     * 바로 차단한 신고 하나를 알림 대기열에 넣는다. 차단한 트랜잭션에서 부른다. 받는 사람이 없으면 넣지 않는다.
     *
     * @param blockedAt
     *            차단한 시각
     */
    void record(Instant blockedAt) {
        if (opsAlerts.recipientCount() == 0) {
            return;
        }
        jdbcClient.sql("INSERT INTO kasl.report_auto_block_alert (blocked_at) VALUES (:blockedAt)")
                .param("blockedAt", Timestamp.from(blockedAt))
                .update();
    }

    /**
     * 쌓인 차단을 지우면서 읽어 받는 사람마다 메일 한 통으로 알리고 감사 로그({@code report.auto-blocked-alert})에 적는다. 쌓인 것이 없으면 아무것도 하지 않는다. 받는 사람이
     * 없어졌으면 지우기만 한다.
     *
     * @return 이번에 알린 차단의 수(받는 사람이 없어 지우기만 했으면 0)
     */
    public int sendPending() {
        Integer sent = transaction.execute(status -> {
            List<Instant> blocked = jdbcClient.sql("DELETE FROM kasl.report_auto_block_alert RETURNING blocked_at")
                    .query((row, rowNumber) -> row.getTimestamp(1)
                            .toInstant())
                    .list()
                    .stream()
                    .sorted(Comparator.naturalOrder())
                    .toList();
            if (blocked.isEmpty() || opsAlerts.recipientCount() == 0) {
                return 0;
            }
            int recipients = opsAlerts.send(ALERT_KIND, MailTemplate.builder(MAIL + "subject")
                    .paragraph(MAIL + "body")
                    .fact(MAIL + "count", String.valueOf(blocked.size()))
                    .fact(MAIL + "first", KstTime.format(blocked.getFirst(), Locale.KOREAN))
                    .fact(MAIL + "last", KstTime.format(blocked.getLast(), Locale.KOREAN))
                    .paragraph(MAIL + "action")
                    .build());
            auditLog.record(AuditEntry.builder(ReportAuditAction.AUTO_BLOCKED_ALERT)
                    .actor(AuditActor.system(SYSTEM_ACTOR))
                    .detail("count", blocked.size())
                    .detail("recipients", recipients)
                    .detail("sent_at", clock.instant()
                            .toString())
                    .build());
            return blocked.size();
        });
        return sent == null ? 0 : sent;
    }
}
