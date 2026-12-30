package dev.isaacwell.kasl.db;

import dev.isaacwell.kasl.core.ModuleApi;
import dev.isaacwell.kasl.db.SchemaViolation.Rule;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 스키마 변경을 모두 적용한 DB의 카탈로그를 읽어 권한 규칙을 어긴 곳을 찾는다.
 *
 * <p>
 * squawk 같은 SQL 검사 도구는 {@code search_path} 없는 {@code SECURITY DEFINER} 함수나 잘못 준 권한을 잡지 않는다. 그래서 변경을 실제로 적용한 뒤의 결과를 본다.
 * 코어의 스키마 변경 테스트가 부르고, 사이트와 선택 모듈의 테스트도 자기 변경을 적용한 DB에 같은 검사를 돌린다.
 *
 * <p>
 * 카탈로그와 덤프에서 빼는 테이블의 목록({@code kasl.backup_exclusion})만 읽으므로 {@code migrator}·{@code app}·superuser의 연결을 쓸 수 있다.
 */
@ModuleApi
public final class SchemaInspector {

    private static final String SECURITY_DEFINER_SQL = """
            SELECT p.oid::regprocedure::text AS name,
                   (SELECT c FROM unnest(p.proconfig) AS c WHERE c LIKE 'search_path=%') AS search_path
              FROM pg_catalog.pg_proc p
              JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
             WHERE p.prosecdef
               AND n.nspname NOT IN ('pg_catalog', 'information_schema')
               AND n.nspname NOT LIKE 'pg\\_toast%'
             ORDER BY 1
            """;

    private static final String CREATABLE_SCHEMAS_SQL = """
            SELECT n.nspname
              FROM pg_catalog.pg_namespace n
             WHERE pg_catalog.has_schema_privilege(:role, n.oid, 'CREATE')
             ORDER BY 1
            """;

    private static final String AUDIT_TABLE_PRIVILEGES_SQL = """
            SELECT c.oid::regclass::text AS name, p.privilege
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             CROSS JOIN (VALUES ('UPDATE'), ('DELETE'), ('TRUNCATE'), ('REFERENCES'), ('TRIGGER')) AS p(privilege)
             WHERE n.nspname = :schema
               AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
               AND (pg_catalog.has_table_privilege(:role, c.oid, p.privilege)
                    OR (p.privilege = 'UPDATE' AND pg_catalog.has_any_column_privilege(:role, c.oid, 'UPDATE')))
             ORDER BY 1, 2
            """;

    private static final String AUDIT_COLUMN_INSERT_SQL = """
            SELECT c.oid::regclass::text || '.' || a.attname
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
              JOIN pg_catalog.pg_attribute a ON a.attrelid = c.oid
             WHERE n.nspname = :schema
               AND c.relkind IN ('r', 'p')
               AND a.attname IN ('id', 'occurred_at')
               AND NOT a.attisdropped
               AND pg_catalog.has_column_privilege(:role, c.oid, a.attnum, 'INSERT')
             ORDER BY 1
            """;

    private static final String BACKUP_ROLE_SQL = """
            SELECT r.rolsuper OR r.rolbypassrls AS privileged,
                   pg_catalog.pg_has_role(r.oid, 'pg_read_all_data', 'MEMBER') AS reads_all
              FROM pg_catalog.pg_roles r
             WHERE r.rolname = :role
            """;

    private static final String BACKUP_SCHEMA_SQL = """
            SELECT n.nspname
              FROM pg_catalog.pg_namespace n
             WHERE n.nspname IN (:schemas)
               AND NOT pg_catalog.has_schema_privilege(:role, n.oid, 'USAGE')
             ORDER BY 1
            """;

    private static final String BACKUP_RELATIONS_SQL = """
            SELECT n.nspname || '.' || c.relname AS name,
                   c.relkind = 'S' AS sequence,
                   pg_catalog.has_table_privilege(:role, c.oid, 'SELECT') AS readable,
                   c.relkind <> 'S' AND pg_catalog.has_any_column_privilege(:role, c.oid, 'SELECT') AS column_readable,
                   c.relkind <> 'S' AND pg_catalog.has_table_privilege(:role, c.oid, 'MAINTAIN') AS lockable
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname IN (:schemas)
               AND c.relkind IN ('r', 'p', 'S')
             ORDER BY 1
            """;

    private static final String BACKUP_EXCLUSION_EXISTS_SQL = """
            SELECT count(*)
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname = :schema
               AND c.relname = :table
               AND c.relkind = 'r'
            """;

    private static final String BACKUP_EXCLUSION_WRITERS_SQL = """
            SELECT r.rolname AS role, p.privilege
              FROM pg_catalog.pg_roles r
             CROSS JOIN (VALUES ('INSERT'), ('UPDATE'), ('DELETE'), ('TRUNCATE')) AS p(privilege)
             WHERE r.rolname IN (:roles)
               AND pg_catalog.has_table_privilege(r.oid, 'kasl.backup_exclusion', p.privilege)
             ORDER BY 1, 2
            """;

    private static final String SCHEMA_EXISTS_SQL = """
            SELECT count(*) FROM pg_catalog.pg_namespace n WHERE n.nspname = :schema
            """;

    /** 시스템 스키마, {@code public}(쓰지 않는다), 보존 스키마를 뺀 모든 스키마. */
    private static final String OPS_SCHEMAS_FILTER = "n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public', :retained)";

    private static final String OPS_ROLE_SQL = """
            SELECT r.rolsuper OR r.rolbypassrls AS privileged,
                   pg_catalog.pg_has_role(r.oid, 'pg_read_all_data', 'MEMBER') AS reads_all,
                   pg_catalog.pg_has_role(r.oid, 'pg_write_all_data', 'MEMBER') AS writes_all
              FROM pg_catalog.pg_roles r
             WHERE r.rolname = :role
            """;

    private static final String OPS_MEMBER_OF_SQL = """
            SELECT g.rolname
              FROM pg_catalog.pg_roles g
             WHERE g.rolname IN (:roles)
               AND pg_catalog.pg_has_role(:role, g.oid, 'MEMBER')
             ORDER BY 1
            """;

    private static final String OPS_UNUSABLE_SCHEMAS_SQL = """
            SELECT n.nspname
              FROM pg_catalog.pg_namespace n
             WHERE %s
               AND NOT pg_catalog.has_schema_privilege(:role, n.oid, 'USAGE')
             ORDER BY 1
            """.formatted(OPS_SCHEMAS_FILTER);

    private static final String OPS_UNREADABLE_RELATIONS_SQL = """
            SELECT n.nspname || '.' || c.relname AS name, c.relkind = 'S' AS sequence
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE %s
               AND c.relkind IN ('r', 'p', 'v', 'm', 'f', 'S')
               AND NOT pg_catalog.has_table_privilege(:role, c.oid, 'SELECT')
             ORDER BY 1
            """.formatted(OPS_SCHEMAS_FILTER);

    /** 보존 스키마 밖에서 {@code ops}가 쓸 수 있는 것: 스키마의 만들기, 테이블의 쓰기, 시퀀스의 사용, 함수의 실행(확장이 만든 함수는 뺀다). */
    private static final String OPS_WRITES_SQL = """
            SELECT 1 AS part, n.nspname AS name, 'CREATE' AS privilege
              FROM pg_catalog.pg_namespace n
             WHERE %1$s AND pg_catalog.has_schema_privilege(:role, n.oid, 'CREATE')
            UNION ALL
            SELECT 2, n.nspname || '.' || c.relname, p.privilege
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             CROSS JOIN (VALUES ('INSERT'), ('UPDATE'), ('DELETE'), ('TRUNCATE'), ('REFERENCES'), ('TRIGGER'),
                                ('MAINTAIN')) AS p(privilege)
             WHERE %1$s
               AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
               AND (pg_catalog.has_table_privilege(:role, c.oid, p.privilege)
                    OR (p.privilege IN ('INSERT', 'UPDATE', 'REFERENCES')
                        AND pg_catalog.has_any_column_privilege(:role, c.oid, p.privilege)))
            UNION ALL
            SELECT 3, n.nspname || '.' || c.relname, p.privilege
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             CROSS JOIN (VALUES ('USAGE'), ('UPDATE')) AS p(privilege)
             WHERE %1$s
               AND c.relkind = 'S'
               AND pg_catalog.has_sequence_privilege(:role, c.oid, p.privilege)
            UNION ALL
            SELECT 4, p.oid::regprocedure::text, 'EXECUTE'
              FROM pg_catalog.pg_proc p
              JOIN pg_catalog.pg_namespace n ON n.oid = p.pronamespace
             WHERE %1$s
               AND pg_catalog.has_function_privilege(:role, p.oid, 'EXECUTE')
               AND NOT EXISTS (SELECT 1 FROM pg_catalog.pg_depend d
                                WHERE d.classid = 'pg_catalog.pg_proc'::regclass AND d.objid = p.oid
                                  AND d.deptype = 'e')
             ORDER BY 1, 2, 3
            """.formatted(OPS_SCHEMAS_FILTER);

    private static final String RETAINED_SCHEMA_PRIVILEGES_SQL = """
            SELECT p.privilege
              FROM pg_catalog.pg_namespace n
             CROSS JOIN (VALUES ('USAGE'), ('CREATE')) AS p(privilege)
             WHERE n.nspname = :schema
               AND pg_catalog.has_schema_privilege(:role, n.oid, p.privilege)
             ORDER BY 1
            """;

    private static final String RETAINED_TABLE_PRIVILEGES_SQL = """
            SELECT n.nspname || '.' || c.relname AS name, p.privilege
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             CROSS JOIN (VALUES ('SELECT'), ('INSERT'), ('UPDATE'), ('DELETE'), ('TRUNCATE'), ('REFERENCES'),
                                ('TRIGGER'), ('MAINTAIN')) AS p(privilege)
             WHERE n.nspname = :schema
               AND c.relkind IN ('r', 'p', 'v', 'm', 'f')
               AND (pg_catalog.has_table_privilege(:role, c.oid, p.privilege)
                    OR (p.privilege IN ('SELECT', 'INSERT', 'UPDATE', 'REFERENCES')
                        AND pg_catalog.has_any_column_privilege(:role, c.oid, p.privilege)))
             ORDER BY 1, 2
            """;

    private static final String RETAINED_SEQUENCE_PRIVILEGES_SQL = """
            SELECT n.nspname || '.' || c.relname AS name, p.privilege
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             CROSS JOIN (VALUES ('USAGE'), ('SELECT'), ('UPDATE')) AS p(privilege)
             WHERE n.nspname = :schema
               AND c.relkind = 'S'
               AND pg_catalog.has_sequence_privilege(:role, c.oid, p.privilege)
             ORDER BY 1, 2
            """;

    /** KASL의 스키마 밖(사이트)의 테이블이 KASL의 테이블을 가리키는 외래 키. {@code kasl.member (id)}를 가리키는 것은 뺀다. 파티션이 물려받은 것은 세지 않는다. */
    private static final String SITE_FOREIGN_KEYS_SQL = """
            SELECT c.conname AS name,
                   sn.nspname AS schema_name, s.relname AS table_name,
                   tn.nspname AS target_schema, t.relname AS target_table,
                   (SELECT string_agg(a.attname, ', ' ORDER BY k.position)
                      FROM unnest(c.confkey) WITH ORDINALITY AS k(attnum, position)
                      JOIN pg_catalog.pg_attribute a ON a.attrelid = t.oid AND a.attnum = k.attnum) AS target_columns
              FROM pg_catalog.pg_constraint c
              JOIN pg_catalog.pg_class s ON s.oid = c.conrelid
              JOIN pg_catalog.pg_namespace sn ON sn.oid = s.relnamespace
              JOIN pg_catalog.pg_class t ON t.oid = c.confrelid
              JOIN pg_catalog.pg_namespace tn ON tn.oid = t.relnamespace
             WHERE c.contype = 'f'
               AND c.conparentid = 0
               AND sn.nspname NOT IN (:kasl)
               AND tn.nspname IN (:kasl)
             ORDER BY 2, 3, 1
            """;

    /** 사이트의 테이블이 외래 키로 가리켜도 되는 KASL의 테이블과 열. */
    private static final String REFERENCEABLE = "kasl.member (id)";

    /**
     * 외래 키의 첫 열로 시작하는 인덱스가 없는 외래 키. 부분 인덱스는 조건이 "그 열이 NULL이 아님" 하나일 때만 센다: 다른 조건이 있으면 PostgreSQL이 가리키는 행을 지울 때의 조회에 쓰지
     * 못한다. GIN 등 같은 값을 찾는 데 쓰지 못하는 종류와 쓸 수 없는(INVALID) 인덱스도 세지 않는다. 파티션이 물려받은 것은 세지 않는다.
     */
    private static final String FOREIGN_KEYS_WITHOUT_INDEX_SQL = """
            SELECT n.nspname || '.' || t.relname AS table_name, c.conname AS name, r.oid::regclass::text AS target,
                   (SELECT string_agg(quote_ident(k.attname), ', ' ORDER BY f.position)
                      FROM unnest(c.conkey) WITH ORDINALITY AS f(attnum, position)
                      JOIN pg_catalog.pg_attribute k ON k.attrelid = t.oid AND k.attnum = f.attnum) AS columns,
                   coalesce(pg_catalog.obj_description(c.oid, 'pg_constraint'), '') AS comment
              FROM pg_catalog.pg_constraint c
              JOIN pg_catalog.pg_class t ON t.oid = c.conrelid
              JOIN pg_catalog.pg_namespace n ON n.oid = t.relnamespace
              JOIN pg_catalog.pg_class r ON r.oid = c.confrelid
              JOIN pg_catalog.pg_attribute a ON a.attrelid = t.oid AND a.attnum = c.conkey[1]
             WHERE c.contype = 'f'
               AND c.conparentid = 0
               AND NOT EXISTS (SELECT 1
                                 FROM pg_catalog.pg_index i
                                 JOIN pg_catalog.pg_class x ON x.oid = i.indexrelid
                                 JOIN pg_catalog.pg_am m ON m.oid = x.relam
                                WHERE i.indrelid = t.oid
                                  AND i.indisvalid
                                  AND m.amname IN ('btree', 'hash')
                                  AND i.indkey[0] = c.conkey[1]
                                  AND (i.indpred IS NULL
                                       OR pg_catalog.pg_get_expr(i.indpred, i.indrelid)
                                          = format('(%I IS NOT NULL)', a.attname)))
             ORDER BY 1, 2
            """;

    /** 외래 키에 인덱스를 일부러 두지 않았다는 표시. 뒤에 이유를 적는다({@code COMMENT ON CONSTRAINT … IS 'kasl:no-index <이유>'}). */
    private static final String NO_INDEX_MARK = "kasl:no-index";

    /** 스키마 변경 파일. 어긴 외래 키가 든 파일을 알려 줄 때만 읽는다. */
    private static final String MIGRATION_FILES = "classpath*:db/**/*.sql";

    private final JdbcClient jdbcClient;

    private final DbRoles roles;

    /**
     * 접두어 없는 기본 역할 이름으로 검사한다.
     *
     * @param dataSource
     *            검사할 DB의 연결
     */
    public SchemaInspector(DataSource dataSource) {
        this(dataSource, DbRoles.defaults());
    }

    /**
     * @param dataSource
     *            검사할 DB의 연결
     * @param roles
     *            사이트의 역할 이름. 앱 계정({@link DbRoles#app()}), 덤프 계정({@link DbRoles#backup()}), 운영자
     *            계정({@link DbRoles#ops()})의 권한을 본다
     */
    public SchemaInspector(DataSource dataSource, DbRoles roles) {
        this.jdbcClient = JdbcClient.create(dataSource);
        this.roles = roles;
    }

    /**
     * 모든 검사를 실행한다.
     *
     * @return 위반 목록. 없으면 빈 목록
     */
    public List<SchemaViolation> inspect() {
        List<SchemaViolation> violations = new ArrayList<>();
        violations.addAll(findSecurityDefinerWithoutSearchPath());
        violations.addAll(findAppCreatePrivileges());
        violations.addAll(findMutableAuditTables());
        violations.addAll(findInsertableAuditColumns());
        violations.addAll(findBackupReadViolations());
        violations.addAll(findOpsReadViolations());
        violations.addAll(findOpsWriteViolations());
        violations.addAll(findSiteForeignKeys());
        violations.addAll(findForeignKeysWithoutIndex());
        return violations;
    }

    /**
     * 사이트의 테이블이 {@code kasl.member (id)} 밖의 KASL 테이블을 가리키는 외래 키를 찾는다. 그 테이블과 열은 버전 사이에 예고 없이 바뀌므로, 사이트가 가리키고 있으면 다음 버전의
     * 스키마 변경이 운영에서 실패한다. 외래 키가 든 스키마 변경 파일을 클래스패스에서 찾아 함께 알린다.
     */
    public List<SchemaViolation> findSiteForeignKeys() {
        return jdbcClient.sql(SITE_FOREIGN_KEYS_SQL)
                .param("kasl", List.of(KaslSchema.KASL, KaslSchema.KASL_AUDIT, KaslSchema.KASL_RETAINED))
                .query((result, rowNumber) -> new SiteForeignKey(result.getString("name"),
                        result.getString("schema_name"), result.getString("table_name"),
                        result.getString("target_schema"), result.getString("target_table"),
                        result.getString("target_columns")))
                .list()
                .stream()
                .filter(key -> !key.target()
                        .equals(REFERENCEABLE))
                .map(key -> new SchemaViolation(Rule.SITE_FOREIGN_KEY, key.schema() + "." + key.table(), "외래 키 "
                        + key.name() + "의 대상이 " + key.target() + "입니다(" + migrationFile(key)
                        + "). 사이트의 테이블이 외래 키로 가리켜도 되는 KASL의 테이블은 " + REFERENCEABLE
                        + "뿐입니다. 그 밖의 테이블과 열은 버전 사이에 예고 없이 변경됩니다. REFERENCES를 제거하고 값만 저장하세요. 이미 운영에 적용한 "
                        + "파일이면 수정하지 말고 새 스키마 변경 파일에서 삭제하세요: ALTER TABLE " + key.schema() + "." + key.table()
                        + " DROP CONSTRAINT " + key.name()))
                .toList();
    }

    /**
     * 외래 키의 열로 시작하는 인덱스가 없는 외래 키를 찾는다. PostgreSQL은 외래 키에 인덱스를 저절로 만들지 않는다. 없으면 가리키는 행을 하나 지울 때마다 그 테이블 전체를 읽으므로, 행이
     * 쌓일수록 글의 영구 삭제나 회원 탈퇴가 느려진다. 행이 늘지 않는 테이블처럼 일부러 두지 않은 곳은 외래 키의 설명에 이유를 적으면 대상에서 뺀다:
     * {@code COMMENT ON CONSTRAINT <외래 키> ON <테이블> IS 'kasl:no-index <이유>'}. 이유가 비어 있으면 빼지 않는다.
     */
    public List<SchemaViolation> findForeignKeysWithoutIndex() {
        return jdbcClient.sql(FOREIGN_KEYS_WITHOUT_INDEX_SQL)
                .query((result, rowNumber) -> new UnindexedForeignKey(result.getString("table_name"),
                        result.getString("name"), result.getString("columns"), result.getString("target"),
                        result.getString("comment")))
                .list()
                .stream()
                .filter(key -> !key.excused())
                .map(key -> new SchemaViolation(Rule.FOREIGN_KEY_WITHOUT_INDEX, key.table(), "외래 키 " + key.name()
                        + "의 열로 시작하는 인덱스가 없습니다. " + key.target() + "의 행을 삭제할 때마다 " + key.table()
                        + " 전체를 읽습니다. 인덱스를 만드세요: CREATE INDEX ON " + key.table() + " (" + key.columns()
                        + "). 조건이 붙은 부분 인덱스는 조건이 \"그 열이 NULL이 아님\"일 때만 셉니다. 행이 늘지 않는 테이블이라 필요하지 않으면 이유를 "
                        + "작성하세요: COMMENT ON CONSTRAINT " + key.name() + " ON " + key.table() + " IS '"
                        + NO_INDEX_MARK + " <이유>'"))
                .toList();
    }

    private record UnindexedForeignKey(String table, String name, String columns, String target, String comment) {

        private boolean excused() {
            return comment.startsWith(NO_INDEX_MARK + " ") && !comment.substring(NO_INDEX_MARK.length())
                    .isBlank();
        }
    }

    /** 그 테이블의 외래 키를 만드는 문장이 든 스키마 변경 파일({@code db/site/V2__counsel.sql}). 찾지 못하면 그렇게 적는다. */
    private static String migrationFile(SiteForeignKey key) {
        Pattern reference = Pattern
                .compile("REFERENCES\\s+(\"?" + Pattern.quote(key.targetSchema()) + "\"?\\s*\\.\\s*)?\"?"
                        + Pattern.quote(key.targetTable()) + "\"?(?![a-z0-9_])", Pattern.CASE_INSENSITIVE);
        Pattern table = Pattern.compile("(?<![a-z0-9_])" + Pattern.quote(key.table()) + "(?![a-z0-9_])",
                Pattern.CASE_INSENSITIVE);
        try {
            for (Resource file : new PathMatchingResourcePatternResolver().getResources(MIGRATION_FILES)) {
                String sql = file.getContentAsString(StandardCharsets.UTF_8)
                        .replaceAll("--[^\\n]*", "");
                for (String statement : sql.split(";", -1)) {
                    if (reference.matcher(statement)
                            .find()
                            && table.matcher(statement)
                                    .find()) {
                        String path = file.getURL()
                                .getPath();
                        return path.substring(path.lastIndexOf("/db/") + 1);
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("스키마 변경 파일을 읽지 못했습니다", e);
        }
        return "스키마 변경 파일은 찾지 못했습니다";
    }

    private record SiteForeignKey(String name, String schema, String table, String targetSchema, String targetTable,
            String targetColumns) {

        /** {@code kasl.member (id)}. */
        String target() {
            return targetSchema + "." + targetTable + " (" + targetColumns + ")";
        }
    }

    /**
     * {@code search_path}를 고정하지 않은 {@code SECURITY DEFINER} 함수를 찾는다.
     *
     * <p>
     * 이런 함수는 부르는 쪽의 검색 경로로 객체 이름을 풀기 때문에, 같은 이름의 객체를 앞선 스키마에 만들어 함수 소유자 권한으로 실행되게 할 수 있다. 임시 스키마는 누구나 쓸 수 있는 자리라 맨 끝에
     * 둬야 한다({@code SET search_path = pg_catalog, <스키마>, pg_temp}).
     */
    public List<SchemaViolation> findSecurityDefinerWithoutSearchPath() {
        List<SchemaViolation> violations = new ArrayList<>();
        jdbcClient.sql(SECURITY_DEFINER_SQL)
                .query(result -> {
                    String name = result.getString("name");
                    String searchPath = result.getString("search_path");
                    if (searchPath == null) {
                        violations.add(new SchemaViolation(Rule.SECURITY_DEFINER_SEARCH_PATH, name,
                                "SECURITY DEFINER 함수에 SET search_path가 없습니다"));
                    } else if (!endsWithPgTemp(searchPath)) {
                        violations.add(new SchemaViolation(Rule.SECURITY_DEFINER_SEARCH_PATH, name,
                                "SECURITY DEFINER 함수의 search_path가 pg_temp로 끝나지 않습니다: " + searchPath));
                    }
                });
        return violations;
    }

    /**
     * {@code app}이 객체를 만들 수 있는 곳을 찾는다: 모든 스키마({@code public}, 시스템 스키마 포함)의 {@code CREATE}, DB의 {@code CREATE}(스키마 만들기)와
     * {@code TEMPORARY}(임시 테이블).
     */
    public List<SchemaViolation> findAppCreatePrivileges() {
        List<SchemaViolation> violations = new ArrayList<>();
        List<String> schemas = jdbcClient.sql(CREATABLE_SCHEMAS_SQL)
                .param("role", roles.app())
                .query((result, rowNumber) -> result.getString(1))
                .list();
        for (String schema : schemas) {
            violations.add(new SchemaViolation(Rule.APP_CAN_CREATE, schema, "app이 이 스키마에 객체를 만들 수 있습니다"));
        }
        for (String privilege : List.of("CREATE", "TEMPORARY")) {
            boolean granted = jdbcClient
                    .sql("SELECT pg_catalog.has_database_privilege(:role, current_database(), :privilege)")
                    .param("role", roles.app())
                    .param("privilege", privilege)
                    .query((result, rowNumber) -> result.getBoolean(1))
                    .single();
            if (granted) {
                violations
                        .add(new SchemaViolation(Rule.APP_CAN_CREATE, "database",
                                "app에 DB의 " + privilege + " 권한이 있습니다"));
            }
        }
        return violations;
    }

    /**
     * {@code kasl_audit}의 테이블 중 {@code app}이 고치거나 지울 수 있는 것을 찾는다(UPDATE·DELETE·TRUNCATE·REFERENCES·TRIGGER).
     */
    public List<SchemaViolation> findMutableAuditTables() {
        return jdbcClient.sql(AUDIT_TABLE_PRIVILEGES_SQL)
                .param("schema", KaslSchema.KASL_AUDIT)
                .param("role", roles.app())
                .query((result, rowNumber) -> new SchemaViolation(Rule.AUDIT_TABLE_MUTABLE, result.getString("name"),
                        "app에 감사 테이블의 " + result.getString("privilege") + " 권한이 있습니다"))
                .list();
    }

    /**
     * {@code kasl_audit}의 테이블에서 {@code app}이 {@code id}나 {@code occurred_at}을 직접 넣을 수 있는 열을 찾는다. 표 단위 INSERT 권한이 있어도
     * 여기에 걸린다.
     */
    public List<SchemaViolation> findInsertableAuditColumns() {
        return jdbcClient.sql(AUDIT_COLUMN_INSERT_SQL)
                .param("schema", KaslSchema.KASL_AUDIT)
                .param("role", roles.app())
                .query((result, rowNumber) -> new SchemaViolation(Rule.AUDIT_COLUMN_INSERTABLE, result.getString(1),
                        "app이 DB가 정해야 하는 열을 직접 입력할 수 있습니다"))
                .list();
    }

    /**
     * {@code backup}의 읽기 범위가 규칙과 다른 곳을 찾는다.
     *
     * <ul>
     * <li>{@code kasl}·{@code kasl_audit}·{@code site}·{@code kasl_retained}의 모든 테이블과 시퀀스(코어, 선택 모듈, 사이트, 보존 사본)를
     * {@code backup}이 읽을 수 있어야 한다. 보존 스키마는 없거나 읽지 못하면 {@link Rule#RETAINED_BACKUP_UNREADABLE}로 따로 잡는다. 부트스트랩 SQL의 기본
     * 권한이 새 테이블에 저절로 붙이므로, 걸리면 누가 권한을 거뒀거나 {@code migrator}가 아닌 계정이 만든 테이블이다.
     * <li>덤프에서 빼는 테이블(목록 {@code kasl.backup_exclusion}, 스키마 변경 파일이 {@code kasl.backup_exclude(…)}로 넣는다)은 읽을 수 없어야 한다(열
     * 하나도). 대신 덤프가 구조를 담을 때 잠글 수 있게 {@code MAINTAIN}이 있어야 한다.
     * <li>관리자 세션 테이블({@link KaslSchema#BACKUP_UNREADABLE_TABLES})은 그 목록에 꼭 있어야 한다.
     * <li>목록은 {@code migrator}만 고친다: {@code app}·{@code ops}·{@code backup}에 쓰기 권한이 없어야 한다.
     * <li>{@code backup}에 모든 테이블을 읽는 역할({@code pg_read_all_data})이나 특권(superuser, {@code BYPASSRLS})이 없어야 한다.
     * </ul>
     */
    public List<SchemaViolation> findBackupReadViolations() {
        String backup = roles.backup();
        List<SchemaViolation> violations = new ArrayList<>();
        List<boolean[]> role = jdbcClient.sql(BACKUP_ROLE_SQL)
                .param("role", backup)
                .query((result, rowNumber) -> new boolean[]{result.getBoolean("privileged"),
                        result.getBoolean("reads_all")})
                .list();
        if (role.isEmpty()) {
            violations.add(new SchemaViolation(Rule.BACKUP_CANNOT_READ, backup, "backup 역할이 없습니다"));
            return violations;
        }
        if (role.get(0)[0]) {
            violations.add(new SchemaViolation(Rule.BACKUP_CAN_READ_EXCLUDED, backup,
                    "backup에 특권(superuser나 BYPASSRLS)이 있습니다"));
        }
        if (role.get(0)[1]) {
            violations.add(new SchemaViolation(Rule.BACKUP_CAN_READ_EXCLUDED, backup,
                    "backup이 pg_read_all_data를 갖고 있습니다: 덤프에서 제외하는 테이블까지 읽습니다. 부트스트랩 SQL을 다시 실행하세요"));
        }
        List<String> schemas = List.of(KaslSchema.KASL, KaslSchema.KASL_AUDIT, KaslSchema.SITE,
                KaslSchema.KASL_RETAINED);
        long retainedExists = jdbcClient.sql(SCHEMA_EXISTS_SQL)
                .param("schema", KaslSchema.KASL_RETAINED)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
        if (retainedExists == 0) {
            violations.add(new SchemaViolation(Rule.RETAINED_BACKUP_UNREADABLE, KaslSchema.KASL_RETAINED,
                    "보존 스키마가 없습니다. 부트스트랩 SQL을 다시 실행하세요"));
        }
        jdbcClient.sql(BACKUP_SCHEMA_SQL)
                .param("schemas", schemas)
                .param("role", backup)
                .query((result, rowNumber) -> result.getString(1))
                .list()
                .forEach(schema -> violations.add(new SchemaViolation(backupReadRule(schema), schema,
                        "backup에 이 스키마의 USAGE가 없습니다")));
        Set<String> excluded = findBackupExclusions(violations);
        jdbcClient.sql(BACKUP_RELATIONS_SQL)
                .param("schemas", schemas)
                .param("role", backup)
                .query(result -> {
                    String name = result.getString("name");
                    boolean readable = result.getBoolean("readable");
                    if (!excluded.contains(name)) {
                        if (KaslSchema.BACKUP_UNREADABLE_TABLES.contains(name)) {
                            violations.add(new SchemaViolation(Rule.BACKUP_CAN_READ_EXCLUDED, name,
                                    "세션 테이블이 덤프에서 제외하는 테이블의 목록에 없습니다"));
                        } else if (!readable) {
                            violations.add(new SchemaViolation(backupReadRule(schemaOf(name)), name,
                                    result.getBoolean("sequence")
                                            ? "backup이 이 시퀀스를 읽을 수 없습니다"
                                            : "backup이 이 테이블을 읽을 수 없습니다"));
                        }
                        return;
                    }
                    if (readable || result.getBoolean("column_readable")) {
                        violations.add(new SchemaViolation(Rule.BACKUP_CAN_READ_EXCLUDED, name,
                                "backup이 덤프에서 제외하는 테이블을 읽을 수 있습니다"));
                    }
                    if (!result.getBoolean("lockable")) {
                        violations.add(new SchemaViolation(Rule.BACKUP_CANNOT_LOCK_EXCLUDED, name,
                                "backup에 덤프에서 제외하는 테이블의 MAINTAIN이 없습니다: 덤프가 테이블을 잠그지 못합니다"));
                    }
                });
        return violations;
    }

    /**
     * {@code ops}(운영자의 직접 접속)의 읽기 범위가 규칙과 다른 곳을 찾는다.
     *
     * <ul>
     * <li>보존 스키마({@link KaslSchema#KASL_RETAINED}), {@code public}, 시스템 스키마를 뺀 <b>모든</b> 스키마의 USAGE와, 그 스키마의 모든
     * 테이블·뷰·시퀀스의 SELECT가 있어야 한다. 스키마 목록을 코드에 적지 않고 카탈로그에서 세므로 새 스키마·새 테이블에 권한이 빠지면 걸린다.
     * <li>보존 스키마에는 어떤 권한도 없어야 한다: 스키마의 USAGE·CREATE, 테이블·열·시퀀스의 권한. 모든 데이터를 읽고 쓰는 역할({@code pg_read_all_data},
     * {@code pg_write_all_data}), 특권(superuser, {@code BYPASSRLS}), {@code app}·{@code backup}·{@code migrator}의 구성원이어도
     * 걸린다.
     * </ul>
     */
    public List<SchemaViolation> findOpsReadViolations() {
        String ops = roles.ops();
        List<SchemaViolation> violations = new ArrayList<>();
        List<boolean[]> role = jdbcClient.sql(OPS_ROLE_SQL)
                .param("role", ops)
                .query((result, rowNumber) -> new boolean[]{result.getBoolean("privileged"),
                        result.getBoolean("reads_all"), result.getBoolean("writes_all")})
                .list();
        if (role.isEmpty()) {
            violations.add(new SchemaViolation(Rule.OPS_CANNOT_READ, ops, "ops 역할이 없습니다"));
            return violations;
        }
        if (role.get(0)[0]) {
            violations.add(new SchemaViolation(Rule.OPS_CAN_READ_RETAINED, ops, "ops에 특권(superuser나 BYPASSRLS)이 있습니다"));
        }
        if (role.get(0)[1]) {
            violations.add(new SchemaViolation(Rule.OPS_CAN_READ_RETAINED, ops,
                    "ops가 pg_read_all_data를 갖고 있습니다: 보존 스키마까지 읽습니다. 부트스트랩 SQL을 다시 실행하세요"));
        }
        if (role.get(0)[2]) {
            violations.add(new SchemaViolation(Rule.OPS_CAN_READ_RETAINED, ops,
                    "ops가 pg_write_all_data를 갖고 있습니다: 보존 스키마까지 수정할 수 있습니다"));
        }
        jdbcClient.sql(OPS_MEMBER_OF_SQL)
                .param("roles", List.of(roles.app(), roles.backup(), roles.migrator()))
                .param("role", ops)
                .query((result, rowNumber) -> result.getString(1))
                .list()
                .forEach(granted -> violations.add(new SchemaViolation(Rule.OPS_CAN_READ_RETAINED, ops,
                        "ops가 " + granted + "의 구성원입니다: 그 역할의 권한으로 보존 스키마에 접근할 수 있습니다")));
        jdbcClient.sql(OPS_UNUSABLE_SCHEMAS_SQL)
                .param("retained", KaslSchema.KASL_RETAINED)
                .param("role", ops)
                .query((result, rowNumber) -> result.getString(1))
                .list()
                .forEach(schema -> violations.add(new SchemaViolation(Rule.OPS_CANNOT_READ, schema,
                        "ops에 이 스키마의 USAGE가 없습니다. 부트스트랩 SQL을 다시 실행하세요")));
        jdbcClient.sql(OPS_UNREADABLE_RELATIONS_SQL)
                .param("retained", KaslSchema.KASL_RETAINED)
                .param("role", ops)
                .query(result -> {
                    violations.add(new SchemaViolation(Rule.OPS_CANNOT_READ, result.getString("name"),
                            result.getBoolean("sequence")
                                    ? "ops가 이 시퀀스를 읽을 수 없습니다"
                                    : "ops가 이 테이블을 읽을 수 없습니다"));
                });
        jdbcClient.sql(RETAINED_SCHEMA_PRIVILEGES_SQL)
                .param("schema", KaslSchema.KASL_RETAINED)
                .param("role", ops)
                .query((result, rowNumber) -> result.getString(1))
                .list()
                .forEach(privilege -> violations.add(new SchemaViolation(Rule.OPS_CAN_READ_RETAINED,
                        KaslSchema.KASL_RETAINED, "ops에 보존 스키마의 " + privilege + " 권한이 있습니다")));
        for (String sql : List.of(RETAINED_TABLE_PRIVILEGES_SQL, RETAINED_SEQUENCE_PRIVILEGES_SQL)) {
            jdbcClient.sql(sql)
                    .param("schema", KaslSchema.KASL_RETAINED)
                    .param("role", ops)
                    .query(result -> {
                        violations.add(new SchemaViolation(Rule.OPS_CAN_READ_RETAINED, result.getString("name"),
                                "ops에 보존 스키마 객체의 " + result.getString("privilege") + " 권한이 있습니다"));
                    });
        }
        return violations;
    }

    /**
     * {@code ops}(운영자의 직접 접속)가 보존 스키마 밖의 데이터를 고칠 수 있는 곳을 찾는다. {@code ops}는 읽기만 한다: 권한·설정·보류 같은 표를 직접 고치면 화면의 확인과 감사 로그를
     * 지나친다. 표를 골라 막지 않고 모두 보므로 새 표에도 저절로 적용된다. 보존 스키마는 {@link #findOpsReadViolations()}가 본다.
     */
    public List<SchemaViolation> findOpsWriteViolations() {
        String ops = roles.ops();
        long exists = jdbcClient.sql("SELECT count(*) FROM pg_catalog.pg_roles r WHERE r.rolname = :role")
                .param("role", ops)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
        if (exists == 0) {
            return List.of();
        }
        return jdbcClient.sql(OPS_WRITES_SQL)
                .param("retained", KaslSchema.KASL_RETAINED)
                .param("role", ops)
                .query((result, rowNumber) -> new SchemaViolation(Rule.OPS_CAN_WRITE, result.getString("name"),
                        "ops에 이 객체의 " + result.getString("privilege")
                                + " 권한이 있습니다. 부트스트랩 SQL을 다시 실행하세요"))
                .list();
    }

    /**
     * 덤프에서 빼는 테이블의 목록(스키마 이름 포함)을 읽고, 목록 자체의 위반을 더한다. 목록 테이블이 없으면(코어의 스키마 변경을 적용하기 전) 빈 목록이다.
     */
    private Set<String> findBackupExclusions(List<SchemaViolation> violations) {
        String table = KaslSchema.KASL + "." + KaslSchema.BACKUP_EXCLUSION_TABLE;
        long exists = jdbcClient.sql(BACKUP_EXCLUSION_EXISTS_SQL)
                .param("schema", KaslSchema.KASL)
                .param("table", KaslSchema.BACKUP_EXCLUSION_TABLE)
                .query((result, rowNumber) -> result.getLong(1))
                .single();
        if (exists == 0) {
            return Set.of();
        }
        jdbcClient.sql(BACKUP_EXCLUSION_WRITERS_SQL)
                .param("roles", List.of(roles.app(), roles.ops(), roles.backup()))
                .query(result -> {
                    violations.add(new SchemaViolation(Rule.BACKUP_EXCLUSION_UNPROTECTED, table,
                            result.getString("role") + "에 덤프에서 제외하는 테이블 목록의 " + result.getString("privilege")
                                    + " 권한이 있습니다"));
                });
        Set<String> excluded = new LinkedHashSet<>();
        jdbcClient.sql("SELECT schema_name, table_name FROM " + table + " ORDER BY 1, 2")
                .query(result -> {
                    String name = result.getString("schema_name") + "." + result.getString("table_name");
                    if (KaslSchema.KASL_RETAINED.equals(result.getString("schema_name"))) {
                        violations.add(new SchemaViolation(Rule.RETAINED_BACKUP_UNREADABLE, name,
                                "보존 스키마의 테이블이 덤프에서 제외하는 목록에 있습니다"));
                    } else if (name.equals(table) || KaslSchema.KASL_AUDIT.equals(result.getString("schema_name"))) {
                        violations.add(new SchemaViolation(Rule.BACKUP_EXCLUSION_UNPROTECTED, name,
                                "덤프에서 제외할 수 없는 테이블이 목록에 있습니다"));
                    }
                    excluded.add(name);
                });
        return excluded;
    }

    /** {@code backup}이 읽지 못하는 것의 규칙: 보존 스키마는 따로 잡는다(복원하면 보관한 사본이 사라진다). */
    private static Rule backupReadRule(String schema) {
        return KaslSchema.KASL_RETAINED.equals(schema) ? Rule.RETAINED_BACKUP_UNREADABLE : Rule.BACKUP_CANNOT_READ;
    }

    private static String schemaOf(String qualifiedName) {
        return qualifiedName.substring(0, qualifiedName.indexOf('.'));
    }

    private static boolean endsWithPgTemp(String config) {
        String value = config.substring("search_path=".length());
        int lastComma = value.lastIndexOf(',');
        String last = value.substring(lastComma + 1)
                .strip()
                .replace("\"", "");
        return last.equals("pg_temp");
    }
}
