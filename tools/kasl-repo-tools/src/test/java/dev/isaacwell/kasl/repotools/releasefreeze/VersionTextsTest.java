package dev.isaacwell.kasl.repotools.releasefreeze;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class VersionTextsTest {

    private static void write(Path root, String path, String text) throws IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    private static Path createRoot(Path root, String readme, String status, String npm) throws IOException {
        write(root, "README.md", "> 쓰지 마세요. 지금 버전은 " + readme + "이고, 써 보는 단계입니다.\n");
        write(root, "docs/status.md", "# 현황\n\n" + status + "의 상태입니다.\n");
        write(root, "frontend/packages/kasl/README.md", "> **지금은 " + npm + "이고, 사전 릴리스입니다.**\n");
        write(root, "frontend/packages/kasl-config/README.md", "> **지금은 " + npm + "이고, 사전 릴리스입니다.**\n");
        return root;
    }

    @Nested
    @DisplayName("check 테스트")
    class CheckTest {

        @Test
        @DisplayName("적은 버전이 모두 릴리스할 버전이면 문제가 없다")
        void check_allSame_hasNoProblem(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRoot(dir, "0.2.0", "0.2.0", "0.2.0");

            // When, Then
            assertThat(VersionTexts.check(root, "0.2.0")).isEmpty();
        }

        @Test
        @DisplayName("지난 버전이 남은 파일마다 적힌 버전과 릴리스할 버전을 알린다")
        void check_oldVersion_reportsEachFile(@TempDir Path dir) throws IOException {
            // Given
            Path root = createRoot(dir, "0.1.0", "0.1.1", "0.2.0");

            // When, Then
            assertThat(VersionTexts.check(root, "0.2.0")).containsExactly(
                    "README.md: 적힌 버전 0.1.0, 릴리스할 버전 0.2.0",
                    "docs/status.md: 적힌 버전 0.1.1, 릴리스할 버전 0.2.0");
        }

        @Test
        @DisplayName("글이나 파일이 없으면 통과하지 않는다")
        void check_missingText_isProblem(@TempDir Path dir) throws IOException {
            // Given
            write(dir, "README.md", "버전 이야기가 없다\n");

            // When, Then
            assertThat(VersionTexts.check(dir, "0.2.0")).hasSize(VersionTexts.TEXTS.size())
                    .allSatisfy(problem -> assertThat(problem).contains("찾지 못했습니다"));
        }

        @Test
        @DisplayName("저장소의 글이 모두 이 검사의 모양이다(문장을 고쳐 검사가 헛돌지 않는다)")
        void check_repository_findsEveryText() {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();

            // When, Then
            assertThat(VersionTexts.check(root, "999.0.0")).hasSize(VersionTexts.TEXTS.size())
                    .allSatisfy(problem -> assertThat(problem).contains("적힌 버전 "));
        }
    }
}
