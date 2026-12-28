package dev.isaacwell.kasl.ai;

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
 * AI 모듈의 스키마 변경({@code db/kasl-ai}) 테스트: 이력 테이블, 권한 규칙, 앱 계정의 권한.
 */
class AiSchemaTest {

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("AI 모듈의 변경 이력은 kasl.schema_history_ai에 남는다")
        void migrate_sharedDatabase_recordsHistoryInModuleTable() {
            // Given
            JdbcClient jdbcClient = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<String> scripts = jdbcClient.sql(
                    "SELECT script FROM kasl.schema_history_ai WHERE success ORDER BY installed_rank")
                    .query((result, rowNumber) -> String.valueOf(result.getString(1)))
                    .list();

            // Then
            assertThat(scripts).contains("V1__ai.sql");
        }
    }

    @Nested
    @DisplayName("inspect 테스트")
    class InspectTest {

        @Test
        @DisplayName("AI 모듈의 변경까지 적용한 DB에는 권한 규칙 위반이 없다")
        void inspect_databaseWithAiSchema_hasNoViolations() {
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
        @DisplayName("앱 계정은 AI 모듈의 테이블을 읽고 쓸 수 있다(부트스트랩의 기본 권한)")
        void inspect_aiTables_areWritableByApp() {
            // Given
            JdbcClient jdbcClient = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<String> missing = jdbcClient.sql("""
                    SELECT t.name || ':' || p.privilege
                      FROM (VALUES ('kasl.ai_usage'), ('kasl.ai_assist'), ('kasl.ai_assistant_stat')) AS t(name)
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
