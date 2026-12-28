package dev.isaacwell.kasl.repotools.checkos;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

class CheckOsCommandTest {

    private static final String COMMIT = "0123456789abcdef0123456789abcdef01234567";

    private record Outcome(int code, String out, List<List<String>> commands) {
    }

    private static CheckOsCommand.Facts createFacts(String commit) {
        return new CheckOsCommand.Facts() {

            @Override
            public String version(Path root) {
                return "0.1.0";
            }

            @Override
            public String os() {
                return "windows";
            }

            @Override
            public String arch() {
                return "amd64";
            }

            @Override
            public String commit(Path root) {
                return commit;
            }

            @Override
            public LocalDate today() {
                return LocalDate.of(2026, 12, 22);
            }
        };
    }

    /** 단계마다 10초가 흐르는 시계와, 명령의 마지막 인자에 따라 종료 코드를 정하는 가짜로 돌린다. */
    private static Outcome run(Path root, Map<String, Integer> codes, String commit, String... args) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(bytes, true, StandardCharsets.UTF_8);
        PrintStream err = new PrintStream(OutputStream.nullOutputStream(), true, StandardCharsets.UTF_8);
        Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, err,
                new Cleanups());
        List<List<String>> commands = new ArrayList<>();
        AtomicLong clock = new AtomicLong();
        CheckOsCommand command = new CheckOsCommand((line, dir) -> {
            commands.add(line.subList(1, line.size()));
            clock.addAndGet(10_000_000_000L);
            return codes.getOrDefault(String.join(" ", line.subList(1, line.size())), Exit.OK);
        }, createFacts(commit), clock::get);
        int code = command.run(context, List.of(args));
        return new Outcome(code, bytes.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n"),
                commands);
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("단계를 정한 차례로 모두 돌리고 통과하면 결과 한 줄을 찍는다")
        void run_allPass_printsResultLine(@TempDir Path root) {
            // When
            Outcome outcome = run(root, Map.of(), COMMIT);

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.commands()).containsExactly(List.of("doctor"), List.of("build"), List.of("test",
                    "new-site", "--image", "--with-demo", "--check-generated"),
                    List.of("test", "e2e", "demo",
                            "--project=chromium"),
                    List.of("test", "ui", "demo", "--project=chromium"), List.of("check",
                            "deploy"));
            assertThat(outcome.out()).endsWith("kasl-os-check version=0.1.0 os=windows arch=amd64 commit=" + COMMIT
                    + " date=2026-12-22\n")
                    .contains("\ndeploy                 10초 (0분 10초)  통과\n")
                    .contains("\n전체                   60초 (1분 0초)\n");
        }

        @Test
        @DisplayName("한 단계가 실패하면 뒤 단계를 돌리지 않고 그 종료 코드로 끝나며 결과 줄을 찍지 않는다")
        void run_stepFails_stopsWithoutResultLine(@TempDir Path root) {
            // When
            Outcome outcome = run(root, Map.of("build", 1), COMMIT);

            // Then
            assertThat(outcome.code()).isEqualTo(1);
            assertThat(outcome.commands()).containsExactly(List.of("doctor"), List.of("build"));
            assertThat(outcome.out()).contains("OS 확인 실패: build 단계가 실패(종료 코드 1)로 끝나 멈췄습니다")
                    .doesNotContain("kasl-os-check version=");
        }

        @Test
        @DisplayName("건너뛴 단계(77)는 통과가 아니라 실패(1)다")
        void run_stepSkipped_fails(@TempDir Path root) {
            // When
            Outcome outcome = run(root, Map.of("check deploy", Exit.SKIPPED), COMMIT);

            // Then
            assertThat(outcome.code()).isEqualTo(Exit.FAIL);
            assertThat(outcome.out()).contains("deploy 단계가 건너뜀(77)로 끝나 멈췄습니다")
                    .doesNotContain("kasl-os-check version=");
        }

        @Test
        @DisplayName("커밋하지 않은 변경이 있으면 처음에 알리고 결과 줄의 커밋에 그 표시가 남는다")
        void run_dirtyTree_marksCommit(@TempDir Path root) {
            // When
            Outcome outcome = run(root, Map.of(), COMMIT + "-dirty");

            // Then
            assertThat(outcome.code()).isZero();
            assertThat(outcome.out()).startsWith("알림: 커밋하지 않은 변경이 있거나 커밋을 알 수 없습니다")
                    .contains("commit=" + COMMIT + "-dirty date=");
        }

        @Test
        @DisplayName("인자를 받지 않는다(사용법 오류)")
        void run_withArgs_usageError(@TempDir Path root) {
            // When, Then
            assertThatThrownBy(() -> run(root, Map.of(), COMMIT, "--only", "build")).isInstanceOfSatisfying(
                    DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
        }
    }
}
