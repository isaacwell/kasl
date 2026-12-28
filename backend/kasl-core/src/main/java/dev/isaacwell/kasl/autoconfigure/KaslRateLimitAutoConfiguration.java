package dev.isaacwell.kasl.autoconfigure;

import dev.isaacwell.kasl.security.RateLimiter;
import dev.isaacwell.kasl.security.RequiredSecret;
import dev.isaacwell.kasl.security.RequiredSecretProvider;
import java.time.Clock;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.hibernate.autoconfigure.HibernateJpaAutoConfiguration;
import org.springframework.boot.jdbc.autoconfigure.JdbcClientAutoConfiguration;
import org.springframework.boot.transaction.autoconfigure.TransactionAutoConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * 횟수 제한기의 자동 구성. DB가 있는 모든 모드에서 켜진다(서버 명령도 잠금을 풀 때 쓴다). 웹 요청에 거는 필터는 {@link KaslSecurityAutoConfiguration}이 붙인다.
 */
@AutoConfiguration(after = {KaslCoreAutoConfiguration.class, JdbcClientAutoConfiguration.class,
        HibernateJpaAutoConfiguration.class, TransactionAutoConfiguration.class})
@ConditionalOnBean({JdbcClient.class, PlatformTransactionManager.class})
public class KaslRateLimitAutoConfiguration {

    @Bean
    RateLimiter rateLimiter(JdbcClient jdbcClient, PlatformTransactionManager transactionManager, Clock clock) {
        return new RateLimiter(jdbcClient, transactionManager, clock);
    }

    /**
     * DB 비밀번호는 운영 환경에서 꼭 있어야 한다 ({@code docs/environment/README.md}).
     */
    @Bean
    RequiredSecretProvider databaseRequiredSecrets() {
        return () -> List.of(new RequiredSecret("spring.datasource.password", "앱 DB 계정(app)의 비밀번호"));
    }
}
