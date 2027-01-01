package dev.isaacwell.kasl.test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import org.springframework.boot.test.util.TestPropertyValues;
import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.FileSystemUtils;

/**
 * 테스트 앱이 {@link KaslPostgres}의 기본 DB에 {@code app} 계정으로 접속하도록 접속 설정을 넣는다. {@code @KaslIntegrationTest}가 등록한다.
 *
 * <p>
 * 예약 작업은 기본으로 끈다. 실제 시각에 맞춰 봉인이나 파기가 테스트 도중에 끼어들면 결과가 흔들린다. 예약 작업의 내용은 테스트가 직접 불러 확인한다. 켜야 하는 테스트는
 * {@code @KaslIntegrationTest(properties = "kasl.scheduling.enabled=true")}로 덮어쓴다. 같은 이유로 링크가 든 메일은 요청과 같은 스레드에서 보내고
 * ({@code kasl.mail.async=false}), OpenAPI 명세 주소는 명세를 뽑는 테스트만 켠다. 업로드 폴더({@code kasl.files.dir})는 임시 폴더 아래에 컨텍스트마다 따로
 * 둔다. 국내 IP 목록 파일({@code kasl.access.kr-ip-ranges-file})은 자리만 정하고 만들지 않는다. 두 폴더는 앱 컨텍스트가 닫힐 때 지운다(빌드 폴더에 쌓이지 않게).
 */
public class KaslPostgresInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    private static final String DEFAULTS_SOURCE_NAME = "kaslTestDefaults";

    /**
     * 테스트용 업로드 폴더의 경로. 임시 폴더({@code java.io.tmpdir}) 바로 아래에 둔다. kasl의 Gradle 플러그인이 테스트의 임시 폴더를 빌드
     * 폴더({@code build/tmp/test-tmp/<작업 이름>})로 돌려 두므로 RAM 기반일 수 있는 {@code /tmp}에 쌓이지 않는다. 컨텍스트끼리 함께 쓰는 상위 폴더를 두지 않는다: 닫힐
     * 때 이 폴더를 지우면 남는 것이 없다(상위 폴더는 다른 JVM이 쓰는 중일 수 있어 지울 수 없다, 임시 폴더 검사).
     */
    private static Path newUploadRoot() {
        return Path.of(System.getProperty("java.io.tmpdir"), "kasl-test-uploads-" + UUID.randomUUID());
    }

    /**
     * 테스트용 국내 IP 목록 파일을 둘 폴더의 경로. 앱 컨텍스트마다 따로다. 폴더와 파일은 쓰는 테스트가 만든다.
     */
    private static Path newKrIpRangesDir() {
        return Path.of(System.getProperty("java.io.tmpdir"), "kasl-test-access-" + UUID.randomUUID());
    }

    /** 앱 컨텍스트가 닫힐 때(캐시에서 밀려나거나 JVM이 끝날 때) 이 컨텍스트에 정해 준 임시 폴더를 지운다. */
    private static void deleteOnClose(ConfigurableApplicationContext applicationContext, Path... dirs) {
        applicationContext.addApplicationListener(event -> {
            if (event instanceof ContextClosedEvent closed
                    && applicationContext.equals(closed.getApplicationContext())) {
                for (Path dir : dirs) {
                    try {
                        FileSystemUtils.deleteRecursively(dir);
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            }
        });
    }

    @Override
    public void initialize(ConfigurableApplicationContext applicationContext) {
        Path uploadRoot = newUploadRoot();
        Path krIpRangesDir = newKrIpRangesDir();
        deleteOnClose(applicationContext, uploadRoot, krIpRangesDir);
        TestPropertyValues.of(KaslPostgres.shared()
                .database()
                .appProperties())
                .applyTo(applicationContext);
        // 테스트가 properties로 덮어쓸 수 있게 가장 낮은 우선순위로 넣는다.
        applicationContext.getEnvironment()
                .getPropertySources()
                .addLast(new MapPropertySource(DEFAULTS_SOURCE_NAME, Map.of("kasl.scheduling.enabled", "false",
                        // 요청과 응답의 전체 내용을 출력하지 않는다. 실패한 테스트마다 세션 쿠키와 본문이 CI 기록에 남기 때문이다.
                        "spring.test.mockmvc.print", "none",
                        // 링크가 든 메일을 요청과 같은 스레드에서 보낸다. 다른 스레드에서 보내면 결과가 실행 순서에 흔들린다.
                        "kasl.mail.async", "false",
                        // 공유 이미지(og) 사본도 커밋한 스레드에서 바로 만든다.
                        "kasl.imaging.async", "false",
                        // 명세를 뽑는 테스트만 켠다(OpenApiExporter).
                        "springdoc.api-docs.enabled", "false",
                        // 업로드 폴더는 앱 컨텍스트마다 따로인 임시 폴더다. 앱이 시작하며 만든다.
                        "kasl.files.dir", uploadRoot.toString(),
                        // 국내 IP 목록 파일의 자리. 파일은 만들지 않는다: 목록이 없으면 "관리자 접속은 국내 IP만" 규칙이 적용되지 않아
                        // 테스트의 로컬 주소가 막히지 않는다. 이 규칙을 테스트하는 테스트만 여기에 파일을 쓴다.
                        "kasl.access.kr-ip-ranges-file", krIpRangesDir.resolve("kr-ip-ranges")
                                .toString(),
                        // 테이블의 보관 성격 선언 검사는 시작할 때 하지 않는다: 한 JVM의 테스트 앱 여럿이 한 DB를 함께 써서 다른 앱의
                        // 테스트 테이블이 보인다. 사이트는 SiteStartupTest가, 모듈은 자기 테스트가 KaslRetentionTables로 따로 검사한다
                        "kasl.retention.table-check", "false")));
    }
}
