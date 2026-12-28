package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.legal.SalesKind;
import java.util.List;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * 물건이나 유료 서비스를 파는 사이트({@code kasl.legal.sales.kinds}에 none이 아닌 값이 있는 사이트)에서만 참이다. 파는 사이트에만 있는 화면, 메뉴, 매일 작업, 설정 키의 구성에
 * 붙인다: 팔지 않는 사이트에는 아무것도 늘지 않는다.
 */
public class OnSellingSiteCondition implements Condition {

    @Override
    public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
        return sells(Binder.get(context.getEnvironment()));
    }

    /** 이 실행 설정의 사이트가 파는지. */
    public static boolean sells(Environment environment) {
        return sells(Binder.get(environment));
    }

    /** 설정에서 파는지를 읽는다. 프론트의 {@code build-settings.ts}를 만들 때도 같은 판단을 쓴다. */
    public static boolean sells(Binder binder) {
        return binder.bind("kasl.legal.sales.kinds", Bindable.listOf(SalesKind.class))
                .orElseGet(List::of)
                .stream()
                .anyMatch(kind -> kind != SalesKind.NONE);
    }
}
