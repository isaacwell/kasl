package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.autoconfigure.OverridableBeans;
import dev.isaacwell.kasl.autoconfigure.internal.KaslBeanSlots.Filled;
import java.util.List;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;

/**
 * 시작할 때 사이트가 덮어쓴 KASL 빈을 본다 ({@link OverridableBeans}). 목록 밖이면 경고, 보안 빈이면 시작을 막는다.
 */
public final class BeanOverrideValidator implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(BeanOverrideValidator.class);

    private final Supplier<List<Filled>> slots;

    public BeanOverrideValidator(ConfigurableListableBeanFactory beanFactory) {
        this(() -> KaslBeanSlots.find(beanFactory));
    }

    BeanOverrideValidator(Supplier<List<Filled>> slots) {
        this.slots = slots;
    }

    @Override
    public void afterSingletonsInstantiated() {
        List<Filled> filled = slots.get();
        List<Filled> forbidden = filled.stream()
                .filter(Filled::forbidden)
                .toList();
        if (!forbidden.isEmpty()) {
            throw new IllegalStateException("사이트는 KASL의 보안 빈을 덮어쓰지 않습니다: " + describe(forbidden)
                    + ". 보안 설정은 코어가 정합니다");
        }
        List<Filled> unlisted = filled.stream()
                .filter(Filled::unlisted)
                .toList();
        if (!unlisted.isEmpty()) {
            log.warn("사이트가 덮어쓰기 목록(OverridableBeans) 밖의 KASL 빈을 덮어썼습니다: {}. 다음 버전에서 이 자리가 바뀌어도 알리지 않습니다."
                    + " 목록은 docs/recipes/overrides.md에 있습니다", describe(unlisted));
        }
    }

    private static String describe(List<Filled> filled) {
        return String.join(", ", filled.stream()
                .map(item -> item.type()
                        .getName() + " ← " + item.origin())
                .toList());
    }
}
