package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.autoconfigure.internal.KaslBeanSlots.Filled;
import dev.isaacwell.kasl.core.internal.Json;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.CodeSource;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.source.ConfigurationProperty;
import org.springframework.boot.context.properties.source.ConfigurationPropertyName;
import org.springframework.boot.context.properties.source.ConfigurationPropertySource;
import org.springframework.boot.context.properties.source.ConfigurationPropertySources;
import org.springframework.boot.context.properties.source.IterableConfigurationPropertySource;
import org.springframework.boot.origin.Origin;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertySource;
import org.springframework.util.ClassUtils;

/**
 * 조건 평가 보고 ({@code --kasl.mode=conditions}). Spring Boot의 {@code --debug} 보고를 사이트가 읽기 쉽게 줄인 것이다.
 *
 * <p>
 * 한 줄에 JSON 객체 하나를 쓴다. 키는 늘 {@code kind}, {@code name}, {@code source}, {@code where} 넷이다.
 *
 * <ul>
 * <li>{@code module}: 켜진 KASL 모듈({@code kasl-core}, {@code kasl-board} 등). {@code where}는 모듈의 jar(또는 클래스 폴더)
 * <li>{@code bean}: 덮어쓸 수 있는 자리({@code @ConditionalOnMissingBean})를 채운 빈. {@code name}은 타입, {@code source}는 정의한 쪽
 * ({@code kasl}|{@code site}), {@code where}는 정의한 곳({@code 클래스#메소드}). 덮어쓰기 목록 밖이면 {@code where} 끝에 {@code (목록 밖)}을 붙인다
 * <li>{@code property}: {@code kasl.*} 속성. 값은 쓰지 않는다(비밀 값이 섞인다). {@code source}는 적은 쪽, {@code where}는 출처(파일과 줄, 환경 변수
 * 등). 아무도 적지 않아 기본값을 쓰는 속성은 {@code source=kasl}, {@code where=기본값}이다
 * </ul>
 */
public final class ConditionsReport {

    static final String METADATA = "META-INF/spring-configuration-metadata.json";

    private static final ConfigurationPropertyName KASL = ConfigurationPropertyName.of("kasl");

    private ConditionsReport() {
    }

    /** 보고의 줄들. */
    public static List<String> lines(ConfigurableApplicationContext context) {
        List<String> lines = new ArrayList<>();
        modules(context).forEach((name, where) -> lines.add(line("module", name, "kasl", where)));
        for (Filled filled : KaslBeanSlots.find(context.getBeanFactory())) {
            String where = filled.origin() + (filled.unlisted() ? " (목록 밖)" : "");
            lines.add(line("bean", filled.type()
                    .getName(), filled.site() ? "site" : "kasl", where));
        }
        ClassLoader classLoader = classLoader(context);
        for (Map.Entry<String, PropertyOrigin> entry : properties(context.getEnvironment(), classLoader).entrySet()) {
            lines.add(line("property", entry.getKey(), entry.getValue()
                    .source(),
                    entry.getValue()
                            .where()));
        }
        return lines;
    }

    private static String line(String kind, String name, String source, String where) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("kind", kind);
        line.put("name", name);
        line.put("source", source);
        line.put("where", where);
        return Json.write(line);
    }

    private static ClassLoader classLoader(ConfigurableApplicationContext context) {
        ClassLoader classLoader = context.getClassLoader();
        if (classLoader == null) {
            classLoader = ClassUtils.getDefaultClassLoader();
        }
        if (classLoader == null) {
            classLoader = ConditionsReport.class.getClassLoader();
        }
        return classLoader;
    }

    /** 켜진 KASL 자동 구성을 모듈 이름으로 묶는다. */
    static Map<String, String> modules(ConfigurableApplicationContext context) {
        Map<String, String> modules = new TreeMap<>();
        for (Class<?> configuration : KaslBeanSlots.activeAutoConfigurations(context.getBeanFactory())) {
            modules.putIfAbsent(moduleName(configuration.getName()), location(configuration));
        }
        return modules;
    }

    /**
     * 자동 구성 클래스 이름에서 모듈 이름을 얻는다: {@code dev.isaacwell.kasl.autoconfigure.*}는 {@code kasl-core},
     * {@code dev.isaacwell.kasl.ai.anthropic.*}는 {@code kasl-ai-anthropic}.
     */
    static String moduleName(String autoConfiguration) {
        String rest = autoConfiguration.substring(KaslBeanSlots.KASL_PACKAGE.length());
        String packageName = rest.substring(0, Math.max(0, rest.lastIndexOf('.')));
        if (packageName.isEmpty() || packageName.equals("autoconfigure")) {
            return "kasl-core";
        }
        return "kasl-" + packageName.replace('.', '-');
    }

    private static String location(Class<?> type) {
        CodeSource codeSource = type.getProtectionDomain()
                .getCodeSource();
        if (codeSource != null && codeSource.getLocation() != null) {
            return codeSource.getLocation()
                    .toString();
        }
        return type.getName();
    }

    /** 속성 이름(목록의 첨자는 뗀다) → 출처. 이름 순이다. */
    static Map<String, PropertyOrigin> properties(ConfigurableEnvironment environment, ClassLoader classLoader) {
        Map<String, PropertyOrigin> properties = new TreeMap<>();
        for (ConfigurationPropertySource source : ConfigurationPropertySources.get(environment)) {
            if (!(source instanceof IterableConfigurationPropertySource iterable)) {
                continue;
            }
            iterable.stream()
                    .filter(KASL::isAncestorOf)
                    .forEach(name -> properties.computeIfAbsent(collapse(name), key -> origin(source, name)));
        }
        for (String name : metadataNames(classLoader)) {
            properties.putIfAbsent(name, new PropertyOrigin("kasl", "기본값"));
        }
        return properties;
    }

    private static String collapse(ConfigurationPropertyName name) {
        return name.toString()
                .replaceAll("\\[\\d+\\].*$", "");
    }

    private static PropertyOrigin origin(ConfigurationPropertySource source, ConfigurationPropertyName name) {
        Object underlying = source.getUnderlyingSource();
        String sourceName = underlying instanceof PropertySource<?> propertySource
                ? propertySource.getName()
                : String.valueOf(underlying);
        ConfigurationProperty property = source.getConfigurationProperty(name);
        @Nullable
        Origin origin = property == null ? null : property.getOrigin();
        String where = origin == null ? sourceName : origin.toString();
        return new PropertyOrigin(KaslDefaultsEnvironmentPostProcessor.PROPERTY_SOURCE_NAME.equals(sourceName)
                ? "kasl"
                : "site", where);
    }

    /** KASL 모듈들의 설정 속성 설명 파일(configuration-processor가 만든다)에 적힌 {@code kasl.*} 속성 이름. */
    static List<String> metadataNames(ClassLoader classLoader) {
        List<String> names = new ArrayList<>();
        try {
            Enumeration<URL> resources = classLoader.getResources(METADATA);
            while (resources.hasMoreElements()) {
                names.addAll(metadataNames(resources.nextElement()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return names;
    }

    private static List<String> metadataNames(URL resource) throws IOException {
        String json;
        try (InputStream input = resource.openStream()) {
            json = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> names = new ArrayList<>();
        Object properties = Json.readObject(json)
                .get("properties");
        if (properties instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> property && property.get("name") instanceof String name
                        && name.startsWith("kasl.")) {
                    names.add(name);
                }
            }
        }
        return names;
    }

    /** 속성을 적은 쪽과 출처. */
    record PropertyOrigin(String source, String where) {
    }
}
