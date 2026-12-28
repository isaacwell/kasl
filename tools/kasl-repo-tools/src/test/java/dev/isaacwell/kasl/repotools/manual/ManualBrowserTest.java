package dev.isaacwell.kasl.repotools.manual;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class ManualBrowserTest {

    @Nested
    @DisplayName("tag 테스트")
    class TagTest {

        @Test
        @DisplayName("줄 끝이 CRLF여도 같은 태그다(Windows에서 받은 저장소도 같은 이미지를 다시 쓴다)")
        void tag_crlf_sameTag() {
            // When
            String lf = ManualBrowser.tag(Map.of("Containerfile", "FROM a\nRUN b\n", "x.conf", "c\n"));
            String crlf = ManualBrowser.tag(Map.of("Containerfile", "FROM a\r\nRUN b\r\n", "x.conf", "c\r\n"));

            // Then
            assertThat(crlf).isEqualTo(lf)
                    .hasSize(16);
        }

        @Test
        @DisplayName("정의 폴더의 어느 파일이 바뀌어도(글꼴 설정 포함) 태그가 바뀌어 새로 빌드한다")
        void tag_otherFileChanged_differentTag() {
            // When
            String before = ManualBrowser.tag(Map.of("Containerfile", "FROM a\n", "x.conf", "c\n"));
            String after = ManualBrowser.tag(Map.of("Containerfile", "FROM a\n", "x.conf", "d\n"));

            // Then
            assertThat(after).isNotEqualTo(before);
        }
    }
}
