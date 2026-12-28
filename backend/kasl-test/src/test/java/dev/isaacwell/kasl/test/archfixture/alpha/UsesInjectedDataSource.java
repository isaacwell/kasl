package dev.isaacwell.kasl.test.archfixture.alpha;

import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 규칙을 지킨 견본: 주입받은 데이터 소스(코어가 감싼 앱의 빈)로 {@code JdbcClient}를 만든다.
 */
public class UsesInjectedDataSource {

    private final JdbcClient jdbcClient;

    public UsesInjectedDataSource(DataSource dataSource) {
        this.jdbcClient = JdbcClient.create(dataSource);
    }

    public JdbcClient jdbcClient() {
        return jdbcClient;
    }
}
