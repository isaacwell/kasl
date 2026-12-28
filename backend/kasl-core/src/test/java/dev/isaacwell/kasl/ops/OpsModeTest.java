package dev.isaacwell.kasl.ops;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import dev.isaacwell.kasl.audit.AuditChannel;
import dev.isaacwell.kasl.core.KaslApplication;
import dev.isaacwell.kasl.test.KaslPostgres;
import dev.isaacwell.kasl.test.KaslTestDatabase;
import dev.isaacwell.kasl.testapp.TestApplication;
import dev.isaacwell.kasl.testapp.TestOpsCommands;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * 서버 명령 모드를 실제 인자로 실행해 확인한다: {@code KaslApplication.ops}가 사이트 앱을 웹 서버와 예약 작업 없이 띄우고 명령 하나를 실행한다.
 */
@ExtendWith(OutputCaptureExtension.class)
class OpsModeTest {

    /** 앱을 직접 띄우는 서버 명령의 업로드 폴더와 내장 Tomcat 작업 폴더(KaslTestDatabase.commandLineArgs, 임시 폴더 검사). */
    @TempDir
    static Path opsTempDir;

    @BeforeEach
    void cleanUp() {
        database().truncateAll();
    }

    private static KaslTestDatabase database() {
        return KaslPostgres.shared()
                .database();
    }

    private static String[] createArgs(String command, String... commandArgs) {
        List<String> args = new ArrayList<>();
        args.add("--kasl.ops=" + command);
        args.addAll(database().commandLineArgs(opsTempDir));
        args.addAll(List.of(commandArgs));
        return args.toArray(String[]::new);
    }

    private static List<Map<String, @Nullable Object>> findOpsAuditRows() {
        return JdbcClient.create(database().superuserDataSource())
                .sql("""
                        SELECT action, actor_type, actor_name, channel, target_id, target_label, detail->>'reason' AS reason,
                               detail->>'exit_code' AS exit_code, detail->'options' AS options
                          FROM kasl_audit.audit_log
                         WHERE action LIKE 'ops.command.%'
                         ORDER BY id
                        """)
                .query()
                .listOfRows();
    }

    @Nested
    @DisplayName("ops 테스트")
    class OpsTest {

        @Test
        @DisplayName("모르는 명령이면 0이 아닌 코드로 끝난다")
        void ops_unknownCommand_returnsUsageCode() {
            // Given
            String[] args = createArgs("no-such-command");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("모르는 명령이면 쓸 수 있는 명령 목록을 보여 준다")
        void ops_unknownCommand_printsCommandList(CapturedOutput output) {
            // Given
            String[] args = createArgs("no-such-command");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(output.getOut()).contains("no-such-command")
                    .contains("list-commands")
                    .contains("replay")
                    .contains("test-mutate");
        }

        @Test
        @DisplayName("list-commands는 명령 목록을 보여 주고 0으로 끝난다")
        void ops_listCommands_returnsZero() {
            // Given
            String[] args = createArgs("list-commands");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
        }

        @Test
        @DisplayName("서버 명령은 첫 관리자와 기본 역할을 만들지 않는다(앱이 시작할 때만 만든다)")
        void ops_withBootstrapUsername_createsNoAdmin() {
            // Given
            String[] args = createArgs("list-commands", "--kasl.admin.bootstrap-username=site-owner-7");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            long admins = JdbcClient.create(database().superuserDataSource())
                    .sql("SELECT count(*) FROM kasl.admin_user")
                    .query(Long.class)
                    .single();
            assertThat(List.of(exitCode, admins)).containsExactly(OpsExitCode.OK, 0L);
        }

        @Test
        @DisplayName("상태를 바꾸는 명령을 사유 없이 실행하면 거부하고 명령을 실행하지 않는다")
        void ops_mutatingCommandWithoutReason_rejectedAndNotExecuted(CapturedOutput output) {
            // Given
            String[] args = createArgs("test-mutate");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
            assertThat(output.getOut()).doesNotContain(TestOpsCommands.MUTATED_MARK);
        }

        @Test
        @DisplayName("사유가 빈 글자여도 거부한다")
        void ops_mutatingCommandWithBlankReason_rejected() {
            // Given
            String[] args = createArgs("test-mutate", "--reason=  ");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("거부된 실행은 감사 로그에 남지 않는다")
        void ops_mutatingCommandWithoutReason_recordsNothing() {
            // Given
            String[] args = createArgs("test-mutate");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(findOpsAuditRows()).isEmpty();
        }

        @Test
        @DisplayName("사유를 주면 명령을 실행하고 0으로 끝난다")
        void ops_mutatingCommandWithReason_executesAndReturnsZero(CapturedOutput output) {
            // Given
            String[] args = createArgs("test-mutate", "--reason=복구 훈련", "--note=hello");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
            assertThat(output.getOut()).contains(TestOpsCommands.MUTATED_MARK + " note=hello");
        }

        @Test
        @DisplayName("실행의 시작과 끝이 감사 로그에 SYSTEM 경로로 사유, 종료 코드와 함께 남는다")
        void ops_mutatingCommandWithReason_recordsStartAndFinish() {
            // Given
            String[] args = createArgs("test-mutate", "--reason=복구 훈련");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(findOpsAuditRows())
                    .extracting(row -> row.get("action"), row -> row.get("actor_type"), row -> row.get("actor_name"),
                            row -> row.get("channel"), row -> row.get("target_id"), row -> row.get("reason"),
                            row -> row.get("exit_code"))
                    .containsExactly(
                            tuple("ops.command.start", "SYSTEM", "kasl-cmd",
                                    AuditChannel.SYSTEM.name(), "test-mutate", "복구 훈련", null),
                            tuple("ops.command.finish", "SYSTEM", "kasl-cmd",
                                    AuditChannel.SYSTEM.name(), "test-mutate", null, "0"));
        }

        @Test
        @DisplayName("감사 로그의 대상 이름은 명령 이름이 아니라 명령 설명의 첫 문장이다")
        void ops_mutatingCommandWithReason_recordsDescriptionAsTargetLabel() {
            // Given
            String[] args = createArgs("test-mutate", "--reason=복구 훈련");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(findOpsAuditRows()).extracting(row -> row.get("target_label"))
                    .containsExactly("테스트용 상태 변경 명령입니다.", "테스트용 상태 변경 명령입니다.");
        }

        @Test
        @DisplayName("감사 로그에 인자는 남기되 비밀로 표시한 인자의 값은 가린다")
        void ops_sensitiveOption_maskedInAuditLog() {
            // Given
            String[] args = createArgs("test-mutate", "--reason=복구 훈련", "--note=hello", "--secret=top-secret");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            String options = String.valueOf(findOpsAuditRows().get(0)
                    .get("options"));
            assertThat(options).contains("hello")
                    .contains("****")
                    .doesNotContain("top-secret");
        }

        @Test
        @DisplayName("명령이 정의하지 않은 인자가 있으면 오타로 보고 실행하지 않는다")
        void ops_undefinedOption_rejected() {
            // Given
            String[] args = createArgs("test-mutate", "--reason=복구 훈련", "--nota=hello");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.USAGE);
        }

        @Test
        @DisplayName("명령이 예외를 던지면 0이 아닌 코드로 끝난다")
        void ops_commandThrows_returnsFailedCode() {
            // Given
            String[] args = createArgs("test-fail", "--reason=실패 확인");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
        }

        @Test
        @DisplayName("실패한 실행도 감사 로그에 종료 코드와 함께 남는다")
        void ops_commandThrows_recordsFailedExitCode() {
            // Given
            String[] args = createArgs("test-fail", "--reason=실패 확인");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(findOpsAuditRows()).extracting(row -> row.get("exit_code"))
                    .containsExactly(null, "1");
        }

        @Test
        @DisplayName("서버 명령 컨텍스트는 app DB 계정으로 뜨고 예약 작업을 켜지 않는다")
        void ops_probeCommand_runsAsAppWithoutScheduling(CapturedOutput output) {
            // Given
            String[] args = createArgs("test-probe", "--kasl.scheduling.enabled=true");

            // When
            KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(output.getOut()).contains("PROBE user=app schedulers=0");
        }
    }

    @Nested
    @DisplayName("sbom 테스트")
    class SbomTest {

        @Test
        @DisplayName("jar의 백엔드·화면 SBOM을 종류, 이름, 버전, 라이선스로 한 줄씩 보이고 0으로 끝난다")
        void sbom_withSboms_printsBackendAndFrontendComponents(CapturedOutput output) {
            // Given
            String[] args = createArgs("sbom",
                    "--kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json",
                    "--kasl.i18n.locales=ko,en");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.OK);
            assertThat(output.getOut()).contains("# KASL 9.9.9-test, 사이트 1.4.0, 릴리스 v1.4.0 (커밋 abc1234)")
                    .contains(
                            "backend\tjakarta.annotation:jakarta.annotation-api\t3.0.0\tEPL-2.0 / GPL-2.0-with-classpath-exception")
                    .contains("frontend\t@tanstack/react-query\t5.0.0\tMIT");
        }

        @Test
        @DisplayName("--find는 이름에 그 글자가 든 것만 보이고, 하나도 없으면 1로 끝난다")
        void sbom_findMissing_returnsFailure(CapturedOutput output) {
            // Given
            String[] args = createArgs("sbom", "--find=log4j",
                    "--kasl.frontend.manifest=classpath:fixtures/first-html/kasl-manifest.json",
                    "--kasl.i18n.locales=ko,en");

            // When
            int exitCode = KaslApplication.ops(TestApplication.class, args);

            // Then
            assertThat(exitCode).isEqualTo(OpsExitCode.FAILED);
            assertThat(output.getOut()).contains("log4j")
                    .doesNotContain("backend\t");
        }
    }
}
