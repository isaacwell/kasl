package dev.isaacwell.kasl.security.internal;

import dev.isaacwell.kasl.security.SealedColumn;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 잠근 값이 든 열 하나의 조회와 수정({@link SealedColumn}이 쓴다).
 *
 * <p>
 * 테이블과 열의 이름은 SQL에 그대로 들어간다. 코드가 정한 이름이고 {@link SealedColumn}이 모양을 검사해 넘긴다.
 */
public final class SealedColumnRows {

    private final JdbcClient jdbcClient;

    private final String table;

    private final String column;

    private final List<String> keys;

    private final List<String> selected;

    /**
     * @param jdbcClient
     *            DB
     * @param table
     *            테이블(스키마를 붙인 이름)
     * @param column
     *            잠근 값이 든 열
     * @param keys
     *            기본 키의 열
     * @param selected
     *            읽을 열(기본 키와 자리를 만드는 열)
     */
    public SealedColumnRows(JdbcClient jdbcClient, String table, String column, List<String> keys,
            List<String> selected) {
        this.jdbcClient = jdbcClient;
        this.table = table;
        this.column = column;
        this.keys = keys;
        this.selected = selected;
    }

    /**
     * 키의 지문마다 잠근 값의 수. 잠근 값의 모양이 아닌 것은 빈 글 아래에 센다.
     */
    public Map<String, Long> countByKeyId() {
        Map<String, Long> counts = new HashMap<>();
        // nosemgrep: kasl-sql-string-concat -- 이름은 코드가 정한 것이고 만들 때 모양을 검사한다
        jdbcClient.sql("SELECT CASE WHEN " + column + " ~ '^k2[.][0-9a-f]{8}[.]' THEN substr(" + column
                + ", 4, 8) ELSE '' END AS key_id, count(*) AS count FROM " + table + " WHERE " + column
                + " IS NOT NULL GROUP BY 1")
                .query(result -> {
                    counts.put(result.getString("key_id"), result.getLong("count"));
                });
        return counts;
    }

    /**
     * 앞 글이 맞는 다음 행들을 잠가 읽는다. 다른 요청이 잠근 행은 건너뛴다.
     *
     * @param prefixes
     *            잠근 값의 앞 글(예전 키마다 하나)
     * @param after
     *            앞 묶음에서 마지막으로 본 행. 처음이면 null
     * @param limit
     *            행 수의 상한
     */
    public List<Row> lockNext(List<String> prefixes, @Nullable Map<String, Object> after, int limit) {
        String matches = IntStream.range(0, prefixes.size())
                .mapToObj(index -> column + " LIKE :prefix" + index)
                .collect(Collectors.joining(" OR "));
        String keyList = String.join(", ", keys);
        String cursor = after == null
                ? ""
                : " AND (" + keyList + ") > (" + keys.stream()
                        .map(key -> ":after_" + key)
                        .collect(Collectors.joining(", ")) + ")";
        // nosemgrep: kasl-sql-string-concat -- 이름은 코드가 정한 것이고 만들 때 모양을 검사한다
        JdbcClient.StatementSpec select = jdbcClient.sql("SELECT " + String.join(", ", selected) + ", " + column
                + " AS sealed_value FROM " + table + " WHERE (" + matches + ")" + cursor + " ORDER BY " + keyList
                + " LIMIT :limit FOR NO KEY UPDATE SKIP LOCKED")
                .param("limit", limit);
        for (int index = 0; index < prefixes.size(); index++) {
            select = select.param("prefix" + index, prefixes.get(index) + "%");
        }
        if (after != null) {
            for (String key : keys) {
                select = select.param("after_" + key, after.get(key));
            }
        }
        return select.query((result, rowNumber) -> {
            Map<String, Object> values = new LinkedHashMap<>();
            for (String name : selected) {
                values.put(name, result.getObject(name));
            }
            return new Row(values, result.getString("sealed_value"));
        })
                .list();
    }

    /**
     * 읽은 값이 그대로일 때만 고쳐 적는다.
     *
     * @return 고친 행 수(0 또는 1)
     */
    public int replace(Row row, String fresh) {
        String where = keys.stream()
                .map(key -> key + " = :key_" + key)
                .collect(Collectors.joining(" AND "));
        // nosemgrep: kasl-sql-string-concat -- 이름은 코드가 정한 것이고 만들 때 모양을 검사한다
        JdbcClient.StatementSpec update = jdbcClient.sql("UPDATE " + table + " SET " + column + " = :fresh WHERE "
                + where + " AND " + column + " = :old")
                .param("fresh", fresh)
                .param("old", row.sealed());
        for (String key : keys) {
            update = update.param("key_" + key, row.values()
                    .get(key));
        }
        return update.update();
    }

    /**
     * 읽은 행.
     *
     * @param values
     *            기본 키와 자리를 만드는 열의 값
     * @param sealed
     *            잠근 값
     */
    public record Row(Map<String, Object> values, String sealed) {
    }
}
