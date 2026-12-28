package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.autoconfigure.KnownSettingPrefixes;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.context.properties.ConfigurationPropertiesBean;
import org.springframework.boot.context.properties.bind.AbstractBindHandler;
import org.springframework.boot.context.properties.bind.BindContext;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.bind.PropertySourcesPlaceholdersResolver;
import org.springframework.boot.context.properties.bind.UnboundConfigurationPropertiesException;
import org.springframework.boot.context.properties.bind.handler.NoUnboundElementsBindHandler;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.origin.Origin;
import org.springframework.context.ApplicationContext;
import org.springframework.core.ResolvableType;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * {@code kasl.} 아래에 KASL과 설치한 모듈이 모르는 이름이 있으면 시작을 막는다. 잘못 적은 이름이 조용히 무시되고 기본값으로 도는 것을 막는다.
 *
 * <p>
 * 설정 record마다 Spring의 {@link NoUnboundElementsBindHandler}로 다시 묶어 남는 이름을 모은다. JVM 시스템 속성은 빌드와 테스트 도구가 함께 쓰므로 거기서 온 이름은
 * 보지 않는다. 묶을 때의 값으로는 함께 읽는다.
 *
 * <p>
 * 환경 변수의 모르는 {@code KASL_} 이름은 시작을 막지 않고 WARN 로그로 알린다({@link EnvironmentSettingNames}). 환경 변수는 앱의 설정만 담는 곳이 아니라 컨테이너 실행
 * 도구가 스스로 넣는 이름(이름이 {@code kasl}인 서비스의 {@code KASL_SERVICE_HOST} 등)이 섞일 수 있고, 새 배포 유닛의 이름을 모르는 이전 이미지로 되돌리는 일도 막지 않아야
 * 한다. 개발 환경에서는 보지 않는다: 개발용 명령이 쓰는 {@code KASL_DEV_…}·{@code KASL_E2E_…} 등이 앱에도 그대로 넘어온다.
 */
public final class UnknownSettingNames implements SmartInitializingSingleton {

    private static final Logger log = LoggerFactory.getLogger(UnknownSettingNames.class);

    private static final ConfigurationPropertyName KASL = ConfigurationPropertyName.of("kasl");

    private final ApplicationContext context;
    private final ObjectProvider<KnownSettingPrefixes> prefixes;

    public UnknownSettingNames(ApplicationContext context, ObjectProvider<KnownSettingPrefixes> prefixes) {
        this.context = context;
        this.prefixes = prefixes;
    }

    @Override
    public void afterSingletonsInstantiated() {
        List<Target> targets = targets();
        List<ConfigurationPropertyName> known = new ArrayList<>(targets.stream()
                .map(Target::prefix)
                .toList());
        prefixes.orderedStream()
                .flatMap(item -> item.prefixes()
                        .stream())
                .map(ConfigurationPropertyName::of)
                .forEach(known::add);
        Set<String> unknown = new TreeSet<>();
        for (Target target : targets) {
            collect(target, known, unknown);
        }
        if (!unknown.isEmpty()) {
            throw new IllegalStateException("모르는 설정 이름이 있습니다: " + String.join(", ", unknown)
                    + ". 이름을 확인하세요. kasl. 아래에는 이 버전의 KASL과 설치한 모듈이 아는 이름만 둘 수 있습니다. 사이트의 설정은 다른 접두어에 두세요");
        }
        if (context.getBean(KaslProperties.class)
                .environment() == KaslEnvironment.PRODUCTION) {
            warnEnvironmentVariables(targets, known);
        }
    }

    private void warnEnvironmentVariables(List<Target> targets, List<ConfigurationPropertyName> known) {
        EnvironmentSettingNames names = new EnvironmentSettingNames();
        targets.forEach(target -> names.add(target.prefix()
                .toString(), target.type()));
        known.stream()
                .filter(prefix -> targets.stream()
                        .noneMatch(target -> target.prefix()
                                .equals(prefix)))
                .forEach(prefix -> names.addOpenPrefix(prefix.toString()));
        List<String> unknown = names.unknown(environmentVariables());
        if (!unknown.isEmpty()) {
            log.warn(
                    "앱이 모르는 KASL_ 환경 변수가 있어 사용하지 않습니다: {}. 설정 이름을 잘못 적었으면 고치세요. 설치하지 않은 모듈의 설정이면 지우고, 앱의 설정이 아니면 그대로 두어도 됩니다",
                    unknown.stream()
                            .map(name -> name + "(가까운 이름: " + String.join(", ", names.nearest(name)) + ")")
                            .collect(Collectors.joining(", ")));
        }
    }

    private List<String> environmentVariables() {
        List<String> variables = new ArrayList<>();
        if (context.getEnvironment() instanceof ConfigurableEnvironment environment) {
            for (PropertySource<?> source : environment.getPropertySources()) {
                if (source instanceof EnumerablePropertySource<?> enumerable && source.getName()
                        .endsWith(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
                    variables.addAll(List.of(enumerable.getPropertyNames()));
                }
            }
        }
        return variables;
    }

    private List<Target> targets() {
        List<Target> targets = new ArrayList<>();
        for (ConfigurationPropertiesBean bean : ConfigurationPropertiesBean.getAll(context)
                .values()) {
            ConfigurationPropertyName prefix = ConfigurationPropertyName.of(bean.getAnnotation()
                    .prefix());
            if (KASL.equals(prefix) || KASL.isAncestorOf(prefix)) {
                targets.add(new Target(prefix, bean.asBindTarget()
                        .getType()));
            }
        }
        return targets;
    }

    private void collect(Target target, List<ConfigurationPropertyName> known, Set<String> unknown) {
        // 이 record 아래의 다른 접두어는 그 접두어의 record가 본다
        List<ConfigurationPropertyName> others = known.stream()
                .filter(target.prefix()::isAncestorOf)
                .toList();
        Environment environment = context.getEnvironment();
        List<ConfigurationPropertySource> sources = new ArrayList<>();
        for (ConfigurationPropertySource source : ConfigurationPropertySources.get(environment)) {
            sources.add(source.filter(name -> others.stream()
                    .noneMatch(other -> other.equals(name) || other.isAncestorOf(name))));
        }
        AttemptedNames attempted = new AttemptedNames();
        Binder binder = new Binder(sources, new PropertySourcesPlaceholdersResolver(environment));
        try {
            binder.bind(target.prefix(), Bindable.of(target.type()),
                    new NoUnboundElementsBindHandler(attempted, UnknownSettingNames::isChecked));
        } catch (BindException e) {
            // 값의 형식이 틀린 것 같은 다른 오류는 설정 record를 처음 묶을 때 이미 알렸다
            if (e.getCause() instanceof UnboundConfigurationPropertiesException unbound) {
                for (ConfigurationProperty property : unbound.getUnboundProperties()) {
                    // 주소처럼 빈 글자가 null이 되는 칸은 아는 이름인데도 묶이지 않은 것으로 나온다
                    if (!(isEmpty(property) && attempted.names.contains(property.getName()))) {
                        unknown.add(describe(property));
                    }
                }
            }
        }
    }

    private static boolean isEmpty(ConfigurationProperty property) {
        return property.getValue() instanceof CharSequence value && value.isEmpty();
    }

    private static boolean isChecked(ConfigurationPropertySource source) {
        if (!(source.getUnderlyingSource() instanceof PropertySource<?> underlying)) {
            return true;
        }
        String name = underlying.getName();
        return !name.endsWith(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)
                && !name.endsWith(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
    }

    /** 이름과 적힌 곳. 비밀 값일 수 있어 값은 적지 않는다. */
    private static String describe(ConfigurationProperty property) {
        Origin origin = property.getOrigin();
        return property.getName() + (origin == null ? "" : " (" + origin + ")");
    }

    /** 설정 record가 찾아본 이름을 모은다. 값이 있었는지는 가리지 않는다. */
    private static final class AttemptedNames extends AbstractBindHandler {

        private final Set<ConfigurationPropertyName> names = new HashSet<>();

        @Override
        public <T> @Nullable Bindable<T> onStart(ConfigurationPropertyName name, Bindable<T> target,
                BindContext context) {
            names.add(name);
            return super.onStart(name, target, context);
        }
    }

    private record Target(ConfigurationPropertyName prefix, ResolvableType type) {
    }
}
