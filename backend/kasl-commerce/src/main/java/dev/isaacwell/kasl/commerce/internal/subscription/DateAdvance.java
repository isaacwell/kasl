package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.audit.AuditEntry;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.commerce.SubscriptionStatus;
import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 개발 환경에서만 사용한다: 정기 결제의 날짜를 앞당겨 그만큼 일찍 시작한 것과 같은 상태로 만든다. 금액 인상에 응답하는 화면과 종료일 통지를 결제일이 가까워질 때까지 기다리지 않고 확인한다.
 *
 * <p>
 * 날짜마다 일수를 빼지 않고 첫 기간의 시작일만 앞당긴 뒤 나머지를 다시 계산한다. 달마다 일수가 달라 따로 빼면 회차의 기간과 결제 예정일이 서로 어긋난다. 주문과 통지의 시각, 구매자가 동의한 기록은 실제로
 * 일어난 일의 기록이므로 변경하지 않는다.
 */
class DateAdvance {

    /** 그 달에 없는 날이면 그 달의 마지막 날이 결제 예정일이 되어, 시작일을 며칠 앞당겨도 결제 예정일이 그대로일 수 있다. */
    private static final int MONTH_LENGTH_GAP = 3;

    private final SubscriptionStore store;

    private final PriceConsentStore consents;

    private final CredentialStore credentials;

    private final SubscriptionEnding ending;

    private final AuditLog auditLog;

    private final TransactionTemplate transaction;

    private final Clock clock;

    DateAdvance(SubscriptionStore store, PriceConsentStore consents, CredentialStore credentials,
            SubscriptionEnding ending, AuditLog auditLog, TransactionTemplate transaction, Clock clock) {
        this.store = store;
        this.consents = consents;
        this.credentials = credentials;
        this.ending = ending;
        this.auditLog = auditLog;
        this.transaction = transaction;
        this.clock = clock;
    }

    void advance(long subscriptionId, int days) {
        transaction.executeWithoutResult(status -> {
            StoredSubscription subscription = ending.lock(subscriptionId);
            List<PriceConsent> changes = consents.all(subscriptionId)
                    .stream()
                    .filter(change -> change.appliesCycleNo() > subscription.currentCycleNo())
                    .toList();
            requireMovable(subscription, changes, days);
            CyclePeriods moved = moved(subscription, days);
            store.moveDates(subscription, moved, retryOn(subscription, moved));
            changes.forEach(change -> move(subscription, change, moved));
            auditLog.record(AuditEntry.builder(SubscriptionAuditAction.DATE_ADVANCE)
                    .target(SubscriptionAuditAction.SUBSCRIPTION, subscriptionId)
                    .detail("days", days)
                    .detail("startedOn", moved.anchorOn()
                            .toString())
                    .build());
        });
    }

    private void requireMovable(StoredSubscription subscription, List<PriceConsent> changes, int days) {
        if (subscription.ended()) {
            throw CommerceErrors.conflict("subscription-ended");
        }
        if (dueOn(subscription, subscription.periods()) == null) {
            throw CommerceErrors.conflict("date-advance-charging");
        }
        if (changes.stream()
                .anyMatch(change -> change.status() == PriceConsentStatus.CONSENTED)) {
            throw CommerceErrors.conflict("date-advance-consented");
        }
        if (past(subscription, days)) {
            int max = max(subscription);
            throw max == 0
                    ? CommerceErrors.conflict("date-advance-none")
                    : CommerceErrors.conflict("date-advance-past", max);
        }
    }

    /** 결제일이 오늘보다 앞이 되지 않는 가장 큰 일수. */
    private int max(StoredSubscription subscription) {
        LocalDate due = dueOn(subscription, subscription.periods());
        int days = due == null
                ? 0
                : Math.toIntExact(Math.max(0, ChronoUnit.DAYS.between(KstTime.today(clock), due) + MONTH_LENGTH_GAP));
        while (days > 0 && past(subscription, days)) {
            days--;
        }
        return days;
    }

    private boolean past(StoredSubscription subscription, int days) {
        LocalDate due = dueOn(subscription, moved(subscription, days));
        return due == null || due.isBefore(KstTime.today(clock));
    }

    private static CyclePeriods moved(StoredSubscription subscription, int days) {
        return new CyclePeriods(subscription.anchorOn()
                .minusDays(days), subscription.cycleUnit(), subscription.cycleCount());
    }

    /** 다음에 처리할 날: 결제일, 다시 결제할 날, 해지를 예약했으면 이용 기간의 종료일. 결제하는 중이면 {@code null}이다. */
    private static @Nullable LocalDate dueOn(StoredSubscription subscription, CyclePeriods periods) {
        if (subscription.status() == SubscriptionStatus.CANCEL_SCHEDULED) {
            return periods.of(subscription.currentCycleNo())
                    .end();
        }
        return subscription.nextChargeOnOrNull() == null
                ? retryOn(subscription, periods)
                : periods.startOf(subscription.currentCycleNo() + 1);
    }

    /** 다시 결제할 날. 결제 예정일에서 지난 일수를 유지한다. */
    private static @Nullable LocalDate retryOn(StoredSubscription subscription, CyclePeriods periods) {
        LocalDate retryOn = subscription.nextRetryOn();
        int next = subscription.currentCycleNo() + 1;
        return retryOn == null
                ? null
                : periods.startOf(next)
                        .plusDays(ChronoUnit.DAYS.between(subscription.periods()
                                .startOf(next), retryOn));
    }

    private void move(StoredSubscription subscription, PriceConsent change, CyclePeriods moved) {
        Long enrolling = change.credentialId();
        if (enrolling != null && change.status() == PriceConsentStatus.PENDING) {
            // 동의하면서 다시 등록하는 중이었다. 앞당긴 날짜로 다시 동의를 받아야 한다
            credentials.markFailed(enrolling, PaymentFailureCategory.OTHER, CredentialStore.REPLACED, null);
        }
        LocalDate from = change.postponedFrom();
        consents.moveDates(change.id(), moved.startOf(change.appliesCycleNo()), from == null
                ? null
                : moved.startOf(subscription.periods()
                        .firstCycleFrom(1, from)));
    }
}
