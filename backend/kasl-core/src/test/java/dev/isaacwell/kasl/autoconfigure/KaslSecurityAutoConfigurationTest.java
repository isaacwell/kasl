package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.springframework.transaction.PlatformTransactionManager;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.security.SealedColumn;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.autoconfigure.internal.KaslDefaultsEnvironmentPostProcessor;
import dev.isaacwell.kasl.files.ImageProcessingException;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.ImageTransform;
import dev.isaacwell.kasl.files.MalwareScanner;
import dev.isaacwell.kasl.files.ScanResult;
import dev.isaacwell.kasl.test.FakeImageProcessor;
import dev.isaacwell.kasl.test.FakeMalwareScanner;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.security.Sealer;
import dev.isaacwell.kasl.security.ServerKeys;
import org.springframework.jdbc.core.simple.JdbcClient;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;

class KaslSecurityAutoConfigurationTest {

    @TempDir
    private Path temp;

    /** 앞선 테스트가 다른 마스터 키로 잠근 값을 남겼으면 운영 환경의 시작 검사가 막는다. */
    @BeforeEach
    void cleanUp() {
        KaslPostgres.shared()
                .database()
                .truncateAll();
    }

    /** 테스트용 앱을 실제로 띄우는 인자. 개발 환경 기본값에 주어진 설정을 더한다. 업로드 폴더와 Tomcat 작업 폴더는 {@link #temp} 아래다. */
    private String[] createArgs(String... extra) {
        List<String> args = new ArrayList<>();
        args.addAll(KaslPostgres.shared()
                .database().commandLineArgs(temp));
        args.add("--kasl.scheduling.enabled=false");
        args.addAll(List.of(extra));
        return args.toArray(String[]::new);
    }

    private static String stackTrace(Throwable e) {
        StringWriter text = new StringWriter();
        e.printStackTrace(new PrintWriter(text));
        return text.toString();
    }

    /** 운영 환경에서 꼭 있어야 하는 설정을 모두 채운 인자. */
    private String[] createProductionArgs(String... extra) {
        String dir = temp.toString();
        List<String> args = new ArrayList<>(List.of("--kasl.environment=production", "--kasl.replay.dir=" + dir,
                "--kasl.audit.export-dir=" + dir, "--kasl.status.dir=" + dir,
                "--kasl.access.kr-ip-ranges-file=" + dir + "/kr-ip-ranges",
                "--kasl.proxy.trusted-addresses=10.89.0.2", "--kasl.maintenance.marker=" + dir + "/maint/on",
                // 기록의 보관 기간: 운영 환경에서 꼭 적는다
                "--kasl.legal.records-retention-years=3", "--kasl.legal.records-retention-reason=분쟁에 답하기 위해",
                "--kasl.legal.review-records-retention-years=3",
                "--kasl.legal.review-records-retention-reason=이행을 보이기 위해",
                "--kasl.legal.access-log-keep-days=93", "--kasl.legal.preventive-measure-operator=no",
                "--kasl.legal.backup-retention-days=60", "--kasl.legal.processor-name=데모재단",
                "--spring.mail.username=smtp-user",
                "--spring.mail.password=smtp-password",
                "--kasl.security.master-key=test-master-key-0123456789abcdef-0123",
                "--kasl.frontend.manifest=classpath:fixtures/kasl-manifest.json", "--kasl.admin.path=/mgr-test01",
                "--kasl.admin.bootstrap-username=site-owner-7", "--kasl.files.dir=" + dir,
                "--kasl.media.base-url=https://media.example.org",
                "--kasl.media.signing-key=test-media-signing-key-0123456789abcdef",
                // 시작할 때는 clamd에 접속하지 않는다. 설정이 clamd 구현을 고르는지만 본다.
                "--kasl.files.clamd.socket=/run/clamav/clamd.ctl", "--kasl.cache-purge.provider=none",
                // 시작할 때는 imaging에 접속하지 않는다. 원본 전용 포트는 빈 포트를 고르게 한다.
                "--kasl.imaging.base-url=http://imaging:8080", "--kasl.imaging.source-base-url=http://app:8081",
                "--kasl.imaging.source-port=0"));
        // extra가 주는 설정은 위의 같은 설정을 바꾼다(두 번 주면 Spring이 값을 쉼표로 잇는다, kasl-test의 DuplicateSettingArgs가 막는다)
        for (String override : extra) {
            int equals = override.indexOf('=');
            String name = equals < 0 ? override : override.substring(0, equals);
            args.removeIf(arg -> arg.equals(name) || arg.startsWith(name + "="));
        }
        args.addAll(List.of(extra));
        List<String> all = new ArrayList<>(List.of(createArgs()));
        // 운영 인자가 다시 주는 값은 뺀다(같은 이름을 두 번 주면 Spring이 값을 쉼표로 잇는다)
        all.removeIf(arg -> arg.startsWith("--kasl.environment=") || arg.startsWith("--kasl.files.dir="));
        all.addAll(args);
        return all.toArray(String[]::new);
    }

    /** 운영 환경 인자 가운데 비밀 값(테스트용 DB의 app 비밀번호 포함). */
    private static final List<String> SECRET_PROPERTIES = List.of("spring.datasource.password", "spring.mail.username",
            "spring.mail.password", "kasl.security.master-key", "kasl.media.signing-key");

    /** 운영 환경 인자에 든 비밀 값의 이름과 값. 외부 비밀 저장소가 줄 값이다. */
    private Map<String, Object> createSecretValues() {
        Map<String, Object> secrets = new LinkedHashMap<>();
        for (String arg : createProductionArgs()) {
            for (String name : SECRET_PROPERTIES) {
                String prefix = "--" + name + "=";
                if (arg.startsWith(prefix)) {
                    secrets.put(name, arg.substring(prefix.length()));
                }
            }
        }
        return secrets;
    }

    /** 운영 환경 인자에서 비밀 값을 모두 빼고, 비밀 값 폴더는 없는 폴더를 가리키게 한 것. */
    private String[] createProductionArgsWithoutSecrets() {
        List<String> args = new ArrayList<>(List.of(createProductionArgs()));
        args.removeIf(arg -> SECRET_PROPERTIES.stream()
                .anyMatch(name -> arg.startsWith("--" + name + "=")));
        args.add("--kasl.secrets.dir=" + temp.resolve("no-secrets-dir"));
        return args.toArray(String[]::new);
    }

    /**
     * 외부 비밀 저장소(Vault, 클라우드 비밀 저장소 등)에서 값을 받아 Spring 설정 출처로 붙이는 사이트의 후처리기를 흉내 낸다. 실제 사이트는
     * {@code META-INF/spring.factories}로 등록하거나 {@code spring.config.import}의 설정 출처를 쓴다. 여기서는 저장소에 닿지 않고 받은 값을 그대로 붙인다.
     */
    static final class SiteSecretStorePostProcessor implements EnvironmentPostProcessor {

        static final String SOURCE_NAME = "siteSecretStore";

        private final Map<String, Object> values;

        SiteSecretStorePostProcessor(Map<String, Object> values) {
            this.values = Map.copyOf(values);
        }

        @Override
        public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
            // 비밀 값 폴더와 같은 자리: 환경 변수 뒤, 설정 파일 앞.
            environment.getPropertySources()
                    .addAfter(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME, new MapPropertySource(
                            SOURCE_NAME, values));
        }
    }

    /** 사이트의 후처리기를 환경 준비 단계에서 부른다(spring.factories로 등록한 후처리기가 도는 단계와 같다). 테스트 밖의 앱에는 영향이 없다. */
    static final class SiteSecretStoreListener implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

        private final SiteSecretStorePostProcessor postProcessor;

        SiteSecretStoreListener(Map<String, Object> values) {
            this.postProcessor = new SiteSecretStorePostProcessor(values);
        }

        @Override
        public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
            postProcessor.postProcessEnvironment(event.getEnvironment(), event.getSpringApplication());
        }
    }

    /** 외부 비밀 저장소의 값을 붙여 앱을 띄운다. 닫는 것은 부른 쪽이 한다. */
    private static ConfigurableApplicationContext startWithSecretStore(Map<String, Object> secrets, String[] args) {
        return new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                .listeners(new SiteSecretStoreListener(secrets))
                .run(args);
    }

    private static void start(String[] args) {
        new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                .run(args)
                .close();
    }

    /** 사이트가 둔 설정 클래스와 함께 앱을 띄운다. 닫는 것은 부른 쪽이 한다. */
    private static ConfigurableApplicationContext startWith(Class<?> siteConfiguration, String[] args) {
        return new SpringApplicationBuilder(TestApplication.class, siteConfiguration).bannerMode(Banner.Mode.OFF)
                .run(args);
    }

    /** 운영 환경 인자에서 clamd와 imgproxy 설정을 뺀 것: 사이트가 검사기와 이미지 처리기를 빈으로 바꾼 경우. */
    private String[] createProductionArgsWithoutReferenceFileServices() {
        List<String> args = new ArrayList<>(List.of(createProductionArgs()));
        args.removeIf(arg -> arg.startsWith("--kasl.files.clamd.") || arg.startsWith("--kasl.imaging."));
        return args.toArray(String[]::new);
    }

    /** 자체 백신을 부르는 사이트의 검사기를 흉내 낸다. 테스트 전용이라고 밝히지 않는다. */
    static final class SiteMalwareScanner implements MalwareScanner {

        @Override
        public ScanResult scan(InputStream content) {
            return ScanResult.unavailable("시험: 자체 백신에 닿지 않음");
        }
    }

    /** 다른 이미지 처리기를 부르는 사이트의 처리기를 흉내 낸다. 시작 처리가 불렸는지 기록한다. */
    static final class SiteImageProcessor implements ImageProcessor {

        private volatile boolean started;

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public Rendered render(Source source, ImageTransform transform, Path target) {
            throw new ImageProcessingException(ImageProcessingException.Reason.UNAVAILABLE, "시험: 처리하지 않음");
        }

        @Override
        public void start() {
            started = true;
        }

        boolean started() {
            return started;
        }
    }

    /** 사이트가 연락처 두 열을 잠그면서 하나만 다시 잠글 대상으로 등록한다. */
    @Configuration(proxyBeanMethods = false)
    static class SitePartlyRegisteredConfiguration {

        @Bean
        RekeyTargetProvider applicantRekeyTargets(ServerKeys keys, JdbcClient jdbcClient,
                PlatformTransactionManager transactionManager) {
            RekeyTarget email = SealedColumn.of(new Sealer(keys, "example.applicant.contact", "site.applicant.email",
                    "site.applicant.phone"), "example.rekey.applicant")
                    .column("site.applicant", "email")
                    .context(row -> "applicant:" + row.get("id"))
                    .build(jdbcClient, transactionManager);
            return () -> List.of(email);
        }
    }

    /** 사이트가 검사기와 이미지 처리기를 자기 구현으로 바꾼다. */
    @Configuration(proxyBeanMethods = false)
    static class SiteFileServicesConfiguration {

        @Bean
        MalwareScanner siteMalwareScanner() {
            return new SiteMalwareScanner();
        }

        @Bean
        ImageProcessor siteImageProcessor() {
            return new SiteImageProcessor();
        }
    }

    /** 테스트 전용 검사기를 둔 채 운영에 나가는 경우. */
    @Configuration(proxyBeanMethods = false)
    static class TestOnlyScannerConfiguration {

        @Bean
        MalwareScanner fakeMalwareScanner() {
            return new FakeMalwareScanner();
        }
    }

    /** 테스트 전용 이미지 처리기를 둔 채 운영에 나가는 경우. */
    @Configuration(proxyBeanMethods = false)
    static class TestOnlyImageProcessorConfiguration {

        @Bean
        ImageProcessor fakeImageProcessor() {
            return new FakeImageProcessor();
        }
    }

    @Nested
    @DisplayName("시작 검증 테스트")
    class StartupValidationTest {

        @Test
        @DisplayName("CSP 설정에 거부하는 값('unsafe-inline')이 있으면 시작을 거부한다")
        void start_cspUnsafeInline_fails() {
            // Given
            String[] args = createArgs("--kasl.security.csp.script-src='unsafe-inline'");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("kasl.security.csp.script-src");
        }

        @Test
        @DisplayName("CSP 설정에 와일드카드가 있으면 시작을 거부한다")
        void start_cspWildcard_fails() {
            // Given
            String[] args = createArgs("--kasl.security.csp.img-src=https://cdn.example.com,*");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("kasl.security.csp.img-src");
        }

        @Test
        @DisplayName("프론트의 라우트 목록에 없는 주소를 PublicPageProvider가 맡으면 시작을 거부한다")
        void start_providerPatternMissingFromRoutes_fails() {
            // Given
            String[] args = createArgs(
                    "--kasl.frontend.manifest=classpath:fixtures/routes-mismatch/kasl-manifest.json");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("/test-articles/:id가 프론트의 라우트 목록에 없습니다");
        }

        @Test
        @DisplayName("데이터 페이지 라우트에 PublicPageProvider가 없으면 시작을 거부한다")
        void start_serverRouteWithoutProvider_fails() {
            // Given
            String[] args = createArgs(
                    "--kasl.frontend.manifest=classpath:fixtures/routes-mismatch/kasl-manifest.json");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("/events에 PublicPageProvider가 없습니다");
        }

        @Test
        @DisplayName("프론트 빌드 산출물에 진입 HTML이 없으면 시작을 거부한다")
        void start_templateMissing_fails() {
            // Given
            String[] args = createArgs("--kasl.frontend.manifest=classpath:fixtures/no-template/kasl-manifest.json");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("프론트 빌드 산출물에 파일이 없습니다");
        }

        @Test
        @DisplayName("운영 환경에서 꼭 있어야 하는 설정이 모두 있으면 시작한다")
        void start_productionWithAllSettings_starts() {
            // Given
            String[] args = createProductionArgs();

            // When
            start(args);

            // Then
            assertThat(args).contains("--kasl.environment=production");
        }

        /** 예전 마스터 키로 데이터 키를 감싼 서류의 보관 기록 하나. */
        private static JdbcClient createDocumentSealedWith(String masterKey) {
            JdbcClient db = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            String vaultName = "0123456789abcdef0123456789abcdef.kv";
            db.sql("""
                    INSERT INTO kasl.file_vault (file_public_id, original_name, content_type, size_bytes, sha256,
                                                 owner_type, owner_id, reason, vault_name, wrapped_key, vaulted_at)
                    VALUES ('doc-1', '요청서.pdf', 'application/pdf', 1, 'x', 'legal-request', 1, 'LEGAL_REQUEST',
                            :name, :wrapped, now())
                    """)
                    .param("name", vaultName)
                    .param("wrapped",
                            FileVault.sealer(new ServerKeys(masterKey)).seal("kasl.file_vault.wrapped_key", vaultName,
                                    "감싼 키"))
                    .update();
            return db;
        }

        @Test
        @DisplayName("운영 환경에서 마스터 키만 바꾸고 예전 키를 넣지 않으면, 필요한 지문과 건수를 알리고 시작을 거부한다")
        void start_productionWithoutPreviousMasterKey_fails() {
            // Given
            String previous = "test-previous-master-key-0123456789abcdef";
            createDocumentSealedWith(previous);
            String[] args = createProductionArgs();

            // When & Then
            assertThatThrownBy(() -> start(args)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("지문 " + ServerKeys.keyIdOf(previous))
                    .hasMessageContaining("암호화 보관 서류 1건")
                    .hasMessageNotContaining(previous);
        }

        @Test
        @DisplayName("운영 환경에서 예전 마스터 키를 함께 넣거나, 잃어버린 키의 지문을 적으면 시작한다")
        void start_productionWithPreviousOrLostMasterKey_starts() {
            // Given
            String previous = "test-previous-master-key-0123456789abcdef";
            JdbcClient db = createDocumentSealedWith(previous);

            // When
            start(createProductionArgs("--kasl.security.previous-master-keys.20261224=" + previous));
            start(createProductionArgs("--kasl.security.lost-master-key-ids=" + ServerKeys.keyIdOf(previous)));

            // Then
            assertThat(db.sql("SELECT count(*) FROM kasl_audit.audit_log WHERE action = 'security.master-key.lost'")
                    .query(Long.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("운영 환경에서 서버 호출자를 등록하고 비밀 값을 넣지 않으면 그 이름을 알리고 시작을 거부한다")
        void start_productionCallerWithoutSecret_fails() {
            // Given
            String[] args = createProductionArgs("--kasl.security.rate-limit.callers.partner.limit=1000");

            // When & Then
            assertThatThrownBy(() -> start(args)).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("kasl.security.rate-limit.callers.partner.secret");
        }

        @Test
        @DisplayName("비밀 값만 있고 한도가 없는 서버 호출자는 시작을 거부하고, 오류에 비밀 값을 넣지 않는다")
        void start_callerWithoutLimit_failsWithoutSecretValue() {
            // Given
            String secret = "start-caller-secret-0123456789-abcdef";
            String[] args = createArgs("--kasl.security.rate-limit.callers.partner.secret=" + secret);

            // When & Then
            assertThatThrownBy(() -> start(args)).hasStackTraceContaining("callers.partner.limit")
                    .satisfies(e -> assertThat(stackTrace(e)).doesNotContain(secret));
        }

        @Test
        @DisplayName("예전 마스터 키가 없어 앱이 시작하지 않는 운영 환경에서도 서버 명령은 돈다: 문제를 살피는 명령까지 막지 않는다")
        void ops_productionWithoutPreviousMasterKey_runs() {
            // Given
            createDocumentSealedWith("test-previous-master-key-0123456789abcdef");
            String[] args = createProductionArgs("--kasl.ops=list-commands");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }

        @Test
        @DisplayName("사이트가 두 열을 잠그고 하나만 다시 잠글 대상으로 등록하면 개발 환경에서도 시작을 거부하고 빠진 열을 알린다")
        void start_sealedColumnNotRegistered_fails() {
            // Given
            String[] args = createArgs();

            // When & Then
            assertThatThrownBy(() -> startWith(SitePartlyRegisteredConfiguration.class, args).close()).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("[site.applicant.phone(용도 example.applicant.contact)]");
        }

        @Test
        @DisplayName("비밀 값 폴더 없이 사이트가 붙인 외부 비밀 저장소의 설정 출처만으로 운영 환경이 시작하고 그 값을 쓴다")
        void start_productionWithSecretsFromSiteSource_starts() {
            // Given
            Map<String, Object> secrets = createSecretValues();
            String[] args = createProductionArgsWithoutSecrets();

            // When
            List<Object> found = new ArrayList<>();
            try (ConfigurableApplicationContext context = startWithSecretStore(secrets, args)) {
                found.add(context.getEnvironment()
                        .getPropertySources()
                        .contains("kaslSecrets"));
                found.add(context.getEnvironment()
                        .getProperty("kasl.media.signing-key"));
            }

            // Then
            assertThat(found).containsExactly(false, secrets.get("kasl.media.signing-key"));
        }

        @Test
        @DisplayName("외부 비밀 저장소에 꼭 있어야 하는 값이 빠졌으면 비밀 값 폴더가 없어도 그 이름을 알리고 시작을 거부한다(값은 알리지 않는다)")
        void start_productionSiteSourceMissingSecret_fails() {
            // Given
            Map<String, Object> secrets = createSecretValues();
            Object mailUsername = secrets.get("spring.mail.username");
            secrets.remove("spring.mail.password");
            String[] args = createProductionArgsWithoutSecrets();

            // When & Then
            assertThatThrownBy(() -> startWithSecretStore(secrets, args).close()).isInstanceOf(
                    IllegalStateException.class)
                    .hasMessageContaining("spring.mail.password")
                    .hasMessageNotContaining(String.valueOf(mailUsername));
        }

        @Test
        @DisplayName("운영 환경에서 신뢰 프록시 주소가 없으면 시작을 거부한다")
        void start_productionWithoutTrustedProxy_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.proxy.trusted-addresses="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.proxy.trusted-addresses");
        }

        @Test
        @DisplayName("운영 환경에서 점검 표시 파일의 경로가 없으면 시작을 거부한다: 앱이 점검 중인지 몰라 확인 쿠키를 가를 수 없다")
        void start_productionWithoutMaintenanceMarker_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.maintenance.marker="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.maintenance.marker");
        }

        @Test
        @DisplayName("운영 환경에서 clamd 접속 설정이 없으면 시작을 거부한다: 테스트용 검사기로는 운영할 수 없다")
        void start_productionWithoutClamd_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.files.clamd.socket="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.files.clamd.socket");
        }

        @Test
        @DisplayName("운영 환경에서 이미지 처리기 주소가 없으면 시작을 거부한다: 이미지를 앱 안에서 처리하지 않는다")
        void start_productionWithoutImaging_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.imaging.base-url="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.imaging.base-url");
        }

        @Test
        @DisplayName("운영 환경에서 이미지 처리기가 원본을 가지러 올 앱 주소가 없으면 시작을 거부한다")
        void start_productionWithoutImagingSourceBaseUrl_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.imaging.source-base-url="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.imaging.source-base-url");
        }

        @Test
        @DisplayName("이미지 슬롯 설정이 규칙을 어기면 시작을 거부한다")
        void start_contentSlotDisabled_fails() {
            // Given
            String[] args = createProductionArgs("--kasl.image-slots.content.enabled=false");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("content");
        }

        @Test
        @DisplayName("운영 환경에서 media 도메인 설정이 없으면 시작을 거부한다: 업로드 파일을 본 사이트 호스트에서 내주지 않는다")
        void start_productionWithoutMediaDomain_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.media.base-url="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.media.base-url");
        }

        @Test
        @DisplayName("운영 환경에서 서명된 임시 주소의 키가 없으면 시작을 거부한다")
        void start_productionWithoutMediaSigningKey_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.media.signing-key="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.media.signing-key");
        }

        @Test
        @DisplayName("운영 환경에서 캐시 퍼지 방법을 적지 않으면 시작을 거부한다: 기본값을 두지 않는다")
        void start_productionWithoutCachePurgeProvider_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.cache-purge.provider="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.cache-purge.provider");
        }

        @Test
        @DisplayName("운영 환경에서 캐시 퍼지를 cloudflare로 적으면 그 설정(zone id)이 있어야 시작한다")
        void start_productionCloudflareWithoutZoneId_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.cache-purge.provider="));
            args.add("--kasl.cache-purge.provider=cloudflare");

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.cache-purge.cloudflare.zone-id");
        }

        @Test
        @DisplayName("운영 환경에서 사이트가 검사기와 이미지 처리기를 자기 구현으로 바꾸면 clamd·imgproxy 설정 없이 시작하고 그 구현을 쓴다")
        void start_productionWithSiteFileServices_usesSiteBeans() {
            // Given
            String[] args = createProductionArgsWithoutReferenceFileServices();

            // When
            try (ConfigurableApplicationContext context = startWith(SiteFileServicesConfiguration.class, args)) {
                // Then
                assertThat(List.of(context.getBean(MalwareScanner.class), context.getBean(ImageProcessor.class)))
                        .hasExactlyElementsOfTypes(SiteMalwareScanner.class, SiteImageProcessor.class);
            }
        }

        @Test
        @DisplayName("웹 앱이 시작할 때 사이트 이미지 처리기의 시작 처리(start)를 부른다")
        void start_productionWithSiteImageProcessor_callsStart() {
            // Given
            String[] args = createProductionArgsWithoutReferenceFileServices();

            // When
            try (ConfigurableApplicationContext context = startWith(SiteFileServicesConfiguration.class, args)) {
                // Then
                assertThat(context.getBean(SiteImageProcessor.class)
                        .started()).isTrue();
            }
        }

        @Test
        @DisplayName("운영 환경에서 테스트 전용 검사기로는 시작을 거부한다")
        void start_productionWithTestOnlyScanner_fails() {
            // Given
            String[] args = createProductionArgs();

            // When & Then
            assertThatThrownBy(() -> startWith(TestOnlyScannerConfiguration.class, args).close())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("테스트 전용")
                    .hasMessageContaining(FakeMalwareScanner.class.getName());
        }

        @Test
        @DisplayName("운영 환경에서 테스트 전용 이미지 처리기로는 시작을 거부한다")
        void start_productionWithTestOnlyImageProcessor_fails() {
            // Given
            String[] args = createProductionArgs();

            // When & Then
            assertThatThrownBy(() -> startWith(TestOnlyImageProcessorConfiguration.class, args).close())
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("테스트 전용")
                    .hasMessageContaining(FakeImageProcessor.class.getName());
        }

        @Test
        @DisplayName("운영 환경에서 프론트 빌드 산출물이 없으면 시작을 거부한다(인라인 스크립트 해시를 읽을 수 없다)")
        void start_productionWithoutManifest_fails() {
            // Given
            String[] args = createProductionArgs("--kasl.frontend.manifest=classpath:no-such/kasl-manifest.json");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("kasl.frontend.manifest");
        }

        @Test
        @DisplayName("운영 환경에서 국내 IP 목록 파일의 경로 설정이 없으면 시작을 거부한다")
        void start_productionWithoutKrIpRangesFile_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.access.kr-ip-ranges-file="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.access.kr-ip-ranges-file");
        }

        @Test
        @DisplayName("운영 환경에서 결과 파일 폴더 설정이 없으면 시작을 거부한다")
        void start_productionWithoutStatusDir_fails() {
            // Given
            List<String> args = new ArrayList<>(List.of(createProductionArgs()));
            args.removeIf(arg -> arg.startsWith("--kasl.status.dir="));

            // When & Then
            assertThatThrownBy(() -> start(args.toArray(String[]::new))).rootCause()
                    .hasMessageContaining("kasl.status.dir");
        }

        @Test
        @DisplayName("운영 환경에서는 쿠키의 Secure와 __Host- 접두어를 끌 수 없다")
        void start_productionWithInsecureCookies_fails() {
            // Given
            String[] args = createProductionArgs("--kasl.security.secure-cookies=false");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("kasl.security.secure-cookies");
        }

        @Test
        @DisplayName("운영 환경에서는 개발용 느슨한 CSP를 쓸 수 없다")
        void start_productionWithDevelopmentCsp_fails() {
            // Given
            String[] args = createProductionArgs("--kasl.security.csp.mode=development");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("kasl.security.csp.mode");
        }

        @Test
        @DisplayName("빌드 때의 언어 목록과 실행 설정의 언어 목록이 다르면 시작을 거부한다")
        void start_localesDifferentFromManifest_fails() {
            // Given
            String[] args = createArgs("--kasl.frontend.manifest=classpath:fixtures/kasl-manifest.json",
                    "--kasl.i18n.locales=ko,en");

            // When & Then
            assertThatThrownBy(() -> start(args)).rootCause()
                    .hasMessageContaining("kasl.i18n.*는 환경별 설정으로 변경할 수 없습니다");
        }
    }

    @Nested
    @DisplayName("postProcessEnvironment 테스트")
    class PostProcessEnvironmentTest {

        @Test
        @DisplayName("비밀 값 폴더의 파일을 파일 이름과 같은 설정으로 읽고 끝의 줄바꿈은 뗀다")
        void postProcessEnvironment_secretsDirectory_readsFilesAsProperties() throws IOException {
            // Given
            Files.writeString(temp.resolve("spring.datasource.password"), "from-secret-file\n");
            MockEnvironment environment = new MockEnvironment().withProperty("kasl.secrets.dir", temp.toString());

            // When
            new KaslDefaultsEnvironmentPostProcessor().postProcessEnvironment(environment,
                    new SpringApplication());

            // Then
            assertThat(environment.getProperty("spring.datasource.password")).isEqualTo("from-secret-file");
        }

        @Test
        @DisplayName("비밀 값 폴더가 없으면(개발 PC) 건너뛴다")
        void postProcessEnvironment_missingSecretsDirectory_isSkipped() {
            // Given
            MockEnvironment environment = new MockEnvironment().withProperty("kasl.secrets.dir",
                    temp.resolve("none")
                            .toString());

            // When
            new KaslDefaultsEnvironmentPostProcessor().postProcessEnvironment(environment,
                    new SpringApplication());

            // Then
            assertThat(environment.getPropertySources()
                    .contains("kaslSecrets")).isFalse();
        }
    }

    /** 운영 환경으로 앱을 실제로 띄워 루프백에서 경로마다 상태 코드를 받는다. */
    private List<Integer> createStatusesFromLoopback(String trustedAddress, String... paths) throws Exception {
        List<String> args = new ArrayList<>(List.of(createProductionArgs()));
        args.removeIf(arg -> arg.startsWith("--kasl.proxy.trusted-addresses="));
        args.add("--kasl.proxy.trusted-addresses=" + trustedAddress);
        List<Integer> statuses = new ArrayList<>();
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(TestApplication.class)
                .bannerMode(Banner.Mode.OFF)
                .run(args.toArray(String[]::new)); HttpClient client = HttpClient.newHttpClient()) {
            String port = context.getEnvironment()
                    .getRequiredProperty("local.server.port");
            for (String path : paths) {
                HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                        .GET()
                        .build();
                statuses.add(client.send(request, HttpResponse.BodyHandlers.discarding())
                        .statusCode());
            }
        }
        return statuses;
    }

    @Nested
    @DisplayName("운영 환경에서 예약 작업을 끈 앱 테스트")
    class SchedulingOffTest {

        private static List<String> schedulingAlerts(ConfigurableApplicationContext context) {
            return context.getBean(ReviewAlerts.class)
                    .current()
                    .stream()
                    .map(alert -> alert.type()
                            .code())
                    .filter("scheduling-stopped"::equals)
                    .toList();
        }

        @Test
        @DisplayName("시작은 막지 않고, 어느 인스턴스도 예약 작업을 돌리지 않는 동안만 점검 알림을 낸다")
        void start_productionSchedulingOff_alertsUntilSomeInstanceRuns() {
            // Given
            // 같은 JVM에서 먼저 돈 테스트가 예약 작업을 실행했으면 그 잠금 기록이 함께 쓰는 DB에 남아 있다. 지우지 않고 오래된 기록으로
            // 바꾼다(잠금 제공자가 행이 있다고 기억하므로 지우면 뒤의 테스트에서 그 작업이 돌지 않는다)
            JdbcClient superuser = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            superuser.sql("UPDATE kasl.shedlock SET locked_at = timezone('utc', now()) - interval '1 hour'")
                    .update();
            String[] args = createProductionArgs();
            try (ConfigurableApplicationContext context = new SpringApplicationBuilder(TestApplication.class)
                    .bannerMode(Banner.Mode.OFF)
                    .run(args)) {

                // When
                List<String> nobodyRuns = schedulingAlerts(context);
                superuser.sql("""
                        INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                        VALUES ('kasl.publishing.scheduled-publish', timezone('utc', now()),
                                timezone('utc', now()), 'other-instance')
                            ON CONFLICT (name) DO UPDATE SET locked_at = EXCLUDED.locked_at
                        """)
                        .update();
                List<String> otherInstanceRuns = schedulingAlerts(context);

                // Then
                assertThat(nobodyRuns).containsExactly("scheduling-stopped");
                assertThat(otherInstanceRuns).isEmpty();
            }
        }
    }

    @Nested
    @DisplayName("신뢰 프록시 출발지 검사 테스트")
    class TrustedProxyOnlyTest {

        @Test
        @DisplayName("운영 환경에서 신뢰 프록시가 아닌 출발지(루프백)의 요청은 403이고 루프백의 상태 확인만 통과한다")
        void request_productionFromUntrustedSource_forbiddenExceptHealth() throws Exception {
            // When
            List<Integer> statuses = createStatusesFromLoopback("10.89.0.2", "/", "/api/public/csrf-token",
                    "/health");

            // Then
            assertThat(statuses).containsExactly(403, 403, 200);
        }

        @Test
        @DisplayName("운영 환경에서 신뢰 프록시 주소에서 온 요청은 통과한다")
        void request_productionFromTrustedProxy_passes() throws Exception {
            // When
            List<Integer> statuses = createStatusesFromLoopback("127.0.0.1", "/api/public/csrf-token");

            // Then
            assertThat(statuses).containsExactly(204);
        }
    }
}
