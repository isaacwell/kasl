package dev.isaacwell.kasl.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import javax.sql.DataSource;

/**
 * 테스트에서 SQL 한 문장을 실행하고 결과를 SQLSTATE로 돌려주는 도우미.
 */
final class Sql {

    /** 성공. */
    static final String SUCCESS = "00000";

    /** 권한 없음(insufficient_privilege). */
    static final String PERMISSION_DENIED = "42501";

    private Sql() {
    }

    /**
     * 문장을 실행한다. 성공하면 {@link #SUCCESS}, 실패하면 DB가 돌려준 SQLSTATE.
     */
    static String state(DataSource dataSource, String sql) {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
            return SUCCESS;
        } catch (SQLException e) {
            return e.getSQLState();
        }
    }
}
