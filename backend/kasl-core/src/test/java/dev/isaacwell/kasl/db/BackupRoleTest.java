package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.db.SchemaViolation.Rule;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslPostgres.CommandResult;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * {@code backup} 역할의 읽기 범위: 덤프에서 빼는 테이블(세션 등)만 빼고 보존 스키마까지 모두 읽고, 그 권한으로 서버의 덤프 스크립트가 돌고, 덤프가 복원된다.
 *
 * <p>
 * 새 테이블에 {@code backup} 권한을 빠뜨리거나 세션 테이블이 읽히게 되면 여기서 실패한다. 덤프는 서버가 쓰는
 * 스크립트({@code infra/server/container/backup-dump.sh})를 PostgreSQL 18 컨테이너 안에서 그대로 실행한다.
 */
class BackupRoleTest {

    /** 서버의 덤프 스크립트(이 모듈 폴더 기준). 이 테스트는 KASL 저장소 안에서만 돈다. */
    private static final Path DUMP_SCRIPT = Path.of("../../infra/server/container/backup-dump.sh");

    /** 서버의 DB 확인 스크립트({@code kasl-db-check}가 부른다). */
    private static final Path CHECK_SCRIPT = Path.of("../../infra/server/container/db-external-check.sh");

    private static final String TABLES_SQL = """
            SELECT n.nspname || '.' || c.relname
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname IN ('kasl', 'kasl_audit', 'site', 'kasl_retained')
               AND c.relkind IN ('r', 'p')
             ORDER BY 1
            """;

    private static KaslTestDatabase createMigratedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        return database;
    }

    private static List<String> queryStrings(DataSource dataSource, String sql) {
        return JdbcClient.create(dataSource)
                .sql(sql)
                .query((result, rowNumber) -> result.getString(1))
                .list();
    }

    private static Map<String, Long> rowCounts(DataSource dataSource) {
        JdbcClient jdbcClient = JdbcClient.create(dataSource);
        Map<String, Long> counts = new TreeMap<>();
        for (String table : queryStrings(dataSource, TABLES_SQL)) {
            counts.put(table, jdbcClient.sql("SELECT count(*) FROM " + table)
                    .query((result, rowNumber) -> result.getLong(1))
                    .single());
        }
        return counts;
    }

    private static List<SchemaViolation> backupViolations(KaslTestDatabase database) {
        return new SchemaInspector(database.superuserDataSource(), database.roles()).findBackupReadViolations();
    }

    /** 살아 있는 관리자 세션 하나와 그 속성. */
    private static void insertSession(KaslTestDatabase database) {
        JdbcClient jdbcClient = JdbcClient.create(database.superuserDataSource());
        jdbcClient.sql("""
                INSERT INTO kasl.spring_session (primary_id, session_id, creation_time, last_access_time,
                                                 max_inactive_interval, expiry_time, principal_name)
                VALUES ('p-1', 's-1', 1, 1, 1800, 4102444800000, 'admin')
                """)
                .update();
        jdbcClient.sql("""
                INSERT INTO kasl.spring_session_attributes (session_primary_id, attribute_name, attribute_bytes)
                VALUES ('p-1', 'a', '\\x00')
                """)
                .update();
    }

    /** 사이트의 스키마 변경 파일이 하듯 migrator로 테이블 둘을 만들고 하나만 덤프에서 뺀다. 둘 다 행을 하나씩 넣는다. */
    private static void createSiteTables(KaslTestDatabase database) {
        JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
        for (String sql : List.of(
                "CREATE TABLE site.visit_token (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, token text NOT NULL)",
                "CREATE TABLE site.visit_note (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, note text NOT NULL)",
                "INSERT INTO site.visit_token (token) VALUES ('once')",
                "INSERT INTO site.visit_note (note) VALUES ('keep')")) {
            migrator.sql(sql)
                    .update();
        }
        migrator.sql("SELECT kasl.backup_exclude('site.visit_token')")
                .query((result, rowNumber) -> "")
                .list();
    }

    /** 보존 스키마에 migrator로 테이블 하나를 만들고 행을 하나 넣는다. */
    private static void createRetainedTable(KaslTestDatabase database) {
        JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
        migrator.sql("CREATE TABLE kasl_retained.retained_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,"
                + " note text NOT NULL)")
                .update();
        migrator.sql("INSERT INTO kasl_retained.retained_probe (note) VALUES ('kept')")
                .update();
    }

    @Nested
    @DisplayName("backup 역할의 읽기 범위 테스트")
    class ReadScopeTest {

        @Test
        @DisplayName("스키마 변경을 모두 적용한 DB는 backup 읽기 규칙을 지킨다(덤프에서 빼는 테이블 밖은 모두 읽고, 세션 테이블은 못 읽고, pg_read_all_data가 없다)")
        void inspect_migratedDatabase_noBackupViolations() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("코어가 덤프에서 빼는 테이블은 관리자 세션 둘과 횟수 제한이다")
        void exclusions_core_sessionsAndRateLimit() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            List<String> excluded = queryStrings(database.superuserDataSource(),
                    "SELECT schema_name || '.' || table_name FROM kasl.backup_exclusion ORDER BY 1");

            // Then
            assertThat(excluded).containsExactly("kasl.rate_limit", "kasl.spring_session",
                    "kasl.spring_session_attributes");
        }

        @Test
        @DisplayName("backup 계정으로 접속하면 덤프에서 빼는 테이블 밖의 모든 테이블(코어·모듈·사이트)을 실제로 읽을 수 있다")
        void select_tablesOutsideExclusion_readable() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> excluded = queryStrings(database.superuserDataSource(),
                    "SELECT schema_name || '.' || table_name FROM kasl.backup_exclusion");
            List<String> readable = queryStrings(database.superuserDataSource(), TABLES_SQL).stream()
                    .filter(table -> !excluded.contains(table))
                    .toList();

            // When
            List<String> failed = new ArrayList<>();
            for (String table : readable) {
                String state = Sql.state(database.backupDataSource(), "SELECT count(*) FROM " + table);
                if (!Sql.SUCCESS.equals(state)) {
                    failed.add(table + " " + state);
                }
            }

            // Then
            assertThat(List.of(readable.size() > 30, failed, queryStrings(database.backupDataSource(),
                    "SELECT current_user"))).isEqualTo(
                            List.of(true, List.of(), List.of(database.roles()
                                    .backup())));
        }

        @Test
        @DisplayName("backup 계정은 세션 테이블과 횟수 제한 테이블을 읽지 못한다(42501). 열 하나만 골라도 같다")
        void select_excludedTables_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> queries = List.of("SELECT count(*) FROM kasl.spring_session",
                    "SELECT session_id FROM kasl.spring_session", "SELECT primary_id FROM kasl.spring_session",
                    "SELECT count(*) FROM kasl.spring_session_attributes", "TABLE kasl.spring_session_attributes",
                    "SELECT 1 FROM kasl.spring_session LIMIT 1", "SELECT count(*) FROM kasl.rate_limit");

            // When
            List<String> states = queries.stream()
                    .map(query -> Sql.state(database.backupDataSource(), query))
                    .toList();

            // Then
            assertThat(states).containsOnly(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("backup 계정은 읽기만 한다: 테이블에 쓰지 못하고, 덤프에서 빼는 테이블의 목록도 고치지 못한다")
        void write_asBackup_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> statements = List.of("DELETE FROM kasl.setting", "DELETE FROM kasl.spring_session",
                    "TRUNCATE kasl.spring_session_attributes",
                    "INSERT INTO kasl.backup_exclusion VALUES ('kasl', 'setting')",
                    "DELETE FROM kasl.backup_exclusion", "SELECT kasl.backup_exclude('kasl.setting')");

            // When
            List<String> states = statements.stream()
                    .map(statement -> Sql.state(database.backupDataSource(), statement))
                    .toList();

            // Then
            assertThat(states).containsOnly(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("migrator가 새로 만든 테이블과 시퀀스는 권한 문장을 쓰지 않아도 backup이 읽는다(기본 권한, 보존 스키마 포함)")
        void defaultPrivileges_newTable_readableByBackup() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());

            // When
            for (String schema : List.of("kasl", "kasl_audit", "site", "kasl_retained")) {
                migrator.sql("CREATE TABLE " + schema
                        + ".backup_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY)")
                        .update();
            }

            // Then
            assertThat(List.of(backupViolations(database),
                    Sql.state(database.backupDataSource(), "SELECT count(*) FROM site.backup_probe"),
                    Sql.state(database.backupDataSource(), "SELECT count(*) FROM kasl_retained.backup_probe")))
                    .isEqualTo(List.of(List.of(), Sql.SUCCESS, Sql.SUCCESS));
        }

        @Test
        @DisplayName("backup의 SELECT를 거둔 테이블이 있으면 위반으로 잡는다(새 테이블에 권한을 빠뜨린 경우)")
        void inspect_tableWithoutBackupSelect_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            JdbcClient.create(database.migratorDataSource())
                    .sql("REVOKE SELECT ON kasl.setting FROM " + database.roles()
                            .backup())
                    .update();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.BACKUP_CANNOT_READ, "kasl.setting"));
        }

        @Test
        @DisplayName("보존 스키마의 테이블에서 backup의 SELECT를 거두면 RETAINED_BACKUP_UNREADABLE로 잡는다(복원하면 보관한 사본이 사라진다)")
        void inspect_retainedTableWithoutBackupSelect_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            createRetainedTable(database);
            JdbcClient.create(database.migratorDataSource())
                    .sql("REVOKE SELECT ON kasl_retained.retained_probe FROM " + database.roles()
                            .backup())
                    .update();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.RETAINED_BACKUP_UNREADABLE, "kasl_retained.retained_probe"));
        }

        @Test
        @DisplayName("보존 스키마의 USAGE를 backup에서 거두면 RETAINED_BACKUP_UNREADABLE로 잡는다")
        void inspect_retainedSchemaWithoutBackupUsage_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            JdbcClient.create(database.migratorDataSource())
                    .sql("REVOKE USAGE ON SCHEMA kasl_retained FROM " + database.roles()
                            .backup())
                    .update();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.RETAINED_BACKUP_UNREADABLE, "kasl_retained"));
        }

        @Test
        @DisplayName("세션 테이블에 backup의 SELECT를 주면 위반으로 잡는다. 열 하나만 줘도 같다")
        void inspect_sessionTableReadable_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
            String backup = database.roles()
                    .backup();
            migrator.sql("GRANT SELECT ON kasl.spring_session TO " + backup)
                    .update();
            migrator.sql("GRANT SELECT (attribute_bytes) ON kasl.spring_session_attributes TO " + backup)
                    .update();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.BACKUP_CAN_READ_EXCLUDED, "kasl.spring_session"),
                            tuple(Rule.BACKUP_CAN_READ_EXCLUDED, "kasl.spring_session_attributes"));
        }

        @Test
        @DisplayName("세션 테이블을 덤프에서 빼는 목록에서 지우면 위반으로 잡는다")
        void inspect_sessionTableNotListed_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            JdbcClient.create(database.migratorDataSource())
                    .sql("DELETE FROM kasl.backup_exclusion WHERE table_name = 'spring_session'")
                    .update();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.BACKUP_CAN_READ_EXCLUDED, "kasl.spring_session"));
        }
    }

    @Nested
    @DisplayName("kasl.backup_exclude 테스트")
    class BackupExcludeTest {

        @Test
        @DisplayName("사이트가 스키마 변경에서 테이블을 덤프에서 빼면 backup이 그 테이블만 읽지 못하고 검사에도 걸리지 않는다. 두 번 불러도 같다")
        void backupExclude_siteTable_unreadableAndListed() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            createSiteTables(database);

            // When
            String again = Sql.state(database.migratorDataSource(), "SELECT kasl.backup_exclude('site.visit_token')");

            // Then
            assertThat(List.of(again, Sql.state(database.backupDataSource(), "SELECT token FROM site.visit_token"),
                    Sql.state(database.backupDataSource(), "SELECT note FROM site.visit_note"),
                    queryStrings(database.superuserDataSource(),
                            "SELECT table_name FROM kasl.backup_exclusion WHERE schema_name = 'site'"),
                    backupViolations(database))).isEqualTo(
                            List.of(Sql.SUCCESS, Sql.PERMISSION_DENIED, Sql.SUCCESS, List.of("visit_token"),
                                    List.of()));
        }

        @Test
        @DisplayName("감사 스키마의 테이블, 보존 스키마의 테이블, 목록 자신, 테이블이 아닌 것은 덤프에서 뺄 수 없다(22023)")
        void backupExclude_notAllowedTarget_rejected() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            createRetainedTable(database);
            List<String> targets = List.of("kasl_audit.audit_log", "kasl_retained.retained_probe",
                    "kasl.backup_exclusion", "kasl.spring_session_ix1", "pg_catalog.pg_class");

            // When
            List<String> states = targets.stream()
                    .map(target -> Sql.state(database.migratorDataSource(),
                            "SELECT kasl.backup_exclude('" + target + "')"))
                    .toList();

            // Then
            assertThat(states).containsOnly("22023");
        }

        @Test
        @DisplayName("app 계정은 테이블을 덤프에서 빼지 못하고 목록을 고치지도 못한다(앱이 뚫려도 백업에서 업무 테이블을 뺄 수 없다)")
        void backupExclude_asApp_denied() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            List<String> statements = List.of("SELECT kasl.backup_exclude('kasl.setting')",
                    "INSERT INTO kasl.backup_exclusion VALUES ('kasl', 'setting')",
                    "UPDATE kasl.backup_exclusion SET table_name = 'setting'", "DELETE FROM kasl.backup_exclusion",
                    "TRUNCATE kasl.backup_exclusion");

            // When
            List<String> states = statements.stream()
                    .map(statement -> Sql.state(database.appDataSource(), statement))
                    .toList();

            // Then
            assertThat(states).containsOnly(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app에 목록의 쓰기 권한을 주면 위반으로 잡는다")
        void inspect_listWritableByApp_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            JdbcClient.create(database.migratorDataSource())
                    .sql("GRANT INSERT ON kasl.backup_exclusion TO " + database.roles()
                            .app())
                    .update();

            // When
            List<SchemaViolation> violations = backupViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.BACKUP_EXCLUSION_UNPROTECTED, "kasl.backup_exclusion"));
        }
    }

    @Nested
    @DisplayName("부트스트랩 SQL 다시 실행 테스트")
    class BootstrapRerunTest {

        @Test
        @DisplayName("backup의 권한이 어긋난 DB(pg_read_all_data가 있고 스키마·기본 권한이 없음)는 스키마 변경과 부트스트랩 SQL을 다시 돌리면 바로잡힌다")
        void bootstrap_rerunOnDriftedBackupGrants_converges() {
            // Given: 접두어를 붙인 역할(다른 테스트의 backup 역할과 겹치지 않게)을 권한이 어긋난 상태로 만든다
            DbRoles roles = new DbRoles("driftbk_");
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase(roles);
            database.bootstrap();
            JdbcClient superuser = JdbcClient.create(database.superuserDataSource());
            for (String sql : List.of("GRANT pg_read_all_data TO %2$s",
                    "REVOKE USAGE ON SCHEMA kasl, kasl_audit, site FROM %2$s",
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl, kasl_audit, site"
                            + " REVOKE SELECT ON TABLES FROM %2$s",
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl, kasl_audit, site"
                            + " REVOKE SELECT ON SEQUENCES FROM %2$s")) {
                superuser.sql(sql.formatted(roles.migrator(), roles.backup()))
                        .update();
            }
            SchemaInspector inspector = new SchemaInspector(database.superuserDataSource(), roles);

            // When: 스키마 변경만 돌린 뒤(남는 것은 역할 자체의 pg_read_all_data뿐), 부트스트랩 SQL을 두 번 다시 실행한다
            database.migrate();
            List<Rule> afterMigrate = inspector.findBackupReadViolations()
                    .stream()
                    .map(SchemaViolation::rule)
                    .distinct()
                    .toList();
            database.bootstrap();
            database.bootstrap();

            // Then
            assertThat(List.of(afterMigrate, inspector.inspect())).isEqualTo(
                    List.of(List.of(Rule.BACKUP_CAN_READ_EXCLUDED), List.of()));
        }
    }

    @Nested
    @DisplayName("덤프와 복원 테스트")
    class DumpTest {

        @Test
        @DisplayName("backup 계정으로 서버의 덤프 스크립트가 성공하고, 덤프를 새 DB에 복원하면 덤프에서 뺀 테이블(세션, 사이트가 뺀 테이블)은 빈 채로 있고 나머지 행(보존 스키마 포함)은 그대로다")
        void dump_asBackupRole_restoresWithoutExcludedRows() throws Exception {
            // Given
            KaslPostgres postgres = KaslPostgres.shared();
            KaslTestDatabase source = createMigratedDatabase();
            insertSession(source);
            createSiteTables(source);
            createRetainedTable(source);
            Map<String, Long> expected = rowCounts(source.superuserDataSource());
            expected.put("kasl.spring_session", 0L);
            expected.put("kasl.spring_session_attributes", 0L);
            expected.put("site.visit_token", 0L);
            String work = "/tmp/kasl-backup-test-" + source.name();
            postgres.exec("mkdir", "-p", work, "/run/kasl/secrets");
            postgres.copyToContainer(Files.readString(DUMP_SCRIPT), work + "/backup-dump.sh");
            postgres.copyToContainer(postgres.backupPassword(), "/run/kasl/secrets/db-backup-password");

            // When
            CommandResult dump = postgres.exec("env", "KASL_SITE=" + source.name(), "KASL_DUMP_KIND=daily",
                    "PGHOST=127.0.0.1", "PGUSER=" + source.roles()
                            .backup(),
                    "PGDATABASE=" + source.name(), "bash", work + "/backup-dump.sh");
            KaslTestDatabase target = postgres.createEmptyDatabase();
            target.bootstrap();
            CommandResult restore = postgres.exec("bash", "-c",
                    "pg_restore --username=" + postgres.superuserName() + " --dbname=" + target.name()
                            + " --clean --if-exists --exit-on-error --single-transaction /backup/db/" + source.name()
                            + "-*.dump");

            // Then
            assertThat(List.of(dump.exitCode() + " " + dump.stderr(), restore.exitCode() + " " + restore.stderr(),
                    rowCounts(target.superuserDataSource()), expected.get("site.visit_note"),
                    expected.get("kasl_retained.retained_probe"),
                    new SchemaInspector(target.superuserDataSource(), target.roles()).inspect()))
                    .isEqualTo(List.of("0 ", "0 ", expected, 1L, 1L, List.of()));
        }

        @Test
        @DisplayName("서버의 DB 확인 스크립트는 backup의 읽기 범위를 문제없음으로 본다(보존 스키마를 포함한 네 스키마 USAGE, pg_read_all_data 없음, 세션 테이블 못 읽음)")
        void externalCheck_backupRole_noProblems() throws Exception {
            // Given
            KaslPostgres postgres = KaslPostgres.shared();
            KaslTestDatabase database = postgres.database();
            String work = "/tmp/kasl-backup-test-check";
            postgres.exec("mkdir", "-p", work, "/run/kasl/secrets");
            postgres.copyToContainer(Files.readString(CHECK_SCRIPT), work + "/db-external-check.sh");
            postgres.copyToContainer(postgres.backupPassword(), "/run/kasl/secrets/role-backup");

            // When
            CommandResult check = postgres.exec("env", "KASL_SITE=" + database.name(), "KASL_CHECK_ROLES=backup",
                    "PGHOST=127.0.0.1", "PGPORT=5432", "PGSSLMODE=disable", "PGDATABASE=" + database.name(), "bash",
                    work + "/db-external-check.sh");

            // Then
            assertThat(List.of(check.exitCode(), check.stdout()
                    .lines()
                    .filter(line -> line.startsWith("[확인] backup:"))
                    .count(),
                    check.stdout()
                            .contains("[문제]")))
                    .isEqualTo(List.of(0, 3L, false));
        }

        @Test
        @DisplayName("덤프에서 빼는 테이블의 목록이 아직 없는 DB(스키마 변경 전)에서도 덤프 스크립트가 성공한다")
        void dump_beforeMigrate_succeeds() throws Exception {
            // Given
            KaslPostgres postgres = KaslPostgres.shared();
            KaslTestDatabase source = postgres.createEmptyDatabase();
            source.bootstrap();
            String work = "/tmp/kasl-backup-test-" + source.name();
            postgres.exec("mkdir", "-p", work, "/run/kasl/secrets");
            postgres.copyToContainer(Files.readString(DUMP_SCRIPT), work + "/backup-dump.sh");
            postgres.copyToContainer(postgres.backupPassword(), "/run/kasl/secrets/db-backup-password");

            // When
            CommandResult dump = postgres.exec("env", "KASL_SITE=" + source.name(), "KASL_DUMP_KIND=predeploy",
                    "PGHOST=127.0.0.1", "PGUSER=" + source.roles()
                            .backup(),
                    "PGDATABASE=" + source.name(), "bash", work + "/backup-dump.sh");

            // Then
            assertThat(dump.exitCode() + " " + dump.stderr()).isEqualTo("0 ");
        }
    }
}
