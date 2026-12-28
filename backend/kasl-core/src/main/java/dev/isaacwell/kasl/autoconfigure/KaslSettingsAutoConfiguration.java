package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.audit.AuditLog;
import dev.isaacwell.kasl.audit.internal.AuditContextProvider;
import dev.isaacwell.kasl.settings.SettingDefinitions;
import dev.isaacwell.kasl.settings.Settings;
import dev.isaacwell.kasl.web.internal.SiteSettings;
import java.time.Clock;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 설정 저장소의 자동 구성.
 */
@AutoConfiguration(after = KaslAuditAutoConfiguration.class)
@ConditionalOnBean(AuditLog.class)
public class KaslSettingsAutoConfiguration {

    /**
     * 코어가 정의하는 설정 키(사이트 이름, 검색엔진 설정).
     */
    @Bean
    SettingDefinitions kaslSiteSettingDefinitions() {
        return SiteSettings::all;
    }

    @Bean
    Settings settings(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, AuditLog auditLog,
            AuditContextProvider contextProvider, Clock clock, ObjectProvider<SettingDefinitions> definitions,
            KaslProperties properties, Environment environment) {
        // 기본값을 설정 파일에서 읽는 키가 쓴다: 저장된 값이 없을 때 서버와 화면이 같은 값을 본다
        return new Settings(jdbcClient, transactionManager, auditLog, contextProvider, clock,
                definitions.orderedStream()
                        .toList(),
                properties.i18n()
                        .defaultLocale(),
                properties.settings()
                        .cacheTtl(),
                Binder.get(environment));
    }
}
