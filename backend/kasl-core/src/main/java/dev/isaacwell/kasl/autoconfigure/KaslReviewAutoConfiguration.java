package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.review.internal.ReviewAlertTypeCheck;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.i18n.LocaleContextHolder;
import java.util.ArrayList;
import dev.isaacwell.kasl.autoconfigure.internal.OnSchedulingOffInProductionCondition;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.privacy.DataSubjects.KindCount;
import dev.isaacwell.kasl.privacy.SubjectCount;
import dev.isaacwell.kasl.sales.TradeRecords;
import java.time.Period;
import dev.isaacwell.kasl.access.internal.AllowOnlyAlerts;
import dev.isaacwell.kasl.access.internal.IpAccess;
import dev.isaacwell.kasl.access.internal.KrIpRanges;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.AuditLogQuery;
import dev.isaacwell.kasl.audit.internal.AuditCheckSummary;
import dev.isaacwell.kasl.audit.internal.AuditCheckSupport;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.compliance.BusinessDays;
import dev.isaacwell.kasl.review.WorkCalendar;
import dev.isaacwell.kasl.review.internal.AuditCheckController;
import dev.isaacwell.kasl.review.internal.AuditCheckRepository;
import dev.isaacwell.kasl.review.internal.AuditChecks;
import dev.isaacwell.kasl.review.internal.SiteHolidayRepository;
import dev.isaacwell.kasl.review.internal.WorkHours;
import dev.isaacwell.kasl.review.internal.WorkHoursController;
import dev.isaacwell.kasl.review.internal.WorkHoursInitOnStart;
import dev.isaacwell.kasl.review.internal.WorkHoursRepository;
import java.util.Collection;
import java.util.Map;
import dev.isaacwell.kasl.audit.internal.SealChecks;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.auth.AdminRoles;
import dev.isaacwell.kasl.compliance.ComplianceCheckProvider;
import dev.isaacwell.kasl.compliance.internal.ComplianceValidator;
import dev.isaacwell.kasl.files.internal.FilePurgeAlerts;
import dev.isaacwell.kasl.files.internal.ImageSlotState;
import dev.isaacwell.kasl.i18n.KstTime;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.PolicyFacts;
import dev.isaacwell.kasl.policy.internal.InternalPlanOmissions;
import dev.isaacwell.kasl.policy.internal.PolicyContacts;
import dev.isaacwell.kasl.policy.internal.PolicyImports;
import dev.isaacwell.kasl.policy.internal.PolicyTemplates;
import dev.isaacwell.kasl.publishing.ContentTypes;
import dev.isaacwell.kasl.publishing.Publishing;
import dev.isaacwell.kasl.review.LaunchChecklist;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.internal.AccessReviews;
import dev.isaacwell.kasl.review.internal.AccountReviews;
import dev.isaacwell.kasl.review.internal.AdminReviewAlertProvider;
import dev.isaacwell.kasl.review.internal.CoreLaunchSteps;
import dev.isaacwell.kasl.review.internal.CoreReviewAlertType;
import dev.isaacwell.kasl.review.internal.DormantAccounts;
import dev.isaacwell.kasl.review.internal.ImageSlotChanges;
import dev.isaacwell.kasl.review.internal.LaunchChecklistController;
import dev.isaacwell.kasl.review.internal.LaunchStepDeferralRepository;
import dev.isaacwell.kasl.review.internal.MalwareScanLog;
import dev.isaacwell.kasl.review.internal.PlanActionAlerts;
import dev.isaacwell.kasl.review.internal.PlanReviews;
import dev.isaacwell.kasl.review.internal.ScaleDuties;
import java.util.Optional;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.auth.AdminMenus;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.policy.internal.PolicyQuestions;
import dev.isaacwell.kasl.privacy.DataSubjects;
import dev.isaacwell.kasl.privacy.PrivacyIncidents;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.ReviewAlerts;
import dev.isaacwell.kasl.review.ReviewViews.ImageSlotChange;
import dev.isaacwell.kasl.review.UsageNoticeChannel;
import dev.isaacwell.kasl.review.UsageNotices;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.review.internal.AccessAnomalyQueries;
import dev.isaacwell.kasl.review.internal.PlanReviewSiteReader;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingController;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingDuty;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingSettingKeys;
import dev.isaacwell.kasl.review.internal.PrivacyTrainingViews.PrivacyTrainingSchedule;
import dev.isaacwell.kasl.review.internal.PrivacyTrainings;
import dev.isaacwell.kasl.review.internal.ReviewController;
import dev.isaacwell.kasl.review.internal.ReviewDashboardController;
import dev.isaacwell.kasl.review.internal.ReviewExports;
import dev.isaacwell.kasl.review.internal.ReviewRecordKind;
import dev.isaacwell.kasl.review.internal.ReviewRecordRepository;
import dev.isaacwell.kasl.review.internal.ReviewRecords;
import dev.isaacwell.kasl.review.internal.ReviewSettingKeys;
import dev.isaacwell.kasl.review.internal.ReviewSettings;
import dev.isaacwell.kasl.review.internal.ScaleDutyController;
import dev.isaacwell.kasl.review.internal.ScheduledJobRunRepository;
import dev.isaacwell.kasl.review.internal.SystemReviewAlerts;
import dev.isaacwell.kasl.review.internal.UsageNoticeController;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import java.time.Clock;
import java.util.function.BooleanSupplier;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 정기 점검의 자동 구성: 점검 알림, 접속기록 점검, 정기 권한 점검, 장기 미사용 계정, 내부 관리계획 이행 점검, 악성프로그램 검사 요약, 점검 기록 내보내기.
 *
 * <p>
 * 서비스는 DB가 있는 모든 모드에서 만든다. API는 웹 서버가 뜨는 앱 모드에서만 등록하고, 예약 작업은 {@link KaslSchedulingAutoConfiguration}이 등록한다. 점검 알림은
 * {@link ReviewAlertProvider} 빈을 모은 것이다: 다른 영역과 선택 모듈은 그 빈을 더하면 "점검 알림" 창에 자기 알림이 나온다.
 */
@AutoConfiguration(after = {KaslSettingsAutoConfiguration.class, KaslAuditAutoConfiguration.class,
        KaslAuthAutoConfiguration.class, KaslFilesAutoConfiguration.class, KaslContentAutoConfiguration.class,
        KaslAccessAutoConfiguration.class, KaslPolicyAutoConfiguration.class,
        KaslStatusAutoConfiguration.class}, before = {KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({Settings.class, AuditLog.class, AdminAccounts.class, IpAccess.class, PolicyDocuments.class,
        Publishing.class, ImageSlotState.class, HostJobStatusReader.class})
public class KaslReviewAutoConfiguration {

    /** 코어의 사이트 공개 준비 단계. 선택 모듈과 사이트의 단계는 이 뒤에 등록돼도 단계의 차례 값으로 섞인다. */
    private static final int LAUNCH_CORE_ORDER = 0;

    /** 감사 로그 봉인 불일치: 기록이 바뀌었을 수 있어 가장 먼저 보인다. */
    private static final int AUDIT_SEAL_ORDER = 50;

    /** 점검 알림의 순서: 정기 점검이 앞, 시스템 상태가 뒤다. 다른 영역의 알림은 이 뒤에 붙는다. */
    private static final int ACCESS_ORDER = 100;

    /** 해마다의 공휴일 확인: 접속기록 점검의 근무 시간 외 판정에 쓰므로 그 바로 뒤. */
    private static final int HOLIDAYS_ORDER = 150;

    private static final int ACCOUNT_ORDER = 200;

    private static final int DORMANT_ORDER = 300;

    private static final int USAGE_NOTICE_ORDER = 380;

    private static final int SCALE_DUTY_ORDER = 390;

    private static final int PLAN_ORDER = 400;

    private static final int TRAINING_ORDER = 450;

    private static final int MALWARE_ORDER = 500;

    private static final int MENUS_ORDER = 600;

    private static final int SCHEDULES_ORDER = 700;

    private static final int IMAGE_SLOTS_ORDER = 800;

    private static final int KR_IP_ORDER = 900;

    private static final int LOOSE_SETTINGS_ORDER = 1000;

    private static final int HOST_JOBS_ORDER = 550;

    /** 운영자 정기 작업은 서버 작업 문제 다음에. */
    private static final int OPERATOR_TASKS_ORDER = 560;

    /** 풀린 접속 제한과 계속 나가는 파일은 서버 작업의 문제 앞에. */
    private static final int ALLOW_ONLY_ORDER = 510;

    private static final int FILE_PURGE_ORDER = 520;

    /** 예약 작업이 멈춘 것은 서버 작업의 문제 앞에. */
    private static final int SCHEDULING_ORDER = 540;

    /**
     * 점검 설정. 날짜가 틀렸으면(달력에 없는 날짜, 2월 29일) 여기서 시작을 막는다.
     */
    @Bean
    ReviewSettings reviewSettings(KaslProperties properties) {
        return ReviewSettings.from(properties);
    }

    /**
     * 점검 설정의 권장 값 검사: 권한 점검의 최대 간격, 장기 미사용 안내 기간. 느슨해도 시작을 막지 않고 경고한다.
     */
    @Bean
    ComplianceCheckProvider reviewComplianceChecks(ReviewSettings settings) {
        return settings::complianceChecks;
    }

    /**
     * 권한 점검 날짜의 설정 키.
     */
    @Bean
    SettingDefinitions kaslReviewSettingDefinitions() {
        return ReviewSettingKeys::all;
    }

    /**
     * 개인정보취급자 교육 일정의 설정 키.
     */
    @Bean
    SettingDefinitions kaslPrivacyTrainingSettingDefinitions() {
        return PrivacyTrainingSettingKeys::all;
    }

    @Bean
    ReviewRecordRepository reviewRecordRepository(JdbcClient jdbcClient) {
        return new ReviewRecordRepository(jdbcClient);
    }

    @Bean
    SiteHolidayRepository siteHolidayRepository(JdbcClient jdbcClient) {
        return new SiteHolidayRepository(jdbcClient);
    }

    /**
     * 근무 시간 외 판정의 달력: 근무 시간·주말 설정과 휴일 표(KASL이 규칙으로 넣는 공휴일, 최고관리자가 더한 날).
     */
    @Bean
    WorkCalendar workCalendar(WorkHours workHours, SiteHolidayRepository repository, AuditLog auditLog,
            MessageSource messages, Clock clock) {
        return new WorkCalendar(workHours, repository, auditLog, messages, clock);
    }

    /** 사이트의 코드가 쓰는 영업일 계산. 최고관리자가 등록한 임시공휴일과 선거일을 반영한다. */
    @Bean
    BusinessDays businessDays(WorkCalendar calendar) {
        return new BusinessDays(calendar::declaredPublicHolidays);
    }

    @Bean
    WorkHoursRepository workHoursRepository(JdbcClient jdbcClient) {
        return new WorkHoursRepository(jdbcClient);
    }

    /**
     * 근무 시간 외 판정에 쓰는 근무 시간 이력과 계정별 제외.
     */
    @Bean
    WorkHours workHours(ReviewSettings settings, WorkHoursRepository repository, AdminAccounts accounts,
            AuditLog auditLog, Clock clock) {
        return new WorkHours(settings, repository, accounts, auditLog, clock);
    }

    @Bean
    AuditCheckRepository auditCheckRepository(JdbcClient jdbcClient) {
        return new AuditCheckRepository(jdbcClient);
    }

    /**
     * 감사 기록의 확인 결과와 사유 확인(소명).
     */
    @Bean
    AuditChecks auditChecks(AuditCheckRepository repository, AuditLog auditLog, AdminAccounts accounts,
            MessageSource messages, TypeNames typeNames) {
        return new AuditChecks(repository, auditLog, accounts, messages, typeNames);
    }

    /**
     * 감사 로그 조회가 쓰는 근무 시간 외 기준과 기록마다의 확인 상태. 감사 영역이 점검 영역에 의존하지 않게 이 빈으로 잇는다.
     */
    @Bean
    AuditCheckSupport auditCheckSupport(WorkCalendar calendar, AuditChecks checks) {
        return new AuditCheckSupport() {

            @Override
            public AuditLogQuery.OffHours offHours() {
                return calendar.offHours();
            }

            @Override
            public Map<Long, AuditCheckSummary> summaries(Collection<Long> auditLogIds) {
                return checks.summaries(auditLogIds);
            }
        };
    }

    /**
     * 사유 확인(소명)을 요청받은 관리자 한 사람의 알림. 소명을 적으면 사라진다.
     */
    @Bean
    AdminReviewAlertProvider auditExplanationAlertProvider(AuditChecks checks) {
        return checks::alerts;
    }

    @Bean
    AccessAnomalyQueries accessAnomalyQueries(JdbcClient jdbcClient, ReviewSettings settings, WorkCalendar calendar) {
        return new AccessAnomalyQueries(jdbcClient, settings, calendar);
    }

    @Bean
    AccessReviews accessReviews(ReviewRecordRepository repository, AccessAnomalyQueries queries, IpAccess ipAccess,
            KrIpRanges krIpRanges, AuditLog auditLog, ReviewSettings settings, WorkHours workHours,
            ReviewRecords records, Clock clock) {
        return new AccessReviews(repository, queries, ipAccess, krIpRanges, auditLog, settings, workHours,
                records.retention(ReviewRecordKind.ACCESS_REVIEW), clock);
    }

    @Bean
    AccountReviews accountReviews(ReviewRecordRepository repository, AdminAccounts accounts, Settings settingStore,
            AuditLog auditLog, ReviewSettings settings, Clock clock) {
        return new AccountReviews(repository, accounts, settingStore, auditLog, settings, clock);
    }

    @Bean
    DormantAccounts dormantAccounts(ReviewRecordRepository repository, AdminAccounts accounts, AuditLog auditLog,
            MessageSource messages, ReviewSettings settings, Clock clock) {
        return new DormantAccounts(repository, accounts, auditLog, messages, settings, clock);
    }

    /** 이행 점검. */
    @Bean
    PlanReviews planReviews(ReviewRecordRepository repository, PolicyDocuments documents, AuditLog auditLog,
            MessageSource messages, ObjectProvider<InternalPlanOmissions> omissions,
            ObjectProvider<PlanReviewSiteReader> site, Clock clock) {
        return new PlanReviews(repository, documents, auditLog, messages, () -> {
            InternalPlanOmissions found = omissions.getIfAvailable();
            return found == null ? Optional.empty() : found.current();
        }, since -> site.getObject()
                .read(since), clock);
    }

    /** 이행 점검의 확인할 것 옆에 보이는 이 사이트의 지금 값. */
    @Bean
    PlanReviewSiteReader planReviewSiteReader(ReviewRecordRepository repository, AdminRoles roles, AdminMenus menus,
            PolicyContacts contacts, PolicyQuestions questions, DormantAccounts dormant, IpAccess ipAccess,
            KaslProperties properties, HostJobStatusReader statusReader, MalwareScanLog scans,
            RetentionHoldOperations holds,
            PrivacyIncidents incidents, AccessReviews accessReviews, PrivacyTrainings trainings, Clock clock) {
        return new PlanReviewSiteReader(repository, roles, menus, contacts, questions, dormant, ipAccess, properties
                .auth()
                .sessionIdleTimeout(), statusReader,
                properties.status()
                        .dir() != null,
                scans, holds, incidents, accessReviews, trainings, clock);
    }

    /** 내부 관리계획의 생략을 기록했는지. 생략 기록의 구성이 없으면 거짓이다. */
    private static BooleanSupplier omitted(ObjectProvider<InternalPlanOmissions> omissions) {
        return () -> {
            InternalPlanOmissions found = omissions.getIfAvailable();
            return found != null && found.omitted();
        };
    }

    /**
     * 개인정보 이용·제공 내역 통지. 통지 경로({@link UsageNoticeChannel})와 정보주체 종류는 선택 모듈과 사이트 기능의 빈이라 부를 때 찾는다.
     */
    @Bean
    UsageNotices usageNotices(ReviewRecordRepository repository, AuditLog auditLog,
            ObjectProvider<UsageNoticeChannel> channels, ObjectProvider<DataSubjects> dataSubjects,
            ObjectProvider<TradeRecords> tradeRecords, ObjectProvider<InternalPlanOmissions> omissions,
            MessageSource messages, Clock clock) {
        return new UsageNotices(repository, auditLog, () -> channels.orderedStream()
                .toList(), () -> {
                    DataSubjects found = dataSubjects.getIfAvailable();
                    List<KindCount> counts = new ArrayList<>(found == null ? List.of() : found.counts());
                    // 탈퇴한 구매자의 분리 보관한 거래 기록에도 이름과 연락처가 있다. 파는 사이트에만 빈이 있다
                    TradeRecords trades = tradeRecords.getIfAvailable();
                    if (trades != null) {
                        String label = messages.getMessage("kasl.auth.feature.trade-records", null, LocaleContextHolder
                                .getLocale());
                        counts.add(new KindCount("trade-record", label, SubjectCount.Unit.RECORDS, trades.total()));
                    }
                    return counts;
                }, omitted(omissions), messages, clock);
    }

    /**
     * 규모에 따른 의무(손해배상책임 보장, 정보보호 최고책임자)의 이행 기록. 대상인지는 운영 주체의 법적 성격으로 정하고, 그 빈이 없으면 엄격한 쪽(대상)이다.
     */
    @Bean
    ScaleDuties scaleDuties(ReviewRecordRepository repository, AuditLog auditLog,
            ObjectProvider<SiteLegalProfiles> legal, Clock clock) {
        return new ScaleDuties(repository, auditLog, duty -> {
            SiteLegalProfiles profiles = legal.getIfAvailable();
            if (profiles == null) {
                return true;
            }
            return switch (duty) {
                case DAMAGE_GUARANTEE -> profiles.current()
                        .damageGuaranteeDuty();
                case CISO -> profiles.current()
                        .cisoReportDuty();
            };
        }, clock);
    }

    /**
     * 개인정보취급자 교육. 누가 운영하는지는 내부 관리계획 도우미의 답에서 읽는다(답은 늦게 찾는다: 도우미가 이 영역의 사실을 읽는다).
     */
    @Bean
    PrivacyTrainings privacyTrainings(ReviewRecordRepository repository, AdminRoles roles, AdminMenus menus,
            Settings settings, AuditLog auditLog, ObjectProvider<PolicyQuestions> questions, MessageSource messages,
            Clock clock) {
        return new PrivacyTrainings(repository, roles, menus, settings, auditLog, () -> {
            PolicyQuestions found = questions.getIfAvailable();
            String answer = found == null
                    ? null
                    : found.templateAnswers()
                            .get(PolicyTemplates.ANSWER_PREFIX + "plan-solo");
            if (answer == null) {
                return PrivacyTrainingDuty.Operation.UNANSWERED;
            }
            return answer.equals("solo") ? PrivacyTrainingDuty.Operation.ALONE : PrivacyTrainingDuty.Operation.TEAM;
        }, messages, clock);
    }

    /**
     * 이행 점검 미흡 항목의 조치 기한 이메일. 받는 사람은 이메일을 확인한, 중지되지 않은 최고관리자이고 메일 구성이 있을 때만 보낸다. 매일 08:30 작업이 부른다.
     */
    @Bean
    PlanActionAlerts planActionAlerts(PlanReviews reviews, AuditLog auditLog,
            PlatformTransactionManager transactionManager, ObjectProvider<MailComposer> composer,
            ObjectProvider<MailOutbox> outbox, ObjectProvider<AdminAccounts> accounts, Clock clock) {
        return new PlanActionAlerts(reviews, () -> {
            MailComposer foundComposer = composer.getIfAvailable();
            MailOutbox foundOutbox = outbox.getIfAvailable();
            AdminAccounts foundAccounts = accounts.getIfAvailable();
            if (foundComposer == null || foundOutbox == null || foundAccounts == null) {
                return null;
            }
            return new PlanActionAlerts.Mailer(foundComposer, foundOutbox,
                    () -> KaslAuditAutoConfiguration.superAdminAddresses(foundAccounts));
        }, auditLog, transactionManager, clock);
    }

    /**
     * 처리방침 초안이 쓰는 사실: 통지 화면의 가장 최근 답에서 이용·제공 내역 통지의 대상이라고 답했으면 {@code privacy.usage-notice} = {@code target}. 대상이 아니거나
     * 답하지 않았으면 내지 않는다(통지가 없는 사이트의 처리방침이 "갱신 필요"가 되지 않게).
     */
    @Bean
    PolicyFactProvider usageNoticePolicyFacts(UsageNotices notices) {
        return () -> notices.target()
                ? List.of(PolicyFact.of(PolicyTemplates.PRIVACY_USAGE_NOTICE, "target"))
                : List.of();
    }

    /**
     * 처리방침 사실: 지금 적용 중인 근무 시간. 내부 관리계획 8호의 근무 시간에 미리 채우고, 기준이 바뀌면 시행 중인 계획에 "갱신 필요"가 뜬다.
     */
    @Bean
    PolicyFactProvider workHoursPolicyFacts(WorkHours workHours) {
        return () -> List.of(PolicyFact.of(PolicyImports.FACT_WORK_HOURS, workHours.policyFact()));
    }

    /**
     * 처리방침 사실: 지금의 개인정보취급자 교육 일정(정기 교육 주기, 새 관리자의 첫 교육 시기, 교육 방법). 내부 관리계획 4호의 교육 문장이 되고, 일정을 바꾸면 시행 중인 계획에 "갱신 필요"가
     * 뜬다.
     */
    @Bean
    PolicyFactProvider privacyTrainingPolicyFacts(PrivacyTrainings trainings) {
        return () -> {
            PrivacyTrainingSchedule schedule = trainings.schedule();
            return List.of(PolicyFact.of(PolicyImports.FACT_TRAINING_INTERVAL, schedule.interval()
                    .name()), PolicyFact.of(PolicyImports.FACT_TRAINING_START,
                            schedule.firstTraining()
                                    .name()),
                    PolicyFact.of(PolicyImports.FACT_TRAINING_METHODS, schedule.methods()
                            .stream()
                            .map(Enum::name)
                            .collect(Collectors.joining(","))));
        };
    }

    /**
     * 악성프로그램 검사 요약. 결과 파일 폴더를 설정하지 않은 개발 환경에서는 "검사 결과 없음"을 알리지 않는다.
     */
    @Bean
    MalwareScanLog malwareScanLog(ReviewRecordRepository repository, HostJobStatusReader statusReader,
            KaslProperties properties, JdbcClient jdbcClient, Clock clock) {
        return new MalwareScanLog(repository, statusReader, properties.status()
                .dir() != null, jdbcClient, clock);
    }

    /**
     * 점검 기록의 보관과 파기: 사이트가 고른 점검 기록의 보관 기간. 운영 주체의 법적 성격의 구성이 없는 좁은 테스트 구성에서는 권장값(3년)이다.
     */
    @Bean
    ReviewRecords reviewRecords(ReviewRecordRepository repository, AuditLog auditLog,
            ObjectProvider<RetentionChoices> retention) {
        RetentionChoices choices = retention.getIfAvailable();
        return choices == null
                ? new ReviewRecords(repository, auditLog, Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS),
                        null)
                : new ReviewRecords(repository, auditLog, choices.reviewRecords(), choices.reviewRecordsReason());
    }

    @Bean
    ReviewExports reviewExports(ReviewRecordRepository repository, AccessAnomalyQueries queries,
            AuditCheckRepository checks, Settings settingStore, AuditLog auditLog, MessageSource messages,
            KaslProperties properties, Clock clock) {
        String siteCode = properties.site()
                .code();
        return new ReviewExports(repository, queries, checks, settingStore, auditLog, messages,
                siteCode == null ? "" : siteCode, clock);
    }

    /**
     * 정의가 바뀐 이미지 슬롯. 파일 영역의 내부 상태를 점검 영역이 직접 보지 않게 여기서 잇는다.
     */
    @Bean
    ImageSlotChanges imageSlotChanges(ImageSlotState state) {
        return () -> state.changed()
                .stream()
                .map(changed -> new ImageSlotChange(changed.slot(), changed.changedAt()))
                .toList();
    }

    // ---- 점검 알림 ----

    @Bean
    @Order(AUDIT_SEAL_ORDER)
    @ConditionalOnBean(SealChecks.class)
    ReviewAlertProvider auditSealAlertProvider(SealChecks sealChecks) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            List<Long> mismatched = sealChecks.mismatched();
            if (mismatched.isEmpty()) {
                return List.of();
            }
            return List.of(new ReviewAlert(CoreReviewAlertType.AUDIT_SEAL_MISMATCH, "mismatch", mismatched.size(),
                    null, List.of(mismatched.stream()
                            .map(String::valueOf)
                            .collect(Collectors.joining(", ")))));
        });
    }

    @Bean
    @Order(ACCESS_ORDER)
    ReviewAlertProvider accessReviewAlertProvider(AccessReviews accessReviews) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, accessReviews::alerts);
    }

    /**
     * 해마다의 공휴일 확인: 12월 1일부터 다음 해 1월 31일까지, 선거일·임시공휴일을 더하라고 알린다.
     */
    @Bean
    @Order(HOLIDAYS_ORDER)
    ReviewAlertProvider holidayCheckAlertProvider(WorkCalendar calendar) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, calendar::alerts);
    }

    @Bean
    @Order(ACCOUNT_ORDER)
    ReviewAlertProvider accountReviewAlertProvider(AccountReviews accountReviews) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, accountReviews::alerts);
    }

    @Bean
    @Order(DORMANT_ORDER)
    ReviewAlertProvider dormantAccountAlertProvider(DormantAccounts dormantAccounts) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, dormantAccounts::alerts);
    }

    @Bean
    @Order(USAGE_NOTICE_ORDER)
    ReviewAlertProvider usageNoticeAlertProvider(UsageNotices notices) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, notices::alerts);
    }

    @Bean
    @Order(SCALE_DUTY_ORDER)
    ReviewAlertProvider scaleDutyAlertProvider(ScaleDuties duties) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, duties::alerts);
    }

    @Bean
    @Order(PLAN_ORDER)
    ReviewAlertProvider planReviewAlertProvider(PlanReviews planReviews) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, planReviews::alerts);
    }

    @Bean
    @Order(TRAINING_ORDER)
    ReviewAlertProvider privacyTrainingAlertProvider(PrivacyTrainings trainings) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, trainings::alerts);
    }

    /**
     * 새로 시행된 내부 관리계획을 아직 열지 않은 관리자 한 사람의 알림 (안전성 확보조치 기준 제4조). 역할과 메뉴에 관계없이 그 관리자에게 보인다.
     */
    @Bean
    AdminReviewAlertProvider internalPlanUnreadAlertProvider(PolicyDocuments documents) {
        return admin -> documents.unreadInternalPlan(admin.id())
                .map(plan -> {
                    LocalDate effectiveOn = KstTime.toDate(Objects.requireNonNull(plan.effectiveFrom()));
                    return List.of(new ReviewAlert(CoreReviewAlertType.INTERNAL_PLAN_UNREAD, "new-version", null,
                            null, List.of(plan.version(), effectiveOn)));
                })
                .orElse(List.of());
    }

    @Bean
    @Order(MALWARE_ORDER)
    ReviewAlertProvider malwareScanAlertProvider(MalwareScanLog malwareScanLog) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, malwareScanLog::alerts);
    }

    /**
     * 서버 작업의 문제. 운영 알림 메일과 같은 판단을 쓴다({@link HostJobAlerts}).
     */
    @Bean
    @Order(HOST_JOBS_ORDER)
    ReviewAlertProvider hostJobAlertProvider(ObjectProvider<HostJobAlerts> hostJobAlerts, MessageSource messages) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            HostJobAlerts found = hostJobAlerts.getIfAvailable();
            return found == null ? List.of() : SystemReviewAlerts.hostJobs(found, messages);
        });
    }

    /**
     * 운영자 정기 작업의 밀림: 서버 접속기록 점검(매월), 복원 연습(매년).
     */
    @Bean
    @Order(OPERATOR_TASKS_ORDER)
    ReviewAlertProvider operatorTaskAlertProvider(ObjectProvider<OperatorTasks> operatorTasks,
            MessageSource messages) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            OperatorTasks found = operatorTasks.getIfAvailable();
            return found == null ? List.of() : SystemReviewAlerts.operatorTasks(found, messages);
        });
    }

    /**
     * 운영 환경에서 이 인스턴스가 예약 작업을 끄고 있을 때만: 다른 인스턴스도 돌리지 않으면 알린다.
     */
    @Bean
    @Order(SCHEDULING_ORDER)
    @Conditional(OnSchedulingOffInProductionCondition.class)
    ReviewAlertProvider schedulingStoppedAlertProvider(JdbcClient jdbcClient) {
        ScheduledJobRunRepository runs = new ScheduledJobRunRepository(jdbcClient);
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> SystemReviewAlerts.scheduling(runs));
    }

    @Bean
    @Order(MENUS_ORDER)
    ReviewAlertProvider unassignedMenuAlertProvider(AdminRoles roles) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> SystemReviewAlerts.unassignedMenus(roles));
    }

    @Bean
    @Order(SCHEDULES_ORDER)
    ReviewAlertProvider blockedScheduleAlertProvider(Publishing publishing) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> SystemReviewAlerts.blockedSchedules(publishing));
    }

    @Bean
    @Order(IMAGE_SLOTS_ORDER)
    ReviewAlertProvider imageSlotAlertProvider(ImageSlotChanges imageSlotChanges) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> SystemReviewAlerts.imageSlots(imageSlotChanges));
    }

    @Bean
    @Order(KR_IP_ORDER)
    ReviewAlertProvider krIpListAlertProvider(KrIpRanges krIpRanges, HostJobStatusReader statusReader, Clock clock) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class,
                () -> SystemReviewAlerts.krIpList(krIpRanges, statusReader, clock));
    }

    /** 관리자 화면의 전용 허용이 만료로 곧 풀리거나 풀렸다. */
    @Bean
    @Order(ALLOW_ONLY_ORDER)
    ReviewAlertProvider allowOnlyAlertProvider(AllowOnlyAlerts alerts) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> SystemReviewAlerts.allowOnly(alerts));
    }

    /** 삭제했거나 비공개로 바꾼 파일을 캐시나 디스크에서 오래 지우지 못하고 있다. */
    @Bean
    @Order(FILE_PURGE_ORDER)
    ReviewAlertProvider filePurgeAlertProvider(ObjectProvider<FilePurgeAlerts> alerts) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            FilePurgeAlerts found = alerts.getIfAvailable();
            return found == null ? List.of() : SystemReviewAlerts.stuckFilePurges(found);
        });
    }

    /**
     * 권장 값보다 느슨한 설정. 검사는 시작할 때 쓴 것과 같다({@link ComplianceValidator}).
     */
    @Bean
    @Order(LOOSE_SETTINGS_ORDER)
    ReviewAlertProvider looseSettingsAlertProvider(ObjectProvider<ComplianceValidator> validator,
            MessageSource messages) {
        return ReviewAlertProvider.of(CoreReviewAlertType.class, () -> {
            ComplianceValidator found = validator.getIfAvailable();
            return found == null ? List.of() : SystemReviewAlerts.looseSettings(found, messages);
        });
    }

    /**
     * 코어의 사이트 공개 준비 단계. 첫 백업 단계는 결과 파일 폴더가 있고 백업 역할이 사이트 것일 때만 넣는다.
     */
    @Bean
    @Order(LAUNCH_CORE_ORDER)
    LaunchStepProvider coreLaunchSteps(AdminAccounts accounts, Settings settings,
            PolicyContacts contacts, PolicyDocuments documents,
            InternalPlanOmissions omissions, PrivacyTrainings trainings, HostJobStatusReader statusReader,
            KaslProperties properties) {
        boolean siteBackup = properties.status()
                .dir() != null
                && !properties.status()
                        .externalRoles()
                        .contains(CoreLaunchSteps.BACKUP_ROLE);
        return new CoreLaunchSteps(accounts, settings, contacts, documents, omissions, trainings,
                statusReader, siteBackup);
    }

    /**
     * 사이트 공개 준비: 등록된 {@link LaunchStepProvider} 빈의 단계를 모은다. 선택 모듈과 사이트 코드는 그 빈을 더하면 목록에 자기 단계가 나온다.
     */
    @Bean
    LaunchChecklist launchChecklist(ObjectProvider<LaunchStepProvider> providers, JdbcClient jdbcClient,
            AuditLog auditLog, Clock clock) {
        return new LaunchChecklist(providers.orderedStream()
                .toList(), new LaunchStepDeferralRepository(jdbcClient), auditLog, clock);
    }

    @Bean
    ReviewAlerts reviewAlerts(ObjectProvider<ReviewAlertProvider> providers,
            ObjectProvider<AdminReviewAlertProvider> adminProviders) {
        return new ReviewAlerts(providers.orderedStream()
                .toList(),
                adminProviders.orderedStream()
                        .toList());
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        ReviewDashboardController reviewDashboardController(ReviewAlerts alerts, Publishing publishing,
                ContentTypes contentTypes, ImageSlotChanges imageSlotChanges, MessageSource messages,
                ObjectProvider<OperatorTasks> operatorTasks, ObjectProvider<WeeklyCountProvider> weeklyCounts,
                LaunchChecklist launchChecklist, PolicyFacts policyFacts, Clock clock) {
            return new ReviewDashboardController(alerts, publishing, contentTypes, imageSlotChanges, messages,
                    operatorTasks.getIfAvailable(), weeklyCounts.orderedStream()
                            .toList(),
                    launchChecklist, policyFacts, clock);
        }

        /** 점검 알림의 종류가 겹치지 않는지, 문구와 메뉴가 있는지 시작할 때 본다. 알림이 나오는 날에야 드러나는 잘못이다. */
        @Bean
        SmartInitializingSingleton reviewAlertTypeCheck(ObjectProvider<ReviewAlertProvider> providers,
                AdminMenus menus, MessageSource messages) {
            return () -> ReviewAlertTypeCheck.verify(providers.orderedStream()
                    .toList(), menus, messages);
        }

        @Bean
        LaunchChecklistController launchChecklistController(LaunchChecklist checklist, PolicyFacts policyFacts,
                MessageSource messages) {
            return new LaunchChecklistController(checklist, policyFacts, messages);
        }

        @Bean
        AuditCheckController auditCheckController(AuditChecks checks, WorkCalendar calendar) {
            return new AuditCheckController(checks, calendar);
        }

        @Bean
        WorkHoursController workHoursController(WorkHours workHours) {
            return new WorkHoursController(workHours);
        }

        /**
         * 앱이 뜬 뒤 근무 시간의 처음 값(설정 파일)을 한 번 넣는다. 스키마 변경 등 웹 서버가 없는 모드에서는 하지 않는다.
         */
        @Bean
        WorkHoursInitOnStart workHoursInitOnStart(WorkHours workHours) {
            return new WorkHoursInitOnStart(workHours);
        }

        @Bean
        UsageNoticeController usageNoticeController(UsageNotices notices) {
            return new UsageNoticeController(notices);
        }

        @Bean
        ScaleDutyController scaleDutyController(ScaleDuties duties) {
            return new ScaleDutyController(duties);
        }

        @Bean
        PrivacyTrainingController privacyTrainingController(PrivacyTrainings trainings) {
            return new PrivacyTrainingController(trainings);
        }

        @Bean
        ReviewController reviewController(AccessReviews accessReviews, AccountReviews accountReviews,
                DormantAccounts dormantAccounts, PlanReviews planReviews, ReviewExports exports,
                ReviewRecords records) {
            return new ReviewController(accessReviews, accountReviews, dormantAccounts, planReviews, exports,
                    records);
        }
    }
}
