package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.autoconfigure.KaslMode;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

class KaslApplicationTest {

    /** 스키마가 바뀌었는지 비교할 값: 테이블·인덱스·함수 목록과 세 이력 테이블의 행. */
    private static final String SCHEMA_SNAPSHOT_SQL = """
            SELECT (SELECT string_agg(n.nspname || '.' || c.relname || ':' || c.relkind::text, ','
                                      ORDER BY n.nspname, c.relname)
                      FROM pg_class c JOIN pg_namespace n ON n.oid = c.relnamespace
                     WHERE n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained', 'public'))
                || '|' || (SELECT count(*) FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
                            WHERE n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained', 'public'))
                || '|' || (SELECT string_agg(installed_rank || ':' || coalesce(version, '') || ':' || checksum, ','
                                             ORDER BY installed_rank)
                             FROM kasl.schema_history)
                || '|' || (SELECT string_agg(installed_rank || ':' || coalesce(version, '') || ':' || checksum, ','
                                             ORDER BY installed_rank)
                             FROM site.flyway_schema_history)
            """;

    /** 이 클래스가 띄우는 앱이 쓰는 임시 폴더. 클래스가 끝나면 JUnit이 지운다. */
    @TempDir
    static Path appTempDir;

    private KaslTestDatabase createBootstrappedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        return database;
    }

    private String[] createMigrateArgs(KaslTestDatabase database, String siteCode, String password) {
        return new String[]{"--kasl.mode=migrate", "--spring.datasource.url=" + database.jdbcUrl(),
                "--kasl.site.code=" + siteCode, "--kasl.migrate.password=" + password};
    }

    private String[] createAppArgs(KaslTestDatabase database) {
        List<String> args = new ArrayList<>();
        // 업로드 폴더와 내장 Tomcat의 작업 폴더를 appTempDir 아래로 둔다. 주지 않으면 임시 폴더에 kasl-uploads/<사이트 코드>와
        // tomcat.<포트>.* 폴더를 만들고 남긴다
        args.addAll(database.commandLineArgs(appTempDir));
        return args.toArray(String[]::new);
    }

    /**
     * 운영 환경에서 꼭 있어야 하는 설정 가운데 서버 폴더 둘(다시 적용 기록, 감사 내보내기)과 {@link #createAppArgs}가 주는 것(업로드 폴더 {@code kasl.files.dir}
     * 등)을 뺀 나머지. 같은 설정을 두 번 넘기면 Spring이 값을 쉼표로 이어 엉뚱한 경로가 된다(kasl-test의 {@code DuplicateSettingArgs}가 막는다).
     */
    private List<String> createOtherProductionArgs() {
        return List.of("--kasl.proxy.trusted-addresses=10.89.0.2",
                // 기록의 보관 기간: 운영 환경에서 꼭 적는다
                "--kasl.legal.records-retention-years=3", "--kasl.legal.records-retention-reason=분쟁에 답하기 위해",
                "--kasl.legal.review-records-retention-years=3",
                "--kasl.legal.review-records-retention-reason=이행을 보이기 위해",
                "--kasl.legal.access-log-keep-days=93", "--kasl.legal.preventive-measure-operator=no",
                "--kasl.legal.backup-retention-days=60", "--kasl.legal.processor-name=데모재단",
                "--kasl.maintenance.marker=" + System.getProperty("java.io.tmpdir") + "/kasl-maint-absent/on",
                "--kasl.status.dir=" + System.getProperty("java.io.tmpdir"),
                "--kasl.access.kr-ip-ranges-file=" + System.getProperty("java.io.tmpdir") + "/kr-ip-ranges",
                "--spring.mail.username=smtp-user",
                "--spring.mail.password=smtp-password",
                "--kasl.security.master-key=test-master-key-0123456789abcdef-0123",
                "--kasl.frontend.manifest=classpath:fixtures/kasl-manifest.json", "--kasl.admin.path=/mgr-test01",
                "--kasl.admin.bootstrap-username=site-owner-7",
                "--kasl.media.base-url=https://media.example.org",
                "--kasl.media.signing-key=test-media-signing-key-0123456789abcdef",
                "--kasl.files.clamd.socket=/run/clamav/clamd.ctl", "--kasl.cache-purge.provider=none");
    }

    private ConfigurableApplicationContext startApp(KaslTestDatabase database) {
        return new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                .run(createAppArgs(database));
    }

    private String queryString(KaslTestDatabase database, String sql) {
        return JdbcClient.create(database.superuserDataSource())
                .sql(sql)
                .query((result, rowNumber) -> String.valueOf(result.getObject(1)))
                .single();
    }

    @Nested
    @DisplayName("resolveMode 테스트")
    class ResolveModeTest {

        @Test
        @DisplayName("모드를 주지 않으면 앱 모드다")
        void resolveMode_noArgument_returnsApp() {
            // Given
            String[] args = {"--server.port=0"};

            // When
            KaslMode mode = KaslApplication.resolveMode(args);

            // Then
            assertThat(mode).isEqualTo(KaslMode.APP);
        }

        @Test
        @DisplayName("명령줄 인자로 --kasl.mode=migrate를 주면 스키마 변경 모드다")
        void resolveMode_migrateArgument_returnsMigrate() {
            // Given
            String[] args = {"--kasl.mode=migrate"};

            // When
            KaslMode mode = KaslApplication.resolveMode(args);

            // Then
            assertThat(mode).isEqualTo(KaslMode.MIGRATE);
        }

        @Test
        @DisplayName("--kasl.mode=migrate-repair는 실패한 스키마 변경의 뒷정리 모드다")
        void resolveMode_migrateRepairArgument_returnsMigrateRepair() {
            // Given
            String[] args = {"--kasl.mode=migrate-repair"};

            // When
            KaslMode mode = KaslApplication.resolveMode(args);

            // Then
            assertThat(mode).isEqualTo(KaslMode.MIGRATE_REPAIR);
        }

        @Test
        @DisplayName("모르는 모드 이름이면 앱으로 뜨지 않고 실패한다")
        void resolveMode_unknownValue_throws() {
            // Given
            String[] args = {"--kasl.mode=migrat"};

            // When & Then
            assertThatThrownBy(() -> KaslApplication.resolveMode(args)).isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("migrat");
        }
    }

    @Nested
    @DisplayName("resolveOps 테스트")
    class ResolveOpsTest {

        @Test
        @DisplayName("--kasl.ops가 없으면 서버 명령 모드가 아니다")
        void resolveOps_noArgument_returnsNull() {
            // Given
            String[] args = {"--server.port=0"};

            // When
            String ops = KaslApplication.resolveOps(args);

            // Then
            assertThat(ops).isNull();
        }

        @Test
        @DisplayName("--kasl.ops=<명령>을 주면 그 명령 이름을 돌려준다")
        void resolveOps_opsArgument_returnsCommandName() {
            // Given
            String[] args = {"--kasl.ops=replay", "--since=2026-11-27T03:00:00+09:00"};

            // When
            String ops = KaslApplication.resolveOps(args);

            // Then
            assertThat(ops).isEqualTo("replay");
        }

        @Test
        @DisplayName("migrate 모드와 서버 명령을 함께 주면 어느 쪽도 실행하지 않고 실패한다")
        void run_migrateAndOpsTogether_throws() {
            // Given
            String[] args = {"--kasl.mode=migrate", "--kasl.ops=replay"};

            // When & Then
            assertThatThrownBy(() -> KaslApplication.run(TestApplication.class, args))
                    .isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("부트스트랩한 빈 DB에 migrate 모드를 실행하면 종료 코드 0으로 끝난다")
        void migrate_bootstrappedEmptyDatabase_returnsZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = createMigrateArgs(database, database.name(), database.migratorPassword());

            // When
            int exitCode = KaslApplication.migrate(args);

            // Then
            assertThat(exitCode).isZero();
        }

        @Test
        @DisplayName("migrate 모드가 끝난 DB에는 코어 스키마 변경이 적용돼 있다")
        void migrate_bootstrappedEmptyDatabase_appliesCoreMigrations() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = createMigrateArgs(database, database.name(), database.migratorPassword());

            // When
            KaslApplication.migrate(args);

            // Then
            String auditLog = queryString(database, "SELECT to_regclass('kasl_audit.audit_log') IS NOT NULL");
            assertThat(auditLog).isEqualTo("true");
        }

        @Test
        @DisplayName("migrate 모드를 두 번 실행해도 두 번째가 종료 코드 0으로 끝난다")
        void migrate_runTwice_secondRunReturnsZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = createMigrateArgs(database, database.name(), database.migratorPassword());
            KaslApplication.migrate(args);

            // When
            int exitCode = KaslApplication.migrate(args);

            // Then
            assertThat(exitCode).isZero();
        }

        @Test
        @DisplayName("migrate 모드를 두 번 실행해도 두 번째는 스키마와 이력을 바꾸지 않는다")
        void migrate_runTwice_secondRunChangesNothing() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = createMigrateArgs(database, database.name(), database.migratorPassword());
            KaslApplication.migrate(args);
            String before = queryString(database, SCHEMA_SNAPSHOT_SQL);

            // When
            KaslApplication.migrate(args);

            // Then
            String after = queryString(database, SCHEMA_SNAPSHOT_SQL);
            assertThat(after).isEqualTo(before);
        }

        @Test
        @DisplayName("migrator 비밀번호가 틀리면 0이 아닌 종료 코드로 끝난다")
        void migrate_wrongPassword_returnsNonZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = createMigrateArgs(database, database.name(), "wrong-password");

            // When
            int exitCode = KaslApplication.migrate(args);

            // Then
            assertThat(exitCode).isNotZero();
        }

        @Test
        @DisplayName("사이트 코드가 DB 이름과 다르면 0이 아닌 종료 코드로 끝난다")
        void migrate_siteCodeDiffersFromDatabase_returnsNonZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = createMigrateArgs(database, "othersite", database.migratorPassword());

            // When
            int exitCode = KaslApplication.migrate(args);

            // Then
            assertThat(exitCode).isNotZero();
        }

        @Test
        @DisplayName("사이트 코드 설정이 없으면 0이 아닌 종료 코드로 끝난다")
        void migrate_missingSiteCode_returnsNonZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            String[] args = {"--kasl.mode=migrate", "--spring.datasource.url=" + database.jdbcUrl(),
                    "--kasl.migrate.password=" + database.migratorPassword()};

            // When
            int exitCode = KaslApplication.migrate(args);

            // Then
            assertThat(exitCode).isNotZero();
        }
    }

    @Nested
    @DisplayName("앱 모드 시작 테스트")
    class AppModeTest {

        @Test
        @DisplayName("빈 DB에 부트스트랩과 migrate 모드를 실행한 뒤 앱이 app 계정으로 뜬다")
        void run_afterBootstrapAndMigrate_startsWithAppAccount() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            KaslApplication.migrate(createMigrateArgs(database, database.name(), database.migratorPassword()));

            // When
            String currentUser;
            try (ConfigurableApplicationContext context = startApp(database)) {
                currentUser = context.getBean(JdbcClient.class)
                        .sql("SELECT current_user")
                        .query((result, rowNumber) -> result.getString(1))
                        .single();
            }

            // Then
            assertThat(currentUser).isEqualTo("app");
        }

        @Test
        @DisplayName("앱 모드로 뜨고 내려가는 동안 스키마와 이력 테이블이 바뀌지 않는다")
        void run_appMode_doesNotChangeSchema() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            KaslApplication.migrate(createMigrateArgs(database, database.name(), database.migratorPassword()));
            String before = queryString(database, SCHEMA_SNAPSHOT_SQL);

            // When
            try (ConfigurableApplicationContext context = startApp(database)) {
                context.getBean(TestNoteRepository.class)
                        .count();
            }

            // Then
            String after = queryString(database, SCHEMA_SNAPSHOT_SQL);
            assertThat(after).isEqualTo(before);
        }

        @Test
        @DisplayName("스키마 변경을 적용하지 않은 DB에서 앱 모드로 띄워도(코어 테이블이 없어 뜨지 못한다) 앱이 테이블을 만들지 않는다")
        void run_appModeOnUnmigratedDatabase_createsNoTables() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            try {
                startApp(database).close();
            } catch (RuntimeException e) {
                // 코어 테이블이 없어 뜨지 못한다. 여기서는 테이블을 만들지 않았는지만 본다.
            }

            // Then
            String tables = queryString(database,
                    "SELECT count(*) FROM pg_tables WHERE schemaname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained', 'public')");
            assertThat(tables).isEqualTo("0");
        }

        @Test
        @DisplayName("KaslApplication을 거치지 않고 kasl.ops 설정이 들어오면 명령 없이 앱이 뜨지 않도록 시작을 거부한다")
        void run_opsPropertyInAppContext_fails() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> args = new ArrayList<>(List.of(createAppArgs(database)));
            args.add("--kasl.ops=replay");

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("kasl.ops");
        }

        @Test
        @DisplayName("운영 환경인데 다시 적용 기록 폴더 설정이 없으면 시작을 거부한다")
        void run_productionWithoutReplayDir_fails() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> args = new ArrayList<>(List.of(createAppArgs(database)));
            args.removeIf(arg -> arg.startsWith("--kasl.environment="));
            args.add("--kasl.environment=production");
            args.addAll(createOtherProductionArgs());
            args.add("--kasl.audit.export-dir=" + System.getProperty("java.io.tmpdir"));

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("kasl.replay.dir");
        }

        @Test
        @DisplayName("운영 환경인데 감사 로그 내보내기 폴더 설정이 없으면 시작을 거부한다")
        void run_productionWithoutAuditExportDir_fails() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> args = new ArrayList<>(List.of(createAppArgs(database)));
            args.removeIf(arg -> arg.startsWith("--kasl.environment="));
            args.add("--kasl.environment=production");
            args.addAll(createOtherProductionArgs());
            args.add("--kasl.replay.dir=" + System.getProperty("java.io.tmpdir"));

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("kasl.audit.export-dir");
        }

        @Test
        @DisplayName("앱 컨텍스트에 kasl.mode=migrate 설정이 들어오면 스키마 변경 없이 앱이 뜨지 않도록 시작을 거부한다")
        void run_migrateModeInAppContext_fails() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> args = new ArrayList<>(List.of(createAppArgs(database)));
            args.add("--kasl.mode=migrate");

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("KaslApplication.run");
        }
    }

    @Nested
    @DisplayName("조건 보고 모드 테스트")
    class ConditionsModeTest {

        private List<String> runConditions(String... extraArgs) {
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> args = new ArrayList<>(List.of(createAppArgs(database)));
            args.add("--kasl.mode=conditions");
            args.addAll(List.of(extraArgs));
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            int exitCode = KaslApplication.conditions(TestApplication.class,
                    new PrintStream(bytes, true, StandardCharsets.UTF_8), args.toArray(String[]::new));
            assertThat(exitCode).isZero();
            return bytes.toString(StandardCharsets.UTF_8)
                    .lines()
                    .toList();
        }

        @Test
        @DisplayName("--kasl.mode=conditions는 조건 보고 모드다")
        void resolveMode_conditionsArgument_returnsConditions() {
            // Given
            String[] args = {"--kasl.mode=conditions"};

            // When
            KaslMode mode = KaslApplication.resolveMode(args);

            // Then
            assertThat(mode).isEqualTo(KaslMode.CONDITIONS);
        }

        @Test
        @DisplayName("켜진 모듈, 덮어쓸 수 있는 자리를 채운 빈, kasl 속성의 출처를 한 줄에 JSON 하나로 찍는다")
        void conditions_testApplication_printsJsonLines() {
            // Given
            String siteCodeOrigin = "commandLineArgs";

            // When
            List<String> lines = runConditions();

            // Then
            assertThat(lines).isNotEmpty()
                    .allSatisfy(line -> assertThat(line).startsWith("{\"kind\":"));
            assertThat(lines)
                    .anySatisfy(line -> assertThat(line).startsWith("{\"kind\":\"module\",\"name\":\"kasl-core\""))
                    .anySatisfy(line -> assertThat(line)
                            .isEqualTo("{\"kind\":\"bean\",\"name\":\"java.time.Clock\",\"source\":\"kasl\","
                                    + "\"where\":\"dev.isaacwell.kasl.autoconfigure.KaslCoreAutoConfiguration#clock\"}"))
                    .anySatisfy(line -> assertThat(line).startsWith(
                            "{\"kind\":\"property\",\"name\":\"kasl.site.code\",\"source\":\"site\",\"where\":")
                            .contains(siteCodeOrigin))
                    .anySatisfy(line -> assertThat(line).isEqualTo(
                            "{\"kind\":\"property\",\"name\":\"kasl.migrate.username\",\"source\":\"kasl\",\"where\":\"기본값\"}"));
        }

        @Test
        @DisplayName("속성의 값은 찍지 않는다(비밀 값이 섞인다)")
        void conditions_propertyValues_areNotPrinted() {
            // Given
            String secret = "conditions-secret-value-7a1c";

            // When
            List<String> lines = runConditions("--kasl.security.master-key=" + secret);

            // Then
            assertThat(lines).anySatisfy(line -> assertThat(line).contains("\"kasl.security.master-key\""))
                    .noneSatisfy(line -> assertThat(line).contains(secret));
        }

        @Test
        @DisplayName("KaslApplication을 거치지 않고 kasl.mode=conditions가 들어오면 보고 없이 앱이 뜨지 않도록 시작을 거부한다")
        void run_conditionsModeInAppContext_fails() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> args = new ArrayList<>(List.of(createAppArgs(database)));
            args.add("--kasl.mode=conditions");

            // When & Then
            assertThatThrownBy(() -> new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                    .run(args.toArray(String[]::new))).hasRootCauseInstanceOf(IllegalStateException.class)
                    .rootCause()
                    .hasMessageContaining("kasl.mode=conditions");
        }
    }
}
