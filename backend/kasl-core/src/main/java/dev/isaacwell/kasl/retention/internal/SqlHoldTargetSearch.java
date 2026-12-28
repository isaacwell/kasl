package dev.isaacwell.kasl.retention.internal;

import com.google.errorprone.annotations.CompileTimeConstant;
import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.core.internal.SearchSql;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.privacy.DataSubjectCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldCandidate;
import dev.isaacwell.kasl.retention.RetentionHoldTargetSearch;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * SQL 한 줄로 찾는 {@link RetentionHoldTargetSearch}. 열과 매개변수는 {@link RetentionHoldTargetSearch#sql}의 설명을 따른다.
 * {@code detail}은 {@link RetentionHoldCandidate#excerpt(String)}로 줄이고 {@code email}은 가린다.
 */
public final class SqlHoldTargetSearch implements RetentionHoldTargetSearch {

    private final SearchSql sql;

    /**
     * @param jdbcClient
     *            DB
     * @param sql
     *            찾기 SQL
     */
    public SqlHoldTargetSearch(JdbcClient jdbcClient, @CompileTimeConstant String sql) {
        this.sql = new SearchSql(jdbcClient, SqlFragment.of(sql), Set.of("author", "status", "detail", "email"));
    }

    @Override
    public PageResponse<RetentionHoldCandidate> search(String query, PageRequestParams page) {
        return sql.page(params(query), page, (result, row) -> read(result));
    }

    @Override
    public Optional<RetentionHoldCandidate> find(long id) {
        return sql.find(id, params(String.valueOf(id)), (result, row) -> read(result));
    }

    @Override
    public void verify() {
        sql.verify(params("1"));
    }

    private static Map<String, Object> params(String query) {
        return Map.of("pattern", SearchSql.containing(query), "exact", query, "id", SearchSql.idOf(query));
    }

    private static RetentionHoldCandidate read(ResultSet result) throws SQLException {
        String label = result.getString("label");
        String detail = RetentionHoldCandidate.excerpt(SearchSql.text(result, "detail"));
        return new RetentionHoldCandidate(result.getLong("id"), label == null ? "" : label,
                SearchSql.text(result, "author"), SearchSql.date(result), SearchSql.text(result, "status"),
                detail == null ? DataSubjectCandidate.maskEmail(SearchSql.text(result, "email")) : detail);
    }
}
