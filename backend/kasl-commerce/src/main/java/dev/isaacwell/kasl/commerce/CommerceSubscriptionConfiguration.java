package dev.isaacwell.kasl.commerce;

import dev.isaacwell.kasl.commerce.internal.subscription.SubscriptionBeans;
import dev.isaacwell.kasl.legal.RecurringPayment;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 정기 결제의 실행: 등록, 회차의 결제, 해지, 금액 변경의 동의, 통지. 정기 결제를 제공한다고 선언한 사이트에만 있다: 선언하지 않은 사이트에는 작업, 메일, 처리방침의 항목이 추가되지 않는다.
 */
@Configuration(proxyBeanMethods = false)
@Conditional(CommerceSubscriptionConfiguration.OnRecurring.class)
@Import(SubscriptionBeans.class)
class CommerceSubscriptionConfiguration {

    /** {@code kasl.legal.sales.recurring}이 none이 아닌지. */
    static final class OnRecurring implements Condition {

        @Override
        public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
            return Binder.get(context.getEnvironment())
                    .bind("kasl.legal.sales.recurring", RecurringPayment.class)
                    .orElse(RecurringPayment.NONE) != RecurringPayment.NONE;
        }
    }
}
