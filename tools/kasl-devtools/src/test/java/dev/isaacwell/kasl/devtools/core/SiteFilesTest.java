package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 사이트 저장소에서 읽는 것: 사이트 코드(application.yaml), 저장소 종류, 개발 이미지 목록. 배포 템플릿(deploy/)은 읽지 않는다. */
class SiteFilesTest {

    private static Path createApplicationYaml(Path root, String text) throws IOException {
        Path yaml = root.resolve(SiteCode.APPLICATION_YAML);
        Files.createDirectories(yaml.getParent());
        Files.writeString(yaml, text);
        return yaml;
    }

    @Nested
    @DisplayName("scalars 테스트")
    class ScalarsTest {

        @Test
        @DisplayName("키 경로마다 같은 줄의 값을 따옴표와 주석을 떼고 모으고, 블록·여러 줄 글은 빈 값이다")
        void scalars_springYaml_collectsValues() {
            // Given
            String text = """
                    kasl:
                      site:
                        # 주석
                        code: "church" # 사이트
                        name: 'it''s'
                        base-url: https://a.example #x
                      note: |
                        code: no
                    other.code: plain
                    """;

            // When
            Map<String, String> values = YamlKeys.scalars(text);

            // Then
            assertThat(values).containsEntry("kasl", "")
                    .containsEntry("kasl.site.code", "church")
                    .containsEntry("kasl.site.name", "it's")
                    .containsEntry("kasl.site.base-url", "https://a.example")
                    .containsEntry("kasl.note", "")
                    .containsEntry("other.code", "plain")
                    .doesNotContainKey("kasl.note.code");
        }
    }

    @Nested
    @DisplayName("SiteCode.read 테스트")
    class ReadTest {

        @Test
        @DisplayName("application.yaml의 kasl.site.code를 읽고, 파일이나 값이 없으면 null")
        void read_applicationYaml_returnsCode(@TempDir Path root) throws IOException {
            // Given, When, Then
            assertThat(SiteCode.read(root)).isNull();
            createApplicationYaml(root, "kasl:\n  site:\n    base-url: https://x\n");
            assertThat(SiteCode.read(root)).isNull();
            createApplicationYaml(root, "kasl:\n  site:\n    code: \"demo\"\n");
            assertThat(SiteCode.read(root)).isEqualTo("demo");
        }
    }

    @Nested
    @DisplayName("DevImages.load 테스트")
    class LoadTest {

        @Test
        @DisplayName("파일을 주지 않으면 도구의 목록에서 DB·imaging·메일 이미지를 다이제스트로 읽는다")
        void load_null_bundledList() {
            // When
            EnvFile images = DevImages.load(null);

            // Then
            assertThat(images.require("IMAGE_DB")).startsWith("docker.io/library/postgres:18@sha256:");
            assertThat(images.require("IMAGE_IMAGING")).contains("imgproxy")
                    .contains("@sha256:");
            assertThat(images.require("IMAGE_DEV_MAIL")).contains("@sha256:");
        }

        @Test
        @DisplayName("준 파일이 없으면 '이미지 목록이 없다'로 멈춘다")
        void load_missingFile_fails(@TempDir Path dir) {
            // Given
            Path file = dir.resolve("images.env");

            // When, Then
            assertThatThrownBy(() -> DevImages.load(file)).isInstanceOf(DevToolException.class)
                    .hasMessage("이미지 목록이 없습니다: " + file);
        }
    }
}
