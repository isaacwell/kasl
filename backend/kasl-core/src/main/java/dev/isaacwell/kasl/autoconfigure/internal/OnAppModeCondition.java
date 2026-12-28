package dev.isaacwell.kasl.autoconfigure.internal;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 서버 명령 모드({@code kasl.ops})와 조건 보고 모드({@code kasl.mode=conditions})가 아닐 때만 참이다. 예약 작업처럼 앱 모드에서만 돌아야 하는 구성에 붙인다.
 */
public class OnAppModeCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        String ops = context.getEnvironment()
                .getProperty("kasl.ops");
        String mode = context.getEnvironment()
                .getProperty("kasl.mode");
        return (ops == null || ops.isBlank()) && !"conditions".equalsIgnoreCase(mode == null ? "" : mode.strip());
    }
}
