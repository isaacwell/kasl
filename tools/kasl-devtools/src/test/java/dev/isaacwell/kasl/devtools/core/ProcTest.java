package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class ProcTest {

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("표준 출력을 모으고 끝의 줄바꿈을 뗀 값을 돌려준다")
        void run_capture_returnsStdout() {
            // Given: 인자와 출력은 ASCII만 쓴다. 영문 Windows의 기본 문자셋은 한글을 담지 못해 하위 Java의 인자에서 깨진다(한글은 표준 입력 테스트가 본다)
            Proc proc = Proc.of(Helper.command("err", "hello"))
                    .capture()
                    .stderr(Sink.discard());

            // When
            ProcResult result = proc.run();

            // Then
            assertThat(result.ok()).isTrue();
            assertThat(result.out()).isEqualTo("out:hello");
        }

        @Test
        @DisplayName("표준 입력으로 준 글을 하위 프로세스가 그대로 읽는다")
        void run_stdinText_isPassedToProcess() {
            // Given
            Proc proc = Proc.of(Helper.command("cat"))
                    .stdin("첫 줄\n둘째 줄\n")
                    .capture();

            // When
            ProcResult result = proc.run();

            // Then
            assertThat(result.lines()).containsExactly("첫 줄", "둘째 줄");
        }

        @Test
        @DisplayName("실패한 종료 코드를 예외 없이 돌려준다")
        void run_nonZeroExit_returnsExitCode() {
            // Given
            Proc proc = Proc.of(Helper.command("exit", "3"));

            // When
            ProcResult result = proc.run();

            // Then
            assertThat(result.exitCode()).isEqualTo(3);
        }

        @Test
        @DisplayName("mergeStderr와 파일 출력을 함께 쓰면 표준 출력과 표준 오류를 한 파일에 쓴다")
        void run_mergeStderrToFile_writesBothStreams(@TempDir Path dir) throws Exception {
            // Given
            Path log = dir.resolve("logs/run.log");
            Proc proc = Proc.of(Helper.command("err", "x"))
                    .stdout(Sink.file(log))
                    .mergeStderr();

            // When
            proc.run();

            // Then
            assertThat(Files.readAllLines(log, StandardCharsets.UTF_8)).contains("x", "out:x");
        }

        @Test
        @DisplayName("시간 제한을 넘기면 하위 프로세스까지 끄고 종료 코드 124를 돌려준다")
        void run_timeout_killsTreeAndReturns124(@TempDir Path dir) throws Exception {
            // Given
            Path pidFile = dir.resolve("child.pid");
            RunningProc running = Proc.of(Helper.command("tree", pidFile.toString(), "60"))
                    .timeout(Duration.ofSeconds(1))
                    .cleanups(new Cleanups())
                    .start();
            waitForFile(pidFile);

            // When
            ProcResult result = running.waitFor();

            // Then
            assertThat(result.timedOut()).isTrue();
            assertThat(result.exitCode()).isEqualTo(Exit.TIMEOUT);
            assertThat(childAlive(pidFile)).isFalse();
        }
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("실패하면 하위 프로세스의 종료 코드를 담은 예외를 던진다")
        void check_nonZeroExit_throwsWithExitCode() {
            // Given
            Proc proc = Proc.of(Helper.command("exit", "5"))
                    .label("도우미");

            // When, Then
            assertThatThrownBy(proc::check).isInstanceOfSatisfying(DevToolException.class, e -> {
                assertThat(e.exitCode()).isEqualTo(5);
                assertThat(e.getMessage()).contains("도우미");
            });
        }

        @Test
        @DisplayName("없는 명령은 종료 코드 127로 멈춘다")
        void check_missingCommand_throws127() {
            // Given
            Proc proc = Proc.of("kasl-dev-없는-명령-xyz");

            // When, Then
            assertThatThrownBy(proc::check).isInstanceOfSatisfying(DevToolException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(127));
        }
    }

    @Nested
    @DisplayName("start 테스트")
    class StartTest {

        @Test
        @DisplayName("정리 목록을 돌리면 띄운 프로세스와 그 하위 프로세스가 모두 꺼진다")
        void start_cleanupsRunAll_killsTree(@TempDir Path dir) throws Exception {
            // Given
            Cleanups cleanups = new Cleanups();
            Path pidFile = dir.resolve("child.pid");
            RunningProc running = Proc.of(Helper.command("tree", pidFile.toString(), "60"))
                    .cleanups(cleanups)
                    .start();
            waitForFile(pidFile);

            // When
            cleanups.runAll();

            // Then
            assertThat(running.isAlive()).isFalse();
            assertThat(childAlive(pidFile)).isFalse();
        }

        @Test
        @DisplayName("stopGrace를 준 프로세스는 정리 목록의 기본 기다림이 아니라 그 시간만큼 정리를 기다린다")
        @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows의 destroy는 바로 끝내 종료 훅이 실행되지 않습니다")
        void start_stopGrace_overridesDefault(@TempDir Path dir) throws Exception {
            // Given: TERM을 받으면 1초 걸려 정리하고 파일을 쓰는 프로세스, 기본 기다림은 0.2초
            Cleanups cleanups = new Cleanups();
            cleanups.processGrace(Duration.ofMillis(200));
            Path started = dir.resolve("started");
            Path cleaned = dir.resolve("cleaned");
            Proc.of(Helper.command("slow-exit", started.toString(), cleaned.toString()))
                    .cleanups(cleanups)
                    .stopGrace(Duration.ofSeconds(20))
                    .start();
            waitForFile(started);

            // When
            cleanups.runAll();

            // Then
            assertThat(cleaned).exists();
        }

        @Test
        @DisplayName("끝난 프로세스는 정리 목록에서 빠지고, 등록한 정리는 역순으로 돈다")
        void start_finishedProcess_cleanupTasksRunInReverse() {
            // Given
            Cleanups cleanups = new Cleanups();
            StringBuilder order = new StringBuilder();
            cleanups.register("첫째", () -> order.append("1"));
            cleanups.register("둘째", () -> order.append("2"));
            Proc.of(Helper.command("exit", "0"))
                    .cleanups(cleanups)
                    .run();

            // When
            cleanups.runAll();
            cleanups.runAll();

            // Then
            assertThat(order).hasToString("21");
        }
    }

    @Nested
    @DisplayName("Pipeline.run 테스트")
    class PipelineTest {

        @Test
        @DisplayName("앞 단계가 실패하면 뒤 단계가 성공해도 실패로 본다")
        void run_firstStageFails_reportsItsExitCode() {
            // Given
            Pipeline pipeline = Pipeline.of(List.of(Helper.command("exit", "3"), Helper.command("cat")))
                    .noStdin();

            // When
            Pipeline.Result result = pipeline.run();

            // Then
            assertThat(result.ok()).isFalse();
            assertThat(result.exitCode()).isEqualTo(3);
            assertThat(result.exitCodes()).containsExactly(3, 0);
        }
    }

    @Nested
    @DisplayName("via 테스트")
    class ViaTest {

        @Test
        @DisplayName("Launcher가 명령·작업 폴더·바꾼 환경 변수를 받아 다른 곳의 명령으로 바꾸고, 지운 환경 변수는 넘기지 않는다")
        void via_launcher_wrapsCommandDirAndEnv(@TempDir Path dir) {
            // Given
            Launcher launcher = (command, workDir, env) -> Helper.command("err",
                    String.join(" ", command) + "|" + workDir + "|" + env);
            Proc proc = Proc.of("bash", "-n", "a.sh")
                    .dir(dir)
                    .env("A", "1")
                    .envRemove("B")
                    .via(launcher)
                    .capture()
                    .stderr(Sink.discard());

            // When
            ProcResult result = proc.run();

            // Then
            assertThat(result.out()).isEqualTo("out:bash -n a.sh|" + dir + "|{A=1}");
        }
    }

    private static boolean childAlive(Path pidFile) throws Exception {
        long pid = Long.parseLong(Files.readString(pidFile)
                .trim());
        Optional<ProcessHandle> child = ProcessHandle.of(pid);
        if (child.isEmpty()) {
            return false;
        }
        // 끝났지만 아직 거둬지지 않은 경우를 기다린다
        child.get()
                .onExit()
                .get(10, TimeUnit.SECONDS);
        return child.get()
                .isAlive();
    }

    private static void waitForFile(Path file) throws InterruptedException {
        long deadline = System.nanoTime() + Duration.ofSeconds(30)
                .toNanos();
        while (!Files.exists(file)) {
            if (System.nanoTime() > deadline) {
                throw new AssertionError("파일이 생기지 않았습니다: " + file);
            }
            Thread.sleep(50);
        }
    }

    @Nested
    @DisplayName("launcherOpts 테스트")
    class LauncherOptsTest {

        @Test
        @DisplayName("출력을 파이프로 받는 하위 명령은 개발 명령의 JVM 옵션 환경 변수로 UTF-8 출력 옵션을 받는다")
        void start_capturedOutput_childGetsUtf8LauncherOpts() {
            // Given
            Proc proc = Proc.of(Helper.command("env", "KASL_DEV_OPTS"))
                    .envRemove("KASL_DEV_OPTS")
                    .capture();

            // When
            ProcResult result = proc.run();

            // Then
            assertThat(result.out()).isEqualTo("-Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8");
        }

        @Test
        @DisplayName("출력을 화면에 그대로 잇는 하위 명령에는 옵션을 더하지 않는다(콘솔의 문자셋은 Java가 고른다)")
        void launcherOpts_inherited_returnsNull() {
            // When
            String opts = Proc.launcherOpts(false, "-Xmx1g");

            // Then
            assertThat(opts).isNull();
        }

        @Test
        @DisplayName("이미 있는 옵션 뒤에 빠진 UTF-8 출력 옵션만 더한다")
        void launcherOpts_existingOptions_appendsMissing() {
            // When
            String opts = Proc.launcherOpts(true, " -Xmx1g -Dstdout.encoding=UTF-8 ");

            // Then
            assertThat(opts).isEqualTo("-Xmx1g -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8");
        }

        @Test
        @DisplayName("사용자가 이미 출력 문자셋을 정했으면 바꾸지 않는다")
        void launcherOpts_bothPresent_returnsNull() {
            // When
            String opts = Proc.launcherOpts(true, "-Dstdout.encoding=x -Dstderr.encoding=y");

            // Then
            assertThat(opts).isNull();
        }

        @Test
        @DisplayName("실행 jar를 띄우는 명령은 하위 JVM의 표준 출력·오류를 UTF-8로 쓰게 한다")
        void javaJarCommand_always_hasUtf8OutputBeforeJar() {
            // When
            List<String> command = Proc.javaJarCommand(Path.of("app.jar"), List.of("--x"));

            // Then
            assertThat(command.subList(1, command.size())).containsExactly("-Dstdout.encoding=UTF-8",
                    "-Dstderr.encoding=UTF-8", "-jar", "app.jar", "--x");
        }
    }
}
