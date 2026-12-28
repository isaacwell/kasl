package dev.isaacwell.kasl.devtools.site.rundev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Cleanups;
import dev.isaacwell.kasl.devtools.core.Context;
import dev.isaacwell.kasl.devtools.core.DevToolException;
import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.OwnedProcess;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.services.ServicesSettings;

/**
 * {@code ./kasl dev}의 차례, 정리, 포트 고르기. 실제 프로세스·컨테이너 대신 {@link FakeHost}가 한 일을 기록한다.
 */
class RunDevTest {

    @TempDir
    Path root;

    /** 한 일을 차례로 적는 가짜. 백엔드와 Vite는 정한 횟수만큼 살아 있다고 답한 뒤 끝난다. */
    static final class FakeHost implements RunDevHost {

        final List<String> events = new ArrayList<>();
        final Map<String, Map<String, String>> envs = new LinkedHashMap<>();
        final Path stateFile;
        boolean lockFree = true;
        boolean portFree = true;
        boolean appListening;
        boolean appResponds = true;
        final List<Integer> healthAsks = new ArrayList<>();
        String dbPassword = "db1";
        int backendLives = 2;
        int viteLives = 100;
        int prepareExit = Exit.OK;
        int nextPort;
        boolean signal;
        OwnedProcess.Lookup leftover = new OwnedProcess.Lookup(OwnedProcess.Match.GONE, 0, Optional.empty());

        FakeHost(Path stateFile) {
            this.stateFile = stateFile;
        }

        @Override
        public int run(List<String> command, Path dir, Map<String, String> env, @Nullable Path log) {
            String line = describe(command);
            events.add("run " + line);
            envs.put(line, env);
            return line.startsWith("prepare") ? prepareExit : Exit.OK;
        }

        @Override
        public @Nullable String capture(List<String> command, Path dir, Map<String, String> env, Path errLog) {
            events.add("capture " + describe(command));
            String base = command.stream()
                    .filter(arg -> arg.startsWith("--kasl.site.base-url="))
                    .findFirst()
                    .orElseThrow()
                    .substring("--kasl.site.base-url=".length());
            return "INFO 기록 줄\n" + base + "/admin/setup#token123\n";
        }

        @Override
        public Child start(List<String> command, Path dir, Map<String, String> env, @Nullable Path log) {
            String line = describe(command);
            boolean backend = line.startsWith("java");
            String name = backend ? "backend" : "vite";
            events.add("start " + line);
            envs.put(name, env);
            return new Child() {

                private int lives = backend ? backendLives : viteLives;
                private boolean stopped;

                @Override
                public long pid() {
                    return backend ? 101 : 202;
                }

                @Override
                public boolean alive() {
                    return !stopped && lives-- > 0;
                }

                @Override
                public void stop() {
                    stopped = true;
                    events.add("stop " + name);
                }

                @Override
                public void recordPid(Path pidFile) {
                    try {
                        Files.writeString(pidFile, Long.toString(pid()));
                    } catch (IOException e) {
                        throw new UncheckedIOException(e);
                    }
                }
            };
        }

        @Override
        public boolean responds(URI uri) {
            if (uri.getPath()
                    .equals("/health")) {
                healthAsks.add(uri.getPort());
                return appResponds;
            }
            return true;
        }

        @Override
        public void services(List<String> args) {
            events.add("services " + String.join(" ", args));
            try {
                Files.createDirectories(stateFile.getParent());
                Files.writeString(stateFile, "SPRING_DATASOURCE_PASSWORD=app\nKASL_DEV_DB_SUPERUSER_PASSWORD="
                        + dbPassword + "\nKASL_ENVIRONMENT=development\n");
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }

        @Override
        public int freePort(int base) {
            int port = base + nextPort;
            events.add("free " + base + " -> " + port);
            return port;
        }

        @Override
        public boolean listening(int port) {
            events.add("listening " + port);
            return appListening;
        }

        @Override
        public boolean claimPort(int port) {
            events.add("claim " + port);
            return portFree;
        }

        @Override
        public boolean lock(String name) {
            events.add("lock " + name);
            return lockFree;
        }

        @Override
        public long pid() {
            return 4242;
        }

        @Override
        public OwnedProcess.Lookup stopLeftover(Path pidFile, String marker) {
            return leftover;
        }

        @Override
        public boolean interrupted() {
            return signal;
        }

        @Override
        public void sleep(Duration duration) {
            if (signal) {
                // 신호를 받은 뒤의 기다림은 JVM이 끝나며 멈춘다
                throw new IllegalStateException("JVM 종료");
            }
        }

        private static String describe(List<String> command) {
            int jar = command.indexOf("-jar");
            if (jar > 0 && command.size() > jar + 1) {
                List<String> rest = command.subList(jar + 2, command.size());
                return "java " + String.join(" ", rest);
            }
            return String.join(" ", command);
        }
    }

    private Context createContext(ByteArrayOutputStream out, Cleanups cleanups) {
        PrintStream print = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.SITE), root, Map.of(), print, print, cleanups);
    }

    private ServicesSettings createServices() {
        return new ServicesSettings("demo", "demo", null, root.resolve("build/dev-services"), root.resolve("boot.sql"),
                null);
    }

    private RunDevSettings createSettings() throws IOException {
        Path jar = root.resolve("app.jar");
        Files.writeString(jar, "jar");
        Path vite = root.resolve("frontend/node_modules/vite/bin/vite.js");
        Files.createDirectories(vite.getParent());
        Files.writeString(vite, "");
        ServicesSettings services = createServices();
        return new RunDevSettings(root, root.resolve("build/run-dev"), "run-dev-test", context -> services,
                List.of(new RunDevSettings.Step(List.of("prepare", "jar"), root)), () -> jar, root.resolve("frontend"),
                vite, "KASL_DEV_PORT", "KASL_DEV_BACKEND", 5173, "dev-owner", List.of("--extra"), "./kasl");
    }

    private FakeHost createHost() {
        return new FakeHost(createServices().stateFile());
    }

    private static RunDevOptions createOptions(String... args) {
        return RunDevOptions.parse(List.of(args));
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("잠금, 포트, 준비, 개발용 컨테이너, 스키마 변경, 백엔드, 설정 링크, Vite의 차례로 실행하고 백엔드가 끝나면 Vite도 끄고 1로 끝난다")
        void run_backendEnds_runsInOrderAndStopsVite() throws IOException {
            // Given
            FakeHost host = createHost();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            int code = runDev.run(createOptions());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(host.events).containsExactly("lock run-dev-test", "free 8080 -> 8080", "free 5173 -> 5173",
                    "run prepare jar", "services up", "run java --kasl.mode=migrate",
                    "start java --server.address=127.0.0.1 --server.port=8080 --kasl.site.base-url=http://localhost:5173 "
                            + "--kasl.auth.additional-origin=http://localhost:8080 --extra",
                    "capture java --kasl.ops=issue-reset-link --kasl.site.base-url=http://localhost:5173 "
                            + "--username=dev-owner --reason=개발 PC 첫 관리자 설정",
                    "start node " + root.resolve("frontend/node_modules/vite/bin/vite.js") + " --strictPort",
                    "stop vite");
        }

        @Test
        @DisplayName("앞선 실행의 pid 번호가 살아 있는데 자기 것임을 보이지 못하면 끄지 않고 기록을 남긴 채 확인 방법을 알리며 멈춘다")
        void run_unprovenLeftover_stopsAndKeepsPidFile() throws IOException {
            // Given
            FakeHost host = createHost();
            host.leftover = new OwnedProcess.Lookup(OwnedProcess.Match.UNPROVEN, 4242, Optional.empty());
            Path appPid = root.resolve("build/run-dev/app.pid");
            Files.createDirectories(root.resolve("build/run-dev"));
            Files.writeString(appPid, "PID=4242\nSTARTED=2026-12-17T01:02:03Z\n");
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When, Then
            assertThatThrownBy(() -> runDev.run(createOptions())).isInstanceOf(DevToolException.class)
                    .hasMessageContaining("기록과 시작 시각이 다른 프로세스가 같은 번호로 살아 있습니다(pid 4242");
            assertThat(appPid).hasContent("PID=4242\nSTARTED=2026-12-17T01:02:03Z");
        }

        @Test
        @DisplayName("Vite가 먼저 끝나면 백엔드를 끄고 1로 끝난다")
        void run_viteEnds_stopsBackend() throws IOException {
            // Given
            FakeHost host = createHost();
            host.backendLives = 100;
            host.viteLives = 1;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            int code = runDev.run(createOptions());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(host.events).last()
                    .isEqualTo("stop backend");
        }

        @Test
        @DisplayName("Ctrl+C로 Vite가 먼저 끝나면 실패로 알리지 않고 종료 훅이 끝내기를 기다린다")
        void run_signalThenViteEnds_waitsWithoutReporting() throws IOException {
            // Given
            FakeHost host = createHost();
            host.backendLives = 100;
            host.viteLives = 1;
            host.signal = true;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), createSettings(), host, false);

            // When, Then
            assertThatThrownBy(() -> runDev.run(createOptions())).hasMessage("JVM 종료");
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("끝났습니다");
        }

        @Test
        @DisplayName("Vite에는 화면 포트와 백엔드 주소를 환경 변수로 준다")
        void run_viteEnv_portAndBackend() throws IOException {
            // Given
            FakeHost host = createHost();
            host.nextPort = 3;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(host.envs.get("vite")).containsExactly(Map.entry("KASL_DEV_PORT", "5176"),
                    Map.entry("KASL_DEV_BACKEND", "http://127.0.0.1:8083"));
        }

        @Test
        @DisplayName("백엔드에는 개발용 컨테이너의 상태 파일에 사이트 코드·업로드 폴더·관리자 주소·첫 관리자 아이디를 더해 준다")
        void run_backendEnv_stateAndSiteValues() throws IOException {
            // Given
            FakeHost host = createHost();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(host.envs.get("backend")).containsEntry("SPRING_DATASOURCE_PASSWORD", "app")
                    .containsEntry("KASL_SITE_CODE", "demo")
                    .containsEntry("KASL_FILES_DIR", root.resolve("build/dev-uploads")
                            .toString())
                    .containsEntry("KASL_ADMIN_PATH", "/admin")
                    .containsEntry("KASL_ADMIN_BOOTSTRAPUSERNAME", "dev-owner");
        }

        @Test
        @DisplayName("정한 포트가 쓰이고 있으면 다른 포트로 바꾸지 않고 빌드 전에 실패한다")
        void run_fixedPortTaken_failsBeforeBuild() throws IOException {
            // Given
            FakeHost host = createHost();
            host.portFree = false;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When, Then
            assertThatThrownBy(() -> runDev.run(createOptions("--app-port", "8080")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessage("포트 8080을(를) 다른 프로그램이 사용하고 있습니다.\n--app-port를 빼면 빈 포트를 선택합니다.");
            assertThat(host.events).containsExactly("lock run-dev-test", "claim 8080");
        }

        @Test
        @DisplayName("정한 포트가 비어 있으면 그 포트를 쓴다")
        void run_fixedPortFree_usesIt() throws IOException {
            // Given
            FakeHost host = createHost();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            runDev.run(createOptions("--app-port", "9090", "--web-port=5999"));

            // Then
            assertThat(host.events).contains("claim 9090", "claim 5999")
                    .anyMatch(event -> event.startsWith("start java --server.address=127.0.0.1 --server.port=9090 "
                            + "--kasl.site.base-url=http://localhost:5999"));
        }

        @Test
        @DisplayName("같은 작업 트리에서 이미 실행 중이면 그 pid를 알리고 멈춘다")
        void run_locked_failsWithPid() throws IOException {
            // Given
            FakeHost host = createHost();
            host.lockFree = false;
            Files.createDirectories(root.resolve("build/run-dev"));
            Files.writeString(root.resolve("build/run-dev/run-dev.pid"), "777\n");
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When, Then
            assertThatThrownBy(() -> runDev.run(createOptions())).isInstanceOf(DevToolException.class)
                    .hasMessageStartingWith("이 작업 트리에서 다른 개발용 실행 명령이 실행 중입니다 (dev pid 777)");
        }

        @Test
        @DisplayName("--skip-build면 준비 명령을 돌리지 않고 개발용 컨테이너는 실행한다")
        void run_skipBuild_skipsPrepareAndStartsServices() throws IOException {
            // Given
            FakeHost host = createHost();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            runDev.run(createOptions("--skip-build"));

            // Then
            assertThat(host.events).doesNotContain("run prepare jar")
                    .contains("services up");
        }

        @Test
        @DisplayName("준비가 실패하면 그 종료 코드로 멈추고 개발용 컨테이너를 실행하지 않는다")
        void run_prepareFails_stopsWithItsCode() throws IOException {
            // Given
            FakeHost host = createHost();
            host.prepareExit = 7;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When, Then
            assertThatThrownBy(() -> runDev.run(createOptions())).isInstanceOf(DevToolException.class)
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(7);
            assertThat(host.events).doesNotContain("services up");
        }

        @Test
        @DisplayName("설정 링크가 있고 DB가 그대로면 다시 발급하지 않는다")
        void run_linkExistsSameDb_doesNotIssue() throws IOException {
            // Given
            RunDevSettings settings = createSettings();
            new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, createHost(), false)
                    .run(createOptions());
            FakeHost host = createHost();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, host,
                    false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(host.events).noneMatch(event -> event.startsWith("capture"));
        }

        @Test
        @DisplayName("DB를 새로 만들었으면 설정 링크가 있어도 다시 발급한다")
        void run_newDb_issuesAgain() throws IOException {
            // Given
            RunDevSettings settings = createSettings();
            new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, createHost(), false)
                    .run(createOptions());
            FakeHost host = createHost();
            host.dbPassword = "db2";
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, host,
                    false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(host.events).anyMatch(event -> event.startsWith("capture"));
        }

        @Test
        @DisplayName("화면 포트가 바뀌어도 링크가 있으면 다시 발급하지 않고 주소가 다르다고 알린다")
        void run_webPortChanged_keepsLinkAndNotifies() throws IOException {
            // Given
            RunDevSettings settings = createSettings();
            new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, createHost(), false)
                    .run(createOptions());
            FakeHost host = createHost();
            host.nextPort = 1;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), settings, host, false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(host.events).noneMatch(event -> event.startsWith("capture"));
            assertThat(root.resolve("build/run-dev/setup-link"))
                    .hasContent("http://localhost:5173/admin/setup#token123");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("--setup-link");
        }

        @Test
        @DisplayName("--setup-link면 링크가 있어도 다시 발급한다")
        void run_setupLinkOption_issuesAgain() throws IOException {
            // Given
            RunDevSettings settings = createSettings();
            new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, createHost(), false)
                    .run(createOptions());
            FakeHost host = createHost();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), settings, host,
                    false);

            // When
            runDev.run(createOptions("--setup-link"));

            // Then
            assertThat(host.events).anyMatch(event -> event.startsWith("capture"));
        }

        @Test
        @DisplayName("설정 링크는 링크 줄만 파일에 쓰고 화면에는 찍지 않는다")
        void run_setupLink_writtenToFileOnly() throws IOException {
            // Given
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), createSettings(), createHost(), false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(Files.readString(root.resolve("build/run-dev/setup-link"))).isEqualTo(
                    "http://localhost:5173/admin/setup#token123\n");
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("token123")
                    .contains("    cat " + Path.of("build/run-dev/setup-link") + "\n");
        }

        @Test
        @DisabledOnOs(OS.WINDOWS)
        @DisplayName("설정 링크 파일은 주인만 읽는다(600)")
        void run_setupLink_ownerOnly() throws IOException {
            // Given
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    createHost(), false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(root.resolve(
                    "build/run-dev/setup-link")))).isEqualTo("rw-------");
        }

        @Test
        @DisplayName("끝날 때의 정리(Ctrl+C의 종료 훅과 같다)가 pid 파일을 지운다")
        void run_cleanups_deletePidFiles() throws IOException {
            // Given
            Cleanups cleanups = new Cleanups();
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), cleanups), createSettings(),
                    createHost(), false);
            runDev.run(createOptions());

            // When
            cleanups.runAll();

            // Then
            assertThat(root.resolve("build/run-dev/app.pid")).doesNotExist();
            assertThat(root.resolve("build/run-dev/vite.pid")).doesNotExist();
            assertThat(root.resolve("build/run-dev/run-dev.pid")).doesNotExist();
        }

        @Test
        @DisplayName("실행 중에는 백엔드와 Vite의 pid를 파일에 적는다")
        void run_running_writesPidFiles() throws IOException {
            // Given
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    createHost(), false);

            // When
            runDev.run(createOptions());

            // Then
            assertThat(root.resolve("build/run-dev/app.pid")).hasContent("101");
            assertThat(root.resolve("build/run-dev/vite.pid")).hasContent("202");
        }
    }

    @Nested
    @DisplayName("run --no-app 테스트")
    class NoAppTest {

        private int count(String text, String part) {
            int found = 0;
            for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + 1)) {
                found++;
            }
            return found;
        }

        @Test
        @DisplayName("백엔드를 띄우지 않고 준비, 개발용 컨테이너, 스키마 변경, 설정 링크, Vite를 실행하며 백엔드 포트는 고르지 않고 예약만 한다")
        void run_noApp_skipsBackendAndOnlyReservesAppPort() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 3;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            int code = runDev.run(createOptions("--no-app"));

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(host.events).containsExactly("lock run-dev-test", "listening 8080", "claim 8080",
                    "free 5173 -> 5173",
                    "run prepare jar", "services up", "run java --kasl.mode=migrate",
                    "capture java --kasl.ops=issue-reset-link --kasl.site.base-url=http://localhost:5173 "
                            + "--username=dev-owner --reason=개발 PC 첫 관리자 설정",
                    "start node " + root.resolve("frontend/node_modules/vite/bin/vite.js") + " --strictPort");
            assertThat(root.resolve("build/run-dev/app.pid")).doesNotExist();
        }

        @Test
        @DisplayName("Vite에는 IDE 앱의 포트(--app-port, 기본 8080)를 127.0.0.1 주소로 준다")
        void run_noAppPort_viteBackendIsIdePort() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 1;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            runDev.run(createOptions("--no-app", "--app-port", "9000"));

            // Then
            assertThat(host.envs.get("vite")).containsEntry("KASL_DEV_BACKEND", "http://127.0.0.1:9000");
            assertThat(host.events).contains("listening 9000", "claim 9000")
                    .noneMatch(event -> event.startsWith("free 8080"));
        }

        @Test
        @DisplayName("백엔드 포트가 이미 열려 있으면 실패하지 않고 알린다")
        void run_noAppPortOpen_notifies() throws IOException {
            // Given
            FakeHost host = createHost();
            host.appListening = true;
            host.viteLives = 1;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), createSettings(), host, false);

            // When
            runDev.run(createOptions("--no-app"));

            // Then
            assertThat(host.events).doesNotContain("claim 8080");
            assertThat(out.toString(StandardCharsets.UTF_8)).contains(
                    "포트 8080이(가) 이미 열려 있습니다.", "IDE에서 실행한 앱이면 그대로 사용하세요.",
                    "다른 프로그램이면 --app-port로 다른 포트를 정하세요.");
        }

        @Test
        @DisplayName("IDE용 환경 변수 파일에 앱의 환경 변수와 인자(SPRING_APPLICATION_JSON)를 쓰고 개발용 컨테이너의 관리 값은 빼며 값은 화면에 찍지 않는다")
        void run_noApp_writesIdeEnv() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 1;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), createSettings(), host, false);

            // When
            runDev.run(createOptions("--no-app"));

            // Then
            Path ideEnv = root.resolve("build/run-dev/ide.env");
            String text = Files.readString(ideEnv);
            assertThat(text).contains("SPRING_DATASOURCE_PASSWORD=app\n", "KASL_ENVIRONMENT=development\n",
                    "KASL_SITE_CODE=demo\n", "KASL_ADMIN_PATH=/admin\n", "KASL_ADMIN_BOOTSTRAPUSERNAME=dev-owner\n",
                    "KASL_FILES_DIR=" + root.resolve("build/dev-uploads") + "\n",
                    "SPRING_APPLICATION_JSON={\"server.address\":\"127.0.0.1\",\"server.port\":\"8080\","
                            + "\"kasl.site.base-url\":\"http://localhost:5173\","
                            + "\"kasl.auth.additional-origin\":\"http://localhost:8080\",\"extra\":\"\"}\n")
                    .doesNotContain("KASL_DEV_");
            String output = out.toString(StandardCharsets.UTF_8);
            assertThat(output).contains(Path.of("build/run-dev/ide.env").toString())
                    .doesNotContain("SPRING_DATASOURCE_PASSWORD")
                    .doesNotContain("SPRING_APPLICATION_JSON");
        }

        @Test
        @DisabledOnOs(OS.WINDOWS)
        @DisplayName("IDE용 환경 변수 파일은 주인만 읽는다(600)")
        void run_noApp_ideEnvOwnerOnly() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 1;
            RunDev runDev = new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(),
                    host, false);

            // When
            runDev.run(createOptions("--no-app"));

            // Then
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(root.resolve(
                    "build/run-dev/ide.env")))).isEqualTo("rw-------");
        }

        @Test
        @DisplayName("화면 포트가 지난번 IDE용 파일과 달라지면 IDE의 앱을 다시 시작하라고 알린다")
        void run_noAppWebPortChanged_notifies() throws IOException {
            // Given
            FakeHost first = createHost();
            first.viteLives = 1;
            new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(), first, false)
                    .run(createOptions("--no-app"));
            FakeHost second = createHost();
            second.viteLives = 1;
            second.nextPort = 1;
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            new RunDev(createContext(out, new Cleanups()), createSettings(), second, false).run(createOptions(
                    "--no-app"));

            // Then
            assertThat(out.toString(StandardCharsets.UTF_8).replace(System.lineSeparator(), "\n")).contains(
                    "화면 주소가 바뀌었습니다. IDE의 앱을 다시 시작하세요.", "새 주소   http://localhost:5174\n");
        }

        @Test
        @DisplayName("화면 포트가 같으면 다시 시작하라고 알리지 않는다")
        void run_noAppWebPortSame_noNotice() throws IOException {
            // Given
            FakeHost first = createHost();
            first.viteLives = 1;
            new RunDev(createContext(new ByteArrayOutputStream(), new Cleanups()), createSettings(), first, false)
                    .run(createOptions("--no-app"));
            FakeHost second = createHost();
            second.viteLives = 1;
            ByteArrayOutputStream out = new ByteArrayOutputStream();

            // When
            new RunDev(createContext(out, new Cleanups()), createSettings(), second, false).run(createOptions(
                    "--no-app"));

            // Then
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("화면 주소가 바뀌었습니다");
        }

        @Test
        @DisplayName("IDE 앱이 /health에 처음 답하면 한 번만 알린다")
        void run_noAppBackendAnswers_notifiesOnce() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 12;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), createSettings(), host, false);

            // When
            runDev.run(createOptions("--no-app"));

            // Then
            assertThat(count(out.toString(StandardCharsets.UTF_8), "백엔드가 응답합니다")).isEqualTo(1);
            assertThat(host.healthAsks).containsExactly(8080);
        }

        @Test
        @DisplayName("IDE 앱이 답하지 않아도 실패로 보지 않고 몇 번에 한 번씩 계속 묻는다")
        void run_noAppBackendSilent_keepsAsking() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 12;
            host.appResponds = false;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            RunDev runDev = new RunDev(createContext(out, new Cleanups()), createSettings(), host, false);

            // When
            runDev.run(createOptions("--no-app"));

            // Then
            assertThat(out.toString(StandardCharsets.UTF_8)).doesNotContain("백엔드가 응답합니다")
                    .doesNotContain("백엔드가 끝났습니다");
            assertThat(host.healthAsks).hasSize(3);
        }

        @Test
        @DisplayName("끝 안내는 IDE의 앱을 끄지 않았다고 알린다")
        void run_noAppCleanups_endNoticeMentionsIde() throws IOException {
            // Given
            FakeHost host = createHost();
            host.viteLives = 1;
            Cleanups cleanups = new Cleanups();
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            new RunDev(createContext(out, cleanups), createSettings(), host, false).run(createOptions("--no-app"));

            // When
            cleanups.runAll();

            // Then
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("dev --no-app을 끝냈습니다",
                    "IDE의 앱은 IDE에서 멈추세요");
        }
    }

    @Nested
    @DisplayName("springJson 테스트")
    class SpringJsonTest {

        @Test
        @DisplayName("--키=값을 JSON 한 줄로 옮기고 빈 값과 따옴표·역슬래시를 그대로 넘긴다")
        void springJson_args_json() {
            // When
            String json = RunDev.springJson(List.of("--a.b=", "--c=x\"y\\z", "--d"));

            // Then
            assertThat(json).isEqualTo("{\"a.b\":\"\",\"c\":\"x\\\"y\\\\z\",\"d\":\"\"}");
        }

        @Test
        @DisplayName("--로 시작하지 않는 인자는 받지 않는다")
        void springJson_notOption_rejects() {
            // When, Then
            assertThatThrownBy(() -> RunDev.springJson(List.of("flag=1"))).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("선택과 포트를 읽는다")
        void parse_allOptions_read() {
            // When
            RunDevOptions options = RunDevOptions.parse(List.of("--setup-link", "--skip-build",
                    "--app-port", "9000", "--web-port=5200", "--no-app"));

            // Then
            assertThat(options).isEqualTo(new RunDevOptions(true, true, 9000, 5200, true));
        }

        @Test
        @DisplayName("모르는 인자는 사용법 오류다")
        void parse_unknown_usage() {
            // When, Then
            assertThatThrownBy(() -> RunDevOptions.parse(List.of("--fast"))).isInstanceOf(DevToolException.class)
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(Exit.USAGE);
        }

        @Test
        @DisplayName("포트 값이 없거나 숫자가 아니거나 범위 밖이면 사용법 오류다")
        void parse_badPort_usage() {
            // When, Then
            for (List<String> args : List.of(List.of("--app-port"), List.of("--app-port", "x"),
                    List.of("--web-port=80"), List.of("--app-port", "9000", "--web-port", "9000"))) {
                assertThatThrownBy(() -> RunDevOptions.parse(args)).as(args.toString())
                        .isInstanceOf(DevToolException.class)
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }

        @Test
        @DisplayName("사용법을 주면 모든 사용법 오류에 그 사용법을 붙이고 사이트의 ./kasl dev는 붙이지 않는다")
        void parse_givenUsage_errorsUseIt() {
            // Given
            String usage = RunDevOptions.usage("./kasl-repo demo dev");

            // When, Then
            for (List<String> args : List.of(List.of("--fast"), List.of("--app-port"), List.of("--app-port", "x"),
                    List.of("--web-port=80"), List.of("--app-port", "9000", "--web-port", "9000"))) {
                assertThatThrownBy(() -> RunDevOptions.parse(args, usage)).as(args.toString())
                        .isInstanceOf(DevToolException.class)
                        .hasMessageContaining("사용법: ./kasl-repo demo dev [--setup-link]")
                        .hasMessageNotContaining("./kasl dev");
            }
        }
    }

    @Nested
    @DisplayName("usage 테스트")
    class UsageTest {

        @Test
        @DisplayName("사이트의 ./kasl dev를 준 명령으로 바꾼다")
        void usage_command_replacesSiteCommand() {
            // When
            String usage = RunDevOptions.usage(".\\kasl.cmd dev");

            // Then
            assertThat(usage).startsWith("사용법: .\\kasl.cmd dev [--setup-link]")
                    .doesNotContain("./kasl dev");
        }
    }

    @Nested
    @DisplayName("setupLinks 테스트")
    class SetupLinksTest {

        @Test
        @DisplayName("줄 첫머리의 그 주소로 시작하고 #이 든 것만 고른다")
        void setupLinks_mixedOutput_onlyLinks() {
            // When
            String output = String.join("\r\n", "INFO http://localhost:5173/x#a", "http://localhost:5173/admin/setup#t",
                    "http://localhost:8080/admin/setup#u");
            List<String> links = RunDev.setupLinks(output, "http://localhost:5173");

            // Then
            assertThat(links).containsExactly("http://localhost:5173/admin/setup#t");
        }
    }

    @Nested
    @DisplayName("migrateFailure 테스트")
    class MigrateFailureTest {

        @Test
        @DisplayName("데이터를 만든 스키마 변경 파일이 지금 코드와 다르면 데이터를 지우고 다시 시작하는 길을 알린다")
        void migrateFailure_checksumMismatch_tellsReset(@TempDir Path dir) throws IOException {
            // Given
            Path log = Files.writeString(dir.resolve("migrate.log"),
                    "INFO start\nMigration checksum mismatch for migration version 1\n");

            // When
            String message = RunDev.migrateFailure(log, "migrate.log", "./kasl-repo demo");

            // Then
            assertThat(message).startsWith("스키마 변경이 실패했습니다.\n\n  기록   migrate.log\n")
                    .endsWith("    ./kasl-repo demo stop\n    ./kasl-repo demo reset");
        }

        @Test
        @DisplayName("다른 까닭으로 실패하면 기록 파일만 알린다")
        void migrateFailure_otherReason_onlyLog(@TempDir Path dir) throws IOException {
            // Given
            Path log = Files.writeString(dir.resolve("migrate.log"), "ERROR: permission denied\n");

            // When
            String message = RunDev.migrateFailure(log, "migrate.log", "./kasl-repo demo");

            // Then
            assertThat(message).isEqualTo("스키마 변경이 실패했습니다.\n\n  기록   migrate.log");
        }
    }
}
