package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.FailureTexts;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.internal.SubscriptionDtos.PriceConsentStatus;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.mail.MailDelivery;
import dev.isaacwell.kasl.mail.MailOutbox;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.ToLongFunction;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 구매자에게 보내는 통지. 통지의 행을 먼저 만들고 같은 트랜잭션에서 메일을 발송함에 추가하므로, 작업이 겹치거나 중간에 종료되어도 같은 통지를 두 번 보내지 않는다.
 */
class SubscriptionNotices {

    /** 결제하기 며칠 전에 알리는지. 콘텐츠이용자 보호지침 제19조가 결제 전 고지를 권고하고 시기는 정하지 않아, 구매자가 해지를 결정할 수 있게 일주일로 정했다. */
    static final int PRE_CHARGE_DAYS = 7;

    /** 갱신되는 기간의 종료일을 며칠 전에 알리는지. 법이 정한 기간(50일 전부터 20일 전까지) 안에서 발송에 실패해도 다시 보낼 시간이 있게 정했다. */
    static final int END_DATE_DAYS = 30;

    /** 동의하지 않은 구매자에게 다시 요청하는 때. */
    static final int CONSENT_REMINDER_DAYS = 7;

    /** 첫 요청을 발송하고 며칠이 지나야 다시 요청하는지. 결제일이 가까워 첫 요청이 늦어진 때에 이틀을 이어서 보내지 않는다. */
    private static final int CONSENT_REMINDER_GAP_DAYS = 2;

    private static final int BATCH = 200;

    /** 발송의 결과를 확인하는 기간. 발송함이 결과를 보관하는 기간과 같다: 작업이 오래 멈췄어도 발송한 날을 놓치지 않는다. */
    private static final Duration DELIVERY_WINDOW = Duration.ofDays(30);

    private static final Logger log = LoggerFactory.getLogger(SubscriptionNotices.class);

    private final SubscriptionStore store;

    private final NoticeStore notices;

    private final PriceConsentStore consents;

    private final CredentialStore credentials;

    private final ConsentTiming timing;

    private final SubscriptionAddresses addresses;

    private final SubscriptionMails mails;

    private final MailOutbox outbox;

    private final TransactionTemplate transaction;

    private final Clock clock;

    SubscriptionNotices(SubscriptionStore store, NoticeStore notices, PriceConsentStore consents,
            CredentialStore credentials, ConsentTiming timing, SubscriptionAddresses addresses, SubscriptionMails mails,
            MailOutbox outbox,
            TransactionTemplate transaction, Clock clock) {
        this.store = store;
        this.notices = notices;
        this.consents = consents;
        this.credentials = credentials;
        this.timing = timing;
        this.addresses = addresses;
        this.mails = mails;
        this.outbox = outbox;
        this.transaction = transaction;
        this.clock = clock;
    }

    /** 보낼 때가 된 통지를 모두 보낸다. 응답할 시간은 발송한 때부터 계산하므로 발송의 결과를 먼저 반영하고, 옮길 인상을 옮긴 뒤 결제할 금액을 알린다. */
    void sendDue() {
        LocalDate today = KstTime.today(clock);
        collectDeliveries();
        each(notices.findLateChanges(today.plusDays(ConsentTiming.RESPONSE_DAYS), BATCH), id -> locked(id,
                this::postponeLate));
        each(consentRequests(null), id -> locked(id, this::requestConsent));
        each(notices.findPreCharge(today, today.plusDays(PRE_CHARGE_DAYS), BATCH), id -> locked(id, subscription -> {
            if (!waitingForConsent(subscription)) {
                preCharge(subscription);
            }
        }));
        each(notices.findEndDate(today, today.plusDays(END_DATE_DAYS), BATCH), id -> locked(id, this::endDate));
        resendEndDates(today);
    }

    /**
     * 개발 환경에서만 사용한다: 시기와 관계없이 결제 전 알림과 종료일 통지를 보낸다. 금액 변경의 동의는 응답할 수 있는 기간에만 요청하고, 구매자의 응답을 기다리는 동안에는 주기 작업처럼 결제할 금액을
     * 알리지 않는다.
     */
    void sendNow(long subscriptionId) {
        collectDeliveries();
        locked(subscriptionId, subscription -> {
            requestConsent(subscription);
            if (subscription.nextChargeOnOrNull() != null && !waitingForConsent(subscription)) {
                preCharge(subscription);
            }
            if (subscription.renewing() && subscription.periods()
                    .endDateNoticeRequired()) {
                endDate(subscription);
            }
        });
    }

    /** 발송함의 결과를 통지에 반영한다. */
    void collectDeliveries() {
        Instant now = clock.instant();
        for (NoticeStore.Notice notice : notices.findUndelivered(now.minus(DELIVERY_WINDOW), BATCH)) {
            Long mailId = notice.mailId();
            Optional<MailDelivery> delivery = mailId == null ? Optional.empty() : outbox.delivery(mailId);
            delivery.ifPresent(found -> {
                switch (found.status()) {
                    case SENT -> notices.markSent(notice.id(), found.sentAt() == null ? now : found.sentAt());
                    case FAILED -> notices.markDeliveryFailed(notice.id(), now);
                    case PENDING -> {
                    }
                }
            });
        }
    }

    private void resendEndDates(LocalDate today) {
        LocalDate notBefore = today.plusDays(ComplianceDefaults.CONTINUOUS_TRADE_EXPIRY_NOTICE_UNTIL_DAYS);
        for (NoticeStore.Notice failed : notices.findEndDateFailed(notBefore, BATCH)) {
            each(List.of(failed.subscriptionId()), id -> locked(id, subscription -> {
                if (subscription.renewing() && subscription.currentCycleNo() == failed.cycleNo()) {
                    endDate(subscription, failed.attemptNo() + 1);
                }
            }));
        }
    }

    private List<Long> consentRequests(@Nullable Long only) {
        LocalDate today = KstTime.today(clock);
        return notices.findConsentRequests(only, today.plusDays(ComplianceDefaults.RECURRING_CHANGE_CONSENT_DAYS), today
                .plusDays(CONSENT_REMINDER_DAYS), KstTime.startOfDay(today.minusDays(CONSENT_REMINDER_GAP_DAYS)),
                KstTime.startOfDay(today), BATCH);
    }

    /** 동의를 요청할 때이면 요청한다. 행을 잠근 트랜잭션에서 호출한다: 두 작업이 같은 요청을 보내지 않는다. */
    void requestConsent(StoredSubscription subscription) {
        if (!consentRequests(subscription.id()).isEmpty()) {
            nextChange(subscription).ifPresent(change -> consentRequest(subscription, change));
        }
    }

    private void postponeLate(StoredSubscription subscription) {
        consents.ofCycle(subscription.id(), subscription.currentCycleNo() + 1)
                .filter(change -> subscription.nextChargeOnOrNull() != null && timing.late(change))
                .ifPresent(change -> timing.postpone(subscription, change));
    }

    /**
     * 구매자의 응답에 따라 결제할 금액이나 날짜가 달라져 아직 알릴 수 없는지: 응답할 시간이 결제 예정일을 지나거나, 동의해야만 결제할 대금이 생긴다. 응답하거나 정해지면 알린다.
     */
    private boolean waitingForConsent(StoredSubscription subscription) {
        PriceConsent change = consents.ofCycle(subscription.id(), subscription.currentCycleNo() + 1)
                .orElse(null);
        if (change == null || !change.awaiting()) {
            return false;
        }
        return (change.status() == PriceConsentStatus.PENDING && !timing.onTime(change)) || outlook(subscription, change
                .appliesCycleNo()).amountWon() == 0;
    }

    /** 결제 전에 알린다. 결제할 금액이 없는 회차이면 메일은 보내지 않는다. 결제 예정일이 되어서야 알리면 다음 날 결제한다. */
    void preCharge(StoredSubscription subscription) {
        LocalDate planned = subscription.nextChargeOnOrNull();
        if (planned == null) {
            return;
        }
        LocalDate tomorrow = KstTime.today(clock)
                .plusDays(1);
        LocalDate chargeOn = planned.isBefore(tomorrow) ? tomorrow : planned;
        int cycleNo = subscription.currentCycleNo() + 1;
        SubscriptionMails.Outlook outlook = outlook(subscription, cycleNo);
        send(subscription, NoticeStore.Kind.PRE_CHARGE, cycleNo, 1, outlook.amountWon() == 0
                ? null
                : to -> mails.preCharge(subscription, to, chargeOn, outlook, method(subscription)));
    }

    private void endDate(StoredSubscription subscription) {
        endDate(subscription, 1);
    }

    private void endDate(StoredSubscription subscription, int attemptNo) {
        SubscriptionMails.Outlook outlook = outlook(subscription, subscription.currentCycleNo() + 1);
        send(subscription, NoticeStore.Kind.END_DATE, subscription.currentCycleNo(), attemptNo, to -> mails.endDate(
                subscription, to, subscription.currentPeriodEnd()
                        .plusDays(1),
                outlook, nextPayment(subscription), method(subscription)));
    }

    private void consentRequest(StoredSubscription subscription, PriceConsent change) {
        int attemptNo = notices.attempts(subscription.id(), NoticeStore.Kind.CONSENT_REQUEST, change
                .appliesCycleNo()) + 1;
        boolean overdue = !change.appliesOn()
                .isAfter(KstTime.today(clock));
        send(subscription, NoticeStore.Kind.CONSENT_REQUEST, change.appliesCycleNo(), attemptNo, to -> mails
                .consentRequest(subscription, to, change, timing.lastDay(change), overdue, method(subscription)));
    }

    /** 대금을 결제하는 다음 날과 금액. */
    @Nullable
    NextPayment nextPayment(StoredSubscription subscription) {
        return NextPayment.of(subscription.amountWon(), subscription.nextChargeOnOrNull(), consents.after(subscription
                .id(), subscription.currentCycleNo()), KstTime.today(clock));
    }

    /**
     * 결제하지 못했음을 알린다. 이 행이 그 실패를 처리했다는 표시이므로 상태를 변경하는 트랜잭션에서 호출한다.
     *
     * @param nextRetryOn
     *            다시 시도할 날. 다시 시도하지 않고 종료하면 {@code null}이고, 종료의 메일만 보낸다
     * @return 처음 처리하는 실패인지
     */
    boolean chargeFailed(StoredSubscription subscription, int cycleNo, int attemptNo, long amountWon,
            @Nullable LocalDate nextRetryOn) {
        return send(subscription, NoticeStore.Kind.CHARGE_FAILED, cycleNo, attemptNo, nextRetryOn == null
                ? null
                : to -> mails.chargeFailed(subscription, to, amountWon, nextRetryOn, method(subscription)));
    }

    /** 종료했음과 환급액의 계산을 알린다. */
    void ended(StoredSubscription subscription, EndReason reason, @Nullable String text,
            @Nullable UsageRefund refund, @Nullable LocalDate refundDueOn) {
        send(subscription, NoticeStore.Kind.ENDED, subscription.currentCycleNo(), 1, to -> mails.ended(subscription, to,
                reason, KstTime.today(clock), text, refund, refundDueOn));
    }

    /** 회차의 결제가 끝났음을 알린다. */
    void paid(StoredSubscription subscription, StoredOrder order, CyclePeriods.Period period) {
        mail(subscription, to -> mails.paid(subscription, to, order, period, nextPayment(subscription), method(
                subscription)));
    }

    void cancelScheduled(StoredSubscription subscription) {
        mail(subscription, to -> mails.cancelScheduled(subscription, to));
    }

    void cancelUndone(StoredSubscription subscription) {
        mail(subscription, to -> mails.cancelUndone(subscription, to, nextPayment(subscription)));
    }

    void priceLowered(StoredSubscription subscription, PriceConsent change) {
        mail(subscription, to -> mails.priceLowered(subscription, to, change));
    }

    /** 그 회차의 결제 전 알림을 오늘보다 앞선 날에 했는지. */
    boolean toldBefore(StoredSubscription subscription, int cycleNo, LocalDate today) {
        return notices.firstCreatedAt(subscription.id(), NoticeStore.Kind.PRE_CHARGE, cycleNo)
                .filter(at -> KstTime.toDate(at)
                        .isBefore(today))
                .isPresent();
    }

    /** 결제 수단의 표시용 이름. 폐기를 요청했으면 표시하지 않는다. */
    @Nullable
    String method(StoredSubscription subscription) {
        Long credentialId = subscription.credentialId();
        return credentialId == null
                ? null
                : credentials.find(credentialId)
                        .filter(Credential::usable)
                        .map(Credential::label)
                        .orElse(null);
    }

    private Optional<PriceConsent> nextChange(StoredSubscription subscription) {
        return consents.after(subscription.id(), subscription.currentCycleNo())
                .stream()
                .findFirst()
                .filter(change -> change.status() == PriceConsentStatus.PENDING);
    }

    private SubscriptionMails.Outlook outlook(StoredSubscription subscription, int cycleNo) {
        PriceConsent change = consents.ofCycle(subscription.id(), cycleNo)
                .orElse(null);
        CyclePrice price = CyclePrice.of(subscription.amountWon(), change);
        LocalDate lastDay = change == null || !change.awaiting() ? null : timing.lastDay(change);
        if (change == null || lastDay == null || lastDay.isBefore(KstTime.today(clock))) {
            return new SubscriptionMails.Outlook(price.amountWon(), null, null);
        }
        return new SubscriptionMails.Outlook(change.withoutConsent() == NoConsentAction.END
                ? change.newWon()
                : price.amountWon(), change, lastDay);
    }

    /** 금액 변경마다, 동의 요청을 발송하지 못한 마지막 때. */
    Map<Long, Instant> consentRequestFailures(long subscriptionId) {
        return notices.consentRequestFailures(subscriptionId);
    }

    private boolean send(StoredSubscription subscription, NoticeStore.Kind kind, int cycleNo, int attemptNo,
            @Nullable ToLongFunction<BuyerAddress> mail) {
        Optional<Long> opened = notices.open(subscription.id(), kind, cycleNo, attemptNo, clock.instant());
        if (opened.isPresent() && mail != null) {
            addresses.of(subscription)
                    .ifPresent(to -> notices.linkMail(opened.get(), mail.applyAsLong(to)));
        }
        return opened.isPresent();
    }

    private void mail(StoredSubscription subscription, Consumer<BuyerAddress> mail) {
        addresses.of(subscription)
                .ifPresent(mail);
    }

    private void locked(long subscriptionId, Consumer<StoredSubscription> work) {
        transaction.executeWithoutResult(status -> store.tryLockRow(subscriptionId)
                .ifPresent(work));
    }

    private static void each(List<Long> ids, Consumer<Long> work) {
        for (Long id : ids) {
            try {
                work.accept(id);
            } catch (RuntimeException e) {
                log.error("정기 결제의 통지를 보내지 못했습니다. 다음 작업에서 다시 처리합니다: 정기 결제 {}", id, FailureTexts.loggable(e));
            }
        }
    }
}
