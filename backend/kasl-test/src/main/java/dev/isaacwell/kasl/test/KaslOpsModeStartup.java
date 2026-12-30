package dev.isaacwell.kasl.test;

import dev.isaacwell.kasl.ops.OpsRunner;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.test.context.support.TestPropertySourceUtils;
import org.springframework.util.ClassUtils;

/**
 * 사이트 앱이 서버 명령 모드({@code --kasl.ops=…})로도 시작하는지 본다. 사이트의 시작 계약 테스트({@link SiteStartupTest})가 부른다.
 *
 * <p>
 * 서버 명령을 실행하는 앱에는 웹 서버가 없어 {@code ClientIpResolver}처럼 요청이 있어야 뜻이 있는 빈도 없다. 컨트롤러가 그런 빈을 생성자로 받으면 웹 앱은 뜨지만 서버 명령은 모두 시작하지
 * 못하고, 운영에서는 첫 관리자의 설정 링크를 발급할 때 처음 드러난다.
 */
public final class KaslOpsModeStartup {

    private KaslOpsModeStartup() {
    }

    /**
     * 테스트 앱과 같은 설정 클래스와 설정 값으로 웹 서버 없이 한 번 더 띄웠다가 바로 닫는다. 명령은 실행하지 않는다. 테스트용 빈({@link KaslTestConfiguration})은 넣지 않는다:
     * 운영의 서버 명령과 같은 구성이어야 빠진 빈이 드러난다.
     *
     * @param context
     *            {@code @KaslIntegrationTest}가 띄운 앱
     * @return 시작하지 못한 까닭. 문제가 없으면 비어 있다
     */
    public static List<String> findProblems(ApplicationContext context) {
        SpringApplication application = new SpringApplication(sources(context));
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        application.setRegisterShutdownHook(false);
        application.setAdditionalProfiles(context.getEnvironment()
                .getActiveProfiles());
        application.addInitializers(new KaslPostgresInitializer());
        application.addInitializers(started -> copyTestProperties(context, started.getEnvironment()));
        application.addInitializers(started -> addMailHost(started.getEnvironment()));
        // 설정 파일의 값보다 우선하도록 명령줄 인자로 준다(KaslApplication.ops와 같다)
        try (ConfigurableApplicationContext started = application.run("--spring.main.web-application-type=none")) {
            started.getBean(OpsRunner.class);
            return List.of();
        } catch (RuntimeException e) {
            return List.of("서버 명령 모드(--kasl.ops)로 앱이 시작하지 못합니다. 웹 서버가 뜰 때만 있는 빈(ClientIpResolver 등)을 받는 컨트롤러에는 "
                    + "@ConditionalOnWebApplication을 붙이세요. 까닭: " + rootMessage(e));
        }
    }

    /** 테스트 앱의 {@code @SpringBootApplication} 클래스. */
    private static Class<?>[] sources(ApplicationContext context) {
        return Stream.of(context.getBeanNamesForAnnotation(SpringBootConfiguration.class))
                .map(context::getType)
                .filter(Objects::nonNull)
                .map(ClassUtils::getUserClass)
                .toArray(Class<?>[]::new);
    }

    /** 테스트 클래스에 적은 설정({@code @KaslIntegrationTest(properties = …)})을 옮긴다. */
    private static void copyTestProperties(ApplicationContext context, ConfigurableEnvironment target) {
        if (context.getEnvironment() instanceof ConfigurableEnvironment source) {
            PropertySource<?> inlined = source.getPropertySources()
                    .get(TestPropertySourceUtils.INLINED_PROPERTIES_PROPERTY_SOURCE_NAME);
            if (inlined != null) {
                target.getPropertySources()
                        .addFirst(inlined);
            }
        }
    }

    /** 테스트 앱은 메일을 테스트용 빈으로 받아 SMTP 설정이 없다. 여기서는 그 빈이 없으므로 운영에 늘 있는 접속 설정을 채운다. 시작할 때 접속하지는 않는다. */
    private static void addMailHost(ConfigurableEnvironment target) {
        target.getPropertySources()
                .addLast(new MapPropertySource("kaslOpsModeStartup", Map.of("spring.mail.host", "localhost")));
    }

    private static String rootMessage(Throwable error) {
        List<Throwable> causes = new ArrayList<>();
        Throwable current = error;
        while (current != null && !causes.contains(current)) {
            causes.add(current);
            current = current.getCause();
        }
        return String.valueOf(causes.getLast()
                .getMessage());
    }
}
