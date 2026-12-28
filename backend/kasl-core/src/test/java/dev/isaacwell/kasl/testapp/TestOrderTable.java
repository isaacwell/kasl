package dev.isaacwell.kasl.testapp;

import dev.isaacwell.kasl.autoconfigure.internal.OnSellingSiteCondition;
import dev.isaacwell.kasl.retention.RetentionTables;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.type.AnnotatedTypeMetadata;

/** 판매를 설정하지 않은 테스트의 주문 표. 거래 기록({@link TestOrders})이 없어 표의 보관 성격만 선언한다. */
@Configuration(proxyBeanMethods = false)
@Conditional(TestOrderTable.OnNotSelling.class)
public class TestOrderTable {

    @Bean
    RetentionTables testOrderTables() {
        return RetentionTables.notHeld("테스트용 테이블", "site.test_order");
    }

    /** 판매하지 않는 설정. */
    static class OnNotSelling implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return !OnSellingSiteCondition.sells(context.getEnvironment());
        }
    }
}
