package dev.isaacwell.kasl.core;

import static org.assertj.core.api.Assertions.assertThat;

import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 서버 명령 {@code migrate-repair}의 인자, 미리 보기, 점검 모드 확인. 뒷정리 자체(색인과 실패 행)는 {@code KaslMigratorTest}가 본다.
 */
class MigrateRepairTest {

    private static final String FAILED_ROWS = "SELECT count(*) FROM kasl.schema_history WHERE NOT success";

    @TempDir
    Path temp;

    /** 코어를 적용한 뒤, 트랜잭션 밖 파일이 실패한 것처럼 코어 이력에 실패 행 하나를 넣은 DB. */
    private KaslTestDatabase createDatabaseWithFailedRow() {
        KaslTestDatabase database = KaslPostgres.shared()
                .createEmptyDatabase();
        database.bootstrap();
        database.migrate();
        JdbcClient.create(database.superuserDataSource())
                .sql("""
                        INSERT INTO kasl.schema_history (installed_rank, version, description, type, script, checksum,
                                                         installed_by, execution_time, success)
                        VALUES (9999, '9999', 'failed', 'SQL', 'V1__core.sql', 0, 'migrator', 0, false)
                        """)
                .update();
        return database;
    }

    private String[] createArgs(KaslTestDatabase database, Path marker, String... extra) {
        List<String> args = new ArrayList<>(List.of("--kasl.mode=migrate-repair",
                "--spring.datasource.url=" + database.jdbcUrl(), "--kasl.site.code=" + database.name(),
                "--kasl.migrate.password=" + database.migratorPassword(), "--kasl.environment=development",
                "--kasl.maintenance.marker=" + marker));
        args.addAll(List.of(extra));
        return args.toArray(String[]::new);
    }

    private static String queryString(KaslTestDatabase database, String sql) {
        return JdbcClient.create(database.superuserDataSource())
                .sql(sql)
                .query((result, rowNumber) -> String.valueOf(result.getObject(1)))
                .single();
    }

    private record Outcome(int code, String output) {
    }

    private static Outcome runRepair(String... args) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        int code = MigrateRepair.run(new PrintStream(buffer, true, StandardCharsets.UTF_8), args);
        return new Outcome(code, buffer.toString(StandardCharsets.UTF_8));
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @ParameterizedTest
        @ValueSource(strings = {"", "--reason=", "--reason=  "})
        @DisplayName("사유가 없으면 DB에 접속하지 않고 사용법 오류(2)로 끝난다")
        void run_withoutReason_usage(String reason) {
            // Given
            String[] args = reason.isEmpty()
                    ? new String[]{"--kasl.mode=migrate-repair"}
                    : new String[]{"--kasl.mode=migrate-repair", reason};

            // When
            Outcome outcome = runRepair(args);

            // Then
            assertThat(List.of(outcome.code(), outcome.output()
                    .contains("--reason"))).containsExactly(2, true);
        }

        @ParameterizedTest
        @ValueSource(strings = {"--dry-run=false", "--dry-run=true", "--apply", "--force"})
        @DisplayName("값을 붙인 --dry-run과 모르는 인자는 사용법 오류(2)다")
        void run_badOption_usage(String option) {
            // Given
            String[] args = {"--kasl.mode=migrate-repair", "--reason=시험", option};

            // When
            Outcome outcome = runRepair(args);

            // Then
            assertThat(outcome.code()).isEqualTo(2);
        }

        @Test
        @DisplayName("미리 보기는 계획을 쓰고 아무것도 바꾸지 않는다(점검 모드가 아니어도 된다)")
        void run_dryRun_printsPlanAndChangesNothing() {
            // Given
            KaslTestDatabase database = createDatabaseWithFailedRow();
            Path absent = temp.resolve("maint-absent");

            // When
            Outcome outcome = runRepair(createArgs(database, absent, "--reason=시험: 미리 보기", "--dry-run"));

            // Then
            assertThat(List.of(outcome.code(), outcome.output()
                    .contains("V1__core.sql"), queryString(database, FAILED_ROWS)))
                    .containsExactly(0, true, "1");
        }

        @Test
        @DisplayName("계획과 결과는 코어 사전의 문구로 쓰고, 순번에는 천 단위 구분 기호를 붙이지 않는다")
        void run_dryRun_printsMessagesFromDictionary() {
            // Given
            KaslTestDatabase database = createDatabaseWithFailedRow();
            Path absent = temp.resolve("maint-absent");

            // When
            Outcome outcome = runRepair(createArgs(database, absent, "--reason=시험: 문구", "--dry-run"));

            // Then
            assertThat(outcome.output()).contains("순번 9999,", "미리 보기라 아무것도 변경하지 않았습니다.")
                    .doesNotContain("kasl.ops.migrate-repair.");
        }

        @Test
        @DisplayName("점검 모드가 아니면(표시 파일 없음) 아무것도 지우지 않고 2로 끝난다")
        void run_notInMaintenance_refusesWithoutChange() {
            // Given
            KaslTestDatabase database = createDatabaseWithFailedRow();
            Path absent = temp.resolve("maint-absent");

            // When
            Outcome outcome = runRepair(createArgs(database, absent, "--reason=시험: 점검 모드 아님"));

            // Then
            assertThat(List.of(outcome.code(), outcome.output()
                    .contains("점검 모드에서만"), queryString(database, FAILED_ROWS)))
                    .containsExactly(2, true, "1");
        }

        @Test
        @DisplayName("점검 모드에서는 실패 행을 지우고 감사 로그에 사유를 남긴다")
        void run_inMaintenance_deletesFailedRowAndRecordsReason() throws IOException {
            // Given
            KaslTestDatabase database = createDatabaseWithFailedRow();
            Path marker = Files.writeString(temp.resolve("on"), "round");

            // When
            Outcome outcome = runRepair(createArgs(database, marker, "--reason=시험: 점검 중 정리"));

            // Then
            assertThat(List.of(outcome.code(), queryString(database, FAILED_ROWS), queryString(database,
                    "SELECT detail ->> 'reason' FROM kasl_audit.audit_log WHERE action = 'db.migrate-repair.start'")))
                    .containsExactly(0, "0", "시험: 점검 중 정리");
        }
    }
}
