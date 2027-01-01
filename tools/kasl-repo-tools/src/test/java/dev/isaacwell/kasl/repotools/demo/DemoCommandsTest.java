package dev.isaacwell.kasl.repotools.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.Exit;
import dev.isaacwell.kasl.devtools.core.InstalledModules;
import dev.isaacwell.kasl.devtools.site.rundev.DevApp;
import dev.isaacwell.kasl.devtools.site.rundev.DevAppSettings;
import dev.isaacwell.kasl.devtools.site.rundev.RunDevSettings;
import dev.isaacwell.kasl.repotools.e2ereal.E2eReal;

/** KASL 저장소의 {@code demo start}·{@code restart}가 데모 사이트에 주는 값. */
class DemoCommandsTest {

    @TempDir
    Path root;

    private static List<String> commands(DevAppSettings settings) {
        return settings.startPrepare()
                .stream()
                .map(step -> String.join(" ", step.command()))
                .toList();
    }

    @Nested
    @DisplayName("settings 테스트")
    class SettingsTest {

        @Test
        @DisplayName("frontend/node_modules가 없으면 npm ci부터 하고, 데모 링크 → 코어 프론트 → 데모 프론트 → 데모 jar 차례로 만든다(화면이 든 jar)")
        void settings_notInstalled_buildsFrontendIntoJar() {
            // When
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.MISSING);

            // Then
            assertThat(commands(settings)).containsExactly("npm ci --ignore-scripts",
                    "node " + root.resolve("frontend/scripts/link-demo-site.js"),
                    "npm --prefix " + root.resolve("frontend") + " run build -w @isaacwell/kasl",
                    "npm --prefix " + root.resolve("examples/demo-site/frontend") + " run build",
                    root.resolve("gradlew") + " --quiet :demo-site:bootDevJar");
        }

        @Test
        @DisplayName("frontend/node_modules가 있으면 npm ci를 하지 않는다")
        void settings_installed_noNpmCi() {
            // When
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);

            // Then
            assertThat(commands(settings)).doesNotContain("npm ci --ignore-scripts");
        }

        @Test
        @DisplayName("구성은 default(인자 없음), ai-invite, selling(E2E의 구성과 같은 인자)이고, dev와 같은 상태 폴더를 쓴다")
        void settings_configsAndState() {
            // When
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);

            // Then
            assertThat(settings.configs()).containsOnlyKeys(DevApp.DEFAULT_CONFIG, DemoCommands.AI_INVITE,
                    DemoCommands.SELLING);
            assertThat(settings.configs()
                    .get(DemoCommands.SELLING)).isEqualTo(E2eReal.SELLING_ARGS);
            assertThat(settings.configs()
                    .get(DevApp.DEFAULT_CONFIG)).isEmpty();
            assertThat(settings.configs()
                    .get(DemoCommands.AI_INVITE)).isEqualTo(E2eReal.AI_INVITE_ARGS)
                    .doesNotContain(E2eReal.TEST_IDENTITY_ARG);
            assertThat(settings.dev()
                    .stateDir()).isEqualTo(root.resolve("build/run-dev"));
        }
    }

    @Nested
    @DisplayName("selling 테스트")
    class SellingTest {

        @Test
        @DisplayName("selling 구성은 데모 프론트를 판매하는 사이트로 빌드하고, 나머지 구성은 기본 빌드를 사용한다")
        void prepare_selling_buildsSellingFrontend() {
            // When
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);

            // Then
            String frontend = "npm --prefix " + root.resolve("examples/demo-site/frontend") + " run ";
            assertThat(settings.prepare(DemoCommands.SELLING)).extracting(step -> String.join(" ", step.command()))
                    .contains(frontend + "build:selling")
                    .doesNotContain(frontend + "build");
            assertThat(settings.prepare(DemoCommands.AI_INVITE)).isEqualTo(settings.startPrepare());
        }

        @Test
        @DisplayName("--selling은 --config selling과 같고, --config와 함께 사용하면 거부한다")
        void expand_selling_isConfig() {
            // When
            List<String> expanded = DemoCommands.expand(List.of("--skip-build", "--selling"));

            // Then
            assertThat(expanded).containsExactly("--skip-build", "--config", "selling");
            assertThatThrownBy(() -> DemoCommands.expand(List.of("--selling", "--config=default")))
                    .hasMessageContaining("함께 사용할 수 없습니다");
        }
    }

    /**
     * 데모 전용 빌드 순서: {@code demo start}·{@code restart}가 실행 jar를 만드는 차례를 실제 실행 코드({@link DevApp#runSteps})에 기록만 하는 가짜로 돌려
     * 확인한다. {@code check all}은 {@code demo start}를 돌리지 않으므로 순서가 바뀌거나 단계가 빠지면 여기서만 잡힌다.
     */
    @Nested
    @DisplayName("빌드 순서 테스트")
    class BuildOrderTest {

        private String display(RunDevSettings.Step step) {
            return root.relativize(step.dir()) + "$ " + String.join(" ", step.command());
        }

        @Test
        @DisplayName("npm ci → 데모 링크 → 코어 프론트 → 데모 프론트 → 데모 jar의 차례로, 각 단계를 정한 폴더에서 모두 돌린다")
        void start_notInstalled_runsDemoBuildInOrder() {
            // Given
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.MISSING);
            List<String> ran = new ArrayList<>();

            // When
            DevApp.FailedStep failed = DevApp.runSteps(settings.startPrepare(), step -> {
                ran.add(display(step));
                return Exit.OK;
            });

            // Then
            assertThat(failed).isNull();
            assertThat(ran).containsExactly("frontend$ npm ci --ignore-scripts",
                    "$ node " + root.resolve("frontend/scripts/link-demo-site.js"),
                    "$ npm --prefix " + root.resolve("frontend") + " run build -w @isaacwell/kasl",
                    "$ npm --prefix " + root.resolve("examples/demo-site/frontend") + " run build",
                    "$ " + root.resolve("gradlew") + " --quiet :demo-site:bootDevJar");
        }

        @Test
        @DisplayName("frontend/node_modules가 있으면 npm ci 없이 같은 차례로 돌린다")
        void start_installed_runsDemoBuildInOrderWithoutNpmCi() {
            // Given
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);
            List<String> ran = new ArrayList<>();

            // When
            DevApp.runSteps(settings.startPrepare(), step -> {
                ran.add(display(step));
                return Exit.OK;
            });

            // Then
            assertThat(ran).containsExactly("$ node " + root.resolve("frontend/scripts/link-demo-site.js"),
                    "$ npm --prefix " + root.resolve("frontend") + " run build -w @isaacwell/kasl",
                    "$ npm --prefix " + root.resolve("examples/demo-site/frontend") + " run build",
                    "$ " + root.resolve("gradlew") + " --quiet :demo-site:bootDevJar");
        }

        @Test
        @DisplayName("데모 프론트 빌드가 실패하면 데모 jar를 만들지 않는다(화면이 빠진 jar나 옛 화면이 든 jar로 띄우지 않게)")
        void start_demoFrontendFails_noBootJar() {
            // Given
            DevAppSettings settings = DemoCommands.settings(root, root.resolve("gradlew"), "npm",
                    InstalledModules.State.CURRENT);
            List<String> ran = new ArrayList<>();

            // When
            DevApp.FailedStep failed = DevApp.runSteps(settings.startPrepare(), step -> {
                ran.add(display(step));
                return step.command()
                        .contains(root.resolve("examples/demo-site/frontend")
                                .toString()) ? 1 : Exit.OK;
            });

            // Then
            assertThat(failed).isEqualTo(new DevApp.FailedStep(new RunDevSettings.Step(List.of("npm", "--prefix", root
                    .resolve("examples/demo-site/frontend")
                    .toString(), "run", "build"), root), 1));
            assertThat(ran).hasSize(3)
                    .noneMatch(line -> line.contains(":demo-site:bootDevJar"));
        }
    }
}
