package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.legal.LegalProperties;
import dev.isaacwell.kasl.legal.RetentionChoices;
import dev.isaacwell.kasl.legal.RetentionSettingSource;
import dev.isaacwell.kasl.legal.SalesLookup;
import dev.isaacwell.kasl.legal.SiteLegalProfiles;
import dev.isaacwell.kasl.autoconfigure.internal.OnAppModeCondition;
import dev.isaacwell.kasl.legal.internal.DeclaredSales;
import dev.isaacwell.kasl.legal.internal.LegalProfileController;
import dev.isaacwell.kasl.legal.internal.LegalProfileRecorder;
import dev.isaacwell.kasl.legal.internal.LegalReviewAlertType;
import dev.isaacwell.kasl.legal.internal.RetentionSettingRecorder;
import dev.isaacwell.kasl.policy.PolicyFact;
import dev.isaacwell.kasl.policy.PolicyFactProvider;
import dev.isaacwell.kasl.review.ReviewAlertProvider;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.sales.TradeRecordSource;
import dev.isaacwell.kasl.sales.internal.SalesStartupCheck;
import dev.isaacwell.kasl.settings.Settings;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 운영 주체의 법적 성격의 자동 구성: 설정 파일의 답, 시작할 때의 적용 기록, 처리방침 사실, 점검 알림, 보기 API.
 *
 * <p>
 * 서비스는 DB가 있는 모든 모드에서 만든다: 선택 모듈(댓글·회원·신고)이 판단을 주입받는다. API는 웹 서버가 뜨는 앱 모드에서만 등록한다.
 */
@AutoConfiguration(after = {KaslSettingsAutoConfiguration.class, KaslAuditAutoConfiguration.class}, before = {
        KaslPolicyAutoConfiguration.class, KaslReviewAutoConfiguration.class, KaslSecurityAutoConfiguration.class})
@ConditionalOnBean({Settings.class, AuditLog.class})
@EnableConfigurationProperties(LegalProperties.class)
class KaslLegalAutoConfiguration {

    private static final Logger LOG = LoggerFactory.getLogger(KaslLegalAutoConfiguration.class);

    @Bean
    SiteLegalProfiles siteLegalProfiles(LegalProperties properties) {
        return new SiteLegalProfiles(properties.profile());
    }

    /** 사이트의 코드가 조회하는 판매 선언. */
    @Bean
    SalesLookup salesLookup(SiteLegalProfiles profiles) {
        return new DeclaredSales(profiles.current()
                .sales());
    }

    /**
     * 사이트가 고른 기록의 보관 기간. 운영 환경에서 값이 없거나, 서버가 지우는 접속 로그 날수와 다르면 앱이 시작하지 않는다.
     */
    @Bean
    RetentionChoices retentionChoices(LegalProperties legal, KaslProperties properties) {
        RetentionChoices choices = RetentionChoices.resolve(legal,
                properties.environment() == KaslEnvironment.PRODUCTION);
        if (!choices.accountReviewRecords()
                .equals(choices.reviewRecords())) {
            // 고른 값과 적용 값이 갈리면 둘 다 알린다
            LOG.info("점검 기록 보관 기간: 고른 값 {}년, 정기 권한 점검은 안전성 확보조치 기준 제5조 ③에 따라 {}년", choices.reviewRecords()
                    .getYears(),
                    choices.accountReviewRecords()
                            .getYears());
        }
        return choices;
    }

    /** 고른 보관 기간과 이유를 처리방침·내부 관리계획 초안에 적는 사실. */
    @Bean
    PolicyFactProvider retentionChoicePolicyFacts(RetentionChoices choices) {
        return () -> {
            List<PolicyFact> facts = new ArrayList<>();
            facts.add(PolicyFact.of(RetentionChoices.FACT_PRIVACY_RECORDS, choices.processingRecords()
                    .toString()));
            String reason = choices.processingRecordsReason();
            if (reason != null) {
                facts.add(PolicyFact.of(RetentionChoices.FACT_PRIVACY_RECORDS_REASON, reason));
            }
            facts.add(PolicyFact.of(RetentionChoices.FACT_REVIEW_RECORDS, choices.reviewRecords()
                    .toString()));
            String reviewReason = choices.reviewRecordsReason();
            if (reviewReason != null) {
                facts.add(PolicyFact.of(RetentionChoices.FACT_REVIEW_RECORDS_REASON, reviewReason));
            }
            facts.add(PolicyFact.of(RetentionChoices.FACT_ACCESS_LOG_DAYS,
                    Integer.toString(choices.accessLogKeepDays())));
            Integer backupDays = choices.backupRetentionDays();
            if (backupDays != null) {
                facts.add(PolicyFact.of(RetentionChoices.FACT_BACKUP_DAYS, Integer.toString(backupDays)));
            }
            return facts;
        };
    }

    /**
     * 시작할 때 감사 로그에 남기는 코어의 보관 기간 설정: 처리 기록의 해 수와 이유, 점검 기록의 해 수와 이유와 정기 권한 점검에 적용하는 해 수, 방문자 접속 로그의 날수, 백업 보관 날수.
     */
    @Bean
    RetentionSettingSource coreRetentionSettings(RetentionChoices choices) {
        return () -> List.of(
                new RetentionSettingSource.Setting(RetentionChoices.SETTING_RECORDS_YEARS,
                        Integer.toString(choices.processingRecords()
                                .getYears())),
                new RetentionSettingSource.Setting(RetentionChoices.SETTING_RECORDS_REASON,
                        choices.processingRecordsReason()),
                new RetentionSettingSource.Setting(RetentionChoices.SETTING_REVIEW_YEARS,
                        Integer.toString(choices.reviewRecords()
                                .getYears())),
                new RetentionSettingSource.Setting(RetentionChoices.SETTING_REVIEW_REASON,
                        choices.reviewRecordsReason()),
                new RetentionSettingSource.Setting(RetentionChoices.SETTING_REVIEW_APPLIED_ACCOUNT_REVIEW,
                        Integer.toString(choices.accountReviewRecords()
                                .getYears())),
                new RetentionSettingSource.Setting("kasl.legal.access-log-keep-days",
                        Integer.toString(choices.accessLogKeepDays())),
                new RetentionSettingSource.Setting("kasl.legal.backup-retention-days",
                        Objects.toString(choices.backupRetentionDays(), null)));
    }

    /**
     * 앱 모드에서 시작할 때 보관 기간 설정을 마지막으로 적용한 값과 비교해, 처음이거나 바뀌었으면 감사 로그에 남긴다. 적지 못하면 앱이 시작하지 않는다.
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Conditional(OnAppModeCondition.class)
    RetentionSettingRecorder retentionSettingRecorder(ObjectProvider<RetentionSettingSource> sources,
            ObjectProvider<JdbcClient> jdbcClient, AuditLog auditLog, PlatformTransactionManager transactionManager,
            Clock clock) {
        JdbcClient client = jdbcClient.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("보관 기간 설정을 기록할 DB 연결(JdbcClient)이 없습니다");
        }
        return new RetentionSettingRecorder(() -> sources.orderedStream()
                .toList(), client, auditLog, new TransactionTemplate(transactionManager), clock);
    }

    /**
     * 앱 모드에서 시작할 때 설정 파일의 답을 마지막으로 적용한 답과 비교해, 바뀌었으면 감사 로그에 남긴다. 적지 못하면 앱이 시작하지 않는다.
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Conditional(OnAppModeCondition.class)
    LegalProfileRecorder legalProfileRecorder(LegalProperties properties, ObjectProvider<JdbcClient> jdbcClient,
            AuditLog auditLog, PlatformTransactionManager transactionManager, Clock clock) {
        JdbcClient client = jdbcClient.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("운영 주체의 법적 성격을 기록할 DB 연결(JdbcClient)이 없습니다");
        }
        return new LegalProfileRecorder(properties.profile(), client, auditLog,
                new TransactionTemplate(transactionManager), clock);
    }

    /** 답이 바뀌면 처리방침의 "갱신 필요"가 뜨게 사실로 내놓는다. */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @Conditional(OnAppModeCondition.class)
    SmartInitializingSingleton salesStartupCheck(SiteLegalProfiles profiles,
            ObjectProvider<TradeRecordSource> sources) {
        return () -> {
            // 회원 모듈의 스키마 변경 묶음 이름(MemberMigration.NAME)
            boolean memberModule = KaslMigrator.discoverModules()
                    .stream()
                    .anyMatch(module -> module.name()
                            .equals("member"));
            List<String> problems = SalesStartupCheck.problems(profiles.current()
                    .sales(),
                    sources.orderedStream()
                            .toList(),
                    memberModule);
            if (!problems.isEmpty()) {
                throw new IllegalStateException("판매 설정(kasl.legal.sales)과 사이트의 코드가 맞지 않아 앱을 시작할 수 없습니다:\n  " + String
                        .join("\n  ", problems));
            }
        };
    }

    @Bean
    PolicyFactProvider legalPolicyFacts(SiteLegalProfiles profiles) {
        return profiles::policyFacts;
    }

    /** 영리인데 정보통신서비스 제공자가 아니라고 답했으면 점검 알림. */
    @Bean
    ReviewAlertProvider legalReviewAlerts(SiteLegalProfiles profiles) {
        return ReviewAlertProvider.of(LegalReviewAlertType.class, profiles::reviewAlerts);
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 관리 API.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        LegalProfileController legalProfileController(SiteLegalProfiles profiles) {
            return new LegalProfileController(profiles);
        }
    }
}
