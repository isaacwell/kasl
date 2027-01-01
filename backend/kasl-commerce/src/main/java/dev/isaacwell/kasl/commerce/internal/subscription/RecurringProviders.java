package dev.isaacwell.kasl.commerce.internal.subscription;

import dev.isaacwell.kasl.commerce.internal.CommerceErrors;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.internal.PaymentGateway;
import java.util.Optional;

/** 정기 결제를 지원하는 업체 구현의 조회. */
class RecurringProviders {

    private final PaymentGateway gateway;

    RecurringProviders(PaymentGateway gateway) {
        this.gateway = gateway;
    }

    /** 새로 등록하는 결제 수단에 사용하는 구현. */
    Optional<RecurringPaymentProvider> current() {
        return gateway.current()
                .filter(RecurringPaymentProvider.class::isInstance)
                .map(RecurringPaymentProvider.class::cast);
    }

    RecurringPaymentProvider requireCurrent() {
        return current().orElseThrow(() -> CommerceErrors.coded(CommerceErrors.PAYMENT_UNAVAILABLE,
                "payment-unavailable"));
    }

    /** 등록할 때 저장한 이름으로 찾는다. */
    RecurringPaymentProvider require(String key) {
        return gateway.find(key)
                .filter(RecurringPaymentProvider.class::isInstance)
                .map(RecurringPaymentProvider.class::cast)
                .orElseThrow(() -> new IllegalStateException("이 결제 수단을 등록한 결제대행 업체의 정기 결제 구현이 없습니다: \"" + key
                        + "\". 정기 결제가 남아 있는 동안 구현의 의존성을 유지하세요"));
    }

    /** 결제할 금액이 업체의 최소 금액보다 적으면 거부한다. 0원은 업체에 요청하지 않으므로 검사하지 않는다. */
    void requireChargeable(long amountWon) {
        long minimum = requireCurrent().minimumAmountWon();
        if (amountWon > 0 && amountWon < minimum) {
            throw CommerceErrors.coded(CommerceErrors.PAYMENT_UNAVAILABLE, "payment-minimum", minimum);
        }
    }

    /** 등록 창이 금액과 주기를 표시하고 구매자의 확인을 받는지. 그렇다면 금액을 인상할 때 다시 등록해야 업체의 확인도 새 금액과 같아진다. */
    boolean enrollmentShowsTerms() {
        return current().filter(provider -> provider.capabilities()
                .contains(PaymentCapability.ENROLLMENT_SHOWS_TERMS))
                .isPresent();
    }
}
