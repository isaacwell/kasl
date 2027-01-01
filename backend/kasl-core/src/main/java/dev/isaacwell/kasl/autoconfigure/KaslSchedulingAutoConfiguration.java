package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.access.internal.AccessScheduledJobs;
import dev.isaacwell.kasl.access.internal.AllowOnlyAlerts;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.KrIpListAlerts;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarkScheduledJobs;
import dev.isaacwell.kasl.accessibility.internal.AccessibilityMarks;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditExporter;
import dev.isaacwell.kasl.audit.internal.AuditScheduledJobs;
import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.SealChecks;
import dev.isaacwell.kasl.auth.internal.AdminLoginIps;
import dev.isaacwell.kasl.auth.internal.AdminTokens;
import dev.isaacwell.kasl.auth.internal.AuthScheduledJobs;
import dev.isaacwell.kasl.autoconfigure.internal.OnAppModeCondition;
import dev.isaacwell.kasl.autoconfigure.internal.SchedulerCloseGuard;
import dev.isaacwell.kasl.db.KaslSchema;
import dev.isaacwell.kasl.files.FileQuarantine;
import dev.isaacwell.kasl.files.FileStore;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.files.internal.FileConsistency;
import dev.isaacwell.kasl.files.internal.FilePurgeAlerts;
import dev.isaacwell.kasl.files.internal.FilePurgeJobs;
import dev.isaacwell.kasl.files.internal.FileScheduledJobs;
import dev.isaacwell.kasl.files.internal.OgImageJobs;
import dev.isaacwell.kasl.files.internal.UploadBlockAlerts;
import dev.isaacwell.kasl.forms.FormReplies;
import dev.isaacwell.kasl.forms.internal.FormSubmissionService;
import dev.isaacwell.kasl.forms.internal.FormPurgeAlerts;
import dev.isaacwell.kasl.forms.internal.FormScheduledJobs;
import dev.isaacwell.kasl.inbound.internal.InboundEventRepository;
import dev.isaacwell.kasl.inbound.internal.InboundFailureAlerts;
import dev.isaacwell.kasl.inbound.internal.InboundScheduledJobs;
import dev.isaacwell.kasl.intrusion.internal.IntrusionIncidents;
import dev.isaacwell.kasl.intrusion.internal.IntrusionScheduledJobs;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.mail.internal.MailScheduledJobs;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.internal.PolicyScheduledJobs;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.privacy.PrivacyRequests;
import dev.isaacwell.kasl.privacy.ProvisionLedger;
import dev.isaacwell.kasl.privacy.internal.PrivacyRequestAlerts;
import dev.isaacwell.kasl.privacy.internal.PrivacyScheduledJobs;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.internal.ContentScheduledJobs;
import dev.isaacwell.kasl.publishing.internal.ScheduledPublisher;
import dev.isaacwell.kasl.replay.internal.ReplayScheduledJobs;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.internal.RetentionScheduledJobs;
import dev.isaacwell.kasl.retention.internal.RetentionSchedules;
import dev.isaacwell.kasl.review.WorkCalendar;
import dev.isaacwell.kasl.review.internal.DormantAccounts;
import dev.isaacwell.kasl.review.internal.HolidayScheduledJobs;
import dev.isaacwell.kasl.review.internal.HolidaySyncOnStart;
import dev.isaacwell.kasl.review.internal.MalwareScanLog;
import dev.isaacwell.kasl.review.internal.PlanActionAlerts;
import dev.isaacwell.kasl.review.internal.ReviewRecords;
import dev.isaacwell.kasl.review.internal.ReviewScheduledJobs;
import dev.isaacwell.kasl.sales.TradeRecords;
import dev.isaacwell.kasl.sales.internal.TradeRecordJobs;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.internal.MasterKeyRekeying;
import dev.isaacwell.kasl.security.internal.MasterKeyScheduledJobs;
import dev.isaacwell.kasl.security.internal.RateLimitScheduledJobs;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import dev.isaacwell.kasl.status.internal.StatusScheduledJobs;
import dev.isaacwell.kasl.trash.TrashOperations;
import dev.isaacwell.kasl.viewcount.ViewCounts;
import dev.isaacwell.kasl.viewcount.internal.ViewCountScheduledJobs;
import java.time.Clock;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import net.javacrumbs.shedlock.spring.annotation.EnableSchedulerLock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.task.TaskDecorator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * 예약 작업의 자동 구성: 스케줄러, 앱 여러 개에서 한 번만 실행하게 하는 ShedLock, 코어의 예약 작업.
 *
 * <p>
 * 서버 명령 모드({@code --kasl.ops=…})에서는 통째로 꺼진다. 명령 하나를 실행하는 일회용 컨테이너에서 예약 작업이 돌면 안 된다. {@code migrate} 모드는 자동 구성 자체를 쓰지
 * 않는다. 사이트와 선택 모듈도 자기 예약 작업에 {@code @Scheduled}와 {@code @SchedulerLock}을 함께 붙인다.
 */
@AutoConfiguration(after = {KaslAuditAutoConfiguration.class, KaslReplayAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class, KaslServerKeysAutoConfiguration.class, KaslMailAutoConfiguration.class,
        KaslAuthAutoConfiguration.class,
        KaslFilesAutoConfiguration.class, KaslContentAutoConfiguration.class, KaslAccessAutoConfiguration.class,
        KaslPolicyAutoConfiguration.class, KaslReviewAutoConfiguration.class, KaslStatusAutoConfiguration.class,
        KaslPrivacyAutoConfiguration.class, KaslInboundAutoConfiguration.class})
@ConditionalOnBean(AuditSeals.class)
@ConditionalOnProperty(name = "kasl.scheduling.enabled", matchIfMissing = true)
@Conditional(OnAppModeCondition.class)
@EnableScheduling
@EnableSchedulerLock(defaultLockAtMostFor = "PT30M")
public class KaslSchedulingAutoConfiguration {

    /**
     * 앱을 내리기 시작하면 예약 작업이 새로 시작하지 않게 스케줄러를 맞춘다. 컨텍스트가 닫힌 뒤(DB 연결 풀이 닫힌 뒤)에 작업이 돌며 오류를 남기지 않게 한다.
     */
    @Bean
    SchedulerCloseGuard kaslSchedulerCloseGuard(ObjectProvider<TaskDecorator> decorators) {
        return new SchedulerCloseGuard(() -> decorators.orderedStream()
                .toList());
    }

    /**
     * 잠금은 {@code kasl.shedlock} 테이블에 두고 시각은 DB의 시각을 쓴다. 앱 인스턴스끼리 시계가 조금 달라도 잠금이 어긋나지 않는다.
     */
    @Bean
    @ConditionalOnMissingBean
    LockProvider lockProvider(DataSource dataSource) {
        return new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration.builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .withTableName(KaslSchema.KASL + ".shedlock")
                .usingDbTime()
                .build());
    }

    @Bean
    AuditScheduledJobs auditScheduledJobs(AuditSeals seals, AuditExporter exporter, AuditLog auditLog,
            ObjectProvider<OpsAlerts> opsAlerts, ObjectProvider<SealChecks> sealChecks) {
        return new AuditScheduledJobs(seals, exporter, auditLog, opsAlerts.getIfAvailable(),
                sealChecks.getIfAvailable());
    }

    @Bean
    @ConditionalOnBean({PrivacyRequests.class, PrivacyIncidents.class, ProvisionLedger.class})
    PrivacyScheduledJobs privacyScheduledJobs(PrivacyRequests requests, PrivacyRequestAlerts requestAlerts,
            PrivacyIncidents incidents, ProvisionLedger ledger) {
        return new PrivacyScheduledJobs(requests, requestAlerts, incidents, ledger);
    }

    @Bean
    @ConditionalOnBean(IntrusionIncidents.class)
    IntrusionScheduledJobs intrusionScheduledJobs(IntrusionIncidents incidents) {
        return new IntrusionScheduledJobs(incidents);
    }

    @Bean
    @ConditionalOnBean(RateLimiter.class)
    RateLimitScheduledJobs rateLimitScheduledJobs(RateLimiter rateLimiter) {
        return new RateLimitScheduledJobs(rateLimiter);
    }

    @Bean
    @ConditionalOnBean(InboundEventRepository.class)
    InboundScheduledJobs inboundScheduledJobs(InboundEventRepository events, InboundFailureAlerts alerts,
            KaslProperties properties, Clock clock) {
        return new InboundScheduledJobs(events, alerts, properties.inbound()
                .eventRetention(), clock);
    }

    /** 마스터 키를 변경한 뒤 예전 키로 잠근 값을 매시 다시 잠근다. */
    @Bean
    @ConditionalOnBean(MasterKeyRekeying.class)
    MasterKeyScheduledJobs masterKeyScheduledJobs(MasterKeyRekeying rekeying) {
        return new MasterKeyScheduledJobs(rekeying);
    }

    @Bean
    @ConditionalOnBean(MailOutbox.class)
    MailScheduledJobs mailScheduledJobs(MailOutbox outbox) {
        return new MailScheduledJobs(outbox);
    }

    @Bean
    @ConditionalOnBean({AdminLoginIps.class, AdminTokens.class})
    AuthScheduledJobs authScheduledJobs(AdminLoginIps loginIps, AdminTokens tokens) {
        return new AuthScheduledJobs(loginIps, tokens);
    }

    @Bean
    @ConditionalOnBean(StoredFileOperations.class)
    FileScheduledJobs fileScheduledJobs(FilePurgeJobs purgeJobs, StoredFileOperations files, FileQuarantine quarantine,
            FileConsistency consistency, OgImageJobs ogJobs, FileStore store, UploadBlockAlerts blockAlerts,
            FilePurgeAlerts filePurgeAlerts, Clock clock) {
        return new FileScheduledJobs(purgeJobs, files, quarantine, consistency, ogJobs, store, blockAlerts,
                filePurgeAlerts, clock);
    }

    @Bean
    @ConditionalOnBean(TrashOperations.class)
    ContentScheduledJobs contentScheduledJobs(ScheduledPublisher publisher, TrashOperations trash,
            ContentPurges purges) {
        return new ContentScheduledJobs(publisher, trash, purges);
    }

    @Bean
    @ConditionalOnBean(FormSubmissionService.class)
    FormScheduledJobs formScheduledJobs(FormSubmissionService submissions, FormReplies replies,
            FormPurgeAlerts purgeAlerts) {
        return new FormScheduledJobs(submissions, replies, purgeAlerts);
    }

    @Bean
    @ConditionalOnBean(PolicyDocuments.class)
    PolicyScheduledJobs policyScheduledJobs(PolicyDocuments documents) {
        return new PolicyScheduledJobs(documents);
    }

    @Bean
    @ConditionalOnBean(KrIpListAlerts.class)
    AccessScheduledJobs accessScheduledJobs(KrIpListAlerts alerts, AllowOnlyAlerts allowOnlyAlerts,
            IpAccess ipAccess) {
        return new AccessScheduledJobs(alerts, allowOnlyAlerts, ipAccess);
    }

    @Bean
    @ConditionalOnBean(RetentionHoldOperations.class)
    RetentionScheduledJobs retentionScheduledJobs(RetentionHoldOperations holds, RetentionSchedules schedules) {
        return new RetentionScheduledJobs(holds, schedules);
    }

    /** 거래 기록의 매일 파기. 물건이나 유료 서비스를 파는 사이트에만 있다. */
    @Bean
    @ConditionalOnBean(TradeRecords.class)
    TradeRecordJobs tradeRecordJobs(TradeRecords records) {
        return new TradeRecordJobs(records);
    }

    @Bean
    @ConditionalOnBean(AccessibilityMarks.class)
    AccessibilityMarkScheduledJobs accessibilityMarkScheduledJobs(AccessibilityMarks marks) {
        return new AccessibilityMarkScheduledJobs(marks);
    }

    @Bean
    @ConditionalOnBean(HostJobAlerts.class)
    StatusScheduledJobs statusScheduledJobs(HostJobAlerts alerts, OperatorTasks operatorTasks) {
        return new StatusScheduledJobs(alerts, operatorTasks);
    }

    @Bean
    @ConditionalOnBean(ReviewRecords.class)
    ReviewScheduledJobs reviewScheduledJobs(MalwareScanLog malwareScanLog, DormantAccounts dormantAccounts,
            ReviewRecords records, PlanActionAlerts planActionAlerts) {
        return new ReviewScheduledJobs(malwareScanLog, dormantAccounts, records, planActionAlerts);
    }

    /**
     * 법정 공휴일을 휴일 표에 넣는 예약 작업: 매일 00:02와 앱 시작 때.
     */
    @Bean
    @ConditionalOnBean(WorkCalendar.class)
    HolidayScheduledJobs holidayScheduledJobs(WorkCalendar calendar) {
        return new HolidayScheduledJobs(calendar);
    }

    @Bean
    @ConditionalOnBean(HolidayScheduledJobs.class)
    HolidaySyncOnStart holidaySyncOnStart(HolidayScheduledJobs jobs) {
        return new HolidaySyncOnStart(jobs);
    }

    @Bean
    @ConditionalOnBean(ViewCounts.class)
    ViewCountScheduledJobs viewCountScheduledJobs(ViewCounts viewCounts) {
        return new ViewCountScheduledJobs(viewCounts);
    }

    @Bean
    ReplayScheduledJobs replayScheduledJobs(KaslProperties properties, Clock clock) {
        return new ReplayScheduledJobs(KaslReplayAutoConfiguration.replayDir(properties), properties.replay()
                .keepDays(), clock);
    }
}
