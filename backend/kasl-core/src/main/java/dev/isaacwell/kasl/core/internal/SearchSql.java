package dev.isaacwell.kasl.core.internal;

import dev.isaacwell.kasl.core.PageRequestParams;
import dev.isaacwell.kasl.core.PageResponse;
import dev.isaacwell.kasl.db.SqlFragment;
import dev.isaacwell.kasl.i18n.KstTime;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 찾기 SQL 하나를 페이지로 나눠 읽는다. 기능은 조건이 든 {@code SELECT}만 주고, 정렬·페이지·전체 건수는 여기서 붙인다: 기능마다 적으면 정렬이 흔들리거나(같은 날짜의 행이 두 페이지에 나옴)
 * 건수가 조건과 어긋난다. 정렬은 언제나 {@code date}의 최근 것부터, 같으면 {@code id}가 큰 것부터다.
 *
 * <p>
 * 열의 이름은 {@link #verify}가 시작할 때 실제 DB로 확인한다. 이름을 잘못 적은 열이 "값이 없음"으로 조용히 넘어가지 않는다.
 */
public final class SearchSql {

    /** 반드시 읽는 열. */
    private static final Set<String> REQUIRED = Set.of("id", "label", "date");

    private final JdbcClient jdbcClient;

    private final SqlFragment sql;

    private final Set<String> optional;

    /**
     * @param jdbcClient
     *            DB
     * @param sql
     *            {@code id}, {@code label}, {@code date}를 읽는 {@code SELECT}. 정렬과 {@code LIMIT}은 적지 않는다
     * @param optional
     *            그 밖에 읽을 수 있는 열
     */
    public SearchSql(JdbcClient jdbcClient, SqlFragment sql, Set<String> optional) {
        this.jdbcClient = jdbcClient;
        this.sql = sql;
        this.optional = optional;
        if (!sql.sql()
                .contains(":id")) {
            throw new IllegalArgumentException("찾기 SQL에 번호 조건(id = :id)이 없습니다. 번호로 찾기와 선택한 것을 다시 표시할 때 사용합니다: "
                    + sql);
        }
    }

    /**
     * 한 페이지와 전체 건수를 읽는다.
     *
     * @param params
     *            SQL의 매개변수
     * @param page
     *            페이지
     * @param mapper
     *            한 행을 읽는 방법
     */
    public <T> PageResponse<T> page(Map<String, ?> params, PageRequestParams page, RowMapper<T> mapper) {
        SqlFragment count = SqlFragment.format("SELECT count(*) FROM (%s) found", sql);
        SqlFragment rows = SqlFragment.format("""
                SELECT * FROM (%s) found
                 ORDER BY found.date DESC NULLS LAST, found.id DESC LIMIT :pageSize OFFSET :pageOffset
                """, sql);
        long total = jdbcClient.sql(count.sql())
                .params(params)
                .query(Long.class)
                .single();
        List<T> items = page.offset() >= total
                ? List.of()
                : jdbcClient.sql(rows.sql())
                        .params(params)
                        .param("pageSize", page.size())
                        .param("pageOffset", page.offset())
                        .query(mapper)
                        .list();
        return PageResponse.of(items, page, total);
    }

    /**
     * 번호가 같은 것 하나를 읽는다.
     *
     * @param params
     *            SQL의 매개변수. {@code id}에 그 번호를 넣는다
     */
    public <T> Optional<T> find(long id, Map<String, ?> params, RowMapper<T> mapper) {
        SqlFragment one = SqlFragment.format("SELECT * FROM (%s) found WHERE found.id = :onlyId", sql);
        return jdbcClient.sql(one.sql())
                .params(params)
                .param("onlyId", id)
                .query(mapper)
                .optional();
    }

    /**
     * SQL이 실제 DB에서 도는지, 읽는 열의 이름이 맞는지 본다. 행은 읽지 않는다.
     *
     * @throws IllegalStateException
     *             맞지 않을 때
     */
    public void verify(Map<String, ?> params) {
        verify(jdbcClient, "찾기 SQL", sql, optional, params);
    }

    /**
     * 같은 열을 읽는 다른 SQL(고른 것을 다시 보이는 SQL)도 {@link #verify(Map)}처럼 본다.
     *
     * @param jdbcClient
     *            DB
     * @param name
     *            오류에 적을 SQL의 이름
     * @param sql
     *            볼 SQL
     * @param optional
     *            그 밖에 읽을 수 있는 열
     * @param params
     *            SQL의 매개변수
     * @throws IllegalStateException
     *             맞지 않을 때
     */
    public static void verify(JdbcClient jdbcClient, String name, SqlFragment sql, Set<String> optional,
            Map<String, ?> params) {
        SqlFragment none = SqlFragment.format("SELECT * FROM (%s) found LIMIT 0", sql);
        Set<String> columns;
        try {
            columns = jdbcClient.sql(none.sql())
                    .params(params)
                    .query(SearchSql::columns);
        } catch (DataAccessException e) {
            throw new IllegalStateException(name + "을 실행하지 못했습니다: " + e.getMessage() + "\n" + sql, e);
        }
        Set<String> missing = new TreeSet<>(REQUIRED);
        missing.removeAll(columns);
        if (!missing.isEmpty()) {
            throw new IllegalStateException(name + "이 읽지 않는 필수 열: " + String.join(", ", missing) + "\n" + sql);
        }
        Set<String> unknown = new TreeSet<>(columns);
        unknown.removeAll(REQUIRED);
        unknown.removeAll(optional);
        if (!unknown.isEmpty()) {
            throw new IllegalStateException(name + "이 읽는 모르는 열: " + String.join(", ", unknown) + ". 필수 열은 "
                    + String.join(", ", new TreeSet<>(REQUIRED)) + "이고 그 밖에 읽을 수 있는 열은 "
                    + String.join(", ", new TreeSet<>(optional)) + "입니다\n" + sql);
        }
    }

    /** SQL {@code ILIKE … ESCAPE '\'}에 넣을 "이 말이 들어 있음" 패턴. {@code % _ \}를 글자 그대로 찾게 한다. */
    public static String containing(String query) {
        return "%" + query.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_") + "%";
    }

    /** 검색어가 번호(양의 정수)이면 그 값, 아니면 {@code 0}(어떤 id와도 맞지 않는다). */
    public static long idOf(String query) {
        return query.matches("[0-9]{1,18}") ? Long.parseLong(query) : 0;
    }

    /** 열의 글. 읽지 않은 열이면 {@code null}. */
    public static @Nullable String text(ResultSet result, String name) throws SQLException {
        return columns(result).contains(name) ? result.getString(name) : null;
    }

    /** {@code date} 열의 날짜. 시각이면 한국 날짜다. 읽지 않은 열이면 {@code null}. */
    public static @Nullable LocalDate date(ResultSet result) throws SQLException {
        if (!columns(result).contains("date")) {
            return null;
        }
        Object value = result.getObject("date");
        return switch (value) {
            case null -> null;
            case LocalDate day -> day;
            case java.sql.Date day -> day.toLocalDate();
            default -> LocalDate.ofInstant(result.getTimestamp("date")
                    .toInstant(), KstTime.ZONE);
        };
    }

    private static Set<String> columns(ResultSet result) throws SQLException {
        ResultSetMetaData meta = result.getMetaData();
        Set<String> names = new TreeSet<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            names.add(meta.getColumnLabel(i)
                    .toLowerCase(Locale.ROOT));
        }
        return names;
    }
}
