package dev.isaacwell.kasl.core;

import dev.isaacwell.kasl.autoconfigure.KaslMode;
import dev.isaacwell.kasl.autoconfigure.internal.ConditionsReport;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationReport;
import dev.isaacwell.kasl.db.internal.MigrateModeConfiguration;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.ops.OpsRunner;
import java.io.PrintStream;
import java.util.Arrays;
import java.util.Locale;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.Banner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.SimpleCommandLinePropertySource;
import org.springframework.core.env.StandardEnvironment;

/**
 * 사이트 앱의 시작점. 사이트의 {@code main}은 {@code SpringApplication.run} 대신 {@link #run(Class, String...)}을 부른다.
 *
 * <pre>
 * public static void main(String[] args) {
 *     KaslApplication.run(SiteApplication.class, args);
 * }
 * </pre>
 *
 * <p>
 * 실행 모드를 여기서 가르는 이유: {@code migrate} 모드는 {@code migrator} 비밀번호만 갖고 실행되고, 앱 계정의 비밀번호나 다른 비밀 값은 없을 수 있다. 사이트의 빈(JPA, 예약
 * 작업, 시작할 때 도는 코드)을 하나도 만들지 않아야 하므로, 사이트의 설정 클래스 대신 스키마 변경만 담은 작은 컨텍스트를 띄운다. 설정 파일과 {@code configtree:}는 앱과 똑같이 읽는다.
 *
 * <p>
 * 모드는 컨텍스트를 고르기 전에 알아야 하므로 명령줄 인자({@code --kasl.mode=migrate}), JVM 시스템 속성, 환경 변수({@code KASL_MODE})에서만 읽는다.
 */
public final class KaslApplication {

    private static final Logger log = LoggerFactory.getLogger(KaslApplication.class);

    private static final String MODE_PROPERTY = "kasl.mode";

    private static final String OPS_PROPERTY = "kasl.ops";

    private KaslApplication() {
    }

    /**
     * 실행 모드에 맞게 시작한다.
     *
     * <p>
     * 앱 모드에서는 사이트 앱을 띄우고 돌아온다. {@code --kasl.ops=<명령>}이 있으면 서버 명령을 실행하고 그 종료 코드로 JVM을 끝낸다. {@code migrate} 모드에서는 스키마
     * 변경을 실행하고 JVM을 끝낸다. 성공하면 종료 코드 0, 실패하면 1이다. 배포 스크립트는 종료 코드가 0일 때만 새 앱을 시작한다.
     *
     * @param primarySource
     *            사이트의 {@code @SpringBootApplication} 클래스
     * @param args
     *            {@code main}이 받은 인자
     */
    public static void run(Class<?> primarySource, String... args) {
        KaslMode mode = resolveMode(args);
        String ops = resolveOps(args);
        if (mode == KaslMode.MIGRATE || mode == KaslMode.MIGRATE_REPAIR) {
            if (ops != null) {
                throw new IllegalArgumentException("kasl.mode=" + modeName(mode) + "와 kasl.ops를 함께 줄 수 없습니다");
            }
            System.exit(mode == KaslMode.MIGRATE ? migrate(args) : MigrateRepair.run(System.out, args));
        }
        if (mode == KaslMode.CONDITIONS) {
            if (ops != null) {
                throw new IllegalArgumentException("kasl.mode=conditions와 kasl.ops를 함께 줄 수 없습니다");
            }
            System.exit(conditions(primarySource, System.out, args));
        }
        if (ops != null) {
            System.exit(ops(primarySource, args));
        }
        SpringApplication.run(primarySource, args);
    }

    /**
     * 서버 명령 하나를 실행한다 ({@code --kasl.ops=<명령>}).
     *
     * <p>
     * 사이트 앱의 컨텍스트를 웹 서버와 예약 작업 없이 띄운다. {@code migrate}와 달리 사이트의 빈이 필요하다: 명령과 다시 적용 처리기를 사이트와 선택 모듈이 빈으로 등록하고, 명령은 앱의 업무
     * 로직(JPA, 감사 로그, 설정 저장소)을 {@code app} DB 계정으로 쓴다. 명령의 결과는 표준 출력에만 쓴다.
     *
     * @param primarySource
     *            사이트의 {@code @SpringBootApplication} 클래스
     * @param args
     *            {@code main}이 받은 인자. {@code --kasl.ops=<명령>}과 명령의 인자({@code --reason=…} 등)
     * @return 종료 코드. 성공 0, 실패 1, 사용법이 틀리면 2({@link OpsExitCode})
     */
    public static int ops(Class<?> primarySource, String... args) {
        String command = resolveOps(args);
        if (command == null) {
            throw new IllegalArgumentException("--kasl.ops=<명령>이 없습니다");
        }
        // 설정 파일의 spring.main.* 값이 덮어쓰지 못하게 가장 우선하는 명령줄 인자로 준다.
        String[] contextArgs = Arrays.copyOf(args, args.length + 1);
        contextArgs[args.length] = "--spring.main.web-application-type=none";
        SpringApplication application = new SpringApplication(primarySource);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        try (ConfigurableApplicationContext context = application.run(contextArgs)) {
            return context.getBean(OpsRunner.class)
                    .run(command, System.out, args);
        } catch (RuntimeException e) {
            log.error("서버 명령을 실행하지 못했습니다: {}", command, e);
            return OpsExitCode.FAILED;
        }
    }

    /**
     * 조건 평가 보고를 찍는다 ({@code --kasl.mode=conditions}).
     *
     * <p>
     * 사이트 앱의 컨텍스트를 웹 서버와 예약 작업 없이 앱과 같은 설정(개발용 DB)으로 띄우고, 켜진 모듈, 덮어쓸 수 있는 자리를 채운 빈, {@code kasl.*} 속성의 출처를 한 줄에 JSON 객체
     * 하나로 {@code out}에 쓴다({@code {"kind":"module|bean|property","name":…,"source":"kasl|site","where":…}}). 속성의 값은 쓰지
     * 않는다. 콘솔 로그는 경고 이상만 남기지만 같은 표준 출력으로 갈 수 있으니, 읽는 쪽은 <code>{"kind":</code>로 시작하는 줄만 읽는다.
     *
     * @param primarySource
     *            사이트의 {@code @SpringBootApplication} 클래스
     * @param out
     *            보고를 쓸 곳
     * @param args
     *            {@code main}이 받은 인자
     * @return 종료 코드. 성공 0, 컨텍스트를 띄우지 못하면 1
     */
    public static int conditions(Class<?> primarySource, PrintStream out, String... args) {
        String[] contextArgs = Arrays.copyOf(args, args.length + 2);
        contextArgs[args.length] = "--spring.main.web-application-type=none";
        contextArgs[args.length + 1] = "--logging.threshold.console=WARN";
        SpringApplication application = new SpringApplication(primarySource);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        try (ConfigurableApplicationContext context = application.run(contextArgs)) {
            for (String line : ConditionsReport.lines(context)) {
                out.println(line);
            }
            out.flush();
            return 0;
        } catch (RuntimeException e) {
            log.error("조건 보고를 만들지 못했습니다", e);
            return 1;
        }
    }

    /**
     * 스키마 변경을 코어 → 선택 모듈 → 사이트 순서로 실행한다. 웹 서버와 사이트의 빈은 만들지 않는다.
     *
     * @param args
     *            {@code main}이 받은 인자
     * @return 종료 코드. 성공하면 0, 실패하면 1
     */
    public static int migrate(String... args) {
        SpringApplication application = new SpringApplication(MigrateModeConfiguration.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);
        try (ConfigurableApplicationContext context = application.run(args)) {
            MigrationReport report = context.getBean(KaslMigrator.class)
                    .migrate();
            log.info("스키마 변경 완료: {}개 적용", report.migrationsExecuted());
            return 0;
        } catch (RuntimeException e) {
            log.error("스키마 변경 실패", e);
            return 1;
        }
    }

    private static String modeName(KaslMode mode) {
        return mode.name()
                .toLowerCase(Locale.ROOT)
                .replace('_', '-');
    }

    static @Nullable String resolveOps(String... args) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources()
                .addFirst(new SimpleCommandLinePropertySource(args));
        String value = environment.getProperty(OPS_PROPERTY);
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    static KaslMode resolveMode(String... args) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources()
                .addFirst(new SimpleCommandLinePropertySource(args));
        String value = environment.getProperty(MODE_PROPERTY);
        if (value == null || value.isBlank()) {
            return KaslMode.APP;
        }
        try {
            return KaslMode.valueOf(value.strip()
                    .toUpperCase(Locale.ROOT)
                    .replace('-', '_'));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(
                    "kasl.mode는 app, migrate, migrate-repair, conditions 중 하나여야 합니다: " + value, e);
        }
    }
}
