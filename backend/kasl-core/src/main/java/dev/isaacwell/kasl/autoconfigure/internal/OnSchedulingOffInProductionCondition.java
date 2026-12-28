package dev.isaacwell.kasl.autoconfigure.internal;

import org.springframework.boot.autoconfigure.condition.AllNestedConditions;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Conditional;

/**
 * 운영 환경의 웹 앱(앱 모드)이 예약 작업을 끄고({@code kasl.scheduling.enabled=false}) 시작할 때만 참이다. 끈 것을 시작 로그와 점검 알림으로 드러내는 구성에 붙인다.
 */
public class OnSchedulingOffInProductionCondition extends AllNestedConditions {

    OnSchedulingOffInProductionCondition() {
        super(ConfigurationPhase.REGISTER_BEAN);
    }

    @Conditional(OnAppModeCondition.class)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebAppMode {
    }

    @ConditionalOnProperty(name = "kasl.environment", havingValue = "production", matchIfMissing = true)
    static class Production {
    }

    @ConditionalOnProperty(name = "kasl.scheduling.enabled", havingValue = "false")
    static class SchedulingOff {
    }
}
