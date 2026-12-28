package dev.isaacwell.kasl.devtools.site.dependencylocks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

/** 사이트의 {@code update dependency-locks}가 무엇을 어떤 차례로 부르는지. Gradle·npm은 띄우지 않는다. */
class UpdateDependencyLocksCommandTest {

    /** 받은 명령 줄을 "폴더: 명령" 형식으로 적고, 정한 명령에서 실패 코드를 낸다. */
    private static final class Recorder implements UpdateDependencyLocksCommand.Steps {

        private final Path root;
        private final List<String> lines = new ArrayList<>();
        private final String failOn;

        Recorder(Path root, String failOn) {
            this.root = root;
            this.failOn = failOn;
        }

        @Override
        public int run(List<String> command, Path dir) {
            String line = String.join(" ", command)
                    .replace(root.resolve("gradlew")
                            .toString(), "gradlew")
                    .replace("npm.cmd ", "npm ");
            String where = root.relativize(dir)
                    .toString();
            String entry = (where.isEmpty() ? "." : where) + ": " + line;
            lines.add(entry);
            return entry.equals(failOn) ? Exit.FAIL : Exit.OK;
        }
    }

    private static Context createContext(Path root) {
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), sink, sink, new Cleanups());
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("대상이 없으면 백엔드 의존성 목록 작업으로 잠금 파일을 쓴 뒤 frontend에서 npm install을 돈다")
        void run_both_backendThenFrontend(@TempDir Path root) {
            // Given
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new UpdateDependencyLocksCommand(recorder, false).run(createContext(root),
                    List.of(UpdateDependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew backend:dependencies --write-locks",
                    "frontend: npm install");
        }

        @Test
        @DisplayName("백엔드가 실패하면 프론트를 돌리지 않고 그 코드로 끝낸다")
        void run_backendFails_stopsBeforeFrontend(@TempDir Path root) {
            // Given
            Recorder recorder = new Recorder(root, ".: gradlew backend:dependencies --write-locks");

            // When
            int exit = new UpdateDependencyLocksCommand(recorder, false).run(createContext(root),
                    List.of(UpdateDependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).containsExactly(".: gradlew backend:dependencies --write-locks");
        }

        @Test
        @DisplayName("frontend 대상은 npm install만 돈다")
        void run_frontend_npmInstallOnly(@TempDir Path root) {
            // Given
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new UpdateDependencyLocksCommand(recorder, false).run(createContext(root),
                    List.of(UpdateDependencyLocksCommand.FRONTEND));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly("frontend: npm install");
        }

        @Test
        @DisplayName("대상 뒤의 인자는 받지 않고 사용법 오류로 끝낸다")
        void run_extraArgs_usageError(@TempDir Path root) {
            // Given
            Recorder recorder = new Recorder(root, "");
            UpdateDependencyLocksCommand command = new UpdateDependencyLocksCommand(recorder, false);

            // When, Then
            assertThatThrownBy(() -> command.run(createContext(root), List.of(UpdateDependencyLocksCommand.BACKEND,
                    "--offline"))).isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThat(recorder.lines).isEmpty();
        }
    }
}
