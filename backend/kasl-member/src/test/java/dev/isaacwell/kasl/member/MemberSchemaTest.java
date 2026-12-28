package dev.isaacwell.kasl.member;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.db.SchemaInspector;
import dev.isaacwell.kasl.db.SchemaViolation;
import dev.isaacwell.kasl.test.KaslPostgres;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 회원 모듈의 스키마 변경({@code db/kasl-member}) 테스트: 이력 테이블, 권한 규칙, 앱 계정의 권한.
 */
class MemberSchemaTest {

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("회원 모듈의 변경 이력은 kasl.schema_history_member에 남는다")
        void migrate_sharedDatabase_recordsHistoryInModuleTable() {
            // Given
            JdbcClient jdbcClient = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<String> scripts = jdbcClient.sql(
                    "SELECT script FROM kasl.schema_history_member WHERE success ORDER BY installed_rank")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();

            // Then
            assertThat(scripts).contains("V1__member.sql");
        }
    }

    @Nested
    @DisplayName("inspect 테스트")
    class InspectTest {

        @Test
        @DisplayName("회원 모듈의 변경까지 적용한 DB에는 권한 규칙 위반이 없다")
        void inspect_databaseWithMemberSchema_hasNoViolations() {
            // Given
            SchemaInspector inspector = new SchemaInspector(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<SchemaViolation> violations = inspector.inspect();

            // Then
            assertThat(violations).isEmpty();
        }

        @Test
        @DisplayName("앱 계정은 회원 모듈의 테이블을 읽고 쓸 수 있다(부트스트랩의 기본 권한)")
        void inspect_memberTables_areWritableByApp() {
            // Given
            JdbcClient jdbcClient = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<String> missing = jdbcClient
                    .sql("""
                            SELECT t.name || ':' || p.privilege
                              FROM (VALUES ('kasl.member'), ('kasl.member_token'), ('kasl.member_invite'),
                                           ('kasl.member_session'), ('kasl.member_consent'), ('kasl.member_incident_recipient'),
                                           ('kasl.member_job_state'),
                                           ('kasl.member_upload'), ('kasl.member_credential'), ('kasl.member_passkey_handle'), ('kasl.member_identity'),
                                           ('kasl.member_social')) AS t(name)
                             CROSS JOIN (VALUES ('SELECT'), ('INSERT'), ('UPDATE'), ('DELETE')) AS p(privilege)
                             WHERE NOT pg_catalog.has_table_privilege('app', t.name, p.privilege)
                            """)
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();

            // Then
            assertThat(missing).isEmpty();
        }
    }
}
