package dev.isaacwell.kasl.retention.internal;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 실제 DB의 테이블 목록. 테이블의 보관 성격 선언과 맞춰 보는 검사({@code RetentionTableCheck})가 읽는다. {@code app} 계정도 시스템 카탈로그는 읽는다.
 */
public final class RetentionTableCatalog {

    /**
     * 코어·모듈({@code kasl}), 감사({@code kasl_audit}), 사이트({@code site}), 보존 사본({@code kasl_retained}) 스키마의 테이블. 파티션의 조각과
     * 스키마 변경의 이력 테이블은 뺀다.
     */
    private static final String TABLES_SQL = """
            SELECT n.nspname || '.' || c.relname AS name
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE c.relkind IN ('r', 'p')
               AND NOT c.relispartition
               AND n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained')
               AND NOT (n.nspname = 'kasl' AND c.relname = 'schema_history')
               AND NOT (n.nspname IN ('kasl', 'site') AND c.relname LIKE 'schema\\_history\\_%')
               AND NOT (n.nspname = 'site' AND c.relname = 'flyway_schema_history')
             ORDER BY 1
            """;

    private static final String COLUMN_TYPES_SQL = """
            SELECT a.attname AS name, pg_catalog.format_type(a.atttypid, NULL) AS type
              FROM pg_catalog.pg_attribute a
              JOIN pg_catalog.pg_class c ON c.oid = a.attrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname || '.' || c.relname = :table AND a.attnum > 0 AND NOT a.attisdropped
             ORDER BY a.attnum
            """;

    /** 사이트의 테이블에서 길이 제한이 없거나 {@link #LONG_TEXT}자를 넘는 문자 열과, 그 열 하나에 걸린 CHECK 제약. */
    private static final String LONG_TEXT_SQL = """
            SELECT n.nspname || '.' || c.relname AS table_name, a.attname AS column_name,
                   string_agg(pg_catalog.pg_get_constraintdef(k.oid), E'\\n') AS checks
              FROM pg_catalog.pg_attribute a
              JOIN pg_catalog.pg_class c ON c.oid = a.attrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
              LEFT JOIN pg_catalog.pg_constraint k
                     ON k.conrelid = c.oid AND k.contype = 'c' AND k.conkey = ARRAY[a.attnum]
             WHERE n.nspname = 'site' AND c.relkind IN ('r', 'p') AND NOT c.relispartition
               AND a.attnum > 0 AND NOT a.attisdropped
               AND pg_catalog.format_type(a.atttypid, NULL) IN ('text', 'character varying')
               AND (a.atttypmod < 0 OR a.atttypmod - 4 > :length)
             GROUP BY 1, 2, a.attnum
             ORDER BY 1, a.attnum
            """;

    /** 이보다 길게 저장할 수 있는 열은 사람이 작성한 글이 들어갈 수 있다고 본다. */
    private static final int LONG_TEXT = 200;

    private static final Pattern LENGTH_LIMIT = Pattern.compile(
            "(?:char_length|character_length|length|octet_length)\\([^<>=]*\\)\\s*(<=?|=)\\s*(\\d{1,9})");

    /** 정해진 값만 받는 열({@code IN ('A', 'B')}). */
    private static final Pattern VALUE_LIST = Pattern.compile("= ANY \\(|^CHECK \\(\\(\\w+ = '");

    private RetentionTableCatalog() {
    }

    /**
     * 스키마를 붙인 테이블 이름의 목록(이름순).
     */
    public static List<String> tables(JdbcClient jdbcClient) {
        return jdbcClient.sql(TABLES_SQL)
                .query((result, rowNumber) -> result.getString("name"))
                .list();
    }

    /** 그 테이블의 열 이름과 형식(길이 제외). 테이블이 없으면 비어 있다. */
    static Map<String, String> columnTypes(JdbcClient jdbcClient, String table) {
        Map<String, String> types = new LinkedHashMap<>();
        jdbcClient.sql(COLUMN_TYPES_SQL)
                .param("table", table)
                .query((result, rowNumber) -> types.put(result.getString("name"), result.getString("type")))
                .list();
        return types;
    }

    /**
     * 사이트의 테이블에서 긴 글을 저장할 수 있는 열. 길이를 {@value #LONG_TEXT}자 이하로 제한하거나 정해진 값만 받는 CHECK 제약이 있는 열은 제외한다.
     *
     * @return 스키마를 붙인 테이블 이름 → 열 이름
     */
    public static Map<String, List<String>> longTextColumns(JdbcClient jdbcClient) {
        Map<String, List<String>> columns = new LinkedHashMap<>();
        jdbcClient.sql(LONG_TEXT_SQL)
                .param("length", LONG_TEXT)
                .query(result -> {
                    String checks = result.getString("checks");
                    if (checks == null || !limited(checks)) {
                        columns.computeIfAbsent(result.getString("table_name"), key -> new ArrayList<>())
                                .add(result.getString("column_name"));
                    }
                });
        return columns;
    }

    private static boolean limited(String checks) {
        if (VALUE_LIST.matcher(checks)
                .find()) {
            return true;
        }
        Matcher limit = LENGTH_LIMIT.matcher(checks);
        while (limit.find()) {
            if (Integer.parseInt(limit.group(2)) <= LONG_TEXT) {
                return true;
            }
        }
        return false;
    }
}
