package dev.isaacwell.kasl.repotools.repobuild;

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
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.Workspace;

/**
 * {@code ./kasl-repo build|test unit|format [backend|frontend]}. 실제 Gradle·npm 대신 실행할 명령 줄을 기록한다.
 */
class RepoBuildTest {

    /** 받은 명령 줄을 "폴더: 명령" 형식으로 적고, 정한 명령에서 실패 코드를 낸다. */
    private static final class Recorder implements RepoBuild.Steps {

        private final Path root;
        private final List<String> lines = new ArrayList<>();
        private final String failOn;
        private final List<String> rewrite = new ArrayList<>();

        Recorder(Path root, String failOn) {
            this.root = root;
            this.failOn = failOn;
        }

        /** 명령마다 이 파일들(루트에 대한 경로)을 새 내용으로 쓴다(생성 작업의 흉내). */
        Recorder rewriting(String... paths) {
            rewrite.addAll(List.of(paths));
            return this;
        }

        @Override
        public int run(List<String> command, Path dir) {
            String gradlew = root.resolve("gradlew")
                    .toString();
            String line = String.join(" ", command)
                    .replace(gradlew, "gradlew")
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
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), sink, sink, new Cleanups());
    }

    private static Path createRepo(Path root, boolean specs, boolean nodeModules) throws IOException {
        Files.createDirectories(root.resolve("frontend"));
        if (nodeModules) {
            Files.createDirectories(root.resolve("frontend/node_modules"));
        }
        if (specs) {
            Files.createDirectories(root.resolve("backend/kasl-core/build/openapi"));
            Files.writeString(root.resolve("backend/kasl-core/build/openapi/kasl-core.json"), "{}");
        }
        return root;
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("build를 대상 없이 부르면 Gradle build 뒤 프론트 check를 차례로 실행한다")
        void run_buildWithoutTarget_runsBackendThenFrontend(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, true, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.BUILD, recorder, false).run(createContext(root), List.of());

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew build", ".: npm --prefix frontend run check");
        }

        @Test
        @DisplayName("백엔드가 실패하면 프론트를 실행하지 않고 그 코드로 끝낸다")
        void run_backendFails_stopsBeforeFrontend(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, true, true);
            Recorder recorder = new Recorder(root, "gradlew test");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.TEST, recorder, false).run(createContext(root), List.of());

            // Then
            assertThat(exit).isEqualTo(1);
            assertThat(recorder.lines).containsExactly(".: gradlew test");
        }

        @Test
        @DisplayName("backend 뒤의 인자는 Gradle 명령 뒤에 그대로 붙인다")
        void run_backendWithArgs_passesArgsToGradle(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.TEST, recorder, false).run(createContext(root),
                    List.of("backend", "--tests", "*Policy*"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew test --tests *Policy*");
        }

        @Test
        @DisplayName("build backend --rerun-tests는 Gradle 작업 맨 앞에 cleanTest를 두고 나머지 인자는 build 뒤에 붙인다")
        void run_buildBackendRerunTests_putsCleanTestFirst(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.BUILD, recorder, false).run(createContext(root),
                    List.of("backend", "--offline", "--rerun-tests"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew cleanTest build --offline");
        }

        @Test
        @DisplayName("test unit backend의 --rerun-tests는 옵션이 아니므로 Gradle에 그대로 넘긴다")
        void run_testBackendRerunTests_passesThrough(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.TEST, recorder, false).run(createContext(root),
                    List.of("backend", "--rerun-tests"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: gradlew test --rerun-tests");
        }

        @Test
        @DisplayName("format frontend는 코어 프론트, 데모 링크, 데모 프론트 순서로 포맷을 맞춘다")
        void run_formatFrontend_formatsCoreAndDemo(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.FORMAT, recorder, false).run(createContext(root),
                    List.of("frontend"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: npm --prefix frontend run format",
                    ".: node frontend/scripts/link-demo-site.js",
                    ".: npm --prefix examples/demo-site/frontend run format");
        }

        @Test
        @DisplayName("frontend/node_modules가 없으면 frontend에서 npm ci --ignore-scripts를 먼저 실행한다")
        void run_noNodeModules_runsNpmCiFirst(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, false);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.TEST, recorder, false).run(createContext(root),
                    List.of("frontend"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly("frontend: npm ci --ignore-scripts",
                    ".: npm --prefix frontend run test",
                    ".: node frontend/scripts/link-demo-site.js",
                    ".: npm --prefix examples/demo-site/frontend run test:only");
        }

        @Test
        @DisplayName("build frontend는 API 명세가 없어도 시작한다(API 타입은 build backend가 다시 만든다)")
        void run_buildFrontendWithoutSpecs_runs(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, true);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = new RepoBuild(RepoBuild.Mode.BUILD, recorder, false).run(createContext(root), List.of(
                    "frontend"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(".: npm --prefix frontend run check");
        }

        @Test
        @DisplayName("백엔드 빌드가 코어·데모의 생성 파일을 다시 쓰면 끝에 목록을 알리고 종료 코드는 그대로다")
        void run_buildRewritesGenerated_announces(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, true);
            Recorder recorder = new Recorder(root, "").rewriting("frontend/packages/kasl/src/board/generated/schema.ts",
                    "examples/demo-site/frontend/src/generated/site-api.ts");
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            PrintStream print = new PrintStream(out, true, StandardCharsets.UTF_8);
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), print, print,
                    new Cleanups());

            // When
            int exit = new RepoBuild(RepoBuild.Mode.BUILD, recorder, false).run(context, List.of("backend"));

            // Then
            assertThat(exit).isZero();
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("생성 파일이 변경되었습니다. 커밋에 추가하세요:",
                    "  examples/demo-site/frontend/src/generated/site-api.ts",
                    "  frontend/packages/kasl/src/board/generated/schema.ts");
        }

        @Test
        @DisplayName("build backend --rerun-tests --check-generated는 cleanTest build를 돌리고(옵션은 Gradle에 넘기지 않는다), 생성 파일이 바뀌었으면 1이다")
        void run_checkGeneratedWithChange_fails(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, true);
            Recorder recorder = new Recorder(root, "").rewriting("frontend/packages/kasl/src/api/generated/schema.ts");
            ByteArrayOutputStream err = new ByteArrayOutputStream();
            PrintStream print = new PrintStream(err, true, StandardCharsets.UTF_8);
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(),
                    new PrintStream(OutputStream.nullOutputStream()), print, new Cleanups());

            // When
            int exit = new RepoBuild(RepoBuild.Mode.BUILD, recorder, false).run(context, List.of("backend",
                    "--rerun-tests", "--check-generated"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).containsExactly(".: gradlew cleanTest build");
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("커밋된 생성 파일이 다시 만든 것과 다릅니다:",
                    "  frontend/packages/kasl/src/api/generated/schema.ts");
        }

        @Test
        @DisplayName("build frontend --check-generated는 사이트용 API 목록이 바뀌었으면 1이고 옵션은 npm에 넘기지 않는다")
        void run_checkGeneratedWithFrontend_failsOnChange(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, true);
            Recorder same = new Recorder(root, "");
            Recorder changed = new Recorder(root, "").rewriting("scripts/public-api/frontend.txt");
            List<String> args = List.of("frontend", "--check-generated");

            // When, Then
            assertThat(new RepoBuild(RepoBuild.Mode.BUILD, same, false).run(createContext(root), args)).isZero();
            assertThat(new RepoBuild(RepoBuild.Mode.BUILD, changed, false).run(createContext(root), args)).isEqualTo(
                    Exit.FAIL);
            assertThat(changed.lines).containsExactly(".: npm --prefix frontend run check");
        }

        @Test
        @DisplayName("--check-generated는 test unit과 format에서는 사용법 오류(2)다")
        void run_checkGeneratedWithoutBuild_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, true);
            Recorder recorder = new Recorder(root, "");
            RepoBuild build = new RepoBuild(RepoBuild.Mode.TEST, recorder, false);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of("frontend", "--check-generated")))
                    .isInstanceOfSatisfying(DevToolException.class, e -> assertThat(e.exitCode()).isEqualTo(
                            Exit.USAGE));
            assertThat(recorder.lines).isEmpty();
        }

        @Test
        @DisplayName("대상 없이 인자를 주면 사용법 오류로 backend에 넘기는 예를 보인다")
        void run_argsWithoutTarget_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, true, true);
            RepoBuild build = new RepoBuild(RepoBuild.Mode.BUILD, new Recorder(root, ""), false);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of("--offline")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE))
                    .hasMessageContaining("./kasl-repo build backend --offline");
        }

        @Test
        @DisplayName("frontend 뒤에 인자를 주면 npm에는 넘기지 않는다고 사용법 오류를 낸다")
        void run_frontendWithArgs_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, true, true);
            RepoBuild build = new RepoBuild(RepoBuild.Mode.TEST, new Recorder(root, ""), false);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of("frontend", "--watch")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE))
                    .hasMessage(RepoBuild.FRONTEND_ARGS);
        }

        @Test
        @DisplayName("Windows에서는 cmd가 해석하는 글자를 담은 Gradle 인자를 실행하지 않고 막는다")
        void run_windowsUnsafeArg_rejected(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, false, false);
            Recorder recorder = new Recorder(root, "");
            RepoBuild build = new RepoBuild(RepoBuild.Mode.TEST, recorder, true);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of("backend", "--tests", "a&b")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE))
                    .hasMessageContaining("a&b");
            assertThat(recorder.lines).isEmpty();
        }

        @Test
        @DisplayName("모르는 대상이면 사용법 오류다")
        void run_unknownTarget_usageError(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRepo(dir, true, true);
            RepoBuild build = new RepoBuild(RepoBuild.Mode.FORMAT, new Recorder(root, ""), false);

            // When, Then
            assertThatThrownBy(() -> build.run(createContext(root), List.of("docs")))
                    .isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE))
                    .hasMessage(RepoBuild.FORMAT_USAGE);
        }
    }
}
