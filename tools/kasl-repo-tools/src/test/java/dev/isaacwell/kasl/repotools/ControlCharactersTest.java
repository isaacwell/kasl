package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 추적하는 글 파일에 탭·줄바꿈(LF, CR) 밖의 제어 문자가 없는지 본다. 스크립트로 글을 고칠 때 문자열의 {@code \f}·{@code \b}가 이스케이프로 풀리면 폼피드·백스페이스가 들어가는데,
 * 화면에서는 보이지 않는다(예: Windows 경로 {@code %USERPROFILE%\fnm-init.cmd}의 {@code \f}).
 */
class ControlCharactersTest {

    /** 글 파일로 보는 확장자(git의 경로 조건). 테스트 견본 붙여넣기 파일의 CR은 줄바꿈이라 받는다. */
    static final String[] TEXT_FILES = {"*.md", "*.txt", "*.java", "*.kt", "*.kts", "*.ts", "*.tsx", "*.js", "*.mjs",
            "*.json", "*.yaml", "*.yml", "*.properties", "*.sql", "*.sh", "*.cmd", "*.bat", "*.toml", "*.env", "*.css",
            "*.html", "*.tmpl", "*.xml"};

    /** 한 파일의 글에서 탭·LF·CR 밖의 제어 문자(U+0000~U+001F, U+007F)를 찾아 {@code 경로:줄: U+XXXX}로 돌려준다. */
    static List<String> violations(String path, String text) {
        List<String> found = new ArrayList<>();
        int line = 1;
        for (int index = 0; index < text.length(); index++) {
            char c = text.charAt(index);
            if (c == '\n') {
                line++;
            } else if ((c < 0x20 && c != '\t' && c != '\r') || c == 0x7f) {
                found.add(path + ":" + line + ": U+" + String.format("%04X", (int) c));
            }
        }
        return found;
    }

    @Nested
    @DisplayName("violations 테스트")
    class ViolationsTest {

        @Test
        @DisplayName("폼피드·널·DEL은 줄 번호와 함께 잡고 탭·LF·CR은 넘긴다")
        void violations_controlCharacters_foundWithLine() {
            // When
            List<String> found = violations("a.md", "탭\t줄\r\n%USERPROFILE%\fnm\n널\0와 DEL\u007f");

            // Then
            assertThat(found).containsExactly("a.md:2: U+000C", "a.md:3: U+0000", "a.md:3: U+007F");
        }
    }

    @Nested
    @DisplayName("저장소 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("추적하는 글 파일에 탭·줄바꿈 밖의 제어 문자가 없다")
        void repository_trackedTextFiles_haveNoControlCharacters() throws IOException, InterruptedException {
            // Given
            Path root = Path.of("../..")
                    .toAbsolutePath()
                    .normalize();
            List<String> files = TrackedFiles.list(root, TEXT_FILES);

            // When
            List<String> found = new ArrayList<>();
            for (String file : files) {
                Path path = root.resolve(file);
                if (Files.isRegularFile(path)) {
                    found.addAll(violations(file, new String(Files.readAllBytes(path), StandardCharsets.UTF_8)));
                }
            }

            // Then
            assertThat(files).isNotEmpty();
            assertThat(found).as("제어 문자(파일:줄: 문자). 이스케이프(\\f, \\b 등)가 글자로 들어간 것인지 확인하세요")
                    .isEmpty();
        }
    }
}
