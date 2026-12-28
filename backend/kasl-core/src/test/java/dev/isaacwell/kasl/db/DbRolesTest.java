package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import javax.sql.DataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/**
 * 사이트별 DB 역할 이름. 한 PostgreSQL 인스턴스에 KASL 사이트 둘(접두어 없는 기본 DB와 접두어를 정한 DB)을 둔다.
 */
class DbRolesTest {

    private static KaslTestDatabase createPrefixedDatabase(String prefix) {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase(new DbRoles(prefix));
        database.bootstrap();
        database.migrate();
        return database;
    }

    private static String queryString(DataSource dataSource, String sql) {
        return JdbcClient.create(dataSource)
                .sql(sql)
                .query((result, rowNumber) -> String.valueOf(result.getObject(1)))
                .single();
    }

    @Nested
    @DisplayName("DbRoles 테스트")
    class ConstructorTest {

        @Test
        @DisplayName("접두어를 비우면 기본 이름이고 Flyway 자리도 기본 이름으로 채운다")
        void dbRoles_defaults_usesBaseNames() {
            // Given
            DbRoles roles = DbRoles.defaults();

            // When
            Map<String, String> placeholders = roles.placeholders();

            // Then
            assertThat(placeholders).containsExactlyInAnyOrderEntriesOf(Map.of("migrator_role", "migrator",
                    "app_role", "app", "backup_role", "backup", "ops_role", "ops"));
        }

        @Test
        @DisplayName("접두어를 정하면 네 역할 이름 모두 접두어를 붙인다")
        void dbRoles_prefix_prefixesAllRoles() {
            // Given
            DbRoles roles = new DbRoles("demo_");

            // When
            List<String> names = roles.all();

            // Then
            assertThat(names).containsExactly("demo_migrator", "demo_app", "demo_backup", "demo_ops");
        }

        @Test
        @DisplayName("밑줄로 끝나지 않거나 대문자·따옴표가 든 접두어는 받지 않는다(SQL에 그대로 들어간다)")
        void dbRoles_badPrefix_throws() {
            // Given
            List<String> bad = List.of("demo", "Demo_", "a'b_", "_demo_", "a".repeat(40) + "_");

            // When & Then
            for (String prefix : bad) {
                assertThatThrownBy(() -> new DbRoles(prefix)).as(prefix)
                        .isInstanceOf(IllegalArgumentException.class);
            }
        }
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("접두어를 정한 사이트는 스키마의 주인이 접두어 붙은 migrator이고 감사 테이블의 권한도 접두어 붙은 app에 준다")
        void migrate_prefixedRoles_grantsToPrefixedApp() {
            // Given
            KaslTestDatabase database = createPrefixedDatabase("site_b_");

            // When
            String owner = queryString(database.superuserDataSource(),
                    "SELECT pg_catalog.pg_get_userbyid(nspowner) FROM pg_catalog.pg_namespace WHERE nspname = 'kasl_audit'");
            String select = queryString(database.superuserDataSource(),
                    "SELECT has_table_privilege('site_b_app', 'kasl_audit.audit_log', 'SELECT')");
            String seal = queryString(database.superuserDataSource(),
                    "SELECT has_function_privilege('site_b_app', 'kasl_audit.seal(integer)', 'EXECUTE')");

            // Then
            assertThat(List.of(owner, select, seal)).containsExactly("site_b_migrator", "true", "true");
        }

        @Test
        @DisplayName("접두어를 정한 사이트에도 권한 규칙(객체 만들기 금지, 감사 테이블 보호, search_path)을 어긴 곳이 없다")
        void migrate_prefixedRoles_hasNoSchemaViolations() {
            // Given
            KaslTestDatabase database = createPrefixedDatabase("site_c_");

            // When
            List<SchemaViolation> violations = new SchemaInspector(database.superuserDataSource(), database.roles())
                    .inspect();

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("이력 테이블은 접두어 붙은 app이 읽기만 한다")
        void migrate_prefixedRoles_historyTableReadOnlyForPrefixedApp() {
            // Given
            KaslTestDatabase database = createPrefixedDatabase("site_d_");

            // When
            String rights = queryString(database.superuserDataSource(),
                    "SELECT has_table_privilege('site_d_app', 'kasl.schema_history', 'SELECT')::text || ','"
                            + " || has_table_privilege('site_d_app', 'kasl.schema_history', 'DELETE')::text || ','"
                            + " || has_table_privilege('site_d_ops', 'kasl.schema_history', 'SELECT')::text");

            // Then
            assertThat(rights).isEqualTo("true,false,true");
        }

        @Test
        @DisplayName("한 PostgreSQL의 두 사이트는 서로의 DB에 접속할 수 없다(접두어 없는 기본 사이트와 접두어 붙은 사이트)")
        void migrate_twoSitesInOneInstance_cannotConnectToEachOther() {
            // Given
            KaslTestDatabase prefixed = createPrefixedDatabase("site_e_");
            KaslTestDatabase plain = KaslPostgres.shared()
                    .database();

            // When
            String prefixedToPlain = sqlState(
                    new DriverManagerDataSource(plain.jdbcUrl(), "site_e_app", appPassword()));
            String plainToPrefixed = sqlState(
                    new DriverManagerDataSource(prefixed.jdbcUrl(), "app", appPassword()));

            // Then: 42501 = 권한 없음(CONNECT)
            assertThat(List.of(prefixedToPlain, plainToPrefixed)).containsExactly("42501", "42501");
        }

        @Test
        @DisplayName("한 PostgreSQL의 두 사이트에서 접두어 붙은 ops는 자기 DB의 감사 스키마는 읽고 보존 스키마는 못 읽으며, 다른 사이트의 DB에는 접속하지 못한다")
        void bootstrap_twoSitesInOneInstance_opsScopedToOwnDatabase() {
            // Given
            KaslTestDatabase prefixed = createPrefixedDatabase("site_f_");
            JdbcClient.create(prefixed.migratorDataSource())
                    .sql("CREATE TABLE kasl_retained.ops_probe (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY)")
                    .update();
            KaslTestDatabase plain = KaslPostgres.shared()
                    .database();
            DataSource prefixedOps = prefixed.opsDataSource();
            DataSource prefixedOpsToPlain = new DriverManagerDataSource(plain.jdbcUrl(), "site_f_ops",
                    prefixed.opsPassword());

            // When
            List<String> states = List.of(sqlState(prefixedOps, "SELECT count(*) FROM kasl_audit.audit_log"),
                    sqlState(prefixedOps, "SELECT count(*) FROM kasl_retained.ops_probe"),
                    sqlState(prefixedOpsToPlain),
                    sqlState(new DriverManagerDataSource(prefixed.jdbcUrl(), "ops", plain.opsPassword())),
                    sqlState(plain.opsDataSource(), "SELECT count(*) FROM kasl_audit.audit_log"));

            // Then: 42501 = 권한 없음(보존 스키마의 USAGE, 다른 DB의 CONNECT). 두 사이트의 ops는 같은 테스트용 비밀번호를 쓴다(비밀번호가 맞아도
            // 접속 권한이 없음을 본다)
            assertThat(states).containsExactly("ok", "42501", "42501", "42501", "ok");
        }

        @Test
        @DisplayName("부트스트랩 SQL은 모양이 틀린 접두어를 거부한다(DBA가 손으로 실행할 때)")
        void bootstrap_badPrefixSetting_fails() throws Exception {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .createEmptyDatabase();
            String bootstrap;
            try (InputStream input = DbRoles.class.getClassLoader()
                    .getResourceAsStream(KaslSchema.BOOTSTRAP_SQL)) {
                bootstrap = new String(input.readAllBytes(), StandardCharsets.UTF_8);
            }

            // When
            String state = sqlState(database.superuserDataSource(), "SET kasl.role_prefix = 'Bad';\n" + bootstrap);

            // Then: 22023 = 잘못된 인자 값
            assertThat(state).isEqualTo("22023");
        }

        private static String appPassword() {
            // 두 사이트의 app 역할은 같은 컨테이너의 같은 테스트용 비밀번호를 쓴다(비밀번호가 맞아도 접속 권한이 없음을 본다)
            return KaslPostgres.shared()
                    .database()
                    .appProperties()
                    .getOrDefault("spring.datasource.password", "");
        }

        private static String sqlState(DataSource dataSource) {
            return sqlState(dataSource, "SELECT 1");
        }

        private static String sqlState(DataSource dataSource, String sql) {
            try (Connection connection = dataSource.getConnection();
                    Statement statement = connection.createStatement()) {
                statement.execute(sql);
                return "ok";
            } catch (SQLException e) {
                return String.valueOf(e.getSQLState());
            }
        }
    }
}
