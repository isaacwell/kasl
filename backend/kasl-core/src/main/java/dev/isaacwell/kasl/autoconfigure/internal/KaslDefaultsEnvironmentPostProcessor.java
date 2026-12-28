package dev.isaacwell.kasl.autoconfigure.internal;

import dev.isaacwell.kasl.compliance.SecurityBaseline;
import dev.isaacwell.kasl.db.KaslSchema;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.ConfigTreePropertySource;
import org.springframework.boot.env.ConfigTreePropertySource.Option;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * 모든 사이트에 같은 Spring Boot 기본 속성을 가장 낮은 우선순위로 넣고, 비밀 값 폴더를 설정으로 읽는다. 사이트 템플릿의 설정 파일에 같은 줄을 반복해 적지 않게 한다.
 *
 * <p>
 * <b>비밀 값</b> ({@code docs/environment/roles/app-runtime.md}): Podman secret은 컨테이너 안의 폴더({@code kasl.secrets.dir}, 기본
 * {@code /run/kasl/secrets})에 값 하나당 파일 하나로 연결된다. 파일 이름이 설정 이름이고({@code spring.datasource.password}) 내용이 값이다. Spring
 * Boot의 {@code configtree:}와 같은 방식으로 읽되, 사이트가 {@code spring.config.import}를 적지 않아도 되게 여기서 붙인다. 설정 파일보다 우선하고 환경 변수와 명령줄
 * 인자보다는 뒤다. 폴더가 없으면(개발 PC) 건너뛴다. {@code migrate}와 서버 명령 모드에서도 똑같이 읽는다.
 *
 * <p>
 * 앱은 비밀 값을 Spring 설정 값으로만 읽는다. 폴더는 그 출처의 하나일 뿐이므로, 사이트가 외부 비밀 저장소(Vault, 클라우드 비밀 저장소 등)의 값을 다른 설정 출처(사이트의
 * {@code EnvironmentPostProcessor}, {@code spring.config.import})로 붙이면 폴더 없이도 운영 환경이 시작하고 필수 값
 * 검사({@code RequiredSecrets})는 그대로 돈다 ({@code docs/environment/roles/server-access.md} "비밀 값을 외부 저장소로 줄 때").
 */
public class KaslDefaultsEnvironmentPostProcessor implements EnvironmentPostProcessor {

    static final String PROPERTY_SOURCE_NAME = "kaslDefaults";

    static final String SECRETS_SOURCE_NAME = "kaslSecrets";

    static final String SECRETS_DIR_PROPERTY = "kasl.secrets.dir";

    static final String DEFAULT_SECRETS_DIR = "/run/kasl/secrets";

    private static final Map<String, Object> DEFAULTS = Map.ofEntries(
            // 뷰를 그리는 동안 DB 연결을 잡고 있지 않는다.
            Map.entry("spring.jpa.open-in-view", "false"),
            // 스키마는 migrate 모드만 바꾼다. 앱 계정은 객체를 만들 권한도 없다.
            Map.entry("spring.jpa.hibernate.ddl-auto", "none"),
            // 사이트 엔티티는 스키마를 적지 않는다. 코어 엔티티는 @Table(schema = "kasl")로 적는다.
            Map.entry("spring.jpa.properties.hibernate.default_schema", KaslSchema.SITE),
            Map.entry("spring.jpa.properties.hibernate.jdbc.time_zone", "UTC"),
            // spring-boot-flyway가 클래스패스에 있어도 앱 시작 때 스키마 변경을 실행하지 않는다.
            Map.entry("spring.flyway.enabled", "false"),
            // 세션 테이블은 코어 스키마 변경(V1__core.sql)이 kasl 스키마에 만든다.
            Map.entry("spring.session.jdbc.initialize-schema", "never"),
            Map.entry("spring.session.jdbc.table-name", KaslSchema.KASL + ".spring_session"),
            // 요청이 없으면 세션 저장소가 이 시간 뒤에 세션을 지운다. 15분 비활동의 실제 판정은 인증 영역이 마지막 활동 시각으로 한다.
            Map.entry("spring.session.timeout", SecurityBaseline.SESSION_IDLE_TIMEOUT.toString()),
            // 세션 id는 쿠키로만 받는다(주소에 붙이지 않는다).
            Map.entry("server.servlet.session.tracking-modes", "cookie"),
            // 오류 응답은 코어의 오류 처리기가 만든다. 기본 오류 화면은 내부 정보를 담을 수 있다.
            Map.entry("server.error.whitelabel.enabled", "false"),
            // 앞단이 붙이는 X-Forwarded-* 헤더를 믿지 않는다. 방문자 IP는 ClientIpResolver가 판정한다.
            Map.entry("server.forward-headers-strategy", "none"),
            // API 응답은 값이 없는 항목을 생략하지 않고 null로 낸다. OpenAPI 명세와 프론트 타입이 이 규칙을 전제한다.
            Map.entry("spring.jackson.default-property-inclusion", "always"),
            // 업로드 한도(문서 20MB, 이미지 원본 25MB)보다 조금 크게 둔다. 실제 한도는 파일 영역이 검사한다. 한도를 올리는 사이트는 이 값도 함께 올린다.
            Map.entry("spring.servlet.multipart.max-file-size", "26MB"),
            Map.entry("spring.servlet.multipart.max-request-size", "27MB"));

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        environment.getPropertySources()
                .addLast(new MapPropertySource(PROPERTY_SOURCE_NAME, DEFAULTS));
        addSecrets(environment);
    }

    private static void addSecrets(ConfigurableEnvironment environment) {
        Path dir = Path.of(environment.getProperty(SECRETS_DIR_PROPERTY, DEFAULT_SECRETS_DIR));
        if (!Files.isDirectory(dir) || environment.getPropertySources()
                .contains(SECRETS_SOURCE_NAME)) {
            return;
        }
        // Podman secret 파일은 끝에 줄바꿈이 붙어 있을 수 있다.
        ConfigTreePropertySource secrets = new ConfigTreePropertySource(SECRETS_SOURCE_NAME, dir,
                Option.AUTO_TRIM_TRAILING_NEW_LINE);
        if (environment.getPropertySources()
                .contains(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME)) {
            environment.getPropertySources()
                    .addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, secrets);
        } else {
            environment.getPropertySources()
                    .addFirst(secrets);
        }
    }
}
