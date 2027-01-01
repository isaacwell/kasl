package dev.isaacwell.kasl.commerce.payment.internal;

import dev.isaacwell.kasl.commerce.internal.StoredOrder;
import dev.isaacwell.kasl.commerce.payment.BuyerField;
import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentBuyer;
import dev.isaacwell.kasl.commerce.payment.PaymentInquiry;
import dev.isaacwell.kasl.commerce.payment.PaymentMethodKind;
import dev.isaacwell.kasl.commerce.payment.PaymentOrigin;
import dev.isaacwell.kasl.commerce.payment.PaymentProvider;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import dev.isaacwell.kasl.legal.SalesKind;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/** 업체 구현에 넘기는 값의 구현. 기록에 구매자의 정보와 식별값이 남지 않게 문자열로는 참조 번호만 표시한다. */
public final class PaymentValues {

    private PaymentValues() {
    }

    /** 시도마다 하나인 중복 방지 키. */
    static String requestKey(Attempt attempt) {
        return "pay-" + attempt.reference();
    }

    static PaymentInquiry inquiry(Attempt attempt) {
        return new Inquiry(attempt.reference(), Optional.ofNullable(attempt.providerPaymentId()), attempt.origin());
    }

    static PaymentInquiry cycleInquiry(String reference) {
        return new Inquiry(reference, Optional.empty(), PaymentOrigin.RECURRING);
    }

    static PaymentReturn returned(Attempt attempt, Map<String, List<String>> parameters) {
        return new Returned(attempt.reference(), attempt.amountWon(), requestKey(attempt), Map.copyOf(parameters));
    }

    /**
     * 업체에 넘기는 구매자의 정보. 구현이 선언한 항목만 넘긴다.
     *
     * @param order
     *            주문
     * @param provider
     *            업체 구현
     */
    public static PaymentBuyer buyer(StoredOrder order, PaymentProvider provider) {
        Set<BuyerField> fields = provider.buyerFields();
        StoredOrder.Person person = order.person();
        return new BuyerValues(value(fields, BuyerField.NAME, person.buyerName()), value(fields, BuyerField.EMAIL,
                person.buyerEmail()), value(fields, BuyerField.PHONE, person.buyerPhone()));
    }

    private static Optional<String> value(Set<BuyerField> fields, BuyerField field, @Nullable String value) {
        return fields.contains(field) ? Optional.ofNullable(value) : Optional.empty();
    }

    /** 용역이나 디지털 콘텐츠의 제공 시기. */
    static Optional<String> servicePeriod(StoredOrder order) {
        return order.lines()
                .stream()
                .filter(line -> line.kind() != SalesKind.GOODS)
                .map(StoredOrder.Line::supplyTermsOrNull)
                .filter(Objects::nonNull)
                .findFirst();
    }

    record Inquiry(String attemptRef, Optional<String> providerPaymentId,
            PaymentOrigin origin) implements PaymentInquiry {
    }

    record BuyerValues(Optional<String> name, Optional<String> email, Optional<String> phone) implements PaymentBuyer {

        @Override
        public String toString() {
            return "PaymentBuyer[]";
        }
    }

    record Begin(String attemptRef, long amountWon, String title, Optional<String> servicePeriod, URI returnUrl,
            URI cancelUrl, Locale locale, Set<PaymentMethodKind> methods, PaymentBuyer buyer) implements PaymentBegin {

        /** 복귀 주소의 토큰을 표시하지 않는다. */
        @Override
        public String toString() {
            return "PaymentBegin[" + attemptRef + "]";
        }
    }

    record Returned(String attemptRef, long amountWon, String requestKey,
            Map<String, List<String>> parameters) implements PaymentReturn {

        @Override
        public String toString() {
            return "PaymentReturn[" + attemptRef + "]";
        }
    }

    record Charge(String attemptRef, long amountWon, String title, Optional<String> servicePeriod, String requestKey,
            StoredCredential credential, PaymentBuyer buyer) implements RecurringCharge {

        @Override
        public String toString() {
            return "RecurringCharge[" + attemptRef + "]";
        }
    }
}
