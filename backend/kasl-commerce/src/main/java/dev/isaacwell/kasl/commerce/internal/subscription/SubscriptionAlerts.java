package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.restore.RestoreGuard;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.review.ReviewAlert;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** 담당자가 확인해야 하는 정기 결제의 점검 알림. */
class SubscriptionAlerts {

    /** 발급되었는지 알 수 없는 식별값을 알리는 기간. 처리했음을 기록할 방법이 없어 기간으로 한정한다. */
    private static final Duration UNKNOWN_WINDOW = Duration.ofDays(7);

    /** 업체에 조회하지 못한 것을 알리기 전에 기다리는 기간. 업체의 점검처럼 잠시 조회하지 못하는 것은 다음 작업이 처리한다. */
    private static final Duration INQUIRY_WINDOW = Duration.ofDays(1);

    private final SubscriptionStore store;

    private final CredentialStore credentials;

    private final NoticeStore notices;

    private final RestoreGuard guard;

    private final Clock clock;

    SubscriptionAlerts(SubscriptionStore store, CredentialStore credentials, NoticeStore notices, RestoreGuard guard,
            Clock clock) {
        this.store = store;
        this.credentials = credentials;
        this.notices = notices;
        this.guard = guard;
        this.clock = clock;
    }

    List<ReviewAlert> alerts() {
        LocalDate today = KstTime.today(clock);
        List<ReviewAlert> alerts = new ArrayList<>();
        SubscriptionStore.RestoreCounts restored = store.restoreCounts(today);
        if (guard.held()) {
            alerts.add(ReviewAlert.of(SubscriptionReviewAlertType.RESTORE_HOLD, "held"));
        } else {
            // 하루는 알리지 않은 결제를 미루는 때라 정상이다. 보류하는 동안은 결제하지 않는 것이 정상이다
            add(alerts, "overdue", store.countOverdue(today.minusDays(1)));
        }
        add(alerts, SubscriptionReviewAlertType.RESTORE_HOLD, "review", restored.reviews());
        add(alerts, SubscriptionReviewAlertType.RESTORE_HOLD, "refund-check", restored.refundChecks());
        add(alerts, "inquiry-failed", store.countInquiryFailed(clock.instant()
                .minus(INQUIRY_WINDOW)));
        add(alerts, "end-date-failed", notices.countEndDateFailed(today));
        add(alerts, SubscriptionReviewAlertType.SUBSCRIPTION_CONSENT_REQUEST, "failed", notices
                .countConsentRequestFailed());
        add(alerts, "revoke-failed", credentials.countRevokeFailed());
        add(alerts, "credential-unknown", credentials.countUnknownEnrollments(clock.instant()
                .minus(UNKNOWN_WINDOW)));
        return alerts;
    }

    private static void add(List<ReviewAlert> alerts, String reason, int count) {
        add(alerts, SubscriptionReviewAlertType.SUBSCRIPTION_FOLLOWUP, reason, count);
    }

    private static void add(List<ReviewAlert> alerts, SubscriptionReviewAlertType type, String reason, int count) {
        if (count > 0) {
            alerts.add(ReviewAlert.counted(type, reason, count));
        }
    }
}
