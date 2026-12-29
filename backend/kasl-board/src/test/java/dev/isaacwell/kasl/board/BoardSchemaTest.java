package dev.isaacwell.kasl.board;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.db.KaslMigrator;
import dev.isaacwell.kasl.db.MigrationReport;
import dev.isaacwell.kasl.db.MigrationSettings;
import dev.isaacwell.kasl.db.SchemaInspector;
import dev.isaacwell.kasl.db.SchemaViolation;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.time.Duration;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 기본 게시판의 스키마 변경({@code db/kasl-board}) 테스트: 코어 뒤에 적용되는지, 권한 규칙을 어기지 않는지, 앱 계정이 테이블을 쓸 수 있는지.
 */
class BoardSchemaTest {

    private static KaslTestDatabase createBootstrappedDatabase() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        return database;
    }

    @Nested
    @DisplayName("migrate 테스트")
    class MigrateTest {

        @Test
        @DisplayName("클래스패스에서 찾은 게시판 모듈의 변경은 코어 다음에 적용되고 이력은 kasl.schema_history_board에 남는다")
        void migrate_discoveredModules_appliesBoardAfterCore() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();

            // When
            MigrationReport report = database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());

            // Then
            assertThat(report.stages()).extracting(MigrationReport.Stage::name, MigrationReport.Stage::historyTable)
                    .containsExactly(tuple("core", "kasl.schema_history"), tuple("board", "kasl.schema_history_board"));
        }

        @Test
        @DisplayName("이미 적용한 DB에 다시 실행하면 게시판 단계는 아무것도 적용하지 않는다")
        void migrate_calledTwice_appliesNothingSecondTime() {
            // Given
            KaslTestDatabase database = createBootstrappedDatabase();
            database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());

            // When
            MigrationReport second = database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());

            // Then
            assertThat(second.migrationsExecuted()).isZero();
        }

        @Test
        @DisplayName("이미 있는 글이 많아 채우는 시간의 합이 문장 실행 한도를 넘어도 검색용 글자를 모두 채운다")
        void migrate_fillLongerThanStatementTimeout_fillsEveryPost() {
            // Given: V2까지 적용한 때로 되돌리고, 글 하나를 채우는 데 0.05초가 걸리게 한다. 글 64건은 3초가 넘는다
            KaslTestDatabase database = createBootstrappedDatabase();
            database.migrate(KaslMigrator.discoverModules(), MigrationSettings.defaults());
            JdbcClient jdbcClient = JdbcClient.create(database.superuserDataSource());
            List.of("DELETE FROM kasl.schema_history_board WHERE version IN ('3', '4')",
                    "DROP INDEX kasl.board_post_public_all_ix",
                    "ALTER TABLE kasl.board_post DROP CONSTRAINT board_post_body_text_ck",
                    "ALTER TABLE kasl.board_post DISABLE TRIGGER board_post_fill_text_tr", """
                            INSERT INTO kasl.board (created_at, updated_at, version, slug, description)
                            VALUES (now(), now(), 0, 'notice', '')
                            """,
                    """
                            INSERT INTO kasl.board_post (created_at, updated_at, version, status, locale, board_id, title,
                                                         body, html_sanitizer_version, pinned)
                            SELECT now(), now(), 0, 'DRAFT', 'ko', b.id, '제목', '<p>본문</p>', 1, false
                              FROM kasl.board b, generate_series(1, 64)
                            """,
                    "ALTER TABLE kasl.board_post ENABLE TRIGGER board_post_fill_text_tr", """
                            ALTER TABLE kasl.board_post ADD CONSTRAINT board_post_body_text_ck
                                CHECK (body_text IS NOT NULL) NOT VALID
                            """, """
                            CREATE FUNCTION kasl.slow_fill() RETURNS trigger LANGUAGE plpgsql
                                AS $$ BEGIN PERFORM pg_sleep(0.05); RETURN NEW; END $$
                            """, """
                            CREATE TRIGGER slow_fill_tr BEFORE UPDATE ON kasl.board_post
                                FOR EACH ROW EXECUTE FUNCTION kasl.slow_fill()
                            """)
                    .forEach(sql -> jdbcClient.sql(sql)
                            .update());

            // When
            database.migrate(KaslMigrator.discoverModules(), new MigrationSettings(Duration.ofSeconds(5),
                    Duration.ofSeconds(2), false, null));

            // Then
            assertThat(jdbcClient.sql("SELECT body_text FROM kasl.board_post")
                    .query(String.class)
                    .list()).hasSize(64)
                    .containsOnly(" 본문 ");
        }
    }

    @Nested
    @DisplayName("inspect 테스트")
    class InspectTest {

        @Test
        @DisplayName("게시판의 변경까지 적용한 DB에는 권한 규칙 위반이 없다")
        void inspect_databaseWithBoardSchema_hasNoViolations() {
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
        @DisplayName("앱 계정은 게시판·분류·글 테이블을 읽고 쓸 수 있다(부트스트랩의 기본 권한)")
        void inspect_boardTables_areWritableByApp() {
            // Given
            JdbcClient jdbcClient = JdbcClient.create(KaslPostgres.shared()
                    .database()
                    .superuserDataSource());

            // When
            List<String> missing = jdbcClient
                    .sql("""
                            SELECT t.name || ':' || p.privilege
                              FROM (VALUES ('kasl.board'), ('kasl.board_category'), ('kasl.board_description'), ('kasl.board_post')) AS t(name)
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
