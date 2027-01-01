package dev.isaacwell.kasl.devtools.site.rundev;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import dev.isaacwell.kasl.devtools.core.SiteCode;

/** 사이트 저장소의 {@code dev}가 주는 값. */
class RunDevCommandTest {

    @TempDir
    Path root;

    private Path createYaml(String text) throws IOException {
        Path file = root.resolve(SiteCode.APPLICATION_YAML);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
        return file;
    }

    @Nested
    @DisplayName("settings 테스트")
    class SettingsTest {

        @Test
        @DisplayName("준비는 Gradle 한 번(프론트 설치, 사이트 설정 파일, 부트스트랩 SQL, 프론트를 빼고 jar)이고 Vite는 frontend/에서 5173부터 실행한다")
        void settings_siteValues() {
            // When
            RunDevSettings settings = RunDevCommand.settings(root, root.resolve("gradlew"));

            // Then
            assertThat(settings.prepare()).extracting(RunDevSettings.Step::command)
                    .containsExactly(List.of(root.resolve("gradlew")
                            .toString(), "--quiet", "frontendInstall", "generateBuildSettings", "extractBootstrapSql",
                            "bootDevJar", "-x", "frontendBuild"));
            assertThat(List.of(settings.frontendDir(), settings.portEnv(), settings.backendEnv(),
                    settings.webPortBase())).containsExactly(root.resolve("frontend"), "KASL_DEV_PORT",
                            "KASL_DEV_BACKEND", 5173);
        }

        @Test
        @DisplayName("개발 PC에는 media 도메인이 없으므로 백엔드에 media 주소를 비우는 인자를 준다")
        void settings_clearsMediaBaseUrl() {
            // When
            RunDevSettings settings = RunDevCommand.settings(root, root.resolve("gradlew"));

            // Then
            assertThat(settings.extraAppArgs()).containsExactly("--kasl.media.base-url=");
            assertThat(RunDevCommand.startSettings(root, root.resolve("gradlew"), "")
                    .dev()
                    .extraAppArgs()).as("start")
                    .containsExactly("--kasl.media.base-url=");
        }
    }

    @Nested
    @DisplayName("bootstrapUsername 테스트")
    class BootstrapUsernameTest {

        @Test
        @DisplayName("application.yaml의 kasl.admin.bootstrap-username을 쓴다")
        void bootstrapUsername_inYaml_returnsIt() throws IOException {
            // Given
            createYaml("kasl:\n  admin:\n    bootstrap-username: \"owner-x7\"\n");

            // When
            String name = RunDevCommand.bootstrapUsername(root);

            // Then
            assertThat(name).isEqualTo("owner-x7");
        }

        @Test
        @DisplayName("값이 없거나 모양이 틀리면 dev-owner를 쓴다")
        void bootstrapUsername_missingOrBad_returnsDefault() throws IOException {
            // Given
            createYaml("kasl:\n  admin:\n    bootstrap-username: \"A\"\n");

            // When
            String name = RunDevCommand.bootstrapUsername(root);

            // Then
            assertThat(name).isEqualTo("dev-owner");
        }
    }
}
