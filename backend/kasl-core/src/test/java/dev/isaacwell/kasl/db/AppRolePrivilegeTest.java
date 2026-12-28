package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 부트스트랩 SQL과 코어 스키마 변경이 만든 권한을 {@code app} 계정으로 실제 문장을 실행해 확인한다.
 */
class AppRolePrivilegeTest {

    private static final String AUDIT_COLUMNS = "actor_type, channel, action";

    private static final String AUDIT_VALUES = "'SYSTEM', 'SYSTEM', 'test.action'";

    private KaslTestDatabase createMigratedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        return database;
    }

    @Nested
    @DisplayName("객체 생성 테스트")
    class CreateObjectTest {

        @ParameterizedTest
        @ValueSource(strings = {"kasl", "kasl_audit", "site", "public", "pg_catalog"})
        @DisplayName("app은 어떤 스키마에도 테이블을 만들 수 없다")
        void createTable_asAppInAnySchema_denied(String schema) {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(), "CREATE TABLE " + schema + ".hijack (id int)");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @ParameterizedTest
        @ValueSource(strings = {"kasl", "kasl_audit", "site", "public", "pg_catalog"})
        @DisplayName("app은 어떤 스키마에도 함수를 만들 수 없다")
        void createFunction_asAppInAnySchema_denied(String schema) {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(),
                    "CREATE FUNCTION " + schema + ".hijack() RETURNS int LANGUAGE sql AS 'SELECT 1'");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app은 스키마 이름 없이도(검색 경로의 첫 스키마에) 테이블을 만들 수 없다")
        void createTable_asAppWithoutSchemaName_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(), "CREATE TABLE hijack (id int)");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app은 임시 테이블도 만들 수 없다")
        void createTempTable_asApp_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(), "CREATE TEMP TABLE hijack (id int)");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app은 스키마를 새로 만들 수 없다")
        void createSchema_asApp_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(), "CREATE SCHEMA hijack");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }
    }

    @Nested
    @DisplayName("audit_log INSERT 테스트")
    class AuditLogInsertTest {

        @Test
        @DisplayName("app이 occurred_at을 지정해 과거 날짜로 끼워 넣으려 하면 거부된다")
        void insert_asAppWithOccurredAt_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(),
                    "INSERT INTO kasl_audit.audit_log (occurred_at, " + AUDIT_COLUMNS + ") VALUES ('2020-01-01', "
                            + AUDIT_VALUES + ")");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app이 id를 지정해 넣으려 하면 거부된다")
        void insert_asAppWithId_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(),
                    "INSERT INTO kasl_audit.audit_log (id, " + AUDIT_COLUMNS + ") OVERRIDING SYSTEM VALUE VALUES (1, "
                            + AUDIT_VALUES + ")");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app이 id와 occurred_at을 지정하지 않으면 기록할 수 있다")
        void insert_asAppWithoutProtectedColumns_succeeds() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(),
                    "INSERT INTO kasl_audit.audit_log (" + AUDIT_COLUMNS + ") VALUES (" + AUDIT_VALUES + ")");

            // Then
            assertThat(state).isEqualTo(Sql.SUCCESS);
        }

        @Test
        @DisplayName("app이 기록한 행의 occurred_at에는 DB의 현재 시각이 들어간다")
        void insert_asAppWithoutProtectedColumns_setsOccurredAtFromDatabaseClock() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            JdbcClient app = JdbcClient.create(database.appDataSource());

            // When
            boolean recent = app
                    .sql("INSERT INTO kasl_audit.audit_log (" + AUDIT_COLUMNS + ") VALUES (" + AUDIT_VALUES
                            + ") RETURNING occurred_at BETWEEN now() - interval '1 minute' AND now()")
                    .query((result, rowNumber) -> result.getBoolean(1))
                    .single();

            // Then
            assertThat(recent).isTrue();
        }

        @Test
        @DisplayName("app은 봉인 테이블에 행을 넣을 수 없다")
        void insert_asAppIntoAuditSeal_denied() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(),
                    "INSERT INTO kasl_audit.audit_seal (from_id, to_id, row_count, hash, format_version)"
                            + " VALUES (1, 1, 1, '\\x00', 1)");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }
    }

    @Nested
    @DisplayName("audit_log 변경 테스트")
    class AuditLogModifyTest {

        @ParameterizedTest
        @ValueSource(strings = {"UPDATE kasl_audit.audit_log SET action = 'changed'",
                "UPDATE kasl_audit.audit_log SET occurred_at = '2020-01-01'", "DELETE FROM kasl_audit.audit_log",
                "TRUNCATE kasl_audit.audit_log", "DELETE FROM kasl_audit.audit_seal",
                "UPDATE kasl_audit.audit_seal SET purged_at = now()"})
        @DisplayName("app은 감사 로그와 봉인을 고치거나 지울 수 없다")
        void modify_asApp_denied(String sql) {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(), sql);

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app은 감사 로그를 읽을 수 있다")
        void select_asApp_succeeds() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String state = Sql.state(database.appDataSource(), "SELECT id, occurred_at FROM kasl_audit.audit_log");

            // Then
            assertThat(state).isEqualTo(Sql.SUCCESS);
        }
    }

    @Nested
    @DisplayName("기본 권한 테스트")
    class DefaultPrivilegeTest {

        @ParameterizedTest
        @ValueSource(strings = {"kasl", "site"})
        @DisplayName("migrator가 kasl·site에 새로 만든 테이블에는 app의 읽기·쓰기 권한이 자동으로 붙는다")
        void createTable_asMigratorInKaslOrSite_grantsAppReadWrite(String schema) {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(),
                    "CREATE TABLE " + schema
                            + ".fresh (id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY, name text)");

            // When
            String state = Sql.state(database.appDataSource(),
                    "WITH added AS (INSERT INTO " + schema + ".fresh (name) VALUES ('a') RETURNING id)"
                            + " DELETE FROM " + schema + ".fresh WHERE id IN (SELECT id FROM added)");

            // Then
            assertThat(state).isEqualTo(Sql.SUCCESS);
        }

        @Test
        @DisplayName("migrator가 kasl_audit에 새로 만든 테이블에는 app 권한이 자동으로 붙지 않는다")
        void createTable_asMigratorInAuditSchema_grantsNothingToApp() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), "CREATE TABLE kasl_audit.fresh (id bigint, name text)");

            // When
            String state = Sql.state(database.appDataSource(), "SELECT * FROM kasl_audit.fresh");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("migrator가 kasl_audit에 새로 만든 함수는 실행 권한을 따로 주기 전에는 app이 실행할 수 없다")
        void createFunction_asMigratorInAuditSchema_notExecutableByApp() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(),
                    "CREATE FUNCTION kasl_audit.fresh() RETURNS int LANGUAGE sql AS 'SELECT 1'");

            // When
            String state = Sql.state(database.appDataSource(), "SELECT kasl_audit.fresh()");

            // Then
            assertThat(state).isEqualTo(Sql.PERMISSION_DENIED);
        }

        @Test
        @DisplayName("app으로 접속하면 검색 경로의 기본 스키마가 site다")
        void searchPath_asApp_isSite() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();

            // When
            String searchPath = JdbcClient.create(database.appDataSource())
                    .sql("SHOW search_path")
                    .query((result, rowNumber) -> result.getString(1))
                    .single();

            // Then
            assertThat(searchPath).isEqualTo("site");
        }
    }
}
