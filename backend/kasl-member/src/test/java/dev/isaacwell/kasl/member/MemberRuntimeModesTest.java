package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.member.internal.MemberJobs;
import dev.isaacwell.kasl.member.internal.MemberScheduledSuspensions;
import dev.isaacwell.kasl.member.testapp.MemberTestApplication;
import dev.isaacwell.kasl.moderation.internal.ReportJobs;
import dev.isaacwell.kasl.ops.OpsExitCode;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.CapturedMails;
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
 * 회원 모듈을 켠 앱의 실행 모드: 스키마 변경({@code --kasl.mode=migrate}), 서버 명령({@code --kasl.ops}), 예약 작업 등록(cron과 ShedLock). 코어의 모드
 * 테스트와 같은 방식으로 실제 인자를 준다.
 */
class MemberRuntimeModesTest {

    private static String queryString(KaslTestDatabase database, String sql) {
        return JdbcClient.create(database.superuserDataSource())
                .sql(sql)
                .query((result, rowNumber) -> String.valueOf(result.getObject(1)))
                .single();
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        private KaslTestDatabase createBootstrappedDatabase() {
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();
            database.bootstrap();
            return database;
        }

        private String[] createMigrateArgs(KaslTestDatabase database) {
            return new String[]{"--kasl.mode=migrate", "--spring.datasource.url=" + database.jdbcUrl(),
                    "--kasl.site.code=" + database.name(), "--kasl.migrate.password=" + database.migratorPassword()};
        }

        @Test
        @DisplayName("회원 모듈이 클래스패스에 있는 앱의 migrate 모드가 종료 코드 0으로 끝난다")
        void migrate_memberModuleOnClasspath_returnsZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            int exitCode = KaslApplication.migrate(createMigrateArgs(database));

            // Then
            assertThat(exitCode).isZero();
        }

        @Test
        @DisplayName("migrate 모드가 회원 모듈의 테이블과 이력 테이블을 만든다")
        void migrate_memberModuleOnClasspath_createsMemberTables() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            KaslApplication.migrate(createMigrateArgs(database));

            // Then
            String created = queryString(database, """
                    SELECT (to_regclass('kasl.member') IS NOT NULL)::text || ','
                        || (to_regclass('kasl.schema_history_member') IS NOT NULL)::text
                    """);
            assertThat(created).isEqualTo("true,true");
        }

        @Test
        @DisplayName("migrate 모드는 회원 모듈의 설정이 틀려도 돈다(회원 모듈의 빈을 만들지 않는다)")
        void migrate_withInvalidMemberSetting_stillReturnsZero() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            List<String> args = new ArrayList<>(List.of(createMigrateArgs(database)));
            // 앱 모드라면 시작을 막는 값이다. 스키마 변경만 담은 컨텍스트는 회원 모듈의 빈을 만들지 않으므로 영향이 없다.
            args.add("--kasl.member.identity.store=CI");

            // When
            int exitCode = KaslApplication.migrate(args.toArray(String[]::new));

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

        private String[] createArgs(String command) {
            List<String> args = new ArrayList<>();
            args.add("--kasl.ops=" + command);
            args.addAll(KaslPostgres.shared()
                    .database().commandLineArgs(opsTempDir));
            return args.toArray(String[]::new);
        }

        @Test
        @DisplayName("회원 모듈을 켠 앱이 서버 명령 모드(웹 서버 없음)로 떠서 명령을 실행한다")
        void ops_listCommandsWithMemberModule_returnsOk() {
            // Given
            String[] args = createArgs("list-commands");

            // When
            int exitCode = KaslApplication.ops(MemberTestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }
    }

    @Nested
    @DisplayName("예약 작업 등록 테스트")
    @KaslIntegrationTest(classes = MemberTestApplication.class, properties = "kasl.scheduling.enabled=true")
    class SchedulingTest {

        @Autowired
        private ScheduledAnnotationBeanPostProcessor scheduler;

        @Autowired
        private MemberJobs jobs;

        @Autowired
        private ReportJobs reportJobs;

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private CapturedMails mails;

        private List<String> memberCronTasks() {
            List<String> tasks = new ArrayList<>();
            for (ScheduledTask task : scheduler.getScheduledTasks()) {
                if (task.getTask() instanceof CronTask cron && (cron.toString()
                        .contains(MemberJobs.class.getName())
                        || cron.toString()
                                .contains(MemberScheduledSuspensions.class.getName())
                        || cron.toString()
                                .contains(ReportJobs.class.getName()))) {
                    String name = cron.toString();
                    tasks.add(name.substring(name.lastIndexOf('.') + 1) + " " + cron.getExpression());
                }
            }
            return tasks;
        }

        @Test
        @DisplayName("스케줄러를 켠 앱에는 회원 모듈의 예약 작업 일곱과 예약 정지, 신고 모듈(kasl-moderation)의 정리 작업과 즉시 숨김 알림, 기관 요청의 매시 작업, 잠가 둔 삭제의 매일 점검이 정해진 시각으로 등록된다")
        void scheduling_enabled_registersMemberCronTasks() {
            // Given
            String[] expected = {"runPurgeExpired 0 17 * * * *", "runPurgeUnprocessedApprovals 0 20 3 * * *",
                    "runProcessDormant 0 30 3 * * *", "runPurgeWithdrawnContent 0 10 4 * * *",
                    "runPurge 0 40 * * * *", "runFinishMissedDeletions 0 50 4 * * *",
                    "runSendResetNotices 0 */5 * * * *", "runSendGuardianNotices 0 */5 * * * *",
                    "runPurgeGuardianRequired 0 50 * * * *", "runApply 0 7 * * * *",
                    "runLegalRequests 0 45 * * * *", "sendAutoBlockAlerts 40 */5 * * * *"};

            // When
            List<String> tasks = memberCronTasks();

            // Then
            assertThat(tasks).containsExactlyInAnyOrder(expected);
        }

        @Test
        @DisplayName("회원 모듈의 예약 작업을 실행하면 kasl.shedlock에 잠금이 기록된다(여러 인스턴스에서 한 번만 실행)")
        void runPurgeWithdrawnContent_runThroughSchedulerLock_recordsLockRow() {
            // Given
            MemberFixtures.cleanUp(mails, admins);

            // When
            jobs.runPurgeWithdrawnContent();

            // Then
            String locks = queryString(KaslPostgres.shared()
                    .database(), "SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.member.content.purge'");
            assertThat(locks).isEqualTo("1");
        }

        /** 처리한 지 오래된 신고 하나를 IP 해시와 함께 넣는다(이 테스트는 실제 스케줄러가 켜져 있어 시계를 옮기지 않는다). */
        private static void insertOldHandledReport(JdbcClient superuser) {
            superuser.sql("""
                    INSERT INTO kasl.report (target_type, target_id, reason, reporter_ip_hash, status,
                                                    handled_at, created_at)
                    VALUES ('member-note', 1, 'SPAM', repeat('a', 64), 'DISMISSED', timestamptz '2025-06-01',
                            timestamptz '2025-06-01')
                    """)
                    .update();
        }

        private static Long reportsWithIpHash(JdbcClient superuser) {
            return superuser.sql("SELECT count(*) FROM kasl.report WHERE reporter_ip_hash IS NOT NULL")
                    .query(Long.class)
                    .single();
        }

        @Test
        @DisplayName("매시 도는 신고 정리 작업을 실행하면 신고인 IP 해시가 비워지고 kasl.shedlock에 잠금이 기록된다")
        void runPurgeReports_runThroughSchedulerLock_clearsAndRecordsLockRow() {
            // Given
            MemberFixtures.cleanUp(mails, admins);
            JdbcClient superuser = MemberFixtures.superuser();
            insertOldHandledReport(superuser);

            // When
            reportJobs.runPurge();

            // Then
            String locks = queryString(KaslPostgres.shared()
                    .database(), "SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.report.purge'");
            assertThat(locks + " " + reportsWithIpHash(superuser)).isEqualTo("1 0");
        }

        @Test
        @DisplayName("다른 인스턴스가 잠금을 쥐고 있으면 신고 정리 예약 작업은 본문을 실행하지 않는다")
        void runPurgeReports_lockHeldElsewhere_skipsExecution() {
            // Given
            MemberFixtures.cleanUp(mails, admins);
            JdbcClient superuser = MemberFixtures.superuser();
            insertOldHandledReport(superuser);
            superuser.sql("""
                    INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                    VALUES ('kasl.report.purge', timezone('utc', now()) + interval '10 minutes',
                            timezone('utc', now()), 'other-instance')
                    """)
                    .update();

            // When
            reportJobs.runPurge();

            // Then
            assertThat(reportsWithIpHash(superuser)).isEqualTo(1);
        }

        @Test
        @DisplayName("다른 인스턴스가 잠금을 쥐고 있으면 회원 모듈의 예약 작업은 본문을 실행하지 않는다")
        void runPurgeExpired_lockHeldElsewhere_skipsExecution() {
            // Given
            MemberFixtures.cleanUp(mails, admins);
            MemberFixtures.requestSignupCode(admins.newBrowser(), mails, MemberFixtures.email("lockheld"));
            JdbcClient superuser = MemberFixtures.superuser();
            // 정리 대상이 되게 코드의 기한을 지난 시각으로 옮긴다(이 테스트는 실제 스케줄러가 켜져 있어 시계를 옮기지 않는다).
            superuser.sql("UPDATE kasl.member_email_code SET expires_at = now() - interval '1 hour'")
                    .update();
            superuser.sql("""
                    INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                    VALUES ('kasl.member.expired.purge', timezone('utc', now()) + interval '10 minutes',
                            timezone('utc', now()), 'other-instance')
                    """)
                    .update();

            // When
            jobs.runPurgeExpired();

            // Then
            Long remaining = superuser.sql("SELECT count(*) FROM kasl.member_email_code")
                    .query(Long.class)
                    .single();
            assertThat(remaining).isEqualTo(1);
        }
    }
}
