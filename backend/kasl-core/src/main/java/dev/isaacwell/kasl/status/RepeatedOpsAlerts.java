package dev.isaacwell.kasl.status;

import dev.isaacwell.kasl.audit.AuditActionType;
import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 남아 있는 동안 되풀이해 알리는 운영 알림 메일 (여러 영역이 함께 쓴다).
 *
 * <p>
 * "지워지지 않고 남아 있는 것", "기한이 다가오는 것"처럼 사람이 처리할 때까지 이어지는 상태를 알린다: 처음 생겼을 때 한 번, 그 뒤로는 남아 있는 동안 정해진 간격마다 한 번이다. "이미 알렸는가"는
 * 감사 로그의 발송 기록(종류마다 하나의 감사 기록 종류, 상세의 {@code sent_at})으로 판단한다: 앱이 다시 떠도, 앱이 여러 개여도 같은 간격 안에 두 번 나가지
 * 않는다({@link HostJobAlerts}와 같은 방식). 기준은 감사 로그의 기록 시각이 아니라 이 앱의 시계로 적은 발송 시각이다.
 *
 * <p>
 * 받는 사람을 설정하지 않은 사이트에는 보내지 않고 기록도 남기지 않는다(점검 알림은 뜬다). 본문에는 건수와 날짜만 넣는다: 대상, 내용, 사람의 정보는 넣지 않는다({@link OpsAlerts}).
 */
public class RepeatedOpsAlerts {

    /** 상세에 적는 발송 시각의 이름. */
    public static final String SENT_AT = "sent_at";

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public RepeatedOpsAlerts(OpsAlerts opsAlerts, AuditLog auditLog, PlatformTransactionManager transactionManager,
            Clock clock) {
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 받는 사람이 있는지. 없으면 알릴 값을 세지 않아도 된다.
     */
    public boolean enabled() {
        return opsAlerts.recipientCount() > 0;
    }

    /**
     * 마지막으로 알린 뒤 간격이 지났으면 운영 알림 메일을 보내고 발송을 감사 로그에 적는다.
     *
     * @param action
     *            이 알림의 발송을 적는 감사 기록 종류(알림마다 하나)
     * @param actor
     *            감사 기록의 시스템 행위자 이름(예: {@code report-hold-alert})
     * @param kind
     *            운영 알림의 종류. 메일 종류는 {@code ops.<kind>}가 된다
     * @param interval
     *            다시 알리는 간격
     * @param slack
     *            알림을 살피는 예약 작업의 실행 간격. 그만큼 일찍 "간격이 지났다"고 본다(작업의 흔들림으로 한 번을 건너뛰지 않게)
     * @param template
     *            메일의 내용
     * @param details
     *            감사 기록의 상세(건수 등). 사람의 정보는 넣지 않는다
     * @return 이번에 알렸으면 참
     */
    public boolean sendIfDue(AuditActionType action, String actor, String kind, Duration interval, Duration slack,
            MailTemplate template, Map<String, Object> details) {
        return send(action, actor, kind, interval, slack, null, template, details);
    }

    /**
     * {@link #sendIfDue}와 같되, 마지막으로 알린 뒤에 새로 생긴 것이 있으면 간격과 관계없이 보낸다. 하루를 기다리면 안 되는 일(지금 바로 확인해야 하는 신고 등)에 쓴다.
     *
     * @param latest
     *            알릴 것 가운데 가장 늦게 생긴 것의 시각. 마지막 발송 시각보다 늦으면 간격과 관계없이 보낸다
     * @return 이번에 알렸으면 참
     */
    public boolean sendIfDueOrNew(AuditActionType action, String actor, String kind, Duration interval, Duration slack,
            Instant latest, MailTemplate template, Map<String, Object> details) {
        return send(action, actor, kind, interval, slack, latest, template, details);
    }

    private boolean send(AuditActionType action, String actor, String kind, Duration interval, Duration slack,
            @Nullable Instant latest, MailTemplate template, Map<String, Object> details) {
        if (!enabled()) {
            return false;
        }
        Instant now = clock.instant();
        return Boolean.TRUE.equals(transaction.execute(status -> {
            Optional<AuditRecord> last = last(auditLog, action);
            if (last.isPresent() && !due(last.get(), now, interval, slack) && !newSince(last.get(), latest)) {
                return Boolean.FALSE;
            }
            int recipients = opsAlerts.send(kind, template);
            AuditEntry.Builder entry = AuditEntry.builder(action)
                    .actor(AuditActor.system(actor));
            details.forEach(entry::detail);
            auditLog.record(entry.detail(SENT_AT, now.toString())
                    .detail("recipients", recipients)
                    .build());
            return Boolean.TRUE;
        }));
    }

    /**
     * 이 알림을 지금 보내도 되는지: 발송 기록이 없거나 마지막 발송 시각({@code sent_at})부터 간격이 지났으면 참. 받는 사람이 운영 알림이 아닌 되풀이 알림(예: 최고관리자에게 가는 이행 점검
     * 조치 기한 메일)도 같은 판단을 쓴다. 발송과 기록을 한 트랜잭션에서 하도록 부른 쪽이 트랜잭션을 연다.
     *
     * @param auditLog
     *            감사 로그
     * @param action
     *            이 알림의 발송을 적는 감사 기록 종류
     * @param now
     *            지금
     * @param interval
     *            다시 알리는 간격
     * @param slack
     *            예약 작업의 실행 간격만큼 일찍 본다
     * @return 보내도 되면 참
     */
    public static boolean dueAgain(AuditLog auditLog, AuditActionType action, Instant now, Duration interval,
            Duration slack) {
        Optional<AuditRecord> last = last(auditLog, action);
        return last.isEmpty() || due(last.get(), now, interval, slack);
    }

    private static Optional<AuditRecord> last(AuditLog auditLog, AuditActionType action) {
        return auditLog.find(AuditLogQuery.builder()
                .action(action)
                .build(), PageRequest.of(0, 1))
                .stream()
                .findFirst();
    }

    private static boolean due(AuditRecord last, Instant now, Duration interval, Duration slack) {
        return sentAt(last).map(sent -> !now.isBefore(sent.plus(interval)
                .minus(slack)))
                .orElse(true);
    }

    /** 마지막으로 알린 뒤에 새로 생긴 것이 있는지. */
    private static boolean newSince(AuditRecord last, @Nullable Instant latest) {
        return latest != null && sentAt(last).map(latest::isAfter)
                .orElse(true);
    }

    private static Optional<Instant> sentAt(AuditRecord last) {
        if (!(last.detail()
                .get(SENT_AT) instanceof String sentAt)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(sentAt));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }
}
