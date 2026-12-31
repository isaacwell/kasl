package dev.isaacwell.kasl.autoconfigure.internal;

import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.support.BeanDefinitionOverrideException;
import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;
import org.springframework.core.annotation.Order;
import org.springframework.core.type.MethodMetadata;

/**
 * 사이트의 빈과 KASL의 빈이 이름이 같아 앱이 시작하지 못할 때, 이름을 변경할 사이트의 클래스를 알린다.
 *
 * <p>
 * Spring Boot의 안내는 두 정의의 위치와 {@code spring.main.allow-bean-definition-overriding=true}를 권한다. 그대로 따르면 KASL의 빈이 말없이
 * 사라지므로, 한쪽이 KASL이면 이 안내가 먼저 답한다. 둘 다 KASL이 아니면 답하지 않아 Spring Boot의 안내가 표시된다.
 */
@Order(0)
public final class BeanNameClashFailureAnalyzer extends AbstractFailureAnalyzer<BeanDefinitionOverrideException> {

    private static final String KASL_PACKAGE = "dev.isaacwell.kasl.";

    @Override
    protected @Nullable FailureAnalysis analyze(Throwable rootFailure, BeanDefinitionOverrideException cause) {
        Source added = Source.of(cause.getBeanDefinition());
        Source existing = Source.of(cause.getExistingDefinition());
        if (added.isKasl() == existing.isKasl() || added.className() == null || existing.className() == null) {
            return null;
        }
        Source site = added.isKasl() ? existing : added;
        Source kasl = added.isKasl() ? added : existing;
        String name = cause.getBeanName();
        String description = """
                사이트의 빈과 KASL의 빈이 같은 이름을 사용해 앱을 시작할 수 없습니다: %s

                    사이트: %s
                    KASL: %s""".formatted(name, site.describe(), kasl.describe());
        String action = site.method() == null
                ? """
                        사이트의 클래스 이름을 변경하세요: %s
                        빈의 이름은 클래스 이름에서 정해집니다. 클래스 이름에 기능 이름을 붙이면 겹치지 않습니다."""
                        .formatted(site.className())
                : """
                        사이트의 @Bean 메소드 이름을 변경하세요: %s
                        빈의 이름은 @Bean 메소드 이름에서 정해집니다.""".formatted(site.describe());
        return new FailureAnalysis(description, action + "\n"
                + "spring.main.allow-bean-definition-overriding은 true로 설정하지 마세요. 두 빈 가운데 하나가 알림 없이 사라집니다.", cause);
    }

    /**
     * 빈을 정의한 곳.
     *
     * @param className
     *            정의한 클래스({@code @Bean} 메소드면 그 메소드가 있는 클래스). 알 수 없으면 null
     * @param method
     *            {@code @Bean} 메소드 이름. 클래스 자체가 빈이면 null
     */
    private record Source(@Nullable String className, @Nullable String method) {

        static Source of(BeanDefinition definition) {
            if (definition instanceof AnnotatedBeanDefinition annotated) {
                MethodMetadata factory = annotated.getFactoryMethodMetadata();
                if (factory != null) {
                    return new Source(factory.getDeclaringClassName(), factory.getMethodName());
                }
            }
            return new Source(definition.getBeanClassName(), null);
        }

        boolean isKasl() {
            return className != null && className.startsWith(KASL_PACKAGE);
        }

        String describe() {
            return method == null ? String.valueOf(className) : className + "." + method + "()";
        }
    }
}
