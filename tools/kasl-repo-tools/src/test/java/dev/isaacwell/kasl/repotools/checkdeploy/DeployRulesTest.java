package dev.isaacwell.kasl.repotools.checkdeploy;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * {@code check deploy}의 규칙 가운데 업로드 한도와 읽기 전용 루트. 일부러 틀리게 만든 입력에서 규칙이 실패하는지 본다.
 */
class DeployRulesTest {

    private static final String COMMENTED_SITE = "kasl:\n  x: 1\n# spring:\n#   servlet:\n#     multipart:\n#       max-request-size: 900MB\n";

    private static Path createDefaults(Path dir) throws IOException {
        return Files.writeString(dir.resolve("Defaults.java"),
                "Map.entry(\"spring.servlet.multipart.max-request-size\", \"27MB\"));\n");
    }

    private static Path createSite(Path dir, String text) throws IOException {
        return Files.writeString(dir.resolve("site.yaml"), text);
    }

    private static Path createCaddy(Path dir, String size) throws IOException {
        return Files.writeString(dir.resolve("Caddyfile"),
                "(body_limits) {\n\t@upload path /a/*\n\trequest_body @upload {\n\t\tmax_size " + size + "\n\t}\n}\n");
    }

    private static Path createQuadlet(Path dir, String dbUnit) throws IOException {
        Path quadlet = Files.createDirectories(dir.resolve("quadlet"));
        Files.writeString(quadlet.resolve("demo-app.container"), "[Container]\nReadOnly=true\nReadOnlyTmpfs=false\n");
        Files.writeString(quadlet.resolve("demo-db.container"), dbUnit);
        return quadlet;
    }

    @Nested
    @DisplayName("uploadLimits 테스트")
    class UploadLimitsTest {

        @Test
        @DisplayName("앞단 27MiB ≥ 앱 27MB는 통과한다(주석의 값은 읽지 않는다)")
        void uploadLimits_mibAgainstSpringMb_passes(@TempDir Path dir) throws IOException {
            // Given
            Path defaults = createDefaults(dir);
            Path site = createSite(dir, COMMENTED_SITE);
            Path caddy = createCaddy(dir, "27MiB");

            // When
            DeployRules.Result result = DeployRules.uploadLimits(List.of(defaults, site), List.of(caddy));

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.lines()).containsExactly(
                    "Caddyfile: @upload max_size 27MiB(28,311,552바이트) ≥ 앱의 요청 한도 27MB(28,311,552바이트, Defaults.java)");
        }

        @Test
        @DisplayName("앞단 27MB(1000의 제곱)는 앱 27MB(1024의 제곱)보다 작아 실패한다")
        void uploadLimits_caddyDecimalMb_fails(@TempDir Path dir) throws IOException {
            // Given
            Path defaults = createDefaults(dir);
            Path caddy = createCaddy(dir, "27MB");

            // When
            DeployRules.Result result = DeployRules.uploadLimits(List.of(defaults), List.of(caddy));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.lines()).singleElement()
                    .asString()
                    .contains("보다 작습니다");
        }

        @Test
        @DisplayName("사이트가 앱의 한도를 올리고 앞단을 그대로 두면 실패한다")
        void uploadLimits_siteRaisesLimit_fails(@TempDir Path dir) throws IOException {
            // Given
            Path defaults = createDefaults(dir);
            Path site = createSite(dir, "spring:\n  servlet:\n    multipart:\n      max-request-size: \"50MB\"\n");
            Path caddy = createCaddy(dir, "40MiB");

            // When
            DeployRules.Result result = DeployRules.uploadLimits(List.of(defaults, site), List.of(caddy));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.lines()).singleElement()
                    .asString()
                    .contains("50MB", "site.yaml", "보다 작습니다");
        }

        @Test
        @DisplayName("읽지 못한 크기는 통과가 아니라 오류(2)다")
        void uploadLimits_unknownUnit_isInputError(@TempDir Path dir) throws IOException {
            // Given
            Path defaults = createDefaults(dir);
            Path caddy = createCaddy(dir, "27furlongs");

            // When
            DeployRules.Result result = DeployRules.uploadLimits(List.of(defaults), List.of(caddy));

            // Then
            assertThat(result.code()).isEqualTo(2);
            assertThat(result.errors()).containsExactly("오류: 크기를 읽지 못했습니다(Caddyfile): '27furlongs'");
        }

        @Test
        @DisplayName("@upload 블록이 없으면 오류(2)다")
        void uploadLimits_noUploadBlock_isInputError(@TempDir Path dir) throws IOException {
            // Given
            Path defaults = createDefaults(dir);
            Path caddy = Files.writeString(dir.resolve("Caddyfile"), "(body_limits) {\n}\n");

            // When
            DeployRules.Result result = DeployRules.uploadLimits(List.of(defaults), List.of(caddy));

            // Then
            assertThat(result.code()).isEqualTo(2);
            assertThat(result.errors()).singleElement()
                    .asString()
                    .contains("request_body @upload 블록이 하나가 아닙니다(0개)");
        }

        @Test
        @DisplayName("코어 기본값(자바 파일)이 없으면 오류(2)다")
        void uploadLimits_noJavaDefaults_isInputError(@TempDir Path dir) throws IOException {
            // Given
            Path site = createSite(dir, COMMENTED_SITE);
            Path caddy = createCaddy(dir, "27MiB");

            // When
            DeployRules.Result result = DeployRules.uploadLimits(List.of(site), List.of(caddy));

            // Then
            assertThat(result.code()).isEqualTo(2);
        }
    }

    @Nested
    @DisplayName("readonlyTmpfs 테스트")
    class ReadonlyTmpfsTest {

        @Test
        @DisplayName("DB 밖에 ReadOnlyTmpfs=false, DB에는 없으면 통과한다")
        void readonlyTmpfs_expectedUnits_passes(@TempDir Path dir) throws IOException {
            // Given
            Path quadlet = createQuadlet(dir, "[Container]\nReadOnly=true\n");

            // When
            DeployRules.Result result = DeployRules.readonlyTmpfs(List.of(quadlet));

            // Then
            assertThat(result.code()).isZero();
            assertThat(result.lines()).containsExactly("컨테이너 유닛 2개: 읽기 전용 루트, DB 밖은 모두 ReadOnlyTmpfs=false");
        }

        @Test
        @DisplayName("ReadOnlyTmpfs=false가 빠진 유닛은 실패한다")
        void readonlyTmpfs_missingTmpfsLine_fails(@TempDir Path dir) throws IOException {
            // Given
            Path quadlet = createQuadlet(dir, "[Container]\nReadOnly=true\n");
            Files.writeString(quadlet.resolve("demo-caddy.container"), "[Container]\nReadOnly=true\n");

            // When
            DeployRules.Result result = DeployRules.readonlyTmpfs(List.of(quadlet));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.lines()).containsExactly("demo-caddy.container: ReadOnlyTmpfs=false가 (한 번) 없습니다");
        }

        @Test
        @DisplayName("DB에 ReadOnlyTmpfs=false를 두면 실패한다")
        void readonlyTmpfs_tmpfsOnDb_fails(@TempDir Path dir) throws IOException {
            // Given
            Path quadlet = createQuadlet(dir, "[Container]\nReadOnly=true\nReadOnlyTmpfs=false\n");

            // When
            DeployRules.Result result = DeployRules.readonlyTmpfs(List.of(quadlet));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.lines()).singleElement()
                    .asString()
                    .startsWith("demo-db.container: ");
        }

        @Test
        @DisplayName("읽기 전용 루트가 아닌 유닛은 실패한다")
        void readonlyTmpfs_writableRoot_fails(@TempDir Path dir) throws IOException {
            // Given
            Path quadlet = createQuadlet(dir, "[Container]\nReadOnly=false\n");

            // When
            DeployRules.Result result = DeployRules.readonlyTmpfs(List.of(quadlet));

            // Then
            assertThat(result.code()).isEqualTo(1);
            assertThat(result.lines()).containsExactly("demo-db.container: ReadOnly=true가 (한 번) 없습니다");
        }

        @Test
        @DisplayName("컨테이너 유닛이 없으면 오류(2)다")
        void readonlyTmpfs_emptyFolder_isInputError(@TempDir Path dir) throws IOException {
            // Given
            Path empty = Files.createDirectories(dir.resolve("empty"));

            // When
            DeployRules.Result result = DeployRules.readonlyTmpfs(List.of(empty));

            // Then
            assertThat(result.code()).isEqualTo(2);
            assertThat(result.errors()).containsExactly("오류: 컨테이너 유닛이 없습니다");
        }
    }
}
