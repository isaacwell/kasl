package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CyclePeriods;
import dev.isaacwell.kasl.commerce.EndReason;
import dev.isaacwell.kasl.commerce.NoConsentAction;
import dev.isaacwell.kasl.commerce.internal.CommerceFeature;
import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.MailTemplate;
import java.time.LocalDate;
import java.util.Locale;
import org.jspecify.annotations.Nullable;

/**
 * 구매자에게 보내는 정기 결제의 메일. 호출한 쪽의 트랜잭션에서 발송함에 추가한다. 링크에는 토큰을 넣지 않는다: 로그인이 필요한 화면의 주소만 넣어, 메일을 다른 사람이 보아도 해지하거나 동의하지 못한다.
 */
class SubscriptionMails {

    private static final String KEY = SubscriptionTexts.PREFIX + "mail.";

    private final MailComposer composer;

    private final MailOutbox outbox;

    private final KaslLocales locales;

    private final SubscriptionTexts texts;

    private final String baseUrl;

    SubscriptionMails(MailComposer composer, MailOutbox outbox, KaslLocales locales, SubscriptionTexts texts,
            String baseUrl) {
        this.composer = composer;
        this.outbox = outbox;
        this.locales = locales;
        this.texts = texts;
        this.baseUrl = baseUrl;
    }

    /** 다음 회차의 예정 금액, 구매자의 응답을 기다리는 변경, 응답을 기다리는 마지막 날. */
    record Outlook(long amountWon, @Nullable PriceConsent awaiting, @Nullable LocalDate lastDay) {
    }

    /** 결제 전 알림: 결제 금액, 결제일, 결제 방법, 결제를 중단하는 방법(콘텐츠이용자 보호지침 제19조). */
    long preCharge(StoredSubscription subscription, BuyerAddress to, LocalDate chargeOn, Outlook outlook,
            @Nullable String method) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("pre-charge", subscription, locale)
                .fact(KEY + "fact.charge-on", texts.date(locale, chargeOn))
                .fact(KEY + "fact.amount", texts.won(locale, outlook.amountWon()))
                .fact(KEY + "fact.method", texts.method(locale, method));
        awaiting(mail, outlook, locale);
        mail.paragraph(KEY + "pre-charge.stop")
                .paragraph(KEY + "text", texts.cancellation(locale))
                .link(KEY + "link.cancel", page(subscription, "/cancel", locale));
        return send("pre-charge", to, mail);
    }

    /** 자동으로 갱신되는 기간의 종료일(방문판매법 제30조 제3항). 다음 기간이 무료이면 결제된다고 알리지 않고, 정해진 결제가 있으면 그날과 금액을 알린다. */
    long endDate(StoredSubscription subscription, BuyerAddress to, LocalDate renewOn, Outlook outlook,
            @Nullable NextPayment next, @Nullable String method) {
        Locale locale = to.locale();
        boolean charged = outlook.amountWon() > 0;
        MailTemplate.Builder mail = start("end-date", charged ? "body" : "body-free", subscription, locale)
                .fact(KEY + "fact.period-end", texts.date(locale, subscription.currentPeriodEnd()))
                .fact(KEY + (charged ? "fact.renew-on" : "fact.next-period-on"), texts.date(locale, renewOn));
        if (charged) {
            mail.fact(KEY + "fact.renew-amount", texts.won(locale, outlook.amountWon()));
        } else if (next != null) {
            mail.fact(KEY + "fact.next-charge-on", texts.date(locale, next.on()))
                    .fact(KEY + "fact.renew-amount", texts.won(locale, next.amountWon()));
        }
        if (charged || next != null) {
            mail.fact(KEY + "fact.method", texts.method(locale, method));
        }
        awaiting(mail, outlook, locale);
        mail.paragraph(KEY + "end-date.stop")
                .paragraph(KEY + "text", texts.cancellation(locale))
                .link(KEY + "link.cancel", page(subscription, "/cancel", locale));
        return send("end-date", to, mail);
    }

    /**
     * 금액 인상이나 유료 전환의 동의 요청(전자상거래법 제13조 제6항).
     *
     * @param lastDay
     *            응답을 기다리는 마지막 날
     * @param overdue
     *            결제 예정일이 이미 되었는지. 동의한 날에 바로 결제하므로 결제하는 날을 그렇게 알린다
     */
    long consentRequest(StoredSubscription subscription, BuyerAddress to, PriceConsent change,
            LocalDate lastDay, boolean overdue, @Nullable String method) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("consent-request", subscription, locale)
                .paragraph(KEY + "consent-request." + (change.introEnded() ? "intro" : "announced"));
        if (overdue) {
            mail.paragraph(KEY + "consent-request.overdue", texts.date(locale, change.appliesOn()));
        } else {
            mail.fact(KEY + "fact.change-on", texts.date(locale, change.appliesOn()));
        }
        mail.fact(KEY + "fact.old-amount", texts.won(locale, change.oldWon()))
                .fact(KEY + "fact.new-amount", texts.won(locale, change.newWon()))
                .fact(KEY + "fact.method", texts.method(locale, method));
        if (change.reason() != null) {
            mail.fact(KEY + "fact.reason", change.reason());
        }
        mail.paragraph(KEY + "consent-request.without." + change.withoutConsent()
                .name(), change.oldWon(), texts.date(locale, lastDay))
                .link(KEY + "link.price-change", page(subscription, "/price-change", locale));
        return send("consent-request", to, mail);
    }

    /** 결제하지 못했음, 다음 시도일, 결제 수단을 변경하는 방법과 해지. */
    long chargeFailed(StoredSubscription subscription, BuyerAddress to, long amountWon, LocalDate nextRetryOn,
            @Nullable String method) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("charge-failed", subscription, locale)
                .fact(KEY + "fact.amount", texts.won(locale, amountWon))
                .fact(KEY + "fact.method", texts.method(locale, method))
                .fact(KEY + "fact.retry-on", texts.date(locale, nextRetryOn))
                .paragraph(KEY + "charge-failed.method")
                .link(KEY + "link.subscription", page(subscription, "", locale))
                .paragraph(KEY + "charge-failed.stop")
                .link(KEY + "link.cancel", page(subscription, "/cancel", locale));
        return send("charge-failed", to, mail);
    }

    /** 종료했음과 환급액의 계산. */
    long ended(StoredSubscription subscription, BuyerAddress to, EndReason reason, LocalDate endedOn,
            @Nullable String text, @Nullable UsageRefund refund, @Nullable LocalDate refundDueOn) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("ended", subscription, locale)
                .paragraph(KEY + "ended." + reason.name())
                .fact(KEY + "fact.ended-on", texts.date(locale, endedOn));
        if (text != null && reason == EndReason.SELLER) {
            mail.fact(KEY + "fact.reason", text);
        }
        if (refund != null) {
            mail.fact(KEY + "fact.paid", texts.won(locale, refund.paidWon()))
                    .fact(KEY + "fact.usage", texts.text(locale, "usage", refund.usedDays(), refund.periodDays()));
            if (refund.refundedWon() > 0) {
                mail.fact(KEY + "fact.refunded", texts.won(locale, refund.refundedWon()));
            }
            mail.fact(KEY + "fact.refund", texts.won(locale, refund.refundWon()))
                    .paragraph(KEY + "refund.cancel-day." + (refund.cancelDayUsed() ? "used" : "unused"))
                    .paragraph(KEY + "refund.rounding." + (refund.roundedUp() ? "up" : "down"));
            if (refund.refundWon() > 0 && refundDueOn != null) {
                mail.paragraph(KEY + "refund.due", texts.date(locale, refundDueOn));
            }
        }
        mail.paragraph(KEY + "ended.no-more");
        if (reason != EndReason.MEMBER_LEFT) {
            mail.link(KEY + "link.subscription", page(subscription, "", locale));
        }
        return send("ended", to, mail);
    }

    /** 결제했음과 다음 결제일(전자상거래법 제8조 제3항). */
    long paid(StoredSubscription subscription, BuyerAddress to, StoredOrder order, CyclePeriods.Period period,
            @Nullable NextPayment next, @Nullable String method) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("paid", subscription, locale)
                .fact(KEY + "fact.order-number", order.orderNumber())
                .fact(KEY + "fact.amount", texts.won(locale, order.totalWon()))
                .fact(KEY + "fact.method", texts.method(locale, method))
                .fact(KEY + "fact.period", texts.text(locale, "period", texts.date(locale, period.start()),
                        texts.date(locale, period.end())));
        if (next != null) {
            mail.fact(KEY + "fact.next-charge-on", texts.date(locale, next.on()));
        }
        mail.link(KEY + "link.subscription", page(subscription, "", locale));
        return send("paid", to, mail);
    }

    /** 기간이 끝날 때 종료하도록 예약했음. */
    long cancelScheduled(StoredSubscription subscription, BuyerAddress to) {
        Locale locale = to.locale();
        return send("cancel-scheduled", to, start("cancel-scheduled", subscription, locale)
                .fact(KEY + "fact.ends-on", texts.date(locale, subscription.currentPeriodEnd()))
                .paragraph(KEY + "cancel-scheduled.change")
                .link(KEY + "link.subscription", page(subscription, "", locale)));
    }

    /** 해지 예약을 취소했음. 다시 결제되므로 다음 결제일을 알린다. */
    long cancelUndone(StoredSubscription subscription, BuyerAddress to, @Nullable NextPayment next) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("cancel-undone", subscription, locale);
        if (next != null) {
            mail.paragraph(KEY + "cancel-undone.resume")
                    .fact(KEY + "fact.next-charge-on", texts.date(locale, next.on()));
        }
        return send("cancel-undone", to, mail.link(KEY + "link.subscription", page(subscription, "", locale)));
    }

    /** 금액을 내리는 변경. 동의가 필요하지 않다. */
    long priceLowered(StoredSubscription subscription, BuyerAddress to, PriceConsent change) {
        Locale locale = to.locale();
        MailTemplate.Builder mail = start("price-lowered", subscription, locale)
                .fact(KEY + "fact.change-on", texts.date(locale, change.appliesOn()))
                .fact(KEY + "fact.old-amount", texts.won(locale, change.oldWon()))
                .fact(KEY + "fact.new-amount", texts.won(locale, change.newWon()));
        if (change.reason() != null) {
            mail.fact(KEY + "fact.reason", change.reason());
        }
        return send("price-lowered", to, mail.link(KEY + "link.subscription", page(subscription, "", locale)));
    }

    private void awaiting(MailTemplate.Builder mail, Outlook outlook, Locale locale) {
        PriceConsent change = outlook.awaiting();
        LocalDate lastDay = outlook.lastDay();
        if (change == null || lastDay == null) {
            return;
        }
        String without = change.withoutConsent() == NoConsentAction.END
                ? "END"
                : outlook.amountWon() == 0 ? "KEEP_FREE" : "KEEP_PRICE";
        mail.paragraph(KEY + "awaiting." + without, change.oldWon(), change.newWon(), texts.date(locale, lastDay));
    }

    private MailTemplate.Builder start(String kind, StoredSubscription subscription, Locale locale) {
        return start(kind, "body", subscription, locale);
    }

    private MailTemplate.Builder start(String kind, String body, StoredSubscription subscription, Locale locale) {
        return MailTemplate.builder(KEY + kind + ".subject", subscription.name())
                .paragraph(KEY + kind + "." + body, composer.siteLabel(locale), subscription.name());
    }

    private long send(String kind, BuyerAddress to, MailTemplate.Builder mail) {
        return outbox.enqueue("commerce.subscription." + kind, composer.compose(to.email(), to.locale(), mail
                .build()));
    }

    private String page(StoredSubscription subscription, String path, Locale locale) {
        return baseUrl + locales.pathPrefix(locale) + path(subscription.id()) + path;
    }

    /** 정기 결제의 화면. */
    static String path(long subscriptionId) {
        return CommerceFeature.PAGES + "/subscriptions/" + subscriptionId;
    }
}
