package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.legal.RecurringPayment;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.i18n.KstTime;
import java.time.LocalDate;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.springframework.context.MessageSource;

/** 화면과 메일이 함께 사용하는 문구. */
class SubscriptionTexts {

    /** 문구의 키의 앞부분. */
    static final String PREFIX = "kasl.commerce.subscription.";

    private final MessageSource messages;

    private final SalesLookup sales;

    SubscriptionTexts(MessageSource messages, SalesLookup sales) {
        this.messages = messages;
        this.sales = sales;
    }

    String text(Locale locale, String name, Object... arguments) {
        return messages.getMessage(PREFIX + name, arguments, locale);
    }

    String message(Locale locale, String key, Object... arguments) {
        return messages.getMessage(key, arguments, locale);
    }

    String won(Locale locale, long amountWon) {
        return text(locale, "won", amountWon);
    }

    /** 화면의 날짜와 같은 표기. */
    String date(Locale locale, LocalDate day) {
        return KstTime.formatDate(day, locale);
    }

    /** 결제 수단의 표시용 이름. 이름이 없으면 등록한 결제 수단이라고 표시한다. */
    String method(Locale locale, @Nullable String label) {
        return label == null ? text(locale, "method-unnamed") : label;
    }

    /** 해지하는 방법과 효과. */
    String cancellation(Locale locale) {
        return messages.getMessage("kasl.commerce.notice.recurring-cancel."
                + (sales.recurring() == RecurringPayment.PERIOD_END_OR_REFUND
                        ? "period-end-or-refund"
                        : "prorated-refund"),
                null, locale);
    }

    /**
     * 구매자가 동의하는 금액 변경의 내용: 변경하는 날, 변경 전과 후의 금액, 결제 방법, 동의하지 않을 때의 결과, 해지의 방법과 효과.
     *
     * @param chargeOn
     *            변경한 금액으로 처음 결제하는 날
     * @param lastDay
     *            응답을 기다리는 마지막 날. 동의하지 않으면 종료하는 변경이면 이날 종료한다
     */
    ConsentText consent(PriceConsent change, LocalDate chargeOn, LocalDate lastDay, @Nullable String label,
            Locale locale) {
        String key = PREFIX + "consent." + (change.introEnded() ? "intro" : "announced") + "." + change
                .withoutConsent()
                .name();
        String text = messages.getMessage(key,
                new Object[]{date(locale, chargeOn), change.oldWon(), change.newWon(), method(locale, label),
                        cancellation(locale),
                        date(locale, lastDay),
                        change.reason() == null ? "" : change.reason()},
                locale);
        return ConsentText.of(locale, key, text);
    }
}
