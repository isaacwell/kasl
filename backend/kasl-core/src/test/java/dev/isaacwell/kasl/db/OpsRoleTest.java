package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.db.SchemaViolation.Rule;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslPostgres.CommandResult;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * {@code ops} 역할(운영자의 직접 접속)의 읽기 범위: 보존 스키마({@code kasl_retained})만 빼고 모든 스키마를 읽고, 보존 스키마에는 닿지 못한다.
 *
 * <p>
 * 쓰지는 못한다: 데이터는 관리자 화면이나 서버 명령으로 고친다. 실제 {@code ops} 계정으로 접속해 확인한다. 새 스키마·새 테이블에 {@code ops}의 읽기 권한이 빠지거나 보존 스키마가
 * {@code ops}에 열리면 여기서 실패한다.
 */
class OpsRoleTest {

    /** 서버의 DB 확인 스크립트({@code kasl-db-check}가 부른다, 이 모듈 폴더 기준). */
    private static final Path CHECK_SCRIPT = Path.of("../../infra/server/container/db-external-check.sh");

    /** 보존 스키마 밖의 모든 비시스템 스키마의 테이블·뷰·시퀀스. 목록을 적지 않고 카탈로그에서 센다. */
    private static final String READABLE_RELATIONS_SQL = """
            SELECT quote_ident(n.nspname) || '.' || quote_ident(c.relname)
              FROM pg_catalog.pg_class c
              JOIN pg_catalog.pg_namespace n ON n.oid = c.relnamespace
             WHERE n.nspname !~ '^pg_' AND n.nspname NOT IN ('information_schema', 'public', 'kasl_retained')
               AND c.relkind IN ('r', 'p', 'v', 'm', 'S')
             ORDER BY 1
            """;

    private static KaslTestDatabase createMigratedDatabase(DbRoles roles) {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase(roles);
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

    private static List<SchemaViolation> opsViolations(KaslTestDatabase database) {
        return new SchemaInspector(database.superuserDataSource(), database.roles()).findOpsReadViolations();
    }

    /** 보존 스키마에 migrator로 테이블 하나를 만든다. */
    private static void createRetainedProbe(KaslTestDatabase database) {
        JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
        migrator.sql("CREATE TABLE kasl_retained.ops_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,"
                + " note text NOT NULL)")
                .update();
        migrator.sql("INSERT INTO kasl_retained.ops_probe (note) VALUES ('kept')")
                .update();
    }

    private static String readBootstrap() throws IOException {
        try (InputStream input = DbRoles.class.getClassLoader()
                .getResourceAsStream(KaslSchema.BOOTSTRAP_SQL)) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void execute(DataSource dataSource, String sql) throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    @Nested
    @DisplayName("ops 역할의 읽기 범위 테스트")
    class ReadScopeTest {

        @Test
        @DisplayName("스키마 변경을 모두 적용한 DB에서 ops로 접속하면 보존 스키마 밖의 모든 테이블·시퀀스(감사 스키마 포함)를 실제로 읽는다")
        void select_everyRelationOutsideRetained_readable() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            List<String> relations = queryStrings(database.superuserDataSource(), READABLE_RELATIONS_SQL);

            // When
            List<String> failed = new ArrayList<>();
            for (String relation : relations) {
                String state = Sql.state(database.opsDataSource(), "SELECT * FROM " + relation + " LIMIT 0");
                if (!Sql.SUCCESS.equals(state)) {
                    failed.add(relation + " " + state);
                }
            }

            // Then
            assertThat(List.of(relations.size() > 30, relations.contains("kasl_audit.audit_log"), failed,
                    queryStrings(database.opsDataSource(), "SELECT current_user"))).isEqualTo(
                            List.of(true, true, List.of(), List.of(database.roles()
                                    .ops())));
        }

        @Test
        @DisplayName("스키마 변경을 모두 적용한 DB는 ops 읽기 규칙을 지킨다(pg_read_all_data 없음, 보존 스키마 권한 없음)")
        void inspect_migratedDatabase_noOpsViolations() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            List<SchemaViolation> violations = opsViolations(database);

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("ops는 보존 스키마의 테이블을 읽지 못하고 app 역할로 바꿔 우회하지도 못한다(42501). app·backup은 읽는다")
        void select_retainedTable_deniedForOps() {
            // Given
            KaslTestDatabase database = createMigratedDatabase(DbRoles.defaults());
            createRetainedProbe(database);

            // When
            List<String> states = List.of(
                    Sql.state(database.opsDataSource(), "SELECT count(*) FROM kasl_retained.ops_probe"),
                    Sql.state(database.opsDataSource(), "SELECT note FROM kasl_retained.ops_probe"),
                    Sql.state(database.opsDataSource(), "SET ROLE " + database.roles()
                            .app()),
                    Sql.state(database.opsDataSource(), "SET ROLE " + database.roles()
                            .backup()),
                    Sql.state(database.appDataSource(), "SELECT note FROM kasl_retained.ops_probe"),
                    Sql.state(database.backupDataSource(), "SELECT note FROM kasl_retained.ops_probe"));

            // Then
            assertThat(List.of(states, opsViolations(database))).isEqualTo(
                    List.of(List.of(Sql.PERMISSION_DENIED, Sql.PERMISSION_DENIED, Sql.PERMISSION_DENIED,
                            Sql.PERMISSION_DENIED, Sql.SUCCESS, Sql.SUCCESS), List.of()));
        }

        @Test
        @DisplayName("migrator가 kasl·kasl_audit·site에 새로 만든 테이블과 시퀀스는 권한 문장을 쓰지 않아도 ops가 읽는다(기본 권한)")
        void defaultPrivileges_newTable_readableByOps() {
            // Given
            KaslTestDatabase database = createMigratedDatabase(DbRoles.defaults());
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());

            // When
            for (String schema : List.of("kasl", "kasl_audit", "site")) {
                migrator.sql(
                        "CREATE TABLE " + schema + ".ops_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY)")
                        .update();
            }

            // Then
            assertThat(List.of(opsViolations(database),
                    Sql.state(database.opsDataSource(), "SELECT count(*) FROM kasl.ops_probe"),
                    Sql.state(database.opsDataSource(), "SELECT count(*) FROM kasl_audit.ops_probe"),
                    Sql.state(database.opsDataSource(), "SELECT count(*) FROM site.ops_probe"))).isEqualTo(
                            List.of(List.of(), Sql.SUCCESS, Sql.SUCCESS, Sql.SUCCESS));
        }
    }

    @Nested
    @DisplayName("ops 역할의 쓰기 금지 테스트")
    class WriteScopeTest {

        @Test
        @DisplayName("ops로 접속하면 보류·관리자·사이트의 표를 고치거나 넣거나 지우지 못하고 시퀀스와 함수도 쓰지 못한다(42501)")
        void write_anything_denied() {
            // Given
            KaslTestDatabase database = createMigratedDatabase(DbRoles.defaults());
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
            migrator.sql("CREATE TABLE site.ops_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, note text)")
                    .update();
            migrator.sql("CREATE FUNCTION site.ops_probe_count() RETURNS bigint LANGUAGE sql"
                    + " AS 'SELECT count(*) FROM site.ops_probe'")
                    .update();
            DataSource ops = database.opsDataSource();

            // When
            List<String> states = List.of(Sql.state(ops, "UPDATE kasl.retention_hold SET reason = 'x'"),
                    Sql.state(ops, "INSERT INTO kasl.admin_user (username) VALUES ('intruder')"),
                    Sql.state(ops, "DELETE FROM site.ops_probe"), Sql.state(ops, "TRUNCATE site.ops_probe"),
                    Sql.state(ops, "SELECT nextval('site.ops_probe_id_seq')"),
                    Sql.state(ops, "SELECT site.ops_probe_count()"),
                    Sql.state(ops, "SELECT count(*) FROM site.ops_probe"),
                    Sql.state(ops, "SELECT last_value FROM site.ops_probe_id_seq"));

            // Then
            assertThat(states).containsExactly(Sql.PERMISSION_DENIED, Sql.PERMISSION_DENIED, Sql.PERMISSION_DENIED,
                    Sql.PERMISSION_DENIED, Sql.PERMISSION_DENIED, Sql.PERMISSION_DENIED, Sql.SUCCESS, Sql.SUCCESS);
        }
    }

    @Nested
    @DisplayName("findOpsWriteViolations 테스트")
    class FindOpsWriteViolationsTest {

        @Test
        @DisplayName("ops에 표의 쓰기(열 하나라도), 시퀀스의 사용, 함수의 실행을 주면 OPS_CAN_WRITE로 잡는다")
        void inspect_writeGrantedToOps_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase(DbRoles.defaults());
            String ops = database.roles()
                    .ops();
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
            for (String sql : List.of(
                    "CREATE TABLE site.ops_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, note text)",
                    "CREATE FUNCTION site.ops_probe_count() RETURNS bigint LANGUAGE sql AS 'SELECT 1::bigint'",
                    "GRANT UPDATE (note) ON site.ops_probe TO " + ops, "GRANT DELETE ON site.ops_probe TO " + ops,
                    "GRANT USAGE ON SEQUENCE site.ops_probe_id_seq TO " + ops,
                    "GRANT EXECUTE ON FUNCTION site.ops_probe_count() TO " + ops,
                    "GRANT CREATE ON SCHEMA site TO " + ops)) {
                migrator.sql(sql)
                        .update();
            }

            // When
            List<SchemaViolation> violations = new SchemaInspector(database.superuserDataSource(), database.roles())
                    .inspect();

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object,
                    violation -> violation.message()
                            .replaceAll(".*의 ([A-Z]+) 권한.*", "$1"))
                    .containsExactly(tuple(Rule.OPS_CAN_WRITE, "site", "CREATE"),
                            tuple(Rule.OPS_CAN_WRITE, "site.ops_probe", "DELETE"),
                            tuple(Rule.OPS_CAN_WRITE, "site.ops_probe", "UPDATE"),
                            tuple(Rule.OPS_CAN_WRITE, "site.ops_probe_id_seq", "USAGE"),
                            tuple(Rule.OPS_CAN_WRITE, "site.ops_probe_count()", "EXECUTE"));
        }
    }

    @Nested
    @DisplayName("findOpsReadViolations 테스트")
    class FindOpsReadViolationsTest {

        @Test
        @DisplayName("ops의 SELECT를 거둔 테이블이 있으면 OPS_CANNOT_READ로 잡는다")
        void inspect_tableWithoutOpsSelect_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase(DbRoles.defaults());
            JdbcClient.create(database.migratorDataSource())
                    .sql("REVOKE SELECT ON kasl_audit.audit_log FROM " + database.roles()
                            .ops())
                    .update();

            // When
            List<SchemaViolation> violations = opsViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.OPS_CANNOT_READ, "kasl_audit.audit_log"));
        }

        @Test
        @DisplayName("ops에 보존 스키마의 USAGE나 그 테이블의 열 하나라도 권한을 주면 OPS_CAN_READ_RETAINED로 잡는다")
        void inspect_retainedGrantedToOps_violation() {
            // Given
            KaslTestDatabase database = createMigratedDatabase(DbRoles.defaults());
            createRetainedProbe(database);
            JdbcClient migrator = JdbcClient.create(database.migratorDataSource());
            String ops = database.roles()
                    .ops();
            migrator.sql("GRANT USAGE ON SCHEMA kasl_retained TO " + ops)
                    .update();
            migrator.sql("GRANT SELECT (note) ON kasl_retained.ops_probe TO " + ops)
                    .update();

            // When
            List<SchemaViolation> violations = opsViolations(database);

            // Then
            assertThat(violations).extracting(SchemaViolation::rule, SchemaViolation::object)
                    .containsExactly(tuple(Rule.OPS_CAN_READ_RETAINED, "kasl_retained"),
                            tuple(Rule.OPS_CAN_READ_RETAINED, "kasl_retained.ops_probe"));
        }

        @Test
        @DisplayName("ops가 pg_read_all_data나 app의 구성원이면 OPS_CAN_READ_RETAINED로 잡는다")
        void inspect_opsWithBroadRoles_violation() {
            // Given: 역할 자체에 주는 권한이라 다른 테스트의 ops와 겹치지 않게 접두어를 붙인다
            KaslTestDatabase database = createMigratedDatabase(new DbRoles("opsbroad_"));
            DbRoles roles = database.roles();
            JdbcClient superuser = JdbcClient.create(database.superuserDataSource());
            superuser.sql("GRANT pg_read_all_data TO " + roles.ops())
                    .update();
            superuser.sql("GRANT " + roles.app() + " TO " + roles.ops())
                    .update();

            // When
            List<SchemaViolation> violations = opsViolations(database);

            // Then: 두 역할 모두 보존 스키마의 USAGE를 함께 주므로 스키마 줄도 나오고, app의 권한으로 보존 스키마의 테이블(보류 시점 사본)마다
            // 객체 줄도 나온다
            assertThat(violations).extracting(SchemaViolation::rule)
                    .containsOnly(Rule.OPS_CAN_READ_RETAINED);
            assertThat(violations).extracting(SchemaViolation::message)
                    .contains("ops가 pg_read_all_data를 갖고 있습니다: 보존 스키마까지 읽습니다. 부트스트랩 SQL을 다시 실행하세요",
                            "ops가 " + roles.app() + "의 구성원입니다: 그 역할의 권한으로 보존 스키마에 접근할 수 있습니다",
                            "ops에 보존 스키마의 USAGE 권한이 있습니다");
            assertThat(violations).extracting(SchemaViolation::object)
                    .contains("kasl_retained.hold_snapshot", "kasl_retained.hold_snapshot_file");
        }
    }

    @Nested
    @DisplayName("부트스트랩 SQL 다시 실행 테스트")
    class BootstrapRerunTest {

        @Test
        @DisplayName("ops의 권한이 어긋난 DB(pg_read_all_data가 있고 감사 스키마의 권한이 없음)는 부트스트랩 SQL을 다시 돌리면 바로잡힌다")
        void bootstrap_rerunOnDriftedOpsGrants_converges() {
            // Given: 접두어를 붙인 역할의 권한을 어긋난 상태로 만든다. pg_read_all_data가 있는 동안은 감사 스키마도 읽히므로
            // 검사에는 보존 스키마에 닿는 것만 걸린다
            DbRoles roles = new DbRoles("driftops_");
            KaslTestDatabase database = createMigratedDatabase(roles);
            JdbcClient superuser = JdbcClient.create(database.superuserDataSource());
            for (String sql : List.of("GRANT pg_read_all_data TO %2$s", "REVOKE USAGE ON SCHEMA kasl_audit FROM %2$s",
                    "REVOKE SELECT ON ALL TABLES IN SCHEMA kasl_audit FROM %2$s",
                    "REVOKE SELECT ON ALL SEQUENCES IN SCHEMA kasl_audit FROM %2$s",
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl_audit REVOKE SELECT ON TABLES FROM %2$s",
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl_audit REVOKE SELECT ON SEQUENCES FROM %2$s")) {
                superuser.sql(sql.formatted(roles.migrator(), roles.ops()))
                        .update();
            }
            List<Rule> before = opsViolations(database).stream()
                    .map(SchemaViolation::rule)
                    .distinct()
                    .toList();

            // When
            database.bootstrap();
            database.bootstrap();

            // Then
            assertThat(List.of(before, new SchemaInspector(database.superuserDataSource(), roles).inspect(),
                    Sql.state(database.opsDataSource(), "SELECT count(*) FROM kasl_audit.audit_log"))).isEqualTo(
                            List.of(List.of(Rule.OPS_CAN_READ_RETAINED), List.of(),
                                    Sql.SUCCESS));
        }

        @Test
        @DisplayName("ops에 쓰기 권한이 잘못 주어진 DB는 부트스트랩 SQL을 다시 돌리면 이미 있는 표와 새로 만드는 표에서 쓰기가 거둬진다")
        void bootstrap_rerunOnDatabaseWithOpsWrites_revokes() {
            // Given
            DbRoles roles = new DbRoles("driftopsw_");
            KaslTestDatabase database = createMigratedDatabase(roles);
            JdbcClient superuser = JdbcClient.create(database.superuserDataSource());
            for (String sql : List.of(
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl, site"
                            + " GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO %2$s",
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl, site GRANT USAGE, SELECT ON SEQUENCES TO %2$s",
                    "ALTER DEFAULT PRIVILEGES FOR ROLE %1$s IN SCHEMA kasl, site GRANT EXECUTE ON FUNCTIONS TO %2$s",
                    "GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA kasl, site TO %2$s",
                    "GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA kasl, site TO %2$s",
                    "GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA kasl, site TO %2$s")) {
                superuser.sql(sql.formatted(roles.migrator(), roles.ops()))
                        .update();
            }
            String before = Sql.state(database.opsDataSource(), "UPDATE kasl.retention_hold SET reason = 'x'");

            // When
            database.bootstrap();
            JdbcClient.create(database.migratorDataSource())
                    .sql("CREATE TABLE site.ops_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY)")
                    .update();

            // Then
            assertThat(List.of(before, Sql.state(database.opsDataSource(),
                    "UPDATE kasl.retention_hold SET reason = 'x'"),
                    new SchemaInspector(database.superuserDataSource(),
                            roles).inspect()))
                    .isEqualTo(List.of(Sql.SUCCESS, Sql.PERMISSION_DENIED, List.of()));
        }

        @Test
        @DisplayName("superuser가 아닌 DBA 역할도 부트스트랩 SQL을 실행하고, 스키마 변경 뒤 다시 실행해 이미 있는 테이블의 권한까지 맞춘다")
        void bootstrap_asNonSuperuserDba_converges() throws Exception {
            // Given: 외부 PostgreSQL 안내(docs/site-guide/external-postgresql.md)대로 CREATEROLE·CREATEDB만 가진 DBA가 DB의 주인이다
            DbRoles roles = new DbRoles("dbaops_");
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase(roles);
            String password = "dba-" + database.name();
            execute(database.superuserDataSource(),
                    "CREATE ROLE dbaops_admin LOGIN CREATEROLE CREATEDB PASSWORD '" + password + "'");
            execute(database.superuserDataSource(), "ALTER DATABASE " + database.name() + " OWNER TO dbaops_admin");
            DataSource dba = new DriverManagerDataSource(database.jdbcUrl(), "dbaops_admin", password);
            String bootstrap = "SET createrole_self_grant = 'set,inherit';\n" + roles.bootstrapPreamble()
                    + readBootstrap();
            execute(dba, bootstrap);
            // 테스트 계정의 비밀번호를 정한다(KaslTestDatabase.bootstrap()이 superuser로 부트스트랩을 한 번 더 돌리고 비밀번호를 정한다.
            // 부트스트랩은 여러 번 실행해도 결과가 같다. DBA의 실행 자체는 위에서 끝까지 돌았다)
            database.bootstrap();
            database.migrate();
            JdbcClient.create(database.superuserDataSource())
                    .sql("REVOKE SELECT ON ALL TABLES IN SCHEMA kasl_audit FROM " + roles.ops())
                    .update();

            // When: 스키마 변경 뒤 DBA가 다시 실행한다(이미 있는 migrator 소유 테이블의 GRANT … ON ALL TABLES)
            execute(dba, bootstrap);

            // Then
            assertThat(List.of(new SchemaInspector(database.superuserDataSource(), roles).inspect(),
                    Sql.state(database.opsDataSource(), "SELECT count(*) FROM kasl_audit.audit_log"))).isEqualTo(
                            List.of(List.of(), Sql.SUCCESS));
        }
    }

    @Nested
    @DisplayName("서버의 DB 확인 스크립트 테스트")
    class ExternalCheckTest {

        @Test
        @DisplayName("서버의 DB 확인 스크립트는 ops가 보존 스키마를 읽지 못하고 쓰지 못하며 migrator가 네 스키마의 주인임을 확인으로 본다")
        void externalCheck_opsAndMigrator_confirmed() throws Exception {
            // Given
            KaslPostgres postgres = KaslPostgres.shared();
            KaslTestDatabase database = postgres.database();
            String work = "/tmp/kasl-role-ops-check";
            postgres.exec("mkdir", "-p", work, "/run/kasl/secrets");
            postgres.copyToContainer(Files.readString(CHECK_SCRIPT), work + "/db-external-check.sh");
            postgres.copyToContainer(database.appProperties()
                    .getOrDefault("spring.datasource.password", ""), "/run/kasl/secrets/role-app");
            postgres.copyToContainer(database.migratorPassword(), "/run/kasl/secrets/role-migrator");

            // When: 테스트 컨테이너는 TLS가 없어 app의 TLS 줄은 문제로 나온다. 여기서는 보존 스키마의 줄만 본다
            CommandResult check = postgres.exec("env", "KASL_SITE=" + database.name(), "KASL_CHECK_ROLES=app migrator",
                    "PGHOST=127.0.0.1", "PGPORT=5432", "PGSSLMODE=disable", "PGDATABASE=" + database.name(), "bash",
                    work + "/db-external-check.sh");

            // Then
            assertThat(check.stdout()
                    .lines()
                    .filter(line -> line.contains("kasl_retained") || line.contains("] ops"))
                    .toList()).containsExactly(
                            "[확인] 스키마 kasl, kasl_audit, site, kasl_retained: migrator 소유 4/4",
                            "[확인] ops: 보존 스키마(kasl_retained)를 읽지 못합니다",
                            "[확인] ops: 데이터를 수정할 수 없습니다(읽기만)",
                            "[확인] migrator: 네 스키마(kasl, kasl_audit, site, kasl_retained)에 객체를 만들 수 있습니다 4/4");
        }
    }
}
