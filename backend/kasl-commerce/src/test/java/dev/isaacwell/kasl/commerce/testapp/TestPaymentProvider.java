package dev.isaacwell.kasl.commerce.testapp;

import dev.isaacwell.kasl.commerce.payment.EnrollmentBegin;
import dev.isaacwell.kasl.commerce.payment.EnrollmentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentBegin;
import dev.isaacwell.kasl.commerce.payment.PaymentCapability;
import dev.isaacwell.kasl.commerce.payment.PaymentInquiry;
import dev.isaacwell.kasl.commerce.payment.PaymentLaunch;
import dev.isaacwell.kasl.commerce.payment.PaymentReport;
import dev.isaacwell.kasl.commerce.payment.PaymentReturn;
import dev.isaacwell.kasl.commerce.payment.RecurringCharge;
import dev.isaacwell.kasl.commerce.payment.RecurringPaymentProvider;
import dev.isaacwell.kasl.commerce.payment.RefundOrder;
import dev.isaacwell.kasl.commerce.payment.RefundReport;
import dev.isaacwell.kasl.commerce.payment.StoredCredential;
import java.time.Duration;
import java.util.Set;

/** 설정의 검사에만 사용하는 결제대행 업체의 구현. 결제를 실행하지 않는다. */
public class TestPaymentProvider implements RecurringPaymentProvider {

    @Override
    public String key() {
        return "test";
    }

    @Override
    public Set<PaymentCapability> capabilities() {
        return Set.of(PaymentCapability.PARTIAL_REFUND, PaymentCapability.INQUIRE_BY_ATTEMPT_REF);
    }

    @Override
    public Duration callTimeout() {
        return Duration.ofSeconds(30);
    }

    @Override
    public Duration settlementWindow() {
        return Duration.ofMinutes(30);
    }

    @Override
    public PaymentLaunch begin(PaymentBegin request) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PaymentReport complete(PaymentReturn returned) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PaymentReport inquire(PaymentInquiry inquiry) {
        throw new UnsupportedOperationException();
    }

    @Override
    public RefundReport refund(RefundOrder order) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PaymentLaunch beginEnrollment(EnrollmentBegin request) {
        throw new UnsupportedOperationException();
    }

    @Override
    public EnrollmentReport completeEnrollment(PaymentReturn returned) {
        throw new UnsupportedOperationException();
    }

    @Override
    public PaymentReport charge(RecurringCharge charge) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void revoke(StoredCredential credential) {
        throw new UnsupportedOperationException();
    }
}
