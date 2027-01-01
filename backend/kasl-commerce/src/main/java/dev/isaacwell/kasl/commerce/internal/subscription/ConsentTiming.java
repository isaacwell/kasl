package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.commerce.payment.PaymentFailureCategory;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;

/**
 * 금액 변경의 동의를 요청한 뒤 구매자가 응답할 시간. 법령에는 최소 기간이 없어(전자상거래법 시행령 제20조의2는 전 30일 안이라고만 정했다) 결제 전 알림과 같은 7일을 보장한다. 요청을 실제로 발송한
 * 날부터 계산하고, 발송하지 못했으면 시작하지 않는다.
 */
class ConsentTiming {

    /** 응답할 시간. */
    static final int RESPONSE_DAYS = 7;

    private final NoticeStore notices;

    private final PriceConsentStore consents;

    private final CredentialStore credentials;

    private final Clock clock;

    ConsentTiming(NoticeStore notices, PriceConsentStore consents, CredentialStore credentials, Clock clock) {
        this.notices = notices;
        this.consents = consents;
        this.credentials = credentials;
        this.clock = clock;
    }

    private Optional<LocalDate> sentOn(PriceConsent change) {
        return notices.firstSentAt(change.subscriptionId(), NoticeStore.Kind.CONSENT_REQUEST, change.appliesCycleNo())
                .map(KstTime::toDate);
    }

    /** 결제 예정일까지 응답할 시간이 있게 요청을 발송했는지. */
    boolean onTime(PriceConsent change) {
        return sentOn(change).filter(sent -> !sent.plusDays(RESPONSE_DAYS)
                .isAfter(change.appliesOn()))
                .isPresent();
    }

    /** 응답하지 않은 것으로 처리할 수 있는지: 결제 예정일이 되었고 응답할 시간도 지났다. */
    boolean over(PriceConsent change) {
        LocalDate today = KstTime.today(clock);
        return !today.isBefore(change.appliesOn()) && sentOn(change).filter(sent -> !sent.plusDays(RESPONSE_DAYS)
                .isAfter(today))
                .isPresent();
    }

    /** 응답을 기다리는 마지막 날. 아직 발송하지 못했으면 오늘 발송하는 것으로 계산한다. */
    LocalDate lastDay(PriceConsent change) {
        if (!change.introEnded()) {
            // 예고한 인상은 응답할 시간이 모자라면 다음 회차로 옮긴다
            return change.appliesOn()
                    .minusDays(1);
        }
        LocalDate until = sentOn(change).orElse(KstTime.today(clock))
                .plusDays(RESPONSE_DAYS);
        return (until.isAfter(change.appliesOn()) ? until : change.appliesOn()).minusDays(1);
    }

    /** 예고한 인상인데 구매자가 응답하지 않았고, 결제 예정일까지 응답할 시간도 없는지. */
    boolean late(PriceConsent change) {
        return !change.introEnded() && change.status() == PriceConsentStatus.PENDING && change.appliesOn()
                .isBefore(KstTime.today(clock)
                        .plusDays(RESPONSE_DAYS))
                && !onTime(change);
    }

    /**
     * 예고한 인상을 다음 회차로 옮긴다. 이번 회차는 종전 금액으로 결제한다. 다음 회차에 이미 다른 예고가 있으면 그 예고가 이 인상을 대신한다. 정기 결제의 행을 잠근 트랜잭션에서 호출한다.
     */
    void postpone(StoredSubscription subscription, PriceConsent change) {
        Long enrolling = change.credentialId();
        if (enrolling != null) {
            // 동의하면서 다시 등록하는 중이었다. 옮긴 날짜로 다시 동의를 받아야 한다
            credentials.markFailed(enrolling, PaymentFailureCategory.OTHER, CredentialStore.REPLACED, null);
        }
        int next = change.appliesCycleNo() + 1;
        if (consents.ofCycle(subscription.id(), next)
                .isPresent()) {
            consents.lapse(change.id());
        } else {
            consents.postpone(change.id(), next, subscription.periods()
                    .startOf(next));
        }
    }
}
