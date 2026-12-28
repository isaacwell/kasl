package dev.isaacwell.kasl.repotools.e2econtainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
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

class E2eContainerCommandTest {

    private static final Path ROOT = Path.of("/r");

    private static Context createContext(Path root, Map<String, String> env, ByteArrayOutputStream out) {
        PrintStream stream = new PrintStream(out, true, StandardCharsets.UTF_8);
        return new Context(new Workspace(root, Workspace.Kind.KASL), root, env, stream, stream, new Cleanups());
    }

    @Nested
    @DisplayName("command 테스트")
    class CommandTest {

        @Test
        @DisplayName("이 PC의 node로 설치된 Playwright를 부르고 결과 폴더와 인자를 넘긴다(컨테이너 안에서 돌지 않는다)")
        void command_core_hostNodeWithOutput() {
            // When
            List<String> args = E2eContainerCommand.command(ROOT, ROOT.resolve("build/e2e-container/core-webkit"),
                    List.of("--project=webkit"));

            // Then
            // 이 PC의 node가 도는 명령이라 경로는 이 OS의 표기다
            assertThat(args).containsExactly("node",
                    ROOT.resolve("frontend/node_modules/@playwright/test/cli.js").toString(), "test", "--config",
                    "playwright.config.ts", "--output", ROOT.resolve("build/e2e-container/core-webkit").toString(),
                    "--project=webkit");
        }

        @Test
        @DisplayName("작업 폴더는 core면 코어 패키지, demo면 데모 프론트다")
        void workdir_suites_packageFolders() {
            // When / Then
            assertThat(E2eContainerCommand.workdir("core", ROOT)).isEqualTo(Path.of("/r/frontend/packages/kasl"));
            assertThat(E2eContainerCommand.workdir("demo", ROOT)).isEqualTo(Path.of("/r/examples/demo-site/frontend"));
        }
    }

    @Nested
    @DisplayName("withoutSeparator 테스트")
    class WithoutSeparatorTest {

        @Test
        @DisplayName("구분 표시 --는 빼고 넘긴다(그대로 넘기면 고른 파일이 무시되고 전체가 돈다)")
        void withoutSeparator_doubleDash_isDropped() {
            // When
            List<String> args = E2eContainerCommand.withoutSeparator(List.of("--project=chromium", "--",
                    "site.spec.ts"));

            // Then
            assertThat(args).containsExactly("--project=chromium", "site.spec.ts");
        }
    }

    @Nested
    @DisplayName("buildsItself 테스트")
    class BuildsItselfTest {

        @Test
        @DisplayName("엔진 하나짜리 실행은 KASL_E2E_SKIP_BUILD나 내부 표시가 없을 때만 코어·데모를 직접 빌드한다")
        void buildsItself_flags_onlyWithoutEither() {
            // When / Then
            assertThat(E2eContainerCommand.buildsItself(createContext(ROOT, Map.of(), new ByteArrayOutputStream())))
                    .isTrue();
            assertThat(E2eContainerCommand.buildsItself(
                    createContext(ROOT, Map.of(EngineQueue.PREBUILT_ENV, "1"), new ByteArrayOutputStream()))).isFalse();
            assertThat(E2eContainerCommand.buildsItself(
                    createContext(ROOT, Map.of("KASL_E2E_SKIP_BUILD", "1"), new ByteArrayOutputStream()))).isFalse();
        }

        @Test
        @DisplayName("내부 표시는 KASL_E2E_SKIP_BUILD와 이름이 달라 스타일 가이드 번들을 건너뛰게 하지 않는다(번들은 작업마다 run-<pid>에)")
        void prebuiltEnv_notSkipBuild() {
            // When / Then
            assertThat(EngineQueue.PREBUILT_ENV).isNotEqualTo("KASL_E2E_SKIP_BUILD")
                    .doesNotContain("SKIP_BUILD");
        }
    }

    @Nested
    @DisplayName("serverEnv 테스트")
    class ServerEnvTest {

        @Test
        @DisplayName("core는 주어진 포트만 준다(개발 모드 번들을 내주므로 Vite 의존성 캐시가 없다)")
        void serverEnv_coreWithPort_portOnly() {
            // Given
            Context context = createContext(ROOT, Map.of("KASL_E2E_PORT", "6001"), new ByteArrayOutputStream());

            // When
            Map<String, String> env = E2eContainerCommand.serverEnv(context, "core", "webkit", ROOT);

            // Then
            assertThat(env).containsExactlyInAnyOrderEntriesOf(Map.of("CI", "1", "KASL_E2E_PORT", "6001"));
        }

        @Test
        @DisplayName("demo는 관리자와 공개 화면의 두 포트를 주고 Vite 의존성 캐시를 묶음·엔진마다 build 아래 따로 둔다")
        void serverEnv_demoWithPorts_twoPortsAndViteCache() {
            // Given
            Context context = createContext(ROOT,
                    Map.of("KASL_DEMO_E2E_PORT", "6101", "KASL_DEMO_PUBLIC_E2E_PORT", "6102"),
                    new ByteArrayOutputStream());

            // When
            Map<String, String> env = E2eContainerCommand.serverEnv(context, "demo", "chromium", ROOT);

            // Then
            assertThat(env).containsExactlyInAnyOrderEntriesOf(Map.of("CI", "1", "KASL_DEMO_E2E_PORT", "6101",
                    "KASL_DEMO_PUBLIC_E2E_PORT", "6102", "KASL_VITE_CACHE_DIR",
                    ROOT.resolve("build/e2e-container/vite-cache/demo-chromium").toString()));
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("묶음을 주지 않으면 아무것도 돌리지 않고 사용법 오류(2)로 끝난다")
        void run_noSuite_usageError(@TempDir Path root) {
            // When / Then
            assertThatThrownBy(() -> new E2eContainerCommand().run(
                    createContext(root, Map.of(), new ByteArrayOutputStream()), List.of()))
                    .isInstanceOf(DevToolException.class)
                    .hasMessage(E2eContainerCommand.USAGE)
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(Exit.USAGE);
        }

        @Test
        @DisplayName("등록하는 경로는 test ui core·demo뿐이고, test ui만은 명령이 아니다")
        void commands_paths_suiteRequired() {
            // When / Then
            assertThat(E2eContainerCommand.commands()
                    .stream()
                    .map(Command::name)
                    .toList()).containsExactly("test ui core", "test ui demo");
        }

        @Test
        @DisplayName("모르는 묶음(real·image 포함)은 사용법을 알리고 사용법 오류(2)로 끝난다")
        void run_unknownSuite_usageError(@TempDir Path root) {
            // When / Then
            for (String suite : List.of("bogus", "real", "image")) {
                assertThatThrownBy(() -> new E2eContainerCommand().run(
                        createContext(root, Map.of(), new ByteArrayOutputStream()), List.of(suite)))
                        .isInstanceOf(DevToolException.class)
                        .hasMessage(E2eContainerCommand.USAGE)
                        .extracting(e -> ((DevToolException) e).exitCode())
                        .isEqualTo(Exit.USAGE);
            }
        }
    }
}
