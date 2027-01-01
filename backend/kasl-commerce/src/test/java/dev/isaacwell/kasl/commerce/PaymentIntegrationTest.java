package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 결제와 환급을 실제로 실행하는 테스트. 업체는 {@link FakePaymentProvider}다. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@KaslIntegrationTest(classes = {CommerceTestApplication.class,
        PaymentTestSupport.class}, properties = {"kasl.commerce.payment.provider=fake",
                "kasl.ops-alert.recipients=ops@example.org"})
@interface PaymentIntegrationTest {
}
