package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.i18n.internal.CoreMessages;
import dev.isaacwell.kasl.i18n.internal.KaslMessageSource;
import dev.isaacwell.kasl.i18n.internal.MessageCoverage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.context.MessageSourceAutoConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.Resource;
import org.springframework.core.io.ResourceLoader;
import org.springframework.core.io.support.ResourcePatternResolver;
import org.springframework.core.io.support.ResourcePatternUtils;
import dev.isaacwell.kasl.i18n.TypeNameSource;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.i18n.internal.TypeNamesController;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Configuration;

/**
 * 언어와 메시지의 자동 구성. 웹 서버가 없는 서버 명령 모드에서도 켜진다(명령의 출력 문구).
 */
@AutoConfiguration(after = KaslCoreAutoConfiguration.class, before = MessageSourceAutoConfiguration.class)
class KaslI18nAutoConfiguration {

    /** 사이트 기능의 문구 사전이 있는 클래스패스 폴더. 기능마다 {@code <기능>.properties}(+ 언어 변형 {@code <기능>_en.properties} 등). */
    static final String SITE_FEATURE_DIRECTORY = "messages/site/";

    private static final String PROPERTIES = ".properties";

    /**
     * 켠 언어 목록과 요청의 언어 규칙. 언어 표기가 틀렸거나 기본 언어가 목록에 없으면 여기서 시작을 막는다.
     */
    @Bean
    KaslLocales kaslLocales(KaslProperties properties) {
        return new KaslLocales(properties.i18n()
                .defaultLocale(),
                properties.i18n()
                        .locales());
    }

    /**
     * 문구 사전. 찾는 순서는 사이트 사전({@code kasl.i18n.message-basenames}, 기본 {@code messages/site}) → 사이트 기능
     * 사전({@code messages/site/}의 파일들, 이름 순) → 선택 모듈 사전({@link MessageBasenames}) → 코어 사전({@link CoreMessages})이다.
     *
     * <p>
     * Spring Boot의 {@code spring.messages.basename}에 맡기지 않는다. 사이트가 그 값을 적으면 코어 사전이 통째로 빠지기 때문이다. 그 언어의 파일에 키가 없으면 서버의
     * 언어 설정이 아니라 기본 파일(한국어)의 글을 쓴다. 한국어 문구의 {@code {0}을(를)} 같은 조사 표기는 값을 끼워 넣을 때 하나로 고른다.
     */
    @Bean
    MessageSource messageSource(KaslProperties properties, ObjectProvider<MessageBasenames> modules,
            ResourceLoader resourceLoader) {
        List<String> basenames = new ArrayList<>(siteBasenames(properties, resourceLoader));
        basenames.addAll(kaslBasenames(modules));
        KaslMessageSource messageSource = new KaslMessageSource();
        messageSource.setBasenames(basenames.toArray(String[]::new));
        messageSource.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messageSource.setFallbackToSystemLocale(false);
        return messageSource;
    }

    /**
     * 켠 언어마다 백엔드 문구 사전이 갖춰졌는지 시작할 때 보고, 빠졌으면 WARN 로그를 남긴다. 시작은 막지 않는다.
     */
    @Bean
    SmartInitializingSingleton kaslMessageCoverageCheck(KaslProperties properties, KaslLocales locales,
            ObjectProvider<MessageBasenames> modules, ResourceLoader resourceLoader) {
        return () -> MessageCoverage.warn(MessageCoverage.problems(siteBasenames(properties, resourceLoader),
                kaslBasenames(modules), locales.locales(), locales.defaultLocale(), resourceLoader));
    }

    /**
     * 종류 키의 표시 이름을 찾는 공용 도우미. 이름을 아는 곳({@link TypeNameSource})은 처음 쓸 때 모은다.
     */
    @Bean
    TypeNames typeNames(MessageSource messageSource, ObjectProvider<TypeNameSource> sources) {
        return new TypeNames(messageSource, () -> sources.orderedStream()
                .toList());
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 구성: 종류 이름 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        TypeNamesController typeNamesController(TypeNames typeNames) {
            return new TypeNamesController(typeNames);
        }
    }

    /** 사이트 사전(사이트 전체, 기본 파일이 있는 것만) → 사이트 기능 사전의 기본 이름. */
    static List<String> siteBasenames(KaslProperties properties, ResourceLoader resourceLoader) {
        List<String> basenames = new ArrayList<>();
        for (String basename : properties.i18n()
                .messageBasenames()) {
            // 사이트 사전은 없어도 된다. 없는 이름을 넣으면 찾을 때마다 경고가 남는다.
            if (resourceLoader.getResource("classpath:" + basename + PROPERTIES)
                    .exists()) {
                basenames.add(basename);
            }
        }
        basenames.addAll(siteFeatureBasenames(resourceLoader));
        return basenames;
    }

    /** 선택 모듈 사전 → 코어 사전의 기본 이름. */
    static List<String> kaslBasenames(ObjectProvider<MessageBasenames> modules) {
        List<String> basenames = new ArrayList<>();
        modules.orderedStream()
                .forEach(module -> basenames.addAll(module.basenames()));
        basenames.addAll(CoreMessages.BASENAMES);
        return basenames;
    }

    /**
     * 클래스패스의 {@code messages/site/*.properties}에서 사이트 기능 사전의 기본 이름을 찾는다(이름 순). 언어 변형({@code notice_en.properties}처럼 이름에
     * {@code _}가 있는 파일)은 기본 이름으로 세지 않는다: 기본 파일({@code notice.properties})을 찾으면 언어 변형은 {@code MessageSource}가 함께 읽는다. 기본
     * 파일이 없는 언어 변형은 쓰지 않으며 빌드의 {@code checkKaslMessages}가 실패시킨다.
     */
    static List<String> siteFeatureBasenames(ResourceLoader resourceLoader) {
        ResourcePatternResolver resolver = ResourcePatternUtils.getResourcePatternResolver(resourceLoader);
        Resource[] resources;
        try {
            resources = resolver.getResources(
                    ResourcePatternResolver.CLASSPATH_ALL_URL_PREFIX + SITE_FEATURE_DIRECTORY + "*" + PROPERTIES);
        } catch (IOException ex) {
            throw new UncheckedIOException("사이트 기능의 문구 사전을 찾지 못했습니다: " + SITE_FEATURE_DIRECTORY, ex);
        }
        TreeSet<String> names = new TreeSet<>();
        for (Resource resource : resources) {
            String filename = resource.getFilename();
            if (filename == null || !filename.endsWith(PROPERTIES)) {
                continue;
            }
            String name = filename.substring(0, filename.length() - PROPERTIES.length());
            if (!name.isEmpty() && name.indexOf('_') < 0) {
                names.add(SITE_FEATURE_DIRECTORY + name);
            }
        }
        return List.copyOf(names);
    }
}
