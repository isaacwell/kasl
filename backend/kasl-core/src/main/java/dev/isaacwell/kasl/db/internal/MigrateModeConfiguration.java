package dev.isaacwell.kasl.db.internal;

import dev.isaacwell.kasl.autoconfigure.KaslProperties;
import dev.isaacwell.kasl.db.DbRoles;
import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.outbound.internal.OutboundProperties;
import java.util.Properties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * {@code migrate} 모드의 컨텍스트. 자동 구성과 사이트의 빈 없이 설정 속성과 스키마 변경 실행기만 둔다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({KaslProperties.class, OutboundProperties.class})
public class MigrateModeConfiguration {

    /**
     * 앱과 같은 DB 주소({@code spring.datasource.url})에 {@code migrator} 계정(역할 이름의 접두어를 붙인 이름)으로 접속하는 실행기. 연결 풀은 쓰지 않는다. 연결할
     * 주소를 바꾸는 설정({@code kasl.outbound.connect-to})은 앱과 같이 따른다.
     */
    @Bean
    KaslMigrator kaslMigrator(KaslProperties properties, OutboundProperties outbound, Environment environment) {
        KaslProperties.Migrate migrate = properties.migrate();
        String password = migrate.password();
        if (password == null || password.isEmpty()) {
            throw new IllegalStateException("migrate 모드에는 kasl.migrate.password가 필요합니다");
        }
        DbRoles roles = properties.db()
                .roles();
        String url = environment.getRequiredProperty("spring.datasource.url");
        DriverManagerDataSource dataSource = new DriverManagerDataSource(url, migrate.resolvedUsername(roles),
                password);
        Properties connection = new Properties();
        connection.putAll(outbound.postgresConnectionProperties(url));
        dataSource.setConnectionProperties(connection);
        MigrationSettings settings = new MigrationSettings(migrate.lockTimeout(), migrate.statementTimeout(),
                migrate.concurrentStatementTimeout(), migrate.allowMaintenance(),
                properties.site()
                        .requiredCode(),
                roles, migrate.requireCompatibilityMark());
        return new KaslMigrator(dataSource, KaslMigrator.discoverModules(), settings);
    }
}
