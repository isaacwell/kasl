package dev.isaacwell.kasl.privacy.internal;

import dev.isaacwell.kasl.db.SqlFragment;
import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.privacy.SubjectExistence;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * SQL로 파기 여부를 묻는 {@link SubjectExistence}. SQL은 {@link SubjectExistence#sql}의 설명을 따른다.
 */
public final class SqlSubjectExistence implements SubjectExistence {

    private final JdbcClient jdbcClient;

    private final SqlFragment existingSql;

    /**
     * @param jdbcClient
     *            DB
     * @param existingSql
     *            아직 있는 id를 읽는 SQL
     */
    public SqlSubjectExistence(JdbcClient jdbcClient, @CompileTimeConstant String existingSql) {
        this(jdbcClient, SqlFragment.of(existingSql));
    }

    private SqlSubjectExistence(JdbcClient jdbcClient, SqlFragment existingSql) {
        this.jdbcClient = jdbcClient;
        this.existingSql = existingSql;
        if (!existingSql.sql()
                .contains(":ids")) {
            throw new IllegalArgumentException("파기 확인 SQL에 번호 조건(id IN (:ids))이 없습니다: " + existingSql);
        }
    }

    /**
     * 그 표에 행이 없으면 파기된 것으로 보는 방법.
     *
     * @param jdbcClient
     *            DB
     * @param table
     *            {@code id} 열이 있는 표({@code site.counsel}처럼 스키마를 붙인다)
     * @return 파기 확인
     */
    public static SqlSubjectExistence table(JdbcClient jdbcClient, String table) {
        if (!table.matches("[a-z_][a-z0-9_]{0,62}\\.[a-z_][a-z0-9_]{0,62}")) {
            throw new IllegalArgumentException("테이블의 이름이 규칙에 맞지 않습니다(<스키마>.<표>): " + table);
        }
        return new SqlSubjectExistence(jdbcClient, SqlFragment.format("SELECT id FROM %s WHERE id IN (:ids)",
                SqlFragment.identifier(table)));
    }

    @Override
    public Set<Long> missing(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Set.of();
        }
        Set<Long> missing = new HashSet<>(ids);
        List<Long> existing = jdbcClient.sql(existingSql.sql())
                .param("ids", List.copyOf(ids))
                .query(this::readIds);
        // 묻지 않은 번호가 섞여 있으면 id가 아닌 열을 읽은 것이다. 그대로 믿으면 남아 있는 기록이 파기된 것으로 보여 연결이 지워진다
        if (!Set.copyOf(ids)
                .containsAll(existing)) {
            throw new IllegalStateException("파기 확인 SQL이 묻지 않은 번호를 돌려줬습니다. 첫 열이 기록의 id인지 확인하세요: " + existingSql);
        }
        existing.forEach(missing::remove);
        return missing;
    }

    /** 첫 열의 번호들. 정수 열이 아니면 행이 없어도 거부한다(시작할 때의 검사가 빈 테이블에서도 잡는다). */
    private List<Long> readIds(ResultSet result) throws SQLException {
        int type = result.getMetaData()
                .getColumnType(1);
        if (type != Types.BIGINT && type != Types.INTEGER && type != Types.SMALLINT) {
            throw new IllegalStateException("파기 확인 SQL의 첫 열은 기록의 id(정수)여야 합니다: " + existingSql);
        }
        List<Long> found = new ArrayList<>();
        while (result.next()) {
            found.add(result.getLong(1));
        }
        return found;
    }
}
