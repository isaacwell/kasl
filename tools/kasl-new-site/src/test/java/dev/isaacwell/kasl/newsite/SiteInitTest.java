package dev.isaacwell.kasl.newsite;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class SiteInitTest {

    private static final String YAML = """
            kasl:
              admin:
                path: KASL-INIT-admin_path
                bootstrap-username: "KASL-INIT-admin_username"
            """;

    private static Path createSite(Path root) throws IOException {
        Files.createDirectories(root.resolve("backend/src/main/resources"));
        Files.writeString(root.resolve("backend/src/main/resources/application.yaml"), YAML);
        Files.writeString(root.resolve("README.md"), "관리자: http://localhost:8080KASL-INIT-admin_path\r\n");
        Files.createDirectories(root.resolve("frontend/node_modules/x"));
        Files.writeString(root.resolve("frontend/node_modules/x/a.txt"), "KASL-INIT-admin_path");
        return root;
    }

    @Nested
    @DisplayName("apply 테스트")
    class ApplyTest {

        @Test
        @DisplayName("값을 주지 않으면 무작위로 만들어 자리 표시를 모두 채운다(node_modules는 건너뛴다)")
        void apply_noValues_generatesAndFills(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When
            SiteInit.Result result = SiteInit.apply(root, null, null);

            // Then
            assertThat(result.changedFiles()).containsExactly("README.md",
                    "backend/src/main/resources/application.yaml");
            assertThat(result.adminPathGenerated()).isTrue();
            assertThat(result.adminUsernameGenerated()).isTrue();
            String yaml = Files.readString(root.resolve("backend/src/main/resources/application.yaml"));
            assertThat(yaml).doesNotContain("KASL-INIT")
                    .containsPattern("path: /mgr-[0-9a-f]{24}\n")
                    .containsPattern("bootstrap-username: \"owner-[0-9a-f]{8}\"");
            assertThat(Files.readString(root.resolve("README.md"))).endsWith("\r\n");
            assertThat(Files.readString(root.resolve("frontend/node_modules/x/a.txt")))
                    .isEqualTo("KASL-INIT-admin_path");
        }

        @Test
        @DisplayName("준 값을 그대로 쓰고, 두 번째 부르면 할 일이 없다")
        void apply_givenValues_usedAndIdempotent(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When
            SiteInit.Result first = SiteInit.apply(root, "/mgr-site", "owner-site");
            SiteInit.Result second = SiteInit.apply(root, null, null);

            // Then
            assertThat(first.adminPathGenerated()).isFalse();
            assertThat(Files.readString(root.resolve("backend/src/main/resources/application.yaml")))
                    .contains("path: /mgr-site\n", "\"owner-site\"");
            assertThat(second.alreadyDone()).isTrue();
        }

        @Test
        @DisplayName("준 값이 검증에 걸리면 아무것도 바꾸지 않고 값 검증 오류(4)다")
        void apply_invalidValue_throwsInvalid(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);

            // When, Then
            assertThatThrownBy(() -> SiteInit.apply(root, "/api", null)).isInstanceOfSatisfying(NewSiteException.class,
                    e -> assertThat(e.exitCode()).isEqualTo(NewSiteException.INVALID));
            assertThat(Files.readString(root.resolve("backend/src/main/resources/application.yaml"))).isEqualTo(YAML);
        }
    }

    @Nested
    @DisplayName("placeholder 테스트")
    class PlaceholderTest {

        @ParameterizedTest
        @ValueSource(strings = {SiteQuestions.ADMIN_PATH, SiteQuestions.ADMIN_USERNAME})
        @DisplayName("자리 표시는 KASL-INIT-이름이고 값의 검증을 통과하지 못한다: 채우지 않은 사이트는 앱이 시작하지 않는다")
        void placeholder_secret_isFixedAndInvalid(String name) {
            // When
            String placeholder = SiteInit.placeholder(name);

            // Then
            assertThat(placeholder).isEqualTo("KASL-INIT-" + name);
            assertThat(SiteQuestions.validate(name, placeholder)).isNotNull();
        }

        @Test
        @DisplayName("웹 생성기가 메모리에서 만든 파일의 자리 표시를 두 값으로 바꾸면 채운 사이트의 설정과 같다")
        void placeholder_replacedInMemory_sameAsApply(@TempDir Path dir) throws IOException {
            // Given
            Path root = createSite(dir);
            String replaced = YAML.replace(SiteInit.placeholder(SiteQuestions.ADMIN_PATH), "/mgr-abc")
                    .replace(SiteInit.placeholder(SiteQuestions.ADMIN_USERNAME), "owner-abc");

            // When
            SiteInit.apply(root, "/mgr-abc", "owner-abc");

            // Then
            assertThat(root.resolve("backend/src/main/resources/application.yaml")).content()
                    .isEqualTo(replaced);
        }
    }

    @Nested
    @DisplayName("randomAdminPath 테스트")
    class RandomAdminPathTest {

        @Test
        @DisplayName("무작위 값은 검증을 통과하고 매번 다르다")
        void randomValues_validAndDistinct() {
            // When
            String path = SiteInit.randomAdminPath();
            String username = SiteInit.randomAdminUsername();

            // Then
            assertThat(SiteQuestions.validate("admin_path", path)).isNull();
            assertThat(SiteQuestions.validate("admin_username", username)).isNull();
            assertThat(path).isNotEqualTo(SiteInit.randomAdminPath());
        }
    }
}
