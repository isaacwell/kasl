package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.testapp.CommerceTestApplication;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** 테스트용 결제 업체로 결제하고 환급하는 앱에서 청약철회를 확인하는 테스트. */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@KaslIntegrationTest(classes = {CommerceTestApplication.class, PaymentTestSupport.class,
        WithdrawalTestSupport.class}, properties = "kasl.commerce.payment.provider=fake")
@interface WithdrawalIntegrationTest {
}
