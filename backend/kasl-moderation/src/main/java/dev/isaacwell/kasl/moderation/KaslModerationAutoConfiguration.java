package dev.isaacwell.kasl.moderation;

import java.util.Objects;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import dev.isaacwell.kasl.moderation.internal.ReportObjectionSettingsController;
import dev.isaacwell.kasl.moderation.internal.ReportObjectionReferrerFilter;
import dev.isaacwell.kasl.moderation.internal.ReportObjectionPages;
import dev.isaacwell.kasl.moderation.internal.ReportObjectionAdmin;
import dev.isaacwell.kasl.moderation.internal.ReportObjections;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import dev.isaacwell.kasl.autoconfigure.KaslEnvironment;
import dev.isaacwell.kasl.moderation.internal.ReportLocations;
import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.moderation.internal.CopyrightSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.auth.AdminMenu;
import dev.isaacwell.kasl.auth.AdminMenuGroup;
import dev.isaacwell.kasl.auth.AdminMenuProvider;
import dev.isaacwell.kasl.autoconfigure.KaslAuditAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslAuthAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslMailAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.autoconfigure.KaslRateLimitAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslReplayAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSchedulingAutoConfiguration;
import dev.isaacwell.kasl.autoconfigure.KaslSecurityAutoConfiguration;
import dev.isaacwell.kasl.compliance.ComplianceDefaults;
import dev.isaacwell.kasl.compliance.PublicHolidays;
import dev.isaacwell.kasl.files.FileCopyGuard;
import dev.isaacwell.kasl.files.FileUploads;
import dev.isaacwell.kasl.files.FileVault;
import dev.isaacwell.kasl.files.StoredFileOperations;
import dev.isaacwell.kasl.i18n.KaslLocales;
import dev.isaacwell.kasl.i18n.MessageBasenames;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.legal.RetentionSettingSource;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.moderation.internal.CopyrightAgentAdmin;
import dev.isaacwell.kasl.moderation.internal.CopyrightAgentController;
import dev.isaacwell.kasl.moderation.internal.CopyrightPublicPages;
import dev.isaacwell.kasl.moderation.internal.DueCount;
import dev.isaacwell.kasl.moderation.internal.LegalDeadlines;
import dev.isaacwell.kasl.moderation.internal.LegalRequestController;
import dev.isaacwell.kasl.moderation.internal.LegalRequestFiles;
import dev.isaacwell.kasl.moderation.internal.LegalRequestHoldTargetSearch;
import dev.isaacwell.kasl.moderation.internal.LegalRequestRecords;
import dev.isaacwell.kasl.moderation.internal.LegalRequests;
import dev.isaacwell.kasl.moderation.internal.ModerationHoldSnapshots;
import dev.isaacwell.kasl.moderation.internal.ModerationRekeyTargets;
import dev.isaacwell.kasl.moderation.internal.ReportTransfers;
import dev.isaacwell.kasl.moderation.internal.ReportAutoBlockAlerts;
import dev.isaacwell.kasl.moderation.internal.ReportContacts;
import dev.isaacwell.kasl.moderation.internal.ReportController;
import dev.isaacwell.kasl.moderation.internal.ReportDeadlineAlerts;
import dev.isaacwell.kasl.moderation.internal.ReportFileCopyGuard;
import dev.isaacwell.kasl.moderation.internal.ReportHoldTargetSearch;
import dev.isaacwell.kasl.moderation.internal.ReportJobs;
import dev.isaacwell.kasl.moderation.internal.ReportMails;
import dev.isaacwell.kasl.moderation.internal.ReportRecords;
import dev.isaacwell.kasl.moderation.internal.ReportRemovals;
import dev.isaacwell.kasl.moderation.internal.ReportReplayHandlers;
import dev.isaacwell.kasl.moderation.internal.ReportReviewAlertType;
import dev.isaacwell.kasl.moderation.internal.ReportTargetSearches;
import dev.isaacwell.kasl.moderation.internal.Reports;
import dev.isaacwell.kasl.forms.EnforcedPrivacyPolicy;
import dev.isaacwell.kasl.policy.PolicyDocuments;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.policy.PolicyKind;
import dev.isaacwell.kasl.publishing.ContentPurges;
import dev.isaacwell.kasl.publishing.ContentVisibility;
import dev.isaacwell.kasl.publishing.internal.MembersOnlyTables;
import dev.isaacwell.kasl.replay.ReplayFinisher;
import dev.isaacwell.kasl.replay.ReplayHandler;
import dev.isaacwell.kasl.replay.ReplayLog;
import dev.isaacwell.kasl.retention.HoldTargetReauth;
import dev.isaacwell.kasl.retention.RetentionHoldTargetFinder;
import dev.isaacwell.kasl.retention.RetentionHoldType;
import dev.isaacwell.kasl.retention.RetentionHoldOperations;
import dev.isaacwell.kasl.retention.RestoredHoldGrace;
import dev.isaacwell.kasl.retention.RetentionTables;
import dev.isaacwell.kasl.review.LaunchStep;
import dev.isaacwell.kasl.review.LaunchStepDuty;
import dev.isaacwell.kasl.review.LaunchStepProvider;
import dev.isaacwell.kasl.review.LaunchStepStatus;
import dev.isaacwell.kasl.review.ReviewAlert;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.review.WeeklyCount;
import dev.isaacwell.kasl.review.WeeklyCountProvider;
import dev.isaacwell.kasl.review.WorkCalendar;
import dev.isaacwell.kasl.security.ClientIpResolver;
import dev.isaacwell.kasl.security.IpHasher;
import dev.isaacwell.kasl.security.KeyedHasher;
import dev.isaacwell.kasl.security.PermissionAction;
import dev.isaacwell.kasl.security.PublicEndpoint;
import dev.isaacwell.kasl.security.PublicEndpointProvider;
import dev.isaacwell.kasl.security.RateLimitPolicy;
import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RekeyTarget;
import dev.isaacwell.kasl.security.RekeyTargetProvider;
import dev.isaacwell.kasl.security.ServerKeys;
import dev.isaacwell.kasl.settings.SettingKey;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import java.net.URI;
import java.time.Clock;
import java.time.Period;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import dev.isaacwell.kasl.i18n.TypeNameSource;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 신고·임시조치·불법촬영물 선택 모듈({@code kasl-moderation})의 자동 구성. 회원 모듈과 따로 둔다: 회원 모듈이 없는 사이트의 비회원 댓글에도 정보통신망법 제44조의2와 전기통신사업법
 * 제22조의5의 절차가 필요하고, 이용자 글이 없는 사이트는 이 모듈을 받지 않는다. 회원 모듈과 댓글 모듈이 이 모듈에 의존한다.
 *
 * <p>
 * 신고를 받을 콘텐츠는 기능이 {@link ReportTarget} 빈으로 등록한다. 등록한 것이 없으면 관리자 메뉴와 처리방침 사실을 내지 않는다(API는 있지만 모든 종류가 400이다). 회원을 아는
 * 일(로그인한 신고인, 회원 게시자·신고인의 알림 주소)은 회원 모듈의 {@link ReportParticipants}가 한다. 키(IP 해시, 연락처 암호화)는 코어 서버 키에서 파생한다: 운영 비밀 값을
 * 늘리지 않는다.
 */
@AutoConfiguration(after = {KaslAuthAutoConfiguration.class, KaslMailAutoConfiguration.class,
        KaslReplayAutoConfiguration.class, KaslAuditAutoConfiguration.class,
        KaslRateLimitAutoConfiguration.class}, before = {KaslSecurityAutoConfiguration.class,
                KaslSchedulingAutoConfiguration.class})
@ConditionalOnBean({ServerKeys.class, MailOutbox.class, AuditLog.class})
@EnableConfigurationProperties(ReportProperties.class)
@ModuleApi
public class KaslModerationAutoConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(KaslModerationAutoConfiguration.class);

    /** 문구 사전의 기본 이름. */
    public static final String MESSAGE_BASENAME = "messages/kasl-moderation";

    /** 신고 처리 메뉴의 순서(운영 구역). */
    static final int MENU_ORDER = 310;

    private static final String DEVELOPMENT_BASE_URL = "http://localhost:8080";

    /** 신고 접수의 횟수 제한: IP별 10분 5건. */
    private static final RateLimitPolicy REPORT_POLICY = RateLimitPolicy.of("report", 5, Duration.ofMinutes(10));

    /** 정식 신고서 접수의 횟수 제한. */
    private static final RateLimitPolicy REPORT_FORMAL_POLICY = RateLimitPolicy.of("report-formal", 5,
            Duration.ofMinutes(10));

    /** 게시자의 의견 제출의 횟수 제한. */
    private static final RateLimitPolicy REPORT_OBJECTION_POLICY = RateLimitPolicy.of("report-objection", 5,
            Duration.ofMinutes(10));

    /** 비회원 신고인 IP 해시의 키 용도. */
    static final String IP_HASH_PURPOSE = "kasl.report.ip-hash";

    /** 정식 신고의 접수 안내 메일 한도를 세는 주소 키의 용도. */
    static final String MAIL_LIMIT_PURPOSE = "kasl.report.mail-limit";

    @Bean
    MessageBasenames moderationMessageBasenames() {
        return () -> List.of(MESSAGE_BASENAME);
    }

    @Bean
    ReportContacts reportContacts(ServerKeys keys, JdbcClient jdbcClient, Clock clock) {
        return new ReportContacts(ModerationRekeyTargets.sealer(keys), jdbcClient, clock);
    }

    /** 마스터 키를 변경해도 신고인과 기관 요청의 연락처를 계속 읽는다. */
    @Bean
    RekeyTargetProvider moderationRekeyTargets(ServerKeys keys, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager) {
        List<RekeyTarget> targets = ModerationRekeyTargets.of(ModerationRekeyTargets.sealer(keys), jdbcClient,
                transactionManager);
        return () -> targets;
    }

    @Bean
    ReportMails reportMails(MailComposer composer, MailOutbox outbox, KaslLocales locales, TypeNames typeNames,
            MessageSource messages, ObjectProvider<PolicyDocuments> policyDocuments) {
        return new ReportMails(composer, outbox, locales, typeNames, messages, () -> {
            PolicyDocuments documents = policyDocuments.getIfAvailable();
            return documents != null && documents.hasCurrent(PolicyKind.TERMS);
        });
    }

    /**
     * 신고 하나를 자동 삭제 보류의 대상으로 등록한다: 근거가 "기타"면 신고인 IP 해시·연락처·신고 기록의 파기가 건너뛰고, 영장·법원 명령이나 법령상 보존 의무면 등록할 때 신고 기록과 풀어 낸 연락처를
     * 사본으로 뜬다. 보류 등록 화면에서 신고를 신고 내용·위치·요청 기관으로 찾는다. 신고된 위치(주소), 접수일과 신고 내용 앞부분을 보인다. 신고인의 연락처는 암호문이라 찾지 않는다.
     */
    @Bean
    RetentionHoldType reportRetentionHoldType(JdbcClient jdbcClient, ServerKeys keys) {
        return RetentionHoldType.of(Reports.RETENTION_TYPE, "kasl.report.retention-type", HoldTargetReauth.NOT_REQUIRED,
                ReportHoldTargetSearch.create(jdbcClient),
                ModerationHoldSnapshots.reports(jdbcClient, ModerationRekeyTargets.sealer(keys)));
    }

    /** 신고 테이블은 신고의 보류 종류로 지킨다: 신고 행, 신고인 연락처, 조치에 대한 게시자의 의견. */
    @Bean
    RetentionTables reportRetentionTables(
            @Qualifier("reportRetentionHoldType") RetentionHoldType reportRetentionHoldType) {
        return RetentionTables.heldBy(reportRetentionHoldType, "kasl.report", "kasl.report_contact",
                "kasl.report_objection");
    }

    /**
     * 기관 요청·게시중단 요청 하나를 자동 삭제 보류의 대상으로 등록한다: 보관 기간이 지난 처리 기록, 요청자 연락처, 받은 서류의 파기가 건너뛰고(근거가 "기타"일 때), 그 요청으로 막은 신고 행도
     * 지우지 않는다. 영장·법원 명령이나 법령상 보존 의무면 요청 기록과 연락처, 받은 서류를 사본으로 뜬다. 보류 등록 화면에서 요청한 곳·문서 번호·저작물·요청 내용으로 찾는다. 본인이 지우는 경로가 없어
     * 본인 삭제를 미루는 처리기는 없다.
     */
    @Bean
    RetentionHoldType legalRequestRetentionHoldType(JdbcClient jdbcClient, MessageSource messages, ServerKeys keys,
            ObjectProvider<LegalRequests> legalRequests) {
        return RetentionHoldType
                .of(LegalRequests.RETENTION_TYPE, "kasl.legal-request.retention-type", HoldTargetReauth.NOT_REQUIRED,
                        new LegalRequestHoldTargetSearch(jdbcClient, messages),
                        ModerationHoldSnapshots.legalRequests(jdbcClient, ModerationRekeyTargets.sealer(keys)))
                // 글을 나누는 쪽과 같은 행을 잠근다: 나누는 중에 등록한 보류에서 옮겨진 글이 빠지지 않는다
                .lockedBy(id -> legalRequests.getObject()
                        .lockForHold(id));
    }

    /**
     * 기관 요청·게시중단 요청의 기록: 요청 행과 딸린 대상·사건·연락처·서류 표는 기관 요청의 보류 종류로 지킨다. 분쟁·소송이면 요청 자체에 붙잡아 둘 이유와 다시 확인할 날을 적는 길도 그대로 있다.
     */
    @Bean
    RetentionTables legalRequestRetentionTables(
            @Qualifier("legalRequestRetentionHoldType") RetentionHoldType legalRequestRetentionHoldType) {
        return RetentionTables.heldBy(legalRequestRetentionHoldType, "kasl.legal_request",
                "kasl.legal_request_target", "kasl.legal_request_event", "kasl.legal_request_contact",
                "kasl.legal_request_file");
    }

    /**
     * 신고와 임시조치. 신고를 받을 콘텐츠는 기능이 {@link ReportTarget} 빈으로 등록한다. 코어의 영구 삭제 전 확인 장치({@code ContentPurgeGuard})이기도 하다: 처리
     * 중인 신고가 있는 글은 휴지통에서 영구 삭제되지 않고 남는다.
     */
    @Bean
    Reports reports(ObjectProvider<ReportTarget> targets, ObjectProvider<ReportParticipants> participants,
            ReportMails mails, ServerKeys keys, ReportContacts contacts, AuditLog auditLog, ReplayLog replayLog,
            RateLimiter rateLimiter, ObjectProvider<ContentPurges> purges,
            ObjectProvider<RetentionHoldOperations> retentionHolds, RestoredHoldGrace holdGrace,
            ObjectProvider<StoredFileOperations> files, ObjectProvider<OpsAlerts> opsAlerts, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager,
            Clock clock, KaslProperties kaslProperties, ObjectProvider<SiteLegalProfiles> legal, TypeNames typeNames,
            ObjectProvider<Settings> settings, ObjectProvider<RetentionChoices> retention,
            ObjectProvider<ReportAutoBlockAlerts> autoBlockAlerts,
            ObjectProvider<ReportDeadlineAlerts> deadlineAlerts, ReportProperties properties,
            ObjectProvider<ReportLocationHosts> locationHosts, ReportObjections objections) {
        URI configured = kaslProperties.site()
                .baseUrl();
        String siteUrl = configured == null ? DEVELOPMENT_BASE_URL : configured.toString();
        String baseUrl = siteUrl.endsWith("/") ? siteUrl.substring(0, siteUrl.length() - 1) : siteUrl;
        ReportLocations locations = new ReportLocations(baseUrl, locationHosts.getIfAvailable(() -> ReportLocations
                .listed(properties.locationHosts())), kaslProperties.environment() == KaslEnvironment.PRODUCTION);
        // 신고 대상은 처음 쓸 때 꺼낸다: 신고 대상인 기능이 ReportLookup을 주입받아도 빈이 순환하지 않는다
        return new Reports(() -> targets.orderedStream()
                .toList(), participants.getIfAvailable(), mails, new IpHasher(keys, IP_HASH_PURPOSE), contacts,
                auditLog, replayLog, rateLimiter, new KeyedHasher(keys, MAIL_LIMIT_PURPOSE),
                () -> ReportSettings.autoBlockLimits(settings.getIfAvailable()),
                // 코어의 영구 삭제 확인은 쓸 때 꺼낸다: 코어가 이 빈을 확인 장치(ContentPurgeGuard)로 꺼낸다
                purges::getIfAvailable, retentionHolds::getIfAvailable, holdGrace,
                // 신고 삭제는 보류가 있어도 평소대로 지운다. 불법촬영물등이면 같은 이미지 격리와 사본의 열람 제한
                new ReportRemovals(retentionHolds::getIfAvailable, files::getIfAvailable, jdbcClient),
                opsAlerts.getIfAvailable(), autoBlockAlerts.getIfAvailable(),
                // 알림은 기관 요청을 거쳐 이 빈을 사용하므로 쓸 때 꺼낸다
                () -> deadlineAlerts.getObject()
                        .alertNotBlockedNow(),
                jdbcClient,
                new TransactionTemplate(
                        transactionManager),
                clock, reportRecordRetention(retention), illegalFilmingRecordRetention(retention), baseUrl, locations,
                objections,
                // 아청법 제34조 ②의 신고의무 기관이면 성착취물 신고의 삭제에 수사기관 신고 기록을 받는다
                () -> {
                    SiteLegalProfiles profiles = legal.getIfAvailable();
                    return profiles == null || profiles.current()
                            .childProtectionReporter();
                },
                // 사전조치의무사업자(질문 7이 "예"만)면 결과 통지 기한의 두 번째 연장을 거부한다
                () -> {
                    SiteLegalProfiles profiles = legal.getIfAvailable();
                    return profiles != null && profiles.current()
                            .preventiveMeasureDuty();
                },
                // 부가통신사업자가 아니면 심의를 요청하지 않고 관리자가 직접 판단한다
                () -> {
                    SiteLegalProfiles profiles = legal.getIfAvailable();
                    return profiles != null && profiles.current()
                            .illegalFilmingReview();
                },
                // 막은 글의 제목을 신고 목록에 보일지 (기본 숨김)
                typeNames, () -> {
                    Settings stored = settings.getIfAvailable();
                    return stored != null && stored.get(ReportSettings.SHOW_BLOCKED_TITLES);
                });
    }

    /** 조치에 대한 게시자의 의견. 받는 방법은 관리자가 사이트 설정에서 정한다. */
    @Bean
    ReportObjections reportObjections(JdbcClient jdbcClient, ObjectProvider<Settings> settings,
            ReportProperties properties) {
        return new ReportObjections(jdbcClient, () -> ReportSettings.objectionRules(settings.getIfAvailable(),
                properties.objection()
                        .pagePath()));
    }

    /** 게시자의 의견을 받는 방법의 폼: 방법과 날수를 함께 검사한다. */
    @Bean
    ReportObjectionAdmin reportObjectionAdmin(ObjectProvider<Settings> settings, ReportProperties properties,
            ObjectProvider<RetentionChoices> retention) {
        return new ReportObjectionAdmin(settings::getIfAvailable, ReportSettings.OBJECTION_CHANNEL,
                ReportSettings.OBJECTION_REMOVAL_DAYS, properties.objection()
                        .pagePath(),
                reportRecordRetention(retention));
    }

    /** 불법촬영물 등 신고를 접수하면서 바로 차단한 것의 운영 알림. 운영 알림이 없는 구성에는 없다. */
    @Bean
    @ConditionalOnBean(OpsAlerts.class)
    ReportAutoBlockAlerts reportAutoBlockAlerts(JdbcClient jdbcClient, OpsAlerts opsAlerts, AuditLog auditLog,
            PlatformTransactionManager transactionManager, Clock clock) {
        return new ReportAutoBlockAlerts(jdbcClient, opsAlerts, auditLog, new TransactionTemplate(transactionManager),
                clock);
    }

    /** 바로 차단한 것의 알림 대기열은 메일을 보낼 때까지만 있는 시각이라 보류하지 않는다. */
    @Bean
    RetentionTables reportAlertRetentionTables() {
        return RetentionTables.notHeld("불법촬영물 등 신고로 바로 차단한 시각만 둔다. 5분마다 운영 알림 메일을 보내면서 지운다",
                "kasl.report_auto_block_alert");
    }

    /** 신고가 걸린 글의 이미지로는 다른 글에 쓸 사본을 만들지 않는다. 코어의 사본 만들기가 이 확인을 지난다. */
    @Bean
    FileCopyGuard reportFileCopyGuard(JdbcClient jdbcClient, Reports reports) {
        return new ReportFileCopyGuard(jdbcClient, reports::fileOwner);
    }

    /** 신고가 처리 중인 동안 내용 고치기를 막는 확인. 신고를 받는 기능이 고치는 모든 경로에서 부른다. */
    @Bean
    ReportEdits reportEdits(ReportLookup reports) {
        return new ReportEdits(reports);
    }

    /** 신고 기능의 사이트 설정: 막은 글의 제목 보이기, 불법촬영물 등 신고로 바로 막는 수의 상한, 저작권 수령인. 기관 요청의 보관 기간은 설정 파일에 있다. */
    @Bean
    SettingDefinitions reportSettingDefinitions(ObjectProvider<Reports> reports,
            ObjectProvider<ReportParticipants> participants) {
        List<SettingKey<?>> keys = new ArrayList<>(ReportSettings.all());
        keys.addAll(CopyrightSettings.all());
        return SettingDefinitions.of(keys, key -> {
            if (!ReportSettings.all()
                    .contains(key)) {
                return true;
            }
            // 회원이 없는 사이트에는 회원 신고의 상한을 보이지 않는다
            return !reports.getObject()
                    .targetTypes()
                    .isEmpty()
                    && (!key.equals(ReportSettings.MEMBER_AUTO_BLOCK_PER_DAY) || participants.getIfAvailable() != null);
        });
    }

    /**
     * 기관 등의 요청 기한의 말일 판단 (민법 제161조). 휴일 표가 있으면 그 표의 공휴일을, 없으면 「관공서의 공휴일에 관한 규정」의 규칙으로 계산한 공휴일을 쓴다.
     */
    @Bean
    LegalDeadlines legalDeadlines(ObjectProvider<WorkCalendar> calendar) {
        return new LegalDeadlines(day -> {
            WorkCalendar found = calendar.getIfAvailable();
            if (found != null) {
                return found.isStatutoryHoliday(day);
            }
            return PublicHolidays.covers(day.getYear()) && PublicHolidays.of(day.getYear(),
                    ComplianceDefaults.ELECTION_DAYS.keySet())
                    .stream()
                    .anyMatch(holiday -> holiday.date()
                            .equals(day));
        });
    }

    /** 기관 등의 게시물 삭제 요청과 저작권 게시중단. 연락처는 신고 연락처와 같은 키로 암호화한다. */
    @Bean
    LegalRequests legalRequests(Reports reports, ReportMails mails, LegalRequestFiles files, ServerKeys keys,
            AuditLog auditLog, LegalDeadlines deadlines, ObjectProvider<Settings> settings,
            ObjectProvider<RetentionHoldOperations> retentionHolds, RestoredHoldGrace holdGrace, JdbcClient jdbcClient,
            PlatformTransactionManager transactionManager, Clock clock, ObjectProvider<RetentionChoices> retention) {
        RetentionChoices choices = retention.getIfAvailable();
        // 처리 경과는 처리 기록의 기간, 연락처·서류는 따로 고른 달 수다. 운영 주체의 법적 성격의 구성이 없는 좁은 테스트 구성에서는 처리 경과는
        // 권장값이고 연락처·서류는 지우지 않는다
        Period records = choices == null
                ? Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS)
                : choices.processingRecords();
        Period documents = choices == null ? null : choices.requireRequestDocuments();
        return new LegalRequests(reports, mails, files, ModerationRekeyTargets.sealer(keys), auditLog, deadlines,
                settings::getIfAvailable, records, documents, retentionHolds::getIfAvailable, holdGrace, jdbcClient,
                new TransactionTemplate(
                        transactionManager),
                clock);
    }

    /** 저작권 수령인 폼: 수령인 칸을 한 트랜잭션에서 검사하고 바꾼다. */
    @Bean
    CopyrightAgentAdmin copyrightAgentAdmin(ObjectProvider<Settings> settings, MessageSource messages) {
        return new CopyrightAgentAdmin(settings::getIfAvailable, messages);
    }

    /** 기관 요청의 처리 기록 내려받기(근거 열). */
    @Bean
    LegalRequestRecords legalRequestRecords(LegalRequests requests, MessageSource messages, TypeNames typeNames,
            JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        return new LegalRequestRecords(requests, messages, typeNames, jdbcClient, readOnly);
    }

    /** 기관 요청에 받은 서류(요청서·재개 요청서·소명 자료)의 암호화 보관. */
    @Bean
    LegalRequestFiles legalRequestFiles(ObjectProvider<FileVault> vault, ObjectProvider<FileUploads> uploads,
            AuditLog auditLog, JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        return new LegalRequestFiles(vault::getIfAvailable, uploads::getIfAvailable, auditLog, jdbcClient,
                new TransactionTemplate(transactionManager), clock);
    }

    /**
     * 회원만 보는 신고 대상({@link ReportTarget#visibility()}가 {@code ContentVisibility.membersOnly(…)})의 테이블을 코어에 알린다. 코어가 공개
     * 노출 경로에서 그 테이블을 읽는 SQL을 막고, 같은 이름의 파일 소유자 종류의 파일을 공개하지 않는다. 대상은 쓸 때 꺼낸다.
     */
    @Bean
    MembersOnlyTables.Source reportTargetMembersOnlyTables(ObjectProvider<ReportTarget> targets) {
        return () -> {
            Map<String, ContentVisibility> visibilities = new LinkedHashMap<>();
            targets.orderedStream()
                    .forEach(target -> visibilities.put(target.type(), target.visibility()));
            return visibilities;
        };
    }

    /**
     * 신고 대상의 종류 이름({@link ReportTarget#nameKey()})과 신고의 이름을 공용 도우미에 알린다. 대상은 쓸 때 꺼낸다(대상인 기능이 이 모듈의 빈을 주입받는다).
     */
    @Bean
    TypeNameSource reportTypeNames(ObjectProvider<ReportTarget> targets) {
        return () -> {
            Map<String, String> keys = new LinkedHashMap<>();
            targets.orderedStream()
                    .forEach(target -> {
                        String key = target.nameKey();
                        if (key != null) {
                            keys.put(target.type(), key);
                        }
                    });
            return keys;
        };
    }

    /**
     * 신고 대상의 종류가 규칙을 어기거나 겹치거나, 받지 않는 사유와 접수할 때의 처리를 잘못 선언했으면 앱이 시작할 때 막는다(신고 대상은 늦게 꺼낸다). 불법촬영물 등 신고를 접수하면서 차단하지 않는
     * 종류는 시작 로그에 남긴다.
     */
    @Bean
    SmartInitializingSingleton reportTargetCheck(Reports reports) {
        return () -> {
            reports.targetTypes();
            reports.alertOnReceiptTypes()
                    .forEach(type -> LOG.info("신고 대상 {}: 불법촬영물 등 신고를 접수하면서 차단하지 않고 운영 알림 이메일로 바로 알립니다. 이유: {}",
                            type.type(),
                            type.reason()));
        };
    }

    /** 신고 기록 목록 내려받기. */
    @Bean
    ReportRecords reportRecords(Reports reports, ReportContacts contacts, MessageSource messages,
            JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            ObjectProvider<ReportParticipants> participants) {
        TransactionTemplate readOnly = new TransactionTemplate(transactionManager);
        readOnly.setReadOnly(true);
        return new ReportRecords(reports, contacts, messages, jdbcClient, readOnly, participants.getIfAvailable());
    }

    /**
     * 신고 처리 메뉴. 신고한 사람이 누구인지는 목록·상세에 내지 않지만, 정식 신고인의 정보(성명·연락처)를 보거나 내려받을 수 있어 개인정보 처리 메뉴다. 신고를 받는 콘텐츠가 없는 사이트에는 내지
     * 않는다.
     */
    @Bean
    AdminMenuProvider reportMenu(Reports reports) {
        return new AdminMenuProvider() {

            @Override
            public List<AdminMenu> adminMenus() {
                return reports.targetTypes()
                        .isEmpty()
                                ? List.of()
                                : List.of(AdminMenu
                                        .core(ReportLookup.MENU, "kasl.report.menu", AdminMenuGroup.ENGAGEMENT,
                                                PermissionAction.VIEW, PermissionAction.UPDATE,
                                                PermissionAction.EXPORT)
                                        .withPersonalData()
                                        .withOrder(MENU_ORDER));
            }

            // 메뉴를 내지 않을 때도 신고·기관 요청 API는 이 메뉴 키로 선언돼 있다. 그동안은 최고관리자만 부른다
            @Override
            public List<String> withheldMenuKeys() {
                return reports.targetTypes()
                        .isEmpty() ? List.of(ReportLookup.MENU) : List.of();
            }
        };
    }

    /**
     * 처리방침에 적히는 사실: 신고를 받는 콘텐츠가 있는 사이트만 불법촬영물 정식 신고인 정보(처리 완료일부터 3년), 심의 요청 때 방송미디어통신심의위원회 제공 가능(부가통신사업자만), 권리침해 신고 비회원
     * 이메일(처리 완료 뒤 5일), 기관 요청·저작권 게시중단의 요청자 연락처와 요청서 사본의 보관 기간과 고른 이유(설정 파일의 값), 신고 기록(처리 기록의 기간, 사전조치의무사업자의 불법촬영물등 신고는
     * 3년 하한)과 신고인 IP 해시의 보관 기간. 신고 기록의 이유는 처리 기록의 이유라 코어가 낸다. 신고를 받는 콘텐츠의 종류는 이용약관이 쓴다.
     */
    @Bean
    PolicyFactProvider reportPolicyFacts(Reports reports, LegalRequests legalRequests,
            ReportObjections objections, ObjectProvider<RetentionChoices> retention) {
        return () -> {
            if (reports.targetTypes()
                    .isEmpty()) {
                return List.of();
            }
            Integer documentMonths = legalRequests.retention()
                    .documentsMonths();
            List<PolicyFact> facts = new ArrayList<>(List.of(
                    // 이용약관을 만들고 시행해야 하는 사이트인지를 정한다: 조치의 내용과 절차를 미리 약관에 밝혀야 한다(정보통신망법 제44조의2 ⑤)
                    PolicyFact.of("report.targets", String.join(",", new TreeSet<>(reports.targetTypes()))),
                    PolicyFact.of("report.illegal-filming-reporter", ReportContacts.FORMAL_RETENTION
                            .toString() + ";consent-" + reports.formalConsentVersion()),
                    PolicyFact.of("report.rights-email", ReportContacts.RIGHTS_EMAIL_RETENTION.toString()
                            + ";consent-" + ReportContacts.RIGHTS_CONSENT_VERSION),
                    PolicyFact.of("legal-request.documents", documentMonths == null
                            ? "UNSET"
                            : Period.ofMonths(documentMonths)
                                    .toString()),
                    // 모든 신고의 기록(처리 완료일부터 고른 기간)과 신고인 IP 해시(처리 뒤 5일)와 불법촬영물등 신고에
                    // 적용하는 기간(사전조치의무사업자의 3년 하한. 바뀌면 처리방침의 "갱신 필요"가 뜬다): 처리방침의 신고 행
                    PolicyFact.of("report.records", reports.recordRetention()
                            .toString() + ";" + ComplianceDefaults.MEMBER_REPORT_IP_HASH_RETENTION_MAX.toString() + ";"
                            + reports.illegalFilmingRecordRetention()
                                    .toString())));
            if (objections.enabled()) {
                // 의견은 신고 기록과 함께 지우므로 보관 기간이 같다
                facts.add(PolicyFact.of("report.objections", reports.recordRetention()
                        .toString()));
            }
            if (reports.reviewProvision()) {
                facts.add(PolicyFact.of("report.review-provision", "kcsc"));
            }
            RetentionChoices choices = retention.getIfAvailable();
            String reason = choices == null ? null : choices.requestDocumentsReason();
            if (reason != null) {
                facts.add(PolicyFact.of(RetentionChoices.FACT_REQUEST_DOCUMENTS_REASON, reason));
            }
            return facts;
        };
    }

    /**
     * 시작할 때 감사 로그에 남기는 신고 모듈의 보관 기간 설정: 불법촬영물등 신고에 적용하는 해 수(처리 기록의 값, 사전조치의무사업자는 3년 하한)와 기관 요청 연락처·서류의 달 수와 이유. 처리 기록의
     * 고른 값과 이유는 코어가 남긴다.
     */
    @Bean
    RetentionSettingSource reportRetentionSettings(Reports reports, LegalRequests legalRequests,
            ObjectProvider<RetentionChoices> retention) {
        return () -> {
            RetentionChoices choices = retention.getIfAvailable();
            Integer documentMonths = legalRequests.retention()
                    .documentsMonths();
            return List.of(
                    new RetentionSettingSource.Setting(RetentionChoices.SETTING_RECORDS_APPLIED_ILLEGAL_FILMING_REPORT,
                            Integer.toString(reports.illegalFilmingRecordRetention()
                                    .getYears())),
                    new RetentionSettingSource.Setting(RetentionChoices.SETTING_REQUEST_DOCUMENTS_MONTHS,
                            documentMonths == null ? null : Integer.toString(documentMonths)),
                    new RetentionSettingSource.Setting(RetentionChoices.SETTING_REQUEST_DOCUMENTS_REASON,
                            choices == null ? null : choices.requestDocumentsReason()));
        };
    }

    /**
     * 처리가 끝난 신고의 보관 기간: 사이트가 고른 처리 기록의 기간. 운영 주체의 법적 성격의 구성이 없는 좁은 테스트 구성에서는 권장값이다.
     */
    private static Period reportRecordRetention(ObjectProvider<RetentionChoices> retention) {
        RetentionChoices choices = retention.getIfAvailable();
        return choices == null
                ? Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS)
                : choices.processingRecords();
    }

    /**
     * 처리가 끝난 불법촬영물등 신고의 보관 기간: 처리 기록의 기간. 사전조치의무사업자면 3년보다 짧게 골라도 3년이다(시작을 막지 않고, 불법촬영물등 신고에만 건다). 고른 값과 다르면 시작 로그에 둘 다
     * 남긴다.
     */
    private static Period illegalFilmingRecordRetention(ObjectProvider<RetentionChoices> retention) {
        RetentionChoices choices = retention.getIfAvailable();
        if (choices == null) {
            return Period.ofYears(RetentionChoices.RECOMMENDED_RECORD_YEARS);
        }
        Period applied = choices.illegalFilmingReportRecords();
        if (!applied.equals(choices.processingRecords())) {
            LOG.info("신고 기록 보관 기간: 고른 값 {}년. 사전조치의무사업자라 불법촬영물등 신고는 불법촬영물등 유통방지 고시 제5조 ④에 따라 {}년, 그 밖의 신고는 고른 값",
                    choices.processingRecords()
                            .getYears(),
                    applied.getYears());
        }
        return applied;
    }

    /** 예약 작업(바로 차단한 신고의 알림 5분마다, 신고 기록 파기 매시 40분, 기관 요청 매시 45분). 테스트에서는 스케줄러가 꺼져 있어도 빈은 있다. */
    @Bean
    ReportJobs reportJobs(Reports reports, ReportDeadlineAlerts deadlineAlerts, LegalRequests legalRequests,
            ObjectProvider<ReportAutoBlockAlerts> autoBlockAlerts) {
        return new ReportJobs(reports, deadlineAlerts, legalRequests, autoBlockAlerts.getIfAvailable());
    }

    /** 늦어지는 신고의 알림: 바로 막지 않은 불법촬영물 등 신고, 판단을 기다린 지 오래된 신고, 결과 통지 기한이 닥친 정식 신고, 백업에서 복원한 저작권 게시중단. */
    @Bean
    ReportDeadlineAlerts reportDeadlineAlerts(JdbcClient jdbcClient, LegalRequests legalRequests,
            ObjectProvider<RepeatedOpsAlerts> opsAlerts, Clock clock) {
        return new ReportDeadlineAlerts(jdbcClient, legalRequests, opsAlerts.getIfAvailable(), clock);
    }

    @Bean
    ReplayHandler reportBlockReplayHandler(Reports reports) {
        return ReportReplayHandlers.block(reports);
    }

    @Bean
    ReplayHandler reportRemoveReplayHandler(Reports reports) {
        return ReportReplayHandlers.remove(reports);
    }

    /** 마무리: 이의신청을 기다리는 선관위 "삭제" 요청의 기간을 새로 재게 한다. */
    @Bean
    @Order(100)
    ReplayFinisher legalRequestObjectionReplayFinisher(LegalRequests legalRequests) {
        return ReportReplayHandlers.objectionDeadlines(legalRequests);
    }

    /** 마무리: 재개예정일을 기다리는 저작권 게시중단에서 사라진 소송 제기 통보를 확인하게 한다. */
    @Bean
    @Order(100)
    ReplayFinisher legalRequestCopyrightReplayFinisher(LegalRequests legalRequests) {
        return ReportReplayHandlers.copyrightResumes(legalRequests);
    }

    /** 대시보드의 "이번 주": 신고 메뉴를 볼 수 있는 관리자에게 새로 접수한 신고의 수. 신고를 받는 대상이 없으면 내지 않는다. */
    @Bean
    WeeklyCountProvider reportWeeklyCounts(Reports reports) {
        return (admin, since) -> !reports.targetTypes()
                .isEmpty() && admin.has(ReportLookup.MENU, PermissionAction.VIEW)
                        ? List.of(new WeeklyCount("reports-received", "kasl.report.dashboard.received",
                                reports.receivedSince(since), "reports"))
                        : List.of();
    }

    /**
     * 사이트 공개 준비의 저작권 수령인 단계. 저작권법 제103조 ④가 수령인을 지정해 공지하라고 하므로 법정 의무이고 미룰 수 없다. 판정은 점검 알림 "저작권 수령인"과 같다
     * ({@link LegalRequests#agentUnset()}). 그 알림은 최고관리자의 할 일에서 빠지고 신고 담당자의 알림에는 그대로 남는다.
     */
    @Bean
    LaunchStepProvider copyrightAgentLaunchStep(LegalRequests legalRequests) {
        return () -> List.of(new LaunchStep("copyright-agent", 800, LaunchStepDuty.REQUIRED,
                "kasl.launch.step.copyright-agent", "kasl.launch.basis.copyright-103-4", "site-settings-copyright",
                List.of(ReportReviewAlertType.COPYRIGHT_AGENT_UNSET), () -> legalRequests.agentUnset()
                        ? LaunchStepStatus.open()
                        : LaunchStepStatus.done()));
    }

    /**
     * 점검 알림: 처리 대기, 즉시 차단의 판단, 바로 막지 않은 불법촬영물 등 신고(자동 차단 상한을 넘음, 관리자가 이미 판단한 글), 임시조치 만료·만료 예정, 결과 통지 기한, 삭제 요청 뒤 오래 보존
     * 중인 신고, 판단을 기다린 지 오래된 신고.
     */
    @Bean
    ReviewAlertProvider reportReviewAlerts(Reports reports, ReportDeadlineAlerts deadlineAlerts,
            LegalRequests legalRequests, ReportObjections objections) {
        return ReviewAlertProvider.of(ReportReviewAlertType.class, () -> {
            List<ReviewAlert> alerts = new ArrayList<>();
            if (reports.targetTypes()
                    .isEmpty()) {
                return alerts;
            }
            ReportDeadlineAlerts.NotBlocked notBlocked = deadlineAlerts.notBlocked();
            addCounted(alerts, ReportReviewAlertType.AUTO_BLOCK_SKIPPED, reports.reviewProvision()
                    ? "over-limit"
                    : "over-limit-no-review", notBlocked.overLimit());
            addCounted(alerts, ReportReviewAlertType.AUTO_BLOCK_SKIPPED, reports.reviewProvision()
                    ? "reviewed-before"
                    : "reviewed-before-no-review", notBlocked.reviewed());
            addCounted(alerts, ReportReviewAlertType.AUTO_BLOCK_SKIPPED, reports.reviewProvision()
                    ? "target-policy"
                    : "target-policy-no-review", notBlocked.targetPolicy());
            if (reports.alertRecipientUnset()) {
                alerts.add(ReviewAlert.of(ReportReviewAlertType.ALERT_RECIPIENT_UNSET, "unset"));
            }
            addCounted(alerts, ReportReviewAlertType.LOCATION_REJECTED, "host", reports.locationRejectedCount());
            addCounted(alerts, ReportReviewAlertType.URGENT, "blocked", reports.urgentCount());
            addCounted(alerts, ReportReviewAlertType.OPEN, "waiting", reports.openCount());
            addCounted(alerts, ReportReviewAlertType.OBJECTION_OPEN, "waiting", objections.openCount());
            addDue(alerts, ReportReviewAlertType.MEASURE_EXPIRED, "decide", reports.expiredMeasures());
            addDue(alerts, ReportReviewAlertType.MEASURE_EXPIRING, "soon", reports.expiringMeasures());
            addDue(alerts, ReportReviewAlertType.NOTICE_DUE, "due", reports.noticesDue());
            Reports.StaleHolds stale = reports.staleHolds();
            if (stale.count() > 0) {
                // 글의 값: 건수, 가장 오래된 삭제 요청이 지난 날수, 심의 회신을 기다리는 건수(심의를 요청하지 않는 사이트에 남은 심의가 없으면 적지 않는다)
                boolean review = reports.reviewProvision() || stale.underReview() > 0;
                alerts.add(new ReviewAlert(ReportReviewAlertType.DELETE_HOLD_STALE, review
                        ? "waiting"
                        : "waiting-no-review", stale.count(), null,
                        List.of(stale.count(), stale.oldestDays(), stale.underReview())));
            }
            ReportDeadlineAlerts.Overdue overdue = deadlineAlerts.overdue();
            if (overdue.total() > 0) {
                // 글의 값: 건수, 불법촬영물 등 신고의 수, 그 밖의 신고의 수, 가장 오래된 것이 지난 날수, 게시자의 의견의 수
                alerts.add(new ReviewAlert(ReportReviewAlertType.OVERDUE, overdue.objections() > 0
                        ? "waiting-objections"
                        : "waiting", overdue.total(), null,
                        List.of(overdue.total(), overdue.illegalFilming(), overdue
                                .other(), overdue.oldestDays(), overdue.objections())));
            }
            addLegalAlerts(alerts, legalRequests.alerts());
            return alerts;
        });
    }

    /** 기관 등의 요청과 저작권 게시중단의 점검 알림. */
    private static void addLegalAlerts(List<ReviewAlert> alerts, LegalRequests.Alerts legal) {
        addDue(alerts, ReportReviewAlertType.LEGAL_REQUEST_DUE, "overdue", legal.overdue());
        addDue(alerts, ReportReviewAlertType.LEGAL_REQUEST_DUE, "due", legal.due());
        // 이의신청은 오늘까지다. 내일은 글이 지워진다
        addDue(alerts, ReportReviewAlertType.ELECTION_DELETE_TOMORROW, "tomorrow", new DueCount(legal
                .electionDeleteTomorrow(), legal.today()));
        addDue(alerts, ReportReviewAlertType.ELECTION_RESTORED, "restored", legal.electionRestored());
        addCounted(alerts, ReportReviewAlertType.ELECTION_OBJECTION_WAITING, "waiting", legal.objectionWaiting());
        addDue(alerts, ReportReviewAlertType.COPYRIGHT_RESUME_DECISION_DUE, "decide", legal.resumeDecision());
        addDue(alerts, ReportReviewAlertType.COPYRIGHT_RESUME_TOMORROW, "tomorrow", new DueCount(legal.resumeTomorrow(),
                legal.today()
                        .plusDays(1)));
        addDue(alerts, ReportReviewAlertType.COPYRIGHT_RESUME_RESTORED, "restored", legal.resumeRestored());
        addCounted(alerts, ReportReviewAlertType.COPYRIGHT_DISPOSITION, "decide", legal.disposition());
        if (legal.agentUnset()) {
            alerts.add(ReviewAlert.of(ReportReviewAlertType.COPYRIGHT_AGENT_UNSET, "unset"));
        }
        addCounted(alerts, ReportReviewAlertType.LEGAL_REQUEST_RETENTION_REVIEW, "review", legal.holdReview());
        addDue(alerts, ReportReviewAlertType.LEGAL_REQUEST_HOLD_RESTORED, "restored", legal.holdRestored());
    }

    private static void addCounted(List<ReviewAlert> alerts, ReportReviewAlertType type, String reason, int count) {
        if (count > 0) {
            alerts.add(ReviewAlert.counted(type, reason, count));
        }
    }

    /** 기한이 있는 일의 알림: 가장 이른 기한을 실어 대시보드의 "기한 임박"에 세어지게 한다. 화면이 날짜를 따로 보이므로 글에는 건수만 넣는다. */
    private static void addDue(List<ReviewAlert> alerts, ReportReviewAlertType type, String reason, DueCount due) {
        if (due.count() > 0) {
            alerts.add(new ReviewAlert(type, reason, due.count(), due.earliest(), List.of(due.count())));
        }
    }

    /** 웹 서버가 뜨는 앱 모드의 API. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        LegalRequestController legalRequestController(LegalRequests requests, LegalRequestFiles files,
                LegalRequestRecords records, MessageSource messages) {
            return new LegalRequestController(requests, files, records, messages);
        }

        /** 사이트 설정 "저작권" 탭의 수령인 폼 API. */
        @Bean
        CopyrightAgentController copyrightAgentController(CopyrightAgentAdmin agents) {
            return new CopyrightAgentController(agents);
        }

        /** 사이트 설정 "신고 처리" 탭의 게시자의 의견을 받는 방법 API. */
        @Bean
        ReportObjectionSettingsController reportObjectionSettingsController(ReportObjectionAdmin admin) {
            return new ReportObjectionSettingsController(admin);
        }

        /** 메일의 링크로 여는 의견 제출 화면. 경로를 설정한 사이트에만 있고, 프론트에 같은 경로의 라우트가 없으면 앱이 시작하지 않는다. */
        @Bean
        @ConditionalOnProperty("kasl.report.objection.page-path")
        ReportObjectionPages reportObjectionPages(ReportProperties properties, ReportObjections objections,
                MessageSource messages) {
            return new ReportObjectionPages(Objects.requireNonNull(properties.objection()
                    .pagePath()), objections, messages);
        }

        /** 의견 제출 화면의 {@code Referrer-Policy}. */
        @Bean
        @ConditionalOnProperty("kasl.report.objection.page-path")
        ReportObjectionReferrerFilter reportObjectionReferrerFilter(ReportProperties properties) {
            return new ReportObjectionReferrerFilter(Objects.requireNonNull(properties.objection()
                    .pagePath()));
        }

        /** 공개 페이지 "저작권 보호 안내"({@code /copyright})의 첫 HTML (저작권법 제103조 ④). */
        @Bean
        CopyrightPublicPages copyrightPublicPages(LegalRequests requests, MessageSource messages) {
            return new CopyrightPublicPages(requests, messages);
        }

        /** 연락처를 받는 신고 화면의 국외 이전 안내. 처리방침 기능이 없으면 안내할 것이 없다. */
        @Bean
        ReportTransfers reportTransfers(ObjectProvider<EnforcedPrivacyPolicy> policies, MessageSource messages) {
            return new ReportTransfers(policies::getIfAvailable, messages);
        }

        @Bean
        ReportController reportController(Reports reports, ReportRecords records, ReportTransfers transfers,
                ClientIpResolver clientIpResolver, ObjectProvider<ReportParticipants> participants,
                ReportTargetSearches targetSearches, MessageSource messages, RateLimiter rateLimiter) {
            return new ReportController(reports, records, transfers, clientIpResolver, participants.getIfAvailable(),
                    targetSearches, messages, rateLimiter);
        }

        /** 대신 등록하는 요청의 대상 글 찾기. 보류 대상 찾기는 쓸 때 꺼낸다. */
        @Bean
        ReportTargetSearches reportTargetSearches(Reports reports, ObjectProvider<RetentionHoldTargetFinder> finder) {
            return new ReportTargetSearches(reports, finder::getIfAvailable);
        }

        /**
         * 신고 대상마다 대상 글을 찾는 방법이 있는지 시작할 때 본다. 없으면 관리자가 번호를 적어야 하므로 시작하지 않는다.
         */
        @Bean
        SmartInitializingSingleton reportTargetSearchCheck(ReportTargetSearches targetSearches) {
            return targetSearches::requireSearches;
        }

        /** 로그인 없이 부르는 신고 API. CSRF를 검사하고 IP별 횟수 제한을 건다. */
        @Bean
        PublicEndpointProvider reportPublicEndpoints() {
            return () -> List.of(PublicEndpoint.of(HttpMethod.POST, ReportController.PUBLIC_PATH, REPORT_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, ReportController.FORMAL_PATH, REPORT_FORMAL_POLICY),
                    PublicEndpoint.of(HttpMethod.POST, ReportController.OBJECTION_PATH, REPORT_OBJECTION_POLICY));
        }
    }
}
