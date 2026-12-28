package dev.isaacwell.kasl.devtools.core;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import dev.isaacwell.kasl.newsite.text.GuideText;

class SetupLinkNoticeTest {

    @Nested
    @DisplayName("addTo 테스트")
    class AddToTest {

        @Test
        @DisplayName("리눅스·macOS에서는 링크 파일을 cat으로 보는 명령을 한 줄에 적고 뒤에 아무것도 붙이지 않는다")
        void addTo_posix_catCommandAlone() {
            // Given
            Path linkFile = Path.of("build", "e2e-real", "setup-link");
            GuideText guide = new GuideText();

            // When
            SetupLinkNotice.addTo(guide, linkFile, false);

            // Then
            assertThat(guide.toString()
                    .lines()).contains("처음 로그인할 때", "    cat " + linkFile);
        }

        @Test
        @DisplayName("Windows에서는 type으로 보는 명령을 알린다")
        void addTo_windows_typeCommand() {
            // Given
            Path linkFile = Path.of("build", "e2e-real", "setup-link");
            GuideText guide = new GuideText();

            // When
            SetupLinkNotice.addTo(guide, linkFile, true);

            // Then
            assertThat(guide.toString()).endsWith("    type " + linkFile)
                    .doesNotContain("cat");
        }
    }
}
