package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.db.internal.NewerSchema;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.Banner;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;

/** 새 버전이 스키마를 변경한 뒤 이전 버전의 앱이 다시 시작하는 경우. 이 테스트의 앱이 이전 버전이고, 새 버전의 변경은 이력의 행과 테이블로 만든다. */
class PreviousAppStartTest {

    private static final String UNDECLARED = "보관 성격을 선언하지 않은 테이블이 있습니다";

    @TempDir
    static Path appTempDir;

    private static KaslTestDatabase createMigratedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        return database;
    }

    private static void execute(KaslTestDatabase database, String sql) {
        JdbcClient.create(database.migratorDataSource())
                .sql(sql)
                .update();
    }

    /** 이력 테이블에 적용한 변경 하나를 추가한다. */
    private static void addHistory(KaslTestDatabase database, String historyTable, String version, boolean success) {
        JdbcClient.create(database.migratorDataSource())
                .sql("""
                        INSERT INTO %s (installed_rank, version, description, type, script, checksum, installed_by,
                            execution_time, success)
                        SELECT max(installed_rank) + 1, :version, 'future', 'SQL', 'V' || :version || '__future.sql', 1,
                            current_user, 1, :success FROM %1$s
                        """.formatted(historyTable))
                .param("version", version)
                .param("success", success)
                .update();
    }

    private static ConfigurableApplicationContext startApp(KaslTestDatabase database) {
        List<String> args = new ArrayList<>(database.commandLineArgs(appTempDir));
        args.add("--kasl.ops-alert.recipients=ops@example.org");
        args.add("--kasl.scheduling.enabled=false");
        return new SpringApplicationBuilder(TestApplication.class).bannerMode(Banner.Mode.OFF)
                .run(args.toArray(String[]::new));
    }

    @Nested
    @DisplayName("앱 시작 테스트")
    class StartTest {

        @Test
        @DisplayName("사이트의 이력에 새 버전이 있으면 선언 없는 사이트 테이블이 있어도 시작하고, 다시 시작해도 하루에 한 번만 운영 알림을 보낸다")
        void start_newerSiteHistory_startsAndAlertsOnce() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            execute(database, "CREATE TABLE site.future_note (id bigint)");
            addHistory(database, "site.flyway_schema_history", "999", true);

            // When
            startApp(database).close();
            startApp(database).close();

            // Then
            List<@Nullable String> alerts = JdbcClient.create(database.superuserDataSource())
                    .sql("SELECT body FROM kasl.mail_outbox WHERE kind = 'ops.newer-schema'")
                    .query(String.class)
                    .list();
            assertThat(alerts).singleElement()
                    .asString()
                    .contains("site.future_note", "새 버전을 다시 배포");
        }

        @Test
        @DisplayName("이력이 이 앱과 같으면 선언 없는 테이블이 있을 때 지금처럼 시작하지 않는다")
        void start_sameHistory_throws() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            execute(database, "CREATE TABLE site.future_note (id bigint)");

            // When & Then
            assertThatThrownBy(() -> startApp(database)).hasStackTraceContaining(UNDECLARED)
                    .hasStackTraceContaining("site.future_note");
        }

        @Test
        @DisplayName("코어의 이력에만 새 버전이 있으면 선언 없는 사이트 테이블은 그대로 시작을 중단한다")
        void start_newerCoreHistoryOnly_siteTableThrows() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            execute(database, "CREATE TABLE site.future_note (id bigint)");
            addHistory(database, "kasl.schema_history", "999", true);

            // When & Then
            assertThatThrownBy(() -> startApp(database)).hasStackTraceContaining(UNDECLARED);
        }
    }

    @Nested
    @DisplayName("NewerSchema.find 테스트")
    class FindTest {

        @Test
        @DisplayName("코어의 새 버전은 KASL의 세 스키마만 가리키고, app 계정으로 읽는다")
        void find_newerCore_returnsKaslSchemas() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            addHistory(database, "kasl.schema_history", "999", true);

            // When
            List<NewerSchema.Stage> stages = NewerSchema.find(JdbcClient.create(database.appDataSource()), List.of());

            // Then
            assertThat(stages).containsExactly(new NewerSchema.Stage("kasl.schema_history", List.of("999"),
                    Set.of("kasl", "kasl_audit", "kasl_retained")));
        }

        @Test
        @DisplayName("실패한 새 버전, 이 앱에 없는 작은 버전, 등록되지 않은 모듈의 이력은 새 버전으로 보지 않는다")
        void find_failedOlderOrUnknownModule_empty() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            addHistory(database, "site.flyway_schema_history", "999", false);
            addHistory(database, "site.flyway_schema_history", "1.5", true);
            execute(database, "CREATE TABLE kasl.schema_history_removed (LIKE kasl.schema_history INCLUDING ALL)");
            execute(database, "INSERT INTO kasl.schema_history_removed SELECT * FROM kasl.schema_history");

            // When
            List<NewerSchema.Stage> stages = NewerSchema.find(JdbcClient.create(database.appDataSource()), List.of());

            // Then
            assertThat(stages).isEmpty();
        }
    }
}
