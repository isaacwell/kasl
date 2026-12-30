package dev.isaacwell.kasl.repotools.dependencylocks;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.UncheckedIOException;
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
import dev.isaacwell.kasl.devtools.core.Proc;
import dev.isaacwell.kasl.devtools.core.ProcResult;
import dev.isaacwell.kasl.devtools.core.Tools;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.repotools.dependencylocks.DependencyLocksCommand.NpmResult;

/**
 * {@code check dependency-locks}와 {@code update dependency-locks}가 무엇을 어떤 차례로 부르는지. Gradle은 띄우지 않는다. npm은 가짜이거나 레지스트리
 * 없이 도는 진짜다.
 */
class DependencyLocksCommandTest {

    private static final String RETRY = " -Dorg.gradle.internal.repository.max.tentatives=8"
            + " -Dorg.gradle.internal.repository.initial.backoff=1000";

    private static final String LENIENT = ".: gradlew --no-configuration-cache --dependency-verification lenient --init-script INIT"
            + RETRY
            + " --write-locks kaslResolveLockGraph";

    private static final String STRICT = ".: gradlew --no-configuration-cache --dependency-verification strict --init-script INIT"
            + RETRY
            + " kaslResolveLockFiles";

    private static final String LOCK_ONLY = "npm install --package-lock-only --ignore-scripts --no-audit --no-fund --prefer-offline";

    /**
     * 부른 것을 "폴더: 명령"이나 "verification write=… force=… keep=… accept=…"으로 적고, 정한 줄에서 실패 코드를 낸다. npm은 잠금 파일을 그대로 두고 통과한다.
     */
    private static final class Recorder implements DependencyLocksCommand.Steps, DependencyLocksCommand.Verification {

        private final Path root;
        private final List<String> lines = new ArrayList<>();
        private final String failOn;
        private boolean initScriptSeen;

        Recorder(Path root, String failOn) {
            this.root = root;
            this.failOn = failOn;
        }

        @Override
        public int run(List<String> command, Path dir) {
            Path init = root.resolve(DependencyLocksCommand.INIT_SCRIPT_DIR)
                    .resolve(DependencyLocksCommand.INIT_SCRIPT);
            initScriptSeen |= Files.isRegularFile(init);
            String line = String.join(" ", command)
                    .replace(root.resolve("gradlew")
                            .toString(), "gradlew")
                    .replace(init.toString(), "INIT")
                    .replace("npm.cmd ", "npm ");
            String where = root.relativize(dir)
                    .toString();
            return record((where.isEmpty() ? "." : where) + ": " + line);
        }

        @Override
        public int run(Path given, PrintStream out, boolean write, boolean force, boolean keep, boolean accept) {
            return record("verification write=" + write + " force=" + force + " keep=" + keep + " accept=" + accept);
        }

        DependencyLocksCommand.NpmResult npm(List<String> command, Path dir) {
            return new DependencyLocksCommand.NpmResult(record("npm-check: " + String.join(" ", command)
                    .replace("npm.cmd ", "npm ")), "");
        }

        private int record(String line) {
            lines.add(line);
            return line.equals(failOn) ? Exit.FAIL : Exit.OK;
        }
    }

    private record Captured(Context context, ByteArrayOutputStream buffer) {

        String text() {
            return buffer.toString(StandardCharsets.UTF_8);
        }
    }

    private static Captured createContext(Path root) {
        ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(buffer, true, StandardCharsets.UTF_8);
        return new Captured(new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), out, out,
                new Cleanups()), buffer);
    }

    private static DependencyLocksCommand createCommand(DependencyLocksCommand.Mode mode, Recorder recorder) {
        return new DependencyLocksCommand(mode, recorder, recorder, recorder::npm, false);
    }

    private static DependencyLocksCommand createCommand(DependencyLocksCommand.Npm npm) {
        return new DependencyLocksCommand(DependencyLocksCommand.Mode.CHECK, (command, dir) -> Exit.OK,
                (root, out, write, force, keep, accept) -> Exit.OK, npm, false);
    }

    /** 멀쩡한 frontend/: package.json과 그것과 맞는 잠금 파일. */
    private static Path createFrontend(Path root) throws IOException {
        Path dir = root.resolve("frontend");
        Files.createDirectories(dir);
        Files.writeString(dir.resolve("package.json"), """
                {"name": "r", "version": "1.0.0", "devDependencies": {"prettier": "3.10.1"}}
                """);
        Files.writeString(dir.resolve("package-lock.json"), LOCK);
        return dir;
    }

    private static final String LOCK = """
            {
              "name": "r",
              "version": "1.0.0",
              "lockfileVersion": 3,
              "requires": true,
              "packages": {
                "": {"name": "r", "version": "1.0.0", "devDependencies": {"prettier": "3.10.1"}},
                "node_modules/prettier": {"version": "3.10.1", "dev": true}
              }
            }
            """;

    /** npm이 다시 쓴 것처럼 작업 폴더의 잠금 파일을 {@code lock}으로 바꾸고 통과하는 가짜. */
    private static DependencyLocksCommand.Npm createRewritingNpm(String lock) {
        return (command, dir) -> {
            try {
                Files.writeString(dir.resolve("package-lock.json"), lock);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            return new DependencyLocksCommand.NpmResult(Exit.OK, "");
        };
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("update는 대상이 없으면 잠금 파일(느슨, 그래프만) → 검증 파일 쓰기 → 엄격한 확인 → npm install 차례로 돈다")
        void run_updateBoth_locksVerificationStrictThenNpmInstall(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.UPDATE, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(LENIENT,
                    "verification write=true force=true keep=false accept=false", STRICT, "frontend: npm install");
        }

        @Test
        @DisplayName("update backend는 init 스크립트를 쓴 채 Gradle을 부르고 끝나면 지운다")
        void run_updateBackend_initScriptWrittenThenRemoved(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, "");

            // When
            createCommand(DependencyLocksCommand.Mode.UPDATE, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BACKEND));

            // Then
            assertThat(recorder.initScriptSeen).isTrue();
            assertThat(root.resolve(DependencyLocksCommand.INIT_SCRIPT_DIR)).doesNotExist();
        }

        @Test
        @DisplayName("update backend는 잠금 파일을 쓰지 못하면 검증 파일을 건드리지 않고 그 코드로 끝낸다")
        void run_updateBackendLocksFail_stopsBeforeVerification(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, LENIENT);

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.UPDATE, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BACKEND));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).containsExactly(LENIENT);
        }

        @Test
        @DisplayName("update는 검증 파일 다시 만들기가 실패하면 엄격한 확인과 프론트를 돌리지 않고 그 코드로 끝내며 다음 할 일을 알리지 않는다")
        void run_updateVerificationFails_propagatesWithoutAfterMessage(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, "verification write=true force=true keep=false accept=false");
            Captured captured = createContext(root);

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.UPDATE, recorder).run(captured.context(),
                    List.of(DependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).containsExactly(LENIENT,
                    "verification write=true force=true keep=false accept=false");
            assertThat(captured.text()).doesNotContain(DependencyLocksCommand.AFTER_BACKEND);
        }

        @Test
        @DisplayName("update는 마지막 엄격한 확인이 실패하면 그 코드로 끝내고 프론트를 돌리지 않으며 다음 할 일을 알리지 않는다")
        void run_updateStrictFails_propagatesWithoutAfterMessage(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, STRICT);
            Captured captured = createContext(root);

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.UPDATE, recorder).run(captured.context(),
                    List.of(DependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).containsExactly(LENIENT,
                    "verification write=true force=true keep=false accept=false", STRICT);
            assertThat(captured.text()).doesNotContain(DependencyLocksCommand.AFTER_BACKEND);
        }

        @Test
        @DisplayName("update backend는 --accept-changed-checksums를 검증 파일 갱신에 넘긴다")
        void run_updateBackendAccept_passedToVerification(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, "");

            // When
            createCommand(DependencyLocksCommand.Mode.UPDATE, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BACKEND, DependencyLocksCommand.ACCEPT_CHANGED));

            // Then
            assertThat(recorder.lines).contains("verification write=true force=true keep=false accept=true");
        }

        @Test
        @DisplayName("check는 대상이 없으면 검증 파일을 쓰지 않고 확인한 뒤 프론트 잠금 파일을 임시 폴더에서 다시 써 비교한다")
        void run_checkBoth_verificationThenLockOnlyInstall(@TempDir Path root) throws IOException {
            // Given
            createFrontend(root);
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.CHECK, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly(
                    "verification write=false force=false keep=false accept=false", "npm-check: " + LOCK_ONLY);
        }

        @Test
        @DisplayName("check backend는 --force와 --keep을 검증 파일 검사에 넘긴다")
        void run_checkBackendOptions_passedToVerification(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, "");

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.CHECK, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BACKEND, "--force", "--keep"));

            // Then
            assertThat(exit).isZero();
            assertThat(recorder.lines).containsExactly("verification write=false force=true keep=true accept=false");
        }

        @Test
        @DisplayName("check에서 백엔드가 실패하면 프론트를 돌리지 않고 그 코드로 끝낸다")
        void run_checkBackendFails_stopsBeforeFrontend(@TempDir Path root) throws IOException {
            // Given
            Recorder recorder = new Recorder(root, "verification write=false force=false keep=false accept=false");

            // When
            int exit = createCommand(DependencyLocksCommand.Mode.CHECK, recorder).run(createContext(root).context(),
                    List.of(DependencyLocksCommand.BOTH));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(recorder.lines).hasSize(1);
        }

        @Test
        @DisplayName("update는 --accept-changed-checksums 말고는 옵션을 받지 않는다(잠금 파일과 검증 파일을 따로 고르는 길이 없다)")
        void run_updateWithOption_usageError(@TempDir Path root) {
            // Given
            Recorder recorder = new Recorder(root, "");
            DependencyLocksCommand command = createCommand(DependencyLocksCommand.Mode.UPDATE, recorder);

            // When, Then
            assertThatThrownBy(() -> command.run(createContext(root).context(), List.of(DependencyLocksCommand.BACKEND,
                    "--force"))).isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
            assertThat(recorder.lines).isEmpty();
        }

        @Test
        @DisplayName("update frontend는 --accept-changed-checksums를 받지 않는다(백엔드의 검증 파일에만 뜻이 있다)")
        void run_updateFrontendAccept_usageError(@TempDir Path root) {
            // Given
            Recorder recorder = new Recorder(root, "");
            DependencyLocksCommand command = createCommand(DependencyLocksCommand.Mode.UPDATE, recorder);

            // When, Then
            assertThatThrownBy(() -> command.run(createContext(root).context(), List.of(DependencyLocksCommand.FRONTEND,
                    DependencyLocksCommand.ACCEPT_CHANGED))).isInstanceOfSatisfying(DevToolException.class,
                            e -> assertThat(e.exitCode()).isEqualTo(Exit.USAGE));
        }
    }

    @Nested
    @DisplayName("checkFrontend 테스트")
    class CheckFrontendTest {

        @Test
        @DisplayName("다시 쓴 잠금 파일이 같으면 통과하고 임시 폴더를 지운다")
        void checkFrontend_sameLock_passesAndCleansUp(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            Path work = root.resolve("work");
            Captured captured = createContext(root);

            // When
            int exit = createCommand(createRewritingNpm(LOCK)).checkFrontend(captured.context()
                    .out(), dir, work);

            // Then
            assertThat(exit).isZero();
            assertThat(work).doesNotExist();
        }

        @Test
        @DisplayName("다시 쓴 잠금 파일에 패키지가 더해지면(package.json에 더한 의존성) 어긋남으로 실패하고 더해진 것을 보인다")
        void checkFrontend_addedPackage_failsWithSummary(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            String rewritten = LOCK.replace("\"node_modules/prettier\"",
                    "\"node_modules/left-pad\": {\"version\": \"1.3.0\"},\n    \"node_modules/prettier\"");
            Captured captured = createContext(root);

            // When
            int exit = createCommand(createRewritingNpm(rewritten)).checkFrontend(captured.context()
                    .out(), dir, root.resolve("work"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(captured.text()).contains("+ node_modules/left-pad 1.3.0",
                    "./kasl-repo update dependency-locks frontend");
        }

        @Test
        @DisplayName("다시 쓴 잠금 파일에서 패키지가 빠지면(package.json에서 뺀 의존성이 잠금 파일에 남음) 실패한다")
        void checkFrontend_removedPackage_failsWithSummary(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            String rewritten = """
                    {"name": "r", "version": "1.0.0", "lockfileVersion": 3, "requires": true,
                     "packages": {"": {"name": "r", "version": "1.0.0"}}}
                    """;
            Captured captured = createContext(root);

            // When
            int exit = createCommand(createRewritingNpm(rewritten)).checkFrontend(captured.context()
                    .out(), dir, root.resolve("work"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(captured.text()).contains("- node_modules/prettier 3.10.1", "~ (루트 package.json)");
        }

        @Test
        @DisplayName("다시 쓴 잠금 파일의 버전이 바뀌면 바뀐 버전을 보이고 실패한다")
        void checkFrontend_versionChanged_failsWithSummary(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            String rewritten = LOCK.replace("3.10.1", "3.10.0");
            Captured captured = createContext(root);

            // When
            int exit = createCommand(createRewritingNpm(rewritten)).checkFrontend(captured.context()
                    .out(), dir, root.resolve("work"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(captured.text()).contains("~ node_modules/prettier 3.10.1 → 3.10.0");
        }

        @Test
        @DisplayName("npm이 레지스트리에 닿지 못하면 어긋남이 아니라 확인하지 못함(4)으로 끝내고 임시 폴더를 지운다")
        void checkFrontend_networkError_environmentCode(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            Path work = root.resolve("work");
            Captured captured = createContext(root);
            DependencyLocksCommand.Npm offline = (command, at) -> new DependencyLocksCommand.NpmResult(1,
                    "npm error code ENOTFOUND\nnpm error network request failed\n");

            // When
            int exit = createCommand(offline).checkFrontend(captured.context()
                    .out(), dir, work);

            // Then
            assertThat(exit).isEqualTo(Exit.ENVIRONMENT);
            assertThat(captured.text()).contains("확인하지 못했습니다", "ENOTFOUND")
                    .doesNotContain("맞지 않습니다");
            assertThat(work).doesNotExist();
        }

        @Test
        @DisplayName("npm이 의존성을 풀지 못하면(ERESOLVE) 실패(1)하고 확인하지 못했다고 알린다")
        void checkFrontend_resolveError_fails(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            Captured captured = createContext(root);
            DependencyLocksCommand.Npm conflict = (command, at) -> new DependencyLocksCommand.NpmResult(1,
                    "npm error code ERESOLVE\n");

            // When
            int exit = createCommand(conflict).checkFrontend(captured.context()
                    .out(), dir, root.resolve("work"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(captured.text()).contains("확인하지 못했습니다", "ERESOLVE");
        }

        @Test
        @DisplayName("잠금 파일이 없으면 npm을 부르지 않고 실패한다")
        void checkFrontend_missingLock_fails(@TempDir Path root) throws IOException {
            // Given
            Path dir = createFrontend(root);
            Files.delete(dir.resolve("package-lock.json"));
            List<String> called = new ArrayList<>();
            DependencyLocksCommand.Npm npm = (command, at) -> {
                called.add(String.join(" ", command));
                return new DependencyLocksCommand.NpmResult(0, "");
            };

            // When
            int exit = createCommand(npm).checkFrontend(createContext(root).context()
                    .out(), dir, root.resolve("work"));

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(called).isEmpty();
        }
    }

    /**
     * 진짜 npm으로 워크스페이스만 쓰는 frontend/를 본다. 레지스트리는 닿지 않는 주소, 캐시는 임시 폴더라 네트워크를 쓰지 않는다(워크스페이스는 레지스트리 없이 풀린다). npm이 없는 PC에서는
     * 건너뛴다.
     */
    @Nested
    @DisplayName("checkFrontend 테스트 (진짜 npm)")
    class CheckFrontendRealNpmTest {

        private static Path createWorkspaceFrontend(Path root) throws IOException {
            assumeTrue(Tools.has(Tools.npm()), "npm이 없습니다");
            Path dir = root.resolve("frontend");
            Files.createDirectories(dir.resolve("packages/a"));
            Files.createDirectories(dir.resolve("packages/b"));
            Files.writeString(dir.resolve("package.json"), """
                    {"name": "r", "version": "1.0.0", "private": true, "workspaces": ["packages/*"],
                     "dependencies": {"a": "1.0.0"}}
                    """);
            Files.writeString(dir.resolve("packages/a/package.json"), "{\"name\": \"a\", \"version\": \"1.0.0\"}\n");
            Files.writeString(dir.resolve("packages/b/package.json"), "{\"name\": \"b\", \"version\": \"1.0.0\"}\n");
            NpmResult made = createOfflineNpm(root).run(List.of(Tools.npm(), "install", "--package-lock-only",
                    "--ignore-scripts", "--no-audit", "--no-fund"), dir);
            assertThat(made.exitCode()).as(made.output())
                    .isZero();
            return dir;
        }

        private static DependencyLocksCommand.Npm createOfflineNpm(Path root) {
            return (command, dir) -> {
                ProcResult result = Proc.of(command)
                        .dir(dir)
                        .env("npm_config_registry", "http://127.0.0.1:9/")
                        .env("npm_config_cache", root.resolve("npm-cache")
                                .toString())
                        .env("npm_config_update_notifier", "false")
                        .capture()
                        .mergeStderr()
                        .run();
                return new NpmResult(result.exitCode(), result.stdout());
            };
        }

        private static int check(Path root, Path dir, ByteArrayOutputStream buffer) throws IOException {
            return createCommand(createOfflineNpm(root)).checkFrontend(new PrintStream(buffer, true,
                    StandardCharsets.UTF_8), dir, root.resolve("work"));
        }

        @Test
        @DisplayName("package.json과 맞는 잠금 파일은 통과하고 원래 잠금 파일과 임시 폴더를 남기지 않는다")
        void checkFrontend_consistent_passes(@TempDir Path root) throws IOException {
            // Given
            Path dir = createWorkspaceFrontend(root);
            String before = Files.readString(dir.resolve("package-lock.json"));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            // When
            int exit = check(root, dir, buffer);

            // Then
            assertThat(exit).as(buffer.toString(StandardCharsets.UTF_8))
                    .isZero();
            assertThat(Files.readString(dir.resolve("package-lock.json"))).isEqualTo(before);
            assertThat(root.resolve("work")).doesNotExist();
        }

        @Test
        @DisplayName("package.json에 의존성을 더하고 잠금 파일을 고치지 않으면 실패한다")
        void checkFrontend_addedDependency_fails(@TempDir Path root) throws IOException {
            // Given
            Path dir = createWorkspaceFrontend(root);
            Files.writeString(dir.resolve("package.json"), Files.readString(dir.resolve("package.json"))
                    .replace("\"a\": \"1.0.0\"", "\"a\": \"1.0.0\", \"b\": \"1.0.0\""));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            // When
            int exit = check(root, dir, buffer);

            // Then
            assertThat(exit).as(buffer.toString(StandardCharsets.UTF_8))
                    .isEqualTo(Exit.FAIL);
        }

        @Test
        @DisplayName("package.json에서 의존성을 빼고 잠금 파일에 남겨 두면 실패한다(npm ci --dry-run은 이것을 잡지 못한다)")
        void checkFrontend_removedDependency_fails(@TempDir Path root) throws IOException {
            // Given
            Path dir = createWorkspaceFrontend(root);
            Files.writeString(dir.resolve("package.json"), Files.readString(dir.resolve("package.json"))
                    .replace("\"dependencies\": {\"a\": \"1.0.0\"}", "\"dependencies\": {}"));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            // When
            int exit = check(root, dir, buffer);

            // Then
            assertThat(exit).as(buffer.toString(StandardCharsets.UTF_8))
                    .isEqualTo(Exit.FAIL);
        }

        @Test
        @DisplayName("워크스페이스의 버전을 바꾸고 잠금 파일을 고치지 않으면 바뀐 버전을 보이고 실패한다")
        void checkFrontend_versionChanged_fails(@TempDir Path root) throws IOException {
            // Given
            Path dir = createWorkspaceFrontend(root);
            Files.writeString(dir.resolve("packages/b/package.json"), "{\"name\": \"b\", \"version\": \"1.1.0\"}\n");
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            // When
            int exit = check(root, dir, buffer);

            // Then
            assertThat(exit).isEqualTo(Exit.FAIL);
            assertThat(buffer.toString(StandardCharsets.UTF_8)).contains("~ packages/b 1.0.0 → 1.1.0");
        }

        @Test
        @DisplayName("레지스트리에서 받아야 하는 의존성인데 레지스트리에 닿지 못하면 확인하지 못함(4)이다")
        void checkFrontend_registryUnreachable_environmentCode(@TempDir Path root) throws IOException {
            // Given
            Path dir = createWorkspaceFrontend(root);
            Files.writeString(dir.resolve("package.json"), Files.readString(dir.resolve("package.json"))
                    .replace("\"a\": \"1.0.0\"", "\"a\": \"1.0.0\", \"kasl-no-such-package\": \"1.0.0\""));
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();

            // When
            int exit = check(root, dir, buffer);

            // Then
            assertThat(exit).as(buffer.toString(StandardCharsets.UTF_8))
                    .isEqualTo(Exit.ENVIRONMENT);
        }
    }

    @Nested
    @DisplayName("updateCommands 테스트")
    class UpdateCommandsTest {

        @Test
        @DisplayName("update dependency-locks는 대상 없이, backend, frontend 세 경로다")
        void updateCommands_paths_threeTargets() {
            // When
            List<Command> commands = DependencyLocksCommand.updateCommands();

            // Then
            assertThat(commands).extracting(Command::name)
                    .containsExactly("update dependency-locks", "update dependency-locks backend",
                            "update dependency-locks frontend");
        }
    }

    @Nested
    @DisplayName("checkCommands 테스트")
    class CheckCommandsTest {

        @Test
        @DisplayName("check dependency-locks는 대상 없이, backend, frontend 세 경로다")
        void checkCommands_paths_threeTargets() {
            // When
            List<Command> commands = DependencyLocksCommand.checkCommands();

            // Then
            assertThat(commands).extracting(Command::name)
                    .containsExactly("check dependency-locks", "check dependency-locks backend",
                            "check dependency-locks frontend");
        }
    }
    /** 하위 JVM으로 띄워 인자로 받은 환경 변수의 값을 한 줄씩 찍는다(없으면 null). */
    public static final class PrintEnv {

        private PrintEnv() {
        }

        public static void main(String[] args) {
            for (String name : args) {
                System.out.println(name + "=" + System.getenv(name));
            }
        }
    }

    @Nested
    @DisplayName("withoutSigningKey 테스트")
    class WithoutSigningKeyTest {

        @Test
        @DisplayName("출판 서명 키와 암호를 물려받았어도 하위 프로세스에는 넘기지 않는다")
        void withoutSigningKey_inheritedKey_childSeesNone() {
            // Given: 물려받은 환경 변수처럼 키와 암호를 둔다
            Proc proc = Proc.java(PrintEnv.class.getName(), DependencyLocksCommand.SIGNING_ENV)
                    .env("KASL_SIGNING_KEY", "-----BEGIN PGP PRIVATE KEY BLOCK-----")
                    .env("KASL_SIGNING_PASSWORD", "secret")
                    .capture();

            // When
            ProcResult result = DependencyLocksCommand.withoutSigningKey(proc)
                    .run();

            // Then
            assertThat(result.exitCode()).isZero();
            assertThat(result.stdout()
                    .lines()).containsExactly("KASL_SIGNING_KEY=null", "KASL_SIGNING_PASSWORD=null");
        }
    }
}
