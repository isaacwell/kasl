package dev.isaacwell.kasl.test.archfixture.alpha;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 규칙을 어긴 견본: 앱의 데이터 소스 빈을 거치지 않고 연결을 직접 만든다(코어의 회원 전용 글 검사를 지나지 않는다).
 */
public class CreatesDataSource {

    public DataSource ownDataSource() {
        return new DriverManagerDataSource("jdbc:postgresql://localhost/site");
    }

    public Connection ownConnection() throws SQLException {
        return DriverManager.getConnection("jdbc:postgresql://localhost/site");
    }
}
