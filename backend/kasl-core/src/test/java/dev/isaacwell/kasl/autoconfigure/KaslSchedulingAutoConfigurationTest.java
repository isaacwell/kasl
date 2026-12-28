package dev.isaacwell.kasl.autoconfigure;

import static org.assertj.core.api.Assertions.assertThat;

import org.springframework.scheduling.config.ScheduledTask;
import org.springframework.scheduling.config.CronTask;
import dev.isaacwell.kasl.security.internal.MasterKeyScheduledJobs;
import dev.isaacwell.kasl.audit.internal.AuditScheduledJobs;
import dev.isaacwell.kasl.autoconfigure.internal.OnSchedulingOffInProductionCondition;
import dev.isaacwell.kasl.autoconfigure.internal.SchedulerCloseGuard;
import dev.isaacwell.kasl.auth.internal.AuthScheduledJobs;
import dev.isaacwell.kasl.replay.internal.ReplayScheduledJobs;
import dev.isaacwell.kasl.review.internal.HolidayScheduledJobs;
import dev.isaacwell.kasl.review.internal.ScheduledJobRunRepository;
import dev.isaacwell.kasl.test.AdminTestClient;
import dev.isaacwell.kasl.test.KaslIntegrationTest;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.testapp.TestApplication;
import java.sql.Timestamp;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import net.javacrumbs.shedlock.core.LockProvider;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.ApplicationListener;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.scheduling.support.CronTrigger;

class KaslSchedulingAutoConfigurationTest {

    @Nested
    @DisplayName("예약 작업을 켠 앱 테스트")
    @KaslIntegrationTest(classes = TestApplication.class, properties = "kasl.scheduling.enabled=true")
    class EnabledTest {

        @Autowired
        private ApplicationContext context;

        @Autowired
        private AuditScheduledJobs auditJobs;

        @Autowired
        private AuthScheduledJobs authJobs;

        @Autowired
        private MasterKeyScheduledJobs masterKeyJobs;

        @Autowired
        private HolidayScheduledJobs holidayJobs;

        @Autowired
        private AdminTestClient admins;

        @Autowired
        private Clock clock;

        @Test
        @DisplayName("앱 모드에서는 스케줄러와 코어의 예약 작업, ShedLock 잠금 제공자가 등록된다")
        void scheduling_appMode_registersSchedulerAndJobs() {
            // Given
            Class<?>[] expected = {ScheduledAnnotationBeanPostProcessor.class, AuditScheduledJobs.class,
                    AuthScheduledJobs.class, ReplayScheduledJobs.class, MasterKeyScheduledJobs.class,
                    LockProvider.class};

            // When & Then
            assertThat(expected).allSatisfy(type -> assertThat(context.getBeanNamesForType(type)).hasSize(1));
        }

        @Test
        @DisplayName("앱의 스케줄러는 내릴 때 줄 서 있는 다음 실행을 버린다(닫힌 빈으로 작업이 시작하지 않게)")
        void taskScheduler_appMode_dropsQueuedRunsOnShutdown() {
            // Given
            ThreadPoolTaskScheduler scheduler = context.getBean(ThreadPoolTaskScheduler.class);

            // When
            boolean runsQueuedAfterShutdown = scheduler.getScheduledThreadPoolExecutor()
                    .getExecuteExistingDelayedTasksAfterShutdownPolicy();

            // Then
            assertThat(runsQueuedAfterShutdown).isFalse();
        }

        @Test
        @DisplayName("예약 작업을 실행하면 kasl.shedlock 테이블에 잠금이 기록된다(여러 인스턴스에서 한 번만 실행)")
        void purge_runThroughSchedulerLock_recordsLockRow() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll();

            // When
            auditJobs.purge();

            // Then
            Long locks = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.audit.purge'")
                    .query(Long.class)
                    .single();
            assertThat(locks).isEqualTo(1);
        }

        @Test
        @DisplayName("마스터 키의 다시 잠그기는 매시 27분에 돌고, 실행하면 잠금이 기록된다")
        void rekey_runThroughSchedulerLock_isScheduledHourlyAndRecordsLockRow() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            List<String> crons = context.getBean(ScheduledAnnotationBeanPostProcessor.class)
                    .getScheduledTasks()
                    .stream()
                    .map(ScheduledTask::getTask)
                    .filter(CronTask.class::isInstance)
                    .map(CronTask.class::cast)
                    .filter(task -> task.toString()
                            .contains(MasterKeyScheduledJobs.class.getName()))
                    .map(CronTask::getExpression)
                    .toList();

            // When
            masterKeyJobs.rekey();

            // Then
            Long locks = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.security.rekey'")
                    .query(Long.class)
                    .single();
            assertThat(crons).containsExactly("0 27 * * * *");
            assertThat(locks).isEqualTo(1);
        }

        @Test
        @DisplayName("링크 토큰 정리는 기한이 지난 지 30일이 넘은 토큰만 지우고 잠금을 기록한다")
        void purgeTokens_expiredLongAgo_deletesOnlyOldRowsUnderLock() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            admins.loginAsSuperAdmin();
            JdbcClient superuser = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            Timestamp now = Timestamp.from(clock.instant());
            superuser
                    .sql("""
                            INSERT INTO kasl.admin_token (admin_user_id, kind, token_hash, expires_at, used_at, created_at,
                                    updated_at, version)
                            SELECT id, 'RESET', decode(hash, 'hex'), :now::timestamptz - age, used, :now::timestamptz, :now::timestamptz, 0
                            FROM (SELECT id FROM kasl.admin_user LIMIT 1) owner,
                                 (VALUES ('01', interval '31 days', NULL::timestamptz),
                                         ('02', interval '31 days', :now::timestamptz - interval '31 days'),
                                         ('03', interval '29 days', NULL),
                                         ('04', interval '-10 minutes', NULL)) AS token (hash, age, used)
                            """)
                    .param("now", now)
                    .update();

            // When
            authJobs.purgeTokens();

            // Then
            assertThat(superuser.sql("""
                    SELECT encode(token_hash, 'hex') FROM kasl.admin_token WHERE length(token_hash) = 1 ORDER BY 1
                    """)
                    .query(String.class)
                    .list()).containsExactly("03", "04");
            assertThat(superuser.sql("SELECT count(*) FROM kasl.shedlock WHERE name = 'kasl.auth.token.purge'")
                    .query(Long.class)
                    .single()).isEqualTo(1);
        }

        @Test
        @DisplayName("법정 공휴일 넣기는 잠금 아래에서 돌아 휴일 표를 채우고 잠금을 기록한다")
        void syncPublicHolidays_runThroughSchedulerLock_insertsRowsUnderLock() {
            // Given: 앱 시작 때 이미 한 번 돌았으므로 잠금 행은 남기고(잠금 제공자가 행이 있다고 기억한다) 기한만 지나게 한다
            KaslPostgres.shared()
                    .database()
                    .truncateAll("kasl.shedlock");
            JdbcClient superuser = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            superuser.sql("UPDATE kasl.shedlock SET lock_until = timezone('utc', now()) - interval '1 minute'")
                    .update();

            // When
            holidayJobs.syncPublicHolidays();

            // Then
            assertThat(List.of(superuser.sql("SELECT count(*) FROM kasl.site_holiday")
                    .query(Long.class)
                    .single() > 0,
                    superuser.sql("""
                            SELECT count(*) FROM kasl.shedlock
                            WHERE name = 'kasl.review.holiday-sync' AND lock_until > timezone('utc', now())
                            """)
                            .query(Long.class)
                            .single() == 1))
                    .containsExactly(true, true);
        }

        @Test
        @DisplayName("다른 인스턴스가 법정 공휴일 넣기의 잠금을 쥐고 있으면 넣지 않는다(중복 실행 방지)")
        void syncPublicHolidays_lockHeldElsewhere_insertsNothing() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll("kasl.shedlock");
            JdbcClient superuser = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            superuser.sql("""
                    INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                    VALUES ('kasl.review.holiday-sync', timezone('utc', now()) + interval '10 minutes',
                            timezone('utc', now()), 'other-instance')
                    ON CONFLICT (name) DO UPDATE SET lock_until = excluded.lock_until, locked_by = excluded.locked_by
                    """)
                    .update();

            // When
            holidayJobs.syncPublicHolidays();

            // Then
            assertThat(superuser.sql("SELECT count(*) FROM kasl.site_holiday")
                    .query(Long.class)
                    .single()).isZero();
        }

        @Test
        @DisplayName("다른 인스턴스가 잠금을 쥐고 있으면 예약 작업의 본문을 실행하지 않는다")
        void sealAndExport_lockHeldElsewhere_skipsExecution() {
            // Given
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            JdbcClient superuser = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());
            superuser.sql("""
                    INSERT INTO kasl_audit.audit_log (actor_type, channel, action)
                    VALUES ('SYSTEM', 'SYSTEM', 'test.action')
                    """)
                    .update();
            superuser.sql("""
                    INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                    VALUES ('kasl.audit.seal', timezone('utc', now()) + interval '10 minutes',
                            timezone('utc', now()), 'other-instance')
                    """)
                    .update();

            // When
            auditJobs.sealAndExport();

            // Then
            Long seals = superuser.sql("SELECT count(*) FROM kasl_audit.audit_seal")
                    .query(Long.class)
                    .single();
            assertThat(seals).isZero();
        }
    }

    @Nested
    @DisplayName("스케줄러의 종료 순서")
    class ShutdownTest {

        /** KASL의 설정을 받은 스케줄러. 컨텍스트를 닫는 알림은 SchedulerCloseGuard와 스케줄러가 차례로 받는다 */
        private static ThreadPoolTaskScheduler createScheduler(GenericApplicationContext owner,
                List<ApplicationListener<ContextClosedEvent>> listeners) {
            SchedulerCloseGuard guard = new SchedulerCloseGuard(List::of);
            guard.setApplicationContext(owner);
            ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
            guard.customize(scheduler);
            scheduler.setApplicationContext(owner);
            scheduler.initialize();
            listeners.add(guard);
            listeners.add(scheduler);
            return scheduler;
        }

        @Test
        @DisplayName("컨텍스트를 닫기 시작하면 예약해 둔 다음 실행이 시작하지 않고 스케줄러가 바로 끝난다")
        void contextClosed_queuedCronRun_neverStarts() throws InterruptedException {
            // Given: 하루 한 번 도는 작업이 다음 실행을 기다린다
            GenericApplicationContext owner = new GenericApplicationContext();
            List<ApplicationListener<ContextClosedEvent>> listeners = new ArrayList<>();
            ThreadPoolTaskScheduler scheduler = createScheduler(owner, listeners);
            AtomicInteger runs = new AtomicInteger();
            ScheduledFuture<?> next = Objects.requireNonNull(
                    scheduler.schedule(runs::incrementAndGet, new CronTrigger("0 0 0 * * *")));

            // When: 컨텍스트를 닫기 시작한다(빈을 닫기 전에 오는 알림)
            listeners.forEach(listener -> listener.onApplicationEvent(new ContextClosedEvent(owner)));

            // Then: 줄 선 실행을 버려 스케줄러가 곧 끝난다. 기본값이면 다음 실행(자정)까지 끝나지 않는다
            assertThat(scheduler.getScheduledThreadPoolExecutor()
                    .awaitTermination(10, TimeUnit.SECONDS)).isTrue();
            assertThat(runs).hasValue(0);
            assertThat(next.isCancelled()).isTrue();
        }

        @Test
        @DisplayName("멈춰 둔 컨텍스트에서 시작을 기다리던 실행은 컨텍스트를 닫을 때 풀려나도 돌지 않는다")
        void contextClosed_runWaitingInPausedScheduler_isSkipped() throws InterruptedException {
            // Given: 테스트 컨텍스트 캐시처럼 스케줄러를 멈춰 두었고, 실행 하나가 일꾼 스레드에서 시작을 기다린다
            GenericApplicationContext owner = new GenericApplicationContext();
            List<ApplicationListener<ContextClosedEvent>> listeners = new ArrayList<>();
            ThreadPoolTaskScheduler scheduler = createScheduler(owner, listeners);
            scheduler.stop();
            AtomicInteger runs = new AtomicInteger();
            var _ = scheduler.submit(runs::incrementAndGet);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
            while (scheduler.getScheduledThreadPoolExecutor()
                    .getActiveCount() == 0 && System.nanoTime() < deadline) {
                Thread.onSpinWait();
            }

            // When: 컨텍스트를 닫는다(알림 → 빈 닫기에서 스케줄러를 닫으며 기다리던 실행이 풀려난다)
            listeners.forEach(listener -> listener.onApplicationEvent(new ContextClosedEvent(owner)));
            scheduler.destroy();

            // Then
            assertThat(scheduler.getScheduledThreadPoolExecutor()
                    .awaitTermination(10, TimeUnit.SECONDS)).isTrue();
            assertThat(runs).hasValue(0);
        }

        @Test
        @DisplayName("다른 컨텍스트가 닫혀도 실행은 그대로 돌고, 앱의 작업 장식을 거친다")
        void otherContextClosed_runsWithAppDecorators() throws Exception {
            // Given
            GenericApplicationContext owner = new GenericApplicationContext();
            AtomicInteger decorated = new AtomicInteger();
            SchedulerCloseGuard guard = new SchedulerCloseGuard(() -> List.of(task -> {
                decorated.incrementAndGet();
                return task;
            }));
            guard.setApplicationContext(owner);
            ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
            guard.customize(scheduler);
            scheduler.initialize();
            AtomicInteger runs = new AtomicInteger();

            // When
            guard.onApplicationEvent(new ContextClosedEvent(new GenericApplicationContext()));
            scheduler.submit(runs::incrementAndGet)
                    .get(10, TimeUnit.SECONDS);
            scheduler.destroy();

            // Then
            assertThat(List.of(runs.get(), decorated.get())).containsExactly(1, 1);
        }
    }

    @Nested
    @DisplayName("예약 작업을 끈 앱 테스트")
    @KaslIntegrationTest(classes = TestApplication.class)
    class DisabledTest {

        @Autowired
        private ApplicationContext context;

        @Test
        @DisplayName("통합 테스트의 기본 설정에서는 실제 시각에 따라 작업이 끼어들지 않게 스케줄러가 꺼져 있다")
        void scheduling_testDefaults_registersNoScheduler() {
            // Given
            Class<?> type = ScheduledAnnotationBeanPostProcessor.class;

            // When
            String[] names = context.getBeanNamesForType(type);

            // Then
            assertThat(names).isEmpty();
        }

        @Test
        @DisplayName("개발 환경에서는 예약 작업을 꺼도 멈췄다는 점검 알림을 두지 않는다")
        void scheduling_developmentOff_registersNoAlert() {
            // Given
            String name = "schedulingStoppedAlertProvider";

            // When
            boolean registered = context.containsBean(name);

            // Then
            assertThat(registered).isFalse();
        }
    }

    @Nested
    @DisplayName("운영 환경에서 끈 것을 드러내는 조건 테스트")
    class SchedulingOffInProductionTest {

        @Configuration(proxyBeanMethods = false)
        @Conditional(OnSchedulingOffInProductionCondition.class)
        static class MarkedConfiguration {
        }

        private static Class<?> marked() {
            return MarkedConfiguration.class;
        }

        @Test
        @DisplayName("운영 환경(기본값)의 웹 앱이 예약 작업을 끄면 켜진다")
        void condition_productionWebAppOff_matches() {
            // Given
            WebApplicationContextRunner runner = new WebApplicationContextRunner()
                    .withUserConfiguration(marked())
                    .withPropertyValues("kasl.scheduling.enabled=false");

            // When & Then
            runner.run(context -> assertThat(context).hasSingleBean(marked()));
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {"kasl.scheduling.enabled=true", "kasl.environment=development", "kasl.ops=replay",
                "kasl.mode=conditions"})
        @DisplayName("예약 작업을 켰거나, 개발 환경이거나, 앱 모드가 아니면 켜지지 않는다")
        void condition_otherwise_doesNotMatch(String property) {
            // Given
            WebApplicationContextRunner runner = new WebApplicationContextRunner()
                    .withUserConfiguration(marked())
                    .withPropertyValues("kasl.scheduling.enabled=false", property);

            // When & Then
            runner.run(context -> assertThat(context).doesNotHaveBean(marked()));
        }

        @Test
        @DisplayName("설정을 적지 않으면(기본은 켬) 켜지지 않는다")
        void condition_schedulingDefault_doesNotMatch() {
            // Given
            WebApplicationContextRunner runner = new WebApplicationContextRunner().withUserConfiguration(marked());

            // When & Then
            runner.run(context -> assertThat(context).doesNotHaveBean(marked()));
        }

        @Test
        @DisplayName("웹 앱이 아니면 켜지지 않는다")
        void condition_notWebApp_doesNotMatch() {
            // Given
            ApplicationContextRunner runner = new ApplicationContextRunner().withUserConfiguration(marked())
                    .withPropertyValues("kasl.scheduling.enabled=false");

            // When & Then
            runner.run(context -> assertThat(context).doesNotHaveBean(marked()));
        }
    }

    @Nested
    @DisplayName("최근 실행 확인 테스트")
    @KaslIntegrationTest(classes = TestApplication.class)
    class ScheduledJobRunTest {

        @Autowired
        private JdbcClient jdbcClient;

        /** 잠금 줄을 하나만 남긴다. */
        private void createLock(String name, int minutesAgo) {
            KaslPostgres.shared()
                    .database()
                    .truncateAll();
            JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource())
                    .sql("""
                            INSERT INTO kasl.shedlock (name, lock_until, locked_at, locked_by)
                            VALUES (:name, timezone('utc', now()), timezone('utc', now()) - make_interval(mins => :minutes),
                                    'other-instance')
                            """)
                    .param("name", name)
                    .param("minutes", minutesAgo)
                    .update();
        }

        @ParameterizedTest(name = "{0}, {1}분 전 → {2}")
        @CsvSource({
                "kasl.publishing.scheduled-publish, 14, false",
                "kasl.publishing.scheduled-publish, 16, true",
                "kasl.audit.seal-verify, 0, true"})
        @DisplayName("15분 안에 돈 작업이 있으면 멈추지 않은 것이고, 관리자가 화면에서 누르는 봉인 검증의 잠금은 세지 않는다")
        void stopped_byLastLock(String name, int minutesAgo, boolean expected) {
            // Given
            createLock(name, minutesAgo);

            // When
            boolean stopped = new ScheduledJobRunRepository(jdbcClient).stopped();

            // Then
            assertThat(stopped).isEqualTo(expected);
        }
    }
}
