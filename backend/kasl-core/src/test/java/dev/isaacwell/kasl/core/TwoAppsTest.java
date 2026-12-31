package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.files.ImageFormat;
import dev.isaacwell.kasl.files.ImageProcessor;
import dev.isaacwell.kasl.files.internal.ImagingSourceServer;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.replay.ReplayTarget;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.test.AdminBrowser;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.testapp.TestApplication;
import jakarta.servlet.Filter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;

/** 무중단 배포의 전환 구간: 같은 DB와 폴더를 함께 사용하는 앱 둘. 같은 빌드로 확인한다. */
@DisplayName("앱 둘의 동시 실행 테스트")
class TwoAppsTest {

    /** 세션 쿠키의 이름. HTTPS 전용 쿠키를 비활성화한 실행에는 {@code __Host-}가 붙지 않는다. */
    private static final List<String> SESSION_COOKIES = List.of("__Host-KASL-SESSION", "KASL-SESSION");

    @TempDir
    static Path tempDir;

    private static ConfigurableApplicationContext blue;

    private static ConfigurableApplicationContext green;

    private static KaslTestDatabase database;

    @BeforeAll
    static void startApps() throws Exception {
        database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        JdbcClient.create(database.superuserDataSource())
                .sql("CREATE TABLE public.job_run (app text)")
                .update();
        JdbcClient.create(database.superuserDataSource())
                .sql("GRANT USAGE ON SCHEMA public TO PUBLIC")
                .update();
        JdbcClient.create(database.superuserDataSource())
                .sql("GRANT INSERT ON public.job_run TO PUBLIC")
                .update();
        Files.createDirectories(tempDir.resolve("replay"));
        blue = startApp("blue");
        green = startApp("green");
    }

    @AfterAll
    static void stopApps() {
        for (ConfigurableApplicationContext app : new ConfigurableApplicationContext[]{green, blue}) {
            if (app != null) {
                app.close();
            }
        }
    }

    private static ConfigurableApplicationContext startApp(String color) {
        List<String> args = new ArrayList<>(database.commandLineArgs(tempDir));
        args.removeIf(arg -> arg.startsWith("--server.tomcat.basedir="));
        args.addAll(List.of("--server.tomcat.basedir=" + tempDir.resolve("tomcat-" + color),
                "--kasl.instance-id=demo-app-" + color, "--kasl.replay.dir=" + tempDir.resolve("replay"),
                "--kasl.imaging.base-url=http://imaging.invalid:8080",
                "--kasl.imaging.source-base-url=http://demo-app-" + color + ":8081",
                "--kasl.imaging.source-bind-address=127.0.0.1", "--kasl.imaging.source-port=0"));
        return new SpringApplicationBuilder(TestApplication.class, JobConfiguration.class)
                .bannerMode(Banner.Mode.OFF)
                .run(args.toArray(String[]::new));
    }

    private static MockMvc mockMvc(ConfigurableApplicationContext app) {
        Filter[] filters = app.getBeanProvider(Filter.class)
                .orderedStream()
                .toArray(Filter[]::new);
        return MockMvcBuilders.webAppContextSetup((WebApplicationContext) app)
                .addFilters(filters)
                .build();
    }

    private static AdminTestClient admins(ConfigurableApplicationContext app) {
        return new AdminTestClient(mockMvc(app), app.getBean(AdminAccounts.class), app.getBean(AdminRoles.class),
                app.getBean(Clock.class), () -> app.getBean(PolicyDocuments.class), () -> app.getBean(Settings.class));
    }

    @Test
    @DisplayName("이전 앱에서 로그인한 관리자는 전환한 뒤 새 앱에서도 로그인한 상태이고, 새 앱에서 로그아웃하면 이전 앱에서도 끝난다")
    void session_loggedInOnBlue_recognizedByGreen() {
        // Given
        AdminBrowser onBlue = admins(blue).loginWith();
        AdminBrowser onGreen = admins(green).newBrowser();
        String cookie = SESSION_COOKIES.stream()
                .filter(name -> onBlue.cookie(name) != null)
                .findFirst()
                .orElseThrow();
        onGreen.setCookie(cookie, Objects.requireNonNull(onBlue.cookie(cookie)));

        // When
        int green = onGreen.get("/api/admin/auth/me")
                .getStatus();
        onGreen.get("/api/public/csrf-token");
        onGreen.post("/api/admin/auth/logout");
        int blueAfterLogout = onBlue.get("/api/admin/auth/me")
                .getStatus();

        // Then
        assertThat(List.of(green, blueAfterLogout)).containsExactly(200, 401);
    }

    @Test
    @DisplayName("같은 예약 작업이 두 앱에서 동시에 시작해도 한 번만 실행된다")
    void scheduledJob_startedOnBoth_runsOnce() throws Exception {
        // Given
        CyclicBarrier barrier = new CyclicBarrier(2);

        // When
        try (ExecutorService threads = Executors.newFixedThreadPool(2)) {
            List<Future<?>> runs = new ArrayList<>();
            for (ConfigurableApplicationContext app : List.of(blue, green)) {
                runs.add(threads.submit(() -> {
                    barrier.await();
                    app.getBean(Job.class)
                            .run();
                    return null;
                }));
            }
            for (Future<?> run : runs) {
                run.get();
            }
        }

        // Then
        Integer count = JdbcClient.create(database.superuserDataSource())
                .sql("SELECT count(*) FROM public.job_run")
                .query(Integer.class)
                .single();
        assertThat(count).isEqualTo(1);
    }

    @Test
    @DisplayName("다시 적용 기록은 같은 폴더에서도 앱마다 자기 파일에 쓴다")
    void replayLog_sameDirectory_writesSeparateFiles() throws Exception {
        // Given
        List<ConfigurableApplicationContext> apps = List.of(blue, green);

        // When
        for (ConfigurableApplicationContext app : apps) {
            new TransactionTemplate(app.getBean(PlatformTransactionManager.class))
                    .executeWithoutResult(status -> app.getBean(ReplayLog.class)
                            .record("test.two-apps", ReplayTarget.of("test", 1L), Map.of()));
        }

        // Then
        List<String> names;
        try (Stream<Path> files = Files.list(tempDir.resolve("replay"))) {
            names = files.map(file -> String.valueOf(file.getFileName()))
                    .toList();
        }
        assertThat(names).anyMatch(name -> name.contains("demo-app-blue"))
                .anyMatch(name -> name.contains("demo-app-green"));
    }

    @Test
    @DisplayName("이미지 처리기에 전달하는 원본의 주소는 그 원본을 제공하는 앱의 주소다")
    void imagingSource_eachApp_offersOwnAddress() throws Exception {
        // Given
        Path original = Files.write(tempDir.resolve("original.jpg"), new byte[]{1});
        List<String> urls = new ArrayList<>();

        // When
        for (ConfigurableApplicationContext app : List.of(blue, green)) {
            ImagingSourceServer sources = (ImagingSourceServer) Objects
                    .requireNonNull(ReflectionTestUtils.getField(app.getBean(ImageProcessor.class), "sources"));
            String url = sources.offer(original, ImageFormat.JPEG);
            sources.revoke(url);
            urls.add(url.substring(0, url.indexOf("/src/")));
        }

        // Then
        assertThat(urls).containsExactly("http://demo-app-blue:8081", "http://demo-app-green:8081");
    }

    /** 잠금을 거는 예약 작업. 실행하면 한 행을 추가한다. */
    static class Job {

        private final JdbcClient jdbcClient;

        private final String app;

        Job(JdbcClient jdbcClient, String app) {
            this.jdbcClient = jdbcClient;
            this.app = app;
        }

        @SchedulerLock(name = "test.two-apps", lockAtMostFor = "PT1M", lockAtLeastFor = "PT30S")
        public void run() {
            jdbcClient.sql("INSERT INTO public.job_run (app) VALUES (:app)")
                    .param("app", app)
                    .update();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class JobConfiguration {

        @Bean
        Job twoAppsJob(JdbcClient jdbcClient, ReplayLog replayLog) {
            return new Job(jdbcClient, replayLog.writerId());
        }
    }
}
