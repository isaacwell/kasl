package dev.isaacwell.kasl.review.internal;

import dev.isaacwell.kasl.audit.AuditActor;
import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.review.internal.PlanReviews.PlanActionDue;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 이행 점검 미흡 항목의 조치 기한을 최고관리자에게 알리는 이메일. 대시보드 알림({@code plan-review-action-due})과 같은 판단({@link PlanReviews#actionDue()})을
 * 쓰고, 처음 해당한 날 한 번, 그 뒤로는 남아 있는 동안 {@link #MAIL_INTERVAL}마다 한 번이다. "이미 알렸는가"는 감사 기록 {@code review.plan.action-alert}의
 * 마지막 발송 시각으로 판단한다({@link RepeatedOpsAlerts#dueAgain}).
 *
 * <p>
 * 받는 사람은 중지되지 않은 최고관리자 가운데 이메일을 확인한 계정이다(봉인 불일치 메일과 같다). 운영 알림의 받는 사람(운영 대행자)에게는 보내지 않는다: 기관의 보호 업무이고 미흡한 안전조치가 있다는 사실을
 * 기관 밖으로 알릴 이유가 없다. 본문에는 개수와 날짜만 넣고 항목 이름·모자란 점·조치 내용과 로그인 링크는 넣지 않는다. 받는 사람이 없으면 보내지 않고 기록도 남기지 않는다(대시보드 알림은 뜬다). 끄는
 * 설정은 없다: 조치 완료, 기한 변경, 새 점검이 알림을 멈춘다.
 */
public class PlanActionAlerts {

    /** 메일 종류. */
    public static final String KIND = "admin.plan-review-action-due";

    /** 남아 있는 동안 다시 알리는 간격. 이 사이트의 값이고 법정 값이 아니다. */
    public static final Duration MAIL_INTERVAL = Duration.ofDays(7);

    /** 매일 작업의 흔들림으로 한 번을 건너뛰지 않게 일찍 보는 폭. */
    private static final Duration SLACK = Duration.ofHours(1);

    private static final String ACTOR = "plan-action-alert";

    private static final Locale LOCALE = KaslLocales.ADMIN_LOCALE;

    private static final String KEY = "kasl.mail.review.plan-action-due.";

    private final PlanReviews reviews;

    private final Supplier<@Nullable Mailer> mailer;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    /**
     * 메일을 만드는 곳, 발송 대기, 받는 사람. 메일 구성이나 관리자 계정이 없는 구성에서는 공급자가 {@code null}을 준다.
     *
     * @param composer
     *            메일을 만드는 곳
     * @param outbox
     *            발송 대기
     * @param recipients
     *            받는 사람(최고관리자의 확인된 이메일 주소)
     */
    public record Mailer(MailComposer composer, MailOutbox outbox, Supplier<List<String>> recipients) {
    }

    /**
     * @param reviews
     *            이행 점검
     * @param mailer
     *            메일 보내는 수단. 없으면 {@code null}을 준다
     * @param auditLog
     *            감사 로그
     * @param transactionManager
     *            트랜잭션
     * @param clock
     *            현재 시각의 출처
     */
    public PlanActionAlerts(PlanReviews reviews, Supplier<@Nullable Mailer> mailer, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        this.reviews = reviews;
        this.mailer = mailer;
        this.auditLog = auditLog;
        this.transaction = new TransactionTemplate(transactionManager);
        this.clock = clock;
    }

    /**
     * 알릴 것이 있고 마지막으로 알린 뒤 간격이 지났으면 최고관리자마다 이메일을 발송 대기에 넣고 감사 로그에 남긴다. 매일 작업이 부른다.
     *
     * @return 이번에 보낸 메일 수
     */
    public int alert() {
        Mailer found = mailer.get();
        if (found == null) {
            return 0;
        }
        Integer sent = transaction.execute(status -> {
            PlanActionDue due = reviews.actionDue();
            if (!due.any()) {
                return 0;
            }
            Instant now = clock.instant();
            if (!RepeatedOpsAlerts.dueAgain(auditLog, ReviewAuditAction.PLAN_ACTION_ALERT, now, MAIL_INTERVAL,
                    SLACK)) {
                return 0;
            }
            List<String> addresses = found.recipients()
                    .get();
            if (addresses.isEmpty()) {
                return 0;
            }
            LocalDate earliest = earliest(due);
            MailTemplate template = MailTemplate.builder(KEY + "subject")
                    .paragraph(KEY + "body", found.composer()
                            .siteLabel(LOCALE))
                    .fact(KEY + "overdue", String.valueOf(due.overdue()))
                    .fact(KEY + "soon", String.valueOf(due.soon()))
                    .fact(KEY + "earliest", KstTime.formatDate(earliest, LOCALE))
                    .paragraph(KEY + "action")
                    .paragraph(KEY + "no-link")
                    .build();
            for (String address : addresses) {
                found.outbox()
                        .enqueue(KIND, found.composer()
                                .compose(address, LOCALE, template));
            }
            auditLog.record(AuditEntry.builder(ReviewAuditAction.PLAN_ACTION_ALERT)
                    .actor(AuditActor.system(ACTOR))
                    .detail("overdue", due.overdue())
                    .detail("soon", due.soon())
                    .detail("earliest_due_on", earliest.toString())
                    .detail("recipients", addresses.size())
                    .detail(RepeatedOpsAlerts.SENT_AT, now.toString())
                    .build());
            return addresses.size();
        });
        return sent == null ? 0 : sent;
    }

    private static LocalDate earliest(PlanActionDue due) {
        LocalDate overdue = due.overdueEarliest();
        LocalDate soon = due.soonEarliest();
        if (overdue == null) {
            return Objects.requireNonNull(soon);
        }
        return soon == null || overdue.isBefore(soon) ? overdue : soon;
    }
}
