package dev.isaacwell.kasl.repotools;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * 공개 문서 두 곳({@code README.md} "지원"과 {@code SECURITY.md} "지원하는 버전")의 지원 문장이 글자까지 같은지 본다. 한쪽만 고쳐 두 문서가 다른 약속을 하는 것을 막는다.
 * 문장은 {@code <!-- support-policy:start …-->}와 {@code <!-- support-policy:end -->} 사이다.
 */
class SupportPolicyTextTest {

    private static final Pattern BLOCK = Pattern.compile(
            "<!-- support-policy:start[^\\n]*-->\\n(.*?)<!-- support-policy:end -->",
            Pattern.DOTALL);

    /** 문서의 지원 문장 구역. 표시가 없거나 구역이 비었으면 빈 값이다. */
    static Optional<String> supportBlock(String markdown) {
        Matcher matcher = BLOCK.matcher(markdown.replace("\r\n", "\n"));
        if (!matcher.find()) {
            return Optional.empty();
        }
        String block = matcher.group(1)
                .strip();
        return block.isEmpty() ? Optional.empty() : Optional.of(block);
    }

    private static Path repoRoot() {
        return Path.of("../..")
                .toAbsolutePath()
                .normalize();
    }

    @Nested
    @DisplayName("supportBlock 테스트")
    class SupportBlockTest {

        @Test
        @DisplayName("시작·끝 표시 사이의 글을 앞뒤 빈 줄 없이 돌려준다")
        void supportBlock_markedSection_returnsInnerText() {
            // Given
            String markdown = "# 제목\n\n<!-- support-policy:start (설명) -->\n**0.x**: 문장.\n\n둘째 문단.\n<!-- support-policy:end -->\n뒤\n";

            // When
            Optional<String> block = supportBlock(markdown);

            // Then
            assertThat(block).contains("**0.x**: 문장.\n\n둘째 문단.");
        }

        @Test
        @DisplayName("표시가 없거나 구역이 비었으면 빈 값이다")
        void supportBlock_missingOrEmpty_returnsEmpty() {
            // Given
            String missing = "# 제목\n**0.x**: 문장.\n";
            String empty = "<!-- support-policy:start -->\n\n<!-- support-policy:end -->\n";

            // When
            Optional<String> fromMissing = supportBlock(missing);
            Optional<String> fromEmpty = supportBlock(empty);

            // Then
            assertThat(fromMissing).isEmpty();
            assertThat(fromEmpty).isEmpty();
        }
    }

    @Nested
    @DisplayName("repository 테스트")
    class RepositoryTest {

        @Test
        @DisplayName("README.md와 SECURITY.md의 지원 문장이 글자까지 같고 0.x.x와 1.0.0부터의 문장이 모두 있다")
        void repository_readmeAndSecurity_haveSameSupportPolicy() throws IOException {
            // Given
            Path root = repoRoot();
            String readme = Files.readString(root.resolve("README.md"), StandardCharsets.UTF_8);
            String security = Files.readString(root.resolve("SECURITY.md"), StandardCharsets.UTF_8);

            // When
            Optional<String> fromReadme = supportBlock(readme);
            Optional<String> fromSecurity = supportBlock(security);

            // Then
            assertThat(fromReadme).as("README.md에 지원 문장 구역이 있어야 합니다")
                    .isPresent();
            assertThat(fromSecurity).as("SECURITY.md에 지원 문장 구역이 있어야 합니다")
                    .isPresent();
            assertThat(fromReadme.orElseThrow()).as("두 문서의 지원 문장을 같게 고치세요")
                    .isEqualTo(fromSecurity.orElseThrow())
                    .contains("**0.x.x**:", "**1.0.0부터**:", "Spring Boot 메이저 버전과 Java LTS의 무료 보안 패치 기간");
        }
    }
}
