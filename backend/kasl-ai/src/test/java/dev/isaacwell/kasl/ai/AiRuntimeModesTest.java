package dev.isaacwell.kasl.ai;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.ai.internal.AiJobs;
import dev.isaacwell.kasl.ai.testapp.AiTestApplication;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.config.CronTask;
import org.springframework.scheduling.config.ScheduledTask;

/**
 * AI 모듈을 켠 앱의 실행 모드: 스키마 변경({@code --kasl.mode=migrate}), 서버 명령({@code --kasl.ops}), 예약 작업 등록(cron과 ShedLock).
 */
class AiRuntimeModesTest {

    private static String queryString(KaslTestDatabase database, String sql) {
        return JdbcClient.create(database.superuserDataSource())
                .sql(sql)
                .query((result, rowNumber) -> String.valueOf(result.getObject(1)))
                .single();
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        private String[] createMigrateArgs(KaslTestDatabase database, String... extra) {
            List<String> args = new ArrayList<>(List.of("--kasl.mode=migrate", "--spring.datasource.url=" + database
                    .jdbcUrl(), "--kasl.site.code=" + database.name(), "--kasl.migrate.password="
                            + database
                                    .migratorPassword()));
            args.addAll(List.of(extra));
            return args.toArray(String[]::new);
        }

        private KaslTestDatabase createBootstrappedDatabase() {
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();
            database.bootstrap();
            return database;
        }

        @Test
        @DisplayName("migrate 모드가 AI 모듈의 테이블과 이력 테이블을 만든다")
        void migrate_aiModuleOnClasspath_createsAiTables() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            KaslApplication.migrate(createMigrateArgs(database));

            // Then
            String created = queryString(database, """
                    SELECT (to_regclass('kasl.ai_usage') IS NOT NULL)::text || ','
                        || (to_regclass('kasl.ai_assist') IS NOT NULL)::text || ','
                        || (to_regclass('kasl.ai_action_nonce') IS NOT NULL)::text || ','
                        || (to_regclass('kasl.schema_history_ai') IS NOT NULL)::text
                    """);
            assertThat(created).isEqualTo("true,true,true,true");
        }

        @Test
        @DisplayName("migrate 모드는 AI 설정이 틀려도 돈다(API 키 같은 앱의 비밀 값 없이, AI 모듈의 빈을 만들지 않는다)")
        void migrate_withIncompleteAiSettings_returnsZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            // 앱 모드라면 시작을 막는 값이다(anthropic 공급자 모듈도 그 키도 없다).
            String[] args = createMigrateArgs(database, "--kasl.ai.enabled=true", "--kasl.ai.provider=anthropic");

            // When
            int exitCode = KaslApplication.migrate(args);

            // Then
            assertThat(exitCode).isZero();
        }
    }

    @Nested
    @DisplayName("ops 테스트")
    class OpsTest {

        /** 앱을 직접 띄우는 서버 명령의 업로드 폴더와 내장 Tomcat 작업 폴더(KaslTestDatabase.commandLineArgs, 임시 폴더 검사). */
        @TempDir
        Path opsTempDir;

        @Test
        @DisplayName("AI 모듈을 켠 앱이 서버 명령 모드(웹 서버 없음)로 떠서 명령을 실행한다")
        void ops_listCommandsWithAiModule_returnsOk() {
            // Given
            List<String> args = new ArrayList<>();
            args.add("--kasl.ops=list-commands");
            args.addAll(KaslPostgres.shared()
                    .database().commandLineArgs(opsTempDir));

            // When
            int exitCode = KaslApplication.ops(AiTestApplication.class, args.toArray(String[]::new));

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }
    }

    @Nested
    @DisplayName("예약 작업 등록 테스트")
    @KaslIntegrationTest(classes = AiTestApplication.class, properties = "kasl.scheduling.enabled=true")
    class SchedulingTest {

        @Autowired
        private ScheduledAnnotationBeanPostProcessor scheduler;

        @Autowired
        private AiJobs jobs;

        private List<String> aiCronTasks() {
            List<String> tasks = new ArrayList<>();
            for (ScheduledTask task : scheduler.getScheduledTasks()) {
                if (task.getTask() instanceof CronTask cron && cron.toString()
                        .contains(AiJobs.class.getName())) {
                    String name = cron.toString();
                    tasks.add(name.substring(name.lastIndexOf('.') + 1) + " " + cron.getExpression());
                }
            }
            return tasks;
        }

        @Test
        @DisplayName("스케줄러를 켠 앱에는 AI 모듈의 예약 작업 셋이 정해진 시각으로 등록된다(확인 카드 번호의 정리 포함)")
        void scheduling_enabled_registersAiCronTasks() {
            // Given
            String[] expected = {"runCloseStale 0 7/10 * * * *", "runPurgeUsage 0 40 4 * * *",
                    "runPurgeActionNonces 0 17/30 * * * *"};

            // When
            List<String> tasks = aiCronTasks();

            // Then
            assertThat(tasks).containsExactlyInAnyOrder(expected);
        }

        @Test
        @DisplayName("AI 모듈의 예약 작업을 실행하면 kasl.shedlock에 잠금이 기록된다(여러 인스턴스에서 한 번만 실행)")
        void runPurgeUsage_runThroughSchedulerLock_recordsLockRow() {
            // Given
            JdbcClient superuser = AiFixtures.superuser();
            superuser.sql("DELETE FROM kasl.shedlock WHERE name = 'kasl.ai.usage.purge'")
                    .update();

            // When
            jobs.runPurgeUsage();

            // Then
            String locks = queryString(KaslPostgres.shared()
                    .database(), "SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.ai.usage.purge'");
            assertThat(locks).isEqualTo("1");
        }

        @Test
        @DisplayName("확인 카드 번호의 정리도 kasl.shedlock의 잠금을 거쳐 실행된다")
        void runPurgeActionNonces_runThroughSchedulerLock_recordsLockRow() {
            // Given
            JdbcClient superuser = AiFixtures.superuser();
            superuser.sql("DELETE FROM kasl.shedlock WHERE name = 'kasl.ai.action-nonce.purge'")
                    .update();

            // When
            jobs.runPurgeActionNonces();

            // Then
            String locks = queryString(KaslPostgres.shared()
                    .database(), "SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.ai.action-nonce.purge'");
            assertThat(locks).isEqualTo("1");
        }

        @Test
        @DisplayName("다른 인스턴스가 잠금을 쥐고 있으면 AI 모듈의 예약 작업은 본문을 실행하지 않는다")
        void runCloseStale_lockHeldElsewhere_skipsExecution() {
            // Given
            JdbcClient superuser = AiFixtures.superuser();
            superuser.sql("DELETE FROM kasl.ai_usage")
                    .update();
            // 이 테스트는 실제 스케줄러가 켜져 있어 시계를 옮기지 않는다: 닫힐 대상이 되게 시작 시각을 먼 과거로 넣는다.
            superuser
                    .sql("""
                            INSERT INTO kasl.ai_usage (started_at, task, prompt_version, provider, model, status)
                            VALUES (timestamptz '2020-01-01 00:00:00+00', 'summarize', '1', 'scripted', 'test-model', 'PENDING')
                            """)
                    .update();
            superuser.sql("""
                    INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                    VALUES ('kasl.ai.usage.close-stale', timezone('utc', now()) + interval '10 minutes',
                            timezone('utc', now()), 'other-instance')
                    ON CONFLICT (name) DO UPDATE SET lock_until = EXCLUDED.lock_until, locked_by = EXCLUDED.locked_by
                    """)
                    .update();

            // When
            jobs.runCloseStale();

            // Then
            assertThat(AiFixtures.usageRows("status")).isEqualTo("PENDING");
        }
    }
}
