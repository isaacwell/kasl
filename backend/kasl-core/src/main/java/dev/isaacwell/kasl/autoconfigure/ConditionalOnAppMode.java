package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.autoconfigure.internal.OnAppModeCondition;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.context.annotation.Conditional;

/**
 * 앱 모드에서만 만드는 빈: 서버 명령 모드({@code kasl.ops})와 조건 보고 모드({@code kasl.mode=conditions})에서는 만들지 않는다. 자료가 맞지 않을 때 앱의 시작을 막는
 * 검사에 붙인다: 그 문제를 살피는 서버 명령까지 막지 않는다.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
@Conditional(OnAppModeCondition.class)
public @interface ConditionalOnAppMode {
}
