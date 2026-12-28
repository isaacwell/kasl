package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.autoconfigure.OverridableBeans;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.annotation.AnnotatedBeanDefinition;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.annotation.ImportCandidates;
import org.springframework.context.annotation.Bean;
import org.springframework.core.type.MethodMetadata;
import org.springframework.util.ClassUtils;

/**
 * KASL 자동 구성이 "같은 타입의 빈이 없을 때만" 만드는 자리({@code @ConditionalOnMissingBean})와 그 자리를 지금 채운 빈.
 *
 * <p>
 * 켜진 KASL 자동 구성(패키지 {@code dev.isaacwell.kasl})과 그 안의 설정 클래스에서 {@code @ConditionalOnMissingBean}이 붙은 {@code @Bean} 메소드와
 * 설정 클래스를 찾는다. 자리마다 그 타입의 빈을 찾아 어디서 정의했는지 본다. KASL 패키지와 Spring 패키지 밖에서 정의한 빈은 사이트가 덮어쓴 것이다.
 */
public final class KaslBeanSlots {

    static final String KASL_PACKAGE = "dev.isaacwell.kasl.";

    /** 자리 하나를 채운 빈. */
    public record Filled(Class<?> type, String beanName, String origin, boolean site) {

        /** 사이트가 덮어쓴 빈인데 덮어쓰기 목록에 없다. */
        public boolean unlisted() {
            return site && !OverridableBeans.isAllowed(type);
        }

        /** 사이트가 덮어쓴 보안 빈이다. */
        public boolean forbidden() {
            return site && OverridableBeans.isForbidden(type);
        }
    }

    private KaslBeanSlots() {
    }

    /**
     * 자리마다 그 자리를 채운 빈. 같은 타입의 자리가 여러 곳에 있으면 한 번만 본다.
     */
    public static List<Filled> find(ConfigurableListableBeanFactory beanFactory) {
        ClassLoader classLoader = classLoader(beanFactory);
        Set<Class<?>> types = new LinkedHashSet<>();
        for (Class<?> configuration : activeAutoConfigurations(beanFactory)) {
            collect(configuration, type -> isRegistered(beanFactory, type), classLoader, types);
        }
        List<Filled> filled = new ArrayList<>();
        for (Class<?> type : types) {
            for (String beanName : beanFactory.getBeanNamesForType(type, true, false)) {
                String origin = origin(beanFactory, beanName);
                filled.add(new Filled(type, beanName, origin, isSite(origin)));
            }
        }
        return filled;
    }

    /**
     * 켜졌는지와 상관없이 KASL 자동 구성(클래스패스의 모든 KASL 모듈)이 두는 자리의 타입. 덮어쓰기 목록이 닫혀 있는지 테스트가 본다.
     */
    public static Set<Class<?>> declaredSlotTypes(ClassLoader classLoader) {
        Set<Class<?>> types = new LinkedHashSet<>();
        for (String name : ImportCandidates.load(AutoConfiguration.class, classLoader)) {
            Class<?> type = name.startsWith(KASL_PACKAGE) ? load(name, classLoader) : null;
            if (type != null) {
                collect(type, configuration -> true, classLoader, types);
            }
        }
        return types;
    }

    /** 켜진(빈으로 등록된) KASL 자동 구성 클래스. */
    public static List<Class<?>> activeAutoConfigurations(ConfigurableListableBeanFactory beanFactory) {
        ClassLoader classLoader = classLoader(beanFactory);
        List<Class<?>> active = new ArrayList<>();
        for (String name : ImportCandidates.load(AutoConfiguration.class, classLoader)) {
            if (!name.startsWith(KASL_PACKAGE)) {
                continue;
            }
            Class<?> type = load(name, classLoader);
            if (type != null && isRegistered(beanFactory, type)) {
                active.add(type);
            }
        }
        return active;
    }

    private static boolean isRegistered(ConfigurableListableBeanFactory beanFactory, Class<?> configuration) {
        return beanFactory.getBeanNamesForType(configuration, true, false).length > 0;
    }

    private static ClassLoader classLoader(ConfigurableListableBeanFactory beanFactory) {
        ClassLoader classLoader = beanFactory.getBeanClassLoader();
        if (classLoader == null) {
            classLoader = ClassUtils.getDefaultClassLoader();
        }
        return classLoader != null ? classLoader : KaslBeanSlots.class.getClassLoader();
    }

    /**
     * 설정 클래스에 붙은 자리는 늘 모으고(그 자리가 채워져 꺼졌을 수 있다), {@code @Bean} 메소드의 자리는 켜진 설정 클래스에서만 모은다.
     */
    private static void collect(Class<?> configuration, Predicate<Class<?>> active, ClassLoader classLoader,
            Set<Class<?>> types) {
        ConditionalOnMissingBean onClass = configuration.getAnnotation(ConditionalOnMissingBean.class);
        if (onClass != null) {
            types.addAll(declaredTypes(onClass, null, classLoader));
        }
        if (!active.test(configuration)) {
            return;
        }
        for (Method method : configuration.getDeclaredMethods()) {
            ConditionalOnMissingBean onMethod = method.getAnnotation(ConditionalOnMissingBean.class);
            if (onMethod != null && method.isAnnotationPresent(Bean.class)) {
                types.addAll(declaredTypes(onMethod, method.getReturnType(), classLoader));
            }
        }
        for (Class<?> nested : configuration.getDeclaredClasses()) {
            collect(nested, active, classLoader, types);
        }
    }

    private static List<Class<?>> declaredTypes(ConditionalOnMissingBean annotation, @Nullable Class<?> returnType,
            ClassLoader classLoader) {
        List<Class<?>> types = new ArrayList<>(List.of(annotation.value()));
        for (String name : annotation.type()) {
            Class<?> type = load(name, classLoader);
            if (type != null) {
                types.add(type);
            }
        }
        if (types.isEmpty() && returnType != null) {
            types.add(returnType);
        }
        return types;
    }

    private static @Nullable Class<?> load(String name, ClassLoader classLoader) {
        try {
            return ClassUtils.forName(name, classLoader);
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    /** 빈을 정의한 곳: {@code @Bean} 메소드면 {@code 클래스#메소드}, 스캔한 클래스면 그 클래스, 모르면 정의의 설명. */
    static String origin(ConfigurableListableBeanFactory beanFactory, String beanName) {
        if (!beanFactory.containsBeanDefinition(beanName)) {
            return "(등록한 객체) " + beanName;
        }
        // 합친 정의(RootBeanDefinition)에는 @Bean 메소드의 정보가 없어 원래 정의를 본다.
        BeanDefinition definition = beanFactory.getBeanDefinition(beanName);
        if (definition instanceof AnnotatedBeanDefinition annotated) {
            MethodMetadata factoryMethod = annotated.getFactoryMethodMetadata();
            if (factoryMethod != null) {
                return factoryMethod.getDeclaringClassName() + "#" + factoryMethod.getMethodName();
            }
        }
        String className = definition.getBeanClassName();
        if (className != null) {
            return className;
        }
        String description = definition.getResourceDescription();
        return description != null ? description : beanName;
    }

    static boolean isSite(String origin) {
        return !origin.startsWith(KASL_PACKAGE) && !origin.startsWith("org.springframework.");
    }
}
