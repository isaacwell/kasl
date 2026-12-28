package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditCheckSupport;
import dev.isaacwell.kasl.audit.internal.AuditContext;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.audit.internal.AuditExporter;
import dev.isaacwell.kasl.audit.internal.AuditFilterPickerController;
import dev.isaacwell.kasl.audit.internal.AuditLogController;
import dev.isaacwell.kasl.audit.internal.AuditSeals;
import dev.isaacwell.kasl.audit.internal.SealCheckRepository;
import dev.isaacwell.kasl.audit.internal.SealChecks;
import dev.isaacwell.kasl.audit.internal.SealMismatchMails;
import dev.isaacwell.kasl.auth.AdminAccount;
import dev.isaacwell.kasl.auth.AdminAccounts;
import dev.isaacwell.kasl.mail.MailComposer;
import dev.isaacwell.kasl.mail.MailOutbox;
import dev.isaacwell.kasl.retention.RetentionHoldTargetFinder;
import dev.isaacwell.kasl.security.AdminPermissionEvaluator;
import java.util.List;
import javax.sql.DataSource;
import net.javacrumbs.shedlock.provider.jdbctemplate.JdbcTemplateLockProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import dev.isaacwell.kasl.autoconfigure.internal.ServerDirectories;
import dev.isaacwell.kasl.db.KaslSchema;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.MessageSource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import dev.isaacwell.kasl.audit.AuditNameSource;
import dev.isaacwell.kasl.i18n.TypeNames;
import dev.isaacwell.kasl.privacy.DataSubjectKind;
import dev.isaacwell.kasl.privacy.internal.DataSubjectAuditNames;
import org.springframework.beans.factory.ObjectProvider;

/**
 * 감사 로그의 자동 구성: 기록과 조회, 봉인·검증·파기, 내보내기.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, JdbcClientAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class, TransactionAutoConfiguration.class})
@ConditionalOnBean({JdbcClient.class, PlatformTransactionManager.class})
public class KaslAuditAutoConfiguration {

    /**
     * 인증·웹 계층이 자기 구현을 등록하기 전의 기본값: 모든 기록의 행위자가 시스템이다.
     */
    @Bean
    @ConditionalOnMissingBean
    AuditContextProvider auditContextProvider() {
        return AuditContext::system;
    }

    @Bean
    AuditLog auditLog(JdbcClient jdbcClient, PlatformTransactionManager transactionManager,
            AuditContextProvider contextProvider) {
        return new AuditLog(jdbcClient, transactionManager, contextProvider);
    }

    @Bean
    AuditSeals auditSeals(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            KaslProperties properties) {
        return new AuditSeals(jdbcClient, transactionManager, auditLog, properties.audit()
                .sealLockTimeout());
    }

    /**
     * 운영 환경에서 내보낼 폴더 설정이 없으면 여기서 시작을 막는다.
     */
    @Bean
    AuditExporter auditExporter(JdbcClient jdbcClient, AuditSeals seals, Clock clock, KaslProperties properties) {
        return new AuditExporter(jdbcClient, seals, clock, properties.site()
                .requiredCode(),
                ServerDirectories.resolve("kasl.audit.export-dir", properties.audit()
                        .exportDir(), properties.environment()));
    }

    /**
     * 봉인 전체 검증. 매일 검증(예약 작업)과 [전체 봉인 검증](화면)이 함께 쓰고, ShedLock 잠금은 예약 작업과 같은 {@code kasl.shedlock} 테이블에 DB 시각으로 둔다. 예약
     * 작업이 꺼진 구성(테스트, 서버 명령)에서도 화면의 검증이 겹치지 않게 잠금 수단을 따로 만든다. 이메일은 메일 구성과 관리자 계정이 있을 때만 보낸다.
     */
    @Bean
    SealChecks sealChecks(AuditSeals seals, AuditLog auditLog, JdbcClient jdbcClient, DataSource dataSource,
            PlatformTransactionManager transactionManager, Clock clock, ObjectProvider<MailComposer> composer,
            ObjectProvider<MailOutbox> outbox, ObjectProvider<AdminAccounts> accounts) {
        JdbcTemplateLockProvider lockProvider = new JdbcTemplateLockProvider(JdbcTemplateLockProvider.Configuration
                .builder()
                .withJdbcTemplate(new JdbcTemplate(dataSource))
                .withTableName(KaslSchema.KASL + ".shedlock")
                .usingDbTime()
                .build());
        return new SealChecks(seals, auditLog, new SealCheckRepository(jdbcClient), lockProvider, () -> {
            MailComposer foundComposer = composer.getIfAvailable();
            MailOutbox foundOutbox = outbox.getIfAvailable();
            AdminAccounts foundAccounts = accounts.getIfAvailable();
            if (foundComposer == null || foundOutbox == null || foundAccounts == null) {
                return null;
            }
            return new SealMismatchMails(foundComposer, foundOutbox, () -> superAdminAddresses(foundAccounts));
        }, transactionManager, clock);
    }

    /** 중지되지 않은 최고관리자의 확인된 이메일 주소(겹치지 않게). */
    static List<String> superAdminAddresses(AdminAccounts accounts) {
        return accounts.activeSuperAdmins()
                .stream()
                .filter(AdminAccount::emailVerified)
                .map(AdminAccount::email)
                .filter(email -> email != null && !email.isBlank())
                .map(String::valueOf)
                .distinct()
                .toList();
    }

    /**
     * 웹 서버가 뜨는 앱 모드의 구성: 감사 로그 조회 API(최고관리자 전용).
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    static class WebConfiguration {

        @Bean
        AuditLogController auditLogController(AuditLog auditLog, AuditSeals seals, SealChecks sealChecks,
                MessageSource messages, TypeNames typeNames, ObjectProvider<AuditNameSource> nameSources,
                ObjectProvider<DataSubjectKind> subjectKinds, ObjectProvider<AuditCheckSupport> checkSupport) {
            // 정보주체 종류도 이름 찾기로 잇는다: 따로 등록된 이름 찾기(회원)가 먼저다
            return new AuditLogController(auditLog, seals, sealChecks, messages, typeNames,
                    () -> DataSubjectAuditNames.merge(nameSources.orderedStream()
                            .toList(),
                            subjectKinds.orderedStream()
                                    .toList()),
                    checkSupport::getIfAvailable);
        }

        /** 감사 로그 필터의 행위자·대상 고르기. 계정과 대상 찾기는 쓸 때 꺼낸다(보류 구성이 이 구성 뒤에 온다). */
        @Bean
        AuditFilterPickerController auditFilterPickerController(AuditLog auditLog,
                ObjectProvider<AdminAccounts> accounts, ObjectProvider<RetentionHoldTargetFinder> finder,
                AdminPermissionEvaluator evaluator, MessageSource messages) {
            return new AuditFilterPickerController(auditLog, accounts::getIfAvailable, finder::getIfAvailable,
                    evaluator, messages);
        }
    }
}
