package dev.isaacwell.kasl.devtools.site.sitebuild;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.io.UncheckedIOException;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Command;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * 사이트의 {@code ./kasl build|test unit|format [backend|frontend]}. 실제 Gradle·npm 대신 실행할 명령 줄을 기록한다.
 */
class SiteBuildTest {

    /** 받은 명령 줄을 "폴더: 명령" 형식으로 적고, 정한 명령에서 실패 코드를 낸다. */
    private static final class Recorder implements SiteBuild.Steps {

        private final Path root;
        private final List<String> lines = new ArrayList<>();
        private final String failOn;
        private final List<String> rewrite = new ArrayList<>();

        Recorder(Path root, String failOn) {
            this.root = root;
            this.failOn = failOn;
        }

        /** 명령마다(Gradle 빌드 흉내) 이 파일들(루트에 대한 경로)을 새 내용으로 쓴다. */
        Recorder rewriting(String... paths) {
            rewrite.addAll(List.of(paths));
            return this;
        }

        @Override
        public int run(List<String> command, Path dir) {
            String line = String.join(" ", command)
                    .replace(root.resolve("gradlew.bat")
                            .toString(), "gradlew")
                    .replace(root.resolve("gradlew")
                            .toString(), "gradlew")
                    .replace("npm.cmd ", "npm ");
            String where = root.relativize(dir)
                    .toString();
            lines.add((where.isEmpty() ? "." : where) + ": " + line);
            for (String path : rewrite) {
                try {
                    Files.createDirectories(root.resolve(path)
                            .getParent());
                    Files.writeString(root.resolve(path), "made by " + line);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            return line.equals(failOn) ? 1 : Exit.OK;
        }
    }

    private static Context createContext(Path root) {
        PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), sink, sink, new Cleanups());
    }

    private static Path createSite(Path root, boolean spec, boolean nodeModules) throws IOException {
        Files.createDirectories(root.resolve("frontend"));
        if (nodeModules) {
            Files.createDirectories(root.resolve("frontend/node_modules"));
        }
        if (spec) {
            Files.createDirectories(root.resolve("backend/build/openapi"));
            Files.writeString(root.resolve("backend/build/openapi/site.json"), "{}");
        }
        return root;
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("build를 대상 없이 부르면 Gradle build 하나만 실행한다(사이트의 Gradle 빌드가 프론트 검사와 빌드를 맡는다)")
        void run_buildWithoutTarget_runsGradleBuildOnly(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createContext(root), List.of(
                    SiteBuild.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew build");
        }

        @Test
        @DisplayName("build backend는 프론트 작업 둘(frontendCheck, frontendBuild)을 빼고 남은 인자를 Gradle에 넘긴다")
        void run_buildBackend_excludesFrontendTasks(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createContext(root), List.of("backend",
                    "--write-locks"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(
                    ".: gradlew build -x frontendCheck -x frontendBuild --write-locks");
        }

        @Test
        @DisplayName("build frontend는 npm run check 뒤에 :backend:frontendBuild를 실행한다")
        void run_buildFrontend_checksThenBuilds(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, true, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createContext(root), List.of(
                    "frontend"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: npm --prefix frontend run check",
                    ".: gradlew --quiet :backend:frontendBuild");
        }

        @Test
        @DisplayName("build frontend는 API 명세가 없어도 시작한다(API 타입은 다시 만들지 않고 커밋된 것을 쓴다)")
        void run_buildFrontendWithoutSpec_runs(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createContext(root), List.of(
                    "frontend"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: npm --prefix frontend run check",
                    ".: gradlew --quiet :backend:frontendBuild");
        }

        @Test
        @DisplayName("frontend/node_modules가 없으면 frontend/에서 npm ci --ignore-scripts를 먼저 한다")
        void run_withoutNodeModules_installsFirst(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.TEST, recorder, false).run(createContext(root), List.of(
                    "frontend"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly("frontend: npm ci --ignore-scripts",
                    ".: npm --prefix frontend run test:only");
        }

        @Test
        @DisplayName("test unit을 대상 없이 부르면 Gradle test 뒤 프론트 test:only를 실행하고, 백엔드가 실패하면 거기서 멈춘다")
        void run_testWithoutTarget_stopsAtBackendFailure(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "gradlew test");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.TEST, recorder, false).run(createContext(root), List.of(
                    SiteBuild.BOTH));

            // Then
            assertThat(exit).isEqualTo(1);
            assertThat(recorder.lines).containsExactly(".: gradlew test");
        }

        @Test
        @DisplayName("format을 대상 없이 부르면 spotlessApply 뒤 프론트 format을 실행한다")
        void run_formatWithoutTarget_runsBoth(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.FORMAT, recorder, false).run(createContext(root), List.of(
                    SiteBuild.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew spotlessApply",
                    ".: npm --prefix frontend run format");
        }

        @Test
        @DisplayName("대상 없이 인자를 주면 어느 도구로 갈지 모호해 사용법 오류(2)다")
        void run_argsWithoutTarget_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, false);
            SiteBuild build = new SiteBuild(SiteBuild.Mode.BUILD, new Recorder(root, ""), false);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of(SiteBuild.BOTH, "--write-locks")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            Exit.USAGE));
        }

        @Test
        @DisplayName("프론트 대상에 인자를 주면 npm 명령은 frontend/에서 직접 실행하라고 알리고 사용법 오류(2)다")
        void run_frontendWithArgs_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, true, true);
            SiteBuild build = new SiteBuild(SiteBuild.Mode.BUILD, new Recorder(root, ""), false);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of("frontend", "--watch")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(Exit.USAGE);
                        assertThat(e.getMessage()).isEqualTo(SiteBuild.FRONTEND_ARGS);
                    });
        }

        @Test
        @DisplayName("Windows에서는 gradlew.bat가 바꿔 버리는 글자가 든 인자를 실행 전에 거부한다")
        void run_windowsUnsafeArg_rejectedBeforeRunning(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, false);
            Recorder recorder = new Recorder(root, "");
            SiteBuild test = new SiteBuild(SiteBuild.Mode.TEST, recorder, true);

            // When, Then
            assertThatThrownBy(() -> test.run(createContext(root), List.of("backend", "--tests", "*a|b*")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> {
                        assertThat(e.exitCode()).isEqualTo(Exit.USAGE);
                        assertThat(e.getMessage()).contains("gradlew.bat", "|");
                    });
            assertThat(recorder.lines).isEmpty();
        }
    }

    @Nested
    @DisplayName("생성 파일 테스트")
    class GeneratedTest {

        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        private final ByteArrayOutputStream err = new ByteArrayOutputStream();

        private Context createRecordingContext(Path root) {
            return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(),
                    new PrintStream(out, true, StandardCharsets.UTF_8),
                    new PrintStream(err, true, StandardCharsets.UTF_8),
                    new Cleanups());
        }

        private String text(ByteArrayOutputStream stream) {
            return stream.toString(StandardCharsets.UTF_8);
        }

        @Test
        @DisplayName("빌드가 생성 파일을 다시 쓰면 끝에 바뀐 파일을 알리고 종료 코드는 그대로 0이다")
        void run_buildRewritesGenerated_announcesAndSucceeds(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Files.createDirectories(root.resolve("frontend/src/generated"));
            Files.writeString(root.resolve("frontend/src/generated/site-api.ts"), "old");
            Files.writeString(root.resolve("frontend/src/generated/build-settings.ts"), "made by gradlew build");
            Recorder recorder = new Recorder(root, "").rewriting("frontend/src/generated/site-api.ts",
                    "frontend/src/generated/build-settings.ts");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createRecordingContext(root), List.of(
                    SiteBuild.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(text(out)).endsWith("생성 파일이 변경되었습니다. 커밋에 추가하세요:" + System.lineSeparator()
                    + "  frontend/src/generated/site-api.ts" + System.lineSeparator());
        }

        @Test
        @DisplayName("생성 파일이 그대로면 알리지 않는다")
        void run_nothingChanged_noNotice(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, new Recorder(root, ""), false).run(
                    createRecordingContext(root), List.of(SiteBuild.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(text(out)).doesNotContain("생성 파일");
        }

        @Test
        @DisplayName("빌드가 실패해도 바뀐 생성 파일은 알리고, 실패 코드를 그대로 돌려준다")
        void run_buildFails_stillAnnounces(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "gradlew build").rewriting("frontend/src/generated/site-api.ts");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createRecordingContext(root), List.of(
                    SiteBuild.BOTH));

            // Then
            assertThat(exit).isEqualTo(1);
            assertThat(text(out)).contains("생성 파일이 변경되었습니다", "  frontend/src/generated/site-api.ts");
        }

        @Test
        @DisplayName("--check-generated면 다시 만든 것이 다를 때 빌드가 통과해도 1로 끝나고, 파일은 되돌리지 않으며, 옵션은 Gradle에 넘기지 않는다")
        void run_checkGeneratedWithChange_failsAndKeepsFile(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "").rewriting("frontend/src/generated/build-settings.ts");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createRecordingContext(root), List.of(
                    "backend", "--check-generated", "--offline"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).containsExactly(".: gradlew build -x frontendCheck -x frontendBuild --offline");
            assertThat(text(err)).contains("커밋된 생성 파일이 다시 만든 것과 다릅니다:",
                    "  frontend/src/generated/build-settings.ts", "다시 만든 파일은 그대로 두었습니다. 확인한 뒤 커밋하세요");
            assertThat(root.resolve("frontend/src/generated/build-settings.ts")).exists();
        }

        @Test
        @DisplayName("--check-generated는 대상 앞에 와도 된다(check all이 build --check-generated로 부른다). 바뀐 것이 없으면 0이다")
        void run_checkGeneratedBeforeTarget_succeeds(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createRecordingContext(root), List.of(
                    "--check-generated"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew build");
        }

        @Test
        @DisplayName("--check-generated는 build frontend·test unit·format에서는 사용법 오류(2)다")
        void run_checkGeneratedElsewhere_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir, false, true);
            Recorder recorder = new Recorder(root, "");

            // When, Then
            assertThatThrownBy(() -> new SiteBuild(SiteBuild.Mode.BUILD, recorder, false).run(createRecordingContext(
                    root), List.of("frontend", "--check-generated")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            Exit.USAGE));
            assertThatThrownBy(() -> new SiteBuild(SiteBuild.Mode.TEST, recorder, false).run(createRecordingContext(
                    root), List.of("--check-generated")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            Exit.USAGE));
            assertThat(recorder.lines).isEmpty();
        }
    }

    @Nested
    @DisplayName("commands 테스트")
    class CommandsTest {

        @Test
        @DisplayName("사이트 종류에만 등록하고 사용법은 ./kasl과 그 명령 그룹으로 시작한다")
        void commands_sitePaths_usageStartsWithProgram() {
            // When
            List<Command> commands = SiteBuild.commands();

            // Then
            assertThat(commands).allSatisfy(command -> {
                assertThat(command.workspaces()).containsExactly(Workspace.Kind.SITE);
                assertThat(command.usage()).startsWith("사용법: ./kasl " + command.name()
                        .split(" ", -1)[0]);
            });
        }
    }
}
