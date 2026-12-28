package dev.isaacwell.kasl.db;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.db.SchemaViolation.Rule;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SchemaInspectorTest {

    private KaslTestDatabase createMigratedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        return database;
    }

    @Nested
    @DisplayName("inspect 테스트")
    class InspectTest {

        @Test
        @DisplayName("부트스트랩과 스키마 변경을 모두 적용한 DB에는 위반이 없다")
        void inspect_migratedDatabase_returnsNoViolations() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.inspect();

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("app 계정의 연결로도 같은 검사를 할 수 있다")
        void inspect_withAppConnection_returnsNoViolations() {
            // Given
            KaslTestDatabase database = KaslPostgres.shared()
                    .database();
            SchemaInspector inspector = new SchemaInspector(database.appDataSource());

            // When
            List<SchemaViolation> violations = inspector.inspect();

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("findSecurityDefinerWithoutSearchPath 테스트")
    class FindSecurityDefinerWithoutSearchPathTest {

        @Test
        @DisplayName("search_path를 고정하지 않은 SECURITY DEFINER 함수를 잡는다")
        void findSecurityDefinerWithoutSearchPath_functionWithoutSearchPath_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(),
                    "CREATE FUNCTION kasl_audit.unsafe_purge() RETURNS int LANGUAGE sql SECURITY DEFINER AS 'SELECT 1'");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSecurityDefinerWithoutSearchPath();

            // Then
            assertThat(violations).extracting(SchemaViolation::object)
                    .containsExactly("kasl_audit.unsafe_purge()");
        }

        @Test
        @DisplayName("search_path가 pg_temp로 끝나지 않는 SECURITY DEFINER 함수를 잡는다")
        void findSecurityDefinerWithoutSearchPath_searchPathWithoutPgTempLast_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(),
                    "CREATE FUNCTION kasl_audit.half_safe() RETURNS int LANGUAGE sql SECURITY DEFINER"
                            + " SET search_path = pg_catalog, kasl_audit AS 'SELECT 1'");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSecurityDefinerWithoutSearchPath();

            // Then
            assertThat(violations).extracting(SchemaViolation::object)
                    .containsExactly("kasl_audit.half_safe()");
        }

        @Test
        @DisplayName("search_path를 pg_catalog, 대상 스키마, pg_temp 순서로 고정한 SECURITY DEFINER 함수는 통과한다")
        void findSecurityDefinerWithoutSearchPath_searchPathPinned_notReported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(),
                    "CREATE FUNCTION kasl_audit.safe_purge() RETURNS int LANGUAGE sql SECURITY DEFINER"
                            + " SET search_path = pg_catalog, kasl_audit, pg_temp AS 'SELECT 1'");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSecurityDefinerWithoutSearchPath();

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("SECURITY DEFINER가 아닌 함수는 search_path가 없어도 대상이 아니다")
        void findSecurityDefinerWithoutSearchPath_securityInvokerFunction_notReported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(),
                    "CREATE FUNCTION kasl.plain() RETURNS int LANGUAGE sql AS 'SELECT 1'");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSecurityDefinerWithoutSearchPath();

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("findSiteForeignKeys 테스트")
    class FindSiteForeignKeysTest {

        @Test
        @DisplayName("사이트의 테이블이 kasl.member (id) 밖의 KASL 테이블을 가리키면 외래 키와 고칠 방법을 알린다")
        void findSiteForeignKeys_coreTable_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), "CREATE TABLE site.counsel (id bigint PRIMARY KEY,"
                    + " submission_id bigint CONSTRAINT counsel_submission_fk REFERENCES kasl.form_submission (id))");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSiteForeignKeys();

            // Then
            assertThat(violations).singleElement()
                    .satisfies(violation -> {
                        assertThat(violation.rule()).isEqualTo(Rule.SITE_FOREIGN_KEY);
                        assertThat(violation.object()).isEqualTo("site.counsel");
                        assertThat(violation.message()).contains("counsel_submission_fk")
                                .contains("kasl.form_submission (id)")
                                .contains("DROP CONSTRAINT counsel_submission_fk");
                    });
        }

        @Test
        @DisplayName("클래스패스의 스키마 변경 파일에 그 외래 키가 있으면 파일을 알린다")
        void findSiteForeignKeys_foundInMigrationFile_namesFile() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            // 견본 파일 db/fk-sample/V1__fk_sample.sql과 같은 테이블이다(그 폴더는 어느 앱도 적용하지 않는다)
            Sql.state(database.migratorDataSource(), "CREATE TABLE site.fk_sample (id bigint PRIMARY KEY,"
                    + " admin_id bigint REFERENCES kasl.admin_user (id))");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSiteForeignKeys();

            // Then
            assertThat(violations).singleElement()
                    .extracting(SchemaViolation::message)
                    .asString()
                    .contains("(db/fk-sample/V1__fk_sample.sql)");
        }

        @Test
        @DisplayName("kasl.member (id)와 사이트의 다른 테이블을 가리키는 외래 키는 대상이 아니다")
        void findSiteForeignKeys_memberAndSiteTables_notReported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            // 코어의 테스트에는 회원 모듈이 없어 같은 이름의 테이블을 만든다
            Sql.state(database.migratorDataSource(), "CREATE TABLE kasl.member (id bigint PRIMARY KEY)");
            Sql.state(database.migratorDataSource(), "CREATE TABLE site.counsel (id bigint PRIMARY KEY,"
                    + " member_id bigint REFERENCES kasl.member (id))");
            Sql.state(database.migratorDataSource(), "CREATE TABLE site.counsel_reply (id bigint PRIMARY KEY,"
                    + " counsel_id bigint REFERENCES site.counsel (id))");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findSiteForeignKeys();

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("findForeignKeysWithoutIndex 테스트")
    class FindForeignKeysWithoutIndexTest {

        private static final String PARENT = "CREATE TABLE site.counsel (id bigint PRIMARY KEY, kind int NOT NULL,"
                + " UNIQUE (id, kind))";

        private static final String CHILD = "CREATE TABLE site.counsel_reply (id bigint PRIMARY KEY, counsel_id bigint,"
                + " kind int, sent boolean, CONSTRAINT counsel_reply_fk FOREIGN KEY (counsel_id, kind)"
                + " REFERENCES site.counsel (id, kind))";

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
                "SELECT 1",
                "CREATE INDEX ON site.counsel_reply (id, counsel_id)",
                "CREATE INDEX ON site.counsel_reply (counsel_id) WHERE sent",
                "CREATE INDEX ON site.counsel_reply USING brin (counsel_id)",
                "COMMENT ON CONSTRAINT counsel_reply_fk ON site.counsel_reply IS 'kasl:no-index '",
                "COMMENT ON CONSTRAINT counsel_reply_fk ON site.counsel_reply IS '답변의 상담'"
        })
        @DisplayName("외래 키의 열로 시작하는 인덱스도 이유를 적은 표시도 없으면 외래 키와 고칠 방법을 알린다")
        void findForeignKeysWithoutIndex_noUsableIndex_reported(String statement) {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), PARENT);
            Sql.state(database.migratorDataSource(), CHILD);
            Sql.state(database.migratorDataSource(), statement);
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findForeignKeysWithoutIndex();

            // Then
            assertThat(violations).singleElement()
                    .satisfies(violation -> {
                        assertThat(violation.rule()).isEqualTo(Rule.FOREIGN_KEY_WITHOUT_INDEX);
                        assertThat(violation.object()).isEqualTo("site.counsel_reply");
                        assertThat(violation.message()).contains("counsel_reply_fk")
                                .contains("CREATE INDEX ON site.counsel_reply (counsel_id, kind)")
                                .contains("kasl:no-index");
                    });
        }

        @ParameterizedTest(name = "{0}")
        @ValueSource(strings = {
                "CREATE INDEX ON site.counsel_reply (counsel_id, id)",
                "CREATE INDEX ON site.counsel_reply (counsel_id) WHERE counsel_id IS NOT NULL",
                "ALTER TABLE site.counsel_reply ADD UNIQUE (counsel_id, sent)",
                "COMMENT ON CONSTRAINT counsel_reply_fk ON site.counsel_reply IS 'kasl:no-index 행이 열 개를 넘지 않는다'"
        })
        @DisplayName("외래 키의 열로 시작하는 인덱스가 있거나 두지 않은 이유를 적었으면 대상이 아니다")
        void findForeignKeysWithoutIndex_indexedOrExcused_notReported(String statement) {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), PARENT);
            Sql.state(database.migratorDataSource(), CHILD);
            Sql.state(database.migratorDataSource(), statement);
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findForeignKeysWithoutIndex();

            // Then
            assertThat(violations).isEmpty();
        }
    }

    @Nested
    @DisplayName("findAppCreatePrivileges 테스트")
    class FindAppCreatePrivilegesTest {

        @Test
        @DisplayName("app에 스키마의 CREATE 권한이 생기면 잡는다")
        void findAppCreatePrivileges_createGrantedOnSchema_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), "GRANT CREATE ON SCHEMA site TO app");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findAppCreatePrivileges();

            // Then
            assertThat(violations).extracting(SchemaViolation::object)
                    .containsExactly("site");
        }

        @Test
        @DisplayName("app에 임시 테이블을 만드는 DB 권한이 생기면 잡는다")
        void findAppCreatePrivileges_temporaryGrantedOnDatabase_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.superuserDataSource(), "GRANT TEMPORARY ON DATABASE " + database.name() + " TO app");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findAppCreatePrivileges();

            // Then
            assertThat(violations).extracting(SchemaViolation::rule)
                    .containsExactly(Rule.APP_CAN_CREATE);
        }
    }

    @Nested
    @DisplayName("findMutableAuditTables 테스트")
    class FindMutableAuditTablesTest {

        @Test
        @DisplayName("app에 감사 테이블의 DELETE 권한이 생기면 잡는다")
        void findMutableAuditTables_deleteGranted_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), "GRANT DELETE ON kasl_audit.audit_log TO app");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findMutableAuditTables();

            // Then
            assertThat(violations).extracting(SchemaViolation::object)
                    .containsExactly("kasl_audit.audit_log");
        }

        @Test
        @DisplayName("app에 감사 테이블의 한 열만 UPDATE할 권한이 생겨도 잡는다")
        void findMutableAuditTables_columnUpdateGranted_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), "GRANT UPDATE (detail) ON kasl_audit.audit_log TO app");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findMutableAuditTables();

            // Then
            assertThat(violations).extracting(SchemaViolation::object)
                    .containsExactly("kasl_audit.audit_log");
        }
    }

    @Nested
    @DisplayName("findInsertableAuditColumns 테스트")
    class FindInsertableAuditColumnsTest {

        @Test
        @DisplayName("app에 감사 테이블의 표 단위 INSERT 권한이 생기면 id와 occurred_at을 넣을 수 있게 되므로 잡는다")
        void findInsertableAuditColumns_tableLevelInsertGranted_reported() {
            // Given
            KaslTestDatabase database = createMigratedDatabase();
            Sql.state(database.migratorDataSource(), "GRANT INSERT ON kasl_audit.audit_log TO app");
            SchemaInspector inspector = new SchemaInspector(database.migratorDataSource());

            // When
            List<SchemaViolation> violations = inspector.findInsertableAuditColumns();

            // Then
            assertThat(violations).extracting(SchemaViolation::object)
                    .containsExactly("kasl_audit.audit_log.id", "kasl_audit.audit_log.occurred_at");
        }
    }
}
