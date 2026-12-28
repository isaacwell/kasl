package dev.isaacwell.kasl.retention.internal;

import java.util.List;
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
}
