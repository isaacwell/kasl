package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.RestoreNotice;
import dev.isaacwell.kasl.commerce.internal.RefundDtos.UnappliedReason;
import dev.isaacwell.kasl.commerce.internal.RestoreOperations;
import dev.isaacwell.kasl.commerce.internal.refund.RefundStore;
import dev.isaacwell.kasl.mail.MailTemplate;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/** 사람이 처리해야 하는 결제와 환급의 알림: 점검 알림과, 구매자의 돈이 남아 있는 결제의 운영 알림 메일. */
public class PaymentAlerts {

    /** 결과를 확인하지 못한 채 이 시간이 지나면 알린다. */
    private static final Duration DELAYED = Duration.ofHours(1);

    private static final Duration UNMATCHED_SHOWN = Duration.ofDays(7);

    private static final Duration MAIL_INTERVAL = Duration.ofDays(1);

    private static final Duration JOB_INTERVAL = Duration.ofMinutes(5);

    private static final String KEY = "kasl.commerce.mail.cancel-failed.";

    private final AttemptStore attempts;

    private final RefundStore refunds;

    private final RestoreOperations restores;

    private final AuditLog auditLog;

    private final Supplier<@Nullable RepeatedOpsAlerts> mails;

    private final Clock clock;

    /**
     * @param attempts
     *            결제 시도
     * @param refunds
     *            환급
     * @param restores
     *            복원의 안내
     * @param auditLog
     *            감사 로그
     * @param mails
     *            운영 알림 메일. 사용하지 않는 사이트이면 {@code null}을 돌려준다
     * @param clock
     *            시계
     */
    public PaymentAlerts(AttemptStore attempts, RefundStore refunds, RestoreOperations restores, AuditLog auditLog,
            Supplier<@Nullable RepeatedOpsAlerts> mails, Clock clock) {
        this.attempts = attempts;
        this.refunds = refunds;
        this.restores = restores;
        this.auditLog = auditLog;
        this.mails = mails;
        this.clock = clock;
    }

    /** 지금 필요한 점검. 취소하지 못한 결제는 주문의 점검 알림에 있으므로 제외한다. */
    public List<ReviewAlert> reviewAlerts() {
        Instant now = clock.instant();
        RefundStore.Pending pending = refunds.pending(now.minus(DELAYED));
        List<ReviewAlert> alerts = new ArrayList<>();
        add(alerts, "refund-failed", pending.refundFailed());
        add(alerts, "followup-failed", pending.followupFailed());
        add(alerts, "refund-delayed", pending.delayed());
        add(alerts, "payment-unconfirmed", attempts.unconfirmed(now.minus(DELAYED)));
        add(alerts, "unmatched-notice", (int) auditLog.count(AuditLogQuery.builder()
                .action(PaymentAuditAction.UNMATCHED_NOTICE)
                .between(now.minus(UNMATCHED_SHOWN), null)
                .build()));
        RestoreNotice restored = restores.notice();
        if (restored.releasable()) {
            alerts.add(ReviewAlert.of(PaymentReviewAlertType.PAYMENT, "restored"));
        }
        add(alerts, "unapplied-refund", (int) restored.unapplied()
                .stream()
                .filter(refund -> refund.unapplied() != UnappliedReason.WAITING)
                .count());
        return alerts;
    }

    private static void add(List<ReviewAlert> alerts, String reason, int count) {
        if (count > 0) {
            alerts.add(ReviewAlert.counted(PaymentReviewAlertType.PAYMENT, reason, count));
        }
    }

    /** 취소하지 못한 결제가 있으면 메일을 보낸다: 새로 생기면 바로, 남아 있는 동안 하루에 한 번. */
    public void runDue() {
        RepeatedOpsAlerts found = mails.get();
        if (found == null) {
            return;
        }
        RefundStore.Pending pending = refunds.pending(clock.instant()
                .minus(DELAYED));
        Instant latest = pending.latestCancel();
        if (pending.cancelFailed() == 0 || latest == null) {
            return;
        }
        MailTemplate template = MailTemplate.builder(KEY + "subject")
                .paragraph(KEY + "body", pending.cancelFailed())
                .paragraph(KEY + "action")
                .build();
        found.sendIfDueOrNew(PaymentAuditAction.ALERT, "commerce-payment-alert", "commerce-cancel-failed",
                MAIL_INTERVAL, JOB_INTERVAL, latest, template, Map.of("count", pending.cancelFailed()));
    }
}
