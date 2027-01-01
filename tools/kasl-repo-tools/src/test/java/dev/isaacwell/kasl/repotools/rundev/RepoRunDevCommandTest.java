package dev.isaacwell.kasl.repotools.rundev;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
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
import dev.isaacwell.kasl.devtools.core.InstalledModules;
import dev.isaacwell.kasl.devtools.core.Workspace;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevSettings;

/** KASL 저장소의 {@code demo dev}가 데모 사이트에 주는 값. */
class RepoRunDevCommandTest {

    @TempDir
    Path root;

    private static List<String> commands(RunDevSettings settings) {
        return settings.prepare()
                .stream()
                .map(step -> String.join(" ", step.command()))
                .toList();
    }

    @Nested
    @DisplayName("settings 테스트")
    class SettingsTest {

        @Test
        @DisplayName("frontend/node_modules가 없으면 npm ci부터 하고, 데모 링크·코어 프론트 빌드·데모 jar 차례로 준비한다")
        void settings_notInstalled_npmCiFirst() {
            // When
            RunDevSettings settings = RepoRunDevCommand.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.MISSING);

            // Then
            assertThat(commands(settings)).containsExactly("npm ci --ignore-scripts",
                    "node " + root.resolve("frontend/scripts/link-demo-site.js"),
                    "npm --prefix " + root.resolve("frontend") + " run build -w @isaacwell/kasl",
                    root.resolve("gradlew") + " --quiet :demo-site:bootDevJar");
        }

        @Test
        @DisplayName("frontend/node_modules가 있으면 npm ci를 하지 않는다")
        void settings_installed_noNpmCi() {
            // When
            RunDevSettings settings = RepoRunDevCommand.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);

            // Then
            assertThat(commands(settings)).doesNotContain("npm ci --ignore-scripts");
        }

        @Test
        @DisplayName("Vite는 데모 프론트에서 KASL_DEMO_PORT·KASL_DEMO_BACKEND로 5350부터 실행하고, 상태는 build/run-dev에 둔다")
        void settings_demoValues() {
            // When
            RunDevSettings settings = RepoRunDevCommand.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);

            // Then
            assertThat(List.of(settings.frontendDir(), settings.stateDir(), settings.portEnv(), settings.backendEnv(),
                    settings.webPortBase(), settings.bootstrapUsername())).containsExactly(
                            root.resolve("examples/demo-site/frontend"), root.resolve("build/run-dev"),
                            "KASL_DEMO_PORT", "KASL_DEMO_BACKEND", 5350, "dev-owner");
        }

        @Test
        @DisplayName("백엔드에 국내 IP 목록의 견본을 주고, 그 견본은 모든 주소를 국내로 봐서 국내 IP만 허용해도 막히지 않는다")
        void settings_krIpRanges_coversEveryAddress() throws IOException {
            // Given
            Path repository = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();

            // When
            RunDevSettings settings = RepoRunDevCommand.settings(repository, repository.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);

            // Then
            Path sample = repository.resolve("tools/kasl-repo-tools/src/main/demo/kr-ip-ranges");
            assertThat(settings.extraAppArgs()).containsExactly("--kasl.access.kr-ip-ranges-file=" + sample);
            assertThat(Files.readAllLines(sample)).filteredOn(line -> !line.startsWith("#"))
                    .containsExactly("0.0.0.0/0", "::/0");
        }
    }

    @Nested
    @DisplayName("run 테스트")
    class RunTest {

        @Test
        @DisplayName("인자가 틀리면 2로 끝나고 저장소의 demo dev 사용법을 알린다(사이트의 ./kasl dev가 아니다)")
        void run_badArgument_repoUsage() {
            // Given
            PrintStream sink = new PrintStream(OutputStream.nullOutputStream());
            Context context = new Context(new Workspace(root, Workspace.Kind.KASL), root, Map.of(), sink, sink,
                    new Cleanups());

            // When, Then
            assertThatThrownBy(() -> new RepoRunDevCommand().run(context, List.of("--fast")))
                    .isInstanceOf(DevToolException.class)
                    .hasMessageContaining("사용법: ./kasl-repo demo dev")
                    .hasMessageNotContaining("./kasl dev")
                    .extracting(e -> ((DevToolException) e).exitCode())
                    .isEqualTo(Exit.USAGE);
        }

        @Test
        @DisplayName("도움말의 사용법도 저장소의 demo dev다")
        void usage_repoCommand() {
            // When
            String usage = new RepoRunDevCommand().usage();

            // Then
            assertThat(usage).startsWith("사용법: ./kasl-repo demo dev")
                    .doesNotContain("./kasl dev");
        }
    }
}
