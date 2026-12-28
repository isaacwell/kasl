package dev.isaacwell.kasl.repotools.styleguide;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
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
 * {@code ./kasl-repo styleguide dev}의 명령줄, 포트, 잠금. 실제 Vite 대신 {@link FakeHost}가 한 일을 기록한다.
 */
class StyleguideCommandTest {

    @TempDir
    Path root;

    private final ByteArrayOutputStream out = new ByteArrayOutputStream();

    private final ByteArrayOutputStream err = new ByteArrayOutputStream();

    /** 한 일을 적는 가짜. */
    static final class FakeHost implements StyleguideCommand.Host {

        final List<String> events = new ArrayList<>();
        boolean lockFree = true;
        boolean portFree = true;
        int installExit = Exit.OK;
        int viteExit = Exit.OK;
        boolean viteStarts = true;
        Map<String, String> env = Map.of();
        Path dir = Path.of(".");

        @Override
        public boolean lock(String name) {
            events.add("lock " + name.replaceAll("-[0-9a-f]{8}$", "-<id>"));
            return lockFree;
        }

        @Override
        public int ensureModules(Path root, Path frontend, PrintStream out) {
            events.add("modules " + root.relativize(frontend));
            return installExit;
        }

        @Override
        public int freePort(int base) {
            events.add("free " + base);
            return base + 2;
        }

        @Override
        public boolean claimPort(int port) {
            events.add("claim " + port);
            return portFree;
        }

        @Override
        public StyleguideCommand.Vite start(List<String> command, Path dir, Map<String, String> env) {
            events.add("start " + String.join(" ", command));
            this.env = env;
            this.dir = dir;
            return new StyleguideCommand.Vite() {

                @Override
                public boolean alive() {
                    return viteStarts;
                }

                @Override
                public int waitFor() {
                    events.add("wait");
                    return viteExit;
                }
            };
        }

        @Override
        public boolean responds(URI uri) {
            events.add("ask " + uri);
            return viteStarts;
        }

        @Override
        public void sleep(Duration duration) {
            // 기다리지 않는다
        }
    }

    @BeforeEach
    void createVite() throws IOException {
        Path vite = root.resolve("frontend/node_modules/vite/bin/vite.js");
        Files.createDirectories(vite.getParent());
        Files.writeString(vite, "");
    }

    private Context createContext() {
        PrintStream print = new PrintStream(out, true, StandardCharsets.UTF_8);
        PrintStream printErr = new PrintStream(err, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), print, printErr, new Cleanups());
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("잠금, 의존성, 5330부터 빈 포트, Vite 차례로 실행하고 주소를 알린다")
        void run_noArgs_startsViteAndNotifies() {
            // Given
            FakeHost host = new FakeHost();

            // When
            int code = new StyleguideCommand(host).run(createContext(), List.of());

            // Then
            assertThat(code).isEqualTo(Exit.OK);
            assertThat(host.events).containsExactly("lock styleguide-<id>", "modules frontend", "free 5330",
                    "start node " + root.resolve("frontend/node_modules/vite/bin/vite.js")
                            + " --config styleguide/vite.config.ts --strictPort",
                    "ask http://127.0.0.1:5332/", "wait");
            assertThat(host.env).containsExactly(Map.entry("KASL_STYLEGUIDE_PORT", "5332"));
            assertThat(host.dir).isEqualTo(root.resolve("frontend/packages/kasl"));
            assertThat(out.toString(StandardCharsets.UTF_8)).contains("http://127.0.0.1:5332/",
                    "http://127.0.0.1:5332/editor", "가짜 API로 실행합니다. 백엔드와 Podman은 필요 없습니다");
            assertThat(root.resolve(StyleguideCommand.PORT_FILE)).hasContent("5332");
        }

        @Test
        @DisplayName("--port를 주면 그 포트를 예약해 쓴다")
        void run_port_claimsIt() {
            // Given
            FakeHost host = new FakeHost();

            // When
            new StyleguideCommand(host).run(createContext(), List.of("--port", "5400"));

            // Then
            assertThat(host.events).contains("claim 5400")
                    .doesNotContain("free 5330");
            assertThat(host.env).containsEntry("KASL_STYLEGUIDE_PORT", "5400");
        }

        @Test
        @DisplayName("--port의 포트가 쓰이고 있으면 Vite를 띄우지 않고 실패한다")
        void run_portTaken_fails() {
            // Given
            FakeHost host = new FakeHost();
            host.portFree = false;

            // When, Then
            assertThatThrownBy(() -> new StyleguideCommand(host).run(createContext(), List.of("--port=5400")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("포트 5400: 다른 프로그램이 쓰고 있습니다");
            assertThat(host.events).noneMatch(event -> event.startsWith("start"));
        }

        @Test
        @DisplayName("이 작업 트리에서 이미 돌고 있으면 그 주소를 알리고 1로 끝난다")
        void run_locked_printsAddressAndFails() throws IOException {
            // Given
            FakeHost host = new FakeHost();
            host.lockFree = false;
            Files.createDirectories(root.resolve(StyleguideCommand.PORT_FILE)
                    .getParent());
            Files.writeString(root.resolve(StyleguideCommand.PORT_FILE), "5331\n");

            // When
            int code = new StyleguideCommand(host).run(createContext(), List.of());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("이미 실행 중입니다.", "  주소   http://127.0.0.1:5331/\n");
            assertThat(host.events).containsExactly("lock styleguide-<id>");
        }

        @Test
        @DisplayName("의존성 설치가 실패하면 그 종료 코드로 끝난다")
        void run_installFails_returnsItsCode() {
            // Given
            FakeHost host = new FakeHost();
            host.installExit = 7;

            // When
            int code = new StyleguideCommand(host).run(createContext(), List.of());

            // Then
            assertThat(code).isEqualTo(7);
            assertThat(host.events).noneMatch(event -> event.startsWith("start"));
        }

        @Test
        @DisplayName("Vite가 답하기 전에 끝나면 1로 끝난다")
        void run_viteDies_fails() {
            // Given
            FakeHost host = new FakeHost();
            host.viteStarts = false;

            // When
            int code = new StyleguideCommand(host).run(createContext(), List.of());

            // Then
            assertThat(code).isEqualTo(Exit.FAIL);
            assertThat(err.toString(StandardCharsets.UTF_8)).contains("스타일 가이드가 시작하지 못했습니다");
        }
    }

    @Nested
    @DisplayName("parse 테스트")
    class ParseTest {

        @Test
        @DisplayName("모르는 인자, 값이 없거나 숫자가 아니거나 범위 밖인 포트는 사용법 오류(2)다")
        void parse_badArgs_usage() {
            // When, Then
            for (List<String> args : List.of(List.of("--fast"), List.of("--port"), List.of("--port", "x"),
                    List.of("--port=80"), List.of("5330"))) {
                assertThatThrownBy(() -> StyleguideCommand.parse(args)).as(args.toString())
                        .isInstanceOf(DevToolException.class)
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }

        @Test
        @DisplayName("인자가 없으면 포트를 정하지 않는다")
        void parse_none_null() {
            // When, Then
            assertThat(StyleguideCommand.parse(List.of())).isNull();
        }
    }
}
