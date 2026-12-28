package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.autoconfigure.internal.ServerDirectories;
import dev.isaacwell.kasl.status.OpsAlerts;
import dev.isaacwell.kasl.status.RepeatedOpsAlerts;
import dev.isaacwell.kasl.status.internal.HealthController;
import dev.isaacwell.kasl.status.internal.HostJobAlerts;
import dev.isaacwell.kasl.status.internal.HostJobStatusReader;
import dev.isaacwell.kasl.status.internal.OperatorTasks;
import java.time.Clock;
import javax.sql.DataSource;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 상태 확인의 자동 구성: {@code /health}, 서버 작업 결과 파일 읽기, 서버 작업의 운영 알림 메일.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, DataSourceAutoConfiguration.class,
        KaslAuditAutoConfiguration.class, KaslMailAutoConfiguration.class})
class KaslStatusAutoConfiguration {

    /**
     * 서버 작업 결과 파일 읽기. 운영 환경에서 폴더 설정이 없거나 폴더가 없으면 여기서 시작을 막는다(결과를 못 읽으면 백업·검사 실패를 알릴 수 없다).
     */
    @Bean
    HostJobStatusReader hostJobStatusReader(KaslProperties properties) {
        return new HostJobStatusReader(ServerDirectories.resolve("kasl.status.dir", properties.status()
                .dir(), properties.environment()));
    }

    /**
     * 백업·감사 반출·서버 접속기록 내보내기·{@code clamd} 복구의 운영 알림 메일과 점검 알림. 결과 파일 폴더를 설정하지 않은 개발 환경에서는 아무것도 알리지 않는다.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnBean({OpsAlerts.class, AuditLog.class, PlatformTransactionManager.class})
    static class AlertConfiguration {

        @Bean
        HostJobAlerts hostJobAlerts(HostJobStatusReader statusReader, KaslProperties properties, OpsAlerts opsAlerts,
                AuditLog auditLog, JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
            return new HostJobAlerts(statusReader, properties.status()
                    .dir() != null,
                    properties.status()
                            .externalRoles(),
                    properties.retention()
                            .accessLogRequestFile() != null,
                    opsAlerts, auditLog, jdbcClient, transactionManager, clock);
        }

        /** 운영자 정기 작업(서버 접속기록 점검, 복원 연습)의 마지막 실시와 밀림. 결과 파일 폴더가 없으면 아무것도 보이지 않는다. */
        @Bean
        OperatorTasks operatorTasks(HostJobStatusReader statusReader, KaslProperties properties, JdbcClient jdbcClient,
                Clock clock) {
            return new OperatorTasks(statusReader, properties.status()
                    .dir() != null,
                    properties.status()
                            .externalRoles(),
                    jdbcClient, clock);
        }

        /** 남아 있는 동안 되풀이해 알리는 운영 알림 메일. 모듈(신고, 회원 등)과 코어의 여러 영역이 함께 쓴다. */
        @Bean
        RepeatedOpsAlerts repeatedOpsAlerts(OpsAlerts opsAlerts, AuditLog auditLog,
                PlatformTransactionManager transactionManager, Clock clock) {
            return new RepeatedOpsAlerts(opsAlerts, auditLog, transactionManager, clock);
        }
    }

    /**
     * 상태 확인 주소. 웹 서버가 뜨는 앱 모드에서만 있다.
     */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnBean(DataSource.class)
    static class HealthConfiguration {

        @Bean
        HealthController healthController(DataSource dataSource) {
            return new HealthController(dataSource);
        }
    }
}
