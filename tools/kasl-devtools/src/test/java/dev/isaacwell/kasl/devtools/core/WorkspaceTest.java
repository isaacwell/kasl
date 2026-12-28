package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 작업 트리의 종류 판정. */
class WorkspaceTest {

    private static void createFile(Path root, String path) throws IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, "");
    }

    private static Path createSite(Path root) throws IOException {
        createFile(root, "settings.gradle.kts");
        createFile(root, SiteCode.APPLICATION_YAML);
        return root;
    }

    @Nested
    @DisplayName("kindOf 테스트")
    class KindOfTest {

        @Test
        @DisplayName("settings.gradle.kts와 백엔드 설정 파일이 있으면 실행 스크립트(kasl)와 dev/가 없어도 사이트 저장소다")
        void kindOf_noLauncher_site(@TempDir Path root) throws IOException {
            // Given
            createSite(root);

            // When, Then
            assertThat(Workspace.kindOf(root)).isEqualTo(Workspace.Kind.SITE);
            assertThat(Files.exists(root.resolve("kasl"))).isFalse();
            assertThat(Files.exists(root.resolve("dev"))).isFalse();
        }

        @Test
        @DisplayName("settings.gradle.kts가 없으면(데모 폴더 examples/demo-site의 구성) 사이트로 보지 않는다")
        void kindOf_demoLayout_unknown(@TempDir Path root) throws IOException {
            // Given
            createFile(root, SiteCode.APPLICATION_YAML);
            Files.createDirectories(root.resolve("frontend"));

            // When, Then
            assertThat(Workspace.kindOf(root)).isEqualTo(Workspace.Kind.UNKNOWN);
        }

        @Test
        @DisplayName("dev/ 폴더만 있고 settings.gradle.kts가 없으면 사이트로 보지 않는다")
        void kindOf_devOnly_unknown(@TempDir Path root) throws IOException {
            // Given
            Files.createDirectories(root.resolve("dev"));
            createFile(root, SiteCode.APPLICATION_YAML);

            // When, Then
            assertThat(Workspace.kindOf(root)).isEqualTo(Workspace.Kind.UNKNOWN);
        }

        @Test
        @DisplayName("백엔드 설정 파일이 없으면 사이트로 보지 않는다(deploy/가 있어도)")
        void kindOf_noApplicationYaml_unknown(@TempDir Path root) throws IOException {
            // Given
            createFile(root, "settings.gradle.kts");
            Files.createDirectories(root.resolve("deploy"));

            // When, Then
            assertThat(Workspace.kindOf(root)).isEqualTo(Workspace.Kind.UNKNOWN);
        }

        @Test
        @DisplayName("코어와 템플릿 원본이 있으면 사이트 파일이 함께 있어도 KASL 저장소다")
        void kindOf_kaslRepository_kasl(@TempDir Path root) throws IOException {
            // Given
            createSite(root);
            Files.createDirectories(root.resolve("backend/kasl-core"));
            Files.createDirectories(root.resolve(Workspace.SITE_TEMPLATE));

            // When, Then
            assertThat(Workspace.kindOf(root)).isEqualTo(Workspace.Kind.KASL);
        }

        @Test
        @DisplayName("이 저장소(KASL 저장소)의 데모 폴더는 사이트가 아니다")
        void kindOf_realDemoSite_unknown() {
            // Given
            Path repo = Workspace.detect(Map.of(), Path.of(""))
                    .root();

            // When, Then
            assertThat(Workspace.kindOf(repo)).isEqualTo(Workspace.Kind.KASL);
            assertThat(Workspace.kindOf(repo.resolve("examples/demo-site"))).isEqualTo(Workspace.Kind.UNKNOWN);
        }
    }

    @Nested
    @DisplayName("detect 테스트")
    class DetectTest {

        @Test
        @DisplayName("하위 폴더에서 위로 올라가며 사이트 루트를 찾는다")
        void detect_subfolder_findsSiteRoot(@TempDir Path root) throws IOException {
            // Given
            createSite(root);
            Path sub = Files.createDirectories(root.resolve("frontend/src"));

            // When
            Workspace workspace = Workspace.detect(Map.of(), sub);

            // Then
            assertThat(workspace.kind()).isEqualTo(Workspace.Kind.SITE);
            assertThat(workspace.root()).isEqualTo(root.toAbsolutePath()
                    .normalize());
        }

        @Test
        @DisplayName("KASL_DEV_ROOT가 주는 루트를 쓰고, 저장소가 아니면 UNKNOWN이다")
        void detect_rootEnv_usesGivenRoot(@TempDir Path root) throws IOException {
            // Given
            Path site = createSite(Files.createDirectories(root.resolve("site")));
            Path other = Files.createDirectories(root.resolve("other"));

            // When, Then
            assertThat(Workspace.detect(Map.of(Workspace.ROOT_ENV, site.toString()), other)
                    .kind()).isEqualTo(Workspace.Kind.SITE);
            assertThat(Workspace.detect(Map.of(Workspace.ROOT_ENV, other.toString()), site)
                    .kind()).isEqualTo(Workspace.Kind.UNKNOWN);
        }
    }
}
