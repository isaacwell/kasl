package dev.isaacwell.kasl.privacy.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.internal.SearchSql;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.privacy.DataSubjectSearch;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * SQL로 찾는 {@link DataSubjectSearch}. 열과 매개변수는 {@link DataSubjectSearch#sql}의 설명을 따른다.
 */
public final class SqlDataSubjectSearch implements DataSubjectSearch {

    private static final Set<String> OPTIONAL = Set.of("secondary", "email", "status");

    private final JdbcClient jdbcClient;

    private final SearchSql searchSql;

    private final SqlFragment describeSql;

    /**
     * @param jdbcClient
     *            DB
     * @param searchSql
     *            찾기 SQL
     * @param describeSql
     *            고른 것을 다시 보이는 SQL
     */
    public SqlDataSubjectSearch(JdbcClient jdbcClient, @CompileTimeConstant String searchSql,
            @CompileTimeConstant String describeSql) {
        this.jdbcClient = jdbcClient;
        this.searchSql = new SearchSql(jdbcClient, SqlFragment.of(searchSql), OPTIONAL);
        this.describeSql = SqlFragment.of(describeSql);
    }

    @Override
    public PageResponse<DataSubjectCandidate> search(String query, PageRequestParams page) {
        return searchSql.page(params(query), page, (result, row) -> DataSubjectCandidate.read(result));
    }

    @Override
    public void verify() {
        searchSql.verify(params("1"));
        SearchSql.verify(jdbcClient, "다시 보이기 SQL", describeSql, OPTIONAL, Map.of("ids", List.of(0L)));
    }

    private static Map<String, Object> params(String query) {
        return Map.of("pattern", SearchSql.containing(query), "exact", query, "id", SearchSql.idOf(query));
    }

    @Override
    public List<DataSubjectCandidate> describe(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return jdbcClient.sql(describeSql.sql())
                .param("ids", List.copyOf(ids))
                .query((result, row) -> DataSubjectCandidate.read(result))
                .list();
    }

}
