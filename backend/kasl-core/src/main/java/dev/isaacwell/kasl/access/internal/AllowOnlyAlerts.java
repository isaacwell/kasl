package dev.isaacwell.kasl.access.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.AuditRecord;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.status.OpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 관리자 화면의 전용 허용이 만료로 풀리는 것을 알린다.
 *
 * <p>
 * 전용 허용 규칙이 하나도 남지 않으면 관리자 화면은 막히지 않고 <b>다른 IP에도 열린다</b>. 막는 쪽으로 두면 관리자가 모두 잠기고 서버 명령으로만 풀 수 있어서다. 대신 풀리기 전과 풀린 뒤에 점검
 * 알림과 운영 알림 메일로 알린다.
 *
 * <ul>
 * <li><b>곧 풀림</b>: 적용 중인 전용 허용에 모두 만료일이 있고 가장 늦은 만료가 {@link #ENDING_BEFORE} 안이다. 메일은 만료 시각마다 한 번 보낸다.
 * <li><b>풀림</b>: 마지막 전용 허용이 만료됐다. 만료된 규칙은 매일 지워지므로 감사 로그({@code access.allow-only.ended})에 남기고 메일을 한 번 보낸다. 점검 알림은 그
 * 기록으로 {@link #ENDED_VISIBLE_FOR} 동안 띄우고, 그 뒤 IP 규칙을 추가하거나 삭제하면(관리자가 이 화면을 봤다) 거둔다.
 * </ul>
 *
 * <p>
 * 관리자가 마지막 전용 허용을 직접 지울 때는 화면이 지우기 전에 알리므로 여기서 알리지 않는다.
 */
public class AllowOnlyAlerts {

    /** 마지막 전용 허용이 만료되기 전 이 기간부터 알린다. */
    public static final Duration ENDING_BEFORE = Duration.ofDays(7);

    /** 만료로 풀린 뒤 점검 알림을 띄우는 기간. */
    public static final Duration ENDED_VISIBLE_FOR = Duration.ofDays(14);

    /** 감사 로그의 대상 종류. 대상 id는 마지막 전용 허용의 만료 시각이다. */
    private static final String TARGET = "ip-allow-only";

    /** 감사 로그의 상세: 마지막 전용 허용이 만료되는 시각. */
    private static final String EXPIRES_AT = "expires_at";

    private static final String ACTOR = "ip-allow-only-alert";

    private static final String ENDING_KIND = "ip-allow-only-ending";

    private static final String ENDED_KIND = "ip-allow-only-ended";

    private final IpAccess ipAccess;

    private final OpsAlerts opsAlerts;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * @param ipAccess
     *            IP 접근 제어
     * @param opsAlerts
     *            운영 알림 메일
     * @param auditLog
     *            발송과 풀림의 기록
     * @param transactionManager
     *            메일을 발송 대기에 넣는 것과 기록을 묶는다
     * @param clock
     *            현재 시각의 출처
     */
    public AllowOnlyAlerts(IpAccess ipAccess, OpsAlerts opsAlerts, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.ipAccess = ipAccess;
        this.opsAlerts = opsAlerts;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 점검 알림에 보일 상태.
     *
     * @param ended
     *            이미 만료로 풀렸으면 참, 곧 풀리면 거짓
     * @param at
     *            마지막 전용 허용이 만료되는(만료된) 시각
     */
    public record Notice(boolean ended, Instant at) {
    }

    /**
     * 아직 메일로 알리지 않은 것을 알린다. 만료된 규칙을 지우기 전에도 부른다: 지운 뒤에는 만료로 풀린 것을 알 수 없다.
     *
     * @return 이번에 알렸으면 참
     */
    public boolean check() {
        IpAccess.AllowOnlyState state = ipAccess.allowOnlyState();
        if (state.active() > 0) {
            Instant endsAt = state.endsAt();
            return endsAt != null && endingSoon(endsAt) && record(AccessAuditAction.ALLOW_ONLY_ALERT, ENDING_KIND,
                    endsAt);
        }
        Instant expiredAt = state.lastExpiredAt();
        return expiredAt != null && record(AccessAuditAction.ALLOW_ONLY_ENDED, ENDED_KIND, expiredAt);
    }

    /**
     * 점검 알림에 지금 보일 것. 없으면 빈 값이다.
     */
    public Optional<Notice> notice() {
        IpAccess.AllowOnlyState state = ipAccess.allowOnlyState();
        if (state.active() > 0) {
            Instant endsAt = state.endsAt();
            return endsAt != null && endingSoon(endsAt) ? Optional.of(new Notice(false, endsAt)) : Optional.empty();
        }
        return endedAt().filter(expiredAt -> clock.instant()
                .isBefore(expiredAt.plus(ENDED_VISIBLE_FOR)))
                .map(expiredAt -> new Notice(true, expiredAt));
    }

    private boolean endingSoon(Instant endsAt) {
        return !endsAt.isAfter(clock.instant()
                .plus(ENDING_BEFORE));
    }

    /** 만료로 풀린 시각. 그 뒤에 관리자나 서버 명령이 규칙을 바꿨으면 없다. */
    private Optional<Instant> endedAt() {
        Optional<AuditRecord> latest = auditLog.find(AuditLogQuery.builder()
                .action(AccessAuditAction.ALLOW_ONLY_ENDED)
                .action(AccessAuditAction.RULE_ADD)
                .action(AccessAuditAction.RULE_REMOVE)
                .action(AccessAuditAction.RULES_CLEAR)
                .build(), PageRequest.of(0, 1))
                .stream()
                .findFirst()
                .filter(found -> AccessAuditAction.ALLOW_ONLY_ENDED.code()
                        .equals(found.action()));
        if (latest.isEmpty() || !(latest.get()
                .detail()
                .get(EXPIRES_AT) instanceof String expiredAt)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Instant.parse(expiredAt));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private boolean record(AccessAuditAction action, String kind, Instant at) {
        long already = auditLog.count(AuditLogQuery.builder()
                .action(action)
                .target(TARGET, at.toString())
                .build());
        if (already > 0) {
            return false;
        }
        String mail = "kasl.mail.ops." + kind + ".";
        MailTemplate template = MailTemplate.builder(mail + "subject")
                .paragraph(mail + "body")
                .fact("kasl.mail.ops.ip-allow-only.at", IpRuleExpiry.lastDayOrTime(at, Locale.KOREAN))
                .paragraph(mail + "action")
                .build();
        transaction.executeWithoutResult(tx -> auditLog.record(AuditEntry.builder(action)
                .actor(AuditActor.system(ACTOR))
                .target(TARGET, at.toString())
                .detail(EXPIRES_AT, at.toString())
                .detail("recipients", opsAlerts.send(kind, template))
                .build()));
        return true;
    }
}
