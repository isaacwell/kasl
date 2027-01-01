package dev.isaacwell.kasl.commerce.testapp;

import dev.isaacwell.kasl.i18n.MessageBasenames;
import java.util.List;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

/**
 * 사이트 앱 역할을 하는 테스트용 앱. 코어, 회원 모듈, 주문·결제 모듈의 자동 구성으로 실행된다.
 */
@SpringBootApplication
public class CommerceTestApplication {

    @Bean
    MessageBasenames testCommerceMessages() {
        return () -> List.of("messages/commerce-test");
    }

    @Bean
    TestPaymentProvider testPaymentProvider() {
        return new TestPaymentProvider();
    }

    @Bean
    TestOrderHandler testOrderHandler() {
        return new TestOrderHandler();
    }

    @Bean
    TestOrderGuard testOrderGuard() {
        return new TestOrderGuard();
    }
}
